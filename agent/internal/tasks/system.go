package tasks

import (
	"context"
	"errors"
	"fmt"
	"net"
	"os"
	"os/exec"
	"runtime"
	"sort"
	"strings"
	"time"
)

// Warning is shown to the person at the computer 60 seconds before a restart or shutdown (D-200).
const Warning = "ClassGuard: kompyuter 60 soniyadan keyin o'chiriladi / qayta yoqiladi. Ishingizni saqlang." +
	" This computer will shut down or restart in 60 seconds. Save your work."

// System carries out tasks on this computer with fixed programs and fixed arguments only.
type System struct {
	// Server is the agent TLS name with an optional port; Address an optional "host:port" used instead.
	Server  string
	Address string
	Version string
	// Inventory sends the inventory report now (task kind inventory); nil fails such a task.
	Inventory func(ctx context.Context) error
	// LogDir holds agent.log (map 6.14, D-251): the command agent_log returns its last lines; empty fails it.
	LogDir string
	// run is replaced in tests.
	run func(ctx context.Context, program string, args ...string) (string, error)
}

// Run carries out one task the loop has checked.
func (s *System) Run(ctx context.Context, kind, command string) (string, error) {
	switch kind {
	case "lock":
		return "", s.lock(ctx)
	case "restart":
		return "", s.power(ctx, true)
	case "shutdown":
		return "", s.power(ctx, false)
	case "sign_out":
		return "", s.signOut(ctx)
	case "diagnose":
		return s.diagnose(ctx), nil
	case "inventory":
		if s.Inventory == nil {
			return "", errors.New("inventory reporting is not running")
		}
		if err := s.Inventory(ctx); err != nil {
			return "", fmt.Errorf("inventory not sent: %w", err)
		}
		return "", nil
	case "command":
		if command == "disk_space" {
			return s.disks(ctx)
		}
		if command == "agent_log" {
			return s.agentLog()
		}
		if command == "clean_temp" {
			return cleanTemp(tempDirs(), time.Now())
		}
		if command == "restart_print_spooler" {
			return s.restartSpooler(ctx)
		}
		if command == "server_connection" {
			out, ok := s.connection(ctx)
			if !ok {
				return out, errors.New("server not reached")
			}
			return out, nil
		}
		program, args, ok := catalogCommand(command)
		if !ok {
			return "", errors.New("command not available on this system")
		}
		return s.exec(ctx, program, args...)
	}
	return "", fmt.Errorf("unknown kind %q", kind)
}

func (s *System) exec(ctx context.Context, program string, args ...string) (string, error) {
	if s.run != nil {
		return s.run(ctx, program, args...)
	}
	out, err := exec.CommandContext(ctx, program, args...).CombinedOutput()
	text := cut(string(out), maxOutput)
	if err != nil {
		return text, fmt.Errorf("%s: %w", program, err)
	}
	return text, nil
}

// diagnose gathers the fixed read-only checks of D-200: the computer, its network addresses, the way to the server
// and the disks. It changes nothing.
func (s *System) diagnose(ctx context.Context) string {
	var b strings.Builder
	host, _ := os.Hostname()
	fmt.Fprintf(&b, "Time: %s\nComputer: %s\nSystem: %s/%s\nAgent: %s\n", time.Now().Format(time.RFC3339), host,
		runtime.GOOS, runtime.GOARCH, s.Version)
	b.WriteString("\nNetwork interfaces:\n")
	if list, err := net.Interfaces(); err == nil {
		for _, i := range list {
			if i.Flags&net.FlagLoopback != 0 {
				continue
			}
			state := "down"
			if i.Flags&net.FlagUp != 0 {
				state = "up"
			}
			var addrs []string
			if as, err := i.Addrs(); err == nil {
				for _, a := range as {
					addrs = append(addrs, a.String())
				}
			}
			sort.Strings(addrs)
			fmt.Fprintf(&b, "  %s (%s) %s %s\n", i.Name, state, i.HardwareAddr, strings.Join(addrs, " "))
		}
	} else {
		fmt.Fprintf(&b, "  not read: %v\n", err)
	}
	b.WriteString("\nServer:\n")
	out, _ := s.connection(ctx)
	b.WriteString(out)
	b.WriteString("\nDisks:\n")
	text, err := s.disks(ctx)
	b.WriteString(text)
	if err != nil {
		fmt.Fprintf(&b, "  not read: %v\n", err)
	}
	return cut(b.String(), maxOutput)
}

// connection resolves the server name and opens a TCP connection to it, with the times taken.
func (s *System) connection(ctx context.Context) (string, bool) {
	var b strings.Builder
	host, port, err := net.SplitHostPort(s.Server)
	if err != nil {
		host, port = s.Server, "443"
	}
	start := time.Now()
	lookup, cancel := context.WithTimeout(ctx, 10*time.Second)
	addrs, err := net.DefaultResolver.LookupHost(lookup, host)
	cancel()
	if err != nil {
		fmt.Fprintf(&b, "  DNS %s: failed after %s: %v\n", host, since(start), err)
	} else {
		fmt.Fprintf(&b, "  DNS %s: %s (%s)\n", host, strings.Join(addrs, " "), since(start))
	}
	target := net.JoinHostPort(host, port)
	if s.Address != "" {
		target = s.Address
	}
	start = time.Now()
	d := net.Dialer{Timeout: 10 * time.Second}
	conn, err := d.DialContext(ctx, "tcp", target)
	if err != nil {
		fmt.Fprintf(&b, "  TCP %s: failed after %s: %v\n", target, since(start), err)
		return b.String(), false
	}
	fmt.Fprintf(&b, "  TCP %s: connected from %s (%s)\n", target, conn.LocalAddr(), since(start))
	conn.Close()
	return b.String(), true
}

func since(t time.Time) time.Duration {
	return time.Since(t).Round(time.Millisecond)
}
