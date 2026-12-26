package renew

import (
	"errors"
	"time"

	"uz.classguard/agent/internal/devicekey"
)

// RetryEvery is the shortest time between two tries after the earlier key was refused as well (FR-AGENT-004).
const RetryEvery = time.Hour

// fallback is the state of the FR-AGENT-004 alternative flow: after a 401 the agent tries the earlier key once; then
// it asks at most once per hour, using the two keys in turn. This brings a device back when the server lost the
// renewal, for example after a restore of the database from before it (D-217).
type fallback struct {
	using *devicekey.Key // the earlier key while it is presented; nil while the device key is
	tried bool           // the earlier key was tried once since the last accepted answer
}

// Refused is called after the server answered 401. It may present the other key, and returns how long to wait before
// the next request: 0 for the caller's own wait, RetryEvery once both keys were refused. Without an earlier key it
// changes nothing.
func (r *Renewer) Refused() time.Duration {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.dropOldPrevious()
	previous, err := devicekey.LoadAs(r.Dir, "previous", r.Protector)
	if err != nil {
		if !errors.Is(err, devicekey.ErrNoKey) {
			r.log("earlier key unreadable", "error", err)
		}
		if r.fallback.using != nil { // the earlier key went away (7 days): back to the device key
			r.fallback.using = nil
			r.Server.SetCertificate(r.Current.TLSCertificate())
		}
		return 0
	}
	if !r.fallback.tried {
		r.fallback.tried = true
		r.present(previous)
		r.log("credential refused: trying the earlier key")
		return 0
	}
	if r.fallback.using == nil {
		r.present(previous)
	} else {
		r.present(nil)
	}
	return RetryEvery
}

// Accepted is called after the server accepted a request. When it accepted the earlier key, that key becomes the
// device key again, the refused newer key is dropped, and a renewal starts at once.
func (r *Renewer) Accepted() {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.fallback.tried = false
	earlier := r.fallback.using
	if earlier == nil {
		return
	}
	r.fallback.using = nil
	if err := earlier.Save(r.Dir, r.Protector); err != nil {
		// The earlier key stays in "previous" and keeps being presented; the next start loads the newer key and the
		// flow repeats.
		r.fallback.using = earlier
		r.log("earlier key not stored as device key", "error", err)
		return
	}
	_ = devicekey.RemoveAs(r.Dir, "previous")
	_ = devicekey.RemoveAs(r.Dir, "next")
	r.Current = earlier
	r.force = true
	r.log("server accepted the earlier key: renewing now", "fingerprint", earlier.Fingerprint()[:16])
	if r.wake == nil {
		r.wake = make(chan struct{}, 1)
	}
	select {
	case r.wake <- struct{}{}:
	default:
	}
}

// present makes the client present the earlier key, or the device key for nil.
func (r *Renewer) present(earlier *devicekey.Key) {
	r.fallback.using = earlier
	if earlier != nil {
		r.Server.SetCertificate(earlier.TLSCertificate())
	} else {
		r.Server.SetCertificate(r.Current.TLSCertificate())
	}
}
