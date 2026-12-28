# Refactoring plan (2026-12-28)

From REPOSITORY_SIZE_AUDIT.md and CODE_QUALITY_AUDIT.md. Ordered by value against risk. Every step keeps the public
API (OpenAPI contract), database behaviour, authorization, audit records and tenant isolation unchanged, unless it says
otherwise; every step runs the tests of the code it touches and the architecture tests. Steps are small and separate.

Legend: **A** = may proceed (internal, behaviour-preserving or a clear bug fix); **P** = needs Product Owner approval
(schema, contract, dependency, visible wording, Git, broad structure).

Status: done (not committed) 1.1, 2.1–2.8, 2.10 and 2.16 for `RoomSensors.fresh` only; details and tests in
REFACTORING_PROGRESS.md. Everything else below is still open.

## Milestone 1: safe cleanup (done)

| # | Item | Status |
|---|---|---|
| 1.1 | Clear the Vitest module cache (393 MB) with `vitest --clearCache` | done |
| 1.2 | Keep the cache bounded: document `npx vitest --clearCache` as the cleanup step (README of the console) | A |
| 1.3 | `git gc` (packs 6,549 loose objects, ≈ –35 MB, history unchanged) | P |
| 1.4 | Untrack `console/tsconfig.tsbuildinfo`, ignore `*.tsbuildinfo` | P |

## Milestone 2: high value, low risk

### Correctness first

| # | Item | Principle | Kind |
|---|---|---|---|
| 2.1 | Agent: one `WriteAtomic` that syncs the file before the rename; use it for the device key, removal permit and task journal (others later) | robustness, DRY | A |
| 2.2 | Server: `AgentReleases.complete()` hashes the parts inside the locking transaction | correctness | A |
| 2.3 | Server: `DeviceAlerts.names()` one query for all devices; `RoomAlerts.mail` one scope query | performance | A |
| 2.4 | Console: stable row ids in `TimetableSection` (index keys on an editable list) | correctness | A |
| 2.5 | Console: a test that fails on translation keys defined in two dictionary files with different text; fix the 17 conflicts with `tc()` context keys so each place shows the text its own file meant | correctness | A (no new wording) |
| 2.6 | Agent: Windows `ipconfig`/`netsh`/`powershell` resolved in System32, with context and timeout | security hardening | A |

### DRY

| # | Item | Copies removed | Kind |
|---|---|---:|---|
| 2.7 | Server: `ConsolePrincipal.organizationWith(area, permission)` replaces the 27 `organization(...)` guards | 27 | A |
| 2.8 | Server: one `HttpMessageNotReadableException` handler in the shared controller advice | 47 | A (same answer; checked by the contract and controller tests) |
| 2.9 | Server: shared answer helpers (`notFound`, `invalid`, `malformed`, `oldRevision`) for all modules, built from `DeviceAnswers` | ~80 | A |
| 2.10 | Server: `AccessScope.reachesRoom` null-safe; remove the 3 copies | 3 | A |
| 2.11 | Server: one CSV escaper outside the web layer (`Csv`), used by Reports, device export and the dashboard | 2 | **P** for the dashboard: its numbers-with-minus exception changes the export |
| 2.12 | Console: `isStale(error)` beside `describeError`; `useCursorPager()`; one `formatBytes` / `shortDay`; `RangeButtons` | ~35 | A (byte formatting: keep each page's units) |
| 2.13 | Console: polling through `useEvery` (pauses in hidden tabs, aborts) for AlertIndicator, NoticeBell, ServiceState, ServerLogPage | 4 | A |
| 2.14 | Agent: one `download` helper in the client; one `timing.Sleep`/`Vary`; one UTF-8-safe `cut` | ~15 | A |
| 2.15 | Scripts: `scripts/lib/common.sh` for govulncheck/staticcheck; `agent/packaging/common.sh` for deb/msi | 2 | A |

### Dead code (proven unused)

| # | Item | Kind |
|---|---|---|
| 2.16 | `RoomSensors.fresh`, console `ui/separator.tsx`, `ui/skeleton.tsx`, `Pager.CursorStack` (or used by 2.12), unused translation keys | A |

## Milestone 3: structure (one class per step)

Split along the seams in the audit, package-private, same module, no behaviour change; each step alone:

| # | Class | Into | Kind |
|---|---|---|---|
| 3.1 | `DeviceTasks` (1001) | `WakeRelay`, `SoftwareDeployments`, `AgentTaskChannel` | P (broad) |
| 3.2 | `AgentReleases` (964) | `ReleaseDescriptions`, upload, rollout, delivery | P |
| 3.3 | `SubscriptionService` (929) | plans, activation codes, invoices, ledger | P |
| 3.4 | `UserAdministration` (864) | `UserScopes`, `InvitationAcceptance` | P |
| 3.5 | `DeviceMetrics` (787) | ingestion, `HealthRules` | P |
| 3.6 | Console `UsersPage`, `AgentReleasesPage`, `PolicyDetailsPage`, `GroupDetailsPage`, `api/types.ts` | sibling files, re-exports | A |
| 3.7 | Agent `cmd/classguard-agent/main.go` | `enroll.go`, `service.go`, `wire.go`, `setup.go`, `logging.go` | A |

## Needs a decision (P)

| # | Item | Why |
|---|---|---|
| P1 | New change file with indexes for unindexed foreign keys, at least `room_event (organization_id, sensor_id)` | schema change |
| P2 | Bulk insert of inventory software rows (up to 3,000 statements per report) | agent hot path, needs a load test |
| P3 | One conflict code: `revision_conflict` (inquiries, incidents, releases) vs `old_revision` | public contract |
| P4 | Shared command catalog fixture checked by both the server and agent tests | cross-module file |
| P5 | `golang.org/x/sys` v0.38 → v0.51 in the agent | dependency version |
| P6 | Logging for the intentionally silent catches | operations wording |
| P7 | Moving the old phase-1/2 reports to `docs/archive/` | owner's documents |

## Not planned

No new frameworks, no generic base controller, no change of Spring Boot, Java, Gradle, Node, React, Go or PostgreSQL
versions, no historical change file rewritten, no history rewrite, no feature removed. `now()` helpers (26 trivial
copies) and the text validators that only look alike stay as they are.
