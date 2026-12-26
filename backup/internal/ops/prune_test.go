package ops

import (
	"encoding/json"
	"io"
	"log/slog"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"filippo.io/age"

	"uz.classguard/backup/internal/config"
	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
)

func TestPruneKeepsThe30DayWindowAndItsStart(t *testing.T) {
	root := t.TempDir()
	id, _ := age.GenerateX25519Identity()
	r, err := repo.Open(root, id.Recipient().String())
	must(t, err)
	now := time.Date(2026, 12, 26, 3, 0, 0, 0, time.UTC)
	c := config.Config{Repository: root, StateFile: filepath.Join(root, "..", "state.json"), RetentionDays: 30, SegmentMB: 16}
	tool := &Tool{Config: c, Repo: r, Log: slog.New(slog.NewTextHandler(io.Discard, nil)), Now: func() time.Time { return now }}
	// Base backups 40, 35, 20 and 1 days old, starting at segments 2, 4, 6, 8.
	for i, days := range []int{40, 35, 20, 1} {
		at := now.AddDate(0, 0, -days)
		name := at.Format(repo.TimeFormat)
		must(t, os.MkdirAll(filepath.Join(root, "base", name), 0o750))
		info := repo.BaseInfo{Name: name, StartedAt: at, Timeline: 1,
			StartSegment: "00000001000000000000000" + string(rune('2'+2*i))}
		data, _ := json.Marshal(info)
		must(t, os.WriteFile(filepath.Join(root, "base", name, "info.json"), data, 0o640))
	}
	for _, seg := range []string{"000000010000000000000002", "000000010000000000000003", "000000010000000000000004",
		"000000010000000000000005", "000000010000000000000009.partial", "00000002.history"} {
		_, _, err := r.Encrypt("wal/"+seg+".age", strings.NewReader("x"))
		must(t, err)
	}
	for _, days := range []int{45, 31, 2} {
		_, _, err := r.Encrypt("config/"+now.AddDate(0, 0, -days).Format(repo.TimeFormat)+".tar.age", strings.NewReader("x"))
		must(t, err)
	}
	must(t, tool.Prune())

	bases, _ := r.Bases()
	if len(bases) != 3 || !bases[0].StartedAt.Equal(now.AddDate(0, 0, -35)) {
		t.Fatalf("kept %+v", bases)
	}
	wals, _ := r.List("wal")
	if strings.Join(wals, ",") != "000000010000000000000004,000000010000000000000005,000000010000000000000009.partial,00000002.history" {
		t.Fatalf("wal kept %v", wals)
	}
	configs, _ := r.List("config")
	if len(configs) != 1 {
		t.Fatalf("config kept %v", configs)
	}
	s, err := state.Read(c.StateFile)
	must(t, err)
	if s.BaseCount != 3 || !s.OldestPoint.Equal(now.AddDate(0, 0, -35)) || !s.Prune.OK {
		t.Fatalf("state %+v", s)
	}
}
