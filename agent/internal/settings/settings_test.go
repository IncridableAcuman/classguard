package settings

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"strings"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/rules"
)

type fakeSystem struct {
	state       map[string]string
	writes      []string
	remote      []string
	unsupported bool
	sticky      bool // writes do not stay
}

func (f *fakeSystem) Desired(setting string, value json.RawMessage) (string, error) {
	if setting == Firewall {
		return "on", nil
	}
	m, err := minutes(value)
	if err != nil {
		return "", err
	}
	return time.Duration(m * int(time.Minute)).String(), nil
}

func (f *fakeSystem) Read(_ context.Context, setting string) (string, error) {
	if f.unsupported {
		return "", ErrUnsupported
	}
	return f.state[setting], nil
}

func (f *fakeSystem) Write(_ context.Context, setting, state string) error {
	f.writes = append(f.writes, setting+"="+state)
	if !f.sticky {
		f.state[setting] = state
	}
	return nil
}

func (f *fakeSystem) RemoteAccess(context.Context) ([]string, error) {
	return f.remote, nil
}

type fakeSender struct {
	sent []client.PolicyResult
	sums []string
	err  error
}

func (f *fakeSender) SendPolicyResults(_ context.Context, sum string, results []client.PolicyResult) error {
	if f.err != nil {
		return f.err
	}
	f.sums = append(f.sums, sum)
	f.sent = append(f.sent, results...)
	return nil
}

func (f *fakeSender) results() string {
	var b []string
	for _, r := range f.sent {
		s := r.Setting + ":" + r.Result
		if r.Reason != "" {
			s += "(" + r.Reason + ")"
		}
		b = append(b, s)
	}
	f.sent = nil
	return strings.Join(b, " ")
}

func doc(settings map[string]rules.Setting) *rules.Document {
	return &rules.Document{Settings: settings}
}

func managed(firewall bool, lock int) map[string]rules.Setting {
	m := map[string]rules.Setting{}
	src := []rules.Source{{PolicyID: "p1", Name: "Lab", Version: 2}}
	if firewall {
		m[Firewall] = rules.Setting{Value: json.RawMessage("true"), Sources: src}
	}
	if lock > 0 {
		m[ScreenLock] = rules.Setting{Value: json.RawMessage(strings.TrimSpace(string(rune('0' + lock)))), Sources: src}
	}
	return m
}

type fixture struct {
	loop   *Loop
	sys    *fakeSystem
	sender *fakeSender
	now    time.Time
	doc    *rules.Document
	sum    string
}

func newFixture(t *testing.T) *fixture {
	f := &fixture{sys: &fakeSystem{state: map[string]string{Firewall: "Domain=False;Private=True;Public=True",
		ScreenLock: "absent"}}, sender: &fakeSender{}, now: time.Date(2026, 12, 27, 10, 0, 0, 0, time.UTC),
		sum: strings.Repeat("a", 64)}
	f.loop = &Loop{System: f.sys, Sender: f.sender, Dir: t.TempDir(),
		Log:   slog.New(slog.NewTextHandler(io.Discard, nil)),
		Rules: func() (*rules.Document, string) { return f.doc, f.sum }, Now: func() time.Time { return f.now }}
	return f
}

func (f *fixture) step() {
	f.loop.Step(context.Background())
}

func TestSettingsAreAppliedReportedAndTheOriginalIsRestored(t *testing.T) {
	f := newFixture(t)
	f.doc = doc(managed(true, 5))
	f.step()
	if got := f.sender.results(); got != "firewall:applied screenLockMinutes:applied" {
		t.Fatalf("results %q", got)
	}
	if f.sys.state[Firewall] != "on" || f.sys.state[ScreenLock] != "5m0s" {
		t.Fatalf("state %v", f.sys.state)
	}
	if f.sender.sums[0] != f.sum {
		t.Fatalf("checksum %v", f.sender.sums)
	}
	// Nothing again while nothing changed.
	f.now = f.now.Add(time.Minute)
	f.step()
	if got := f.sender.results(); got != "" || len(f.sys.writes) != 2 {
		t.Fatalf("again: %q %v", got, f.sys.writes)
	}
	// The firewall setting ends: the original state comes back.
	f.doc, f.sum = doc(managed(false, 5)), strings.Repeat("b", 64)
	f.step()
	if got := f.sender.results(); got != "firewall:released screenLockMinutes:applied" {
		t.Fatalf("released %q", got)
	}
	if f.sys.state[Firewall] != "Domain=False;Private=True;Public=True" {
		t.Fatalf("firewall %q", f.sys.state[Firewall])
	}
	// A new loop on the same folder restores the kept screen-lock original.
	g := &Loop{System: f.sys, Sender: f.sender, Dir: f.loop.Dir, Log: f.loop.Log, Now: f.loop.Now,
		Rules: func() (*rules.Document, string) { return doc(nil), strings.Repeat("c", 64) }}
	g.Step(context.Background())
	if f.sys.state[ScreenLock] != "absent" || f.sender.results() != "screenLockMinutes:released" {
		t.Fatalf("restored %v", f.sys.state)
	}
}

func TestTheFirewallIsNotTurnedOnWhileRemoteAccessRunsAndNotTriedAgain(t *testing.T) {
	f := newFixture(t)
	f.sys.remote = []string{"sshd"}
	f.doc = doc(managed(true, 0))
	f.step()
	if got := f.sender.results(); got != "firewall:failed("+ReasonRemote+" (sshd))" {
		t.Fatalf("results %q", got)
	}
	f.now = f.now.Add(2 * Recheck)
	f.step()
	if len(f.sys.writes) != 0 || f.sender.results() != "" {
		t.Fatalf("tried again: %v", f.sys.writes)
	}
	// New rules: tried again.
	f.sys.remote, f.sum = nil, strings.Repeat("d", 64)
	f.step()
	if got := f.sender.results(); got != "firewall:applied" {
		t.Fatalf("new rules %q", got)
	}
}

func TestAFirewallChangeWithoutContactIsReversed(t *testing.T) {
	f := newFixture(t)
	f.sender.err = errors.New("network down")
	f.doc = doc(managed(true, 0))
	f.step()
	if f.sys.state[Firewall] != "on" {
		t.Fatalf("not applied")
	}
	f.now = f.now.Add(ConfirmWithin + time.Second)
	f.step()
	if f.sys.state[Firewall] != "Domain=False;Private=True;Public=True" {
		t.Fatalf("not reversed: %q", f.sys.state[Firewall])
	}
	f.sender.err = nil
	f.step()
	if got := f.sender.results(); got != "firewall:failed("+ReasonReversed+")" {
		t.Fatalf("results %q", got)
	}
}

func TestAContactConfirmsTheFirewallChange(t *testing.T) {
	f := newFixture(t)
	f.doc = doc(managed(true, 0))
	f.step()
	f.now = f.now.Add(ConfirmWithin + time.Second)
	f.step()
	if f.sys.state[Firewall] != "on" {
		t.Fatalf("reversed although the server was reached")
	}
}

func TestChangesBySomethingElseArePutBackThreeTimesThenReported(t *testing.T) {
	f := newFixture(t)
	f.doc = doc(managed(false, 5))
	f.step()
	f.sender.results()
	for i := range MaxCorrections {
		f.sys.state[ScreenLock] = "absent"
		f.now = f.now.Add(Recheck)
		f.step()
		if f.sys.state[ScreenLock] != "5m0s" {
			t.Fatalf("correction %d not made", i+1)
		}
	}
	if got := f.sender.results(); got != "" {
		t.Fatalf("corrections reported %q", got)
	}
	f.sys.state[ScreenLock] = "absent"
	f.now = f.now.Add(Recheck)
	f.step()
	if got := f.sender.results(); got != "screenLockMinutes:failed("+ReasonOther+")" {
		t.Fatalf("results %q", got)
	}
}

func TestUnsupportedAndNonStickyValues(t *testing.T) {
	f := newFixture(t)
	f.sys.unsupported = true
	f.doc = doc(managed(true, 5))
	f.step()
	if got := f.sender.results(); got != "firewall:not_supported screenLockMinutes:not_supported" {
		t.Fatalf("results %q", got)
	}
	g := newFixture(t)
	g.sys.sticky = true
	g.doc = doc(managed(false, 5))
	g.step()
	if got := g.sender.results(); got != "screenLockMinutes:failed(failed: the value did not stay)" {
		t.Fatalf("results %q", got)
	}
}

func TestAResultNamesTheFirstSourcePolicy(t *testing.T) {
	f := newFixture(t)
	f.doc = doc(managed(true, 0))
	f.step()
	f.loop.mu.Lock()
	defer f.loop.mu.Unlock()
	if len(f.sender.sent) != 1 || *f.sender.sent[0].PolicyID != "p1" || *f.sender.sent[0].PolicyVersion != 2 {
		t.Fatalf("sent %+v", f.sender.sent)
	}
}
