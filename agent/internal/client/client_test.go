package client

import (
	"context"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/json"
	"encoding/pem"
	"math/big"
	"net"
	"net/http"
	"net/http/httptest"
	"sync/atomic"
	"testing"
	"time"

	"uz.classguard/agent/internal/devicekey"
)

// authority makes a test CA and a server certificate for name signed by it.
func authority(t *testing.T, name string) (caPEM []byte, server tls.Certificate) {
	t.Helper()
	caKey, _ := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	ca := &x509.Certificate{SerialNumber: big.NewInt(1), Subject: pkix.Name{CommonName: "Test CA"},
		NotBefore: time.Now().Add(-time.Hour), NotAfter: time.Now().Add(time.Hour), IsCA: true,
		BasicConstraintsValid: true, KeyUsage: x509.KeyUsageCertSign}
	caDER, _ := x509.CreateCertificate(rand.Reader, ca, ca, &caKey.PublicKey, caKey)
	caCert, _ := x509.ParseCertificate(caDER)
	key, _ := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	leaf := &x509.Certificate{SerialNumber: big.NewInt(2), Subject: pkix.Name{CommonName: name},
		DNSNames: []string{name}, NotBefore: time.Now().Add(-time.Hour), NotAfter: time.Now().Add(time.Hour),
		ExtKeyUsage: []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth}, KeyUsage: x509.KeyUsageDigitalSignature}
	der, _ := x509.CreateCertificate(rand.Reader, leaf, caCert, &key.PublicKey, caKey)
	return pem.EncodeToMemory(&pem.Block{Type: "CERTIFICATE", Bytes: caDER}),
		tls.Certificate{Certificate: [][]byte{der}, PrivateKey: key}
}

// serve starts a TLS server for name that asks for any client certificate and records what arrives.
func serve(t *testing.T, name string, h http.HandlerFunc) (caPEM []byte, addr string) {
	t.Helper()
	caPEM, cert := authority(t, name)
	srv := httptest.NewUnstartedServer(h)
	srv.TLS = &tls.Config{Certificates: []tls.Certificate{cert}, ClientAuth: tls.RequireAnyClientCert}
	srv.StartTLS()
	t.Cleanup(srv.Close)
	_, port, _ := net.SplitHostPort(srv.Listener.Addr().String())
	return caPEM, port
}

func TestEnrollSendsTheKeyInTLSAndTheBodyAndReadsTheAnswer(t *testing.T) {
	key, _ := devicekey.Generate()
	var seen atomic.Value
	caPEM, port := serve(t, "localhost", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/agent/v1/enroll" || len(r.TLS.PeerCertificates) != 1 {
			http.Error(w, "bad", 400)
			return
		}
		var body EnrollRequest
		_ = json.NewDecoder(r.Body).Decode(&body)
		seen.Store(body)
		got := r.TLS.PeerCertificates[0].PublicKey.(*ecdsa.PublicKey)
		if !got.Equal(&key.Private.PublicKey) {
			http.Error(w, "key", http.StatusUnauthorized)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(201)
		_, _ = w.Write([]byte(`{"deviceId":"d-1","fingerprint":"` + key.Fingerprint() + `","expiresAt":"2027-03-26T10:00:00Z"}`))
	})
	c, err := New("localhost:"+port, "", caPEM, key.TLSCertificate())
	if err != nil {
		t.Fatal(err)
	}
	out, err := c.Enroll(context.Background(), EnrollRequest{Token: "t", PublicKey: key.PublicKeyBase64(),
		Name: "PC12", OS: "windows", AgentVersion: "0.1.0", KeyProtection: "file"})
	if err != nil {
		t.Fatal(err)
	}
	if out.DeviceID != "d-1" || out.Fingerprint != key.Fingerprint() {
		t.Fatalf("answer %+v", out)
	}
	if body := seen.Load().(EnrollRequest); body.PublicKey != key.PublicKeyBase64() || body.Name != "PC12" {
		t.Fatalf("body %+v", body)
	}
}

// FR-AGENT-003/1: with an untrusted certificate or a wrong name nothing is sent.
func TestAnUntrustedServerOrAWrongNameGetsNoRequest(t *testing.T) {
	key, _ := devicekey.Generate()
	var requests atomic.Int32
	_, port := serve(t, "localhost", func(http.ResponseWriter, *http.Request) { requests.Add(1) })
	otherCA, _ := authority(t, "localhost")
	c, _ := New("localhost:"+port, "", otherCA, key.TLSCertificate())
	if _, err := c.Heartbeat(context.Background(), Beat{AgentVersion: "0.1.0"}); err == nil {
		t.Fatal("an untrusted server was accepted")
	}
	caPEM, port2 := serve(t, "server.school.test", func(http.ResponseWriter, *http.Request) { requests.Add(1) })
	c2, _ := New("localhost:"+port2, "", caPEM, key.TLSCertificate())
	if _, err := c2.Heartbeat(context.Background(), Beat{AgentVersion: "0.1.0"}); err == nil {
		t.Fatal("a certificate for another name was accepted")
	}
	if requests.Load() != 0 {
		t.Fatalf("%d requests reached a server that was not trusted", requests.Load())
	}
}

// A given address replaces name resolution, the certificate is still checked against the server name.
func TestAnAddressIsUsedForTheConnectionAndTheNameForTheCertificate(t *testing.T) {
	key, _ := devicekey.Generate()
	caPEM, port := serve(t, "agent.school.test", func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`{"serverTime":"2026-12-26T10:00:00Z","intervalSeconds":30,"tasks":[],"policyChanged":false}`))
	})
	c, _ := New("agent.school.test:"+port, "127.0.0.1:"+port, caPEM, key.TLSCertificate())
	out, err := c.Heartbeat(context.Background(), Beat{AgentVersion: "0.1.0"})
	if err != nil || out.IntervalSeconds != 30 {
		t.Fatalf("answer %+v, error %v", out, err)
	}
}

func TestARefusalCarriesStatusCodeAndRetryAfter(t *testing.T) {
	key, _ := devicekey.Generate()
	caPEM, port := serve(t, "localhost", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Retry-After", "42")
		w.WriteHeader(503)
		_, _ = w.Write([]byte(`{"code":"overloaded","message":"busy"}`))
	})
	c, _ := New("localhost:"+port, "", caPEM, key.TLSCertificate())
	_, err := c.Heartbeat(context.Background(), Beat{AgentVersion: "0.1.0"})
	e, ok := err.(*Error)
	if !ok || e.Status != 503 || e.Code != "overloaded" || e.RetryAfter != 42*time.Second {
		t.Fatalf("error %#v", err)
	}
}

func TestHeartbeatSendsTheAccountOnlyWithItsAdministratorFlag(t *testing.T) {
	data, _ := json.Marshal(Beat{AgentVersion: "0.1.0"})
	if string(data) != `{"agentVersion":"0.1.0"}` {
		t.Fatalf("nobody signed in: %s", data)
	}
	admin := false
	data, _ = json.Marshal(Beat{AgentVersion: "0.1.0", SessionAccount: `PC12\student`, SessionAccountAdmin: &admin})
	if string(data) != `{"agentVersion":"0.1.0","sessionAccount":"PC12\\student","sessionAccountAdmin":false}` {
		t.Fatalf("signed in: %s", data)
	}
}

// Map 21.11: a 429 with Retry-After during enrollment (a room installing at once behind one address) is tried
// again; a refusal without Retry-After, or one whose wait does not fit before the deadline, is returned at once.
func TestEnrollTriesAgainAfterRetryAfter(t *testing.T) {
	key, _ := devicekey.Generate()
	var calls atomic.Int32
	caPEM, port := serve(t, "localhost", func(w http.ResponseWriter, r *http.Request) {
		if calls.Add(1) < 3 {
			w.Header().Set("Retry-After", "1")
			w.WriteHeader(429)
			_, _ = w.Write([]byte(`{"code":"limit_reached"}`))
			return
		}
		w.WriteHeader(201)
		_, _ = w.Write([]byte(`{"deviceId":"d-1","fingerprint":"` + key.Fingerprint() + `","expiresAt":"2027-03-26T10:00:00Z"}`))
	})
	c, _ := New("localhost:"+port, "", caPEM, key.TLSCertificate())
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	out, err := c.Enroll(ctx, EnrollRequest{Token: "t", PublicKey: key.PublicKeyBase64(), Name: "PC", OS: "windows", AgentVersion: "1"})
	if err != nil || out.DeviceID != "d-1" || calls.Load() != 3 {
		t.Fatalf("answer %+v, error %v, %d calls", out, err, calls.Load())
	}

	var refused atomic.Int32
	caPEM2, port2 := serve(t, "localhost", func(w http.ResponseWriter, r *http.Request) {
		refused.Add(1)
		w.WriteHeader(401)
		_, _ = w.Write([]byte(`{"code":"credential_refused"}`))
	})
	c2, _ := New("localhost:"+port2, "", caPEM2, key.TLSCertificate())
	if _, err := c2.Enroll(ctx, EnrollRequest{Token: "t"}); err == nil || refused.Load() != 1 {
		t.Fatalf("a refusal was tried again: %d calls, error %v", refused.Load(), err)
	}

	var limited atomic.Int32
	caPEM3, port3 := serve(t, "localhost", func(w http.ResponseWriter, r *http.Request) {
		limited.Add(1)
		w.Header().Set("Retry-After", "600")
		w.WriteHeader(429)
	})
	c3, _ := New("localhost:"+port3, "", caPEM3, key.TLSCertificate())
	short, cancel3 := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel3()
	if _, err := c3.Enroll(short, EnrollRequest{Token: "t"}); err == nil || limited.Load() != 1 {
		t.Fatalf("a wait beyond the deadline was started: %d calls, error %v", limited.Load(), err)
	}
}
