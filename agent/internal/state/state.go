// Package state keeps what the agent must remember in its private data directory: the server's agent name, the
// trusted certificate authority, and the device identity the server answered at enrollment.
package state

import (
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
	"time"
)

// State is stored as state.json. It never contains the enrollment token or the private key.
type State struct {
	// Server is the agent TLS name of the server (agentAddress, D-161), with an optional port.
	Server string `json:"server"`
	// Address is an optional "host:port" to connect to instead of resolving Server.
	Address    string    `json:"address,omitempty"`
	DeviceID   string    `json:"deviceId,omitempty"`
	EnrolledAt time.Time `json:"enrolledAt,omitzero"`
}

const (
	stateFile = "state.json"
	caFile    = "ca.pem"
)

// ErrNotEnrolled means that the agent has no stored enrollment yet.
var ErrNotEnrolled = errors.New("not enrolled")

// Prepare makes the data directory private (Windows: only SYSTEM; elsewhere 0700) if it does not exist.
func Prepare(dir string) error {
	return makePrivateDir(dir)
}

// Load reads state.json.
func Load(dir string) (State, error) {
	data, err := os.ReadFile(filepath.Join(dir, stateFile))
	if errors.Is(err, os.ErrNotExist) {
		return State{}, ErrNotEnrolled
	}
	if err != nil {
		return State{}, err
	}
	var s State
	if err := json.Unmarshal(data, &s); err != nil {
		return State{}, err
	}
	if s.Server == "" || s.DeviceID == "" {
		return State{}, ErrNotEnrolled
	}
	return s, nil
}

// Save writes state.json atomically.
func Save(dir string, s State) error {
	data, err := json.MarshalIndent(s, "", "  ")
	if err != nil {
		return err
	}
	return write(filepath.Join(dir, stateFile), data)
}

// SaveAuthority keeps the certificate authority given at installation (FR-AGENT-003/3, D-161).
func SaveAuthority(dir string, pemData []byte) error {
	return write(filepath.Join(dir, caFile), pemData)
}

// Authority reads the certificate authority kept by SaveAuthority.
func Authority(dir string) ([]byte, error) {
	return os.ReadFile(filepath.Join(dir, caFile))
}

func write(path string, data []byte) error {
	tmp := path + ".new"
	if err := os.WriteFile(tmp, data, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}
