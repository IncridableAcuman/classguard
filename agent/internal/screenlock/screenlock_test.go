package screenlock

import (
	"context"
	"errors"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

type fakeOverlay struct {
	done   chan struct{}
	closed atomic.Bool
}

func (f *fakeOverlay) Done() <-chan struct{} { return f.done }
func (f *fakeOverlay) Close()                { f.closed.Store(true) }

func TestLockKeptAndEnds(t *testing.T) {
	dir := t.TempDir()
	now := time.Date(2026, 12, 27, 10, 0, 0, 0, time.UTC)
	show := func(context.Context, State) (Overlay, error) { return &fakeOverlay{done: make(chan struct{})}, nil }
	m := &Manager{Dir: dir, Show: show, Now: func() time.Time { return now }}
	if _, err := m.Lock(0, ""); err == nil {
		t.Fatal("0 minutes accepted")
	}
	if _, err := m.Lock(241, ""); err == nil {
		t.Fatal("241 minutes accepted")
	}
	text, err := m.Lock(45, "Diqqat")
	if err != nil || text != "screen locked for 45 minutes" {
		t.Fatalf("%q %v", text, err)
	}
	// A new manager (agent restart) reads the kept lock.
	again := &Manager{Dir: dir, Show: show, Now: func() time.Time { return now.Add(44 * time.Minute) }}
	if c := again.Current(); c == nil || c.Message != "Diqqat" || !c.Until.Equal(now.Add(45*time.Minute)) {
		t.Fatalf("not kept: %+v", c)
	}
	later := &Manager{Dir: dir, Show: show, Now: func() time.Time { return now.Add(45 * time.Minute) }}
	if c := later.Current(); c != nil {
		t.Fatalf("ended lock still in force: %+v", c)
	}
	if text, _ := later.Unlock(); text != "the screen was not locked" {
		t.Fatalf("%q", text)
	}
}

func TestUnlock(t *testing.T) {
	m := &Manager{Dir: t.TempDir(), Show: func(context.Context, State) (Overlay, error) { return nil, nil }}
	_, _ = m.Lock(5, "")
	if text, err := m.Unlock(); err != nil || text != "screen unlocked" || m.Current() != nil {
		t.Fatalf("%q %v", text, err)
	}
}

func TestUnsupported(t *testing.T) {
	m := &Manager{Dir: t.TempDir()}
	if _, err := m.Lock(5, ""); !errors.Is(err, ErrUnsupported) {
		t.Fatal(err)
	}
	if _, err := m.Unlock(); !errors.Is(err, ErrUnsupported) {
		t.Fatal(err)
	}
}

func TestRunShowsAndCloses(t *testing.T) {
	var mu sync.Mutex
	var shown []*fakeOverlay
	fails := 1
	m := &Manager{Dir: t.TempDir()}
	m.Show = func(context.Context, State) (Overlay, error) {
		mu.Lock()
		defer mu.Unlock()
		if fails > 0 {
			fails--
			return nil, errors.New("nobody is signed in")
		}
		o := &fakeOverlay{done: make(chan struct{})}
		shown = append(shown, o)
		return o, nil
	}
	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan struct{})
	go func() { m.Run(ctx); close(done) }()
	_, _ = m.Lock(5, "")
	waitFor(t, func() bool { mu.Lock(); defer mu.Unlock(); return len(shown) == 1 })
	// The overlay ended on its own (another sign-in): it is shown again.
	mu.Lock()
	close(shown[0].done)
	mu.Unlock()
	m.signal()
	waitFor(t, func() bool { mu.Lock(); defer mu.Unlock(); return len(shown) == 2 })
	_, _ = m.Unlock()
	waitFor(t, func() bool { mu.Lock(); defer mu.Unlock(); return shown[1].closed.Load() })
	cancel()
	<-done
}

func waitFor(t *testing.T, ok func() bool) {
	t.Helper()
	for range 400 {
		if ok() {
			return
		}
		time.Sleep(25 * time.Millisecond)
	}
	t.Fatal("timed out")
}
