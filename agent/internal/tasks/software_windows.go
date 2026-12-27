//go:build windows

package tasks

import (
	"context"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"

	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

// FilesDir is the folder files from the server go to (D-269): ClassGuard in the public documents, which every
// user of the computer can open.
func FilesDir() string {
	public := os.Getenv("PUBLIC")
	if public == "" {
		public = `C:\Users\Public`
	}
	return filepath.Join(public, "Documents", "ClassGuard")
}

// RunProgram runs a program without a shell and answers its exit code.
func RunProgram(ctx context.Context, program string, args ...string) (int, error) {
	cmd := exec.CommandContext(ctx, program, args...)
	err := cmd.Run()
	var exit *exec.ExitError
	if errors.As(err, &exit) {
		return exit.ExitCode(), nil
	}
	if err != nil {
		return 0, err
	}
	return 0, nil
}

var uninstallKeys = []string{
	`SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall`,
	`SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall`,
}

// RemoveProgram removes the program whose DisplayName is program: a Windows Installer program with msiexec /x and its
// product code, another with its own QuietUninstallString. A program with only an interactive removal is refused.
func RemoveProgram(ctx context.Context, program string) (string, error) {
	for _, path := range uninstallKeys {
		root, err := registry.OpenKey(registry.LOCAL_MACHINE, path, registry.ENUMERATE_SUB_KEYS)
		if err != nil {
			continue
		}
		names, _ := root.ReadSubKeyNames(-1)
		root.Close()
		for _, sub := range names {
			k, err := registry.OpenKey(registry.LOCAL_MACHINE, path+`\`+sub, registry.QUERY_VALUE)
			if err != nil {
				continue
			}
			display, _, _ := k.GetStringValue("DisplayName")
			msi, _, _ := k.GetIntegerValue("WindowsInstaller")
			quiet, _, _ := k.GetStringValue("QuietUninstallString")
			k.Close()
			if !strings.EqualFold(strings.TrimSpace(display), program) {
				continue
			}
			var code int
			if msi == 1 && strings.HasPrefix(sub, "{") {
				code, err = RunProgram(ctx, "msiexec.exe", "/x", sub, "/qn", "/norestart")
			} else if quiet != "" {
				argv, perr := windows.DecomposeCommandLine(quiet)
				if perr != nil || len(argv) == 0 {
					return "", errors.New("the program's silent removal command is not readable")
				}
				code, err = RunProgram(ctx, argv[0], argv[1:]...)
			} else {
				return "", errors.New("refused: the program has no silent removal")
			}
			if err != nil {
				return "", fmt.Errorf("removal not started: %w", err)
			}
			if code == 0 || code == 3010 || code == 1641 {
				return fmt.Sprintf("removed %s (exit code %d)", display, code), nil
			}
			return "", fmt.Errorf("the removal ended with exit code %d", code)
		}
	}
	return "", fmt.Errorf("not installed: no program named %q", program)
}
