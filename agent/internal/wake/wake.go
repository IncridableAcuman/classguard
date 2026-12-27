// Package wake sends Wake-on-LAN magic packets (map 11, D-280). The server picks a computer that is online on the
// same network as a computer that is off, and gives it a signed task with the hardware addresses (MAC) of the one to
// wake; this computer then sends the packet as a broadcast on its own networks and to the last network of the target.
package wake

import (
	"errors"
	"fmt"
	"net"
	"slices"
	"strings"
)

const (
	// MaxMACs and MaxAddresses bound one signed task.
	MaxMACs      = 8
	MaxAddresses = 32
	repeats      = 3
)

// Ports are the usual Wake-on-LAN ports.
var Ports = []int{9, 7}

// Packet is the magic packet of one hardware address: six 0xFF bytes and the address sixteen times.
func Packet(mac net.HardwareAddr) []byte {
	p := make([]byte, 0, 102)
	for range 6 {
		p = append(p, 0xFF)
	}
	for range 16 {
		p = append(p, mac...)
	}
	return p
}

// ParseMACs reads the signed hardware addresses: 1 to MaxMACs addresses of 6 bytes, each kept once.
func ParseMACs(list []string) ([]net.HardwareAddr, error) {
	if len(list) == 0 || len(list) > MaxMACs {
		return nil, errors.New("1 to 8 hardware addresses expected")
	}
	var out []net.HardwareAddr
	for _, s := range list {
		m, err := net.ParseMAC(s)
		if err != nil || len(m) != 6 {
			return nil, fmt.Errorf("not a hardware address: %q", s)
		}
		if !slices.ContainsFunc(out, func(o net.HardwareAddr) bool { return o.String() == m.String() }) {
			out = append(out, m)
		}
	}
	return out, nil
}

// Targets are the broadcast addresses to send to: the limited broadcast, the broadcast of each IPv4 network of this
// computer, and the /24 broadcast of each last IPv4 address of the computer to wake (a router may pass it on).
func Targets(own []*net.IPNet, last []string) []string {
	seen := map[string]bool{}
	var out []string
	add := func(ip net.IP) {
		if s := ip.String(); !seen[s] {
			seen[s] = true
			out = append(out, s)
		}
	}
	add(net.IPv4bcast)
	for _, n := range own {
		ip := n.IP.To4()
		if ip == nil || ip.IsLoopback() || ip.IsLinkLocalUnicast() || len(n.Mask) != 4 {
			continue
		}
		b := make(net.IP, 4)
		for i := range 4 {
			b[i] = ip[i] | ^n.Mask[i]
		}
		add(b)
	}
	for i, s := range last {
		if i >= MaxAddresses {
			break
		}
		ip := net.ParseIP(strings.TrimSpace(s)).To4()
		if ip == nil || ip.IsLoopback() || ip.IsUnspecified() || ip.IsLinkLocalUnicast() {
			continue
		}
		add(net.IPv4(ip[0], ip[1], ip[2], 255))
	}
	return out
}

// Sender writes one datagram; replaced in tests.
type Sender func(packet []byte, address string) error

// Send sends the packet of every address to every target and port, each a few times, and says how many were sent.
// It fails only when no packet could be sent at all.
func Send(macs []net.HardwareAddr, targets []string, send Sender) (string, error) {
	sent, failed := 0, 0
	var last error
	for _, m := range macs {
		p := Packet(m)
		for _, t := range targets {
			for _, port := range Ports {
				for range repeats {
					if err := send(p, net.JoinHostPort(t, fmt.Sprint(port))); err != nil {
						failed++
						last = err
						continue
					}
					sent++
				}
			}
		}
	}
	if sent == 0 {
		if last == nil {
			last = errors.New("no address to send to")
		}
		return "", fmt.Errorf("wake packet not sent: %w", last)
	}
	names := make([]string, len(macs))
	for i, m := range macs {
		names[i] = m.String()
	}
	return fmt.Sprintf("wake packet sent for %s to %d broadcast addresses", strings.Join(names, ", "), len(targets)),
		nil
}

// Own is the IPv4 networks of this computer's interfaces that are up.
func Own() []*net.IPNet {
	ifs, err := net.Interfaces()
	if err != nil {
		return nil
	}
	var out []*net.IPNet
	for _, i := range ifs {
		if i.Flags&net.FlagUp == 0 || i.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, err := i.Addrs()
		if err != nil {
			continue
		}
		for _, a := range addrs {
			if n, ok := a.(*net.IPNet); ok && n.IP.To4() != nil {
				m := n.Mask
				if len(m) == 16 {
					m = m[12:]
				}
				out = append(out, &net.IPNet{IP: n.IP.To4(), Mask: m})
			}
		}
	}
	return out
}

// UDP sends datagrams from one broadcast-capable socket (Go allows broadcast on IPv4 UDP sockets).
func UDP() (Sender, func(), error) {
	c, err := net.ListenPacket("udp4", ":0")
	if err != nil {
		return nil, nil, err
	}
	send := func(p []byte, address string) error {
		a, err := net.ResolveUDPAddr("udp4", address)
		if err != nil {
			return err
		}
		_, err = c.WriteTo(p, a)
		return err
	}
	return send, func() { c.Close() }, nil
}

// Wake sends the packets for the signed addresses: the task's whole work on the relay computer.
func Wake(macs, last []string) (string, error) {
	m, err := ParseMACs(macs)
	if err != nil {
		return "", err
	}
	send, done, err := UDP()
	if err != nil {
		return "", fmt.Errorf("wake packet not sent: %w", err)
	}
	defer done()
	return Send(m, Targets(Own(), last), send)
}
