package dnsfilter

import (
	"bufio"
	"bytes"
	"errors"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
)

// Linux points /etc/resolv.conf at a file of the agent, as a symbolic link: NetworkManager and systemd-resolved leave a
// link alone and rewrite a regular file. The agent's file lists the filter first and then the servers of the original
// file (often systemd-resolved's 127.0.0.53, which goes on resolving as before). Restore puts the original link or
// file back.
type Linux struct {
	Root  string // "" on a computer; a test folder in tests
	State string // the agent's state folder, where the original is kept
}

// Default is the DNS system of this computer.
func Default(state string) System { return Linux{State: state} }

const (
	resolvConf = "/etc/resolv.conf"
	ownConf    = "/etc/classguard/resolv.conf"
	maxServers = 3 // glibc reads three nameserver lines
)

type linuxOriginal struct {
	Link    string   `json:"link,omitempty"`    // the original was a link to this target
	Content []byte   `json:"content,omitempty"` // the original was a regular file with this content
	Servers []string `json:"servers"`
	Search  string   `json:"search,omitempty"`
}

func (l Linux) path(p string) string { return filepath.Join(l.Root, p) }

func (l Linux) Take(own []string) ([]string, error) {
	var orig linuxOriginal
	kept, err := loadOriginal(l.State, &orig)
	if err != nil {
		return nil, err
	}
	if !kept {
		if orig, err = l.readOriginal(); err != nil {
			return nil, err
		}
		if err := saveOriginal(l.State, orig); err != nil {
			return nil, err
		}
	}
	up := upstreams(orig.Servers, own)
	var b strings.Builder
	b.WriteString("# Written by the ClassGuard agent (DNS filter). The original is put back when the filter ends.\n")
	n := 0
	for _, o := range own {
		if n < maxServers {
			b.WriteString("nameserver " + o + "\n")
			n++
		}
	}
	for _, s := range orig.Servers {
		if n < maxServers && len(upstreams([]string{s}, own)) == 1 {
			b.WriteString("nameserver " + s + "\n")
			n++
		}
	}
	if orig.Search != "" {
		b.WriteString("search " + orig.Search + "\n")
	}
	b.WriteString("options edns0 trust-ad timeout:1 attempts:2\n")
	if err := writeIfChanged(l.path(ownConf), []byte(b.String())); err != nil {
		return nil, err
	}
	if target, err := os.Readlink(l.path(resolvConf)); err != nil || target != ownConf {
		tmp := l.path(resolvConf) + ".classguard"
		os.Remove(tmp)
		if err := os.Symlink(ownConf, tmp); err != nil {
			return nil, err
		}
		if err := os.Rename(tmp, l.path(resolvConf)); err != nil {
			os.Remove(tmp)
			return nil, err
		}
	}
	return up, nil
}

func (l Linux) readOriginal() (linuxOriginal, error) {
	var orig linuxOriginal
	file := l.path(resolvConf)
	if target, err := os.Readlink(file); err == nil {
		if target == ownConf {
			return orig, errors.New("dnsfilter: resolv.conf points at the filter but no original is kept")
		}
		orig.Link = target
	} else if !errors.Is(err, fs.ErrNotExist) {
		content, err := os.ReadFile(file)
		if err != nil {
			return orig, err
		}
		orig.Content = content
	}
	content, err := os.ReadFile(file) // through the link
	if err != nil && !errors.Is(err, fs.ErrNotExist) {
		return orig, err
	}
	s := bufio.NewScanner(bytes.NewReader(content))
	for s.Scan() {
		f := strings.Fields(s.Text())
		if len(f) >= 2 && f[0] == "nameserver" {
			orig.Servers = append(orig.Servers, f[1])
		}
		if len(f) >= 2 && (f[0] == "search" || f[0] == "domain") {
			orig.Search = strings.Join(f[1:], " ")
		}
	}
	return orig, nil
}

func (l Linux) Restore() error {
	var orig linuxOriginal
	kept, err := loadOriginal(l.State, &orig)
	if err != nil || !kept {
		return err
	}
	file := l.path(resolvConf)
	tmp := file + ".classguard"
	os.Remove(tmp)
	switch {
	case orig.Link != "":
		err = os.Symlink(orig.Link, tmp)
	case orig.Content != nil:
		err = os.WriteFile(tmp, orig.Content, 0o644)
	default:
		err = os.Remove(file) // there was none
		if errors.Is(err, fs.ErrNotExist) {
			err = nil
		}
		tmp = ""
	}
	if err != nil {
		return err
	}
	if tmp != "" {
		if err := os.Rename(tmp, file); err != nil {
			os.Remove(tmp)
			return err
		}
	}
	os.Remove(l.path(ownConf))
	return forgetOriginal(l.State)
}

func writeIfChanged(file string, data []byte) error {
	if current, err := os.ReadFile(file); err == nil && bytes.Equal(current, data) {
		return nil
	}
	if err := os.MkdirAll(filepath.Dir(file), 0o755); err != nil {
		return err
	}
	tmp := file + ".tmp"
	if err := os.WriteFile(tmp, data, 0o644); err != nil {
		return err
	}
	if err := os.Chmod(tmp, 0o644); err != nil { // readable by every program, whatever the umask
		return err
	}
	return os.Rename(tmp, file)
}
