package sysinfo

import (
	"bufio"
	"errors"
	"io"
	"strconv"
	"strings"
)

// Counters are the technical readings of the moment (map section 10, D-200): cumulative processor time and network
// bytes, current memory and system disk, system uptime. A reading that could not be taken is false in its Has flag.
// Nothing about processes, sites, files or accounts.
type Counters struct {
	HasCPU            bool
	CPUBusy, CPUTotal uint64 // cumulative processor time, any unit, the same for both

	HasMemory               bool
	MemoryUsed, MemoryTotal uint64

	HasDisk             bool
	DiskUsed, DiskTotal uint64 // the system disk ("/" or the system drive)

	HasNet               bool
	NetSent, NetReceived uint64 // cumulative bytes of every interface but loopback

	HasUptime     bool
	UptimeSeconds uint64
}

// parseProcStat reads the first "cpu" line of /proc/stat: busy is every field but idle and iowait.
func parseProcStat(r io.Reader) (busy, total uint64, err error) {
	s := bufio.NewScanner(r)
	for s.Scan() {
		f := strings.Fields(s.Text())
		if len(f) < 5 || f[0] != "cpu" {
			continue
		}
		for i, v := range f[1:] {
			if i >= 8 { // guest and guest_nice are already in user and nice
				break
			}
			n, err := strconv.ParseUint(v, 10, 64)
			if err != nil {
				return 0, 0, err
			}
			total += n
			if i != 3 && i != 4 {
				busy += n
			}
		}
		return busy, total, nil
	}
	return 0, 0, errors.New("no cpu line")
}

// parseMeminfo reads MemTotal and MemAvailable (kB) of /proc/meminfo; used is total minus available.
func parseMeminfo(r io.Reader) (used, total uint64, err error) {
	var avail uint64
	found := 0
	s := bufio.NewScanner(r)
	for s.Scan() {
		f := strings.Fields(s.Text())
		if len(f) < 2 {
			continue
		}
		n, perr := strconv.ParseUint(f[1], 10, 64)
		switch f[0] {
		case "MemTotal:":
			if perr != nil {
				return 0, 0, perr
			}
			total, found = n*1024, found+1
		case "MemAvailable:":
			if perr != nil {
				return 0, 0, perr
			}
			avail, found = n*1024, found+1
		}
	}
	if found < 2 || total == 0 {
		return 0, 0, errors.New("MemTotal or MemAvailable missing")
	}
	return total - min(avail, total), total, nil
}

// parseNetDev sums the received and sent bytes of /proc/net/dev for every interface but "lo".
func parseNetDev(r io.Reader) (sent, received uint64, err error) {
	s := bufio.NewScanner(r)
	rows := 0
	for s.Scan() {
		name, rest, ok := strings.Cut(s.Text(), ":")
		if !ok {
			continue
		}
		f := strings.Fields(rest)
		if len(f) < 9 {
			continue
		}
		if strings.TrimSpace(name) == "lo" {
			rows++
			continue
		}
		rx, err1 := strconv.ParseUint(f[0], 10, 64)
		tx, err2 := strconv.ParseUint(f[8], 10, 64)
		if err1 != nil || err2 != nil {
			return 0, 0, errors.New("malformed row")
		}
		received += rx
		sent += tx
		rows++
	}
	if rows == 0 {
		return 0, 0, errors.New("no interfaces")
	}
	return sent, received, nil
}

// parseUptime reads the first number of /proc/uptime.
func parseUptime(r io.Reader) (uint64, error) {
	data, err := io.ReadAll(io.LimitReader(r, 256))
	if err != nil {
		return 0, err
	}
	f := strings.Fields(string(data))
	if len(f) == 0 {
		return 0, errors.New("empty")
	}
	v, err := strconv.ParseFloat(f[0], 64)
	if err != nil || v < 0 {
		return 0, errors.New("malformed")
	}
	return uint64(v), nil
}
