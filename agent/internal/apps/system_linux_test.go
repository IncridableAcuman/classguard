//go:build linux

package apps

import (
	"os"
	"path/filepath"
	"testing"
)

func TestLinuxListsUserProgramsFromProc(t *testing.T) {
	proc := t.TempDir()
	add := func(pid, uid, exe, comm string) {
		dir := filepath.Join(proc, pid)
		if err := os.MkdirAll(dir, 0o755); err != nil {
			t.Fatal(err)
		}
		os.WriteFile(filepath.Join(dir, "status"), []byte("Name:\tx\nUid:\t"+uid+"\t"+uid+"\t"+uid+"\t"+uid+"\n"), 0o644)
		os.WriteFile(filepath.Join(dir, "comm"), []byte(comm+"\n"), 0o644)
		if exe != "" {
			os.Symlink(exe, filepath.Join(dir, "exe"))
		}
	}
	add("100", "1000", "/opt/games/minecraft", "minecraft")
	add("101", "0", "/usr/sbin/sshd", "sshd")
	add("102", "65534", "/usr/bin/x", "x")
	add("103", "1001", "", "steam")
	os.MkdirAll(filepath.Join(proc, "self"), 0o755)
	list, err := (&Linux{Proc: proc}).Processes()
	if err != nil {
		t.Fatal(err)
	}
	users := map[string]bool{}
	for _, p := range list {
		users[p.Name] = p.User
	}
	if !users["minecraft"] || users["sshd"] || users["x"] || !users["steam"] {
		t.Fatalf("processes %+v", list)
	}
	r := Rule{Mode: "block", Entries: []string{"/opt/games/", "steam"}}
	stops := 0
	for _, p := range list {
		if Decide(r, p, &Linux{}) {
			stops++
		}
	}
	if stops != 2 {
		t.Fatalf("stops %d of %+v", stops, list)
	}
}
