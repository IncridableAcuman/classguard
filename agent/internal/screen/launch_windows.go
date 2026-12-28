//go:build windows

package screen

import (
	"context"
	"fmt"
	"os"
	"sync"
	"unsafe"

	"golang.org/x/sys/windows"
)

// Launch starts the helper in the session of the user at the console, on that user's desktop, with pipes for its
// input and output and no console window. The agent service runs as LocalSystem, which may do this.
func Launch(ctx context.Context) (*Helper, error) {
	return LaunchCommand(ctx, "screen-helper")
}

// LaunchCommand is Launch for another helper command of the agent (the screen lock of D-280: "lock-helper"). A
// variable like its nil counterpart outside Windows, so callers check it the same way on every system.
var LaunchCommand = launchCommand

func launchCommand(_ context.Context, command string) (*Helper, error) {
	session := windows.WTSGetActiveConsoleSessionId()
	if session == 0xFFFFFFFF {
		return nil, ErrNobody
	}
	var token windows.Token
	if err := windows.WTSQueryUserToken(session, &token); err != nil {
		return nil, ErrNobody
	}
	defer token.Close()
	exe, err := os.Executable()
	if err != nil {
		return nil, err
	}
	sa := &windows.SecurityAttributes{InheritHandle: 1}
	sa.Length = uint32(unsafe.Sizeof(*sa))
	var outRead, outWrite, inRead, inWrite windows.Handle
	if err := windows.CreatePipe(&outRead, &outWrite, sa, 0); err != nil {
		return nil, err
	}
	if err := windows.CreatePipe(&inRead, &inWrite, sa, 0); err != nil {
		windows.CloseHandle(outRead)
		windows.CloseHandle(outWrite)
		return nil, err
	}
	// The ends the agent keeps are not inherited.
	_ = windows.SetHandleInformation(outRead, windows.HANDLE_FLAG_INHERIT, 0)
	_ = windows.SetHandleInformation(inWrite, windows.HANDLE_FLAG_INHERIT, 0)
	var env *uint16
	if err := windows.CreateEnvironmentBlock(&env, token, false); err != nil {
		env = nil
	}
	if env != nil {
		defer windows.DestroyEnvironmentBlock(env)
	}
	// Error text of the helper goes nowhere, so it never mixes with the pictures on its output.
	nul, err := windows.CreateFile(windows.StringToUTF16Ptr("NUL"), windows.GENERIC_WRITE,
		windows.FILE_SHARE_READ|windows.FILE_SHARE_WRITE, sa, windows.OPEN_EXISTING, 0, 0)
	if err != nil {
		nul = outWrite
	} else {
		defer windows.CloseHandle(nul)
	}
	desktop, _ := windows.UTF16PtrFromString(`winsta0\default`)
	si := windows.StartupInfo{
		Desktop:   desktop,
		Flags:     windows.STARTF_USESTDHANDLES,
		StdInput:  inRead,
		StdOutput: outWrite,
		StdErr:    nul,
	}
	si.Cb = uint32(unsafe.Sizeof(si))
	cmd, _ := windows.UTF16PtrFromString(windows.EscapeArg(exe) + " " + windows.EscapeArg(command))
	var pi windows.ProcessInformation
	flags := uint32(windows.CREATE_NO_WINDOW | windows.CREATE_UNICODE_ENVIRONMENT)
	err = windows.CreateProcessAsUser(token, nil, cmd, nil, nil, true, flags, env, nil, &si, &pi)
	windows.CloseHandle(outWrite)
	windows.CloseHandle(inRead)
	if err != nil {
		windows.CloseHandle(outRead)
		windows.CloseHandle(inWrite)
		return nil, fmt.Errorf("helper not started: %w", err)
	}
	windows.CloseHandle(pi.Thread)
	out := os.NewFile(uintptr(outRead), "screen-helper-out")
	in := os.NewFile(uintptr(inWrite), "screen-helper-in")
	var once sync.Once
	closeAll := func() {
		once.Do(func() {
			in.Close()
			// The helper ends when its input ends; it gets a moment, then it is ended.
			if e, _ := windows.WaitForSingleObject(pi.Process, 3000); e != windows.WAIT_OBJECT_0 {
				_ = windows.TerminateProcess(pi.Process, 1)
			}
			windows.CloseHandle(pi.Process)
			out.Close()
		})
	}
	return &Helper{Out: out, In: in, Close: closeAll}, nil
}
