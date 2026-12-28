//go:build !windows

package tasks

import (
	"context"
	"errors"
	"os"
	"path/filepath"
)

// find returns the program from the system folders only, never from PATH.
func find(name string) (string, bool) {
	for _, dir := range []string{"/usr/bin", "/bin", "/usr/sbin", "/sbin"} {
		p := filepath.Join(dir, name)
		if info, err := os.Stat(p); err == nil && !info.IsDir() {
			return p, true
		}
	}
	return "", false
}

func catalogCommand(name string) (string, []string, bool) {
	var program string
	var args []string
	switch name {
	case "network_config":
		program, args = "ip", []string{"addr", "show"}
	case "route_table":
		program, args = "ip", []string{"route", "show"}
	case "running_services":
		program, args = "systemctl", []string{"list-units", "--type=service", "--state=running", "--no-pager",
			"--plain", "--no-legend"}
	case "flush_dns":
		program, args = "resolvectl", []string{"flush-caches"}
	default:
		return "", nil, false
	}
	p, ok := find(program)
	return p, args, ok
}

// tempDirs are the system's temporary folders cleaned by clean_temp (D-284).
func tempDirs() []string {
	return []string{"/tmp", "/var/tmp"}
}

// restartSpooler restarts the printing service CUPS through systemd (D-284).
func (s *System) restartSpooler(ctx context.Context) (string, error) {
	p, ok := find("systemctl")
	if !ok {
		return "", errors.New("systemctl not found")
	}
	if _, err := s.exec(ctx, p, "restart", "cups.service"); err != nil {
		return "", err
	}
	return s.exec(ctx, p, "is-active", "cups.service")
}

func (s *System) disks(ctx context.Context) (string, error) {
	p, ok := find("df")
	if !ok {
		return "", errors.New("df not found")
	}
	return s.exec(ctx, p, "-hP", "-x", "tmpfs", "-x", "devtmpfs", "-x", "squashfs")
}

func (s *System) program(ctx context.Context, name string, args ...string) error {
	p, ok := find(name)
	if !ok {
		return errors.New(name + " not found")
	}
	_, err := s.exec(ctx, p, args...)
	return err
}

func (s *System) lock(ctx context.Context) error {
	return s.program(ctx, "loginctl", "lock-sessions")
}

func (s *System) signOut(ctx context.Context) error {
	return s.program(ctx, "loginctl", "terminate-seat", "seat0")
}

func (s *System) power(ctx context.Context, restart bool) error {
	mode := "-h"
	if restart {
		mode = "-r"
	}
	// Scheduled one minute ahead: the result goes to the server before the computer stops.
	return s.program(ctx, "shutdown", mode, "+1", Warning)
}
