package metrics

import (
	"context"
	"errors"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/sysinfo"
)

type tries struct {
	got  []client.Metrics
	fail bool
}

func (t *tries) SendMetrics(_ context.Context, m client.Metrics) error {
	t.got = append(t.got, m)
	if t.fail {
		return errors.New("offline")
	}
	return nil
}

func TestHealthIsReadHourlyAndSentUntilStored(t *testing.T) {
	s := &tries{fail: true}
	c := &clock{t: time.Unix(1_000_000, 0)}
	l := loop(&fakeSender{}, c, []uint64{10})
	l.Sender = s
	reads := 0
	charge := 64
	l.Health = func(context.Context) *sysinfo.Health {
		reads++
		return &sysinfo.Health{Disks: []sysinfo.DiskHealth{{Name: "/dev/sda", Status: sysinfo.DiskFailing}},
			Battery: &sysinfo.Battery{ChargePercent: &charge}}
	}
	l.Begin()
	step := func() { // until the next try
		for n := len(s.got); len(s.got) == n; {
			c.t = c.t.Add(Tick)
			l.Step(context.Background())
			if c.t.Sub(time.Unix(1_000_000, 0)) > 10*time.Hour {
				t.Fatal("no try")
			}
		}
	}
	step() // first sample: read and sent, but not stored
	s.fail = false
	step() // the reading travels again and is stored
	step() // within the hour: no reading, none sent
	if reads != 1 || len(s.got) != 3 {
		t.Fatalf("reads %d, tries %d", reads, len(s.got))
	}
	for i, want := range []bool{true, true, false} {
		if (s.got[i].Health != nil) != want {
			t.Fatalf("try %d health %v", i, s.got[i].Health)
		}
	}
	h := s.got[1].Health
	if h.Disks[0].Status != "failing" || *h.Battery.ChargePercent != 64 {
		t.Fatalf("health %+v", h)
	}
	c.t = c.t.Add(HealthEvery)
	step()
	if reads != 2 || s.got[len(s.got)-1].Health == nil {
		t.Fatalf("not read again after an hour: reads %d", reads)
	}
}
