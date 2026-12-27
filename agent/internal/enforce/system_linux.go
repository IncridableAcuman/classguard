//go:build linux

package enforce

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"slices"
	"strconv"
	"strings"
	"syscall"
)

// Linux writes the browsers' managed policy files, which only root can change: Chrome, Chromium and Edge read every
// JSON file of their managed directory, so the agent owns the file classguard.json there whole; Firefox reads one
// policies.json, which other tools may also write, so the agent changes only its own keys in it (WebsiteFilter,
// DisablePrivateBrowsing and DNSOverHTTPS) and keeps every other key. Chrome and Chromium get the same values;
// Chromium is the browser most Linux computers have. The service runs as root.
type Linux struct {
	Root string // "/" on a computer; a test directory in tests
	Proc string // "/proc"
}

// Default is the system of this computer.
func Default() System { return Linux{Root: "/", Proc: "/proc"} }

const policyFile = "classguard.json"

// chromiumDirs are the managed policy directories per browser of the Chromium family.
var chromiumDirs = map[Browser][]string{
	Chrome: {"etc/opt/chrome/policies/managed", "etc/chromium/policies/managed", "etc/chromium-browser/policies/managed"},
	Edge:   {"etc/opt/edge/policies/managed"},
}

const firefoxFile = "etc/firefox/policies/policies.json"

// firefoxOwned are the Firefox policies the agent owns.
var firefoxOwned = []string{"WebsiteFilter", "DisablePrivateBrowsing", "DNSOverHTTPS"}

// booleanPolicies are written as JSON true or false; the registry keeps them as DWORD 1 or 0.
var booleanPolicies = []string{"BrowserGuestModeEnabled", "DisablePrivateBrowsing", "Enabled", "Locked"}

var roots = map[Browser]string{Chrome: chromeKey, Edge: edgeKey, Firefox: firefoxKey}

// documents turns the policy into one JSON object per browser: a list key below the browser's root becomes a
// nested name (WebsiteFilter\Block → {"WebsiteFilter": {"Block": [...]}}); an empty list or a nil flag is left out.
func documents(p Policy) (map[Browser]map[string]any, error) {
	out := map[Browser]map[string]any{Chrome: {}, Edge: {}, Firefox: {}}
	put := func(b Browser, key string, value any) error {
		root, ok := roots[b]
		rest, found := strings.CutPrefix(key, root)
		if !ok || !found {
			return fmt.Errorf("policy key %s is not under %s", key, root)
		}
		names := strings.Split(strings.Trim(rest, `\`), `\`)
		m := out[b]
		for _, n := range names[:len(names)-1] {
			next, _ := m[n].(map[string]any)
			if next == nil {
				next = map[string]any{}
				m[n] = next
			}
			m = next
		}
		m[names[len(names)-1]] = value
		return nil
	}
	for _, l := range p.Lists {
		if len(l.Values) == 0 {
			continue
		}
		if err := put(l.Browser, l.Key, slices.Clone(l.Values)); err != nil {
			return nil, err
		}
	}
	for _, f := range p.Flags {
		if f.Value == nil {
			continue
		}
		var v any = *f.Value
		if slices.Contains(booleanPolicies, f.Name) {
			v = *f.Value != 0
		}
		if err := put(f.Browser, f.Key+`\`+f.Name, v); err != nil {
			return nil, err
		}
	}
	return out, nil
}

func (s Linux) Apply(p Policy) ([]Browser, error) {
	docs, err := documents(p)
	if err != nil {
		return nil, err
	}
	var changed []Browser
	var errs []error
	for _, b := range []Browser{Chrome, Edge} {
		for _, dir := range chromiumDirs[b] {
			did, err := s.writeOwned(filepath.Join(s.Root, dir, policyFile), docs[b])
			if err != nil {
				errs = append(errs, err)
			}
			if did && !slices.Contains(changed, b) {
				changed = append(changed, b)
			}
		}
	}
	did, err := s.mergeFirefox(filepath.Join(s.Root, firefoxFile), docs[Firefox])
	if err != nil {
		errs = append(errs, err)
	}
	if did {
		changed = append(changed, Firefox)
	}
	return changed, errors.Join(errs...)
}

// writeOwned makes the file hold exactly doc, or removes it when doc is empty; it reports whether it changed.
func (s Linux) writeOwned(path string, doc map[string]any) (bool, error) {
	current, err := os.ReadFile(path)
	if errors.Is(err, os.ErrNotExist) {
		if len(doc) == 0 {
			return false, nil
		}
	} else if err != nil {
		return false, err
	}
	if len(doc) == 0 {
		return true, os.Remove(path)
	}
	want, err := json.MarshalIndent(doc, "", "  ")
	if err != nil {
		return false, err
	}
	if current != nil && sameJSON(current, want) {
		return false, nil
	}
	return true, writeFile(path, append(want, '\n'))
}

// mergeFirefox sets the agent's keys of policies.json to doc and keeps every other policy; a file that held only the
// agent's keys is removed when doc is empty. A file that is not valid JSON is not overwritten: it is someone else's.
func (s Linux) mergeFirefox(path string, doc map[string]any) (bool, error) {
	whole := map[string]any{}
	current, err := os.ReadFile(path)
	switch {
	case errors.Is(err, os.ErrNotExist):
		if len(doc) == 0 {
			return false, nil
		}
	case err != nil:
		return false, err
	default:
		if err := json.Unmarshal(current, &whole); err != nil {
			return false, fmt.Errorf("%s is not valid JSON, left as it is: %w", path, err)
		}
	}
	policies, _ := whole["policies"].(map[string]any)
	if policies == nil {
		if _, has := whole["policies"]; has {
			return false, fmt.Errorf("%s: \"policies\" is not an object, left as it is", path)
		}
		policies = map[string]any{}
	}
	for _, k := range firefoxOwned {
		delete(policies, k)
	}
	for k, v := range doc {
		policies[k] = v
	}
	whole["policies"] = policies
	if len(policies) == 0 && len(whole) == 1 {
		if current == nil {
			return false, nil
		}
		return true, os.Remove(path)
	}
	want, err := json.MarshalIndent(whole, "", "  ")
	if err != nil {
		return false, err
	}
	if current != nil && sameJSON(current, want) {
		return false, nil
	}
	return true, writeFile(path, append(want, '\n'))
}

func sameJSON(a, b []byte) bool {
	var x, y any
	if json.Unmarshal(a, &x) != nil || json.Unmarshal(b, &y) != nil {
		return false
	}
	ja, _ := json.Marshal(x)
	jb, _ := json.Marshal(y)
	return bytes.Equal(ja, jb)
}

// writeFile writes through a temporary file in the same directory and a rename, readable by every user (the browsers
// run as the signed-in user) and writable by root only.
func writeFile(path string, data []byte) error {
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return err
	}
	tmp, err := os.CreateTemp(filepath.Dir(path), ".classguard-*")
	if err != nil {
		return err
	}
	defer os.Remove(tmp.Name())
	if _, err := tmp.Write(data); err != nil {
		tmp.Close()
		return err
	}
	if err := tmp.Chmod(0o644); err != nil {
		tmp.Close()
		return err
	}
	if err := tmp.Close(); err != nil {
		return err
	}
	return os.Rename(tmp.Name(), path)
}

// Stop ends the selected processes of every user with SIGTERM. The name is the program's file name (from
// /proc/<pid>/exe, else comm); the path is the program's full path.
func (s Linux) Stop(selected func(name, path string) bool) ([]string, error) {
	entries, err := os.ReadDir(s.Proc)
	if err != nil {
		return nil, err
	}
	self := os.Getpid()
	var stopped []string
	var errs []error
	for _, e := range entries {
		pid, err := strconv.Atoi(e.Name())
		if err != nil || pid == self || pid <= 1 {
			continue
		}
		name, path := s.program(pid)
		if name == "" || !selected(name, path) {
			continue
		}
		if err := syscall.Kill(pid, syscall.SIGTERM); err != nil {
			if !errors.Is(err, syscall.ESRCH) {
				errs = append(errs, fmt.Errorf("%s (%d): %w", name, pid, err))
			}
			continue
		}
		stopped = append(stopped, name)
	}
	return stopped, errors.Join(errs...)
}

func (s Linux) program(pid int) (name, path string) {
	dir := filepath.Join(s.Proc, strconv.Itoa(pid))
	if p, err := os.Readlink(filepath.Join(dir, "exe")); err == nil {
		p = strings.TrimSuffix(p, " (deleted)")
		return filepath.Base(p), p
	}
	comm, err := os.ReadFile(filepath.Join(dir, "comm"))
	if err != nil {
		return "", ""
	}
	return strings.TrimSpace(string(comm)), ""
}
