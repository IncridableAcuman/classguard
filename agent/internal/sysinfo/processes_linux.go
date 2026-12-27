//go:build linux

package sysinfo

import (
	"os"
	"strconv"
	"strings"
	"time"
)

// clockTicks is USER_HZ, 100 on every usual Linux build.
const clockTicks = 100

// readProcesses reads /proc: processor time from stat and memory from statm, per program name; kernel threads (no
// memory of their own) are left out.
func readProcesses() map[string]ProcUse {
	entries, err := os.ReadDir("/proc")
	if err != nil {
		return nil
	}
	page := uint64(os.Getpagesize())
	out := map[string]ProcUse{}
	for _, e := range entries {
		if _, err := strconv.Atoi(e.Name()); err != nil {
			continue
		}
		stat, err := os.ReadFile("/proc/" + e.Name() + "/stat")
		if err != nil {
			continue
		}
		name, cpu, rss, ok := parseStat(string(stat))
		if !ok || rss == 0 {
			continue
		}
		if comm, err := os.ReadFile("/proc/" + e.Name() + "/comm"); err == nil {
			name = strings.TrimSpace(string(comm))
		}
		name = programName(name)
		if name == "" {
			continue
		}
		u := out[name]
		u.CPU += cpu
		u.Memory += rss * page
		out[name] = u
	}
	return out
}

// parseStat reads the name, the processor time (user and system) and the resident pages of /proc/<pid>/stat.
func parseStat(s string) (string, time.Duration, uint64, bool) {
	open, end := strings.IndexByte(s, '('), strings.LastIndexByte(s, ')')
	if open < 0 || end < open {
		return "", 0, 0, false
	}
	f := strings.Fields(s[end+1:])
	// After the name: state is field 3, utime 14, stime 15, rss 24 (1-based over the whole line).
	if len(f) < 22 {
		return "", 0, 0, false
	}
	user, err1 := strconv.ParseUint(f[11], 10, 64)
	system, err2 := strconv.ParseUint(f[12], 10, 64)
	rss, err3 := strconv.ParseInt(f[21], 10, 64)
	if err1 != nil || err2 != nil || err3 != nil || rss < 0 {
		return "", 0, 0, false
	}
	return s[open+1 : end], time.Duration(user+system) * time.Second / clockTicks, uint64(rss), true
}
