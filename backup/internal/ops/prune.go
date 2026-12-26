package ops

import (
	"os"
	"path/filepath"
	"strings"
	"time"

	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
	"uz.classguard/backup/internal/wal"
)

// Prune removes what is no longer needed for the window of RetentionDays (D-215): base backups started before the
// window except the newest of them (it starts the window), log segments before the oldest kept base backup, and
// configuration backups and test results before the window except the newest.
func (t *Tool) Prune() error {
	started := t.now()
	removed, oldest, count, err := t.prune(started)
	t.update(func(s *state.State) {
		s.Prune = result(started, err)
		s.Prune.Bytes = int64(removed)
		s.BaseCount = count
		s.OldestPoint = oldest
	})
	return err
}

func (t *Tool) prune(now time.Time) (removed int, oldest *time.Time, count int, err error) {
	bases, err := t.Repo.Bases()
	if err != nil || len(bases) == 0 {
		return 0, nil, len(bases), err
	}
	cutoff := now.Add(-t.Config.Retention())
	keepFrom := 0
	for i, b := range bases {
		if b.StartedAt.Before(cutoff) {
			keepFrom = i // the newest base backup before the window starts it
		}
	}
	for _, b := range bases[:keepFrom] {
		if err := os.RemoveAll(filepath.Join(t.Repo.Dir, "base", b.Name)); err != nil {
			return removed, nil, 0, err
		}
		removed++
		t.Log.Info("base backup removed", "name", b.Name)
	}
	kept := bases[keepFrom:]
	first := kept[0].StartedAt
	start, err := wal.Parse(kept[0].StartSegment, t.Config.SegmentSize())
	if err != nil {
		return removed, nil, len(kept), err
	}
	names, err := t.Repo.List("wal")
	if err != nil {
		return removed, &first, len(kept), err
	}
	for _, n := range names {
		seg := strings.TrimSuffix(n, ".partial")
		if !wal.IsSegment(seg) {
			continue // history files are small and kept
		}
		s, err := wal.Parse(seg, t.Config.SegmentSize())
		if err == nil && s.Number < start.Number {
			if err := t.Repo.Remove("wal/" + n + ".age"); err != nil {
				return removed, &first, len(kept), err
			}
			removed++
		}
	}
	for _, sub := range []string{"config", "tests"} {
		removed += t.pruneDated(sub, cutoff)
	}
	return removed, &first, len(kept), nil
}

// pruneDated removes files named by time before cutoff from sub, keeping the newest one.
func (t *Tool) pruneDated(sub string, cutoff time.Time) int {
	entries, err := os.ReadDir(filepath.Join(t.Repo.Dir, sub))
	if err != nil {
		return 0
	}
	var old []string
	newest := ""
	for _, e := range entries {
		name := e.Name()
		stamp, _, _ := strings.Cut(name, ".")
		at, err := time.Parse(repo.TimeFormat, stamp)
		if err != nil || strings.HasSuffix(name, ".sha256") {
			continue
		}
		if name > newest {
			newest = name
		}
		if at.Before(cutoff) {
			old = append(old, name)
		}
	}
	n := 0
	for _, name := range old {
		if name == newest {
			continue
		}
		path := filepath.Join(t.Repo.Dir, sub, name)
		if os.Remove(path) == nil {
			_ = os.Remove(path + ".sha256")
			n++
		}
	}
	return n
}
