//go:build !linux && !windows

package sysinfo

import "context"

func readHealth(ctx context.Context) *Health { return nil }
