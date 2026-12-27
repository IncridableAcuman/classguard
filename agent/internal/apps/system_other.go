//go:build !windows && !linux

package apps

import "errors"

// other systems enforce no program rules.
type other struct{}

// Default is the system of this computer.
func Default() System { return other{} }

func (other) Processes() ([]Process, error) {
	return nil, errors.New("program rules are not supported here")
}
func (other) Stop(int) error        { return errors.New("program rules are not supported here") }
func (other) AllowOnly() bool       { return false }
func (other) Protected(string) bool { return true }
