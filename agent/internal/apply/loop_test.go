package apply

import (
	"context"
	"crypto/ed25519"
	"crypto/rand"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"slices"
	"strings"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/enforce"
	"uz.classguard/agent/internal/rules"
)

const device = "6f1c2d3e-0000-4000-8000-000000000001"

type fetcher struct {
	answer  client.SignedRules
	err     error
	calls   int
	lastTag string
}

func (f *fetcher) Rules(_ context.Context, known string, _ ...string) (client.SignedRules, bool, error) {
	f.calls++
	f.lastTag = known
	if f.err != nil {
		return client.SignedRules{}, false, f.err
	}
	if known == f.answer.Checksum {
		return client.SignedRules{}, false, nil
	}
	return f.answer, true, nil
}

type system struct {
	applied []enforce.Policy
	changed []enforce.Browser
	running []string
	stopped []string
}

func (s *system) Apply(p enforce.Policy) ([]enforce.Browser, error) {
	s.applied = append(s.applied, p)
	c := s.changed
	s.changed = nil
	return c, nil
}

func (s *system) Stop(selected func(name, path string) bool) ([]string, error) {
	var out, left []string
	for _, name := range s.running {
		if selected(name, "") {
			out = append(out, name)
		} else {
			left = append(left, name)
		}
	}
	s.running = left
	s.stopped = append(s.stopped, out...)
	return out, nil
}

func signed(t *testing.T, key ed25519.PrivateKey, checksum, issued string, lessons []any) client.SignedRules {
	doc := map[string]any{"format": 1, "organizationId": "o", "deviceId": device, "checksum": checksum, "issuedAt": issued,
		"room": map[string]any{"id": "r", "name": "Room 21"}, "timeZone": "Asia/Tashkent", "outsideLessons": nil,
		"lessons": lessons, "ruleSets": map[string]any{
			"s-1/1": map[string]any{"name": "Lessons", "mode": "block", "domains": []string{"games.example"}, "pages": []string{}}}}
	data, _ := json.Marshal(doc)
	return client.SignedRules{Format: 1, KeyID: "k", Checksum: checksum, Document: base64.StdEncoding.EncodeToString(data),
		Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(key, data))}
}

var monday = []any{map[string]any{"weekday": 1, "start": "08:30", "end": "09:15", "ruleSet": "s-1/1"}}

func setup(t *testing.T) (*Loop, *fetcher, *system, ed25519.PrivateKey, *time.Time) {
	public, private, _ := ed25519.GenerateKey(rand.Reader)
	tashkent, _ := time.LoadLocation("Asia/Tashkent")
	now := time.Date(2026, 12, 28, 8, 0, 0, 0, tashkent) // Monday
	f := &fetcher{answer: signed(t, private, "c1", "2026-12-28T02:00:00Z", monday)}
	s := &system{}
	l := &Loop{Fetcher: f, System: s, Dir: t.TempDir(), Device: device, Key: rules.Single(public),
		Log: slog.New(slog.NewTextHandler(io.Discard, nil)), Now: func() time.Time { return now }}
	return l, f, s, private, &now
}

func blocked(p enforce.Policy) []string {
	return p.Lists[0].Values // Chrome URLBlocklist
}

func TestTheLessonRuleSetIsAppliedOnTimeAndOtherBrowsersStopOnlyThen(t *testing.T) {
	l, f, s, _, now := setup(t)
	s.running = []string{"opera.exe", "chrome.exe"}
	l.Step(context.Background())
	if f.calls != 1 || len(s.applied) != 1 || blocked(s.applied[0]) != nil {
		t.Fatalf("before the lesson: calls %d, applied %v", f.calls, s.applied)
	}
	if len(s.stopped) != 0 {
		t.Fatalf("stopped %v outside rules", s.stopped)
	}
	*now = now.Add(35 * time.Minute) // 08:35, the lesson runs
	l.Step(context.Background())
	if len(s.applied) != 2 || !slices.Equal(blocked(s.applied[1]), []string{"games.example"}) {
		t.Fatalf("lesson not applied: %v", s.applied)
	}
	if l.Checksum() != "c1" {
		t.Fatalf("applied checksum %q", l.Checksum())
	}
	if !slices.Equal(s.stopped, []string{"opera.exe"}) || !slices.Equal(s.running, []string{"chrome.exe"}) {
		t.Fatalf("stopped %v running %v", s.stopped, s.running)
	}
	*now = now.Add(5 * time.Second)
	l.Step(context.Background())
	if len(s.applied) != 2 {
		t.Fatal("unchanged plan written again before the recheck")
	}
	*now = now.Add(Recheck)
	l.Step(context.Background())
	if len(s.applied) != 3 {
		t.Fatal("no recheck after a minute")
	}
	calls := f.calls
	*now = now.Add(FetchInterval + FetchInterval/5)
	l.Step(context.Background())
	if f.calls != calls+1 || f.lastTag != "c1" {
		t.Fatalf("next fetch: %d %q", f.calls, f.lastTag)
	}
	*now = now.Add(40 * time.Minute) // after 09:15
	l.Step(context.Background())
	if blocked(s.applied[len(s.applied)-1]) != nil {
		t.Fatal("rules not removed after the lesson")
	}
}

func TestRulesGoOnWithoutTheServerAndAfterARestart(t *testing.T) {
	l, f, s, _, now := setup(t)
	l.Step(context.Background())
	f.err = errors.New("network down")
	*now = now.Add(40 * time.Minute)
	l.Step(context.Background())
	if !slices.Equal(blocked(s.applied[len(s.applied)-1]), []string{"games.example"}) {
		t.Fatal("kept rules not applied while offline")
	}
	again := &Loop{Fetcher: f, System: &system{}, Dir: l.Dir, Device: device, Key: l.Key, Log: l.Log, Now: l.Now,
		Wait: func(context.Context, time.Duration) bool { return false }}
	again.Run(context.Background())
	got := again.System.(*system).applied
	if len(got) != 1 || !slices.Equal(blocked(got[0]), []string{"games.example"}) {
		t.Fatalf("after restart without server: %v", got)
	}
}

func TestForgedOlderOrForeignRulesAreRefused(t *testing.T) {
	l, f, s, private, now := setup(t)
	l.Step(context.Background())
	_, other, _ := ed25519.GenerateKey(rand.Reader)
	for name, answer := range map[string]client.SignedRules{
		"other key": signed(t, other, "c2", "2026-12-28T03:00:00Z", nil),
		"older":     signed(t, private, "c3", "2026-12-28T01:00:00Z", nil),
	} {
		f.answer = answer
		*now = now.Add(FetchInterval * 2)
		l.Step(context.Background())
		if l.signed.Checksum != "c1" {
			t.Fatalf("%s: rules replaced", name)
		}
	}
	f.answer = signed(t, private, "c4", "2026-12-28T04:00:00Z", nil)
	*now = now.Add(FetchInterval * 2)
	l.Step(context.Background())
	if l.signed.Checksum != "c4" {
		t.Fatal("newer rules not taken")
	}
	_ = s
}

func TestFirefoxIsClosedWhenItsPoliciesChange(t *testing.T) {
	l, _, s, _, now := setup(t)
	s.running = []string{"firefox.exe", "FIREFOX.EXE", "chrome.exe"}
	*now = now.Add(35 * time.Minute)
	s.changed = []enforce.Browser{enforce.Chrome, enforce.Firefox}
	l.Step(context.Background())
	if len(s.stopped) != 2 || !strings.EqualFold(s.stopped[0], "firefox.exe") {
		t.Fatalf("stopped %v", s.stopped)
	}
}

func TestNothingIsWrittenBeforeTheFirstVerifiedRules(t *testing.T) {
	l, f, s, _, _ := setup(t)
	f.err = &client.Error{Status: 503, Code: "rules_unavailable"}
	l.Step(context.Background())
	if len(s.applied) != 0 {
		t.Fatal("policies written without rules")
	}
}

func TestEventsAreKeptForTheHeartbeat(t *testing.T) {
	l, f, s, private, now := setup(t)
	s.running = []string{"opera.exe", "opera.exe", "brave.exe"}
	*now = now.Add(35 * time.Minute) // in the lesson
	l.Step(context.Background())
	events := l.TakeEvents()
	if len(events) != 1 || events[0].Type != "browsers_stopped" || !slices.Equal(events[0].Processes, []string{"opera.exe", "brave.exe"}) {
		t.Fatalf("events %+v", events)
	}
	if len(l.TakeEvents()) != 0 {
		t.Fatal("events not cleared")
	}
	_, other, _ := ed25519.GenerateKey(rand.Reader)
	f.answer = signed(t, other, "c2", "2026-12-28T03:00:00Z", nil)
	l.Refresh()
	*now = now.Add(MinRefetch)
	l.Step(context.Background())
	f.answer = signed(t, private, "c3", "2026-12-28T01:00:00Z", nil)
	l.Refresh()
	*now = now.Add(MinRefetch)
	l.Step(context.Background())
	got := l.TakeEvents()
	if len(got) != 2 || got[0].Reason != "signature" || got[1].Reason != "older" {
		t.Fatalf("refusals %+v", got)
	}
	for i := 0; i < MaxEvents+5; i++ {
		l.event(client.Event{Type: "policies_failed"})
	}
	if n := len(l.TakeEvents()); n != MaxEvents {
		t.Fatalf("kept %d events", n)
	}
}

func TestRefreshFetchesAtOnceButNotTooOften(t *testing.T) {
	l, f, _, _, now := setup(t)
	l.Step(context.Background())
	calls := f.calls
	l.Refresh()
	*now = now.Add(5 * time.Second)
	l.Step(context.Background())
	if f.calls != calls {
		t.Fatal("refetched within MinRefetch")
	}
	*now = now.Add(MinRefetch)
	l.Step(context.Background())
	if f.calls != calls+1 {
		t.Fatalf("refresh did not fetch: %d", f.calls)
	}
	*now = now.Add(MinRefetch)
	l.Step(context.Background())
	if f.calls != calls+1 {
		t.Fatal("fetched again without a new refresh")
	}
}

type failing struct{ system }

func (f *failing) Apply(enforce.Policy) ([]enforce.Browser, error) {
	return nil, errors.New("access denied")
}

func TestAFailedPolicyWriteIsOneEventUntilItWorksAgain(t *testing.T) {
	l, _, _, _, now := setup(t)
	l.System = &failing{}
	for i := 0; i < 3; i++ {
		l.Step(context.Background())
		*now = now.Add(Recheck)
	}
	if got := l.TakeEvents(); len(got) != 1 || got[0].Type != "policies_failed" {
		t.Fatalf("events %+v", got)
	}
}
