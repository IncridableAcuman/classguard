package ops

import (
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
	"uz.classguard/backup/internal/wal"
)

// Chain is the log of the backup folder as read without the private key.
type Chain struct {
	segSize  uint64
	present  map[wal.Segment]bool
	partial  map[wal.Segment]bool
	next     map[uint32]wal.Next
	newest   uint64
	anyFound bool
}

// ReadChain lists the segments and timeline switches of the folder.
func (t *Tool) ReadChain() (*Chain, error) {
	c := &Chain{segSize: t.Config.SegmentSize(), present: map[wal.Segment]bool{}, partial: map[wal.Segment]bool{},
		next: map[uint32]wal.Next{}}
	names, err := t.Repo.List("wal")
	if err != nil {
		return nil, err
	}
	for _, n := range names {
		base, isPartial := strings.CutSuffix(n, ".partial")
		switch {
		case wal.IsSegment(base):
			s, err := wal.Parse(base, c.segSize)
			if err != nil {
				return nil, err
			}
			if isPartial {
				c.partial[s] = true
			} else {
				c.present[s] = true
			}
			if !c.anyFound || s.Number > c.newest {
				c.newest, c.anyFound = s.Number, true
			}
		case wal.IsHistory(n):
			data, err := os.ReadFile(filepath.Join(t.Repo.Dir, "wal", n+".txt"))
			if err != nil {
				return nil, fmt.Errorf("plain copy of %s missing: %w", n, err)
			}
			sw, err := wal.ParseHistory(string(data))
			if err != nil {
				return nil, err
			}
			var tl uint32
			fmt.Sscanf(n[:8], "%X", &tl)
			if parent, nx, ok := wal.NextFromHistory(tl, sw, c.segSize); ok {
				if old, seen := c.next[parent]; !seen || nx.Timeline > old.Timeline {
					c.next[parent] = nx
				}
			}
		}
	}
	return c, nil
}

// For checks the chain needed by a base backup and returns the files a restore reads, oldest first. Only the
// newest segment may be an unfinished one.
func (c *Chain) For(b repo.BaseInfo) ([]string, wal.Segment, error) {
	start, err := wal.Parse(b.StartSegment, c.segSize)
	if err != nil {
		return nil, wal.Segment{}, err
	}
	if !c.anyFound {
		return nil, wal.Segment{}, &wal.Gap{Missing: start}
	}
	var files []string
	have := func(s wal.Segment) bool {
		switch {
		case c.present[s]:
			files = append(files, s.Name(c.segSize))
			return true
		case c.partial[s] && s.Number == c.newest:
			files = append(files, s.Name(c.segSize)+".partial")
			return true
		}
		return false
	}
	last, err := wal.Chain(start, c.newest, have, c.next)
	return files, last, err
}

// Verify checks every file of the folder against its checksum and the log chain of every kept base backup (D-06,
// D-217). The newest base backup must have a complete chain; an older one with a gap is reported too.
func (t *Tool) Verify() error {
	started := t.now()
	err := t.verify()
	t.update(func(s *state.State) {
		s.Verify = result(started, err)
		s.Verify.Seconds = time.Since(started).Seconds()
	})
	return err
}

func (t *Tool) verify() error {
	if _, err := t.Repo.ReadMarker(); err != nil {
		return fmt.Errorf("marker: %w", err)
	}
	bases, err := t.Repo.Bases()
	if err != nil {
		return err
	}
	if len(bases) == 0 {
		return errors.New("no base backup yet")
	}
	var problems []string
	for _, b := range bases {
		for f := range b.Files {
			if err := t.Repo.Check(filepath.Join("base", b.Name, f)); err != nil {
				problems = append(problems, err.Error())
			}
		}
	}
	for _, sub := range []string{"wal", "config"} {
		names, err := t.Repo.List(sub)
		if err != nil {
			return err
		}
		for _, n := range names {
			if err := t.Repo.Check(sub + "/" + n + ".age"); err != nil {
				problems = append(problems, err.Error())
			}
		}
	}
	chain, err := t.ReadChain()
	if err != nil {
		return err
	}
	for i, b := range bases {
		_, last, err := chain.For(b)
		if err != nil {
			problems = append(problems, fmt.Sprintf("base backup %s: %v", b.Name, err))
			continue
		}
		if i == len(bases)-1 {
			t.Log.Info("chain complete", "base", b.Name, "to", last.Name(t.Config.SegmentSize()))
		}
	}
	if len(problems) > 0 {
		return errors.New(strings.Join(problems, "; "))
	}
	return nil
}
