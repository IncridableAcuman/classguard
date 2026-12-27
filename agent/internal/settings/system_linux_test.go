//go:build linux

package settings

import (
	"context"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"
)

type fakeLinux struct {
	installed []string
	ufwActive bool
	units     map[string]bool
	calls     []string
}

func (f *fakeLinux) system(root string) linux {
	return linux{root: root, has: func(n string) bool { return slices.Contains(f.installed, n) },
		run: func(_ context.Context, name string, args ...string) (string, error) {
			call := name + " " + strings.Join(args, " ")
			f.calls = append(f.calls, call)
			switch call {
			case "ufw status":
				if f.ufwActive {
					return "Status: active", nil
				}
				return "Status: inactive", nil
			case "ufw --force enable":
				f.ufwActive = true
			case "ufw disable":
				f.ufwActive = false
			}
			if name == "systemctl" && args[0] == "is-active" {
				if f.units[strings.TrimSuffix(args[1], ".service")] {
					return "active", nil
				}
				return "", os.ErrNotExist
			}
			return "", nil
		}}
}

func TestLinuxFirewallWithUfwIsTurnedOnAndBackOff(t *testing.T) {
	f := &fakeLinux{installed: []string{"ufw"}}
	s := f.system(t.TempDir())
	ctx := context.Background()
	if v, err := s.Read(ctx, Firewall); err != nil || v != ufwOff {
		t.Fatalf("read = %q, %v", v, err)
	}
	if err := s.Write(ctx, Firewall, "on"); err != nil {
		t.Fatal(err)
	}
	if v, _ := s.Read(ctx, Firewall); v != "on" {
		t.Errorf("after enable = %q", v)
	}
	if err := s.Write(ctx, Firewall, ufwOff); err != nil || f.ufwActive {
		t.Errorf("original not put back: %v", err)
	}
}

func TestLinuxWithoutAFirewallToolOrDconfIsNotSupported(t *testing.T) {
	s := (&fakeLinux{}).system(t.TempDir())
	for _, name := range Names {
		if _, err := s.Read(context.Background(), name); err != ErrUnsupported {
			t.Errorf("%s: %v", name, err)
		}
	}
}

func TestLinuxFirewalldIsReadFromItsService(t *testing.T) {
	f := &fakeLinux{installed: []string{"firewall-cmd"}, units: map[string]bool{}}
	s := f.system(t.TempDir())
	if v, _ := s.Read(context.Background(), Firewall); v != firewalldO {
		t.Errorf("read = %q", v)
	}
	_ = s.Write(context.Background(), Firewall, "on")
	if !slices.Contains(f.calls, "systemctl enable --now firewalld") {
		t.Errorf("calls = %v", f.calls)
	}
}

func TestLinuxScreenLockIsALockedDconfSettingAndGoesAway(t *testing.T) {
	root := t.TempDir()
	f := &fakeLinux{installed: []string{"dconf"}}
	s := f.system(root)
	ctx := context.Background()
	want, _ := s.Desired(ScreenLock, []byte("5"))
	if v, err := s.Read(ctx, ScreenLock); err != nil || v != absent {
		t.Fatalf("read = %q, %v", v, err)
	}
	if err := s.Write(ctx, ScreenLock, want); err != nil {
		t.Fatal(err)
	}
	if v, _ := s.Read(ctx, ScreenLock); v != "300" {
		t.Errorf("after write = %q", v)
	}
	locks, _ := os.ReadFile(filepath.Join(root, dconfLocks))
	if !strings.Contains(string(locks), "/org/gnome/desktop/session/idle-delay") {
		t.Errorf("locks = %q", locks)
	}
	if p, _ := os.ReadFile(filepath.Join(root, dconfUser)); !strings.Contains(string(p), "system-db:local") {
		t.Errorf("profile = %q", p)
	}
	if !slices.Contains(f.calls, "dconf update") {
		t.Errorf("dconf not updated: %v", f.calls)
	}
	if err := s.Write(ctx, ScreenLock, absent); err != nil {
		t.Fatal(err)
	}
	if v, _ := s.Read(ctx, ScreenLock); v != absent {
		t.Errorf("after removal = %q", v)
	}
}

func TestLinuxScreenLockRefusesAProfileWithoutTheLocalDatabase(t *testing.T) {
	root := t.TempDir()
	if err := writeRootFile(filepath.Join(root, dconfUser), "user-db:user\nsystem-db:site\n"); err != nil {
		t.Fatal(err)
	}
	s := (&fakeLinux{installed: []string{"dconf"}}).system(root)
	if err := s.Write(context.Background(), ScreenLock, "300"); err == nil {
		t.Error("a profile without system-db:local must be refused")
	}
}

func TestLinuxRemoteAccessNamesRunningServicesOnce(t *testing.T) {
	f := &fakeLinux{units: map[string]bool{"ssh": true, "sshd": true, "xrdp": true}}
	got, err := f.system(t.TempDir()).RemoteAccess(context.Background())
	if err != nil || !slices.Equal(got, []string{"ssh", "xrdp"}) {
		t.Errorf("remote = %v, %v", got, err)
	}
}
