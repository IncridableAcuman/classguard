package inventory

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
	sent    []client.Inventory
	answers []error
}

func (f *fakeSender) SendInventory(_ context.Context, inv client.Inventory) (string, error) {
	f.sent = append(f.sent, inv)
	if len(f.answers) > 0 {
		err := f.answers[0]
		f.answers = f.answers[1:]
		return "", err
	}
	return "stored", nil
}

func loop(s *fakeSender, inv *sysinfo.Inventory) *Loop {
	return &Loop{Sender: s, Collect: func() sysinfo.Inventory { return *inv },
		Log: slog.New(slog.NewTextHandler(io.Discard, nil)),
		Now: func() time.Time { return time.Date(2026, 12, 26, 10, 0, 0, 0, time.UTC) }}
}

func TestFullFirstThenUnchangedThenFullOnChange(t *testing.T) {
	inv := sysinfo.Inventory{Model: "A", DiskBytes: 100, DiskFreeBytes: 40}
	s := &fakeSender{}
	l := loop(s, &inv)
	for range 2 {
		if err := l.Report(context.Background()); err != nil {
			t.Fatal(err)
		}
	}
	inv.Model = "B"
	if err := l.Report(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(s.sent) != 3 || s.sent[0].Unchanged || s.sent[0].Model != "A" || *s.sent[0].DiskFreeBytes != 40 ||
		!s.sent[1].Unchanged || s.sent[1].Model != "" || s.sent[2].Unchanged || s.sent[2].Model != "B" {
		t.Fatalf("sent %+v", s.sent)
	}
}

func TestInventoryNeededSendsEverythingAtOnce(t *testing.T) {
	inv := sysinfo.Inventory{Model: "A"}
	s := &fakeSender{}
	l := loop(s, &inv)
	_ = l.Report(context.Background())
	s.answers = []error{&client.Error{Status: http.StatusConflict, Code: "inventory_needed"}}
	if err := l.Report(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(s.sent) != 3 || !s.sent[1].Unchanged || s.sent[2].Unchanged || s.sent[2].Model != "A" {
		t.Fatalf("sent %+v", s.sent)
	}
}

func TestAFailedFullReportIsSentFullAgain(t *testing.T) {
	inv := sysinfo.Inventory{Model: "A"}
	s := &fakeSender{answers: []error{&client.Error{Status: http.StatusServiceUnavailable}}}
	l := loop(s, &inv)
	if l.Report(context.Background()) == nil {
		t.Fatal("expected the error")
	}
	_ = l.Report(context.Background())
	if len(s.sent) != 2 || s.sent[1].Unchanged {
		t.Fatalf("sent %+v", s.sent)
	}
}

func TestRunWaitsLongerWhileTheDeviceIsNotActive(t *testing.T) {
	inv := sysinfo.Inventory{Model: "A"}
	s := &fakeSender{answers: []error{&client.Error{Status: http.StatusConflict, Code: "device_not_active"}}}
	l := loop(s, &inv)
	var waits []time.Duration
	l.Wait = func(_ context.Context, d time.Duration) bool {
		waits = append(waits, d)
		return len(waits) < 3
	}
	l.Run(context.Background())
	if waits[0] != FirstDelay || waits[1] != NotActiveRetry || waits[2] < 21*time.Hour || waits[2] > 27*time.Hour {
		t.Fatalf("waits %v", waits)
	}
}

func TestTheProtectionStateGoesWithAFullReportAndAChangeOfItSendsEverything(t *testing.T) {
	inv := sysinfo.Inventory{Model: "A"}
	s := &fakeSender{}
	l := loop(s, &inv)
	missing := 2
	at := time.Date(2026, 12, 26, 9, 0, 0, 0, time.UTC)
	p := sysinfo.Protection{DiskEncryption: "on", Firewall: "off", UpdatesMissing: &missing, UpdatesCheckedAt: at,
		Unknown: map[string]string{"screenLock": "can be changed by the user"}}
	l.Protect = func(context.Context) sysinfo.Protection { return p }
	_ = l.Report(context.Background())
	_ = l.Report(context.Background())
	p.Firewall = "on"
	_ = l.Report(context.Background())
	got := s.sent[0].Protection
	if got == nil || got.DiskEncryption != "on" || got.Firewall != "off" || got.ScreenLock != "" ||
		*got.UpdatesMissing != 2 || !got.UpdatesCheckedAt.Equal(at) || got.Unknown["screenLock"] == "" {
		t.Fatalf("first %+v", got)
	}
	if !s.sent[1].Unchanged || s.sent[1].Protection != nil || s.sent[2].Unchanged || s.sent[2].Protection.Firewall != "on" {
		t.Fatalf("sent %+v", s.sent)
	}
}
