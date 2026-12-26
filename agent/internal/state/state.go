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

// ErrUntrustedDir means that the data directory is controlled by someone other than the service account or the
// administrators (for example a student made it before the agent was installed); the agent then refuses to keep its
// key there. An administrator removes the directory and enrolls again.
var ErrUntrustedDir = errors.New("data directory is not private")

// Prepare is called by enroll and install, which an administrator runs: it makes the data directory if needed,
// refuses one that someone else controls (ErrUntrustedDir), and opens it to the administrators for the moment
// (Windows: SYSTEM and Administrators; elsewhere 0700 of the owner). Close must follow.
func Prepare(dir string) error {
	if err := makeDir(dir); err != nil {
		return err
	}
	if err := checkDir(dir); err != nil {
		return err
	}
	return openDir(dir)
}

// Close leaves the data directory and its files to the service account only (D-171, Windows: SYSTEM only; the
// files inherit it).
func Close(dir string) error {
	return closeDir(dir)
}

// Secure is called when the service starts: the directory must exist and be controlled by nobody else
// (ErrUntrustedDir); it is then closed to the service account again.
func Secure(dir string) error {
	if err := checkDir(dir); err != nil {
		return err
	}
	return closeDir(dir)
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
