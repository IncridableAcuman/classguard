// Package rules verifies, keeps and evaluates the signed effective rules of the computer (classroom track C-4 and
// C-5b, D-178). The server signs a canonical JSON document with Ed25519; the agent checks the signature with the
// public key of its installation before it reads one field, refuses a document for another device or one older than
// the document it applies, and keeps the last good document so the rules go on working without the server. Which
// rule set applies is decided here from the computer's clock in the organization's time zone: a lesson of the room
// when one runs now, otherwise the rule set outside lessons, otherwise none.
package rules

import (
	"bytes"
	"crypto/ed25519"
	"crypto/x509"
	"encoding/base64"
	"encoding/json"
	"encoding/pem"
	"errors"
	"fmt"
	"strings"
	"time"

	// Windows has no time zone database of its own that Go can read.
	_ "time/tzdata"
)

// Format is the document format this agent understands.
const Format = 1

// Signed is the answer of GET /agent/v1/rules and the content of rules.json.
type Signed struct {
	Format    int    `json:"format"`
	KeyID     string `json:"keyId"`
	Checksum  string `json:"checksum"`
	Document  string `json:"document"`  // base64 of the canonical JSON
	Signature string `json:"signature"` // base64 of the Ed25519 signature of those bytes
}

// RuleSet is one published version of a rule set.
type RuleSet struct {
	Name    string   `json:"name"`
	Mode    string   `json:"mode"` // block or allow_only
	Domains []string `json:"domains"`
	Pages   []string `json:"pages"`
	// AppMode and Apps are the program rules (map 9.2 to 9.4, D-257): block or allow_only with program file names
	// and folders; absent (off) on sets without them and from older servers.
	AppMode string   `json:"appMode,omitempty"`
	Apps    []string `json:"apps,omitempty"`
	// Categories are the site categories the set blocks (map 8.6, D-263), only through the DNS filter.
	Categories []string `json:"categories,omitempty"`
}

// CategoryList names the version of a site category list: its SHA-256 and number of domains.
type CategoryList struct {
	SHA256 string `json:"sha256"`
	Count  int    `json:"count"`
}

// Lesson is one weekly lesson: ISO weekday (1 = Monday), start and end as HH:MM in the time zone of the document.
type Lesson struct {
	Weekday int    `json:"weekday"`
	Start   string `json:"start"`
	End     string `json:"end"`
	RuleSet string `json:"ruleSet"`
}

// Room is the room of the computer.
type Room struct {
	ID   string `json:"id"`
	Name string `json:"name"`
}

// Source is a policy version that gives a setting its value (D-152).
type Source struct {
	PolicyID string `json:"policyId"`
	Name     string `json:"name"`
	Version  int    `json:"version"`
}

// Setting is one managed device setting: its value (true for firewall, minutes for screenLockMinutes) and its
// source policies, sorted by name.
type Setting struct {
	Value   json.RawMessage `json:"value"`
	Sources []Source        `json:"sources"`
}

// Document is the verified content.
type Document struct {
	Format         int                `json:"format"`
	OrganizationID string             `json:"organizationId"`
	DeviceID       string             `json:"deviceId"`
	Checksum       string             `json:"checksum"`
	IssuedAt       time.Time          `json:"issuedAt"`
	Room           *Room              `json:"room"`
	TimeZone       string             `json:"timeZone"`
	OutsideLessons *string            `json:"outsideLessons"`
	Lessons        []Lesson           `json:"lessons"`
	RuleSets       map[string]RuleSet `json:"ruleSets"`
	// Settings are the managed device settings (D-240): firewall and screenLockMinutes, each absent while no policy
	// manages it. Older servers send none.
	Settings map[string]Setting `json:"settings"`
	// NextKey announces the key the server will sign with next (map 7.17, D-249); absent outside a key change.
	NextKey *NextKey `json:"nextKey"`
	// DNSFilter turns the agent's DNS filter on (map 8.13, D-261), an organization setting; older servers send none.
	DNSFilter bool `json:"dnsFilter"`
	// CategoryLists are the lists of the categories the rule sets name, to download (map 8.6, D-263).
	CategoryLists map[string]CategoryList `json:"categoryLists,omitempty"`
	// Bell are the ring times of a bell computer (D-275); absent on other computers and from older servers.
	Bell *Bell `json:"bell,omitempty"`

	location *time.Location
}

// Bell is the Smart Bell of a computer that rings (D-275).
type Bell struct {
	Sound string     `json:"sound"`
	Times []RingTime `json:"times"`
}

// RingTime is one ring: weekday 1 = Monday, At as HH:MM in the rules' time zone, Kind start, end or warning.
type RingTime struct {
	Weekday int    `json:"weekday"`
	At      string `json:"at"`
	Kind    string `json:"kind"`
}

// Local is now in the rules' time zone (the computer's own zone before the document was checked).
func (d *Document) Local(now time.Time) time.Time {
	if d.location == nil {
		return now
	}
	return now.In(d.location)
}

// ErrSignature means that the document is not signed by a key this installation trusts.
var ErrSignature = errors.New("rules: signature does not verify")

// ErrOtherDevice means that the document is signed for another device.
var ErrOtherDevice = errors.New("rules: the document is for another device")

// ErrFormat means that the document is in a format this agent does not understand.
var ErrFormat = errors.New("rules: format not understood")

// Reason names a refusal for the heartbeat event rules_refused: signature, device, format or other.
func Reason(err error) string {
	switch {
	case errors.Is(err, ErrSignature):
		return "signature"
	case errors.Is(err, ErrOtherDevice):
		return "device"
	case errors.Is(err, ErrFormat):
		return "format"
	default:
		return "other"
	}
}

// ParsePublicKey reads the rules public key: a PEM "PUBLIC KEY" (as openssl pkey -pubout writes it) or the 32 raw
// bytes in base64.
func ParsePublicKey(data []byte) (ed25519.PublicKey, error) {
	if block, _ := pem.Decode(data); block != nil {
		if block.Type != "PUBLIC KEY" {
			return nil, fmt.Errorf("rules key: PEM block %q, want PUBLIC KEY", block.Type)
		}
		key, err := x509.ParsePKIXPublicKey(block.Bytes)
		if err != nil {
			return nil, fmt.Errorf("rules key: %w", err)
		}
		ed, ok := key.(ed25519.PublicKey)
		if !ok {
			return nil, errors.New("rules key: not an Ed25519 key")
		}
		return ed, nil
	}
	raw, err := base64.StdEncoding.DecodeString(strings.TrimSpace(string(data)))
	if err != nil || len(raw) != ed25519.PublicKeySize {
		return nil, errors.New("rules key: neither a PEM public key nor 32 bytes in base64")
	}
	return ed25519.PublicKey(raw), nil
}

// Verify checks the signature with the trusted key of the document's key id (D-249), then reads the document and
// checks that it is for device, in a known format, names its rule sets and time zone correctly.
func Verify(s Signed, keys Keys, device string) (*Document, error) {
	data, err := base64.StdEncoding.DecodeString(s.Document)
	if err != nil {
		return nil, fmt.Errorf("rules: document is not base64: %w", err)
	}
	key, ok := keys.forID(s.KeyID)
	if !ok {
		return nil, ErrSignature
	}
	signature, err := base64.StdEncoding.DecodeString(s.Signature)
	if err != nil || !ed25519.Verify(key, data, signature) {
		return nil, ErrSignature
	}
	var d Document
	decoder := json.NewDecoder(bytes.NewReader(data))
	if err := decoder.Decode(&d); err != nil {
		return nil, fmt.Errorf("rules: %w", err)
	}
	if d.Format != Format {
		return nil, fmt.Errorf("%w: %d", ErrFormat, d.Format)
	}
	if !strings.EqualFold(d.DeviceID, device) {
		return nil, ErrOtherDevice
	}
	if d.Checksum == "" || d.Checksum != s.Checksum {
		return nil, errors.New("rules: checksum differs from the signed document")
	}
	if d.location, err = time.LoadLocation(d.TimeZone); err != nil {
		return nil, fmt.Errorf("rules: time zone %q: %w", d.TimeZone, err)
	}
	for _, l := range d.Lessons {
		start, ok1 := minutes(l.Start)
		end, ok2 := minutes(l.End)
		if l.Weekday < 1 || l.Weekday > 7 || !ok1 || !ok2 || start >= end {
			return nil, fmt.Errorf("rules: lesson %d %s-%s is not valid", l.Weekday, l.Start, l.End)
		}
		if err := d.known(l.RuleSet); err != nil {
			return nil, err
		}
	}
	if d.OutsideLessons != nil {
		if err := d.known(*d.OutsideLessons); err != nil {
			return nil, err
		}
	}
	return &d, nil
}

func (d *Document) known(key string) error {
	set, ok := d.RuleSets[key]
	if !ok {
		return fmt.Errorf("rules: rule set %q is not in the document", key)
	}
	if set.Mode != "block" && set.Mode != "allow_only" {
		return fmt.Errorf("rules: mode %q not understood", set.Mode)
	}
	return nil
}

// Active is what applies at one moment: the key and rule set (nil when none applies) and until when at the latest.
type Active struct {
	Key   string
	Set   *RuleSet
	Until time.Time
}

// At evaluates the document at now: a lesson running now (start included, end excluded), else the rule set outside
// lessons. Until is the next start or end of a lesson within a week, or now plus a week.
func (d *Document) At(now time.Time) Active {
	local := now.In(d.location)
	weekday := int(local.Weekday())
	if weekday == 0 {
		weekday = 7
	}
	minute := local.Hour()*60 + local.Minute()
	midnight := time.Date(local.Year(), local.Month(), local.Day(), 0, 0, 0, 0, d.location)
	until := now.Add(7 * 24 * time.Hour)
	var active Active
	for _, l := range d.Lessons {
		start, _ := minutes(l.Start)
		end, _ := minutes(l.End)
		if l.Weekday == weekday && start <= minute && minute < end {
			set := d.RuleSets[l.RuleSet]
			active = Active{Key: l.RuleSet, Set: &set}
		}
		for _, m := range []int{start, end} {
			days := (l.Weekday - weekday + 7) % 7
			at := midnight.AddDate(0, 0, days).Add(time.Duration(m) * time.Minute)
			if !at.After(now) {
				at = at.AddDate(0, 0, 7)
			}
			if at.Before(until) {
				until = at
			}
		}
	}
	if active.Set == nil && d.OutsideLessons != nil {
		set := d.RuleSets[*d.OutsideLessons]
		active = Active{Key: *d.OutsideLessons, Set: &set}
	}
	active.Until = until
	return active
}

func minutes(hhmm string) (int, bool) {
	t, err := time.Parse("15:04", hhmm)
	if err != nil || len(hhmm) != 5 {
		return 0, false
	}
	return t.Hour()*60 + t.Minute(), true
}
