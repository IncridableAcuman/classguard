// Package apps enforces the program rules of the active rule set (map 9.2 to 9.4, D-257). Every two seconds it lists
// the running programs and stops those the rules forbid:
//
//   - block: a program whose file name or folder is listed is stopped;
//   - allow_only: in the signed-in user's session only listed programs run; programs of the operating system (the
//     Windows folder and a few fixed system folders) and ClassGuard itself are never stopped. Linux supports block
//     only and reports allow_only as not supported.
//
// Programs outside a user's session (services, the system) are never touched. The rules come from the signed rules
// document the apply loop verified, so they follow lessons and breaks as the website rules do.
package apps

import (
	"context"
	"log/slog"
	"path/filepath"
	"strings"
	"time"

	"uz.classguard/agent/internal/rules"
)

// Every is the rhythm of the check.
const Every = 2 * time.Second

// Process is one running program.
type Process struct {
	PID  int
	Name string // file name, for example steam.exe
	Path string // full path, empty when it could not be read
	User bool   // runs in a signed-in user's session
}

// System lists and stops programs.
type System interface {
	Processes() ([]Process, error)
	Stop(pid int) error
	// AllowOnly tells whether allow_only can be enforced here.
	AllowOnly() bool
	// Protected tells whether a path belongs to the operating system or ClassGuard and is never stopped in
	// allow_only.
	Protected(path string) bool
}

// Rule is the program part of a rule set.
type Rule struct {
	Mode    string
	Entries []string
}

// RuleOf reads the program rule of a rule set; nil or mode off gives the zero rule.
func RuleOf(set *rules.RuleSet) Rule {
	if set == nil || set.AppMode == "" || set.AppMode == "off" {
		return Rule{}
	}
	return Rule{Mode: set.AppMode, Entries: set.Apps}
}

// matches tells whether an entry names the program: a folder entry (ending with a separator) covers every program
// below it, a name entry the program of that file name.
func matches(entry string, p Process) bool {
	if strings.HasSuffix(entry, `\`) || strings.HasSuffix(entry, "/") {
		return p.Path != "" && strings.HasPrefix(strings.ToLower(p.Path), entry)
	}
	name := p.Name
	if name == "" && p.Path != "" {
		name = filepath.Base(p.Path)
	}
	return name != "" && strings.EqualFold(name, entry)
}

// Decide tells whether the program must be stopped under the rule.
func Decide(r Rule, p Process, sys System) bool {
	if !p.User || (r.Mode != "block" && r.Mode != "allow_only") {
		return false
	}
	listed := false
	for _, e := range r.Entries {
		if matches(e, p) {
			listed = true
			break
		}
	}
	if r.Mode == "block" {
		return listed
	}
	if listed || !sys.AllowOnly() || p.Path == "" || sys.Protected(p.Path) {
		return false
	}
	return true
}

// Loop stops forbidden programs until its context ends.
type Loop struct {
	Current func() (*rules.Document, string)
	System  System
	Log     *slog.Logger
	// Now and Wait are replaced in tests.
	Now  func() time.Time
	Wait func(ctx context.Context, d time.Duration) bool

	warned map[string]bool
}

// Run checks every two seconds.
func (l *Loop) Run(ctx context.Context) {
	if l.Now == nil {
		l.Now = time.Now
	}
	if l.Wait == nil {
		l.Wait = wait
	}
	for l.Wait(ctx, Every) {
		l.Once()
	}
}

// Once applies the active rule once and answers the names of the programs it stopped.
func (l *Loop) Once() []string {
	if l.Now == nil {
		l.Now = time.Now
	}
	doc, _ := l.Current()
	if doc == nil {
		return nil
	}
	active := doc.At(l.Now())
	r := RuleOf(active.Set)
	if r.Mode == "" {
		return nil
	}
	if r.Mode == "allow_only" && !l.System.AllowOnly() {
		l.warnOnce("allow_only", "program rule not applied: allow only is not supported on this system")
		return nil
	}
	list, err := l.System.Processes()
	if err != nil {
		l.warnOnce("list", "programs not listed", "error", err)
		return nil
	}
	var stopped []string
	for _, p := range list {
		if !Decide(r, p, l.System) {
			continue
		}
		if err := l.System.Stop(p.PID); err != nil {
			l.warnOnce("stop:"+p.Name, "program not stopped", "program", p.Name, "error", err)
			continue
		}
		stopped = append(stopped, p.Name)
		l.Log.Info("program stopped by the rules", "program", p.Name, "ruleSet", active.Key, "mode", r.Mode)
	}
	return stopped
}

func (l *Loop) warnOnce(key, msg string, args ...any) {
	if l.warned == nil {
		l.warned = map[string]bool{}
	}
	if l.warned[key] {
		return
	}
	l.warned[key] = true
	l.Log.Warn(msg, args...)
}

func wait(ctx context.Context, d time.Duration) bool {
	t := time.NewTimer(d)
	defer t.Stop()
	select {
	case <-ctx.Done():
		return false
	case <-t.C:
		return true
	}
}
