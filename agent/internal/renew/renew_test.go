package renew

import (
	"context"
	"crypto/ecdsa"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"encoding/base64"
	"errors"
	"testing"
	"time"

	"uz.classguard/agent/internal/client"
	"uz.classguard/agent/internal/devicekey"
)

type plain struct{}

func (plain) Seal(b []byte) ([]byte, error) { return append([]byte(nil), b...), nil }
func (plain) Open(b []byte) ([]byte, error) { return append([]byte(nil), b...), nil }
func (plain) Kind() string                  { return "file" }

// fakeServer checks the proof like the server and remembers which key was presented.
type fakeServer struct {
	t          *testing.T
	presented  tls.Certificate
	renewErr   error
	confirmErr error
	renewals   int
	confirms   int
	confirmed  []byte // leaf of the key that confirmed
}

func (f *fakeServer) SetCertificate(c tls.Certificate) { f.presented = c }

func (f *fakeServer) RenewCredential(_ context.Context, r client.Renewal) (client.Renewed, error) {
	f.renewals++
	if f.renewErr != nil {
		return client.Renewed{}, f.renewErr
	}
	der, err := base64.StdEncoding.DecodeString(r.PublicKey)
	if err != nil {
		f.t.Fatal(err)
	}
	pub, err := x509.ParsePKIXPublicKey(der)
	if err != nil {
		f.t.Fatal(err)
	}
	sum := sha256.Sum256(der)
	newFingerprint := hexOf(sum[:])
	oldSum := sha256.Sum256(f.presented.Leaf.RawSubjectPublicKeyInfo)
	proof, _ := base64.StdEncoding.DecodeString(r.Proof)
	text := ProofText("dev-1", hexOf(oldSum[:]), newFingerprint)
	digest := sha256.Sum256([]byte(text))
	if !ecdsa.VerifyASN1(pub.(*ecdsa.PublicKey), digest[:], proof) {
		f.t.Fatal("proof does not verify")
	}
	return client.Renewed{Fingerprint: newFingerprint}, nil
}

func (f *fakeServer) ConfirmCredential(context.Context) error {
	f.confirms++
	if f.confirmErr != nil {
		return f.confirmErr
	}
	f.confirmed = f.presented.Leaf.Raw
	return nil
}

func hexOf(b []byte) string {
	const digits = "0123456789abcdef"
	out := make([]byte, 0, len(b)*2)
	for _, c := range b {
		out = append(out, digits[c>>4], digits[c&15])
	}
	return string(out)
}

func setup(t *testing.T, age time.Duration) (*Renewer, *fakeServer) {
	dir := t.TempDir()
	key, err := devicekey.Generate()
	if err != nil {
		t.Fatal(err)
	}
	if err := key.Save(dir, plain{}); err != nil {
		t.Fatal(err)
	}
	server := &fakeServer{t: t, presented: key.TLSCertificate()}
	now := key.Certificate.NotBefore.Add(time.Hour + age)
	return &Renewer{Dir: dir, Protector: plain{}, Server: server, Device: "dev-1", Current: key,
		Now: func() time.Time { return now }}, server
}

func TestNothingHappensBefore30Days(t *testing.T) {
	r, server := setup(t, 29*24*time.Hour)
	changed, err := r.Step(context.Background())
	if err != nil || changed || server.renewals != 0 {
		t.Fatalf("changed=%v err=%v renewals=%d", changed, err, server.renewals)
	}
}

func TestRenewalConfirmsWithTheNewKeyAndKeepsTheOldOne(t *testing.T) {
	r, server := setup(t, 31*24*time.Hour)
	old := r.Current
	changed, err := r.Step(context.Background())
	if err != nil || !changed {
		t.Fatalf("changed=%v err=%v", changed, err)
	}
	if r.Current.Fingerprint() == old.Fingerprint() {
		t.Fatal("the key did not change")
	}
	if string(server.confirmed) != string(r.Current.Certificate.Raw) {
		t.Fatal("confirmation was not made with the new key")
	}
	stored, err := devicekey.Load(r.Dir, plain{})
	if err != nil || stored.Fingerprint() != r.Current.Fingerprint() {
		t.Fatalf("device key not stored: %v", err)
	}
	previous, err := devicekey.LoadAs(r.Dir, "previous", plain{})
	if err != nil || previous.Fingerprint() != old.Fingerprint() {
		t.Fatalf("earlier key not kept: %v", err)
	}
	if _, err := devicekey.LoadAs(r.Dir, "next", plain{}); !errors.Is(err, devicekey.ErrNoKey) {
		t.Fatalf("next key left behind: %v", err)
	}
}

func TestAnInterruptedRenewalKeepsTheOldKeyAndConfirmsLater(t *testing.T) {
	r, server := setup(t, 31*24*time.Hour)
	old := r.Current
	server.confirmErr = errors.New("network down")
	if changed, err := r.Step(context.Background()); err == nil || changed {
		t.Fatalf("changed=%v err=%v", changed, err)
	}
	if r.Current != old || string(server.presented.Leaf.Raw) != string(old.Certificate.Raw) {
		t.Fatal("the old key must stay in use")
	}
	// Next step: the stored new key is confirmed without a second request.
	server.confirmErr = nil
	if changed, err := r.Step(context.Background()); err != nil || !changed {
		t.Fatalf("changed=%v err=%v", changed, err)
	}
	if server.renewals != 1 || server.confirms != 2 {
		t.Fatalf("renewals=%d confirms=%d", server.renewals, server.confirms)
	}
}

func TestAKeyTheServerDoesNotKnowIsDropped(t *testing.T) {
	r, server := setup(t, 31*24*time.Hour)
	server.confirmErr = errors.New("lost")
	_, _ = r.Step(context.Background())
	server.confirmErr = &client.Error{Status: 401, Code: "credential_refused"}
	if _, err := r.Step(context.Background()); err == nil {
		t.Fatal("expected the refusal")
	}
	if _, err := devicekey.LoadAs(r.Dir, "next", plain{}); !errors.Is(err, devicekey.ErrNoKey) {
		t.Fatalf("refused next key kept: %v", err)
	}
}

func TestARefusedRenewalDropsTheNewKey(t *testing.T) {
	r, server := setup(t, 31*24*time.Hour)
	server.renewErr = &client.Error{Status: 409, Code: "renewal_not_due"}
	if changed, err := r.Step(context.Background()); err != nil || changed {
		t.Fatalf("changed=%v err=%v", changed, err)
	}
	if _, err := devicekey.LoadAs(r.Dir, "next", plain{}); !errors.Is(err, devicekey.ErrNoKey) {
		t.Fatalf("next key kept: %v", err)
	}
}
