package dnsfilter

import (
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/binary"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"sync"
	"time"

	"uz.classguard/agent/internal/rules"
)

// Site categories (map 8.6, D-263): a list holds, sorted, the first 8 bytes of the SHA-256 of each domain of a
// category ("CGCAT001", the count as 4 bytes, then 8 bytes each, big-endian). A name is in the category when its hash
// or the hash of one of its parent domains is in the list.

var listMagic = []byte("CGCAT001")

// MaxListSize bounds a downloaded list: 10 million domains.
const MaxListSize = 12 + 8*10_000_000

var categoryID = regexp.MustCompile(`^[a-z][a-z_]{1,39}$`)

// CategoryList is one loaded list.
type CategoryList struct {
	hashes []uint64
}

// ParseList reads a list; a list whose hashes are not sorted without repeats is refused.
func ParseList(data []byte) (*CategoryList, error) {
	if len(data) < 12 || !bytes.Equal(data[:8], listMagic) {
		return nil, errors.New("site category list: not a list")
	}
	n := int(binary.BigEndian.Uint32(data[8:12]))
	if len(data) != 12+8*n {
		return nil, errors.New("site category list: the length does not match the count")
	}
	hashes := make([]uint64, n)
	for i := range hashes {
		hashes[i] = binary.BigEndian.Uint64(data[12+8*i:])
		if i > 0 && hashes[i] <= hashes[i-1] {
			return nil, errors.New("site category list: not sorted")
		}
	}
	return &CategoryList{hashes: hashes}, nil
}

// Len is the number of domains of the list.
func (l *CategoryList) Len() int { return len(l.hashes) }

func (l *CategoryList) has(h uint64) bool {
	i := sort.Search(len(l.hashes), func(i int) bool { return l.hashes[i] >= h })
	return i < len(l.hashes) && l.hashes[i] == h
}

// Hash is the first 8 bytes of the SHA-256 of the lower-case name, as the server computes them.
func Hash(name string) uint64 {
	sum := sha256.Sum256([]byte(name))
	return binary.BigEndian.Uint64(sum[:8])
}

// inLists says whether name (lower case, without the final dot) or one of its parent domains is in one of lists.
func inLists(name string, lists []*CategoryList) bool {
	if len(lists) == 0 {
		return false
	}
	for d := name; strings.Contains(d, "."); {
		h := Hash(d)
		for _, l := range lists {
			if l.has(h) {
				return true
			}
		}
		_, d, _ = strings.Cut(d, ".")
	}
	return false
}

// Fetcher downloads a category's list to w (client.SiteCategoryList).
type Fetcher func(ctx context.Context, id string, w io.Writer, limit int64) error

// Lists keeps the lists the signed rules name, in Dir and in memory, and downloads missing ones in the background.
type Lists struct {
	Dir   string
	Fetch Fetcher
	Log   *slog.Logger
	// RetryAfter is the pause after a failed download of a list.
	RetryAfter time.Duration

	mu       sync.Mutex
	loaded   map[string]loadedList
	failedAt map[string]time.Time
	fetching bool
}

type loadedList struct {
	sha  string
	list *CategoryList
}

// Ready gives the lists of want that are here and match their SHA-256, reading them from Dir when needed; it starts
// one download in the background for the others and never waits for the network. Lists no longer wanted leave memory.
func (s *Lists) Ready(ctx context.Context, want map[string]rules.CategoryList, now time.Time) map[string]*CategoryList {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.loaded == nil {
		s.loaded = map[string]loadedList{}
		s.failedAt = map[string]time.Time{}
	}
	for id := range s.loaded {
		if _, ok := want[id]; !ok {
			delete(s.loaded, id)
		}
	}
	ready := map[string]*CategoryList{}
	var missing []string
	for id, w := range want {
		if !categoryID.MatchString(id) {
			continue
		}
		if l, ok := s.loaded[id]; ok && l.sha == w.SHA256 {
			ready[id] = l.list
			continue
		}
		if list, err := s.read(id, w.SHA256); err == nil {
			s.loaded[id] = loadedList{w.SHA256, list}
			ready[id] = list
			continue
		}
		missing = append(missing, id)
	}
	sort.Strings(missing)
	if s.Fetch != nil && !s.fetching {
		retry := s.RetryAfter
		if retry == 0 {
			retry = 5 * time.Minute
		}
		for _, id := range missing {
			if now.Sub(s.failedAt[id]) < retry {
				continue
			}
			s.fetching = true
			go s.download(ctx, id, want[id].SHA256, now)
			break
		}
	}
	return ready
}

func (s *Lists) path(id string) string { return filepath.Join(s.Dir, id+".cgcat") }

func (s *Lists) read(id, sha string) (*CategoryList, error) {
	data, err := os.ReadFile(s.path(id))
	if err != nil {
		return nil, err
	}
	sum := sha256.Sum256(data)
	if hex.EncodeToString(sum[:]) != sha {
		return nil, errors.New("site category list: another version")
	}
	return ParseList(data)
}

func (s *Lists) download(ctx context.Context, id, sha string, now time.Time) {
	err := s.fetchTo(ctx, id, sha)
	s.mu.Lock()
	defer s.mu.Unlock()
	s.fetching = false
	if err != nil {
		s.failedAt[id] = now
		if ctx.Err() == nil && s.Log != nil {
			s.Log.Warn("site category list not downloaded", "category", id, "error", err)
		}
		return
	}
	delete(s.failedAt, id)
	if s.Log != nil {
		s.Log.Info("site category list downloaded", "category", id)
	}
}

func (s *Lists) fetchTo(ctx context.Context, id, sha string) error {
	if err := os.MkdirAll(s.Dir, 0o700); err != nil {
		return err
	}
	tmp, err := os.CreateTemp(s.Dir, id+".*.part")
	if err != nil {
		return err
	}
	defer os.Remove(tmp.Name())
	h := sha256.New()
	err = s.Fetch(ctx, id, io.MultiWriter(tmp, h), MaxListSize+1)
	if cerr := tmp.Close(); err == nil {
		err = cerr
	}
	if err != nil {
		return err
	}
	if got := hex.EncodeToString(h.Sum(nil)); got != sha {
		return fmt.Errorf("the list's SHA-256 %s is not the one of the signed rules", got)
	}
	return os.Rename(tmp.Name(), s.path(id))
}
