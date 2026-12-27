//go:build !windows

package tasks

import "context"

// RunProgram is nil outside Windows: the packages are Windows installers.
var RunProgram func(ctx context.Context, program string, args ...string) (int, error)

// RemoveProgram is nil outside Windows.
var RemoveProgram func(ctx context.Context, program string) (string, error)
