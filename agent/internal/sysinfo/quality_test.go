package sysinfo

import (
	"context"
	"errors"
	"net"
	"testing"
	"time"
)

func TestQualityAveragesTheAttemptsThatSucceededAndCountsTheRest(t *testing.T) {
	n := 0
	ms, loss := probe(context.Background(), func(context.Context) (time.Duration, error) {
		n++
		if n == 2 {
			return 0, errors.New("lost")
		}
		return time.Duration(n) * 10 * time.Millisecond, nil
	})
	if ms == nil || *ms != 20 || loss != 33 {
		t.Fatalf("ms %v loss %d", ms, loss)
	}
	ms, loss = probe(context.Background(), func(context.Context) (time.Duration, error) { return 0, errors.New("x") })
	if ms != nil || loss != 100 {
		t.Fatalf("ms %v loss %d", ms, loss)
	}
}

func TestQualityMeasuresTheConnectionToTheServer(t *testing.T) {
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer l.Close()
	go func() {
		for {
			c, err := l.Accept()
			if err != nil {
				return
			}
			c.Close()
		}
	}()
	q := MeasureQuality(context.Background(), l.Addr().String())
	if q.ServerMs == nil || q.ServerLoss != 0 {
		t.Fatalf("%+v", q)
	}
}

func TestAGatewayThatCannotBeEchoedOrNeverAnsweredIsUnknownNotLost(t *testing.T) {
	gatewayAnswered.Store(false)
	// Port 1 on this machine refuses at once; whatever the gateway does here, it has not answered before.
	q := MeasureQuality(context.Background(), "127.0.0.1:1")
	if q.ServerMs != nil || q.ServerLoss != 100 {
		t.Fatalf("server %+v", q)
	}
	if q.HasGateway && !gatewayAnswered.Load() {
		t.Fatalf("a gateway that never answered must not be reported: %+v", q)
	}
}
