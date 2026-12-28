// Package fsutil holds the agent's file helpers that more than one package needs.
package fsutil

import (
	"os"
	"path/filepath"
)

// WriteAtomic replaces path with data so that a crash or power cut leaves either the old or the new content, never a
// cut or empty file: it writes path+".new" with perm, syncs it to the disk, renames it over path, and then syncs the
// folder where the system allows it (Linux; Windows cannot open a folder for that and needs no such step).
func WriteAtomic(path string, data []byte, perm os.FileMode) error {
	tmp := path + ".new"
	f, err := os.OpenFile(tmp, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, perm)
	if err != nil {
		return err
	}
	if _, err := f.Write(data); err != nil {
		f.Close()
		os.Remove(tmp)
		return err
	}
	if err := f.Sync(); err != nil {
		f.Close()
		os.Remove(tmp)
		return err
	}
	if err := f.Close(); err != nil {
		os.Remove(tmp)
		return err
	}
	if err := os.Rename(tmp, path); err != nil {
		os.Remove(tmp)
		return err
	}
	if dir, err := os.Open(filepath.Dir(path)); err == nil {
		_ = dir.Sync() // best effort: the rename is already done
		dir.Close()
	}
	return nil
}
