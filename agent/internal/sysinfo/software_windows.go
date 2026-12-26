//go:build windows

package sysinfo

import (
	"strings"

	"golang.org/x/sys/windows/registry"
)

// uninstallKeys are the program lists of Windows ("Apps and features"): 64-bit and 32-bit programs of the computer.
// Programs installed only for one user (in that user's registry) are not read.
var uninstallKeys = []string{
	`SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall`,
	`SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall`,
}

// collectSoftware reads the installed programs as "Apps and features" lists them: entries with a display name that
// are not system components and not updates of another program.
func (inv *Inventory) collectSoftware() {
	var found []Program
	read := 0
	for _, path := range uninstallKeys {
		k, err := registry.OpenKey(registry.LOCAL_MACHINE, path, registry.ENUMERATE_SUB_KEYS|registry.WOW64_64KEY)
		if err != nil {
			continue
		}
		names, err := k.ReadSubKeyNames(-1)
		k.Close()
		if err != nil {
			continue
		}
		read++
		for _, name := range names {
			if p, ok := uninstallEntry(path + `\` + name); ok {
				found = append(found, p)
			}
		}
	}
	if read == 0 {
		inv.unknown("software", "the program list of Windows is not readable")
		return
	}
	inv.Software = programs(found)
}

func uninstallEntry(path string) (Program, bool) {
	k, err := registry.OpenKey(registry.LOCAL_MACHINE, path, registry.QUERY_VALUE|registry.WOW64_64KEY)
	if err != nil {
		return Program{}, false
	}
	defer k.Close()
	name, _, err := k.GetStringValue("DisplayName")
	if err != nil || strings.TrimSpace(name) == "" {
		return Program{}, false
	}
	if v, _, err := k.GetIntegerValue("SystemComponent"); err == nil && v == 1 {
		return Program{}, false
	}
	if parent, _, err := k.GetStringValue("ParentKeyName"); err == nil && parent != "" {
		return Program{}, false
	}
	if kind, _, err := k.GetStringValue("ReleaseType"); err == nil {
		switch strings.ToLower(kind) {
		case "update", "hotfix", "security update", "service pack":
			return Program{}, false
		}
	}
	version, _, _ := k.GetStringValue("DisplayVersion")
	publisher, _, _ := k.GetStringValue("Publisher")
	return Program{Name: name, Version: version, Publisher: publisher}, true
}
