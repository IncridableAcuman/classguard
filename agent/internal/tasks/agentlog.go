package tasks

import (
	"errors"
	"io"
	"os"
	"path/filepath"
	"strings"
)

// logTail is how much of the log the command agent_log returns: the server keeps at most 16000 characters.
const logTail = 15000

// agentLog returns the last lines of agent.log (map 6.14, D-251), taking the end of agent.log.1 first when the
// current file is shorter than the tail. It reads only these two files of the data directory and starts at a whole
// line; the server removes control characters.
func (s *System) agentLog() (string, error) {
	if s.LogDir == "" {
		return "", errors.New("the agent writes no log file here")
	}
	current, err := tail(filepath.Join(s.LogDir, "agent.log"), logTail)
	if err != nil && !errors.Is(err, os.ErrNotExist) {
		return "", err
	}
	text := current
	if len(current) < logTail {
		if older, err := tail(filepath.Join(s.LogDir, "agent.log.1"), logTail-len(current)); err == nil {
			text = older + current
		}
	}
	if text == "" {
		return "", errors.New("the log is empty")
	}
	if len(text) > logTail {
		text = text[len(text)-logTail:]
	}
	// Start at a whole line, unless the tail is one long line.
	if i := strings.IndexByte(text, '\n'); i >= 0 && i < len(text)-1 && len(text) == logTail {
		text = text[i+1:]
	}
	return strings.ToValidUTF8(text, ""), nil
}

// tail reads at most n bytes from the end of a file.
func tail(path string, n int) (string, error) {
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	info, err := f.Stat()
	if err != nil {
		return "", err
	}
	start := info.Size() - int64(n)
	if start < 0 {
		start = 0
	}
	if _, err := f.Seek(start, io.SeekStart); err != nil {
		return "", err
	}
	b, err := io.ReadAll(io.LimitReader(f, int64(n)))
	return string(b), err
}
