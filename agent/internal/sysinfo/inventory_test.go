package sysinfo

import (
	"encoding/binary"
	"errors"
	"testing"
)

// smbios builds a table: a type 0 structure, a type 1 with the strings, and the end structure.
func smbios(strs ...string) []byte {
	t := []byte{0, 4, 0, 0, 'x', 0, 0}
	t = append(t, 1, 8, 1, 0, 1, 2, 3, 4)
	for _, s := range strs {
		t = append(t, s...)
		t = append(t, 0)
	}
	t = append(t, 0)
	return append(t, 127, 4, 2, 0, 0, 0)
}

func TestParseSMBIOSReadsSystemInformation(t *testing.T) {
	id, ok := ParseSMBIOS(smbios("Dell Inc.", "Latitude 5420", "1.0", "SN-42"))
	if !ok || id != (SystemIdentity{"Dell Inc.", "Latitude 5420", "SN-42"}) {
		t.Fatalf("%v %+v", ok, id)
	}
	raw := make([]byte, 8)
	table := smbios("A", "B", "C", "D")
	binary.LittleEndian.PutUint32(raw[4:], uint32(len(table)))
	if id, ok := ParseSMBIOS(rawSMBIOS(append(raw, table...))); !ok || id.SerialNumber != "D" {
		t.Fatalf("raw: %v %+v", ok, id)
	}
}

func TestParseSMBIOSRefusesBrokenTables(t *testing.T) {
	for _, b := range [][]byte{nil, {1, 2}, {1, 30, 0, 0}, {0, 4, 0, 0, 'x'}} {
		if _, ok := ParseSMBIOS(b); ok {
			t.Fatalf("accepted %v", b)
		}
	}
	if rawSMBIOS([]byte{1, 2, 3}) != nil {
		t.Fatal("short header accepted")
	}
}

func TestPlaceholdersAndUnreadableValuesBecomeUnknown(t *testing.T) {
	var inv Inventory
	inv.set("serialNumber", &inv.SerialNumber, "To Be Filled By O.E.M.", nil)
	inv.set("model", &inv.Model, " X1\x07 Carbon ", nil)
	inv.set("manufacturer", &inv.Manufacturer, "", errors.New("needs administrator rights"))
	inv.set("processor", &inv.Processor, "   ", nil)
	if inv.SerialNumber != "" || inv.Model != "X1 Carbon" || inv.Unknown["serialNumber"] != "not set by the manufacturer" ||
		inv.Unknown["manufacturer"] != "needs administrator rights" ||
		inv.Unknown["processor"] != "not reported by the system" || len(inv.Unknown) != 3 {
		t.Fatalf("%+v", inv)
	}
}
