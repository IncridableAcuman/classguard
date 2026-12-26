//go:build !windows

package state

import "os"

// DefaultDir is the data directory on other systems (development and the later Linux agent).
const DefaultDir = "/var/lib/classguard"

func makePrivateDir(dir string) error {
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return err
	}
	return os.Chmod(dir, 0o700)
}
