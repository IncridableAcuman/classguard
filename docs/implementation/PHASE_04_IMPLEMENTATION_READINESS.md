# ClassGuard — Phase 04 Implementation Readiness

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | Content of M1 and of the slice (§1, §6): `APPROVED` (D-33, extended by D-39, D-40, D-44, D-45, and D-49). Modules (§2): `APPROVED` (D-34). Target versions (§3): `APPROVED` as targets (D-32). Additions to M1 (§1.1): `APPROVED` by F-2 (D-71); their content follows D-70, D-72 to D-74, and D-76 (`APPROVED WITH CONDITIONS`); the second answer adds D-75 (F1 levels N, S, Z) and D-77 (K-21), both `APPROVED WITH CONDITIONS`. **The extended content is not final.** The rest is `PROPOSED`. **No permission to build (D-10).** |
| Readiness | **NOT READY to start.** Conditions: §8 |

## 1. First milestone (M1): foundation

Goal: a small, tested server on the developer's computer. It contains no device functions.

| Order | Part | Content | Finished when |
|---|---|---|---|
| 1 | Server start | One program, one build, module check; TLS with a local test authority (D-79: isolated environment only, its private key never in the repository, no production certificate or configuration; D-90: new for each run; D-91: no plain port); list of permitted module links (D-82) | Starts and stops cleanly; AT-080, AT-086 (part) |
| 2 | Configuration | All values are checked at the start. The server and Liquibase read secrets only from files; no secret is accepted from an environment variable; no secret in a command argument, a log, or Docker metadata; secret files outside the repository, files 600, directory 700, with the start checks of D-113 (D-105, D-113) | A missing or wrong value prevents the start and names the key, never the value; AT-194 to AT-198 mandatory, AT-199 recommended (D-114). **Audit 2026-12-24:** AT-194 to AT-198 PASS, AT-199 OPTIONAL; **accepted by the Product Owner (D-116, 2026-12-24)**; earlier text: "acceptance by the Product Owner pending" (`PHASE_04_M1_FINAL_READINESS_REPORT.md` §7f, §7h) |
| 3 | Database connection | One-time setup of the accounts of part 3: application (login) and migration (`NOLOGIN` until part 4); organization and platform context. **D-121 (2026-12-25):** retention, operator command, function owner and the partition roles are created only in the part that first needs them (variant B, phased). The server has only the application account (D-119) | Checked with one test table; AT-107 (part) is finished after part 7. ~~The setup can set the test mark.~~ Moved to part 8 (D-123). **Accepted by the Product Owner (D-125, 2026-12-25)**; AT-193 stays `PROPOSED` until NV-6 (part 4) |
| 4 | Migrations | Liquibase as a separate command with its own database user, never at server start; an own small program of the same build (D-94); the real change files of parts 3 and 4 (D-95) | An empty and an earlier database reach the same state. **Accepted by the Product Owner (D-126, 2026-12-25)**; system user `classguard-migrate` still to be created (O-1) (`PHASE_04_M1_PART_4_ACCEPTANCE_REPORT.md`) |
| 5 | Health and readiness | `/health` without internal details; the only health route, over TLS (D-91, D-96); "readiness" means the answer of `/health` | AT-099. **Accepted (D-128, 2026-12-25)** (`PHASE_04_M1_PART_5_ACCEPTANCE_REPORT.md`; AT-099: 5.0 s) |
| 6 | Logging | Structured, with request number; no secrets; measurement of failed and overloaded sign-ins | AT-071 (part), finished after part 8. **Implemented 2026-12-25 (structured lines, request number, allow-list), accepted (D-129)** (`PHASE_04_M1_PART_6_ACCEPTANCE_REPORT.md`); sign-in measurement in part 8 |
| 7 | Data model with organization | Organization, user, session, known browser, invitation, operator account, session, and setup link, failed sign-in, both audit chains, jobs, structure version; forced row rules; relations contain the organization; creation of an organization inside the server | AT-013 (without a route), AT-019, AT-020 (database part), AT-107 (part). **Implemented 2026-12-25, accepted (D-130)** (`PHASE_04_M1_PART_7_ACCEPTANCE_REPORT.md`); function 2 waits for K-19 |
| 8 | Sign-in foundation | Sign-in name of the organization, address, password; session; operator sign-in (account created directly in the test data); limits; overload with a limited queue, measured on the developer computer (D-58); known browser; canonical form; sign-out; protection against forged requests; permission check for every route; separate test build; deletion of failed sign-ins (own program and account; started by command and in tests); OpenAPI file for these routes with a contract test of the server | AT-001 to AT-003 (API only; AT-001 ends with `GET /api/v1/me`), AT-004 (build part), AT-006, AT-007, AT-012, AT-021 (part), AT-081 (part), AT-084 (API part), AT-101, AT-113  **Implemented 2026-12-25, accepted (D-136)** (`PHASE_04_M1_PART_8_ACCEPTANCE_REPORT.md`) |
| 9 | Automated tests | §5, with scans for secrets and weak dependencies. **CI on GitHub starts only with M2, after separate permission to push (D-45).** | One local command runs everything; AT-086 (local). The sizes named in D-60/K-4 and D-68 are measured and reported. **Implemented 2026-12-25, accepted (D-139)** (`PHASE_04_M1_PART_9_ACCEPTANCE_REPORT.md`); small-disk tests wait for D-68/D-70/K-4 (D-142) |
| 10 | Local instructions | Setup, start, test, reset of the local database | A clean computer works by following the text |

**Not in M1:** devices, agent, web console, second factor, policies, releases, backups, hosting.

**Order matters:** 7 comes before 8, because sign-in is the first function that needs the rules between organizations.

### 1.1 Additions from D-60 (F-2, D-71)

The ten parts, their order, and "Not in M1" of D-33 stay unchanged. The additions make parts 3, 6, 7, 8, and 9 larger; no part is added, and nothing of the slice or the pilot moves into M1. **The extended content is not final.** Stages of the tests: `ACCEPTANCE_TESTS.md` §3.1; only the M1 part of a test belongs here.

| Part | Additional content | Decision | Additional tests (M1 part only) |
|---|---|---|---|
| 3 → 7 (D-121) | **Moved by D-121 (2026-12-25): the partition roles are created in part 7, with the audit tables; part 3 keeps only the AT-193 trials.** Original text: setup of the partition owner (no sign-in) and the partition account with least rights, own system user and own credential, separate from the application and Liquibase accounts (`DATABASE_ARCHITECTURE.md` §3.1); the audit schema and its rights; AT-193 trials in a separate temporary PostgreSQL instance (D-99). **No partition function in part 3:** the two functions are built in part 7 (D-92) | D-72, D-80, D-92 (NV-1 to NV-6 stay NOT VERIFIED until the planned experiment AT-193) | AT-107 (part), AT-180 (roles and rights; the function part in part 7) |
| 6 | Telemetry: hourly records in an own store with an own bounded quota and 90 days, apart from the audit log, never in the reserve, without secrets; a full telemetry store never stops a security action; counting of 503 answers in memory, one record per hour and kind (F-7); missing summaries; failures of the partition run; measurement of sizes with warnings | D-60/6, D-65, D-70, D-76 | AT-145, AT-179, AT-183 |
| 7 | Audit tables divided by month (§5.1 of the database architecture), with the two partition functions (D-92, from part 3): parts, keys, indexes, creation, closing, retention inside the oldest part. Limits of D-60/1 and /3 for each log and the server; share of existing accounts **inside** the limit; share of existing accounts **inside** the limit of each organization's own log, bounded, never from another organization, never taken by normal records (F-4); marks and summaries of 15-minute UTC windows; important events stored with the change in one transaction; lifecycle of parts with a safe S after a failed creation | D-60/1 to /3, /7, /8, D-72, D-73, D-74, D-75, K-12, K-17 | AT-141, AT-142, AT-143, AT-152 (existing events), AT-153, AT-156, AT-163, AT-169 (existing events), AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 (without restore) |
| 8 | F1 with levels N, S, Z (FR-AUD-004/12): sign-in 503 in S and Z, never a session or token; sign-out and ending sessions in S with storing before success, 503 in Z; the same 503 while the table for counting is full (F-7); password step answers only after its records are stored, the same 503 for correct and wrong passwords (K-21); no record of an unknown account (K-12) | D-60/5 (F1), D-66, D-72, D-75, D-76, D-77, K-12, K-16 | AT-144 (F1), AT-145, AT-149 (measurement), AT-150, AT-151, AT-155, AT-157 (F1), AT-178, AT-181, AT-182 |
| 9 | Local tests of storage exhaustion with a small test disk or test limits, for audit storage, parts, table for counting, and telemetry; measurement of record size, growth, the sizes of K-4, K-17, D-68, the telemetry quota, and start and end marks of F1; report with proposed values. **Measured values are proposals, not decisions.** | D-60/K-4, D-68, D-70, D-73, D-75 | AT-144 (F1), AT-161, AT-176, AT-182, AT-183 |

**K-12 to K-17 in M1:** K-12 (AT-155, AT-163), K-16 (AT-169 for existing events), K-17 (AT-142, AT-170, AT-171). K-13 and K-14 have no M1 part (slice and later); K-15 needs the second factor (pilot).
**K-18 to K-20:** no requirement is approved; nothing of them is added to M1. They stay `OPEN` and need their own check.
**D-75 (F1) and D-77 (K-21):** answered with conditions; entered as FR-AUD-004/12 and FR-IAM-001/8. Open findings for part 8: K-22 and K-23; for part 7: K-24. **If variant 3 for K-22 is approved** (`docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md`), part 8 gets two transactions per sign-in and part 7 a counted row per log and window in the audit storage, and the planned tests AT-184 to AT-193 move into M1. This is not entered before the decision.
**Effect on D-33:** larger parts 6 to 9, one more database account and one role without sign-in in part 3, 29 more tests (M1 parts) in the local command. This is an extension of the content, not a change of the ten parts. The Product Owner approved it with F-2; the texts it relies on are not final.

## 2. Server modules

One program with modules (modular monolith). No microservices, no Kubernetes, no message queue. Nothing is created yet. Details: `docs/architecture/BACKEND_ARCHITECTURE.md` §2.

| Suggested | Assessment | Components of the architecture | First needed |
|---|---|---|---|
| identity | Good. Users, sign-in, sessions, limits, recovery | B-IAM | M1 |
| organization | Good. Organizations, suspension | B-ORG | M1 |
| audit | Good. Other modules may only add records | B-AUDIT | M1 |
| platform | **Too broad.** Only technical basis: configuration, database access, health, jobs. No business rules, otherwise it becomes a place for everything | B-STORE, B-JOBS, B-OPS, B-CLI, B-HTTP (basis) | M1 |
| device | Good. State, connection, facts, revocation | B-DEVICE, B-MON, B-INV | Slice |
| enrollment | Good. Tokens and first credential | B-ENROLL | Slice |
| policy | Good, but later | B-POLICY | After the Windows port |
| notification | **Do not create.** Customer alerts belong to Release 2; the operator alert comes from an outside check | — | Release 2 |

**Missing in the suggestion:** tasks and agent releases (B-TASK, B-RELEASE). Tasks are added with the first task type, releases when updates are built.

**Permitted use**

```mermaid
flowchart TD
    enrollment --> device
    policy --> device
    enrollment --> identity
    device --> organization
    identity --> organization
    organization --> audit
    device --> audit
    identity --> audit
    identity --> platform
    organization --> platform
    audit --> platform
```

Only approved direct dependencies are permitted; using the API of a module through a transitive dependency is forbidden; no module reaches the `internal` package of another; each dependency is checked by ArchUnit (D-104, D-108, D-112). Approved after the graph above: identity → audit (D-107); arrows to `platform.api` only per approved module (D-108). Each module owns its tables. Status: modules `APPROVED` (D-34); rules `APPROVED` or `APPROVED WITH CONDITIONS` (register §1.9, §1.10).

## 3. Development environment

Checked on 2026-12-24 against official sources (§9). Installed versions were read on the developer's computer.

| Tool | Recommendation | Installed | Reason |
|---|---|---|---|
| Java | **21** (Temurin, now 21.0.13.1) | 21.0.13.1 | Supported until September 2031. Java 25 would also work, but gives no needed advantage. |
| Spring Boot | **4.2.1** | — | Supports Java 17 to 27. End of support according to endoflife.date: 2027-12-31. |
| Libraries | Versions set by Spring Boot 4.2.1: Spring Security 7.2.1, Tomcat 11.0.30, Liquibase 5.0.5, PostgreSQL driver 42.7.15, HikariCP 7.1.0 (connection pool of `spring-boot-starter-jdbc`; read in the BOM on 2026-12-24; its use needs P3-4), JUnit 6.1.3, Testcontainers 2.0.5 | — | Do not set own versions; Spring Boot selects them to fit |
| Gradle | **9.9.4**, only through the wrapper with checksum | 4.4.1 (system) | Spring Boot needs 8.14 or later. The system version is unusable. |
| PostgreSQL | **18.7** | 18.1 | Liquibase names 18 as verified. 19.0 is new and not named. Same version in development and operation. |
| Go (agent) | **1.27.5** | 1.26.0 | Newest supported version; needed only for the slice |
| Node.js | **24** (now 24.24.0) | 24.13.0 | Supported until April 2028 |
| React | **19.3.1** | — | Current version |
| Vite, Vitest, Playwright | 8.4.6, 5.1.2, 1.66.1 | — | Work with Node.js 24 |
| TypeScript | **5.9.3, not the newest 7.1.2** | — | The checked generator for API types demands 5.x, and the code checker demands less than 6.1 |
| Generators for the protocol | `openapi-typescript` 7.13.0; `oapi-codegen` 2.9.0 for Go | — | One OpenAPI file is the source. Behavior with our file is NOT_TESTED. |
| Module check | ArchUnit 1.5.1 | — | Independent of Spring |
| Scans for secrets and weak dependencies | **gitleaks 8.30.1, osv-scanner 2.8.1** (D-138), Docker images pinned by digest | — | Chosen in part 9 (D-138): free, no library in the build; run by `scripts/check.sh` |
| Docker Compose | Only for local development (approved) | 5.0.1 | Runs only the local database; no server, console, or agent service (D-81). The server runs in a local JVM. The method for operation is open (D-35). |

**These are approved target versions (D-32), not final versions.** They become final only after the conditions in `docs/product/PRODUCT_OWNER_DECISION_PACKET.md` §4.4.

**Rules**

- Liquibase runs as a separate step with its own account, never at the start of the server. Only SQL files that move forward are used. Its usage data are switched off.
- React, Go, and their tools are not installed for M1. Confirmed by D-78 (frontend not in M1) and D-81.
- Database access uses plain SQL through Spring instead of an object mapper. Row rules and relations with the organization stay visible. ADR-006 `APPROVED WITH CONDITIONS` (D-85), not final; earlier text: `PROPOSED`
- The organization is set only inside a transaction. A call outside a transaction is an error.
- The computer has 7.7 GB of memory. One database container and one build at a time are realistic.

**Changing versions:** versions are read again on the first day of Phase 04; only corrections within the same line are taken without a new decision.

**To check in the foundation:** the additional library that Spring Security needs for Argon2id; second factor by authenticator app needs own code (not in the slice).

## 4. Trial: device sign-in with Java

The review demanded this check. It ran with Java 21.0.13.1 and the server Tomcat 11.0.27 **without Spring**, using libraries already on the computer. The program was deleted.

| Case (TLS 1.2 and 1.3) | Result |
|---|---|
| Console without certificate | Works |
| Agent address without certificate | Refused during connection |
| Agent with its own certificate | Works; identified by its key |
| Unknown key | 401 |
| Revoked, on an open connection | Next request 401 |
| Revoked, on a resumed connection | 401 |
| Expired certificate | **Accepted by TLS**; expiry must be checked in the database, as planned |
| Different names in connection and request | 400 with the default setting |

- **The setting `strictSni` must stay on.** Without it, a connection to the agent address could call the console address.
- With a session resumed under another name, the name check did not refuse the request. The device identity was still the genuine one, but **each route must check the kind of sign-in itself**, and not rely on the address.
- The setup was later also tested inside Spring Boot 4.2.0 (`docs/product/PRODUCT_OWNER_DECISION_PACKET.md` §4.3). It must be repeated with 4.2.1.

## 5. Tests

| Type | Checks | Method | From |
|---|---|---|---|
| Unit | Rules without database: limits, states, times | JUnit with a controlled clock | M1 |
| Integration | Modules with a real database | Testcontainers with PostgreSQL 18.7; no replacement database | M1 |
| Migration | Empty → new; earlier → new; checksums unchanged | Own test group | M1 |
| Isolation | Every table refuses rows without organization; every route with foreign identifiers gives 404; accounts and rights equal the list | Runs with the **real application account**, never as administrator. A new table or route without a test fails the build. | M1 |
| Sign-in | Equal refusals, limits, session end, forged requests | API | M1 |
| Security regression | One permanent test for each corrected finding | Name contains the finding, for example AR-27 | M1 |
| Agent | Service, offline behavior, key protection | Clean virtual machine with Ubuntu 24.04 | Slice |
| End to end | The nine steps of §6 | Playwright and real agent | Slice |

**Builds never run in parallel.** Two Gradle builds in the same folder can overwrite results.

- One command runs all tests; a lock file refuses a second build.
- Parallel execution in Gradle is off; one test process.
- Each test uses its own organization; the order of tests must not matter.
- A test that sometimes fails is a defect. It is not simply repeated.
- An AI assistant must not start a build while another one runs.

## 6. First vertical slice

Starts only after M1. Second factor and automatic update are missing, so it runs **only on the developer's own devices in an isolated test environment** (`SECURITY_ARCHITECTURE.md` §2.2). AT-011 (part) grows with every step that adds a route.

| Step | Requirements | Tests | Corrections needed (CR: entered; PA: text open) |
|---|---|---|---|
| 1. Operator creates an organization | FR-IAM-008, FR-ORG-001, FR-IAM-007 | AT-011 (part), AT-013, AT-100, AT-132 | CR-01, PA-15 |
| 2. Owner signs in | FR-ORG-002, FR-IAM-001, FR-IAM-003, FR-IAM-004 | AT-001 to AT-003, AT-006, AT-007, AT-016 (part), AT-113, AT-114 | CR-01, CR-03, CR-07, CR-24 |
| 3. Owner enrolls a Linux device | FR-DEV-001, FR-AGENT-001 | AT-022, AT-023, AT-035 | — |
| 4. Device receives a unique identity | FR-DEV-002, FR-AGENT-002, FR-AGENT-003 | AT-024, AT-025, AT-037, AT-039, AT-126 | PA-11 (MR-08, MR-09) |
| 5. Device reports its status | FR-MON-001, FR-AGENT-005, FR-INV-001 | AT-042, AT-052, AT-057 | CR-11, CR-12, CR-28 |
| 6. Owner sees online or offline | FR-MON-002, FR-ADM-001 | AT-058, AT-075, AT-124 | PA-14. CR-15 is entered, but "being checked" can be built before the pilot. |
| 7. Owner revokes the device | FR-DEV-004 | AT-028 | CR-09, CR-35 |
| 8. Device cannot authenticate again | FR-DEV-004, FR-DEV-002 | AT-029, AT-126 | PA-11 (MR-09) |
| 9. Audit log shows the lifecycle | FR-AUD-001 to FR-AUD-003 | AT-070 to AT-072, AT-074 (part) | CR-39, PA-31 |

**Difference from `MVP_DEFINITION.md` §6:** there, the organization is created by hand. Steps 1 and 2 are additional work but remove a contradiction (PA-28): until then the slice could create an operator without a task. Approved with D-33 and entered in `MVP_DEFINITION.md` §6.

**Proposed small steps:** M1 foundation → M2 organization and sign-in in the console → M3 enrollment and identity → M4 status → M5 revocation and audit → demonstration.

## 7. Rules for one developer with an AI assistant

- One small change at a time, with its tests; the developer reads every change to sign-in, isolation, device identity, or audit.
- The AI does not approve its own security code.
- No new library without a reason and a check.
- No paid service through the first slice.

## 8. What prevents the start

| No. | Condition | State on 2026-12-24 |
|---|---|---|
| 1 | Decisions on MVP, technology, direction, and foundation | 41 decisions `APPROVED`; D-60 to D-66 `APPROVED WITH CONDITIONS`, not final. K-1 to K-5 and K-12 to K-17 are answered, and their texts are entered as `PROPOSED`. **Open for M1 parts 7 to 9:** the independent check (`docs/implementation/PHASE_04_D60_INDEPENDENT_REVIEW_PACKAGE.md`) and K-22, K-23 (SRS §11.3). K-7, K-8, K-10 (behavior), K-11, F1 in M1, and K-21 are answered with conditions by D-74, D-76, D-70, D-75, and D-77 (§1.1). |
| 2 | The 44 corrections are in SRS, stories, and tests | **Entered** (`docs/product/PHASE_04_PREPARATION_REPORT.md` §3) |
| 3 | Text for the findings of the first slice | **Open:** PA-11, PA-14, PA-15, and PA-31 need approval. PA-28 and PA-48 were entered with D-33. In addition N-1 and N-2 (SRS §11.2) before the functions are built. |
| 4 | Architecture describes Java and Spring Boot; AR-06, AR-07, AR-11, AR-12, AR-16, AR-21, AR-23, AR-26, and AR-27 are corrected | **Entered as text;** not approved |
| 5 | Independent check of the changed documents | See `PHASE_04_FINAL_READINESS_AUDIT_V2.md` and `PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md` |
| 6 | Final approval of the decision records needed for M1 and the slice | **Partly answered:** ADR-001, 002, 004, 006, 009, 026 `APPROVED WITH CONDITIONS` (D-82 to D-87), not final; ADR-005 revision accepted (D-88); ADR-024 deferred (D-89). Open: final judgment of the ADR-005 core; ADR-010, 012, 013, 014, 015, 025 for later parts. Earlier: open (D-08 approved only the direction). Assessment of the eight records for parts 1 to 5, recommendations only: `docs/architecture/ADR_M1_APPROVAL_ASSESSMENT.md` |
| 7 | Permission to start | **Answered with conditions for M1 parts 1 to 5 only** (D-10, second answer, register §1.6); parts 6 to 10 not permitted; no code before the ADR approval gate is closed. First answer: "not permitted for now" |

**Not blockers for M1**

| Topic | Latest point |
|---|---|
| Device certificates with the final version of Spring Boot | First step of M3 |
| Method for operation (D-35) | Preparation of the pilot |
| Recovery of an operator (D-57, `DEFERRED`); not part of M1 or the slice | Before the second factor |
| Waiting time and queue of sign-in confirmed on the real server (D-58) | Pilot |
| Reserve for important events (F3), full storage, and return to normal: built and tested (D-60/5, D-66) | **Mandatory before the pilot,** with a tried way to free the reserve on the server (D-60/K-3) |
| Size limits of the server log and of the table for counting failures (D-68) | Pilot; measured in M1 |
| **Revoking a device when storage is used up and nobody can sign in (D-69, `OPEN`)**; written steps and AT-172 | **Blocker before the pilot** |
| K-6, K-18, and K-19 (SRS §11.3) | Before F3 is built |
| K-9 (SRS §11.3) | Before the slice |
| F1 in the first slice (D-67, `OPEN`); in M1 it is permitted only for local tests; its behavior in M1 is FR-AUD-004/12 (D-75, with conditions) | Before the slice |
| Windows versions (D-28) | Windows milestone |
| Clean Ubuntu virtual machine | M3 |
| Windows test environment | Windows port |
| Backup and restore | Pilot |
| Budget, law, outside review by a person | Pilot |

**Risk outside this plan:** all documents since the first commit exist only on one computer. A commit needs the permission of the Product Owner; it was refused for this step.

## 9. Sources

| Topic | Source |
|---|---|
| Spring Boot requirements | docs.spring.io, "System Requirements" (page for 4.2.0) |
| Library versions | Maven Central, `spring-boot-dependencies` 4.2.1 |
| Gradle and Java | docs.gradle.org, "Compatibility Matrix"; services.gradle.org |
| Liquibase and PostgreSQL | docs.liquibase.com, PostgreSQL page for Community 5.0.4 |
| End of support | endoflife.date (not an official source of the makers) |
| JavaScript packages and their conditions | registry.npmjs.org |
| Go | go.dev/dl |

Compatibility was read from these sources. The tools were **not** installed or built together (NOT_TESTED).
