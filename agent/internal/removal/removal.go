// Package removal protects the agent against removal without permission (map 6.15, D-267). An administrator creates a
// one-time removal code for one computer in the console; the server sends this computer, in the heartbeat answer, a
// permit signed with the rules key (Ed25519, key change of D-249 included) that holds the SHA-256 of the device id and
// the code, and its expiry. The agent keeps the verified permit on disk, so the code also works while the computer is
// offline. Removing the agent of an enrolled computer (the MSI or the Debian package run "classguard-agent uninstall")
// needs a code that matches a kept permit for this device that has not expired. Without an answer that carries a
// permit the kept one is deleted (the code was cancelled, used up by time or replaced).
package removal

import (
	"bytes"
	"crypto/ed25519"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	"uz.classguard/agent/internal/rules"
)

const (
	purpose = "removal-permit"
	format  = 1
	file    = "removal.json"
)

// Signed is the permit as the server sends it: the exact document bytes in base64, the signature and the key id.
type Signed struct {
	Document  string `json:"document"`
	Signature string `json:"signature"`
	KeyID     string `json:"keyId"`
}

type permit struct {
	Purpose   string    `json:"purpose"`
	Format    int       `json:"format"`
	DeviceID  string    `json:"deviceId"`
	CodeHash  string    `json:"codeHash"`
	IssuedAt  time.Time `json:"issuedAt"`
	ExpiresAt time.Time `json:"expiresAt"`
}

var (
	// ErrNoPermit: no removal code was created for this computer, or the computer has not received it yet.
	ErrNoPermit = errors.New("no removal code has reached this computer; create one on the device page of the console, wait until the computer is online for a minute, then try again")
	// ErrCode: the code does not match.
	ErrCode = errors.New("the removal code is wrong")
	// ErrExpired: the code's time is over.
	ErrExpired = errors.New("the removal code has expired; create a new one in the console")
)

// Normalize gives the code as it is hashed: capital letters and digits only (dashes and spaces dropped).
func Normalize(code string) string {
	var b strings.Builder
	for _, r := range strings.ToUpper(code) {
		if (r >= 'A' && r <= 'Z') || (r >= '0' && r <= '9') {
			b.WriteRune(r)
		}
	}
	return b.String()
}

// Hash is the SHA-256 (hex) of "<device id>:<normalized code>", as the server computes it.
func Hash(deviceID, code string) string {
	sum := sha256.Sum256([]byte(deviceID + ":" + Normalize(code)))
	return hex.EncodeToString(sum[:])
}

func verify(s Signed, keys rules.Keys, deviceID string) (permit, error) {
	var p permit
	key, ok := keys.ForID(s.KeyID)
	if !ok {
		return p, fmt.Errorf("removal permit: key %q not known", s.KeyID)
	}
	doc, err1 := base64.StdEncoding.DecodeString(s.Document)
	sig, err2 := base64.StdEncoding.DecodeString(s.Signature)
	if err1 != nil || err2 != nil || !ed25519.Verify(key, doc, sig) {
		return p, errors.New("removal permit: signature does not verify")
	}
	dec := json.NewDecoder(bytes.NewReader(doc))
	if err := dec.Decode(&p); err != nil {
		return p, fmt.Errorf("removal permit: %w", err)
	}
	if p.Purpose != purpose || p.Format != format {
		return p, errors.New("removal permit: not a removal permit of a known format")
	}
	if p.DeviceID != deviceID {
		return p, errors.New("removal permit: for another device")
	}
	if len(p.CodeHash) != 64 {
		return p, errors.New("removal permit: no code")
	}
	return p, nil
}

// Keep verifies the permit of a heartbeat answer and writes it to dir; nil removes a kept permit.
func Keep(dir string, s *Signed, keys rules.Keys, deviceID string) error {
	path := filepath.Join(dir, file)
	if s == nil {
		if err := os.Remove(path); err != nil && !errors.Is(err, os.ErrNotExist) {
			return err
		}
		return nil
	}
	if _, err := verify(*s, keys, deviceID); err != nil {
		return err
	}
	data, err := json.Marshal(s)
	if err != nil {
		return err
	}
	if current, err := os.ReadFile(path); err == nil && bytes.Equal(current, data) {
		return nil
	}
	tmp := path + ".tmp"
	if err := os.WriteFile(tmp, data, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}

// Check allows the removal when code matches the kept permit of this device and the permit has not expired.
func Check(dir string, keys rules.Keys, deviceID, code string, now time.Time) error {
	data, err := os.ReadFile(filepath.Join(dir, file))
	if errors.Is(err, os.ErrNotExist) {
		return ErrNoPermit
	}
	if err != nil {
		return err
	}
	var s Signed
	if err := json.Unmarshal(data, &s); err != nil {
		return ErrNoPermit
	}
	p, err := verify(s, keys, deviceID)
	if err != nil {
		return fmt.Errorf("%w (%v)", ErrNoPermit, err)
	}
	if Normalize(code) == "" || Hash(deviceID, code) != p.CodeHash {
		return ErrCode
	}
	if !now.Before(p.ExpiresAt) {
		return ErrExpired
	}
	return nil
}
