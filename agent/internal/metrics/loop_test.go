package metrics

import (
	"context"
	"io"
	"log/slog"
	"net/http"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/sysinfo"
)

type fakeSender struct {
	sent []client.Metrics
	err  error
}

func (f *fakeSender) SendMetrics(_ context.Context, m client.Metrics) error {
	if f.err != nil {
		return f.err
	}
	f.sent = append(f.sent, m)
	return nil
}

type clock struct{ t time.Time }

func (c *clock) now() time.Time { return c.t }

// reader returns counters whose processor is busy at the given percentages, one per call.
func reader(busy []uint64) func() sysinfo.Counters {
	var cpuBusy, cpuTotal, net uint64
	i := 0
	return func() sysinfo.Counters {
		if i > 0 {
			b := busy[min(i-1, len(busy)-1)]
			cpuBusy += b
			cpuTotal += 100
		}
		i++
		net += 1000
		return sysinfo.Counters{HasCPU: true, CPUBusy: cpuBusy, CPUTotal: cpuTotal, HasMemory: true,
			MemoryUsed: 3, MemoryTotal: 8, HasDisk: true, DiskUsed: 40, DiskTotal: 100, HasNet: true, NetSent: net,
			NetReceived: 2 * net, HasUptime: true, UptimeSeconds: 7200}
	}
}

func loop(s *fakeSender, c *clock, busy []uint64) *Loop {
	return &Loop{Sender: s, Read: reader(busy), Log: slog.New(slog.NewTextHandler(io.Discard, nil)), Now: c.now,
		RulesFailing: func() bool { return true }}
}

func TestASampleAfterFiveMinutesHasAverageMaximumAndDeltas(t *testing.T) {
	s := &fakeSender{}
	c := &clock{t: time.Unix(1_000_000, 0)}
	l := loop(s, c, []uint64{20, 60, 40, 20, 20, 20, 20, 20, 20, 20, 20, 20})
	l.Begin()
	for range 12 { // 12 × 30 s = 6 minutes, past the varied 5 minutes
		c.t = c.t.Add(Tick)
		l.Step(context.Background())
	}
	if len(s.sent) != 1 {
		t.Fatalf("sent %d samples", len(s.sent))
	}
	m := s.sent[0]
	if *m.CPUMax != 60 || *m.CPUAvg <= 20 || *m.CPUAvg >= 60 {
		t.Fatalf("cpu avg %v max %v", *m.CPUAvg, *m.CPUMax)
	}
	if m.PeriodSeconds < 270 || m.PeriodSeconds > 360 {
		t.Fatalf("period %d", m.PeriodSeconds)
	}
	if *m.NetSentBytes == 0 || *m.NetReceivedBytes != 2**m.NetSentBytes {
		t.Fatalf("net %d %d", *m.NetSentBytes, *m.NetReceivedBytes)
	}
	if *m.MemoryUsedBytes != 3 || *m.DiskTotalBytes != 100 || *m.UptimeSeconds != 7200 || !*m.RulesFailing {
		t.Fatalf("sample %+v", m)
	}
	if *m.AgentUptimeSeconds < 270 {
		t.Fatalf("agent uptime %d", *m.AgentUptimeSeconds)
	}
}

func TestTooSoonWaitsAndKeepsThePeriod(t *testing.T) {
	s := &fakeSender{err: &client.Error{Status: http.StatusTooManyRequests, RetryAfter: 2 * time.Minute}}
	c := &clock{t: time.Unix(1_000_000, 0)}
	l := loop(s, c, []uint64{10})
	l.Begin()
	start := l.startAt
	for range 12 {
		c.t = c.t.Add(Tick)
		l.Step(context.Background())
	}
	if l.startAt != start || !l.notBefore.After(c.t.Add(-Tick)) {
		t.Fatalf("period restarted or no wait: %v %v", l.startAt, l.notBefore)
	}
	s.err = nil
	for range 4 {
		c.t = c.t.Add(Tick)
		l.Step(context.Background())
	}
	if len(s.sent) != 1 || s.sent[0].PeriodSeconds < 400 {
		t.Fatalf("sent %+v", s.sent)
	}
}

func TestAFailedSendIsDroppedAndBacksOff(t *testing.T) {
	s := &fakeSender{err: &client.Error{Status: http.StatusServiceUnavailable}}
	c := &clock{t: time.Unix(1_000_000, 0)}
	l := loop(s, c, []uint64{10})
	l.Begin()
	begun := l.startAt
	for range 12 {
		c.t = c.t.Add(Tick)
		l.Step(context.Background())
	}
	if l.backoff != Every || !l.startAt.After(begun) || !l.nextSend.After(c.t) {
		t.Fatalf("backoff %v start %v", l.backoff, l.startAt)
	}
}

func TestACounterThatWentBackGivesNoNetworkValue(t *testing.T) {
	s := &fakeSender{}
	c := &clock{t: time.Unix(1_000_000, 0)}
	l := &Loop{Sender: s, Log: slog.New(slog.NewTextHandler(io.Discard, nil)), Now: c.now}
	n := uint64(10_000)
	l.Read = func() sysinfo.Counters {
		n -= 100
		return sysinfo.Counters{HasNet: true, NetSent: n, NetReceived: n}
	}
	l.Begin()
	for range 12 {
		c.t = c.t.Add(Tick)
		l.Step(context.Background())
	}
	m := s.sent[0]
	if m.NetSentBytes != nil || m.CPUAvg != nil || m.MemoryTotalBytes != nil || m.RulesFailing != nil {
		t.Fatalf("sample %+v", m)
	}
}
