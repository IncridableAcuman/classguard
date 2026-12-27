package apps

import (
	"crypto/ed25519"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"slices"
	"testing"
	"time"

	"uz.classguard/agent/internal/rules"
)

type fakeSystem struct {
	list      []Process
	stopped   []int
	allowOnly bool
	refuse    map[int]bool
}

func (f *fakeSystem) Processes() ([]Process, error) { return f.list, nil }
func (f *fakeSystem) Stop(pid int) error {
	if f.refuse[pid] {
		return errors.New("access denied")
	}
	f.stopped = append(f.stopped, pid)
	return nil
}
func (f *fakeSystem) AllowOnly() bool { return f.allowOnly }
func (f *fakeSystem) Protected(path string) bool {
	return len(path) > 11 && path[:11] == `C:\Windows\`
}

var (
	steam    = Process{PID: 1, Name: "Steam.exe", Path: `C:\Program Files (x86)\Steam\Steam.exe`, User: true}
	roblox   = Process{PID: 2, Name: "RobloxPlayerBeta.exe", Path: `D:\Games\Roblox\RobloxPlayerBeta.exe`, User: true}
	word     = Process{PID: 3, Name: "WINWORD.EXE", Path: `C:\Program Files\Microsoft Office\WINWORD.EXE`, User: true}
	explorer = Process{PID: 4, Name: "explorer.exe", Path: `C:\Windows\explorer.exe`, User: true}
	service  = Process{PID: 5, Name: "steam.exe", Path: `C:\Program Files (x86)\Steam\steam.exe`, User: false}
	unknown  = Process{PID: 6, Name: "secret.exe", Path: "", User: true}
)

func TestBlockStopsListedNamesAndFoldersInTheUserSessionOnly(t *testing.T) {
	sys := &fakeSystem{allowOnly: true}
	r := Rule{Mode: "block", Entries: []string{"steam.exe", `d:\games\`}}
	for _, c := range []struct {
		p    Process
		stop bool
	}{{steam, true}, {roblox, true}, {word, false}, {explorer, false}, {service, false}, {unknown, false}} {
		if got := Decide(r, c.p, sys); got != c.stop {
			t.Errorf("%s: stop %v, want %v", c.p.Name, got, c.stop)
		}
	}
	if Decide(Rule{}, steam, sys) || Decide(Rule{Mode: "off", Entries: []string{"steam.exe"}}, steam, sys) {
		t.Fatal("no rule stops nothing")
	}
}

func TestAllowOnlyKeepsListedAndSystemProgramsAndNeverGuesses(t *testing.T) {
	sys := &fakeSystem{allowOnly: true}
	r := Rule{Mode: "allow_only", Entries: []string{"winword.exe"}}
	for _, c := range []struct {
		p    Process
		stop bool
	}{{steam, true}, {roblox, true}, {word, false}, {explorer, false}, {service, false}, {unknown, false}} {
		if got := Decide(r, c.p, sys); got != c.stop {
			t.Errorf("%s: stop %v, want %v", c.p.Name, got, c.stop)
		}
	}
	sys.allowOnly = false
	if Decide(r, steam, sys) {
		t.Fatal("allow only must not be enforced where it is not supported")
	}
}

// document signs and verifies a rules document whose outside-lessons set has the program rule.
func document(t *testing.T, set map[string]any) *rules.Document {
	t.Helper()
	pub, priv, _ := ed25519.GenerateKey(nil)
	data, _ := json.Marshal(map[string]any{"format": rules.Format, "deviceId": "d-1", "checksum": "c",
		"timeZone": "UTC", "outsideLessons": "s/1", "lessons": []any{}, "ruleSets": map[string]any{"s/1": set}})
	doc, err := rules.Verify(rules.Signed{Document: base64.StdEncoding.EncodeToString(data),
		Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(priv, data)), Checksum: "c"},
		rules.Single(pub), "d-1")
	if err != nil {
		t.Fatal(err)
	}
	return doc
}

func TestTheLoopStopsWhatTheSignedRulesForbid(t *testing.T) {
	doc := document(t, map[string]any{"name": "No games", "mode": "block", "domains": []string{}, "pages": []string{},
		"appMode": "block", "apps": []string{"steam.exe", `d:\games\`}})
	sys := &fakeSystem{list: []Process{steam, roblox, word, service}, refuse: map[int]bool{2: true}, allowOnly: true}
	l := &Loop{Current: func() (*rules.Document, string) { return doc, "c" }, System: sys,
		Log: slog.New(slog.NewTextHandler(io.Discard, nil))}
	got := l.Once()
	if !slices.Equal(got, []string{"Steam.exe"}) || !slices.Equal(sys.stopped, []int{1}) {
		t.Fatalf("stopped %v %v", got, sys.stopped)
	}

	// A set without program rules and no rules at all stop nothing.
	plain := document(t, map[string]any{"name": "Sites", "mode": "block", "domains": []string{"games.example"},
		"pages": []string{}})
	sys.stopped = nil
	l.Current = func() (*rules.Document, string) { return plain, "c" }
	l.Once()
	l.Current = func() (*rules.Document, string) { return nil, "" }
	l.Once()
	if len(sys.stopped) != 0 {
		t.Fatalf("stopped %v", sys.stopped)
	}

	// Allow only where it is not supported: nothing is stopped.
	only := document(t, map[string]any{"name": "Exam", "mode": "block", "domains": []string{}, "pages": []string{},
		"appMode": "allow_only", "apps": []string{"winword.exe"}})
	sys.allowOnly = false
	l.Current = func() (*rules.Document, string) { return only, "c" }
	l.Once()
	if len(sys.stopped) != 0 {
		t.Fatalf("stopped %v", sys.stopped)
	}
	sys.allowOnly = true
	l.Now = func() time.Time { return time.Date(2026, 12, 28, 10, 0, 0, 0, time.UTC) }
	l.Once()
	if !slices.Equal(sys.stopped, []int{1}) {
		t.Fatalf("allow only stopped %v", sys.stopped)
	}
}
