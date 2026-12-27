// Package settings applies the managed device settings of the signed rules (FR-POL-005, D-240): the firewall on and
// the screen-lock time. Before the first change of a setting its original value is kept on disk once; when no policy
// manages the setting any more, the original value is put back. A firewall change that is not followed by contact
// with the server within ConfirmWithin is reversed, because the change may have cut this computer off. A setting that
// failed for one version of the rules is not tried again until the rules change. The settings are read again every
// Recheck and put back when something changed them, at most MaxCorrections times in CorrectionWindow; after that the
// setting is reported as managed by another tool. Every result goes to the server (POST /agent/v1/policy-results).
package settings

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log/slog"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"sync"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/rules"
)

const (
	Firewall   = "firewall"
	ScreenLock = "screenLockMinutes"
	// Tick is how often the loop looks at the rules and the queue of results.
	Tick = 15 * time.Second
	// Recheck is how often an applied setting is read again.
	Recheck = 60 * time.Minute
	// ConfirmWithin is how long a firewall change waits for contact with the server before it is reversed.
	ConfirmWithin = 5 * time.Minute
	// MaxCorrections in CorrectionWindow; one more change by something else ends the management of that version.
	MaxCorrections   = 3
	CorrectionWindow = 24 * time.Hour
	// Reasons as the console shows them (D-153).
	ReasonRemote   = "failed: remote access would be blocked"
	ReasonReversed = "reversed: server not reachable"
	ReasonOther    = "failed: managed by another tool"
	stateFile      = "settings.json"
)

// Names are the managed settings in the order they are handled.
var Names = []string{Firewall, ScreenLock}

// ErrUnsupported means the system cannot manage the setting (reported as not_supported).
var ErrUnsupported = errors.New("settings: not supported on this system")

// System reads and writes the settings of this computer. A state is a text the same System writes back.
type System interface {
	// Desired is the state for the managed value.
	Desired(setting string, value json.RawMessage) (string, error)
	// Read gives the current state; ErrUnsupported where the system cannot manage it.
	Read(ctx context.Context, setting string) (string, error)
	// Write sets a state (the desired one or a kept original).
	Write(ctx context.Context, setting, state string) error
	// RemoteAccess names the remote-access services that run (a firewall change could cut them off).
	RemoteAccess(ctx context.Context) ([]string, error)
}

// Sender is the server (client.Client).
type Sender interface {
	SendPolicyResults(ctx context.Context, checksum string, results []client.PolicyResult) error
}

// Rules gives the verified rules and their checksum (apply.Loop.Current).
type Rules func() (*rules.Document, string)

// kept is what survives a restart.
type kept struct {
	// Original state per setting, kept before the first change.
	Originals map[string]string `json:"originals"`
	// Failed: the rules checksum per setting whose application failed; not tried again for those rules.
	Failed map[string]string `json:"failed"`
	// Corrections: when something else changed a setting and it was put back.
	Corrections map[string][]time.Time `json:"corrections"`
	// Confirm is the time by which the server must be reached after a firewall change; zero when none waits.
	Confirm time.Time `json:"confirm"`
}

// Loop applies the settings until its context ends.
type Loop struct {
	System System
	Sender Sender
	Rules  Rules
	Dir    string
	Log    *slog.Logger
	// Now and Wait are replaced in tests.
	Now  func() time.Time
	Wait func(ctx context.Context, d time.Duration) bool

	state   kept
	handled map[string]string    // the rules checksum each setting was last handled for
	checked map[string]time.Time // when each setting was last read
	mu      sync.Mutex
	queue   map[string]client.PolicyResult
	sum     string // checksum the queued results belong to
}

// Run loads the kept state, then applies and reports every Tick until ctx ends.
func (l *Loop) Run(ctx context.Context) {
	if l.Wait == nil {
		l.Wait = sleep
	}
	for ctx.Err() == nil {
		l.Step(ctx)
		if !l.Wait(ctx, Tick) {
			return
		}
	}
}

func (l *Loop) init() {
	if l.handled != nil {
		return
	}
	if l.Now == nil {
		l.Now = time.Now
	}
	l.handled, l.checked, l.queue = map[string]string{}, map[string]time.Time{}, map[string]client.PolicyResult{}
	data, err := os.ReadFile(filepath.Join(l.Dir, stateFile))
	if err == nil {
		if err := json.Unmarshal(data, &l.state); err != nil {
			l.Log.Warn("kept setting state unreadable; starting anew", "error", err)
		}
	}
	if l.state.Originals == nil {
		l.state.Originals = map[string]string{}
	}
	if l.state.Failed == nil {
		l.state.Failed = map[string]string{}
	}
	if l.state.Corrections == nil {
		l.state.Corrections = map[string][]time.Time{}
	}
}

func (l *Loop) save() {
	data, err := json.Marshal(l.state)
	if err == nil {
		path := filepath.Join(l.Dir, stateFile)
		if err = os.WriteFile(path+".tmp", data, 0o600); err == nil {
			err = os.Rename(path+".tmp", path)
		}
	}
	if err != nil {
		l.Log.Warn("setting state not kept on disk", "error", err)
	}
}

// Step is one turn: reverse an unconfirmed firewall change, apply, then send the results.
func (l *Loop) Step(ctx context.Context) {
	l.init()
	doc, checksum := l.Rules()
	if doc == nil || checksum == "" {
		return
	}
	now := l.Now()
	if !l.state.Confirm.IsZero() && now.After(l.state.Confirm) {
		l.reverse(ctx, doc, checksum)
	}
	for _, name := range Names {
		l.handle(ctx, doc, checksum, name, now)
	}
	l.send(ctx)
}

func (l *Loop) handle(ctx context.Context, doc *rules.Document, checksum, name string, now time.Time) {
	setting, managed := doc.Settings[name]
	if !managed {
		l.release(ctx, checksum, name)
		return
	}
	if l.state.Failed[name] == checksum {
		return // not again for the same rules
	}
	fresh := l.handled[name] != checksum
	if !fresh && now.Sub(l.checked[name]) < Recheck {
		return
	}
	l.checked[name] = now
	desired, err := l.System.Desired(name, setting.Value)
	if err != nil {
		l.fail(checksum, name, setting, "failed: "+err.Error())
		return
	}
	current, err := l.System.Read(ctx, name)
	if errors.Is(err, ErrUnsupported) {
		if fresh {
			l.handled[name] = checksum
			l.report(checksum, name, setting, "not_supported", "")
		}
		return
	}
	if err != nil {
		l.fail(checksum, name, setting, "failed: "+short(err))
		return
	}
	if current == desired {
		if fresh {
			l.handled[name] = checksum
			l.report(checksum, name, setting, "applied", "")
		}
		return
	}
	if !fresh {
		// Applied before, changed since: something else manages it.
		recent := slices.DeleteFunc(l.state.Corrections[name], func(t time.Time) bool {
			return now.Sub(t) >= CorrectionWindow
		})
		if len(recent) >= MaxCorrections {
			l.state.Corrections[name] = recent
			l.fail(checksum, name, setting, ReasonOther)
			return
		}
		l.state.Corrections[name] = append(recent, now)
		l.Log.Warn("setting changed by something else; put back", "setting", name, "was", current)
	}
	if name == Firewall {
		services, err := l.System.RemoteAccess(ctx)
		if err != nil {
			l.fail(checksum, name, setting, "failed: remote access not checked: "+short(err))
			return
		}
		if len(services) > 0 {
			l.fail(checksum, name, setting, ReasonRemote+" ("+strings.Join(services, ", ")+")")
			return
		}
	}
	if _, ok := l.state.Originals[name]; !ok {
		l.state.Originals[name] = current
	}
	if err := l.System.Write(ctx, name, desired); err != nil {
		l.fail(checksum, name, setting, "failed: "+short(err))
		return
	}
	if again, err := l.System.Read(ctx, name); err != nil || again != desired {
		l.fail(checksum, name, setting, "failed: the value did not stay")
		return
	}
	if name == Firewall {
		l.state.Confirm = now.Add(ConfirmWithin)
	}
	l.handled[name] = checksum
	l.save()
	l.Log.Info("setting applied", "setting", name, "state", desired)
	if fresh {
		l.report(checksum, name, setting, "applied", "") // a correction leaves the result as it was
	}
}

// release puts the original value back once no policy manages the setting.
func (l *Loop) release(ctx context.Context, checksum, name string) {
	original, ok := l.state.Originals[name]
	if !ok {
		return
	}
	if err := l.System.Write(ctx, name, original); err != nil {
		if l.handled[name] != "released" {
			l.Log.Warn("original setting not restored", "setting", name, "error", err)
		}
		l.handled[name] = "released"
		return
	}
	delete(l.state.Originals, name)
	delete(l.state.Failed, name)
	delete(l.state.Corrections, name)
	if name == Firewall {
		l.state.Confirm = time.Time{}
	}
	l.save()
	delete(l.handled, name)
	l.Log.Info("setting no longer managed; original restored", "setting", name)
	l.report(checksum, name, rules.Setting{}, "released", "")
}

// reverse puts the original firewall state back: the server was not reached after the change.
func (l *Loop) reverse(ctx context.Context, doc *rules.Document, checksum string) {
	l.state.Confirm = time.Time{}
	if original, ok := l.state.Originals[Firewall]; ok {
		if err := l.System.Write(ctx, Firewall, original); err != nil {
			l.Log.Error("firewall change not reversed", "error", err)
		}
	}
	l.Log.Warn("firewall change reversed: the server was not reached after it")
	l.fail(checksum, Firewall, doc.Settings[Firewall], ReasonReversed)
}

func (l *Loop) fail(checksum, name string, setting rules.Setting, reason string) {
	l.state.Failed[name] = checksum
	l.handled[name] = checksum
	l.save()
	l.Log.Warn("setting not applied", "setting", name, "reason", reason)
	l.report(checksum, name, setting, "failed", reason)
}

func (l *Loop) report(checksum, name string, setting rules.Setting, result, reason string) {
	r := client.PolicyResult{Setting: name, Result: result, Reason: cut(reason), Time: l.Now().UTC()}
	if len(setting.Sources) > 0 {
		id, version := setting.Sources[0].PolicyID, setting.Sources[0].Version
		r.PolicyID, r.PolicyVersion = &id, &version
	}
	l.mu.Lock()
	defer l.mu.Unlock()
	l.sum = checksum // the latest result of each setting goes with the rules handled now
	l.queue[name] = r
}

func (l *Loop) send(ctx context.Context) {
	l.mu.Lock()
	if len(l.queue) == 0 {
		l.mu.Unlock()
		return
	}
	results := make([]client.PolicyResult, 0, len(l.queue))
	for _, name := range Names {
		if r, ok := l.queue[name]; ok {
			results = append(results, r)
		}
	}
	sum := l.sum
	l.mu.Unlock()
	err := l.Sender.SendPolicyResults(ctx, sum, results)
	var e *client.Error
	if err != nil && !(errors.As(err, &e) && e.Status == 422) {
		if ctx.Err() == nil {
			l.Log.Warn("setting results not sent; tried again later", "error", err)
		}
		return
	}
	if err != nil {
		l.Log.Error("setting results refused", "error", err)
	}
	// The server was reached: a firewall change is confirmed.
	if err == nil && !l.state.Confirm.IsZero() {
		l.state.Confirm = time.Time{}
		l.save()
	}
	l.mu.Lock()
	defer l.mu.Unlock()
	for _, r := range results {
		if q, ok := l.queue[r.Setting]; ok && q.Time.Equal(r.Time) && q.Result == r.Result {
			delete(l.queue, r.Setting)
		}
	}
}

func short(err error) string {
	s := strings.Join(strings.Fields(err.Error()), " ")
	return s[:min(len(s), 200)]
}

func cut(reason string) string {
	if len(reason) <= 500 {
		return reason
	}
	return reason[:497] + "..."
}

func sleep(ctx context.Context, d time.Duration) bool {
	t := time.NewTimer(d)
	defer t.Stop()
	select {
	case <-ctx.Done():
		return false
	case <-t.C:
		return true
	}
}

// minutes reads the screen-lock value of the rules (whole minutes 1..60).
func minutes(value json.RawMessage) (int, error) {
	var m int
	if err := json.Unmarshal(value, &m); err != nil || m < 1 || m > 60 {
		return 0, fmt.Errorf("screen-lock time %s not understood", string(value))
	}
	return m, nil
}
