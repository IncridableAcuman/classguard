//go:build windows

package screen

import (
	"bufio"
	"encoding/binary"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"runtime"
	"sync"
	"sync/atomic"
	"time"
	"unsafe"

	"golang.org/x/sys/windows"
)

var (
	user32 = windows.NewLazySystemDLL("user32.dll")
	gdi32  = windows.NewLazySystemDLL("gdi32.dll")

	procMessageBoxTimeout   = user32.NewProc("MessageBoxTimeoutW")
	procSetProcessDPIAware  = user32.NewProc("SetProcessDPIAware")
	procRegisterClassEx     = user32.NewProc("RegisterClassExW")
	procCreateWindowEx      = user32.NewProc("CreateWindowExW")
	procDefWindowProc       = user32.NewProc("DefWindowProcW")
	procGetMessage          = user32.NewProc("GetMessageW")
	procTranslateMessage    = user32.NewProc("TranslateMessage")
	procDispatchMessage     = user32.NewProc("DispatchMessageW")
	procPostQuitMessage     = user32.NewProc("PostQuitMessage")
	procPostMessage         = user32.NewProc("PostMessageW")
	procDestroyWindow       = user32.NewProc("DestroyWindow")
	procGetSystemMetrics    = user32.NewProc("GetSystemMetrics")
	procSetWindowDisplayAff = user32.NewProc("SetWindowDisplayAffinity")
	procSendMessage         = user32.NewProc("SendMessageW")
	procGetDC               = user32.NewProc("GetDC")
	procReleaseDC           = user32.NewProc("ReleaseDC")
	procCreateCompatibleDC  = gdi32.NewProc("CreateCompatibleDC")
	procCreateCompatibleBmp = gdi32.NewProc("CreateCompatibleBitmap")
	procSelectObject        = gdi32.NewProc("SelectObject")
	procBitBlt              = gdi32.NewProc("BitBlt")
	procGetDIBits           = gdi32.NewProc("GetDIBits")
	procDeleteObject        = gdi32.NewProc("DeleteObject")
	procDeleteDC            = gdi32.NewProc("DeleteDC")
	procGetStockObject      = gdi32.NewProc("GetStockObject")
)

const (
	mbYesNo         = 0x4
	mbIconQuestion  = 0x20
	mbDefButton2    = 0x100
	mbSystemModal   = 0x1000
	mbSetForeground = 0x10000
	mbTopMost       = 0x40000
	idYes           = 6
	idTimeout       = 32000

	wmDestroy  = 0x0002
	wmClose    = 0x0010
	wmSetFont  = 0x0030
	wmCommand  = 0x0111
	stopButton = 1

	wsPopup    = 0x80000000
	wsChild    = 0x40000000
	wsVisible  = 0x10000000
	wsBorder   = 0x00800000
	exTopMost  = 0x8
	exToolWin  = 0x80
	exNoActive = 0x08000000

	smCXScreen        = 0
	smXVirtualScreen  = 76
	smYVirtualScreen  = 77
	smCXVirtualScreen = 78
	smCYVirtualScreen = 79

	srcCopy    = 0x00CC0020
	captureBlt = 0x40000000
	wdaExclude = 0x11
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

type bitmapInfoHeader struct {
	Size          uint32
	Width         int32
	Height        int32
	Planes        uint16
	BitCount      uint16
	Compression   uint32
	SizeImage     uint32
	XPelsPerMeter int32
	YPelsPerMeter int32
	ClrUsed       uint32
	ClrImportant  uint32
}

func text(s string) uintptr {
	p, _ := windows.UTF16PtrFromString(s)
	return uintptr(unsafe.Pointer(p))
}

// RunHelper is the screen-helper command: it runs in the session of the signed-in user (see Launch).
func RunHelper() error {
	_, _, _ = procSetProcessDPIAware.Call()
	in := bufio.NewReader(os.Stdin)
	line, err := in.ReadString('\n')
	if err != nil {
		return err
	}
	var first struct {
		Viewer  string `json:"viewer"`
		Control bool   `json:"control"`
	}
	if err := json.Unmarshal([]byte(line), &first); err != nil || first.Viewer == "" {
		return errors.New("screen helper: no viewer")
	}
	viewer, control := first.Viewer, first.Control
	var out sync.Mutex
	write := func(b []byte) error {
		out.Lock()
		defer out.Unlock()
		_, err := os.Stdout.Write(b)
		return err
	}
	switch ask(viewer, control) {
	case idYes:
		if err := write([]byte("accepted\n")); err != nil {
			return err
		}
	case idTimeout:
		return write([]byte("no_answer\n"))
	default:
		return write([]byte("refused\n"))
	}
	return show(viewer, control, in, write)
}

// ask shows the question with "No" as the default button; it closes by itself after 60 seconds.
func ask(viewer string, control bool) uintptr {
	if control {
		// D-272: the person sees that the viewer will also use the mouse and keyboard.
		question := fmt.Sprintf("%[1]s ekraningizni ko'rmoqchi va sichqoncha hamda klaviaturani boshqarmoqchi. "+
			"Ruxsat berasizmi?\n"+
			"Boshqarish davomida ekran yuqorisida yozuv turadi va uni istalgan vaqtda to'xtatishingiz mumkin. "+
			"Hech narsa yozib olinmaydi.\n\n"+
			"%[1]s хочет посмотреть ваш экран и управлять мышью и клавиатурой. Разрешить?\n"+
			"Пока идёт управление, вверху экрана видна надпись, и его можно остановить в любой момент. "+
			"Ничего не записывается.", viewer)
		r, _, _ := procMessageBoxTimeout.Call(0, text(question), text("ClassGuard"),
			mbYesNo|mbIconQuestion|mbDefButton2|mbSystemModal|mbSetForeground|mbTopMost, 0, 60000)
		return r
	}
	question := fmt.Sprintf("%[1]s ekraningizni ko'rmoqchi. Ruxsat berasizmi?\n"+
		"Ko'rish davomida ekran yuqorisida yozuv turadi va uni istalgan vaqtda to'xtatishingiz mumkin. "+
		"Hech narsa yozib olinmaydi.\n\n"+
		"%[1]s хочет посмотреть ваш экран. Разрешить?\n"+
		"Пока идёт просмотр, вверху экрана видна надпись, и его можно остановить в любой момент. "+
		"Ничего не записывается.", viewer)
	r, _, _ := procMessageBoxTimeout.Call(0, text(question), text("ClassGuard"),
		mbYesNo|mbIconQuestion|mbDefButton2|mbSystemModal|mbSetForeground|mbTopMost, 0, 60000)
	return r
}

// show keeps the banner on screen and sends a picture every second until the person presses stop or the agent
// closes the input.
func show(viewer string, control bool, in *bufio.Reader, write func([]byte) error) error {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	var byUser atomic.Bool
	hwnd, err := banner(viewer, control, &byUser)
	if err != nil {
		return err
	}
	done := make(chan struct{})
	go func() {
		// Each further line is one input of the viewer (D-272); played only in a session accepted with control.
		for {
			line, err := in.ReadString('\n')
			if err != nil {
				break
			}
			var e Event
			if control && json.Unmarshal([]byte(line), &e) == nil {
				select {
				case <-done:
				default:
					play(e)
				}
			}
		}
		_, _, _ = procPostMessage.Call(hwnd, wmClose, 0, 0)
	}()
	go func() {
		tick := time.NewTicker(time.Second)
		defer tick.Stop()
		for {
			select {
			case <-done:
				return
			case <-tick.C:
			}
			picture, err := capture()
			if err != nil {
				continue // for example while the secure desktop of a permission question is shown
			}
			var size [4]byte
			binary.BigEndian.PutUint32(size[:], uint32(len(picture)))
			if write(append(size[:], picture...)) != nil {
				_, _, _ = procPostMessage.Call(hwnd, wmClose, 0, 0)
				return
			}
		}
	}()
	var m msg
	for {
		r, _, _ := procGetMessage.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			break
		}
		_, _, _ = procTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
		_, _, _ = procDispatchMessage.Call(uintptr(unsafe.Pointer(&m)))
	}
	close(done)
	if byUser.Load() {
		return write([]byte{0, 0, 0, 0})
	}
	return nil
}

// banner is a small window at the top of the screen, always on top, with the viewer's name and a stop button. It is
// left out of the pictures where Windows allows it.
func banner(viewer string, control bool, byUser *atomic.Bool) (uintptr, error) {
	instance, _, _ := windows.NewLazySystemDLL("kernel32.dll").NewProc("GetModuleHandleW").Call(0)
	proc := windows.NewCallback(func(hwnd, message, wparam, lparam uintptr) uintptr {
		switch message {
		case wmCommand:
			if wparam&0xffff == stopButton {
				byUser.Store(true)
				_, _, _ = procDestroyWindow.Call(hwnd)
				return 0
			}
		case wmClose:
			_, _, _ = procDestroyWindow.Call(hwnd)
			return 0
		case wmDestroy:
			_, _, _ = procPostQuitMessage.Call(0)
			return 0
		}
		r, _, _ := procDefWindowProc.Call(hwnd, message, wparam, lparam)
		return r
	})
	class, _ := windows.UTF16PtrFromString("ClassGuardScreenBanner")
	wc := wndClassEx{WndProc: proc, Instance: windows.Handle(instance), Background: windows.Handle(24 + 1),
		ClassName: class}
	wc.Size = uint32(unsafe.Sizeof(wc))
	if r, _, err := procRegisterClassEx.Call(uintptr(unsafe.Pointer(&wc))); r == 0 {
		return 0, fmt.Errorf("banner class: %w", err)
	}
	const width, height = 760, 40
	screen, _, _ := procGetSystemMetrics.Call(smCXScreen)
	x := (int32(screen) - width) / 2
	hwnd, _, err := procCreateWindowEx.Call(exTopMost|exToolWin|exNoActive, uintptr(unsafe.Pointer(class)),
		text("ClassGuard"), wsPopup|wsVisible|wsBorder, uintptr(x), 0, width, height, 0, 0, instance, 0)
	if hwnd == 0 {
		return 0, fmt.Errorf("banner: %w", err)
	}
	font, _, _ := procGetStockObject.Call(17) // DEFAULT_GUI_FONT
	caption := fmt.Sprintf("Ekraningizni %[1]s ko'rmoqda · Ваш экран просматривает %[1]s", viewer)
	if control {
		caption = fmt.Sprintf("Kompyuterni %[1]s boshqarmoqda · Компьютером управляет %[1]s", viewer)
	}
	label, _, _ := procCreateWindowEx.Call(0, text("STATIC"), text(caption),
		wsChild|wsVisible, 10, 11, 590, 20, hwnd, 0, instance, 0)
	button, _, _ := procCreateWindowEx.Call(0, text("BUTTON"), text("To'xtatish / Стоп"),
		wsChild|wsVisible, 610, 6, 140, 28, hwnd, stopButton, instance, 0)
	for _, w := range []uintptr{label, button} {
		_, _, _ = procSendMessage.Call(w, wmSetFont, font, 1)
	}
	_, _, _ = procSetWindowDisplayAff.Call(hwnd, wdaExclude)
	return hwnd, nil
}

// capture takes the whole desktop (all monitors), scales it to at most MaxWidth and encodes it as JPEG.
func capture() ([]byte, error) {
	x, _, _ := procGetSystemMetrics.Call(smXVirtualScreen)
	y, _, _ := procGetSystemMetrics.Call(smYVirtualScreen)
	w, _, _ := procGetSystemMetrics.Call(smCXVirtualScreen)
	h, _, _ := procGetSystemMetrics.Call(smCYVirtualScreen)
	width, height := int(int32(w)), int(int32(h))
	if width <= 0 || height <= 0 {
		return nil, errors.New("no screen")
	}
	screen, _, _ := procGetDC.Call(0)
	if screen == 0 {
		return nil, errors.New("no screen")
	}
	defer procReleaseDC.Call(0, screen)
	memory, _, _ := procCreateCompatibleDC.Call(screen)
	if memory == 0 {
		return nil, errors.New("no memory picture")
	}
	defer procDeleteDC.Call(memory)
	bitmap, _, _ := procCreateCompatibleBmp.Call(screen, w, h)
	if bitmap == 0 {
		return nil, errors.New("no memory picture")
	}
	defer procDeleteObject.Call(bitmap)
	old, _, _ := procSelectObject.Call(memory, bitmap)
	defer procSelectObject.Call(memory, old)
	if r, _, _ := procBitBlt.Call(memory, 0, 0, w, h, screen, x, y, srcCopy|captureBlt); r == 0 {
		return nil, errors.New("screen not copied")
	}
	header := bitmapInfoHeader{Width: int32(width), Height: -int32(height), Planes: 1, BitCount: 32}
	header.Size = uint32(unsafe.Sizeof(header))
	pixels := make([]byte, width*height*4)
	if r, _, _ := procGetDIBits.Call(memory, bitmap, 0, uintptr(height), uintptr(unsafe.Pointer(&pixels[0])),
		uintptr(unsafe.Pointer(&header)), 0); r == 0 {
		return nil, errors.New("screen not read")
	}
	return encode(pixels, width, height)
}
