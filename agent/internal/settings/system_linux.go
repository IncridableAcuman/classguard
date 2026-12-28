//go:build linux

package settings

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"strconv"
	"strings"
	"time"
)

// linux manages the firewall through ufw (Ubuntu, Mint, Debian with ufw) or else firewalld (Fedora, openSUSE), and
// the screen lock of GNOME through a locked dconf system database, which a user cannot change (D-253). A computer
// with neither firewall tool, or without dconf, reports the setting as not supported.
type linux struct {
	root string                                                                 // "/" on a computer
	run  func(ctx context.Context, name string, args ...string) (string, error) // runs a program
	has  func(name string) bool                                                 // whether the program is installed
}

// Default is the system of this computer.
func Default() System {
	return linux{root: "/", run: runProgram, has: func(name string) bool {
		_, err := exec.LookPath(name)
		return err == nil
	}}
}

func runProgram(ctx context.Context, name string, args ...string) (string, error) {
	ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
	defer cancel()
	cmd := exec.CommandContext(ctx, name, args...)
	cmd.Env = append(os.Environ(), "LC_ALL=C")
	out, err := cmd.CombinedOutput()
	if err != nil {
		return "", fmt.Errorf("%s %s: %w: %s", name, strings.Join(args, " "), err, strings.TrimSpace(string(out)))
	}
	return strings.TrimSpace(string(out)), nil
}

const (
	absent     = "absent"
	ufwOff     = "ufw:inactive"
	firewalldO = "firewalld:inactive"
	dconfKeys  = "etc/dconf/db/local.d/00-classguard"
	dconfLocks = "etc/dconf/db/local.d/locks/00-classguard"
	dconfUser  = "etc/dconf/profile/user"
)

// remoteUnits are the services through which this computer is reached remotely.
var remoteUnits = []string{"ssh", "sshd", "xrdp", "x11vnc", "vncserver", "tigervncserver", "anydesk", "teamviewerd",
	"rustdesk"}

func (linux) Desired(setting string, value json.RawMessage) (string, error) {
	switch setting {
	case Firewall:
		if string(value) != "true" {
			return "", fmt.Errorf("firewall value %s not understood", string(value))
		}
		return "on", nil
	case ScreenLock:
		m, err := minutes(value)
		if err != nil {
			return "", err
		}
		return strconv.Itoa(m * 60), nil
	}
	return "", ErrUnsupported
}

func (s linux) firewallTool() string {
	switch {
	case s.has("ufw"):
		return "ufw"
	case s.has("firewall-cmd"):
		return "firewalld"
	}
	return ""
}

func (s linux) Read(ctx context.Context, setting string) (string, error) {
	switch setting {
	case Firewall:
		switch s.firewallTool() {
		case "ufw":
			out, err := s.run(ctx, "ufw", "status")
			if err != nil {
				return "", err
			}
			if strings.HasPrefix(out, "Status: active") {
				return "on", nil
			}
			return ufwOff, nil
		case "firewalld":
			// is-active answers with an exit code; its text is enough.
			out, _ := s.run(ctx, "systemctl", "is-active", "firewalld")
			if out == "active" {
				return "on", nil
			}
			return firewalldO, nil
		}
		return "", ErrUnsupported
	case ScreenLock:
		if !s.has("dconf") {
			return "", ErrUnsupported
		}
		data, err := os.ReadFile(filepath.Join(s.root, dconfKeys))
		if errors.Is(err, os.ErrNotExist) {
			return absent, nil
		}
		if err != nil {
			return "", err
		}
		for _, line := range strings.Split(string(data), "\n") {
			if v, ok := strings.CutPrefix(strings.TrimSpace(line), "idle-delay=uint32 "); ok {
				return v, nil
			}
		}
		return absent, nil
	}
	return "", ErrUnsupported
}

func (s linux) Write(ctx context.Context, setting, state string) error {
	switch setting {
	case Firewall:
		var err error
		switch state {
		case "on":
			switch s.firewallTool() {
			case "ufw":
				_, err = s.run(ctx, "ufw", "--force", "enable")
			case "firewalld":
				_, err = s.run(ctx, "systemctl", "enable", "--now", "firewalld")
			default:
				err = ErrUnsupported
			}
		case ufwOff:
			_, err = s.run(ctx, "ufw", "disable")
		case firewalldO:
			_, err = s.run(ctx, "systemctl", "disable", "--now", "firewalld")
		default:
			err = fmt.Errorf("kept firewall state %q not understood", state)
		}
		return err
	case ScreenLock:
		if state == absent {
			for _, f := range []string{dconfKeys, dconfLocks} {
				if err := os.Remove(filepath.Join(s.root, f)); err != nil && !errors.Is(err, os.ErrNotExist) {
					return err
				}
			}
			_, err := s.run(ctx, "dconf", "update")
			return err
		}
		secs, err := strconv.ParseUint(state, 10, 32)
		if err != nil {
			return fmt.Errorf("screen-lock state %q not understood", state)
		}
		if err := s.profile(); err != nil {
			return err
		}
		keys := fmt.Sprintf("# Written by the Guardix agent: the screen-lock time of the organization's policy.\n"+
			"[org/gnome/desktop/session]\nidle-delay=uint32 %d\n\n"+
			"[org/gnome/desktop/screensaver]\nlock-enabled=true\nlock-delay=uint32 0\n", secs)
		locks := "/org/gnome/desktop/session/idle-delay\n/org/gnome/desktop/screensaver/lock-enabled\n" +
			"/org/gnome/desktop/screensaver/lock-delay\n"
		if err := writeRootFile(filepath.Join(s.root, dconfKeys), keys); err != nil {
			return err
		}
		if err := writeRootFile(filepath.Join(s.root, dconfLocks), locks); err != nil {
			return err
		}
		_, err = s.run(ctx, "dconf", "update")
		return err
	}
	return ErrUnsupported
}

// profile makes the user profile of dconf read the system database "local"; it creates the standard profile when
// there is none and refuses one that leaves "local" out (another tool's choice).
func (s linux) profile() error {
	path := filepath.Join(s.root, dconfUser)
	data, err := os.ReadFile(path)
	if errors.Is(err, os.ErrNotExist) {
		return writeRootFile(path, "user-db:user\nsystem-db:local\n")
	}
	if err != nil {
		return err
	}
	for _, line := range strings.Split(string(data), "\n") {
		if strings.TrimSpace(line) == "system-db:local" {
			return nil
		}
	}
	return fmt.Errorf("%s does not read system-db:local", "/"+dconfUser)
}

func writeRootFile(path, content string) error {
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return err
	}
	tmp := path + ".classguard-tmp"
	if err := os.WriteFile(tmp, []byte(content), 0o644); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}

func (s linux) RemoteAccess(ctx context.Context) ([]string, error) {
	var running []string
	for _, u := range remoteUnits {
		if u == "sshd" && slices.Contains(running, "ssh") {
			continue // the same service under its other name (Debian, Ubuntu)
		}
		// is-active exits non-zero for a stopped or unknown unit; only "active" counts.
		if out, _ := s.run(ctx, "systemctl", "is-active", u+".service"); out == "active" {
			running = append(running, u)
		}
	}
	return running, nil
}
