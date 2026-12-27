package wake

import (
	"bytes"
	"errors"
	"net"
	"strings"
	"testing"
)

func TestPacket(t *testing.T) {
	m, _ := net.ParseMAC("00:11:22:33:44:55")
	p := Packet(m)
	if len(p) != 102 || !bytes.Equal(p[:6], bytes.Repeat([]byte{0xFF}, 6)) {
		t.Fatalf("header: %x", p[:6])
	}
	for i := range 16 {
		if !bytes.Equal(p[6+i*6:12+i*6], m) {
			t.Fatalf("repeat %d", i)
		}
	}
}

func TestParseMACs(t *testing.T) {
	m, err := ParseMACs([]string{"00:11:22:33:44:55", "00-11-22-33-44-55", "aa:bb:cc:dd:ee:ff"})
	if err != nil || len(m) != 2 {
		t.Fatalf("%v %v", m, err)
	}
	for _, bad := range [][]string{nil, {"x"}, {"00:11:22:33:44:55:66:77"}, make([]string, 9)} {
		if _, err := ParseMACs(bad); err == nil {
			t.Fatalf("accepted %v", bad)
		}
	}
}

func TestTargets(t *testing.T) {
	_, n1, _ := net.ParseCIDR("10.100.14.37/24")
	n1.IP = net.ParseIP("10.100.14.37").To4()
	_, n2, _ := net.ParseCIDR("192.168.0.5/22")
	n2.IP = net.ParseIP("192.168.0.5").To4()
	lo := &net.IPNet{IP: net.ParseIP("127.0.0.1").To4(), Mask: net.CIDRMask(8, 32)}
	got := Targets([]*net.IPNet{n1, n2, lo}, []string{"10.100.14.50", "172.16.5.9", "bad", "169.254.1.1"})
	want := "255.255.255.255 10.100.14.255 192.168.3.255 172.16.5.255"
	if strings.Join(got, " ") != want {
		t.Fatalf("got %v", got)
	}
}

func TestSend(t *testing.T) {
	m, _ := ParseMACs([]string{"00:11:22:33:44:55"})
	var to []string
	text, err := Send(m, []string{"255.255.255.255", "10.0.0.255"}, func(p []byte, a string) error {
		to = append(to, a)
		return nil
	})
	if err != nil || len(to) != 2*2*3 || !strings.Contains(text, "00:11:22:33:44:55") || to[0] != "255.255.255.255:9" {
		t.Fatalf("%q %v %v", text, err, to)
	}
	_, err = Send(m, []string{"255.255.255.255"}, func([]byte, string) error { return errors.New("no route") })
	if err == nil || !strings.Contains(err.Error(), "no route") {
		t.Fatalf("%v", err)
	}
}
