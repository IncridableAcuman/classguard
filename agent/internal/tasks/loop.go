// Package tasks runs typed device tasks (map section 11, D-200, D-201; FR-AGENT-006): every 20 seconds it fetches the
// device's open tasks, runs each identity once and reports one result. Kinds are lock, restart, shutdown, sign_out,
// diagnose and command with one name of the fixed catalog; anything else is refused and reported as failed. There is
// no way to run a free command or script: the runner knows only fixed programs with fixed arguments. Every task must be
// signed by the server with the rules key for this device (D-256, signed.go); the signed values are the ones run.
//
// A journal in the state directory keeps the identities already started with their result until the server has
// accepted it, so a task is never run twice, also across a restart of the agent or of the computer: an entry written
// before a task starts and never finished is reported as "interrupted".
package tasks

import (
	"context"
	"encoding/json"
	"errors"
	"log/slog"
	"math/rand/v2"
	"net/http"
	"os"
	"path/filepath"
	"slices"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/rules"
)

const (
	// Every is the rhythm of the fetch, varied by ±10 %.
	Every = 20 * time.Second
	// NotActiveWait is the wait while the server says the device is not active.
	NotActiveWait = 5 * time.Minute
	// Timeout bounds one task.
	Timeout    = 2 * time.Minute
	maxBackoff = 5 * time.Minute
	keep       = 24 * time.Hour
	journal    = "tasks.json"
	maxOutput  = 16000
)

// Kinds are the task kinds the agent knows.
// inventory (D-239) sends the inventory report at once (FR-INV-001 "on request").
// install and uninstall (D-258) install a signed package or remove a program by name.
// file (D-269) writes a signed file into the ClassGuard folder; screen (D-270) asks the person at the computer to
// let one viewer see the screen. wake (D-280) sends the Wake-on-LAN packet for another computer of the same network;
// screen_lock and screen_unlock (D-280) cover the screen with a notice for the signed minutes, or end it.
var Kinds = []string{"lock", "restart", "shutdown", "sign_out", "diagnose", "command", "inventory", "install",
	"uninstall", "file", "screen", "wake", "screen_lock", "screen_unlock"}

// Locker covers and uncovers the screen (D-280, screenlock.Manager).
type Locker interface {
	Lock(minutes int, message string) (string, error)
	Unlock() (string, error)
}

// Screen runs a screen session after the person at the computer accepts it (D-270).
type Screen interface {
	Run(ctx context.Context, session, viewer string, control bool) (string, error)
}

// SoftwareTimeout bounds one install or removal.
const SoftwareTimeout = 30 * time.Minute

// Catalog is the fixed list of read-only commands (D-201).
// agent_log (map 6.14, D-251) returns the last lines of the agent's own log.
var Catalog = []string{"network_config", "route_table", "server_connection", "disk_space", "running_services",
	"flush_dns", "agent_log", "clean_temp", "restart_print_spooler"}

// Source fetches tasks and takes results (client.Client).
type Source interface {
	Tasks(ctx context.Context) ([]client.Task, error)
	SendTaskResult(ctx context.Context, id string, r client.TaskResult) error
}

// Runner carries out one valid task; output is kept only for diagnose and command.
type Runner interface {
	Run(ctx context.Context, kind, command string) (output string, err error)
}

// Loop runs tasks until its context ends.
type Loop struct {
	Source Source
	Runner Runner
	Dir    string
	Log    *slog.Logger
	// Keys are the trusted rules keys that check the task signatures (D-256), read again for each task so a key
	// change (D-249) is followed; Device is this computer's device id. Without them every task is refused.
	Keys   func() (rules.Keys, error)
	Device string
	// Software installs and removes programs (D-258); nil fails such tasks.
	Software Software
	// Screen asks for and runs screen sessions (D-270); nil fails such tasks.
	Screen Screen
	// Wake sends the magic packets for the signed hardware and last addresses (D-280); nil fails wake tasks.
	Wake func(macs, addresses []string) (string, error)
	// Locker covers the screen (D-280); nil fails screen_lock and screen_unlock tasks.
	Locker Locker
	// Now and Wait are replaced in tests.
	Now  func() time.Time
	Wait func(ctx context.Context, d time.Duration) bool
}

type entry struct {
	Result   client.TaskResult `json:"result"`
	Reported bool              `json:"reported"`
	At       time.Time         `json:"at"`
}

// Run fetches and runs until ctx ends.
func (l *Loop) Run(ctx context.Context) {
	if l.Now == nil {
		l.Now = time.Now
	}
	if l.Wait == nil {
		l.Wait = wait
	}
	backoff := Every
	next := Every
	for l.Wait(ctx, next) {
		err := l.Once(ctx)
		var e *client.Error
		switch {
		case err == nil:
			backoff = Every
			next = vary(Every)
		case errors.As(err, &e) && e.Status == http.StatusConflict && e.Code == "device_not_active":
			next = NotActiveWait
		case errors.As(err, &e) && e.RetryAfter > 0:
			next = e.RetryAfter
		default:
			l.Log.Warn("tasks not fetched", "error", err, "retry", backoff)
			next = backoff
			backoff = min(backoff*2, maxBackoff)
		}
	}
}

// Once reports what is still unreported, fetches the open tasks and runs the new ones.
func (l *Loop) Once(ctx context.Context) error {
	j := l.load()
	l.flush(ctx, j)
	list, err := l.Source.Tasks(ctx)
	if err != nil {
		return err
	}
	for _, t := range list {
		if _, seen := j[t.ID]; seen || t.ID == "" {
			continue
		}
		// Written before the task starts: a crash in between is reported as interrupted, never run again.
		j[t.ID] = &entry{Result: client.TaskResult{Result: "failed", Message: "interrupted before a result"},
			At: l.Now()}
		if err := l.save(j); err != nil {
			l.Log.Warn("task journal not written; task not run", "error", err)
			delete(j, t.ID)
			continue
		}
		j[t.ID].Result = l.run(ctx, t)
		l.Log.Info("task done", "task", t.ID, "result", j[t.ID].Result.Result, "message", j[t.ID].Result.Message)
		if err := l.save(j); err != nil {
			l.Log.Warn("task journal not written", "error", err)
		}
		l.report(ctx, j, t.ID)
	}
	return nil
}

func (l *Loop) run(ctx context.Context, t client.Task) client.TaskResult {
	t, doc, err := l.verified(t)
	if err != nil {
		l.Log.Warn("task refused", "task", t.ID, "reason", asRefusal(err))
		return client.TaskResult{Result: "failed", Message: asRefusal(err)}
	}
	if t.Kind == "screen" {
		return l.screen(ctx, t, doc)
	}
	if t.Kind == "install" || t.Kind == "uninstall" || t.Kind == "file" {
		return l.software(ctx, t, doc)
	}
	if t.Kind == "wake" || t.Kind == "screen_lock" || t.Kind == "screen_unlock" {
		return l.attention(t, doc)
	}
	if !slices.Contains(Kinds, t.Kind) {
		return client.TaskResult{Result: "failed", Message: "refused: unknown task kind"}
	}
	if (t.Kind == "command") != (t.Command != "") || (t.Command != "" && !slices.Contains(Catalog, t.Command)) {
		return client.TaskResult{Result: "failed", Message: "refused: not a command of the catalog"}
	}
	if t.ExpiresInSeconds <= 0 {
		return client.TaskResult{Result: "failed", Message: "refused: expired"}
	}
	runCtx, cancel := context.WithTimeout(ctx, Timeout)
	defer cancel()
	out, err := l.Runner.Run(runCtx, t.Kind, t.Command)
	if t.Kind != "diagnose" && t.Kind != "command" {
		out = ""
	}
	out = cut(out, maxOutput)
	if err != nil {
		return client.TaskResult{Result: "failed", Message: cut(err.Error(), 500), Output: out}
	}
	return client.TaskResult{Result: "succeeded", Output: out}
}

// screen asks the person at the computer to let the signed viewer see the screen; the session then runs on its own.
func (l *Loop) screen(ctx context.Context, t client.Task, doc *signedTask) client.TaskResult {
	if t.ExpiresInSeconds <= 0 {
		return client.TaskResult{Result: "failed", Message: "refused: expired"}
	}
	if doc.ScreenSessionID == "" || doc.Viewer == "" {
		return client.TaskResult{Result: "failed", Message: "refused: the signed task names no screen session"}
	}
	if l.Screen == nil {
		return client.TaskResult{Result: "failed", Message: "screen viewing is not supported on this system"}
	}
	text, err := l.Screen.Run(ctx, doc.ScreenSessionID, doc.Viewer, doc.Control)
	if err != nil {
		return client.TaskResult{Result: "failed", Message: cut(err.Error(), 500)}
	}
	return client.TaskResult{Result: "succeeded", Message: cut(text, 500)}
}

// attention runs the wake and screen lock tasks of D-280 with the signed values.
func (l *Loop) attention(t client.Task, doc *signedTask) client.TaskResult {
	if t.ExpiresInSeconds <= 0 {
		return client.TaskResult{Result: "failed", Message: "refused: expired"}
	}
	var text string
	var err error
	switch t.Kind {
	case "wake":
		if doc.Wake == nil || len(doc.Wake.MACs) == 0 {
			return client.TaskResult{Result: "failed", Message: "refused: the signed task names no computer to wake"}
		}
		if l.Wake == nil {
			return client.TaskResult{Result: "failed", Message: "waking computers is not supported on this system"}
		}
		text, err = l.Wake(doc.Wake.MACs, doc.Wake.Addresses)
	case "screen_lock":
		if l.Locker == nil {
			return client.TaskResult{Result: "failed", Message: "screen lock is not supported on this system"}
		}
		text, err = l.Locker.Lock(doc.LockMinutes, doc.LockMessage)
	default:
		if l.Locker == nil {
			return client.TaskResult{Result: "failed", Message: "screen lock is not supported on this system"}
		}
		text, err = l.Locker.Unlock()
	}
	if err != nil {
		return client.TaskResult{Result: "failed", Message: cut(err.Error(), 500)}
	}
	return client.TaskResult{Result: "succeeded", Message: cut(text, 500)}
}

// software runs an install or uninstall task with the package or program of the signed document.
func (l *Loop) software(ctx context.Context, t client.Task, doc *signedTask) client.TaskResult {
	if t.ExpiresInSeconds <= 0 {
		return client.TaskResult{Result: "failed", Message: "refused: expired"}
	}
	if l.Software == nil {
		return client.TaskResult{Result: "failed", Message: "installing programs is not supported on this system"}
	}
	runCtx, cancel := context.WithTimeout(ctx, SoftwareTimeout)
	defer cancel()
	var text string
	var err error
	switch {
	case t.Kind == "install" && doc.Package != nil:
		text, err = l.Software.Install(runCtx, *doc.Package)
	case t.Kind == "file" && doc.Package != nil:
		text, err = l.Software.Place(runCtx, *doc.Package)
	case t.Kind == "uninstall" && doc.ProgramName != "":
		text, err = l.Software.Uninstall(runCtx, doc.ProgramName)
	default:
		return client.TaskResult{Result: "failed", Message: "refused: the signed task names no package or program"}
	}
	if err != nil {
		return client.TaskResult{Result: "failed", Message: cut(err.Error(), 500)}
	}
	return client.TaskResult{Result: "succeeded", Message: cut(text, 500)}
}

// flush reports every result the server has not accepted yet and forgets old entries.
func (l *Loop) flush(ctx context.Context, j map[string]*entry) {
	changed := false
	for id, e := range j {
		if !e.Reported {
			l.report(ctx, j, id)
		}
		if l.Now().Sub(e.At) > keep {
			delete(j, id)
			changed = true
		}
	}
	if changed {
		_ = l.save(j)
	}
}

func (l *Loop) report(ctx context.Context, j map[string]*entry, id string) {
	err := l.Source.SendTaskResult(ctx, id, j[id].Result)
	var e *client.Error
	// 404: the server no longer has it open (cancelled, expired): nothing more to say.
	if err != nil && !(errors.As(err, &e) && e.Status == http.StatusNotFound) {
		l.Log.Warn("task result not sent", "task", id, "error", err)
		return
	}
	j[id].Reported = true
	_ = l.save(j)
}

func (l *Loop) load() map[string]*entry {
	j := map[string]*entry{}
	data, err := os.ReadFile(filepath.Join(l.Dir, journal))
	if err == nil {
		if json.Unmarshal(data, &j) != nil {
			l.Log.Warn("task journal unreadable; started again")
			j = map[string]*entry{}
		}
	}
	return j
}

func (l *Loop) save(j map[string]*entry) error {
	data, err := json.Marshal(j)
	if err != nil {
		return err
	}
	path := filepath.Join(l.Dir, journal)
	if err := os.WriteFile(path+".new", data, 0o600); err != nil {
		return err
	}
	return os.Rename(path+".new", path)
}

// cut keeps at most n bytes without splitting a character.
func cut(s string, n int) string {
	if len(s) <= n {
		return s
	}
	for n > 0 && s[n]&0xC0 == 0x80 {
		n--
	}
	return s[:n]
}

func vary(d time.Duration) time.Duration {
	return time.Duration(float64(d) * (0.9 + 0.2*rand.Float64()))
}

func wait(ctx context.Context, d time.Duration) bool {
	t := time.NewTimer(d)
	defer t.Stop()
	select {
	case <-ctx.Done():
		return false
	case <-t.C:
		return true
	}
}
