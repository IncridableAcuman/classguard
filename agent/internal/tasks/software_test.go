package tasks

import (
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"io"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
)

type runCall struct {
	program string
	args    []string
}

func installer(t *testing.T, file []byte, code int) (*Installer, *[]runCall, *int) {
	var calls []runCall
	afters := 0
	in := &Installer{
		Dir: t.TempDir(),
		Fetch: func(_ context.Context, id string, w io.Writer, limit int64) error {
			if id != "p-1" {
				return errors.New("unknown package")
			}
			_, err := io.Copy(w, io.LimitReader(bytes.NewReader(file), limit))
			return err
		},
		Run: func(_ context.Context, program string, args ...string) (int, error) {
			if _, err := os.Stat(args0(program, args)); err != nil {
				return 0, err
			}
			calls = append(calls, runCall{program, args})
			return code, nil
		},
		After: func(context.Context) error { afters++; return nil },
	}
	return in, &calls, &afters
}

// args0 is the downloaded file in the call: the program itself, or the argument after /i for msiexec.
func args0(program string, args []string) string {
	if program == "msiexec.exe" {
		return args[1]
	}
	return program
}

func pkgOf(file []byte, fileType, silent string) Package {
	sum := sha256.Sum256(file)
	return Package{ID: "p-1", Name: "Chrome", Version: "120", FileType: fileType, Silent: silent,
		Size: int64(len(file)), SHA256: hex.EncodeToString(sum[:])}
}

func TestAnMsiIsInstalledSilentlyAfterItsHashIsChecked(t *testing.T) {
	file := []byte("MSI file content")
	in, calls, afters := installer(t, file, 3010)
	text, err := in.Install(context.Background(), pkgOf(file, "msi", "msi"))
	if err != nil {
		t.Fatal(err)
	}
	if len(*calls) != 1 || (*calls)[0].program != "msiexec.exe" || !slices.Equal((*calls)[0].args[2:],
		[]string{"/qn", "/norestart"}) || (*calls)[0].args[0] != "/i" {
		t.Fatalf("calls %+v", *calls)
	}
	if !strings.Contains(text, "restart is needed") || *afters != 1 {
		t.Fatalf("text %q afters %d", text, *afters)
	}
	// The file is removed after the installation.
	if left, _ := filepath.Glob(filepath.Join(in.Dir, "software", "*")); len(left) != 0 {
		t.Fatalf("left %v", left)
	}
}

func TestAnExeGetsOnlyTheFixedSwitchesOfItsKind(t *testing.T) {
	file := []byte("MZ program")
	in, calls, _ := installer(t, file, 0)
	if _, err := in.Install(context.Background(), pkgOf(file, "exe", "inno")); err != nil {
		t.Fatal(err)
	}
	if !slices.Equal((*calls)[0].args, []string{"/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART"}) {
		t.Fatalf("args %v", (*calls)[0].args)
	}
	// An exe exit code other than 0 fails, also 3010.
	in2, _, afters := installer(t, file, 3010)
	if _, err := in2.Install(context.Background(), pkgOf(file, "exe", "nsis")); err == nil || *afters != 0 {
		t.Fatalf("err %v afters %d", err, *afters)
	}
	if _, err := in.Install(context.Background(), pkgOf(file, "exe", "msi")); err == nil {
		t.Fatal("an exe with msi switches must be refused")
	}
	if _, err := in.Install(context.Background(), pkgOf(file, "exe", "--evil")); err == nil {
		t.Fatal("unknown switches must be refused")
	}
}

func TestAnotherFileThanTheSignedOneIsNeverRun(t *testing.T) {
	signed := []byte("the signed installer")
	in, calls, _ := installer(t, []byte("a swapped installer!"), 0)
	_, err := in.Install(context.Background(), pkgOf(signed, "exe", "quiet"))
	if err == nil || !strings.Contains(err.Error(), "not the signed package") || len(*calls) != 0 {
		t.Fatalf("err %v calls %v", err, *calls)
	}
	longer, _, _ := installer(t, append(append([]byte{}, signed...), 'x'), 0)
	if _, err := longer.Install(context.Background(), pkgOf(signed, "exe", "quiet")); err == nil {
		t.Fatal("a longer file must be refused")
	}
	none := &Installer{Dir: t.TempDir()}
	if _, err := none.Install(context.Background(), pkgOf(signed, "exe", "quiet")); err == nil ||
		!strings.Contains(err.Error(), "not supported") {
		t.Fatalf("err %v", err)
	}
}

type fakeSoftware struct {
	installed []Package
	removed   []string
	placed    []Package
}

func (f *fakeSoftware) Install(_ context.Context, p Package) (string, error) {
	f.installed = append(f.installed, p)
	return "installed", nil
}

func (f *fakeSoftware) Place(_ context.Context, p Package) (string, error) {
	f.placed = append(f.placed, p)
	return "saved " + p.Name, nil
}

func (f *fakeSoftware) Uninstall(_ context.Context, program string) (string, error) {
	f.removed = append(f.removed, program)
	return "removed " + program, nil
}

func TestTheLoopInstallsTheSignedPackageAndRemovesTheSignedProgram(t *testing.T) {
	future := time.Now().Add(7 * 24 * time.Hour)
	install := client.Task{ID: "i1", Kind: "install", ExpiresInSeconds: 600}
	install.Signed = signWith(testPrivate, map[string]any{"purpose": "device-task", "format": 1, "taskId": "i1",
		"deviceId": testDevice, "kind": "install", "expiresAt": future.UTC().Format(time.RFC3339),
		"package": map[string]any{"id": "p-1", "name": "Chrome", "version": "120", "fileType": "msi",
			"silent": "msi", "size": 10, "sha256": strings.Repeat("a", 64)}})
	remove := client.Task{ID: "u1", Kind: "uninstall", ExpiresInSeconds: 600}
	remove.Signed = signWith(testPrivate, map[string]any{"purpose": "device-task", "format": 1, "taskId": "u1",
		"deviceId": testDevice, "kind": "uninstall", "programName": "Roblox",
		"expiresAt": future.UTC().Format(time.RFC3339)})
	empty := client.Task{ID: "e1", Kind: "install", ExpiresInSeconds: 600}
	empty.Signed = sign(client.Task{ID: "e1", Kind: "install"}, testDevice, future)
	src := &fakeSource{tasks: []client.Task{install, remove, empty}, unsigned: true}
	soft := &fakeSoftware{}
	l := loop(t, src, &fakeRunner{})
	l.Software = soft
	if err := l.Once(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(soft.installed) != 1 || soft.installed[0].SHA256 != strings.Repeat("a", 64) ||
		!slices.Equal(soft.removed, []string{"Roblox"}) {
		t.Fatalf("installed %+v removed %v", soft.installed, soft.removed)
	}
	if r := src.results["u1"]; len(r) != 1 || r[0].Message != "removed Roblox" || r[0].Result != "succeeded" {
		t.Fatalf("result %+v", r)
	}
	if r := src.results["e1"]; len(r) != 1 || !strings.Contains(r[0].Message, "names no package") {
		t.Fatalf("result %+v", r)
	}
}

func TestAFileIsWrittenIntoTheClassGuardFolderOnlyWithTheSignedHash(t *testing.T) {
	file := []byte("%PDF lesson 5")
	in, calls, _ := installer(t, file, 0)
	in.Files = filepath.Join(t.TempDir(), "ClassGuard")
	p := pkgOf(file, "file", "")
	p.Name = "Dars 5.pdf"
	text, err := in.Place(context.Background(), p)
	if err != nil {
		t.Fatal(err)
	}
	got, err := os.ReadFile(filepath.Join(in.Files, "Dars 5.pdf"))
	if err != nil || !bytes.Equal(got, file) || len(*calls) != 0 || !strings.Contains(text, "Dars 5.pdf") {
		t.Fatalf("got %q err %v calls %v text %q", got, err, *calls, text)
	}
	// The same name again replaces the file.
	if _, err := in.Place(context.Background(), p); err != nil {
		t.Fatal(err)
	}
	if left, _ := os.ReadDir(in.Files); len(left) != 1 {
		t.Fatalf("left %v", left)
	}
	// Another file than the signed one, a folder in the name or an installer package are refused.
	swapped, _, _ := installer(t, []byte("%PDF other text"), 0)
	swapped.Files = in.Files
	if _, err := swapped.Place(context.Background(), p); err == nil || !strings.Contains(err.Error(), "not the signed") {
		t.Fatalf("err %v", err)
	}
	for _, name := range []string{"../x.pdf", `..\x.pdf`, "C:x", "CON", "nul.txt", ".x", "x.", ""} {
		bad := p
		bad.Name = name
		if _, err := in.Place(context.Background(), bad); err == nil {
			t.Fatalf("name %q accepted", name)
		}
	}
	exe := pkgOf(file, "exe", "quiet")
	if _, err := in.Place(context.Background(), exe); err == nil {
		t.Fatal("an installer must not be placed as a file")
	}
	none := &Installer{Dir: t.TempDir()}
	if _, err := none.Place(context.Background(), p); err == nil {
		t.Fatal("no folder must refuse")
	}
}

func TestTheLoopPlacesTheSignedFile(t *testing.T) {
	future := time.Now().Add(7 * 24 * time.Hour)
	task := client.Task{ID: "f1", Kind: "file", ExpiresInSeconds: 600}
	task.Signed = signWith(testPrivate, map[string]any{"purpose": "device-task", "format": 1, "taskId": "f1",
		"deviceId": testDevice, "kind": "file", "expiresAt": future.UTC().Format(time.RFC3339),
		"package": map[string]any{"id": "p-2", "name": "Dars.pdf", "version": nil, "fileType": "file",
			"silent": nil, "size": 5, "sha256": strings.Repeat("b", 64)}})
	src := &fakeSource{tasks: []client.Task{task}, unsigned: true}
	soft := &fakeSoftware{}
	l := loop(t, src, &fakeRunner{})
	l.Software = soft
	if err := l.Once(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(soft.placed) != 1 || soft.placed[0].Name != "Dars.pdf" || src.results["f1"][0].Message != "saved Dars.pdf" {
		t.Fatalf("placed %+v results %+v", soft.placed, src.results["f1"])
	}
}

type fakeScreen struct {
	asked   [][2]string
	control []bool
}

func (f *fakeScreen) Run(_ context.Context, session, viewer string, control bool) (string, error) {
	f.asked = append(f.asked, [2]string{session, viewer})
	f.control = append(f.control, control)
	return "accepted", nil
}

func TestTheLoopAsksForTheSignedScreenSession(t *testing.T) {
	future := time.Now().Add(10 * time.Minute)
	task := client.Task{ID: "s1", Kind: "screen", ExpiresInSeconds: 600}
	task.Signed = signWith(testPrivate, map[string]any{"purpose": "device-task", "format": 1, "taskId": "s1",
		"deviceId": testDevice, "kind": "screen", "expiresAt": future.UTC().Format(time.RFC3339),
		"screenSessionId": "ss-1", "viewer": "Aziza", "control": true})
	bare := client.Task{ID: "s2", Kind: "screen", ExpiresInSeconds: 600}
	bare.Signed = sign(client.Task{ID: "s2", Kind: "screen"}, testDevice, future)
	src := &fakeSource{tasks: []client.Task{task, bare}, unsigned: true}
	screen := &fakeScreen{}
	l := loop(t, src, &fakeRunner{})
	l.Screen = screen
	if err := l.Once(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(screen.asked) != 1 || screen.asked[0] != [2]string{"ss-1", "Aziza"} || !screen.control[0] ||
		src.results["s1"][0].Result != "succeeded" {
		t.Fatalf("asked %v results %+v", screen.asked, src.results["s1"])
	}
	if r := src.results["s2"]; len(r) != 1 || !strings.Contains(r[0].Message, "no screen session") {
		t.Fatalf("result %+v", r)
	}
}
