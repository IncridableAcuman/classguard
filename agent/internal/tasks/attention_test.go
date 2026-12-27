package tasks

import (
	"context"
	"strings"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
)

type fakeLocker struct{ calls []string }

func (f *fakeLocker) Lock(minutes int, message string) (string, error) {
	f.calls = append(f.calls, "lock:"+message+":"+time.Duration(minutes).String())
	return "screen locked", nil
}

func (f *fakeLocker) Unlock() (string, error) {
	f.calls = append(f.calls, "unlock")
	return "screen unlocked", nil
}

func signedDoc(task client.Task, extra map[string]any) *client.SignedTask {
	exp := time.Now().Add(15 * time.Minute)
	doc := map[string]any{"purpose": "device-task", "format": 1, "taskId": task.ID, "deviceId": testDevice,
		"kind": task.Kind, "command": nil, "issuedAt": exp.Add(-15 * time.Minute).UTC().Format(time.RFC3339),
		"expiresAt": exp.UTC().Format(time.RFC3339)}
	for k, v := range extra {
		doc[k] = v
	}
	return signWith(testPrivate, doc)
}

// D-280: wake and screen lock run only the signed values, never through the fixed-program runner.
func TestWakeAndScreenLockUseTheSignedValues(t *testing.T) {
	wake := client.Task{ID: "w1", Kind: "wake", ExpiresInSeconds: 600}
	wake.Signed = signedDoc(wake, map[string]any{"wake": map[string]any{"deviceId": "x",
		"macs": []string{"00:11:22:33:44:55"}, "addresses": []string{"10.0.0.7"}}})
	lock := client.Task{ID: "l1", Kind: "screen_lock", ExpiresInSeconds: 600}
	lock.Signed = signedDoc(lock, map[string]any{"lockMinutes": 30, "lockMessage": "Diqqat"})
	unlock := client.Task{ID: "u1", Kind: "screen_unlock", ExpiresInSeconds: 600}
	unlock.Signed = signedDoc(unlock, nil)
	empty := client.Task{ID: "w2", Kind: "wake", ExpiresInSeconds: 600}
	empty.Signed = signedDoc(empty, nil)
	src := &fakeSource{tasks: []client.Task{wake, lock, unlock, empty}}
	run := &fakeRunner{}
	l := loop(t, src, run)
	locker := &fakeLocker{}
	var woke []string
	l.Locker = locker
	l.Wake = func(macs, addresses []string) (string, error) {
		woke = append(woke, strings.Join(macs, ",")+"|"+strings.Join(addresses, ","))
		return "sent", nil
	}
	if err := l.Once(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(run.runs) != 0 {
		t.Fatalf("runner used: %v", run.runs)
	}
	if strings.Join(woke, ";") != "00:11:22:33:44:55|10.0.0.7" {
		t.Fatalf("woke %v", woke)
	}
	if strings.Join(locker.calls, ";") != "lock:Diqqat:30ns;unlock" {
		t.Fatalf("locker %v", locker.calls)
	}
	for id, want := range map[string]string{"w1": "succeeded", "l1": "succeeded", "u1": "succeeded", "w2": "failed"} {
		if got := src.results[id]; len(got) != 1 || got[0].Result != want {
			t.Fatalf("%s: %+v", id, got)
		}
	}
	if !strings.Contains(src.results["w2"][0].Message, "no computer to wake") {
		t.Fatalf("%+v", src.results["w2"])
	}
}

func TestScreenLockWithoutLockerFails(t *testing.T) {
	lock := client.Task{ID: "l1", Kind: "screen_lock", ExpiresInSeconds: 600}
	lock.Signed = signedDoc(lock, map[string]any{"lockMinutes": 5})
	src := &fakeSource{tasks: []client.Task{lock}}
	l := loop(t, src, &fakeRunner{})
	_ = l.Once(context.Background())
	if got := src.results["l1"]; len(got) != 1 || !strings.Contains(got[0].Message, "not supported") {
		t.Fatalf("%+v", got)
	}
}
