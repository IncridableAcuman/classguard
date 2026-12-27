// Package screen shows the screen of this computer to one viewer, only after the person at the computer accepts
// (map 11.7 and 11.8, D-270).
//
// The agent service cannot see the desktop, so it starts a helper (the same program with the screen-helper command)
// in the session of the signed-in user. The helper asks the person, shows a banner with a stop button while the
// session runs, and writes pictures to its standard output. Nothing is stored: each picture goes to the server, which
// keeps only the latest one in memory.
//
// Protocol of the helper. Standard input: the first line is the viewer's name as JSON text; the end of input asks the
// helper to stop. Standard output: one line, accepted, refused or no_answer; after accepted, pictures as a 4-byte
// big-endian length and that many JPEG bytes; a length of 0 means the person pressed stop.
package screen

import (
	"bufio"
	"context"
	"encoding/binary"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"strings"
	"sync/atomic"
	"time"

	"uz.classguard/agent/internal/client"
)

// AnswerWait bounds the wait for the person's answer; the helper's own question times out after 60 seconds.
const AnswerWait = 75 * time.Second

// MaxFrame bounds one picture from the helper.
const MaxFrame = 2 << 20

// Server is the part of the client the session uses.
type Server interface {
	ScreenStart(ctx context.Context, id string) (string, int64, error)
	ScreenAnswer(ctx context.Context, id string, accepted bool, reason string) error
	ScreenFrame(ctx context.Context, id string, jpeg []byte) error
	ScreenEnd(ctx context.Context, id string, reason string) error
}

// Helper is a started helper process: its output, its input and a way to end it.
type Helper struct {
	Out   io.Reader
	In    io.WriteCloser
	Close func()
}

// Runner runs screen sessions, one at a time.
type Runner struct {
	Server Server
	// Launch starts the helper in the session of the signed-in user; nil means not supported on this system.
	// ErrNobody means nobody is signed in.
	Launch func(ctx context.Context) (*Helper, error)
	Log    *slog.Logger
	busy   atomic.Bool
}

// ErrNobody is returned by Launch when no user is signed in at the computer.
var ErrNobody = errors.New("nobody is signed in at the computer")

// Run asks the person at the computer for the session and, once accepted, streams in the background. The text is
// the task result.
func (r *Runner) Run(ctx context.Context, session, viewer string) (string, error) {
	if r.Launch == nil {
		_ = r.Server.ScreenAnswer(ctx, session, false, "not_supported")
		return "", errors.New("screen viewing is not supported on this system")
	}
	if !r.busy.CompareAndSwap(false, true) {
		return "", errors.New("another screen session is running")
	}
	keep := false
	defer func() {
		if !keep {
			r.busy.Store(false)
		}
	}()
	if _, _, err := r.Server.ScreenStart(ctx, session); err != nil {
		if errors.Is(err, client.ErrScreenEnded) {
			return "", errors.New("the viewer has left before the question was asked")
		}
		return "", fmt.Errorf("screen session not started: %w", err)
	}
	h, err := r.Launch(ctx)
	if err != nil {
		reason := "failed"
		if errors.Is(err, ErrNobody) {
			reason = "no_answer"
		}
		_ = r.Server.ScreenAnswer(ctx, session, false, reason)
		return "", fmt.Errorf("nobody could be asked: %w", err)
	}
	name, _ := json.Marshal(viewer)
	if _, err := fmt.Fprintf(h.In, "%s\n", name); err != nil {
		h.Close()
		_ = r.Server.ScreenAnswer(ctx, session, false, "failed")
		return "", fmt.Errorf("helper not reached: %w", err)
	}
	out := bufio.NewReader(h.Out)
	answer := make(chan string, 1)
	go func() {
		line, _ := out.ReadString('\n')
		answer <- strings.TrimSpace(line)
	}()
	var got string
	select {
	case got = <-answer:
	case <-time.After(AnswerWait):
		got = "no_answer"
	case <-ctx.Done():
		got = "failed"
	}
	if got != "accepted" {
		h.Close()
		reason := got
		if reason != "refused" && reason != "no_answer" {
			reason = "failed"
		}
		_ = r.Server.ScreenAnswer(ctx, session, false, reason)
		if reason == "refused" {
			return "", errors.New("refused by the person at the computer")
		}
		if reason == "no_answer" {
			return "", errors.New("the person at the computer did not answer")
		}
		return "", errors.New("the question could not be shown")
	}
	if err := r.Server.ScreenAnswer(ctx, session, true, ""); err != nil {
		h.Close()
		return "", fmt.Errorf("answer not sent: %w", err)
	}
	keep = true
	go r.stream(session, out, h)
	return "accepted by the person at the computer; the screen is shown to " + viewer, nil
}

// stream sends the helper's pictures until the server, the person or the helper ends the session.
func (r *Runner) stream(session string, out *bufio.Reader, h *Helper) {
	defer r.busy.Store(false)
	defer h.Close()
	ctx := context.Background()
	frames := make(chan []byte, 1)
	stopped := make(chan bool, 1)
	go func() {
		defer close(frames)
		for {
			var size [4]byte
			if _, err := io.ReadFull(out, size[:]); err != nil {
				stopped <- false
				return
			}
			n := binary.BigEndian.Uint32(size[:])
			if n == 0 {
				stopped <- true
				return
			}
			if n > MaxFrame {
				stopped <- false
				return
			}
			jpeg := make([]byte, n)
			if _, err := io.ReadFull(out, jpeg); err != nil {
				stopped <- false
				return
			}
			// Keep only the newest picture when the upload is slower than the helper.
			select {
			case frames <- jpeg:
			default:
				select {
				case <-frames:
				default:
				}
				frames <- jpeg
			}
		}
	}()
	failures := 0
	for jpeg := range frames {
		sendCtx, cancel := context.WithTimeout(ctx, 20*time.Second)
		err := r.Server.ScreenFrame(sendCtx, session, jpeg)
		cancel()
		if errors.Is(err, client.ErrScreenEnded) {
			r.log().Info("screen session ended by the server", "session", session)
			return
		}
		if err != nil {
			failures++
			if failures >= 10 {
				r.log().Warn("screen pictures not sent", "session", session, "error", err)
				_ = r.Server.ScreenEnd(ctx, session, "failed")
				return
			}
			continue
		}
		failures = 0
	}
	reason := "failed"
	if <-stopped {
		reason = "user"
	}
	r.log().Info("screen session stopped at the computer", "session", session, "reason", reason)
	_ = r.Server.ScreenEnd(ctx, session, reason)
}

func (r *Runner) log() *slog.Logger {
	if r.Log == nil {
		return slog.Default()
	}
	return r.Log
}
