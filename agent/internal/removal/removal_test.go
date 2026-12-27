package removal

import (
	"crypto/ed25519"
	"encoding/base64"
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
	"testing"
	"time"

	"uz.classguard/agent/internal/rules"
)

const device = "7a252bef-7c8f-441b-83a0-d2e5e1cbc7b7"

func sign(t *testing.T, priv ed25519.PrivateKey, p permit) *Signed {
	t.Helper()
	doc, err := json.Marshal(p)
	if err != nil {
		t.Fatal(err)
	}
	return &Signed{Document: base64.StdEncoding.EncodeToString(doc),
		Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(priv, doc)),
		KeyID:     rules.KeyID(priv.Public().(ed25519.PublicKey))}
}

func TestAKeptPermitAllowsTheRightCodeUntilItExpires(t *testing.T) {
	pub, priv, _ := ed25519.GenerateKey(nil)
	keys := rules.Single(pub)
	dir := t.TempDir()
	now := time.Date(2026, 12, 27, 10, 0, 0, 0, time.UTC)
	if err := Check(dir, keys, device, "ABCD-EFGH-2345", now); !errors.Is(err, ErrNoPermit) {
		t.Errorf("no permit = %v", err)
	}
	p := permit{Purpose: purpose, Format: format, DeviceID: device, CodeHash: Hash(device, "ABCD-EFGH-2345"),
		IssuedAt: now, ExpiresAt: now.Add(24 * time.Hour)}
	if err := Keep(dir, sign(t, priv, p), keys, device); err != nil {
		t.Fatal(err)
	}
	if info, _ := os.Stat(filepath.Join(dir, file)); info.Mode().Perm() != 0o600 {
		t.Errorf("mode %v", info.Mode())
	}
	if err := Check(dir, keys, device, "abcd efgh 2345", now.Add(time.Hour)); err != nil {
		t.Errorf("right code = %v", err)
	}
	if err := Check(dir, keys, device, "ABCD-EFGH-2346", now); !errors.Is(err, ErrCode) {
		t.Errorf("wrong code = %v", err)
	}
	if err := Check(dir, keys, device, "", now); !errors.Is(err, ErrCode) {
		t.Errorf("empty code = %v", err)
	}
	if err := Check(dir, keys, device, "ABCD-EFGH-2345", now.Add(25*time.Hour)); !errors.Is(err, ErrExpired) {
		t.Errorf("expired = %v", err)
	}
	// An answer without a permit removes the kept one (cancelled in the console).
	if err := Keep(dir, nil, keys, device); err != nil {
		t.Fatal(err)
	}
	if err := Check(dir, keys, device, "ABCD-EFGH-2345", now); !errors.Is(err, ErrNoPermit) {
		t.Errorf("after cancel = %v", err)
	}
}

func TestForgedForeignAndOtherPermitsAreRefused(t *testing.T) {
	pub, priv, _ := ed25519.GenerateKey(nil)
	_, other, _ := ed25519.GenerateKey(nil)
	keys := rules.Single(pub)
	now := time.Now()
	good := permit{Purpose: purpose, Format: format, DeviceID: device, CodeHash: Hash(device, "X"), IssuedAt: now,
		ExpiresAt: now.Add(time.Hour)}
	cases := map[string]*Signed{
		"other key":     sign(t, other, good),
		"other device":  sign(t, priv, func() permit { p := good; p.DeviceID = "other"; return p }()),
		"other purpose": sign(t, priv, func() permit { p := good; p.Purpose = "device-task"; return p }()),
	}
	tampered := sign(t, priv, good)
	tampered.Document = base64.StdEncoding.EncodeToString([]byte(`{"purpose":"removal-permit","format":1}`))
	cases["tampered"] = tampered
	for name, s := range cases {
		if err := Keep(t.TempDir(), s, keys, device); err == nil {
			t.Errorf("%s accepted", name)
		}
	}
	// A kept file changed afterwards does not verify either.
	dir := t.TempDir()
	if err := Keep(dir, sign(t, priv, good), keys, device); err != nil {
		t.Fatal(err)
	}
	data, _ := json.Marshal(sign(t, other, good))
	_ = os.WriteFile(filepath.Join(dir, file), data, 0o600)
	if err := Check(dir, keys, device, "X", now); !errors.Is(err, ErrNoPermit) {
		t.Errorf("replaced file = %v", err)
	}
}

func TestTheHashIsTheOneTheServerComputes(t *testing.T) {
	// DeviceRemovalCodesDatabaseTest.theHashIsTheOneTheAgentComputes holds the same value.
	if got := Hash(device, "abcd-efgh-2345"); got != "ff93bf6054a9e6a9409a3ba227d6d671f8cfbc4661237952ebca50e8c099d7a7" {
		t.Errorf("hash = %s", got)
	}
}
