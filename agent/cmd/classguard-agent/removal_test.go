package main

import (
	"path/filepath"
	"strings"
	"testing"

	"uz.classguard/agent/internal/state"
)

func TestRemovalOfAnEnrolledComputerNeedsTheCode(t *testing.T) {
	dir := filepath.Join(t.TempDir(), "data")
	if err := allowRemoval([]string{"-data", dir}); err != nil {
		t.Errorf("never enrolled: %v", err)
	}
	if err := state.Prepare(dir); err != nil {
		t.Fatal(err)
	}
	if err := allowRemoval([]string{"-data", dir}); err != nil {
		t.Errorf("not enrolled: %v", err)
	}
	if err := state.Save(dir, state.State{Server: "agent.school.uz", DeviceID: "d-1"}); err != nil {
		t.Fatal(err)
	}
	if err := allowRemoval([]string{"-data", dir}); err == nil || !strings.Contains(err.Error(), "removal code") {
		t.Errorf("enrolled without a code: %v", err)
	}
	if err := allowRemoval([]string{"-data", dir, "-code", "ABCD-EFGH-2345"}); err == nil ||
		!strings.Contains(err.Error(), "removal refused") {
		t.Errorf("enrolled without a permit: %v", err)
	}
}
