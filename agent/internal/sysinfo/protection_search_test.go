package sysinfo

import "strings"

// isUpdateSearch tells the update search of any system from the other readings.
func isUpdateSearch(program string, args []string) bool {
	all := program + " " + strings.Join(args, " ")
	return strings.Contains(all, "Microsoft.Update.Session") || program == "apt-get" || program == "dnf"
}
