//go:build windows

package settings

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os/exec"
	"slices"
	"strconv"
	"strings"
	"time"

	"golang.org/x/sys/windows/registry"
)

const (
	powershell = "powershell.exe"
	policyKey  = `SOFTWARE\Microsoft\Windows\CurrentVersion\Policies\System`
	lockValue  = "InactivityTimeoutSecs"
	absent     = "absent"
)

var psArgs = []string{"-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command"}

// remoteServices are the system services through which this computer is reached remotely.
var remoteServices = []string{"TermService", "WinRM", "sshd", "tvnserver", "uvnc_service", "vncserver",
	"winvnc4", "AnyDesk", "TeamViewer", "RustDesk"}

// windows manages the firewall through the NetSecurity cmdlets (all three profiles) and the screen lock through the
// machine policy "Interactive logon: Machine inactivity limit" (InactivityTimeoutSecs), which the user cannot change.
type windows struct{}

// Default is the system of this computer.
func Default() System {
	return windows{}
}

func (windows) Desired(setting string, value json.RawMessage) (string, error) {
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

func ps(ctx context.Context, command string) (string, error) {
	ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
	defer cancel()
	out, err := exec.CommandContext(ctx, powershell, append(psArgs, command)...).CombinedOutput()
	if err != nil {
		return "", fmt.Errorf("%w: %s", err, strings.TrimSpace(string(out)))
	}
	return strings.TrimSpace(string(out)), nil
}

func (windows) Read(ctx context.Context, setting string) (string, error) {
	switch setting {
	case Firewall:
		// One line per profile: Domain=True, Private=False, Public=True.
		out, err := ps(ctx, "Get-NetFirewallProfile -ErrorAction Stop | ForEach-Object { $_.Name + '=' + $_.Enabled }")
		if err != nil {
			return "", err
		}
		lines := strings.Fields(out)
		if len(lines) == 0 {
			return "", errors.New("no firewall profile")
		}
		on := true
		for _, l := range lines {
			on = on && strings.HasSuffix(l, "=True")
		}
		if on {
			return "on", nil
		}
		return strings.Join(lines, ";"), nil
	case ScreenLock:
		k, err := registry.OpenKey(registry.LOCAL_MACHINE, policyKey, registry.QUERY_VALUE)
		if err != nil {
			return absent, nil
		}
		defer k.Close()
		v, _, err := k.GetIntegerValue(lockValue)
		if err != nil {
			return absent, nil
		}
		return strconv.FormatUint(v, 10), nil
	}
	return "", ErrUnsupported
}

func (windows) Write(ctx context.Context, setting, state string) error {
	switch setting {
	case Firewall:
		if state == "on" {
			_, err := ps(ctx, "Set-NetFirewallProfile -Profile Domain,Private,Public -Enabled True -ErrorAction Stop")
			return err
		}
		for _, item := range strings.Split(state, ";") {
			name, enabled, ok := strings.Cut(item, "=")
			if !ok || (enabled != "True" && enabled != "False") || !validProfile(name) {
				return fmt.Errorf("kept firewall state %q not understood", state)
			}
			if _, err := ps(ctx, "Set-NetFirewallProfile -Profile "+name+" -Enabled "+enabled+" -ErrorAction Stop"); err != nil {
				return err
			}
		}
		return nil
	case ScreenLock:
		k, _, err := registry.CreateKey(registry.LOCAL_MACHINE, policyKey, registry.SET_VALUE)
		if err != nil {
			return err
		}
		defer k.Close()
		if state == absent {
			if err := k.DeleteValue(lockValue); err != nil && !errors.Is(err, registry.ErrNotExist) {
				return err
			}
			return nil
		}
		secs, err := strconv.ParseUint(state, 10, 32)
		if err != nil {
			return fmt.Errorf("screen-lock state %q not understood", state)
		}
		return k.SetDWordValue(lockValue, uint32(secs))
	}
	return ErrUnsupported
}

func validProfile(name string) bool {
	return name == "Domain" || name == "Private" || name == "Public"
}

func (windows) RemoteAccess(ctx context.Context) ([]string, error) {
	out, err := ps(ctx, "Get-Service -Name "+strings.Join(remoteServices, ",")+
		" -ErrorAction SilentlyContinue | Where-Object { $_.Status -eq 'Running' } | ForEach-Object { $_.Name }")
	if err != nil {
		return nil, err
	}
	names := strings.Fields(out)
	// The Remote Desktop service runs on most computers; it lets people in only when connections are allowed.
	if !rdpAllowed() {
		names = slices.DeleteFunc(names, func(n string) bool { return strings.EqualFold(n, "TermService") })
	}
	return names, nil
}

func rdpAllowed() bool {
	k, err := registry.OpenKey(registry.LOCAL_MACHINE, `SYSTEM\CurrentControlSet\Control\Terminal Server`,
		registry.QUERY_VALUE)
	if err != nil {
		return false
	}
	defer k.Close()
	deny, _, err := k.GetIntegerValue("fDenyTSConnections")
	return err == nil && deny == 0
}
