package client

import (
	"context"
	"net/http"
	"testing"

	"uz.classguard/agent/internal/devicekey"
)

func TestRulesAreFetchedWithGetAndNotModifiedWhileTheChecksumMatches(t *testing.T) {
	key, _ := devicekey.Generate()
	caPEM, port := serve(t, "localhost", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet || r.URL.Path != "/agent/v1/rules" || len(r.TLS.PeerCertificates) != 1 {
			http.Error(w, "bad", 400)
			return
		}
		if r.Header.Get("If-None-Match") == `"c1"` {
			w.WriteHeader(http.StatusNotModified)
			return
		}
		w.Header().Set("ETag", `"c1"`)
		_, _ = w.Write([]byte(`{"format":1,"keyId":"k","checksum":"c1","document":"e30=","signature":"AA=="}`))
	})
	c, _ := New("localhost:"+port, "", caPEM, key.TLSCertificate())
	got, changed, err := c.Rules(context.Background(), "")
	if err != nil || !changed || got.Checksum != "c1" || got.Document != "e30=" {
		t.Fatalf("first: %+v %v %v", got, changed, err)
	}
	got, changed, err = c.Rules(context.Background(), "c1")
	if err != nil || changed || got.Checksum != "" {
		t.Fatalf("unchanged: %+v %v %v", got, changed, err)
	}
}

func TestRulesUnavailableIsAnError(t *testing.T) {
	key, _ := devicekey.Generate()
	caPEM, port := serve(t, "localhost", func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(503)
		_, _ = w.Write([]byte(`{"code":"rules_unavailable","message":"x"}`))
	})
	c, _ := New("localhost:"+port, "", caPEM, key.TLSCertificate())
	_, changed, err := c.Rules(context.Background(), "")
	if e, ok := err.(*Error); !ok || e.Code != "rules_unavailable" || changed {
		t.Fatalf("%v %v", err, changed)
	}
}
