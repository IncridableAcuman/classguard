// Package connect lets a computer installed without a room code join later (D-282): the MSI downloaded from the
// landing page is installed by a double click, the service starts in a waiting state and asks the person at the
// computer for the room code in a small window. Until a code is accepted the agent sends nothing to the server.
//
// The service keeps the enrollment arguments of the installation in pending.json in its private data directory.
// The window runs as a helper in the session of the signed-in user and talks to the service over its pipes, one line
// each way:
//
//	helper → service: "code <room code>" or "cancel"
//	service → helper: "ok" or "error <text for the person>"
package connect

import (
	"bufio"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/screen"
)

const pendingFile = "pending.json"

// Pending is what the installation left for a later enrollment: the arguments of enroll without the room code.
type Pending struct {
	EnrollArgs []string `json:"enrollArgs"`
}

// SavePending writes pending.json.
func SavePending(dir string, p Pending) error {
	data, err := json.MarshalIndent(p, "", "  ")
	if err != nil {
		return err
	}
	path := filepath.Join(dir, pendingFile)
	if err := os.WriteFile(path+".new", data, 0o600); err != nil {
		return err
	}
	return os.Rename(path+".new", path)
}

// LoadPending reads pending.json; os.ErrNotExist when the installation left nothing.
func LoadPending(dir string) (Pending, error) {
	data, err := os.ReadFile(filepath.Join(dir, pendingFile))
	if err != nil {
		return Pending{}, err
	}
	var p Pending
	if err := json.Unmarshal(data, &p); err != nil {
		return Pending{}, err
	}
	if len(p.EnrollArgs) == 0 {
		return Pending{}, errors.New("pending.json has no enrollment arguments")
	}
	return p, nil
}

// RemovePending removes pending.json; a missing file is no error.
func RemovePending(dir string) error {
	err := os.Remove(filepath.Join(dir, pendingFile))
	if errors.Is(err, os.ErrNotExist) {
		return nil
	}
	return err
}

// ErrBadForm is returned by Enroll when the code does not have the form of a room code.
var ErrBadForm = errors.New("the room code does not have the form of a room code")

// Waiter waits for a room code.
type Waiter struct {
	// Launch starts the code window in the session of the signed-in user; screen.ErrNobody while nobody is
	// signed in. Nil where there is no window (Linux): the waiter then only watches Enrolled.
	Launch func(ctx context.Context) (*screen.Helper, error)
	// Enroll enrolls with the code and returns nil once the computer has joined.
	Enroll func(ctx context.Context, code string) error
	// Enrolled reports whether the computer was enrolled another way meanwhile (an administrator ran enroll).
	Enrolled func() bool
	Log      *slog.Logger
	// Retry is the wait before the window is shown again after nobody was signed in or the person closed it
	// (default 1 minute); Poll is how often Enrolled is checked (default 10 seconds).
	Retry, Poll time.Duration
}

// Wait returns true once the computer is enrolled, false when ctx ends first.
func (w *Waiter) Wait(ctx context.Context) bool {
	retry, poll := w.Retry, w.Poll
	if retry <= 0 {
		retry = time.Minute
	}
	if poll <= 0 {
		poll = 10 * time.Second
	}
	if w.Launch != nil {
		w.log().Info("waiting for a room code: the person at the computer types it into the ClassGuard window")
	} else {
		w.log().Info("waiting for a room code: run classguard-enroll <code> on this computer")
	}
	for {
		if w.Enrolled != nil && w.Enrolled() {
			return true
		}
		if w.Launch != nil {
			done, err := w.ask(ctx)
			if done {
				return true
			}
			if err != nil && !errors.Is(err, screen.ErrNobody) {
				w.log().Warn("code window", "error", err)
			}
			if !sleep(ctx, retry) {
				return false
			}
			continue
		}
		if !sleep(ctx, poll) {
			return false
		}
	}
}

// ask shows the window once and answers its codes until one is accepted or the window is closed.
func (w *Waiter) ask(ctx context.Context) (bool, error) {
	h, err := w.Launch(ctx)
	if err != nil {
		return false, err
	}
	defer h.Close()
	stop := context.AfterFunc(ctx, h.Close)
	defer stop()
	return w.Serve(ctx, h.Out, h.In)
}

// Serve answers the lines of one window: true once a code was accepted.
func (w *Waiter) Serve(ctx context.Context, out io.Reader, in io.Writer) (bool, error) {
	lines := bufio.NewScanner(out)
	lines.Buffer(make([]byte, 256), 256)
	for lines.Scan() {
		line := strings.TrimSpace(lines.Text())
		code, ok := strings.CutPrefix(line, "code ")
		if !ok {
			// "cancel" or anything else: the person closed the window.
			return false, nil
		}
		err := w.Enroll(ctx, strings.TrimSpace(code))
		if err == nil {
			w.log().Info("enrolled with the room code typed at the computer")
			_, _ = io.WriteString(in, "ok\n")
			return true, nil
		}
		w.log().Warn("room code not accepted", "error", err)
		if _, werr := io.WriteString(in, "error "+Message(err)+"\n"); werr != nil {
			return false, werr
		}
	}
	return false, lines.Err()
}

// Message is the text the person at the computer sees for a failed enrollment, in Uzbek and Russian.
func Message(err error) string {
	var e *client.Error
	switch {
	case errors.Is(err, ErrBadForm):
		return "Kod 32 ta harf va raqamdan iborat bo'lishi kerak. · Код должен состоять из 32 букв и цифр."
	case errors.As(err, &e) && (e.Status == http.StatusTooManyRequests || e.Status == http.StatusServiceUnavailable):
		return "Server band, birozdan keyin qayta urinib ko'ring. · Сервер занят, попробуйте чуть позже."
	case errors.As(err, &e) && e.Status >= 400 && e.Status < 500:
		return "Kod qabul qilinmadi: noto'g'ri, muddati o'tgan yoki bekor qilingan. · Код не принят: неверный, " +
			"просрочен или отменён."
	default:
		return fmt.Sprintf("Server bilan bog'lanib bo'lmadi. · Нет связи с сервером. (%s)", short(err))
	}
}

func short(err error) string {
	s := strings.ReplaceAll(err.Error(), "\n", " ")
	if len(s) > 120 {
		s = s[:120] + "…"
	}
	return s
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

func (w *Waiter) log() *slog.Logger {
	if w.Log == nil {
		return slog.New(slog.DiscardHandler)
	}
	return w.Log
}
