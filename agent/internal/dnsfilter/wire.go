// Package dnsfilter is the agent's DNS filter (map 8.13, D-261): a small DNS server on the loopback address that the
// computer uses as its DNS while a rule set in "block" mode is active. It answers "no such domain" for the blocked
// domains and their subdomains and passes every other query unchanged to the DNS servers the computer had before. It
// counts blocked lookups per rule set and day (map 8.14, D-262); a domain is never written down or sent, only the
// count. Pages (host and path) and "allow only" rule sets are left to the browser policies: DNS sees only names.
package dnsfilter

import (
	"encoding/binary"
	"errors"
	"strings"
)

const headerLen = 12

var errMalformed = errors.New("dnsfilter: malformed query")

// Question is the first question of a query.
type Question struct {
	Name string // lower case, without the final dot
	Type uint16
	end  int // offset after the question in the message
}

// ParseQuery reads the header and the first question; a query has QR = 0 and at least one question. Compressed names
// are not allowed in a question.
func ParseQuery(msg []byte) (Question, error) {
	if len(msg) < headerLen {
		return Question{}, errMalformed
	}
	if msg[2]&0x80 != 0 || binary.BigEndian.Uint16(msg[4:6]) == 0 {
		return Question{}, errMalformed
	}
	var labels []string
	i := headerLen
	total := 0
	for {
		if i >= len(msg) {
			return Question{}, errMalformed
		}
		n := int(msg[i])
		i++
		if n == 0 {
			break
		}
		if n > 63 || i+n > len(msg) {
			return Question{}, errMalformed
		}
		total += n + 1
		if total > 255 {
			return Question{}, errMalformed
		}
		labels = append(labels, strings.ToLower(string(msg[i:i+n])))
		i += n
	}
	if i+4 > len(msg) {
		return Question{}, errMalformed
	}
	return Question{Name: strings.Join(labels, "."), Type: binary.BigEndian.Uint16(msg[i : i+2]), end: i + 4}, nil
}

// NXDomain answers a query with "no such domain": the header and the question of the query, QR and RA set, RD kept,
// response code 3, no records.
func NXDomain(msg []byte, q Question) []byte {
	out := make([]byte, q.end)
	copy(out, msg[:q.end])
	out[2] = 0x80 | (msg[2] & 0x79) // QR, opcode and RD kept; AA, TC cleared
	out[3] = 0x80 | 3               // RA, RCODE NXDOMAIN
	binary.BigEndian.PutUint16(out[4:6], 1)
	binary.BigEndian.PutUint16(out[6:8], 0)
	binary.BigEndian.PutUint16(out[8:10], 0)
	binary.BigEndian.PutUint16(out[10:12], 0)
	return out
}

// ServFail answers a query that could not be passed on.
func ServFail(msg []byte, q Question) []byte {
	out := NXDomain(msg, q)
	out[3] = 0x80 | 2
	return out
}
