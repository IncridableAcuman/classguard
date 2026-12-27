//go:build !windows && !linux

package settings

import (
	"context"
	"encoding/json"
)

// other reports every setting as not supported: the agent manages device settings on Windows and Linux only.
type other struct{}

// Default is the system of this computer.
func Default() System {
	return other{}
}

func (other) Desired(string, json.RawMessage) (string, error) {
	return "", nil
}

func (other) Read(context.Context, string) (string, error) {
	return "", ErrUnsupported
}

func (other) Write(context.Context, string, string) error {
	return ErrUnsupported
}

func (other) RemoteAccess(context.Context) ([]string, error) {
	return nil, nil
}
