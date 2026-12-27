// Package bell is the Smart Bell of the AI Smart Classroom (D-275): on a computer the administrator chose, the signed
// rules carry the ring times of its room's lessons, and the agent plays the bell sound at each of them in the rules'
// time zone. Nothing is sent back.
package bell

import (
	"bytes"
	"context"
	"encoding/binary"
	"fmt"
	"log/slog"
	"math"
	"time"

	"uz.classguard/agent/internal/rules"
)

// Sounds the server may name; any other is played as "chime".
var Sounds = []string{"chime", "bell", "beep"}

// Loop rings at the times of the current rules.
type Loop struct {
	Current func() *rules.Document
	// Play plays a sound the given number of times; nil on systems without a way to play one.
	Play func(ctx context.Context, sound string, times int) error
	Log  *slog.Logger
	Now  func() time.Time

	last string
}

// Run checks the clock every 10 seconds until ctx ends.
func (l *Loop) Run(ctx context.Context) {
	if l.Play == nil {
		return
	}
	t := time.NewTicker(10 * time.Second)
	defer t.Stop()
	for {
		l.Check(ctx)
		select {
		case <-ctx.Done():
			return
		case <-t.C:
		}
	}
}

// Check rings once if this minute is a ring time not rung yet.
func (l *Loop) Check(ctx context.Context) {
	now := time.Now
	if l.Now != nil {
		now = l.Now
	}
	d := l.Current()
	if d == nil || d.Bell == nil {
		return
	}
	local := d.Local(now())
	weekday := int(local.Weekday())
	if weekday == 0 {
		weekday = 7
	}
	at := local.Format("15:04")
	key := fmt.Sprintf("%s %d %s", local.Format("2006-01-02"), weekday, at)
	if key == l.last {
		return
	}
	for _, r := range d.Bell.Times {
		if r.Weekday != weekday || r.At != at {
			continue
		}
		l.last = key
		times := 2
		if r.Kind == "warning" {
			times = 1
		}
		if err := l.Play(ctx, d.Bell.Sound, times); err != nil && l.Log != nil {
			l.Log.Warn("bell not played", "error", err)
		} else if l.Log != nil {
			l.Log.Info("bell rung", "kind", r.Kind, "at", at)
		}
		return
	}
}

// Wave is the sound as a 16-bit mono WAV at 22050 Hz, made here so no sound file is shipped.
func Wave(sound string, times int) []byte {
	const rate = 22050
	type tone struct {
		hz, seconds, decay float64
	}
	var pattern []tone
	switch sound {
	case "bell":
		pattern = []tone{{880, 1.2, 3}, {0, 0.15, 0}}
	case "beep":
		pattern = []tone{{1000, 0.18, 0}, {0, 0.12, 0}, {1000, 0.18, 0}, {0, 0.12, 0}, {1000, 0.18, 0}, {0, 0.3, 0}}
	default:
		pattern = []tone{{784, 0.45, 2.5}, {659, 0.45, 2.5}, {523, 0.8, 2}, {0, 0.25, 0}}
	}
	if times < 1 {
		times = 1
	}
	var samples []int16
	for n := 0; n < times; n++ {
		for _, t := range pattern {
			count := int(t.seconds * rate)
			for i := 0; i < count; i++ {
				if t.hz == 0 {
					samples = append(samples, 0)
					continue
				}
				x := float64(i) / rate
				env := 1.0
				if t.decay > 0 {
					env = math.Exp(-t.decay * x)
				}
				if i < 200 { // no click at the start
					env *= float64(i) / 200
				}
				if end := count - i; end < 200 {
					env *= float64(end) / 200
				}
				v := math.Sin(2*math.Pi*t.hz*x) + 0.3*math.Sin(2*math.Pi*2*t.hz*x)
				samples = append(samples, int16(v/1.3*env*0.6*math.MaxInt16))
			}
		}
	}
	var b bytes.Buffer
	data := len(samples) * 2
	b.WriteString("RIFF")
	_ = binary.Write(&b, binary.LittleEndian, uint32(36+data))
	b.WriteString("WAVEfmt ")
	for _, v := range []any{uint32(16), uint16(1), uint16(1), uint32(rate), uint32(rate * 2), uint16(2), uint16(16)} {
		_ = binary.Write(&b, binary.LittleEndian, v)
	}
	b.WriteString("data")
	_ = binary.Write(&b, binary.LittleEndian, uint32(data))
	_ = binary.Write(&b, binary.LittleEndian, samples)
	return b.Bytes()
}
