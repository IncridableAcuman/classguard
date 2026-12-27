// Package screenlock covers the screen of the computer on a signed task from the console (map 11, D-280): a
// full-screen notice on top of every window, with the keyboard blocked, until the console unlocks it or the signed
// number of minutes ends. It is not the system lock: nobody's password opens it, and it never stays longer than the
// console asked. The lock is kept in the state directory, so it comes back after a restart of the agent or of the
// computer and after another person signs in, until its time ends.
package screenlock

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log/slog"
	"os"
	"path/filepath"
	"sync"
	"time"
	"unicode/utf8"
)

const (
	// MaxMinutes is the longest lock one task may ask for; MaxMessage the longest notice in characters.
	MaxMinutes = 240
	MaxMessage = 200
	file       = "screenlock.json"
	check      = 3 * time.Second
)

// ErrUnsupported is the answer on systems without an overlay.
var ErrUnsupported = errors.New("screen lock is not supported on this system")

// State is a lock in force.
type State struct {
	Until   time.Time `json:"until"`
	Message string    `json:"message"`
}

// Overlay is a shown notice; Done is closed when it ended on its own.
type Overlay interface {
	Done() <-chan struct{}
	Close()
}

// Manager keeps the lock and its overlay.
type Manager struct {
	Dir string
	// Show starts the overlay in the session of the signed-in user; nil means not supported on this system.
	Show func(ctx context.Context, s State) (Overlay, error)
	Log  *slog.Logger
	Now  func() time.Time

	mu      sync.Mutex
	state   *State
	loaded  bool
	changed chan struct{}
}

func (m *Manager) now() time.Time {
	if m.Now != nil {
		return m.Now()
	}
	return time.Now()
}

func (m *Manager) signal() {
	if m.changed == nil {
		m.changed = make(chan struct{}, 1)
	}
	select {
	case m.changed <- struct{}{}:
	default:
	}
}

// load reads the kept lock once; the caller holds mu.
func (m *Manager) load() {
	if m.loaded {
		return
	}
	m.loaded = true
	data, err := os.ReadFile(filepath.Join(m.Dir, file))
	if err != nil {
		return
	}
	var s State
	if json.Unmarshal(data, &s) == nil && !s.Until.IsZero() {
		m.state = &s
	}
}

func (m *Manager) save() error {
	path := filepath.Join(m.Dir, file)
	if m.state == nil {
		if err := os.Remove(path); err != nil && !errors.Is(err, os.ErrNotExist) {
			return err
		}
		return nil
	}
	data, err := json.Marshal(m.state)
	if err != nil {
		return err
	}
	if err := os.WriteFile(path+".new", data, 0o600); err != nil {
		return err
	}
	return os.Rename(path+".new", path)
}

// Lock covers the screen for the given minutes with the notice (empty: the standard one). The text is the result.
func (m *Manager) Lock(minutes int, message string) (string, error) {
	if m.Show == nil {
		return "", ErrUnsupported
	}
	if minutes < 1 || minutes > MaxMinutes {
		return "", fmt.Errorf("refused: lock minutes must be 1 to %d", MaxMinutes)
	}
	if !utf8.ValidString(message) || utf8.RuneCountInString(message) > MaxMessage {
		return "", errors.New("refused: the notice is too long")
	}
	m.mu.Lock()
	defer m.mu.Unlock()
	m.load()
	until := m.now().Add(time.Duration(minutes) * time.Minute).Truncate(time.Second)
	m.state = &State{Until: until, Message: message}
	if err := m.save(); err != nil {
		m.state = nil
		return "", fmt.Errorf("screen lock not kept: %w", err)
	}
	m.signal()
	return fmt.Sprintf("screen locked for %d minutes", minutes), nil
}

// Unlock ends the lock at once.
func (m *Manager) Unlock() (string, error) {
	if m.Show == nil {
		return "", ErrUnsupported
	}
	m.mu.Lock()
	defer m.mu.Unlock()
	m.load()
	was := m.state != nil && m.now().Before(m.state.Until)
	m.state = nil
	if err := m.save(); err != nil {
		return "", fmt.Errorf("screen lock not removed: %w", err)
	}
	m.signal()
	if !was {
		return "the screen was not locked", nil
	}
	return "screen unlocked", nil
}

// Current is the lock in force, or nil; an ended lock is forgotten.
func (m *Manager) Current() *State {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.load()
	if m.state != nil && !m.now().Before(m.state.Until) {
		m.state = nil
		_ = m.save()
	}
	if m.state == nil {
		return nil
	}
	s := *m.state
	return &s
}

func (m *Manager) wakeup() <-chan struct{} {
	m.mu.Lock()
	defer m.mu.Unlock()
	if m.changed == nil {
		m.changed = make(chan struct{}, 1)
	}
	return m.changed
}

// Run shows the overlay while a lock is in force, again after it ended on its own (a new sign-in, a crash), and
// ends it when the lock ends, until ctx ends.
func (m *Manager) Run(ctx context.Context) {
	if m.Show == nil {
		return
	}
	var shown Overlay
	var showing State
	lastErr := ""
	stop := func() {
		if shown != nil {
			shown.Close()
			shown = nil
		}
	}
	defer stop()
	tick := time.NewTicker(check)
	defer tick.Stop()
	for {
		cur := m.Current()
		if shown != nil {
			select {
			case <-shown.Done():
				shown = nil
			default:
			}
		}
		if cur == nil || (shown != nil && showing != *cur) {
			stop()
		}
		if cur != nil && shown == nil {
			o, err := m.Show(ctx, *cur)
			if err != nil {
				if err.Error() != lastErr && m.Log != nil {
					m.Log.Info("screen lock notice not shown yet", "reason", err)
				}
				lastErr = err.Error()
			} else {
				shown, showing, lastErr = o, *cur, ""
			}
		}
		select {
		case <-ctx.Done():
			return
		case <-m.wakeup():
		case <-tick.C:
		}
	}
}
