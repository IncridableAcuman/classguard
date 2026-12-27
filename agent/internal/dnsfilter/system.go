package dnsfilter

import (
	"encoding/json"
	"errors"
	"io/fs"
	"net"
	"os"
	"path/filepath"
	"slices"
)

// System points the computer's DNS at the filter and back (D-261). The computer's list becomes the filter first and
// then its own servers: a "no such domain" answer of the filter is final, so a blocked name stays blocked, while a
// filter that does not answer (the agent stopped) makes the computer go on to its own servers after a timeout, so the
// internet keeps working. The original settings are kept on disk before anything is changed and put back by Restore,
// also after a crash at the next start.
type System interface {
	// Take points the DNS at the filter addresses (own, "127.0.0.1", "::1") and gives the computer's own servers
	// ("ip:53") for passing queries on. It is called again every minute and puts the settings back where something
	// else changed them; the original settings are kept from the first call only.
	Take(own []string) ([]string, error)
	// Restore puts the original settings back and forgets them; nothing kept is not an error.
	Restore() error
}

// ErrUnsupported: the DNS filter is available on Windows and Linux.
var ErrUnsupported = errors.New("dnsfilter: not supported on this system")

const originalFile = "dns-original.json"

func saveOriginal(dir string, v any) error {
	data, err := json.Marshal(v)
	if err != nil {
		return err
	}
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return err
	}
	tmp := filepath.Join(dir, originalFile+".tmp")
	if err := os.WriteFile(tmp, data, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, filepath.Join(dir, originalFile))
}

// loadOriginal gives false when nothing is kept.
func loadOriginal(dir string, v any) (bool, error) {
	data, err := os.ReadFile(filepath.Join(dir, originalFile))
	if errors.Is(err, fs.ErrNotExist) {
		return false, nil
	}
	if err != nil {
		return false, err
	}
	return true, json.Unmarshal(data, v)
}

func forgetOriginal(dir string) error {
	err := os.Remove(filepath.Join(dir, originalFile))
	if errors.Is(err, fs.ErrNotExist) {
		return nil
	}
	return err
}

// upstreams turns server addresses into "ip:53", without the filter's own addresses, without repeats.
func upstreams(servers []string, own []string) []string {
	out := []string{}
	for _, s := range servers {
		ip := net.ParseIP(s)
		if ip == nil || slices.ContainsFunc(own, func(o string) bool { return net.ParseIP(o).Equal(ip) }) {
			continue
		}
		hp := net.JoinHostPort(ip.String(), "53")
		if !slices.Contains(out, hp) {
			out = append(out, hp)
		}
	}
	return out
}
