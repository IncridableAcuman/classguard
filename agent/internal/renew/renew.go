// Package renew renews the device credential (FR-AGENT-004, device map 13.14).
//
// When the present key is older than 30 days the agent makes a new key, stores it as "next", and asks the server for
// a new credential over TLS with the present key, proving possession of the new key by its signature. Then it uses the
// new key once (confirm), which ends the old credential on the server, and only then makes the new key its device key.
// The old key is kept as "previous" for 7 days and then deleted. An interrupted renewal leaves the old key working:
// the next step tries to confirm the stored "next" key, and drops it when the server does not know it.
package renew

import (
	"context"
	"crypto/tls"
	"encoding/base64"
	"errors"
	"os"
	"path/filepath"
	"sync"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/devicekey"
)

const (
	// Due is the age of the credential after which it is renewed (FR-AGENT-004 precondition).
	Due = 30 * 24 * time.Hour
	// KeepPrevious is how long the earlier key is kept after a renewal.
	KeepPrevious = 7 * 24 * time.Hour
	// Every is how often the loop looks.
	Every = 6 * time.Hour
	// keyAge corrects the certificate start: devicekey.Generate starts certificates one hour in the past.
	keyAge = time.Hour
)

// Server is the part of the client the renewal uses.
type Server interface {
	RenewCredential(ctx context.Context, r client.Renewal) (client.Renewed, error)
	ConfirmCredential(ctx context.Context) error
	SetCertificate(device tls.Certificate)
}

// Renewer keeps the device key fresh.
type Renewer struct {
	Dir        string
	Protector  devicekey.Protector
	Server     Server
	Device     string
	Current    *devicekey.Key
	Now        func() time.Time
	Generate   func() (*devicekey.Key, error)
	Log        func(msg string, args ...any)
	Protection string
	// Hold, when set and true, postpones the renewal: a new version on trial does not renew (FR-AGENT-008/4).
	Hold func() bool

	mu       sync.Mutex
	fallback fallback
	force    bool          // renew at the next step even before 30 days (the server accepted the earlier key)
	wake     chan struct{} // makes Run step at once
}

// ProofText is the text the new key signs (the same as the server's DeviceCredentialRenewal.proofText).
func ProofText(device, oldFingerprint, newFingerprint string) string {
	return "classguard-renew-v1\n" + device + "\n" + oldFingerprint + "\n" + newFingerprint
}

// Step does what is due now; it returns true when the device key changed.
func (r *Renewer) Step(ctx context.Context) (bool, error) {
	if r.Hold != nil && r.Hold() {
		return false, nil
	}
	r.mu.Lock()
	defer r.mu.Unlock()
	if r.fallback.using != nil {
		return false, nil // the earlier key is being tried after a 401: no renewal with the refused key
	}
	r.dropOldPrevious()
	next, err := devicekey.LoadAs(r.Dir, "next", r.Protector)
	switch {
	case err == nil:
		return r.confirm(ctx, next)
	case !errors.Is(err, devicekey.ErrNoKey):
		_ = devicekey.RemoveAs(r.Dir, "next")
	}
	if !r.force && r.now().Sub(r.Current.Certificate.NotBefore.Add(keyAge)) < Due {
		return false, nil
	}
	r.force = false
	fresh, err := r.generate()
	if err != nil {
		return false, err
	}
	if err := fresh.SaveAs(r.Dir, "next", r.Protector); err != nil {
		return false, err
	}
	proof, err := fresh.Sign([]byte(ProofText(r.Device, r.Current.Fingerprint(), fresh.Fingerprint())))
	if err != nil {
		return false, err
	}
	_, err = r.Server.RenewCredential(ctx, client.Renewal{PublicKey: fresh.PublicKeyBase64(),
		Proof: base64.StdEncoding.EncodeToString(proof), KeyProtection: r.Protection})
	var answer *client.Error
	if errors.As(err, &answer) {
		// The server refused (not due yet, a refused proof, a refused device): the new key is of no use.
		_ = devicekey.RemoveAs(r.Dir, "next")
		if answer.Code == "renewal_not_due" {
			return false, nil
		}
		return false, err
	}
	if err != nil {
		return false, err // the answer may be lost: the next step tries to confirm the stored key
	}
	return r.confirm(ctx, fresh)
}

// confirm uses the new key once; on success it becomes the device key.
func (r *Renewer) confirm(ctx context.Context, next *devicekey.Key) (bool, error) {
	r.Server.SetCertificate(next.TLSCertificate())
	err := r.Server.ConfirmCredential(ctx)
	if err != nil {
		r.Server.SetCertificate(r.Current.TLSCertificate())
		var answer *client.Error
		if errors.As(err, &answer) && (answer.Status == 401 || answer.Code == "not_newest") {
			_ = devicekey.RemoveAs(r.Dir, "next") // the server does not know this key (or replaced it)
		}
		return false, err
	}
	if err := r.Current.SaveAs(r.Dir, "previous", r.Protector); err != nil {
		r.log("earlier key not kept", "error", err)
	}
	if err := next.Save(r.Dir, r.Protector); err != nil {
		return false, err
	}
	_ = devicekey.RemoveAs(r.Dir, "next")
	r.Current = next
	r.log("device credential renewed", "fingerprint", next.Fingerprint()[:16])
	return true, nil
}

func (r *Renewer) dropOldPrevious() {
	info, err := os.Stat(filepath.Join(r.Dir, "previous.key"))
	if err == nil && r.now().Sub(info.ModTime()) > KeepPrevious {
		_ = devicekey.RemoveAs(r.Dir, "previous")
	}
}

// Run steps at start-up after a short wait and then every 6 hours until the context ends.
func (r *Renewer) Run(ctx context.Context) {
	timer := time.NewTimer(2 * time.Minute)
	defer timer.Stop()
	for {
		select {
		case <-ctx.Done():
			return
		case <-timer.C:
		case <-r.wakeup():
		}
		if _, err := r.Step(ctx); err != nil {
			r.log("credential renewal failed", "error", err)
		}
		timer.Reset(Every)
	}
}

func (r *Renewer) wakeup() chan struct{} {
	r.mu.Lock()
	defer r.mu.Unlock()
	if r.wake == nil {
		r.wake = make(chan struct{}, 1)
	}
	return r.wake
}

func (r *Renewer) now() time.Time {
	if r.Now != nil {
		return r.Now()
	}
	return time.Now()
}

func (r *Renewer) generate() (*devicekey.Key, error) {
	if r.Generate != nil {
		return r.Generate()
	}
	return devicekey.Generate()
}

func (r *Renewer) log(msg string, args ...any) {
	if r.Log != nil {
		r.Log(msg, args...)
	}
}
