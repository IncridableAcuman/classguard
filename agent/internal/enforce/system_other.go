//go:build !windows

package enforce

import "errors"

// ErrUnsupported: browser policies are written only on Windows in this version (C-5b, D-169).
var ErrUnsupported = errors.New("browser policies are applied only on Windows")

type unsupported struct{}

// Default is the system of this computer.
func Default() System { return unsupported{} }

func (unsupported) Apply(Policy) ([]Browser, error)                     { return nil, ErrUnsupported }
func (unsupported) Stop(func(name, path string) bool) ([]string, error) { return nil, nil }
