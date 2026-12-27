package sysinfo

import (
	"os"
	"path/filepath"
	"testing"
)

func TestSmartctlScanAndDisks(t *testing.T) {
	scan := smartctlScan([]byte(`{"devices":[{"name":"/dev/sda","type":"sat"},{"name":"/dev/nvme0","type":"nvme"},{"name":"/dev/x;rm","type":"sat"}]}`))
	if len(scan) != 2 || scan[0] != [2]string{"/dev/sda", "sat"} || scan[1][0] != "/dev/nvme0" {
		t.Fatalf("scan: %v", scan)
	}
	ata, ok := parseSmartctl("/dev/sda", []byte(`{"model_name":"WDC WD10EZEX","smart_status":{"passed":false},"temperature":{"current":41},"power_on_time":{"hours":23456}}`))
	if !ok || ata.Status != DiskFailing || *ata.TemperatureC != 41 || *ata.PowerOnHours != 23456 || ata.WearPercent != nil || ata.Model != "WDC WD10EZEX" {
		t.Fatalf("ata: %+v", ata)
	}
	nvme, ok := parseSmartctl("/dev/nvme0", []byte(`{"model_name":"Samsung 970","smart_status":{"passed":true},"nvme_smart_health_information_log":{"critical_warning":4,"percentage_used":112}}`))
	if !ok || nvme.Status != DiskWarning || *nvme.WearPercent != 100 {
		t.Fatalf("nvme: %+v", nvme)
	}
	if _, ok := parseSmartctl("/dev/sdb", []byte(`{"smartctl":{"exit_status":2}}`)); ok {
		t.Fatal("a device smartctl could not open is reported")
	}
	if _, ok := parseSmartctl("/dev/sdb", []byte(`not json`)); ok {
		t.Fatal("broken output accepted")
	}
}

func TestLinuxBattery(t *testing.T) {
	root := t.TempDir()
	write := func(dir, name, value string) {
		os.MkdirAll(filepath.Join(root, dir), 0o755)
		os.WriteFile(filepath.Join(root, dir, name), []byte(value+"\n"), 0o644)
	}
	write("AC", "type", "Mains")
	write("BAT0", "type", "Battery")
	write("BAT0", "capacity", "57")
	write("BAT0", "status", "Discharging")
	write("BAT0", "energy_full", "31000000")
	write("BAT0", "energy_full_design", "50000000")
	write("BAT0", "cycle_count", "0")
	b := readBattery(os.DirFS(root))
	if b == nil || *b.ChargePercent != 57 || *b.HealthPercent != 62 || b.Cycles != nil || b.OnPower == nil || *b.OnPower {
		t.Fatalf("battery: %+v", b)
	}
	write("BAT0", "status", "Charging")
	write("BAT0", "cycle_count", "312")
	if b := readBattery(os.DirFS(root)); !*b.OnPower || *b.Cycles != 312 {
		t.Fatalf("battery: %+v", b)
	}
	if readBattery(os.DirFS(t.TempDir())) != nil {
		t.Fatal("a desktop without battery has one")
	}
}

func TestWindowsHealth(t *testing.T) {
	h := parseWindowsHealth([]byte(`{"disks":[{"n":"0","m":"KINGSTON SA400","h":0,"t":38,"w":7,"p":5120},{"n":"1","m":"ST1000","h":2,"t":null,"w":null,"p":null}],` +
		`"battery":[{"c":81,"s":2}],"full":[42000],"design":[48000],"cycles":[0]}`))
	if h == nil || len(h.Disks) != 2 || h.Disks[0].Status != DiskOK || *h.Disks[0].WearPercent != 7 || h.Disks[0].Name != "disk 0" {
		t.Fatalf("disks: %+v", h)
	}
	if h.Disks[1].Status != DiskFailing || h.Disks[1].TemperatureC != nil {
		t.Fatalf("disk 1: %+v", h.Disks[1])
	}
	if b := h.Battery; b == nil || *b.ChargePercent != 81 || *b.HealthPercent != 88 || !*b.OnPower || b.Cycles != nil {
		t.Fatalf("battery: %+v", h.Battery)
	}
	desktop := parseWindowsHealth([]byte(`{"disks":[{"n":"0","m":"X","h":5}],"battery":[],"full":[],"design":[],"cycles":[]}`))
	if desktop.Battery != nil || desktop.Disks[0].Status != DiskUnknown {
		t.Fatalf("desktop: %+v", desktop)
	}
}
