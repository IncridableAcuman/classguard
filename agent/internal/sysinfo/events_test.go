package sysinfo

import (
	"testing"
	"time"
)

func TestWindowsEventsAreCountedBySourceAndNumberWithoutMessages(t *testing.T) {
	out := []byte(`{"updates":{"n":"KB5048667","d":"2026-12-24T00:00:00.0000000Z"},` +
		`"errors":[{"s":"Application Error","i":1000,"c":3},{"s":"Microsoft-Windows-Kernel-Power","i":41,"c":1},` +
		`{"s":"Application Error","i":1000,"c":2}]}`)
	e := parseWindowsEvents(out)
	if e == nil || len(e.Updates) != 1 || e.Updates[0].Name != "KB5048667" || e.Updates[0].InstalledAt.Day() != 24 {
		t.Fatalf("%+v", e)
	}
	if len(e.Errors) != 2 || e.Errors[0] != (ErrorCount{"Application Error", 1000, 5}) {
		t.Fatalf("%+v", e.Errors)
	}
	if parseWindowsEvents([]byte("not json")) != nil {
		t.Fatal("garbage must give nil")
	}
}

func TestDpkgUpdatesAndJournalErrorsAreRead(t *testing.T) {
	since := time.Date(2026, 12, 1, 0, 0, 0, 0, time.Local)
	log := "2026-11-20 10:00:00 status installed old:amd64 1\n" +
		"2026-12-20 10:00:01 status installed openssl:amd64 3.0.13\n" +
		"2026-12-20 10:00:02 status half-configured openssl:amd64 3.0.13\n"
	u := parseDpkgLog([]byte(log), since)
	if len(u) != 1 || u[0].Name != "openssl" {
		t.Fatalf("%+v", u)
	}
	j := parseJournal([]byte(`{"SYSLOG_IDENTIFIER":"NetworkManager","PRIORITY":"3"}` + "\n" +
		`{"_COMM":"Xorg","PRIORITY":"3"}` + "\n" + `{"SYSLOG_IDENTIFIER":"NetworkManager","PRIORITY":"2"}` + "\n"))
	if len(j) != 2 || j[0] != (ErrorCount{Source: "NetworkManager", Count: 2}) || j[1].Source != "Xorg" {
		t.Fatalf("%+v", j)
	}
}
