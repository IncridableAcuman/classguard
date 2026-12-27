//go:build linux

package sysinfo

import (
	"bufio"
	"context"
	"encoding/binary"
	"encoding/hex"
	"errors"
	"net"
	"os"
	"strings"
	"syscall"
	"time"
)

// defaultGateway reads the default route of /proc/net/route.
func defaultGateway() net.IP {
	f, err := os.Open("/proc/net/route")
	if err != nil {
		return nil
	}
	defer f.Close()
	return parseRoutes(bufio.NewScanner(f))
}

// parseRoutes finds the gateway of the default route (destination 0) with the lowest metric.
func parseRoutes(s *bufio.Scanner) net.IP {
	var best net.IP
	bestMetric := -1
	first := true
	for s.Scan() {
		if first {
			first = false
			continue
		}
		f := strings.Fields(s.Text())
		if len(f) < 7 || f[1] != "00000000" || f[2] == "00000000" {
			continue
		}
		raw, err := hex.DecodeString(f[2])
		if err != nil || len(raw) != 4 {
			continue
		}
		metric := 0
		for _, c := range f[6] {
			if c < '0' || c > '9' {
				metric = -1
				break
			}
			metric = metric*10 + int(c-'0')
		}
		if metric < 0 || (bestMetric >= 0 && metric >= bestMetric) {
			continue
		}
		// /proc/net/route writes the address in host order (little-endian on the usual machines).
		best = net.IPv4(raw[3], raw[2], raw[1], raw[0])
		bestMetric = metric
	}
	return best
}

// ping sends one ICMP echo, unprivileged where the system allows it and as a raw socket otherwise (the service
// runs as root).
func ping(ctx context.Context, ip net.IP, timeout time.Duration) (time.Duration, error) {
	ip4 := ip.To4()
	if ip4 == nil {
		return 0, errors.New("not IPv4")
	}
	fd, err := syscall.Socket(syscall.AF_INET, syscall.SOCK_DGRAM, syscall.IPPROTO_ICMP)
	raw := false
	if err != nil {
		fd, err = syscall.Socket(syscall.AF_INET, syscall.SOCK_RAW, syscall.IPPROTO_ICMP)
		raw = true
		if err != nil {
			return 0, errNoICMP
		}
	}
	defer syscall.Close(fd)
	if deadline, ok := ctx.Deadline(); ok && time.Until(deadline) < timeout {
		timeout = time.Until(deadline)
	}
	tv := syscall.NsecToTimeval(timeout.Nanoseconds())
	_ = syscall.SetsockoptTimeval(fd, syscall.SOL_SOCKET, syscall.SO_RCVTIMEO, &tv)
	id := uint16(os.Getpid() & 0xffff)
	packet := echo(id, 1)
	to := &syscall.SockaddrInet4{}
	copy(to.Addr[:], ip4)
	start := time.Now()
	if err := syscall.Sendto(fd, packet, 0, to); err != nil {
		return 0, err
	}
	buf := make([]byte, 1500)
	for time.Since(start) < timeout {
		n, _, err := syscall.Recvfrom(fd, buf, 0)
		if err != nil {
			return 0, err
		}
		reply := buf[:n]
		if raw && n >= 20 {
			reply = reply[int(reply[0]&0x0f)*4:]
		}
		if len(reply) >= 8 && reply[0] == 0 && (!raw || binary.BigEndian.Uint16(reply[4:6]) == id) {
			return time.Since(start), nil
		}
	}
	return 0, errors.New("no echo reply")
}

// echo is an ICMP echo request with its checksum.
func echo(id, seq uint16) []byte {
	b := []byte{8, 0, 0, 0, byte(id >> 8), byte(id), byte(seq >> 8), byte(seq), 'c', 'g'}
	var sum uint32
	for i := 0; i+1 < len(b); i += 2 {
		sum += uint32(b[i])<<8 | uint32(b[i+1])
	}
	for sum>>16 != 0 {
		sum = sum&0xffff + sum>>16
	}
	c := ^uint16(sum)
	b[2], b[3] = byte(c>>8), byte(c)
	return b
}
