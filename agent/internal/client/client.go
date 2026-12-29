// Package client speaks the agent API of the server (SRS §6.3) over TLS with the device key (ADR-009).
// The agent always starts the connection and checks the server certificate and name before sending anything
// (FR-AGENT-003/1); no setting switches that check off (FR-AGENT-003/2).
package client

import (
	"bytes"
	"context"
	"crypto/tls"
	"crypto/x509"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	mrand "math/rand/v2"
	"net"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Client talks to one server.
type Client struct {
	base      string
	http      *http.Client
	transport *http.Transport
	// rt is what sends requests: transport itself, or the signing layer over it (D-289).
	rt     http.RoundTripper
	mu     sync.RWMutex
	device tls.Certificate
}

// Signed tells whether this client signs each request instead of showing the device key in TLS (D-289).
func (c *Client) Signed() bool {
	_, ok := c.rt.(*signingTransport)
	return ok
}

// SetCertificate makes the client present another device key (FR-AGENT-004 renewal); open connections are closed so
// that the next request makes a new TLS handshake with it.
func (c *Client) SetCertificate(device tls.Certificate) {
	c.mu.Lock()
	c.device = device
	c.mu.Unlock()
	c.transport.CloseIdleConnections()
}

func (c *Client) certificate() *tls.Certificate {
	c.mu.RLock()
	defer c.mu.RUnlock()
	d := c.device
	return &d
}

// New builds a client for server ("name" or "name:port") that trusts only the given authorities and presents
// the device certificate. TLS 1.2 is the minimum; Go prefers TLS 1.3 (D-161). address, when not empty, is the
// "host:port" to connect to instead of resolving the name (a school network without DNS for the server); the
// certificate is still checked against the server name.
func New(server, address string, authorities []byte, device tls.Certificate) (*Client, error) {
	signed := isSigned(authorities)
	pool := x509.NewCertPool()
	if signed {
		var err error
		if pool, err = signedPool(authorities); err != nil {
			return nil, err
		}
	} else if !pool.AppendCertsFromPEM(authorities) {
		return nil, errors.New("no certificate authority in the given file")
	}
	host := server
	if h, _, err := net.SplitHostPort(server); err == nil {
		host = h
	}
	c := &Client{base: "https://" + server, device: device}
	config := &tls.Config{
		RootCAs:    pool,
		ServerName: host,
		MinVersion: tls.VersionTLS12,
		GetClientCertificate: func(*tls.CertificateRequestInfo) (*tls.Certificate, error) {
			return c.certificate(), nil
		},
	}
	transport := &http.Transport{
		TLSClientConfig:     config,
		ForceAttemptHTTP2:   true,
		TLSHandshakeTimeout: 15 * time.Second,
		IdleConnTimeout:     90 * time.Second,
		MaxIdleConns:        2,
		Proxy:               nil, // a school proxy that breaks TLS would fail the name check anyway
	}
	if address != "" {
		dialer := &net.Dialer{Timeout: 15 * time.Second}
		transport.DialContext = func(ctx context.Context, network, _ string) (net.Conn, error) {
			return dialer.DialContext(ctx, network, address)
		}
	}
	if signed {
		// The proxy in front of the server ends TLS: no client certificate in the handshake, a signature instead.
		config.GetClientCertificate = nil
	}
	c.transport = transport
	c.rt = transport
	if signed {
		c.rt = &signingTransport{next: transport, client: c, audience: strings.ToLower(host)}
	}
	c.http = &http.Client{Transport: c.rt, Timeout: 30 * time.Second}
	return c, nil
}

// Error is an answer other than success.
type Error struct {
	Status     int
	Code       string // the "code" of the error body, for example credential_refused
	Field      string
	RetryAfter time.Duration
}

func (e *Error) Error() string {
	if e.Field != "" {
		return fmt.Sprintf("server answered %d %s (%s)", e.Status, e.Code, e.Field)
	}
	return fmt.Sprintf("server answered %d %s", e.Status, e.Code)
}

// EnrollRequest is the body of POST /agent/v1/enroll: a single-use Token or a RoomCode (D-176), never both. Neither
// is ever logged.
type EnrollRequest struct {
	Token         string `json:"token,omitempty"`
	RoomCode      string `json:"roomCode,omitempty"`
	PublicKey     string `json:"publicKey"`
	Name          string `json:"name"`
	OS            string `json:"os"`
	OSVersion     string `json:"osVersion,omitempty"`
	AgentVersion  string `json:"agentVersion"`
	KeyProtection string `json:"keyProtection,omitempty"`
}

// Enrolled is the answer of a successful enrollment.
type Enrolled struct {
	DeviceID    string    `json:"deviceId"`
	Fingerprint string    `json:"fingerprint"`
	ExpiresAt   time.Time `json:"expiresAt"`
}

// enrollWaitCap bounds one wait between enrollment attempts, whatever Retry-After says.
var enrollWaitCap = time.Minute

// Enroll redeems the token for the device key of the connection. A 429 or 503 with Retry-After is tried again after
// that time (with up to 2 s of variation) until ctx ends: the server counts enrollments still in progress against
// the limit per network address (D-159), so a whole room installing at once behind one school address gets 429 for
// some computers although every enrollment succeeds (found by the load test of map 21.11). Repeating is safe: the
// same token and key again within 24 hours answers the same device (D-160).
func (c *Client) Enroll(ctx context.Context, r EnrollRequest) (Enrolled, error) {
	for {
		var out Enrolled
		err := c.post(ctx, "/agent/v1/enroll", r, &out)
		var e *Error
		if !errors.As(err, &e) || (e.Status != http.StatusTooManyRequests && e.Status != http.StatusServiceUnavailable) ||
			e.RetryAfter <= 0 {
			return out, err
		}
		wait := min(e.RetryAfter, enrollWaitCap) + time.Duration(mrand.Int64N(int64(2*time.Second)))
		if deadline, ok := ctx.Deadline(); ok && time.Until(deadline) < wait {
			return out, err
		}
		select {
		case <-ctx.Done():
			return out, err
		case <-time.After(wait):
		}
	}
}

// Beat is the body of POST /agent/v1/heartbeat; the device itself is known only from the TLS key.
type Beat struct {
	AgentVersion        string  `json:"agentVersion"`
	OSVersion           string  `json:"osVersion,omitempty"`
	KeyProtection       string  `json:"keyProtection,omitempty"`
	PolicyChecksum      string  `json:"policyChecksum,omitempty"` // checksum of the rules applied now (C-5b)
	SessionAccount      string  `json:"sessionAccount,omitempty"`
	SessionAccountAdmin *bool   `json:"sessionAccountAdmin,omitempty"`
	Events              []Event `json:"events,omitempty"`   // C-6: at most 10
	Counter             uint64  `json:"counter,omitempty"`  // FR-DEV-003: rises with every heartbeat, also across restarts
	StartID             string  `json:"startId,omitempty"`  // FR-DEV-003: names this start of the agent
	Platform            string  `json:"platform,omitempty"` // map 6.10: system and processor, for example windows-amd64
}

// Event is something the agent did or refused (C-6); the server writes the history line itself.
type Event struct {
	Type      string   `json:"type"` // browsers_stopped, rules_refused, policies_failed
	Processes []string `json:"processes,omitempty"`
	Reason    string   `json:"reason,omitempty"` // signature, device, older, format, other
}

// BeatAnswer is the answer of an accepted heartbeat.
type BeatAnswer struct {
	ServerTime      time.Time         `json:"serverTime"`
	IntervalSeconds int               `json:"intervalSeconds"`
	Tasks           []json.RawMessage `json:"tasks"`
	PolicyChanged   bool              `json:"policyChanged"`
	Update          *UpdateOffer      `json:"update,omitempty"` // map 6.10: a release for this computer
	// RemovalPermit allows removing the agent with a removal code (map 6.15, D-267); signed like a task.
	RemovalPermit *SignedTask `json:"removalPermit,omitempty"`
}

// Renewal is the body of POST /agent/v1/credential (FR-AGENT-004).
type Renewal struct {
	PublicKey     string `json:"publicKey"`
	Proof         string `json:"proof"`
	KeyProtection string `json:"keyProtection,omitempty"`
}

// Renewed is the answer of an accepted renewal.
type Renewed struct {
	Fingerprint string    `json:"fingerprint"`
	ExpiresAt   time.Time `json:"expiresAt"`
}

// RenewCredential asks for a new credential with the present key; the proof is the new key's signature.
func (c *Client) RenewCredential(ctx context.Context, r Renewal) (Renewed, error) {
	var out Renewed
	err := c.post(ctx, "/agent/v1/credential", r, &out)
	return out, err
}

// ConfirmCredential uses the new key for the first time; the server ends the old credential.
func (c *Client) ConfirmCredential(ctx context.Context) error {
	var out struct {
		ExpiresAt time.Time `json:"expiresAt"`
	}
	return c.post(ctx, "/agent/v1/credential/confirm", struct{}{}, &out)
}

// Heartbeat sends one heartbeat.
func (c *Client) Heartbeat(ctx context.Context, b Beat) (BeatAnswer, error) {
	var out BeatAnswer
	err := c.post(ctx, "/agent/v1/heartbeat", b, &out)
	return out, err
}

// SignedRules is the answer of GET /agent/v1/rules (classroom track C-4); the agent verifies it before use.
type SignedRules struct {
	Format    int    `json:"format"`
	KeyID     string `json:"keyId"`
	Checksum  string `json:"checksum"`
	Document  string `json:"document"`
	Signature string `json:"signature"`
}

// Rules asks for the signed rules; with known (the checksum of the rules the agent has) the server answers 304
// while they are unchanged, and changed is then false.
// keyIDs, the rules keys the agent trusts, go in the header ClassGuard-Rules-Keys so the operator sees when every
// computer has learnt the next key (map 7.17, D-249).
func (c *Client) Rules(ctx context.Context, known string, keyIDs ...string) (rules SignedRules, changed bool, err error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.base+"/agent/v1/rules", nil)
	if err != nil {
		return rules, false, err
	}
	req.Header.Set("Accept", "application/json")
	if known != "" {
		req.Header.Set("If-None-Match", strconv.Quote(known))
	}
	if len(keyIDs) > 0 {
		req.Header.Set("ClassGuard-Rules-Keys", strings.Join(keyIDs, ","))
	}
	status, err := c.do(req, &rules)
	return rules, err == nil && status != http.StatusNotModified, err
}

// Inventory is the body of PUT /agent/v1/inventory (FR-INV-001, SRS §7.3): the facts, or Unchanged without them.
// A value that could not be read is left out, optionally with a reason in Unknown.
type Inventory struct {
	CollectedAt    time.Time         `json:"collectedAt"`
	Unchanged      bool              `json:"unchanged,omitempty"`
	HostName       string            `json:"hostName,omitempty"`
	Manufacturer   string            `json:"manufacturer,omitempty"`
	Model          string            `json:"model,omitempty"`
	SerialNumber   string            `json:"serialNumber,omitempty"`
	Processor      string            `json:"processor,omitempty"`
	ProcessorCores int               `json:"processorCores,omitempty"`
	MemoryBytes    uint64            `json:"memoryBytes,omitempty"`
	DiskBytes      uint64            `json:"diskBytes,omitempty"`
	DiskFreeBytes  *uint64           `json:"diskFreeBytes,omitempty"`
	SystemName     string            `json:"systemName,omitempty"`
	SystemVersion  string            `json:"systemVersion,omitempty"`
	SystemBuild    string            `json:"systemBuild,omitempty"`
	Architecture   string            `json:"architecture,omitempty"`
	Unknown        map[string]string `json:"unknown,omitempty"`
	// Software is the installed programs; nil leaves the stored list as it is (not read this time).
	Software *[]Program `json:"software,omitempty"`
	// Protection is the protection state (FR-INV-002, FR-INV-004); nil leaves the stored state as it is.
	Protection *Protection `json:"protection,omitempty"`
	// Networks is the network adapters (map 5.17, D-273); nil leaves the stored list as it is (not read this time).
	Networks *[]Adapter `json:"networks,omitempty"`
}

// Adapter is one network adapter of an inventory report: name, hardware address and IPv4 addresses.
type Adapter struct {
	Name string   `json:"name"`
	MAC  string   `json:"mac"`
	IPv4 []string `json:"ipv4"`
}

// Protection is the protection part of an inventory report; an empty state is unknown (absent).
type Protection struct {
	DiskEncryption   string            `json:"diskEncryption,omitempty"`
	Firewall         string            `json:"firewall,omitempty"`
	ScreenLock       string            `json:"screenLock,omitempty"`
	UpdatesMissing   *int              `json:"updatesMissing,omitempty"`
	UpdatesCheckedAt *time.Time        `json:"updatesCheckedAt,omitempty"`
	Unknown          map[string]string `json:"unknown,omitempty"`
}

// Program is one installed program of an inventory report.
type Program struct {
	Name      string `json:"name"`
	Version   string `json:"version,omitempty"`
	Publisher string `json:"publisher,omitempty"`
}

// SendInventory sends one inventory report; result is "stored" or "confirmed".
func (c *Client) SendInventory(ctx context.Context, inv Inventory) (string, error) {
	var out struct {
		Result string `json:"result"`
	}
	err := c.send(ctx, http.MethodPut, "/agent/v1/inventory", inv, &out)
	return out.Result, err
}

// maxAnswer bounds an answer; signed rules of many large rule sets may take several MiB.
const maxAnswer = 16 << 20

func (c *Client) post(ctx context.Context, path string, body, out any) error {
	return c.send(ctx, http.MethodPost, path, body, out)
}

func (c *Client) send(ctx context.Context, method, path string, body, out any) error {
	data, err := json.Marshal(body)
	if err != nil {
		return err
	}
	req, err := http.NewRequestWithContext(ctx, method, c.base+path, bytes.NewReader(data))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json")
	_, err = c.do(req, out)
	return err
}

// do sends the request; a 2xx answer is read into out, 304 leaves out alone, anything else is an *Error.
func (c *Client) do(req *http.Request, out any) (int, error) {
	resp, err := c.http.Do(req)
	if err != nil {
		return 0, err
	}
	defer resp.Body.Close()
	if resp.StatusCode == http.StatusNotModified {
		return resp.StatusCode, nil
	}
	answer, err := io.ReadAll(io.LimitReader(resp.Body, maxAnswer))
	if err != nil {
		return resp.StatusCode, err
	}
	if resp.StatusCode/100 != 2 {
		e := &Error{Status: resp.StatusCode}
		var problem struct {
			Code  string `json:"code"`
			Field string `json:"field"`
		}
		if json.Unmarshal(answer, &problem) == nil {
			e.Code, e.Field = problem.Code, problem.Field
		}
		if s, err := strconv.Atoi(resp.Header.Get("Retry-After")); err == nil && s > 0 {
			e.RetryAfter = time.Duration(s) * time.Second
		}
		return resp.StatusCode, e
	}
	return resp.StatusCode, json.Unmarshal(answer, out)
}

// Metrics is a sample of map section 10 (D-205); a value that could not be read is nil.
type Metrics struct {
	PeriodSeconds      int      `json:"periodSeconds"`
	CPUAvg             *float64 `json:"cpuAvg,omitempty"`
	CPUMax             *float64 `json:"cpuMax,omitempty"`
	MemoryUsedBytes    *uint64  `json:"memoryUsedBytes,omitempty"`
	MemoryTotalBytes   *uint64  `json:"memoryTotalBytes,omitempty"`
	DiskUsedBytes      *uint64  `json:"diskUsedBytes,omitempty"`
	DiskTotalBytes     *uint64  `json:"diskTotalBytes,omitempty"`
	NetSentBytes       *uint64  `json:"netSentBytes,omitempty"`
	NetReceivedBytes   *uint64  `json:"netReceivedBytes,omitempty"`
	UptimeSeconds      *uint64  `json:"uptimeSeconds,omitempty"`
	AgentUptimeSeconds *uint64  `json:"agentUptimeSeconds,omitempty"`
	RulesFailing       *bool    `json:"rulesFailing,omitempty"`
	// Health is the latest disk and battery reading (map 10.9, D-271), about once an hour; absent otherwise.
	Health *Health `json:"health,omitempty"`
	// D-281: network quality of the sample, the busiest programs of the period, and about once an hour the updates
	// and error counts.
	Quality  *Quality      `json:"quality,omitempty"`
	Programs []BusyProgram `json:"programs,omitempty"`
	Events   *Events       `json:"events,omitempty"`
}

// Quality is the connection time and loss to the server and to the gateway.
type Quality struct {
	ServerMs    *float64 `json:"serverMs,omitempty"`
	ServerLoss  int      `json:"serverLoss"`
	GatewayMs   *float64 `json:"gatewayMs,omitempty"`
	GatewayLoss *int     `json:"gatewayLoss,omitempty"`
}

// BusyProgram is one of the busiest programs of a period, by name only.
type BusyProgram struct {
	Name        string  `json:"name"`
	CPU         float64 `json:"cpu"`
	MemoryBytes uint64  `json:"memoryBytes"`
}

// Events are the updates of the last 30 days and the error counts of a time span.
type Events struct {
	Since   time.Time    `json:"since"`
	Until   time.Time    `json:"until"`
	Updates []Update     `json:"updates"`
	Errors  []ErrorCount `json:"errors"`
}

// Update is one installed update.
type Update struct {
	Name        string    `json:"name"`
	InstalledAt time.Time `json:"installedAt"`
}

// ErrorCount is the number of errors of one source and event number.
type ErrorCount struct {
	Source string `json:"source"`
	ID     int    `json:"id"`
	Count  int    `json:"count"`
}

// Health is what the system says of its disks and battery; an absent value is unknown.
type Health struct {
	Disks   []DiskHealth `json:"disks,omitempty"`
	Battery *Battery     `json:"battery,omitempty"`
}

// DiskHealth is one physical disk: status ok, warning, failing or unknown (the disk's own verdict).
type DiskHealth struct {
	Name         string `json:"name"`
	Model        string `json:"model,omitempty"`
	Status       string `json:"status"`
	TemperatureC *int   `json:"temperatureC,omitempty"`
	WearPercent  *int   `json:"wearPercent,omitempty"`
	PowerOnHours *int   `json:"powerOnHours,omitempty"`
}

// Battery is the computer's battery.
type Battery struct {
	ChargePercent *int  `json:"chargePercent,omitempty"`
	HealthPercent *int  `json:"healthPercent,omitempty"`
	Cycles        *int  `json:"cycles,omitempty"`
	OnPower       *bool `json:"onPower,omitempty"`
}

// SendMetrics sends a sample (PUT /agent/v1/metrics); 429 carries RetryAfter.
func (c *Client) SendMetrics(ctx context.Context, m Metrics) error {
	var out struct {
		Result string `json:"result"`
	}
	return c.send(ctx, http.MethodPut, "/agent/v1/metrics", m, &out)
}

// PolicyResult is the result of one managed device setting (FR-POL-004, D-240).
type PolicyResult struct {
	Setting       string    `json:"setting"`
	Result        string    `json:"result"` // applied, failed, not_supported, pending or released
	Reason        string    `json:"reason,omitempty"`
	PolicyID      *string   `json:"policyId,omitempty"`
	PolicyVersion *int      `json:"policyVersion,omitempty"`
	Time          time.Time `json:"time"`
}

// SendPolicyResults sends up to 10 results for the signed rules with the given checksum
// (POST /agent/v1/policy-results).
func (c *Client) SendPolicyResults(ctx context.Context, checksum string, results []PolicyResult) error {
	body := struct {
		PolicyChecksum string         `json:"policyChecksum"`
		Results        []PolicyResult `json:"results"`
	}{checksum, results}
	var out struct {
		Changed int `json:"changed"`
	}
	return c.post(ctx, "/agent/v1/policy-results", body, &out)
}
