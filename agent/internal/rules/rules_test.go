package rules

import (
	"crypto/ed25519"
	"crypto/rand"
	"crypto/x509"
	"encoding/base64"
	"encoding/json"
	"encoding/pem"
	"errors"
	"testing"
	"time"
)

const device = "6f1c2d3e-0000-4000-8000-000000000001"

// sign builds a document like the server's (keys sorted by encoding/json) and signs it.
func sign(t *testing.T, key ed25519.PrivateKey, change func(map[string]any)) Signed {
	t.Helper()
	outside := "s-2/3"
	doc := map[string]any{
		"format": 1, "organizationId": "o-1", "deviceId": device, "checksum": "c1", "issuedAt": "2026-12-28T03:00:00.000Z",
		"room": map[string]any{"id": "r-1", "name": "Room 21"}, "timeZone": "Asia/Tashkent", "outsideLessons": outside,
		"lessons": []any{map[string]any{"weekday": 1, "start": "08:30", "end": "09:15", "ruleSet": "s-1/1"}},
		"ruleSets": map[string]any{
			"s-1/1": map[string]any{"name": "Lessons", "mode": "allow_only", "domains": []string{"kundalik.com"}, "pages": []string{}},
			"s-2/3": map[string]any{"name": "Breaks", "mode": "block", "domains": []string{"games.example"}, "pages": []string{"youtube.com/shorts"}},
		},
	}
	if change != nil {
		change(doc)
	}
	data, err := json.Marshal(doc)
	if err != nil {
		t.Fatal(err)
	}
	return Signed{Format: 1, KeyID: "k", Checksum: doc["checksum"].(string),
		Document: base64.StdEncoding.EncodeToString(data), Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(key, data))}
}

func keys(t *testing.T) (ed25519.PublicKey, ed25519.PrivateKey) {
	public, private, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	return public, private
}

func TestVerifyAcceptsOnlyTheInstalledKeyThisDeviceAndAnIntactDocument(t *testing.T) {
	public, private := keys(t)
	d, err := Verify(sign(t, private, nil), Single(public), device)
	if err != nil {
		t.Fatal(err)
	}
	if d.Room.Name != "Room 21" || *d.OutsideLessons != "s-2/3" || d.RuleSets["s-1/1"].Mode != "allow_only" {
		t.Fatalf("read %+v", d)
	}
	other, _ := keys(t)
	if _, err := Verify(sign(t, private, nil), Single(other), device); !errors.Is(err, ErrSignature) {
		t.Fatalf("another key: %v", err)
	}
	tampered := sign(t, private, nil)
	raw, _ := base64.StdEncoding.DecodeString(tampered.Document)
	raw[len(raw)-5] ^= 1
	tampered.Document = base64.StdEncoding.EncodeToString(raw)
	if _, err := Verify(tampered, Single(public), device); !errors.Is(err, ErrSignature) {
		t.Fatalf("tampered: %v", err)
	}
	if _, err := Verify(sign(t, private, nil), Single(public), "6f1c2d3e-0000-4000-8000-000000000002"); err == nil {
		t.Fatal("a document for another device was accepted")
	}
	for name, change := range map[string]func(map[string]any){
		"format":    func(m map[string]any) { m["format"] = 2 },
		"zone":      func(m map[string]any) { m["timeZone"] = "Mars/Base" },
		"reference": func(m map[string]any) { m["outsideLessons"] = "s-9/1" },
		"time": func(m map[string]any) {
			m["lessons"] = []any{map[string]any{"weekday": 1, "start": "09:15", "end": "08:30", "ruleSet": "s-1/1"}}
		},
		"weekday": func(m map[string]any) {
			m["lessons"] = []any{map[string]any{"weekday": 8, "start": "08:00", "end": "08:30", "ruleSet": "s-1/1"}}
		},
	} {
		if _, err := Verify(sign(t, private, change), Single(public), device); err == nil {
			t.Errorf("%s: accepted", name)
		}
	}
	bad := sign(t, private, nil)
	bad.Checksum = "c2"
	if _, err := Verify(bad, Single(public), device); err == nil {
		t.Error("a checksum other than the signed one was accepted")
	}
}

func TestAtPicksTheRunningLessonElseTheRulesOutsideLessons(t *testing.T) {
	public, private := keys(t)
	d, err := Verify(sign(t, private, nil), Single(public), device)
	if err != nil {
		t.Fatal(err)
	}
	tashkent, _ := time.LoadLocation("Asia/Tashkent")
	at := func(day, hour, minute int) time.Time { return time.Date(2026, 12, day, hour, minute, 0, 0, tashkent) } // 28 = Monday
	cases := []struct {
		now   time.Time
		key   string
		until time.Time
	}{
		{at(28, 8, 29), "s-2/3", at(28, 8, 30)},
		{at(28, 8, 30), "s-1/1", at(28, 9, 15)},
		{at(28, 9, 14), "s-1/1", at(28, 9, 15)},
		{at(28, 9, 15), "s-2/3", at(28+7, 8, 30)},
		{at(27, 23, 0), "s-2/3", at(28, 8, 30)}, // Sunday
		{at(29, 8, 40), "s-2/3", at(28+7, 8, 30)},
	}
	for _, c := range cases {
		a := d.At(c.now.UTC())
		if a.Key != c.key || !a.Until.Equal(c.until) {
			t.Errorf("%s: got %s until %s, want %s until %s", c.now, a.Key, a.Until.In(tashkent), c.key, c.until)
		}
	}
	none, err := Verify(sign(t, private, func(m map[string]any) {
		m["outsideLessons"] = nil
		m["lessons"] = []any{}
	}), Single(public), device)
	if err != nil {
		t.Fatal(err)
	}
	if a := none.At(at(28, 8, 40)); a.Set != nil {
		t.Errorf("no rules expected, got %s", a.Key)
	}
}

func TestStoreKeepsTheKeyAndTheRulesAndVerifiesThemAgain(t *testing.T) {
	dir := t.TempDir()
	public, private := keys(t)
	if _, err := LoadKey(dir); !errors.Is(err, ErrNoKey) {
		t.Fatalf("no key yet: %v", err)
	}
	der, _ := x509.MarshalPKIXPublicKey(public)
	if err := SaveKey(dir, pem.EncodeToMemory(&pem.Block{Type: "PUBLIC KEY", Bytes: der})); err != nil {
		t.Fatal(err)
	}
	if err := SaveKey(dir, []byte("not a key")); err == nil {
		t.Fatal("a bad key was stored")
	}
	loaded, err := LoadKey(dir)
	if err != nil || !loaded.Equal(public) {
		t.Fatalf("key: %v", err)
	}
	raw, err := ParsePublicKey([]byte(base64.StdEncoding.EncodeToString(public)))
	if err != nil || !raw.Equal(public) {
		t.Fatalf("raw key: %v", err)
	}
	if err := Save(dir, sign(t, private, nil)); err != nil {
		t.Fatal(err)
	}
	if _, d, err := Load(dir, Single(loaded), device); err != nil || d.Checksum != "c1" {
		t.Fatalf("load: %v", err)
	}
	other, _ := keys(t)
	if _, _, err := Load(dir, Single(other), device); !errors.Is(err, ErrSignature) {
		t.Fatalf("kept rules with another key: %v", err)
	}
}
