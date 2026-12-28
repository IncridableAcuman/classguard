# Code quality audit (2026-12-28)

Milestone 0, read-only. Method: line counts, grep for usages, staticcheck (Go, Linux and Windows), a throwaway
PostgreSQL 18 built from all 85 change files for the schema checks, a temporary Vitest script for the translation
dictionaries (removed afterwards), and three independent read-only reviews (server, console, Go and scripts). Each
finding below that is marked **verified** was checked again by hand; the others are review findings with file and line
and still need a second look before they are changed.

Baseline before any change: console 65 files / 395 tests passed; Go agent, backup, qa `go test` passed, agent
`go test -race ./internal/...` passed; staticcheck passed (Linux + Windows). Server: last targeted runs green (see
AUTONOMOUS_PROGRESS.md); the full Gradle suite was not run in this milestone.

## Overall picture

The codebase is large (≈ 64 k lines of Java main code, 2.3 MB of console code, 0.6 MB Go) but its structure is sound:
modules with `api`/`internal` packages guarded by architecture tests (ArchitectureTest, StorageArchitectureTest,
module SQL checks), row-level security on 126 of 127 tables, every route in a route-rule table with a test, an
OpenAPI contract test, staticcheck clean. The problems are the usual ones of fast growth: copied helpers, a few
oversized files, and a handful of inconsistencies that only show at the edges. Nothing calls for a rewrite or a new
framework.

## Server (Java)

405 files, 57,899 lines in `server/src/main/java/uz/classguard`. All declared dependencies are used.

### Correctness and robustness

- **Upload race in `AgentReleases.complete()` (verified).** `device/internal/AgentReleases.java:340` hashes the parts
  in separate READ_ONLY transactions and only afterwards locks the release (`FOR UPDATE`); `storePart` can overwrite a
  part of the same length in between, so a release can become `registered` with bytes that do not match its signed
  checksum. Mitigated: only operators upload, and the agent checks the file against the signed description before it
  installs. Fix: hash inside the locking transaction (or refuse `storePart` once completion starts). Same pattern to
  check in `SoftwarePackages` and `AgentInstallers`.
- **Two CSV escapers that differ (verified).** `audit/internal/web/Csv.cell` and `DashboardController.row` both guard
  against spreadsheet formulas, but the dashboard leaves `-?\d+` unprefixed and does not quote apostrophe cells;
  `DeviceExportController` has a third, byte-identical copy of `Csv.cell`. `audit/internal/Reports` (a service)
  imports the web-layer `Csv`.
- **N+1 queries (verified for DeviceAlerts).** `DeviceAlerts.names()` runs one `SELECT name` per device during
  escalation; `RoomAlerts.mail` reads `user_room_scope` once per limited user. `DeviceInventory` inserts up to 3,000
  software rows one statement at a time per inventory report (agent hot path); `DeviceMetrics` reads all of
  `device_disk_health` and filters in Java.
- **Silent failures.** Catches with only a comment in ConsoleSessions (4), StorageState, HourlyRefusals,
  SiteCategories' scheduled refresh (fails silently forever), IntegrationEvents. Intentional, but invisible to
  operations: a one-line log each.
- `SiteCategories` keeps `snapshot` and `snapshotAt` in two volatile fields (harmless mismatch);
  `AuditChainJob.saved` is an unsynchronised map that is safe only while one thread calls it.
- Audit names: `AuditRecord` refuses names over 200 characters; 32 inline `substring(0, 200)` and three different
  blank-name fallbacks ("unknown", "User", "?") protect it today.

### DRY

| Copied code | Copies | Same behaviour? |
|---|---:|---|
| `organization(principal)` guard: null/organization/permission check, `IllegalStateException` | 27 services | yes, except the message text (Dashboard checks no permission, SiemExport two) |
| `@ExceptionHandler(HttpMessageNotReadableException)` → 400 `malformed` | 47 controllers (verified) | yes |
| `notFound()`, `invalid(field)`, `malformed()`, `conflict(...)` answer helpers | 27 / 24 / 23 / 8 | yes (`device/internal/web/DeviceAnswers` already shares them inside device) |
| 409 `old_revision` answer built inline | 8 | 6 identical, IntegrationController's 2 have a longer message |
| `uuid(String)` parsing | 24 | most return null; `DeviceInput.uuid` throws |
| page-size check / `limit` parsing in controllers | 3 / 7 | yes |
| base64url cursor decoding | 4 | similar, different part layouts |
| `text(Instant)` | 7 | yes |
| room reach `organizationWide() \|\| (room != null && reachesRoom(room))` | 3 | yes; `AccessScope.reachesRoom` throws on null |

Text validators (`DeviceInput.text`, `InquiryService.text`, `SoftwarePackages.text`, `SecurityIncidents.text`) look
alike but behave differently: do not merge.

### Size and responsibility

Largest: DeviceTasks 1001 lines, AgentReleases 964, SubscriptionService 929, UserAdministration 864, DeviceMetrics
787, DeviceInventory 762, Reports 704, OnlinePayments 687.

- `DeviceTasks`: console tasks, wake-on-LAN relay choice, software deployment, agent channel with signed delivery →
  `WakeRelay`, `SoftwareDeployments`, `AgentTaskChannel` (package-private, same module).
- `AgentReleases`: keys, upload, staged rollout, delivery, parsing and signature checks → `ReleaseDescriptions`,
  `AgentReleaseUpload`, `AgentRollout`, `AgentReleaseDelivery`.
- `SubscriptionService`: status, plans, operator overview, activation codes, invoices → `SubscriptionPlans`,
  `ActivationCodes`, `Invoices` around a shared `SubscriptionLedger`.
- `UserAdministration`: listing, role changes, invitations, scope rules and the unauthenticated acceptance flow →
  `UserScopes`, `InvitationAcceptance` (also separates the anonymous security surface).
- `DeviceMetrics`: agent ingestion, console reads, pure health rules → `MetricsIngest`, `HealthRules`.

### Dead code

`RoomSensors.fresh(Instant, Instant)` (verified: no caller). Every other method without a visible caller is a
framework entry point (`@Bean`, mappings, handlers).

### Dependencies

No unused dependency. `spring-security-crypto` is also brought in by `starter-security` (harmless); Jackson 3 is used
directly in 15 files but arrives only through webmvc (could be declared).

## Console (React / TypeScript)

### Bugs and inconsistencies (highest value)

- **Conflicting translations (verified).** `src/i18n/dictionaries.ts` merges all `dict/*.ts` files with
  `Object.assign`; when two files define the same key, the file that sorts last wins everywhere, silently. 17 keys
  conflict: uz `Failed`, `Sent`, `Refused`, `Select {name}`, `Applied`, `Ended`, `Note`, `Remove {name}`,
  `closed {time}`; ru `closed {time}`, `Refused`, `Show as table`, `Applied`, `Clear the DNS cache`, `Ended`, `Note`,
  `Setting`. Some differ for a reason (grammatical gender: "закрыт" for an inquiry, "закрыто" for an alert), so the
  fix is context keys with the existing `tc()`, not a plain merge. A further 185 keys (92 uz, 93 ru) are defined twice
  with the same text. No test prevents new duplicates.
- **Two conflict codes.** Most of the console checks `old_revision`; InquiriesPage:105, IncidentDetailsPage:36 and
  AgentReleasesPage:44 check `revision_conflict`. Needs a server-side answer before one helper can serve both.
- **Editable list keyed by index.** `TimetableSection.tsx:195` `key={i}` on rows the user adds and removes: after a
  removal, input state can move to the wrong row.
- **Polling without the shared hook.** AlertIndicator, NoticeBell, ServiceState, ServerLogPage poll with raw
  `setInterval` instead of `useEvery`, so they keep polling in hidden tabs; AlertIndicator and NoticeBell have no
  AbortController. `DeviceHistory.tsx:30` sets state in `.then` without the aborted check.
- **Number formatting without locale.** `SiteCategoryListsPage:91,159` call `toLocaleString()` without `locale()`.

### DRY

- 409 handling: the same `failure instanceof ApiError && failure.code === 'old_revision' ? … : …` in 8 places, plus
  ~12 more `old_revision` checks. Fix: `isStale(error)` in `api/client.ts` next to `describeError`.
- Cursor paging state `useState<(string|undefined)[]>([undefined])` in 11 pages; an unused `CursorStack` type in
  `Pager.tsx:38` shows the hook was planned. Fix: `useCursorPager()`.
- Byte formatting in 4 versions with different units and rounding (BackupPage, InventorySection, MetricsSection,
  SoftwarePage); day-label code for charts in 4 places; the 7/30/90-day range buttons in 5 places; `rich()` copied in
  ApiReference and IntegrationsPage; the OS-name map in 3 places; `Language` type declared twice.
- Mutation pattern busy/try/catch/finally/toast: 105 uses in 61 files. A `useAction` hook would help, but it is a broad
  change; later and separate.
- Part-upload loops in AgentReleasesPage (2×) and SiteCategoryListsPage; two near-identical upload dialogs.

### Size and responsibility

Largest files: UsersPage 928 lines (list, stats, add, CSV import parser, a 300-line manage dialog, activity),
api/types.ts 859 (all contracts), AgentReleasesPage 657 (keys, upload, rollout, installers), PolicyDetailsPage 591,
GroupDetailsPage 536 (with paging data helpers inside the page). Each splits into sibling files without changing
behaviour; `types.ts` can be split and re-exported so no import changes.

### Dead code and dependencies

`components/ui/separator.tsx`, `components/ui/skeleton.tsx`, `Pager.CursorStack` are never used; about ten
translation keys belong to removed "not available yet" texts. All npm dependencies are used; none is misplaced between
dependencies and devDependencies.

## Go agent, backup, qa

### Correctness and robustness

- **Credentials written without fsync (verified).** `devicekey/key.go:182 writePrivate` writes `.new` and renames
  without syncing; same for the removal permit and the task journal. A power cut right after can leave an empty device
  key, and the computer must be enrolled again. Only `update/*` and backup's `WriteFileAtomic` sync.
- **Windows programs from PATH.** `dnsfilter/system_windows.go:96,134,165` run bare `ipconfig`/`netsh` without context
  or timeout (a hung netsh blocks the DNS loop); settings and sysinfo run bare `powershell.exe`. The tasks package
  deliberately resolves programs in System32. The agent runs as SYSTEM, so this is a hardening item.
- `main.go:616` starts `go a.update.Accepted(ctx)` per heartbeat outside the WaitGroup, so `Run` can return while it
  writes. DNS filter TCP connections have no cap and are not counted at `Close` (loopback only).
- Command output of PowerShell and backup tools is read into memory without a cap.
- The command catalog exists twice (agent `tasks/loop.go:66`, server `DeviceTasks.CATALOG`) with no test keeping them
  equal; same for `maxOutput` 16000. Equal today.

### DRY

- The HTTP download code is copied three times (`client/software.go`, `sitecategories.go`, `updates.go`), identical
  except URL and error word.
- Context-aware sleep defined 8 times, ±10 % jitter 5 times (one exported `beat.Vary` already exists), the
  retry/backoff switch 3–4 times (metrics differs: it honours RetryAfter only on 429).
- Atomic file write ~20 times, not all equal (sync, suffix).
- Text cutting in 7 versions; all but one can split a UTF-8 character.
- PowerShell constants twice; System32 lookup three times (one without the fallback).

### Size

`cmd/classguard-agent/main.go` 886 lines: command dispatch, enrollment, service lifecycle, wiring of ~12
subsystems, install/setup, log rotation. Splits into `enroll.go`, `service.go`, `wire.go`, `setup.go`, `logging.go` in
the same package. `qa/pentest/main.go` (601) and `qa/load/main.go` (521) similarly.

### Modules

No unused Go dependencies. `golang.org/x/sys` is v0.38.0 in the agent but v0.51.0 in backup.

## Scripts and packaging

`scripts/govulncheck.sh` and `scripts/staticcheck.sh` share ~80 % (scratch, trap, install, self-test, summary);
`agent/packaging/linux/build-deb.sh` and `windows/build-msi.sh` share argument parsing and the `go build` line. A small
`scripts/lib/common.sh` and `agent/packaging/common.sh` would remove that. No unsafe unquoted expansions found.

## Database (verified on a scratch PostgreSQL 18 built from all change files)

- 127 tables in `app`/`audit`; all except `app.structure_version` have row-level security (that one holds no tenant
  data).
- **No redundant indexes:** no non-unique index is a leading prefix of another index on the same table.
- **14 foreign keys without a supporting index**, so deleting or re-keying the parent scans the child table:
  `room_event → room_sensor` (ON DELETE CASCADE, a growing event table: the one that matters),
  `report_run → report_schedule` (SET NULL), `web_block_count → site_rule_set`, `device_task → screen_session`,
  `device_task / enrollment_token / room_enrollment_code / password_reset → user_account` (created_by/started_by),
  `enrollment_token → device`, `device → device` (earlier_device_id), `room → floor`, `room → building`,
  `site_rule_set → site_rule_version`, `sign_in_challenge → organization`. Fix: one new change file with the indexes
  that pay off (at least `room_event (organization_id, sensor_id)`); a schema change, so it needs approval.
- Historical change files are not to be rewritten; none duplicates another table.

## Dependencies

- Console: every package is used; versions not touched.
- Go: no unused modules; one version skew (above).
- Server: none unused (see the server section).
