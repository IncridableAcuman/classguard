package wal

import (
	"errors"
	"testing"
)

const mb16 = 16 << 20

func TestNamesRoundTrip(t *testing.T) {
	s, err := Parse("0000000200000001000000FF", mb16)
	if err != nil || s.Timeline != 2 || s.Number != 0x1FF {
		t.Fatalf("%+v %v", s, err)
	}
	if s.Name(mb16) != "0000000200000001000000FF" {
		t.Fatal(s.Name(mb16))
	}
	if _, err := Parse("000000010000000000000100", mb16); err == nil {
		t.Fatal("segment beyond the log id accepted")
	}
	f, _ := ForLSN(1, "1/2000028", mb16)
	if f.Name(mb16) != "000000010000000100000002" {
		t.Fatal(f.Name(mb16))
	}
	if !IsHistory("00000002.history") || IsSegment("00000002.history") {
		t.Fatal("history name")
	}
}

func TestChainFindsGapsAndFollowsTimelines(t *testing.T) {
	present := map[Segment]bool{{1, 3}: true, {1, 4}: true, {1, 5}: true, {2, 5}: true, {2, 6}: true}
	have := func(s Segment) bool { return present[s] }
	sw, _ := ParseHistory("1\t0/5000100\tno recovery target specified\n")
	parent, nx, ok := NextFromHistory(2, sw, mb16)
	if !ok || parent != 1 || nx.From != 5 {
		t.Fatalf("%d %+v", parent, nx)
	}
	next := map[uint32]Next{parent: nx}
	last, err := Chain(Segment{1, 3}, 6, have, next)
	if err != nil || last != (Segment{2, 6}) {
		t.Fatalf("%+v %v", last, err)
	}
	delete(present, Segment{1, 4})
	_, err = Chain(Segment{1, 3}, 6, have, next)
	var gap *Gap
	if !errors.As(err, &gap) || gap.Missing != (Segment{1, 4}) {
		t.Fatalf("%v", err)
	}
	// Without the newer timeline's copy of the switch segment the chain is broken too.
	present[Segment{1, 4}] = true
	delete(present, Segment{2, 5})
	if _, err := Chain(Segment{1, 3}, 6, have, next); err == nil {
		t.Fatal("missing switch segment accepted")
	}
}
