package update

import (
	"context"
	"encoding/json"
	"io"
	"log/slog"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"time"
)

// Files the worker writes for the launcher; the plan itself is written by the launcher only.
const (
	readyFile     = "update-ready.json" // a verified new version waits in versions/<version>
	confirmedFile = "update-confirmed"  // the new version had a heartbeat accepted; holds its version
	outcomeFile   = "update-outcome.json"
)

// Ready is what the worker leaves for the launcher after it verified and stored a new version.
type Ready struct {
	ReleaseID string `json:"releaseId"`
	Version   string `json:"version"`
}

// Process is a started worker.
type Process interface {
	// Wait returns the exit code once the worker ended.
	Wait() int
	// Stop asks the worker to end and kills it after grace.
	Stop(grace time.Duration)
}

// Launcher starts the current worker, puts a new version on trial and returns to the earlier version when the trial
// fails (ADR-016, AGENT_ARCHITECTURE §7). It has no network; it is the program the package installed and changes
// only with the package (PA-47 open). It is not a security boundary: it runs with the same account.
type Launcher struct {
	Dir       string
	Installed string // the installed program
	Version   string // its version
	Log       *slog.Logger
	// Start, Now, Poll and Pause are replaced in tests.
	Start func(program string, args []string) (Process, error)
	Now   func() time.Time
	Poll  time.Duration
	Pause func(ctx context.Context, d time.Duration) bool
}

// Run keeps a worker running until ctx ends.
func (l *Launcher) Run(ctx context.Context) {
	l.defaults()
	quick := 0
	for ctx.Err() == nil {
		p := l.prepare()
		program := ProgramPath(l.Dir, l.Installed, p.Current)
		if _, err := os.Stat(program); err != nil && p.Current != "" {
			l.Log.Error("version missing; the installed program runs", "version", p.Current, "error", err)
			if p.Trial != nil {
				p = l.rollback(p, "missing")
			} else {
				p.Current = ""
				l.save(p)
			}
			continue
		}
		started := l.Now()
		proc, err := l.Start(program, []string{"run", "-data", l.Dir})
		if err != nil {
			l.Log.Error("worker not started", "program", program, "error", err)
			if p.Trial != nil {
				l.rollback(p, "crashed")
				continue
			}
			if !l.Pause(ctx, time.Minute) {
				return
			}
			continue
		}
		code, stopped := l.watch(ctx, proc)
		if stopped {
			continue
		}
		if ctx.Err() != nil {
			return
		}
		if code == ExitRestart {
			l.Log.Info("worker asked for a restart")
			quick = 0
			continue
		}
		l.Log.Warn("worker ended", "code", code, "version", versionName(p.Current))
		// A worker that ends at once again and again waits longer, up to a minute.
		if l.Now().Sub(started) < time.Minute {
			quick++
		} else {
			quick = 0
		}
		wait := min(time.Duration(1<<min(quick, 6))*time.Second, time.Minute)
		if !l.Pause(ctx, wait) {
			return
		}
	}
}

func (l *Launcher) defaults() {
	if l.Now == nil {
		l.Now = time.Now
	}
	if l.Poll == 0 {
		l.Poll = 5 * time.Second
	}
	if l.Pause == nil {
		l.Pause = func(ctx context.Context, d time.Duration) bool {
			t := time.NewTimer(d)
			defer t.Stop()
			select {
			case <-ctx.Done():
				return false
			case <-t.C:
				return true
			}
		}
	}
	if l.Start == nil {
		l.Start = StartProcess
	}
}

// prepare reads the plan and settles what happened since the last start: a version installed by the package, a
// new version waiting, a trial that is over.
func (l *Launcher) prepare() Plan {
	p, err := LoadPlan(l.Dir)
	if err != nil {
		l.Log.Error("update plan unreadable; the installed program runs", "error", err)
		p = Plan{}
	}
	changed := false
	// The package installed a version as new as the current one or newer (D-178 MSI path): it wins.
	if p.Current != "" && p.Trial == nil && Compare(l.Version, p.Current) >= 0 {
		l.Log.Info("installed program is current again", "installed", l.Version, "was", p.Current)
		p.Previous, p.Current = p.Current, ""
		changed = true
	}
	if r, ok := l.ready(); ok && p.Trial == nil {
		if err := backup(l.Dir); err != nil {
			l.Log.Error("state not copied; the new version is not tried", "error", err)
			p.addFailed(r.ReleaseID)
			l.writeOutcome(Outcome{ReleaseID: r.ReleaseID, Result: "rolled_back", Reason: "backup", Version: r.Version})
		} else {
			l.Log.Info("trial of a new version", "version", r.Version, "from", versionName(p.Current))
			p.Trial = &Trial{ReleaseID: r.ReleaseID, Version: r.Version, From: p.Current, Started: l.Now()}
			p.Current = r.Version
			_ = os.Remove(filepath.Join(l.Dir, confirmedFile))
		}
		_ = os.Remove(filepath.Join(l.Dir, readyFile))
		changed = true
	}
	if p.Trial != nil {
		if l.confirmed(p.Trial.Version) {
			p = l.finish(p)
			changed = true
		} else if l.Now().Sub(p.Trial.Started) > TrialTime {
			return l.rollback(p, "no_heartbeat")
		} else {
			p.Trial.Starts++
			if p.Trial.Starts > MaxTrialStarts {
				return l.rollback(p, "crashed")
			}
			changed = true
		}
	}
	if changed {
		l.save(p)
	}
	return p
}

// watch waits for the worker; during a trial it looks every Poll for the confirmation and ends a trial that ran out of
// time. stopped is true when the launcher itself ended the worker for a return to the earlier version.
func (l *Launcher) watch(ctx context.Context, proc Process) (code int, stopped bool) {
	done := make(chan int, 1)
	go func() { done <- proc.Wait() }()
	ticker := time.NewTicker(l.Poll)
	defer ticker.Stop()
	for {
		select {
		case c := <-done:
			return c, false
		case <-ctx.Done():
			proc.Stop(10 * time.Second)
			return <-done, false
		case <-ticker.C:
			p, err := LoadPlan(l.Dir)
			if err != nil || p.Trial == nil {
				continue
			}
			if l.confirmed(p.Trial.Version) {
				l.save(l.finish(p))
				continue
			}
			if l.Now().Sub(p.Trial.Started) > TrialTime {
				proc.Stop(10 * time.Second)
				<-done
				l.rollback(p, "no_heartbeat")
				return 0, true
			}
		}
	}
}

// finish ends a confirmed trial: the earlier version becomes the previous one, older ones are removed.
func (l *Launcher) finish(p Plan) Plan {
	l.Log.Info("new version confirmed", "version", p.Trial.Version)
	p.Previous = p.Trial.From
	p.Trial = nil
	_ = os.Remove(filepath.Join(l.Dir, confirmedFile))
	_ = os.RemoveAll(filepath.Join(l.Dir, backupDir))
	cleanup(l.Dir, p)
	return p
}

// rollback returns to the version before the trial with the copied state; the counter and the task journal stay
// (FR-AGENT-008/3 and /4). The earlier version reports the return.
func (l *Launcher) rollback(p Plan, reason string) Plan {
	t := p.Trial
	l.Log.Error("new version failed; the earlier version returns", "version", t.Version, "reason", reason,
		"earlier", versionName(t.From))
	if err := restore(l.Dir); err != nil {
		l.Log.Error("state not restored", "error", err)
	}
	p.addFailed(t.ReleaseID)
	p.Current = t.From
	p.Trial = nil
	l.writeOutcome(Outcome{ReleaseID: t.ReleaseID, Result: "rolled_back", Reason: reason, Version: t.Version})
	l.save(p)
	_ = os.Remove(filepath.Join(l.Dir, confirmedFile))
	_ = os.RemoveAll(filepath.Join(l.Dir, versionDir, t.Version))
	return p
}

func (l *Launcher) save(p Plan) {
	if err := SavePlan(l.Dir, p); err != nil {
		l.Log.Error("update plan not written", "error", err)
	}
}

func (l *Launcher) ready() (Ready, bool) {
	var r Ready
	data, err := os.ReadFile(filepath.Join(l.Dir, readyFile))
	if err != nil {
		return r, false
	}
	if json.Unmarshal(data, &r) != nil || !versionPattern.MatchString(r.Version) {
		_ = os.Remove(filepath.Join(l.Dir, readyFile))
		return r, false
	}
	if _, err := os.Stat(ProgramPath(l.Dir, l.Installed, r.Version)); err != nil {
		_ = os.Remove(filepath.Join(l.Dir, readyFile))
		return r, false
	}
	return r, true
}

func (l *Launcher) confirmed(version string) bool {
	data, err := os.ReadFile(filepath.Join(l.Dir, confirmedFile))
	return err == nil && strings.TrimSpace(string(data)) == version
}

func (l *Launcher) writeOutcome(o Outcome) {
	data, _ := json.Marshal(o)
	if err := writeAtomic(filepath.Join(l.Dir, outcomeFile), data); err != nil {
		l.Log.Error("update outcome not written", "error", err)
	}
}

func versionName(v string) string {
	if v == "" {
		return "installed"
	}
	return v
}

// StartProcess starts program with args, LaunchedEnv set and a pipe as standard input; closing the pipe asks the
// worker to stop.
func StartProcess(program string, args []string) (Process, error) {
	cmd := exec.Command(program, args...)
	cmd.Env = append(os.Environ(), LaunchedEnv+"=1")
	stdin, err := cmd.StdinPipe()
	if err != nil {
		return nil, err
	}
	if err := cmd.Start(); err != nil {
		return nil, err
	}
	p := &process{cmd: cmd, stdin: stdin, done: make(chan struct{})}
	go func() {
		_ = cmd.Wait()
		close(p.done)
	}()
	return p, nil
}

type process struct {
	cmd   *exec.Cmd
	stdin io.WriteCloser
	done  chan struct{}
}

func (p *process) Wait() int {
	<-p.done
	if p.cmd.ProcessState == nil {
		return -1
	}
	return p.cmd.ProcessState.ExitCode()
}

func (p *process) Stop(grace time.Duration) {
	_ = p.stdin.Close()
	select {
	case <-p.done:
	case <-time.After(grace):
		_ = p.cmd.Process.Kill()
	}
}

// WatchStop returns a context that ends when the launcher closes standard input (or parent ends).
func WatchStop(parent context.Context) (context.Context, context.CancelFunc) {
	ctx, cancel := context.WithCancel(parent)
	go func() {
		_, _ = io.Copy(io.Discard, os.Stdin)
		cancel()
	}()
	return ctx, cancel
}

// Launched reports whether this process was started by the launcher.
func Launched() bool { return os.Getenv(LaunchedEnv) == "1" }
