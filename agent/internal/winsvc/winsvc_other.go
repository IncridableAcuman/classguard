//go:build !windows && !linux

package winsvc

import (
	"context"
	"errors"
)

// Name is the service name.
const Name = "ClassGuardAgent"

var errWindowsOnly = errors.New("only on Windows")

func IsService() (bool, error)            { return false, nil }
func Run(func(ctx context.Context)) error { return errWindowsOnly }
func Install(string, string) error        { return errWindowsOnly }
func Uninstall() error                    { return errWindowsOnly }
func Setup(string, string) error          { return errWindowsOnly }
func Stop() error                         { return errWindowsOnly }

// ErrExists: the service is installed already.
var ErrExists = errors.New("already exists")
