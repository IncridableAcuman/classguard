// Package state keeps the state file of classguard-backup, which the server shows on the Backup page (D-216). Each
// command updates its own part under a lock, so the log stream and the daily run can write at the same time. The
// file holds no secret and no data of the database.
package state

import (
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
	"time"

	"golang.org/x/sys/unix"

	"uz.classguard/backup/internal/repo"
)

// Result is the outcome of one run of a step.
type Result struct {
	At       time.Time `json:"at"`
	OK       bool      `json:"ok"`
	Message  string    `json:"message,omitempty"`
	Seconds  float64   `json:"seconds,omitempty"`
	Name     string    `json:"name,omitempty"`
	Bytes    int64     `json:"bytes,omitempty"`
	Position string    `json:"position,omitempty"`
}

// State is the content of the file.
type State struct {
	Format        int       `json:"format"`
	UpdatedAt     time.Time `json:"updatedAt"`
	Repository    string    `json:"repository"`
	RetentionDays int       `json:"retentionDays"`
	// Base is the last base backup run, LastGoodBase the last one that succeeded.
	Base         *Result `json:"base,omitempty"`
	LastGoodBase *Result `json:"lastGoodBase,omitempty"`
	BaseCount    int     `json:"baseCount"`
	// OldestPoint is the earliest time a restore can reach (start of the oldest kept base backup).
	OldestPoint *time.Time `json:"oldestPoint,omitempty"`
	// Wal is the last segment written to the folder (complete or unfinished) and when.
	Wal        *Result `json:"wal,omitempty"`
	WalError   *Result `json:"walError,omitempty"`
	Verify     *Result `json:"verify,omitempty"`
	Config     *Result `json:"config,omitempty"`
	Test       *Result `json:"restoreTest,omitempty"`
	Prune      *Result `json:"prune,omitempty"`
	FreeBytes  uint64  `json:"freeBytes,omitempty"`
	TotalBytes uint64  `json:"totalBytes,omitempty"`
}

// Update reads the file, lets change modify it and writes it back, under an exclusive lock.
func Update(path string, change func(*State)) error {
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return err
	}
	lock, err := os.OpenFile(path+".lock", os.O_CREATE|os.O_RDWR, 0o640)
	if err != nil {
		return err
	}
	defer lock.Close()
	if err := unix.Flock(int(lock.Fd()), unix.LOCK_EX); err != nil {
		return err
	}
	defer unix.Flock(int(lock.Fd()), unix.LOCK_UN)
	s, err := Read(path)
	if err != nil && !errors.Is(err, os.ErrNotExist) {
		s = State{} // a damaged file is replaced
	}
	s.Format = 1
	change(&s)
	s.UpdatedAt = time.Now().UTC()
	data, err := json.MarshalIndent(s, "", "  ")
	if err != nil {
		return err
	}
	// Readable by the server's account; no secret inside.
	if err := repo.WriteFileAtomic(path, data, 0o644); err != nil {
		return err
	}
	if os.Geteuid() == 0 {
		repo.OwnLike(filepath.Dir(path), path, path+".lock")
	}
	return nil
}

// Read reads the file.
func Read(path string) (State, error) {
	var s State
	data, err := os.ReadFile(path)
	if err != nil {
		return s, err
	}
	return s, json.Unmarshal(data, &s)
}
