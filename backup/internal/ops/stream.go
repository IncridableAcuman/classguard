package ops

import (
	"bytes"
	"context"
	"crypto/sha256"
	"errors"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strings"
	"time"

	"uz.classguard/backup/internal/state"
	"uz.classguard/backup/internal/wal"
)

// Stream receives the write-ahead log continuously with pg_receivewal through the replication slot, and writes
// every complete segment, every history file and, every ShipSeconds, the unfinished segment encrypted to the backup
// folder (D-22: at most 5 minutes of loss; with the default 30 seconds far less). It runs until ctx ends.
func (t *Tool) Stream(ctx context.Context) error {
	spool := filepath.Join(t.Config.WorkDir, "wal")
	if err := os.MkdirAll(spool, 0o700); err != nil {
		return err
	}
	if _, err := t.run(ctx, "pg_receivewal", "--create-slot", "--if-not-exists", "--slot="+t.Config.Slot,
		"-d", t.Config.Connection, "--no-password"); err != nil {
		t.update(func(s *state.State) { s.WalError = result(t.now(), err) })
		return err
	}
	done := make(chan struct{})
	go func() {
		defer close(done)
		for ctx.Err() == nil {
			cmd := exec.CommandContext(ctx, t.Config.Program("pg_receivewal"), "-D", spool,
				"--slot="+t.Config.Slot, "-d", t.Config.Connection, "--no-password", "--no-loop")
			cmd.Env = t.Config.Env()
			var errOut bytes.Buffer
			cmd.Stderr = &errOut
			t.streaming.Store(true)
			err := cmd.Run()
			t.streaming.Store(false)
			if ctx.Err() != nil {
				return
			}
			t.Log.Warn("log stream stopped; starting again in 10 seconds", "error", err, "output", tail(errOut.String(), 400))
			t.update(func(s *state.State) {
				s.WalError = result(t.now(), errors.New("log stream stopped: "+tail(errOut.String(), 400)))
			})
			select {
			case <-ctx.Done():
				return
			case <-time.After(10 * time.Second):
			}
		}
	}()
	ticker := time.NewTicker(time.Duration(t.Config.ShipSeconds) * time.Second)
	defer ticker.Stop()
	last := map[string][32]byte{}
	for {
		select {
		case <-ctx.Done():
			<-done
			t.Ship(spool, last) // the last state before stopping
			return nil
		case <-ticker.C:
			t.Ship(spool, last)
		}
	}
}

// Ship writes what the stream has received to the backup folder; sent keeps the checksum of the last unfinished
// segment written, so an unchanged one is not written again.
func (t *Tool) Ship(spool string, sent map[string][32]byte) {
	entries, err := os.ReadDir(spool)
	if err != nil {
		t.Log.Error("log folder unreadable", "error", err)
		return
	}
	var complete, partial []string
	for _, e := range entries {
		n := e.Name()
		switch {
		case wal.IsSegment(n) || wal.IsHistory(n):
			complete = append(complete, n)
		case strings.HasSuffix(n, ".partial") && wal.IsSegment(strings.TrimSuffix(n, ".partial")):
			partial = append(partial, n)
		}
	}
	sort.Strings(complete)
	sort.Strings(partial)
	var newest string
	var failure error
	for _, n := range complete {
		if _, err := os.Stat(filepath.Join(t.Repo.Dir, "wal", n+".age")); err == nil {
			continue
		}
		if err := t.shipFile(filepath.Join(spool, n), "wal/"+n+".age"); err != nil {
			failure = err
			break
		}
		if wal.IsHistory(n) {
			// A plain copy, so the chain can be checked without the private key; it holds only positions.
			if data, err := os.ReadFile(filepath.Join(spool, n)); err == nil {
				_ = os.WriteFile(filepath.Join(t.Repo.Dir, "wal", n+".txt"), data, 0o640)
			}
			continue
		}
		newest = n
		_ = t.Repo.Remove("wal/" + n + ".partial.age")
	}
	// Keep the newest complete segment in the spool: pg_receivewal continues after it when it starts again.
	var segs []string
	for _, n := range complete {
		if wal.IsSegment(n) {
			segs = append(segs, n)
		}
	}
	if failure == nil {
		for i, n := range segs {
			if i < len(segs)-1 {
				_ = os.Remove(filepath.Join(spool, n))
			}
		}
	}
	for _, n := range partial {
		if failure != nil {
			break
		}
		data, err := os.ReadFile(filepath.Join(spool, n))
		if err != nil {
			continue // finished meanwhile
		}
		sum := sha256.Sum256(data)
		if sent[n] == sum {
			continue
		}
		if _, _, err := t.Repo.Encrypt("wal/"+n+".age", bytes.NewReader(data)); err != nil {
			failure = err
			break
		}
		sent[n] = sum
		newest = n
	}
	if failure != nil {
		t.Log.Error("log not written to the backup folder", "error", failure)
		t.update(func(s *state.State) { s.WalError = result(t.now(), failure) })
		return
	}
	switch {
	case newest != "":
		t.update(func(s *state.State) {
			s.Wal = &state.Result{At: t.now(), OK: true, Name: newest}
			s.WalError = nil
		})
	case t.streaming.Load():
		// Nothing new (a quiet database), but the stream is connected: everything received is in the folder.
		t.update(func(s *state.State) {
			if s.Wal == nil {
				s.Wal = &state.Result{OK: true}
			}
			s.Wal.At = t.now()
			s.WalError = nil
		})
	}
}

func (t *Tool) shipFile(path, rel string) error {
	f, err := os.Open(path)
	if err != nil {
		return err
	}
	defer f.Close()
	_, _, err = t.Repo.Encrypt(rel, f)
	return err
}
