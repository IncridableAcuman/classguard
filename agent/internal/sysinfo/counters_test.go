package sysinfo

import (
	"strings"
	"testing"
)

func TestParseProcStat(t *testing.T) {
	busy, total, err := parseProcStat(strings.NewReader("cpu  100 10 50 800 40 5 5 0 7 0\ncpu0 1 1 1 1 1 1 1 1\n"))
	if err != nil || total != 1010 || busy != 170 {
		t.Fatalf("got %d %d %v", busy, total, err)
	}
	if _, _, err := parseProcStat(strings.NewReader("intr 1\n")); err == nil {
		t.Fatal("no cpu line accepted")
	}
}

func TestParseMeminfo(t *testing.T) {
	used, total, err := parseMeminfo(strings.NewReader("MemTotal:  8000 kB\nMemFree: 100 kB\nMemAvailable: 2000 kB\n"))
	if err != nil || total != 8000*1024 || used != 6000*1024 {
		t.Fatalf("got %d %d %v", used, total, err)
	}
	if _, _, err := parseMeminfo(strings.NewReader("MemTotal: 8000 kB\n")); err == nil {
		t.Fatal("missing MemAvailable accepted")
	}
}

func TestParseNetDevSkipsLoopback(t *testing.T) {
	data := `Inter-|   Receive                                                |  Transmit
 face |bytes    packets errs drop fifo frame compressed multicast|bytes    packets errs drop fifo colls carrier compressed
    lo: 5000      10    0    0    0     0          0         0     5000      10    0    0    0     0       0          0
  eth0: 1200      12    0    0    0     0          0         0      300       3    0    0    0     0       0          0
 wlan0:   34       1    0    0    0     0          0         0       66       1    0    0    0     0       0          0
`
	sent, received, err := parseNetDev(strings.NewReader(data))
	if err != nil || sent != 366 || received != 1234 {
		t.Fatalf("got %d %d %v", sent, received, err)
	}
}

func TestParseUptime(t *testing.T) {
	v, err := parseUptime(strings.NewReader("12345.67 54321.00\n"))
	if err != nil || v != 12345 {
		t.Fatalf("got %d %v", v, err)
	}
	if _, err := parseUptime(strings.NewReader("x")); err == nil {
		t.Fatal("malformed accepted")
	}
}

func TestReadCountersOnThisMachine(t *testing.T) {
	c := ReadCounters()
	if !c.HasDisk || c.DiskTotal == 0 || c.DiskUsed > c.DiskTotal {
		t.Fatalf("disk: %+v", c)
	}
}
