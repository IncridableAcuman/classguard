// Package update replaces the agent with a new signed version and returns to the earlier one when the new version
// does not work (FR-AGENT-008, ADR-016, ADR-019, D-178, map 6.10).
//
// The release description is signed offline with Ed25519; the agent carries two public keys built into the program,
// "primary" and "reserve" (SECURITY_ARCHITECTURE §5). The description names version, system, processor type, size
// and SHA-256 of the program file; the agent checks the signature first, then every field, then the downloaded file.
// An unknown field is refused unless the description lists it under "optional" (FR-AGENT-008 alternative flow).
package update

import (
	"bytes"
	"crypto/ed25519"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"regexp"
	"strconv"
	"strings"
)

// Format is the only description format this agent understands.
const Format = 1

// MaxSize is the largest program file accepted.
const MaxSize = 64 << 20

// The key ids of the two built-in public keys.
const (
	KeyPrimary = "primary"
	KeyReserve = "reserve"
)

// PrimaryKey and ReserveKey are the built-in public keys (32 bytes, base64), set when the release is built:
//
//	go build -ldflags "-X uz.classguard/agent/internal/update.PrimaryKey=... -X uz.classguard/agent/internal/update.ReserveKey=..."
//
// A program built without them refuses every update.
var (
	PrimaryKey string
	ReserveKey string
)

// Description is the signed release description.
type Description struct {
	Format           int      `json:"format"`
	Version          string   `json:"version"`
	OS               string   `json:"os"`
	Arch             string   `json:"arch"`
	Size             int64    `json:"size"`
	SHA256           string   `json:"sha256"`
	DowngradeAllowed bool     `json:"downgradeAllowed,omitempty"`
	Optional         []string `json:"optional,omitempty"`
}

// Signed is a description as the server hands it over: the exact signed bytes in base64, the signature and the id of
// the key that made it.
type Signed struct {
	KeyID       string `json:"keyId"`
	Description string `json:"description"`
	Signature   string `json:"signature"`
}

// Why a release is refused; Reason gives the word the server records.
var (
	ErrNoKeys    = errors.New("no update keys are built into this program")
	ErrSignature = errors.New("the signature does not verify with the built-in key")
	ErrFormat    = errors.New("the description is not understood")
	ErrSystem    = errors.New("the release is for another system or processor")
	ErrOlder     = errors.New("the release is not newer than this version")
	ErrSize      = errors.New("the file has another size")
	ErrChecksum  = errors.New("the file has another checksum")
)

// Reason is the refusal word sent to the server.
func Reason(err error) string {
	switch {
	case errors.Is(err, ErrNoKeys), errors.Is(err, ErrSignature):
		return "signature"
	case errors.Is(err, ErrFormat):
		return "format"
	case errors.Is(err, ErrSystem):
		return "system"
	case errors.Is(err, ErrOlder):
		return "older"
	case errors.Is(err, ErrSize):
		return "size"
	case errors.Is(err, ErrChecksum):
		return "checksum"
	default:
		return "download"
	}
}

// Keys are the public keys by id.
type Keys map[string]ed25519.PublicKey

// BuiltInKeys gives the keys set at build time; keys that are not 32 bytes of base64 are left out.
func BuiltInKeys() Keys {
	k := Keys{}
	for id, v := range map[string]string{KeyPrimary: PrimaryKey, KeyReserve: ReserveKey} {
		if raw, err := base64.StdEncoding.DecodeString(strings.TrimSpace(v)); err == nil && len(raw) == ed25519.PublicKeySize {
			k[id] = ed25519.PublicKey(raw)
		}
	}
	return k
}

var (
	versionPattern = regexp.MustCompile(`^(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})$`)
	shaPattern     = regexp.MustCompile(`^[0-9a-f]{64}$`)
	namePattern    = regexp.MustCompile(`^[a-z0-9]{1,16}$`)
	known          = map[string]bool{"format": true, "version": true, "os": true, "arch": true, "size": true,
		"sha256": true, "downgradeAllowed": true, "optional": true}
)

// Verify checks the signature and the form of the description, then that it fits this program: system os and
// processor arch, and a version above current unless the description allows a return to an older one.
func Verify(s Signed, keys Keys, os, arch, current string) (Description, error) {
	if len(keys) == 0 {
		return Description{}, ErrNoKeys
	}
	key, ok := keys[s.KeyID]
	if !ok {
		return Description{}, fmt.Errorf("%w: unknown key %q", ErrSignature, s.KeyID)
	}
	data, err := base64.StdEncoding.DecodeString(s.Description)
	if err != nil {
		return Description{}, fmt.Errorf("%w: description is not base64", ErrFormat)
	}
	signature, err := base64.StdEncoding.DecodeString(s.Signature)
	if err != nil || !ed25519.Verify(key, data, signature) {
		return Description{}, ErrSignature
	}
	d, err := Parse(data)
	if err != nil {
		return Description{}, err
	}
	if d.OS != os || d.Arch != arch {
		return Description{}, fmt.Errorf("%w: %s/%s, this computer is %s/%s", ErrSystem, d.OS, d.Arch, os, arch)
	}
	// The same version is never installed again; an older one only when the signed description allows it.
	if c := Compare(d.Version, current); c == 0 || (c < 0 && !d.DowngradeAllowed) {
		return Description{}, fmt.Errorf("%w: %s, this is %s", ErrOlder, d.Version, current)
	}
	return d, nil
}

// Parse reads a description and checks its form. The server uses the same rules (AgentReleases).
func Parse(data []byte) (Description, error) {
	var fields map[string]json.RawMessage
	if err := json.Unmarshal(data, &fields); err != nil {
		return Description{}, fmt.Errorf("%w: %v", ErrFormat, err)
	}
	var d Description
	dec := json.NewDecoder(bytes.NewReader(data))
	if err := dec.Decode(&d); err != nil {
		return Description{}, fmt.Errorf("%w: %v", ErrFormat, err)
	}
	optional := map[string]bool{}
	for _, o := range d.Optional {
		optional[o] = true
	}
	for name := range fields {
		if !known[name] && !optional[name] {
			return Description{}, fmt.Errorf("%w: unknown field %q", ErrFormat, name)
		}
	}
	switch {
	case d.Format != Format:
		return Description{}, fmt.Errorf("%w: format %d", ErrFormat, d.Format)
	case !versionPattern.MatchString(d.Version):
		return Description{}, fmt.Errorf("%w: version %q", ErrFormat, d.Version)
	case !namePattern.MatchString(d.OS) || !namePattern.MatchString(d.Arch):
		return Description{}, fmt.Errorf("%w: system", ErrFormat)
	case d.Size <= 0 || d.Size > MaxSize:
		return Description{}, fmt.Errorf("%w: size %d", ErrFormat, d.Size)
	case !shaPattern.MatchString(d.SHA256):
		return Description{}, fmt.Errorf("%w: sha256", ErrFormat)
	}
	return d, nil
}

// ParseVersion reads MAJOR.MINOR.PATCH.
func ParseVersion(v string) ([3]int, bool) {
	m := versionPattern.FindStringSubmatch(v)
	if m == nil {
		return [3]int{}, false
	}
	var out [3]int
	for i := range 3 {
		out[i], _ = strconv.Atoi(m[i+1])
	}
	return out, true
}

// Compare orders two versions; a version that is not MAJOR.MINOR.PATCH is below every one that is.
func Compare(a, b string) int {
	va, oka := ParseVersion(a)
	vb, okb := ParseVersion(b)
	switch {
	case !oka && !okb:
		return 0
	case !oka:
		return -1
	case !okb:
		return 1
	}
	for i := range 3 {
		if va[i] != vb[i] {
			if va[i] < vb[i] {
				return -1
			}
			return 1
		}
	}
	return 0
}
