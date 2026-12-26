//go:build windows

package state

import (
	"unsafe"

	"golang.org/x/sys/windows"
)

const unsafeSizeofSecurityAttributes = unsafe.Sizeof(windows.SecurityAttributes{})
