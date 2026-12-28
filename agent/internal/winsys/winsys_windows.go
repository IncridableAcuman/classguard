//go:build windows

package winsys

import (
	"os"
	"path/filepath"
	"time"
)

// CommandTime bounds one run of a system program (netsh, ipconfig, PowerShell) so a hung one cannot block a loop.
const CommandTime = 2 * time.Minute

// Root is the Windows folder (%SystemRoot%, C:\Windows when unset).
func Root() string {
	if root := os.Getenv("SystemRoot"); root != "" {
		return root
	}
	return `C:\Windows`
}

// System32 is the path of a program in the system folder.
func System32(name string) string {
	return filepath.Join(Root(), "System32", name)
}

// PowerShell is Windows PowerShell 5.1 in the system folder.
func PowerShell() string {
	return System32(`WindowsPowerShell\v1.0\powershell.exe`)
}

// PowerShellArgs run one command without profile or prompts; the command follows.
var PowerShellArgs = []string{"-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command"}
