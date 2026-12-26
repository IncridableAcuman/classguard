// Package devicekey makes and keeps the device key of ADR-008 (D-156): an ECDSA P-256 key made on the device,
// presented in the TLS handshake as one self-signed certificate. The private key never leaves the device; on disk it
// is protected by a Protector (Windows: DPAPI of the machine, D-171).
package devicekey

import (
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/base64"
	"encoding/hex"
	"encoding/pem"
	"errors"
	"fmt"
	"math/big"
	"os"
	"path/filepath"
	"time"
)

// Protector seals the private key before it is written and opens it after it is read.
type Protector interface {
	Seal(plain []byte) ([]byte, error)
	Open(sealed []byte) ([]byte, error)
	// Kind is reported as keyProtection (FR-AGENT-002/3), for example "file".
	Kind() string
}

// Key is the device key with its self-signed certificate.
type Key struct {
	Private     *ecdsa.PrivateKey
	Certificate *x509.Certificate
	der         []byte
}

const (
	keyFile  = "device.key"
	certFile = "device.crt"
)

// Generate makes a new P-256 key and a self-signed certificate valid for 10 years; the server trusts the key, never
// the certificate's contents (D-156).
func Generate() (*Key, error) {
	priv, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		return nil, err
	}
	serial, err := rand.Int(rand.Reader, new(big.Int).Lsh(big.NewInt(1), 120))
	if err != nil {
		return nil, err
	}
	now := time.Now().Add(-time.Hour)
	template := &x509.Certificate{
		SerialNumber:          serial,
		Subject:               pkix.Name{CommonName: "ClassGuard device"},
		NotBefore:             now,
		NotAfter:              now.AddDate(10, 0, 0),
		KeyUsage:              x509.KeyUsageDigitalSignature,
		ExtKeyUsage:           []x509.ExtKeyUsage{x509.ExtKeyUsageClientAuth},
		BasicConstraintsValid: true,
	}
	der, err := x509.CreateCertificate(rand.Reader, template, template, &priv.PublicKey, priv)
	if err != nil {
		return nil, err
	}
	cert, err := x509.ParseCertificate(der)
	if err != nil {
		return nil, err
	}
	return &Key{Private: priv, Certificate: cert, der: der}, nil
}

// PublicKeyBase64 is the Base64 of the DER SubjectPublicKeyInfo, as POST /agent/v1/enroll expects it.
func (k *Key) PublicKeyBase64() string {
	return base64.StdEncoding.EncodeToString(k.Certificate.RawSubjectPublicKeyInfo)
}

// Fingerprint is SHA-256 over the DER SubjectPublicKeyInfo, 64 lower-case hex characters, as the server stores it.
func (k *Key) Fingerprint() string {
	sum := sha256.Sum256(k.Certificate.RawSubjectPublicKeyInfo)
	return hex.EncodeToString(sum[:])
}

// TLSCertificate is the key and certificate for the client side of the TLS handshake.
func (k *Key) TLSCertificate() tls.Certificate {
	return tls.Certificate{Certificate: [][]byte{k.der}, PrivateKey: k.Private, Leaf: k.Certificate}
}

// Save writes the sealed private key and the certificate into dir, readable only by the owner (the directory itself
// is made private by package state).
func (k *Key) Save(dir string, p Protector) error {
	return k.SaveAs(dir, "device", p)
}

// SaveAs stores the key under another name ("next" during a renewal, "previous" for 7 days after it; FR-AGENT-004).
func (k *Key) SaveAs(dir, name string, p Protector) error {
	pkcs8, err := x509.MarshalPKCS8PrivateKey(k.Private)
	if err != nil {
		return err
	}
	sealed, err := p.Seal(pkcs8)
	clear(pkcs8)
	if err != nil {
		return fmt.Errorf("seal device key: %w", err)
	}
	if err := writePrivate(filepath.Join(dir, name+".key"), sealed); err != nil {
		return err
	}
	return writePrivate(filepath.Join(dir, name+".crt"), pem.EncodeToMemory(&pem.Block{Type: "CERTIFICATE", Bytes: k.der}))
}

// ErrNoKey means that no key was saved in the directory yet.
var ErrNoKey = errors.New("no device key")

// Load reads the key saved by Save and checks that the certificate belongs to it.
func Load(dir string, p Protector) (*Key, error) {
	return LoadAs(dir, "device", p)
}

// LoadAs reads the key stored under the name; ErrNoKey when there is none.
func LoadAs(dir, name string, p Protector) (*Key, error) {
	sealed, err := os.ReadFile(filepath.Join(dir, name+".key"))
	if errors.Is(err, os.ErrNotExist) {
		return nil, ErrNoKey
	}
	if err != nil {
		return nil, err
	}
	pkcs8, err := p.Open(sealed)
	if err != nil {
		return nil, fmt.Errorf("open device key: %w", err)
	}
	parsed, err := x509.ParsePKCS8PrivateKey(pkcs8)
	clear(pkcs8)
	if err != nil {
		return nil, err
	}
	priv, ok := parsed.(*ecdsa.PrivateKey)
	if !ok || priv.Curve != elliptic.P256() {
		return nil, errors.New("device key is not P-256")
	}
	certPEM, err := os.ReadFile(filepath.Join(dir, name+".crt"))
	if err != nil {
		return nil, err
	}
	block, _ := pem.Decode(certPEM)
	if block == nil || block.Type != "CERTIFICATE" {
		return nil, errors.New("device certificate unreadable")
	}
	cert, err := x509.ParseCertificate(block.Bytes)
	if err != nil {
		return nil, err
	}
	pub, ok := cert.PublicKey.(*ecdsa.PublicKey)
	if !ok || !pub.Equal(&priv.PublicKey) {
		return nil, errors.New("device certificate does not match the key")
	}
	return &Key{Private: priv, Certificate: cert, der: block.Bytes}, nil
}

// RemoveAs deletes the key stored under the name; no key is no error.
func RemoveAs(dir, name string) error {
	for _, f := range []string{name + ".key", name + ".crt"} {
		if err := os.Remove(filepath.Join(dir, f)); err != nil && !errors.Is(err, os.ErrNotExist) {
			return err
		}
	}
	return nil
}

// Sign returns the ECDSA (SHA-256, ASN.1 DER) signature of the message with this key: the proof of possession of a
// new key in a renewal.
func (k *Key) Sign(message []byte) ([]byte, error) {
	sum := sha256.Sum256(message)
	return ecdsa.SignASN1(rand.Reader, k.Private, sum[:])
}

func writePrivate(path string, data []byte) error {
	tmp := path + ".new"
	if err := os.WriteFile(tmp, data, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}
