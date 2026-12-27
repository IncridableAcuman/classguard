package sysinfo

import (
	"net"
	"sort"
	"strings"
)

// Adapter is one network adapter of the computer as the inventory reports it (map 5.17, D-273): its name, hardware
// address and IPv4 addresses. The console shows and searches the addresses; the hardware address is what Wake-on-LAN
// needs. No traffic, no other computers of the network.
type Adapter struct {
	Name string   `json:"name"`
	MAC  string   `json:"mac"`
	IPv4 []string `json:"ipv4"`
}

const (
	maxAdapters  = 8
	maxAddresses = 4
)

// Virtual adapters of containers, virtual machines and tunnels: never the computer's own network card.
var virtualPrefixes = []string{"docker", "br-", "veth", "virbr", "vmnet", "vboxnet", "lxc", "lxd", "tun", "tap",
	"wg", "zt", "tailscale", "vethernet", "vmware", "virtualbox", "hyper-v", "loopback", "isatap", "teredo"}

// Adapters reads the adapters that are up, have a 6-byte hardware address and are not virtual; at most 8, each with at
// most 4 IPv4 addresses (link-local ones left out), sorted by name.
func Adapters() []Adapter {
	list, err := net.Interfaces()
	if err != nil {
		return nil
	}
	in := make([]iface, 0, len(list))
	for _, i := range list {
		addrs, err := i.Addrs()
		if err != nil {
			continue
		}
		in = append(in, iface{name: i.Name, flags: i.Flags, mac: i.HardwareAddr, addrs: addrs})
	}
	return adapters(in)
}

type iface struct {
	name  string
	flags net.Flags
	mac   net.HardwareAddr
	addrs []net.Addr
}

func adapters(in []iface) []Adapter {
	out := []Adapter{}
	for _, i := range in {
		if i.flags&net.FlagUp == 0 || i.flags&net.FlagLoopback != 0 || len(i.mac) != 6 || virtual(i.name) {
			continue
		}
		a := Adapter{Name: clean(i.name), MAC: strings.ToLower(i.mac.String()), IPv4: []string{}}
		if a.Name == "" || len(a.Name) > 100 {
			continue
		}
		for _, addr := range i.addrs {
			n, ok := addr.(*net.IPNet)
			if !ok {
				continue
			}
			ip := n.IP.To4()
			if ip == nil || ip.IsLinkLocalUnicast() || ip.IsLoopback() || ip.IsUnspecified() {
				continue
			}
			if len(a.IPv4) < maxAddresses {
				a.IPv4 = append(a.IPv4, ip.String())
			}
		}
		out = append(out, a)
	}
	sort.Slice(out, func(x, y int) bool { return out[x].Name < out[y].Name })
	if len(out) > maxAdapters {
		out = out[:maxAdapters]
	}
	return out
}

func virtual(name string) bool {
	n := strings.ToLower(name)
	for _, p := range virtualPrefixes {
		if strings.HasPrefix(n, p) {
			return true
		}
	}
	return false
}
