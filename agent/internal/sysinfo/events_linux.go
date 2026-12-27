//go:build linux

package sysinfo

import (
	"context"
	"os"
	"os/exec"
	"strconv"
	"time"
)

// readEvents reads the dpkg logs (Debian and Ubuntu) and the journal's errors since a time.
func readEvents(ctx context.Context, since, now time.Time) *Events {
	e := &Events{}
	from := now.AddDate(0, 0, -UpdateDays)
	for _, path := range []string{"/var/log/dpkg.log.1", "/var/log/dpkg.log"} {
		if text, err := os.ReadFile(path); err == nil {
			e.Updates = append(e.Updates, parseDpkgLog(text, from)...)
		}
	}
	if journal, err := exec.LookPath("journalctl"); err == nil {
		out, _ := exec.CommandContext(ctx, journal, "--since=@"+strconv.FormatInt(since.Unix(), 10), "--priority=3",
			"--output=json", "--output-fields=SYSLOG_IDENTIFIER,_COMM,PRIORITY", "--no-pager", "--quiet").Output()
		e.Errors = parseJournal(out)
	}
	return tidyEvents(e)
}
