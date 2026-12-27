package rules

import (
	"crypto/ed25519"
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
)

const (
	rulesFile = "rules.json"
	keyFile   = "rules-key.pem"
)

// ErrNoKey means that no rules public key is installed: the agent then applies no rules.
var ErrNoKey = errors.New("no rules public key installed")

// SaveKey checks and stores the rules public key in the data directory.
func SaveKey(dir string, data []byte) error {
	if _, err := ParsePublicKey(data); err != nil {
		return err
	}
	if err := write(filepath.Join(dir, keyFile), data); err != nil {
		return err
	}
	// A key installed by hand ends a key change that was under way (D-249).
	if err := os.Remove(filepath.Join(dir, nextKeyFile)); err != nil && !errors.Is(err, os.ErrNotExist) {
		return err
	}
	return nil
}

// LoadKey reads the stored rules public key (ErrNoKey when there is none).
func LoadKey(dir string) (ed25519.PublicKey, error) {
	data, err := os.ReadFile(filepath.Join(dir, keyFile))
	if errors.Is(err, os.ErrNotExist) {
		return nil, ErrNoKey
	}
	if err != nil {
		return nil, err
	}
	return ParsePublicKey(data)
}

// Save keeps the signed answer whose document was verified, for use without the server.
func Save(dir string, s Signed) error {
	data, err := json.Marshal(s)
	if err != nil {
		return err
	}
	return write(filepath.Join(dir, rulesFile), data)
}

// Load reads the kept answer and verifies it again; os.ErrNotExist when there is none.
func Load(dir string, keys Keys, device string) (Signed, *Document, error) {
	data, err := os.ReadFile(filepath.Join(dir, rulesFile))
	if err != nil {
		return Signed{}, nil, err
	}
	var s Signed
	if err := json.Unmarshal(data, &s); err != nil {
		return Signed{}, nil, err
	}
	d, err := Verify(s, keys, device)
	return s, d, err
}

// write replaces a file as a whole (a crash leaves the old or the new content).
func write(path string, data []byte) error {
	tmp := path + ".new"
	if err := os.WriteFile(tmp, data, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}
