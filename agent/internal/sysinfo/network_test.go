package sysinfo

import (
	"net"
	"reflect"
	"testing"
)

func ipnet(s string) net.Addr {
	ip, n, err := net.ParseCIDR(s)
	if err != nil {
		panic(err)
	}
	n.IP = ip
	return n
}

func TestAdaptersKeepTheComputersOwnCardsWithTheirIPv4Addresses(t *testing.T) {
	mac := net.HardwareAddr{0x00, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E}
	up := net.FlagUp | net.FlagBroadcast
	got := adapters([]iface{
		{name: "Wi-Fi", flags: up, mac: mac, addrs: []net.Addr{ipnet("192.168.1.23/24"), ipnet("fe80::1/64"),
			ipnet("169.254.3.4/16")}},
		{name: "Ethernet", flags: up, mac: mac, addrs: []net.Addr{ipnet("10.0.0.5/8")}},
		{name: "Ethernet 2", flags: net.FlagBroadcast, mac: mac},                            // down
		{name: "lo", flags: up | net.FlagLoopback, addrs: []net.Addr{ipnet("127.0.0.1/8")}}, // loopback
		{name: "docker0", flags: up, mac: mac, addrs: []net.Addr{ipnet("172.17.0.1/16")}},   // virtual
		{name: "vEthernet (WSL)", flags: up, mac: mac},                                      // virtual
		{name: "ppp0", flags: up, addrs: []net.Addr{ipnet("10.8.0.2/32")}},                  // no hardware address
	})
	want := []Adapter{
		{Name: "Ethernet", MAC: "00:1a:2b:3c:4d:5e", IPv4: []string{"10.0.0.5"}},
		{Name: "Wi-Fi", MAC: "00:1a:2b:3c:4d:5e", IPv4: []string{"192.168.1.23"}},
	}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("adapters = %+v", got)
	}
}

func TestAdaptersAreLimited(t *testing.T) {
	mac := net.HardwareAddr{1, 2, 3, 4, 5, 6}
	var in []iface
	for _, n := range []string{"a", "b", "c", "d", "e", "f", "g", "h", "i", "j"} {
		in = append(in, iface{name: n, flags: net.FlagUp, mac: mac, addrs: []net.Addr{ipnet("10.0.0.1/8"),
			ipnet("10.0.0.2/8"), ipnet("10.0.0.3/8"), ipnet("10.0.0.4/8"), ipnet("10.0.0.5/8")}})
	}
	got := adapters(in)
	if len(got) != 8 || len(got[0].IPv4) != 4 || got[7].Name != "h" {
		t.Fatalf("adapters = %+v", got)
	}
}
