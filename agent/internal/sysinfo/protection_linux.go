//go:build linux

package sysinfo

import (
	"context"
	"errors"
	"os/exec"
	"strings"
)

// readProtection on Linux:
//   - disk encryption: on when the device chain of the root file system has a "crypt" layer, off when lsblk shows
//     the chain without one;
//   - firewall: on when ufw is active or firewalld runs; off when ufw says inactive and nftables has no rules;
//     otherwise unknown;
//   - screen lock: unknown (desktop settings belong to each user, FR-INV-002/2).
func readProtection(ctx context.Context, r run) Protection {
	var p Protection
	source, err := r(ctx, "findmnt", "-n", "-o", "SOURCE", "/")
	source = strings.TrimSpace(source)
	if err != nil || source == "" {
		p.unknown("diskEncryption", "the root file system is not readable")
	} else if chain, err := r(ctx, "lsblk", "-s", "-n", "-o", "TYPE", source); err != nil || strings.TrimSpace(chain) == "" {
		p.unknown("diskEncryption", "the device of the root file system is not readable")
	} else if strings.Contains(" "+strings.Join(strings.Fields(chain), " ")+" ", " crypt ") {
		p.DiskEncryption = "on"
	} else {
		p.DiskEncryption = "off"
	}
	p.Firewall = firewall(ctx, r)
	if p.Firewall == "" {
		p.unknown("firewall", "no ufw, firewalld or readable nftables rules")
	}
	p.unknown("screenLock", "set per user on this system")
	return p
}

func firewall(ctx context.Context, r run) string {
	ufw, ufwErr := r(ctx, "ufw", "status")
	if ufwErr == nil && strings.Contains(ufw, "Status: active") {
		return "on"
	}
	if state, err := r(ctx, "firewall-cmd", "--state"); err == nil && strings.TrimSpace(state) == "running" {
		return "on"
	}
	rules, err := r(ctx, "nft", "list", "ruleset")
	if ufwErr == nil && strings.Contains(ufw, "Status: inactive") && err == nil && strings.TrimSpace(rules) == "" {
		return "off"
	}
	return ""
}

// countUpdates simulates an upgrade with apt (nothing changes: -s) or asks dnf; other systems: unknown.
func countUpdates(ctx context.Context, r run) (*int, string) {
	if _, err := exec.LookPath("apt-get"); err == nil {
		out, err := r(ctx, "apt-get", "-s", "-o", "Debug::NoLocking=1", "upgrade")
		if err == nil {
			n := 0
			for _, l := range strings.Split(out, "\n") {
				if strings.HasPrefix(l, "Inst ") {
					n++
				}
			}
			return &n, ""
		}
		return nil, timeoutOr(ctx, "apt-get gave no answer")
	}
	if _, err := exec.LookPath("dnf"); err == nil {
		out, err := r(ctx, "dnf", "-q", "check-update")
		var exit *exec.ExitError
		// dnf check-update exits 100 when updates exist, 0 when none.
		if err == nil || (errors.As(err, &exit) && exit.ExitCode() == 100) {
			n := 0
			for _, l := range strings.Split(out, "\n") {
				if f := strings.Fields(l); len(f) == 3 && !strings.HasPrefix(l, " ") && strings.Contains(f[0], ".") {
					n++
				}
			}
			return &n, ""
		}
		return nil, timeoutOr(ctx, "dnf gave no answer")
	}
	return nil, "no known update tool (apt or dnf)"
}

func timeoutOr(ctx context.Context, reason string) string {
	if errors.Is(ctx.Err(), context.DeadlineExceeded) {
		return "the update search did not finish in time"
	}
	return reason
}

func execute(ctx context.Context, program string, args ...string) (string, error) {
	out, err := exec.CommandContext(ctx, program, args...).Output()
	return string(out), err
}
