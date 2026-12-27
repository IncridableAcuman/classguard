package update

import (
	"encoding/json"
	"errors"
	"io"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"time"
)

const (
	planFile   = "update.json"
	versionDir = "versions"
	backupDir  = "update-backup"
	// TrialTime is how long a new version has to get a heartbeat accepted (FR-AGENT-008 main flow 4).
	TrialTime = 10 * time.Minute
	// MaxTrialStarts is how often a new version may start during its trial before the earlier one returns.
	MaxTrialStarts = 3
	// ExitRestart is the exit code of a worker that installed a new version and wants the launcher to start it.
	ExitRestart = 75
	// LaunchedEnv is set by the launcher for the worker it starts; without it the worker does not update itself.
	LaunchedEnv = "CLASSGUARD_LAUNCHED"
	// maxFailed is how many refused or returned releases are remembered.
	maxFailed = 20
)

// Plan is the launcher's state (ADR-016): which program runs, and a trial of a new one. It is written whole to a
// temporary file and renamed, so a power loss leaves the old or the new plan, never a mix.
type Plan struct {
	// Current is the version in versions/<Current>; "" is the program installed by the package.
	Current string `json:"current,omitempty"`
	// Previous is what ran before Current ("" for the installed program), kept for the cleanup.
	Previous string   `json:"previous,omitempty"`
	Trial    *Trial   `json:"trial,omitempty"`
	Outcome  *Outcome `json:"outcome,omitempty"`
	// Failed are release ids that were refused or returned from; they are not tried again (FR-AGENT-008 alternative
	// flow: no further attempt without a new release).
	Failed []string `json:"failed,omitempty"`
}

// Trial is a new version on probation.
type Trial struct {
	ReleaseID string    `json:"releaseId"`
	Version   string    `json:"version"`
	From      string    `json:"from"` // Current before the trial
	Started   time.Time `json:"started"`
	Starts    int       `json:"starts"`
	Confirmed bool      `json:"confirmed"`
}

// Outcome is a result the worker still has to report to the server.
type Outcome struct {
	ReleaseID string `json:"releaseId"`
	Result    string `json:"result"` // confirmed, rolled_back
	Reason    string `json:"reason,omitempty"`
	Version   string `json:"version,omitempty"`
}

// LoadPlan reads the plan; a missing file is an empty plan.
func LoadPlan(dir string) (Plan, error) {
	var p Plan
	data, err := os.ReadFile(filepath.Join(dir, planFile))
	if errors.Is(err, os.ErrNotExist) {
		return p, nil
	}
	if err != nil {
		return p, err
	}
	err = json.Unmarshal(data, &p)
	return p, err
}

// SavePlan writes the plan in one step.
func SavePlan(dir string, p Plan) error {
	data, err := json.MarshalIndent(p, "", "  ")
	if err != nil {
		return err
	}
	return writeAtomic(filepath.Join(dir, planFile), data)
}

func (p *Plan) failed(id string) bool {
	for _, f := range p.Failed {
		if f == id {
			return true
		}
	}
	return false
}

func (p *Plan) addFailed(id string) {
	if id == "" || p.failed(id) {
		return
	}
	p.Failed = append(p.Failed, id)
	if len(p.Failed) > maxFailed {
		p.Failed = p.Failed[len(p.Failed)-maxFailed:]
	}
}

// ProgramName is the file name of the agent program on this system.
func ProgramName() string {
	if runtime.GOOS == "windows" {
		return "classguard-agent.exe"
	}
	return "classguard-agent"
}

// ProgramPath is the program of a version; "" is the installed program.
func ProgramPath(dir, installed, version string) string {
	if version == "" {
		return installed
	}
	return filepath.Join(dir, versionDir, version, ProgramName())
}

// kept are the files of the data directory that go back on a return to the earlier version. The heartbeat counter
// and the task journal are left out: they never go back (FR-AGENT-008/4, AR-14).
func kept(name string) bool {
	switch name {
	case planFile, versionDir, backupDir, readyFile, confirmedFile, outcomeFile, lockFile, "counter", "tasks.json",
		"launcher.log", "launcher.log.1",
		"agent.log", "agent.log.1":
		return false
	}
	return !strings.HasSuffix(name, ".tmp")
}

// backup copies the state files before a trial.
func backup(dir string) error {
	target := filepath.Join(dir, backupDir)
	if err := os.RemoveAll(target); err != nil {
		return err
	}
	if err := os.MkdirAll(target, 0o700); err != nil {
		return err
	}
	entries, err := os.ReadDir(dir)
	if err != nil {
		return err
	}
	for _, e := range entries {
		if !e.Type().IsRegular() || !kept(e.Name()) {
			continue
		}
		if err := copyFile(filepath.Join(dir, e.Name()), filepath.Join(target, e.Name())); err != nil {
			return err
		}
	}
	return nil
}

// restore puts the copied state files back; files the trial added are left, files it changed are replaced.
func restore(dir string) error {
	source := filepath.Join(dir, backupDir)
	entries, err := os.ReadDir(source)
	if err != nil {
		return err
	}
	for _, e := range entries {
		if !e.Type().IsRegular() || !kept(e.Name()) {
			continue
		}
		data, err := os.ReadFile(filepath.Join(source, e.Name()))
		if err != nil {
			return err
		}
		if err := writeAtomic(filepath.Join(dir, e.Name()), data); err != nil {
			return err
		}
	}
	return nil
}

func copyFile(from, to string) error {
	in, err := os.Open(from)
	if err != nil {
		return err
	}
	defer in.Close()
	out, err := os.OpenFile(to, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}
	if _, err := io.Copy(out, in); err != nil {
		out.Close()
		return err
	}
	if err := out.Sync(); err != nil {
		out.Close()
		return err
	}
	return out.Close()
}

func writeAtomic(path string, data []byte) error {
	tmp := path + ".tmp"
	f, err := os.OpenFile(tmp, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}
	if _, err := f.Write(data); err != nil {
		f.Close()
		return err
	}
	if err := f.Sync(); err != nil {
		f.Close()
		return err
	}
	if err := f.Close(); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}

// cleanup removes version directories other than the current and the previous one (ADR-016: two kept versions).
func cleanup(dir string, p Plan) {
	entries, err := os.ReadDir(filepath.Join(dir, versionDir))
	if err != nil {
		return
	}
	for _, e := range entries {
		name := e.Name()
		if name == p.Current || name == p.Previous || (p.Trial != nil && name == p.Trial.Version) {
			continue
		}
		_ = os.RemoveAll(filepath.Join(dir, versionDir, name))
	}
}

// Remove deletes the update files of the data directory (agent removal, FR-AGENT-010).
func Remove(dir string) error {
	err := errors.Join(os.RemoveAll(filepath.Join(dir, versionDir)), os.RemoveAll(filepath.Join(dir, backupDir)))
	if e := os.Remove(filepath.Join(dir, planFile)); e != nil && !errors.Is(e, os.ErrNotExist) {
		err = errors.Join(err, e)
	}
	return err
}
