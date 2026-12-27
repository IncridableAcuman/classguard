//go:build !windows && !linux

package bell

import (
	"context"
	"errors"
)

// Play is nil here: the bell is not supported on this system yet.
var Play func(ctx context.Context, sound string, times int) error

// RunHelper exists only on Windows.
func RunHelper([]string) error { return errors.New("bell-helper is used only on Windows") }
