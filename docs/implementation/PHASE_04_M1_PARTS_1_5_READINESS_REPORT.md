# ClassGuard — Readiness of M1 Parts 1 to 5

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Basis | D-10 (second answer), D-78 to D-81 (register §1.6); `PHASE_04_IMPLEMENTATION_READINESS.md` §1, §1.1, §3; `docs/architecture/ADR_M1_APPROVAL_ASSESSMENT.md` |
| Result | **No part is ready to be built.** Every part depends on at least one decision record without a final judgment, and D-10 forbids that work before the judgment. After the judgment, parts 1, 2, 4, and 5 have no known further blocker. Part 3 also has open questions and NOT VERIFIED points. |
| Nature | Assessment of documents. Nothing was built or tested. |

Each part is judged on its own: a part is not "ready" because another part is.

## 1. Matrix

### Part 1 — Server start

| Item | Content |
|---|---|
| Scope | One program, one build, module check; TLS with a local test authority (D-79) |
| Decision records | ADR-001, ADR-002, ADR-009, ADR-026 (local check) |
| Decisions | D-03, D-08, D-32, D-33, D-34, D-44, D-78, D-79 |
| Open points (K) | None |
| Requirements | NFR-SEC-001, NFR-MAINT-001, NFR-MAINT-003 |
| Acceptance tests | AT-080; AT-086 (part: module check) |
| Security dependencies | D-79: the key of the test authority is never in the repository; no production certificate or configuration; isolated environment only |
| External dependencies | Gradle 9.9.4 through the wrapper with a checksum; Spring Boot 4.2.1; ArchUnit 1.5.1. Availability not checked in this step |
| Open questions | OQ-1: where the key of the test authority is kept outside the repository. OQ-2: plain-HTTP redirect in M1 or no plain port (NFR-SEC-001 allows the redirect) |
| Blockers | Final judgment of ADR-001, 002, 009, 026 |
| **Status** | **`BLOCKED BY ADR`** |

### Part 2 — Configuration

| Item | Content |
|---|---|
| Scope | All values checked at the start; secrets only from files or environment; a missing or wrong value prevents the start and names the key, never the value. **Note (2026-12-24):** "or environment" is superseded by D-105 and D-113 (files only); the text is kept as history. |
| Decision records | ADR-001, ADR-002 |
| Decisions | D-33, D-44 |
| Open points (K) | None |
| Requirements | NFR-SEC-003 (secrets outside the code) |
| Acceptance tests | Criterion of the readiness plan; AT-081 only in part 8 and later |
| Security dependencies | No secret, `.env`, or key in the repository (rule of this step) |
| External dependencies | None |
| Open questions | None |
| Blockers | Final judgment of ADR-001, 002 |
| **Status** | **`BLOCKED BY ADR`** |

### Part 3 — Database connection and accounts

| Item | Content |
|---|---|
| Scope | One-time setup of all accounts (application, migration, retention, operator command, function owner); organization and platform context; one test table; test mark possible. Addition from D-72 and D-80: partition owner and partition account with the two functions |
| Decision records | ADR-004, ADR-005, ADR-006 |
| Decisions | D-32, D-44, D-64 (proposal), D-72, D-80, D-81 |
| Open points (K) | K-24 affects only the later use of the partition rules (part 7); K-6 to K-11 are not needed here |
| Requirements | FR-ORG-004/1 to /4, FR-AUD-002/1, FR-AUD-004/11 |
| Acceptance tests | AT-107 (part, finished after part 7), AT-121, AT-180, AT-193 (planned experiment) |
| Security dependencies | Least rights; no account of the running server is a superuser or bypasses row rules; the partition account is never a member of the owner; `EXECUTE` removed from `PUBLIC`; fixed `search_path`. **NV-1 to NV-6 stay NOT VERIFIED until AT-193 has run (D-80).** |
| External dependencies | PostgreSQL 18.7 image in Docker Compose (availability not checked); an administrator account for the one-time setup |
| Open questions | **OQ-3:** the two partition functions create parts of the audit tables, but the audit tables are built only in part 7. What does part 3 build before that: only the roles and rights, or also the functions? **OQ-4:** how the administrator credential of the local database is provided without any secret in the repository (D-81, rule of this step). **OQ-5:** ADR-005 finding A-5a, the owner of the audit tables |
| Blockers | Final judgment of ADR-004, 005 (recommended `REVISE`), 006; OQ-3, OQ-4 |
| **Status** | **`BLOCKED BY ADR`**; partition part also **`NOT VERIFIED`** |

### Part 4 — Migrations

| Item | Content |
|---|---|
| Scope | Liquibase as a separate command with its own database user, never at server start; forward-only SQL files; usage data off |
| Decision records | ADR-006, ADR-004 |
| Decisions | D-32, D-33 |
| Open points (K) | None |
| Requirements | NFR-DEPLOY-002 (later) |
| Acceptance tests | "An empty and an earlier database reach the same state" (readiness plan) |
| Security dependencies | Own migration account; the server has no right to change the structure |
| External dependencies | Liquibase 5.0.5 |
| Open questions | **OQ-6:** packaging of the separate step (finding A-6). **OQ-7:** the test "earlier database" needs at least two published change files; which ones in part 4? |
| Blockers | Final judgment of ADR-006 and ADR-004; OQ-6 |
| **Status** | **`BLOCKED BY ADR`** |

### Part 5 — Health and readiness

| Item | Content |
|---|---|
| Scope | `/health` without internal details; health of the database |
| Decision records | ADR-001, ADR-002, ADR-009 (TLS). ADR-024 only if `/health` belongs to the OpenAPI file (OQ-8). ADR-025 (logs, measurements) is listed for M1 as a whole, not for part 5 |
| Decisions | D-33 |
| Open points (K) | None |
| Requirements | NFR-OBS-002 (a stopped database reported within 30 seconds, without details and without sign-in) |
| Acceptance tests | AT-099 |
| Security dependencies | No internal details in the answer |
| External dependencies | Database of part 3 |
| Open questions | **OQ-8:** is `/health` part of the OpenAPI file (ADR-024)? **OQ-9:** "readiness" is named in the title of the part but has no own criterion; is there one route or two? |
| Blockers | Final judgment of ADR-001, 002, 009; OQ-8 |
| **Status** | **`BLOCKED BY ADR`** |

## 2. Summary

| Part | Status | After the judgment of the records |
|---|---|---|
| 1 | `BLOCKED BY ADR` | Ready to ask for permission; answer OQ-1 and OQ-2 first |
| 2 | `BLOCKED BY ADR` | Ready to ask for permission |
| 3 | `BLOCKED BY ADR`, partition part `NOT VERIFIED` | Needs OQ-3, OQ-4, and the revision of ADR-005; AT-193 runs inside part 3 |
| 4 | `BLOCKED BY ADR` | Needs OQ-6 |
| 5 | `BLOCKED BY ADR` | Needs OQ-8 |
| 6 to 10 | Not permitted (D-10) | — |

`NOT IN M1`: frontend and web console (D-78), agent, devices, backups, production (D-35).

Analysis of OQ-1 to OQ-9 with variants and recommendations: `PHASE_04_OPEN_QUESTIONS_DECISION_PACKAGE.md` (all still `OPEN`).

## 3. Open decisions that do not affect parts 1 to 5

K-6 to K-11, K-22, K-23, D-52 v2, D-77 (part 8); K-24 (part 7); D-67 (slice); D-68, D-69, F3 and C-1, D-35 (pilot). They stay open and were not touched.
