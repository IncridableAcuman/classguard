# ClassGuard — M1 Parts 1 to 5: Readiness after D-82 to D-97

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Replaces | The status columns of `PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md` (kept as the earlier result) |
| Rule | A decision of the Product Owner is not evidence. No part is called ready only because a decision exists. Nothing was built, run, or tried. |

Statuses:

| Status | Meaning |
|---|---|
| `PARTIALLY READY` | Decisions exist; only entry checks remain, which happen on the first day of the part |
| `BLOCKED BY ADR` | A record needed by the part has no final judgment |
| `BLOCKED BY EVIDENCE` | A technical point must be tried before the part can be built as designed |
| `NOT IN M1` | Not part of M1 |

## 1. Part 1 — Server start

| Item | Content |
|---|---|
| Scope | One program, one build, module check with the list of permitted links (D-82); TLS with a test authority made new for each run (D-79, D-90); no plain port (D-91) |
| Records | ADR-001 (D-82), ADR-002 (D-83), ADR-009 (D-86), ADR-026 (D-87): all `APPROVED WITH CONDITIONS` |
| Decisions | D-32, D-33, D-34, D-44, D-78, D-79, D-82, D-83, D-86, D-87, D-90, D-91 |
| Open questions | OQ-1 (D-90), OQ-2 (D-91): answered |
| Requirements | NFR-SEC-001, NFR-SEC-003, NFR-MAINT-001, NFR-MAINT-003 |
| Tests | AT-080; AT-086 (part) |
| Security | Key of the test authority never in the repository and never in a trust store; HTTPS only |
| NOT VERIFIED | None from NV or L. Assumption: `keytool` of the Java runtime suffices for the test authority |
| Remaining | Entry checks: (1) target versions available (Spring Boot 4.2.1, Gradle 9.9.4 with checksum, ArchUnit 1.5.1), not checked; (2) Java distribution named (D-83; AQ-3); (3) list of permitted module links written first (D-82) |
| **Status** | **`PARTIALLY READY`** |

## 2. Part 2 — Configuration

| Item | Content |
|---|---|
| Scope | All values checked at the start; secrets only from files or the environment; errors name the key, never the value |
| Records | ADR-001, ADR-002 |
| Decisions | D-33, D-44, D-82, D-83, D-93 (file-based secrets) |
| Open questions | None |
| Requirements | NFR-SEC-003 |
| Tests | Criterion of the readiness plan |
| Security | No default value; no secret in logs |
| NOT VERIFIED | Delivery of the secret file to the server (part of L-2 in `SECURITY_ARCHITECTURE.md` §6.2) is tried only when the database exists (part 3) |
| Remaining | Entry checks (1) and (2) of part 1 |
| **Status** | **`PARTIALLY READY`** |

## 3. Part 3 — Database connection and accounts

| Item | Content |
|---|---|
| Scope | One-time setup of the roles (application, migration, retention, operator command, function owner, partition owner, partition maintenance), schemas `app` and `audit`, rights; change files 1 and 2 (D-95); organization and platform context; AT-193 trials in a separate test database. **No audit table and no partition function** (D-92) |
| Records | ADR-004 (D-84, with conditions), ADR-006 (D-85, with conditions), **ADR-005 core (`PROPOSED`; revision accepted by D-88)**, ADR-005A (`PROPOSED`) |
| Decisions | D-72, D-80, D-81, D-84, D-85, D-88, D-92, D-93, D-95 |
| Open questions | OQ-3 (D-92), OQ-4 (D-93), OQ-5 (D-72): answered. **AQ-1:** is D-88 the final judgment of the ADR-005 core? |
| Requirements | FR-ORG-004/1 to /4, FR-AUD-002/1, FR-AUD-004/11 |
| Tests | AT-107 (part), AT-121, AT-180 (roles and rights), AT-193 |
| Security | Least rights; no program account is superuser or bypasses row rules (function owner as listed exception); partition maintenance never a member of the owner; `PUBLIC` rights removed; fixed `search_path` |
| NOT VERIFIED | **L-1, L-2, L-3** must be tried **before** the local setup is built. NV-1 to NV-6, NV-8, NV-9 (NV-10 an assumption) are tried by AT-193 **inside** part 3; they block part 7, not part 3 |
| Remaining | AQ-1 (ADR-005 core); L-1 to L-3; permission to run Docker and PostgreSQL for trials; image of PostgreSQL 18.7 available (not checked) |
| **Status** | **`BLOCKED BY ADR`** (AQ-1) and **`BLOCKED BY EVIDENCE`** (L-1 to L-3) |

## 4. Part 4 — Migrations

| Item | Content |
|---|---|
| Scope | Own small Liquibase program in the same build (D-94); never at server start; migration account; change files 1 and 2 (D-95); result checked; server waits for the right structure version |
| Records | ADR-006 (D-85), ADR-004 (D-84) |
| Decisions | D-85, D-94, D-95 |
| Open questions | OQ-6 (D-94), OQ-7 (D-95): answered |
| Requirements | NFR-DEPLOY-002 (later) |
| Tests | "An empty and an earlier database reach the same state"; AT-107 (part) |
| Security | The application account cannot change the structure |
| NOT VERIFIED | NV-6 matters only for part 7 (D-85) |
| Remaining | Needs the database and the accounts of part 3 (order of D-33) |
| **Status** | **`BLOCKED BY EVIDENCE`** through part 3; otherwise its own decisions are complete |

## 5. Part 5 — Health

| Item | Content |
|---|---|
| Scope | One route `/health` over TLS, without details and without sign-in; 503 when not healthy; no `/readiness` and no `/live` (D-91, D-96) |
| Records | ADR-001, ADR-002, ADR-009; ADR-024 `DEFERRED` (D-89) |
| Decisions | D-89, D-91, D-96 |
| Open questions | OQ-8 (D-89), OQ-9 (D-96): answered |
| Requirements | NFR-OBS-002 |
| Tests | AT-099 |
| Security | No internal details; TLS only |
| NOT VERIFIED | None |
| Remaining | Needs the database of part 3 for the database check. Finding F-3 (readiness versus liveness) is recorded. |
| **Status** | **`BLOCKED BY EVIDENCE`** through part 3 for the database check. The route without it could be built after part 1. |

## 6. Summary

| Part | Status |
|---|---|
| 1 | `PARTIALLY READY` |
| 2 | `PARTIALLY READY` |
| 3 | `BLOCKED BY ADR` (AQ-1), `BLOCKED BY EVIDENCE` (L-1 to L-3) |
| 4 | `BLOCKED BY EVIDENCE` (through part 3) |
| 5 | `BLOCKED BY EVIDENCE` (through part 3) |
| 6 to 10 | Not permitted (D-10) |
| Frontend, agent | `NOT IN M1` (D-78, D-81) |

## 7a. Update after D-98 to D-103 (2026-12-24)

Details and evidence: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md`. The table of §6 is the earlier result.

| Part | New status | Reason |
|---|---|---|
| 1 | `PARTIALLY READY` | Versions available (checked); Java distribution not chosen (D-100); module link list is the first step of the part (D-82) |
| 2 | `PARTIALLY READY` | As part 1 |
| 3 | `BLOCKED BY ADR` (D-98) and `BLOCKED BY EVIDENCE` (AT-193 has no specification) | L-1 to L-3 were tried; the delivery to server and Liquibase is NOT VERIFIED |
| 4, 5 | `BLOCKED BY EVIDENCE` through part 3 | Unchanged |

## 7b. Update after D-107 to D-114 (2026-12-24)

| Part | Status | Remaining before building |
|---|---|---|
| 1 | `CONDITIONALLY READY` | Archive of D-103 made and checked on independent storage. **Update (eighth answer):** namespace `uz.classguard` decided (D-112); M1 links decided (D-108); the Product Owner authorized part 1 under the condition that all gates are met; D-103 is not met, so no code was started. |
| 2 | `CONDITIONALLY READY` after part 1 | As part 1; part 1 built; steps of AT-194 to AT-198 written (D-114) |
| 3 to 5 | Unchanged (§7a) | ADR-005 core (D-98); AT-193 specification |

U-1 to U-6 decided (D-107 to D-112); N-1, N-2, N-2b corrected (CH-629 to CH-631); D-113 permissions decided. No test has run.

## 7c. M1 part 1 built (2026-12-24)

Built after the Product Owner removed the external-medium condition of D-103 (CH-646). **Not reviewed by the Product Owner yet.**

| Item | Result |
|---|---|
| Code | `server/`: one Gradle project (wrapper 9.9.4 with checksum), Spring Boot 4.2.1, packages `uz.classguard.<module>.api` and `.internal` for platform, identity, organization, audit (D-112). No business logic. |
| Configuration and secret files | Checked before the web server exists (D-105, D-113); secrets as values refused (AT-197). This is part 2 content, built together with part 1. |
| Local database | `database/compose.yaml` (PostgreSQL 18.7 only, D-81); **not started**; no role, schema, or migration (part 3 stays blocked by D-98). Liquibase not added (D-94: never at server start; part 4). |
| Tests | 69 run on 2026-12-24 with `./gradlew test`, 69 passed, 0 skipped. AT-080 only in part (TLS 1.2 and 1.3, no plain answer, test authority per run; TLS 1.0 and 1.1 not tried). AT-086 only the module part. AT-194 to AT-198 have tests in code; their rows in ACCEPTANCE_TESTS are still not written (D-114). |
| Not added | Spring Security, Testcontainers, JDBC driver, Liquibase: no part 1 or 2 code needs them yet. |

## 7d. Review of M1 part 1 (2026-12-24)

| Item | Result |
|---|---|
| Tests | 83 run with `./gradlew cleanTest build` in one process: 83 passed, 0 skipped (69 earlier, 14 added; the 8 earlier fixture tests were replaced by 10 rule-specific ones) |
| AT-080 | TLS 1.0 and 1.1 refused, TLS 1.2 and 1.3 work, checked with openssl as an outside client; a control proves that this openssl can still offer TLS 1.0 and 1.1. **Open for the Product Owner:** a plain HTTP request on the HTTPS port gets the fixed plaintext answer `HTTP/1.1 400` of Tomcat ("requires TLS"); nothing is served and nothing is redirected. Whether this meets "no plain interface" (NFR-SEC-001) is not decided here. |
| Corrected | (1) The owner check used `user.name`, which `-Duser.name` can change; it now compares the numeric owner with the user id of the process (`/proc/self`) and refuses if that cannot be read. (2) The secret guard refused the path variable `CLASSGUARD_SECRETS_DIR` (found in a real run); names ending in `-dir`, `-directory`, `-path` are now treated as paths. |
| Local runner | Run for real with fake random secrets (removed afterwards): Ubuntu OpenJDK 21, port only on 127.0.0.1:8443, certificate checked against the test authority of the run, no secret in process arguments, environment, or log; stop with Ctrl+C (exit 130) and with SIGTERM removes the TLS directory and leaves no process; unsafe file or directory modes and a missing secret directory refuse the start with exit 1. |

## 7e. M1 part 1: final status (2026-12-24)

**M1 part 1: `ACCEPTED`** (Product Owner decision D-115 resolved the last condition). Part 2 and later parts are **not** started; each needs a separate permission.

| Criterion (readiness plan §1, part 1) | Result |
|---|---|
| Starts and stops cleanly | Met: `ServerStartupTest`; real run of `server/scripts/run-local.sh`, stop with Ctrl+C and SIGTERM (§7d) |
| AT-080 | `ACCEPTED` (D-115) |
| AT-086 (part) | Module part met. The rest belongs to part 9 ("AT-086 (local)") and to CI in M2 (D-45, D-87); it does not block part 1 |
| List of permitted module links (D-82) | Written (D-104, D-107 to D-112) and checked by ArchUnit |
| TLS with a local test authority (D-79, D-90, D-91) | Met: new authority per run, outside the repository, key deleted after signing, no plain port |

**NFR-SEC-001 ("All traffic uses TLS 1.2 or later. Plain HTTP is not served … In M1 no plain port exists at all, and there is no fallback to HTTP"):** met. Only one listener exists, and it is TLS; TLS 1.0 and 1.1 are refused; the plain request on the TLS port is not served, only refused with the fixed 400 (D-115); no redirect, no fallback. The text of NFR-SEC-001 is unchanged.

**Remaining, not blockers of part 1:** rest of AT-086 (part 9, M2); identity, organization, audit are still empty, so their module rules have nothing to check yet; parts 3 to 5 still need the ADR-005 core (D-98) and the AT-193 specification; nothing is committed or pushed, so the work exists only on this computer.

## 7f. Acceptance audit of M1 part 2 (2026-12-24)

**Audit result: all mandatory tests PASS. Status of part 2: acceptance by the Product Owner pending** (this audit does not set `ACCEPTED`). Part 3 is not started.

| Test | Result |
|---|---|
| AT-194 | PASS |
| AT-195 | PASS |
| AT-196 | PASS |
| AT-197 | PASS |
| AT-198 | PASS |
| AT-199 | OPTIONAL; reading after replacement PASS; effect on a connection NOT VERIFIED |

Evidence: `./gradlew cleanTest build` once, in one process: **95 tests, 95 passed, 0 failed, 0 skipped**; build successful.

**Finding and correction:** one secret file could serve both database accounts through a hard link: the files were compared by path. Now they are compared with `Files.isSameFile`, which uses device and inode, and the start is refused (regression test `applicationAndMigrationMayNotShareOneFileThroughAHardLink`). Severity: low (local only; against D-105 "one secret file per account").

**Not blockers of part 2, recorded:**

- Delivery of the secrets to the database connection (part 3) and to Liquibase (part 4) stays NOT VERIFIED until they exist.
- `spring.datasource.url` is not checked yet, because no data source exists; part 3 must check it as the own keys are checked (no credentials inside).
- Two files with the same content cannot be told apart.
- Only two non-secret defaults exist: `127.0.0.1` and `8443`.

## 7g. Decision package for M1 part 3 (2026-12-24)

**Status: `READY FOR PRODUCT OWNER DECISION`.** Package: `docs/implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`. Nothing was built, started or tried; part 3 is not started.

| Topic | Result |
|---|---|
| Part 2 | The instruction states `ACCEPTED`; §7f records "pending"; no decision ID yet (P3-0) |
| ADR-005 core (D-98) | Still `PROPOSED`. Recommendation: variant B, approval with corrections A5-1 to A5-3 and A5-7. A5-4 (the server reads the migration secret) is decided separately (P3-3, P3-11) |
| AT-193 | Full specification written (§11), `PROPOSED`. In the repository AT-193 is the NV experiment, not a connection test (C-2) |
| Connection tests | AT-200 to AT-205 proposed (§12), IDs not reserved |
| Facts | PostgreSQL 18.7 is current, supported until 2030-11-14; image `postgres:18.7` **not present** on this computer; HikariCP 7.1.0 in the BOM, not named in readiness §3 |
| Contradictions | C-1 to C-12 (§13.2), none hidden |
| Independent review | Separate reviewer: 26 points (4 high, 17 medium, 5 low), all corrected in the package (§14.6); no status set without authority |
| Backup (D-103) | No blocker of part 3; NFR-REL-002 unchanged; effects listed (§13.3) |
| Blocked | Part 3 code until D-98, P3-0 to P3-13 and the separate permission to start; part 7 until the AT-193 results |

## 7h. M1 part 3: final decision resolution (2026-12-24)

**Part 2: `ACCEPTED`** (D-116, explicit decision of the Product Owner).

**Part 3: `READY FOR PRODUCT OWNER DECISION`; implementation `BLOCKED`** until D-98, P3-1 to P3-17 (P3-15 to P3-17 from §B21) and the separate permission to start. Package: `docs/implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`, Part B (valid where it differs from Part A).

| Topic | Result |
|---|---|
| Contradictions | C-1 to C-16. Closed with evidence:<br>• C-1 (D-116);<br>• C-12 (package corrected);<br>• C-13 (register corrected).<br>The others are open for a decision, a later part, or a correction (§B3) |
| ADR-005 core (D-98) | `PROPOSED`; recommendation B, confirmed by the second check (§B4) |
| AT-193 | Specification with SQL (§B17.2), `PROPOSED`; every point `NOT RUN` |
| Connection tests | AT-200 to AT-204 mandatory; AT-205 optional; IDs not reserved |
| Second independent review | §B20 |
| Nothing run | No image, container, database, role, migration, dependency, or code |

## 7. State of the points checked

| Point | State |
|---|---|
| Conditions of ADR-001, 002, 004, 006, 009, 026 | Entered. Done: A-4 (CH-571). Open: module list (part 1), Java distribution and versions (start), NV-6 (before part 7) |
| ADR-005, ADR-005A | Core `PROPOSED` with an accepted revision; ADR-005A rules with their own states |
| D-78 to D-81 | Unchanged |
| OQ-1 to OQ-9 | All answered (D-89 to D-96; OQ-5 by D-72) |
| NV-1 to NV-6, NV-8, NV-9 | **NOT VERIFIED** |
| NV-10 | Assumption |
| NV-7 | Not related to M1 parts 1 to 5 (K-22) |
| L-1 to L-3 | **NOT VERIFIED** |
| AT-099, AT-193 | Planned or existing; **not run** |
