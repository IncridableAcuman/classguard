//go:build linux

package sysinfo

import (
	"bufio"
	"strings"
	"testing"
)

func TestTheDefaultGatewayWithTheLowestMetricIsChosen(t *testing.T) {
	routes := "Iface\tDestination\tGateway \tFlags\tRefCnt\tUse\tMetric\tMask\n" +
		"wlan0\t00000000\t0101A8C0\t0003\t0\t0\t600\t00000000\n" +
		"eth0\t00000000\t0100000A\t0003\t0\t0\t100\t00000000\n" +
		"eth0\t0000000A\t00000000\t0001\t0\t0\t100\t00FFFFFF\n"
	gw := parseRoutes(bufio.NewScanner(strings.NewReader(routes)))
	if gw.String() != "10.0.0.1" {
		t.Fatalf("gateway %v", gw)
	}
}

func TestStatGivesTheNameTheProcessorTimeAndTheMemory(t *testing.T) {
	line := "1234 (Web Content) S 1 1234 1234 0 -1 4194560 100 0 0 0 250 50 0 0 20 0 30 0 1000 500000000 2048 18446744073709551615"
	name, cpu, rss, ok := parseStat(line)
	if !ok || name != "Web Content" || cpu.Seconds() != 3 || rss != 2048 {
		t.Fatalf("%q %v %d %v", name, cpu, rss, ok)
	}
}

func TestEchoHasAValidChecksum(t *testing.T) {
	b := echo(0x1234, 1)
	var sum uint32
	for i := 0; i+1 < len(b); i += 2 {
		sum += uint32(b[i])<<8 | uint32(b[i+1])
	}
	for sum>>16 != 0 {
		sum = sum&0xffff + sum>>16
	}
	if uint16(sum) != 0xffff || !strings.HasPrefix(string(b[8:]), "cg") {
		t.Fatalf("checksum %x", sum)
	}
}
