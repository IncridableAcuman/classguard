//go:build linux

package sysinfo

import (
	"context"
	"os"
	"os/exec"
)

func readHealth(ctx context.Context) *Health {
	h := &Health{Battery: readBattery(os.DirFS("/sys/class/power_supply"))}
	smartctl, err := exec.LookPath("smartctl")
	if err != nil {
		return h // smartmontools not installed: disks unknown
	}
	out, _ := exec.CommandContext(ctx, smartctl, "--scan-open", "--json").Output()
	for _, d := range smartctlScan(out) {
		if len(h.Disks) == MaxDisks {
			break
		}
		args := []string{"--json", "-H", "-A", "-i"}
		if d[1] != "" {
			args = append(args, "-d", d[1])
		}
		// smartctl's exit code is a bit mask of findings; the JSON is read whatever it is.
		out, _ := exec.CommandContext(ctx, smartctl, append(args, d[0])...).Output()
		if disk, ok := parseSmartctl(d[0], out); ok {
			h.Disks = append(h.Disks, disk)
		}
	}
	return h
}
