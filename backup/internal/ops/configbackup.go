package ops

import (
	"archive/tar"
	"compress/gzip"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
	"time"

	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
)

// ConfigBackup writes the configured files and folders (map 16.8: server settings, TLS material, secret files,
// rules key) as one encrypted tar to config/<time>.tar.age. A missing path is noted, not an error. The private key is
// needed to read it, so secret files are safe in it (D-214).
func (t *Tool) ConfigBackup() error {
	started := t.now()
	name := started.Format(repo.TimeFormat)
	var missing []string
	pr, pw := io.Pipe()
	go func() {
		gz := gzip.NewWriter(pw)
		tw := tar.NewWriter(gz)
		err := func() error {
			for _, root := range t.Config.ConfigPaths {
				if _, err := os.Lstat(root); errors.Is(err, os.ErrNotExist) {
					missing = append(missing, root)
					continue
				}
				if err := addTree(tw, root); err != nil {
					return err
				}
			}
			if err := tw.Close(); err != nil {
				return err
			}
			return gz.Close()
		}()
		pw.CloseWithError(err)
	}()
	_, n, err := t.Repo.Encrypt("config/"+name+".tar.age", pr)
	pr.Close()
	if err == nil && len(t.Config.ConfigPaths) == len(missing) {
		err = errors.New("none of the configured paths exists")
	}
	t.update(func(s *state.State) {
		s.Config = result(started, err)
		s.Config.Name = name
		s.Config.Bytes = n
		if err == nil && len(missing) > 0 {
			s.Config.Message = "not found: " + strings.Join(missing, ", ")
		}
	})
	return err
}

func addTree(tw *tar.Writer, root string) error {
	return filepath.WalkDir(root, func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		info, err := os.Lstat(path)
		if err != nil {
			return err
		}
		link := ""
		if info.Mode()&fs.ModeSymlink != 0 {
			if link, err = os.Readlink(path); err != nil {
				return err
			}
		} else if !info.Mode().IsRegular() && !info.IsDir() {
			return nil // sockets, devices: not configuration
		}
		hdr, err := tar.FileInfoHeader(info, link)
		if err != nil {
			return err
		}
		hdr.Name = strings.TrimPrefix(filepath.ToSlash(path), "/")
		hdr.ModTime = info.ModTime().UTC().Truncate(time.Second)
		if err := tw.WriteHeader(hdr); err != nil {
			return err
		}
		if info.Mode().IsRegular() {
			f, err := os.Open(path)
			if err != nil {
				return fmt.Errorf("%s: %w", path, err)
			}
			defer f.Close()
			_, err = io.Copy(tw, f)
			return err
		}
		return nil
	})
}
