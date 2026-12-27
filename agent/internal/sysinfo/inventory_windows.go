//go:build windows

package sysinfo

import (
	"errors"
	"fmt"
	"os"
	"runtime"
	"strconv"
	"strings"
	"unsafe"

	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

var (
	kernel32                 = windows.NewLazySystemDLL("kernel32.dll")
	procGetSystemFirmwareTbl = kernel32.NewProc("GetSystemFirmwareTable")
	procGlobalMemoryStatusEx = kernel32.NewProc("GlobalMemoryStatusEx")
)

// CollectInventory reads manufacturer, model and serial number from SMBIOS (GetSystemFirmwareTable 'RSMB'), the
// processor and the system from the registry, memory by GlobalMemoryStatusEx and the system drive by
// GetDiskFreeSpaceEx.
func CollectInventory() Inventory {
	var inv Inventory
	host, err := os.Hostname()
	inv.set("hostName", &inv.HostName, host, err)
	id, err := smbiosIdentity()
	inv.set("manufacturer", &inv.Manufacturer, id.Manufacturer, err)
	inv.set("model", &inv.Model, id.Model, err)
	inv.set("serialNumber", &inv.SerialNumber, id.SerialNumber, err)
	cpu, err := registryString(`HARDWARE\DESCRIPTION\System\CentralProcessor\0`, "ProcessorNameString")
	inv.set("processor", &inv.Processor, cpu, err)
	inv.ProcessorCores = runtime.NumCPU()
	if total, err := memoryTotal(); err != nil {
		inv.unknown("memoryBytes", err.Error())
	} else {
		inv.MemoryBytes = total
	}
	drive := os.Getenv("SystemDrive")
	if drive == "" {
		drive = "C:"
	}
	path, _ := windows.UTF16PtrFromString(drive + `\`)
	var free, total, totalFree uint64
	if err := windows.GetDiskFreeSpaceEx(path, &free, &total, &totalFree); err != nil || total == 0 {
		inv.unknown("diskBytes", "the size of the system drive is not readable")
		inv.unknown("diskFreeBytes", "the size of the system drive is not readable")
	} else {
		inv.DiskBytes, inv.DiskFreeBytes = total, totalFree
	}
	const current = `SOFTWARE\Microsoft\Windows NT\CurrentVersion`
	v := windows.RtlGetVersion()
	name, err := registryString(current, "ProductName")
	// Windows 11 still names itself "Windows 10" in ProductName; build 22000 is the first Windows 11.
	if err == nil && v.BuildNumber >= 22000 {
		name = strings.Replace(name, "Windows 10", "Windows 11", 1)
	}
	inv.set("systemName", &inv.SystemName, name, err)
	display, err := registryString(current, "DisplayVersion")
	if err != nil {
		display, err = registryString(current, "ReleaseId")
	}
	inv.set("systemVersion", &inv.SystemVersion, display, err)
	build := strconv.FormatUint(uint64(v.BuildNumber), 10)
	if k, err := registry.OpenKey(registry.LOCAL_MACHINE, current, registry.QUERY_VALUE); err == nil {
		if ubr, _, err := k.GetIntegerValue("UBR"); err == nil {
			build += "." + strconv.FormatUint(ubr, 10)
		}
		k.Close()
	}
	inv.SystemBuild = build
	inv.Architecture = runtime.GOARCH
	inv.collectSoftware()
	inv.Adapters = Adapters()
	return inv
}

func registryString(path, name string) (string, error) {
	k, err := registry.OpenKey(registry.LOCAL_MACHINE, path, registry.QUERY_VALUE)
	if err != nil {
		return "", errors.New("not reported by the system")
	}
	defer k.Close()
	s, _, err := k.GetStringValue(name)
	if err != nil {
		return "", errors.New("not reported by the system")
	}
	return s, nil
}

func smbiosIdentity() (SystemIdentity, error) {
	const rsmb = 'R'<<24 | 'S'<<16 | 'M'<<8 | 'B'
	n, _, _ := procGetSystemFirmwareTbl.Call(rsmb, 0, 0, 0)
	if n == 0 || n > 1<<20 {
		return SystemIdentity{}, errors.New("the firmware table is not readable")
	}
	buf := make([]byte, n)
	got, _, _ := procGetSystemFirmwareTbl.Call(rsmb, 0, uintptr(unsafe.Pointer(&buf[0])), n)
	if got == 0 || got > n {
		return SystemIdentity{}, errors.New("the firmware table is not readable")
	}
	id, ok := ParseSMBIOS(rawSMBIOS(buf[:got]))
	if !ok {
		return SystemIdentity{}, errors.New("the firmware table has no system information")
	}
	return id, nil
}

// memoryStatusEx is MEMORYSTATUSEX.
type memoryStatusEx struct {
	Length               uint32
	MemoryLoad           uint32
	TotalPhys            uint64
	AvailPhys            uint64
	TotalPageFile        uint64
	AvailPageFile        uint64
	TotalVirtual         uint64
	AvailVirtual         uint64
	AvailExtendedVirtual uint64
}

func memoryTotal() (uint64, error) {
	m := memoryStatusEx{}
	m.Length = uint32(unsafe.Sizeof(m))
	if r, _, err := procGlobalMemoryStatusEx.Call(uintptr(unsafe.Pointer(&m))); r == 0 {
		return 0, fmt.Errorf("not readable: %v", err)
	}
	return m.TotalPhys, nil
}
