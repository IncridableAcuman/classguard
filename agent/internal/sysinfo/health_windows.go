//go:build windows

package sysinfo

import (
	"context"
	"os/exec"
)

func readHealth(ctx context.Context) *Health {
	out, err := exec.CommandContext(ctx, powershell, append(psArgs, windowsHealthScript)...).Output()
	if err != nil && len(out) == 0 {
		return nil
	}
	return parseWindowsHealth(out)
}
