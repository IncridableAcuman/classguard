//go:build linux

package enforce

import (
	"encoding/json"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"testing"
	"time"
)

func readJSON(t *testing.T, path string) map[string]any {
	t.Helper()
	data, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	var m map[string]any
	if err := json.Unmarshal(data, &m); err != nil {
		t.Fatal(err)
	}
	return m
}

func TestLinuxWritesChromiumFilesAndFirefoxKeysAndRemovesThemAfterwards(t *testing.T) {
	root := t.TempDir()
	s := Linux{Root: root, Proc: "/proc"}
	ff := filepath.Join(root, firefoxFile)
	if err := writeFile(ff, []byte(`{"policies":{"DisableTelemetry":true,"DisablePrivateBrowsing":false}}`)); err != nil {
		t.Fatal(err)
	}
	p := Build(&Plan{Mode: "allow_only", Domains: []string{"kundalik.com"}, Pages: []string{"youtube.com/watch?v=1"}})
	changed, err := s.Apply(p)
	if err != nil {
		t.Fatal(err)
	}
	if !slices.Equal(changed, []Browser{Chrome, Edge, Firefox}) {
		t.Errorf("changed = %v", changed)
	}
	for _, dir := range append(chromiumDirs[Chrome], chromiumDirs[Edge]...) {
		path := filepath.Join(root, dir, policyFile)
		m := readJSON(t, path)
		if b, _ := m["URLBlocklist"].([]any); len(b) != 1 || b[0] != "*" {
			t.Errorf("%s URLBlocklist = %v", dir, m["URLBlocklist"])
		}
		if a, _ := m["URLAllowlist"].([]any); len(a) != 2 || a[0] != "kundalik.com" || a[1] != ".youtube.com/watch?v=1" {
			t.Errorf("%s URLAllowlist = %v", dir, m["URLAllowlist"])
		}
		if m["BrowserGuestModeEnabled"] != false {
			t.Errorf("%s guest = %v", dir, m["BrowserGuestModeEnabled"])
		}
		if info, _ := os.Stat(path); info.Mode().Perm() != 0o644 {
			t.Errorf("%s mode %v", dir, info.Mode())
		}
	}
	if m := readJSON(t, filepath.Join(root, chromiumDirs[Chrome][0], policyFile)); m["IncognitoModeAvailability"] != 1.0 {
		t.Errorf("incognito = %v", m["IncognitoModeAvailability"])
	}
	if m := readJSON(t, filepath.Join(root, chromiumDirs[Edge][0], policyFile)); m["InPrivateModeAvailability"] != 1.0 {
		t.Errorf("inprivate = %v", m["InPrivateModeAvailability"])
	}
	pol := readJSON(t, ff)["policies"].(map[string]any)
	if pol["DisableTelemetry"] != true || pol["DisablePrivateBrowsing"] != true {
		t.Errorf("firefox policies = %v", pol)
	}
	if doh, _ := pol["DNSOverHTTPS"].(map[string]any); doh["Enabled"] != false || doh["Locked"] != true {
		t.Errorf("firefox DNSOverHTTPS = %v", pol["DNSOverHTTPS"])
	}
	wf := pol["WebsiteFilter"].(map[string]any)
	if b := wf["Block"].([]any); len(b) != 1 || b[0] != "<all_urls>" {
		t.Errorf("firefox block = %v", wf["Block"])
	}

	// The same rules again: nothing is written, nothing is reported.
	if changed, err := s.Apply(p); err != nil || len(changed) != 0 {
		t.Errorf("second apply = %v, %v", changed, err)
	}

	// No rule set: the agent's files go, the other Firefox policy stays.
	if changed, err := s.Apply(Build(nil)); err != nil || len(changed) != 3 {
		t.Fatalf("removal = %v, %v", changed, err)
	}
	for _, dir := range append(chromiumDirs[Chrome], chromiumDirs[Edge]...) {
		if _, err := os.Stat(filepath.Join(root, dir, policyFile)); !os.IsNotExist(err) {
			t.Errorf("%s still there: %v", dir, err)
		}
	}
	pol = readJSON(t, ff)["policies"].(map[string]any)
	if len(pol) != 1 || pol["DisableTelemetry"] != true {
		t.Errorf("firefox after removal = %v", pol)
	}
}

func TestLinuxRemovesAFirefoxFileThatHeldOnlyItsKeysAndLeavesBrokenFilesAlone(t *testing.T) {
	root := t.TempDir()
	s := Linux{Root: root, Proc: "/proc"}
	if _, err := s.Apply(Build(&Plan{Mode: "block", Domains: []string{"x.example"}})); err != nil {
		t.Fatal(err)
	}
	if _, err := s.Apply(Build(nil)); err != nil {
		t.Fatal(err)
	}
	ff := filepath.Join(root, firefoxFile)
	if _, err := os.Stat(ff); !os.IsNotExist(err) {
		t.Errorf("policies.json still there: %v", err)
	}
	if changed, err := s.Apply(Build(nil)); err != nil || len(changed) != 0 {
		t.Errorf("nothing to remove = %v, %v", changed, err)
	}
	if err := writeFile(ff, []byte("{not json")); err != nil {
		t.Fatal(err)
	}
	if _, err := s.Apply(Build(&Plan{Mode: "block", Domains: []string{"x.example"}})); err == nil {
		t.Error("a broken policies.json must be reported")
	}
	if data, _ := os.ReadFile(ff); string(data) != "{not json" {
		t.Errorf("broken file overwritten: %q", data)
	}
}

func TestLinuxStopsTheSelectedProcess(t *testing.T) {
	cmd := exec.Command("sleep", "30")
	if err := cmd.Start(); err != nil {
		t.Skip(err)
	}
	done := make(chan error, 1)
	go func() { done <- cmd.Wait() }()
	stopped, err := Default().Stop(func(name, path string) bool {
		return name == "sleep" && filepath.IsAbs(path)
	})
	if err != nil {
		t.Log(err) // other users' sleep processes may not be ours to stop
	}
	if !slices.Contains(stopped, "sleep") {
		t.Fatalf("stopped = %v", stopped)
	}
	select {
	case <-done:
	case <-time.After(5 * time.Second):
		cmd.Process.Kill()
		t.Fatal("process still runs")
	}
}

func TestFirefoxAndOtherBrowserNamesOnLinux(t *testing.T) {
	for _, n := range []string{"firefox", "firefox-bin", "firefox-esr", "firefox.exe"} {
		if !IsFirefox(n, "") {
			t.Errorf("%s is Firefox", n)
		}
	}
	for _, n := range []string{"opera", "brave", "vivaldi-bin", "yandex_browser"} {
		if !IsOtherBrowser(n, "") {
			t.Errorf("%s must be stopped", n)
		}
	}
	for _, n := range []string{"chrome", "chromium", "msedge", "firefox"} {
		if IsOtherBrowser(n, "") {
			t.Errorf("%s is managed, not stopped", n)
		}
	}
}
