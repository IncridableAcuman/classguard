# ClassGuard — Phase 04 Final Readiness Audit

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Scope | Documents only. No code, dependency, database schema, Docker, or CI file was created or changed. |
| Method | Two independent AI reviewers (backend and architecture; frontend and API), script checks, and a check of the main claims against the source text |
| Overall status | **BLOCKED** |
| Newer document | `PHASE_04_FINAL_READINESS_AUDIT_V2.md` contains the valid statuses. This report shows the state before D-36 to D-49 were approved and entered. |
| Update | §9 and §10 were changed on 2026-12-24 after initial decisions of the Product Owner; the overall status is the same |
| Phase 04 | Not started. D-10 is answered with "not permitted for now." |

**Meaning of the statuses**

| Status | Meaning |
|---|---|
| READY | Building can follow the text |
| CONDITIONALLY READY | Small, named corrections are missing |
| NOT READY | Important text is missing, but it can be written without a decision |
| BLOCKED | A decision of the Product Owner is needed first |

All proposals in this report are `PROPOSED`. Nothing was entered in another document, and nothing was approved.

## 1. Overall readiness

| Part | Status | Main reason |
|---|---|---|
| Product scope and first slice | CONDITIONALLY READY | Scope is approved (D-01, D-33); some additions need confirmation |
| Requirements | BLOCKED | PA-11, PA-14, PA-15, PA-31, and new gaps in §4 |
| Architecture | CONDITIONALLY READY | The design fits the decisions; details are missing |
| Backend, foundation (M1) | BLOCKED | RA-01, RA-03, RA-06, RA-07 |
| Frontend | BLOCKED | PA-14; missing routes, fields, and screens |
| Security | BLOCKED | §7 |
| Tests and traceability | CONDITIONALLY READY | IDs are complete; two permission tests are missing in the slice |
| Permission to start | BLOCKED | D-10 |

**The design itself has no critical error.** The gaps are missing or unclear texts. If building started now, the developer or an AI assistant would have to invent security rules.

**Repository at the start of the audit:** branch `main`, one commit `e7ce375`, 12 changed and 39 untracked files, all in `docs/`. No other process changed a document during the audit. All work since the first commit exists only on this computer.

## 2. Approved decisions

Valid list: `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`.

| Topic | Decisions |
|---|---|
| Scope and slice | D-01, D-02, D-27 (B), D-33 |
| Technology | D-03 Java 21 with Spring Boot; D-04 Go agent; Liquibase as a separate step with its own database user; Docker Compose only for local development |
| Access and recovery | D-05, D-20, D-21, D-23 |
| Device behavior | D-07, D-25, D-26 |
| Data safety | D-06, D-22 |
| Architecture | D-34 (seven modules); **D-08 only as a direction; D-32 only as target versions** |

**No decision record (ADR) is finally approved.** The script and both reviewers found no decision that is marked `APPROVED` without a basis.

## 3. Open decisions

The Product Owner is the owner of every decision below.

### 3.1 Points returned to the Product Owner

| Point | Result of this audit | Depends on | Blocks |
|---|---|---|---|
| N-1: password and second-factor recovery | Confirmed. The link ends after 1 hour, but the second reset works after 24 hours. | FR-IAM-002, FR-IAM-005, FR-IAM-009; AT-112 | Password reset. **Not M1 or VS-1.** |
| N-2: recovery contact for the operator | Confirmed. No route shows owner or contact. | FR-IAM-006, FR-IAM-007/3; AT-010, AT-112 | Operator recovery. **Not M1 or VS-1.** |
| N-3: access state after a restore | Confirmed. The requirement names only revocations and disabled users. | NFR-REL-002; AT-103, AT-129, AT-140; D-31 | Pilot |
| N-4: sleeping or disconnected device | Confirmed. It concerns only changes and updates. In the device list, "offline" for a sleeping device is correct (FR-MON-002). | FR-POL-005, FR-AGENT-008, FR-AGENT-009; AT-127 | Policies and updates |
| N-5: mixed protection state | Confirmed. "On" is not defined for several firewall profiles or disks. | FR-INV-002; AT-136 | Health data |
| PA-11: revoked device enrolls again | Text ready | FR-DEV-002, FR-DEV-004; AT-126 | VS-1, steps 4 and 8 |
| PA-14: open page never times out | Rule ready, but **scope too small:** see RA-19 | FR-IAM-004, FR-ADM-001; AT-124 | VS-1, step 6 |
| PA-15: first invitation cannot be issued again | Rule ready, but **no route exists:** see RA-20 | FR-ORG-001, FR-ORG-002; AT-132 | VS-1, step 1 |
| PA-31: event list incomplete | Text ready; one more event is missing: RA-18 | FR-AUD-001; AT-070 | VS-1, step 9 |
| AT-013, AT-016 | The slice builds invitations and unique sign-in names. The tests are not in the approved list. | FR-ORG-001/1 and /4, FR-ORG-002/2 and /3 | VS-1, steps 1 and 2 |
| Additions in `PHASE_04_PREPARATION_REPORT.md` §6.3 | Entered in the requirements, but not confirmed. **Relevant for M1 and VS-1:** the new criteria FR-IAM-003/4 and /5, FR-ORG-001/4, FR-ORG-002/4 (AT-113, AT-114). The others concern later functions. | — | M1 and VS-1 for these four |
| D-35: production and on-premise method | `OPEN`, correctly recorded. No text states a method as decided. | D-11, D-13 | Pilot preparation only |

### 3.2 Other decisions without an answer

D-09, D-11 to D-19, D-24, D-28 to D-31. None blocks M1 or VS-1. D-28 is needed before the Windows milestone; the others before the pilot or later.

## 4. Blocking findings

"RA" is a new number of this report. **PO** means that a decision or confirmation of the Product Owner is needed. Without PO, it is a correction of a document.

### 4.1 The three gaps that were checked separately

**RA-10: The first operator cannot use the setup link**

| Field | Content |
|---|---|
| Problem and cause | The server command creates a link, and the person must set a password with it. No route accepts this link. The invitation route is only for invited persons. The route was forgotten when the command was specified. |
| Source | SRS FR-IAM-008, main flow 3; SRS §6.2 (no route); `BACKEND_ARCHITECTURE.md` §9 and `DATABASE_ARCHITECTURE.md` §3 (command has no database account) |
| Affected | FR-IAM-008/2 and /3; ADR-005; AT-100, AT-114 |
| Proposed correction | `POST /api/v1/operator-setup/complete` with `token` and `password`; answer `nextStep`. "It only completes an account that the server command created. It never creates one." Expired and used links get one neutral refusal. Own database account for the command: only operator tables, setup links, and platform audit. |
| Product Owner | **Yes.** A new public route in a sensitive place; it must fit criterion 2, "No network interface can create an operator account." |
| Blocker | **VS-1, step 1.** Not M1, which uses test data. |

**RA-11: `GET /api/v1/me` does not name the organization**

| Field | Content |
|---|---|
| Problem and cause | The answer contains only `user`, `role`, `permissions`, and `notices`. The console cannot show in which organization the user works, and cannot recognize an operator safely. The values of `role` are not listed. |
| Source | SRS §6.2 (row GET `/api/v1/me`); SRS §5 |
| Affected | FR-IAM-007, FR-ORG-004, FR-ADM-001; ADR-024; AT-001, AT-011, AT-114 |
| Proposed correction | Add `organization` (`id`, `name`, `signInName`; empty for operators), the four fixed values of `role`, and `sessionEndsAt`. The organization is only for display and never sent back as a choice (SRS §6.1). |
| Product Owner | No. No new data for the user, no changed right. |
| Blocker | **VS-1, step 2** (console) |

**RA-09: Permission tests AT-011 and AT-012 are not in the slice**

| Field | Content |
|---|---|
| Problem and cause | Every route of the slice depends on FR-IAM-007, but neither the plan nor the test list names this requirement. The slice was chosen by visible functions, and US-006 has no VS-1 mark. |
| Source | `ACCEPTANCE_TESTS.md` §2 and §3; `PHASE_04_IMPLEMENTATION_READINESS.md` §6; SRS FR-IAM-007 |
| Affected | FR-IAM-007/1 to /3; US-006; AT-011, AT-012 |
| Proposed correction | **AT-012 completely, already in M1:** it proves that a route without a permission stops the build. **AT-011 in part, in VS-1:** all existing routes with Platform Operator, Owner, and without a session. The other two roles follow later. Add FR-IAM-007 to the plan and mark US-006 "part." |
| Product Owner | **Yes.** It extends the list approved with D-33. |
| Blocker | **M1** (AT-012) and **VS-1** (AT-011, part) |

### 4.2 Blockers for the foundation (M1)

| ID | Problem and cause | Source | Affected | Proposed correction | PO | Blocks |
|---|---|---|---|---|---|---|
| RA-01 | **Two answers to the same case.** A reached sign-in limit gives "the same neutral message," but the general rule demands 429 with a waiting time. | SRS FR-IAM-003 and NFR-SEC-005; `SYSTEM_ARCHITECTURE.md` §6 | AT-002, AT-006, AT-083, AT-113; ADR-014 | **A (recommended):** always 401 with the same body; the page always says that waiting 15 minutes can be needed. **B:** 429 with a waiting time, equal for known and unknown accounts. | **Yes** | M1 part 8 |
| RA-02 | **"Separate test build" is not described.** M1 also has no second factor, so it needs this build already for session tests. | SRS FR-IAM-002; `SECURITY_ARCHITECTURE.md` §2; readiness plan §1 | AT-004, AT-007; routes with "V" in SRS §6 | The normal program contains no code that opens a session without the factor. An own build part supplies it, with `insecure-test` in the name and a warning at the start. CI refuses it in a normal program. Only there, "V" is not checked. | Confirm | M1 part 8 |
| RA-03 | **The data model of M1 is smaller than its tests need.** Missing: operator account, known browser, sign-in failure, platform audit chain, structure version. Sign-in failures contain addresses but have no retention time. | Readiness plan §1, part 7; SRS §7.1 | FR-IAM-001/3, FR-IAM-003; NFR-PRIV-001; AT-002, AT-003, AT-006, AT-113 | Add these entities to part 7. Sign-in failure: protected hash of the account, address, time; kept 24 hours. | **Yes** (retention) | M1 part 7 |
| RA-04 | **The list of rights does not exist.** The text says that every table is listed with context and exact rights, but only "yes/no" is given. | `DATABASE_ARCHITECTURE.md` §2 and §3 | FR-ORG-004; ADR-005; AT-107, AT-121 | Table for M1: context, read, add, change, delete for each account; returned columns of each early lookup | No | M1 parts 3 and 7 |
| RA-05 | **Connection, cookies, and origin check are incomplete.** M1 has no part for TLS, although the cookie demands it. Names of the cookies, separation of operator and user, a missing `Origin` header, and the "fixed security headers" are not described. | Readiness plan §1; `SECURITY_ARCHITECTURE.md` §2 and §8; ADR-003, ADR-010 | NFR-SEC-001, NFR-SEC-006, FR-IAM-004; AT-007, AT-080, AT-101 | TLS with a local test authority in part 1. Two cookies with the prefix `__Host-`; both present: refused. Every changing request needs the exact origin; missing or different: 403. List of headers. | Confirm (TLS extends D-33) | M1 parts 1 and 8 |
| RA-06 | **The value of a known browser is not described:** form, several accounts, sign-out, end. | SRS FR-IAM-003; SRS §7.1 | FR-IAM-003/4; AT-113 | Own cookie, not readable by scripts, one value for each account. It stays after sign-out, gives no access, and ends after 90 days or a password change. | **Yes** (sign-out and password change) | M1 part 8 |
| RA-07 | **Form of sign-in name and address is not defined.** Uniqueness depends on capital letters and permitted characters. | SRS FR-ORG-001, FR-IAM-001; `DATABASE_ARCHITECTURE.md` §4 | FR-ORG-001/4, FR-ORG-002/4; AT-013, AT-114 | Sign-in name: `a` to `z`, `0` to `9`, `-`; 3 to 40 characters. Both are compared in lower case. | **Yes** (name cannot be changed later) | M1 part 7 |
| RA-08 | **Error codes are missing.** 401 means wrong password, ended session, or refused link. The answer after a suspension during a session is not defined. 409 can have several reasons. | SRS §6.1; `BACKEND_ARCHITECTURE.md` §4 | FR-IAM-001, FR-IAM-004, FR-ORG-001/2; ADR-024; AT-002, AT-007 | Code table in SRS §6.1, for example `sign_in_refused`, `session_ended`, `link_refused`, `old_revision`; also 500, 413, and refused origin. Suspension ends all sessions; the next request gets `session_ended`. | No | M1 part 8 |
| RA-12 | **Order and place of tests.** AT-080, AT-081, and AT-084 have no milestone. Parts 3 and 4 are tested before tables exist. AT-071 needs part 8. AT-001 expects a device list. AT-020 needs routes with identifiers. AT-086 needs CI and scanners, but none is named, and CI needs a push. | Readiness plan §1, §3, §5; ADR-026 | NFR-MAINT-001, NFR-SEC-003, NFR-SEC-008; the named tests | Assign each test to a part. In M1, AT-001 ends with `GET /me`; only the database part of AT-020 runs. Scans are part of the local test command. CI on GitHub starts after permission to push. | **Yes** (time of CI and push) | M1 part 9 |

### 4.3 Blockers for the first slice (VS-1)

| ID | Problem and cause | Source | Affected | Proposed correction | PO | Blocks |
|---|---|---|---|---|---|---|
| RA-13 | **Creating an organization fits no database context.** The platform context may never open customer rows, and the organization context needs an existing organization. The audit log for this action is not named. | `DATABASE_ARCHITECTURE.md` §3; `BACKEND_ARCHITECTURE.md` §3 | FR-ORG-001, FR-AUD-001; ADR-005, ADR-015; AT-013, AT-070, AT-114 | List of the only ways to open an organization context: session, sign-in, link, device key, enrollment token, jobs, and operator routes with `org.manage` for the named organization. Creation writes all records in one transaction. Record in the log of the organization **and** the platform. | **Yes** (which log) | Step 1 |
| RA-14 | **Form of secret links is not defined.** A secret in the path or query would reach logs and the browser history. | SRS FR-ORG-002, FR-IAM-008; `OBSERVABILITY_AND_OPERATIONS.md` §2 | FR-AUD-001/3, FR-IAM-004; AT-016, AT-071, AT-100 | The secret stands only after `#`. The page removes it from the address before any request and sends it only in a body. No referrer; no storage in the browser. | No | Steps 1 and 2 |
| RA-15 | **An invited owner does not learn the sign-in name.** It is needed for sign-in, but the answer contains only `nextStep`. It is also unclear whether accepting signs the person in. | SRS §6.2; MVP definition §6, step 2 | FR-ORG-002/1, FR-IAM-001; AT-015, AT-114 | Route that shows the organization, sign-in name, address, and end of the link to its holder. Accepting opens no session; sign-in follows. An open session in this browser ends first. | **Yes** | Step 2 |
| RA-16 | **Records about foreign access can reveal data.** They are written only for identifiers that exist elsewhere. No text names the log. In the log of the caller, this would show which identifiers exist. | `DATABASE_ARCHITECTURE.md` §3; SRS FR-ORG-004 | FR-ORG-004/2 and /3, FR-AUD-001; ADR-015; AT-020 | Only in the platform log, never in the log of either organization. A failed record causes a warning. | **Yes** | VS-1; AT-020 |
| RA-17 | **Rule for unknown device keys is missing, and two texts differ.** Devices make their own certificates, so TLS must accept unknown ones. SRS returns a "credential" at enrollment; the communication document returns identity and expiry. | `COMMUNICATION_ARCHITECTURE.md` §3 and §4; SRS §6.5; ADR-008, ADR-009 | FR-DEV-002, FR-AGENT-003; AT-024, AT-025, AT-037, AT-039 | "TLS accepts any self-made P-256 certificate and gives no permission." Three kinds of sign-in: session, known device key, enrollment. Answer: `deviceId`, `fingerprint`, `expiresAt`. Enrollment is added to the trial with 4.2.1. | No | Step 4 |
| RA-18 | **The refused sign-in of a revoked device is not in the event list,** although FR-DEV-003 demands a record. The audit list also has no `id` and no fixed action codes. | SRS §7.4, §6.3; FR-DEV-003 | FR-DEV-004, FR-AUD-001, FR-AUD-003; AT-029, AT-070, AT-074 | Add "device credential refused" to the text of PA-31. Unknown keys go to the platform log. Repeated refusals of one device are combined. Add `id` and action codes. | **Yes** (with PA-31) | Steps 8 and 9 |
| RA-19 | **PA-14 has a rule but no way to recognize automatic requests.** It must hold for every page that refreshes itself. | SRS §11.1; `BACKEND_ARCHITECTURE.md` §8 | FR-IAM-004/2, FR-ADM-001/3; ADR-010; AT-007, AT-124 | The console marks automatic requests with a header. They are checked completely but do not extend the session. | **Yes** (with PA-14) | Step 6 |
| RA-20 | **PA-15 has a rule but no routes.** | SRS §11.1, §6.2 | FR-ORG-001/1, FR-ORG-002; AT-132 | `POST /api/v1/organizations/{id}/owner-invitation`, 409 if an active owner exists. The organization list shows state and end of the owner invitation. `GET /api/v1/invitations` for owners. | **Yes** (with PA-15) | Step 1 |
| RA-21 | **Device answers are incomplete.** The detail route does not name name, state, connection, last contact, and version. The values of `connection` are not fixed; "stale" is additional. FR-ADM-002 is used in steps 5 and 9 but is not in the plan. | SRS §6.3; FR-MON-002; readiness plan §6 | FR-ADM-001, FR-ADM-002, FR-INV-001, FR-MON-002/3; AT-052, AT-058, AT-075 | Add the fields; `connection`: `online`, `offline`, `never_connected`, `checking`; `stale` separately; server time in lists. Add FR-ADM-002 (facts and history only) to the plan. | **Yes** (only the extended plan) | Steps 5 to 9 |
| RA-22 | **The console cannot show the agent address,** which the person needs for the installation. | SRS FR-AGENT-001; §6.3 | FR-AGENT-001, FR-DEV-001; ADR-009; AT-035 | Add `agentAddress` to the answer for a new token | No | Step 3 |
| RA-23 | **The console has no design:** no list of screens, folders, libraries, or test types | `BACKEND_ARCHITECTURE.md` §8 and §9; readiness plan §5; ADR-003 | FR-ADM-001/4, FR-IAM-007; AT-075, AT-084 | Add the content of §6 of this report to a frontend architecture document | No; a library needs a written reason | M2 |
| RA-24 | **Password rules are incomplete:** source of the list of common passwords, and behavior when all four calculations are busy | SRS FR-ORG-002/3; `SECURITY_ARCHITECTURE.md` §2 | AT-016; ADR-012 | Fixed file delivered with the server; wait at most 2 seconds, then 503 for everyone | No | Step 2 |

### 4.4 Not blocking

| ID | Problem | Source | Affected | Proposed correction | PO | Latest point |
|---|---|---|---|---|---|---|
| RA-25 | An operator who forgets the password is locked out. In the slice, the password is the only credential. | SRS FR-IAM-008; PA-50 | AT-100 | Move PA-50 to the first slice. Until then, a new test installation is the way out. | **Yes** | VS-1 (recommended) |
| RA-26 | The right of the function owner is too small: it needs a right to create in its schema. | `DATABASE_ARCHITECTURE.md` §3 | ADR-005; AT-107 | Own schema for lookups; no general right to run them | No | During M1 |
| RA-27 | No route returns the secret for registering the second factor. Use of a recovery code is not described. | SRS §6.2 | FR-IAM-002; ADR-011; AT-004, AT-005 | Route that starts the registration; permitted code types at sign-in | Confirm | Before the second factor |
| RA-28 | The daily deletion works per organization. Platform records, operator sessions, and sign-in failures would never be deleted. | `DATABASE_ARCHITECTURE.md` §3 | FR-ORG-005; ADR-013; AT-021 | Additional run in the platform context | No | Before the pilot |
| RA-29 | The module for tasks is planned "when updates are built," but inventory requests and retirement need it earlier. | `SYSTEM_ARCHITECTURE.md` §5 | FR-INV-001/4, FR-DEV-005; ADR-001 | "With the first task type" | No | Before tasks |
| RA-30 | No database account for checks after a restore | `BACKEND_ARCHITECTURE.md` §9; `DATABASE_ARCHITECTURE.md` §3 | NFR-REL-002; ADR-023; AT-103 | Add an account and its rights | No | Before the pilot |
| RA-31 | Small differences between texts: see §4.5, rows 6 to 8 | — | ADR-001 | As named there | No | With the next correction |

### 4.5 Contradictions between documents

| No. | Text A | Text B | Solved by |
|---|---|---|---|
| 1 | FR-IAM-003: same neutral message | NFR-SEC-005: 429 with waiting time | RA-01, Product Owner |
| 2 | Database §3: platform context never opens customer rows | FR-ORG-001: the operator creates an organization | RA-13 |
| 3 | SRS §6.5: enrollment returns a credential | Communication §4: identity and expiry | RA-17 |
| 4 | SRS §6: revoke and create need "V" | Test plan §2: no repeated verification in the slice | RA-02 |
| 5 | FR-ADM-001/3: "while the page is open" | Backend §8: "while the page is visible" | RA-19: refresh at once when the user returns |
| 6 | ADR-001: the MVP has seven modules | System §5: tasks and releases become own modules later | RA-31: "starts with seven modules" |
| 7 | System §5: server commands belong to `platform` | Readiness plan §2: not named | RA-31: add B-CLI |
| 8 | Backup review: method "is not approved" | Register: D-06 and D-22 approved | RA-31: note that the review shows the earlier state |
| 9 | SRS FR-ORG-003: "effective on the next request" | Same requirement: sessions are ended | PA-33, already recorded |

The reviewers disagreed on RA-01: one recommended answer A, the other answer B. This report recommends A, because it follows the approved text of FR-IAM-003 and reveals less.

## 5. Backend readiness

| Area | Status | Reason |
|---|---|---|
| Module boundaries | CONDITIONALLY READY | Seven modules (D-34) and the interfaces between them are possible. Missing: who may open an organization context (RA-13). |
| Package structure | READY | One package for each module; build check planned |
| API contract | BLOCKED | RA-01, RA-10, RA-15, RA-20; also RA-08, RA-11, RA-21, RA-22. The OpenAPI file is written after these answers. |
| Database model | BLOCKED | RA-03 and RA-07 need answers; RA-04 is missing text |
| Security configuration | BLOCKED | RA-01, RA-06; also RA-02, RA-05, RA-17 |
| Migration strategy | CONDITIONALLY READY | Liquibase, separate step, and separate user are clear. RA-26 is small. |
| Unit and integration tests | CONDITIONALLY READY | Method is clear; RA-09 and RA-12 are missing |

**Decision records**

| ADR | Fits requirements and decisions? |
|---|---|
| 002, 004, 006, 007, 011, 012, 016, 017, 018, 020, 021, 024, 025 | Yes; no conflict found |
| 001 | Yes; wording (RA-31) |
| 003 | Yes; headers and console design missing (RA-05, RA-23) |
| 005 | Direction yes; contexts and rights incomplete (RA-04, RA-13) |
| 008, 009 | Yes; rule for unknown keys missing (RA-17) |
| 010 | Yes; separation of cookies missing (RA-05) |
| 013 | Yes; platform deletion missing (RA-28) |
| 014 | Affected by RA-01 |
| 015 | Yes; log for two events open (RA-13, RA-16) |
| 019 | Yes; end of a stolen key is not decided (AR-17) |
| 022 | `OPEN`, fits D-35 |
| 023 | Yes; N-3 open |
| 026 | Yes; time of CI open (RA-12) |
| 027 | `DEFERRED`, fits D-09 |

**None is ready for final approval as a whole.** For M1, these records are needed: 001, 002, 004, 005, 006, 010, 012 to 015, 024 to 026. The slice also needs 003, 007, 008, 009, 017, 018, and 021.

## 6. Frontend readiness

There is no frontend architecture document. The whole console is described in five points of `BACKEND_ARCHITECTURE.md` §8.

| Area | Status | Exists | Missing |
|---|---|---|---|
| Application structure | NOT READY | React, TypeScript, static files | Screens, addresses, folders |
| Authentication flow | BLOCKED | FR-IAM-001 to FR-IAM-004 | RA-01, RA-06, RA-10, RA-14, RA-15 |
| Organization context | NOT READY | Comes only from the session | RA-11 |
| Navigation by role | CONDITIONALLY READY | Permission table; server decides | Table of screens and permissions; functions that are not built stay hidden |
| API client | NOT READY | Types from OpenAPI are planned, not tested | RA-08; the OpenAPI file |
| State management | BLOCKED | Refresh every 15 seconds | PA-14 and RA-19 |
| Error handling | NOT READY | Common error format | RA-08; text for each case |
| Components | CONDITIONALLY READY | Device values only as text; keyboard rule for the list; language files | Keyboard rule for all pages; special characters in device names; time zone |
| Tests | CONDITIONALLY READY | Vitest and Playwright as targets | Console tests in the plan; accessibility check |

**Proposed screens of the slice** (`PROPOSED`)

| Step | Screen | Permission | Routes | Gap |
|---|---|---|---|---|
| 1 | Operator setup | Setup link | — | RA-10 |
| 1 | Operator sign-in | None | `operator-session`, `me` | RA-01 |
| 1 | Organizations: list, create, link shown once | `org.manage` | `organizations` | RA-20 |
| 2 | Accept invitation | Invitation link | `invitations/accept` | RA-14, RA-15 |
| 2 | Sign-in and sign-out | None; session | `session`, `me` | RA-01, RA-11 |
| 3 | Enrollment tokens: list, create, shown once | `device.enroll` | `enrollment-tokens` | RA-22 |
| 4 to 6 | Device list and device page | `device.read` | `devices`, `devices/{id}` | RA-19, RA-21 |
| 7 | Revoke, with reason | `device.manage` | `devices/{id}/revoke` | RA-02 |
| 8, 9 | Device history and audit log | `device.read`, `audit.read` | `devices/{id}/events`, `audit-events` | RA-18, RA-21 |

**Proposed rules for the console** (`PROPOSED`)

- The console makes no security decision. Data are loaded from the server and not stored in the browser.
- After `session_ended`, all data are removed from memory, refreshing stops, and the sign-in page opens.
- If refreshing fails, the last data stay visible with their age and a warning, never as an empty list.
- The console translates the error code. Unexpected errors show the request number.
- Tests cover at least: ended session during refresh, reached limit, hidden actions, hostile device names, and removal of the secret from the address.

## 7. Security readiness

| Topic | Status | Reason |
|---|---|---|
| Sign-in and session | BLOCKED | RA-01, RA-06, PA-14 |
| Second factor | CONDITIONALLY READY | Not in the slice; RA-27 before it is built |
| Password reset and recovery | BLOCKED | N-1, N-2, D-24. **Outside the slice.** |
| Permissions | CONDITIONALLY READY | Rule is clear; tests missing in the slice (RA-09) |
| Isolation of organizations | BLOCKED | RA-13, RA-16; also RA-04 |
| Enrollment and device identity | BLOCKED | PA-11; also RA-17 |
| Revocation | BLOCKED | Rule is clear; repeated enrollment (PA-11) and the record (RA-18) are open |
| Audit | BLOCKED | PA-31, RA-13, RA-16, RA-18 |
| Communication of agent and server | CONDITIONALLY READY | RA-17; the certificate trial must be repeated with 4.2.1 |
| Backup and restore | BLOCKED | N-3, D-31. **Needed for the pilot, not for the slice.** |
| Deployment | BLOCKED | D-35. **Needed for the pilot, not for the slice.** |
| Observability | CONDITIONALLY READY | Enough for the slice; PA-19, PA-21, PA-22 before the pilot |

**Dependencies of N-1 and N-2**

| Point | Must exist before | Is needed before |
|---|---|---|
| N-1 (password reset) | Second factor (FR-IAM-002), repeated verification (FR-IAM-005), audit | Any user outside the developer's own tests |
| N-2 (operator recovery) | The same, recovery contact, exception in FR-IAM-007/3, D-24 | Pilot |

**Not proven by tests:** everything about the product. Existing trials used Spring Boot 4.2.0 and PostgreSQL 18.1, not the target versions 4.2.1 and 18.7.

## 8. Tests and traceability

| Check (script) | Result |
|---|---|
| Functional requirements | 50; before the corrections 49; **none lost** |
| Non-functional requirements | 30; none lost |
| Routes and entities | None lost; 5 routes and 2 entities added |
| Acceptance criteria | 166; none removed; no priority changed |
| Tests | 120; none lost; 19 more are planned and `PROPOSED` |
| Criteria without a test, requirements without a story, circular dependencies | None |

**Limit:** the script proves that links exist, not that each test is complete.

**Changed wording:** 24 older criteria have a new wording; for two of them only a reference was added. They follow D-02, D-25, D-26, and D-27, or are small additions from the last review. Example: a release now stops at the first failure in small stages; before, at 2 devices or 5%.

**Requirements of the first slice**

| Group | Requirements |
|---|---|
| In the plan, with a test (20) | FR-IAM-001, FR-IAM-003, FR-IAM-004, FR-IAM-008, FR-ORG-001, FR-ORG-002, FR-DEV-001, FR-DEV-002, FR-DEV-004, FR-AGENT-001, FR-AGENT-002, FR-AGENT-003, FR-AGENT-005, FR-MON-001, FR-MON-002, FR-INV-001, FR-ADM-001, FR-AUD-001, FR-AUD-002, FR-AUD-003 |
| Tested, but not named in a step (9) | FR-ORG-004, NFR-SEC-001, NFR-SEC-002, NFR-SEC-003, NFR-SEC-006, NFR-SEC-008, NFR-MAINT-001, NFR-MAINT-003, NFR-OBS-002 |
| **Used, but without a test in the slice** | FR-IAM-007 (RA-09); FR-ADM-002, part (RA-21) |
| Left out on purpose | FR-IAM-002, FR-IAM-005 (separate test build) |
| Only partly needed | NFR-SEC-005: the limit for enrollment has no test in the slice. Acceptable on own devices. |

**Test list:** 35 approved. Waiting: AT-124, AT-126, AT-132. Proposed additions: AT-011 (part), AT-012, AT-013, AT-016 (links and passwords).

## 9. Order of work for the first slice

Every step ends with its tests. Nothing below starts before the permission D-10.

**Before any code**

1. The Product Owner answers §10.
2. The answers and the corrections without PO are entered in SRS, tests, and architecture.
3. A new independent check covers the changed parts for M1 and VS-1.
4. The Product Owner approves the needed decision records and gives the permission D-10.

**Foundation (M1), without console and agent**

| No. | Work | Finished when |
|---|---|---|
| 1 | Server start with TLS and a local test authority; module check | AT-080, AT-086 (part) |
| 2 | Configuration | Wrong value prevents the start |
| 3 | Database accounts and migration step | Empty database reaches the expected state |
| 4 | Tables of M1 with rights and row rules; platform and organization audit chains; creation of an organization with its invitation, without a route (`PROPOSED` way to run AT-013 here, D-39) | AT-013 (without the 409 answer), AT-019, AT-020 (database part), AT-107 (part) |
| 5 | Health and logs | AT-099 |
| 6 | OpenAPI file for sign-in; error codes | Contract test |
| 7 | Sign-in, session, limits, origin check; permission check | AT-001 to AT-003 (API), AT-006, AT-007, AT-012, AT-071 (part), AT-081 (part), AT-084 (API), AT-101, AT-113 |
| 8 | One command for all tests and scans; local instructions | A clean computer works by following the text |

**Slice**

| Milestone | Work | Steps | Finished when |
|---|---|---|---|
| M2 | Operator setup, organization, invitation, sign-in in the console | 1, 2 | AT-011 (part), AT-013 (complete, through the route), AT-016 (part), AT-100, AT-114, AT-132 |
| M3 | **First:** certificate trial with 4.2.1, including enrollment. Then tokens, agent, enrollment | 3, 4 | AT-022 to AT-025, AT-035, AT-037, AT-039, AT-126 (enrollment part) |
| M4 | Heartbeat, facts, device list, device page | 5, 6 | AT-042, AT-052, AT-057, AT-058, AT-075, AT-124 |
| M5 | Revocation, audit log, history | 7 to 9 | AT-028, AT-029, AT-070, AT-072, AT-074 (part), AT-126 |
| End | Complete demonstration on a clean virtual machine | 1 to 9 | All tests of the slice pass |

**Limit:** the slice has no second factor and runs only on the developer's own devices.

## 10. What the Product Owner must decide

**Updated on 2026-12-24** with the initial decisions D-36 to D-40. §1 to §8 still show the state of the audit, before these decisions. Details of every question: `docs/implementation/PHASE_04_DECISION_UPDATE_REPORT.md`. The question numbers did not change.

| State | Meaning |
|---|---|
| `INITIAL DECISION` | Decided by the Product Owner; exact text not yet entered |
| `PARTLY DECIDED` | One part is an initial decision, another part is open |
| `REVIEW REQUIRED` | Text exists, the Product Owner is still reviewing it |
| `OPEN` | No answer |

### 10.1 Before M1

| No. | Question | Answer or recommendation | State |
|---|---|---|---|
| 1 | What does a reached sign-in limit answer? (RA-01) | Always the same neutral 401; internal limits stay (D-36) | `INITIAL DECISION` |
| 2 | How long are failed sign-ins kept? (RA-03) | Recommended: 24 hours | `OPEN` |
| 3 | When does a known browser end? (RA-06) | Recommended: after 90 days or a password change; not at sign-out | `OPEN` |
| 4 | Which form does the sign-in name have? (RA-07) | `a` to `z`, `0` to `9`, `-`; 3 to 40 characters; never changed (D-37). **Open:** capital letters in e-mail addresses; capital letters typed in the sign-in name; `-` at the beginning or end | `PARTLY DECIDED` |
| 5 | Is the separate test build described correctly, and does TLS belong to M1? (RA-02, RA-05) | Recommended: yes to both | `OPEN` |
| 6 | Are AT-012 (M1) and AT-011 in part (VS-1) added? (RA-09) | Yes (D-39, D-40). The exact part of AT-011 needs confirmation. | `INITIAL DECISION` |
| 7 | When does CI on GitHub start? It needs permission to push. (RA-12) | Recommended: with M2; until then local checks | `OPEN` |
| 8 | Are the new criteria FR-IAM-003/4 and /5, FR-ORG-001/4, and FR-ORG-002/4 confirmed? | Recommended: yes | `OPEN` |
| 12 | Which log records the creation of an organization? (RA-13) **Moved here,** because AT-013 now belongs to M1 | Recommended: both logs | `OPEN` |

### 10.2 Before VS-1

| No. | Question | Answer or recommendation | State |
|---|---|---|---|
| 9 | Is the route for the operator setup permitted? (RA-10) | Only for an account of the server command; one use, limited time (D-38). **Open:** how long a used link is kept | `PARTLY DECIDED` |
| 10 | Are the texts for PA-11, PA-14, PA-15, and PA-31 approved, with RA-18, RA-19, and RA-20? | Texts unchanged. RA-18, RA-19, and RA-20 need an own answer. | `REVIEW REQUIRED` |
| 11 | May the holder of an invitation see organization, sign-in name, and address? Does accepting sign the person in? (RA-15) | Recommended: yes; no | `OPEN` |
| 13 | Which log records foreign access? (RA-16) | Recommended: only the platform log | `OPEN` |
| 14 | Are AT-013, AT-016 (part), and FR-ADM-002 (facts and history) added? (RA-21) | AT-013 to M1 and AT-016 in part to VS-1 (D-39, D-40). **Open:** FR-ADM-002 | `PARTLY DECIDED` |
| 15 | Is a forgotten operator password solved already in the slice? (RA-25) | Recommended: yes | `OPEN` |

### 10.3 Later

| Topic | Latest point |
|---|---|
| N-1, RA-27 | Before password reset; before the second factor |
| N-2, D-24 | Before operator recovery |
| RA-08, part: effect of a suspension on open sessions. §4.2 wrongly says that RA-08 needs no decision. | Before suspension is built |
| RA-24, part: answer when the server is overloaded at sign-in. §4.3 wrongly says that RA-24 needs no decision. | Before M1 part 8 |
| N-4, N-5 | Before policies, updates, and health data |
| Other additions in `PHASE_04_PREPARATION_REPORT.md` §6.3 | Before the function concerned |
| N-3, D-31, D-35, D-11, D-13 | Before the pilot |
| D-28 | Before the Windows milestone |

### 10.4 Separate permissions

1. **Final approval of the decision records,** after correction and a new check (D-08).
2. **Permission to start Phase 04 (D-10).** It is always a separate and explicit answer. Answers to other questions do not contain it.
3. **Commit and push.** Not permitted now. A saved copy of the documents outside this computer is recommended.
