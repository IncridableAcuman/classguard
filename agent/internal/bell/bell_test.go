package bell

import (
	"context"
	"encoding/binary"
	"testing"
	"time"

	"uz.classguard/agent/internal/rules"
)

func TestRingsOnceAtEachTimeOnItsWeekday(t *testing.T) {
	doc := &rules.Document{Bell: &rules.Bell{Sound: "bell", Times: []rules.RingTime{
		{Weekday: 1, At: "08:30", Kind: "start"}, {Weekday: 1, At: "09:10", Kind: "warning"}}}}
	var played []int
	now := time.Date(2026, 12, 28, 8, 30, 5, 0, time.UTC) // a Monday
	l := &Loop{Current: func() *rules.Document { return doc }, Now: func() time.Time { return now },
		Play: func(_ context.Context, sound string, times int) error {
			if sound != "bell" {
				t.Fatalf("sound %q", sound)
			}
			played = append(played, times)
			return nil
		}}
	l.Check(context.Background())
	now = now.Add(20 * time.Second)
	l.Check(context.Background()) // the same minute rings once
	now = time.Date(2026, 12, 28, 9, 10, 0, 0, time.UTC)
	l.Check(context.Background())
	now = time.Date(2026, 12, 29, 8, 30, 0, 0, time.UTC) // Tuesday: nothing
	l.Check(context.Background())
	if len(played) != 2 || played[0] != 2 || played[1] != 1 {
		t.Fatalf("played %v", played)
	}
	doc.Bell = nil
	now = time.Date(2027, 1, 4, 8, 30, 0, 0, time.UTC)
	l.Check(context.Background())
	if len(played) != 2 {
		t.Fatalf("rang without a bell: %v", played)
	}
}

func TestWaveIsAValidWav(t *testing.T) {
	for _, s := range append(Sounds, "unknown") {
		w := Wave(s, 2)
		if string(w[:4]) != "RIFF" || string(w[8:12]) != "WAVE" {
			t.Fatalf("%s: no RIFF header", s)
		}
		if got := binary.LittleEndian.Uint32(w[40:44]); int(got) != len(w)-44 || got == 0 {
			t.Fatalf("%s: data size %d of %d", s, got, len(w))
		}
	}
	if len(Wave("beep", 2)) <= len(Wave("beep", 1)) {
		t.Fatal("two rings are not longer than one")
	}
}
