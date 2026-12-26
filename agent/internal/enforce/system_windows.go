package enforce

import (
	"errors"
	"slices"
	"strconv"
	"strings"
	"unsafe"

	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

// Windows writes HKLM policies and ends processes; the service runs as LocalSystem.
type Windows struct{}

// Default is the system of this computer.
func Default() System { return Windows{} }

func (Windows) Apply(p Policy) ([]Browser, error) {
	var changed []Browser
	var errs []error
	mark := func(b Browser) {
		if !slices.Contains(changed, b) {
			changed = append(changed, b)
		}
	}
	for _, l := range p.Lists {
		current, _ := readList(l.Key)
		if slices.Equal(current, l.Values) {
			continue
		}
		if err := writeList(l.Key, l.Values); err != nil {
			errs = append(errs, err)
		}
		mark(l.Browser)
	}
	for _, f := range p.Flags {
		current, has := readFlag(f.Key, f.Name)
		if (f.Value == nil && !has) || (f.Value != nil && has && current == *f.Value) {
			continue
		}
		if err := writeFlag(f.Key, f.Name, f.Value); err != nil {
			errs = append(errs, err)
		}
		mark(f.Browser)
	}
	return changed, errors.Join(errs...)
}

func readList(path string) ([]string, error) {
	k, err := registry.OpenKey(registry.LOCAL_MACHINE, path, registry.QUERY_VALUE)
	if err != nil {
		return nil, err
	}
	defer k.Close()
	var out []string
	for i := 1; ; i++ {
		v, _, err := k.GetStringValue(strconv.Itoa(i))
		if err != nil {
			break
		}
		out = append(out, v)
	}
	if names, err := k.ReadValueNames(0); err == nil && len(names) != len(out) {
		return append(out, "\x00other values"), nil // something else is there: rewrite the key
	}
	return out, nil
}

func writeList(path string, values []string) error {
	if err := registry.DeleteKey(registry.LOCAL_MACHINE, path); err != nil && !errors.Is(err, registry.ErrNotExist) {
		return err
	}
	if len(values) == 0 {
		return nil
	}
	k, _, err := registry.CreateKey(registry.LOCAL_MACHINE, path, registry.SET_VALUE)
	if err != nil {
		return err
	}
	defer k.Close()
	for i, v := range values {
		if err := k.SetStringValue(strconv.Itoa(i+1), v); err != nil {
			return err
		}
	}
	return nil
}

func readFlag(path, name string) (uint32, bool) {
	k, err := registry.OpenKey(registry.LOCAL_MACHINE, path, registry.QUERY_VALUE)
	if err != nil {
		return 0, false
	}
	defer k.Close()
	v, kind, err := k.GetIntegerValue(name)
	if err != nil || kind != registry.DWORD {
		return 0, false
	}
	return uint32(v), true
}

func writeFlag(path, name string, value *uint32) error {
	if value == nil {
		k, err := registry.OpenKey(registry.LOCAL_MACHINE, path, registry.SET_VALUE)
		if errors.Is(err, registry.ErrNotExist) {
			return nil
		}
		if err != nil {
			return err
		}
		defer k.Close()
		if err := k.DeleteValue(name); err != nil && !errors.Is(err, registry.ErrNotExist) {
			return err
		}
		return nil
	}
	k, _, err := registry.CreateKey(registry.LOCAL_MACHINE, path, registry.SET_VALUE)
	if err != nil {
		return err
	}
	defer k.Close()
	return k.SetDWordValue(name, *value)
}

func (Windows) Stop(selected func(name, path string) bool) ([]string, error) {
	snapshot, err := windows.CreateToolhelp32Snapshot(windows.TH32CS_SNAPPROCESS, 0)
	if err != nil {
		return nil, err
	}
	defer windows.CloseHandle(snapshot)
	var entry windows.ProcessEntry32
	entry.Size = uint32(unsafe.Sizeof(entry))
	var stopped []string
	var errs []error
	for err = windows.Process32First(snapshot, &entry); err == nil; err = windows.Process32Next(snapshot, &entry) {
		name := windows.UTF16ToString(entry.ExeFile[:])
		path := ""
		if strings.EqualFold(name, "browser.exe") {
			path = imagePath(entry.ProcessID)
		}
		if !selected(name, path) {
			continue
		}
		h, err := windows.OpenProcess(windows.PROCESS_TERMINATE, false, entry.ProcessID)
		if err != nil {
			errs = append(errs, err)
			continue
		}
		if err := windows.TerminateProcess(h, 1); err != nil {
			errs = append(errs, err)
		} else {
			stopped = append(stopped, name)
		}
		windows.CloseHandle(h)
	}
	return stopped, errors.Join(errs...)
}

func imagePath(pid uint32) string {
	h, err := windows.OpenProcess(windows.PROCESS_QUERY_LIMITED_INFORMATION, false, pid)
	if err != nil {
		return ""
	}
	defer windows.CloseHandle(h)
	buf := make([]uint16, windows.MAX_LONG_PATH)
	size := uint32(len(buf))
	if windows.QueryFullProcessImageName(h, 0, &buf[0], &size) != nil {
		return ""
	}
	return windows.UTF16ToString(buf[:size])
}
