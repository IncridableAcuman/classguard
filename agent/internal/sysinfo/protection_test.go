package sysinfo

import (
	"context"
	"errors"
	"testing"
	"time"
)

func TestAllTrueIsOnOnlyWhenEveryProfileSaysTrue(t *testing.T) {
	for out, want := range map[string]string{"True\r\nTrue\r\nTrue\r\n": "on", "True\nFalse\nTrue": "off",
		"": "", "True\nYoqilgan": ""} {
		if got := allTrue(out); got != want {
			t.Errorf("%q: %q, want %q", out, got, want)
		}
	}
}

func TestUpdatesAreSearchedAtMostEveryTwentyHours(t *testing.T) {
	now := time.Date(2026, 12, 27, 8, 0, 0, 0, time.UTC)
	searches := 0
	p := &Protector{Now: func() time.Time { return now }, run: func(_ context.Context, program string, args ...string) (string, error) {
		if isUpdateSearch(program, args) {
			searches++
			if program == "apt-get" {
				return "Inst a\nInst b\nConf a\nInst c\nInst d\n", nil
			}
			return "4\n", nil
		}
		return "", errors.New("not here")
	}}
	first := p.Collect(context.Background())
	if searches == 0 {
		t.Skip("no update tool on this computer: " + first.Unknown["updates"])
	}
	now = now.Add(19 * time.Hour)
	second := p.Collect(context.Background())
	now = now.Add(time.Hour)
	p.Collect(context.Background())
	if first.UpdatesMissing == nil || *first.UpdatesMissing != 4 || !second.UpdatesCheckedAt.Equal(first.UpdatesCheckedAt) {
		t.Fatalf("first %+v second %+v", first, second)
	}
	if searches != 2 {
		t.Fatalf("%d searches, want 2", searches)
	}
}

func TestAPartThatCannotBeReadIsUnknownWithAReasonNeverOn(t *testing.T) {
	p := &Protector{run: func(context.Context, string, ...string) (string, error) { return "", errors.New("no") }}
	got := p.Collect(context.Background())
	if got.DiskEncryption != "" || got.Firewall != "" || got.ScreenLock != "" || got.UpdatesMissing != nil {
		t.Fatalf("%+v", got)
	}
	for _, part := range []string{"diskEncryption", "firewall", "screenLock", "updates"} {
		if got.Unknown[part] == "" {
			t.Errorf("no reason for %s: %v", part, got.Unknown)
		}
	}
}
