//go:build !windows

package sysinfo

import (
	"reflect"
	"strings"
	"testing"
)

func TestDpkgInstalledListsOnlyInstalledPackages(t *testing.T) {
	status := `Package: firefox
Status: install ok installed
Maintainer: Someone <someone@example.org>
Version: 133.0+build1
Description: browser
 long text: with a colon

Package: old-tool
Status: deinstall ok config-files
Version: 1.0

Package: zsh
Status: install ok installed
Version: 5.9-6`
	got, err := dpkgInstalled(strings.NewReader(status))
	if err != nil {
		t.Fatal(err)
	}
	want := []Program{{Name: "firefox", Version: "133.0+build1"}, {Name: "zsh", Version: "5.9-6"}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("got %+v, want %+v", got, want)
	}
}
