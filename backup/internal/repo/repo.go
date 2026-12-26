// Package repo is the backup folder outside the server (D-213). Every file in it is encrypted with the public key
// (age, D-214) before it is written; next to each file a checksum of the encrypted bytes lets the folder be checked
// without the private key. Files appear only complete (written under a temporary name, synced, then renamed).
//
// Layout:
//
//	CLASSGUARD-BACKUP              marker: format and the system identifier of the database
//	base/<time>/base.tar.age       base backup (tar of the data directory, checked with pg_verifybackup)
//	base/<time>/backup_manifest.age
//	base/<time>/info.json          start position, timeline, sizes (no data)
//	wal/<segment>.age              complete log segments and timeline history files
//	wal/<segment>.partial.age      the newest unfinished segment, replaced at least every minute (D-22)
//	config/<time>.tar.age          configuration files (map 16.8)
//	tests/<time>.json              results of restore tests
//
// Each .age file has a <name>.sha256 file beside it.
package repo

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"time"

	"filippo.io/age"
)

const (
	// Marker is the file that names the database a folder belongs to.
	Marker = "CLASSGUARD-BACKUP"
	// TimeFormat names base backups, configuration backups and tests.
	TimeFormat = "20060102T150405Z"
)

// Repo is an open backup folder.
type Repo struct {
	Dir       string
	Recipient age.Recipient
}

// MarkerInfo is the content of the marker file.
type MarkerInfo struct {
	Format           int    `json:"format"`
	SystemIdentifier string `json:"systemIdentifier"`
	SegmentSize      uint64 `json:"segmentSize"`
	CreatedAt        string `json:"createdAt"`
}

// BaseInfo describes one base backup; it holds no data of the database.
type BaseInfo struct {
	Name             string            `json:"name"`
	StartedAt        time.Time         `json:"startedAt"`
	FinishedAt       time.Time         `json:"finishedAt"`
	Timeline         uint32            `json:"timeline"`
	StartLSN         string            `json:"startLsn"`
	StartSegment     string            `json:"startSegment"`
	SystemIdentifier string            `json:"systemIdentifier"`
	Bytes            int64             `json:"bytes"`
	Files            map[string]string `json:"files"` // encrypted file name to its checksum
}

// Open opens the folder, which must exist (a mounted disk or share): a missing folder is never created, so a
// share that is not mounted is noticed instead of filling the server's own disk.
func Open(dir, recipient string) (*Repo, error) {
	info, err := os.Stat(dir)
	if err != nil {
		return nil, fmt.Errorf("backup folder: %w", err)
	}
	if !info.IsDir() {
		return nil, fmt.Errorf("backup folder %s is not a directory", dir)
	}
	r := &Repo{Dir: dir}
	if recipient != "" {
		rc, err := age.ParseX25519Recipient(strings.TrimSpace(recipient))
		if err != nil {
			return nil, fmt.Errorf("public key: %w", err)
		}
		r.Recipient = rc
	}
	return r, nil
}

// CheckMarker writes the marker on first use and refuses a folder of another database.
func (r *Repo) CheckMarker(systemID string, segmentSize uint64) error {
	path := filepath.Join(r.Dir, Marker)
	data, err := os.ReadFile(path)
	if errors.Is(err, os.ErrNotExist) {
		m := MarkerInfo{Format: 1, SystemIdentifier: systemID, SegmentSize: segmentSize,
			CreatedAt: time.Now().UTC().Format(time.RFC3339)}
		out, _ := json.MarshalIndent(m, "", "  ")
		return WriteFileAtomic(path, out, 0o644)
	}
	if err != nil {
		return err
	}
	var m MarkerInfo
	if err := json.Unmarshal(data, &m); err != nil {
		return fmt.Errorf("marker unreadable: %w", err)
	}
	if m.SystemIdentifier != systemID {
		return fmt.Errorf("the backup folder belongs to database %s, not %s: use another folder", m.SystemIdentifier, systemID)
	}
	if m.SegmentSize != segmentSize {
		return fmt.Errorf("segment size %d differs from the folder's %d", segmentSize, m.SegmentSize)
	}
	return nil
}

// ReadMarker reads the marker.
func (r *Repo) ReadMarker() (MarkerInfo, error) {
	var m MarkerInfo
	data, err := os.ReadFile(filepath.Join(r.Dir, Marker))
	if err != nil {
		return m, err
	}
	return m, json.Unmarshal(data, &m)
}

// Encrypt writes src encrypted to rel (a path in the folder) with its checksum and returns the checksum and size.
func (r *Repo) Encrypt(rel string, src io.Reader) (string, int64, error) {
	if r.Recipient == nil {
		return "", 0, errors.New("no public key configured")
	}
	path := filepath.Join(r.Dir, rel)
	if err := os.MkdirAll(filepath.Dir(path), 0o750); err != nil {
		return "", 0, err
	}
	tmp, err := os.CreateTemp(filepath.Dir(path), ".tmp-*")
	if err != nil {
		return "", 0, err
	}
	defer os.Remove(tmp.Name())
	h := sha256.New()
	counter := &countWriter{w: io.MultiWriter(tmp, h)}
	w, err := age.Encrypt(counter, r.Recipient)
	if err != nil {
		tmp.Close()
		return "", 0, err
	}
	if _, err := io.Copy(w, src); err != nil {
		tmp.Close()
		return "", 0, err
	}
	if err := w.Close(); err != nil {
		tmp.Close()
		return "", 0, err
	}
	if err := tmp.Chmod(0o640); err != nil {
		tmp.Close()
		return "", 0, err
	}
	if err := tmp.Sync(); err != nil {
		tmp.Close()
		return "", 0, err
	}
	if err := tmp.Close(); err != nil {
		return "", 0, err
	}
	sum := hex.EncodeToString(h.Sum(nil))
	if err := WriteFileAtomic(path+".sha256", []byte(sum+"  "+filepath.Base(path)+"\n"), 0o640); err != nil {
		return "", 0, err
	}
	if err := os.Rename(tmp.Name(), path); err != nil {
		return "", 0, err
	}
	r.own(filepath.Dir(path), path, path+".sha256")
	return sum, counter.n, syncDir(filepath.Dir(path))
}

// Decrypt writes the plain content of rel to dst after checking its checksum.
func (r *Repo) Decrypt(rel string, identity age.Identity, dst io.Writer) error {
	path := filepath.Join(r.Dir, rel)
	if err := r.Check(rel); err != nil {
		return err
	}
	f, err := os.Open(path)
	if err != nil {
		return err
	}
	defer f.Close()
	rd, err := age.Decrypt(f, identity)
	if err != nil {
		return fmt.Errorf("%s: %w", rel, err)
	}
	_, err = io.Copy(dst, rd)
	return err
}

// Check compares the checksum of the encrypted file rel with the one beside it.
func (r *Repo) Check(rel string) error {
	path := filepath.Join(r.Dir, rel)
	want, err := os.ReadFile(path + ".sha256")
	if err != nil {
		return fmt.Errorf("%s: checksum missing: %w", rel, err)
	}
	f, err := os.Open(path)
	if err != nil {
		return err
	}
	defer f.Close()
	h := sha256.New()
	if _, err := io.Copy(h, f); err != nil {
		return err
	}
	fields := strings.Fields(string(want))
	if len(fields) == 0 || fields[0] != hex.EncodeToString(h.Sum(nil)) {
		return fmt.Errorf("%s: checksum does not match (damaged)", rel)
	}
	return nil
}

// Remove deletes a file of the folder with its checksum.
func (r *Repo) Remove(rel string) error {
	path := filepath.Join(r.Dir, rel)
	err1 := os.Remove(path)
	err2 := os.Remove(path + ".sha256")
	if err1 != nil && !errors.Is(err1, os.ErrNotExist) {
		return err1
	}
	if err2 != nil && !errors.Is(err2, os.ErrNotExist) {
		return err2
	}
	return nil
}

// List gives the names of the .age files of a folder of the backup (without the suffix), sorted.
func (r *Repo) List(sub string) ([]string, error) {
	entries, err := os.ReadDir(filepath.Join(r.Dir, sub))
	if errors.Is(err, os.ErrNotExist) {
		return nil, nil
	}
	if err != nil {
		return nil, err
	}
	var out []string
	for _, e := range entries {
		if name, ok := strings.CutSuffix(e.Name(), ".age"); ok && !e.IsDir() {
			out = append(out, name)
		}
	}
	sort.Strings(out)
	return out, nil
}

// Bases gives the base backups, oldest first; an unfinished one (no info.json) is left out.
func (r *Repo) Bases() ([]BaseInfo, error) {
	entries, err := os.ReadDir(filepath.Join(r.Dir, "base"))
	if errors.Is(err, os.ErrNotExist) {
		return nil, nil
	}
	if err != nil {
		return nil, err
	}
	var out []BaseInfo
	for _, e := range entries {
		if !e.IsDir() {
			continue
		}
		data, err := os.ReadFile(filepath.Join(r.Dir, "base", e.Name(), "info.json"))
		if err != nil {
			continue
		}
		var b BaseInfo
		if json.Unmarshal(data, &b) == nil {
			out = append(out, b)
		}
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Name < out[j].Name })
	return out, nil
}

// WriteFileAtomic writes a small file under a temporary name and renames it.
func WriteFileAtomic(path string, data []byte, mode os.FileMode) error {
	tmp, err := os.CreateTemp(filepath.Dir(path), ".tmp-*")
	if err != nil {
		return err
	}
	defer os.Remove(tmp.Name())
	if _, err := tmp.Write(data); err != nil {
		tmp.Close()
		return err
	}
	if err := tmp.Chmod(mode); err != nil {
		tmp.Close()
		return err
	}
	if err := tmp.Sync(); err != nil {
		tmp.Close()
		return err
	}
	if err := tmp.Close(); err != nil {
		return err
	}
	return os.Rename(tmp.Name(), path)
}

// own gives files written as root (the configuration backup, which must read every secret folder) to the owner
// of the backup folder, so the backup account can check and remove them later.
func (r *Repo) own(paths ...string) {
	if os.Geteuid() != 0 {
		return
	}
	OwnLike(r.Dir, paths...)
}

// OwnLike is filled per system: it gives paths the owner and group of ref.
var OwnLike = func(ref string, paths ...string) {}

// FreeSpace is filled per system (statfs).
var FreeSpace = func(dir string) (free, total uint64, err error) { return 0, 0, errors.New("not available") }

func syncDir(dir string) error {
	d, err := os.Open(dir)
	if err != nil {
		return err
	}
	defer d.Close()
	return d.Sync()
}

type countWriter struct {
	w io.Writer
	n int64
}

func (c *countWriter) Write(p []byte) (int, error) {
	n, err := c.w.Write(p)
	c.n += int64(n)
	return n, err
}
