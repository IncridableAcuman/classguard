package dnsfilter

import (
	"context"
	"encoding/binary"
	"errors"
	"io"
	"log/slog"
	"net"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// Plan is what DNS blocks now; nil blocks nothing.
type Plan struct {
	RuleSet string   // the rule set id, for the counts
	Domains []string // ASCII, lower case; each covers itself and its subdomains
	// Categories are the site category lists of the rule set (map 8.6, D-263) that are here.
	Categories []*CategoryList
}

// Blocks gives the rule set that blocks name, or "" when name may be looked up.
func (p *Plan) Blocks(name string) string {
	if p == nil {
		return ""
	}
	name = strings.TrimSuffix(strings.ToLower(name), ".")
	for _, d := range p.Domains {
		if name == d || strings.HasSuffix(name, "."+d) {
			return p.RuleSet
		}
	}
	if inLists(name, p.Categories) {
		return p.RuleSet
	}
	return ""
}

// Filter answers DNS queries on the loopback address.
type Filter struct {
	// Upstream gives the DNS servers queries are passed to ("ip:53"); never the filter's own address.
	Upstream func() []string
	Counts   *Counts
	Log      *slog.Logger
	// Timeout of one upstream try.
	Timeout time.Duration

	plan atomic.Pointer[Plan]
}

// SetPlan changes what is blocked; nil blocks nothing (queries are still passed on).
func (f *Filter) SetPlan(p *Plan) {
	if p != nil && len(p.Domains) == 0 && len(p.Categories) == 0 {
		p = nil
	}
	f.plan.Store(p)
}

// Answer gives the answer to one query: "no such domain" for a blocked name, otherwise the upstream answer.
func (f *Filter) Answer(ctx context.Context, msg []byte, tcp bool) []byte {
	q, err := ParseQuery(msg)
	if err != nil {
		return nil
	}
	if set := f.plan.Load().Blocks(q.Name); set != "" {
		if f.Counts != nil {
			f.Counts.Record(set, q.Name, time.Now())
		}
		return NXDomain(msg, q)
	}
	if answer := f.forward(ctx, msg, tcp); answer != nil {
		return answer
	}
	return ServFail(msg, q)
}

func (f *Filter) forward(ctx context.Context, msg []byte, tcp bool) []byte {
	timeout := f.Timeout
	if timeout == 0 {
		timeout = 2 * time.Second
	}
	var servers []string
	if f.Upstream != nil {
		servers = f.Upstream()
	}
	for _, server := range servers {
		answer, err := exchange(ctx, server, msg, tcp, timeout)
		if err == nil {
			return answer
		}
	}
	return nil
}

func exchange(ctx context.Context, server string, msg []byte, tcp bool, timeout time.Duration) ([]byte, error) {
	network := "udp"
	if tcp {
		network = "tcp"
	}
	d := net.Dialer{Timeout: timeout}
	conn, err := d.DialContext(ctx, network, server)
	if err != nil {
		return nil, err
	}
	defer conn.Close()
	conn.SetDeadline(time.Now().Add(timeout))
	if tcp {
		if err := writeTCP(conn, msg); err != nil {
			return nil, err
		}
		return readTCP(conn)
	}
	if _, err := conn.Write(msg); err != nil {
		return nil, err
	}
	buf := make([]byte, 65535)
	for {
		n, err := conn.Read(buf)
		if err != nil {
			return nil, err
		}
		if n >= 2 && buf[0] == msg[0] && buf[1] == msg[1] { // the answer to this query
			return append([]byte(nil), buf[:n]...), nil
		}
	}
}

func writeTCP(w io.Writer, msg []byte) error {
	out := make([]byte, 2+len(msg))
	binary.BigEndian.PutUint16(out, uint16(len(msg)))
	copy(out[2:], msg)
	_, err := w.Write(out)
	return err
}

func readTCP(r io.Reader) ([]byte, error) {
	var size [2]byte
	if _, err := io.ReadFull(r, size[:]); err != nil {
		return nil, err
	}
	msg := make([]byte, binary.BigEndian.Uint16(size[:]))
	_, err := io.ReadFull(r, msg)
	return msg, err
}

// Server is a running filter on one address, UDP and TCP.
type Server struct {
	udp  net.PacketConn
	tcp  net.Listener
	wg   sync.WaitGroup
	stop context.CancelFunc
}

// Addr is the UDP address the server listens on.
func (s *Server) Addr() string { return s.udp.LocalAddr().String() }

// Listen starts answering on addr ("127.0.0.1:53"; port 0 in tests) until Close.
func (f *Filter) Listen(addr string) (*Server, error) {
	udp, err := net.ListenPacket("udp", addr)
	if err != nil {
		return nil, err
	}
	tcp, err := net.Listen("tcp", udp.LocalAddr().String())
	if err != nil {
		udp.Close()
		return nil, err
	}
	ctx, cancel := context.WithCancel(context.Background())
	s := &Server{udp: udp, tcp: tcp, stop: cancel}
	s.wg.Add(2)
	go func() { defer s.wg.Done(); f.serveUDP(ctx, udp) }()
	go func() { defer s.wg.Done(); f.serveTCP(ctx, tcp) }()
	return s, nil
}

// Close stops the server and waits for it.
func (s *Server) Close() error {
	s.stop()
	err := errors.Join(s.udp.Close(), s.tcp.Close())
	s.wg.Wait()
	return err
}

// at most this many queries are answered at the same time; more wait (a browser opens a page with tens of lookups)
const parallel = 64

func (f *Filter) serveUDP(ctx context.Context, conn net.PacketConn) {
	slots := make(chan struct{}, parallel)
	for {
		buf := make([]byte, 4096)
		n, from, err := conn.ReadFrom(buf)
		if err != nil {
			if ctx.Err() == nil && !errors.Is(err, net.ErrClosed) && f.Log != nil {
				f.Log.Warn("dns filter read failed", "error", err)
			}
			if errors.Is(err, net.ErrClosed) || ctx.Err() != nil {
				return
			}
			continue
		}
		slots <- struct{}{}
		go func() {
			defer func() { <-slots }()
			if answer := f.Answer(ctx, buf[:n], false); answer != nil {
				if len(answer) > 512 && !hasEDNS(buf[:n]) {
					answer = truncated(answer)
				}
				conn.WriteTo(answer, from)
			}
		}()
	}
}

func (f *Filter) serveTCP(ctx context.Context, l net.Listener) {
	for {
		conn, err := l.Accept()
		if err != nil {
			if errors.Is(err, net.ErrClosed) || ctx.Err() != nil {
				return
			}
			continue
		}
		go func() {
			defer conn.Close()
			for {
				conn.SetDeadline(time.Now().Add(10 * time.Second))
				msg, err := readTCP(conn)
				if err != nil {
					return
				}
				answer := f.Answer(ctx, msg, true)
				if answer == nil || writeTCP(conn, answer) != nil {
					return
				}
			}
		}()
	}
}

// hasEDNS: the query carries an OPT record, so the client takes answers above 512 bytes over UDP.
func hasEDNS(msg []byte) bool {
	return len(msg) >= headerLen && binary.BigEndian.Uint16(msg[10:12]) > 0
}

// truncated keeps the header and question with TC set, so the client asks again over TCP.
func truncated(answer []byte) []byte {
	q, err := parseAnswerQuestion(answer)
	if err != nil {
		return answer[:headerLen]
	}
	out := append([]byte(nil), answer[:q]...)
	out[2] |= 0x02
	binary.BigEndian.PutUint16(out[6:8], 0)
	binary.BigEndian.PutUint16(out[8:10], 0)
	binary.BigEndian.PutUint16(out[10:12], 0)
	return out
}

func parseAnswerQuestion(msg []byte) (int, error) {
	q := append([]byte(nil), msg...)
	q[2] &^= 0x80
	parsed, err := ParseQuery(q)
	return parsed.end, err
}
