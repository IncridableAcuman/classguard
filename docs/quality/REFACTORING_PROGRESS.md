# Refactoring progress

Steps of REFACTORING_PLAN.md as they are done. Nothing here is committed yet: the mission asked for explicit approval
before commits.

## Baseline (2026-12-28, before any change)

- Console: 65 files, 395 tests passed.
- Go: agent, backup, qa `go test ./...` passed; agent `go test -race ./internal/...` passed; staticcheck (Linux +
  Windows) passed.
- Server: full suite (native PostgreSQL 18, 198 classes): run after the first changes, see below.

## Milestone 1: cleanup

| Step | Result |
|---|---|
| 1.1 Vitest module cache cleared with `npx vitest --clearCache` | folder 930 MB → 538 MB (−393 MB). One full test run rebuilds 9 MB; the 393 MB were stale entries of many runs |

## Milestone 2

| Step | What changed | Principle | Tests |
|---|---|---|---|
| 2.1 | Agent `internal/fsutil.WriteAtomic`: writes `.new`, syncs, renames, syncs the folder; used for the device key, removal permit, task journal, update plan and outcome files, state, rules, screen lock, pending enrollment, setting state, DNS originals and counts (12 copies, 3 of them without sync). The update backup now leaves out `.new` files too (they were backed up before) | robustness, DRY | new `fsutil` tests, `TestHalfWrittenFilesAreNotBackedUp`; all agent tests, vet Linux/Windows, staticcheck |
| 2.2 | `AgentReleases.complete`, `SoftwarePackages.complete`, `AgentInstallers.complete` read and hash the parts inside the transaction that locks the upload: a part can no longer change between the checksum and the state change | correctness (race) | AgentReleases, AgentInstallers, DeviceTasks (software) database tests |
| 2.3 | `DeviceAlerts.names` one `IN` query per 1,000 devices instead of one query per device; `RoomAlerts.mail` reads the room scopes once; `DeviceSql.placeholders` replaces three copies | performance, DRY | DeviceAlerts, RoomSensors, DeviceRooms, DeviceGroups, OrganizationStructure database tests |
| 2.4 | `TimetableSection`: rows keep a local key (focus and half-typed times stay with their row after a removal); the request carries only the contract's fields | correctness | timetable tests, new assertion on the request body |
| 2.5 | Translations: 17 conflicting and 185 identical duplicate keys removed, keeping the entry the console already showed (no visible change); "closed {time}" of room alerts gets the context key `roomAlert|…` (an earlier change of this session had made inquiries and incidents show the room-alert form). New test: a text is translated in one dictionary file only | correctness, DRY | i18n tests (3 files), smart classroom tests |
| 2.6 | Agent `internal/winsys`: Windows programs (netsh, ipconfig, PowerShell) start from System32, never through PATH; netsh and ipconfig get a time limit (were without context) | security, DRY | vet and build for Windows, staticcheck matrix |
| 2.7 | `ConsolePrincipal.organizationWith(principal, permission)`: 25 services' guards call it (Dashboard and SiemExport keep their own different checks) | DRY | new `ConsolePrincipalTest`; full suite |
| 2.8 | One `HttpMessageNotReadableException` handler (400 `malformed`) in the shared controller advice; 47 copies removed (all four variants answered the same). Standalone MockMvc tests now register the production advice | DRY | 26 controller/route/contract classes (141 tests); DeviceTaskControllerTest asserts the body |
| 2.10 | `AccessScope.reachesRoom/reachesBranch` are null-safe ("no room" = organization-wide only; `Set.copyOf().contains(null)` threw); two copies removed | correctness, DRY | `ConsolePrincipalTest`, DeviceInsights/DeviceMetrics tests |
| 2.16 | `RoomSensors.fresh` (no caller) removed | dead code | compile, RoomSensors tests |

Server code after 2.1–2.10: 77 main files changed, −380 lines net.

## Regression

- Server full suite after 2.2–2.10: 1,152 tests, 1,149 passed, 3 skipped, **2 failed**: `At019CustomerRecordsTest`
  and `TenantIsolationTest`. Cause: the new tables of this session's earlier commits (`room_alert`,
  `room_alert_setting` in 8b3c854, `device_disk_day` in 21b5dd8) were missing from these two tests' lists and seeds —
  not caused by the refactoring. Fixed (inserts, counts, seed rows); the database package (10 classes, 38 tests)
  passes.
- Console: tsc clean; i18n, timetable, smart classroom tests pass; full suite to run again before the commit.
- Go: all packages pass, vet Linux/Windows, staticcheck matrix clean.

## Open (from the plan)

2.9 shared answer helpers, 2.11 CSV (needs a decision), 2.12–2.15, Milestone 3 splits, P1–P7 decisions.
