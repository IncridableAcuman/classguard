package dnsfilter

import (
	"encoding/binary"
	"net"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func query(id uint16, name string, qtype uint16) []byte {
	msg := make([]byte, headerLen)
	binary.BigEndian.PutUint16(msg[0:2], id)
	msg[2] = 0x01 // RD
	binary.BigEndian.PutUint16(msg[4:6], 1)
	for _, label := range strings.Split(name, ".") {
		msg = append(msg, byte(len(label)))
		msg = append(msg, label...)
	}
	msg = append(msg, 0, byte(qtype>>8), byte(qtype), 0, 1)
	return msg
}

func TestParseQuery(t *testing.T) {
	q, err := ParseQuery(query(7, "WWW.YouTube.com", 28))
	if err != nil || q.Name != "www.youtube.com" || q.Type != 28 {
		t.Fatalf("%+v %v", q, err)
	}
	for _, bad := range [][]byte{nil, make([]byte, 11), query(1, "a.b", 1)[:15]} {
		if _, err := ParseQuery(bad); err == nil {
			t.Errorf("accepted %v", bad)
		}
	}
	answer := query(1, "a.b", 1)
	answer[2] |= 0x80
	if _, err := ParseQuery(answer); err == nil {
		t.Error("an answer is not a query")
	}
}

func TestBlocksTheDomainAndItsSubdomainsOnly(t *testing.T) {
	p := &Plan{RuleSet: "s1", Domains: []string{"youtube.com", "xn--80ak6aa92e.com"}}
	for name, want := range map[string]string{
		"youtube.com": "s1", "www.youtube.com": "s1", "m.youtube.com.": "s1", "YOUTUBE.COM": "s1",
		"notyoutube.com": "", "youtube.com.evil.example": "", "xn--80ak6aa92e.com": "s1", "example.org": "",
	} {
		if got := p.Blocks(name); got != want {
			t.Errorf("%s: %q", name, got)
		}
	}
	var none *Plan
	if none.Blocks("youtube.com") != "" {
		t.Error("no plan blocks nothing")
	}
}

// upstream answers every query with its question and one A record of 192.0.2.1.
func upstream(t *testing.T) string {
	t.Helper()
	conn, err := net.ListenPacket("udp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { conn.Close() })
	go func() {
		buf := make([]byte, 4096)
		for {
			n, from, err := conn.ReadFrom(buf)
			if err != nil {
				return
			}
			q, _ := ParseQuery(buf[:n])
			out := append([]byte(nil), buf[:q.end]...)
			out[2] |= 0x80
			out[3] = 0x80
			binary.BigEndian.PutUint16(out[6:8], 1)
			out = append(out, 0xc0, 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 192, 0, 2, 1)
			conn.WriteTo(out, from)
		}
	}()
	return conn.LocalAddr().String()
}

func ask(t *testing.T, server string, msg []byte) []byte {
	t.Helper()
	conn, err := net.Dial("udp", server)
	if err != nil {
		t.Fatal(err)
	}
	defer conn.Close()
	conn.SetDeadline(time.Now().Add(3 * time.Second))
	conn.Write(msg)
	buf := make([]byte, 4096)
	n, err := conn.Read(buf)
	if err != nil {
		t.Fatal(err)
	}
	return buf[:n]
}

func TestServerBlocksCountsAndPassesTheRestOn(t *testing.T) {
	up := upstream(t)
	counts := LoadCounts(filepath.Join(t.TempDir(), "blocks.json"))
	f := &Filter{Upstream: func() []string { return []string{up} }, Counts: counts}
	f.SetPlan(&Plan{RuleSet: "set-1", Domains: []string{"games.example"}})
	s, err := f.Listen("127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer s.Close()

	blocked := ask(t, s.Addr(), query(10, "play.games.example", 1))
	if blocked[3]&0x0f != 3 || binary.BigEndian.Uint16(blocked[0:2]) != 10 || blocked[2]&0x80 == 0 {
		t.Fatalf("not NXDOMAIN: %v", blocked)
	}
	ask(t, s.Addr(), query(11, "play.games.example", 28)) // AAAA of the same page: counted once
	passed := ask(t, s.Addr(), query(12, "school.example", 1))
	if passed[3]&0x0f != 0 || binary.BigEndian.Uint16(passed[6:8]) != 1 {
		t.Fatalf("not passed on: %v", passed)
	}
	got := counts.Snapshot(time.Now())
	if len(got) != 1 || got[0].RuleSet != "set-1" || got[0].Count != 1 {
		t.Fatalf("counts = %+v", got)
	}

	f.SetPlan(nil)
	if a := ask(t, s.Addr(), query(13, "games.example", 1)); a[3]&0x0f != 0 {
		t.Error("without a plan nothing is blocked")
	}
}

func TestTCPQueriesAreAnswered(t *testing.T) {
	f := &Filter{Upstream: func() []string { return nil }}
	f.SetPlan(&Plan{RuleSet: "s", Domains: []string{"x.example"}})
	s, err := f.Listen("127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer s.Close()
	conn, err := net.Dial("tcp", s.Addr())
	if err != nil {
		t.Fatal(err)
	}
	defer conn.Close()
	conn.SetDeadline(time.Now().Add(3 * time.Second))
	writeTCP(conn, query(5, "x.example", 1))
	a, err := readTCP(conn)
	if err != nil || a[3]&0x0f != 3 {
		t.Fatalf("%v %v", a, err)
	}
	writeTCP(conn, query(6, "other.example", 1))
	a, err = readTCP(conn)
	if err != nil || a[3]&0x0f != 2 {
		t.Fatalf("no upstream must give SERVFAIL: %v %v", a, err)
	}
}

func TestCountsAreKeptWithoutNamesAndOldDaysForgotten(t *testing.T) {
	file := filepath.Join(t.TempDir(), "blocks.json")
	c := LoadCounts(file)
	day := time.Date(2026, 12, 27, 10, 0, 0, 0, time.UTC)
	c.Record("a", "one.example", day)
	c.Record("a", "one.example", day.Add(30*time.Second))
	c.Record("a", "one.example", day.Add(2*time.Minute))
	c.Record("b", "two.example", day)
	c.Record("a", "old.example", day.AddDate(0, 0, -20))
	if err := c.Save(day); err != nil {
		t.Fatal(err)
	}
	data, _ := os.ReadFile(file)
	if strings.Contains(string(data), "example") {
		t.Fatalf("a name was kept: %s", data)
	}
	again := LoadCounts(file).Snapshot(day)
	if len(again) != 2 || again[0] != (Count{"2026-12-27", "a", 2}) || again[1] != (Count{"2026-12-27", "b", 1}) {
		t.Fatalf("%+v", again)
	}
}
