//go:build windows

package state

import (
	"errors"
	"fmt"
	"unsafe"

	"golang.org/x/sys/windows"
)

// DefaultDir is the data directory of the Windows agent (D-171).
const DefaultDir = `C:\ProgramData\ClassGuard`

// The access lists of the data directory, protected from inherited entries; files inherit them.
//
// openDescriptor is used while an administrator enrolls or installs (enroll and install run as an administrator,
// who could not write into a directory of SYSTEM alone); closedDescriptor afterwards and whenever the service starts
// (D-171: readable by SYSTEM only; an administrator would first have to take ownership, SRS §10).
const (
	openDescriptor   = "D:PAI(A;OICI;FA;;;SY)(A;OICI;FA;;;BA)"
	closedDescriptor = "D:PAI(A;OICI;FA;;;SY)"
)

func makeDir(dir string) error {
	sd, err := windows.SecurityDescriptorFromString(openDescriptor)
	if err != nil {
		return err
	}
	attributes := windows.SecurityAttributes{
		Length:             uint32(unsafe.Sizeof(windows.SecurityAttributes{})),
		SecurityDescriptor: sd,
	}
	path, err := windows.UTF16PtrFromString(dir)
	if err != nil {
		return err
	}
	// Made in one step with its access list; if it exists already (perhaps made by someone else, C:\ProgramData lets
	// every user make folders), checkDir decides.
	if err := windows.CreateDirectory(path, &attributes); err != nil && !errors.Is(err, windows.ERROR_ALREADY_EXISTS) {
		return err
	}
	return nil
}

// checkDir refuses a link or junction (it could lead anywhere), something that is not a directory, and a directory
// whose owner or access list lets anyone other than SYSTEM or the administrators in.
func checkDir(dir string) error {
	path, err := windows.UTF16PtrFromString(dir)
	if err != nil {
		return err
	}
	attributes, err := windows.GetFileAttributes(path)
	if err != nil {
		return err
	}
	if attributes&windows.FILE_ATTRIBUTE_DIRECTORY == 0 || attributes&windows.FILE_ATTRIBUTE_REPARSE_POINT != 0 {
		return fmt.Errorf("%w: %s is not a plain directory", ErrUntrustedDir, dir)
	}
	sd, err := windows.GetNamedSecurityInfo(dir, windows.SE_FILE_OBJECT,
		windows.OWNER_SECURITY_INFORMATION|windows.DACL_SECURITY_INFORMATION)
	if err != nil {
		return err
	}
	if err := trusted(sd); err != nil {
		return fmt.Errorf("%w: %s: %v", ErrUntrustedDir, dir, err)
	}
	return nil
}

// trusted accepts a security descriptor whose owner is SYSTEM or Administrators and whose access list allows
// nobody else (deny entries are harmless); a missing access list allows everyone and is refused.
func trusted(sd *windows.SECURITY_DESCRIPTOR) error {
	owner, _, err := sd.Owner()
	if err != nil || owner == nil {
		return errors.New("no owner")
	}
	if !privileged(owner) {
		return fmt.Errorf("owner is %s", owner)
	}
	dacl, _, err := sd.DACL()
	if err != nil || dacl == nil {
		return errors.New("no access list (everyone may enter)")
	}
	for i := uint16(0); i < dacl.AceCount; i++ {
		var ace *windows.ACCESS_ALLOWED_ACE
		if err := windows.GetAce(dacl, uint32(i), &ace); err != nil {
			return err
		}
		switch ace.Header.AceType {
		case windows.ACCESS_DENIED_ACE_TYPE:
		case windows.ACCESS_ALLOWED_ACE_TYPE:
			if sid := (*windows.SID)(unsafe.Pointer(&ace.SidStart)); !privileged(sid) {
				return fmt.Errorf("access for %s", sid)
			}
		default:
			return fmt.Errorf("access entry of type %d", ace.Header.AceType)
		}
	}
	return nil
}

func privileged(sid *windows.SID) bool {
	for _, known := range []windows.WELL_KNOWN_SID_TYPE{windows.WinLocalSystemSid, windows.WinBuiltinAdministratorsSid} {
		if s, err := windows.CreateWellKnownSid(known); err == nil && sid.Equals(s) {
			return true
		}
	}
	return false
}

func openDir(dir string) error { return setAccess(dir, openDescriptor) }

func closeDir(dir string) error { return setAccess(dir, closedDescriptor) }

// setAccess replaces the directory's access list; Windows passes the inheritable entries on to the files in it.
func setAccess(dir, descriptor string) error {
	sd, err := windows.SecurityDescriptorFromString(descriptor)
	if err != nil {
		return err
	}
	dacl, _, err := sd.DACL()
	if err != nil {
		return err
	}
	if err := windows.SetNamedSecurityInfo(dir, windows.SE_FILE_OBJECT,
		windows.DACL_SECURITY_INFORMATION|windows.PROTECTED_DACL_SECURITY_INFORMATION, nil, nil, dacl, nil); err != nil {
		return fmt.Errorf("access list of %s: %w", dir, err)
	}
	return nil
}
