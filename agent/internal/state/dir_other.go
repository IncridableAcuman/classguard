//go:build !windows

package state

import (
	"errors"
	"fmt"
	"os"
	"syscall"
)

// DefaultDir is the data directory on other systems (development and the later Linux agent).
const DefaultDir = "/var/lib/classguard"

func makeDir(dir string) error {
	err := os.Mkdir(dir, 0o700)
	if err != nil && !errors.Is(err, os.ErrExist) {
		return err
	}
	return nil
}

// checkDir refuses a link, something that is not a directory, and a directory of another user.
func checkDir(dir string) error {
	info, err := os.Lstat(dir)
	if err != nil {
		return err
	}
	if info.Mode()&os.ModeSymlink != 0 || !info.IsDir() {
		return fmt.Errorf("%w: %s is not a plain directory", ErrUntrustedDir, dir)
	}
	if st, ok := info.Sys().(*syscall.Stat_t); ok && int(st.Uid) != os.Geteuid() {
		return fmt.Errorf("%w: %s belongs to user %d", ErrUntrustedDir, dir, st.Uid)
	}
	return os.Chmod(dir, 0o700)
}

func openDir(string) error { return nil }

func closeDir(dir string) error { return os.Chmod(dir, 0o700) }
