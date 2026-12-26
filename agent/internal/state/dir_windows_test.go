//go:build windows

package state

import (
	"strings"
	"testing"

	"golang.org/x/sys/windows"
)

// The decision of checkDir on the access lists a folder can have; the folder itself needs a Windows computer.
func TestTrustedAcceptsOnlySystemAndAdministrators(t *testing.T) {
	cases := map[string]string{
		"O:SY" + closedDescriptor:               "",
		"O:BA" + openDescriptor:                 "",
		"O:BAD:PAI(A;OICI;FA;;;SY)(D;;FA;;;BU)": "",
		// A folder a student made in C:\ProgramData: the student owns it.
		"O:S-1-5-21-1-2-3-1001D:PAI(A;OICI;FA;;;SY)": "owner",
		"O:BAD:PAI(A;OICI;FA;;;SY)(A;OICI;FR;;;BU)":  "access for",
		"O:BAD:(A;OICIIO;FA;;;CO)":                   "access for",
		"O:BAD:NO_ACCESS_CONTROL":                    "no access list",
	}
	for sddl, want := range cases {
		sd, err := windows.SecurityDescriptorFromString(sddl)
		if err != nil {
			t.Fatalf("%s: %v", sddl, err)
		}
		err = trusted(sd)
		if want == "" && err != nil || want != "" && (err == nil || !strings.Contains(err.Error(), want)) {
			t.Errorf("%s: %v, want %q", sddl, err, want)
		}
	}
}
