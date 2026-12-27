package sysinfo

import (
	"bufio"
	"bytes"
	"context"
	"encoding/json"
	"sort"
	"strconv"
	"strings"
	"time"
)

// Update and error summary (D-281): the updates installed in the last 30 days (their names: a Windows update number
// or a Linux package) and how many system errors each source wrote since the last reading, by source and event
// number. Never the text of a message. Read about once an hour.

const (
	// MaxUpdates and MaxErrorSources bound one reading.
	MaxUpdates      = 20
	MaxErrorSources = 30
	// UpdateDays is how far back updates are listed.
	UpdateDays = 30
)

// Update is one installed update.
type Update struct {
	Name        string
	InstalledAt time.Time
}

// ErrorCount is how many errors one source wrote with one event number (0 where the system has none).
type ErrorCount struct {
	Source string
	ID     int
	Count  int
}

// Events is one reading: the updates, and the errors from Since to Until.
type Events struct {
	Updates []Update
	Errors  []ErrorCount
	Since   time.Time
	Until   time.Time
}

// ReadEvents reads the updates and the errors since the given time (at most 24 hours back) within two minutes; nil
// when the system tells nothing.
func ReadEvents(ctx context.Context, since time.Time) *Events {
	ctx, cancel := context.WithTimeout(ctx, 2*time.Minute)
	defer cancel()
	now := time.Now()
	if since.IsZero() || now.Sub(since) > 24*time.Hour {
		since = now.Add(-time.Hour)
	}
	e := readEvents(ctx, since, now)
	if e == nil {
		return nil
	}
	e.Since, e.Until = since, now
	return e
}

// tidyEvents bounds and orders a reading: newest updates first, most frequent errors first.
func tidyEvents(e *Events) *Events {
	if e == nil {
		return nil
	}
	seen := map[string]bool{}
	var updates []Update
	for _, u := range e.Updates {
		u.Name = cleanText(u.Name, 100)
		if u.Name == "" || u.InstalledAt.IsZero() || seen[u.Name] {
			continue
		}
		seen[u.Name] = true
		updates = append(updates, u)
	}
	sort.SliceStable(updates, func(i, j int) bool { return updates[i].InstalledAt.After(updates[j].InstalledAt) })
	if len(updates) > MaxUpdates {
		updates = updates[:MaxUpdates]
	}
	merged := map[[2]string]*ErrorCount{}
	var keys [][2]string
	for _, c := range e.Errors {
		c.Source = cleanText(c.Source, 100)
		if c.Source == "" || c.Count <= 0 {
			continue
		}
		k := [2]string{c.Source, strconv.Itoa(c.ID)}
		if m, ok := merged[k]; ok {
			m.Count += c.Count
			continue
		}
		cc := c
		merged[k] = &cc
		keys = append(keys, k)
	}
	var errs []ErrorCount
	for _, k := range keys {
		errs = append(errs, *merged[k])
	}
	sort.SliceStable(errs, func(i, j int) bool { return errs[i].Count > errs[j].Count })
	if len(errs) > MaxErrorSources {
		errs = errs[:MaxErrorSources]
	}
	if len(updates) == 0 && len(errs) == 0 {
		return &Events{}
	}
	return &Events{Updates: updates, Errors: errs}
}

func cleanText(s string, limit int) string {
	s = strings.Map(func(r rune) rune {
		if r < 0x20 || r == 0x7f {
			return -1
		}
		return r
	}, strings.TrimSpace(s))
	if r := []rune(s); len(r) > limit {
		s = string(r[:limit])
	}
	return s
}

// parseWindowsEvents reads the JSON of windowsEventsScript.
func parseWindowsEvents(out []byte) *Events {
	var r struct {
		Updates json.RawMessage `json:"updates"`
		Errors  json.RawMessage `json:"errors"`
	}
	if json.Unmarshal(out, &r) != nil {
		return nil
	}
	var updates []struct {
		N string `json:"n"`
		D string `json:"d"`
	}
	var errs []struct {
		S string `json:"s"`
		I int    `json:"i"`
		C int    `json:"c"`
	}
	// ConvertTo-Json writes a single element without its array.
	if !list(r.Updates, &updates) || !list(r.Errors, &errs) {
		return nil
	}
	e := &Events{}
	for _, u := range updates {
		if t, err := time.Parse(time.RFC3339Nano, u.D); err == nil {
			e.Updates = append(e.Updates, Update{Name: u.N, InstalledAt: t})
		}
	}
	for _, x := range errs {
		e.Errors = append(e.Errors, ErrorCount{Source: x.S, ID: x.I, Count: x.C})
	}
	return tidyEvents(e)
}

func list[T any](raw json.RawMessage, into *[]T) bool {
	raw = bytes.TrimSpace(raw)
	if len(raw) == 0 || string(raw) == "null" {
		return true
	}
	if raw[0] == '[' {
		return json.Unmarshal(raw, into) == nil
	}
	var one T
	if json.Unmarshal(raw, &one) != nil {
		return false
	}
	*into = append(*into, one)
	return true
}

// parseDpkgLog lists the packages installed or upgraded since the given time from /var/log/dpkg.log lines such as
// "2026-12-20 10:00:01 status installed openssl:amd64 3.0.13".
func parseDpkgLog(text []byte, since time.Time) []Update {
	var out []Update
	s := bufio.NewScanner(bytes.NewReader(text))
	for s.Scan() {
		f := strings.Fields(s.Text())
		if len(f) < 5 || f[2] != "status" || f[3] != "installed" {
			continue
		}
		t, err := time.ParseInLocation("2006-01-02 15:04:05", f[0]+" "+f[1], time.Local)
		if err != nil || t.Before(since) {
			continue
		}
		name := f[4]
		if i := strings.IndexByte(name, ':'); i > 0 {
			name = name[:i]
		}
		out = append(out, Update{Name: name, InstalledAt: t})
	}
	return out
}

// parseJournal counts journalctl JSON lines (priority error or worse) per program.
func parseJournal(out []byte) []ErrorCount {
	counts := map[string]int{}
	var order []string
	s := bufio.NewScanner(bytes.NewReader(out))
	s.Buffer(make([]byte, 64*1024), 1024*1024)
	for s.Scan() {
		var line map[string]any
		if json.Unmarshal(s.Bytes(), &line) != nil {
			continue
		}
		source, _ := line["SYSLOG_IDENTIFIER"].(string)
		if source == "" {
			source, _ = line["_COMM"].(string)
		}
		if source == "" {
			source = "kernel"
		}
		if counts[source] == 0 {
			order = append(order, source)
		}
		counts[source]++
	}
	var errs []ErrorCount
	for _, k := range order {
		errs = append(errs, ErrorCount{Source: k, Count: counts[k]})
	}
	return errs
}
