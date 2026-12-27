//go:build !windows && !linux

package enforce

type unsupported struct{}

// Default is the system of this computer.
func Default() System { return unsupported{} }

func (unsupported) Apply(Policy) ([]Browser, error)                     { return nil, ErrUnsupported }
func (unsupported) Stop(func(name, path string) bool) ([]string, error) { return nil, nil }
