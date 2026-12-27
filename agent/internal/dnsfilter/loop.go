package dnsfilter

import (
	"context"
	"log/slog"
	"net"
	"runtime"
	"strings"
	"sync/atomic"
	"time"

	"uz.classguard/agent/internal/rules"
)

const (
	// Tick is how often the active rule set is looked at.
	Tick = 5 * time.Second
	// Retake is how often the computer's DNS settings are checked and put back where something changed them.
	Retake = time.Minute
	// ReportEvery is the rhythm of PUT /agent/v1/web-blocks while there are counts.
	ReportEvery = 15 * time.Minute
)

// Reporter sends the counts (client.Client through a small adapter in main).
type Reporter func(ctx context.Context, counts []Count) error

// Loop runs the filter while the signed rules turn it on (dnsFilter, an organization setting) and the computer's DNS
// points at it; without it, or when the rules turn it off, the original DNS settings are put back.
type Loop struct {
	Current func() *rules.Document
	System  System
	Counts  *Counts
	Report  Reporter
	Log     *slog.Logger
	// Lists gives the site category lists the rules name (map 8.6, D-263); nil blocks no category.
	Lists *Lists
	// Listen starts a filter on an address; replaced in tests.
	Listen func(f *Filter, addr string) (closer, error)
	Now    func() time.Time

	filter     *Filter
	servers    []closer
	upstream   atomic.Pointer[[]string]
	takenAt    time.Time
	reportedAt time.Time
	savedAt    time.Time
	failLog    time.Time
	running    atomic.Bool
}

type closer interface{ Close() error }

// Own are the filter's addresses: IPv4 everywhere, IPv6 too on Windows, whose adapters often have IPv6 servers.
func Own() []string {
	if runtime.GOOS == "windows" {
		return []string{"127.0.0.1", "::1"}
	}
	return []string{"127.0.0.1"}
}

// Running says whether the filter answers now (for the log and tests).
func (l *Loop) Running() bool { return l.running.Load() }

// Run follows the rules until ctx ends, then puts the DNS settings back.
func (l *Loop) Run(ctx context.Context) {
	if l.Now == nil {
		l.Now = time.Now
	}
	if l.Listen == nil {
		l.Listen = func(f *Filter, addr string) (closer, error) { return f.Listen(addr) }
	}
	l.filter = &Filter{Counts: l.Counts, Log: l.Log, Upstream: func() []string {
		if p := l.upstream.Load(); p != nil {
			return *p
		}
		return nil
	}}
	for {
		l.Step(ctx)
		select {
		case <-ctx.Done():
			l.stop()
			l.saveCounts()
			return
		case <-time.After(Tick):
		}
	}
}

// Step is one turn: start or stop the filter, set what it blocks, keep the DNS pointed at it, save and send counts.
func (l *Loop) Step(ctx context.Context) {
	now := l.Now()
	var doc *rules.Document
	if l.Current != nil {
		doc = l.Current()
	}
	if doc == nil || !doc.DNSFilter {
		if l.running.Load() || l.takenAt.IsZero() {
			l.stop() // also puts back what a crash left behind, at the first step
			l.takenAt = time.Time{}.Add(1)
		}
	} else {
		if !l.running.Load() {
			l.start(now)
		}
		if l.running.Load() && now.Sub(l.takenAt) >= Retake {
			l.take(now)
		}
		var lists map[string]*CategoryList
		if l.Lists != nil && len(doc.CategoryLists) > 0 {
			lists = l.Lists.Ready(ctx, doc.CategoryLists, now)
		}
		l.filter.SetPlan(planOf(doc, now, lists))
	}
	if now.Sub(l.savedAt) >= time.Minute {
		l.savedAt = now
		l.saveCounts()
	}
	if l.Report != nil && l.Counts != nil && now.Sub(l.reportedAt) >= ReportEvery {
		if counts := l.Counts.Snapshot(now); len(counts) > 0 {
			if err := l.Report(ctx, counts); err != nil {
				if ctx.Err() == nil {
					l.Log.Warn("block counts not sent", "error", err)
				}
				l.reportedAt = now.Add(-ReportEvery + time.Minute) // try again in a minute
				return
			}
		}
		l.reportedAt = now
	}
}

func planOf(doc *rules.Document, now time.Time, lists map[string]*CategoryList) *Plan {
	active := doc.At(now)
	if active.Set == nil || active.Set.Mode != "block" {
		return nil
	}
	var categories []*CategoryList
	for _, c := range active.Set.Categories {
		if l := lists[c]; l != nil {
			categories = append(categories, l)
		}
	}
	if len(active.Set.Domains) == 0 && len(categories) == 0 {
		return nil
	}
	id, _, _ := strings.Cut(active.Key, "/")
	return &Plan{RuleSet: id, Domains: active.Set.Domains, Categories: categories}
}

func (l *Loop) start(now time.Time) {
	var servers []closer
	for _, ip := range Own() {
		s, err := l.Listen(l.filter, net.JoinHostPort(ip, "53"))
		if err != nil {
			for _, s := range servers {
				s.Close()
			}
			if now.Sub(l.failLog) >= time.Hour {
				l.Log.Error("dns filter not started: the DNS port is taken or not allowed", "address", ip, "error", err)
				l.failLog = now
			}
			return
		}
		servers = append(servers, s)
	}
	l.servers = servers
	l.running.Store(true)
	l.take(now)
	if l.running.Load() {
		l.Log.Info("dns filter started")
	}
}

func (l *Loop) take(now time.Time) {
	l.takenAt = now
	up, err := l.System.Take(Own())
	if len(up) > 0 {
		l.upstream.Store(&up)
	}
	if err != nil {
		if now.Sub(l.failLog) >= time.Hour {
			l.Log.Error("dns settings not pointed at the filter", "error", err)
			l.failLog = now
		}
		if len(up) == 0 { // nowhere to pass queries on: leave the computer's DNS alone
			l.stop()
		}
	}
}

func (l *Loop) stop() {
	if err := l.System.Restore(); err != nil {
		l.Log.Error("original dns settings not put back", "error", err)
	}
	for _, s := range l.servers {
		s.Close()
	}
	if l.running.Load() {
		l.Log.Info("dns filter stopped")
	}
	l.servers = nil
	l.running.Store(false)
}

func (l *Loop) saveCounts() {
	if l.Counts == nil {
		return
	}
	if err := l.Counts.Save(l.Now()); err != nil {
		l.Log.Warn("block counts not kept", "error", err)
	}
}
