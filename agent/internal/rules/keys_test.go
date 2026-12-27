package rules

import (
	"crypto/ed25519"
	"encoding/base64"
	"errors"
	"os"
	"path/filepath"
	"testing"
)

// signedBy signs a document with key, names that key, and optionally announces next.
func signedBy(t *testing.T, public ed25519.PublicKey, private ed25519.PrivateKey, next ed25519.PublicKey, nextID string) Signed {
	t.Helper()
	s := sign(t, private, func(m map[string]any) {
		if next != nil {
			m["nextKey"] = map[string]any{"keyId": nextID, "publicKey": base64.StdEncoding.EncodeToString(next)}
		}
	})
	s.KeyID = KeyID(public)
	return s
}

func TestAKeyChangeLearnsTheNextKeyThenMakesItCurrentAndForgetsTheOldOne(t *testing.T) {
	dir := t.TempDir()
	oldPublic, oldPrivate := keys(t)
	newPublic, newPrivate := keys(t)
	if err := SaveKey(dir, []byte(base64.StdEncoding.EncodeToString(oldPublic))); err != nil {
		t.Fatal(err)
	}
	k, err := LoadKeys(dir)
	if err != nil || k.Next != nil || len(k.IDs()) != 1 || k.IDs()[0] != KeyID(oldPublic) {
		t.Fatalf("installed keys: %v %v", k.IDs(), err)
	}

	// Before the announcement, the new key is not trusted.
	if _, err := Verify(signedBy(t, newPublic, newPrivate, nil, ""), k, device); !errors.Is(err, ErrSignature) {
		t.Fatalf("new key before the announcement: %v", err)
	}

	// The old key announces the new one.
	announced := signedBy(t, oldPublic, oldPrivate, newPublic, KeyID(newPublic))
	d, err := Verify(announced, k, device)
	if err != nil || d.NextKey == nil {
		t.Fatalf("announcement: %v", err)
	}
	if k, err = k.Settle(dir, announced, d); err != nil {
		t.Fatal(err)
	}
	if ids := k.IDs(); len(ids) != 2 || ids[1] != KeyID(newPublic) {
		t.Fatalf("after the announcement: %v", ids)
	}
	// It survives a restart.
	if again, err := LoadKeys(dir); err != nil || !again.Next.Equal(newPublic) {
		t.Fatalf("reloaded: %v", err)
	}
	// Documents of both keys verify while the change runs.
	if _, err := Verify(signedBy(t, oldPublic, oldPrivate, newPublic, KeyID(newPublic)), k, device); err != nil {
		t.Fatalf("old key during the change: %v", err)
	}
	first := signedBy(t, newPublic, newPrivate, nil, "")
	d, err = Verify(first, k, device)
	if err != nil {
		t.Fatalf("new key during the change: %v", err)
	}

	// The first document of the new key makes it current; the old key is forgotten.
	if k, err = k.Settle(dir, first, d); err != nil {
		t.Fatal(err)
	}
	if !k.Current.Equal(newPublic) || k.Next != nil {
		t.Fatalf("after the switch: %v", k.IDs())
	}
	if _, err := os.Stat(filepath.Join(dir, nextKeyFile)); !errors.Is(err, os.ErrNotExist) {
		t.Fatalf("next key file still there: %v", err)
	}
	reloaded, err := LoadKeys(dir)
	if err != nil || !reloaded.Current.Equal(newPublic) || reloaded.Next != nil {
		t.Fatalf("reloaded after the switch: %v", err)
	}
	if _, err := Verify(signedBy(t, oldPublic, oldPrivate, nil, ""), reloaded, device); !errors.Is(err, ErrSignature) {
		t.Fatalf("old key after the switch: %v", err)
	}
}

func TestAWrongAnnouncementIsNotKeptAndAKeyInstalledByHandEndsTheChange(t *testing.T) {
	dir := t.TempDir()
	public, private := keys(t)
	next, _ := keys(t)
	if err := SaveKey(dir, []byte(base64.StdEncoding.EncodeToString(public))); err != nil {
		t.Fatal(err)
	}
	k, _ := LoadKeys(dir)
	wrong := signedBy(t, public, private, next, "0000000000000000")
	d, err := Verify(wrong, k, device)
	if err != nil {
		t.Fatal(err)
	}
	if after, err := k.Settle(dir, wrong, d); err == nil || after.Next != nil {
		t.Fatalf("a next key with a wrong id was kept: %v", err)
	}

	right := signedBy(t, public, private, next, KeyID(next))
	d, _ = Verify(right, k, device)
	if k, err = k.Settle(dir, right, d); err != nil || k.Next == nil {
		t.Fatalf("announcement: %v", err)
	}
	if err := SaveKey(dir, []byte(base64.StdEncoding.EncodeToString(public))); err != nil {
		t.Fatal(err)
	}
	if again, _ := LoadKeys(dir); again.Next != nil {
		t.Fatal("a key installed by hand kept the next key")
	}
}
