package metrics

import (
	"context"
	"testing"
	"time"

	"uz.classguard/agent/internal/sysinfo"
)

func TestASampleCarriesTheQualityTheBusiestProgramsAndHourlyEventsUntilStored(t *testing.T) {
	s := &tries{fail: true}
	c := &clock{t: time.Unix(1_000_000, 0)}
	l := loop(&fakeSender{}, c, []uint64{10})
	l.Sender = s
	l.CPUs = 2
	used := time.Duration(0)
	l.Processes = func() map[string]sysinfo.ProcUse {
		used += 60 * time.Second
		return map[string]sysinfo.ProcUse{"chrome.exe": {CPU: used, Memory: 2 << 30}}
	}
	ms := 12.5
	l.Quality = func(context.Context) sysinfo.Quality {
		return sysinfo.Quality{ServerMs: &ms, ServerLoss: 0, HasGateway: true, GatewayLoss: 100}
	}
	var asked []time.Time
	until := time.Unix(2_000_000, 0)
	l.Events = func(_ context.Context, since time.Time) *sysinfo.Events {
		asked = append(asked, since)
		return &sysinfo.Events{Since: since, Until: until,
			Errors: []sysinfo.ErrorCount{{Source: "Application Error", ID: 1000, Count: 4}}}
	}
	l.Begin()
	step := func() {
		for n := len(s.got); len(s.got) == n; {
			c.t = c.t.Add(Tick)
			l.Step(context.Background())
		}
	}
	step() // not stored: the events travel again with the next sample
	s.fail = false
	step()
	step() // within the hour: no new reading
	first := s.got[0]
	if first.Quality == nil || *first.Quality.ServerMs != 12.5 || first.Quality.GatewayMs != nil ||
		*first.Quality.GatewayLoss != 100 {
		t.Fatalf("quality %+v", first.Quality)
	}
	if len(first.Programs) != 1 || first.Programs[0].Name != "chrome.exe" || first.Programs[0].CPU <= 0 {
		t.Fatalf("programs %+v", first.Programs)
	}
	if len(asked) != 1 || !asked[0].IsZero() || s.got[1].Events == nil || s.got[2].Events != nil ||
		s.got[1].Events.Errors[0].Count != 4 {
		t.Fatalf("asked %v events %v %v", asked, s.got[1].Events, s.got[2].Events)
	}
	// The next reading starts where the stored span ended.
	c.t = c.t.Add(EventsEvery)
	step()
	if len(asked) != 2 || !asked[1].Equal(until) {
		t.Fatalf("asked %v", asked)
	}
}
