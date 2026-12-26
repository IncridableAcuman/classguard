//go:build !windows

package sysinfo

import (
	"bufio"
	"os"
	"runtime"
	"strings"
)

// OS is the system name of the enrollment request.
const OS = runtime.GOOS

// OSVersion is VERSION_ID of /etc/os-release, or empty.
func OSVersion() string {
	f, err := os.Open("/etc/os-release")
	if err != nil {
		return ""
	}
	defer f.Close()
	s := bufio.NewScanner(f)
	for s.Scan() {
		if v, ok := strings.CutPrefix(s.Text(), "VERSION_ID="); ok {
			return strings.Trim(v, `"`)
		}
	}
	return ""
}

// CurrentSession is not reported on other systems yet (C-5a is the Windows agent, D-167).
func CurrentSession() (*Session, error) {
	return nil, nil
}
