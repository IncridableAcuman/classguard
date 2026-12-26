// Package ops carries out the steps of classguard-backup: the daily base backup, the continuous log stream,
// verification, retention, the configuration backup, restore and restore test (map section 16, D-213 to D-217).
package ops

import (
	"bytes"
	"context"
	"fmt"
	"log/slog"
	"os/exec"
	"strings"
	"sync/atomic"
	"time"

	"uz.classguard/backup/internal/config"
	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
)

// Tool is one configured run of classguard-backup.
type Tool struct {
	Config config.Config
	Repo   *repo.Repo
	Log    *slog.Logger
	Now    func() time.Time

	streaming atomic.Bool
}

func (t *Tool) now() time.Time {
	if t.Now != nil {
		return t.Now().UTC()
	}
	return time.Now().UTC()
}

// run starts a PostgreSQL program with the pgpass file and returns its output; a failure carries the last lines.
func (t *Tool) run(ctx context.Context, program string, args ...string) (string, error) {
	cmd := exec.CommandContext(ctx, t.Config.Program(program), args...)
	cmd.Env = t.Config.Env()
	var out, errOut bytes.Buffer
	cmd.Stdout = &out
	cmd.Stderr = &errOut
	if err := cmd.Run(); err != nil {
		return out.String(), fmt.Errorf("%s: %w: %s", program, err, tail(errOut.String(), 600))
	}
	return out.String(), nil
}

func (t *Tool) update(change func(*state.State)) {
	if err := state.Update(t.Config.StateFile, func(s *state.State) {
		s.Repository = t.Config.Repository
		s.RetentionDays = t.Config.RetentionDays
		if free, total, err := repo.FreeSpace(t.Config.Repository); err == nil {
			s.FreeBytes, s.TotalBytes = free, total
		}
		change(s)
	}); err != nil {
		t.Log.Error("state file not written", "error", err)
	}
}

func result(at time.Time, err error) *state.Result {
	r := &state.Result{At: at, OK: err == nil}
	if err != nil {
		r.Message = tail(err.Error(), 500)
	}
	return r
}

func tail(s string, n int) string {
	s = strings.TrimSpace(s)
	if len(s) > n {
		s = "…" + s[len(s)-n:]
	}
	return s
}
