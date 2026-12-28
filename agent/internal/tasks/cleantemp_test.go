package tasks

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestCleanTempRemovesOnlyOldRegularFiles(t *testing.T) {
	root := t.TempDir()
	outside := t.TempDir()
	now := time.Now()
	old := now.Add(-8 * 24 * time.Hour)
	write := func(path string, at time.Time) {
		t.Helper()
		if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, []byte("12345"), 0o644); err != nil {
			t.Fatal(err)
		}
		if err := os.Chtimes(path, at, at); err != nil {
			t.Fatal(err)
		}
	}
	write(filepath.Join(root, "old.tmp"), old)
	write(filepath.Join(root, "sub", "old2.tmp"), old)
	write(filepath.Join(root, "new.tmp"), now)
	write(filepath.Join(outside, "keep.txt"), old)
	if err := os.Symlink(outside, filepath.Join(root, "link")); err != nil {
		t.Skip("no symlinks here")
	}

	out, err := cleanTemp([]string{root, filepath.Join(root, "missing")}, now)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(out, "Removed 2 files older than 7 days") {
		t.Fatalf("output: %s", out)
	}
	for _, gone := range []string{"old.tmp", filepath.Join("sub", "old2.tmp")} {
		if _, err := os.Stat(filepath.Join(root, gone)); !os.IsNotExist(err) {
			t.Fatalf("%s still there", gone)
		}
	}
	for _, kept := range []string{filepath.Join(root, "new.tmp"), filepath.Join(root, "sub"), filepath.Join(outside, "keep.txt"), filepath.Join(root, "link")} {
		if _, err := os.Lstat(kept); err != nil {
			t.Fatalf("%s removed: %v", kept, err)
		}
	}
}
