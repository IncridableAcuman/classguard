# Autonomous progress log

Short record of each completed logical task (CLAUDE.md §12). Detailed evidence stays in the part reports;
this file does not replace them. Newest entry last.

## Current state

| Item | State |
|---|---|
| Latest accepted part | M1 Part 7 (D-130, 2026-12-25) |
| Active work | M1 Part 9 (automated tests) |
| GitHub push | The agent cannot push (no credentials in its shell: no `gh`, no credential helper, no SSH key). The owner pushes from their own terminal; last confirmed `origin/main` = `a08da6e` (2026-12-25). |

## Blockers (need the Product Owner)

| # | Blocker | Affects | What unblocks it |
|---|---|---|---|
| B-6 | Place of the retention run record `OPEN` (K-19) | Function 2 of §3.1 (removing an audit part) | Product Owner decision on K-19 |
| B-5 | Telemetry store quota and sizes `OPEN` (D-68, D-70) | readiness §1.1 row 6 | Product Owner decision |
| B-2 | No GitHub credentials in the agent's shell | pushes by the agent | The owner pushes (`git push origin main`) or sets up access for this shell |
| B-3 | System user `classguard-migrate` not created (needs sudo) | Part 4 O-1 | **CLOSED 2026-12-25** on the Product Owner's real output: `install-migration-user.sh` done, `check-migration-user.sh` 11 of 11 PASS (after the checker fix: `sudo stat` for the program folder of mode 750) |

## Documentation conflicts recorded

| # | Conflict | Followed |
|---|---|---|
| C-1 | `CLAUDE.md` §16 says Part 3 is only READY FOR ACCEPTANCE and Part 4 must not start. The register has D-125 (Part 3 ACCEPTED, Part 4 permitted, 2026-12-25). | The register (higher priority, CLAUDE.md §3). `CLAUDE.md` is left unchanged; it is the owner's file. |
| C-2 | The file is named `CLAUDE.md ` (trailing space), so Claude Code does not load it automatically. | Reported to the owner; not renamed. |

## Log

| Date | Module / part | Task | Tests | Commit | Push | Next |
|---|---|---|---|---|---|---|
| 2026-12-25 | Platform storage, M1 Part 3 | Closure (D-117 to D-124) and acceptance record D-125 | `cleanTest build`: 257 PASS | `206270d` | pushed by the owner | README |
| 2026-12-25 | Repository | README with a short project description | none needed (documentation) | `dd8446e` | pushed by the owner | Part 4 |
| 2026-12-25 | Migration, M1 Part 4 | Liquibase migration program, change files 1 and 2, server structure version check, H-2, AT-195/196 move, NV-6, migration user scripts | `cleanTest build`: 289 PASS; H-2 criteria 1–5 PASS (isolated Compose); end to end on Compose PASS; migration user scripts NOT RUN (B-3) | `78594d6` | pushed by the owner | Part 5 after B-1 |
| 2026-12-25 | Repository | This progress log | none needed (documentation) | `352eaaa` | BLOCKED (B-2) | record D-126/D-127 |
| 2026-12-25 | Decisions | Part 4 accepted (D-126), AT-193 PASS (D-127) recorded | none needed (documentation) | `d1a6584` | BLOCKED (B-2) | Part 5 |
| 2026-12-25 | Platform web, M1 Part 5 | `GET /health` (status only, 503 when not healthy, one check at a time, 2 s reuse, 3 s limit) | `cleanTest build`: 297 PASS; AT-099 PASS (5.0 s) | `9170f5c` | BLOCKED (B-2) | Part 6 |
| 2026-12-25 | Decisions | Part 5 accepted (D-128) recorded | none needed (documentation) | `19d7461` | BLOCKED (B-2) | Part 6 |
| 2026-12-25 | Platform logging, M1 Part 6 | JSON log lines with allow-listed fields, request number (`X-Request-Id`), request line with route pattern | `cleanTest build`: 301 PASS | `aac9ef5` | BLOCKED (B-2) | Part 7 |
| 2026-12-25 | Decisions | Part 6 accepted (D-129) recorded | none needed (documentation) | see `git log` | BLOCKED (B-2) | Part 7 |
| 2026-12-25 | Audit, M1 Part 7.1 | Partition roles, audit tables by month, function 1, chain state, AuditLog, changeToPlatform | `cleanTest build`: 321 PASS | `48a2456` | BLOCKED (B-2) | 7.2 |
| 2026-12-25 | Organization, M1 Part 7.2 | Organization and invitation tables, creation with both records (AT-013), AT-019 | `cleanTest build`: 334 PASS | `31b8e45` | BLOCKED (B-2) | 7.3 |
| 2026-12-25 | Identity tables, M1 Part 7.3 | User, session, known browser, operator tables, failed sign-ins, jobs; AT-107 list | `cleanTest build`: 340 PASS | `83ed3ad` | BLOCKED (B-2) | AT-020 |
| 2026-12-25 | Isolation, M1 Part 7 | AT-020 database part | `cleanTest build`: 343 PASS | `37e6035` | BLOCKED (B-2) | Part 7 report |
| 2026-12-25 | Documentation | Part 7 report and acceptance request | none needed (documentation) | see `git log` | BLOCKED (B-2) | PO decision on Part 7 |
| 2026-12-25 | Decisions | Part 7 accepted (D-130), choices A-1 to A-5 confirmed (D-131) | none needed (documentation) | see `git log` | BLOCKED (B-2) | Part 8 |
| 2026-12-25 | Decisions | K-22 variant 3 (D-132), BouncyCastle 1.87 (D-133) recorded | none needed (documentation) | `d02f7a3` | BLOCKED (B-2) | 8.1 |
| 2026-12-25 | Identity, M1 Part 8.1 | Argon2id hashing (ADR-012), bounded password gate (D-52, D-58, D-63); about 27 ms per check on the developer computer | `cleanTest build`: 349 PASS | `2b15ec3` | BLOCKED (B-2) | 8.2 |
| 2026-12-25 | Identity, M1 Part 8.2 | Function owner and early lookups, pending attempt rows, 15-minute window rows (change file 0006) | `cleanTest build`: 351 PASS | `f393f42` | BLOCKED (B-2) | 8.3 |
| 2026-12-25 | Identity, M1 Part 8.3 | Password step in the order of D-132, limits of FR-IAM-003, single records and window counts of FR-AUD-004, storage state F1 | `cleanTest build`: 359 PASS | `a7aa629` | BLOCKED (B-2) | 8.4 routes, cookies, Spring Security |
| 2026-12-25 | Identity, M1 Part 8.3 fix | Second-factor bypass moved out of the normal program (SECURITY_ARCHITECTURE §2.2): completion step, only `SecondFactorRequired` in main code, architecture test | `cleanTest build`: 362 PASS | `87a0618` | BLOCKED (B-2) | 8.4 |
| 2026-12-25 | Platform, M1 Part 8.4a | Test mark (`mark.test_mark`, `database/setup/test-mark.sql`); the normal server and migration program refuse a marked database (AT-004 part) | `cleanTest build`: 363 PASS | `83e0f49` | BLOCKED (B-2) | 8.4b |
| 2026-12-25 | Identity, M1 Part 8.4b | Setting `classguard.sign-in.failure-key-file` (secret file, at least 32 bytes), `ServerKeys`, sign-in beans | `cleanTest build`: 364 PASS | `e34afd3` | BLOCKED (B-2) | 8.4c |
| 2026-12-25 | Identity web, M1 Part 8.4c | Spring Security default refusal, Origin and JSON check, security headers, `POST /api/v1/session` up to the password step | `cleanTest build`: 370 PASS | `a571d66` | BLOCKED (B-2) | 8.5 sessions, cookies, insecure-test build |
| 2026-12-25 | Identity sessions, M1 Part 8.5a | Session check via `ConsoleAuthentication` (cookie `__Host-cg_user`, hash lookup), 30 min / 12 h limits without storage, `GET /api/v1/me`, `DELETE /api/v1/session` (end + record in one transaction, else 503), earlier session of the browser ended by a complete sign-in, two session cookies → 401. Open point: ending an earlier session writes no audit record (not in the list of FR-AUD-004/4); if it cannot be stored the sign-in answers 503 without cookie | `cleanTest build`: 386 PASS | `022b885` | BLOCKED (B-2) | 8.5b insecure-test build |
| 2026-12-25 | Platform, M1 Part 8.5b | Separate insecure-test build: source set `insecureTest`, `classguard-insecure-test.jar` (not in `assemble`), password-only completion and the "test mark required" rule only there; normal mark check as `DatabaseMarkRule.NORMAL`; warning at start and header `X-ClassGuard-Build`; AT-004 build part (unmarked database and public address refused). Still missing for §2.2: the test build's own migration command (retention and operator commands do not exist yet) | `cleanTest build`: 389 PASS | `2b02e9b` | BLOCKED (B-2) | 8.6 operator sign-in and session |
| 2026-12-25 | Identity, M1 Part 8.6 | Operator sign-in `POST /api/v1/operator-session` (same order, limits, neutral answers; platform log; own counting key from a derived HMAC key), operator sessions `__Host-cg_operator` (platform context, same time limits, SRS §5 permissions), `/me` and sign-out for operators, D-55 across both kinds | `cleanTest build`: 402 PASS | `f28f068` | BLOCKED (B-2) | 8.7 known browser |
| 2026-12-25 | Identity, M1 Part 8.7 | Known browsers (FR-IAM-003/3–/6, D-50, D-51): cookie `__Host-cg_browser` (≤ 8 values), hash bound to the account, change file 0007 (`lookup.user_known_browser`, structure version 7), own limit with end record and waiting time (a), 90 days, replacement keeps the end. Choices to confirm: failures of a known browser never count for (a)–(c), also after it ended; expired records are not removed yet (left for the daily run); audit action `access.known_browser_ended` | `cleanTest build`: 411 PASS | see `git log` | BLOCKED (B-2) | 8.8 deletion of failed sign-ins |
| 2026-12-25 | Identity retention, M1 Part 8.8 | Deletion of failed sign-ins after 24 h by the separate retention program (`classguard-retention.jar`, role `classguard_retention`, change file 0008 / structure version 8), batches of 10,000, one platform record per run; AT-107 list extended. Not done: system user `classguard-retention` and password setup in `database/scripts` (like B-3), daily timer, the insecure-test version of this command | `cleanTest build`: 416 PASS | see `git log` | BLOCKED (B-2) | 8.9 insecure-test commands, OpenAPI + contract test |
| 2026-12-25 | Platform, M1 Part 8.9 | Own migration and retention commands of the insecure-test build (accept only a test database; normal ones keep only the refusal rule); jars in `build/insecure-test-dist`. The operator command does not exist yet, so its test version neither | `cleanTest build`: 418 PASS | see `git log` | BLOCKED (B-2) | 8.10 OpenAPI file + contract test |
| 2026-12-25 | API, M1 Part 8.10 | ADR-024 approved for part 8 by PO (D-134). `api/openapi.yaml` for the four part 8 routes; contract test checks route list and real answers of the insecure-test build against the file. The normal build's `register_factor` answer is described but checked only by the existing sign-in tests | `cleanTest build`: 422 PASS | see `git log` | BLOCKED (B-2) | Part 8 report and acceptance request (sign-in measurement of part 6 still open) |
| 2026-12-25 | Telemetry, M1 Part 8.11 | Sign-in measurement (D-135): refused sign-ins counted in memory, hourly rows in `app.telemetry_hour`, provisional quota 2,160 rows per kind. Not done: limit of the counting table and its 503 (D-76; value D-68 `OPEN`), so `table_full` is never produced; sizes of audit log / server log / counting table with warnings (NFR-OBS-004) | `cleanTest build`: 425 PASS | see `git log` | BLOCKED (B-2) | Part 8 report and acceptance request |
| 2026-12-25 | M1 Part 8 fixes and report | Fixes found while checking AT coverage: strict JSON (unknown field / wrong type → 400, AT-084, `d37b217`); limits for parallel attempts (50 parallel → at most 5 calculated, AT-006; change file 0010, `5a49f56`); new tests for limits (b), (c) and the end of the waiting time. Report `PHASE_04_M1_PART_8_ACCEPTANCE_REPORT.md` with choices C-1 to C-8 | `cleanTest build`: 429 PASS | see `git log` | BLOCKED (B-2) | PO decision on Part 8 (not self-accepted) |
| 2026-12-25 | Decisions | Part 8 accepted (D-136), choices C-1 to C-8 confirmed (D-137) | none needed (documentation) | see `git log` | BLOCKED (B-2) | Part 9 |
| 2026-12-25 | RBAC + Organization, M2 (slice step 1) | Per-route permission table (C-8, AT-011/AT-012), "V" check, routes POST/GET/PATCH `/api/v1/organizations`, change file 0011 | 268 non-Docker tests PASS; 0011 checked on native PostgreSQL 18.1; Docker tests DEFERRED | `0f07250` | BLOCKED (B-2) | user management |
| 2026-12-25 | Users, M2 (slice step 2) | Users list and change (last-owner rule under parallel requests), invitations create/cancel/accept, password rule, change file 0012 | 296 non-Docker tests PASS; 0012 and the locking checked on native PostgreSQL 18.1; Docker tests DEFERRED | `3f2256f` | BLOCKED (B-2) | R-5 after B-7 |
| 2026-12-25 | Audit, M2 (mission 2) | Reading the organization's audit log `GET /api/v1/audit-events` (FR-AUD-003/1, /2, /4): filters, newest first, cursor; read record once per user and clock hour, before content | 306 non-Docker tests PASS; queries checked on native PostgreSQL 18.1 as `classguard_app`; Docker tests DEFERRED | `4f35f65` | BLOCKED (B-2) | storage state |
| 2026-12-25 | Organization + users, M2 (mission 2) | Storage state (FR-AUD-004/12, FR-ORG-003/4): only disabling a user is performed; every other administrative change gets 503 before storage | 308 non-Docker tests PASS; Docker tests DEFERRED | `7f8779c` | BLOCKED (B-2) | B-7 proposal |
| 2026-12-25 | Identity, auth mission | Password reset by an owner (FR-IAM-009/1, /2, /3, /5, /6): start, link completion, change file 0013, structure version 13 | 320 non-Docker tests PASS; 0013 and all statements checked on native PostgreSQL 18.1; Docker tests DEFERRED | `d3daae7` | BLOCKED (B-2) | own password |
| 2026-12-25 | Identity, auth mission | Own password change `PUT /api/v1/me/password` (FR-IAM-004/3, FR-IAM-003/6), users and operators | 326 non-Docker tests PASS; operator statements checked on native PostgreSQL; Docker tests DEFERRED | `51b17ab` | BLOCKED (B-2) | B-8 request |
| 2026-12-25 | Device, M3 console side | Module device (D-108): device list, details, history, revoke, retire, ownership type, static groups; change file 0014, structure version 14; NoEnrollmentBypassTest | 369 non-Docker tests PASS; 0014, all statements and the row locking checked on native PostgreSQL 18.1; Docker tests DEFERRED | `71806d3` | BLOCKED (B-2) | progress |
| 2026-12-25 | Console, M3 frontend | Web console in `console/` (React + TypeScript, ADR-003 applied after D-148): sign-in, devices, device details, history, audit trail, ownership, revoke, retire, groups, members; served by the server (`ConsoleFiles`); OpenAPI `old_revision` | Frontend 47 unit tests PASS; backend 373 non-Docker tests PASS; 6 Playwright tests PASS against the real insecure-test server; Docker tests DEFERRED | `db0b607` | BLOCKED (B-2) | progress |
| 2026-12-25 | Policy, FR-POL-001/002 | Policy drafts, unchangeable versions, restore, static-group assignment with preview, archive; audit in the same transaction (D-150); change file 0015; `device.api.GroupReach` | 402 non-Docker PASS; 0015 on native PostgreSQL PASS; Docker tests DEFERRED | `dd27d35` | push failed (B-2) | console |
| 2026-12-25 | Console, policies | Policies page, policy page (draft, publish, restore, versions, assignment with preview, archive, status of created/published/assigned apart from delivered/applied), group delete names assigned policies | Frontend 66 unit PASS; Playwright 12 PASS (6 policy) | `22bbc4f` | push failed (B-2) | D-151 to D-154 |
| 2026-12-25 | Device groups, FR-DEV-007 | Group answers name their policies, `affectedPolicies` filled, deleting an assigned group needs `confirm` (409 otherwise) and ends the assignments with records; `device.api.GroupPolicies` implemented by policy | 408 non-Docker PASS; two-session races on PostgreSQL PASS; Docker DEFERRED | `a95a38b` | see Next | console |
| 2026-12-25 | Console, group policies | Group page lists assigned policies with links; delete with server confirmation; stale guard before replacing assignments (PA-36 open) | Frontend 71 unit PASS; Playwright 16 PASS (4 new) | `b547d55` | see Next | PA-36, D-151 (a)–(c) |
| 2026-12-25 | Enrollment and agent readiness (analysis) | Decision package: PA-36, D-151 to D-154, enrollment lifecycle and security (D-155), ADR-008 TLS trial on Tomcat 11.0.30 (D-156), ADR-007 (D-157), ADR-009 agent part (D-158), Linux agent milestones M4-0 to M4-6 | Trial in the scratch area, not committed; nothing built | see git | see Next | D-110/D-155, D-156 to D-158, ADR-002 agent part |
| 2026-12-25 | Console, member removal preview | Removing devices from a group previews the affected policies and device count before saving (AC-09.2; adding already did) | Frontend 73 unit PASS; Playwright 16 PASS (regression; removal itself needs devices, D-110) | in owner commit `6b66363` | see Next | — |
| 2026-12-25 | M4-0 enrollment tokens, server (D-155) | `POST/GET/DELETE /api/v1/enrollment-tokens` (`device.enroll`); 256-bit values shown once, SHA-256 only, 24 h checked by the table, 200 open under an organization lock, idempotent cancel under a row lock, audit per token; change file 0016; no redemption, device or credential (D-110) | 426 non-Docker PASS (22 new); 0016 on native PostgreSQL PASS (12 checks, races); Docker DEFERRED | see git | see Next | D-159, D-160, D-161 |
| 2026-12-25 | M4-0 enrollment tokens, console | Page Enrollment tokens: create with one-time display and copy, state filter, cancel with confirmation, permission and session states | 86 unit PASS (13 new); Playwright 22 PASS (6 new); values absent from server log and database dump | see git | see Next | — |
| 2026-12-26 | M4-0 closeout, retention (SRS §7.1, FR-ORG-005) | Retention program deletes enrollment tokens 30 days after their end, per organization under row rules, one organization audit record per deleting batch in the same transaction, platform summary; change file 0017 (ids-only organization lookup, column-only rights, no hash); client-sent `organizationId` test | 435 non-Docker PASS (9 new + 1 assertion); 0017 and the program run on native PostgreSQL 18.1 over TLS; races with cancel checked; Testcontainers DEFERRED | `caed724` | not pushed (B-2) | D-15 (30 days `PROPOSED`) |
| 2026-12-26 | M4-1 real device enrollment, server (D-110 A, D-158, D-159, D-160, PA-11) | `POST /agent/v1/enroll` on the agent TLS name with the device-key trust manager; pending device, 90-day credential, token used and linked in one transaction with audit; repeat within 24 h; neutral 401 with recorded reasons; 10 failures/15 min per network, 300/min on token routes; change file 0018 | 457 non-Docker PASS; `AgentTlsNameTest` real TLS 6/6; 0001–0018 on native PostgreSQL PASS; Docker DEFERRED (one accidental `OpenApiContractTest` Docker run, see M4_1 doc) | `0220737`, owner `b09b2b0`, `efc8a65` | see Next | D-161, D-157, M4-2 |
| 2026-12-26 | M4-1 console and E2E | Used token → device link, "Pending enrollment" list, credential card; OpenAPI; Playwright test client with its own P-256 key over TLS | Frontend 90 unit PASS; Playwright 32/32 PASS (10 new); 0 secrets in log and database dump; E2E found and fixed: repeat counted for the limit | `bfaf37a`, `e46f20e`, owner `efc8a65` | see Next | — |

## M2 session of 2026-12-25 (Product Owner mission "2-hour autonomous backend")

Docker and VM checks were skipped on the Product Owner's instruction: every Testcontainers test (33 classes, including
`At107RightsListTest` and `OpenApiContractTest`, both updated) is **DEFERRED**, not passed. Instead, the change files and
the new SQL were applied to a temporary native PostgreSQL 18.1 cluster (no Docker), as `classguard_app`.

**Choices to confirm (not decided by the PO):**

| # | Choice | Basis |
|---|---|---|
| M2-C1 | Invitation links have the form `https://localhost:<port>/invitation#<token>`: the token after `#` never reaches a server log | SRS §6.2 names a "link" without a form |
| M2-C2 | `deviceCount` in the organization list is 0 until devices exist (M3) | SRS §6.2 |
| M2-C3 | Suspension and reactivation write `organization.suspended` / `organization.reactivated` into the organization log and the platform log, with the operator's reason | SRS §7.4 (same pattern as §7.5) |
| M2-C4 | A cancelled invitation is recorded as `user.invitation_cancelled` (PA-31 still open) | PA-31 |
| M2-C5 | PATCH `/api/v1/users/{id}` takes exactly one of `role` or `state`; `state` may also be `active` again; any role change also ends the user's sessions | FR-ORG-003, PA-33 open |
| M2-C6 | Common-password list is a starting list in `common-passwords.txt` (57 entries), also 1 repeated character and at most 128 characters | FR-ORG-002/3 |
| M2-C7 | In the normal build every "V" route answers 403 `verification_required` until the second factor exists; only the insecure-test build skips "V" | SRS §6.1, FR-IAM-002/4 |
| M2-C8 | An invitation for an address that already has a (disabled) account in the organization is accepted as 409 `already_exists`, and the invitation stays open | FR-ORG-002 |

| # | Blocker | Affects | What unblocks it |
|---|---|---|---|
| B-7 | Rights of the operator command for an account that is not completed are only "a proposal in ADR-005" (DATABASE_ARCHITECTURE §3, D-64); completion of the setup needs the second factor (FR-IAM-002) in the normal build | R-5 / FR-IAM-008 (first Platform Operator) | PO approval of the operator command's role and rights; part 10 acceptance (its files `roles.sql`, `pg_hba.conf`, `setup.sh`, `build.gradle.kts` carry uncommitted changes) |

### Mission 2 (2026-12-25, second autonomous session)

Docker and VM checks are again **DEFERRED** by PO instruction. M2-C1 to M2-C8 stay unconfirmed and unchanged.

**Choices to confirm:**

| # | Choice | Basis |
|---|---|---|
| M2-C9 | The reading record (`audit.read`) is stored in the organization log with details `hour_start`, `hour_end` (UTC clock hour) and `kind` = `list`. "Before the first content" means the same transaction, committed before the answer is sent. Uniqueness per hour is checked without and then under the organization's chain lock (no new table, no change file). | FR-AUD-003/4; K-20 (time range entered as the clock hour) |
| M2-C10 | The API shows only the fields of SRS §6.3. `details` stay hidden until PA-19 and the detail redaction are decided. Cursor = chain position. | SRS §6.3 |
| M2-C11 | In the storage state, the refused changes are: role change, re-activation, invitation, cancellation, acceptance, creation of an organization, suspension and reactivation. Only `state=disabled` passes. | FR-AUD-004/12; D-75 |

**Blockers found:**

| # | Blocker | Affects | What unblocks it |
|---|---|---|---|
| B-8 | Second factor: ADR-011 (time-based codes first) is `PROPOSED`. SRS §6.1 gives the answer of the second-factor step as `OPEN`. FR-IAM-002 says the kind is "chosen in Phase 03". The encryption key for the stored factor value is not specified. Nothing was built; `register_factor` and `verification_required` stay as they are. | FR-IAM-002 (4), FR-IAM-005 (3), FR-IAM-004/3, every "V" route, invitation completion, B-7 | PO approval of ADR-011, the §6.1 step answer and the key custody of the factor value |
| B-9 | Device enrollment: D-108 adds the enrollment → platform arrow only "when built"; D-110 defers enrollment → audit to "before M3", but FR-DEV-001/002 need audit records. No enrollment or device table exists. Nothing was built. | FR-DEV-001 to FR-DEV-008 | PO decision on D-108 (enrollment, device → platform) and D-110 |
| B-10 | FR-ORG-004/3 (foreign access attempts recorded): which log holds the record of an unknown identifier is `OPEN` (DATABASE_ARCHITECTURE). Today a foreign identifier gives 404 and no record. | FR-ORG-004/3 | PO decision on the log |
| B-7 | Unchanged; proposal written: `B7_OPERATOR_BOOTSTRAP_PROPOSAL.md` (nothing built) | — | as above |

**FR-AUD-003/3** (owners see Platform Operator actions concerning their organization) is met for the actions that exist (creation, suspension, reactivation stand in the organization log and are returned). Release stages (M5) do not exist yet, so the criterion is not counted as complete.

### Authentication mission (2026-12-25, after the M3 and M4 prompts)

Three mission prompts arrived in one session (M3 device management, M4 Linux agent, then authentication). The latest one
was carried out. For M3 and M4 only the audit was done: no device or agent code was written.

**Choices to confirm:**

| # | Choice | Basis |
|---|---|---|
| M2-C12 | The reset link has the form `https://localhost:<port>/password-reset#<token>` (like M2-C1) | FR-IAM-009/5 |
| M2-C13 | Completion of a reset in the normal program answers 403 `verification_required` and changes nothing until the second factor exists. A wrong code will answer 401 `code_refused` (new error code). | B-8; FR-IAM-002/4 |
| M2-C14 | Records `user.password_reset_started` and `user.password_reset_completed`; a refused completion (bad link) is not recorded | §7.4 "password reset (started, stopped, completed)" |
| M2-C15 | Own password change: a wrong current password gives 422 `currentPassword` and is not counted as a sign-in failure. Records `user.password_changed` / `operator.password_changed`: not named in §7.4, but they carry the listed "end of a known browser (with reason)". | SRS §6.1; §7.4 |
| M2-C16 | The own password change also ends the present session; the cookie is cleared | FR-IAM-004/3 "ends all sessions" |

**Blockers:**

| # | Blocker | Affects | What unblocks it |
|---|---|---|---|
| B-8 | Decision request written: `B8_SECOND_FACTOR_DECISION_REQUEST.md` (Q1 to Q10) | FR-IAM-002, -005, -006, -009/4, -008 completion | PO answers Q1 to Q10 |
| B-9 | **Correction:** D-108 is `APPROVED` ("device, enrollment, policy → `platform.api` when they are built"); mission 2 named it wrongly. Only D-110 (enrollment → audit, `DEFERRED`) remains. The console side of M3 (device list, details, revoke, retire, ownership, history, groups; SRS §6.3) is **not** blocked. | FR-DEV-001, FR-DEV-002 | PO decision on D-110 |
| B-11 | Linux agent (M4): ADR-002 is approved for the server only ("the agent part is judged again before M3"); ADR-007 (HTTPS polling) and ADR-008 (device key in TLS) are `PROPOSED`; ADR-009 leaves agent TLS to be "judged before M3". No agent code exists. | FR-AGENT-*, FR-DEV-002, FR-MON-001, FR-INV-001 to FR-INV-004 | PO approval of ADR-002 (agent), ADR-007, ADR-008, ADR-009 (agent TLS) |
| B-12 | FR-IAM-001/7: the limit of the counting table and its 503 need the value of D-68 (`OPEN`) | FR-IAM-001/7 | PO decision on D-68 |
| N-1 | SRS §11.2 N-1 (reset link versus 24-hour delay) is still open; it affects only FR-IAM-009/4, which also needs a factor reset (B-8) | FR-IAM-009/4 | PO decision with B-8 Q7 |

### M3 console mission (2026-12-25)

**Correction to the authentication report:** `NoSecondFactorBypassTest` was on the local exclusion list of Docker
classes, although it needs no Docker. It was therefore not run in that mission. It was run now (4 of 4 PASS), and
it is no longer excluded.

**Choices to confirm:**

| # | Choice | Basis |
|---|---|---|
| M3-C1 | `sort` takes `name` (default) or `lastSeen` (newest first, never connected last); SRS §6.3 names no values | FR-ADM-001/2 |
| M3-C2 | `connection=checking` is accepted but finds no device, because FR-MON-002/4 is not built | FR-MON-002/4 |
| M3-C3 | `stale` for a device that never connected counts from its creation | FR-MON-002 alternative flow |
| M3-C4 | A repeated retirement request answers the existing time and records nothing | FR-DEV-005 |
| M3-C5 | Revoking and retiring keep group memberships (history); `deviceCount` counts all members | FR-DEV-007 |
| M3-C6 | Audit codes `device.revoked`, `device.retirement_requested`, `device.retired`, `device.ownership_changed` (not named in §7.4), `group.created`, `group.changed`, `group.deleted`; history types `revoked`, `retirement_requested`, `retired`, `ownership_changed` | §7.4 |
| M3-C7 | Group names: 1 to 100 characters, no surrounding spaces, unique regardless of capital letters | FR-DEV-007 alternative flow |
| M3-C8 | `PATCH /devices/{id}` answers the device details; the members route also returns `changed` | SRS §6.3 |
| M3-C9 | No user "owner" of a device: SRS ownership is the ownership **type** (FR-DEV-006) | FR-DEV-006 |

**Blockers:**

| # | Blocker | Affects | What unblocks it |
|---|---|---|---|
| B-13 | **RESOLVED by D-148 (2026-12-25): the frontend is built.** Earlier: web console: D-78 says "the frontend starts only after a separate decision of the Product Owner"; ADR-003 (React, delivered by the server) is `PROPOSED`; no frontend exists in the repository | FR-ADM-001/3, /4, FR-ADM-002/3 (display part), FR-DEV-006/2, FR-DEV-007/2 (display part), every console page | PO decision that starts the frontend, and approval of ADR-003 |
| B-9 | Unchanged: devices are created only by enrollment (D-110); the application has no INSERT right on devices or credentials | FR-DEV-001 to FR-DEV-003, activation pending to active | PO decision on D-110 |
| B-11 | Unchanged: heartbeat, inventory, agent completion of retirement | FR-DEV-003, FR-DEV-004/1 (refusal of agent requests), FR-DEV-005/2, FR-MON-001, FR-MON-002/3, /4, FR-INV-* | PO approval of ADR-002 (agent), ADR-007, ADR-008, ADR-009 (agent TLS) |
| — | Automatic retirement after 30 days offline needs a job (ADR-013 `PROPOSED`) | FR-DEV-005/3 (that path) | Approval of ADR-013 |

### M3 console frontend mission (2026-12-25)

**Product Owner decisions entered:** D-148 starts the web console and approves ADR-003 (ends B-13). D-149 is the
permanent rule that backend and frontend are built together as one vertical slice.

**Choices to confirm:**

| # | Choice | Basis |
|---|---|---|
| FE-C1 | The server serves the built console from a directory named by `classguard.console.directory`. Gradle does not build Node, so the offline Java build stays as it is. Without the setting, the console routes answer 404 | ADR-003 "static files inside the server program" |
| FE-C2 | The console page routes (`/`, `/sign-in`, `/devices`, `/devices/{id}`, `/groups`, `/groups/{id}`, `/assets/{name}`) are open route entries. They are static files without data | FR-IAM-007 (data only through API routes) |
| FE-C3 | The device history shows the SRS fields (time, type, summary). The actor comes from the audit trail (`GET /api/v1/audit-events?target=`), shown only with `audit.read` | SRS §6.3 |
| FE-C4 | The group details page finds the group in the group list, because SRS §6.3 has no route for a single group. Members come from `GET /api/v1/devices?groupId=` | SRS §6.3 |
| FE-C5 | The connection filter does not offer "checking", because no device can be in that state yet (M3-C2) | FR-MON-002/4 |
| FE-C6 | No UI library and no data-fetching library: React, React Router, own small components | Solo effort, supply chain |
| FE-C7 | End-to-end checks use the insecure-test build on a test-marked scratch database. One operator account was inserted there (B-7); the organization and the users came through the real API. No device was inserted | D-110, B-7, SECURITY_ARCHITECTURE §2.2 |

**Decision request (not built):** the mission asks for "eligible user search" for ownership. In the SRS, ownership
is only the ownership **type**: corporate, BYOD, shared, kiosk; only corporate in the MVP (FR-DEV-006, PATCH with
`ownership` and `revision`). No requirement names a user as owner of a device. The console therefore shows and
changes the ownership type only. If a device should have a responsible user, that is a new requirement: a column,
a route change, a check that the user is in the same organization, and an audit action. It needs a Product Owner
decision first.

**Remaining blocks in the console:**
- Device details, history, ownership, revoke, retire, membership and paging could not run end to end, because no
  device exists (D-110). They are covered by unit tests.
- A real 403 `verification_required` cannot be shown end to end. The normal build cannot complete a sign-in (B-8),
  and the insecure-test build has no "V" check by design. It is covered by unit tests.
- `scripts/check.sh` is a Part 10 file with uncommitted changes, so it does not run the console tests yet. Add
  `npm ci && npm run typecheck && npm test` in `console/` to it when Part 10 is closed.

### Policy mission (2026-12-25)

**Product Owner decision entered:** D-150 (policy → audit, direct and in the same transaction).

**Built and verified end to end:** FR-POL-001 (draft, defined settings, publish, unchangeable versions, restore as a
new version, history with author, time and changes, 422 with the field, 409 for a second editor, archive only
without assignments) and the server part of FR-POL-002/1 (assignment to static groups with a preview of the devices
per system before confirmation, 409 without a published version). Record: `docs/implementation/POLICY_E2E.md`.

**Not built (blocked):** FR-POL-002/2 effective settings (D-152), FR-POL-002/3 reversal on the device, FR-POL-003,
FR-POL-004 (`GET /api/v1/policies/{id}/results`) and FR-POL-005: they need the agent (B-11) and devices (D-110).
The console shows delivery and results as "not available"; nothing is reported as delivered or applied.

**Choices to confirm:**

| # | Choice | Basis |
|---|---|---|
| POL-C1 | Changing the draft writes `policy.draft_changed`. SRS §7.4 names draft created, version published or restored, assignment changed and archived; the extra record follows "no unrecorded change" | FR-AUD-001 |
| POL-C2 | Publishing a draft equal to the current version is 409 `state_conflict` (field `unchanged`); an empty draft is 422 (field `settings`) | FR-POL-001/2 |
| POL-C3 | The preview counts pending and active devices of the chosen groups, once each | FR-POL-002/1 |
| POL-C4 | Assignments carry no revision while PA-36 is open: the change locks the policy row and the groups (FOR SHARE) and replaces the set | PA-36 |
| POL-C5 | The 409 answers name the reason in `field` (`still_assigned`, `no_published_version`, `unchanged`, `archived`) so the console can explain them | SRS §6.1 error form |
| POL-C6 | A policy name is unique among policies that are not archived, ignoring capitals; an archived name can be used again | FR-POL-001 |
| POL-C7 | The console finds the policies of a group through the policy list until D-151 is decided | D-151 |

**Decision requests:** D-151 (policies of a group on the server), D-152 (effective settings), D-153 ("eligible for
delivery"), D-154 (search and filter of the list). PA-36 stays open.

**Remaining checks:** Docker database tests (At107, At019, tenant isolation, OpenAPI contract) and the VM are
DEFERRED; At107 and the route/OpenAPI list were compared by hand against PostgreSQL and the route table. A real 403
`verification_required` cannot run end to end (B-8); unit tests cover it.

### Group and policy integrity mission (2026-12-25)

**Found:** SRS §6.3 and FR-DEV-007 already required the group side of the relationship: `policies` in the group
answer, `affectedPolicies`, and `confirm` with 409 before deleting a group with an assigned policy. It was not
built, because no policy existed when groups were built. Fixed in `a95a38b` and `b547d55` with the approved
interface pattern; no new module arrow. Details: `docs/implementation/GROUP_POLICY_INTEGRITY.md`.

**Not approved, still open:** D-151 (narrowed to the 409 code, the audit form and the cascade as a safety net;
`PROPOSED`), PA-36 (recommendation A: optional policy `revision` on the assignment PUT), D-152, D-153, D-154.

**Blocked:** membership with real devices and `affectedPolicies` on a real member change (D-110). **Deferred:**
Docker tests, VM.

### Enrollment and Linux agent readiness (2026-12-25)

Analysis only: `docs/implementation/ENROLLMENT_AND_AGENT_READINESS.md`. No device, token, credential, agent route or agent code was made. A trial
with the server's own Tomcat showed that ADR-008 works only with an own trust manager on the agent name (D-156).
**Open:** D-155 (enrollment → audit, rest of D-110), D-156, D-157, D-158, the agent part of ADR-002, ADR-016 to
ADR-021, PA-11, PA-16, PA-36, D-151 to D-154. **Next step:** the PO decides D-155 and D-156; then M4-0 (enrollment
tokens with their console page) can start. **Deferred:** Docker tests, VM.

### M4-0 enrollment token management (2026-12-25)

Built under D-155 (`CONDITIONALLY APPROVED`, M4-0 only): `docs/implementation/M4_0_ENROLLMENT_TOKENS.md`. D-156 is
recorded (§1.23) but nothing of it is built: there is no agent endpoint. **Not accepted** (Product Owner acceptance
pending). **Open:** D-157, D-158, D-159, D-160, D-161, PA-11, PA-16, ADR-016 to ADR-021, the agent part of ADR-002;
token retention after 30 days. **Blocked by D-110:** redemption, device registration, credentials, agent.
**Deferred:** Docker tests, VM.

### M4-0 closeout and M4-1 readiness (2026-12-26)

**Audit of M4-0** against D-155, D-156, SRS §6.3, §7.1 and the code: no discrepancy in token generation (256 bits,
`SecureRandom`), storage (SHA-256 only, table check), lifetime (24 h, table check), single use (no application right on
`used_at`/`device_id`), organization (session only; a client-sent `organizationId` is 400, now tested), the 200 limit
(organization row lock), audit (created/cancelled, never the value), 404 for foreign and unknown alike, console (memory
only), OpenAPI and route table. Known and recorded deviations: `agentAddress` not returned (D-161); foreign-access
attempts not recorded (B-10, FR-ORG-004/3); the general console limit of NFR-SEC-005 is not built for any route (D-159).

**Retention built:** `EnrollmentTokenRetention` in the retention program (end = `least(expires_at,
coalesce(cancelled_at, used_at, expires_at))`, strictly older than 30 days). The 30 days stay `PROPOSED` (SRS §7.2,
D-15); they are one constant.

**Decision requests:** D-110 (rest), D-159, D-160, D-161 with a dependency map: `M4_1_DECISION_REQUESTS.md`. Hard
blockers of M4-1: D-110, D-158, D-159, D-160, PA-11. **Deferred:** Docker tests (34 classes, including the new
`RetentionProgramTest` cases and `At107RightsListTest`), VM.

**Next-task selection after the closeout (2026-12-26).** Checked against the register and SRS §11: M4-1 is blocked
(D-110 rest, D-158, D-159, D-160, PA-11). FR-ADM-004 (operations view, also where FR-ORG-005 wants a failed retention
run shown) is blocked by PA-21 ("Before the operations view", open); the console also has no operator sign-in yet.
The general console limit of NFR-SEC-005 was not started: the mission keeps rate limits on enrollment routes behind
D-159. Retention of invitations, password resets and sessions (same SRS §7.1 column, same `PROPOSED` status) was not
extended without the PO: invitations also lack an end time for accepted and cancelled rows. **Recommendation:** the PO
confirms whether the §7.1 times are working values for all retention rows (as for tokens), and decides PA-21.
Done instead: `RetentionOnlyInTheRetentionProgramTest` (no server class uses a retention class; none is a Spring bean).

### M4-2 prerequisite gate: Linux endpoint agent (2026-12-26)

I checked the M4-2 mission ("first real Linux agent") against the register and the ADR table before writing any code.
**The gate failed and nothing was implemented.** M4-2 depends on M4-1, and M4-1 is not built: there is no `/agent`
route and no redemption, device registration or credential issuance. The gate result for M4-1 is recorded on
`feat/part2` (983d109).

These are the statuses on 2026-12-26.

- **Hard blockers inherited from M4-1:** D-110 (rest) is `OPEN`, D-158 (agent TLS name, agent part of ADR-009) is
  `OPEN`, D-159 and D-160 are `OPEN`, and PA-11 is still open.
- **Hard blockers of M4-2 itself:**
  - D-157 (ADR-007, heartbeat timing and backoff) is `OPEN`. The mission requires a periodic heartbeat.
  - The agent part of ADR-002 (Go) is not approved. D-83 covers the server only.
  - ADR-008 still shows `PROPOSED` in the ADR table, but D-156 approves it conditionally and states that it "does not
    authorize the Linux agent".
  - ADR-016 to ADR-021 are all `PROPOSED`. ADR-018 covers agent state and credential files, ADR-020 covers installation
    packages and ADR-021 covers the ban on free commands.
- **Also needed:** D-161 (`agentAddress`) is `OPEN`, so an installer has no approved server address to point at.

The mission says not to begin while decisions are OPEN or PROPOSED, and not to invent protocol details. No agent
endpoint contract exists yet (enroll, heartbeat, inventory), so nothing was built ahead of these decisions, including
Go scaffolding or unit tests against a mocked server. **Next:** the PO answers D-110 (rest), D-158, D-159, D-160 and
PA-11, which unblocks M4-1. After that, D-157, the agent part of ADR-002, ADR-018, ADR-020 and ADR-021 (and D-161 for
installation) are needed before M4-2 can start.

### M4-1 decision package, second pass (2026-12-26)

`M4_1_DECISION_REQUESTS.md` Part II (§7–§12): verification of §1–§5, new analyses of D-158 and PA-11, and a numbered
answer sheet (Q1–Q10). Corrections found: FR-AUD-004/1 limits are written for sign-in failures and the code counts only
`signin.*`, so enrollment refusals need an own budget decision (Q7); the per-address limit does not bound a distributed
flood; a shared NAT address can block enrollment for 15 minutes (Q4); the D-120 exception ends when the agent name is
reachable from the network (before M4-2); ADR-008's status line and COMMUNICATION_ARCHITECTURE §3 are stale. Hard
blockers to start M4-1: D-110 rest, D-158; needed before the endpoint: D-159, D-160, PA-11. No status changed.

### M4-1: device enrollment on the server (2026-12-26)

PO answer: "D-110 A, D-158 A, D-159 and D-160 approved; build M4-1" (register §1.24). Built `POST /agent/v1/enroll`
on a second TLS name with the device-key trust manager, pending device and 90-day credential, limits, refusal records
and the console slice. Record: `M4_1_DEVICE_ENROLLMENT.md`. Backend 509 non-Docker tests PASS; console 88 unit PASS;
Playwright 29/29 PASS on native PostgreSQL with real TLS device keys. **Deferred:** 34 Docker classes, VM. **Still
open:** PA-11 (its proposed rule is built), PA-16, D-157 (heartbeat, activation), D-161 (`agentAddress`); for M4-2 also
the agent part of ADR-002 and ADR-016 to ADR-021. M4-1 is not accepted.

### M4-1 prerequisite gate (2026-12-26)

The M4-1 mission ("real device enrollment") was checked against the register before any code. **Gate failed; nothing
implemented.** Register status: D-110 (rest) `OPEN`, D-158 `OPEN`, D-159 `OPEN`, D-160 `OPEN`, PA-11 open (`REVIEW
REQUIRED`, SRS §11.1), D-161 `OPEN` (not a blocker of the endpoint, blocks `agentAddress`). D-155 explicitly keeps
redemption, device registration and credential issuance closed. No recommendation in `M4_1_DECISION_REQUESTS.md` was
treated as approval. Independent work checked: device list and details pages, the `used` state and `usedAt` on the
token page already exist; a token → device link and key-fingerprint display have no data source until redemption
exists (and the token list fields of SRS §6.3 do not include `deviceId`), so they were not built ahead of the decision.
The general console limit is behind D-159. **Next:** PO answers to the four exact questions in
`M4_1_DECISION_REQUESTS.md` §1–§4 plus D-158 and PA-11.

### M4-1 real device enrollment (2026-12-26)

Built after the PO approved D-110 A, D-158, D-159, D-160 and PA-11 (register §1.25); details and evidence:
`M4_1_ENROLLMENT.md`. **Status: built and verified locally, not accepted.** The mission's acceptance needs "a real device";
there is no ClassGuard agent (M4-2 not approved), so every enrollment was made by a test client that holds its own P-256
key and proves it in TLS. That shows the server, database and console path end to end; it is **not** real-device
acceptance. Devices stay `pending` until heartbeats exist (D-157). D-161 stays `OPEN` (no `agentAddress`).
**Owner commits:** the owner committed parts of this work in progress as `b09b2b0` and `efc8a65`; they were kept as
they are (no amend). **Deviation:** one Testcontainers test (`OpenApiContractTest`) was run on Docker by mistake; it is
not counted as the deferred Docker validation. **Deferred:** Docker tests (37 classes), VM. **Next:** PO acceptance
review of M4-1; decisions D-157 (agent authentication, activation) and M4-2 (the agent) for a real-device run; D-161.


### Merge of feat/part2 into main (2026-12-26)

`main` held two independent M4-1 implementations: `feat/part1` (merged earlier: `DeviceEnrollmentService`,
`AgentRequestFilter`, `FailureLimit`, `platform.internal.tls`) and `feat/part2` (`EnrollmentRedemption`,
`AgentNameFilter`, `SlidingWindowLimit`, `DeviceKeys`). On the owner's choice **feat/part2 wins**: `server/`,
`console/` and `api/` are exactly `feat/part2`; the duplicate `feat/part1` classes and their tests were removed
(their 0018 is replaced, which matters only for databases that already applied it: none outside scratch clusters).
Docs of both sides are kept; register §1.24 (feat/part1 answer) and §1.25 (feat/part2 answer) differ on PA-11, which
stays open until the PO confirms. Known gaps from the read-only audit, still to fix: no restrictive insert rules in
0018, the agent route is OPEN (no ENROLLMENT route rule), a percent-encoded path reaches the agent controller on the
console name (cannot enroll), repeats are audited without a budget. Not accepted.

### M4-1: the two builds unified, §15 gaps closed (2026-12-26)

On `feat/m4-1-unified` (base `feat/part2`, as on `main`), against `M4_1_IMPLEMENTATION_PLAN.md` §15. Ported from
`feat/part1`: the `ENROLLMENT` route kind (the agent route needs a device key in the TLS connection, else 401 before any
work; a device key never reaches a console route, ADR-009), which also closes the percent-encoded path on the console
name; the own `ENROLLMENT_REFUSED` counter and `enrollment_refused` window columns. Closed: restrictive insert policies
in 0018 (device only `pending` and fresh, credential not ended); `lookup.device_fingerprint_taken` removed, only the
unique fingerprint (23505) refuses a key in use; a repeat writes no audit record (log line only, plan §7.4); the
300-per-minute console limit on every signed-in `/api` route (`ConsoleLimitFilter`). `TestDatabase` runs on native
PostgreSQL (`-Pclassguard.test.native-postgres=<bin>`, `support/NativeCluster`), which brought stale Docker-only tests
up to date (`MigrationProgramTest`, At019, `TenantIsolationTest`, `DeviceDirectoryTest`). Checks without Docker: server
731 tests, 0 failed, 3 skipped (need the container); console Vitest 90/90; Playwright 32/32, no token or key in the log.
Record: `M4_1_DEVICE_ENROLLMENT.md`. Decision statuses unchanged (PA-11 open); the suspended-organization refusal and
the repeat without record need PO confirmation. Not accepted.

### Time-zone independent lifetimes (2026-12-26)

Fix for the HIGH finding of the M4-1 audit: change file 0019 (structure version 19) writes the 90-day checks of known
browsers (0005, older than M4-1) as 2160 hours, so they no longer depend on the session time zone. Before: with the JVM
in `America/New_York`, sign-in gave 503 across a change of daylight saving time. Device credentials need no change in
the unified build (main): their end is computed in Java (`started_at` + 90 days), not stored, so the
`device_credential_lifetime` part of the first version of 0019 (written on `feat/part1`, where `expires_at` was stored)
was dropped when `main` was merged into `feat/part1`. `TimeZoneIndependentChecksTest` refuses any check with a day,
month or year interval; it runs on native PostgreSQL (`-Pclassguard.test.native-postgres`).

### M4-1 audit fixes (2026-12-26)

Taken over from the unfinished `fix/m4-1-audit` work: `AgentNameFilter` checks the raw and the decoded path, so
`/%61gent/…` or `/agent;x/…` never cross between the console and agent names; the agent route opens only on the agent
name and without a console session, and a request without a device key reaches enrollment and is recorded as
`key_not_proven` (plan §8, D-160); attempts refused by the address limit are counted in the platform window (D-160 Q7);
a full limit table answers 503 `overloaded`, not 429 (plan §6), with at most one table scan per second; the console
shows the `Retry-After` wait. Change file 0020 (structure version 20): the restrictive insert policies of 0018 also
require a start within 5 minutes of the database time (no backdated device, no already expired credential); a new
file, because 0018 is already applied. Checks without Docker: server 737 tests, 0 failed, 3 skipped (need the
container); console Vitest 91/91; Playwright 32/32 after migrating a database with rows from 18 to 20. Not accepted.

### M4-1 decisions entered; M4-2 decision sheet (2026-12-26)

PO answer "A bo'yicha qarorlar" entered as register §1.25: PA-11 `APPROVED` (repeat only with the same token and key
within 24 hours while the device is pending or active and its credential has not ended; a revoked device or ended
credential needs a new token and a new key), D-162 `APPROVED` (suspended organization refused), D-163 `APPROVED WITH
CONDITIONS` (a repeat has no own audit record; log without secrets; the rate limit applies), D-164 `ACCEPTED` for the
server side of M4-1 only (real Linux device and pending → active after M4-2; M4-1 is not a Linux agent). The two
entries of the M4-1 answer (old §1.24 and §1.25, differing on PA-11) are joined into one canonical §1.24. Entered in
SRS FR-DEV-002 (preconditions, alternative flow, criteria 6 to 8, AT-126) and §11.1, ACCEPTANCE_TESTS (AT-126),
BACKEND_ARCHITECTURE (B-ENROLL), the M4-1 records. Two tests added as evidence:
`EnrollmentRedemptionDatabaseTest.aRevokedDeviceOrAnEndedCredentialNeedsANewTokenAndANewKey` and
`EnrollmentRedemptionTest.aRepeatFromALimitedNetworkIsLimitedBeforeAnyWork`; full suite: 739 tests in 96 classes, 0 failed, 3 skipped (At193Experiments nv10, At193Nv6 nv6a and nv6b: need the container). No
production code changed. M4-2 not started; questions Q1 to Q11 in `M4_2_DECISION_REQUESTS.md`.

### Enrollment: limited attempts in memory, device times from the database clock (2026-12-26)

Two risks from the audit of `f6cf92a`. (1) Every attempt refused by the address limit was one database write on the
single platform window row, so a flood of 429s queued on that row and on the connection pool; now `LimitedAttempts`
gathers them in memory and writes one count per second (`AuditLog.count(…, number)`, one statement; kept in memory when
a write fails; the rest written on shutdown). (2) The insert policies of 0020 compare the start with the database
`now()`, but the server wrote its own clock, so a clock difference over 5 minutes refused every enrollment (shown: the
new test fails with SQLSTATE 42501 on the old code); `DeviceEnrollment` now stores the database time of the
transaction and logs a difference over one minute. Checks without Docker: server 745
tests on native PostgreSQL, 0 failed, 3 skipped (need the container). Not accepted.

### Classroom track C-1: branches and rooms (2026-12-26)

Brought into `main` from the parallel `feat/classroom` work (uncommitted there). Change file 0021 (structure version
21): `app.branch`, `app.room`, `app.room_device` with row-level security per organization; a device is in at most one
room; a branch with rooms cannot be deleted; deleting a room frees its devices. Server `DeviceRooms` with audit records
(`branch.*`, `room.*`), routes under `/api/v1/branches` and `/api/v1/rooms` (read with `device.read`, change with
`group.manage`), devices filtered by `roomId`; console pages Rooms and Room details; OpenAPI. Checks without Docker:
server 750 tests, 0 failed, 3 skipped (need the container), `DeviceRoomsDatabaseTest` 5/5; console type check, Vitest
99/99 (with `rooms.test.tsx`), build; Playwright 37/37 (with `rooms.spec.ts`: create, duplicate, rename, add and remove
a computer, read-only role, other organization, delete and audit) after migrating a database with rows to version 21.
No controller unit test (covered by the route and Playwright tests). Decision: D-165 (register §1.26). Not accepted.

### Windows agent answers W1 to W6 (2026-12-26)

Register §1.27: D-169 (C-5 in two steps: C-5a enroll, heartbeat, active, signed-in account; C-5b rules in browsers),
D-157 `APPROVED` with polling every 30 s and offline after 3 missed heartbeats, D-28 (Windows 10 22H2 and Windows 11,
64-bit x86; answers PA-12), D-170 (agent part of ADR-002: Go, `golang.org/x/sys/windows` allowed), D-171 (device key in
a DPAPI file, `keyProtection = "file"`), D-172 (Chrome, Edge, Firefox managed policies; other browsers stopped).
Entered in SRS (§1, FR-MON-001: 18 to 22 heartbeats in 10 minutes; FR-MON-002: offline after 90 to 110 s;
NFR-DEPLOY-003; PA-12), ADR table and records (ADR-002, ADR-007), `CLASSROOM_TRACK.md` (C-5a, C-5b, CT-1 to CT-4).
**Follow-up in code:** `device.internal.Connection.ONLINE_LIMIT` is still 180 s and the device page says 180 seconds;
to be changed to 90 s with its tests after the C-2 work of the parallel session is committed (no agent sends
heartbeats yet, so nothing shows a difference today). W7 to W13 open.

### Windows agent answers W7, W8, W11 (2026-12-26)

Register §1.28: D-173 (students sign in as standard users; the agent reports an administrator account, the console
shows it), D-174 (only the account name of the session now, latest value, no display name or history; refines D-166),
D-161 `APPROVED` A (`agentAddress` = the agent TLS name in the token answer; test authority certificate for the
installer until D-35). SRS §7.3 now lists the account name and the administrator flag as collected data; §6.3 names
`agentAddress`. C-5a (Windows agent first step) has every decision it needs; the end-to-end check needs a Windows
computer (W12). Open: W9 (room code), W10 (installer, signing), W12 (test computer), W13 (agent updates).

### Windows test computer W12 (2026-12-26)

Register §1.29, D-175: the C-5a end-to-end check runs on the Product Owner's own Windows computer on the local network;
development and unit tests stay on the Linux machine. Before that run the server needs DK-A (own user
`classguard-server`, systemd, no Docker or sudo rights) and a test certificate for its LAN name; the Product Owner runs
the `sudo` and Windows administrator steps. No VM. Open: W9, W10, W13.

### Windows agent answers W9, W10, W13: sheet complete (2026-12-26)

Register §1.30: D-176 (room enrollment code: one room, up to N uses, default 50, at most 500, within 7 days, each use
recorded, cancellable; an exception to D-155 for this kind of code only; SRS FR-DEV-001 alternative flow, criterion 4,
security), D-177 (signed MSI with silent mode; code-signing certificate before the pilot, test signature until then),
D-178 (no agent self-update in C-5; signed rule sets from the first agent version; self-update before the pilot ends).
Every question of `WINDOWS_AGENT_DECISION_REQUESTS.md` is answered. Nothing of the agent is built yet.

### Rooms: the three LOW points of the C-1 audit fixed (2026-12-26)

`DeviceRooms`: a parallel create or rename to one name gives 409 `already_exists` (23505 of the name index), not the
generic conflict; a device change locks the devices, then the rooms (target and every room a device leaves) in the
order of their identity, so parallel changes of the same device wait instead of failing and moves in opposite
directions cannot deadlock (no retry); a room that a device leaves gets a new revision and its own `room.changed`
record (`moved_to_other_room`, `to_room_id`); `deviceCount` leaves out revoked and retired devices (they stay in the
room). Four new database tests in `DeviceRoomsDatabaseTest`; all four fail on the old code. Checks without Docker on a
clean export of `4c6c7a7` with the change: server 762 tests, 0 failed, 3 skipped (need the container). Not accepted.

### C-5a server side: agent heartbeat (2026-12-26)

`POST /agent/v1/heartbeat` (D-157, D-169, D-173, D-174). Change file 0023: `lookup.device_credential(fingerprint)`
(organization and device of a not ended credential, DATABASE_ARCHITECTURE §3.4), columns `device.session_account`
(≤256, no control characters) and `session_account_admin`, UPDATE rights for the last contact, activation, versions and
the credential's first use. `DeviceHeartbeat`: the device only from the TLS key; refused (401) without key, unknown or
ended credential, older than 90 days, revoked or retired; 403 for a suspended organization; the database time is the
last contact; the first heartbeat makes a pending device active with `device.activated` and a history entry; account
signed in now kept as the latest value. Console: device page "Signed in now" with an administrator warning. OpenAPI,
route list, rights list, architecture boundary (second agent route). Not built: FR-DEV-003 counter comparison, tasks,
policy checksum (C-4, C-5b), a request limit on the heartbeat. Checks: full server suite 766 tests on native
PostgreSQL 18, one failure was the boundary test naming enrollment as the only agent route (updated, green); console
typecheck and device page tests 17/17. Not accepted.

### Website rules: two LOW points of the C-2 audit fixed (2026-12-26)

Code committed as `becc209` (by the owner, from this session's working tree). `DeviceRoomReach.lockExisting` locks the
rooms FOR UPDATE (was FOR SHARE): parallel first assignments of one room to different rule sets wait for each other and
the room ends in one set, instead of a 23505 answered as the generic 409 (`SiteRulesParallelDatabaseTest`, fails with
23505 on the old lock). `SiteEntries` refuses names with characters that IDNA2003 (`java.net.IDN`) and the browsers'
UTS-46 map differently (ß, ς, zero width joiner and non-joiner), so `faß.de` is no longer turned into `fass.de`.
The other C-2 points are taken by the session that built C-2: the moved-out set (`405aad9`), the draft audit details,
the record of a room deletion and the database bounds (change file 0024). Checks without Docker on a clean export of
`becc209`: server 767 tests, 0 failed, 3 skipped (need the container). Not accepted.

### C-5a agent: Go module and real run on Linux (2026-12-26)

`agent/` (D-170): devicekey (P-256, self-signed certificate, DPAPI machine scope on Windows, 0600 elsewhere), state
(`C:\ProgramData\ClassGuard` with SDDL SYSTEM only), client (TLS 1.2+, server name and authority checked, `-address`
for networks without DNS), beat (30 s ±10 %, backoff 5 s to 2 min, Retry-After), sysinfo (RtlGetVersion; console
session account by WTSQueryUserToken, Administrators also as deny-only group), winsvc (service, install, uninstall).
go vet Linux and Windows, go test green, Windows amd64 build. Real run: Linux agent against the insecure-test server
on native PostgreSQL (structure version 25): enroll → pending, heartbeats → active, `device.enrolled` and
`device.activated`, revoked → 401 with backoff, 0 token occurrences in the server log and agent files, 0 ERROR lines.
Windows test steps in `docs/product/WINDOWS_AGENT_TEST.md`; needs DK-A (own server user) first.

### Windows agent: data folder risks of the C-5a audit fixed (2026-12-26)

Found in the audit of the C-5a commits: (1) an existing `C:\ProgramData\ClassGuard` was used without a check, so a
student could make it before the installation, own it and read `device.key` (machine DPAPI opens for every local
user); (2) the folder was made for SYSTEM only by the administrator who runs `enroll`, who then could not write the key
(and `install` could not read `state.json`). Now package `state` refuses a link or junction, something that is not a
directory, and a folder whose owner or access list lets anyone other than SYSTEM or Administrators in
(`ErrUntrustedDir`); `enroll` and `install` open it to SYSTEM and Administrators and close it to SYSTEM only at the
end (D-171), the service closes it at every start before it writes its log. Elsewhere the same checks with the owner's
uid and 0700. Checks: go vet Linux and Windows, go test (new state tests; the Windows access-list test compiles but
needs a Windows computer), Windows amd64 build; real Linux agent against the insecure-test server: a link in place of
the folder is refused with nothing written, a 0777 folder of the same user is tightened to 0700, enroll and heartbeat
→ active. **Not run on Windows** (D-175 test steps updated). Not accepted.

### LAN test of the Windows agent: Linux side (2026-12-26)

PO answers (register §1.31): D-179 only an agent port on the LAN, D-180 database in the existing 5432 cluster. Code
(in bd8f64c by a parallel session's path commit, tests green): `classguard.agent.network-address`/`network-port`
(one IPv4 address, not wildcard or loopback, own port), an own Tomcat connector that knows only the agent TLS name,
`AgentNameFilter` refuses on that port everything but agent routes on the agent name (also with a console TLS name and
Host). Tests: ConfigurationValidatorTest, AgentNameFilterTest, AgentTlsNameTest (the network connector never shows the
console certificate). Scripts `database/lan-test/`: prepare-certificates (done: CA, database/console/agent
certificates for agent.classguard.lan and 192.168.88.241), install (root: user classguard-server, /opt and
/etc/classguard/server, cluster TLS certificate and hostssl lines, ufw, hardened systemd unit), prepare-database
(classguard_lan, roles, test mark, migration, test school). A local run of the server on the LAN address was stopped
by the session's safety check; the real run is the PO's step 2 to 4 in `WINDOWS_AGENT_TEST.md`.

### Identity map section 1: completion (2026-12-26)

PO answers D-181 (MFA = TOTP, B-8 decided), D-182 (notices only in the console), D-183 (unusual = new browser and
new network), D-184. Done as vertical slices, server and console:

- 0027-identity-completion.sql: session address/browser, second factor and recovery-code tables, pending sign-in
  step, user notices, sign-in networks.
- Sessions (D-184): own sessions list/end/end others, sign-in history, owner "sign out everywhere".
- Second factor (D-181): TOTP (RFC 6238, ±1 step, no replay), 10 Argon2id recovery codes, AES-GCM secret, pending
  step cookie `__Host-cg_signin_step` (5 min, 5 failures), verification "V" by TOTP only, new recovery codes (V),
  owner factor reset (user.manage + V, UserReach), real factor check in password reset. NoSecondFactorBypassTest:
  only SessionOpening writes `signin.succeeded`, only SecondFactorStep calls it.
- D-192 (peer request): correct password of a suspended organization → 403 `organization_suspended`.
- Unusual sign-in (D-183) → `access.unusual_sign_in` + notices to the user and active owners; notices also for
  password changed/reset, factor reset, recovery code used, sessions ended by an owner. `/api/v1/me/notices`.
- Console: second sign-in step (setup key, otpauth link, recovery codes shown once), `/sign-in?operator`,
  VerifyDialog (403 verification_required → code → automatic retry), notices bell.

Open / to report: the factor secret key is derived from the failure-key file (HMAC label), not a separate key file;
no QR image (no QR library offline: setup key and otpauth link instead); FR-IAM-009/4 delayed second reset (24 h)
is not built: a password reset within 7 days of an owner factor reset is refused (FactorNotAvailable) instead.

### Device map 5.12 to 5.14: hardware and system inventory (2026-12-26)

FR-INV-001 as a vertical slice. Change file 0031 `app.device_inventory` (current state only, row rules, column
rights). `PUT /agent/v1/inventory` (device key in TLS like the heartbeat; active and not a suspected copy, else 409
`device_not_active`; facts of SRS §7.3 only, strict reader refuses others; `unchanged` without stored inventory → 409
`inventory_needed`; a device clock more than 10 min ahead is refused). A change (not the free space) writes history
`inventory_changed`, the first report `inventory_received`; no audit record (SRS §7.4). `GET
/api/v1/devices/{id}/inventory` (`device.read`, room reach). Console: "Hardware and system" card on the device page
(unknown values with their reason, collection time by the computer clock, last confirmation). Agent: package
`inventory` (45 s after start, then every 24 h ±10 %, full facts only when changed, else `unchanged`; 5 min retry
while not active), `sysinfo.CollectInventory` (Linux: /sys/class/dmi, /proc, statfs, os-release; Windows: SMBIOS
type 1 by GetSystemFirmwareTable, registry, GlobalMemoryStatusEx, GetDiskFreeSpaceEx; placeholders such as "To be
filled by O.E.M." become unknown). **Not built:** installed software (AC-07.2), health (FR-INV-002), missing updates
(FR-INV-004), collection on request (needs tasks, FR-AGENT-006). Windows collection compiled and vetted, not run on
Windows.

### C-7a room enrollment codes (2026-12-26)

D-176 as a vertical slice: change file 0032, room codes service and routes (scope-limited), `roomCode` in
`POST /agent/v1/enroll` placing the device in the room, agent `enroll -room-code`, console "Installation codes" on the
room page. Checks: server RoomEnrollmentCodesDatabaseTest 5/5, RoomCodeSecretsTest 3/3, enrollment tests green; Go
tests and vet (Linux, Windows); Vitest roomCodes 5/5 and the room pages. Details: `CLASSROOM_TRACK.md` (C-7a).
Not accepted; not run on Windows.

### Map section 7: policy levels, priority, conflicts and compliance (2026-12-26)

PO answers D-196 to D-199 (register §1.36). Already there before: creation, editing, archive, versions and restore
(7.1 to 7.3, 7.13, 7.14), room and group assignment (7.4, 7.7), signed delivery with ETag (7.15, 7.17), applied
checksum reported by the agent (7.16), the agent's offline store (7.18). Built now as a vertical slice: change file
0033 (organization, branch, group with unique priority 1 to 100, computer exception; row rules, column rights),
`RuleLevels` (assign with scope D-186, set locked FOR SHARE so archive waits, records on the set that starts and
the one that ends, resolution nearest first with the reason of each level), `EffectiveRules` from the resolution
(`source` in the signed content; an exception drops lessons; a computer in no room now gets organization and group
rules), archive refused while any level holds the set, group and branch deletion end their assignment with a
record, compliance (`GET /api/v1/site-rule-compliance`, pending and active computers, per state, filter by branch
or room). Routes: `GET /api/v1/site-rule-levels`, `PUT .../site-rule-levels/organization` and `/groups/{id}/site-rules`
(whole organization), `PUT /branches/{id}/site-rules`, `PUT /devices/{id}/site-rules`. Console: "Rule levels" and
"Compliance" pages, "Rules come from" with the explanation and the computer exception on the device page, "Also
used on" on the rule set page. Agent unchanged (reads `outsideLessons` and `lessons` as before).
Checks: RuleLevelsDatabaseTest 9/9, policy tests, TenantIsolation, At107 (own lines), RouteRules, OpenApiContract
green; Vitest ruleLevels 6/6 and effectiveRules 9/9; console type check and build. Most of it was committed by the
owner in 4732e72. Not accepted. Open: 7.17 the key is one server key (no rotation yet).


### Web filtering (map 8): ready-made lists (2026-12-26)

POL-01 templates for website rule sets: `SiteTemplates` (social networks, messengers, games, video, gambling, adult
content; the large well-known domains, a starting point, not category filtering), `GET /api/v1/site-rule-templates`
(`policy.read`), `template` on `POST /api/v1/site-rules` (draft starts with the domains, mode block only; audit
`siterules.created` names the template). Console: "Start from" on the Website rules page. Checks: SiteTemplatesTest
(every domain already normalized, none covered by another), SiteRulesDatabaseTest, Vitest siteRules 12/12.

Status of map 8 after this: 8.1 to 8.5 built (C-2), 8.7 to 8.10 as ready-made lists (this), 8.11 (C-3 timetables),
8.12 (0033 levels: organization, branch, group, device), 8.16 (signed rules, `policyChanged`, C-4 to C-6). Open for the
Product Owner: 8.6 category filtering with a data supplier (WEB-04, R2), 8.13 DNS filtering (D-172 chose browser
policies), 8.14 and 8.15 blocked-site events and reports (WEB-06, R2; browsers do not tell the agent which address they
blocked, and D-166 keeps browsing private).

### Application map 9: installed software and unwanted software (2026-12-26)

A-1, FR-INV-001 AC-07.2 (map 9.1, 9.5): change file 0035 `app.device_software` (current list only) and
`device_inventory.software_count`; optional `software` in `PUT /agent/v1/inventory` replaces the list (absent keeps
it; at most 3000; name and version unique); history `software_received`, then `software_changed` naming installs,
version changes and removals (500 characters, rest counted); `GET /api/v1/devices/{id}/software` (`device.read`, room
reach, `search`). Agent: Windows "Apps and features" registry lists of the computer (64 and 32 bit; system
components, updates and child entries left out; per-user lists of the loaded user hives), Linux dpkg status; sent with the
inventory. Console: "Installed software" on the device page with a search.

A-2, APP-01 (map 9.3, 9.4, 9.6 as detection): change file 0037 `app.unwanted_software` (name contains, case
ignored; at most 200); `GET /api/v1/unwanted-software` and `/findings` (`device.read`, reached computers, retired left
out), `POST` and `DELETE` (`policy.manage`, whole organization, audited `software.unwanted_added` and `_removed`).
Console: "Unwanted software" page under Protection. Nothing is blocked or removed.

Not built (Product Owner): 9.2 to 9.4 as blocking or allow-only (APP-02, APP-03, R2; D-168 did not choose it),
9.7 to 9.12 deployment, updates, removal, package repository and install history (SWD-01 to SWD-04, R2; D-18 open).
The Windows collection is compiled and vetted, not run on Windows.

### Map 4.12: employee directory and work details (2026-12-26)

PO answers §1.35 (D-193 to D-195). Map 4.1 to 4.11 were built before (users, invitations, scope, bulk import,
activity, profile). Step 1 (in 4732e72): `GET /api/v1/directory` for every console session of an organization: the
active people of the whole organization with role, department and scope, name-ordered pages, filters search,
department, branch; console page `/directory` ("Directory" in the Account navigation). Step 2: change file 0034
(`job_title`, `work_phone` on `user_account`, column rights), `GET/PUT /api/v1/me/details` (own) and
`GET/PUT /api/v1/users/{id}/details` (user.manage within reach, with revision, record `user.details_changed`);
the directory shows and searches them; the Profile page and the Manage dialog of the Users page edit them. Checks:
EmployeeDirectoryDatabaseTest, WorkDetailsTest, DirectoryControllerTest, WorkDetailsControllerTest, route, contract
and migration tests green; full server suite 864 tests, 6 failures that also fail on HEAD (At019, At107 functions,
TimeZoneIndependentChecks for 0032, AccessScope ×2, SessionLifecycle); console 184/185 (audit test fails on HEAD
too). Not accepted.

### Device map 5.19 and 5.20: copied devices and earlier records (FR-DEV-003, 2026-12-26)

Change file 0038: `heartbeat_counter`, `heartbeat_start_id` on `app.device`, column right on `suspected_copy`. The
agent keeps a counter in its data directory (`state.Counter`, blocks of 1000 per write, so it rises across restarts)
and sends `counter` and `startId` (new per start) with every heartbeat. A counter that does not rise above the
stored highest marks the device as a suspected copy once (history `suspected_copy`, audit `device.suspected_copy`);
the heartbeat stays accepted, `policyChanged` is never true and `GET /agent/v1/rules` answers 409 `suspected_copy`
(the "quarantine": no new rules, no tasks; only revocation ends it, as FR-DEV-003 says). Without a counter (older
agent) nothing is compared. Possible earlier record (5.19, AC 1): computed on read from inventory (same manufacturer,
model and serial number, older device, in the reader's reach); the device page shows it as a hint, and the
suspected-copy alert now says what is withheld and what to do. **Not built:** the replaced-key signal (main flow 3)
waits for credential renewal. Tests: heartbeat, inventory and effective-rules database tests, state counter tests,
console device page tests. Not run on Windows.

### Map section 10: monitoring and telemetry (D-205 to D-208, 2026-12-26)

PO answers §1.38. Change file 0036: `app.device_metric` (5-minute samples, 7 days) and `app.device_metric_hour`
(hourly sums, counts and highs, 90 days), forced row rules, a sample is never changed. `PUT /agent/v1/metrics`
(device key; active and not a suspected copy; 429 with Retry-After under 4 minutes); the device's old rows go in the
same transaction. Health (D-207) is computed on read: disk free <10 % / <5 %, memory or processor >90 % in the last
three samples, rules cannot be applied, agent started 3+ times in 24 h, online without metrics for 15 minutes,
offline over 24 hours. `GET /api/v1/devices/{id}/metrics?range=24h|7d|90d` and `GET /api/v1/monitoring` (device.read,
scope D-186). Agent: package `metrics` (processor read every 30 s, sample every 5 min ±10 %), `sysinfo.ReadCounters`
for Linux (/proc, statfs) and Windows (GetSystemTimes, GlobalMemoryStatusEx, GetDiskFreeSpaceEx, GetIfEntry2Ex,
GetTickCount64). Console: Monitoring page (counts, computers with problems first, branch and room filter) and the
"Health and performance" section on the device page with line charts (crosshair tooltip, legend for two series,
table view, palette slots 1 and 2 light and dark). Checks: DeviceMetricsDatabaseTest 5/5, route and OpenAPI contract
tests, agent `go test`/`go vet` for Linux and Windows, Windows build, console tsc, build and 5 new tests.
EnrollmentBoundaryTest fails on the uncommitted device task routes of map section 11 (not this work). Charts were
not looked at in a browser; not run on Windows. Not accepted.

### Map section 12: device alerts in the console (2026-12-26)

MON-03 and NOT-01 (console part). Change file 0040: `app.device_alert` (open and closed, one open per device and
kind, closed kept 90 days), `app.alert_setting` (kinds the organization does not raise), `app.user_alert_preference`
(kinds a user does not count as new), job row `alert_check`. `DeviceAlerts`: the job runs every minute on its own
thread (ADR-013 lock in `app.job`, organizations from `lookup.organization_list`, application account and row rules
per organization); kinds are the D-202 health rules (`DeviceMetrics.healthOfAll`: offline over 24 h, no metrics while
online, agent restarts, rules failing, disk low, processor or memory high) and suspected copies; an opened alert writes
the device history; no offline or no-metrics alert in the first 10 minutes after a server start. Routes:
`GET /api/v1/alerts?state=open|closed` (with `fresh`), `POST /api/v1/alerts/{id}/acknowledge` (`device.manage`,
audited), `GET/PUT /api/v1/alert-settings` (`policy.manage` + whole organization, audited),
`GET/PUT /api/v1/me/alert-preferences`. Console: "Alerts" page (open, history, acknowledge, organization kinds, own
kinds) and a count in the header. Checks: DeviceAlertsDatabaseTest 3/3, RouteRulesTest, OpenApiContractTest, Vitest
alerts 2/2; At019 and At107 fail only on tables and the view of other sessions.

Map 12 status: 12.1, 12.2, 12.3, 12.5, 12.6, 12.8, 12.9 built for device alerts; 12.4 security as suspected copies
(sign-in security stays in the security notices of D-182). The thresholds are those of D-202, not configurable yet.

**12.7 e-mail and 12.10 escalation (D-225, D-226, 2026-12-26).** Change file 0046: `app.email_setting` (SMTP server
of an organization, TLS only, password encrypted), `app.email_message` (queued, sent, failed; five attempts; 30 days),
`user_alert_preference.email`, `alert_setting.escalate_after_minutes`, `device_alert.escalated_at`. `SmtpClient`
(JDK only, STARTTLS or TLS, certificate and name checked, AUTH PLAIN, no local addresses, fixed failure reasons),
`MailPasswordCipher`, `AlertMail` (settings, test e-mail, history, delivery in the alert job). `DeviceAlerts.check`
queues one e-mail per user and escalates; notices go through the new `platform.api.UserNotices` into the console
notices. Routes `GET/PUT /api/v1/email-settings`, `POST /api/v1/email-settings/test`, `GET /api/v1/email-messages`;
alert settings and preferences got `escalateAfterMinutes`, `email`, `emailAvailable`, alerts `escalatedAt`. Console:
"Escalated" badge, escalation delay, own e-mail choice, "E-mail server" card with test and recent e-mails; the bell is
now "Notifications" and describes escalations. Checks: DeviceAlertsDatabaseTest 4/4, SmtpClientTest 5/5 (local TLS
test server), architecture, contract and route tests, Vitest alerts 3/3 and notices 2/2. Not sent through a real
SMTP provider. Open: the `email_alerts` feature flag of map 18.11 (another session) is to be honoured by delivery once
its `ServiceState` exists. Not accepted.

### Map section 11: remote device management (D-200 to D-204, 2026-12-26)

Typed device tasks, not free commands (SRS §4.3, AC-12.6 stay). Change file 0039: `app.device_task` (kinds lock,
restart, shutdown, sign_out, diagnose, command; one catalog name for command; waiting → delivered → succeeded or
failed, or cancelled; expires 15 minutes after creation; output only for diagnose and command, at most 16000
characters). `DeviceTasks`: `POST /api/v1/devices/{id}/tasks` and `POST /api/v1/rooms/{id}/tasks` (device.manage
+ V; a room takes only the power and session actions, up to 200 active computers, inactive ones and copies skipped),
`GET /api/v1/devices/{id}/tasks` (device.read, last 50 and the catalog), `POST /api/v1/device-tasks/{id}/cancel`
(only while waiting); agent routes `GET /agent/v1/tasks` and `POST /agent/v1/tasks/{id}/result` with the device key.
Each task and cancellation is audited. Agent: package `tasks` fetches every 20 s and runs each identity once (journal
`tasks.json` in the data directory, written before the run; an interrupted task is reported, never run again). It
uses fixed programs only: Windows WTSDisconnectSession / WTSLogoffSession on the console session and
`shutdown.exe /t 60 /c`; Linux `loginctl` and `shutdown +1`. Diagnostics are read-only checks in Go (interfaces, DNS
and TCP to the server, disks). Catalog: network_config, route_table, server_connection, disk_space,
running_services, flush_dns. Console: "Remote actions" on the device page (confirmation, history, output as plain
text, cancel) and "Remote actions for the whole room" on the room page.

Checks: DeviceTasksDatabaseTest 4/4, DeviceTasksTest 2/2, DeviceTaskControllerTest 4/4, RouteRulesTest,
OpenApiContractTest, MigrationProgramTest, TenantIsolationTest; At019 and At107 fail only on other sessions' tables.
Agent `go test`/`go vet` for Linux and Windows, Windows build. Console: tsc and all 208 tests. Not run on a real
Windows computer: lock, sign out and the shutdown warning still need a check on a classroom computer. Tasks are not
signed (they arrive over the device-key TLS connection); open for the Product Owner. Not built, as decided: 11.5
remote configuration (D-204), screen viewing, assistance and remote desktop (D-166), file transfer (R2). Not accepted.

### Map section 15, reports (2026-12-26)

Seven reports in the modules behind one platform interface `ReportSource`: devices (15.1), organization overview
(15.2) and applications with unwanted software found (15.6) need device.read and follow the room scope (D-186);
compliance (15.5) and web filtering (15.7) need policy.read; user activity of console users (15.3) and security
events (15.4) need audit.read, cover a period (default 30 days, at most 366) and count as a reading of the audit log.
15.9: CSV export with data.export (formula-like values stay text), audited as `report.exported`. 15.8: daily or weekly
schedules for users of the whole organization (change file 0041, job `report_schedule` every 15 minutes, runs kept
90 days, at most 50 schedules; created and removed audited); nothing is e-mailed (D-182). Console: Reports page with
tables, a period, export, schedules and built runs. Web filtering shows rule sets and coverage only: browsing is not
recorded (D-166, D-172), so there is no visited-sites report. D-168 did not choose reports; built on the map request.

Checks: ReportsDatabaseTest 4/4, RouteRulesTest, OpenApiContractTest, MigrationProgramTest, TenantIsolationTest,
ArchitectureTest; console reports 2/2. At019 and At107 fail only on other sessions' tables and view. Not accepted.

Added later (2026-12-26): each report has a print view for "save as PDF" (as for the dashboard, D-212), period presets
(7, 30, 90 days), a row filter with row counts per section. Console reports 3/3, tsc, build; full console suite 225/226
in a clean copy (the one failure, groups, passes alone: machine load).

### Map section 14: dashboard and analytics (D-209 to D-212, 2026-12-26)

PO answers §1.39. Change file 0042: `app.organization_daily_statistic` (one line per organization and day, 365 days)
and `app.user_dashboard` (chosen widgets), job `dashboard_snapshot` (hourly, replaces the line of the day, removes
old lines). Device module: `FleetStatistics` (device.api) with `DeviceFleetStatistics` (devices by state, system,
ownership, agent version; structure; online/offline; security: suspected copies, key protection, open alerts,
revoked; applications: top programs, unwanted software), counting only reached devices for a limited reader (D-186).
Policy module: `Dashboard` adds rules compliance (overload `EffectiveRules.compliance(session, organization,
filter)`) and web filtering from the settings only (D-210). Routes (any console session, each section by
permission): `GET /api/v1/dashboard`, `/dashboard/history?days=30|90|365`, `/dashboard/export?report=` (CSV with
BOM, formula-safe, audit `dashboard.exported`), `GET/PUT /api/v1/me/dashboard-widgets`. Console: Dashboard page is
the start page (`/` and after sign-in), widgets with tiles and bars, history line charts (legend, crosshair, table
view, light and dark checked in a screenshot), Customize (on/off and order), CSV per widget, print view for PDF.
Checks: DashboardDatabaseTest 4/4, route rules; console 218/218, tsc, build. OpenAPI contract and At107 failed only
on other sessions' uncommitted work at the time. Not accepted.

### Map section 13: audit and security (2026-12-26)

- 13.1 to 13.6: sign-in, user, enrollment, revocation, rule and administrator actions were already recorded. New:
  `access.refused` when a signed-in user hits a route without the permission or the scope (403 unchanged; one
  record per user, route and reason in each hour).
- 13.7: `GET /api/v1/security-events` (audit.read) gives counts of 15 security actions over 1 to 90 days and the
  newest 25. The console has a Security events page.
- 13.8, 13.9: audit page filters, and `GET /api/v1/audit-export` (data.export and audit.read). It is a CSV with a
  BOM and formula-safe cells, at most 100,000 records (422 `export_too_large`). `audit.exported` is recorded before
  the file is sent.
- FR-AUD-002, jobs `audit_anchor` and `audit_check` (change file 0043):
  - hourly, chain values go to `classguard.audit.anchor-directory` (outside the database);
  - daily, every chain is checked: values computed again, links, gaps, the state, the outside values, the retention
    start. The result is `audit.chain_checked` in the platform log.
  - Owners see and copy their chain value (`GET /api/v1/audit-chain`).
  - Operators see the last check with warnings (`GET /api/v1/platform/audit-check`, Organizations page).
  - The console frame now lets operators in, which was a bug: they never reached their own pages.
- 13.10: the retention program removes audit records older than one year. It writes `audit.records_removed` (last
  position and value) first, so the rest stays verifiable (change file 0044: DELETE only for the retention account).
  Empty month parts stay (K-19).
- 13.14, FR-AGENT-004:
  - `POST /agent/v1/credential` with the old key and the new key's proof; `/credential/confirm`, or a heartbeat with
    the new key, ends the old credential.
  - The agent renews after 30 days and keeps the earlier key 7 days.
  - Alternative flow (9c46aec): after a 401 the agent tries the earlier key once, then both keys in turn at most
    once per hour; when the server accepts the earlier key, it becomes the device key and a renewal starts at once.
- 13.11 (encryption at rest): disk encryption by the host (SECURITY_ARCHITECTURE §10); second-factor secrets are
  encrypted (`FactorCipher`); tokens and sessions are stored only as hashes. Nothing new built.
- 13.12 (secure transport): TLS 1.3 and 1.2 only on both names, HSTS, device keys in mutual TLS. Nothing new built.
- 13.13 (secret management): secrets only in files with a checked owner and mode (`SecretFilePolicy`), never in a
  setting value or a log line. Nothing new built.
- 13.15 (security incident management), minimal version chosen by the PO on 2026-12-26 (6695198, b7b92fe, change file
  0047): an incident has a title, description, severity (low, medium, high) and state (open, investigating, closed;
  closed can be opened again). It can be opened from a security event; that event's action and time are copied, so
  retention can still remove the audit record. Notes can only be added. `audit.read` (whole organization) for
  everything; `incident.opened`, `incident.changed` and `incident.note_added` are recorded in the same transaction;
  changes check the revision. Console: Security incidents page and detail page, "Open incident" on Security events.
  Checks: SecurityIncidentsDatabaseTest 7/7, MigrationProgramTest 8/8 (CHANGE_SETS 48), RouteRulesTest, At107,
  OpenApiContractTest 4/4, architecture; console 233/233 (`--maxWorkers=4`), tsc, build. At019 and TenantIsolation
  were already failing at HEAD (older table list, inquiry seed). Not accepted.

Checks: AuditSecurityDatabaseTest, AuditChainDatabaseTest, RetentionProgramTest (with a real run),
DeviceCredentialRenewalDatabaseTest, route rules, architecture; console security and audit tests; agent go test and
vet (Linux, Windows). Not accepted.

### Map section 16: backup and recovery (D-213 to D-217, 2026-12-26)

New Go program `backup/` (`classguard-backup`). It runs on the host under the system user `classguard-backup`
through the replication role `classguard_backup` (roles.sql, pg_hba `hostssl replication`); the database container
gets only `max_slot_wal_keep_size=20GB`.
- `stream` (service): pg_receivewal through the slot; complete segments, history files and the unfinished segment
  every 30 s go to the backup folder (D-22).
- `daily` (02:00): pg_basebackup, pg_verifybackup, 30-day retention (D-215), verification of every checksum and of the
  log chain, timelines included.
- `config` (03:30, as root): encrypted tar of `/etc/classguard` (16.8).
- `restore` (refuses on a missing or damaged file, D-31 A; recovers to the newest point through `wal-fetch`),
  `restore-test`, `decrypt`, `keygen`.

Every file in the folder is encrypted with an age public key and has a `.sha256` beside it (D-214). The folder must
exist (a disk or a NAS share, D-213). `database/backup/after-restore.sql` ends every session, open invitation,
enrollment token, room code, password reset, setup link and known browser (D-217). Server: `GET
/api/v1/platform/backup` (service.view) reads `classguard.backup.state-file` and gives 12 kinds of warning. Console:
a "Backup" page and a "Platform" menu for the operator (Organizations, Backup). Install: `install-backup.sh`,
5 systemd units. Runbook: `docs/operations/BACKUP_AND_RESTORE.md`.

Checks: an end-to-end test on a real PostgreSQL 18 cluster ran base backup, stream, verification, configuration
backup, decrypt, restore test and refusal (`CLASSGUARD_BACKUP_PGBIN=/usr/lib/postgresql/18/bin go test ./...`). The
restore reached a row written only in the unfinished segment. A missing or damaged segment is refused. Retention and
chain unit tests pass. Server: full suite 918 tests, 6 failures, all already on HEAD; BackupStateTest 3/3,
AfterRestoreSqlTest 1/1 on the real structure, At107 roles, RouteRules, OpenAPI, ConsoleFiles. Console: tsc and 222
tests. Not run: `install-backup.sh` and the systemd units (they need root), a restore of the Docker database volume
with real data, and a NAS. The owner's WIP commit f9f1d16 holds the second step. Not accepted.

### Map section 21: QA, testing and release engineering (2026-12-27)

- 21.14 CI/CD: `.github/workflows/ci.yml` (server build with every test, the Testcontainers ones included, so 21.2 and
  21.7 run on GitHub's Docker; console tsc, vitest, build, npm audit; Go vet and test of agent, backup and qa, Windows
  build of the agent; `scripts/check.sh --scans`). 21.15: `release.yml` on tags `vX.Y.Z`, all checks, then a draft
  release with SHA256SUMS. The first GitHub runs were not looked at from here (no `gh`): check the Actions tab.
- QA stack `scripts/qa/stack.sh` (ports 8473, 55470, seeded accounts); tools in `qa/` (README there).
- 21.11 load test `qa/load`: 2,000 simulated agents, heartbeat every 30 s, 3 min: 12,005 heartbeats, 0 errors,
  p95 13.9 ms; 2,000 enrollments, p95 21.8 ms. Found and fixed three defects: every enrollment 500 (advisory lock
  refused by SqlTextCheck, 3a77f3a); the storage state started by a pool waiting on itself and never ended, so every
  sign-in got 503 until a restart (1abf091); the agent gave up on enrollment 429 when a room enrolls at once behind
  one address (ce10927).
- 21.12 penetration test `qa/pentest`: 60 automated attacks, 0 got through.
- 21.13 disaster recovery drill `scripts/qa/dr-drill.sh`: hard crash with the data folder lost, restore with the
  offline key: RPO 0 (106 of 106 confirmed writes back), RTO 12 s, old session ended, 2,200 devices back.
- Not done: the QA stack and the Playwright E2E (21.5) in CI (needs PostgreSQL 18 on the runner); an outside
  (human) penetration test. Not accepted.
- Repeated on HEAD c220b8a (with D-233, the agent request limit per device): 500 devices with 16 enrollments at once,
  all 500 enrolled (54 answers 429 waited out with Retry-After, so enrollment took minutes), 1,506 heartbeats with
  0 errors, p95 23 ms; penetration test 60 attacks, 0 got through.

### Map 20.16: console in Uzbek, Russian and English (2026-12-27)

`console/src/i18n`: `t('English text', vars)` with the English text as key, `L()` for texts in constants, `tc(context,
text)` for words with two meanings; Uzbek (Latin) and Russian per console part in `i18n/dict/*.ts`, Russian plural
forms by `count`. Language: the user's choice (switcher in the header and on the sign-in page, kept in localStorage,
page reloads), otherwise the browser's language, otherwise Uzbek; dates follow it; `<html lang>` is set. Every page,
the menu, shared components and the server error messages (`describeError`) are translated. `i18n.test.ts` fails when
a text has no uz or ru entry or a placeholder differs. Not yet: OrganizationsPage, AccountLinkPages and the
subscription components (another session is still changing them), texts the server sends, agent messages. The
translations were written without a native-speaker review. Checks: console 36 files, 254 tests, tsc. Not accepted.

### Map 20.14 and 20.15: responsive layout and accessibility checks (2026-12-27)

- 20.15: `console/src/test/accessibility.ts` runs after every console unit test (setup.ts): each control and link has a
  name, images have alt text, ids are unique, labels and aria references point to real elements, one h1 per page, no
  skipped heading levels. It found the error pages (not found, not permitted, load failed) without a page heading:
  `<ErrorState page>` now renders the title as h1. `console/layout/contrast.spec.ts` measures text contrast (1.4.3)
  on 13 pages in light and dark and checks that Tab marks the focused control (2.4.7); it found the menu section
  headings (3.5:1) and the warning/info badges (3.3 and 4.2:1) too pale in light, now fixed (in the owner's snapshot
  15e4d46). Not covered: screen reader runs, keyboard order inside dialogs.
- 20.14: `console/layout/` plus `playwright.layout.config.ts`. The built console runs in Chromium with answers faked
  in the browser (no server), across 23 pages at 360/768/1280 px in uz/ru/en; it fails when a page scrolls sideways,
  and it also opens and closes the phone menu. It found the dashboard print button, the profile session button and the
  audit filter buttons too wide in Uzbek and Russian: button labels now wrap below the sm width, and card headers
  and those button rows wrap (in the owner's snapshot e6a3f16). Result: 15/15 tests. Pages are measured in their
  empty state only.
- Checks: console 40 files, 274 tests, tsc on HEAD (72c8488). Not accepted.
### Map section 19: integration and API (D-227 to D-231, 2026-12-27)

- 19.1 to 19.3, 19.9 (93b1ead): read-only API tokens for other programs (`cg_…`, at most 1 year, chosen read
  permissions, only GET), `GET /api/v1/api-description` (the OpenAPI file), `API-Version: 1`; Integrations page.
- 19.4 webhooks and 19.7 SIEM (0bb449e): signed HTTPS POSTs of alerts and audit records with retries and a delivery
  log; syslog RFC 5424 over TLS; job `integration_dispatch`, change file 0052; public addresses only.
- 19.8 monitoring (7319da8): `GET /metrics` (Prometheus) with the token of `classguard.monitoring.token-file`, platform
  totals only; the operations page says whether it is set up.
- 19.5, 19.6 (identity provider, LDAP): deferred by the PO (D-231).
- Checks: IntegrationDatabaseTest 5, ApiTokens and token filter tests, ServerMetricsTest, MonitoringTokenTest,
  MonitoringEndpointTest (whole server) pass on native PostgreSQL; console 37 files, 262 tests, tsc. RouteRules,
  OpenApiContract, At019, At107 and TenantIsolation still fail only on the uncommitted subscription (map 17) and
  D-232 work of other sessions. Not accepted.

### Map section 18: system administration (D-222 to D-224, D-233, D-234, 2026-12-27)

- 18.3 to 18.5 (9abd074): operations view for the Platform Operator (`GET /api/v1/operations`, `service.view`):
  service, database, every background job, backup, log archive (behind after 5 minutes), totals per organization
  (numbers only), warnings. Console: Operations page in the Platform menu (ce1fd03).
- 18.6 scheduler (D-222): run now, pause and resume per job (`org.manage`, platform audit log); a paused job is
  claimed by no server (change file 0050).
- 18.10 maintenance mode (D-223): organization users may sign in and read, every change answers 503 `maintenance`;
  operator and agents unaffected. Console: message on the Operations page, banner for organization users.
- 18.11 features (D-224): five areas per organization (live view, unwanted software, reports, remote actions, e-mail
  alerts); turned off, they leave the console and their routes answer 403 `feature_disabled`. Console: "Features…" on
  the Organizations page; the frame reads `GET /api/v1/service-state` every minute.
- 18.7 request limits (6e67c26, D-233): agent requests count per device key, 100 in 10 minutes (NFR-SEC-005), then
  429 with `Retry-After`; refusals of the console, agent, enrollment and contact form limits counted per hour in
  memory; "Request limits" card on the Operations page. Limits are fixed values, not operator settings.
- 18.8 API documentation (f5a4bea, D-234): the served description carries `x-classguard-access` per route from the
  enforced route rules; Integrations page: getting-started guide, route details (access, parameters, request fields,
  answers), token-only filter, JSON download. Example answers per route are not written (3 of 184 have one).
- 18.1, 18.2, 18.9, 18.12 were already marked done in the map and were not changed here.
- Checks (each commit tested alone on a HEAD export): OperationsDatabaseTest 6, AgentLimitFilterTest 3,
  InMemoryRequestLimitsTest 1, ApiDescriptionAccessTest 1, console and enrollment limit tests, architecture; console
  39 files, 267 tests, tsc. RouteRules (2) and OpenApiContract (3) fail the same way on HEAD without these changes
  (uncommitted map 17 and D-232 work). Not tried: the pages in a browser against a running server, a real agent
  against the limit. Not accepted.

### Map section 17: subscription and licensing (D-218 to D-221, 2026-12-27)

- Finished the work a parallel session left uncommitted (service, change file 0049, enrollment limit and read-only
  were already in HEAD): the routes (`SubscriptionController`), API description, tests, and the console: the owner's
  Subscription page (state, computers, activation code, invoices, history), a banner for every member when the
  subscription ends soon, is in grace, is read-only or the computers are full, and for the Platform Operator the
  Subscriptions page (totals 17.9, organizations, plans 17.1) and one organization's page (apply a plan, one-time
  activation code, invoice, recorded payment, cancel; 17.2, 17.4, 17.6 to 17.8). No online payment (D-221).
- Checks on HEAD plus this change: SubscriptionDatabaseTest 7, enrollment tests, RouteRules, At107, architecture pass;
  console 40 files, 273 tests, tsc. Still failing, not section 17: OpenApiContract on the D-232 parts, At019 table
  list, TenantIsolation inquiry seed. Not accepted.

### D-232 completed: the first owner of a new organization (2026-12-27)

The last step of D-232 (in the owner's snapshot e6a3f16). Creating an organization (`POST /api/v1/organizations`) now
needs `ownerName` and answers `ownerTemporaryPassword` instead of an invitation link: the open first-owner invitation
is accepted inside the server (`FirstOwnerAccounts`, `UserAdministration.acceptFirstOwner`) with a one-time password
that must be replaced at the first sign-in. A full password gate refuses before the invitation is used, so the
server tries the same invitation three times (pauses 200 and 600 ms) before answering 503; the organization then
exists without an owner account, and there is no route yet to issue one later. Organizations page: owner name, the
one-time password panel, and Uzbek and Russian texts (`i18n/dict/organizations.ts`). The API description no longer
lists invitation routes. Checks on HEAD e6a3f16: OpenApiContract 4/4 and RouteRules 9/9 pass again,
OrganizationControllerTest 10, UserAdministrationTest 21, PasswordChange tests, architecture; console 40 files, 274
tests, tsc. Still failing, older than this: At019 table list, TenantIsolation inquiry seed. Not accepted.

## Map section 20: console-only requirement gaps (D-235)

2026-12-27. Built on server routes that already existed: device list and device page refresh every 30 s; group preview before adding a device from its page; escalation delays of 5 and 10 minutes; owner reset of another user's second factor; own second factor on the profile with new recovery codes; dashboard history with active, online and unwanted-software lines, and CSV exports that follow the chosen period; audit log narrowed by person and target, kept in the address. Most of it went into the owner snapshot 15e4d46; the translations (`console/src/i18n/dict/consoleGaps.ts`) and the device list refresh test follow separately. Console: 40 files, 282 tests pass; tsc clean. Still needs the server: device CSV export, organization device counts, inventory request, health and OS updates. Not accepted (D-235 `PROPOSED`).

### Map 15.8: scheduled reports by e-mail (D-237, 2026-12-27)

Map section 15 (reports 15.1 to 15.9) was pasted as not started, but every item had been built on 2026-12-26. Asked
the Product Owner two questions: report e-mail (yes) and Excel (no, CSV stays). Built:

- Change file 0053: `report_schedule.recipients` (up to 20 user ids); `email_message` gets reason `report` and
  `report_run_id` (removed with the run). `platform.api.OrganizationMail`, implemented by `AlertMail`, lets reports queue
  mail without depending on the device module.
- `Reports`: recipients on create, `changeRecipients` (`PATCH /api/v1/report-schedules/{id}`) and the eligible users
  (`GET /api/v1/report-recipients`, names only); both routes need `data.export`. A recipient is an active user of the
  whole organization with the report's permission and `data.export`, checked again at each run. Each e-mailed run is
  audited (`report.emailed`).
- `SmtpClient`: multipart/mixed messages with a base64 attachment; `AlertMail.deliver` attaches the run's CSV when it
  sends (`attachment_missing` if the run is gone).
- Console Reports page: a recipient picker in the schedule form, recipients per schedule (struck through when one may no
  longer receive), and a dialog to change them; Uzbek and Russian texts; error text for `email_not_available`.

Checks (scratch copy, native PostgreSQL 18): `ReportMailDatabaseTest` (eligibility, the queue, the CSV received by a
fake SMTP server, skipping a user who lost the permission, cascade), `SmtpClientTest`, `ReportsDatabaseTest`,
`DeviceAlertsDatabaseTest`, migrations, routes, rights, OpenAPI contract and architecture: 284 of 287 pass. The 3
failures are not from this change: At019 and TenantIsolation (older, known), and `TimeZoneIndependentChecksTest`:
`api_token_check` (0051, `interval '366 days'`) and `room_enrollment_code_check3` (0032, `interval '7 days'`) use calendar
intervals. That needs a new change file after 0054 (organization language, not yet committed). Console: 40 files, 284
tests pass; tsc clean. The e-mail body and subject are still English; D-236 (organization language) should cover them.
Not accepted by the Product Owner.

## Map section 20: server gaps, part 1 (D-238)

2026-12-27. Device list export as CSV (`GET /api/v1/device-export`, FR-ADM-003) with the console button, and real device counts in the operator's organizations list. Checks: DeviceExportTest, DeviceExportControllerTest, OrganizationAdministrationTest, OrganizationControllerTest, RouteRulesTest, OpenApiContract, architecture and DeviceRoomsDatabaseTest (native PostgreSQL 18, row rules) pass; console devices test 12/12. Next: inventory on request (FR-INV-001, FR-AGENT-006), basic health (FR-INV-002), missing OS updates (FR-INV-004), policy results (FR-POL-004), which need the agent too. Not accepted (D-238 `PROPOSED`).

## Map section 20: server gaps, part 2 (D-239)

2026-12-27. Protection state (disk encryption, firewall, screen lock), missing OS updates and inventory on request, across change file 0056, server, Go agent and console. The server files went into the owner snapshot 2596650; this commit adds the agent, the console and the notes. Checks: DeviceInventoryTest, DeviceInventoryDatabaseTest (native PostgreSQL 18), DeviceTask tests, MigrationProgramTest, At107RightsListTest, RouteRulesTest, OpenApiContract, architecture, TimeZoneIndependentChecks pass; agent `go test ./...` and `go vet` pass, Windows build and test compilation pass; console deviceDetails 29/29 and the whole suite 291 tests (8 timeouts under parallel load pass when run alone). Not checked on a real Windows computer. Next: policy results (FR-POL-004). Not accepted (D-239 `PROPOSED`).


### D-236: texts the server writes follow the organization's language (2026-12-27)

The Product Owner chose the organization's language. Change file 0054 adds `app.organization.language` (uz, ru, en;
Uzbek by default); the Owner sets it on the organization page (`PATCH /api/v1/organization`, revision, audited).
`platform/api/ServerText` holds the Uzbek and Russian server texts keyed by English (Russian plural forms);
`ServerTextTest` fails when a literal text lacks a translation or a placeholder. Alert, escalation, test and report
e-mails, report titles, sections, columns, fixed cell texts and CSV headers follow the language; data and audit codes
stay as they are, audit records keep the English report title. Commits 4a3e881, 4c55c7f, 29e62cc. Checks on HEAD
exports with native PostgreSQL: OrganizationLanguageDatabaseTest 2/2, DeviceAlertsDatabaseTest 4/4,
ReportsDatabaseTest and the report, route, OpenAPI and architecture tests (87 tests, 0 failures), console 287 tests.
Not accepted.

## Policy delivery to agents and results (D-152, D-153, D-240)

2026-12-27. The Product Owner answered "Yes, start policy delivery with the recommendations" (§1.53). The effective device settings of each computer travel in its signed rules document; the Windows agent applies the firewall and the screen-lock time and keeps and restores the original values. A firewall change is reversed when the server is not reached within 5 minutes, and repeated changes by another tool are reported. Results come back through `POST /agent/v1/policy-results` (change file 0057). The device page shows "Device settings from policies" and the policy page "Results on computers". Most files went into the owner snapshot dc82342; this commit adds the D-240 register row, the enrollment boundary test and this note. Checks: RuleLevelsDatabaseTest (effective settings, policy results), DeviceSettingResultsDatabaseTest, EffectiveRules tests, RouteRulesTest, OpenApiContract, architecture, MigrationProgramTest, At107, At019 and TenantIsolation pass on native PostgreSQL 18. Remaining failures in the full run (1026 tests) belong to the parallel e-mail verification work (0058/0059). Agent: `go test ./...`, `go vet` and the Windows build pass. Console: the whole suite passes (295/295). Not checked on a real Windows computer. Not accepted (D-240 `PROPOSED`).

### Map section 20: frontend and user experience (D-232, D-235, D-236, D-238 to D-240, 2026-12-27)

The map listed 20.7 to 20.10, 20.12 and 20.16 as not built; 20.7 to 20.10 and 20.12 already had pages, so they were
checked, not rebuilt. The Frontend & UX session did 20.14 to 20.16; this session did 20.2 to 20.4, 20.6, 20.11 and
20.13, after a page-by-page check of what was missing.

- 20.1 authentication UI and 20.5 enrollment UI: marked done in the map; one-time administrator passwords instead of
  invitation links (D-232, owner snapshot e6a3f16, note 16f5b12).
- 20.2 dashboard (D-235): the history chart draws active, online and computers with unwanted software too; the CSV
  exports follow the chosen 30, 90 or 365 days. Not built: narrowing to a branch, room or group, and links from most
  numbers to their pages (no requirement names them).
- 20.3 user management UI (D-235): an owner resets another user's second factor with a reason; the own second factor
  and new recovery codes on the profile page.
- 20.4 device management UI:
  - list and device page refresh every 30 s; group preview before adding a computer from its page (D-235);
  - CSV export of the device list, `GET /api/v1/device-export` (D-238, 1431d73);
  - protection state, missing system updates and "Collect inventory now" (D-239, 2596650 and 26e65e5);
  - the managed settings with their source policies and the result on the computer (D-240).
- 20.6 organization management UI: the first owner of a new organization (D-232); real computer counts in the
  operator's organizations list (D-238).
- 20.7 policy management UI: policies were already built; now delivered to computers in the signed rules, with
  "Results on computers" on the policy page and per-setting results on the device page (D-152, D-153, D-240; owner
  snapshot dc82342 and ddd4870). Applying them works on Windows only; Linux and macOS report "not supported".
- 20.8 web filtering, 20.9 application management, 20.10 monitoring, 20.12 reports: pages existed (website rules
  with levels and compliance; unwanted software, detection only, nothing blocked; monitoring; reports). Reports by
  e-mail came with D-237 (map 15.8).
- 20.11 notifications UI (D-235): escalation delays of 5 and 10 minutes besides the longer ones.
- 20.13 audit log UI (D-235): narrowed by person and by target, with "Only this" buttons, kept in the address.
- 20.14 responsive, 20.15 accessibility, 20.16 Uzbek, Russian and English: see the notes above (Frontend & UX
  session). The pages that were still English (organizations, subscription) have since been translated. The
  organization's language for texts the server writes is D-236.
- Checks are listed in the D-235, D-238, D-239 and D-240 notes. At the end: the whole console suite passes (295
  tests); agent `go test ./...`, `go vet` and the Windows build pass; the targeted server tests pass on native
  PostgreSQL 18. The full server run (1026 tests) failed only on the uncommitted e-mail verification work of
  another session (0058, 0059), plus one boundary test, fixed in ddd4870.
- Not tried: the new parts against a real Windows computer (D-175) and in a browser against a running server.
  Translations had no native-speaker review. Nothing here is accepted (D-235, D-238 to D-240 `PROPOSED`).

### Map 1.16, 1.17: e-mail verification and security e-mail (D-243, D-244, 2026-12-27)

PO answers of 2026-12-27 (register §1.54; first entered as D-240/D-241, the comment of change file 0058 keeps
those numbers).

- 0058: `user_notice.email_state` (none, pending, queued, skipped), `user_account.email_verified_at`,
  `app.email_verification` (code hash only, 15 minutes, 5 failures), e-mail reasons `security_notice` and
  `email_verification`, job `security_notice_mail`.
- D-244: the five security notice kinds are written as pending; the job (every minute) queues one e-mail per notice
  through the organization's own e-mail, in its language, with no code, token or link; skipped while e-mail is off
  or for a suspended account. Alert escalation notices are not e-mailed here. `OrganizationMail.queueMessage`.
- D-243: `GET/POST /api/v1/me/email-verification`, `POST .../confirm`; audited `user.email_code_sent`,
  `user.email_verification_failed`, `user.email_verified`. Console: a banner sends the first code by itself and
  takes the code ("Later" hides it until the next sign-in); the profile page shows confirmed / not confirmed.
- Checked: SecurityMailDatabaseTest 4/4, OpenApiContractTest, RouteRulesTest, At019, At107, TenantIsolationTest,
  MigrationProgramTest, DeviceAlertsDatabaseTest, ServerTextTest pass on native PostgreSQL 18; console 297/297.
- Open: delivery of these e-mails follows the alert e-mail job, so it stops while the operator has turned
  `email_alerts` off for the organization (D-224); the code may take up to a minute to arrive. Administrators do
  not yet see per user whether the address is confirmed. Not tried against a real SMTP server or in a browser.
  Nothing here is accepted.

### Map 17.7: online payment of invoices with Payme and Click (D-245, 2026-12-27)

- PO answers: both Payme and Click; issued invoices only. Change file 0059 (`app.payment_transaction`, a platform
  table; `lookup.invoice` by number; `payme` and `click` payment methods). `OnlinePayments` answers the Payme
  Merchant API (all six methods, 12-hour timeout, repeated calls) and CLICK Prepare/Complete (MD5 signature);
  `SubscriptionService.payOnline` pays the invoice and applies the plan in the same transaction. The owner's
  Subscription page shows "Pay with Payme / Click" on open invoices when the provider is configured.
- Checks: `OnlinePaymentDatabaseTest` (3 tests: both providers end to end, cancel and timeout), the database,
  migration and architecture packages, `RouteRulesTest`, `SubscriptionDatabaseTest`, `ModuleSqlTextTest` pass on
  native PostgreSQL 18; console `tsc` and the subscription tests pass. Committed by the owner in 077380f.
- Not tried: the Payme sandbox (test.paycom.uz) and CLICK's test environment; the CLICK formats (amount, sign_time)
  come from CLICK's open-source module, the official pages did not load. Not accepted (D-245 `PROPOSED`).

### Map 1.11: QR code of the setup key and the delayed second reset (FR-IAM-009/4, 2026-12-27)

- QR: `console/src/lib/qr.ts`, an own encoder (byte mode, level M, versions 1 to 20) instead of a new dependency;
  checked against qrcode 1.5.4 (scratch only, not a dependency) for 259 lengths and all 8 masks: 2072 matrices
  equal; `qr.test.ts` keeps one reference matrix. Shown as SVG above the setup key on the sign-in factor step.
- Delayed reset: 0061 (`password_reset_at`, `app.pending_reset`, job `pending_reset_apply`). A password reset
  within 7 days of a factor reset, or the reverse, waits 24 hours: the one-time password is shown at once and works
  from `effectiveAt`; a factor reset answers 202. One reset waits at a time (409 `reset_waiting`). The user and every
  owner get `reset_waiting` (console and e-mail, D-244); the user or anyone who may manage the user sees it and stops
  it (`GET/DELETE /api/v1/users/{id}/pending-reset`). Console: the user dialog and a banner for the user concerned.
- Found and fixed: the administrator's password reset did not check reach (D-187): a limited administrator could
  reset the password of any user of the organization, owners too. It now answers 404 like the factor reset.
- The owner's commits 077380f, 98403a1 and 6f27ddf took this work in progress; 077380f left main not compiling
  until c32444d. Checked on HEAD 6f27ddf: PendingResetsDatabaseTest 3/3, OpenApiContractTest, RouteRulesTest, At019,
  At107, TenantIsolationTest, MigrationProgramTest, PasswordResetsTest, ServerTextTest; console 302/302.
- Open: the waiting password reset keeps the user's sessions until it takes effect (only then they end). Not tried
  in a browser or with a real authenticator app scanning the code. Nothing here is accepted.

### Device map 5.19: copy signal through a replaced key (FR-DEV-003/4, AT-106, 2026-12-27)

PO asked for it on 2026-12-27 (it was the gap left in "Device map 5.19 and 5.20"). Change file 0063:
`lookup.replaced_device_credential` finds the device of a credential ended as `renewed`. A heartbeat with such a key is
still refused with 401 (`DeviceReplacedKeys`, called from `DeviceHeartbeat.beat`); before that, a pending or active
device whose successor key was first used less than 90 days ago is marked as a suspected copy once (history entry,
`device.suspected_copy` with `reason = replaced_key`); the existing quarantine and alert then apply. An older key or a
key of a revoked or retired device is only refused and recorded as history `replaced_key_refused` (at most once per
device and hour). A restored server still holds the earlier key as not ended and accepts it. Tests:
DeviceCredentialRenewalDatabaseTest 5/5 (two new), DeviceHeartbeatDatabaseTest 8/8, MigrationProgramTest 8/8,
AuditSchemaTest, ApplicationRoleSecurityTest 29/29, At107 (my entries; three failures from 0062 were reported to its
session). Not tried with two real agents. Not accepted.

### Device map 5.16: device tags (D-248, 2026-12-27)

PO approved the proposed defaults on 2026-12-27 (D-248). Change file 0064: `app.device.tags text[]` (at most 10, total
length 300; the server checks each tag: 1 to 30 letters, digits, space, `-`, `_`, `.`, no repeat regardless of capital
letters, `DeviceTags`). `PATCH /api/v1/devices/{id}` takes `tags` (or `ownership`) with the revision, `device.manage`
within scope; history `tags_changed`, audit `device.tags_changed`; a retired device answers 409. `GET /api/v1/devices`
and the CSV export take `tag` (exact, regardless of capital letters); the list items carry `tags`; new
`GET /api/v1/device-tags` (device.read, reached devices that are not retired, with counts). Devices report: Tags
column. Console: tag filter (shown when tags exist) and clickable tags on the Devices page; Tags card and editor with
suggestions on the device page. Not built: a tag filter per report (reports keep their period only, written in
D-248). Tests: DeviceTagsTest 3/3, DeviceTagsDatabaseTest 3/3, device, database, contract and route tests (205),
console 313/313. Not tried in a browser. Not accepted.

### Agent map 6.10, 6.11: self-update and version management (FR-AGENT-008/009, 2026-12-27)

PO asked for it on 2026-12-27. Agent: `launch` command (the Windows service now starts it) runs the worker `run` of the
current version from `versions/<v>` in the data folder; the worker checks an offered release (`update.Verify`: Ed25519
signature with the primary or reserve key built in by ldflags, format, system, size, SHA-256, older version only with
`downgradeAllowed`), downloads it and restarts; the launcher backs up the state, gives the new version 10 minutes to
confirm a heartbeat and returns to the earlier version after 3 crashed starts or no confirmation, keeping the counter
and finished tasks. During the trial no rules change and no renewal. Offline tool `classguard-release`
(keygen/public/sign/verify). Server: change file 0065 (update keys, releases, parts of at most 1 MiB, per-device
answers, `lookup.agent_versions()`), heartbeat `platform` in and `update` out (never to a suspected copy),
`/agent/v1/updates/{id}` (description, package, result), operator routes `/api/v1/agent-releases...` and
`/api/v1/agent-update-keys/{keyId}` (release.manage; key, stage and repeat need verification). Stages, auto-stop,
one repeat, no-answer confirmation as in FR-AGENT-009. Console: page Agent releases. Tests: agent go test (update
package with -race), AgentReleasesDatabaseTest 4/4, database, migration, architecture, route, contract, heartbeat
tests, console agentReleases 5/5. Open PO points: AR-17/AT-118 (reserve-key statement ending a stolen key, version-jump
limit), PA-47 (how the launcher itself is updated: now only with the MSI), PA-06 (sleep during the trial). Versions
live in the data folder, not Program Files. Not run on real Windows. Not accepted.

### Agent map 6.4: the Windows installer for schools (D-176, D-177, 2026-12-27)

PO asked for "the MSI installer and enrollment" on 2026-12-27. `build-msi.sh` now builds the update keys into the agent
(`--update-key`, `--reserve-key`, from `classguard-release public`; `--no-update` only on purpose) and the package
comment names the launcher. Change file 0067: `app.agent_installer` and its parts (platform tables, one ready
installer, a new upload replaces it). The Platform Operator uploads the MSI on the Agent releases page (version, file
in 512 KiB parts; the server checks the Windows Installer file start and records size and SHA-256; audit
`agent.installer_uploaded`/`_deleted`). Users with `device.enroll` get `GET /api/v1/agent-installer` and
`/file`; the room code reveal shows "Download ClassGuardAgent-x.y.z.msi" and `msiexec /i … /qn ROOMCODE=…`, with the
manual `classguard-agent.exe enroll` command as the other way. Fixed with it: release parts of 1 MiB were larger than
the 1 MB console body limit as base64, so agent releases also use 512 KiB parts (0067 lets a release have 128 parts).
Tests: AgentInstallersDatabaseTest 2/2, AgentReleasesDatabaseTest, database, migration, route, contract and
architecture tests, console 323/323; build-msi.sh checked with a stand-in wixl (keys built in). Not built with the real
wixl, not run on Windows, the package is still unsigned (D-177). Not accepted.

**2026-12-27, room-device API (map 22.1, 22.3 to 22.5, D-277).** Cameras, counters and sensors get a key per device
(`cgr_...`, hash only) and send numbers to `PUT /room-devices/v1/readings`; each kind only its own values, unknown
fields refused (D-276). Change file 0081 (devices, latest values, counts per day, safety events, `lookup.room_sensor`).
Console: "Rooms now" (people, occupancy, entries and exits, environment, warnings, capacity) and "Room devices" (key
shown once, revoke). `qa/roomsim` simulates a room's lessons and breaks. Tests: RoomSensorsDatabaseTest, rights,
lookup functions, tenant isolation, customer records, routes, contract and architecture tests; console page tests.
No real device yet. Not accepted.

**2026-12-27, Smart Bell (map 22.6, D-275, D-276).** The PO's section "AI Smart Classroom": devices send only
results (no video, faces, names, no emotion detection, D-276); order Smart Bell, occupancy and entry/exit, environment,
then safety and energy; no test hardware yet. Built: the bell setting and its computers (change file 0080,
`GET/PUT /api/v1/bell-settings`), ring times in the signed rules of a bell computer only (other checksums unchanged),
the agent's `bell` package (sounds made in memory; Windows in the user's session or by the service, Linux paplay or
aplay), the console page "Smart bell" under "Smart classroom". Tests: SmartBellDatabaseTest, rights, tenant isolation,
customer records, routes, contract, migration and architecture tests; agent bell tests (Windows and macOS vetted);
console page tests. Not run on real speakers (D-175). Not accepted.

**2026-12-27, signed device tasks (map 11, D-256).** The PO's list "Kompyuterlarni boshqarish imkoniyatlari" compared
with the map: items 1 to 8 (software install and removal, allow and block lists, distribution, screen viewing, remote
control, assistance, file transfer) are held by D-18 (`OPEN`), D-168, D-166, D-202 and D-203; asked the PO. Item 9
built: the server signs each delivered task with the rules key (`signed {document, signature, keyId}` on
`GET /agent/v1/tasks`, `signingKeyId` on the device task list); the agent (`tasks/signed.go`) runs only signed tasks
for its own device and task id, with the signed kind and command. Fixed with it: the agent's catalog lacked
`agent_log` (map 6.14), so it refused that command. The device page says whether tasks are signed. Tests: agent all
packages, DeviceTasksDatabaseTest, DeviceTaskControllerTest, architecture tests, console remote actions and device
pages 42/42. Not run on Windows. Not accepted.

**2026-12-27, disk and battery health (map 10.9, D-271).** Section 4 of the PO's list compared with the map: most
rows are built and wait for acceptance or need hardware, providers or people (real Windows, e-mail provider, screen
reader, translators, external pentest); D-247 recovery, TLS reload, key change, server settings and log viewer are
built; IdP and LDAP stay deferred (PO, D-231). The PO chose SMART and battery now. Agent: `sysinfo.ReadHealth`
(Linux smartctl and /sys/class/power_supply, Windows one PowerShell call), read hourly and sent with the metrics until
stored. Server: change file 0077 (latest reading per device, two alert kinds), `disk_health` and `battery_worn`
problems, health in the device series. Console: disks and battery on the device page, alert texts. Tests: agent
sysinfo and metrics (Windows and macOS vetted), DeviceHealthDatabaseTest, metrics, alerts, rights, tenant isolation,
customer records, contract and architecture tests (101/101 on a HEAD export); console 370/370. Not run on real
hardware (D-175). Not accepted.

**2026-12-27, site categories (map 8.6 to 8.10, D-263).** The PO approved free UT1 lists blocked by the DNS filter.
Server: change file 0072 (platform tables for uploads and lists, `draft_categories` and version `categories`),
`SiteCategories` (catalog, upload in parts, plain, gzip or UT1 `.tar.gz` read into sorted 8-byte SHA-256 prefixes,
lists read every minute for the signed rules), `categories` on rule sets (block mode only) and `categoryLists` in the
signed rules, `GET /agent/v1/site-categories/{id}`. Agent: `dnsfilter.Lists` downloads, checks and keeps the lists and
the filter matches a name and its parent domains. Console: category boxes with the CC BY-SA attribution on the rule
set page, Platform → Site categories for uploads. Tests: SiteCategories unit and database tests, site rules, effective
rules, routes, rights, tenant isolation, contract and architecture tests; agent dnsfilter with -race (Windows and
macOS vetted); console 351/351. No real UT1 list loaded yet, not run on Windows (D-175). Not accepted.

**2026-12-27, DNS filter and blocked-site counts (map 8.13 to 8.15, D-261, D-262).** The PO's list "Saytlarni
bloklash va internet nazorati" compared with section 8. Linux application of website rules (item 1) was built by the
agent session (D-253). The PO chose "DNS filter + counts" and free open category lists. Built: the agent's DNS filter
(`agent/internal/dnsfilter`, 4f94153) with the computer's DNS pointed at it and given back. The server switch, block
counts and statistics (change file 0068, `PUT /agent/v1/web-blocks`, `/api/v1/web-filter-settings`,
`/api/v1/web-blocks`, a1aacc0). The Website rules page cards (8136a01). Firefox DoH is locked by the agent session
(12e367c). Tests: agent all packages (Windows and macOS vetted), WebBlocks unit and database tests, routes, rights,
tenant isolation, customer records, contract and architecture tests on a HEAD export (96/96), console 5/5 new plus
website rules and i18n. Not run on a real Windows computer (D-175). Not accepted. Next: categories (8.6, D-263).

**2026-12-27, program rules (map 9.2 to 9.4, D-257).** The PO chose "block list + allow-only mode". Rule sets get
program rules: draft and versions carry `appMode` and `apps` (change file 0069), published and signed with the set
and following rooms, branches and lesson timetables. Agent package `apps`: every 2 seconds it closes forbidden programs
in the user's session (Windows: process snapshot, session not 0, image path; Linux: /proc, accounts from 1000,
block only). Console: "Programs" on the rule set page (mode, list, refused line named, versions show the program count).
Tests: AppEntriesTest, SiteRulesDatabaseTest, EffectiveRulesDatabaseTest, database rights and migration tests; agent
all packages; console rule set pages. Not run on Windows. Not accepted.

**2026-12-27, software deployment (map 9.7 to 9.12, D-258).** The PO chose "build now" with signed tasks. Server:
software packages (change file 0071, `SoftwarePackages`, upload in parts, file type check, SHA-256), install and
uninstall device tasks living 7 days with the package in the signed document, deployments by computer, room, branch or
organization with counts per state, and the agent download route. Agent: `tasks.Installer` downloads the package,
checks size and SHA-256 against the signed task, runs msiexec or the fixed switches, removes programs through the
Windows list of installed programs, then sends the inventory. Console: Software page (upload, packages, deploy dialog,
deployments with computers). Tests: DeviceTasksDatabaseTest (upload, refusal of wrong files, signed hash, download only
with an open task, limited users, archive), database, migration, contract, architecture and route tests on a HEAD
export; agent tasks tests; console software page and i18n. Not run on a real Windows computer. Not accepted.

**2026-12-27, file transfer to computers (map 11.10, D-269).** The PO chose "server → computer only". A software
package may now be a plain file (change file 0075: file type `file`, no version or switches, a safe file name); a
device task of kind `file` carries its name, size and SHA-256 in the signed document. Agent: `Installer.Place`
downloads, checks size and SHA-256 and writes the file into the ClassGuard folder (Public Documents on Windows,
/srv/classguard/files on Linux), never running it. Console: Files page (upload, send, archive, deliveries per
computer). Tests: DeviceTasksDatabaseTest (refused names, any content, installer and file never mixed, signed hash,
download), database and migration tests on a HEAD export; agent tasks tests; console files and software pages and
i18n. Not run on a real Windows computer. Not accepted.

**2026-12-27, screen viewing with consent (map 11.7, 11.8, D-270).** The PO chose "only with consent". Server:
screen sessions (change file 0076, `ScreenSessions`): request with a signed screen task, agent start, answer,
pictures kept only in memory for the viewer who asked, ends by viewer, person, time limit, idle viewer or lost agent,
all audited. Agent: package `screen`; the service starts the helper (`screen-helper`) in the user's session with
CreateProcessAsUser, the helper asks (MessageBoxTimeout, No by default), shows a topmost banner with a stop button
(left out of the pictures where Windows allows), and captures the whole desktop every second as JPEG. Console: Screen
card on the device page with the latest sessions, viewer page with the live picture and End session. Tests:
ScreenSessionsDatabaseTest, database, migration, contract, architecture and route tests on a HEAD export; agent
screen runner with a fake helper, picture scaling, task loop; console screen pages and i18n. The Windows helper is only
compiled and vetted here: not run on a real Windows computer. Not accepted.

**2026-12-27, remote control with consent (map 11.9, 11.8, D-272).** A screen request may ask for control of the
mouse and keyboard (change file 0078: `control`, `inputs` on the screen session). The signed screen task carries
`control`; the helper's question and banner name it. Inputs (clicks, scrolls, text, a fixed key list) are checked on
the server, by the agent and by the helper, wait in memory for the agent's long poll, and are played with SendInput at
the user's rights; only their number is stored. Console: "Also control the mouse and keyboard" in the request
dialog; the picture takes clicks, right clicks, wheel and typing. Tests: ScreenSessionsDatabaseTest control case,
agent input filtering with a fake helper, record sizes for SendInput checked at build time for 386, amd64 and
arm64, console input batching and key mapping. Not run on a real Windows computer. Not accepted.

**2026-12-27, AI IT operations part 1 (section "AI-powered IT Operations", map 23, D-278).** The PO chose our own
engine first, an admin confirming each fix, and new agent data later. Server: `InsightRules` (pure rules: findings,
score, causes, capacity, reading questions in three languages) and `DeviceInsights` (one aggregate query over the
hourly table per request, disk and battery health, open problems; fixes through `DeviceTasks.forDevice`), routes
under `/api/v1/insights`; no change file. Console: "AI insights" page with the assistant, causes, computer health and
room resources, confirmation dialog for fixes. Tests: InsightRulesTest (6), DeviceInsightsDatabaseTest (the PO's
example question, reach of a limited user, confirmed fixes and audit), route and contract tests, console insights
tests and the whole console suite (386). Not accepted.

**2026-12-27, AI IT operations part 2 (map 23.3, 23.6, D-281, change file 0083).** The agent sends the network
quality to the server and the gateway with every sample, the busiest programs by name only, and about once an hour
the updates of 30 days and the error counts by source and number. The server checks, stores and keeps them for 7, 90
and 30 days; the insight rules name the local network or the path to the server, a heavy program, program and system
crashes, disk errors, error bursts and an update next to a problem, also as room causes. Tests: agent collectors
(routes, /proc stat, Windows event JSON, dpkg, journal, top programs, the loop), InsightRulesTest, the new
DeviceInsightDataDatabaseTest through DeviceMetrics.report. Windows parts not run on a real Windows computer. Not
accepted.

**2026-12-28, agent download from the landing page and joining with the code window (map 6.4, D-282).** Server: open
`GET /api/v1/public/agent-installer` and `/file` beside the `device.enroll` routes. Landing: Download section (uz, ru,
en) with version, size and SHA-256 of each installer, disabled while none is uploaded. Agent: `setup` without a room
code saves `pending.json` and starts the service; the worker waits (`internal/connect`) and shows the `code-helper`
window in the console user's session until a code is accepted, then restarts enrolled. Checked: agent tests (connect,
setup plan), Windows cross build and vet, MSI built with wixl 0.103, Linux worker waits instead of failing; server
RouteRules, OpenApiContract, EnrollmentBoundary and installer tests; on the QA stack the operator uploaded the MSI,
the open routes served it without a session (same SHA-256), the old route still answers 401, and the landing page
showed and downloaded it (Playwright). The window itself not run on real Windows. Not accepted.

**2026-12-28, blocked counts in the dashboard and the report file (map 8.15, D-262).** Dashboard web filtering adds
blocked lookups of 7 and 30 days (scope and place respected) as tiles linking to the Website rules page and as CSV
rows; the "Web filtering" report gets three sections for 30 days: by rule set, by room, by day. Tests:
WebBlocksDatabaseTest (dashboard, limited reader, room place, CSV, report), DashboardDatabaseTest, ServerTextTest,
ReportsDatabaseTest, console dashboard and i18n tests.

**2026-12-28, room alerts, e-mail, webhooks and the organization's limits (map 22.3, 22.5, D-283).** Change file
0084 (`room_alert_setting`, `room_alert`, webhook and e-mail reasons widened). The alert job opens and closes room
alerts (`RoomAlerts.check`) and e-mails new ones to users who reach the room; webhooks and SIEM get
`room_alert.opened`/`closed`; `GET /api/v1/room-alerts`, `GET`/`PUT /api/v1/room-alert-limits`. "Rooms now" lists open
and recently closed alerts and has the limits form; webhook form offers the two new events. Tests:
RoomSensorsDatabaseTest (limits, revision, warnings by limits, job open/close, limited e-mail), IntegrationDatabaseTest
(room alert webhooks), At107RightsListTest, MigrationProgramTest, RouteRulesTest, OpenApiContractTest, ServerTextTest,
DeviceAlertsDatabaseTest; console smart classroom, i18n and integrations tests.

**2026-12-28, entries and exits history and report (map 22.4).** `GET /api/v1/room-counts?days=7|30|90&roomId=`,
the periodic report `room-entries` (by room, by day); "Rooms now" draws entries and exits per day with a room filter.
Tests: RoomSensorsDatabaseTest (days, rooms, limited reader, report; also made the room order of the alert test
independent of random branch names), OpenApiContractTest, RouteRulesTest, ServerTextTest, ReportsDatabaseTest, console
smart classroom and i18n tests.

**2026-12-28, SMART history and the wear pace prediction (map 23.2).** Change file 0085 (`device_disk_day`): each
health reading keeps the day's last values per disk, 365 days. `GET /api/v1/devices/{id}/disk-history?days=30|90|365`;
the device page draws wear and temperature per disk. Insights: `disk_wearing` when a disk reaches 90 % wear within 180
days at its pace of the last 90 days (at least 14 days apart). Tests: DeviceHealthDatabaseTest (day upsert, history,
year limit, wear pace), InsightRulesTest, DeviceInsights tests, At107RightsListTest, MigrationProgramTest,
RouteRulesTest, OpenApiContractTest; console device health, insights and i18n tests.

**2026-12-28, agent operations for remediation (map 23.4, D-284).** Agent: `clean_temp` (Go walk of the temporary
folders, files older than 7 days, no links) and `restart_print_spooler` (net.exe / systemctl), in the task catalog.
Server: catalog and the fix `clean_temp` for low and filling disks. Console: command and fix labels. Tests: agent
`TestCleanTempRemovesOnlyOldRegularFiles`, all agent packages, Windows vet; DeviceTasksTest, InsightRulesTest,
DeviceInsights and DeviceTasks database tests, OpenApiContractTest; console remote actions, insights and i18n.

**2026-12-28, too few computers from the room capacity (map 23.7).** `RoomCapacity` gains `seats` and
`missingComputers`; need `computers` when a room has fewer active computers than its capacity. Console capacity table
shows "3 of 5 seats" and "2 more computers". Tests: InsightRulesTest, DeviceInsightsDatabaseTest,
OpenApiContractTest; console insights and i18n.

**2026-12-28, static analysis in CI and smartmontools (map 21.8, 10.9).** `scripts/staticcheck.sh` (staticcheck
2025.1.1, self-test SA4017; the agent for Linux and Windows together, backup, qa) is a step of the CI Go job. Its
first run found dead code (`Loop.verify`), a test status literal and a Windows nil check; fixed. The Linux package
now has `Recommends: smartmontools`. Checked: staticcheck PASSED, agent go vet (Linux, Windows), go test, Windows build.

**2026-12-28, automatic update of installed programs (map 9.8, D-286).** Deployment level `earlier` for kind
`install`: `DeviceTasks.withEarlierVersion` finds the reached computers whose last successful ClassGuard install of a
program with the package's name was an earlier version (`compareVersions`, digits by value), not removed since and
without an open task of this package. Console: "Where: computers with an earlier version" and the upload checkbox
"Update the computers that have an earlier version". No change file. Tests: DeviceTasksTest (versions),
DeviceTasksDatabaseTest (earlier, removed, newer, open task, uninstall refused, limited user), device package,
OpenApiContractTest, RouteRulesTest; console software page and i18n tests.

**2026-12-28, the database on Neon (D-287).** The five database address checks accept a remote host; TLS
verify-full, SCRAM and channel binding unchanged. `scripts/local/start.sh --neon` makes the database `classguard` on
Neon (roles, schemas, change files, test school) and starts the server against it. Checked: migration applied 87
change sets on Neon (structure version 86); the server started, signed in the test owner, `/api/v1/me` 200. Tests:
DatabaseStartupTest, migration, partition, retention, operator setup, config, insecure, startup and architecture tests.
