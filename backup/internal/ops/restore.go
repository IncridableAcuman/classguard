package ops

import (
	"archive/tar"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"strings"

	"filippo.io/age"

	"uz.classguard/backup/internal/repo"
)

// LoadIdentity reads the private key file (offline, given only for a restore, D-214).
func LoadIdentity(path string) (age.Identity, error) {
	f, err := os.Open(path)
	if err != nil {
		return nil, err
	}
	defer f.Close()
	ids, err := age.ParseIdentities(f)
	if err != nil {
		return nil, err
	}
	if len(ids) != 1 {
		return nil, errors.New("the key file must hold one private key")
	}
	return ids[0], nil
}

// Restored is what a restore prepared.
type Restored struct {
	Base  repo.BaseInfo
	Files int
	To    string // newest segment of the chain
}

// Restore prepares target as a data directory that recovers to the newest point of the folder (D-217): it refuses
// when a file the chain needs is missing or damaged (D-31 A), unpacks the base backup and sets restore_command to
// "<tool> wal-fetch". baseName chooses an older base backup; empty means the newest.
func (t *Tool) Restore(identityFile, target, baseName, tool string) (Restored, error) {
	var out Restored
	for _, p := range []string{identityFile, target, tool, t.Repo.Dir} {
		if strings.ContainsAny(p, "'\"\n\\") || !filepath.IsAbs(p) {
			return out, fmt.Errorf("path %q must be absolute and without quotes", p)
		}
	}
	id, err := LoadIdentity(identityFile)
	if err != nil {
		return out, fmt.Errorf("private key: %w", err)
	}
	bases, err := t.Repo.Bases()
	if err != nil {
		return out, err
	}
	if len(bases) == 0 {
		return out, errors.New("no base backup in the folder")
	}
	base := bases[len(bases)-1]
	if baseName != "" {
		found := false
		for _, b := range bases {
			if b.Name == baseName {
				base, found = b, true
			}
		}
		if !found {
			return out, fmt.Errorf("no base backup %s", baseName)
		}
	}
	chain, err := t.ReadChain()
	if err != nil {
		return out, err
	}
	files, last, err := chain.For(base)
	if err != nil {
		return out, fmt.Errorf("refused, the chain is not complete (D-31): %w", err)
	}
	for _, f := range files {
		if err := t.Repo.Check("wal/" + f + ".age"); err != nil {
			return out, fmt.Errorf("refused (D-31): %w", err)
		}
	}
	for f := range base.Files {
		if err := t.Repo.Check(filepath.Join("base", base.Name, f)); err != nil {
			return out, fmt.Errorf("refused (D-31): %w", err)
		}
	}
	if entries, err := os.ReadDir(target); err == nil && len(entries) > 0 {
		return out, fmt.Errorf("%s is not empty", target)
	}
	if err := os.MkdirAll(target, 0o700); err != nil {
		return out, err
	}
	if err := os.Chmod(target, 0o700); err != nil {
		return out, err
	}
	pr, pw := io.Pipe()
	go func() { pw.CloseWithError(t.Repo.Decrypt(filepath.Join("base", base.Name, "base.tar.age"), id, pw)) }()
	err = untar(pr, target)
	pr.CloseWithError(err)
	if err != nil {
		return out, fmt.Errorf("unpacking the base backup: %w", err)
	}
	if err := os.MkdirAll(filepath.Join(target, "pg_wal"), 0o700); err != nil {
		return out, err
	}
	auto, err := os.OpenFile(filepath.Join(target, "postgresql.auto.conf"), os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o600)
	if err != nil {
		return out, err
	}
	_, err = fmt.Fprintf(auto, "\n# classguard-backup restore of base backup %s (remove after the restore)\n"+
		"restore_command = '%s wal-fetch --repository %s --identity %s %%f \"%%p\"'\n"+
		"recovery_target_timeline = 'latest'\n", base.Name, tool, t.Repo.Dir, identityFile)
	if cerr := auto.Close(); err == nil {
		err = cerr
	}
	if err != nil {
		return out, err
	}
	if err := os.WriteFile(filepath.Join(target, "recovery.signal"), nil, 0o600); err != nil {
		return out, err
	}
	return Restored{Base: base, Files: len(files), To: last.Name(t.Config.SegmentSize())}, nil
}

// WalFetch is the restore_command: it writes one log file of the folder to dest. A segment that only exists
// unfinished is given as such (the newest one). Missing returns ErrNotFound: recovery then ends normally.
func WalFetch(r *repo.Repo, identityFile, name, dest string) error {
	id, err := LoadIdentity(identityFile)
	if err != nil {
		return err
	}
	rel := "wal/" + name + ".age"
	if _, err := os.Stat(filepath.Join(r.Dir, rel)); err != nil {
		rel = "wal/" + name + ".partial.age"
		if _, err := os.Stat(filepath.Join(r.Dir, rel)); err != nil {
			return ErrNotFound
		}
	}
	tmp := dest + ".classguard"
	f, err := os.OpenFile(tmp, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}
	if err := r.Decrypt(rel, id, f); err != nil {
		f.Close()
		os.Remove(tmp)
		return err
	}
	if err := f.Close(); err != nil {
		return err
	}
	return os.Rename(tmp, dest)
}

// ErrNotFound means the folder has no such log file.
var ErrNotFound = errors.New("not in the backup folder")

func untar(r io.Reader, target string) error {
	tr := tar.NewReader(r)
	for {
		hdr, err := tr.Next()
		if errors.Is(err, io.EOF) {
			return nil
		}
		if err != nil {
			return err
		}
		name := filepath.Clean(hdr.Name)
		if filepath.IsAbs(name) || name == ".." || strings.HasPrefix(name, "../") {
			return fmt.Errorf("unsafe path %q in the backup", hdr.Name)
		}
		path := filepath.Join(target, name)
		switch hdr.Typeflag {
		case tar.TypeDir:
			if err := os.MkdirAll(path, 0o700); err != nil {
				return err
			}
		case tar.TypeReg:
			if err := os.MkdirAll(filepath.Dir(path), 0o700); err != nil {
				return err
			}
			f, err := os.OpenFile(path, os.O_CREATE|os.O_EXCL|os.O_WRONLY, os.FileMode(hdr.Mode)&0o600|0o600)
			if err != nil {
				return err
			}
			if _, err := io.Copy(f, tr); err != nil {
				f.Close()
				return err
			}
			if err := f.Close(); err != nil {
				return err
			}
		case tar.TypeSymlink:
			// pg_basebackup writes links only for tablespaces, which are refused when the backup is taken.
			return fmt.Errorf("link %q in the base backup is not supported", hdr.Name)
		}
	}
}
