package sysinfo

import (
	"context"
	"errors"
	"net"
	"sync/atomic"
	"time"
)

// Network quality (D-281): how long a connection to the ClassGuard server takes and how many attempts fail, and the
// same for an echo to the local gateway. It tells a slow network from a slow computer. Three small attempts each, at
// most a few seconds; nothing about sites or traffic.

// QualityTries is the number of attempts to each end.
const QualityTries = 3

// Quality is one measurement; a nil time means no attempt succeeded or the end is unknown.
type Quality struct {
	ServerMs    *float64
	ServerLoss  int // percent of failed attempts
	GatewayMs   *float64
	GatewayLoss int
	HasGateway  bool
}

// errNoICMP: this computer does not let the agent send echoes at all; the gateway is then unknown, not lost.
var errNoICMP = errors.New("no ICMP socket")

// gatewayAnswered: the gateway answered an echo since the agent started. Until it does the gateway is unknown: many
// routers ignore echoes, and that is no lost data.
var gatewayAnswered atomic.Bool

// MeasureQuality measures both ends; server is host:port of the agent endpoint.
func MeasureQuality(ctx context.Context, server string) Quality {
	q := Quality{}
	q.ServerMs, q.ServerLoss = probe(ctx, func(ctx context.Context) (time.Duration, error) {
		start := time.Now()
		d := net.Dialer{Timeout: 2 * time.Second}
		c, err := d.DialContext(ctx, "tcp", server)
		if err != nil {
			return 0, err
		}
		took := time.Since(start)
		_ = c.Close()
		return took, nil
	})
	if gw := defaultGateway(); gw != nil {
		blocked := false
		ms, loss := probe(ctx, func(ctx context.Context) (time.Duration, error) {
			d, err := ping(ctx, gw, time.Second)
			if errors.Is(err, errNoICMP) {
				blocked = true
			}
			return d, err
		})
		if ms != nil {
			gatewayAnswered.Store(true)
		}
		if !blocked && gatewayAnswered.Load() {
			q.HasGateway, q.GatewayMs, q.GatewayLoss = true, ms, loss
		}
	}
	return q
}

// probe runs the attempts and answers the average time of those that succeeded and the share that failed.
func probe(ctx context.Context, try func(context.Context) (time.Duration, error)) (*float64, int) {
	var sum time.Duration
	ok := 0
	for i := 0; i < QualityTries; i++ {
		if ctx.Err() != nil {
			break
		}
		if d, err := try(ctx); err == nil {
			sum += d
			ok++
		}
	}
	loss := (QualityTries - ok) * 100 / QualityTries
	if ok == 0 {
		return nil, loss
	}
	ms := float64(sum.Microseconds()) / 1000 / float64(ok)
	ms = float64(int(ms*10+0.5)) / 10
	return &ms, loss
}
