// Command classguard-agent is the ClassGuard endpoint agent, first step C-5a (D-169): it enrolls the computer with
// an enrollment token, then sends a heartbeat every 30 s (D-157) with the system version and the account signed in
// now (D-173, D-174). On Windows it runs as the service ClassGuardAgent under LocalSystem. C-5b: with a rules public
// key installed it fetches the signed website rules, evaluates the room's timetable itself and applies the active
// rule set in Chrome, Edge and Firefox (D-172).
//
//	classguard-agent enroll -server NAME[:PORT] -ca FILE -token-file FILE|- [-address HOST:PORT] [-data DIR] [-name NAME] [-rules-key FILE]
//	classguard-agent rules-key -key FILE [-data DIR]   (administrator; the public key that signs the rules)
//	classguard-agent run [-data DIR]
//	classguard-agent install [-data DIR]      (Windows, administrator)
//	classguard-agent uninstall                (Windows, administrator)
//	classguard-agent version
package main

import (
	"bufio"
	"context"
	"errors"
	"flag"
	"fmt"
	"io"
	"log/slog"
	"os"
	"os/signal"
	"path/filepath"
	"strings"
	"syscall"
	"time"

	"uz.classguard/agent/internal/apply"
	"uz.classguard/agent/internal/beat"
	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/devicekey"
	"uz.classguard/agent/internal/enforce"
	"uz.classguard/agent/internal/rules"
	"uz.classguard/agent/internal/state"
	"uz.classguard/agent/internal/sysinfo"
	"uz.classguard/agent/internal/winsvc"
)

// Version is set at build time with -ldflags "-X main.Version=...".
var Version = "0.1.0"

func main() {
	if len(os.Args) < 2 {
		usage()
	}
	var err error
	switch os.Args[1] {
	case "enroll":
		err = enroll(os.Args[2:])
	case "run":
		err = run(os.Args[2:])
	case "rules-key":
		err = rulesKey(os.Args[2:])
	case "install":
		err = install(os.Args[2:])
	case "uninstall":
		// The rules end with the agent: the browser policies it wrote are removed.
		if _, e := enforce.Default().Apply(enforce.Build(nil)); e != nil {
			fmt.Fprintln(os.Stderr, "classguard-agent: browser policies not removed:", e)
		}
		err = winsvc.Uninstall()
	case "version":
		fmt.Println(Version)
	default:
		usage()
	}
	if err != nil {
		fmt.Fprintln(os.Stderr, "classguard-agent:", err)
		os.Exit(1)
	}
}

func usage() {
	fmt.Fprintln(os.Stderr, "usage: classguard-agent enroll|rules-key|run|install|uninstall|version [options]")
	os.Exit(2)
}

func enroll(args []string) error {
	fs := flag.NewFlagSet("enroll", flag.ExitOnError)
	server := fs.String("server", "", "agent TLS name of the server, optionally with :port (agentAddress)")
	address := fs.String("address", "", "host:port to connect to when the name is not in DNS (the certificate is still checked against -server)")
	ca := fs.String("ca", "", "file with the certificate authority that signed the server certificate")
	tokenFile := fs.String("token-file", "", `file with the enrollment token, or "-" for standard input`)
	dir := fs.String("data", state.DefaultDir, "data directory")
	name := fs.String("name", "", "device name (default: the computer name)")
	keyFile := fs.String("rules-key", "", "file with the public key that signs the rules (optional; see rules-key)")
	_ = fs.Parse(args)
	if *server == "" || *ca == "" || *tokenFile == "" {
		return errors.New("enroll needs -server, -ca and -token-file")
	}
	token, err := readToken(*tokenFile)
	if err != nil {
		return err
	}
	var rulesPublic []byte
	if *keyFile != "" {
		if rulesPublic, err = os.ReadFile(*keyFile); err != nil {
			return err
		}
		if _, err := rules.ParsePublicKey(rulesPublic); err != nil {
			return err
		}
	}
	authority, err := os.ReadFile(*ca)
	if err != nil {
		return err
	}
	if *name == "" {
		if *name, err = os.Hostname(); err != nil {
			return err
		}
	}
	if err := state.Prepare(*dir); err != nil {
		return fmt.Errorf("data directory: %w", err)
	}
	// Whatever happens next, the directory is left to the service account only (D-171).
	defer closeDir(*dir)
	protector := devicekey.Default()
	key, err := devicekey.Load(*dir, protector)
	if errors.Is(err, devicekey.ErrNoKey) {
		if key, err = devicekey.Generate(); err == nil {
			err = key.Save(*dir, protector)
		}
	}
	if err != nil {
		return fmt.Errorf("device key: %w", err)
	}
	c, err := client.New(*server, *address, authority, key.TLSCertificate())
	if err != nil {
		return err
	}
	ctx, cancel := context.WithTimeout(context.Background(), time.Minute)
	defer cancel()
	enrolled, err := c.Enroll(ctx, client.EnrollRequest{
		Token: token, PublicKey: key.PublicKeyBase64(), Name: *name, OS: sysinfo.OS,
		OSVersion: sysinfo.OSVersion(), AgentVersion: Version, KeyProtection: protector.Kind(),
	})
	if err != nil {
		return fmt.Errorf("enrollment: %w", err)
	}
	if enrolled.Fingerprint != key.Fingerprint() {
		return errors.New("enrollment: the server named another key")
	}
	if err := state.SaveAuthority(*dir, authority); err != nil {
		return err
	}
	if rulesPublic != nil {
		if err := rules.SaveKey(*dir, rulesPublic); err != nil {
			return err
		}
	}
	if err := state.Save(*dir, state.State{Server: *server, Address: *address, DeviceID: enrolled.DeviceID, EnrolledAt: time.Now().UTC()}); err != nil {
		return err
	}
	fmt.Printf("enrolled: device %s, credential valid until %s\n", enrolled.DeviceID, enrolled.ExpiresAt.Format(time.DateOnly))
	return nil
}

// readToken reads the first line; the token is never printed or logged.
func readToken(path string) (string, error) {
	var r io.Reader = os.Stdin
	if path != "-" {
		f, err := os.Open(path)
		if err != nil {
			return "", err
		}
		defer f.Close()
		r = f
	}
	line, err := bufio.NewReader(io.LimitReader(r, 1024)).ReadString('\n')
	if err != nil && !errors.Is(err, io.EOF) {
		return "", err
	}
	token := strings.TrimSpace(line)
	if token == "" {
		return "", errors.New("no enrollment token given")
	}
	return token, nil
}

// rulesKey installs or replaces the public key that signs the rules; the service reads it when it starts.
func rulesKey(args []string) error {
	fs := flag.NewFlagSet("rules-key", flag.ExitOnError)
	keyFile := fs.String("key", "", "file with the public key (PEM PUBLIC KEY, or 32 bytes in base64)")
	dir := fs.String("data", state.DefaultDir, "data directory")
	_ = fs.Parse(args)
	if *keyFile == "" {
		return errors.New("rules-key needs -key")
	}
	data, err := os.ReadFile(*keyFile)
	if err != nil {
		return err
	}
	if err := state.Prepare(*dir); err != nil {
		return fmt.Errorf("data directory: %w", err)
	}
	defer closeDir(*dir)
	if err := rules.SaveKey(*dir, data); err != nil {
		return err
	}
	fmt.Println("rules key installed; restart the service ClassGuardAgent to use it")
	return nil
}

func run(args []string) error {
	fs := flag.NewFlagSet("run", flag.ExitOnError)
	dir := fs.String("data", state.DefaultDir, "data directory")
	_ = fs.Parse(args)
	asService, err := winsvc.IsService()
	if err != nil {
		return err
	}
	// Before anything is written there (the service log too): a directory someone else controls is refused.
	if err := state.Secure(*dir); err != nil {
		return fmt.Errorf("data directory: %w", err)
	}
	log, closeLog := logger(*dir, asService)
	defer closeLog()
	agent, err := prepare(*dir, log)
	if err != nil {
		log.Error("cannot start", "error", err)
		return err
	}
	if asService {
		return winsvc.Run(agent.Run)
	}
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	agent.Run(ctx)
	return nil
}

// agent runs the heartbeat and, with a rules key, the rules; it returns when ctx ends and both have stopped.
type agent struct {
	beat  *beat.Loop
	rules *apply.Loop
}

func (a *agent) Run(ctx context.Context) {
	done := make(chan struct{})
	if a.rules != nil {
		go func() {
			defer close(done)
			a.rules.Run(ctx)
		}()
	} else {
		close(done)
	}
	a.beat.Run(ctx)
	<-done
}

func prepare(dir string, log *slog.Logger) (*agent, error) {
	s, err := state.Load(dir)
	if err != nil {
		return nil, fmt.Errorf("%w: run enroll first", err)
	}
	protector := devicekey.Default()
	key, err := devicekey.Load(dir, protector)
	if err != nil {
		return nil, err
	}
	authority, err := state.Authority(dir)
	if err != nil {
		return nil, err
	}
	c, err := client.New(s.Server, s.Address, authority, key.TLSCertificate())
	if err != nil {
		return nil, err
	}
	log.Info("agent started", "version", Version, "device", s.DeviceID, "server", s.Server)
	a := &agent{}
	if publicKey, err := rules.LoadKey(dir); err == nil {
		a.rules = &apply.Loop{Fetcher: c, System: enforce.Default(), Dir: dir, Device: s.DeviceID, Key: publicKey,
			Log: log.With("part", "rules")}
	} else {
		log.Warn("website rules are not applied", "error", err)
	}
	a.beat = &beat.Loop{Sender: c, Log: log, Answered: func(answer client.BeatAnswer) {
		if answer.PolicyChanged && a.rules != nil {
			a.rules.Refresh()
		}
	}, Report: func() client.Beat {
		b := client.Beat{AgentVersion: Version, OSVersion: sysinfo.OSVersion(), KeyProtection: protector.Kind()}
		if a.rules != nil {
			b.PolicyChecksum = a.rules.Checksum()
			b.Events = a.rules.TakeEvents()
		}
		session, err := sysinfo.CurrentSession()
		if err != nil {
			log.Warn("signed-in account unknown", "error", err)
		} else if session != nil {
			admin := session.Administrator
			b.SessionAccount, b.SessionAccountAdmin = session.Account, &admin
		}
		return b
	}}
	return a, nil
}

func install(args []string) error {
	fs := flag.NewFlagSet("install", flag.ExitOnError)
	dir := fs.String("data", state.DefaultDir, "data directory")
	_ = fs.Parse(args)
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	if err := state.Prepare(*dir); err != nil {
		return fmt.Errorf("data directory: %w", err)
	}
	defer closeDir(*dir)
	if _, err := state.Load(*dir); err != nil {
		return fmt.Errorf("%w: run enroll first", err)
	}
	return winsvc.Install(exe, *dir)
}

// closeDir leaves the data directory to the service account only; a failure is reported, the directory may then
// still be open to the administrators.
func closeDir(dir string) {
	if err := state.Close(dir); err != nil {
		fmt.Fprintln(os.Stderr, "classguard-agent: could not close the data directory:", err)
	}
}

const maxLog = 1 << 20

// logger writes to agent.log in the data directory for the service (no console there), else to standard error.
func logger(dir string, asService bool) (*slog.Logger, func()) {
	if !asService {
		return slog.New(slog.NewTextHandler(os.Stderr, nil)), func() {}
	}
	path := filepath.Join(dir, "agent.log")
	if info, err := os.Stat(path); err == nil && info.Size() > maxLog {
		_ = os.Rename(path, path+".1")
	}
	f, err := os.OpenFile(path, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o600)
	if err != nil {
		return slog.New(slog.NewTextHandler(io.Discard, nil)), func() {}
	}
	return slog.New(slog.NewTextHandler(f, nil)), func() { f.Close() }
}
