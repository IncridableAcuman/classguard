package dnsfilter

import (
	"context"
	"crypto/ed25519"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"os"
	"path/filepath"
	"slices"
	"sync/atomic"
	"testing"
	"time"

	"uz.classguard/agent/internal/rules"
)

// list builds a list file of domains as the server does.
func list(domains ...string) []byte {
	var hashes []uint64
	for _, d := range domains {
		hashes = append(hashes, Hash(d))
	}
	slices.Sort(hashes)
	hashes = slices.Compact(hashes)
	out := append([]byte{}, listMagic...)
	out = binary.BigEndian.AppendUint32(out, uint32(len(hashes)))
	for _, h := range hashes {
		out = binary.BigEndian.AppendUint64(out, h)
	}
	return out
}

func shaOf(b []byte) string {
	s := sha256.Sum256(b)
	return hex.EncodeToString(s[:])
}

func TestHashIsTheServersHash(t *testing.T) {
	// The same values as the server's SiteCategoriesTest.
	if Hash("example.com") != 0xa379a6f6eeafb9a5 || Hash("games.example") != 0xb4b13436571db765 {
		t.Fatalf("hash differs from the server's")
	}
}

func TestParseListRefusesBrokenLists(t *testing.T) {
	good := list("a.example", "b.example")
	if l, err := ParseList(good); err != nil || l.Len() != 2 {
		t.Fatalf("good list: %v", err)
	}
	if _, err := ParseList(good[:len(good)-1]); err == nil {
		t.Fatal("short list accepted")
	}
	bad := append([]byte{}, good...)
	copy(bad[12:20], good[20:28]) // two equal hashes
	if _, err := ParseList(bad); err == nil {
		t.Fatal("unsorted list accepted")
	}
	if _, err := ParseList([]byte("not a list at all")); err == nil {
		t.Fatal("other data accepted")
	}
}

func TestACategoryBlocksTheDomainAndItsSubdomains(t *testing.T) {
	l, _ := ParseList(list("games.example", "play.other.example"))
	p := &Plan{RuleSet: "s1", Categories: []*CategoryList{l}}
	for name, want := range map[string]string{
		"games.example": "s1", "WWW.Games.Example.": "s1", "a.b.games.example": "s1", "play.other.example": "s1",
		"other.example": "", "notgames.example": "", "example": "", "x.play.other.example": "s1",
	} {
		if got := p.Blocks(name); got != want {
			t.Errorf("Blocks(%q) = %q, want %q", name, got, want)
		}
	}
	f := &Filter{}
	f.SetPlan(&Plan{RuleSet: "s"})
	if f.plan.Load() != nil {
		t.Fatal("an empty plan is kept")
	}
	f.SetPlan(p)
	if f.plan.Load() == nil {
		t.Fatal("a plan with only categories is dropped")
	}
}

func TestListsDownloadCheckAndKeepTheLists(t *testing.T) {
	dir := t.TempDir()
	games := list("games.example")
	var calls atomic.Int32
	serve := games
	s := &Lists{Dir: dir, RetryAfter: time.Minute, Fetch: func(ctx context.Context, id string, w io.Writer, limit int64) error {
		calls.Add(1)
		if id != "games" {
			return errors.New("404")
		}
		_, err := w.Write(serve)
		return err
	}}
	want := map[string]rules.CategoryList{"games": {SHA256: shaOf(games), Count: 1}, "../x": {SHA256: "aa"}}
	now := time.Unix(1_000_000, 0)
	ctx := context.Background()
	if got := s.Ready(ctx, want, now); len(got) != 0 {
		t.Fatal("ready before the download")
	}
	waitFor(t, func() bool { _, err := os.Stat(filepath.Join(dir, "games.cgcat")); return err == nil })
	waitFor(t, func() bool { s.mu.Lock(); defer s.mu.Unlock(); return !s.fetching })
	got := s.Ready(ctx, want, now)
	if got["games"] == nil || got["games"].Len() != 1 {
		t.Fatalf("list not loaded: %v", got)
	}
	// From disk after a restart, without the network.
	again := &Lists{Dir: dir}
	if again.Ready(ctx, want, now)["games"] == nil {
		t.Fatal("list not read from disk")
	}

	// A list whose SHA-256 is not the one of the rules is not kept, and not asked again within RetryAfter.
	serve = list("other.example")
	newer := map[string]rules.CategoryList{"games": {SHA256: shaOf(list("games.example", "new.example"))}}
	before := calls.Load()
	if s.Ready(ctx, newer, now)["games"] != nil {
		t.Fatal("an old list is used for a new version")
	}
	waitFor(t, func() bool { s.mu.Lock(); defer s.mu.Unlock(); return !s.fetching && calls.Load() > before })
	if _, err := again.read("games", shaOf(games)); err != nil {
		t.Fatalf("the checked list was overwritten by a wrong one: %v", err)
	}
	n := calls.Load()
	s.Ready(ctx, newer, now.Add(30*time.Second))
	time.Sleep(20 * time.Millisecond)
	if calls.Load() != n {
		t.Fatal("downloaded again before RetryAfter")
	}
}

func TestPlanOfNamesTheListsOfTheActiveSet(t *testing.T) {
	public, private, _ := ed25519.GenerateKey(rand.Reader)
	data, _ := json.Marshal(map[string]any{
		"format": 1, "organizationId": "o-1", "deviceId": testDevice, "checksum": "c1",
		"issuedAt": "2026-12-28T03:00:00.000Z", "timeZone": "Asia/Tashkent", "outsideLessons": "set-1/2",
		"lessons": []any{}, "dnsFilter": true,
		"ruleSets": map[string]any{"set-1/2": map[string]any{"name": "Breaks", "mode": "block",
			"domains": []string{}, "pages": []string{}, "categories": []string{"games", "adult"}}},
		"categoryLists": map[string]any{"games": map[string]any{"sha256": "ab", "count": 1}},
	})
	doc, err := rules.Verify(rules.Signed{Format: 1, KeyID: rules.KeyID(public), Checksum: "c1",
		Document:  base64.StdEncoding.EncodeToString(data),
		Signature: base64.StdEncoding.EncodeToString(ed25519.Sign(private, data))}, rules.Single(public), testDevice)
	if err != nil {
		t.Fatal(err)
	}
	if doc.CategoryLists["games"].SHA256 != "ab" || doc.CategoryLists["games"].Count != 1 {
		t.Fatalf("categoryLists: %+v", doc.CategoryLists)
	}
	l, _ := ParseList(list("games.example"))
	p := planOf(doc, time.Now(), map[string]*CategoryList{"games": l})
	if p == nil || p.RuleSet != "set-1" || len(p.Categories) != 1 || p.Blocks("games.example") != "set-1" {
		t.Fatalf("plan: %+v", p)
	}
	if planOf(doc, time.Now(), nil) != nil {
		t.Fatal("a plan without domains and lists")
	}
}

func waitFor(t *testing.T, ok func() bool) {
	t.Helper()
	for i := 0; i < 200; i++ {
		if ok() {
			return
		}
		time.Sleep(10 * time.Millisecond)
	}
	t.Fatal("timed out")
}
