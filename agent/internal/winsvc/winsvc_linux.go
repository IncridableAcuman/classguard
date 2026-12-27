//go:build linux

package winsvc

import (
	"context"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"time"
)

// Name is the service name; on Linux the systemd unit is Unit (D-254).
const Name = "ClassGuardAgent"

// Unit is the systemd unit of the agent.
const Unit = "classguard-agent.service"

// ErrExists: the service is installed already.
var ErrExists = errors.New("already exists")

var (
	// root is "/" on a computer; tests change it.
	root = "/"
	// systemctl runs systemctl; tests replace it.
	systemctl = func(args ...string) (string, error) {
		ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
		defer cancel()
		out, err := exec.CommandContext(ctx, "systemctl", args...).CombinedOutput()
		if err != nil {
			return "", fmt.Errorf("systemctl %s: %w: %s", strings.Join(args, " "), err, strings.TrimSpace(string(out)))
		}
		return strings.TrimSpace(string(out)), nil
	}
)

// packagedUnits are where the Debian package puts the unit; written by hand, it goes to ownUnit.
var packagedUnits = []string{"lib/systemd/system/" + Unit, "usr/lib/systemd/system/" + Unit}

const ownUnit = "etc/systemd/system/" + Unit

// IsService is false on Linux: systemd starts "launch" as an ordinary process and stops it with SIGTERM, which the
// program handles itself.
func IsService() (bool, error) { return false, nil }

// Run is not used on Linux (IsService is false).
func Run(func(ctx context.Context)) error { return errors.New("not a Windows service") }

// unitText is the unit for a program outside the package: the launcher as root, restarted after a failure.
func unitText(exe, dataDir string) string {
	return "# Written by classguard-agent install; the Debian package brings its own unit.\n" +
		"[Unit]\nDescription=ClassGuard Agent\nWants=network-online.target\nAfter=network-online.target\n\n" +
		"[Service]\nExecStart=" + strconv.Quote(exe) + " launch -data " + strconv.Quote(dataDir) + "\n" +
		"Restart=always\nRestartSec=5\nTimeoutStopSec=30\n\n" +
		"[Install]\nWantedBy=multi-user.target\n"
}

func packaged() bool {
	for _, p := range packagedUnits {
		if _, err := os.Stat(filepath.Join(root, p)); err == nil {
			return true
		}
	}
	return false
}

// prepare writes the unit when no package brought one and lets systemd read it.
func prepare(exe, dataDir string) error {
	if !packaged() {
		path := filepath.Join(root, ownUnit)
		if err := os.WriteFile(path, []byte(unitText(exe, dataDir)), 0o644); err != nil {
			return err
		}
	}
	_, err := systemctl("daemon-reload")
	return err
}

// Install makes the agent start with the computer; ErrExists when it does already.
func Install(exe, dataDir string) error {
	if out, _ := systemctl("is-enabled", Unit); out == "enabled" {
		return fmt.Errorf("service %s: %w", Unit, ErrExists)
	}
	if err := prepare(exe, dataDir); err != nil {
		return err
	}
	_, err := systemctl("enable", Unit)
	return err
}

// Setup installs or updates the service and (re)starts it, so that a new rules key or server takes effect.
func Setup(exe, dataDir string) error {
	if err := prepare(exe, dataDir); err != nil {
		return err
	}
	if _, err := systemctl("enable", Unit); err != nil {
		return err
	}
	_, err := systemctl("restart", Unit)
	return err
}

// Uninstall stops the service, keeps it from starting again and removes a unit written by Install.
func Uninstall() error {
	_, err := systemctl("disable", "--now", Unit)
	if e := os.Remove(filepath.Join(root, ownUnit)); e != nil && !errors.Is(e, os.ErrNotExist) {
		err = errors.Join(err, e)
	}
	_, _ = systemctl("daemon-reload")
	return err
}

// Stop stops the service (before a package replaces the program).
func Stop() error {
	_, err := systemctl("stop", Unit)
	return err
}
