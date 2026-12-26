//go:build unix

package repo

import (
	"os"
	"syscall"

	"golang.org/x/sys/unix"
)

func init() {
	OwnLike = func(ref string, paths ...string) {
		info, err := os.Stat(ref)
		if err != nil {
			return
		}
		st, ok := info.Sys().(*syscall.Stat_t)
		if !ok {
			return
		}
		for _, p := range paths {
			_ = os.Lchown(p, int(st.Uid), int(st.Gid))
		}
	}
	FreeSpace = func(dir string) (uint64, uint64, error) {
		var st unix.Statfs_t
		if err := unix.Statfs(dir, &st); err != nil {
			return 0, 0, err
		}
		return st.Bavail * uint64(st.Bsize), st.Blocks * uint64(st.Bsize), nil
	}
}
