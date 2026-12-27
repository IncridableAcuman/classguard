// Package apply keeps the browsers of this computer in line with its signed rules (classroom track C-5b): it fetches
// the rules about every 2 minutes (304 while unchanged), keeps the last verified document so the timetable goes on
// working without the server, evaluates it every few seconds by the computer's clock, writes the browser policies
// when the active rule set changes (and checks them again every minute), and while a rule set is active stops other
// browsers (D-172). Firefox reads its policies only when it starts, so it is closed when its policies change.
package apply

import (
	"context"
	"errors"
	"log/slog"
	"math/rand/v2"
	"os"
	"slices"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/enforce"
	"uz.classguard/agent/internal/rules"
)

const (
	// FetchInterval is the rhythm of GET /agent/v1/rules, varied by ±10 %.
	FetchInterval = 2 * time.Minute
	// Tick is how often the timetable is evaluated and other browsers are looked for.
	Tick = 5 * time.Second
	// Recheck is how often the policies are compared with the registry while nothing changes.
	Recheck = time.Minute
	// MinRefetch is the shortest time between two fetches asked for by the heartbeat (policyChanged).
	MinRefetch = 20 * time.Second
	// MaxEvents waiting for the next heartbeat; older ones are dropped.
	MaxEvents = 10
)

// Fetcher asks the server for the rules (client.Client).
type Fetcher interface {
	// keyIDs are the rules keys this installation trusts (D-249).
	Rules(ctx context.Context, known string, keyIDs ...string) (client.SignedRules, bool, error)
}

// Loop applies the rules until its context ends.
type Loop struct {
	Fetcher Fetcher
	System  enforce.System
	Dir     string
	Device  string
	Key     rules.Keys
	Log     *slog.Logger
	// Hold, when set and true, keeps the rules applied now: a new version on trial applies no changed rules
	// (FR-AGENT-008/4).
	Hold func() bool
	// Now and Wait are replaced in tests.
	Now  func() time.Time
	Wait func(ctx context.Context, d time.Duration) bool

	signed     rules.Signed
	doc        *rules.Document
	nextFetch  time.Time
	applied    string // key of the plan written last ("-" for none); "" before the first write
	appliedAt  time.Time
	refusedLog time.Time
	checksum   atomic.Value // string: the checksum of the rules written to the browsers
	refresh    atomic.Bool  // the heartbeat said policyChanged
	lastFetch  time.Time
	failing    bool        // the last policy write failed (one event per failure, not per try)
	failingNow atomic.Bool // failing, read by the metrics

	mu     sync.Mutex
	events []client.Event

	current sync.Mutex // guards shared, the verified rules for other parts (device settings, D-240)
	shared  struct {
		doc      *rules.Document
		checksum string
	}
}

// Current gives the verified rules and their checksum, or nil before any (the device settings read them, D-240).
func (l *Loop) Current() (*rules.Document, string) {
	l.current.Lock()
	defer l.current.Unlock()
	return l.shared.doc, l.shared.checksum
}

func (l *Loop) share() {
	l.current.Lock()
	defer l.current.Unlock()
	l.shared.doc, l.shared.checksum = l.doc, l.signed.Checksum
}

// Refresh asks for the rules at the next step (the heartbeat answered policyChanged), at most every MinRefetch.
func (l *Loop) Refresh() {
	l.refresh.Store(true)
}

// TakeEvents returns the events since the last call, for the next heartbeat.
func (l *Loop) TakeEvents() []client.Event {
	l.mu.Lock()
	defer l.mu.Unlock()
	out := l.events
	l.events = nil
	return out
}

func (l *Loop) event(e client.Event) {
	l.mu.Lock()
	defer l.mu.Unlock()
	l.events = append(l.events, e)
	if len(l.events) > MaxEvents {
		l.events = l.events[len(l.events)-MaxEvents:]
	}
}

// Checksum is the checksum of the rules applied now, or "" before any (reported in the heartbeat).
func (l *Loop) Checksum() string {
	s, _ := l.checksum.Load().(string)
	return s
}

// Failing says whether the last write of the browser policies failed (sent with the metrics, D-207).
func (l *Loop) Failing() bool {
	return l.failingNow.Load()
}

// Run loads the kept rules, then fetches, evaluates and applies until ctx ends.
func (l *Loop) Run(ctx context.Context) {
	if l.Now == nil {
		l.Now = time.Now
	}
	if l.Wait == nil {
		l.Wait = sleep
	}
	if s, d, err := rules.Load(l.Dir, l.Key, l.Device); err == nil {
		l.signed, l.doc = s, d
		l.share()
		l.Log.Info("rules loaded", "checksum", short(s.Checksum), "issuedAt", d.IssuedAt)
	} else if !errors.Is(err, os.ErrNotExist) {
		l.Log.Warn("kept rules refused", "error", err)
	}
	for ctx.Err() == nil {
		l.Step(ctx)
		if !l.Wait(ctx, Tick) {
			return
		}
	}
}

// Step is one turn of the loop.
func (l *Loop) Step(ctx context.Context) {
	now := l.Now()
	asked := l.refresh.Load() && now.Sub(l.lastFetch) >= MinRefetch
	if !now.Before(l.nextFetch) || asked {
		l.refresh.Store(false)
		l.lastFetch = now
		l.fetch(ctx)
		l.nextFetch = now.Add(time.Duration(float64(FetchInterval) * (0.9 + 0.2*rand.Float64())))
	}
	if l.doc == nil {
		return // nothing verified yet: the browsers are left as they are
	}
	active := l.doc.At(now)
	key := "-"
	var plan *enforce.Plan
	if active.Set != nil {
		key = active.Key
		plan = &enforce.Plan{Mode: active.Set.Mode, Domains: active.Set.Domains, Pages: active.Set.Pages}
	}
	if key != l.applied || now.Sub(l.appliedAt) >= Recheck {
		changed, err := l.System.Apply(enforce.Build(plan))
		if err != nil {
			l.Log.Error("browser policies not applied", "error", err)
			if !l.failing && !errors.Is(err, enforce.ErrUnsupported) {
				l.event(client.Event{Type: "policies_failed"})
			}
			l.failing = true
			l.failingNow.Store(true)
		} else {
			l.failing = false
			l.failingNow.Store(false)
			if key != l.applied {
				l.Log.Info("rules applied", "ruleSet", key, "until", active.Until)
			}
			l.applied, l.appliedAt = key, now
			l.checksum.Store(l.signed.Checksum)
		}
		if slices.Contains(changed, enforce.Firefox) {
			l.stop("firefox policies changed", func(name, _ string) bool { return strings.EqualFold(name, "firefox.exe") })
		}
	}
	if plan != nil {
		if stopped := l.stop("other browser while rules are active", enforce.IsOtherBrowser); len(stopped) > 0 {
			names := []string{}
			for _, s := range stopped {
				if !slices.Contains(names, s) && len(names) < 10 {
					names = append(names, s)
				}
			}
			l.event(client.Event{Type: "browsers_stopped", Processes: names})
		}
	}
}

func (l *Loop) stop(reason string, selected func(name, path string) bool) []string {
	stopped, err := l.System.Stop(selected)
	if len(stopped) > 0 {
		l.Log.Info("browser stopped", "reason", reason, "processes", stopped)
	}
	if err != nil {
		l.Log.Warn("browser not stopped", "reason", reason, "error", err)
	}
	return stopped
}

func (l *Loop) fetch(ctx context.Context) {
	if l.Hold != nil && l.Hold() {
		return
	}
	answer, changed, err := l.Fetcher.Rules(ctx, l.signed.Checksum, l.Key.IDs()...)
	if err != nil {
		var e *client.Error
		if errors.As(err, &e) && e.Code == "rules_unavailable" {
			if l.Now().Sub(l.refusedLog) > time.Hour {
				l.Log.Warn("server signs no rules yet")
				l.refusedLog = l.Now()
			}
			return
		}
		if ctx.Err() == nil {
			l.Log.Warn("rules not fetched; the kept rules go on", "error", err)
		}
		return
	}
	if !changed {
		return
	}
	s := rules.Signed(answer)
	d, err := rules.Verify(s, l.Key, l.Device)
	if err != nil {
		l.Log.Error("rules refused", "error", err, "keyId", s.KeyID)
		l.event(client.Event{Type: "rules_refused", Reason: rules.Reason(err)})
		return
	}
	if l.doc != nil && d.IssuedAt.Before(l.doc.IssuedAt) {
		l.Log.Error("rules refused: older than the rules applied", "issuedAt", d.IssuedAt, "applied", l.doc.IssuedAt)
		l.event(client.Event{Type: "rules_refused", Reason: "older"})
		return
	}
	if err := rules.Save(l.Dir, s); err != nil {
		l.Log.Warn("rules not kept on disk", "error", err)
	}
	// Map 7.17 (D-249): learn an announced next key, or make the next key current once it signs.
	before := l.Key.IDs()
	if keys, err := l.Key.Settle(l.Dir, s, d); err != nil {
		l.Log.Warn("rules key change not kept", "error", err)
	} else {
		l.Key = keys
		if after := keys.IDs(); strings.Join(after, ",") != strings.Join(before, ",") {
			l.Log.Info("rules keys changed", "keys", strings.Join(after, ","))
		}
	}
	l.signed, l.doc = s, d
	l.share()
	l.Log.Info("new rules", "checksum", short(s.Checksum), "room", roomName(d))
}

func roomName(d *rules.Document) string {
	if d.Room == nil {
		return ""
	}
	return d.Room.Name
}

func short(checksum string) string {
	return checksum[:min(12, len(checksum))]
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
