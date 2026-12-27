package dnsfilter

import (
	"context"
	"crypto/ed25519"
	"crypto/rand"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"testing"
	"time"

	"uz.classguard/agent/internal/rules"
)

const testDevice = "6f1c2d3e-0000-4000-8000-000000000001"

// document signs a rules document whose rule set outside lessons blocks games.example; dnsFilter as given.
func document(t *testing.T, dnsFilter bool, mode string) *rules.Document {
	t.Helper()
	public, private, _ := ed25519.GenerateKey(rand.Reader)
	doc := map[string]any{
		"format": 1, "organizationId": "o-1", "deviceId": testDevice, "checksum": "c1",
		"issuedAt": "2026-12-28T03:00:00.000Z", "timeZone": "Asia/Tashkent", "outsideLessons": "set-1/2",
		"lessons": []any{}, "dnsFilter": dnsFilter,
		"ruleSets": map[string]any{"set-1/2": map[string]any{"name": "Breaks", "mode": mode,
			"domains": []string{"games.example"}, "pages": []string{}}},
	}
	data, _ := json.Marshal(doc)
	s := rules.Signed{Format: 1, KeyID: rules.KeyID(public), Checksum: "c1",
		Document:  base64.StdEncoding.EncodeToString(data),
		Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(private, data))}
	d, err := rules.Verify(s, rules.Single(public), testDevice)
	if err != nil {
		t.Fatal(err)
	}
	return d
}

type fakeSystem struct {
	takes, restores int
	fail            error
}

func (f *fakeSystem) Take([]string) ([]string, error) {
	f.takes++
	if f.fail != nil {
		return nil, f.fail
	}
	return []string{"192.0.2.53:53"}, nil
}
func (f *fakeSystem) Restore() error { f.restores++; return nil }

type nopCloser struct{ closed *int }

func (n nopCloser) Close() error { *n.closed++; return nil }

func newLoop(t *testing.T, doc **rules.Document, sys *fakeSystem) (*Loop, *time.Time, *int) {
	now := time.Date(2026, 12, 28, 12, 0, 0, 0, time.UTC)
	closed := 0
	l := &Loop{
		Current: func() *rules.Document { return *doc },
		System:  sys, Counts: LoadCounts(""), Log: slog.New(slog.NewTextHandler(io.Discard, nil)),
		Listen: func(*Filter, string) (closer, error) { return nopCloser{&closed}, nil },
		Now:    func() time.Time { return now },
	}
	l.filter = &Filter{Counts: l.Counts}
	return l, &now, &closed
}

func TestTheFilterRunsOnlyWhileTheRulesTurnItOn(t *testing.T) {
	var doc *rules.Document
	sys := &fakeSystem{}
	l, now, closed := newLoop(t, &doc, sys)
	ctx := context.Background()

	l.Step(ctx) // no rules yet: what a crash left behind is put back
	if l.Running() || sys.restores != 1 || sys.takes != 0 {
		t.Fatalf("running %v restores %d takes %d", l.Running(), sys.restores, sys.takes)
	}
	l.Step(ctx)
	if sys.restores != 1 {
		t.Error("restored once, not on every step")
	}

	doc = document(t, true, "block")
	l.Step(ctx)
	if !l.Running() || sys.takes != 1 {
		t.Fatalf("running %v takes %d", l.Running(), sys.takes)
	}
	if got := l.filter.plan.Load().Blocks("www.games.example"); got != "set-1" {
		t.Fatalf("plan blocks %q", got)
	}
	*now = now.Add(30 * time.Second)
	l.Step(ctx)
	*now = now.Add(31 * time.Second)
	l.Step(ctx)
	if sys.takes != 2 {
		t.Errorf("settings are checked again every minute: %d", sys.takes)
	}

	doc = document(t, true, "allow_only") // DNS cannot do "allow only": left to the browsers
	l.Step(ctx)
	if l.filter.plan.Load() != nil || !l.Running() {
		t.Error("allow only blocks nothing at DNS level")
	}

	doc = document(t, false, "block")
	l.Step(ctx)
	if l.Running() || sys.restores != 2 || *closed != 1 {
		t.Fatalf("turned off: running %v restores %d closed %d", l.Running(), sys.restores, *closed)
	}
}

func TestNoUpstreamLeavesTheComputersDNSAlone(t *testing.T) {
	doc := document(t, true, "block")
	sys := &fakeSystem{fail: errors.New("netsh refused")}
	l, _, _ := newLoop(t, &doc, sys)
	l.Step(context.Background())
	if l.Running() || sys.restores == 0 {
		t.Fatalf("running %v restores %d", l.Running(), sys.restores)
	}
}

func TestCountsAreSentAndSentAgainAfterAFailure(t *testing.T) {
	doc := document(t, true, "block")
	sys := &fakeSystem{}
	l, now, _ := newLoop(t, &doc, sys)
	var sent [][]Count
	fail := true
	l.Report = func(_ context.Context, c []Count) error {
		if fail {
			return errors.New("offline")
		}
		sent = append(sent, c)
		return nil
	}
	l.Counts.Record("set-1", "a.games.example", *now)
	l.Step(context.Background())
	fail = false
	*now = now.Add(30 * time.Second)
	l.Step(context.Background())
	if len(sent) != 0 {
		t.Fatal("a failed send is tried again after a minute, not at once")
	}
	*now = now.Add(31 * time.Second)
	l.Step(context.Background())
	if len(sent) != 1 || sent[0][0].Count != 1 {
		t.Fatalf("sent %+v", sent)
	}
}
