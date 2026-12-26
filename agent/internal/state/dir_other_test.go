//go:build !windows

package state

import (
	"errors"
	"os"
	"path/filepath"
	"testing"
)

func TestPrepareMakesAPrivateDirectoryAndSecureTightensIt(t *testing.T) {
	dir := filepath.Join(t.TempDir(), "data")
	if err := Prepare(dir); err != nil {
		t.Fatal(err)
	}
	if err := os.Chmod(dir, 0o755); err != nil {
		t.Fatal(err)
	}
	if err := Secure(dir); err != nil {
		t.Fatal(err)
	}
	info, err := os.Stat(dir)
	if err != nil {
		t.Fatal(err)
	}
	if info.Mode().Perm() != 0o700 {
		t.Fatalf("mode %v", info.Mode().Perm())
	}
}

// A link made in advance by someone else could lead the key anywhere: refused, nothing written.
func TestALinkIsRefused(t *testing.T) {
	base := t.TempDir()
	target := filepath.Join(base, "elsewhere")
	if err := os.Mkdir(target, 0o777); err != nil {
		t.Fatal(err)
	}
	link := filepath.Join(base, "data")
	if err := os.Symlink(target, link); err != nil {
		t.Fatal(err)
	}
	for name, call := range map[string]func(string) error{"Prepare": Prepare, "Secure": Secure} {
		if err := call(link); !errors.Is(err, ErrUntrustedDir) {
			t.Fatalf("%s: %v", name, err)
		}
	}
}

func TestAFileInPlaceOfTheDirectoryIsRefused(t *testing.T) {
	path := filepath.Join(t.TempDir(), "data")
	if err := os.WriteFile(path, nil, 0o600); err != nil {
		t.Fatal(err)
	}
	if err := Prepare(path); !errors.Is(err, ErrUntrustedDir) {
		t.Fatal(err)
	}
}

func TestSecureNeedsTheDirectory(t *testing.T) {
	if err := Secure(filepath.Join(t.TempDir(), "missing")); err == nil {
		t.Fatal("no error for a missing directory")
	}
}
