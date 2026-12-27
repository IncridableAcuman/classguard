//go:build !windows

package screen

import (
	"context"
	"errors"
)

// Launch is nil outside Windows: screen viewing is not supported there yet.
var Launch func(ctx context.Context) (*Helper, error)

// LaunchCommand is nil outside Windows, like Launch.
var LaunchCommand func(ctx context.Context, command string) (*Helper, error)

// RunHelper is the screen-helper command, which exists only on Windows.
func RunHelper() error {
	return errors.New("screen viewing is not supported on this system")
}
