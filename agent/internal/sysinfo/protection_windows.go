//go:build windows

package sysinfo

import (
	"context"
	"errors"
	"os"
	"os/exec"
	"strings"

	"golang.org/x/sys/windows/registry"
)

const powershell = "powershell.exe"

var psArgs = []string{"-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command"}

// readProtection reads values that are numbers or booleans, never translated texts:
//   - disk encryption: Win32_EncryptableVolume.ProtectionStatus of the system drive (1 on, 0 off, 2 or none unknown);
//   - firewall: Enabled of the domain, private and public profiles (on only when all three are on);
//   - screen lock: on only when the machine policy "Interactive logon: Machine inactivity limit"
//     (InactivityTimeoutSecs) locks the computer whatever the user sets; otherwise unknown (FR-INV-002/2).
func readProtection(ctx context.Context, r run) Protection {
	var p Protection
	drive := os.Getenv("SystemDrive")
	if drive == "" {
		drive = "C:"
	}
	out, err := r(ctx, powershell, append(psArgs, "(Get-CimInstance -Namespace root/cimv2/security/microsoftvolumeencryption"+
		" -ClassName Win32_EncryptableVolume -Filter \"DriveLetter='"+drive+"'\" -ErrorAction Stop).ProtectionStatus")...)
	switch strings.TrimSpace(out) {
	case "1":
		p.DiskEncryption = "on"
	case "0":
		p.DiskEncryption = "off"
	default:
		if err != nil || strings.TrimSpace(out) == "" {
			p.unknown("diskEncryption", "BitLocker state not readable (not available on this edition?)")
		} else {
			p.unknown("diskEncryption", "BitLocker reports an unknown protection state")
		}
	}
	out, err = r(ctx, powershell, append(psArgs, "Get-NetFirewallProfile -ErrorAction Stop | ForEach-Object { $_.Enabled }")...)
	if p.Firewall = allTrue(out); p.Firewall == "" {
		if err != nil {
			p.unknown("firewall", "firewall profiles not readable")
		} else {
			p.unknown("firewall", "firewall profiles give no clear state")
		}
	}
	p.ScreenLock = screenLock()
	if p.ScreenLock == "" {
		p.unknown("screenLock", "can be changed by the user")
	}
	return p
}

func screenLock() string {
	k, err := registry.OpenKey(registry.LOCAL_MACHINE, `SOFTWARE\Microsoft\Windows\CurrentVersion\Policies\System`,
		registry.QUERY_VALUE)
	if err != nil {
		return ""
	}
	defer k.Close()
	secs, _, err := k.GetIntegerValue("InactivityTimeoutSecs")
	if err != nil || secs == 0 || secs > 599940 {
		return ""
	}
	return "on"
}

// countUpdates searches with the Windows Update Agent (search only: nothing is downloaded or installed, no setting
// changes; FR-INV-004/2).
func countUpdates(ctx context.Context, r run) (*int, string) {
	out, err := r(ctx, powershell, append(psArgs, "$s = (New-Object -ComObject Microsoft.Update.Session).CreateUpdateSearcher();"+
		" $s.Online = $true; $s.Search(\"IsInstalled=0 and IsHidden=0 and Type='Software'\").Updates.Count")...)
	if n, ok := count(out); ok && err == nil {
		return &n, ""
	}
	if errors.Is(ctx.Err(), context.DeadlineExceeded) {
		return nil, "the update search did not finish in time"
	}
	return nil, "the update tool gave no answer"
}

func execute(ctx context.Context, program string, args ...string) (string, error) {
	out, err := exec.CommandContext(ctx, program, args...).Output()
	return string(out), err
}
