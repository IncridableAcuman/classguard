//go:build windows

package bell

import (
	"context"
	"fmt"
	"os"
	"strconv"
	"unsafe"

	"golang.org/x/sys/windows"
)

var (
	winmm     = windows.NewLazySystemDLL("winmm.dll")
	playSound = winmm.NewProc("PlaySoundW")
)

const (
	sndSync   = 0x0000
	sndMemory = 0x0004
	sndNoDef  = 0x0002
)

// Play rings in the session of the user at the console, through the bell-helper command started there (a service
// plays into the session the person hears); with nobody signed in the service plays it itself.
func Play(ctx context.Context, sound string, times int) error {
	if err := launch(sound, times); err == nil {
		return nil
	}
	return playHere(sound, times)
}

func playHere(sound string, times int) error {
	w := Wave(sound, times)
	r, _, err := playSound.Call(uintptr(unsafe.Pointer(&w[0])), 0, sndMemory|sndSync|sndNoDef)
	if r == 0 {
		return fmt.Errorf("sound not played: %w", err)
	}
	return nil
}

// RunHelper is the bell-helper command: "bell-helper <sound> <times>".
func RunHelper(args []string) error {
	if len(args) != 2 {
		return fmt.Errorf("bell-helper: sound and times expected")
	}
	times, err := strconv.Atoi(args[1])
	if err != nil || times < 1 || times > 3 {
		return fmt.Errorf("bell-helper: times must be 1 to 3")
	}
	return playHere(known(args[0]), times)
}

func known(sound string) string {
	for _, s := range Sounds {
		if s == sound {
			return s
		}
	}
	return "chime"
}

// launch starts the helper on the console user's desktop with no window and does not wait for it.
func launch(sound string, times int) error {
	session := windows.WTSGetActiveConsoleSessionId()
	if session == 0xFFFFFFFF {
		return fmt.Errorf("nobody at the console")
	}
	var token windows.Token
	if err := windows.WTSQueryUserToken(session, &token); err != nil {
		return err
	}
	defer token.Close()
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	var env *uint16
	if err := windows.CreateEnvironmentBlock(&env, token, false); err != nil {
		env = nil
	}
	if env != nil {
		defer windows.DestroyEnvironmentBlock(env)
	}
	desktop, _ := windows.UTF16PtrFromString(`winsta0\default`)
	si := windows.StartupInfo{Desktop: desktop}
	si.Cb = uint32(unsafe.Sizeof(si))
	cmd, _ := windows.UTF16PtrFromString(windows.EscapeArg(exe) + " bell-helper " + known(sound) + " " +
		strconv.Itoa(times))
	var pi windows.ProcessInformation
	flags := uint32(windows.CREATE_NO_WINDOW | windows.CREATE_UNICODE_ENVIRONMENT)
	if err := windows.CreateProcessAsUser(token, nil, cmd, nil, nil, false, flags, env, nil, &si, &pi); err != nil {
		return err
	}
	windows.CloseHandle(pi.Thread)
	windows.CloseHandle(pi.Process)
	return nil
}
