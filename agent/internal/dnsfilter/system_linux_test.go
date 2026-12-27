package dnsfilter

import (
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"
)

func linuxRoot(t *testing.T) (Linux, string) {
	t.Helper()
	root := t.TempDir()
	os.MkdirAll(filepath.Join(root, "etc"), 0o755)
	os.MkdirAll(filepath.Join(root, "run/systemd/resolve"), 0o755)
	return Linux{Root: root, State: filepath.Join(root, "state")}, root
}

func TestLinuxTakesALinkAndPutsTheOriginalLinkBack(t *testing.T) {
	l, root := linuxRoot(t)
	stub := "/run/systemd/resolve/stub-resolv.conf"
	os.WriteFile(filepath.Join(root, stub), []byte("nameserver 127.0.0.53\nsearch school.lan\n"), 0o644)
	// The link is absolute on a computer; inside the test root it must point into the root to be followed.
	os.Symlink(filepath.Join(root, stub), filepath.Join(root, "etc/resolv.conf"))

	up, err := l.Take([]string{"127.0.0.1"})
	if err != nil {
		t.Fatal(err)
	}
	if !slices.Equal(up, []string{"127.0.0.53:53"}) {
		t.Fatalf("upstream %v", up)
	}
	target, _ := os.Readlink(filepath.Join(root, "etc/resolv.conf"))
	own, _ := os.ReadFile(filepath.Join(root, ownConf))
	if target != ownConf || !strings.Contains(string(own), "nameserver 127.0.0.1\nnameserver 127.0.0.53\nsearch school.lan\n") {
		t.Fatalf("link %q, file %s", target, own)
	}
	// Taken again (every minute): the original stays the first one, not the agent's own file.
	if up, err := l.Take([]string{"127.0.0.1"}); err != nil || !slices.Equal(up, []string{"127.0.0.53:53"}) {
		t.Fatalf("second take %v %v", up, err)
	}

	if err := l.Restore(); err != nil {
		t.Fatal(err)
	}
	if target, _ := os.Readlink(filepath.Join(root, "etc/resolv.conf")); target != filepath.Join(root, stub) {
		t.Fatalf("restored link %q", target)
	}
	if _, err := os.Stat(filepath.Join(root, ownConf)); !os.IsNotExist(err) {
		t.Error("the agent's file must be removed")
	}
	if err := l.Restore(); err != nil {
		t.Errorf("a second restore is nothing to do: %v", err)
	}
}

func TestLinuxTakesAFileAndPutsItsContentBack(t *testing.T) {
	l, root := linuxRoot(t)
	original := "# by hand\nnameserver 10.0.0.2\nnameserver 127.0.0.1\nnameserver 8.8.8.8\nnameserver 1.1.1.1\n"
	os.WriteFile(filepath.Join(root, "etc/resolv.conf"), []byte(original), 0o644)
	up, err := l.Take([]string{"127.0.0.1"})
	if err != nil {
		t.Fatal(err)
	}
	if !slices.Equal(up, []string{"10.0.0.2:53", "8.8.8.8:53", "1.1.1.1:53"}) {
		t.Fatalf("upstream %v", up)
	}
	own, _ := os.ReadFile(filepath.Join(root, ownConf))
	if strings.Count(string(own), "nameserver") != 3 || strings.Contains(string(own), "1.1.1.1") {
		t.Fatalf("three nameservers, the filter first: %s", own)
	}
	if err := l.Restore(); err != nil {
		t.Fatal(err)
	}
	back, _ := os.ReadFile(filepath.Join(root, "etc/resolv.conf"))
	if string(back) != original {
		t.Fatalf("restored %q", back)
	}
	if fi, _ := os.Lstat(filepath.Join(root, "etc/resolv.conf")); fi.Mode()&os.ModeSymlink != 0 {
		t.Error("a file was there, a file comes back")
	}
}
