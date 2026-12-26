package beat

import (
	"context"
	"errors"
	"io"
	"log/slog"
	"math/rand/v2"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
)

type script struct {
	answers []error
	sent    int
}

func (s *script) Heartbeat(context.Context, client.Beat) (client.BeatAnswer, error) {
	err := s.answers[s.sent]
	s.sent++
	if err != nil {
		return client.BeatAnswer{}, err
	}
	return client.BeatAnswer{IntervalSeconds: 30}, nil
}

func TestVaryStaysWithinTenPercent(t *testing.T) {
	if got := Vary(30*time.Second, 0); got != 27*time.Second {
		t.Fatalf("lowest %v", got)
	}
	if got := Vary(30*time.Second, 0.999999); got < 32900*time.Millisecond || got > 33*time.Second {
		t.Fatalf("highest %v", got)
	}
}

// D-157 / FR-MON-001/1: 18 to 22 heartbeats in 10 minutes with the random variation (a constant extreme of
// ±10 % would give 23 or 19; the random spread averages 30 s).
func TestTenMinutesHoldEighteenToTwentyTwoHeartbeats(t *testing.T) {
	for seed := uint64(1); seed <= 50; seed++ {
		random := rand.New(rand.NewPCG(seed, seed*7919))
		count := 0
		var elapsed time.Duration
		ctx, cancel := context.WithCancel(context.Background())
		l := &Loop{
			Sender: senderFunc(func() { count++ }),
			Report: func() client.Beat { return client.Beat{AgentVersion: "0.1.0"} },
			Log:    slog.New(slog.NewTextHandler(io.Discard, nil)),
			Jitter: random.Float64,
			Wait: func(_ context.Context, d time.Duration) bool {
				elapsed += d
				if elapsed >= 10*time.Minute {
					cancel()
					return false
				}
				return true
			},
		}
		l.Run(ctx)
		if count < 18 || count > 22 {
			t.Fatalf("seed %d: %d heartbeats", seed, count)
		}
	}
}

func TestErrorsBackOffFromFiveSecondsToTwoMinutesAndHonourRetryAfter(t *testing.T) {
	fail := errors.New("network down")
	s := &script{answers: []error{fail, fail, fail, fail, fail, fail, fail,
		&client.Error{Status: 503, Code: "overloaded", RetryAfter: 10 * time.Minute}, nil}}
	var waits []time.Duration
	ctx, cancel := context.WithCancel(context.Background())
	l := &Loop{
		Sender: s,
		Report: func() client.Beat { return client.Beat{} },
		Log:    slog.New(slog.NewTextHandler(io.Discard, nil)),
		Jitter: func() float64 { return 0.5 },
		Wait: func(_ context.Context, d time.Duration) bool {
			waits = append(waits, d)
			if len(waits) == len(s.answers) {
				cancel()
				return false
			}
			return true
		},
	}
	l.Run(ctx)
	want := []time.Duration{5 * time.Second, 10 * time.Second, 20 * time.Second, 40 * time.Second, 80 * time.Second,
		2 * time.Minute, 2 * time.Minute, 10 * time.Minute, 30 * time.Second}
	for i := range want {
		if waits[i] != want[i] {
			t.Fatalf("wait %d: got %v, want %v (all %v)", i, waits[i], want[i], waits)
		}
	}
}

type senderFunc func()

func (f senderFunc) Heartbeat(context.Context, client.Beat) (client.BeatAnswer, error) {
	f()
	return client.BeatAnswer{IntervalSeconds: 30}, nil
}

func TestAnsweredGetsEveryAcceptedAnswer(t *testing.T) {
	var got []client.BeatAnswer
	ctx, cancel := context.WithCancel(context.Background())
	sends := 0
	l := &Loop{
		Sender: answerFunc(func() (client.BeatAnswer, error) {
			sends++
			if sends == 2 {
				return client.BeatAnswer{}, errors.New("down")
			}
			return client.BeatAnswer{PolicyChanged: sends == 3}, nil
		}),
		Report:   func() client.Beat { return client.Beat{} },
		Answered: func(a client.BeatAnswer) { got = append(got, a) },
		Log:      slog.New(slog.NewTextHandler(io.Discard, nil)),
		Wait: func(context.Context, time.Duration) bool {
			if sends >= 3 {
				cancel()
				return false
			}
			return true
		},
		Jitter: func() float64 { return 0.5 },
	}
	l.Run(ctx)
	if len(got) != 2 || got[0].PolicyChanged || !got[1].PolicyChanged {
		t.Fatalf("answers %+v", got)
	}
}

type answerFunc func() (client.BeatAnswer, error)

func (f answerFunc) Heartbeat(context.Context, client.Beat) (client.BeatAnswer, error) { return f() }

// FR-AGENT-004: a 401 asks Refused; its positive answer (once per hour) replaces the backoff.
func TestA401AsksRefusedForTheNextWait(t *testing.T) {
	refused := &client.Error{Status: 401, Code: "credential_refused"}
	s := &script{answers: []error{refused, refused, &client.Error{Status: 403, Code: "x"}, nil}}
	calls := 0
	var waits []time.Duration
	ctx, cancel := context.WithCancel(context.Background())
	l := &Loop{
		Sender: s,
		Report: func() client.Beat { return client.Beat{} },
		Log:    slog.New(slog.NewTextHandler(io.Discard, nil)),
		Jitter: func() float64 { return 0.5 },
		Refused: func() time.Duration {
			calls++
			if calls == 1 {
				return 0
			}
			return time.Hour
		},
		Wait: func(_ context.Context, d time.Duration) bool {
			waits = append(waits, d)
			if len(waits) == len(s.answers) {
				cancel()
				return false
			}
			return true
		},
	}
	l.Run(ctx)
	want := []time.Duration{5 * time.Second, time.Hour, 20 * time.Second, 30 * time.Second}
	if calls != 2 {
		t.Fatalf("Refused called %d times", calls)
	}
	for i := range want {
		if waits[i] != want[i] {
			t.Fatalf("wait %d: got %v, want %v (all %v)", i, waits[i], want[i], waits)
		}
	}
}
