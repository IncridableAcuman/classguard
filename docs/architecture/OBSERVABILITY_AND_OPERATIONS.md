# ClassGuard — Observability and Operations

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

## 1. Principle

One person operates the system. Few signals with a clear action are better than many dashboards (ADR-025).

## 2. Signals

| Signal | Source | Content |
|---|---|---|
| Server log | Structured lines to the system journal | Request identity, route, result, duration, organization number; no secrets, no message bodies |
| Measurements | Technical addresses of Spring Boot, only local, never public | Online devices, failed sign-ins, sign-ins refused because of overload, failed enrollments, failed tasks, errors, response times, job ages |
| Operational records (`PROPOSED`, NFR-OBS-004) | Own storage, apart from audit log and server log | Once per hour: requests refused because of overload or storage; no account, no typed text; not audit evidence |
| Health check | Public `/health` | "ok" or "failed" only |
| Operations view | Console, operator only | Service, jobs, last backup, delay of the log archive, audit check, release stages, totals. A failure of the database itself is visible only through `/health` (PA-21). |
| Agent log | Device | Connection, tasks, updates; at most 50 MB |

The log filter for secrets is a list of **permitted** fields, not a list of forbidden words.

## 3. Conditions that need action

| Condition | First action |
|---|---|
| Health check fails twice | Check service and database |
| Last backup older than 26 hours | Start the backup by hand and find the cause |
| Log archive more than 5 minutes behind | Check outside storage and disk space; the disk can fill and stop the database |
| Audit check failed | Stop changes, keep evidence, compare with the external anchor |
| Release stopped automatically | Read the failure reasons; do not continue the stage |
| More than 20% of devices offline within 10 minutes | Check network, certificate, and the last change |
| Many failed sign-ins or enrollments | Check source addresses; inform affected owners |
| Server certificate valid for less than 14 days | Check the renewal |
| Disk above 80% | Check database and logs |
| Reserve of the audit log in use, or storage state (FR-AUD-004) | Follow the written steps for freeing storage. They do not exist yet: `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` (blocker before the pilot, D-69) |
| Table for counting failures at its limit; every sign-in gets 503 (D-76) | Follow §3.1 |
| Fewer than two future months of the audit tables exist, or a part could not be created (D-72) | Follow §3.2 |
| Telemetry store full or not writable (D-70) | Security actions continue; find the cause; counts are kept in memory until the store works |
| Summaries of windows missing (D-74) | Find out why storing fails; the summaries are written later, each for its own window |

### 3.1 Recovery when the table for counting is full (D-76)

`APPROVED WITH CONDITIONS` (F-7), not final; **not tried**. In M1 these steps are tried only on the developer computer (AT-178). Before the pilot they are tried on the real server together with the steps of D-69.

1. Confirm the state in the telemetry: kind "table for counting full", start, number of refused requests per hour. It names no account.
2. Never remove rows that a limit still needs (younger than 24 hours, D-53). Nobody has `TRUNCATE`. Do not lower or switch off a sign-in limit.
3. Start the deletion of failed sign-ins by command (own program and account). It removes only rows that are no longer used.
4. If the table stays at its limit, the attack goes on. Either wait, because every row expires after at most 24 hours, or raise the limit of the table as a setting, only after checking free storage against the sizes of K-4; the server checks settings at its start, so this needs a restart. Blocking source addresses outside ClassGuard is possible, but not part of the product.
5. Sign-in returns by itself when the table is below the end mark. Check in the telemetry that the state has ended, and compare the counts.
6. While the state holds, nobody can sign in, also no operator. A device can then not be revoked through the console: same effect as D-69 (`OPEN`, blocker before the pilot).

### 3.2 Recovery when a part of the audit tables is missing or not ready (D-72)

`APPROVED WITH CONDITIONS` rule, proposed steps; **not tried**.

1. Alert at once on every failed run; urgent alert 14 days before the start of the next month if the next part is not ready; storage state (S) at the safety deadline, 7 days before the start of the next month (FR-AUD-004/11).
2. Read the cause in the telemetry: right, lock timeout, disk, wrong bounds, missing index or row rule, wrong owner or right.
3. Correct the cause; never give the partition account more rights and never create a part by hand as another account.
4. Start the partition run by command. The part counts as ready only after the full check of FR-AUD-004/11, including the test write.
5. Return to N happens by itself only when both parts are ready, storage is above the end mark, and the record "storage state ends" is stored. If the present part cannot accept a record, sign-in and sign-out get 503 until then (level Z).

The external check sends the first message, because a failed server cannot report itself. Other conditions are shown in the operations view, and by e-mail if a service exists.

## 4. Routine

| Interval | Work |
|---|---|
| Daily | Look at the operations view |
| Weekly | Install system updates; read dependency warnings |
| Monthly | Restore a complete backup on an empty system with the offline key |
| Quarterly | Check access, keys, and outside storage |
| Each release | Update test on own devices for 24 hours before the first stage |

**Absence of the developer:** devices keep their last policy, and administrators can continue working. Nobody can repair the service. Pilot customers must be told this (RSK-26).

## 5. Incident process for the pilot

1. Limit the damage: stop releases, suspend an organization, or revoke devices.
2. Save logs, database copy, and audit anchor.
3. Inform affected owners. Legal time limits must be clarified before the pilot (OQ-015).
4. Repair, and write down cause and change.

## 6. Tests and build

| Check | Tool type | Blocks a change |
|---|---|---|
| Server: unit and integration tests with a temporary PostgreSQL | JUnit and Testcontainers | Yes |
| Agent: unit tests | Go test tools | Yes |
| Protocol: server and agent against the OpenAPI file | Contract tests | Yes |
| Database accounts, rights, functions, and row rules against the list | Own test (AT-107) | Yes |
| Permission and isolation tests from the route list | Own generator | Yes |
| Module rules | ArchUnit | Yes |
| Secrets, dependencies, code analysis | Scanners | Yes |
| Browser path | Browser automation | Yes, main path |
| Agent on clean computers | Virtual machines with snapshots, started by script | Before an agent release |
| Load | Simulator that uses the real agent protocol; 100 simulated devices (D-27) | Before the pilot |

**Controlled clock:** server and agent read the time only through one replaceable function. This allows tests for 24 hours, 30 days, and 90 days without waiting.

**Repository:** one repository for server, agent, console, and documents (ADR-026). CI runs on GitHub, where the repository already is. CI has no access to signing keys or the pilot server.
