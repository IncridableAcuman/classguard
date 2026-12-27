package tasks

import (
	"context"
	"errors"
	"strings"
	"testing"
)

func TestTheInventoryTaskSendsTheReportNow(t *testing.T) {
	sent := 0
	s := &System{Inventory: func(context.Context) error { sent++; return nil }}
	if out, err := s.Run(context.Background(), "inventory", ""); err != nil || out != "" || sent != 1 {
		t.Fatalf("out %q err %v sent %d", out, err, sent)
	}
	s.Inventory = func(context.Context) error { return errors.New("server busy") }
	if _, err := s.Run(context.Background(), "inventory", ""); err == nil || !strings.Contains(err.Error(), "server busy") {
		t.Fatalf("err %v", err)
	}
	if _, err := (&System{}).Run(context.Background(), "inventory", ""); err == nil {
		t.Fatal("no inventory loop: want an error")
	}
}
