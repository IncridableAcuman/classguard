package devicekey

import (
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/sha256"
	"crypto/x509"
	"encoding/base64"
	"encoding/hex"
	"errors"
	"os"
	"path/filepath"
	"runtime"
	"testing"
)

func TestAKeyIsP256SelfSignedAndItsFingerprintIsTheServersConstruction(t *testing.T) {
	k, err := Generate()
	if err != nil {
		t.Fatal(err)
	}
	if k.Private.Curve != elliptic.P256() {
		t.Fatal("not P-256")
	}
	if err := k.Certificate.CheckSignature(k.Certificate.SignatureAlgorithm, k.Certificate.RawTBSCertificate, k.Certificate.Signature); err != nil {
		t.Fatalf("not self-signed: %v", err)
	}
	der, _ := base64.StdEncoding.DecodeString(k.PublicKeyBase64())
	pub, err := x509.ParsePKIXPublicKey(der)
	if err != nil || !pub.(*ecdsa.PublicKey).Equal(&k.Private.PublicKey) {
		t.Fatal("publicKey is not the DER SubjectPublicKeyInfo of the key")
	}
	sum := sha256.Sum256(der)
	if k.Fingerprint() != hex.EncodeToString(sum[:]) || len(k.Fingerprint()) != 64 {
		t.Fatal("fingerprint")
	}
}

func TestSaveAndLoadGiveTheSameKeyAndTheFilesAreOwnerOnly(t *testing.T) {
	dir := t.TempDir()
	if _, err := Load(dir, Default()); !errors.Is(err, ErrNoKey) {
		t.Fatalf("empty directory: %v", err)
	}
	k, _ := Generate()
	if err := k.Save(dir, Default()); err != nil {
		t.Fatal(err)
	}
	loaded, err := Load(dir, Default())
	if err != nil {
		t.Fatal(err)
	}
	if loaded.Fingerprint() != k.Fingerprint() || !loaded.Private.Equal(k.Private) {
		t.Fatal("another key after loading")
	}
	if runtime.GOOS != "windows" {
		for _, name := range []string{keyFile, certFile} {
			info, _ := os.Stat(filepath.Join(dir, name))
			if info.Mode().Perm() != 0o600 {
				t.Fatalf("%s mode %v", name, info.Mode().Perm())
			}
		}
	}
}

func TestACertificateOfAnotherKeyIsRefused(t *testing.T) {
	dir := t.TempDir()
	a, _ := Generate()
	b, _ := Generate()
	_ = a.Save(dir, Default())
	other := t.TempDir()
	_ = b.Save(other, Default())
	data, _ := os.ReadFile(filepath.Join(other, certFile))
	_ = os.WriteFile(filepath.Join(dir, certFile), data, 0o600)
	if _, err := Load(dir, Default()); err == nil {
		t.Fatal("a foreign certificate was accepted")
	}
}
