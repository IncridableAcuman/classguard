package rules

import (
	"crypto/ed25519"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
)

// nextKeyFile holds the next rules public key while the server hands over to it (map 7.17, D-249).
const nextKeyFile = "rules-key-next.pem"

// Keys are the rules public keys this installation trusts: the current one and, during a key change, the next one.
// The next key is learnt only from a document signed by the current key; the first document signed by the next key
// makes it the current one and the old key is forgotten (map 7.17, D-249).
type Keys struct {
	Current ed25519.PublicKey
	Next    ed25519.PublicKey
}

// NextKey is the announcement of the next key inside a signed document.
type NextKey struct {
	KeyID     string `json:"keyId"`
	PublicKey string `json:"publicKey"` // base64 of the 32 raw bytes
}

// KeyID names a key as the server does: the first 16 hexadecimal characters of SHA-256 of the 32 raw bytes.
func KeyID(key ed25519.PublicKey) string {
	sum := sha256.Sum256(key)
	return hex.EncodeToString(sum[:])[:16]
}

// LoadKeys reads the stored current key (ErrNoKey when there is none) and the next key, if one was learnt. A
// damaged next key is ignored: the server announces it again.
func LoadKeys(dir string) (Keys, error) {
	current, err := LoadKey(dir)
	if err != nil {
		return Keys{}, err
	}
	keys := Keys{Current: current}
	if data, err := os.ReadFile(filepath.Join(dir, nextKeyFile)); err == nil {
		if next, err := ParsePublicKey(data); err == nil && !next.Equal(current) {
			keys.Next = next
		}
	}
	return keys, nil
}

// Single is a key set of one key (tests, and the installation before any key change).
func Single(key ed25519.PublicKey) Keys {
	return Keys{Current: key}
}

// IDs are the key ids this installation trusts, current first; sent to the server with each rules request.
func (k Keys) IDs() []string {
	var ids []string
	if k.Current != nil {
		ids = append(ids, KeyID(k.Current))
	}
	if k.Next != nil {
		ids = append(ids, KeyID(k.Next))
	}
	return ids
}

// forID is the key that must have signed a document of this key id: the next key when the id names it, otherwise the
// current key (an empty or unknown id, as older servers send, is checked against the current key; the signature
// decides).
func (k Keys) forID(id string) (ed25519.PublicKey, bool) {
	switch {
	case k.Next != nil && id != "" && strings.EqualFold(id, KeyID(k.Next)):
		return k.Next, true
	case k.Current != nil:
		return k.Current, true
	default:
		return nil, false
	}
}

// ForID is the trusted key that must have signed a document of this key id (D-249); signed device tasks (D-256) are
// checked with it as rules are.
func (k Keys) ForID(id string) (ed25519.PublicKey, bool) {
	return k.forID(id)
}

// Settle keeps what a verified document says about the keys and answers the keys from now on: a document signed by
// the next key makes it the current key; a document that announces a next key stores it. Files are replaced as a
// whole, so a crash leaves either the old or the new state, and both still verify the kept rules.
func (k Keys) Settle(dir string, s Signed, d *Document) (Keys, error) {
	if k.Next != nil && strings.EqualFold(s.KeyID, KeyID(k.Next)) {
		if err := write(filepath.Join(dir, keyFile), []byte(base64.StdEncoding.EncodeToString(k.Next)+"\n")); err != nil {
			return k, fmt.Errorf("rules key: promote the next key: %w", err)
		}
		_ = os.Remove(filepath.Join(dir, nextKeyFile))
		k = Keys{Current: k.Next}
	}
	if d == nil || d.NextKey == nil {
		return k, nil
	}
	raw, err := base64.StdEncoding.DecodeString(d.NextKey.PublicKey)
	if err != nil || len(raw) != ed25519.PublicKeySize {
		return k, errors.New("rules key: the announced next key is not 32 bytes in base64")
	}
	next := ed25519.PublicKey(raw)
	if !strings.EqualFold(KeyID(next), d.NextKey.KeyID) {
		return k, errors.New("rules key: the announced next key does not match its id")
	}
	if next.Equal(k.Current) || next.Equal(k.Next) {
		return k, nil
	}
	if err := write(filepath.Join(dir, nextKeyFile), []byte(d.NextKey.PublicKey+"\n")); err != nil {
		return k, fmt.Errorf("rules key: keep the next key: %w", err)
	}
	k.Next = next
	return k, nil
}
