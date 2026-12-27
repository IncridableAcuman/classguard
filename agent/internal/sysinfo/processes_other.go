//go:build !linux && !windows

package sysinfo

func readProcesses() map[string]ProcUse { return nil }
