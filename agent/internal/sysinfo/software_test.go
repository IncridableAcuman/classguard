package sysinfo

import (
	"reflect"
	"strconv"
	"strings"
	"testing"
)

func TestProgramsAreCleanedUniqueAndSorted(t *testing.T) {
	got := programs([]Program{
		{Name: " Zoom ", Version: "6.1"},
		{Name: "", Version: "1"},
		{Name: "7-Zip\x00", Version: "24.08", Publisher: "Igor Pavlov"},
		{Name: "Zoom", Version: "6.1"},
		{Name: "zoom", Version: "5.0"},
	})
	want := []Program{{Name: "7-Zip", Version: "24.08", Publisher: "Igor Pavlov"}, {Name: "Zoom", Version: "6.1"},
		{Name: "zoom", Version: "5.0"}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("programs = %+v, want %+v", got, want)
	}
	many := make([]Program, MaxPrograms+5)
	for i := range many {
		many[i] = Program{Name: "p" + strconv.Itoa(i), Version: strings.Repeat("1", 1+i%150)}
	}
	if n := len(programs(many)); n != MaxPrograms {
		t.Fatalf("len = %d, want %d", n, MaxPrograms)
	}
}
