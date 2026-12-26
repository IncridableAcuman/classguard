// Package wal knows the names of PostgreSQL write-ahead log files and checks that a chain of them has no gap
// (D-06, D-217): a restore needs every segment from the start of a base backup to the newest one.
package wal

import (
	"bufio"
	"fmt"
	"regexp"
	"strconv"
	"strings"
)

var (
	segmentName = regexp.MustCompile(`^[0-9A-F]{24}$`)
	historyName = regexp.MustCompile(`^[0-9A-F]{8}\.history$`)
)

// Segment is one log segment: its timeline and its number counted from the start of the log.
type Segment struct {
	Timeline uint32
	Number   uint64
}

// IsSegment tells whether name is the name of a log segment.
func IsSegment(name string) bool { return segmentName.MatchString(name) }

// IsHistory tells whether name is the name of a timeline history file.
func IsHistory(name string) bool { return historyName.MatchString(name) }

// PerLogID is the number of segments in one 4 GiB log identifier for a segment size in bytes.
func PerLogID(segmentSize uint64) uint64 { return 0x100000000 / segmentSize }

// Parse reads a segment name for the given segment size.
func Parse(name string, segmentSize uint64) (Segment, error) {
	if !IsSegment(name) {
		return Segment{}, fmt.Errorf("not a segment name: %q", name)
	}
	tl, _ := strconv.ParseUint(name[0:8], 16, 32)
	log, _ := strconv.ParseUint(name[8:16], 16, 32)
	seg, _ := strconv.ParseUint(name[16:24], 16, 32)
	per := PerLogID(segmentSize)
	if seg >= per {
		return Segment{}, fmt.Errorf("segment %q does not fit a segment size of %d", name, segmentSize)
	}
	return Segment{Timeline: uint32(tl), Number: log*per + seg}, nil
}

// Name gives the file name of the segment.
func (s Segment) Name(segmentSize uint64) string {
	per := PerLogID(segmentSize)
	return fmt.Sprintf("%08X%08X%08X", s.Timeline, s.Number/per, s.Number%per)
}

// ForLSN gives the segment holding a log position written as "X/Y".
func ForLSN(timeline uint32, lsn string, segmentSize uint64) (Segment, error) {
	pos, err := ParseLSN(lsn)
	if err != nil {
		return Segment{}, err
	}
	return Segment{Timeline: timeline, Number: pos / segmentSize}, nil
}

// ParseLSN reads a log position written as "X/Y".
func ParseLSN(lsn string) (uint64, error) {
	hi, lo, ok := strings.Cut(strings.TrimSpace(lsn), "/")
	if !ok {
		return 0, fmt.Errorf("not a log position: %q", lsn)
	}
	h, err1 := strconv.ParseUint(hi, 16, 32)
	l, err2 := strconv.ParseUint(lo, 16, 32)
	if err1 != nil || err2 != nil {
		return 0, fmt.Errorf("not a log position: %q", lsn)
	}
	return h<<32 | l, nil
}

// Switch is one line of a timeline history file: the log moved from Parent to the next timeline at Position.
type Switch struct {
	Parent   uint32
	Position uint64
}

// ParseHistory reads a timeline history file.
func ParseHistory(text string) ([]Switch, error) {
	var out []Switch
	sc := bufio.NewScanner(strings.NewReader(text))
	for sc.Scan() {
		line := strings.TrimSpace(sc.Text())
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		f := strings.Fields(line)
		if len(f) < 2 {
			return nil, fmt.Errorf("history line %q", line)
		}
		tl, err := strconv.ParseUint(f[0], 10, 32)
		if err != nil {
			return nil, fmt.Errorf("history line %q", line)
		}
		pos, err := ParseLSN(f[1])
		if err != nil {
			return nil, err
		}
		out = append(out, Switch{Parent: uint32(tl), Position: pos})
	}
	return out, sc.Err()
}

// Gap names the first missing segment of a chain.
type Gap struct {
	Missing Segment
}

func (g *Gap) Error() string {
	return fmt.Sprintf("segment %d of timeline %d is missing", g.Missing.Number, g.Missing.Timeline)
}

// Next is where the log continues after a timeline: on Timeline, from segment From (the segment holding the switch).
type Next struct {
	Timeline uint32
	From     uint64
}

// Chain checks that every segment from start to newest (a segment number) is present, following timeline
// switches: at the segment of a switch and after it the newer timeline's file is needed. It returns the last segment.
func Chain(start Segment, newest uint64, have func(Segment) bool, next map[uint32]Next) (Segment, error) {
	tl := start.Timeline
	var last Segment
	for n := start.Number; n <= newest; n++ {
		for {
			nx, ok := next[tl]
			if !ok || nx.From > n {
				break
			}
			tl = nx.Timeline
		}
		seg := Segment{Timeline: tl, Number: n}
		if !have(seg) {
			return Segment{}, &Gap{Missing: seg}
		}
		last = seg
	}
	return last, nil
}

// NextFromHistory turns the history file of a timeline into the switch it records: the history file of timeline T
// ends with the line "parent position", meaning the log moved from parent to T at position.
func NextFromHistory(timeline uint32, switches []Switch, segmentSize uint64) (parent uint32, n Next, ok bool) {
	if len(switches) == 0 {
		return 0, Next{}, false
	}
	last := switches[len(switches)-1]
	return last.Parent, Next{Timeline: timeline, From: last.Position / segmentSize}, true
}
