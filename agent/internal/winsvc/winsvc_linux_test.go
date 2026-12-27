//go:build linux

package winsvc

import (
	"errors"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"
)

func fake(t *testing.T, enabled bool) *[]string {
	t.Helper()
	oldRoot, oldCtl := root, systemctl
	t.Cleanup(func() { root, systemctl = oldRoot, oldCtl })
	root = t.TempDir()
	if err := os.MkdirAll(filepath.Join(root, "etc/systemd/system"), 0o755); err != nil {
		t.Fatal(err)
	}
	var calls []string
	systemctl = func(args ...string) (string, error) {
		calls = append(calls, strings.Join(args, " "))
		if args[0] == "is-enabled" {
			if enabled {
				return "enabled", nil
			}
			return "", errors.New("disabled")
		}
		return "", nil
	}
	return &calls
}

func TestSetupWritesTheUnitAndStartsIt(t *testing.T) {
	calls := fake(t, false)
	if err := Setup("/opt/classguard/classguard-agent", "/var/lib/classguard"); err != nil {
		t.Fatal(err)
	}
	unit, err := os.ReadFile(filepath.Join(root, ownUnit))
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(unit), `ExecStart="/opt/classguard/classguard-agent" launch -data "/var/lib/classguard"`) ||
		!strings.Contains(string(unit), "Restart=always") {
		t.Errorf("unit = %s", unit)
	}
	if !slices.Equal(*calls, []string{"daemon-reload", "enable " + Unit, "restart " + Unit}) {
		t.Errorf("calls = %v", *calls)
	}
}

func TestThePackagedUnitIsNotOverwritten(t *testing.T) {
	fake(t, false)
	p := filepath.Join(root, packagedUnits[0])
	if err := os.MkdirAll(filepath.Dir(p), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(p, []byte("packaged"), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := Setup("/x", "/y"); err != nil {
		t.Fatal(err)
	}
	if _, err := os.Stat(filepath.Join(root, ownUnit)); !os.IsNotExist(err) {
		t.Errorf("own unit written beside the packaged one: %v", err)
	}
}

func TestInstallRefusesAnEnabledServiceAndUninstallRemovesTheUnit(t *testing.T) {
	fake(t, true)
	if err := Install("/x", "/y"); !errors.Is(err, ErrExists) {
		t.Errorf("install = %v", err)
	}
	calls := fake(t, false)
	if err := Install("/x", "/y"); err != nil {
		t.Fatal(err)
	}
	if err := Uninstall(); err != nil {
		t.Fatal(err)
	}
	if _, err := os.Stat(filepath.Join(root, ownUnit)); !os.IsNotExist(err) {
		t.Errorf("unit left: %v", err)
	}
	if !slices.Contains(*calls, "disable --now "+Unit) {
		t.Errorf("calls = %v", *calls)
	}
}
