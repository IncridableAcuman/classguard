// Package inventory reports the hardware and system inventory and the installed software (FR-INV-001): shortly after the start and then every
// 24 hours, the full facts when they differ from the last accepted report, otherwise only "unchanged". A device that
// is not active yet (409 device_not_active) is asked again after a few minutes; 409 inventory_needed (the server has
// nothing) sends the full facts at once.
package inventory

import (
	"context"
	"crypto/sha256"
	"encoding/json"
	"errors"
	"log/slog"
	"math/rand/v2"
	"net/http"
	"sync"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/sysinfo"
)

const (
	// Every is the rhythm of the regular report, varied by ±10 %.
	Every = 24 * time.Hour
	// FirstDelay lets the first heartbeat activate a new device before the first report.
	FirstDelay = 45 * time.Second
	// NotActiveRetry is the wait while the server says the device is not active.
	NotActiveRetry = 5 * time.Minute
	minBackoff     = time.Minute
	maxBackoff     = time.Hour
)

// Sender sends a report (client.Client).
type Sender interface {
	SendInventory(ctx context.Context, inv client.Inventory) (string, error)
}

// Loop reports until its context ends. Report may also be called by a task (kind inventory, FR-INV-001 "on request").
type Loop struct {
	Sender  Sender
	Collect func() sysinfo.Inventory
	// Protect reads the protection state (FR-INV-002, FR-INV-004); nil sends none.
	Protect func(ctx context.Context) sysinfo.Protection
	Log     *slog.Logger
	// Now and Wait are replaced in tests.
	Now  func() time.Time
	Wait func(ctx context.Context, d time.Duration) bool

	mu       sync.Mutex
	accepted [32]byte // checksum of the facts of the last stored report; zero before
}

// Run reports until ctx ends.
func (l *Loop) Run(ctx context.Context) {
	if l.Now == nil {
		l.Now = time.Now
	}
	if l.Wait == nil {
		l.Wait = wait
	}
	backoff := minBackoff
	next := FirstDelay
	for l.Wait(ctx, next) {
		err := l.Report(ctx)
		var e *client.Error
		switch {
		case err == nil:
			backoff = minBackoff
			next = vary(Every)
		case errors.As(err, &e) && e.Status == http.StatusConflict && e.Code == "device_not_active":
			next = NotActiveRetry
		case errors.As(err, &e) && e.RetryAfter > 0:
			next = e.RetryAfter
		default:
			l.Log.Warn("inventory not sent", "error", err, "retry", backoff)
			next = backoff
			backoff = min(backoff*2, maxBackoff)
		}
	}
}

// Report collects and sends once: "unchanged" when the facts equal the last stored ones, otherwise everything.
func (l *Loop) Report(ctx context.Context) error {
	l.mu.Lock()
	defer l.mu.Unlock()
	inv := l.Collect()
	var protection *sysinfo.Protection
	if l.Protect != nil {
		p := l.Protect(ctx)
		protection = &p
	}
	sum := checksum(inv, protection)
	nowFn := l.Now
	if nowFn == nil {
		nowFn = time.Now
	}
	now := nowFn().UTC().Truncate(time.Second)
	if sum == l.accepted {
		_, err := l.Sender.SendInventory(ctx, client.Inventory{CollectedAt: now, Unchanged: true})
		var e *client.Error
		if !errors.As(err, &e) || e.Code != "inventory_needed" {
			return err
		}
		l.accepted = [32]byte{}
	}
	b := body(inv, now)
	b.Protection = protectionBody(protection, now)
	if _, err := l.Sender.SendInventory(ctx, b); err != nil {
		return err
	}
	l.accepted = sum
	l.Log.Info("inventory sent")
	return nil
}

func body(inv sysinfo.Inventory, at time.Time) client.Inventory {
	b := client.Inventory{CollectedAt: at, HostName: inv.HostName, Manufacturer: inv.Manufacturer, Model: inv.Model,
		SerialNumber: inv.SerialNumber, Processor: inv.Processor, ProcessorCores: inv.ProcessorCores,
		MemoryBytes: inv.MemoryBytes, DiskBytes: inv.DiskBytes, SystemName: inv.SystemName,
		SystemVersion: inv.SystemVersion, SystemBuild: inv.SystemBuild, Architecture: inv.Architecture,
		Unknown: inv.Unknown}
	if inv.Software != nil {
		list := make([]client.Program, len(inv.Software))
		for i, p := range inv.Software {
			list[i] = client.Program{Name: p.Name, Version: p.Version, Publisher: p.Publisher}
		}
		b.Software = &list
	}
	if inv.Adapters != nil {
		list := make([]client.Adapter, len(inv.Adapters))
		for i, a := range inv.Adapters {
			list[i] = client.Adapter{Name: a.Name, MAC: a.MAC, IPv4: a.IPv4}
		}
		b.Networks = &list
	}
	if inv.DiskBytes > 0 {
		free := min(inv.DiskFreeBytes, inv.DiskBytes)
		b.DiskFreeBytes = &free
	}
	return b
}

func protectionBody(p *sysinfo.Protection, now time.Time) *client.Protection {
	if p == nil {
		return nil
	}
	b := &client.Protection{DiskEncryption: p.DiskEncryption, Firewall: p.Firewall, ScreenLock: p.ScreenLock,
		Unknown: p.Unknown}
	if p.UpdatesMissing != nil {
		n := *p.UpdatesMissing
		at := p.UpdatesCheckedAt
		if at.After(now) { // the server refuses a search time after the collection time
			at = now
		}
		b.UpdatesMissing, b.UpdatesCheckedAt = &n, &at
	}
	return b
}

func checksum(inv sysinfo.Inventory, p *sysinfo.Protection) [32]byte {
	data, _ := json.Marshal(struct { // plain values: no error
		Inventory  sysinfo.Inventory
		Protection *sysinfo.Protection
	}{inv, p})
	return sha256.Sum256(data)
}

func vary(d time.Duration) time.Duration {
	return time.Duration(float64(d) * (0.9 + 0.2*rand.Float64()))
}

func wait(ctx context.Context, d time.Duration) bool {
	t := time.NewTimer(d)
	defer t.Stop()
	select {
	case <-ctx.Done():
		return false
	case <-t.C:
		return true
	}
}
