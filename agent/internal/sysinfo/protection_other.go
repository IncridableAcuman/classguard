//go:build !windows && !linux

package sysinfo

import (
	"context"
	"os/exec"
)

// readProtection is not built for this system: every part is unknown.
func readProtection(context.Context, run) Protection {
	var p Protection
	for _, part := range []string{"diskEncryption", "firewall", "screenLock"} {
		p.unknown(part, "not read on this system")
	}
	return p
}

func countUpdates(context.Context, run) (*int, string) {
	return nil, "not read on this system"
}

func execute(ctx context.Context, program string, args ...string) (string, error) {
	out, err := exec.CommandContext(ctx, program, args...).Output()
	return string(out), err
}
