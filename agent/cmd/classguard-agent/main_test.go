package main

import (
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"uz.classguard/agent/internal/client"
)

func TestValidRoomCodeAcceptsTheShownFormAndItsVariants(t *testing.T) {
	shown := "ABCD-EFGH-IJKL-MNOP-QRST-UVWX-YZ23-4567"
	for _, c := range []string{shown, strings.ToLower(shown), strings.ReplaceAll(shown, "-", ""), strings.ReplaceAll(shown, "-", " ")} {
		if !validRoomCode(c) {
			t.Errorf("refused %q", c)
		}
	}
	for _, c := range []string{"", "ABCD", shown + "A", strings.Replace(shown, "A", "1", 1), strings.Replace(shown, "A", "0", 1),
		strings.Replace(shown, "-", "_", 1), shown + strings.Repeat(" ", 60)} {
		if validRoomCode(c) {
			t.Errorf("accepted %q", c)
		}
	}
}

func TestTheEnrollBodyCarriesEitherTheTokenOrTheRoomCode(t *testing.T) {
	b, _ := json.Marshal(client.EnrollRequest{RoomCode: "ABCD", PublicKey: "k", Name: "PC", OS: "windows", AgentVersion: "1"})
	if strings.Contains(string(b), `"token"`) || !strings.Contains(string(b), `"roomCode":"ABCD"`) {
		t.Fatalf("body %s", b)
	}
	b, _ = json.Marshal(client.EnrollRequest{Token: "t", PublicKey: "k", Name: "PC", OS: "windows", AgentVersion: "1"})
	if strings.Contains(string(b), `"roomCode"`) || !strings.Contains(string(b), `"token":"t"`) {
		t.Fatalf("body %s", b)
	}
}

func TestSetupEnrollsWithTheRoomCodeAndTheFilesBesideTheProgram(t *testing.T) {
	dir := t.TempDir()
	if err := os.WriteFile(filepath.Join(dir, "rules-key.pem"), []byte("k"), 0o600); err != nil {
		t.Fatal(err)
	}
	plan, err := planSetup([]string{"-server", "agent.school.uz", "-room-code", "CODE", "-data", "D"}, dir, false)
	if err != nil {
		t.Fatal(err)
	}
	want := []string{"-server", "agent.school.uz", "-ca", filepath.Join(dir, "server-ca.pem"), "-data", "D",
		"-room-code", "CODE", "-rules-key", filepath.Join(dir, "rules-key.pem")}
	if strings.Join(plan.enrollArgs, " ") != strings.Join(want, " ") {
		t.Fatalf("enroll %v", plan.enrollArgs)
	}
}

func TestSetupOnAnEnrolledComputerKeepsTheDevice(t *testing.T) {
	dir := t.TempDir()
	plan, err := planSetup([]string{"-server", "agent.school.uz", "-room-code", "CODE"}, dir, true)
	if err != nil || plan.enrollArgs != nil || plan.rulesKey != "" {
		t.Fatalf("plan %+v, %v", plan, err)
	}
	// An MSI repair or upgrade runs setup without a code: fine once enrolled.
	if _, err := planSetup(nil, dir, true); err != nil {
		t.Fatal(err)
	}
}

func TestSetupWithoutServerOrCodeOnANewComputerIsRefused(t *testing.T) {
	dir := t.TempDir()
	for _, args := range [][]string{{"-room-code", "C"}, {"-server", "s", "-room-code", "C", "-room-code-file", "f"}} {
		if _, err := planSetup(args, dir, false); err == nil {
			t.Errorf("accepted %v", args)
		}
	}
}

func TestSetupWithoutACodeWaitsForOneAtTheComputer(t *testing.T) {
	dir := t.TempDir()
	plan, err := planSetup([]string{"-server", "agent.school.uz", "-room-code", "", "-address", "", "-data", "D"}, dir, false)
	if err != nil {
		t.Fatal(err)
	}
	want := []string{"-server", "agent.school.uz", "-ca", filepath.Join(dir, "server-ca.pem"), "-data", "D"}
	if !plan.wait || strings.Join(plan.enrollArgs, " ") != strings.Join(want, " ") {
		t.Fatalf("plan %+v", plan)
	}
}
