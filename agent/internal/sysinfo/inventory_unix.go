//go:build !windows

package sysinfo

import (
	"bufio"
	"errors"
	"io/fs"
	"os"
	"runtime"
	"strings"
	"syscall"
)

// CollectInventory reads the inventory from /sys, /proc and /etc/os-release (Linux; elsewhere most values are
// unknown). The serial number needs root.
func CollectInventory() Inventory {
	var inv Inventory
	host, err := os.Hostname()
	inv.set("hostName", &inv.HostName, host, err)
	v, err := readSys("/sys/class/dmi/id/sys_vendor")
	inv.set("manufacturer", &inv.Manufacturer, v, err)
	v, err = readSys("/sys/class/dmi/id/product_name")
	inv.set("model", &inv.Model, v, err)
	v, err = readSys("/sys/class/dmi/id/product_serial")
	inv.set("serialNumber", &inv.SerialNumber, v, err)
	v, err = cpuModel()
	inv.set("processor", &inv.Processor, v, err)
	inv.ProcessorCores = runtime.NumCPU()
	if kb, err := memTotalKB(); err != nil {
		inv.unknown("memoryBytes", err.Error())
	} else {
		inv.MemoryBytes = kb * 1024
	}
	var st syscall.Statfs_t
	if err := syscall.Statfs("/", &st); err != nil || st.Blocks == 0 {
		inv.unknown("diskBytes", "the size of / is not readable")
		inv.unknown("diskFreeBytes", "the size of / is not readable")
	} else {
		inv.DiskBytes = uint64(st.Blocks) * uint64(st.Bsize)
		inv.DiskFreeBytes = uint64(st.Bavail) * uint64(st.Bsize)
	}
	release := osRelease()
	inv.set("systemName", &inv.SystemName, release["NAME"], nil)
	inv.set("systemVersion", &inv.SystemVersion, release["VERSION_ID"], nil)
	v, err = readSys("/proc/sys/kernel/osrelease")
	inv.set("systemBuild", &inv.SystemBuild, v, err)
	inv.Architecture = runtime.GOARCH
	inv.collectSoftware()
	inv.Adapters = Adapters()
	return inv
}

func readSys(path string) (string, error) {
	b, err := os.ReadFile(path)
	if errors.Is(err, fs.ErrPermission) {
		return "", errors.New("needs administrator rights")
	}
	if err != nil {
		return "", errors.New("not reported by the system")
	}
	return string(b), nil
}

func cpuModel() (string, error) {
	f, err := os.Open("/proc/cpuinfo")
	if err != nil {
		return "", errors.New("not reported by the system")
	}
	defer f.Close()
	s := bufio.NewScanner(f)
	for s.Scan() {
		k, v, ok := strings.Cut(s.Text(), ":")
		if ok && (strings.TrimSpace(k) == "model name" || strings.TrimSpace(k) == "Model") {
			return v, nil
		}
	}
	return "", nil
}

func memTotalKB() (uint64, error) {
	f, err := os.Open("/proc/meminfo")
	if err != nil {
		return 0, errors.New("not reported by the system")
	}
	defer f.Close()
	s := bufio.NewScanner(f)
	for s.Scan() {
		if v, ok := strings.CutPrefix(s.Text(), "MemTotal:"); ok {
			var kb uint64
			for _, c := range strings.TrimSpace(strings.TrimSuffix(strings.TrimSpace(v), "kB")) {
				if c < '0' || c > '9' {
					return 0, errors.New("not readable")
				}
				kb = kb*10 + uint64(c-'0')
			}
			if kb > 0 {
				return kb, nil
			}
		}
	}
	return 0, errors.New("not reported by the system")
}

func osRelease() map[string]string {
	out := map[string]string{}
	f, err := os.Open("/etc/os-release")
	if err != nil {
		return out
	}
	defer f.Close()
	s := bufio.NewScanner(f)
	for s.Scan() {
		if k, v, ok := strings.Cut(s.Text(), "="); ok {
			out[k] = strings.Trim(v, `"'`)
		}
	}
	return out
}
