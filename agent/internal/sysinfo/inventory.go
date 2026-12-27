package sysinfo

import (
	"encoding/binary"
	"strings"
)

// Inventory is what the agent reports about the hardware and the system (FR-INV-001, SRS §7.3, and nothing else:
// FR-INV-003). A value that could not be read is empty (zero) and has a reason in Unknown.
type Inventory struct {
	HostName, Manufacturer, Model, SerialNumber, Processor string
	ProcessorCores                                         int
	MemoryBytes, DiskBytes, DiskFreeBytes                  uint64
	SystemName, SystemVersion, SystemBuild, Architecture   string
	Unknown                                                map[string]string
	// Software is the installed programs; nil when the list could not be read (reason in Unknown["software"]).
	Software []Program
	// Adapters is the network adapters with their IPv4 addresses (map 5.17, D-273); nil when they could not be read.
	Adapters []Adapter
}

// set stores a text value, or the reason why it is unknown (an error, or a placeholder of the manufacturer).
func (inv *Inventory) set(field string, target *string, value string, err error) {
	value = clean(value)
	switch {
	case err != nil:
		inv.unknown(field, err.Error())
	case value == "":
		inv.unknown(field, "not reported by the system")
	case placeholder(value):
		inv.unknown(field, "not set by the manufacturer")
	default:
		*target = value
	}
}

func (inv *Inventory) unknown(field, reason string) {
	if inv.Unknown == nil {
		inv.Unknown = map[string]string{}
	}
	reason = clean(reason)
	if len(reason) > 200 {
		reason = reason[:200]
	}
	if reason == "" {
		reason = "not readable"
	}
	inv.Unknown[field] = reason
}

// clean drops control characters and surrounding space; texts are cut to what the server accepts (200 characters).
func clean(s string) string {
	s = strings.Map(func(r rune) rune {
		if r < 0x20 || r == 0x7f || (r >= 0x80 && r < 0xa0) {
			return -1
		}
		return r
	}, s)
	s = strings.TrimSpace(s)
	if r := []rune(s); len(r) > 200 {
		s = string(r[:200])
	}
	return s
}

// placeholder is a value boards ship with instead of a real one.
func placeholder(s string) bool {
	switch strings.ToLower(s) {
	case "to be filled by o.e.m.", "default string", "system serial number", "system product name",
		"system manufacturer", "none", "not specified", "not applicable", "0", "00000000", "0123456789",
		"o.e.m.", "oem":
		return true
	}
	return false
}

// SystemIdentity is manufacturer, product name and serial number of SMBIOS structure type 1 (System Information).
type SystemIdentity struct {
	Manufacturer, Model, SerialNumber string
}

// ParseSMBIOS reads structure type 1 from a raw SMBIOS table (the structures only, without an entry point or the
// Windows RawSMBIOSData header). ok is false when there is none.
func ParseSMBIOS(table []byte) (id SystemIdentity, ok bool) {
	for i := 0; i+4 <= len(table); {
		kind, length := table[i], int(table[i+1])
		if length < 4 || i+length > len(table) {
			return id, false
		}
		// The strings follow the formatted area and end with two zero bytes.
		end := i + length
		for end+1 < len(table) && !(table[end] == 0 && table[end+1] == 0) {
			end++
		}
		if end+1 >= len(table) {
			return id, false
		}
		if kind == 1 && length >= 8 {
			strs := strings.Split(string(table[i+length:end]), "\x00")
			pick := func(n byte) string {
				if n == 0 || int(n) > len(strs) {
					return ""
				}
				return strs[n-1]
			}
			return SystemIdentity{Manufacturer: pick(table[i+4]), Model: pick(table[i+5]),
				SerialNumber: pick(table[i+7])}, true
		}
		if kind == 127 { // end of table
			return id, false
		}
		i = end + 2
	}
	return id, false
}

// rawSMBIOS strips the RawSMBIOSData header of GetSystemFirmwareTable('RSMB'): 4 bytes of versions, 4 bytes length.
func rawSMBIOS(b []byte) []byte {
	if len(b) < 8 {
		return nil
	}
	n := int(binary.LittleEndian.Uint32(b[4:8]))
	if n > len(b)-8 {
		n = len(b) - 8
	}
	return b[8 : 8+n]
}
