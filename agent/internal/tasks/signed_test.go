package tasks

import (
	"context"
	"crypto/ed25519"
	"encoding/base64"
	"encoding/json"
	"errors"
	"strings"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/rules"
)

const testDevice = "0b6e4c1a-6f43-4c0e-9d6b-1f2a3b4c5d6e"

var testPublic, testPrivate, _ = ed25519.GenerateKey(nil)

// sign writes the document as the server does (D-256) and signs it with testPrivate.
func sign(t client.Task, device string, expires time.Time) *client.SignedTask {
	return signWith(testPrivate, map[string]any{"purpose": "device-task", "format": 1, "taskId": t.ID,
		"deviceId": device, "kind": t.Kind, "command": nullable(t.Command),
		"issuedAt":  expires.Add(-15 * time.Minute).UTC().Format(time.RFC3339),
		"expiresAt": expires.UTC().Format(time.RFC3339)})
}

func signWith(key ed25519.PrivateKey, doc map[string]any) *client.SignedTask {
	data, _ := json.Marshal(doc)
	return &client.SignedTask{Document: base64.StdEncoding.EncodeToString(data),
		Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(key, data)),
		KeyID:     rules.KeyID(key.Public().(ed25519.PublicKey))}
}

func nullable(s string) any {
	if s == "" {
		return nil
	}
	return s
}

func refusedWith(t *testing.T, task client.Task, want string, change func(*Loop)) {
	t.Helper()
	src := &fakeSource{tasks: []client.Task{task}, unsigned: true}
	run := &fakeRunner{}
	l := loop(t, src, run)
	if change != nil {
		change(l)
	}
	if err := l.Once(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(run.runs) != 0 {
		t.Fatalf("ran %v", run.runs)
	}
	got := src.results[task.ID]
	if len(got) != 1 || got[0].Result != "failed" || !strings.Contains(got[0].Message, want) {
		t.Fatalf("result %+v, want failed with %q", got, want)
	}
}

func TestOnlyATaskSignedForThisComputerRuns(t *testing.T) {
	base := client.Task{ID: "t1", Kind: "lock", ExpiresInSeconds: 60}
	future := time.Now().Add(10 * time.Minute)

	refusedWith(t, base, "refused: not signed by the server", nil)

	other := base
	other.Signed = sign(base, "11111111-2222-3333-4444-555555555555", future)
	refusedWith(t, other, "signed for another computer", nil)

	swapped := base
	swapped.Signed = sign(client.Task{ID: "t2", Kind: "lock"}, testDevice, future)
	refusedWith(t, swapped, "signed for another task", nil)

	_, strangerKey, _ := ed25519.GenerateKey(nil)
	forged := base
	forged.Signed = signWith(strangerKey, map[string]any{"purpose": "device-task", "format": 1, "taskId": "t1",
		"deviceId": testDevice, "kind": "lock", "expiresAt": future.UTC().Format(time.RFC3339)})
	// The stranger's key id is unknown: it is checked against the current key and fails.
	refusedWith(t, forged, "signature does not verify", nil)

	tampered := base
	tampered.Signed = sign(base, testDevice, future)
	data, _ := base64.StdEncoding.DecodeString(tampered.Signed.Document)
	tampered.Signed.Document = base64.StdEncoding.EncodeToString([]byte(strings.Replace(string(data), `"lock"`,
		`"shutdown"`, 1)))
	refusedWith(t, tampered, "signature does not verify", nil)

	rulesDoc := base
	rulesDoc.Signed = signWith(testPrivate, map[string]any{"format": 1, "deviceId": testDevice, "checksum": "x"})
	refusedWith(t, rulesDoc, "not a signed task of a known format", nil)

	old := base
	old.Signed = sign(base, testDevice, time.Now().Add(-25*time.Hour))
	refusedWith(t, old, "refused: expired", nil)

	signed := base
	signed.Signed = sign(base, testDevice, future)
	refusedWith(t, signed, "no rules key", func(l *Loop) {
		l.Keys = func() (rules.Keys, error) { return rules.Keys{}, errors.New("no key") }
	})
	refusedWith(t, signed, "no rules key", func(l *Loop) { l.Keys = nil })
}

func TestTheSignedKindAndCommandAreRunNotTheOuterOnes(t *testing.T) {
	signedAs := client.Task{ID: "t3", Kind: "command", Command: "disk_space"}
	delivered := client.Task{ID: "t3", Kind: "shutdown", ExpiresInSeconds: 60,
		Signed: sign(signedAs, strings.ToUpper(testDevice), time.Now().Add(time.Minute))}
	src := &fakeSource{tasks: []client.Task{delivered}, unsigned: true}
	run := &fakeRunner{out: "C: 10 GB"}
	l := loop(t, src, run)
	if err := l.Once(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(run.runs) != 1 || run.runs[0] != "command:disk_space" {
		t.Fatalf("runs %v", run.runs)
	}
	if got := src.results["t3"]; len(got) != 1 || got[0].Result != "succeeded" || got[0].Output != "C: 10 GB" {
		t.Fatalf("result %+v", got)
	}
}

func TestATaskSignedByTheAnnouncedNextKeyRuns(t *testing.T) {
	nextPublic, nextPrivate, _ := ed25519.GenerateKey(nil)
	task := client.Task{ID: "t4", Kind: "command", Command: "agent_log", ExpiresInSeconds: 60}
	task.Signed = signWith(nextPrivate, map[string]any{"purpose": "device-task", "format": 1, "taskId": "t4",
		"deviceId": testDevice, "kind": "command", "command": "agent_log",
		"expiresAt": time.Now().Add(time.Minute).UTC().Format(time.RFC3339)})
	src := &fakeSource{tasks: []client.Task{task}, unsigned: true}
	run := &fakeRunner{}
	l := loop(t, src, run)
	l.Keys = func() (rules.Keys, error) { return rules.Keys{Current: testPublic, Next: nextPublic}, nil }
	if err := l.Once(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(run.runs) != 1 || run.runs[0] != "command:agent_log" {
		t.Fatalf("runs %v, results %+v", run.runs, src.results)
	}
}
