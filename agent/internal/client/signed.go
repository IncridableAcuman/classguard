package client

import (
	"bytes"
	"crypto"
	"crypto/rand"
	"crypto/sha256"
	"crypto/x509"
	"encoding/base64"
	"encoding/hex"
	"errors"
	"io"
	"net/http"
	"strconv"
	"strings"
	"sync/atomic"
	"time"
)

// SignedMarker is the line of an installer's certificate authority file that makes the agent sign each request
// (D-289): the server sits behind a proxy that ends TLS (a hosting platform such as Render), so the device key cannot
// be shown in the TLS handshake. The agent then trusts the system's public authorities, plus any certificate in the
// file, and still checks the server name; the server checks the device key from the signature.
const SignedMarker = "# classguard-agent: signed-requests"

// signedContext starts the signed text; it must equal SignedAgentRequestFilter.CONTEXT of the server.
const signedContext = "classguard-agent-request-v1"

// maxSignedBody is the largest body a signed request may carry: the server's largest agent limit, the inventory
// report (5 MB); the server checks the limit of each route itself.
const maxSignedBody = 5 << 20

// isSigned tells whether the authority file asks for signed requests.
func isSigned(authorities []byte) bool {
	for _, line := range strings.Split(string(authorities), "\n") {
		if strings.TrimSpace(line) == SignedMarker {
			return true
		}
	}
	return false
}

// signedPool is the system's authorities with the certificates of the file added.
func signedPool(authorities []byte) (*x509.CertPool, error) {
	pool, err := x509.SystemCertPool()
	if err != nil || pool == nil {
		pool = x509.NewCertPool()
		if !pool.AppendCertsFromPEM(authorities) {
			return nil, errors.New("no system certificate authorities and none in the given file")
		}
		return pool, nil
	}
	pool.AppendCertsFromPEM(authorities)
	return pool, nil
}

// signingTransport signs every request with the device key before it leaves (D-289).
type signingTransport struct {
	next     http.RoundTripper
	client   *Client
	audience string
	// offset is the server's clock minus this computer's, in seconds, learnt from the Date of the answers.
	offset atomic.Int64
}

func (t *signingTransport) RoundTrip(req *http.Request) (*http.Response, error) {
	var body []byte
	if req.Body != nil {
		var err error
		body, err = io.ReadAll(io.LimitReader(req.Body, maxSignedBody+1))
		req.Body.Close()
		if err != nil {
			return nil, err
		}
		if len(body) > maxSignedBody {
			return nil, errors.New("request body larger than 5 MiB")
		}
	}
	resp, err := t.send(req, body)
	if err != nil || resp.StatusCode != http.StatusUnauthorized {
		return resp, err
	}
	// A clock far off is answered signature_time: correct by the server's Date and try once more.
	peek, _ := io.ReadAll(io.LimitReader(resp.Body, 4096))
	resp.Body.Close()
	if !bytes.Contains(peek, []byte(`"signature_time"`)) {
		resp.Body = io.NopCloser(bytes.NewReader(peek))
		return resp, nil
	}
	return t.send(req, body)
}

func (t *signingTransport) send(original *http.Request, body []byte) (*http.Response, error) {
	req := original.Clone(original.Context())
	req.Body = io.NopCloser(bytes.NewReader(body))
	req.ContentLength = int64(len(body))
	if len(body) == 0 && original.Body == nil {
		req.Body = nil
	}
	if err := t.sign(req, body); err != nil {
		return nil, err
	}
	resp, err := t.next.RoundTrip(req)
	if err == nil {
		t.learnTime(resp)
	}
	return resp, err
}

func (t *signingTransport) sign(req *http.Request, body []byte) error {
	device := t.client.certificate()
	signer, ok := device.PrivateKey.(crypto.Signer)
	if !ok || len(device.Certificate) == 0 {
		return errors.New("device key cannot sign")
	}
	nonce := make([]byte, 18)
	if _, err := rand.Read(nonce); err != nil {
		return err
	}
	nonceText := base64.RawURLEncoding.EncodeToString(nonce)
	seconds := strconv.FormatInt(time.Now().Unix()+t.offset.Load(), 10)
	bodyHash := sha256.Sum256(body)
	text := strings.Join([]string{signedContext, t.audience, req.Method, req.URL.RequestURI(), seconds, nonceText,
		hex.EncodeToString(bodyHash[:])}, "\n")
	digest := sha256.Sum256([]byte(text))
	signature, err := signer.Sign(rand.Reader, digest[:], crypto.SHA256)
	if err != nil {
		return err
	}
	req.Header.Set("ClassGuard-Device-Certificate", base64.StdEncoding.EncodeToString(device.Certificate[0]))
	req.Header.Set("ClassGuard-Audience", t.audience)
	req.Header.Set("ClassGuard-Signature-Time", seconds)
	req.Header.Set("ClassGuard-Signature-Nonce", nonceText)
	req.Header.Set("ClassGuard-Signature", base64.StdEncoding.EncodeToString(signature))
	return nil
}

// learnTime keeps the difference to the server's clock (whole seconds, from the Date header).
func (t *signingTransport) learnTime(resp *http.Response) {
	date, err := http.ParseTime(resp.Header.Get("Date"))
	if err != nil {
		return
	}
	diff := date.Unix() - time.Now().Unix()
	if diff > -2 && diff < 2 {
		diff = 0
	}
	t.offset.Store(diff)
}
