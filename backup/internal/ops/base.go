package ops

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"time"

	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
	"uz.classguard/backup/internal/wal"
)

// manifest is the part of backup_manifest that is read here.
type manifest struct {
	SystemIdentifier json.Number `json:"System-Identifier"`
	WALRanges        []struct {
		Timeline uint32 `json:"Timeline"`
		StartLSN string `json:"Start-LSN"`
		EndLSN   string `json:"End-LSN"`
	} `json:"WAL-Ranges"`
}

// Base takes a base backup into the private work folder, checks it with pg_verifybackup, and writes it encrypted to
// the backup folder (D-213, D-214). The log it needs comes from the stream (Stream).
func (t *Tool) Base(ctx context.Context) error {
	started := t.now()
	name := started.Format(repo.TimeFormat)
	info, err := t.base(ctx, name, started)
	t.update(func(s *state.State) {
		s.Base = result(started, err)
		s.Base.Name = name
		s.Base.Seconds = time.Since(started).Seconds()
		if err == nil {
			s.Base.Bytes = info.Bytes
			s.Base.Position = info.StartLSN
			s.LastGoodBase = s.Base
		}
	})
	return err
}

func (t *Tool) base(ctx context.Context, name string, started time.Time) (repo.BaseInfo, error) {
	var info repo.BaseInfo
	work := filepath.Join(t.Config.WorkDir, "base-"+name)
	if err := os.MkdirAll(t.Config.WorkDir, 0o700); err != nil {
		return info, err
	}
	if err := os.Mkdir(work, 0o700); err != nil {
		return info, err
	}
	defer os.RemoveAll(work)
	if _, err := t.run(ctx, "pg_basebackup", "-d", t.Config.Connection, "-D", work, "-Ft", "-X", "none",
		"--checkpoint=fast", "--no-password", "--label=classguard-"+name, "--manifest-checksums=SHA256"); err != nil {
		return info, err
	}
	if _, err := t.run(ctx, "pg_verifybackup", "--no-parse-wal", work); err != nil {
		return info, fmt.Errorf("base backup failed its check: %w", err)
	}
	data, err := os.ReadFile(filepath.Join(work, "backup_manifest"))
	if err != nil {
		return info, err
	}
	var m manifest
	if err := json.Unmarshal(data, &m); err != nil {
		return info, fmt.Errorf("backup_manifest: %w", err)
	}
	if m.SystemIdentifier == "" || len(m.WALRanges) == 0 {
		return info, errors.New("backup_manifest has no system identifier or log range")
	}
	first := m.WALRanges[0]
	start, err := wal.ForLSN(first.Timeline, first.StartLSN, t.Config.SegmentSize())
	if err != nil {
		return info, err
	}
	if err := t.Repo.CheckMarker(m.SystemIdentifier.String(), t.Config.SegmentSize()); err != nil {
		return info, err
	}
	entries, err := os.ReadDir(work)
	if err != nil {
		return info, err
	}
	var files []string
	for _, e := range entries {
		if strings.HasSuffix(e.Name(), ".tar") || e.Name() == "backup_manifest" {
			files = append(files, e.Name())
		}
	}
	sort.Strings(files)
	if len(files) != 2 {
		return info, fmt.Errorf("unexpected files in the base backup (extra tablespaces are not supported): %v", files)
	}
	info = repo.BaseInfo{Name: name, StartedAt: started, Timeline: first.Timeline, StartLSN: first.StartLSN,
		StartSegment: start.Name(t.Config.SegmentSize()), SystemIdentifier: m.SystemIdentifier.String(),
		Files: map[string]string{}}
	for _, f := range files {
		src, err := os.Open(filepath.Join(work, f))
		if err != nil {
			return info, err
		}
		sum, n, err := t.Repo.Encrypt(filepath.Join("base", name, f+".age"), src)
		src.Close()
		if err != nil {
			return info, err
		}
		info.Files[f+".age"] = sum
		info.Bytes += n
	}
	info.FinishedAt = t.now()
	out, _ := json.MarshalIndent(info, "", "  ")
	// Written last: a base backup without info.json is unfinished and never used.
	if err := repo.WriteFileAtomic(filepath.Join(t.Repo.Dir, "base", name, "info.json"), out, 0o640); err != nil {
		return info, err
	}
	t.Log.Info("base backup written", "name", name, "bytes", info.Bytes, "start", info.StartLSN)
	return info, nil
}
