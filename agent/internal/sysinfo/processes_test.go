package sysinfo

import (
	"testing"
	"time"
)

func TestTopProgramsAreTheBusiestByProcessorAndByMemory(t *testing.T) {
	before := map[string]ProcUse{"chrome.exe": {CPU: 10 * time.Second}, "game.exe": {CPU: 100 * time.Second}}
	now := map[string]ProcUse{
		"chrome.exe": {CPU: 70 * time.Second, Memory: 3 << 30},  // 60 s of 300 s on 4 processors: 5 %
		"game.exe":   {CPU: 700 * time.Second, Memory: 1 << 30}, // 600 s: 50 %
		"new.exe":    {CPU: 30 * time.Second, Memory: 1 << 20},  // started in the period: 2.5 %
	}
	for i := 0; i < 10; i++ {
		now[string(rune('a'+i))+".exe"] = ProcUse{Memory: uint64(i) << 20}
	}
	top := TopPrograms(before, now, 300*time.Second, 4)
	if len(top) > MaxBusyPrograms || top[0].Name != "game.exe" || top[0].CPU != 50 || top[1].Name != "chrome.exe" ||
		top[1].CPU != 5 || top[2].Name != "new.exe" || top[2].CPU != 2.5 {
		t.Fatalf("%+v", top)
	}
	if TopPrograms(nil, nil, time.Minute, 4) != nil {
		t.Fatal("no programs expected")
	}
	if programName(`C:\Program Files\App\app.exe`) != "app.exe" || programName("bad\x01name") != "badname" {
		t.Fatal("names")
	}
}
