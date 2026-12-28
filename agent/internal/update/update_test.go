package update

import (
	"bytes"
	"context"
	"crypto/ed25519"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"os"
	"path/filepath"
	"sync"
	"testing"
	"time"
)

func quiet() *slog.Logger { return slog.New(slog.NewTextHandler(io.Discard, nil)) }

func keys(t *testing.T) (Keys, ed25519.PrivateKey, ed25519.PrivateKey) {
	t.Helper()
	p1, s1, _ := ed25519.GenerateKey(nil)
	p2, s2, _ := ed25519.GenerateKey(nil)
	return Keys{KeyPrimary: p1, KeyReserve: p2}, s1, s2
}

func signRaw(key ed25519.PrivateKey, id string, data []byte) Signed {
	return Signed{KeyID: id, Description: base64.StdEncoding.EncodeToString(data),
		Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(key, data))}
}

func signDesc(t *testing.T, key ed25519.PrivateKey, id string, d Description) Signed {
	t.Helper()
	data, err := json.Marshal(d)
	if err != nil {
		t.Fatal(err)
	}
	return signRaw(key, id, data)
}

func desc(version string, program []byte) Description {
	sum := sha256.Sum256(program)
	return Description{Format: 1, Version: version, OS: "windows", Arch: "amd64", Size: int64(len(program)),
		SHA256: hex.EncodeToString(sum[:])}
}

func TestVerifyRefusesWhatAT047Lists(t *testing.T) {
	k, primary, reserve := keys(t)
	_, stranger, _ := ed25519.GenerateKey(nil)
	good := desc("1.2.0", []byte("program"))

	if _, err := Verify(signDesc(t, primary, KeyPrimary, good), k, "windows", "amd64", "1.1.0"); err != nil {
		t.Fatalf("good release refused: %v", err)
	}
	if _, err := Verify(signDesc(t, reserve, KeyReserve, good), k, "windows", "amd64", "1.1.0"); err != nil {
		t.Fatalf("release of the reserve key refused: %v", err)
	}
	cases := map[string]struct {
		s    Signed
		want error
		cur  string
	}{
		"false signature":     {signDesc(t, stranger, KeyPrimary, good), ErrSignature, "1.1.0"},
		"key named wrongly":   {signDesc(t, primary, KeyReserve, good), ErrSignature, "1.1.0"},
		"unknown key id":      {signDesc(t, primary, "other", good), ErrSignature, "1.1.0"},
		"other system":        {signDesc(t, primary, KeyPrimary, func() Description { d := good; d.OS = "linux"; return d }()), ErrSystem, "1.1.0"},
		"other processor":     {signDesc(t, primary, KeyPrimary, func() Description { d := good; d.Arch = "arm64"; return d }()), ErrSystem, "1.1.0"},
		"older version":       {signDesc(t, primary, KeyPrimary, good), ErrOlder, "1.3.0"},
		"same version":        {signDesc(t, primary, KeyPrimary, good), ErrOlder, "1.2.0"},
		"unknown field":       {signRaw(primary, KeyPrimary, []byte(`{"format":1,"version":"1.2.0","os":"windows","arch":"amd64","size":7,"sha256":"`+good.SHA256+`","channel":"beta"}`)), ErrFormat, "1.1.0"},
		"other format":        {signDesc(t, primary, KeyPrimary, func() Description { d := good; d.Format = 2; return d }()), ErrFormat, "1.1.0"},
		"too large":           {signDesc(t, primary, KeyPrimary, func() Description { d := good; d.Size = MaxSize + 1; return d }()), ErrFormat, "1.1.0"},
		"version with suffix": {signDesc(t, primary, KeyPrimary, func() Description { d := good; d.Version = "1.2.0-rc1"; return d }()), ErrFormat, "1.1.0"},
	}
	for name, c := range cases {
		if _, err := Verify(c.s, k, "windows", "amd64", c.cur); !errors.Is(err, c.want) {
			t.Errorf("%s: got %v, want %v", name, err, c.want)
		}
	}
	tampered := signDesc(t, primary, KeyPrimary, good)
	raw, _ := base64.StdEncoding.DecodeString(tampered.Description)
	tampered.Description = base64.StdEncoding.EncodeToString(bytes.Replace(raw, []byte("1.2.0"), []byte("9.2.0"), 1))
	if _, err := Verify(tampered, k, "windows", "amd64", "1.1.0"); !errors.Is(err, ErrSignature) {
		t.Errorf("changed description: %v", err)
	}
	if _, err := Verify(signDesc(t, primary, KeyPrimary, good), Keys{}, "windows", "amd64", "1.1.0"); !errors.Is(err, ErrNoKeys) {
		t.Errorf("no built-in keys: %v", err)
	}
}

func TestVerifyOptionalFieldAndDowngrade(t *testing.T) {
	k, primary, _ := keys(t)
	sum := desc("1.2.0", []byte("program")).SHA256
	optional := []byte(`{"format":1,"version":"1.2.0","os":"windows","arch":"amd64","size":7,"sha256":"` + sum + `","channel":"beta","optional":["channel"]}`)
	if _, err := Verify(signRaw(primary, KeyPrimary, optional), k, "windows", "amd64", "1.1.0"); err != nil {
		t.Errorf("field marked optional refused: %v", err)
	}
	d := desc("1.0.0", []byte("program"))
	d.DowngradeAllowed = true
	if _, err := Verify(signDesc(t, primary, KeyPrimary, d), k, "windows", "amd64", "1.1.0"); err != nil {
		t.Errorf("allowed return to an older version refused: %v", err)
	}
	d.Version = "1.1.0"
	if _, err := Verify(signDesc(t, primary, KeyPrimary, d), k, "windows", "amd64", "1.1.0"); !errors.Is(err, ErrOlder) {
		t.Errorf("the same version again: %v", err)
	}
}

func TestCompare(t *testing.T) {
	for _, c := range []struct {
		a, b string
		want int
	}{{"1.2.3", "1.2.3", 0}, {"1.10.0", "1.9.9", 1}, {"0.1.0", "0.2.0", -1}, {"dev", "0.0.1", -1}, {"2.0.0", "x", 1}} {
		if got := Compare(c.a, c.b); got != c.want {
			t.Errorf("Compare(%s, %s) = %d, want %d", c.a, c.b, got, c.want)
		}
	}
}

// fakeProcess ends with code when told, or when stopped.
type fakeProcess struct {
	code    chan int
	stopped bool
}

func (p *fakeProcess) Wait() int { return <-p.code }
func (p *fakeProcess) Stop(time.Duration) {
	p.stopped = true
	select {
	case p.code <- -1:
	default:
	}
}

type launchRecord struct {
	mu       sync.Mutex
	programs []string
}

func (r *launchRecord) add(p string) {
	r.mu.Lock()
	r.programs = append(r.programs, p)
	r.mu.Unlock()
}

func (r *launchRecord) list() []string {
	r.mu.Lock()
	defer r.mu.Unlock()
	return append([]string(nil), r.programs...)
}

func writeFile(t *testing.T, path, text string) {
	t.Helper()
	if err := os.MkdirAll(filepath.Dir(path), 0o700); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(path, []byte(text), 0o600); err != nil {
		t.Fatal(err)
	}
}

func readFile(t *testing.T, path string) string {
	t.Helper()
	data, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	return string(data)
}

// A new version that keeps crashing: after MaxTrialStarts starts the earlier version returns with the copied state,
// but the counter and the task journal keep their newer values (FR-AGENT-008/3, /4).
func TestLauncherReturnsAfterCrashesAndKeepsCounter(t *testing.T) {
	dir := t.TempDir()
	installed := filepath.Join(dir, "installed")
	writeFile(t, installed, "old program")
	writeFile(t, filepath.Join(dir, "state.json"), "state before")
	writeFile(t, filepath.Join(dir, "counter"), "1000")
	writeFile(t, ProgramPath(dir, installed, "1.2.0"), "new program")
	data, _ := json.Marshal(Ready{ReleaseID: "r1", Version: "1.2.0"})
	writeFile(t, filepath.Join(dir, readyFile), string(data))

	rec := &launchRecord{}
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	l := &Launcher{Dir: dir, Installed: installed, Version: "1.1.0", Log: quiet(), Poll: time.Millisecond,
		Pause: func(context.Context, time.Duration) bool { return ctx.Err() == nil },
		Start: func(program string, _ []string) (Process, error) {
			rec.add(program)
			p := &fakeProcess{code: make(chan int, 1)}
			if program == installed {
				cancel() // the earlier version runs again: done
				p.code <- 0
				return p, nil
			}
			// The trial changes state and counter, then crashes.
			writeFile(t, filepath.Join(dir, "state.json"), "state of the trial")
			writeFile(t, filepath.Join(dir, "counter"), "3000")
			p.code <- 2
			return p, nil
		}}
	l.Run(ctx)

	got := rec.list()
	if len(got) != MaxTrialStarts+1 || got[len(got)-1] != installed {
		t.Fatalf("programs started: %v", got)
	}
	if s := readFile(t, filepath.Join(dir, "state.json")); s != "state before" {
		t.Errorf("state not restored: %q", s)
	}
	if c := readFile(t, filepath.Join(dir, "counter")); c != "3000" {
		t.Errorf("counter went back: %q", c)
	}
	var o Outcome
	_ = json.Unmarshal([]byte(readFile(t, filepath.Join(dir, outcomeFile))), &o)
	if o.ReleaseID != "r1" || o.Result != "rolled_back" || o.Reason != "crashed" {
		t.Errorf("outcome %+v", o)
	}
	p, _ := LoadPlan(dir)
	if p.Current != "" || p.Trial != nil || !p.failed("r1") {
		t.Errorf("plan %+v", p)
	}
	if _, err := os.Stat(filepath.Join(dir, versionDir, "1.2.0")); !os.IsNotExist(err) {
		t.Errorf("failed version kept: %v", err)
	}
}

// A new version that runs but never gets a heartbeat accepted is stopped after TrialTime.
func TestLauncherReturnsWithoutConfirmation(t *testing.T) {
	dir := t.TempDir()
	installed := filepath.Join(dir, "installed")
	writeFile(t, installed, "old")
	writeFile(t, ProgramPath(dir, installed, "1.2.0"), "new")
	data, _ := json.Marshal(Ready{ReleaseID: "r2", Version: "1.2.0"})
	writeFile(t, filepath.Join(dir, readyFile), string(data))

	var mu sync.Mutex
	now := time.Date(2026, 12, 27, 10, 0, 0, 0, time.UTC)
	clock := func() time.Time { mu.Lock(); defer mu.Unlock(); return now }
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	var trial *fakeProcess
	l := &Launcher{Dir: dir, Installed: installed, Version: "1.1.0", Log: quiet(), Poll: time.Millisecond, Now: clock,
		Pause: func(context.Context, time.Duration) bool { return ctx.Err() == nil },
		Start: func(program string, _ []string) (Process, error) {
			p := &fakeProcess{code: make(chan int, 1)}
			if program == installed {
				cancel()
				p.code <- 0
				return p, nil
			}
			trial = p
			mu.Lock()
			now = now.Add(TrialTime + time.Second)
			mu.Unlock()
			return p, nil
		}}
	l.Run(ctx)
	if trial == nil || !trial.stopped {
		t.Fatal("the trial was not stopped")
	}
	var o Outcome
	_ = json.Unmarshal([]byte(readFile(t, filepath.Join(dir, outcomeFile))), &o)
	if o.Result != "rolled_back" || o.Reason != "no_heartbeat" {
		t.Errorf("outcome %+v", o)
	}
}

// A confirmed trial makes the new version current; the next start runs it, and old versions beyond two are removed.
func TestLauncherKeepsConfirmedVersion(t *testing.T) {
	dir := t.TempDir()
	installed := filepath.Join(dir, "installed")
	writeFile(t, installed, "old")
	writeFile(t, ProgramPath(dir, installed, "1.0.0"), "very old")
	writeFile(t, ProgramPath(dir, installed, "1.1.0"), "previous")
	writeFile(t, ProgramPath(dir, installed, "1.2.0"), "new")
	if err := SavePlan(dir, Plan{Current: "1.1.0", Previous: "1.0.0"}); err != nil {
		t.Fatal(err)
	}
	data, _ := json.Marshal(Ready{ReleaseID: "r3", Version: "1.2.0"})
	writeFile(t, filepath.Join(dir, readyFile), string(data))

	rec := &launchRecord{}
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	l := &Launcher{Dir: dir, Installed: installed, Version: "0.9.0", Log: quiet(), Poll: time.Millisecond,
		Pause: func(context.Context, time.Duration) bool { return ctx.Err() == nil },
		Start: func(program string, _ []string) (Process, error) {
			rec.add(program)
			p := &fakeProcess{code: make(chan int, 1)}
			if len(rec.list()) == 1 {
				writeFile(t, filepath.Join(dir, confirmedFile), "1.2.0")
				go func() {
					for {
						if pl, _ := LoadPlan(dir); pl.Trial == nil {
							p.code <- 0
							return
						}
						time.Sleep(time.Millisecond)
					}
				}()
				return p, nil
			}
			cancel()
			p.code <- 0
			return p, nil
		}}
	l.Run(ctx)
	got := rec.list()
	newProgram := ProgramPath(dir, installed, "1.2.0")
	if len(got) != 2 || got[0] != newProgram || got[1] != newProgram {
		t.Fatalf("programs started: %v", got)
	}
	p, _ := LoadPlan(dir)
	if p.Current != "1.2.0" || p.Previous != "1.1.0" || p.Trial != nil {
		t.Errorf("plan %+v", p)
	}
	if _, err := os.Stat(filepath.Join(dir, versionDir, "1.0.0")); !os.IsNotExist(err) {
		t.Errorf("third version kept: %v", err)
	}
}

// A newer version installed with the package wins over a self-updated older one (D-178 MSI path).
func TestLauncherPrefersNewerInstalledProgram(t *testing.T) {
	dir := t.TempDir()
	installed := filepath.Join(dir, "installed")
	writeFile(t, installed, "msi")
	writeFile(t, ProgramPath(dir, installed, "1.2.0"), "self-updated")
	_ = SavePlan(dir, Plan{Current: "1.2.0"})
	ctx, cancel := context.WithCancel(context.Background())
	var started string
	l := &Launcher{Dir: dir, Installed: installed, Version: "1.3.0", Log: quiet(),
		Start: func(program string, _ []string) (Process, error) {
			started = program
			cancel()
			p := &fakeProcess{code: make(chan int, 1)}
			p.code <- 0
			return p, nil
		}}
	l.Run(ctx)
	if started != installed {
		t.Errorf("started %s", started)
	}
}

type fakeServer struct {
	signed  Signed
	program []byte
	mu      sync.Mutex
	results []Result
}

func (s *fakeServer) ReleaseDescription(context.Context, string) (Signed, error) {
	return s.signed, nil
}
func (s *fakeServer) ReleasePackage(_ context.Context, _ string, w io.Writer, limit int64) error {
	_, err := io.Copy(w, io.LimitReader(bytes.NewReader(s.program), limit))
	return err
}
func (s *fakeServer) SendUpdateResult(_ context.Context, _ string, r Result) error {
	s.mu.Lock()
	s.results = append(s.results, r)
	s.mu.Unlock()
	return nil
}

func (s *fakeServer) last() []Result {
	s.mu.Lock()
	defer s.mu.Unlock()
	return append([]Result(nil), s.results...)
}

func TestInstallerStoresVerifiedProgramAndRestarts(t *testing.T) {
	k, primary, _ := keys(t)
	program := []byte("the new agent program")
	srv := &fakeServer{signed: signDesc(t, primary, KeyPrimary, desc("1.2.0", program)), program: program}
	dir := t.TempDir()
	restarted := make(chan struct{})
	i := &Installer{Dir: dir, Version: "1.1.0", OS: "windows", Arch: "amd64", Keys: k, Server: srv, Log: quiet(),
		Launched: true, Restart: func() { close(restarted) }}
	i.Offer(context.Background(), "r1", "1.2.0")
	select {
	case <-restarted:
	case <-time.After(5 * time.Second):
		t.Fatal("no restart")
	}
	if got := readFile(t, filepath.Join(dir, versionDir, "1.2.0", ProgramName())); got != string(program) {
		t.Errorf("stored %q", got)
	}
	var r Ready
	_ = json.Unmarshal([]byte(readFile(t, filepath.Join(dir, readyFile))), &r)
	if r.ReleaseID != "r1" || r.Version != "1.2.0" {
		t.Errorf("ready %+v", r)
	}
	if res := srv.last(); len(res) != 1 || res[0].Result != "installing" {
		t.Errorf("results %+v", res)
	}
}

func TestInstallerRefusesChangedFile(t *testing.T) {
	k, primary, _ := keys(t)
	program := []byte("the new agent program")
	srv := &fakeServer{signed: signDesc(t, primary, KeyPrimary, desc("1.2.0", program)),
		program: []byte("the bad agent program")}
	dir := t.TempDir()
	i := &Installer{Dir: dir, Version: "1.1.0", OS: "windows", Arch: "amd64", Keys: k, Server: srv, Log: quiet(),
		Launched: true, Restart: func() { t.Error("restart after a refused file") }}
	if i.install(context.Background(), "r1") {
		t.Fatal("changed file accepted")
	}
	if res := srv.last(); len(res) != 1 || res[0].Result != "refused" || res[0].Reason != "checksum" {
		t.Errorf("results %+v", res)
	}
	if _, err := os.Stat(filepath.Join(dir, versionDir, "1.2.0")); !os.IsNotExist(err) {
		t.Errorf("refused file kept: %v", err)
	}
	if _, err := os.Stat(filepath.Join(dir, readyFile)); !os.IsNotExist(err) {
		t.Error("refused file handed to the launcher")
	}
}

func TestInstallerIgnoresOfferWithoutLauncher(t *testing.T) {
	srv := &fakeServer{}
	i := &Installer{Dir: t.TempDir(), Version: "1.1.0", Server: srv, Log: quiet()}
	i.Offer(context.Background(), "r1", "1.2.0")
	time.Sleep(10 * time.Millisecond)
	if len(srv.last()) != 0 {
		t.Error("worker without launcher acted on the offer")
	}
}

// The new version on trial confirms after an accepted heartbeat and reports it; the launcher's return is reported
// by the earlier version the same way.
func TestInstallerConfirmsTrialAndReports(t *testing.T) {
	dir := t.TempDir()
	_ = SavePlan(dir, Plan{Current: "1.2.0", Trial: &Trial{ReleaseID: "r1", Version: "1.2.0", Started: time.Now()}})
	srv := &fakeServer{}
	i := &Installer{Dir: dir, Version: "1.2.0", Server: srv, Log: quiet()}
	if !i.Trial() {
		t.Fatal("not on trial")
	}
	i.Accepted(context.Background())
	if i.Trial() {
		t.Error("still on trial after the accepted heartbeat")
	}
	if readFile(t, filepath.Join(dir, confirmedFile)) != "1.2.0" {
		t.Error("no confirmation for the launcher")
	}
	if res := srv.last(); len(res) != 1 || res[0].Result != "confirmed" {
		t.Errorf("results %+v", res)
	}
	if _, err := os.Stat(filepath.Join(dir, outcomeFile)); !os.IsNotExist(err) {
		t.Error("reported outcome kept")
	}
}

func TestWorkerLock(t *testing.T) {
	dir := t.TempDir()
	f, err := Lock(context.Background(), dir, time.Second)
	if err != nil {
		t.Fatal(err)
	}
	defer f.Close()
	if _, ok, err := lock(dir); err != nil || ok {
		t.Errorf("second lock: ok=%v err=%v", ok, err)
	}
}

func TestHalfWrittenFilesAreNotBackedUp(t *testing.T) {
	for name, want := range map[string]bool{
		"state.json": true, "rules.json": true,
		"state.json.new": false, "settings.json.tmp": false, "tasks.json": false, planFile: false,
	} {
		if got := kept(name); got != want {
			t.Errorf("kept(%q) = %v, want %v", name, got, want)
		}
	}
}
