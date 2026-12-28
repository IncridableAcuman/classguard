//go:build !windows

package connect

import "errors"

// RunWindow is the code-helper command, which exists only on Windows; on Linux the code is given with
// classguard-enroll.
func RunWindow() error {
	return errors.New("the code window exists only on Windows; run classguard-enroll <code>")
}
