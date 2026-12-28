// Command classguard-agent is the ClassGuard endpoint agent, first step C-5a (D-169): it enrolls the computer with
// an enrollment token, then sends a heartbeat every 30 s (D-157) with the system version and the account signed in
// now (D-173, D-174). On Windows it runs as the service ClassGuardAgent under LocalSystem. C-5b: with a rules public
// key installed it fetches the signed website rules, evaluates the room's timetable itself and applies the active
// rule set in Chrome, Edge and Firefox (D-172).
//
//	classguard-agent enroll -server NAME[:PORT] -ca FILE (-token-file FILE|- | -room-code CODE | -room-code-file FILE|-) [-address HOST:PORT] [-data DIR] [-name NAME] [-rules-key FILE]
//	classguard-agent setup -server NAME[:PORT] (-room-code CODE | -room-code-file FILE|-) [-ca FILE] [-rules-key FILE] [-address HOST:PORT] [-data DIR]
//	                                          (Windows, administrator; what the MSI runs: enroll once, install and start)
//	classguard-agent rules-key -key FILE [-data DIR]   (administrator; the public key that signs the rules)
//	classguard-agent launch [-data DIR]       (the service: starts the current version, map 6.10, ADR-016)
//	classguard-agent run [-data DIR]          (the worker; the launcher starts it)
//	classguard-agent stop                     (Windows, administrator; stops the service before an upgrade)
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
	"net"
	"os"
	"os/signal"
	"path/filepath"
	"runtime"
	"slices"
	"strings"
	"sync"
	"sync/atomic"
	"syscall"
	"time"

	"uz.classguard/agent/internal/apply"
	"uz.classguard/agent/internal/apps"
	"uz.classguard/agent/internal/beat"
	"uz.classguard/agent/internal/bell"
	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/connect"
	"uz.classguard/agent/internal/devicekey"
	"uz.classguard/agent/internal/dnsfilter"
	"uz.classguard/agent/internal/enforce"
	"uz.classguard/agent/internal/inventory"
	"uz.classguard/agent/internal/metrics"
	"uz.classguard/agent/internal/removal"
	"uz.classguard/agent/internal/renew"
	"uz.classguard/agent/internal/rules"
	"uz.classguard/agent/internal/screen"
	"uz.classguard/agent/internal/screenlock"
	"uz.classguard/agent/internal/settings"
	"uz.classguard/agent/internal/state"
	"uz.classguard/agent/internal/sysinfo"
	"uz.classguard/agent/internal/tasks"
	"uz.classguard/agent/internal/update"
	"uz.classguard/agent/internal/wake"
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
		if errors.Is(err, errRestart) {
			os.Exit(update.ExitRestart)
		}
	case "launch":
		err = launch(os.Args[2:])
	case "rules-key":
		err = rulesKey(os.Args[2:])
	case "install":
		err = install(os.Args[2:])
	case "setup":
		err = setup(os.Args[2:])
	case "screen-helper":
		// D-270: started by the service in the signed-in user's session for a screen session with consent.
		err = screen.RunHelper()
	case "code-helper":
		// D-282: started by the waiting service in the signed-in user's session to ask for the room code.
		err = connect.RunWindow()
	case "lock-helper":
		// D-280: started by the service in the signed-in user's session to cover the screen while it is locked.
		err = screenlock.RunHelper()
	case "bell-helper":
		// D-275: started by the service in the signed-in user's session to play the Smart Bell.
		err = bell.RunHelper(os.Args[2:])
	case "stop":
		// Before a new version replaces the program (the MSI runs it).
		err = winsvc.Stop()
	case "uninstall":
		// Map 6.15 (D-267): an enrolled computer is removed only with the removal code from the console.
		if err = allowRemoval(os.Args[2:]); err != nil {
			break
		}
		// The rules end with the agent: the browser policies it wrote are removed.
		if _, e := enforce.Default().Apply(enforce.Build(nil)); e != nil {
			fmt.Fprintln(os.Stderr, "classguard-agent: browser policies not removed:", e)
		}
		if e := dnsfilter.Default(state.DefaultDir).Restore(); e != nil {
			fmt.Fprintln(os.Stderr, "classguard-agent: original DNS settings not put back:", e)
		}
		err = winsvc.Uninstall()
		if e := update.Remove(state.DefaultDir); e != nil {
			fmt.Fprintln(os.Stderr, "classguard-agent: update files not removed:", e)
		}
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
	fmt.Fprintln(os.Stderr, "usage: classguard-agent enroll|setup|stop|rules-key|launch|run|install|uninstall|version [options]")
	os.Exit(2)
}

func enroll(args []string) error {
	fs := flag.NewFlagSet("enroll", flag.ExitOnError)
	server := fs.String("server", "", "agent TLS name of the server, optionally with :port (agentAddress)")
	address := fs.String("address", "", "host:port to connect to when the name is not in DNS (the certificate is still checked against -server)")
	ca := fs.String("ca", "", "file with the certificate authority that signed the server certificate")
	tokenFile := fs.String("token-file", "", `file with the enrollment token, or "-" for standard input`)
	roomCode := fs.String("room-code", "", "room enrollment code (D-176); the computer lands in that room")
	roomCodeFile := fs.String("room-code-file", "", `file with the room enrollment code, or "-" for standard input`)
	dir := fs.String("data", state.DefaultDir, "data directory")
	name := fs.String("name", "", "device name (default: the computer name)")
	keyFile := fs.String("rules-key", "", "file with the public key that signs the rules (optional; see rules-key)")
	_ = fs.Parse(args)
	given := 0
	for _, v := range []string{*tokenFile, *roomCode, *roomCodeFile} {
		if v != "" {
			given++
		}
	}
	if *server == "" || *ca == "" || given != 1 {
		return errors.New("enroll needs -server, -ca and one of -token-file, -room-code, -room-code-file")
	}
	var token, code string
	var err error
	switch {
	case *tokenFile != "":
		token, err = readToken(*tokenFile)
	case *roomCodeFile != "":
		code, err = readToken(*roomCodeFile)
	default:
		code = strings.TrimSpace(*roomCode)
	}
	if err != nil {
		return err
	}
	if code != "" && !validRoomCode(code) {
		return errors.New("the room code is not 32 letters A-Z and digits 2-7 (dashes and spaces may be added)")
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
	// Room for the waits of client.Enroll when a whole room enrolls at once behind one address (D-159).
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Minute)
	defer cancel()
	enrolled, err := c.Enroll(ctx, client.EnrollRequest{
		Token: token, RoomCode: code, PublicKey: key.PublicKeyBase64(), Name: *name, OS: sysinfo.OS,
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

// validRoomCode checks the form of a room code before anything is sent: 32 Base32 characters once dashes and spaces
// are left out, in any case (the server normalizes the same way).
func validRoomCode(code string) bool {
	n := 0
	for _, r := range code {
		switch {
		case r == '-' || r == ' ':
		case r >= 'A' && r <= 'Z', r >= 'a' && r <= 'z', r >= '2' && r <= '7':
			n++
		default:
			return false
		}
	}
	return n == 32 && len(code) <= 80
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

// errRestart: the worker stored a new version and ends so that the launcher starts it (map 6.10).
var errRestart = errors.New("restart into a new version")

// launch is the service program (ADR-016): it starts the worker of the current version, puts a new version on trial
// and returns to the earlier one when the trial fails. It writes launcher.log.
func launch(args []string) error {
	fs := flag.NewFlagSet("launch", flag.ExitOnError)
	dir := fs.String("data", state.DefaultDir, "data directory")
	_ = fs.Parse(args)
	asService, err := winsvc.IsService()
	if err != nil {
		return err
	}
	if err := state.Secure(*dir); err != nil {
		return fmt.Errorf("data directory: %w", err)
	}
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	log, closeLog := logFile(*dir, "launcher.log", asService)
	defer closeLog()
	l := &update.Launcher{Dir: *dir, Installed: exe, Version: Version, Log: log}
	log.Info("launcher started", "version", Version)
	if asService {
		return winsvc.Run(l.Run)
	}
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	l.Run(ctx)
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
	launched := update.Launched()
	// Before anything is written there (the service log too): a directory someone else controls is refused.
	if err := state.Secure(*dir); err != nil {
		return fmt.Errorf("data directory: %w", err)
	}
	log, closeLog := logger(*dir, asService || launched)
	defer closeLog()
	// One worker per data directory: two would send the same counter and look like a copy (FR-DEV-003).
	lock, err := update.Lock(context.Background(), *dir, 30*time.Second)
	if err != nil {
		log.Error("cannot start", "error", err)
		return err
	}
	defer lock.Close()
	if waiter := codeWaiter(*dir, log); waiter != nil {
		// Installed without a room code (D-282): nothing is sent to the server until a code is accepted.
		if asService {
			return winsvc.Run(func(ctx context.Context) {
				if waiter.Wait(ctx) {
					if a, err := prepare(*dir, log); err == nil {
						a.Run(ctx)
					} else {
						log.Error("cannot start", "error", err)
					}
				}
			})
		}
		ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
		if launched {
			var cancel context.CancelFunc
			ctx, cancel = update.WatchStop(ctx)
			defer cancel()
		}
		enrolled := waiter.Wait(ctx)
		stop()
		if !enrolled {
			return nil
		}
		if launched {
			// The launcher starts the enrolled worker again at once.
			return errRestart
		}
	}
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
	if launched {
		// The launcher closes standard input to stop the worker.
		var cancel context.CancelFunc
		ctx, cancel = update.WatchStop(ctx)
		defer cancel()
	}
	ctx, cancel := context.WithCancel(ctx)
	defer cancel()
	agent.update.Restart = func() {
		agent.restart.Store(true)
		cancel()
	}
	agent.Run(ctx)
	if agent.restart.Load() {
		return errRestart
	}
	return nil
}

// codeWaiter is the waiter for a room code when the computer is not enrolled and the installation left pending.json
// (D-282); nil otherwise.
func codeWaiter(dir string, log *slog.Logger) *connect.Waiter {
	if _, err := state.Load(dir); !errors.Is(err, state.ErrNotEnrolled) {
		return nil
	}
	pending, err := connect.LoadPending(dir)
	if err != nil {
		return nil
	}
	enrolled := func() bool {
		_, err := state.Load(dir)
		return err == nil
	}
	w := &connect.Waiter{Log: log, Enrolled: enrolled}
	// Nil outside Windows: there the code is given with classguard-enroll and the waiter only watches the state.
	if launch := screen.LaunchCommand; launch != nil {
		w.Launch = func(ctx context.Context) (*screen.Helper, error) { return launch(ctx, "code-helper") }
	}
	w.Enroll = func(_ context.Context, code string) error {
		if !validRoomCode(code) {
			return connect.ErrBadForm
		}
		args := append(slices.Clone(pending.EnrollArgs), "-room-code", code)
		if err := enroll(args); err != nil {
			return err
		}
		if err := connect.RemovePending(dir); err != nil {
			log.Warn("pending.json not removed", "error", err)
		}
		return nil
	}
	return w
}

// agent runs the heartbeat, the inventory and, with a rules key, the rules; it returns when ctx ends and all have
// stopped.
type agent struct {
	beat      *beat.Loop
	rules     *apply.Loop
	inventory *inventory.Loop
	metrics   *metrics.Loop
	tasks     *tasks.Loop
	renew     *renew.Renewer
	settings  *settings.Loop
	dns       *dnsfilter.Loop
	apps      *apps.Loop
	bell      *bell.Loop
	lock      *screenlock.Manager
	update    *update.Installer
	restart   atomic.Bool
	ctx       atomic.Value // context.Context of Run, for work started by the heartbeat answer
}

func (a *agent) Run(ctx context.Context) {
	a.ctx.Store(ctx)
	var wg sync.WaitGroup
	if a.rules != nil {
		wg.Go(func() { a.rules.Run(ctx) })
	}
	if a.inventory != nil {
		wg.Go(func() { a.inventory.Run(ctx) })
	}
	if a.metrics != nil {
		wg.Go(func() { a.metrics.Run(ctx) })
	}
	if a.tasks != nil {
		wg.Go(func() { a.tasks.Run(ctx) })
	}
	if a.renew != nil {
		wg.Go(func() { a.renew.Run(ctx) })
	}
	if a.settings != nil {
		wg.Go(func() { a.settings.Run(ctx) })
	}
	if a.dns != nil {
		wg.Go(func() { a.dns.Run(ctx) })
	}
	if a.apps != nil {
		wg.Go(func() { a.apps.Run(ctx) })
	}
	if a.bell != nil {
		wg.Go(func() { a.bell.Run(ctx) })
	}
	if a.lock != nil {
		wg.Go(func() { a.lock.Run(ctx) })
	}
	a.beat.Run(ctx)
	wg.Wait()
}

func prepare(dir string, log *slog.Logger) (*agent, error) {
	s, err := state.Load(dir)
	if err != nil {
		return nil, fmt.Errorf("%w: run enroll first", err)
	}
	protector := devicekey.Default()
	key, err := devicekey.Load(dir, protector)
	if err != nil {
		// FR-AGENT-004: a renewal stopped while the confirmed new key was written; the "next" key is that key.
		next, nextErr := devicekey.LoadAs(dir, "next", protector)
		if nextErr != nil || next.Save(dir, protector) != nil {
			return nil, err
		}
		key = next
		_ = devicekey.RemoveAs(dir, "next")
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
	// Self-update (map 6.10, FR-AGENT-008): offers come with the heartbeat answer.
	a.update = &update.Installer{Dir: dir, Version: Version, OS: runtime.GOOS, Arch: runtime.GOARCH,
		Keys: update.BuiltInKeys(), Server: releases{c}, Log: log.With("part", "update"), Launched: update.Launched()}
	trial := a.update.Trial()
	if trial {
		log.Info("this version is on trial: no credential renewal and no changed rules until a heartbeat is accepted")
	}
	if publicKey, err := rules.LoadKeys(dir); err == nil {
		a.rules = &apply.Loop{Fetcher: c, System: enforce.Default(), Dir: dir, Device: s.DeviceID, Key: publicKey,
			Log: log.With("part", "rules"), Hold: a.update.Trial}
	} else {
		log.Warn("website rules are not applied", "error", err)
	}
	counter, err := state.OpenCounter(dir)
	if err != nil {
		// Without a counter the heartbeat goes without copy detection rather than with a value that could repeat.
		log.Warn("heartbeat counter unavailable", "error", err)
	}
	// FR-AGENT-004: renew the device credential when it is older than 30 days.
	a.renew = &renew.Renewer{Dir: dir, Protector: protector, Server: c, Device: s.DeviceID, Current: key,
		Protection: protector.Kind(), Log: log.With("part", "renew").Info, Hold: a.update.Trial}
	// Protection state (FR-INV-002, FR-INV-004, D-239): read with every report, updates searched every 20 hours.
	state := &sysinfo.Protector{}
	a.inventory = &inventory.Loop{Sender: c, Collect: sysinfo.CollectInventory, Protect: state.Collect,
		Log: log.With("part", "inventory")}
	// Disk and battery health travel with the metrics about once an hour (map 10.9, D-271).
	a.metrics = &metrics.Loop{Sender: c, Read: sysinfo.ReadCounters, Health: sysinfo.ReadHealth,
		Log: log.With("part", "metrics")}
	// D-281: network quality to the agent endpoint and the gateway, the busiest programs, updates and errors.
	probeAt := s.Server
	if s.Address != "" {
		probeAt = s.Address
	}
	if _, _, err := net.SplitHostPort(probeAt); err != nil {
		probeAt = net.JoinHostPort(probeAt, "443")
	}
	a.metrics.Quality = func(ctx context.Context) sysinfo.Quality { return sysinfo.MeasureQuality(ctx, probeAt) }
	a.metrics.Processes = sysinfo.ReadProcesses
	a.metrics.CPUs = runtime.NumCPU()
	a.metrics.Events = sysinfo.ReadEvents
	if a.rules != nil {
		a.metrics.RulesFailing = a.rules.Failing
		// Managed device settings of the signed rules (FR-POL-005, D-240): firewall and screen lock.
		// Program rules of the active rule set (map 9.2 to 9.4, D-257).
		a.apps = &apps.Loop{Current: a.rules.Current, System: apps.Default(), Log: log.With("part", "apps")}
		a.settings = &settings.Loop{System: settings.Default(), Sender: c, Rules: a.rules.Current, Dir: dir,
			Log: log.With("part", "settings")}
		// DNS filter and block counts (map 8.13, 8.14; D-261, D-262): on while the signed rules turn it on.
		current := a.rules.Current
		a.dns = &dnsfilter.Loop{System: dnsfilter.Default(dir), Counts: dnsfilter.LoadCounts(filepath.Join(dir, "blocks.json")),
			Current: func() *rules.Document { d, _ := current(); return d },
			Report: func(ctx context.Context, counts []dnsfilter.Count) error {
				out := make([]client.BlockCount, len(counts))
				for i, k := range counts {
					out[i] = client.BlockCount{Day: k.Day, RuleSetID: k.RuleSet, Count: k.Count}
				}
				return c.SendBlockCounts(ctx, out)
			}, Log: log.With("part", "dns"),
			// Site categories (map 8.6, D-263): lists named in the signed rules, checked against their SHA-256.
			Lists: &dnsfilter.Lists{Dir: filepath.Join(dir, "categories"), Fetch: c.SiteCategoryList,
				Log: log.With("part", "dns")}}
		// Smart Bell (D-275): rings at the times the signed rules give a bell computer.
		a.bell = &bell.Loop{Current: func() *rules.Document { d, _ := current(); return d }, Play: bell.Play,
			Log: log.With("part", "bell")}
	}
	// D-280: the screen lock of the console, kept in the state directory until its time ends.
	a.lock = &screenlock.Manager{Dir: dir, Show: screenlock.Show, Log: log.With("part", "screenlock")}
	// Remote actions of map section 11 (D-200, D-201): typed tasks only, never a free command.
	a.tasks = &tasks.Loop{Source: c, Runner: &tasks.System{Server: s.Server, Address: s.Address, Version: Version,
		Inventory: a.inventory.Report, LogDir: dir},
		Dir: dir, Log: log.With("part", "tasks"), Device: s.DeviceID,
		// D-258: signed software packages installed silently, programs removed by name (Windows).
		Software: &tasks.Installer{Dir: dir, Fetch: c.SoftwarePackage, Run: tasks.RunProgram,
			Remove: tasks.RemoveProgram, After: a.inventory.Report, Files: tasks.FilesDir()},
		// D-270: screen viewing only after the person at the computer accepts.
		Screen: &screen.Runner{Server: c, Launch: screen.Launch, Log: log.With("part", "screen")},
		// D-280: Wake-on-LAN for a computer of the same network, and the screen lock.
		Wake: wake.Wake, Locker: a.lock,
		// D-256: tasks run only when signed with the rules key of this installation for this device.
		Keys: func() (rules.Keys, error) { return rules.LoadKeys(dir) }}
	a.beat = &beat.Loop{Sender: c, Log: log, Refused: a.renew.Refused, Answered: func(answer client.BeatAnswer) {
		a.renew.Accepted()
		keepRemovalPermit(dir, answer.RemovalPermit, s.DeviceID, log)
		if answer.PolicyChanged && a.rules != nil {
			a.rules.Refresh()
		}
		if ctx, ok := a.ctx.Load().(context.Context); ok {
			go a.update.Accepted(ctx)
			if answer.Update != nil {
				a.update.Offer(ctx, answer.Update.ReleaseID, answer.Update.Version)
			}
		}
	}, Report: func() client.Beat {
		b := client.Beat{AgentVersion: Version, OSVersion: sysinfo.OSVersion(), KeyProtection: protector.Kind(),
			Platform: runtime.GOOS + "-" + runtime.GOARCH}
		if counter != nil {
			if v, ok := counter.Next(); ok {
				b.Counter, b.StartID = v, counter.StartID
			}
		}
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
// setupPlan is what setup does: the enroll arguments when the computer is not enrolled yet (nil otherwise), and
// whether a new rules key is installed on an enrolled computer. Without a room code (the MSI from the landing page
// installed by a double click, D-282) wait is set: enrollArgs then lack the code, are kept in pending.json and the
// service asks the person at the computer for the code.
type setupPlan struct {
	enrollArgs []string
	rulesKey   string
	wait       bool
}

// planSetup decides from the flags and the files next to the program: server-ca.pem (the certificate authority of
// the server) and rules-key.pem (the public key that signs the rules), which the MSI installs beside the program.
func planSetup(args []string, programDir string, enrolled bool) (setupPlan, error) {
	fs := flag.NewFlagSet("setup", flag.ContinueOnError)
	server := fs.String("server", "", "agent TLS name of the server, optionally with :port")
	address := fs.String("address", "", "host:port to connect to when the name is not in DNS")
	ca := fs.String("ca", filepath.Join(programDir, "server-ca.pem"), "certificate authority of the server")
	keyFile := fs.String("rules-key", filepath.Join(programDir, "rules-key.pem"), "public key that signs the rules (used when the file exists)")
	roomCode := fs.String("room-code", "", "room enrollment code (D-176)")
	roomCodeFile := fs.String("room-code-file", "", `file with the room enrollment code, or "-"`)
	dir := fs.String("data", state.DefaultDir, "data directory")
	name := fs.String("name", "", "device name (default: the computer name)")
	if err := fs.Parse(args); err != nil {
		return setupPlan{}, err
	}
	key := ""
	if _, err := os.Stat(*keyFile); err == nil {
		key = *keyFile
	}
	if enrolled {
		// A new version installed over an enrolled computer (D-178): the device and its key stay.
		return setupPlan{rulesKey: key}, nil
	}
	if *server == "" {
		return setupPlan{}, errors.New("setup needs -server on a computer that is not enrolled yet")
	}
	if *roomCode != "" && *roomCodeFile != "" {
		return setupPlan{}, errors.New("setup takes only one of -room-code, -room-code-file")
	}
	a := []string{"-server", *server, "-ca", *ca, "-data", *dir}
	wait := false
	switch {
	case *roomCode != "":
		a = append(a, "-room-code", *roomCode)
	case *roomCodeFile != "":
		a = append(a, "-room-code-file", *roomCodeFile)
	default:
		wait = true
	}
	if *address != "" {
		a = append(a, "-address", *address)
	}
	if *name != "" {
		a = append(a, "-name", *name)
	}
	if key != "" {
		a = append(a, "-rules-key", key)
	}
	return setupPlan{enrollArgs: a, wait: wait}, nil
}

// setup is what the MSI runs after copying the files (C-7b, D-177): enroll with the room code unless the computer is
// enrolled already, then install (or update) and start the service. The room code is never printed.
func setup(args []string) error {
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	dir := state.DefaultDir
	for i, a := range args {
		if (a == "-data" || a == "--data") && i+1 < len(args) {
			dir = args[i+1]
		} else if v, ok := strings.CutPrefix(a, "-data="); ok {
			dir = v
		}
	}
	// Opened to administrators to read the state, and closed again at once (D-171); enroll opens it itself.
	if err := state.Prepare(dir); err != nil {
		return fmt.Errorf("data directory: %w", err)
	}
	_, loadErr := state.Load(dir)
	closeDir(dir)
	if loadErr != nil && !errors.Is(loadErr, state.ErrNotEnrolled) {
		return fmt.Errorf("state: %w", loadErr)
	}
	plan, err := planSetup(args, filepath.Dir(exe), loadErr == nil)
	if err != nil {
		return err
	}
	switch {
	case plan.wait:
		// No code given: the service starts and asks for it in a window (D-282).
		if err := state.Prepare(dir); err != nil {
			return fmt.Errorf("data directory: %w", err)
		}
		err := connect.SavePending(dir, connect.Pending{EnrollArgs: plan.enrollArgs})
		closeDir(dir)
		if err != nil {
			return err
		}
		fmt.Println("not enrolled yet: the agent asks for the room code at the computer")
	case plan.enrollArgs != nil:
		if err := enroll(plan.enrollArgs); err != nil {
			return err
		}
		_ = connect.RemovePending(dir)
	default:
		fmt.Println("already enrolled; the device and its key stay")
		if plan.rulesKey != "" {
			if err := rulesKey([]string{"-key", plan.rulesKey, "-data", dir}); err != nil {
				return err
			}
		}
	}
	return winsvc.Setup(exe, dir)
}

// allowRemoval checks the removal code (-code CODE or -code-file FILE|-) against the permit the server sent this
// computer (map 6.15, D-267). A computer that is not enrolled needs no code.
func allowRemoval(args []string) error {
	fs := flag.NewFlagSet("uninstall", flag.ContinueOnError)
	dir := fs.String("data", state.DefaultDir, "data directory")
	code := fs.String("code", "", "removal code from the device page of the console")
	codeFile := fs.String("code-file", "", `file with the removal code, or "-" for standard input`)
	if err := fs.Parse(args); err != nil {
		return err
	}
	if _, err := os.Stat(*dir); errors.Is(err, os.ErrNotExist) {
		return nil // never enrolled here
	}
	if err := state.Prepare(*dir); err != nil {
		return fmt.Errorf("data directory: %w", err)
	}
	defer closeDir(*dir)
	s, err := state.Load(*dir)
	if errors.Is(err, state.ErrNotEnrolled) {
		return nil
	}
	if err != nil {
		return fmt.Errorf("state: %w", err)
	}
	value := *code
	if *codeFile != "" {
		if value, err = readToken(*codeFile); err != nil {
			return err
		}
	}
	if strings.TrimSpace(value) == "" {
		return errors.New("removal needs the removal code from the device page of the console (-code)")
	}
	keys, err := rules.LoadKeys(*dir)
	if err != nil {
		return fmt.Errorf("removal refused: no rules key to check the code: %w", err)
	}
	if err := removal.Check(*dir, keys, s.DeviceID, value, time.Now()); err != nil {
		return fmt.Errorf("removal refused: %w", err)
	}
	return nil
}

func closeDir(dir string) {
	if err := state.Close(dir); err != nil {
		fmt.Fprintln(os.Stderr, "classguard-agent: could not close the data directory:", err)
	}
}

const maxLog = 1 << 20

// logger writes to agent.log in the data directory for the service (no console there), else to standard error.
func logger(dir string, asService bool) (*slog.Logger, func()) {
	return logFile(dir, "agent.log", asService)
}

// logFile writes to name in the data directory when toFile, else to standard error; above 1 MiB the file is moved to
// name.1 at the start.
func logFile(dir, name string, toFile bool) (*slog.Logger, func()) {
	if !toFile {
		return slog.New(slog.NewTextHandler(os.Stderr, nil)), func() {}
	}
	path := filepath.Join(dir, name)
	if info, err := os.Stat(path); err == nil && info.Size() > maxLog {
		_ = os.Rename(path, path+".1")
	}
	f, err := os.OpenFile(path, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o600)
	if err != nil {
		return slog.New(slog.NewTextHandler(io.Discard, nil)), func() {}
	}
	return slog.New(slog.NewTextHandler(f, nil)), func() { f.Close() }
}

// releases adapts the client to the update part.
type releases struct{ c *client.Client }

func (r releases) ReleaseDescription(ctx context.Context, id string) (update.Signed, error) {
	s, err := r.c.Release(ctx, id)
	return update.Signed{KeyID: s.KeyID, Description: s.Description, Signature: s.Signature}, err
}

func (r releases) ReleasePackage(ctx context.Context, id string, w io.Writer, limit int64) error {
	return r.c.ReleasePackage(ctx, id, w, limit)
}

func (r releases) SendUpdateResult(ctx context.Context, id string, res update.Result) error {
	return r.c.SendUpdateResult(ctx, id, client.UpdateResult{Result: res.Result, Reason: res.Reason, Version: res.Version})
}

// keepRemovalPermit keeps the removal permit of a heartbeat answer on disk, or removes the kept one when the answer
// has none (map 6.15, D-267).
func keepRemovalPermit(dir string, p *client.SignedTask, deviceID string, log *slog.Logger) {
	var signed *removal.Signed
	if p != nil {
		signed = &removal.Signed{Document: p.Document, Signature: p.Signature, KeyID: p.KeyID}
	}
	keys, err := rules.LoadKeys(dir)
	if err != nil && signed != nil {
		log.Warn("removal permit not kept: no rules key", "error", err)
		return
	}
	if err := removal.Keep(dir, signed, keys, deviceID); err != nil {
		log.Warn("removal permit not kept", "error", err)
	}
}
