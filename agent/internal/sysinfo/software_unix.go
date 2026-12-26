//go:build !windows

package sysinfo

import (
	"bufio"
	"io"
	"os"
	"strings"
)

// collectSoftware reads the installed packages from the dpkg database (Debian, Ubuntu). Other systems report the
// list as unknown. The maintainer is not sent: it is often a person's address, not a publisher.
func (inv *Inventory) collectSoftware() {
	f, err := os.Open("/var/lib/dpkg/status")
	if err != nil {
		inv.unknown("software", "no dpkg package list on this system")
		return
	}
	defer f.Close()
	list, err := dpkgInstalled(f)
	if err != nil {
		inv.unknown("software", "the dpkg package list is not readable")
		return
	}
	inv.Software = programs(list)
}

// dpkgInstalled parses a dpkg status file: the packages whose status is "install ok installed".
func dpkgInstalled(r io.Reader) ([]Program, error) {
	var out []Program
	var p Program
	installed := false
	flush := func() {
		if installed && p.Name != "" {
			out = append(out, p)
		}
		p, installed = Program{}, false
	}
	s := bufio.NewScanner(r)
	s.Buffer(make([]byte, 64*1024), 1024*1024)
	for s.Scan() {
		line := s.Text()
		if line == "" {
			flush()
			continue
		}
		k, v, ok := strings.Cut(line, ":")
		if !ok || strings.HasPrefix(line, " ") {
			continue
		}
		v = strings.TrimSpace(v)
		switch k {
		case "Package":
			p.Name = v
		case "Version":
			p.Version = v
		case "Status":
			installed = v == "install ok installed"
		}
	}
	flush()
	return out, s.Err()
}
