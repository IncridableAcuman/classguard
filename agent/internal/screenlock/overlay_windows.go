//go:build windows

package screenlock

import (
	"bufio"
	"context"
	"encoding/json"
	"errors"
	"io"
	"os"
	"runtime"
	"sync"
	"sync/atomic"
	"time"
	"unsafe"

	"golang.org/x/sys/windows"

	"uz.classguard/agent/internal/screen"
)

// Show starts the lock-helper command in the session of the user at the console (screen.LaunchCommand) and gives it
// the lock; the helper ends by itself when the time is over or its input closes.
func Show(ctx context.Context, s State) (Overlay, error) {
	h, err := screen.LaunchCommand(ctx, "lock-helper")
	if err != nil {
		return nil, err
	}
	line, _ := json.Marshal(s)
	if _, err := h.In.Write(append(line, '\n')); err != nil {
		h.Close()
		return nil, err
	}
	o := &helperOverlay{h: h, done: make(chan struct{})}
	go func() {
		_, _ = io.Copy(io.Discard, h.Out)
		close(o.done)
	}()
	return o, nil
}

type helperOverlay struct {
	h    *screen.Helper
	done chan struct{}
	once sync.Once
}

func (o *helperOverlay) Done() <-chan struct{} { return o.done }
func (o *helperOverlay) Close()                { o.once.Do(o.h.Close) }

var (
	user32   = windows.NewLazySystemDLL("user32.dll")
	gdi32    = windows.NewLazySystemDLL("gdi32.dll")
	kernel32 = windows.NewLazySystemDLL("kernel32.dll")

	procSetProcessDPIAware  = user32.NewProc("SetProcessDPIAware")
	procRegisterClassEx     = user32.NewProc("RegisterClassExW")
	procCreateWindowEx      = user32.NewProc("CreateWindowExW")
	procDefWindowProc       = user32.NewProc("DefWindowProcW")
	procGetMessage          = user32.NewProc("GetMessageW")
	procTranslateMessage    = user32.NewProc("TranslateMessage")
	procDispatchMessage     = user32.NewProc("DispatchMessageW")
	procPostQuitMessage     = user32.NewProc("PostQuitMessage")
	procDestroyWindow       = user32.NewProc("DestroyWindow")
	procGetSystemMetrics    = user32.NewProc("GetSystemMetrics")
	procSetWindowPos        = user32.NewProc("SetWindowPos")
	procSetForegroundWindow = user32.NewProc("SetForegroundWindow")
	procBeginPaint          = user32.NewProc("BeginPaint")
	procEndPaint            = user32.NewProc("EndPaint")
	procDrawText            = user32.NewProc("DrawTextW")
	procSetTimer            = user32.NewProc("SetTimer")
	procSetWindowsHookEx    = user32.NewProc("SetWindowsHookExW")
	procUnhookWindowsHookEx = user32.NewProc("UnhookWindowsHookEx")
	procCallNextHookEx      = user32.NewProc("CallNextHookEx")
	procLoadCursor          = user32.NewProc("LoadCursorW")
	procCreateSolidBrush    = gdi32.NewProc("CreateSolidBrush")
	procCreateFont          = gdi32.NewProc("CreateFontW")
	procSelectObject        = gdi32.NewProc("SelectObject")
	procSetTextColor        = gdi32.NewProc("SetTextColor")
	procSetBkMode           = gdi32.NewProc("SetBkMode")
	procGetModuleHandle     = kernel32.NewProc("GetModuleHandleW")
)

const (
	wmDestroy    = 0x0002
	wmPaint      = 0x000F
	wmClose      = 0x0010
	wmSysCommand = 0x0112
	wmTimer      = 0x0113

	wsPopup     = 0x80000000
	wsVisible   = 0x10000000
	exTopMost   = 0x00000008
	exToolWin   = 0x00000080
	swpShow     = 0x0040
	whKeyLL     = 13
	transparent = 1
	dtCenter    = 0x0001
	dtWordBreak = 0x0010
	fwBold      = 700
	idcArrow    = 32512

	smCXScreen        = 0
	smCYScreen        = 1
	smXVirtualScreen  = 76
	smYVirtualScreen  = 77
	smCXVirtualScreen = 78
	smCYVirtualScreen = 79
)

type wndClassEx struct {
	size       uint32
	style      uint32
	wndProc    uintptr
	clsExtra   int32
	wndExtra   int32
	instance   uintptr
	icon       uintptr
	cursor     uintptr
	background uintptr
	menuName   *uint16
	className  *uint16
	iconSm     uintptr
}

type rect struct{ left, top, right, bottom int32 }

type msg struct {
	hwnd    uintptr
	message uint32
	wParam  uintptr
	lParam  uintptr
	time    uint32
	x, y    int32
	private uint32
}

type paintStruct struct {
	hdc      uintptr
	erase    int32
	paint    rect
	restore  int32
	incUpd   int32
	reserved [32]byte
}

// standard is the notice when the console gave none, in Uzbek and Russian.
const standard = "Kompyuter o'qituvchi tomonidan qulflandi.\nIltimos, o'qituvchiga qarang.\n\n" +
	"Компьютер заблокирован преподавателем.\nПожалуйста, посмотрите на преподавателя."

func metric(i int) int32 {
	r, _, _ := procGetSystemMetrics.Call(uintptr(i))
	return int32(r)
}

// RunHelper is the lock-helper command: it runs in the session of the signed-in user, reads the lock as one JSON
// line and covers every screen until the lock's time is over or its input closes (the agent unlocked or stopped).
// The keyboard is taken by a low-level hook; Ctrl+Alt+Del stays with Windows.
func RunHelper() error {
	runtime.LockOSThread()
	in := bufio.NewReader(os.Stdin)
	line, err := in.ReadBytes('\n')
	if err != nil {
		return err
	}
	var s State
	if err := json.Unmarshal(line, &s); err != nil || s.Until.IsZero() {
		return errors.New("lock-helper: no lock given")
	}
	if !time.Now().Before(s.Until) {
		return nil
	}
	text := s.Message
	if text == "" {
		text = standard
	}
	var ended atomic.Bool
	go func() {
		_, _ = io.Copy(io.Discard, in)
		ended.Store(true)
	}()
	_, _, _ = procSetProcessDPIAware.Call()
	instance, _, _ := procGetModuleHandle.Call(0)
	x, y := metric(smXVirtualScreen), metric(smYVirtualScreen)
	w, h := metric(smCXVirtualScreen), metric(smCYVirtualScreen)
	// The text is centred on the main screen, which starts at (0,0) of the virtual screen.
	primary := rect{left: -x, top: -y, right: -x + metric(smCXScreen), bottom: -y + metric(smCYScreen)}
	textW, _ := windows.UTF16FromString(text)
	face, _ := windows.UTF16PtrFromString("Segoe UI")
	font, _, _ := procCreateFont.Call(uintptr(^uint32(47)), 0, 0, 0, fwBold, 0, 0, 0, 1, 0, 0, 5, 0,
		uintptr(unsafe.Pointer(face)))
	var leaving atomic.Bool
	proc := windows.NewCallback(func(hwnd, message, wParam, lParam uintptr) uintptr {
		switch message {
		case wmPaint:
			var ps paintStruct
			dc, _, _ := procBeginPaint.Call(hwnd, uintptr(unsafe.Pointer(&ps)))
			_, _, _ = procSelectObject.Call(dc, font)
			_, _, _ = procSetTextColor.Call(dc, 0x00FFFFFF)
			_, _, _ = procSetBkMode.Call(dc, transparent)
			r := primary
			r.top += (r.bottom - r.top) / 3
			r.left += 40
			r.right -= 40
			_, _, _ = procDrawText.Call(dc, uintptr(unsafe.Pointer(&textW[0])), uintptr(len(textW)-1),
				uintptr(unsafe.Pointer(&r)), dtCenter|dtWordBreak)
			_, _, _ = procEndPaint.Call(hwnd, uintptr(unsafe.Pointer(&ps)))
			return 0
		case wmClose:
			if !leaving.Load() {
				return 0
			}
		case wmSysCommand:
			return 0
		case wmTimer:
			if ended.Load() || !time.Now().Before(s.Until) {
				leaving.Store(true)
				_, _, _ = procDestroyWindow.Call(hwnd)
				return 0
			}
			_, _, _ = procSetWindowPos.Call(hwnd, ^uintptr(0), uintptr(x), uintptr(y), uintptr(w), uintptr(h), swpShow)
			_, _, _ = procSetForegroundWindow.Call(hwnd)
			return 0
		case wmDestroy:
			_, _, _ = procPostQuitMessage.Call(0)
			return 0
		}
		r, _, _ := procDefWindowProc.Call(hwnd, message, wParam, lParam)
		return r
	})
	className, _ := windows.UTF16PtrFromString("ClassGuardScreenLock")
	brush, _, _ := procCreateSolidBrush.Call(0x00402010)
	cursor, _, _ := procLoadCursor.Call(0, idcArrow)
	wc := wndClassEx{wndProc: proc, instance: instance, cursor: cursor, background: brush, className: className}
	wc.size = uint32(unsafe.Sizeof(wc))
	if r, _, err := procRegisterClassEx.Call(uintptr(unsafe.Pointer(&wc))); r == 0 {
		return err
	}
	title, _ := windows.UTF16PtrFromString("ClassGuard")
	hwnd, _, err := procCreateWindowEx.Call(exTopMost|exToolWin, uintptr(unsafe.Pointer(className)),
		uintptr(unsafe.Pointer(title)), wsPopup|wsVisible, uintptr(x), uintptr(y), uintptr(w), uintptr(h), 0, 0,
		instance, 0)
	if hwnd == 0 {
		return err
	}
	hook := windows.NewCallback(func(code, wParam, lParam uintptr) uintptr {
		if int32(code) >= 0 {
			return 1
		}
		r, _, _ := procCallNextHookEx.Call(0, code, wParam, lParam)
		return r
	})
	hh, _, _ := procSetWindowsHookEx.Call(whKeyLL, hook, instance, 0)
	if hh != 0 {
		defer procUnhookWindowsHookEx.Call(hh)
	}
	_, _, _ = procSetTimer.Call(hwnd, 1, 500, 0)
	_, _, _ = procSetForegroundWindow.Call(hwnd)
	var m msg
	for {
		r, _, _ := procGetMessage.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			return nil
		}
		_, _, _ = procTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
		_, _, _ = procDispatchMessage.Call(uintptr(unsafe.Pointer(&m)))
	}
}
