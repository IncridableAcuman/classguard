//go:build !linux && !windows

package sysinfo

import (
	"context"
	"time"
)

func readEvents(context.Context, time.Time, time.Time) *Events { return nil }
