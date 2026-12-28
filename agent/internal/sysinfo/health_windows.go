//go:build windows

package sysinfo

import (
	"context"
	"os/exec"

	"uz.classguard/agent/internal/winsys"
)

func readHealth(ctx context.Context) *Health {
	out, err := exec.CommandContext(ctx, winsys.PowerShell(), append(winsys.PowerShellArgs, windowsHealthScript)...).Output()
	if err != nil && len(out) == 0 {
		return nil
	}
	return parseWindowsHealth(out)
}
