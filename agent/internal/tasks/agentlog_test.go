package tasks

import (
	"context"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestAgentLogReturnsTheLastWholeLinesOfBothFiles(t *testing.T) {
	dir := t.TempDir()
	s := &System{LogDir: dir}
	if _, err := s.Run(context.Background(), "command", "agent_log"); err == nil {
		t.Fatal("no log file must fail the task")
	}
	if err := os.WriteFile(filepath.Join(dir, "agent.log.1"), []byte("old line 1\nold line 2\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(dir, "agent.log"), []byte("new line\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	out, err := s.Run(context.Background(), "command", "agent_log")
	if err != nil || out != "old line 1\nold line 2\nnew line\n" {
		t.Fatalf("got %q, %v", out, err)
	}

	var long strings.Builder
	for i := 0; long.Len() < 3*logTail; i++ {
		long.WriteString("level=INFO msg=\"heartbeat sent\" n=")
		long.WriteString(strings.Repeat("x", i%7))
		long.WriteString("\n")
	}
	long.WriteString("last line\n")
	if err := os.WriteFile(filepath.Join(dir, "agent.log"), []byte(long.String()), 0o600); err != nil {
		t.Fatal(err)
	}
	out, err = s.Run(context.Background(), "command", "agent_log")
	if err != nil || len(out) > logTail || !strings.HasPrefix(out, "level=INFO") || !strings.HasSuffix(out, "last line\n") {
		t.Fatalf("tail: %d bytes, starts %q, %v", len(out), out[:20], err)
	}
	if _, err := (&System{}).Run(context.Background(), "command", "agent_log"); err == nil {
		t.Fatal("without a log directory the task fails")
	}
}
