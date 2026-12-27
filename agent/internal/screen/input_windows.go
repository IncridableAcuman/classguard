//go:build windows

package screen

import (
	"strings"
	"unicode/utf16"
	"unsafe"
)

// Inputs of the viewer, played with SendInput (D-272). The helper runs with the rights of the signed-in user, so
// Windows itself keeps the inputs away from elevated windows and from the secure desktop (UAC, Ctrl+Alt+Del).

var procSendInput = user32.NewProc("SendInput")

const (
	inputMouse    = 0
	inputKeyboard = 1

	mouseMove       = 0x0001
	mouseLeftDown   = 0x0002
	mouseLeftUp     = 0x0004
	mouseRightDown  = 0x0008
	mouseRightUp    = 0x0010
	mouseWheel      = 0x0800
	mouseVirtualDsk = 0x4000
	mouseAbsolute   = 0x8000
	wheelDelta      = 120

	keyExtended = 0x0001
	keyUp       = 0x0002
	keyUnicode  = 0x0004
)

type mouseInput struct {
	Dx, Dy    int32
	MouseData uint32
	Flags     uint32
	Time      uint32
	ExtraInfo uintptr
}

type keyInput struct {
	Vk, Scan  uint16
	Flags     uint32
	Time      uint32
	ExtraInfo uintptr
	_         [8]byte // the union is as large as the mouse part
}

type mouseRecord struct {
	Type uint32
	M    mouseInput
}

type keyRecord struct {
	Type uint32
	K    keyInput
}

func sendMouse(m ...mouseInput) {
	records := make([]mouseRecord, len(m))
	for i := range m {
		records[i] = mouseRecord{Type: inputMouse, M: m[i]}
	}
	_, _, _ = procSendInput.Call(uintptr(len(records)), uintptr(unsafe.Pointer(&records[0])),
		unsafe.Sizeof(records[0]))
}

func sendKeys(k ...keyInput) {
	records := make([]keyRecord, len(k))
	for i := range k {
		records[i] = keyRecord{Type: inputKeyboard, K: k[i]}
	}
	_, _, _ = procSendInput.Call(uintptr(len(records)), uintptr(unsafe.Pointer(&records[0])),
		unsafe.Sizeof(records[0]))
}

// virtualKeys are the keys of the allowed list; the bool marks extended keys.
var virtualKeys = map[string]struct {
	vk       uint16
	extended bool
}{
	"enter": {0x0D, false}, "tab": {0x09, false}, "backspace": {0x08, false}, "escape": {0x1B, false},
	"delete": {0x2E, true}, "space": {0x20, false}, "left": {0x25, true}, "up": {0x26, true}, "right": {0x27, true},
	"down": {0x28, true}, "home": {0x24, true}, "end": {0x23, true}, "pageup": {0x21, true}, "pagedown": {0x22, true},
	"f5": {0x74, false}, "ctrl": {0x11, false}, "alt": {0x12, false}, "shift": {0x10, false},
	"a": {'A', false}, "c": {'C', false}, "v": {'V', false}, "x": {'X', false}, "z": {'Z', false}, "y": {'Y', false},
	"s": {'S', false}, "f": {'F', false}, "f4": {0x73, false},
}

// play plays one checked input; anything else is ignored.
func play(e Event) {
	if Check(e) != nil {
		return
	}
	switch e.Type {
	case "click":
		at := absolute(e.X, e.Y)
		down, up := uint32(mouseLeftDown), uint32(mouseLeftUp)
		if e.Button == "right" {
			down, up = mouseRightDown, mouseRightUp
		}
		m := []mouseInput{at}
		for i := 0; i < e.Count; i++ {
			m = append(m, mouseInput{Flags: down}, mouseInput{Flags: up})
		}
		sendMouse(m...)
	case "scroll":
		at := absolute(e.X, e.Y)
		// A positive dy scrolls down, as in the browser; Windows counts away from the user as positive.
		sendMouse(at, mouseInput{Flags: mouseWheel, MouseData: uint32(int32(-e.Dy * wheelDelta))})
	case "text":
		var k []keyInput
		for _, unit := range utf16.Encode([]rune(e.Text)) {
			k = append(k, keyInput{Scan: unit, Flags: keyUnicode}, keyInput{Scan: unit, Flags: keyUnicode | keyUp})
		}
		sendKeys(k...)
	case "key":
		parts := strings.Split(e.Key, "+")
		var down, up []keyInput
		for _, p := range parts {
			v, ok := virtualKeys[p]
			if !ok {
				return
			}
			flags := uint32(0)
			if v.extended {
				flags = keyExtended
			}
			down = append(down, keyInput{Vk: v.vk, Flags: flags})
			up = append([]keyInput{{Vk: v.vk, Flags: flags | keyUp}}, up...)
		}
		sendKeys(append(down, up...)...)
	}
}

// absolute moves the pointer to a share of the whole desktop (all monitors).
func absolute(x, y float64) mouseInput {
	return mouseInput{Dx: int32(x * 65535), Dy: int32(y * 65535), Flags: mouseMove | mouseAbsolute | mouseVirtualDsk}
}

// SendInput takes one record size for all records: the two kinds must be equally large (40 bytes on 64-bit Windows,
// 28 on 32-bit). The build fails when they are not.
var (
	_ [unsafe.Sizeof(mouseRecord{}) - unsafe.Sizeof(keyRecord{})]byte
	_ [unsafe.Sizeof(keyRecord{}) - unsafe.Sizeof(mouseRecord{})]byte
	_ [unsafe.Sizeof(mouseRecord{}) - (28 + 12*(unsafe.Sizeof(uintptr(0))/8))]byte
	_ [(28 + 12*(unsafe.Sizeof(uintptr(0))/8)) - unsafe.Sizeof(mouseRecord{})]byte
)
