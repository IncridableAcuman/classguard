package tasks

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"regexp"
	"strings"
)

// Software deployment (map 9.7 to 9.12, D-258). An install task names a package with its SHA-256 inside the signed
// task document; the agent downloads the file, refuses it unless size and SHA-256 match, and runs the installer
// silently with fixed arguments: msiexec /i <file> /qn /norestart, or the program with the switches of its kind. An
// uninstall task names a program as the Windows list of installed programs shows it; the agent removes it with its
// own silent removal command, or msiexec /x for Windows Installer programs, and refuses a program without one.

// Package is the package of a signed install task.
type Package struct {
	ID       string `json:"id"`
	Name     string `json:"name"`
	Version  string `json:"version"`
	FileType string `json:"fileType"` // msi or exe
	Silent   string `json:"silent"`   // msi, nsis, inno or quiet
	Size     int64  `json:"size"`
	SHA256   string `json:"sha256"`
}

// SilentArgs are the fixed switches of each kind of installer; there is no free argument.
var SilentArgs = map[string][]string{
	"nsis":  {"/S"},
	"inno":  {"/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART"},
	"quiet": {"/quiet", "/norestart"},
}

// Software installs and removes programs, and places files (D-269).
type Software interface {
	Install(ctx context.Context, p Package) (string, error)
	Uninstall(ctx context.Context, program string) (string, error)
	Place(ctx context.Context, p Package) (string, error)
}

// Installer is the Software of this agent; Run and Remove are the system parts (Windows only).
type Installer struct {
	Dir   string
	Fetch func(ctx context.Context, id string, w io.Writer, limit int64) error
	// Run runs the program with the arguments and answers its exit code.
	Run func(ctx context.Context, program string, args ...string) (int, error)
	// Remove removes the program of that name from the list of installed programs.
	Remove func(ctx context.Context, program string) (string, error)
	// After is called after a successful change, to send the inventory at once.
	After func(ctx context.Context) error
	// Files is the fixed folder files from the server are written to (D-269); empty refuses file tasks.
	Files string
}

// reserved are names Windows keeps for devices.
var reserved = regexp.MustCompile(`(?i)^(con|prn|aux|nul|com[1-9]|lpt[1-9])(\..*)?$`)

// SafeFileName reports whether name is a plain file name: no folder, no reserved name, no leading or trailing dot.
func SafeFileName(name string) bool {
	if name == "" || len(name) > 400 || strings.ContainsAny(name, `\/:*?"<>|`) || strings.HasPrefix(name, ".") ||
		strings.HasSuffix(name, ".") || strings.HasSuffix(name, " ") || reserved.MatchString(name) {
		return false
	}
	for _, r := range name {
		if r < 0x20 || r == 0x7f {
			return false
		}
	}
	return true
}

// Place downloads a plain file of a signed file task and writes it under its name into the ClassGuard folder,
// replacing a file of the same name. The file is never run (D-269).
func (in *Installer) Place(ctx context.Context, p Package) (string, error) {
	if in.Files == "" {
		return "", errors.New("receiving files is not supported on this system")
	}
	if p.FileType != "file" || p.ID == "" || len(p.SHA256) != 64 || p.Size <= 0 {
		return "", errors.New("refused: the signed file is not complete")
	}
	if !SafeFileName(p.Name) {
		return "", errors.New("refused: not a plain file name")
	}
	if err := os.MkdirAll(in.Files, 0o755); err != nil {
		return "", err
	}
	target := filepath.Join(in.Files, p.Name)
	tmp := filepath.Join(in.Files, "."+strings.ToLower(p.SHA256)+".part")
	if err := in.download(ctx, p, tmp); err != nil {
		return "", err
	}
	_ = os.Chmod(tmp, 0o644)
	_ = os.Remove(target)
	if err := os.Rename(tmp, target); err != nil {
		os.Remove(tmp)
		return "", fmt.Errorf("file not written: %w", err)
	}
	return fmt.Sprintf("saved %s (%d bytes)", target, p.Size), nil
}

// msiSuccess are the exit codes of a successful Windows Installer run: done, done and restart started, done and
// restart needed.
var msiSuccess = map[int]string{0: "installed", 1641: "installed, the computer restarts", 3010: "installed, a restart is needed"}

func (in *Installer) Install(ctx context.Context, p Package) (string, error) {
	if in.Run == nil {
		return "", errors.New("installing programs is not supported on this system")
	}
	if p.ID == "" || len(p.SHA256) != 64 || p.Size <= 0 || (p.FileType != "msi" && p.FileType != "exe") {
		return "", errors.New("refused: the signed package is not complete")
	}
	if p.FileType == "msi" && p.Silent != "msi" || p.FileType == "exe" && SilentArgs[p.Silent] == nil {
		return "", errors.New("refused: unknown silent switches")
	}
	dir := filepath.Join(in.Dir, "software")
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return "", err
	}
	path := filepath.Join(dir, strings.ToLower(p.SHA256)+"."+p.FileType)
	if err := in.download(ctx, p, path); err != nil {
		return "", err
	}
	defer os.Remove(path)
	var code int
	var err error
	if p.FileType == "msi" {
		code, err = in.Run(ctx, "msiexec.exe", "/i", path, "/qn", "/norestart")
	} else {
		code, err = in.Run(ctx, path, SilentArgs[p.Silent]...)
	}
	if err != nil {
		return "", fmt.Errorf("installer not started: %w", err)
	}
	if text, ok := msiSuccess[code]; ok && (code == 0 || p.FileType == "msi") {
		in.after(ctx)
		return fmt.Sprintf("%s %s %s (exit code %d)", text, p.Name, p.Version, code), nil
	}
	return "", fmt.Errorf("the installer ended with exit code %d", code)
}

// download writes the file next to its final name and keeps it only when size and SHA-256 match the signed task.
func (in *Installer) download(ctx context.Context, p Package, path string) error {
	if in.Fetch == nil {
		return errors.New("downloads are not available")
	}
	part := path + ".part"
	f, err := os.OpenFile(part, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}
	h := sha256.New()
	counter := &counting{}
	err = in.Fetch(ctx, p.ID, io.MultiWriter(f, h, counter), p.Size+1)
	if cerr := f.Close(); err == nil {
		err = cerr
	}
	if err != nil {
		os.Remove(part)
		return fmt.Errorf("package not downloaded: %w", err)
	}
	if counter.n != p.Size || !strings.EqualFold(hex.EncodeToString(h.Sum(nil)), p.SHA256) {
		os.Remove(part)
		return errors.New("refused: the downloaded file is not the signed package (size or SHA-256 differs)")
	}
	return os.Rename(part, path)
}

func (in *Installer) Uninstall(ctx context.Context, program string) (string, error) {
	if in.Remove == nil {
		return "", errors.New("removing programs is not supported on this system")
	}
	text, err := in.Remove(ctx, program)
	if err == nil {
		in.after(ctx)
	}
	return text, err
}

func (in *Installer) after(ctx context.Context) {
	if in.After != nil {
		_ = in.After(ctx)
	}
}

type counting struct{ n int64 }

func (c *counting) Write(b []byte) (int, error) {
	c.n += int64(len(b))
	return len(b), nil
}
