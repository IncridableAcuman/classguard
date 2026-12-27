package screen

import (
	"bufio"
	"bytes"
	"context"
	"encoding/binary"
	"errors"
	"image/jpeg"
	"io"
	"strings"
	"sync"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
)

type fakeServer struct {
	mu       sync.Mutex
	started  error
	answers  []string
	frames   [][]byte
	ends     []string
	frameErr func(n int) error
	ended    chan string
}

func (f *fakeServer) ScreenStart(context.Context, string) (string, int64, error) {
	return "IT", 3600, f.started
}

func (f *fakeServer) ScreenAnswer(_ context.Context, _ string, accepted bool, reason string) error {
	f.mu.Lock()
	defer f.mu.Unlock()
	if accepted {
		reason = "accepted"
	}
	f.answers = append(f.answers, reason)
	return nil
}

func (f *fakeServer) ScreenFrame(_ context.Context, _ string, jpeg []byte) error {
	f.mu.Lock()
	f.frames = append(f.frames, jpeg)
	n := len(f.frames)
	f.mu.Unlock()
	if f.frameErr != nil {
		return f.frameErr(n)
	}
	return nil
}

func (f *fakeServer) ScreenEnd(_ context.Context, _ string, reason string) error {
	f.mu.Lock()
	f.ends = append(f.ends, reason)
	f.mu.Unlock()
	if f.ended != nil {
		f.ended <- reason
	}
	return nil
}

// fakeHelper plays the helper: it reads the viewer line, writes the given answer, and then whatever the test sends.
type fakeHelper struct {
	viewer chan string
	out    *io.PipeWriter
	closed chan struct{}
}

func launcher(answer string) (func(context.Context) (*Helper, error), *fakeHelper) {
	f := &fakeHelper{viewer: make(chan string, 1), closed: make(chan struct{})}
	return func(context.Context) (*Helper, error) {
		outR, outW := io.Pipe()
		inR, inW := io.Pipe()
		f.out = outW
		go func() {
			line, _ := bufio.NewReader(inR).ReadString('\n')
			f.viewer <- strings.TrimSpace(line)
			if answer != "" {
				_, _ = outW.Write([]byte(answer + "\n"))
			}
		}()
		var once sync.Once
		return &Helper{Out: outR, In: inW, Close: func() {
			once.Do(func() { close(f.closed); outW.Close(); inW.Close() })
		}}, nil
	}, f
}

func frame(b []byte) []byte {
	var n [4]byte
	binary.BigEndian.PutUint32(n[:], uint32(len(b)))
	return append(n[:], b...)
}

func TestAnAcceptedSessionStreamsUntilThePersonStopsIt(t *testing.T) {
	s := &fakeServer{ended: make(chan string, 1)}
	launch, h := launcher("accepted")
	r := &Runner{Server: s, Launch: launch}
	text, err := r.Run(context.Background(), "s-1", "Aziza Karimova")
	if err != nil || !strings.Contains(text, "Aziza Karimova") {
		t.Fatalf("text %q err %v", text, err)
	}
	if v := <-h.viewer; v != `"Aziza Karimova"` {
		t.Fatalf("viewer line %q", v)
	}
	if _, err := r.Run(context.Background(), "s-2", "X"); err == nil {
		t.Fatal("a second session must wait")
	}
	_, _ = h.out.Write(frame([]byte{0xff, 0xd8, 1}))
	_, _ = h.out.Write([]byte{0, 0, 0, 0})
	if reason := <-s.ended; reason != "user" {
		t.Fatalf("end %q", reason)
	}
	<-h.closed
	if len(s.answers) != 1 || s.answers[0] != "accepted" || len(s.frames) < 1 {
		t.Fatalf("answers %v frames %d", s.answers, len(s.frames))
	}
	// The runner is free again.
	time.Sleep(10 * time.Millisecond)
	if r.busy.Load() {
		t.Fatal("still busy")
	}
}

func TestTheServerEndingTheSessionClosesTheHelper(t *testing.T) {
	s := &fakeServer{frameErr: func(n int) error {
		if n >= 2 {
			return client.ErrScreenEnded
		}
		return nil
	}}
	launch, h := launcher("accepted")
	r := &Runner{Server: s, Launch: launch}
	if _, err := r.Run(context.Background(), "s-1", "IT"); err != nil {
		t.Fatal(err)
	}
	go func() {
		for i := 0; i < 5; i++ {
			if _, err := h.out.Write(frame([]byte{0xff, 0xd8, byte(i)})); err != nil {
				return
			}
		}
	}()
	select {
	case <-h.closed:
	case <-time.After(2 * time.Second):
		t.Fatal("helper not closed")
	}
	if len(s.ends) != 0 {
		t.Fatalf("the server ended it; no end report expected, got %v", s.ends)
	}
}

func TestRefusalsAndUnsupportedSystemsAreReported(t *testing.T) {
	for answer, reason := range map[string]string{"refused": "refused", "no_answer": "no_answer", "garbage": "failed"} {
		s := &fakeServer{}
		launch, h := launcher(answer)
		r := &Runner{Server: s, Launch: launch}
		if _, err := r.Run(context.Background(), "s", "IT"); err == nil {
			t.Fatalf("%s: no error", answer)
		}
		<-h.closed
		if len(s.answers) != 1 || s.answers[0] != reason {
			t.Fatalf("%s: answers %v", answer, s.answers)
		}
	}
	s := &fakeServer{}
	if _, err := (&Runner{Server: s}).Run(context.Background(), "s", "IT"); err == nil || s.answers[0] != "not_supported" {
		t.Fatalf("err %v answers %v", err, s.answers)
	}
	s = &fakeServer{}
	nobody := func(context.Context) (*Helper, error) { return nil, ErrNobody }
	if _, err := (&Runner{Server: s, Launch: nobody}).Run(context.Background(), "s", "IT"); err == nil || s.answers[0] != "no_answer" {
		t.Fatalf("err %v answers %v", err, s.answers)
	}
	// A session that ended before the question is never shown.
	s = &fakeServer{started: client.ErrScreenEnded}
	launched := false
	never := func(context.Context) (*Helper, error) { launched = true; return nil, errors.New("x") }
	if _, err := (&Runner{Server: s, Launch: never}).Run(context.Background(), "s", "IT"); err == nil || launched {
		t.Fatalf("err %v launched %v", err, launched)
	}
}

func TestPicturesAreScaledToTheMaximumWidth(t *testing.T) {
	w, h := 2560, 1440
	bgra := make([]byte, w*h*4)
	for i := 0; i < len(bgra); i += 4 {
		bgra[i], bgra[i+1], bgra[i+2] = 255, 0, 0 // blue in BGRA
	}
	out, err := encode(bgra, w, h)
	if err != nil {
		t.Fatal(err)
	}
	img, err := jpeg.Decode(bytes.NewReader(out))
	if err != nil {
		t.Fatal(err)
	}
	if b := img.Bounds(); b.Dx() != MaxWidth || b.Dy() != 720 {
		t.Fatalf("size %v", b)
	}
	r, g, b, _ := img.At(10, 10).RGBA()
	if b>>8 < 200 || r>>8 > 50 || g>>8 > 50 {
		t.Fatalf("colour %d %d %d", r>>8, g>>8, b>>8)
	}
}
