//go:build windows

// Package winsvc runs the agent as a Windows service and installs it for the test on a real computer (D-175);
// the signed MSI of C-7 (D-177) replaces Install later.
package winsvc

import (
	"context"
	"errors"
	"fmt"
	"syscall"
	"time"

	"golang.org/x/sys/windows"

	"golang.org/x/sys/windows/svc"
	"golang.org/x/sys/windows/svc/mgr"
)

// Name is the service name.
const Name = "ClassGuardAgent"

// ErrExists: the service is installed already.
var ErrExists = errors.New("already exists")

// IsService reports whether the process was started by the service manager.
func IsService() (bool, error) { return svc.IsWindowsService() }

// Run serves the service manager until Stop or Shutdown; run gets a context that ends then.
func Run(run func(ctx context.Context)) error {
	return svc.Run(Name, handler{run: run})
}

type handler struct{ run func(ctx context.Context) }

func (h handler) Execute(_ []string, requests <-chan svc.ChangeRequest, status chan<- svc.Status) (bool, uint32) {
	status <- svc.Status{State: svc.StartPending}
	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan struct{})
	go func() {
		defer close(done)
		h.run(ctx)
	}()
	status <- svc.Status{State: svc.Running, Accepts: svc.AcceptStop | svc.AcceptShutdown}
	for {
		select {
		case r := <-requests:
			switch r.Cmd {
			case svc.Interrogate:
				status <- r.CurrentStatus
			case svc.Stop, svc.Shutdown:
				status <- svc.Status{State: svc.StopPending}
				cancel()
				select {
				case <-done:
				case <-time.After(10 * time.Second):
				}
				return false, 0
			}
		case <-done:
			cancel()
			return false, 1
		}
	}
}

// Install registers the service to start automatically as LocalSystem with "launch -data dir" (the launcher that
// starts the current version, ADR-016, map 6.10), restarting after a failure.
func Install(exe, dataDir string) error {
	m, err := mgr.Connect()
	if err != nil {
		return err
	}
	defer m.Disconnect()
	if s, err := m.OpenService(Name); err == nil {
		s.Close()
		return fmt.Errorf("service %s: %w", Name, ErrExists)
	}
	s, err := m.CreateService(Name, exe, mgr.Config{
		DisplayName: "ClassGuard Agent",
		Description: "Applies the rules of the school's ClassGuard server on this computer.",
		StartType:   mgr.StartAutomatic,
	}, "launch", "-data", dataDir)
	if err != nil {
		return err
	}
	defer s.Close()
	return s.SetRecoveryActions([]mgr.RecoveryAction{
		{Type: mgr.ServiceRestart, Delay: 5 * time.Second},
		{Type: mgr.ServiceRestart, Delay: 30 * time.Second},
		{Type: mgr.ServiceRestart, Delay: 2 * time.Minute},
	}, 24*60*60)
}

// Uninstall stops and removes the service.
func Uninstall() error {
	m, err := mgr.Connect()
	if err != nil {
		return err
	}
	defer m.Disconnect()
	s, err := m.OpenService(Name)
	if err != nil {
		return err
	}
	defer s.Close()
	_, _ = s.Control(svc.Stop)
	return s.Delete()
}

// Setup installs the service, or points an existing one at exe again (a new MSI version replaces the program, D-178),
// and starts it. Used by "classguard-agent setup", which the MSI runs (C-7b).
func Setup(exe, dataDir string) error {
	if err := Install(exe, dataDir); err != nil {
		if !errors.Is(err, ErrExists) {
			return err
		}
		if err := reconfigure(exe, dataDir); err != nil {
			return err
		}
	}
	return start()
}

func reconfigure(exe, dataDir string) error {
	m, err := mgr.Connect()
	if err != nil {
		return err
	}
	defer m.Disconnect()
	s, err := m.OpenService(Name)
	if err != nil {
		return err
	}
	defer s.Close()
	c, err := s.Config()
	if err != nil {
		return err
	}
	c.BinaryPathName = syscall.EscapeArg(exe) + " launch -data " + syscall.EscapeArg(dataDir)
	c.StartType = mgr.StartAutomatic
	return s.UpdateConfig(c)
}

func start() error {
	m, err := mgr.Connect()
	if err != nil {
		return err
	}
	defer m.Disconnect()
	s, err := m.OpenService(Name)
	if err != nil {
		return err
	}
	defer s.Close()
	if err := s.Start(); err != nil && !errors.Is(err, windows.ERROR_SERVICE_ALREADY_RUNNING) {
		return err
	}
	return nil
}

// Stop stops the service and waits up to 30 s until it has stopped, so that its program can be replaced (C-7b). A
// service that is not installed or not running is fine.
func Stop() error {
	m, err := mgr.Connect()
	if err != nil {
		return err
	}
	defer m.Disconnect()
	s, err := m.OpenService(Name)
	if err != nil {
		return nil
	}
	defer s.Close()
	status, err := s.Control(svc.Stop)
	if err != nil {
		if errors.Is(err, windows.ERROR_SERVICE_NOT_ACTIVE) {
			return nil
		}
		return err
	}
	for deadline := time.Now().Add(30 * time.Second); status.State != svc.Stopped; {
		if time.Now().After(deadline) {
			return fmt.Errorf("service %s did not stop within 30 s", Name)
		}
		time.Sleep(300 * time.Millisecond)
		if status, err = s.Query(); err != nil {
			return err
		}
	}
	return nil
}
