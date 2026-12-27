//go:build !windows

package screenlock

import "context"

// Show is nil outside Windows: the screen lock is not supported there yet.
var Show func(ctx context.Context, s State) (Overlay, error)

// RunHelper is the lock-helper command, which exists only on Windows.
func RunHelper() error {
	return ErrUnsupported
}
