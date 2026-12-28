//go:build windows

package connect

import (
	"bufio"
	"fmt"
	"os"
	"runtime"
	"strings"
	"sync"
	"unsafe"

	"golang.org/x/sys/windows"
)

var (
	user32   = windows.NewLazySystemDLL("user32.dll")
	gdi32    = windows.NewLazySystemDLL("gdi32.dll")
	kernel32 = windows.NewLazySystemDLL("kernel32.dll")

	procSetProcessDPIAware  = user32.NewProc("SetProcessDPIAware")
	procRegisterClassEx     = user32.NewProc("RegisterClassExW")
	procCreateWindowEx      = user32.NewProc("CreateWindowExW")
	procDefWindowProc       = user32.NewProc("DefWindowProcW")
	procGetMessage          = user32.NewProc("GetMessageW")
	procIsDialogMessage     = user32.NewProc("IsDialogMessageW")
	procTranslateMessage    = user32.NewProc("TranslateMessage")
	procDispatchMessage     = user32.NewProc("DispatchMessageW")
	procPostQuitMessage     = user32.NewProc("PostQuitMessage")
	procPostMessage         = user32.NewProc("PostMessageW")
	procDestroyWindow       = user32.NewProc("DestroyWindow")
	procGetSystemMetrics    = user32.NewProc("GetSystemMetrics")
	procSendMessage         = user32.NewProc("SendMessageW")
	procSetWindowText       = user32.NewProc("SetWindowTextW")
	procGetWindowText       = user32.NewProc("GetWindowTextW")
	procGetWindowTextLength = user32.NewProc("GetWindowTextLengthW")
	procEnableWindow        = user32.NewProc("EnableWindow")
	procSetFocus            = user32.NewProc("SetFocus")
	procSetForegroundWindow = user32.NewProc("SetForegroundWindow")
	procMessageBox          = user32.NewProc("MessageBoxW")
	procGetStockObject      = gdi32.NewProc("GetStockObject")
	procGetModuleHandle     = kernel32.NewProc("GetModuleHandleW")
	procLoadCursor          = user32.NewProc("LoadCursorW")
	procLoadIcon            = user32.NewProc("LoadIconW")
)

const (
	wmDestroy  = 0x0002
	wmClose    = 0x0010
	wmSetFont  = 0x0030
	wmCommand  = 0x0111
	wmApp      = 0x8000
	emLimit    = 0x00C5
	emSetSel   = 0x00B1
	idConnect  = 1 // IDOK: Enter in the field presses it (IsDialogMessage)
	idLater    = 2 // IDCANCEL: Escape presses it
	wsOverlap  = 0x00C80000
	wsChild    = 0x40000000
	wsVisible  = 0x10000000
	wsTabStop  = 0x00010000
	wsBorder   = 0x00800000
	esUpper    = 0x0008
	esAutoH    = 0x0080
	bsDefault  = 0x0001
	exTopMost  = 0x8
	exEdge     = 0x200
	smCXScreen = 0
	smCYScreen = 1
	mbIconInfo = 0x40
	mbTopMost  = 0x40000
	colorFace  = 15
	idcArrow   = 32512
	idiApp     = 32512
)

type wndClassEx struct {
	Size       uint32
	Style      uint32
	WndProc    uintptr
	ClsExtra   int32
	WndExtra   int32
	Instance   windows.Handle
	Icon       windows.Handle
	Cursor     windows.Handle
	Background windows.Handle
	MenuName   *uint16
	ClassName  *uint16
	IconSm     windows.Handle
}

type msg struct {
	Hwnd    uintptr
	Message uint32
	WParam  uintptr
	LParam  uintptr
	Time    uint32
	X, Y    int32
	Private uint32
}

func text(s string) uintptr {
	p, _ := windows.UTF16PtrFromString(s)
	return uintptr(unsafe.Pointer(p))
}

// RunWindow is the code-helper command: the window in the session of the signed-in user that asks for the room
// code and sends it to the service on standard output (see the package comment).
func RunWindow() error {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	_, _, _ = procSetProcessDPIAware.Call()
	answers := bufio.NewReader(os.Stdin)
	var mu sync.Mutex // one code at a time
	var reply string  // the answer of the service to the last code, read by the wmApp handler
	var edit, button, status, hwnd uintptr
	finished := false

	send := func(line string) bool {
		_, err := os.Stdout.WriteString(line + "\n")
		return err == nil
	}
	submit := func() {
		n, _, _ := procGetWindowTextLength.Call(edit)
		buf := make([]uint16, n+1)
		_, _, _ = procGetWindowText.Call(edit, uintptr(unsafe.Pointer(&buf[0])), n+1)
		code := strings.TrimSpace(windows.UTF16ToString(buf))
		if code == "" {
			_, _, _ = procSetWindowText.Call(status, text("Kodni kiriting. · Введите код."))
			return
		}
		if !mu.TryLock() {
			return
		}
		_, _, _ = procEnableWindow.Call(button, 0)
		_, _, _ = procSetWindowText.Call(status, text("Ulanmoqda… · Подключение…"))
		go func() {
			defer mu.Unlock()
			line := "error Xizmat javob bermadi. · Служба не отвечает."
			if send("code " + code) {
				if l, err := answers.ReadString('\n'); err == nil {
					line = strings.TrimSpace(l)
				} else {
					line = "gone"
				}
			}
			reply = line
			_, _, _ = procPostMessage.Call(hwnd, wmApp, 0, 0)
		}()
	}

	instance, _, _ := procGetModuleHandle.Call(0)
	proc := windows.NewCallback(func(w, message, wparam, lparam uintptr) uintptr {
		switch message {
		case wmCommand:
			switch wparam & 0xffff {
			case idConnect:
				submit()
				return 0
			case idLater:
				_, _, _ = procDestroyWindow.Call(w)
				return 0
			}
		case wmApp:
			switch {
			case reply == "ok":
				finished = true
				_, _, _ = procMessageBox.Call(w,
					text("Kompyuter ClassGuard'ga ulandi.\nКомпьютер подключён к ClassGuard."),
					text("ClassGuard"), mbIconInfo|mbTopMost)
				_, _, _ = procDestroyWindow.Call(w)
			case reply == "gone":
				finished = true
				_, _, _ = procDestroyWindow.Call(w)
			default:
				_, _, _ = procSetWindowText.Call(status, text(strings.TrimPrefix(reply, "error ")))
				_, _, _ = procEnableWindow.Call(button, 1)
				_, _, _ = procSetFocus.Call(edit)
				_, _, _ = procSendMessage.Call(edit, emSetSel, 0, ^uintptr(0))
			}
			return 0
		case wmClose:
			_, _, _ = procDestroyWindow.Call(w)
			return 0
		case wmDestroy:
			_, _, _ = procPostQuitMessage.Call(0)
			return 0
		}
		r, _, _ := procDefWindowProc.Call(w, message, wparam, lparam)
		return r
	})
	class, _ := windows.UTF16PtrFromString("ClassGuardConnect")
	cursor, _, _ := procLoadCursor.Call(0, idcArrow)
	icon, _, _ := procLoadIcon.Call(0, idiApp)
	wc := wndClassEx{WndProc: proc, Instance: windows.Handle(instance), Background: windows.Handle(colorFace + 1),
		ClassName: class, Cursor: windows.Handle(cursor), Icon: windows.Handle(icon)}
	wc.Size = uint32(unsafe.Sizeof(wc))
	if r, _, err := procRegisterClassEx.Call(uintptr(unsafe.Pointer(&wc))); r == 0 {
		return fmt.Errorf("window class: %w", err)
	}
	const width, height = 520, 250
	sw, _, _ := procGetSystemMetrics.Call(smCXScreen)
	sh, _, _ := procGetSystemMetrics.Call(smCYScreen)
	x, y := (int32(sw)-width)/2, (int32(sh)-height)/2
	var err error
	hwnd, _, err = procCreateWindowEx.Call(exTopMost, uintptr(unsafe.Pointer(class)),
		text("ClassGuard — ulash kodi · код подключения"), wsOverlap|wsVisible,
		uintptr(x), uintptr(y), width, height, 0, 0, instance, 0)
	if hwnd == 0 {
		return fmt.Errorf("window: %w", err)
	}
	font, _, _ := procGetStockObject.Call(17) // DEFAULT_GUI_FONT
	label, _, _ := procCreateWindowEx.Call(0, text("STATIC"),
		text("Bu kompyuterni ClassGuard'ga ulash uchun administrator bergan xona kodini kiriting.\n"+
			"Введите код комнаты, который дал администратор, чтобы подключить компьютер к ClassGuard."),
		wsChild|wsVisible, 16, 14, width-48, 48, hwnd, 0, instance, 0)
	edit, _, _ = procCreateWindowEx.Call(exEdge, text("EDIT"), 0, wsChild|wsVisible|wsTabStop|esUpper|esAutoH,
		16, 70, width-48, 26, hwnd, 0, instance, 0)
	status, _, _ = procCreateWindowEx.Call(0, text("STATIC"), text("XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX"),
		wsChild|wsVisible, 16, 104, width-48, 44, hwnd, 0, instance, 0)
	button, _, _ = procCreateWindowEx.Call(0, text("BUTTON"), text("Ulash · Подключить"),
		wsChild|wsVisible|wsTabStop|bsDefault, width-332, 158, 150, 30, hwnd, idConnect, instance, 0)
	later, _, _ := procCreateWindowEx.Call(0, text("BUTTON"), text("Keyinroq · Позже"),
		wsChild|wsVisible|wsTabStop, width-174, 158, 142, 30, hwnd, idLater, instance, 0)
	for _, c := range []uintptr{label, edit, status, button, later} {
		_, _, _ = procSendMessage.Call(c, wmSetFont, font, 1)
	}
	_, _, _ = procSendMessage.Call(edit, emLimit, 80, 0)
	_, _, _ = procSetForegroundWindow.Call(hwnd)
	_, _, _ = procSetFocus.Call(edit)

	var m msg
	for {
		r, _, _ := procGetMessage.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			break
		}
		if d, _, _ := procIsDialogMessage.Call(hwnd, uintptr(unsafe.Pointer(&m))); d != 0 {
			continue
		}
		_, _, _ = procTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
		_, _, _ = procDispatchMessage.Call(uintptr(unsafe.Pointer(&m)))
	}
	if !finished {
		// Closed or "Later": the service asks again after a while.
		mu.Lock()
		send("cancel")
		mu.Unlock()
	}
	return nil
}
