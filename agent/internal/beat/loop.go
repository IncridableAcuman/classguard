// Package beat runs the heartbeat of D-157: every 30 s with up to 10 % variation; after an error it waits 5 s,
// doubling up to 2 minutes, or longer when the server asks for it (Retry-After).
package beat

import (
	"context"
	"errors"
	"log/slog"
	"math/rand/v2"
	"time"

	"uz.classguard/agent/internal/client"
)

const (
	// Interval is used until the server names its own (intervalSeconds).
	Interval     = 30 * time.Second
	firstBackoff = 5 * time.Second
	maxBackoff   = 2 * time.Minute
	minInterval  = 10 * time.Second
	maxInterval  = 5 * time.Minute
)

// Sender sends one heartbeat (client.Client).
type Sender interface {
	Heartbeat(ctx context.Context, b client.Beat) (client.BeatAnswer, error)
}

// Loop sends heartbeats until its context ends.
type Loop struct {
	Sender Sender
	// Report gathers the values of the next heartbeat (versions, account signed in now).
	Report func() client.Beat
	// Answered, when set, gets every accepted answer (C-6: policyChanged makes the rules be fetched at once).
	Answered func(client.BeatAnswer)
	// Refused, when set, is called after a 401 (FR-AGENT-004: try the earlier key); a positive result is the wait
	// before the next heartbeat.
	Refused func() time.Duration
	Log     *slog.Logger
	// Wait sleeps; replaced in tests. It returns false when the context ended.
	Wait func(ctx context.Context, d time.Duration) bool
	// Jitter returns a number in [0, 1); replaced in tests.
	Jitter func() float64
}

// Run sends the first heartbeat at once and then keeps the rhythm; it returns when ctx ends.
func (l *Loop) Run(ctx context.Context) {
	wait, jitter := l.Wait, l.Jitter
	if wait == nil {
		wait = sleep
	}
	if jitter == nil {
		jitter = rand.Float64
	}
	interval := Interval
	backoff := firstBackoff
	for ctx.Err() == nil {
		answer, err := l.Sender.Heartbeat(ctx, l.Report())
		var next time.Duration
		if err == nil {
			backoff = firstBackoff
			if l.Answered != nil {
				l.Answered(answer)
			}
			if answer.IntervalSeconds > 0 {
				interval = clamp(time.Duration(answer.IntervalSeconds)*time.Second, minInterval, maxInterval)
			}
			next = Vary(interval, jitter())
		} else {
			next = backoff
			var e *client.Error
			if errors.As(err, &e) {
				if e.RetryAfter > next {
					next = min(e.RetryAfter, 30*time.Minute)
				}
				if e.Status == 401 && l.Refused != nil {
					if d := l.Refused(); d > 0 {
						next = d
					}
				}
				l.Log.Warn("heartbeat refused", "status", e.Status, "code", e.Code, "retryIn", next)
			} else if ctx.Err() == nil {
				l.Log.Warn("heartbeat failed", "error", err, "retryIn", next)
			}
			backoff = min(backoff*2, maxBackoff)
		}
		if !wait(ctx, next) {
			return
		}
	}
}

// Vary spreads d by up to ±10 % for j in [0, 1), so many computers do not call at the same moment.
func Vary(d time.Duration, j float64) time.Duration {
	return time.Duration(float64(d) * (0.9 + 0.2*j))
}

func clamp(d, lo, hi time.Duration) time.Duration {
	return max(lo, min(hi, d))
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
