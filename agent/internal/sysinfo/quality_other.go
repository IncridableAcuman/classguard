//go:build !linux && !windows

package sysinfo

import (
	"context"
	"net"
	"time"
)

func defaultGateway() net.IP { return nil }

func ping(context.Context, net.IP, time.Duration) (time.Duration, error) {
	return 0, errNoICMP
}
