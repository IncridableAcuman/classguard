package tasks

import (
	"fmt"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
	"time"
)

// TempAge is how old a temporary file must be before clean_temp removes it (map 23.4, D-284).
const TempAge = 7 * 24 * time.Hour

// maxTempFiles bounds the work of one clean_temp task.
const maxTempFiles = 200000

// cleanTemp removes regular files older than TempAge from the system's temporary folders (tempDirs). Links are
// never followed or removed, folders stay, files in use are skipped. It reports what was removed and freed.
func cleanTemp(dirs []string, now time.Time) (string, error) {
	var b strings.Builder
	var removed, failed, seen int
	var freed int64
	for _, dir := range dirs {
		info, err := os.Lstat(dir)
		if err != nil || !info.IsDir() {
			continue
		}
		var dirRemoved int
		var dirFreed int64
		_ = filepath.WalkDir(dir, func(path string, d fs.DirEntry, err error) error {
			if err != nil {
				return nil // unreadable folder: skip it
			}
			if seen >= maxTempFiles {
				return filepath.SkipAll
			}
			if d.IsDir() || d.Type()&fs.ModeType != 0 { // folders, links, devices, sockets, pipes
				return nil
			}
			seen++
			fi, err := d.Info()
			if err != nil || now.Sub(fi.ModTime()) < TempAge {
				return nil
			}
			if err := os.Remove(path); err != nil {
				failed++
				return nil
			}
			removed++
			dirRemoved++
			freed += fi.Size()
			dirFreed += fi.Size()
			return nil
		})
		fmt.Fprintf(&b, "%s: %d files, %s\n", dir, dirRemoved, size(dirFreed))
	}
	fmt.Fprintf(&b, "Removed %d files older than %d days, freed %s; %d could not be removed (in use or protected).\n",
		removed, int(TempAge.Hours()/24), size(freed), failed)
	return cut(b.String(), maxOutput), nil
}

func size(n int64) string {
	const mib = 1024 * 1024
	if n >= 1024*mib {
		return fmt.Sprintf("%.1f GB", float64(n)/(1024*mib))
	}
	return fmt.Sprintf("%.1f MB", float64(n)/mib)
}
