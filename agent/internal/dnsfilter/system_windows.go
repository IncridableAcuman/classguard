package dnsfilter

import (
	"context"
	"errors"
	"fmt"
	"net"
	"os/exec"
	"slices"
	"strconv"
	"strings"
	"unsafe"

	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"

	"uz.classguard/agent/internal/winsys"
)

// Windows sets the DNS servers of every connected network adapter with netsh: the filter first (127.0.0.1, and ::1
// for IPv6), then the adapter's own servers. Whether the adapter had servers set by hand (NameServer in the registry)
// or from DHCP is kept, and Restore gives that back: the same list by hand, or DHCP again.
type Windows struct {
	State string
}

// Default is the DNS system of this computer.
func Default(state string) System { return Windows{State: state} }

type adapterOriginal struct {
	GUID    string   `json:"guid"`
	Static4 []string `json:"static4"` // servers set by hand; empty = DHCP
	Static6 []string `json:"static6"`
	Servers []string `json:"servers"` // what the adapter used, for passing queries on
}

type windowsOriginal struct {
	Adapters []adapterOriginal `json:"adapters"`
}

type adapter struct {
	guid    string
	index   uint32
	servers []string
}

func (w Windows) Take(own []string) ([]string, error) {
	var orig windowsOriginal
	kept, err := loadOriginal(w.State, &orig)
	if err != nil {
		return nil, err
	}
	adapters, err := connected()
	if err != nil {
		return nil, err
	}
	changed := false
	for _, a := range adapters {
		if slices.ContainsFunc(orig.Adapters, func(o adapterOriginal) bool { return o.GUID == a.guid }) {
			continue
		}
		// a new adapter (or the first call): keep what it has before changing it
		servers := slices.DeleteFunc(slices.Clone(a.servers), func(s string) bool { return isOwn(s, own) })
		orig.Adapters = append(orig.Adapters, adapterOriginal{GUID: a.guid, Static4: static(a.guid, false, own),
			Static6: static(a.guid, true, own), Servers: servers})
		changed = true
	}
	if changed || !kept {
		if err := saveOriginal(w.State, orig); err != nil {
			return nil, err
		}
	}
	var all []string
	var errs []error
	for _, a := range adapters {
		i := slices.IndexFunc(orig.Adapters, func(o adapterOriginal) bool { return o.GUID == a.guid })
		o := orig.Adapters[i]
		all = append(all, o.Servers...)
		var v4, v6 []string
		for _, s := range own {
			if ip := net.ParseIP(s); ip.To4() != nil {
				v4 = append(v4, s)
			} else if ip != nil {
				v6 = append(v6, s)
			}
		}
		for _, s := range o.Servers {
			if ip := net.ParseIP(s); ip.To4() != nil {
				v4 = append(v4, s)
			} else if ip != nil {
				v6 = append(v6, s)
			}
		}
		if slices.Equal(a.servers, append(slices.Clone(v4), v6...)) {
			continue // already pointed at the filter
		}
		errs = append(errs, setStatic(a.index, "ipv4", v4), setStatic(a.index, "ipv6", v6))
	}
	flushDNS()
	return upstreams(all, own), errors.Join(errs...)
}

func (w Windows) Restore() error {
	var orig windowsOriginal
	kept, err := loadOriginal(w.State, &orig)
	if err != nil || !kept {
		return err
	}
	adapters, err := connected()
	if err != nil {
		return err
	}
	var errs []error
	for _, o := range orig.Adapters {
		i := slices.IndexFunc(adapters, func(a adapter) bool { return a.guid == o.GUID })
		if i < 0 {
			index, ok := indexOf(o.GUID)
			if !ok {
				continue // the adapter is gone
			}
			adapters = append(adapters, adapter{guid: o.GUID, index: index})
			i = len(adapters) - 1
		}
		index := adapters[i].index
		for _, family := range []struct {
			name   string
			static []string
		}{{"ipv4", o.Static4}, {"ipv6", o.Static6}} {
			if len(family.static) == 0 {
				errs = append(errs, netsh("interface", family.name, "set", "dnsservers",
					"name="+strconv.Itoa(int(index)), "source=dhcp"))
			} else {
				errs = append(errs, setStatic(index, family.name, family.static))
			}
		}
	}
	flushDNS()
	if err := errors.Join(errs...); err != nil {
		return err
	}
	return forgetOriginal(w.State)
}

func isOwn(s string, own []string) bool {
	ip := net.ParseIP(s)
	return ip == nil || slices.ContainsFunc(own, func(o string) bool { return net.ParseIP(o).Equal(ip) })
}

func setStatic(index uint32, family string, servers []string) error {
	name := "name=" + strconv.Itoa(int(index))
	if len(servers) == 0 {
		return netsh("interface", family, "set", "dnsservers", name, "source=dhcp")
	}
	if err := netsh("interface", family, "set", "dnsservers", name, "source=static", "address="+servers[0],
		"register=none", "validate=no"); err != nil {
		return err
	}
	for i, s := range servers[1:] {
		if err := netsh("interface", family, "add", "dnsservers", name, "address="+s,
			"index="+strconv.Itoa(i+2), "validate=no"); err != nil {
			return err
		}
	}
	return nil
}

// flushDNS empties the system's DNS cache so the new servers apply at once; a failure only delays that.
func flushDNS() {
	ctx, cancel := context.WithTimeout(context.Background(), winsys.CommandTime)
	defer cancel()
	_ = exec.CommandContext(ctx, winsys.System32("ipconfig.exe"), "/flushdns").Run()
}

func netsh(args ...string) error {
	ctx, cancel := context.WithTimeout(context.Background(), winsys.CommandTime)
	defer cancel()
	out, err := exec.CommandContext(ctx, winsys.System32("netsh.exe"), args...).CombinedOutput()
	if err != nil {
		return fmt.Errorf("netsh %s: %w: %s", strings.Join(args, " "), err, strings.TrimSpace(string(out)))
	}
	return nil
}

// static reads the servers set by hand for the adapter (comma or space separated in NameServer), without the filter.
func static(guid string, v6 bool, own []string) []string {
	path := `SYSTEM\CurrentControlSet\Services\Tcpip\Parameters\Interfaces\` + guid
	if v6 {
		path = `SYSTEM\CurrentControlSet\Services\Tcpip6\Parameters\Interfaces\` + guid
	}
	k, err := registry.OpenKey(registry.LOCAL_MACHINE, path, registry.QUERY_VALUE)
	if err != nil {
		return nil
	}
	defer k.Close()
	v, _, err := k.GetStringValue("NameServer")
	if err != nil {
		return nil
	}
	var out []string
	for _, s := range strings.FieldsFunc(v, func(r rune) bool { return r == ',' || r == ' ' }) {
		if !isOwn(s, own) {
			out = append(out, s)
		}
	}
	return out
}

// connected lists the adapters that are up, not loopback, with their DNS servers in order.
func connected() ([]adapter, error) {
	list, err := adapterList()
	if err != nil {
		return nil, err
	}
	var out []adapter
	for a := list; a != nil; a = a.Next {
		if a.OperStatus != windows.IfOperStatusUp || a.IfType == windows.IF_TYPE_SOFTWARE_LOOPBACK {
			continue
		}
		var servers []string
		for d := a.FirstDnsServerAddress; d != nil; d = d.Next {
			if ip := d.Address.IP(); ip != nil && !ip.IsLinkLocalUnicast() {
				servers = append(servers, ip.String())
			}
		}
		index := a.IfIndex
		if index == 0 {
			index = a.Ipv6IfIndex
		}
		out = append(out, adapter{guid: windows.BytePtrToString(a.AdapterName), index: index, servers: servers})
	}
	return out, nil
}

func indexOf(guid string) (uint32, bool) {
	list, err := adapterList()
	if err != nil {
		return 0, false
	}
	for a := list; a != nil; a = a.Next {
		if windows.BytePtrToString(a.AdapterName) == guid {
			return a.IfIndex, true
		}
	}
	return 0, false
}

func adapterList() (*windows.IpAdapterAddresses, error) {
	size := uint32(15000)
	for range 3 {
		buf := make([]byte, size)
		first := (*windows.IpAdapterAddresses)(unsafe.Pointer(&buf[0]))
		err := windows.GetAdaptersAddresses(windows.AF_UNSPEC, windows.GAA_FLAG_INCLUDE_PREFIX, 0, first, &size)
		if err == nil {
			return first, nil
		}
		if !errors.Is(err, windows.ERROR_BUFFER_OVERFLOW) {
			return nil, err
		}
	}
	return nil, errors.New("dnsfilter: adapter list keeps growing")
}
