//go:build windows

package apps

import (
	"os"
	"path/filepath"
	"strings"
	"unsafe"

	"golang.org/x/sys/windows"
)

// Windows lists programs with a process snapshot; a program in session 0 (services) is not a user's program.
type Windows struct {
	protected []string
}

// Default is the system of this computer.
func Default() System {
	w := &Windows{}
	add := func(dir string) {
		if dir != "" {
			w.protected = append(w.protected, strings.ToLower(strings.TrimRight(dir, `\`))+`\`)
		}
	}
	add(os.Getenv("SystemRoot"))
	if exe, err := os.Executable(); err == nil {
		add(filepath.Dir(exe))
	}
	for _, base := range []string{os.Getenv("ProgramFiles"), os.Getenv("ProgramFiles(x86)")} {
		if base == "" {
			continue
		}
		add(filepath.Join(base, "Windows Defender"))
		add(filepath.Join(base, "Common Files", "microsoft shared", "ink"))
		add(filepath.Join(base, "Microsoft", "EdgeWebView"))
	}
	return w
}

func (w *Windows) AllowOnly() bool { return true }

func (w *Windows) Protected(path string) bool {
	p := strings.ToLower(path)
	for _, dir := range w.protected {
		if strings.HasPrefix(p, dir) {
			return true
		}
	}
	return false
}

func (w *Windows) Processes() ([]Process, error) {
	snapshot, err := windows.CreateToolhelp32Snapshot(windows.TH32CS_SNAPPROCESS, 0)
	if err != nil {
		return nil, err
	}
	defer windows.CloseHandle(snapshot)
	var entry windows.ProcessEntry32
	entry.Size = uint32(unsafe.Sizeof(entry))
	var list []Process
	self := uint32(os.Getpid())
	for err = windows.Process32First(snapshot, &entry); err == nil; err = windows.Process32Next(snapshot, &entry) {
		if entry.ProcessID == 0 || entry.ProcessID == self {
			continue
		}
		var session uint32
		if windows.ProcessIdToSessionId(entry.ProcessID, &session) != nil {
			continue
		}
		list = append(list, Process{PID: int(entry.ProcessID), Name: windows.UTF16ToString(entry.ExeFile[:]),
			Path: imagePath(entry.ProcessID), User: session != 0})
	}
	return list, nil
}

func (w *Windows) Stop(pid int) error {
	h, err := windows.OpenProcess(windows.PROCESS_TERMINATE, false, uint32(pid))
	if err != nil {
		return err
	}
	defer windows.CloseHandle(h)
	return windows.TerminateProcess(h, 1)
}

func imagePath(pid uint32) string {
	h, err := windows.OpenProcess(windows.PROCESS_QUERY_LIMITED_INFORMATION, false, pid)
	if err != nil {
		return ""
	}
	defer windows.CloseHandle(h)
	buf := make([]uint16, windows.MAX_LONG_PATH)
	size := uint32(len(buf))
	if windows.QueryFullProcessImageName(h, 0, &buf[0], &size) != nil {
		return ""
	}
	return windows.UTF16ToString(buf[:size])
}
