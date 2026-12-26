//go:build windows

package state

import (
	"errors"
	"os"

	"golang.org/x/sys/windows"
)

// DefaultDir is the data directory of the Windows agent (D-171).
const DefaultDir = `C:\ProgramData\ClassGuard`

// privateDescriptor gives full control to SYSTEM only, protected from inherited entries (D-171: students and other
// users cannot read the key; an administrator would first have to take ownership, SRS §10).
const privateDescriptor = "D:PAI(A;OICI;FA;;;SY)"

func makePrivateDir(dir string) error {
	if _, err := os.Stat(dir); err == nil {
		return nil
	} else if !errors.Is(err, os.ErrNotExist) {
		return err
	}
	sd, err := windows.SecurityDescriptorFromString(privateDescriptor)
	if err != nil {
		return err
	}
	attributes := windows.SecurityAttributes{
		Length:             uint32(unsafeSizeofSecurityAttributes),
		SecurityDescriptor: sd,
	}
	path, err := windows.UTF16PtrFromString(dir)
	if err != nil {
		return err
	}
	return windows.CreateDirectory(path, &attributes)
}
