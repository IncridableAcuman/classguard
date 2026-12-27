package sysinfo

import (
	"context"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Protection is the protection state of SRS §7.3 (FR-INV-002, FR-INV-004, D-239): "on", "off" or "" (unknown) per
// part, the number of missing system updates with the time of the search (nil: unknown), and a reason per unknown part
// (diskEncryption, firewall, screenLock, updates). A false "on" is worse than "unknown": a part is "on" only when
// the system says so without doubt. Reading changes nothing and installs nothing.
type Protection struct {
	DiskEncryption, Firewall, ScreenLock string
	UpdatesMissing                       *int
	UpdatesCheckedAt                     time.Time
	Unknown                              map[string]string
}

func (p *Protection) unknown(part, reason string) {
	if p.Unknown == nil {
		p.Unknown = map[string]string{}
	}
	reason = clean(reason)
	if len(reason) > 200 {
		reason = reason[:200]
	}
	if reason == "" {
		reason = "not readable"
	}
	p.Unknown[part] = reason
}

// UpdatesEvery is how old a search for missing updates may be before the next report searches again (FR-INV-004:
// every 24 hours; a little less, so the daily report does not keep a day-old count).
const UpdatesEvery = 20 * time.Hour

// UpdatesTimeout bounds one search; the system's update tool may be slow.
const UpdatesTimeout = 10 * time.Minute

// run starts a fixed program with fixed arguments and returns its standard output; replaced in tests.
type run func(ctx context.Context, program string, args ...string) (string, error)

// Protector reads the protection state; the update count is searched at most every UpdatesEvery.
type Protector struct {
	Now func() time.Time
	run run

	mu      sync.Mutex
	missing *int
	reason  string
	checked time.Time
}

// Collect reads the protection state once.
func (p *Protector) Collect(ctx context.Context) Protection {
	now := time.Now
	if p.Now != nil {
		now = p.Now
	}
	r := p.run
	if r == nil {
		r = execute
	}
	pr := readProtection(ctx, r)
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.checked.IsZero() || now().Sub(p.checked) >= UpdatesEvery {
		searchCtx, cancel := context.WithTimeout(ctx, UpdatesTimeout)
		p.missing, p.reason = countUpdates(searchCtx, r)
		cancel()
		p.checked = now().UTC().Truncate(time.Second)
	}
	if p.missing != nil {
		n := *p.missing
		pr.UpdatesMissing, pr.UpdatesCheckedAt = &n, p.checked
	} else {
		pr.unknown("updates", p.reason)
	}
	return pr
}

// allTrue is "on" when every line is True, "off" when one is False, else "" (PowerShell booleans are not translated).
func allTrue(out string) string {
	lines := strings.Fields(out)
	if len(lines) == 0 {
		return ""
	}
	state := "on"
	for _, l := range lines {
		switch strings.ToLower(l) {
		case "true":
		case "false":
			state = "off"
		default:
			return ""
		}
	}
	return state
}

// count reads one whole number from a program's output.
func count(out string) (int, bool) {
	n, err := strconv.Atoi(strings.TrimSpace(out))
	return n, err == nil && n >= 0 && n <= 100000
}
