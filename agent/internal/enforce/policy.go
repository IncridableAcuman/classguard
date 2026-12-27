// Package enforce applies the active rule set in the browsers (D-172): Chrome, Edge and Firefox through their
// managed policies under HKLM\SOFTWARE\Policies, which a student account cannot change; block → URLBlocklist,
// allow_only → URLBlocklist ["*"] plus URLAllowlist (Firefox: WebsiteFilter Block and Exceptions); private and guest
// windows off while a rule set is active. Other browsers are stopped while a rule set is active. The agent owns the
// policy values it writes: without an active rule set it removes them, and it never touches other policies.
package enforce

import (
	"errors"
	"slices"
	"strings"
)

// Plan is what must be enforced now; a nil *Plan means no rule set is active.
type Plan struct {
	Mode    string // block or allow_only
	Domains []string
	Pages   []string
}

// Browser names the browser a setting belongs to.
type Browser string

const (
	Chrome  Browser = "chrome"
	Edge    Browser = "edge"
	Firefox Browser = "firefox"
)

// List is a list policy: numbered string values "1", "2", ... in its own key; no values removes the key.
type List struct {
	Browser Browser
	Key     string // under HKLM
	Values  []string
}

// Flag is a DWORD policy value; nil removes the value.
type Flag struct {
	Browser Browser
	Key     string
	Name    string
	Value   *uint32
}

// Policy is the whole state of the policies the agent owns.
type Policy struct {
	Lists []List
	Flags []Flag
}

const (
	chromeKey  = `SOFTWARE\Policies\Google\Chrome`
	edgeKey    = `SOFTWARE\Policies\Microsoft\Edge`
	firefoxKey = `SOFTWARE\Policies\Mozilla\Firefox`
)

func dword(v uint32) *uint32 { return &v }

// Build gives every policy value the agent owns, set for plan or removed when plan is nil.
func Build(plan *Plan) Policy {
	var block, allow, ffBlock, ffAllow []string
	var off, guestOff *uint32
	if plan != nil {
		entries := chromeEntries(plan)
		patterns := firefoxPatterns(plan)
		if plan.Mode == "allow_only" {
			block, allow = []string{"*"}, entries
			ffBlock, ffAllow = []string{"<all_urls>"}, patterns
		} else {
			block, ffBlock = entries, patterns
		}
		// IncognitoModeAvailability / InPrivateModeAvailability 1 = not available; guest mode 0 = off;
		// Firefox DisablePrivateBrowsing 1.
		off, guestOff = dword(1), dword(0)
	}
	var ffPrivate, ffDoHOff, ffDoHLock *uint32
	if off != nil {
		ffPrivate, ffDoHOff, ffDoHLock = dword(1), dword(0), dword(1)
	}
	return Policy{
		Lists: []List{
			{Chrome, chromeKey + `\URLBlocklist`, block},
			{Chrome, chromeKey + `\URLAllowlist`, allow},
			{Edge, edgeKey + `\URLBlocklist`, block},
			{Edge, edgeKey + `\URLAllowlist`, allow},
			{Firefox, firefoxKey + `\WebsiteFilter\Block`, ffBlock},
			{Firefox, firefoxKey + `\WebsiteFilter\Exceptions`, ffAllow},
		},
		Flags: []Flag{
			{Chrome, chromeKey, "IncognitoModeAvailability", off},
			{Chrome, chromeKey, "BrowserGuestModeEnabled", guestOff},
			{Edge, edgeKey, "InPrivateModeAvailability", off},
			{Edge, edgeKey, "BrowserGuestModeEnabled", guestOff},
			{Firefox, firefoxKey, "DisablePrivateBrowsing", ffPrivate},
			// Firefox's own DNS over HTTPS would pass by the agent's DNS filter (map 8.13): off and locked.
			{Firefox, firefoxKey + `\DNSOverHTTPS`, "Enabled", ffDoHOff},
			{Firefox, firefoxKey + `\DNSOverHTTPS`, "Locked", ffDoHLock},
		},
	}
}

// chromeEntries: a domain as written covers itself and its subdomains in Chrome's URL filter format; a page is one
// address, so its host gets a leading dot (that host only) and the path, with the query, follows.
func chromeEntries(p *Plan) []string {
	out := slices.Clone(p.Domains)
	for _, page := range p.Pages {
		out = append(out, "."+page)
	}
	return out
}

// firefoxPatterns: match patterns of WebsiteFilter; a domain covers itself and its subdomains, a page its host and
// every address that starts with it.
func firefoxPatterns(p *Plan) []string {
	var out []string
	for _, d := range p.Domains {
		out = append(out, "*://"+d+"/*", "*://*."+d+"/*")
	}
	for _, page := range p.Pages {
		host, path, _ := strings.Cut(page, "/")
		out = append(out, "*://"+host+"/"+path+"*")
	}
	return out
}

// OtherBrowsers are stopped while a rule set is active (D-172): their policies are not managed. Names are lower
// case; browser.exe is Yandex Browser only when its path contains \yandex\ (the name is common). The names without
// .exe are the Linux programs; Chromium is managed there (its policy files), so it is not stopped on Linux.
var OtherBrowsers = []string{
	"opera.exe", "brave.exe", "vivaldi.exe", "browser.exe", "chromium.exe", "waterfox.exe", "librewolf.exe",
	"palemoon.exe", "seamonkey.exe", "maxthon.exe", "iexplore.exe", "ucbrowser.exe", "avastbrowser.exe",
	"avgbrowser.exe", "torch.exe", "slimjet.exe", "thorium.exe", "floorp.exe", "zen.exe", "arc.exe",
	"opera", "brave", "vivaldi-bin", "yandex_browser", "waterfox", "librewolf", "palemoon", "seamonkey",
	"thorium", "floorp", "zen", "falkon", "epiphany", "midori", "qutebrowser", "min",
}

// IsFirefox: Firefox reads its policies only at start, so it is stopped after they change.
func IsFirefox(name, _ string) bool {
	switch strings.ToLower(name) {
	case "firefox.exe", "firefox", "firefox-bin", "firefox-esr":
		return true
	}
	return false
}

// IsOtherBrowser decides by executable name and, for browser.exe, its path.
func IsOtherBrowser(name, path string) bool {
	name = strings.ToLower(name)
	if name == "browser.exe" {
		return strings.Contains(strings.ToLower(path), `\yandex\`)
	}
	return slices.Contains(OtherBrowsers, name)
}

// ErrUnsupported: browser policies are written only on Windows and Linux in this version.
var ErrUnsupported = errors.New("browser policies are applied only on Windows and Linux")

// System applies a policy and stops processes; the Windows implementation writes the registry, the Linux one the
// browsers' policy files.
type System interface {
	// Apply writes what differs and returns the browsers whose policies changed.
	Apply(p Policy) ([]Browser, error)
	// Stop ends the running processes the function selects (by executable name and path) and names them.
	Stop(selected func(name, path string) bool) ([]string, error)
}
