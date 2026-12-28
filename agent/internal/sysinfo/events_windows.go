//go:build windows

package sysinfo

import (
	"context"
	"os/exec"
	"strings"
	"time"

	"uz.classguard/agent/internal/winsys"
)

// windowsEventsScript lists the updates of the last 30 days and groups the errors and critical events of the System
// and Application logs since a time by provider and event number; only names, numbers and times, never messages.
const windowsEventsScript = `$ErrorActionPreference = 'SilentlyContinue';` +
	`$since = [datetime]::Parse('SINCE', [Globalization.CultureInfo]::InvariantCulture, [Globalization.DateTimeStyles]::RoundtripKind);` +
	`$u = @(Get-CimInstance Win32_QuickFixEngineering | Where-Object { $_.InstalledOn -and $_.InstalledOn -gt (Get-Date).AddDays(-30) } |` +
	` ForEach-Object { [pscustomobject]@{ n = [string]$_.HotFixID; d = $_.InstalledOn.ToUniversalTime().ToString('o') } });` +
	`$e = @(Get-WinEvent -FilterHashtable @{ LogName = 'System','Application'; Level = 1,2; StartTime = $since } -MaxEvents 5000 |` +
	` Group-Object ProviderName, Id | ForEach-Object { [pscustomobject]@{ s = [string]$_.Group[0].ProviderName; i = [int]$_.Group[0].Id; c = $_.Count } });` +
	`[pscustomobject]@{ updates = $u; errors = $e } | ConvertTo-Json -Depth 3 -Compress`

func readEvents(ctx context.Context, since, _ time.Time) *Events {
	script := strings.Replace(windowsEventsScript, "SINCE", since.UTC().Format(time.RFC3339), 1)
	out, err := exec.CommandContext(ctx, winsys.PowerShell(), append(winsys.PowerShellArgs, script)...).Output()
	if err != nil && len(out) == 0 {
		return nil
	}
	return parseWindowsEvents(out)
}
