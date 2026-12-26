// Package sysinfo reports what the agent sends about the computer: system version and the account signed in now
// (D-166, D-173, D-174: only its name and whether it is an administrator; no display name, no history).
package sysinfo

// Session is the interactive account signed in now.
type Session struct {
	// Account is DOMAIN\name or COMPUTER\name.
	Account string
	// Administrator is true when the account belongs to the local Administrators group, also when UAC runs it
	// with a filtered token: such an account can stop the agent (D-173).
	Administrator bool
}
