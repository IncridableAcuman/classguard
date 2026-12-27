//go:build linux

package apps

import (
	"bufio"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"syscall"
)

// Linux lists programs from /proc; a program of an account below 1000 (system accounts) or of nobody is not a user's
// program. Allow only is not enforced: a desktop session runs many programs from the system folders.
type Linux struct {
	Proc string // /proc, replaced in tests
}

// Default is the system of this computer.
func Default() System { return &Linux{Proc: "/proc"} }

func (l *Linux) AllowOnly() bool            { return false }
func (l *Linux) Protected(path string) bool { return true }

func (l *Linux) Processes() ([]Process, error) {
	entries, err := os.ReadDir(l.Proc)
	if err != nil {
		return nil, err
	}
	self := os.Getpid()
	var list []Process
	for _, e := range entries {
		pid, err := strconv.Atoi(e.Name())
		if err != nil || pid == self {
			continue
		}
		uid, ok := l.uid(pid)
		if !ok {
			continue
		}
		path, _ := os.Readlink(filepath.Join(l.Proc, e.Name(), "exe"))
		path = strings.TrimSuffix(path, " (deleted)")
		name := filepath.Base(path)
		if path == "" {
			comm, _ := os.ReadFile(filepath.Join(l.Proc, e.Name(), "comm"))
			name = strings.TrimSpace(string(comm))
		}
		list = append(list, Process{PID: pid, Name: name, Path: path, User: uid >= 1000 && uid != 65534})
	}
	return list, nil
}

func (l *Linux) uid(pid int) (int, bool) {
	f, err := os.Open(filepath.Join(l.Proc, strconv.Itoa(pid), "status"))
	if err != nil {
		return 0, false
	}
	defer f.Close()
	s := bufio.NewScanner(f)
	for s.Scan() {
		if fields := strings.Fields(s.Text()); len(fields) >= 2 && fields[0] == "Uid:" {
			uid, err := strconv.Atoi(fields[1])
			return uid, err == nil
		}
	}
	return 0, false
}

func (l *Linux) Stop(pid int) error { return syscall.Kill(pid, syscall.SIGKILL) }
