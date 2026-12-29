package client

import (
	"context"
	"crypto/ecdsa"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"encoding/base64"
	"encoding/hex"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"uz.classguard/agent/internal/devicekey"
)

// verify checks a signed request the way the server's SignedAgentRequestFilter does (D-289).
func verify(t *testing.T, r *http.Request, body []byte) (*x509.Certificate, string) {
	der, err := base64.StdEncoding.DecodeString(r.Header.Get("ClassGuard-Device-Certificate"))
	if err != nil {
		return nil, "certificate"
	}
	cert, err := x509.ParseCertificate(der)
	if err != nil {
		return nil, "certificate"
	}
	sum := sha256.Sum256(body)
	text := strings.Join([]string{signedContext, r.Header.Get("ClassGuard-Audience"), r.Method, r.URL.RequestURI(),
		r.Header.Get("ClassGuard-Signature-Time"), r.Header.Get("ClassGuard-Signature-Nonce"),
		hex.EncodeToString(sum[:])}, "\n")
	digest := sha256.Sum256([]byte(text))
	signature, _ := base64.StdEncoding.DecodeString(r.Header.Get("ClassGuard-Signature"))
	if !ecdsa.VerifyASN1(cert.PublicKey.(*ecdsa.PublicKey), digest[:], signature) {
		return nil, "signature"
	}
	return cert, ""
}

func TestSignedRequestsCarryTheDeviceKeyInsteadOfTLS(t *testing.T) {
	key, _ := devicekey.Generate()
	var nonces nonceSet
	caPEM, cert := authority(t, "localhost")
	srv := httptest.NewUnstartedServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if len(r.TLS.PeerCertificates) != 0 {
			http.Error(w, "a client certificate was sent", 400)
			return
		}
		body, _ := io.ReadAll(r.Body)
		got, problem := verify(t, r, body)
		if problem != "" || r.Header.Get("ClassGuard-Audience") != "localhost" {
			http.Error(w, problem, 401)
			return
		}
		if !nonces.add(r.Header.Get("ClassGuard-Signature-Nonce")) {
			http.Error(w, "repeated", 401)
			return
		}
		if !got.PublicKey.(*ecdsa.PublicKey).Equal(&key.Private.PublicKey) {
			http.Error(w, "key", 401)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		_, _ = w.Write([]byte(`{"serverTime":"2027-01-01T00:00:00Z","intervalSeconds":30,"tasks":[]}`))
	}))
	srv.TLS = &tls.Config{Certificates: []tls.Certificate{cert}, ClientAuth: tls.RequestClientCert}
	srv.StartTLS()
	defer srv.Close()
	_, port, _ := net.SplitHostPort(srv.Listener.Addr().String())

	authorities := append([]byte(SignedMarker+"\n"), caPEM...)
	c, err := New("localhost:"+port, "", authorities, key.TLSCertificate())
	if err != nil {
		t.Fatal(err)
	}
	if !c.Signed() {
		t.Fatal("the marker did not switch on signed requests")
	}
	for range 2 {
		if _, err := c.Heartbeat(context.Background(), Beat{AgentVersion: "1.0.0"}); err != nil {
			t.Fatal(err)
		}
	}
	if _, _, err := c.Rules(context.Background(), ""); err != nil && !strings.Contains(err.Error(), "json") {
		t.Fatal(err)
	}
}

func TestWithoutTheMarkerNoSignatureIsSent(t *testing.T) {
	key, _ := devicekey.Generate()
	caPEM, port := serve(t, "localhost", func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("ClassGuard-Signature") != "" {
			http.Error(w, "signed", 400)
			return
		}
		_, _ = w.Write([]byte(`{"intervalSeconds":30}`))
	})
	c, err := New("localhost:"+port, "", caPEM, key.TLSCertificate())
	if err != nil || c.Signed() {
		t.Fatal("unexpected signed client", err)
	}
	if _, err := c.Heartbeat(context.Background(), Beat{AgentVersion: "1.0.0"}); err != nil {
		t.Fatal(err)
	}
}

func TestAClockFarOffIsCorrectedFromTheServersDate(t *testing.T) {
	key, _ := devicekey.Generate()
	serverTime := time.Now().Add(2 * time.Hour)
	var calls atomic.Int32
	caPEM, cert := authority(t, "localhost")
	srv := httptest.NewUnstartedServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		calls.Add(1)
		w.Header().Set("Date", serverTime.UTC().Format(http.TimeFormat))
		seconds, _ := strconv.ParseInt(r.Header.Get("ClassGuard-Signature-Time"), 10, 64)
		if d := seconds - serverTime.Unix(); d > 300 || d < -300 {
			w.Header().Set("Content-Type", "application/json")
			w.WriteHeader(401)
			_, _ = w.Write([]byte(`{"code":"signature_time"}`))
			return
		}
		_, _ = w.Write([]byte(`{"intervalSeconds":30}`))
	}))
	srv.TLS = &tls.Config{Certificates: []tls.Certificate{cert}}
	srv.StartTLS()
	defer srv.Close()
	_, port, _ := net.SplitHostPort(srv.Listener.Addr().String())
	c, err := New("localhost:"+port, "", append([]byte(SignedMarker+"\n"), caPEM...), key.TLSCertificate())
	if err != nil {
		t.Fatal(err)
	}
	if _, err := c.Heartbeat(context.Background(), Beat{AgentVersion: "1.0.0"}); err != nil {
		t.Fatal(err)
	}
	if calls.Load() != 2 {
		t.Fatalf("expected one retry, got %d calls", calls.Load())
	}
}

func TestASignedClientStillChecksTheServerName(t *testing.T) {
	key, _ := devicekey.Generate()
	caPEM, port := serve(t, "other.example", func(w http.ResponseWriter, r *http.Request) {})
	c, err := New("localhost:"+port, "", append([]byte(SignedMarker+"\n"), caPEM...), key.TLSCertificate())
	if err != nil {
		t.Fatal(err)
	}
	if _, err := c.Heartbeat(context.Background(), Beat{}); err == nil {
		t.Fatal("a certificate for another name was accepted")
	}
}

// nonceSet remembers nonces like the server does.
type nonceSet struct {
	mu   sync.Mutex
	seen map[string]bool
}

func (s *nonceSet) add(n string) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.seen == nil {
		s.seen = map[string]bool{}
	}
	if s.seen[n] {
		return false
	}
	s.seen[n] = true
	return true
}
