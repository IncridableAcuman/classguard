//go:build !windows

package sysinfo

import (
	"io"
	"os"
	"syscall"
)

// ReadCounters reads /proc/stat, /proc/meminfo, / , /proc/net/dev and /proc/uptime (Linux; elsewhere only the disk).
func ReadCounters() Counters {
	var c Counters
	if err := readFile("/proc/stat", func(r io.Reader) (err error) {
		c.CPUBusy, c.CPUTotal, err = parseProcStat(r)
		return err
	}); err == nil {
		c.HasCPU = true
	}
	if err := readFile("/proc/meminfo", func(r io.Reader) (err error) {
		c.MemoryUsed, c.MemoryTotal, err = parseMeminfo(r)
		return err
	}); err == nil {
		c.HasMemory = true
	}
	var st syscall.Statfs_t
	if err := syscall.Statfs("/", &st); err == nil && st.Blocks > 0 {
		c.DiskTotal = uint64(st.Blocks) * uint64(st.Bsize)
		c.DiskUsed = uint64(st.Blocks-st.Bfree) * uint64(st.Bsize)
		c.HasDisk = true
	}
	if err := readFile("/proc/net/dev", func(r io.Reader) (err error) {
		c.NetSent, c.NetReceived, err = parseNetDev(r)
		return err
	}); err == nil {
		c.HasNet = true
	}
	if err := readFile("/proc/uptime", func(r io.Reader) (err error) {
		c.UptimeSeconds, err = parseUptime(r)
		return err
	}); err == nil {
		c.HasUptime = true
	}
	return c
}

func readFile(path string, parse func(io.Reader) error) error {
	f, err := os.Open(path)
	if err != nil {
		return err
	}
	defer f.Close()
	return parse(f)
}
