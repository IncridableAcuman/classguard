package renew

import (
	"context"
	"errors"
	"testing"
	"time"

	"uz.classguard/agent/internal/devicekey"
)

// renewed gives a renewer that renewed once: the device key is new, the earlier key is kept as "previous".
func renewed(t *testing.T) (*Renewer, *fakeServer, *devicekey.Key) {
	r, server := setup(t, 31*24*time.Hour)
	earlier := r.Current
	if changed, err := r.Step(context.Background()); err != nil || !changed {
		t.Fatalf("changed=%v err=%v", changed, err)
	}
	r.Now = time.Now // the earlier key was kept just now: well inside its 7 days
	return r, server, earlier
}

func presents(t *testing.T, server *fakeServer, k *devicekey.Key) {
	t.Helper()
	if string(server.presented.Leaf.Raw) != string(k.Certificate.Raw) {
		t.Fatal("the client presents another key")
	}
}

// FR-AGENT-004 alternative flow: after a 401 the earlier key once, then both keys in turn at most once per hour.
func TestAfterA401TheEarlierKeyIsTriedOnceThenBothInTurnHourly(t *testing.T) {
	r, server, earlier := renewed(t)
	newer := r.Current
	if d := r.Refused(); d != 0 {
		t.Fatalf("first try must be at once, got %v", d)
	}
	presents(t, server, earlier)
	for i, want := range []*devicekey.Key{newer, earlier, newer} {
		if d := r.Refused(); d != RetryEvery {
			t.Fatalf("try %d: wait %v", i, d)
		}
		presents(t, server, want)
	}
	if r.Current != newer {
		t.Fatal("the device key must not change while both are refused")
	}
}

func TestWhenTheServerAcceptsTheEarlierKeyItIsRenewedAtOnce(t *testing.T) {
	r, server, earlier := renewed(t)
	r.Refused()
	r.Accepted()
	if r.Current.Fingerprint() != earlier.Fingerprint() {
		t.Fatal("the earlier key must become the device key")
	}
	stored, err := devicekey.Load(r.Dir, plain{})
	if err != nil || stored.Fingerprint() != earlier.Fingerprint() {
		t.Fatalf("device key not stored: %v", err)
	}
	if _, err := devicekey.LoadAs(r.Dir, "previous", plain{}); !errors.Is(err, devicekey.ErrNoKey) {
		t.Fatalf("previous left behind: %v", err)
	}
	select {
	case <-r.wakeup():
	default:
		t.Fatal("the renewal loop was not woken")
	}
	// Renewal at once, although the earlier key's age alone would not matter: the step is forced.
	server.presented = earlier.TLSCertificate()
	before := server.renewals
	if changed, err := r.Step(context.Background()); err != nil || !changed {
		t.Fatalf("changed=%v err=%v", changed, err)
	}
	if server.renewals != before+1 || r.Current.Fingerprint() == earlier.Fingerprint() {
		t.Fatal("no renewal after the earlier key was accepted")
	}
}

func TestAnAcceptedDeviceKeyEndsTheFallback(t *testing.T) {
	r, server, _ := renewed(t)
	newer := r.Current
	r.Refused() // earlier
	r.Refused() // newer again, hourly
	r.Accepted()
	if r.Current != newer {
		t.Fatal("device key changed")
	}
	// A later 401 starts over with one try of the earlier key at once.
	if d := r.Refused(); d != 0 {
		t.Fatalf("wait %v", d)
	}
	presents(t, server, mustLoad(t, r, "previous"))
}

func TestNoRenewalWhileTheEarlierKeyIsTried(t *testing.T) {
	r, server, _ := renewed(t)
	r.Refused()
	r.force = true
	before := server.renewals
	if changed, err := r.Step(context.Background()); err != nil || changed || server.renewals != before {
		t.Fatalf("changed=%v err=%v renewals=%d", changed, err, server.renewals)
	}
}

func TestWithoutAnEarlierKeyA401ChangesNothing(t *testing.T) {
	r, server := setup(t, 2*24*time.Hour)
	if d := r.Refused(); d != 0 {
		t.Fatalf("wait %v", d)
	}
	presents(t, server, r.Current)
}

func mustLoad(t *testing.T, r *Renewer, name string) *devicekey.Key {
	t.Helper()
	k, err := devicekey.LoadAs(r.Dir, name, plain{})
	if err != nil {
		t.Fatal(err)
	}
	return k
}
