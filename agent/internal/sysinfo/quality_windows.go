//go:build windows

package sysinfo

import (
	"context"
	"errors"
	"net"
	"time"
	"unsafe"

	"golang.org/x/sys/windows"
)

var (
	iphlpapi         = windows.NewLazySystemDLL("iphlpapi.dll")
	procIcmpCreate   = iphlpapi.NewProc("IcmpCreateFile")
	procIcmpClose    = iphlpapi.NewProc("IcmpCloseHandle")
	procIcmpSendEcho = iphlpapi.NewProc("IcmpSendEcho")
)

// defaultGateway is the next hop of the IPv4 default route with the lowest metric.
func defaultGateway() net.IP {
	var table *windows.MibIpForwardTable2
	if windows.GetIpForwardTable2(windows.AF_INET, &table) != nil || table == nil {
		return nil
	}
	defer windows.FreeMibTable(unsafe.Pointer(table))
	var best net.IP
	bestMetric := ^uint32(0)
	for _, r := range table.Rows() {
		if r.DestinationPrefix.PrefixLength != 0 || r.NextHop.Family != windows.AF_INET {
			continue
		}
		addr := (*[4]byte)(unsafe.Pointer(&r.NextHop.Data[0]))
		if addr[0] == 0 && addr[1] == 0 && addr[2] == 0 && addr[3] == 0 {
			continue
		}
		if r.Metric < bestMetric {
			best = net.IPv4(addr[0], addr[1], addr[2], addr[3])
			bestMetric = r.Metric
		}
	}
	return best
}

// ping sends one echo with IcmpSendEcho, which needs no administrator rights.
func ping(_ context.Context, ip net.IP, timeout time.Duration) (time.Duration, error) {
	ip4 := ip.To4()
	if ip4 == nil {
		return 0, errors.New("not IPv4")
	}
	h, _, _ := procIcmpCreate.Call()
	if h == 0 || h == uintptr(windows.InvalidHandle) {
		return 0, errNoICMP
	}
	defer procIcmpClose.Call(h)
	data := []byte("classguard")
	reply := make([]byte, 64+len(data)+8)
	addr := *(*uint32)(unsafe.Pointer(&ip4[0]))
	start := time.Now()
	n, _, _ := procIcmpSendEcho.Call(h, uintptr(addr), uintptr(unsafe.Pointer(&data[0])), uintptr(len(data)), 0,
		uintptr(unsafe.Pointer(&reply[0])), uintptr(len(reply)), uintptr(timeout.Milliseconds()))
	if n == 0 {
		return 0, errors.New("no echo reply")
	}
	// ICMP_ECHO_REPLY: Address, Status, RoundTripTime (milliseconds), ...
	status := *(*uint32)(unsafe.Pointer(&reply[4]))
	if status != 0 {
		return 0, errors.New("echo failed")
	}
	rtt := time.Duration(*(*uint32)(unsafe.Pointer(&reply[8]))) * time.Millisecond
	if rtt == 0 {
		rtt = time.Since(start) // below a millisecond Windows answers 0
	}
	return rtt, nil
}
