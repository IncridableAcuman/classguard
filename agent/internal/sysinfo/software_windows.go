//go:build windows

package sysinfo

import (
	"strings"

	"golang.org/x/sys/windows/registry"
)

// uninstallKeys are the program lists of Windows ("Apps and features"): 64-bit and 32-bit programs of the computer.
var uninstallKeys = []string{
	`SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall`,
	`SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall`,
}

// userUninstallKey is the program list of one user, below that user's hive in HKEY_USERS. Only the hives Windows has
// loaded (users signed in, or with a running process) can be read; programs of other users stay unseen.
const userUninstallKey = `Software\Microsoft\Windows\CurrentVersion\Uninstall`

// collectSoftware reads the installed programs as "Apps and features" lists them: entries with a display name that
// are not system components and not updates of another program.
func (inv *Inventory) collectSoftware() {
	var found []Program
	read := 0
	for _, path := range uninstallKeys {
		if list, ok := uninstallList(registry.LOCAL_MACHINE, path); ok {
			read++
			found = append(found, list...)
		}
	}
	for _, sid := range userHives() {
		if list, ok := uninstallList(registry.USERS, sid+`\`+userUninstallKey); ok {
			found = append(found, list...)
		}
	}
	if read == 0 {
		inv.unknown("software", "the program list of Windows is not readable")
		return
	}
	inv.Software = programs(found)
}

// uninstallList reads the entries below one uninstall key; false when the key is not readable.
func uninstallList(root registry.Key, path string) ([]Program, bool) {
	k, err := registry.OpenKey(root, path, registry.ENUMERATE_SUB_KEYS|registry.WOW64_64KEY)
	if err != nil {
		return nil, false
	}
	names, err := k.ReadSubKeyNames(-1)
	k.Close()
	if err != nil {
		return nil, false
	}
	var out []Program
	for _, name := range names {
		if p, ok := uninstallEntry(root, path+`\`+name); ok {
			out = append(out, p)
		}
	}
	return out, true
}

// userHives names the loaded user hives in HKEY_USERS: real accounts (S-1-5-21-…), not their _Classes companions
// and not the system accounts.
func userHives() []string {
	k, err := registry.OpenKey(registry.USERS, "", registry.ENUMERATE_SUB_KEYS)
	if err != nil {
		return nil
	}
	defer k.Close()
	names, err := k.ReadSubKeyNames(-1)
	if err != nil {
		return nil
	}
	var out []string
	for _, n := range names {
		if strings.HasPrefix(n, "S-1-5-21-") && !strings.HasSuffix(n, "_Classes") {
			out = append(out, n)
		}
	}
	return out
}

func uninstallEntry(root registry.Key, path string) (Program, bool) {
	k, err := registry.OpenKey(root, path, registry.QUERY_VALUE|registry.WOW64_64KEY)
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
