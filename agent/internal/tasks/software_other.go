//go:build !windows

package tasks

import (
	"context"
	"runtime"
)

// FilesDir is the folder files from the server go to (D-269): on Linux a folder every user can read.
func FilesDir() string {
	if runtime.GOOS == "linux" {
		return "/srv/classguard/files"
	}
	return ""
}

// RunProgram is nil outside Windows: the packages are Windows installers.
var RunProgram func(ctx context.Context, program string, args ...string) (int, error)

// RemoveProgram is nil outside Windows.
var RemoveProgram func(ctx context.Context, program string) (string, error)
