package update

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"log/slog"
	"os"
	"path/filepath"
	"sync"
	"sync/atomic"
)

// Result is what the agent reports about a release (POST /agent/v1/updates/{id}/result).
type Result struct {
	Result  string `json:"result"` // installing, confirmed, rolled_back, refused
	Reason  string `json:"reason,omitempty"`
	Version string `json:"version,omitempty"`
}

// Server is the part of the client the update uses.
type Server interface {
	ReleaseDescription(ctx context.Context, id string) (Signed, error)
	ReleasePackage(ctx context.Context, id string, w io.Writer, limit int64) error
	SendUpdateResult(ctx context.Context, id string, r Result) error
}

// Installer is the worker's side of the update: it takes an offer of the heartbeat, verifies and stores the new
// version and asks the launcher to start it; on the new version it confirms the trial after an accepted heartbeat and
// reports what the launcher decided.
type Installer struct {
	Dir      string
	Version  string // this program's version
	OS, Arch string
	Keys     Keys
	Server   Server
	Log      *slog.Logger
	Launched bool
	// Restart ends this worker so that the launcher starts the new version.
	Restart func()

	reporting atomic.Bool
	mu        sync.Mutex
	busy      bool
	refused   map[string]bool
	warned    bool
	confirmed bool
}

// Trial reports whether this program is a new version on trial: it then does not renew its credential and does not
// apply changed rules (FR-AGENT-008/4).
func (i *Installer) Trial() bool {
	i.mu.Lock()
	done := i.confirmed
	i.mu.Unlock()
	if done {
		return false
	}
	p, err := LoadPlan(i.Dir)
	return err == nil && p.Trial != nil && p.Trial.Version == i.Version
}

// Accepted is called after every accepted heartbeat: it confirms a trial and reports a waiting outcome.
func (i *Installer) Accepted(ctx context.Context) {
	if !i.reporting.CompareAndSwap(false, true) {
		return
	}
	defer i.reporting.Store(false)
	if i.Trial() {
		if err := writeAtomic(filepath.Join(i.Dir, confirmedFile), []byte(i.Version)); err != nil {
			i.Log.Error("trial not confirmed", "error", err)
			return
		}
		i.mu.Lock()
		i.confirmed = true
		i.mu.Unlock()
		p, _ := LoadPlan(i.Dir)
		i.Log.Info("new version confirmed by the server's answer", "version", i.Version)
		if p.Trial != nil {
			i.writeOutcome(Outcome{ReleaseID: p.Trial.ReleaseID, Result: "confirmed", Version: i.Version})
		}
	}
	i.report(ctx)
}

// report sends the outcome the launcher or the trial left; it stays on disk until the server took it.
func (i *Installer) report(ctx context.Context) {
	data, err := os.ReadFile(filepath.Join(i.Dir, outcomeFile))
	if err != nil {
		return
	}
	var o Outcome
	if json.Unmarshal(data, &o) != nil || o.ReleaseID == "" {
		_ = os.Remove(filepath.Join(i.Dir, outcomeFile))
		return
	}
	if err := i.Server.SendUpdateResult(ctx, o.ReleaseID, Result{Result: o.Result, Reason: o.Reason, Version: o.Version}); err != nil {
		i.Log.Warn("update result not sent; it is sent again", "error", err)
		return
	}
	_ = os.Remove(filepath.Join(i.Dir, outcomeFile))
}

func (i *Installer) writeOutcome(o Outcome) {
	data, _ := json.Marshal(o)
	if err := writeAtomic(filepath.Join(i.Dir, outcomeFile), data); err != nil {
		i.Log.Error("update outcome not written", "error", err)
	}
}

// Offer starts the installation of an offered release in the background; a second offer while one runs, an offer
// during a trial and an offer of a release refused before are ignored.
func (i *Installer) Offer(ctx context.Context, id, version string) {
	if id == "" {
		return
	}
	i.mu.Lock()
	if !i.Launched {
		if !i.warned {
			i.Log.Warn("an update is offered, but this worker was not started by the launcher; it is not installed",
				"version", version)
			i.warned = true
		}
		i.mu.Unlock()
		return
	}
	if i.busy || i.refused[id] {
		i.mu.Unlock()
		return
	}
	i.busy = true
	i.mu.Unlock()
	go func() {
		restart := false
		defer func() {
			i.mu.Lock()
			i.busy = false
			i.mu.Unlock()
			if restart && i.Restart != nil {
				i.Restart()
			}
		}()
		restart = i.install(ctx, id)
	}()
}

// install returns true when a new version is ready for the launcher.
func (i *Installer) install(ctx context.Context, id string) bool {
	p, err := LoadPlan(i.Dir)
	if err != nil || p.Trial != nil || p.failed(id) {
		return false
	}
	if _, err := os.Stat(filepath.Join(i.Dir, readyFile)); err == nil {
		return true // stored before; the restart did not happen yet
	}
	signed, err := i.Server.ReleaseDescription(ctx, id)
	if err != nil {
		i.Log.Warn("release description not fetched", "release", id, "error", err)
		return false
	}
	d, err := Verify(signed, i.Keys, i.OS, i.Arch, i.Version)
	if err != nil {
		i.refuse(ctx, id, "", err)
		return false
	}
	if err := i.store(ctx, id, d); err != nil {
		if ctx.Err() != nil {
			return false
		}
		i.refuse(ctx, id, d.Version, err)
		return false
	}
	data, _ := json.Marshal(Ready{ReleaseID: id, Version: d.Version})
	if err := writeAtomic(filepath.Join(i.Dir, readyFile), data); err != nil {
		i.Log.Error("new version not handed to the launcher", "error", err)
		return false
	}
	if err := i.Server.SendUpdateResult(ctx, id, Result{Result: "installing", Version: d.Version}); err != nil {
		i.Log.Warn("update result not sent", "error", err)
	}
	i.Log.Info("new version verified; restarting into it", "version", d.Version)
	return true
}

// store downloads the program into versions/<version> and checks size and checksum before it gets its name.
func (i *Installer) store(ctx context.Context, id string, d Description) error {
	target := filepath.Join(i.Dir, versionDir, d.Version)
	if err := os.MkdirAll(target, 0o700); err != nil {
		return err
	}
	part := filepath.Join(target, ProgramName()+".part")
	f, err := os.OpenFile(part, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o700)
	if err != nil {
		return err
	}
	h := sha256.New()
	counted := &counter{}
	err = i.Server.ReleasePackage(ctx, id, io.MultiWriter(f, h, counted), d.Size+1)
	if err == nil {
		err = f.Sync()
	}
	if e := f.Close(); err == nil {
		err = e
	}
	if err == nil && counted.n != d.Size {
		err = fmt.Errorf("%w: %d bytes, expected %d", ErrSize, counted.n, d.Size)
	}
	if err == nil && hex.EncodeToString(h.Sum(nil)) != d.SHA256 {
		err = ErrChecksum
	}
	if err != nil {
		_ = os.RemoveAll(target)
		return err
	}
	return os.Rename(part, filepath.Join(target, ProgramName()))
}

func (i *Installer) refuse(ctx context.Context, id, version string, err error) {
	i.Log.Error("update refused", "release", id, "error", err)
	i.mu.Lock()
	if i.refused == nil {
		i.refused = map[string]bool{}
	}
	i.refused[id] = true
	i.mu.Unlock()
	if e := i.Server.SendUpdateResult(ctx, id, Result{Result: "refused", Reason: Reason(err), Version: version}); e != nil {
		i.Log.Warn("update result not sent", "error", e)
	}
}

type counter struct{ n int64 }

func (c *counter) Write(p []byte) (int, error) {
	c.n += int64(len(p))
	return len(p), nil
}
