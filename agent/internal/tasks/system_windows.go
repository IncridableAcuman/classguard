//go:build windows

package tasks

import (
	"context"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"

	"golang.org/x/sys/windows"
)

var (
	wtsapi32              = windows.NewLazySystemDLL("wtsapi32.dll")
	procDisconnectSession = wtsapi32.NewProc("WTSDisconnectSession")
	procLogoffSession     = wtsapi32.NewProc("WTSLogoffSession")
)

// system32 is the path of a program in the system folder, never one from PATH.
func system32(name string) string {
	root := os.Getenv("SystemRoot")
	if root == "" {
		root = `C:\Windows`
	}
	return filepath.Join(root, "System32", name)
}

// tempDirs are the system's temporary folders cleaned by clean_temp (D-284): the Windows one and each profile's.
func tempDirs() []string {
	root := os.Getenv("SystemRoot")
	if root == "" {
		root = `C:\Windows`
	}
	dirs := []string{filepath.Join(root, "Temp")}
	drive := os.Getenv("SystemDrive")
	if drive == "" {
		drive = "C:"
	}
	profiles, _ := os.ReadDir(drive + `\Users`)
	for _, p := range profiles {
		if p.IsDir() && p.Type()&os.ModeSymlink == 0 {
			dirs = append(dirs, filepath.Join(drive+`\Users`, p.Name(), "AppData", "Local", "Temp"))
		}
	}
	return dirs
}

// restartSpooler stops and starts the print spooler; net.exe waits for each step (D-284).
func (s *System) restartSpooler(ctx context.Context) (string, error) {
	net := system32("net.exe")
	stopped, _ := s.exec(ctx, net, "stop", "Spooler") // not running is fine
	started, err := s.exec(ctx, net, "start", "Spooler")
	return strings.TrimSpace(stopped + "\n" + started), err
}

func catalogCommand(name string) (string, []string, bool) {
	switch name {
	case "network_config":
		return system32("ipconfig.exe"), []string{"/all"}, true
	case "route_table":
		return system32("route.exe"), []string{"print"}, true
	case "running_services":
		return system32("sc.exe"), []string{"query", "type=", "service", "state=", "active"}, true
	case "flush_dns":
		return system32("ipconfig.exe"), []string{"/flushdns"}, true
	}
	return "", nil, false
}

// disks lists the fixed drives with their free and total space.
func (s *System) disks(context.Context) (string, error) {
	var b strings.Builder
	mask, err := windows.GetLogicalDrives()
	if err != nil {
		return "", err
	}
	for i := range 26 {
		if mask&(1<<i) == 0 {
			continue
		}
		root := string(rune('A'+i)) + `:\`
		p, _ := windows.UTF16PtrFromString(root)
		if windows.GetDriveType(p) != windows.DRIVE_FIXED {
			continue
		}
		var free, total, totalFree uint64
		if err := windows.GetDiskFreeSpaceEx(p, &free, &total, &totalFree); err != nil {
			fmt.Fprintf(&b, "%s not read: %v\n", root, err)
			continue
		}
		fmt.Fprintf(&b, "%s %.1f GB free of %.1f GB\n", root, float64(totalFree)/(1<<30), float64(total)/(1<<30))
	}
	return b.String(), nil
}

func consoleSession() (uint32, error) {
	id := windows.WTSGetActiveConsoleSessionId()
	if id == 0xFFFFFFFF {
		return 0, errors.New("no one is signed in at the computer")
	}
	return id, nil
}

func (s *System) lock(context.Context) error {
	id, err := consoleSession()
	if err != nil {
		return err
	}
	// Disconnecting the console session shows the lock screen; the work stays open.
	if r, _, err := procDisconnectSession.Call(0, uintptr(id), 0); r == 0 {
		return fmt.Errorf("lock: %w", err)
	}
	return nil
}

func (s *System) signOut(context.Context) error {
	id, err := consoleSession()
	if err != nil {
		return err
	}
	if r, _, err := procLogoffSession.Call(0, uintptr(id), 0); r == 0 {
		return fmt.Errorf("sign out: %w", err)
	}
	return nil
}

func (s *System) power(ctx context.Context, restart bool) error {
	mode := "/s"
	if restart {
		mode = "/r"
	}
	// shutdown.exe warns the signed-in person and waits 60 seconds; the result goes to the server meanwhile.
	_, err := s.exec(ctx, system32("shutdown.exe"), mode, "/t", "60", "/c", Warning, "/d", "p:4:1")
	return err
}
