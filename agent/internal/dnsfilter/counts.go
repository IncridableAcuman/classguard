package dnsfilter

import (
	"encoding/json"
	"os"
	"path/filepath"
	"sort"
	"sync"
	"time"
)

// Count is the number of blocked lookups of one rule set on one day of the computer's clock (D-262). It is the only
// thing kept and sent: no domain, no time of day, no account.
type Count struct {
	Day     string `json:"day"` // YYYY-MM-DD
	RuleSet string `json:"ruleSetId"`
	Count   int64  `json:"count"`
}

const (
	// Repeat: the same name blocked again within this time is not counted again (a browser asks several times for
	// one page: A, AAAA, retries).
	Repeat = time.Minute
	// KeepDays of counts on the computer; the server keeps its own copy.
	KeepDays  = 14
	maxRecent = 4096
)

// Counts adds up blocked lookups. The recent names live only in memory, to count a page once, never on disk.
type Counts struct {
	File string // where the counts are kept between starts; "" keeps them in memory only

	mu     sync.Mutex
	days   map[string]map[string]int64
	recent map[string]time.Time
	dirty  bool
}

// LoadCounts reads the kept counts; a missing or unreadable file starts from zero.
func LoadCounts(file string) *Counts {
	c := &Counts{File: file, days: map[string]map[string]int64{}, recent: map[string]time.Time{}}
	if file == "" {
		return c
	}
	data, err := os.ReadFile(file)
	if err != nil {
		return c
	}
	var kept []Count
	if json.Unmarshal(data, &kept) != nil {
		return c
	}
	for _, k := range kept {
		if k.Count > 0 && validDay(k.Day) && k.RuleSet != "" {
			c.add(k.Day, k.RuleSet, k.Count)
		}
	}
	return c
}

func validDay(d string) bool {
	_, err := time.Parse(time.DateOnly, d)
	return err == nil
}

func (c *Counts) add(day, set string, n int64) {
	if c.days == nil {
		c.days = map[string]map[string]int64{}
	}
	if c.days[day] == nil {
		c.days[day] = map[string]int64{}
	}
	c.days[day][set] += n
}

// Record counts one blocked lookup of name by rule set at now, unless the same name was counted within Repeat.
func (c *Counts) Record(set, name string, now time.Time) {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.recent == nil {
		c.recent = map[string]time.Time{}
	}
	if last, ok := c.recent[name]; ok && now.Sub(last) < Repeat {
		return
	}
	if len(c.recent) >= maxRecent {
		for n, t := range c.recent {
			if now.Sub(t) >= Repeat {
				delete(c.recent, n)
			}
		}
		if len(c.recent) >= maxRecent {
			c.recent = map[string]time.Time{}
		}
	}
	c.recent[name] = now
	c.add(now.Format(time.DateOnly), set, 1)
	c.dirty = true
}

// Snapshot gives the counts of the last KeepDays days before now, sorted by day and rule set, and forgets older ones.
// The server takes each value as the total of its day, so sending the same snapshot twice changes nothing.
func (c *Counts) Snapshot(now time.Time) []Count {
	c.mu.Lock()
	defer c.mu.Unlock()
	oldest := now.AddDate(0, 0, -KeepDays+1).Format(time.DateOnly)
	out := []Count{}
	for day, sets := range c.days {
		if day < oldest {
			delete(c.days, day)
			c.dirty = true
			continue
		}
		for set, n := range sets {
			out = append(out, Count{Day: day, RuleSet: set, Count: n})
		}
	}
	sort.Slice(out, func(i, j int) bool {
		if out[i].Day != out[j].Day {
			return out[i].Day < out[j].Day
		}
		return out[i].RuleSet < out[j].RuleSet
	})
	return out
}

// Save writes the counts when they changed since the last save.
func (c *Counts) Save(now time.Time) error {
	snapshot := c.Snapshot(now)
	c.mu.Lock()
	dirty := c.dirty
	c.dirty = false
	c.mu.Unlock()
	if !dirty || c.File == "" {
		return nil
	}
	data, err := json.Marshal(snapshot)
	if err != nil {
		return err
	}
	tmp := c.File + ".tmp"
	if err := os.MkdirAll(filepath.Dir(c.File), 0o700); err != nil {
		return err
	}
	if err := os.WriteFile(tmp, data, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, c.File)
}
