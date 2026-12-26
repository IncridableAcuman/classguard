//go:build windows

// Package winsvc runs the agent as a Windows service and installs it for the test on a real computer (D-175);
// the signed MSI of C-7 (D-177) replaces Install later.
package winsvc

import (
	"context"
	"fmt"
	"time"

	"golang.org/x/sys/windows/svc"
	"golang.org/x/sys/windows/svc/mgr"
)

// Name is the service name.
const Name = "ClassGuardAgent"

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

// Install registers the service to start automatically as LocalSystem with "run -data dir", restarting after a
// failure.
func Install(exe, dataDir string) error {
	m, err := mgr.Connect()
	if err != nil {
		return err
	}
	defer m.Disconnect()
	if s, err := m.OpenService(Name); err == nil {
		s.Close()
		return fmt.Errorf("service %s already exists", Name)
	}
	s, err := m.CreateService(Name, exe, mgr.Config{
		DisplayName: "ClassGuard Agent",
		Description: "Applies the rules of the school's ClassGuard server on this computer.",
		StartType:   mgr.StartAutomatic,
	}, "run", "-data", dataDir)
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
