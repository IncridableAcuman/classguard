package tasks

import (
	"context"
	"errors"
	"io"
	"log/slog"
	"net"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/rules"
)

type fakeSource struct {
	tasks   []client.Task
	err     error
	results map[string][]client.TaskResult
	refuse  error
	// unsigned leaves the tasks without the server's signature (D-256); otherwise each is signed with testKey.
	unsigned bool
}

func (f *fakeSource) Tasks(context.Context) ([]client.Task, error) {
	if f.unsigned {
		return f.tasks, f.err
	}
	out := make([]client.Task, len(f.tasks))
	for i, t := range f.tasks {
		if t.Signed == nil {
			t.Signed = sign(t, testDevice, time.Now().Add(15*time.Minute))
		}
		out[i] = t
	}
	return out, f.err
}

func (f *fakeSource) SendTaskResult(_ context.Context, id string, r client.TaskResult) error {
	if f.refuse != nil {
		return f.refuse
	}
	if f.results == nil {
		f.results = map[string][]client.TaskResult{}
	}
	f.results[id] = append(f.results[id], r)
	return nil
}

type fakeRunner struct {
	runs []string
	out  string
	err  error
}

func (f *fakeRunner) Run(_ context.Context, kind, command string) (string, error) {
	f.runs = append(f.runs, kind+":"+command)
	return f.out, f.err
}

func loop(t *testing.T, s Source, r Runner) *Loop {
	return &Loop{Source: s, Runner: r, Dir: t.TempDir(), Log: slog.New(slog.NewTextHandler(io.Discard, nil)),
		Now: time.Now, Device: testDevice, Keys: func() (rules.Keys, error) { return rules.Single(testPublic), nil }}
}

func TestEachTaskRunsOnceAndItsResultIsReported(t *testing.T) {
	src := &fakeSource{tasks: []client.Task{{ID: "a", Kind: "command", Command: "disk_space", ExpiresInSeconds: 60}}}
	run := &fakeRunner{out: "C: 10 GB"}
	l := loop(t, src, run)
	for range 3 {
		if err := l.Once(context.Background()); err != nil {
			t.Fatal(err)
		}
	}
	if len(run.runs) != 1 || run.runs[0] != "command:disk_space" {
		t.Fatalf("runs %v", run.runs)
	}
	if got := src.results["a"]; len(got) != 1 || got[0].Result != "succeeded" || got[0].Output != "C: 10 GB" {
		t.Fatalf("results %+v", got)
	}
	// A new loop on the same directory (an agent restart) does not run it again.
	l2 := &Loop{Source: src, Runner: run, Dir: l.Dir, Log: l.Log, Now: time.Now}
	_ = l2.Once(context.Background())
	if len(run.runs) != 1 {
		t.Fatalf("ran again after a restart: %v", run.runs)
	}
}

func TestUnknownKindsAndCommandsOutsideTheCatalogAreRefusedWithoutRunning(t *testing.T) {
	src := &fakeSource{tasks: []client.Task{
		{ID: "1", Kind: "script", ExpiresInSeconds: 60},
		{ID: "2", Kind: "command", Command: "cmd /c del", ExpiresInSeconds: 60},
		{ID: "3", Kind: "command", ExpiresInSeconds: 60},
		{ID: "4", Kind: "lock", Command: "disk_space", ExpiresInSeconds: 60},
		{ID: "5", Kind: "lock", ExpiresInSeconds: 0},
	}}
	run := &fakeRunner{}
	l := loop(t, src, run)
	_ = l.Once(context.Background())
	if len(run.runs) != 0 {
		t.Fatalf("ran %v", run.runs)
	}
	for _, id := range []string{"1", "2", "3", "4", "5"} {
		if r := src.results[id]; len(r) != 1 || r[0].Result != "failed" || !strings.HasPrefix(r[0].Message, "refused") {
			t.Fatalf("task %s: %+v", id, r)
		}
	}
}

func TestFailureOutputOnlyForDiagnosticsAndUnsentResultsAreSentLater(t *testing.T) {
	src := &fakeSource{tasks: []client.Task{{ID: "l", Kind: "lock", ExpiresInSeconds: 60}},
		refuse: errors.New("network down")}
	run := &fakeRunner{out: "secret", err: errors.New("no session")}
	l := loop(t, src, run)
	_ = l.Once(context.Background())
	if len(src.results) != 0 {
		t.Fatal("reported despite the refusal")
	}
	src.refuse = nil
	src.tasks = nil
	_ = l.Once(context.Background())
	r := src.results["l"]
	if len(r) != 1 || r[0].Result != "failed" || r[0].Message != "no session" || r[0].Output != "" {
		t.Fatalf("results %+v", r)
	}
	if len(run.runs) != 1 {
		t.Fatalf("runs %v", run.runs)
	}
	// 404 from the server (task cancelled or expired) ends the reporting too.
	src.tasks = []client.Task{{ID: "m", Kind: "lock", ExpiresInSeconds: 60}}
	src.refuse = &client.Error{Status: 404, Code: "not_found"}
	_ = l.Once(context.Background())
	src.refuse = nil
	_ = l.Once(context.Background())
	if len(src.results["m"]) != 0 {
		t.Fatal("sent again after 404")
	}
}

func TestAnInterruptedTaskIsReportedNotRunAgain(t *testing.T) {
	dir := t.TempDir()
	data := `{"x":{"result":{"result":"failed","message":"interrupted before a result"},"reported":false,"at":"` +
		time.Now().Format(time.RFC3339) + `"}}`
	if err := os.WriteFile(filepath.Join(dir, journal), []byte(data), 0o600); err != nil {
		t.Fatal(err)
	}
	src := &fakeSource{tasks: []client.Task{{ID: "x", Kind: "restart", ExpiresInSeconds: 60}}}
	run := &fakeRunner{}
	l := &Loop{Source: src, Runner: run, Dir: dir, Log: slog.New(slog.NewTextHandler(io.Discard, nil)), Now: time.Now}
	_ = l.Once(context.Background())
	if len(run.runs) != 0 || len(src.results["x"]) != 1 || src.results["x"][0].Message != "interrupted before a result" {
		t.Fatalf("runs %v results %+v", run.runs, src.results)
	}
}

func TestCutKeepsWholeCharacters(t *testing.T) {
	if got := cut("abcé", 4); got != "abc" {
		t.Fatalf("%q", got)
	}
	if got := cut("ab", 4); got != "ab" {
		t.Fatalf("%q", got)
	}
}

func TestConnectionCheckReachesALocalServer(t *testing.T) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer ln.Close()
	s := &System{Server: "localhost", Address: ln.Addr().String(), Version: "test"}
	out, err := s.Run(context.Background(), "command", "server_connection")
	if err != nil || !strings.Contains(out, "connected from") {
		t.Fatalf("%v %s", err, out)
	}
	ln.Close()
	out, err = s.Run(context.Background(), "command", "server_connection")
	if err == nil || !strings.Contains(out, "failed") {
		t.Fatalf("closed port reached: %s", out)
	}
	diag, _ := s.Run(context.Background(), "diagnose", "")
	for _, want := range []string{"Computer:", "Agent: test", "Network interfaces:", "Server:", "Disks:"} {
		if !strings.Contains(diag, want) {
			t.Fatalf("diagnose lacks %q:\n%s", want, diag)
		}
	}
}

func TestPowerUsesTheFixedProgramWithTheWarning(t *testing.T) {
	var got []string
	s := &System{run: func(_ context.Context, program string, args ...string) (string, error) {
		got = append([]string{program}, args...)
		return "", nil
	}}
	if _, err := s.Run(context.Background(), "restart", ""); err != nil {
		t.Skip("no shutdown program on this system:", err)
	}
	joined := strings.Join(got, " ")
	if !strings.Contains(joined, Warning) || !strings.Contains(joined, "shutdown") {
		t.Fatalf("%v", got)
	}
}
