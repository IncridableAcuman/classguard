//go:build !windows && !linux

package dnsfilter

type unsupported struct{}

// Default is the DNS system of this computer.
func Default(string) System { return unsupported{} }

func (unsupported) Take([]string) ([]string, error) { return nil, ErrUnsupported }
func (unsupported) Restore() error                  { return nil }
