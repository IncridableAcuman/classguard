// Package winsys locates the Windows programs the agent runs. The agent runs as LocalSystem, so it starts them from
// the system folder, never through PATH, where a planted program of the same name could be found first.
package winsys
