package sysinfo

import (
	"sort"
	"strings"
	"time"
)

// Top programs (D-281, the PO's answer of 2026-12-27): the programs using the most processor and memory in each
// 5-minute sample, by program name only (the file name of the program, the same for all its processes). No window
// titles, files, arguments, users or sites.

// MaxBusyPrograms bounds the programs of one sample.
const MaxBusyPrograms = 8

// ProcUse is the processor time used so far and the memory in use of all processes of one program.
type ProcUse struct {
	CPU    time.Duration
	Memory uint64
}

// BusyProgram is one program of a sample: its share of the whole computer's processor over the period and its memory.
type BusyProgram struct {
	Name        string
	CPU         float64 // percent of all processors, 0 to 100
	MemoryBytes uint64
}

// ReadProcesses reads every program's use now; nil when the system does not tell.
func ReadProcesses() map[string]ProcUse { return readProcesses() }

// TopPrograms compares two readings a period apart: the 5 programs using the most processor and the 5 using the
// most memory, together at most MaxBusyPrograms, the busiest first. A program that started during the period counts
// from zero.
func TopPrograms(before, now map[string]ProcUse, period time.Duration, cpus int) []BusyProgram {
	if len(now) == 0 || period <= 0 || cpus <= 0 {
		return nil
	}
	all := make([]BusyProgram, 0, len(now))
	for name, use := range now {
		used := use.CPU - before[name].CPU
		if used < 0 {
			used = use.CPU // all its processes restarted
		}
		cpu := float64(used) / float64(period) / float64(cpus) * 100
		cpu = min(max(float64(int(cpu*10+0.5))/10, 0), 100)
		all = append(all, BusyProgram{Name: name, CPU: cpu, MemoryBytes: use.Memory})
	}
	byCPU := append([]BusyProgram(nil), all...)
	sort.Slice(byCPU, func(i, j int) bool {
		if byCPU[i].CPU != byCPU[j].CPU {
			return byCPU[i].CPU > byCPU[j].CPU
		}
		return byCPU[i].Name < byCPU[j].Name
	})
	byMemory := append([]BusyProgram(nil), all...)
	sort.Slice(byMemory, func(i, j int) bool {
		if byMemory[i].MemoryBytes != byMemory[j].MemoryBytes {
			return byMemory[i].MemoryBytes > byMemory[j].MemoryBytes
		}
		return byMemory[i].Name < byMemory[j].Name
	})
	seen := map[string]bool{}
	var out []BusyProgram
	take := func(list []BusyProgram) {
		n := 0
		for _, p := range list {
			if n == 5 || len(out) == MaxBusyPrograms {
				return
			}
			n++
			if !seen[p.Name] {
				seen[p.Name] = true
				out = append(out, p)
			}
		}
	}
	take(byCPU)
	take(byMemory)
	sort.SliceStable(out, func(i, j int) bool { return out[i].CPU > out[j].CPU })
	return out
}

// programName keeps the file name of a program, at most 100 characters, without control characters.
func programName(s string) string {
	if i := strings.LastIndexAny(s, `/\`); i >= 0 {
		s = s[i+1:]
	}
	s = strings.Map(func(r rune) rune {
		if r < 0x20 || r == 0x7f {
			return -1
		}
		return r
	}, strings.TrimSpace(s))
	if r := []rune(s); len(r) > 100 {
		s = string(r[:100])
	}
	return s
}
