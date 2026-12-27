// Command classguard-load is the load test of map 21.11: a simulated fleet of agents against a running server.
//
// It signs in as an organization user, enrolls -devices simulated devices through real enrollment tokens (each device
// has its own P-256 key and self-signed TLS certificate, exactly like the agent, D-156), then lets every device send
// heartbeats every -interval (with the agent's 10 % variation, D-157) for -duration while a console user reads the
// device list. It prints latency percentiles and the error share per operation and exits 1 when a threshold is
// broken. Run it only against a test server (scripts/qa/stack.sh): it creates devices.
package main

import (
	"bytes"
	"context"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/base64"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"math/big"
	mrand "math/rand/v2"
	"net"
	"net/http"
	"net/http/cookiejar"
	"net/url"
	"os"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

type config struct {
	url, agentName, caFile, org, email, passwordFile, out string
	devices, enrollParallel                               int
	duration, interval                                    time.Duration
	consoleRate                                           float64
	p95, p99                                              time.Duration
	maxErrors                                             float64
}

func main() {
	var c config
	flag.StringVar(&c.url, "url", "https://127.0.0.1:8473", "console address of the server")
	flag.StringVar(&c.agentName, "agent-name", "agent.classguard.local", "agent TLS name (same address and port)")
	flag.StringVar(&c.caFile, "ca", "", "CA certificate of the server (PEM); required")
	flag.StringVar(&c.org, "org", "sinov", "organization sign-in name")
	flag.StringVar(&c.email, "email", "owner@sinov.test", "e-mail of a user with device.enroll and device.view")
	flag.StringVar(&c.passwordFile, "password-file", "", "file with that user's password; required")
	flag.IntVar(&c.devices, "devices", 200, "simulated devices")
	flag.IntVar(&c.enrollParallel, "enroll-parallel", 16, "enrollments at the same time")
	flag.DurationVar(&c.duration, "duration", 2*time.Minute, "length of the steady phase")
	flag.DurationVar(&c.interval, "interval", 30*time.Second, "heartbeat interval per device (the agent uses 30s)")
	flag.Float64Var(&c.consoleRate, "console-rate", 2, "device list reads per second by the console user (limit 5: 300/min, D-159)")
	flag.DurationVar(&c.p95, "p95", 300*time.Millisecond, "threshold: 95th percentile of every operation")
	flag.DurationVar(&c.p99, "p99", time.Second, "threshold: 99th percentile of every operation")
	flag.Float64Var(&c.maxErrors, "max-errors", 0.01, "threshold: share of failed requests per operation")
	flag.StringVar(&c.out, "out", "", "optional file for the JSON report")
	flag.Parse()
	if c.caFile == "" || c.passwordFile == "" {
		fmt.Fprintln(os.Stderr, "-ca and -password-file are required")
		os.Exit(2)
	}
	ok, err := run(c)
	if err != nil {
		fmt.Fprintln(os.Stderr, "load:", err)
		os.Exit(2)
	}
	if !ok {
		os.Exit(1)
	}
}

// ---- measurements

type sample struct {
	d  time.Duration
	ok bool
}

type recorder struct {
	mu      sync.Mutex
	samples map[string][]sample
	codes   map[string]map[string]int
	bodies  map[string]string
}

// example keeps the first answer body of each failing operation and status, for the report.
func (r *recorder) example(op, code string, body []byte) {
	r.mu.Lock()
	defer r.mu.Unlock()
	if _, ok := r.bodies[op+" "+code]; !ok {
		r.bodies[op+" "+code] = truncate(body)
	}
}

func newRecorder() *recorder {
	return &recorder{samples: map[string][]sample{}, codes: map[string]map[string]int{}, bodies: map[string]string{}}
}

func (r *recorder) add(op string, d time.Duration, code string, ok bool) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.samples[op] = append(r.samples[op], sample{d, ok})
	if r.codes[op] == nil {
		r.codes[op] = map[string]int{}
	}
	r.codes[op][code]++
}

type opReport struct {
	Operation   string         `json:"operation"`
	Requests    int            `json:"requests"`
	Failed      int            `json:"failed"`
	ErrorShare  float64        `json:"errorShare"`
	PerSecond   float64        `json:"perSecond"`
	P50Ms       float64        `json:"p50Ms"`
	P95Ms       float64        `json:"p95Ms"`
	P99Ms       float64        `json:"p99Ms"`
	MaxMs       float64        `json:"maxMs"`
	Codes       map[string]int `json:"codes"`
	Passed      bool           `json:"passed"`
	FailReasons []string       `json:"failReasons,omitempty"`
}

func ms(d time.Duration) float64 { return float64(d.Microseconds()) / 1000 }

func (r *recorder) report(op string, window time.Duration, c config) opReport {
	r.mu.Lock()
	s := append([]sample(nil), r.samples[op]...)
	codes := r.codes[op]
	r.mu.Unlock()
	rep := opReport{Operation: op, Requests: len(s), Codes: codes, Passed: true}
	if len(s) == 0 {
		rep.Passed = false
		rep.FailReasons = []string{"no requests"}
		return rep
	}
	ds := make([]time.Duration, len(s))
	for i, x := range s {
		ds[i] = x.d
		if !x.ok {
			rep.Failed++
		}
	}
	sort.Slice(ds, func(i, j int) bool { return ds[i] < ds[j] })
	pct := func(p float64) time.Duration { return ds[min(len(ds)-1, int(p*float64(len(ds))))] }
	rep.ErrorShare = float64(rep.Failed) / float64(len(s))
	if window > 0 {
		rep.PerSecond = float64(len(s)) / window.Seconds()
	}
	rep.P50Ms, rep.P95Ms, rep.P99Ms, rep.MaxMs = ms(pct(0.50)), ms(pct(0.95)), ms(pct(0.99)), ms(ds[len(ds)-1])
	if pct(0.95) > c.p95 {
		rep.FailReasons = append(rep.FailReasons, fmt.Sprintf("p95 %.1f ms > %s", rep.P95Ms, c.p95))
	}
	if pct(0.99) > c.p99 {
		rep.FailReasons = append(rep.FailReasons, fmt.Sprintf("p99 %.1f ms > %s", rep.P99Ms, c.p99))
	}
	if rep.ErrorShare > c.maxErrors {
		rep.FailReasons = append(rep.FailReasons, fmt.Sprintf("errors %.2f%% > %.2f%%", 100*rep.ErrorShare, 100*c.maxErrors))
	}
	rep.Passed = len(rep.FailReasons) == 0
	return rep
}

// ---- the run

func run(c config) (bool, error) {
	base, err := url.Parse(c.url)
	if err != nil || base.Scheme != "https" {
		return false, fmt.Errorf("-url must be an https address")
	}
	caPEM, err := os.ReadFile(c.caFile)
	if err != nil {
		return false, err
	}
	pool := x509.NewCertPool()
	if !pool.AppendCertsFromPEM(caPEM) {
		return false, fmt.Errorf("no certificate in %s", c.caFile)
	}
	pw, err := os.ReadFile(c.passwordFile)
	if err != nil {
		return false, err
	}
	rec := newRecorder()

	console, err := signIn(base, pool, c, strings.TrimSpace(string(pw)), rec)
	if err != nil {
		return false, err
	}
	fmt.Printf("signed in as %s / %s\n", c.org, c.email)

	// Enrollment: tokens in batches of 50 (the open-token ceiling is 200, D-155).
	start := time.Now()
	devs := make([]*device, 0, c.devices)
	for len(devs) < c.devices {
		n := min(50, c.devices-len(devs))
		tokens, err := createTokens(console, base, n, rec)
		if err != nil {
			return false, fmt.Errorf("enrollment tokens: %w", err)
		}
		batch := make([]*device, n)
		var wg sync.WaitGroup
		sem := make(chan struct{}, c.enrollParallel)
		for i := range n {
			wg.Add(1)
			sem <- struct{}{}
			go func() {
				defer wg.Done()
				defer func() { <-sem }()
				d, err := newDevice(len(devs)+i, base.Host, c.agentName, pool)
				if err != nil {
					fmt.Fprintln(os.Stderr, "device key:", err)
					return
				}
				if d.enroll(tokens[i], rec) {
					batch[i] = d
				}
			}()
		}
		wg.Wait()
		for _, d := range batch {
			if d != nil {
				devs = append(devs, d)
			}
		}
		if len(batch) > 0 && countNil(batch) == len(batch) {
			return false, fmt.Errorf("every enrollment of a batch failed: %v", rec.codes["enroll_try"])
		}
		fmt.Printf("enrolled %d of %d (answers so far %v)\n", len(devs), c.devices, rec.codes["enroll"])
	}
	enrollWindow := time.Since(start)

	// Steady phase.
	fmt.Printf("steady phase: %d devices, heartbeat every %s, console %.1f/s, %s\n", len(devs), c.interval, c.consoleRate, c.duration)
	ctx, cancel := context.WithTimeout(context.Background(), c.duration)
	defer cancel()
	var wg sync.WaitGroup
	for _, d := range devs {
		wg.Add(1)
		go func() { defer wg.Done(); d.beat(ctx, c.interval, rec) }()
	}
	if c.consoleRate > 0 {
		wg.Add(1)
		go func() { defer wg.Done(); readDevices(ctx, console, base, c.consoleRate, rec) }()
	}
	steadyStart := time.Now()
	wg.Wait()
	steady := time.Since(steadyStart)

	tries := rec.report("enroll_try", enrollWindow, c)
	// Waits asked by the server (429/503 with Retry-After) are by design; the enroll line judges the result.
	kept := tries.FailReasons[:0]
	for _, r := range tries.FailReasons {
		if !strings.HasPrefix(r, "errors") {
			kept = append(kept, r)
		}
	}
	tries.FailReasons, tries.Passed = kept, len(kept) == 0
	reports := []opReport{
		tries,
		rec.report("heartbeat", steady, c),
	}
	if c.consoleRate > 0 {
		reports = append(reports, rec.report("console_device_list", steady, c))
	}
	final := rec.report("enroll", enrollWindow, c)
	final.P50Ms, final.P95Ms, final.P99Ms, final.MaxMs, final.FailReasons = 0, 0, 0, 0, nil
	if final.ErrorShare > c.maxErrors {
		final.FailReasons = []string{fmt.Sprintf("devices not enrolled %.2f%%", 100*final.ErrorShare)}
	}
	final.Passed = len(final.FailReasons) == 0
	reports = append(reports, final)
	ok := true
	fmt.Printf("\n%-20s %8s %7s %8s %8s %8s %8s %8s  %s\n", "operation", "requests", "errors", "per s", "p50 ms", "p95 ms", "p99 ms", "max ms", "result")
	for _, r := range reports {
		res := "PASS"
		if !r.Passed {
			res = "FAIL " + strings.Join(r.FailReasons, "; ")
			ok = false
		}
		fmt.Printf("%-20s %8d %6.2f%% %8.1f %8.1f %8.1f %8.1f %8.1f  %s\n", r.Operation, r.Requests, 100*r.ErrorShare,
			r.PerSecond, r.P50Ms, r.P95Ms, r.P99Ms, r.MaxMs, res)
		if len(r.Codes) > 0 {
			fmt.Printf("%-20s codes %v\n", "", r.Codes)
		}
	}
	for k, v := range rec.bodies {
		fmt.Printf("example answer %s: %s\n", k, v)
	}
	if c.out != "" {
		body, _ := json.MarshalIndent(map[string]any{"failingAnswers": rec.bodies,
			"devices": len(devs), "interval": c.interval.String(), "duration": c.duration.String(),
			"thresholds": map[string]any{"p95": c.p95.String(), "p99": c.p99.String(), "maxErrors": c.maxErrors},
			"operations": reports, "passed": ok, "finishedAt": time.Now().UTC().Format(time.RFC3339),
		}, "", "  ")
		if err := os.WriteFile(c.out, body, 0o644); err != nil {
			return false, err
		}
	}
	return ok, nil
}

func countNil(ds []*device) int {
	n := 0
	for _, d := range ds {
		if d == nil {
			n++
		}
	}
	return n
}

// ---- console side

func signIn(base *url.URL, pool *x509.CertPool, c config, password string, rec *recorder) (*http.Client, error) {
	jar, _ := cookiejar.New(nil)
	client := &http.Client{Jar: jar, Timeout: 30 * time.Second, Transport: &http.Transport{
		TLSClientConfig: &tls.Config{RootCAs: pool, ServerName: base.Hostname(), MinVersion: tls.VersionTLS12},
	}}
	// The console certificate is for localhost; a numeric address keeps working through ServerName.
	if net.ParseIP(base.Hostname()) != nil {
		client.Transport.(*http.Transport).TLSClientConfig.ServerName = "localhost"
	}
	body, _ := json.Marshal(map[string]string{"signInName": c.org, "email": c.email, "password": password})
	code, _, err := call(client, base, http.MethodPost, "/api/v1/session", body, rec, "sign_in")
	if err != nil {
		return nil, err
	}
	if code != http.StatusOK {
		return nil, fmt.Errorf("sign-in answered %d (the insecure-test build signs in with the password alone)", code)
	}
	return client, nil
}

func call(client *http.Client, base *url.URL, method, path string, body []byte, rec *recorder, op string) (int, []byte, error) {
	req, _ := http.NewRequest(method, base.String()+path, bytes.NewReader(body))
	if body != nil {
		req.Header.Set("Content-Type", "application/json")
	}
	req.Header.Set("Origin", base.Scheme+"://"+base.Host)
	t := time.Now()
	resp, err := client.Do(req)
	d := time.Since(t)
	if err != nil {
		rec.add(op, d, "transport", false)
		return 0, nil, err
	}
	defer resp.Body.Close()
	data, _ := io.ReadAll(io.LimitReader(resp.Body, 4<<20))
	rec.add(op, d, fmt.Sprint(resp.StatusCode), resp.StatusCode < 300)
	if resp.StatusCode >= 300 {
		rec.example(op, fmt.Sprint(resp.StatusCode), data)
	}
	return resp.StatusCode, data, nil
}

func createTokens(client *http.Client, base *url.URL, n int, rec *recorder) ([]string, error) {
	body, _ := json.Marshal(map[string]any{"count": n, "label": "load test"})
	code, data, err := call(client, base, http.MethodPost, "/api/v1/enrollment-tokens", body, rec, "create_tokens")
	if err != nil {
		return nil, err
	}
	if code != http.StatusCreated {
		return nil, fmt.Errorf("answered %d: %s", code, truncate(data))
	}
	var out struct {
		Tokens []struct{ Token string } `json:"tokens"`
	}
	if err := json.Unmarshal(data, &out); err != nil || len(out.Tokens) != n {
		return nil, fmt.Errorf("unexpected answer: %s", truncate(data))
	}
	vals := make([]string, n)
	for i, t := range out.Tokens {
		vals[i] = t.Token
	}
	return vals, nil
}

func readDevices(ctx context.Context, client *http.Client, base *url.URL, rate float64, rec *recorder) {
	tick := time.NewTicker(time.Duration(float64(time.Second) / rate))
	defer tick.Stop()
	for {
		select {
		case <-ctx.Done():
			return
		case <-tick.C:
			_, _, _ = call(client, base, http.MethodGet, "/api/v1/devices?limit=50", nil, rec, "console_device_list")
		}
	}
}

func truncate(b []byte) string {
	if len(b) > 300 {
		return string(b[:300]) + "..."
	}
	return string(b)
}

// ---- agent side

type device struct {
	n       int
	client  *http.Client
	base    string
	pubB64  string
	counter int64
	startID string
}

func newDevice(n int, hostPort, agentName string, pool *x509.CertPool) (*device, error) {
	key, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		return nil, err
	}
	tmpl := &x509.Certificate{
		SerialNumber: big.NewInt(1), Subject: pkix.Name{CommonName: "classguard-device"},
		NotBefore: time.Now().Add(-time.Hour), NotAfter: time.Now().Add(365 * 24 * time.Hour),
		KeyUsage: x509.KeyUsageDigitalSignature, ExtKeyUsage: []x509.ExtKeyUsage{x509.ExtKeyUsageClientAuth},
	}
	der, err := x509.CreateCertificate(rand.Reader, tmpl, tmpl, &key.PublicKey, key)
	if err != nil {
		return nil, err
	}
	spki, err := x509.MarshalPKIXPublicKey(&key.PublicKey)
	if err != nil {
		return nil, err
	}
	_, port, _ := net.SplitHostPort(hostPort)
	dialer := &net.Dialer{Timeout: 10 * time.Second}
	tr := &http.Transport{
		// The agent name points at the server under test, whatever the resolver says.
		DialContext: func(ctx context.Context, network, _ string) (net.Conn, error) {
			return dialer.DialContext(ctx, network, hostPort)
		},
		TLSClientConfig: &tls.Config{
			RootCAs: pool, ServerName: agentName, MinVersion: tls.VersionTLS13,
			Certificates: []tls.Certificate{{Certificate: [][]byte{der}, PrivateKey: key}},
		},
		MaxIdleConnsPerHost: 1,
	}
	return &device{
		n: n, client: &http.Client{Transport: tr, Timeout: 30 * time.Second},
		base: "https://" + net.JoinHostPort(agentName, port), pubB64: base64.StdEncoding.EncodeToString(spki),
		startID: fmt.Sprintf("load-%d-%d", n, time.Now().UnixNano()),
	}, nil
}

func (d *device) post(path string, payload any, rec *recorder, op string) int {
	code, _ := d.postWait(path, payload, rec, op)
	return code
}

// postWait also gives the Retry-After of the answer (0 when none).
func (d *device) postWait(path string, payload any, rec *recorder, op string) (int, time.Duration) {
	body, _ := json.Marshal(payload)
	req, _ := http.NewRequest(http.MethodPost, d.base+path, bytes.NewReader(body))
	req.Header.Set("Content-Type", "application/json")
	t := time.Now()
	resp, err := d.client.Do(req)
	dur := time.Since(t)
	if err != nil {
		rec.add(op, dur, "transport", false)
		return 0, 0
	}
	data, _ := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	resp.Body.Close()
	rec.add(op, dur, fmt.Sprint(resp.StatusCode), resp.StatusCode < 300)
	if resp.StatusCode >= 300 {
		rec.example(op, fmt.Sprint(resp.StatusCode), data)
	}
	var wait time.Duration
	if s, err := strconv.Atoi(resp.Header.Get("Retry-After")); err == nil && s > 0 {
		wait = time.Duration(s) * time.Second
	}
	return resp.StatusCode, wait
}

// enroll behaves like the agent (client.Enroll): a 429 or 503 with Retry-After is tried again, up to 10 times.
// Those answers are counted under enroll_waited, so the enroll line shows only final results.
func (d *device) enroll(token string, rec *recorder) bool {
	body := map[string]any{
		"token": token, "publicKey": d.pubB64, "name": fmt.Sprintf("LOAD-PC-%04d", d.n), "os": "windows",
		"osVersion": "load test", "agentVersion": "0.0.0-load", "keyProtection": "file",
	}
	for range 10 {
		code, wait := d.postWait("/agent/v1/enroll", body, rec, "enroll_try")
		if (code == http.StatusTooManyRequests || code == http.StatusServiceUnavailable) && wait > 0 {
			rec.add("enroll_waited", wait, fmt.Sprint(code), true)
			time.Sleep(min(wait, time.Minute) + time.Duration(mrand.Int64N(int64(2*time.Second))))
			continue
		}
		rec.add("enroll", 0, fmt.Sprint(code), code == http.StatusCreated || code == http.StatusOK)
		return code == http.StatusCreated || code == http.StatusOK
	}
	rec.add("enroll", 0, "gave_up", false)
	return false
}

func (d *device) beat(ctx context.Context, interval time.Duration, rec *recorder) {
	// Spread the first heartbeats over one interval, like agents that started at different times.
	wait := time.Duration(mrand.Int64N(int64(interval)))
	for {
		select {
		case <-ctx.Done():
			return
		case <-time.After(wait):
		}
		d.counter++
		d.post("/agent/v1/heartbeat", map[string]any{
			"agentVersion": "0.0.0-load", "osVersion": "load test", "counter": d.counter, "startId": d.startID,
		}, rec, "heartbeat")
		// 10 % variation around the interval (D-157).
		wait = interval + time.Duration((mrand.Float64()*0.2-0.1)*float64(interval))
	}
}
