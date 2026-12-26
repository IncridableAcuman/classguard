package state

import (
	"os"
	"path/filepath"
	"testing"
)

func TestCounterRisesAcrossBlocksAndRestarts(t *testing.T) {
	dir := t.TempDir()
	c, err := OpenCounter(dir)
	if err != nil {
		t.Fatal(err)
	}
	var last uint64
	for range CounterBlock + 5 {
		v, ok := c.Next()
		if !ok || v <= last {
			t.Fatalf("value %d after %d", v, last)
		}
		last = v
	}
	again, err := OpenCounter(dir)
	if err != nil {
		t.Fatal(err)
	}
	if v, _ := again.Next(); v <= last {
		t.Fatalf("after restart %d, before %d", v, last)
	}
	if again.StartID == c.StartID || len(c.StartID) != 32 {
		t.Fatalf("start ids %q %q", c.StartID, again.StartID)
	}
}

func TestACopiedDirectoryCountsFromTheSameMark(t *testing.T) {
	dir := t.TempDir()
	if _, err := OpenCounter(dir); err != nil {
		t.Fatal(err)
	}
	data, _ := os.ReadFile(filepath.Join(dir, counterFile))
	copyDir := t.TempDir()
	_ = os.WriteFile(filepath.Join(copyDir, counterFile), data, 0o600)
	a, _ := OpenCounter(dir)
	b, _ := OpenCounter(copyDir)
	va, _ := a.Next()
	vb, _ := b.Next()
	if va != vb {
		t.Fatalf("copies count %d and %d", va, vb)
	}
}

func TestADamagedCounterFileIsRefused(t *testing.T) {
	dir := t.TempDir()
	_ = os.WriteFile(filepath.Join(dir, counterFile), []byte("x"), 0o600)
	if _, err := OpenCounter(dir); err == nil {
		t.Fatal("accepted")
	}
}
