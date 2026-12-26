//go:build windows

package sysinfo

import (
	"os"
	"unsafe"

	"golang.org/x/sys/windows"
)

var (
	procGetSystemTimes = kernel32.NewProc("GetSystemTimes")
	procGetTickCount64 = kernel32.NewProc("GetTickCount64")
)

// ReadCounters reads GetSystemTimes, GlobalMemoryStatusEx, GetDiskFreeSpaceEx of the system drive, the interface
// statistics of GetIfEntry2Ex (every adapter but loopback) and GetTickCount64.
func ReadCounters() Counters {
	var c Counters
	var idle, kernel, user windows.Filetime
	if r, _, _ := procGetSystemTimes.Call(uintptr(unsafe.Pointer(&idle)), uintptr(unsafe.Pointer(&kernel)),
		uintptr(unsafe.Pointer(&user))); r != 0 {
		i, k, u := ticks(idle), ticks(kernel), ticks(user)
		// Kernel time includes idle time.
		c.CPUTotal = k + u
		c.CPUBusy = c.CPUTotal - min(i, c.CPUTotal)
		c.HasCPU = true
	}
	m := memoryStatusEx{}
	m.Length = uint32(unsafe.Sizeof(m))
	if r, _, _ := procGlobalMemoryStatusEx.Call(uintptr(unsafe.Pointer(&m))); r != 0 && m.TotalPhys > 0 {
		c.MemoryTotal = m.TotalPhys
		c.MemoryUsed = m.TotalPhys - min(m.AvailPhys, m.TotalPhys)
		c.HasMemory = true
	}
	drive := os.Getenv("SystemDrive")
	if drive == "" {
		drive = "C:"
	}
	path, _ := windows.UTF16PtrFromString(drive + `\`)
	var free, total, totalFree uint64
	if err := windows.GetDiskFreeSpaceEx(path, &free, &total, &totalFree); err == nil && total > 0 {
		c.DiskTotal = total
		c.DiskUsed = total - min(totalFree, total)
		c.HasDisk = true
	}
	if sent, received, ok := network(); ok {
		c.NetSent, c.NetReceived, c.HasNet = sent, received, true
	}
	if r, _, _ := procGetTickCount64.Call(); r != 0 {
		c.UptimeSeconds = uint64(r) / 1000
		c.HasUptime = true
	}
	return c
}

func ticks(f windows.Filetime) uint64 {
	return uint64(f.HighDateTime)<<32 | uint64(f.LowDateTime)
}

// network sums the 64-bit octet counters of every adapter that is not loopback.
func network() (sent, received uint64, ok bool) {
	size := uint32(15 << 10)
	var buf []byte
	for range 3 {
		buf = make([]byte, size)
		err := windows.GetAdaptersAddresses(windows.AF_UNSPEC, windows.GAA_FLAG_SKIP_ANYCAST|
			windows.GAA_FLAG_SKIP_MULTICAST|windows.GAA_FLAG_SKIP_DNS_SERVER|windows.GAA_FLAG_SKIP_UNICAST, 0,
			(*windows.IpAdapterAddresses)(unsafe.Pointer(&buf[0])), &size)
		if err == nil {
			break
		}
		if err != windows.ERROR_BUFFER_OVERFLOW {
			return 0, 0, false
		}
		buf = nil
	}
	if buf == nil {
		return 0, 0, false
	}
	for a := (*windows.IpAdapterAddresses)(unsafe.Pointer(&buf[0])); a != nil; a = a.Next {
		if a.IfType == windows.IF_TYPE_SOFTWARE_LOOPBACK {
			continue
		}
		row := windows.MibIfRow2{InterfaceLuid: a.Luid}
		if windows.GetIfEntry2Ex(windows.MibIfEntryNormal, &row) != nil {
			continue
		}
		sent += row.OutOctets
		received += row.InOctets
		ok = true
	}
	return sent, received, ok
}
