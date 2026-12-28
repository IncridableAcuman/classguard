package connect

import (
	"bytes"
	"context"
	"errors"
	"io"
	"os"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/screen"
)

func TestPendingRoundTrip(t *testing.T) {
	dir := t.TempDir()
	if _, err := LoadPending(dir); !errors.Is(err, os.ErrNotExist) {
		t.Fatalf("empty dir: %v", err)
	}
	want := Pending{EnrollArgs: []string{"-server", "agent.school.uz", "-ca", `C:\x\server-ca.pem`}}
	if err := SavePending(dir, want); err != nil {
		t.Fatal(err)
	}
	got, err := LoadPending(dir)
	if err != nil || strings.Join(got.EnrollArgs, " ") != strings.Join(want.EnrollArgs, " ") {
		t.Fatalf("got %v %v", got, err)
	}
	if err := RemovePending(dir); err != nil {
		t.Fatal(err)
	}
	if err := RemovePending(dir); err != nil {
		t.Fatalf("second remove: %v", err)
	}
}

func TestServeAnswersUntilAccepted(t *testing.T) {
	var tried []string
	w := &Waiter{Enroll: func(_ context.Context, code string) error {
		tried = append(tried, code)
		if code == "GOOD" {
			return nil
		}
		return &client.Error{Status: 401, Code: "credential_refused"}
	}}
	var in bytes.Buffer
	ok, err := w.Serve(context.Background(), strings.NewReader("code BAD\ncode  GOOD \n"), &in)
	if !ok || err != nil {
		t.Fatalf("ok=%v err=%v", ok, err)
	}
	if strings.Join(tried, ",") != "BAD,GOOD" {
		t.Fatalf("tried %v", tried)
	}
	lines := strings.Split(strings.TrimSpace(in.String()), "\n")
	if len(lines) != 2 || !strings.HasPrefix(lines[0], "error Kod qabul qilinmadi") || lines[1] != "ok" {
		t.Fatalf("answers %q", in.String())
	}
}

func TestServeCancel(t *testing.T) {
	w := &Waiter{Enroll: func(context.Context, string) error { t.Fatal("no enroll"); return nil }}
	ok, err := w.Serve(context.Background(), strings.NewReader("cancel\n"), io.Discard)
	if ok || err != nil {
		t.Fatalf("ok=%v err=%v", ok, err)
	}
}

func TestMessages(t *testing.T) {
	cases := map[error]string{
		ErrBadForm:                       "32 ta",
		&client.Error{Status: 404}:       "qabul qilinmadi",
		&client.Error{Status: 429}:       "band",
		errors.New("dial tcp: no route"): "bog'lanib bo'lmadi",
	}
	for err, want := range cases {
		if got := Message(err); !strings.Contains(got, want) {
			t.Errorf("%v: %q", err, got)
		}
	}
}

// pipeHelper is a window that types the given lines and records the answers.
func pipeHelper(lines string, answers *bytes.Buffer) *screen.Helper {
	return &screen.Helper{Out: strings.NewReader(lines), In: nopCloser{answers}, Close: func() {}}
}

type nopCloser struct{ io.Writer }

func (nopCloser) Close() error { return nil }

func TestWaitRetriesUntilACodeIsAccepted(t *testing.T) {
	var launches atomic.Int32
	var answers bytes.Buffer
	w := &Waiter{
		Launch: func(context.Context) (*screen.Helper, error) {
			switch launches.Add(1) {
			case 1:
				return nil, screen.ErrNobody
			case 2:
				return pipeHelper("cancel\n", &answers), nil
			default:
				return pipeHelper("code GOOD\n", &answers), nil
			}
		},
		Enroll: func(context.Context, string) error { return nil },
		Retry:  time.Millisecond,
	}
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	if !w.Wait(ctx) {
		t.Fatal("not enrolled")
	}
	if launches.Load() != 3 || answers.String() != "ok\n" {
		t.Fatalf("launches %d answers %q", launches.Load(), answers.String())
	}
}

func TestWaitWithoutWindowWatchesEnrolled(t *testing.T) {
	var checks atomic.Int32
	w := &Waiter{Enrolled: func() bool { return checks.Add(1) >= 3 }, Poll: time.Millisecond}
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	if !w.Wait(ctx) {
		t.Fatal("not enrolled")
	}
}

func TestWaitEndsWithContext(t *testing.T) {
	w := &Waiter{Enrolled: func() bool { return false }, Poll: time.Hour}
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	if w.Wait(ctx) {
		t.Fatal("enrolled")
	}
}
