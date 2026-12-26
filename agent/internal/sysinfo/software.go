package sysinfo

import (
	"sort"
	"strings"
)

// MaxPrograms is the most programs the server accepts in one report.
const MaxPrograms = 3000

// Program is one installed program (FR-INV-001 AC-07.2): its name, version (empty when the system names none) and
// publisher (empty when unknown).
type Program struct {
	Name      string `json:"name"`
	Version   string `json:"version,omitempty"`
	Publisher string `json:"publisher,omitempty"`
}

// programs cleans the texts, drops entries without a name, keeps a repeated name and version once, sorts by name and
// cuts the list to MaxPrograms. The version is cut to the 100 characters the server accepts.
func programs(found []Program) []Program {
	seen := map[[2]string]bool{}
	out := make([]Program, 0, len(found))
	for _, p := range found {
		p.Name, p.Version, p.Publisher = clean(p.Name), clean(p.Version), clean(p.Publisher)
		if r := []rune(p.Version); len(r) > 100 {
			p.Version = string(r[:100])
		}
		key := [2]string{p.Name, p.Version}
		if p.Name == "" || seen[key] {
			continue
		}
		seen[key] = true
		out = append(out, p)
	}
	sort.Slice(out, func(i, j int) bool {
		a, b := strings.ToLower(out[i].Name), strings.ToLower(out[j].Name)
		if a != b {
			return a < b
		}
		if out[i].Name != out[j].Name {
			return out[i].Name < out[j].Name
		}
		return out[i].Version < out[j].Version
	})
	if len(out) > MaxPrograms {
		out = out[:MaxPrograms]
	}
	return out
}
