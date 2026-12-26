//go:build windows

package devicekey

import (
	"unsafe"

	"golang.org/x/sys/windows"
)

// Default is DPAPI with the machine's key (D-171): only this computer can open the file, and the file itself is
// readable only by SYSTEM (package state).
func Default() Protector { return dpapi{} }

type dpapi struct{}

func (dpapi) Kind() string { return "file" }

var entropy = []byte("ClassGuard device key v1")

func (dpapi) Seal(plain []byte) ([]byte, error) {
	return crypt(plain, true)
}

func (dpapi) Open(sealed []byte) ([]byte, error) {
	return crypt(sealed, false)
}

func crypt(data []byte, seal bool) ([]byte, error) {
	if len(data) == 0 {
		return nil, windows.ERROR_INVALID_PARAMETER
	}
	in := windows.DataBlob{Size: uint32(len(data)), Data: &data[0]}
	ent := windows.DataBlob{Size: uint32(len(entropy)), Data: &entropy[0]}
	var out windows.DataBlob
	flags := uint32(windows.CRYPTPROTECT_UI_FORBIDDEN | windows.CRYPTPROTECT_LOCAL_MACHINE)
	var err error
	if seal {
		err = windows.CryptProtectData(&in, nil, &ent, 0, nil, flags, &out)
	} else {
		err = windows.CryptUnprotectData(&in, nil, &ent, 0, nil, windows.CRYPTPROTECT_UI_FORBIDDEN, &out)
	}
	if err != nil {
		return nil, err
	}
	defer windows.LocalFree(windows.Handle(unsafe.Pointer(out.Data)))
	result := make([]byte, out.Size)
	copy(result, unsafe.Slice(out.Data, out.Size))
	return result, nil
}
