// Package metrics sends the technical metrics of the device every 5 minutes (map section 10, D-205): processor use
// (average and highest of 30-second readings), memory, system disk, network bytes of the period, system uptime, agent
// uptime and whether applying the website rules fails. D-281 (the PO's answer of 2026-12-27, changing D-205 for these
// parts): the network quality to the server and the gateway, the busiest programs of the period by name only, and
// about once an hour the updates of 30 days and the error counts by source and number. Nothing about sites, files,
// window titles or accounts. A sample that is not stored is dropped; the next period starts where it ended.
package metrics

import (
	"context"
	"errors"
	"log/slog"
	"math/rand/v2"
	"net/http"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/sysinfo"
)

const (
	// Every is the rhythm of a sample, varied by ±10 %.
	Every = 5 * time.Minute
	// Tick is the processor reading inside a period.
	Tick = 30 * time.Second
	// NotActiveRetry is the wait while the server says the device is not active.
	NotActiveRetry = 5 * time.Minute
	maxBackoff     = time.Hour
	maxPeriod      = time.Hour
	// HealthEvery is the rhythm of the disk and battery reading (map 10.9, D-271); a reading travels with the next
	// sample until one is stored.
	HealthEvery = time.Hour
	// EventsEvery is the rhythm of the update and error reading (D-281).
	EventsEvery = time.Hour
)

// Sender sends a sample (client.Client).
type Sender interface {
	SendMetrics(ctx context.Context, m client.Metrics) error
}

// Loop samples and sends until its context ends.
type Loop struct {
	Sender Sender
	Read   func() sysinfo.Counters
	// RulesFailing says whether the last write of the browser policies failed; nil without rules.
	RulesFailing func() bool
	// Health reads the disks and the battery (sysinfo.ReadHealth); nil sends none.
	Health func(ctx context.Context) *sysinfo.Health
	// D-281: Quality measures the network (sysinfo.MeasureQuality with the server address); Processes reads the
	// programs' use (sysinfo.ReadProcesses) on CPUs processors; Events reads updates and errors since a time
	// (sysinfo.ReadEvents). Each may be nil.
	Quality   func(ctx context.Context) sysinfo.Quality
	Processes func() map[string]sysinfo.ProcUse
	CPUs      int
	Events    func(ctx context.Context, since time.Time) *sysinfo.Events
	Log       *slog.Logger
	// Now and Wait are replaced in tests.
	Now  func() time.Time
	Wait func(ctx context.Context, d time.Duration) bool

	started   time.Time
	start     sysinfo.Counters // readings at the start of the period
	startAt   time.Time
	last      sysinfo.Counters // the last processor reading
	lastAt    time.Time
	cpuSum    float64 // processor use × seconds of the readings of the period
	cpuSecs   float64
	cpuMax    float64
	cpuSeen   bool
	nextSend  time.Time
	notBefore time.Time // the server asked to wait
	backoff   time.Duration
	healthAt  time.Time                  // the last disk and battery reading
	pending   *client.Health             // a reading not stored yet
	procs     map[string]sysinfo.ProcUse // the programs' use at the start of the period
	eventsAt  time.Time                  // the last update and error reading
	eventsTo  time.Time                  // the end of the last stored error span
	events    *client.Events             // a reading not stored yet
}

// Run samples until ctx ends.
func (l *Loop) Run(ctx context.Context) {
	if l.Now == nil {
		l.Now = time.Now
	}
	if l.Wait == nil {
		l.Wait = wait
	}
	l.Begin()
	for l.Wait(ctx, Tick) {
		l.Step(ctx)
	}
}

// Begin takes the first readings.
func (l *Loop) Begin() {
	now := l.Now()
	l.started = now
	l.reset(l.Read(), now)
	if l.Processes != nil {
		l.procs = l.Processes()
	}
	l.nextSend = now.Add(vary(Every))
}

func (l *Loop) reset(c sysinfo.Counters, now time.Time) {
	l.start, l.startAt, l.last, l.lastAt = c, now, c, now
	l.cpuSum, l.cpuSecs, l.cpuMax, l.cpuSeen = 0, 0, 0, false
}

// Step takes a processor reading and, when the period is over, sends a sample.
func (l *Loop) Step(ctx context.Context) {
	now := l.Now()
	c := l.Read()
	if c.HasCPU && l.last.HasCPU && c.CPUTotal > l.last.CPUTotal && c.CPUBusy >= l.last.CPUBusy {
		use := percent(float64(c.CPUBusy-l.last.CPUBusy) / float64(c.CPUTotal-l.last.CPUTotal) * 100)
		secs := max(now.Sub(l.lastAt).Seconds(), 1)
		l.cpuSum += use * secs
		l.cpuSecs += secs
		l.cpuMax = max(l.cpuMax, use)
		l.cpuSeen = true
	}
	l.last = c
	l.lastAt = now
	if now.Before(l.nextSend) || now.Before(l.notBefore) {
		return
	}
	period := now.Sub(l.startAt)
	if period > maxPeriod {
		// Asleep or stopped too long: start a fresh period.
		l.reset(c, now)
		l.nextSend = now.Add(vary(Every))
		return
	}
	m := l.sample(c, now, period)
	if l.Health != nil && (l.healthAt.IsZero() || now.Sub(l.healthAt) >= HealthEvery) {
		l.healthAt = now
		if h := l.Health(ctx); !h.Empty() {
			l.pending = health(h)
		}
	}
	m.Health = l.pending
	var procs map[string]sysinfo.ProcUse
	if l.Processes != nil {
		procs = l.Processes()
		for _, p := range sysinfo.TopPrograms(l.procs, procs, period, max(l.CPUs, 1)) {
			m.Programs = append(m.Programs, client.BusyProgram{Name: p.Name, CPU: p.CPU, MemoryBytes: p.MemoryBytes})
		}
	}
	if l.Quality != nil {
		m.Quality = quality(l.Quality(ctx))
	}
	if l.Events != nil && l.events == nil && (l.eventsAt.IsZero() || now.Sub(l.eventsAt) >= EventsEvery) {
		l.eventsAt = now
		if e := l.Events(ctx, l.eventsTo); e != nil {
			l.events = events(e)
		}
	}
	m.Events = l.events
	err := l.Sender.SendMetrics(ctx, m)
	if procs != nil {
		l.procs = procs
	}
	var e *client.Error
	switch {
	case err == nil:
		l.pending = nil
		if l.events != nil {
			l.eventsTo = l.events.Until
			l.events = nil
		}
		l.backoff = 0
		l.notBefore = time.Time{}
		l.nextSend = now.Add(vary(Every))
	case errors.As(err, &e) && e.Status == http.StatusTooManyRequests && e.RetryAfter > 0:
		l.notBefore = now.Add(e.RetryAfter)
		l.nextSend = l.notBefore
		return // the period goes on
	case errors.As(err, &e) && e.Status == http.StatusConflict && e.Code == "device_not_active":
		l.nextSend = now.Add(NotActiveRetry)
	default:
		l.backoff = min(max(2*l.backoff, Every), maxBackoff)
		l.Log.Warn("metrics not sent", "error", err, "retry", l.backoff)
		l.nextSend = now.Add(l.backoff)
	}
	l.reset(c, now)
}

func (l *Loop) sample(c sysinfo.Counters, now time.Time, period time.Duration) client.Metrics {
	m := client.Metrics{PeriodSeconds: min(max(int(period.Seconds()), 30), 3600)}
	if l.cpuSeen && l.cpuSecs > 0 {
		avg := percent(l.cpuSum / l.cpuSecs)
		top := max(percent(l.cpuMax), avg)
		m.CPUAvg, m.CPUMax = &avg, &top
	}
	if c.HasMemory && c.MemoryTotal > 0 {
		used, total := min(c.MemoryUsed, c.MemoryTotal), c.MemoryTotal
		m.MemoryUsedBytes, m.MemoryTotalBytes = &used, &total
	}
	if c.HasDisk && c.DiskTotal > 0 {
		used, total := min(c.DiskUsed, c.DiskTotal), c.DiskTotal
		m.DiskUsedBytes, m.DiskTotalBytes = &used, &total
	}
	// A counter that went back (an interface removed, a restart) gives no network value for the period.
	if c.HasNet && l.start.HasNet && c.NetSent >= l.start.NetSent && c.NetReceived >= l.start.NetReceived {
		sent, received := c.NetSent-l.start.NetSent, c.NetReceived-l.start.NetReceived
		m.NetSentBytes, m.NetReceivedBytes = &sent, &received
	}
	if c.HasUptime {
		up := c.UptimeSeconds
		m.UptimeSeconds = &up
	}
	agent := uint64(max(now.Sub(l.started), 0) / time.Second)
	m.AgentUptimeSeconds = &agent
	if l.RulesFailing != nil {
		failing := l.RulesFailing()
		m.RulesFailing = &failing
	}
	return m
}

// health is the reading as the server takes it.
func health(h *sysinfo.Health) *client.Health {
	out := &client.Health{}
	for _, d := range h.Disks {
		out.Disks = append(out.Disks, client.DiskHealth{Name: d.Name, Model: d.Model, Status: d.Status,
			TemperatureC: d.TemperatureC, WearPercent: d.WearPercent, PowerOnHours: d.PowerOnHours})
	}
	if b := h.Battery; b != nil {
		out.Battery = &client.Battery{ChargePercent: b.ChargePercent, HealthPercent: b.HealthPercent, Cycles: b.Cycles,
			OnPower: b.OnPower}
	}
	return out
}

// quality is the measurement as the server takes it.
func quality(q sysinfo.Quality) *client.Quality {
	out := &client.Quality{ServerMs: q.ServerMs, ServerLoss: q.ServerLoss}
	if q.HasGateway {
		loss := q.GatewayLoss
		out.GatewayMs, out.GatewayLoss = q.GatewayMs, &loss
	}
	return out
}

// events is the reading as the server takes it.
func events(e *sysinfo.Events) *client.Events {
	out := &client.Events{Since: e.Since.UTC(), Until: e.Until.UTC(), Updates: []client.Update{},
		Errors: []client.ErrorCount{}}
	for _, u := range e.Updates {
		out.Updates = append(out.Updates, client.Update{Name: u.Name, InstalledAt: u.InstalledAt.UTC()})
	}
	for _, c := range e.Errors {
		out.Errors = append(out.Errors, client.ErrorCount{Source: c.Source, ID: c.ID, Count: c.Count})
	}
	return out
}

func percent(v float64) float64 {
	return min(max(v, 0), 100)
}

func vary(d time.Duration) time.Duration {
	return time.Duration(float64(d) * (0.9 + 0.2*rand.Float64()))
}

func wait(ctx context.Context, d time.Duration) bool {
	t := time.NewTimer(d)
	defer t.Stop()
	select {
	case <-ctx.Done():
		return false
	case <-t.C:
		return true
	}
}
