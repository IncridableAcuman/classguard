package state

import (
	"crypto/rand"
	"encoding/hex"
	"errors"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
)

// CounterBlock is how many heartbeat counter values one write to the disk reserves.
const CounterBlock = 1000

const counterFile = "counter"

// Counter gives the rising heartbeat counter of copy detection (FR-DEV-003). The highest reserved value is kept in
// the data directory, a block at a time, so the counter keeps rising across restarts with few writes. A copied
// system or a restored snapshot starts from the same or an older mark, and its counter falls behind the server's:
// the server marks the device as a suspected copy.
type Counter struct {
	mu    sync.Mutex
	path  string
	next  uint64
	limit uint64
	// StartID names this start of the agent.
	StartID string
}

// OpenCounter reads the mark and reserves the first block of this start.
func OpenCounter(dir string) (*Counter, error) {
	id := make([]byte, 16)
	if _, err := rand.Read(id); err != nil {
		return nil, err
	}
	c := &Counter{path: filepath.Join(dir, counterFile), StartID: hex.EncodeToString(id)}
	mark := uint64(0)
	data, err := os.ReadFile(c.path)
	switch {
	case errors.Is(err, os.ErrNotExist):
	case err != nil:
		return nil, err
	default:
		if mark, err = strconv.ParseUint(strings.TrimSpace(string(data)), 10, 63); err != nil {
			return nil, errors.New("counter file is damaged")
		}
	}
	if err := c.reserve(mark); err != nil {
		return nil, err
	}
	return c, nil
}

func (c *Counter) reserve(from uint64) error {
	limit := from + CounterBlock
	if err := write(c.path, []byte(strconv.FormatUint(limit, 10)+"\n")); err != nil {
		return err
	}
	c.next, c.limit = from+1, limit
	return nil
}

// Next returns the next value; ok is false when a new block could not be written (the heartbeat then goes without a
// counter rather than with one that could repeat).
func (c *Counter) Next() (value uint64, ok bool) {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.next > c.limit {
		if err := c.reserve(c.limit); err != nil {
			return 0, false
		}
	}
	value = c.next
	c.next++
	return value, true
}
