package sysinfo

import (
	"context"
	"encoding/json"
	"io/fs"
	"math"
	"strconv"
	"strings"
	"time"
)

// Disk and battery health (map 10.9, D-271). Only what the system itself says: the disk's own verdict (SMART on
// Linux, the storage health status on Windows), temperature, wear and power-on hours, and the battery's charge, its
// full capacity against the design capacity and its cycles. Reading changes nothing and installs nothing; a disk or
// battery that cannot be read is left out.

// Disk states: the disk's own verdict.
const (
	DiskOK      = "ok"
	DiskWarning = "warning"
	DiskFailing = "failing"
	DiskUnknown = "unknown"
)

// MaxDisks bounds the disks of one report.
const MaxDisks = 16

// DiskHealth is one physical disk.
type DiskHealth struct {
	Name, Model, Status string
	TemperatureC        *int
	WearPercent         *int // share of the rated life used (SSD), 0 to 100
	PowerOnHours        *int
}

// Battery is the first battery of the computer.
type Battery struct {
	ChargePercent *int
	HealthPercent *int // full capacity against design capacity, 0 to 100
	Cycles        *int
	OnPower       *bool
}

// Health is what could be read; nil parts are unknown.
type Health struct {
	Disks   []DiskHealth
	Battery *Battery
}

// Empty says whether nothing could be read.
func (h *Health) Empty() bool { return h == nil || (len(h.Disks) == 0 && h.Battery == nil) }

// ReadHealth reads the disks and the battery within a minute; nil when nothing is known.
func ReadHealth(ctx context.Context) *Health {
	ctx, cancel := context.WithTimeout(ctx, time.Minute)
	defer cancel()
	h := readHealth(ctx)
	if h.Empty() {
		return nil
	}
	if len(h.Disks) > MaxDisks {
		h.Disks = h.Disks[:MaxDisks]
	}
	return h
}

func intPtr(v int) *int { return &v }

// bounded keeps v when it lies within [lo, hi].
func bounded(v *int, lo, hi int) *int {
	if v == nil || *v < lo || *v > hi {
		return nil
	}
	return v
}

func short(s string, n int) string {
	s = clean(s)
	if len(s) > n {
		s = s[:n]
	}
	return s
}

// ---------------------------------------------------------------- Linux: smartctl and /sys/class/power_supply

// smartctlScan reads the device names of "smartctl --scan-open --json".
func smartctlScan(out []byte) [][2]string {
	var scan struct {
		Devices []struct {
			Name string `json:"name"`
			Type string `json:"type"`
		} `json:"devices"`
	}
	if json.Unmarshal(out, &scan) != nil {
		return nil
	}
	var found [][2]string
	for _, d := range scan.Devices {
		if strings.HasPrefix(d.Name, "/dev/") && !strings.ContainsAny(d.Name+d.Type, " ;&|$`") {
			found = append(found, [2]string{d.Name, d.Type})
		}
	}
	return found
}

// parseSmartctl reads one "smartctl --json -H -A -i" answer.
func parseSmartctl(name string, out []byte) (DiskHealth, bool) {
	var r struct {
		ModelName   string `json:"model_name"`
		SmartStatus *struct {
			Passed *bool `json:"passed"`
		} `json:"smart_status"`
		Temperature *struct {
			Current *int `json:"current"`
		} `json:"temperature"`
		PowerOnTime *struct {
			Hours *int `json:"hours"`
		} `json:"power_on_time"`
		NVMe *struct {
			CriticalWarning *int `json:"critical_warning"`
			PercentageUsed  *int `json:"percentage_used"`
		} `json:"nvme_smart_health_information_log"`
	}
	if json.Unmarshal(out, &r) != nil {
		return DiskHealth{}, false
	}
	d := DiskHealth{Name: short(name, 100), Model: short(r.ModelName, 100), Status: DiskUnknown}
	if r.SmartStatus != nil && r.SmartStatus.Passed != nil {
		d.Status = DiskOK
		if !*r.SmartStatus.Passed {
			d.Status = DiskFailing
		}
	}
	if r.Temperature != nil {
		d.TemperatureC = bounded(r.Temperature.Current, -40, 150)
	}
	if r.PowerOnTime != nil {
		d.PowerOnHours = bounded(r.PowerOnTime.Hours, 0, 1_000_000)
	}
	if r.NVMe != nil {
		if r.NVMe.PercentageUsed != nil {
			d.WearPercent = intPtr(min(max(*r.NVMe.PercentageUsed, 0), 100)) // NVMe may report more than 100
		}
		if d.Status == DiskOK && r.NVMe.CriticalWarning != nil && *r.NVMe.CriticalWarning != 0 {
			d.Status = DiskWarning
		}
	}
	if d.Status == DiskUnknown && d.Model == "" && d.TemperatureC == nil {
		return DiskHealth{}, false // smartctl could not open the device
	}
	return d, true
}

// readBattery reads the first battery of /sys/class/power_supply (given as root).
func readBattery(root fs.FS) *Battery {
	entries, err := fs.ReadDir(root, ".")
	if err != nil {
		return nil
	}
	read := func(dir, name string) string {
		b, err := fs.ReadFile(root, dir+"/"+name)
		if err != nil {
			return ""
		}
		return strings.TrimSpace(string(b))
	}
	number := func(dir, name string) *int {
		v, err := strconv.ParseInt(read(dir, name), 10, 64)
		if err != nil || v < 0 || v > math.MaxInt32 {
			return nil
		}
		return intPtr(int(v))
	}
	for _, e := range entries {
		dir := e.Name()
		if read(dir, "type") != "Battery" || read(dir, "present") == "0" {
			continue
		}
		b := &Battery{ChargePercent: bounded(number(dir, "capacity"), 0, 100)}
		switch read(dir, "status") {
		case "Charging", "Full", "Not charging":
			b.OnPower = new(bool)
			*b.OnPower = true
		case "Discharging":
			b.OnPower = new(bool)
		}
		full, design := number(dir, "energy_full"), number(dir, "energy_full_design")
		if full == nil || design == nil {
			full, design = number(dir, "charge_full"), number(dir, "charge_full_design")
		}
		if full != nil && design != nil && *design > 0 {
			b.HealthPercent = intPtr(min(100, int(math.Round(float64(*full)*100/float64(*design)))))
		}
		if c := number(dir, "cycle_count"); c != nil && *c > 0 { // 0 is "not reported" on many laptops
			b.Cycles = bounded(c, 1, 100_000)
		}
		if b.ChargePercent == nil && b.HealthPercent == nil && b.Cycles == nil {
			return nil
		}
		return b
	}
	return nil
}

// ---------------------------------------------------------------- Windows: one PowerShell answer

// windowsHealthScript prints the storage health status (MSFT_PhysicalDisk.HealthStatus: 0 healthy, 1 warning,
// 2 unhealthy), the reliability counters and the battery classes as JSON; only numbers, never translated texts.
const windowsHealthScript = `$ErrorActionPreference = 'SilentlyContinue';` +
	`$d = @(Get-PhysicalDisk | ForEach-Object { $r = $_ | Get-StorageReliabilityCounter;` +
	` [pscustomobject]@{ n = [string]$_.DeviceId; m = [string]$_.FriendlyName;` +
	` h = $_.CimInstanceProperties['HealthStatus'].Value; t = $r.Temperature; w = $r.Wear; p = $r.PowerOnHours } });` +
	`$b = @(Get-CimInstance Win32_Battery | ForEach-Object { [pscustomobject]@{ c = $_.EstimatedChargeRemaining; s = $_.BatteryStatus } });` +
	`$f = @(Get-CimInstance -Namespace root/wmi BatteryFullChargedCapacity | ForEach-Object { $_.FullChargedCapacity });` +
	`$x = @(Get-CimInstance -Namespace root/wmi BatteryStaticData | ForEach-Object { $_.DesignedCapacity });` +
	`$y = @(Get-CimInstance -Namespace root/wmi BatteryCycleCount | ForEach-Object { $_.CycleCount });` +
	`[pscustomobject]@{ disks = $d; battery = $b; full = $f; design = $x; cycles = $y } | ConvertTo-Json -Depth 4 -Compress`

func parseWindowsHealth(out []byte) *Health {
	var r struct {
		Disks []struct {
			N string `json:"n"`
			M string `json:"m"`
			H *int   `json:"h"`
			T *int   `json:"t"`
			W *int   `json:"w"`
			P *int   `json:"p"`
		} `json:"disks"`
		Battery []struct {
			C *int `json:"c"`
			S *int `json:"s"`
		} `json:"battery"`
		Full   []int `json:"full"`
		Design []int `json:"design"`
		Cycles []int `json:"cycles"`
	}
	if json.Unmarshal(out, &r) != nil {
		return nil
	}
	h := &Health{}
	for _, d := range r.Disks {
		disk := DiskHealth{Name: short("disk "+d.N, 100), Model: short(d.M, 100), Status: DiskUnknown,
			TemperatureC: bounded(d.T, 1, 150), WearPercent: bounded(d.W, 0, 100), PowerOnHours: bounded(d.P, 0, 1_000_000)}
		if d.H != nil {
			switch *d.H {
			case 0:
				disk.Status = DiskOK
			case 1:
				disk.Status = DiskWarning
			case 2:
				disk.Status = DiskFailing
			}
		}
		h.Disks = append(h.Disks, disk)
	}
	if len(r.Battery) > 0 {
		b := &Battery{ChargePercent: bounded(r.Battery[0].C, 0, 100)}
		if s := r.Battery[0].S; s != nil {
			on := *s == 2 || (*s >= 6 && *s <= 9) // 2: on mains power; 6 to 9: charging
			b.OnPower = &on
		}
		if len(r.Full) > 0 && len(r.Design) > 0 && r.Design[0] > 0 && r.Full[0] > 0 {
			b.HealthPercent = intPtr(min(100, int(math.Round(float64(r.Full[0])*100/float64(r.Design[0])))))
		}
		if len(r.Cycles) > 0 && r.Cycles[0] > 0 {
			b.Cycles = bounded(intPtr(r.Cycles[0]), 1, 100_000)
		}
		h.Battery = b
	}
	return h
}
