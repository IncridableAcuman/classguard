package enforce

import (
	"slices"
	"testing"
)

func lists(p Policy) map[string][]string {
	out := map[string][]string{}
	for _, l := range p.Lists {
		out[l.Key] = l.Values
	}
	return out
}

func flags(p Policy) map[string]*uint32 {
	out := map[string]*uint32{}
	for _, f := range p.Flags {
		out[f.Key+`\`+f.Name] = f.Value
	}
	return out
}

func TestBlockListsTheSitesInEveryBrowserAndTurnsPrivateWindowsOff(t *testing.T) {
	p := Build(&Plan{Mode: "block", Domains: []string{"games.example"}, Pages: []string{"youtube.com/shorts"}})
	l := lists(p)
	want := []string{"games.example", ".youtube.com/shorts"}
	for _, key := range []string{chromeKey + `\URLBlocklist`, edgeKey + `\URLBlocklist`} {
		if !slices.Equal(l[key], want) {
			t.Errorf("%s = %v", key, l[key])
		}
	}
	if !slices.Equal(l[firefoxKey+`\WebsiteFilter\Block`], []string{"*://games.example/*", "*://*.games.example/*", "*://youtube.com/shorts*"}) {
		t.Errorf("firefox = %v", l[firefoxKey+`\WebsiteFilter\Block`])
	}
	if l[chromeKey+`\URLAllowlist`] != nil || l[firefoxKey+`\WebsiteFilter\Exceptions`] != nil {
		t.Error("allow lists must be removed in block mode")
	}
	f := flags(p)
	if *f[chromeKey+`\IncognitoModeAvailability`] != 1 || *f[edgeKey+`\InPrivateModeAvailability`] != 1 ||
		*f[chromeKey+`\BrowserGuestModeEnabled`] != 0 || *f[firefoxKey+`\DisablePrivateBrowsing`] != 1 {
		t.Errorf("flags %v", f)
	}
}

func TestAllowOnlyBlocksEverythingElse(t *testing.T) {
	l := lists(Build(&Plan{Mode: "allow_only", Domains: []string{"kundalik.com"}}))
	if !slices.Equal(l[edgeKey+`\URLBlocklist`], []string{"*"}) || !slices.Equal(l[edgeKey+`\URLAllowlist`], []string{"kundalik.com"}) {
		t.Errorf("edge %v %v", l[edgeKey+`\URLBlocklist`], l[edgeKey+`\URLAllowlist`])
	}
	if !slices.Equal(l[firefoxKey+`\WebsiteFilter\Block`], []string{"<all_urls>"}) ||
		!slices.Equal(l[firefoxKey+`\WebsiteFilter\Exceptions`], []string{"*://kundalik.com/*", "*://*.kundalik.com/*"}) {
		t.Errorf("firefox %v", l)
	}
}

func TestNoRulesRemoveEverythingTheAgentOwns(t *testing.T) {
	p := Build(nil)
	for _, l := range p.Lists {
		if l.Values != nil {
			t.Errorf("%s still set", l.Key)
		}
	}
	for _, f := range p.Flags {
		if f.Value != nil {
			t.Errorf("%s still set", f.Name)
		}
	}
	if len(p.Lists) != 6 || len(p.Flags) != 5 {
		t.Errorf("owned %d lists, %d flags", len(p.Lists), len(p.Flags))
	}
}

func TestOtherBrowsers(t *testing.T) {
	for _, c := range []struct {
		name, path string
		want       bool
	}{
		{"opera.exe", "", true}, {"Brave.exe", "", true}, {"chrome.exe", "", false}, {"msedge.exe", "", false},
		{"firefox.exe", "", false}, {"browser.exe", `C:\Users\a\AppData\Local\Yandex\YandexBrowser\Application\browser.exe`, true},
		{"browser.exe", `C:\Tools\browser.exe`, false},
	} {
		if got := IsOtherBrowser(c.name, c.path); got != c.want {
			t.Errorf("%s %s: %v", c.name, c.path, got)
		}
	}
}
