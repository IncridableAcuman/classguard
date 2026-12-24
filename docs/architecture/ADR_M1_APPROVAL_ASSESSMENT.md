# ClassGuard — Assessment of the Decision Records for M1 Parts 1 to 5

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Basis | D-10 (second answer), D-78 to D-81 (`PRODUCT_OWNER_DECISION_REGISTER.md` §1.6); B-2 of `docs/implementation/PHASE_04_FINAL_IMPLEMENTATION_GATE_REPORT.md` |
| Records assessed | ADR-001, ADR-002, ADR-004, ADR-005, ADR-006, ADR-009, ADR-024, ADR-026 (version 1.3-draft of `ARCHITECTURE_DECISION_RECORDS.md`). Each text was read in full. |
| Nature | **Recommendations of the reviewer (AI) only.** No record is approved, and no status was changed: all eight stay `PROPOSED`. The final judgment belongs to the Product Owner. The reviewer is the same AI that wrote much of the text, so this is **not** an independent check. |
| Evidence | Documents only. Nothing was built, run, tested, or tried on PostgreSQL. |

## 1. Method

Each record was checked against the ten criteria of the instruction:

| No. | Criterion | Source |
|---|---|---|
| 1 | SRS | `docs/requirements/SRS.md` |
| 2 | Acceptance tests | `docs/requirements/ACCEPTANCE_TESTS.md` |
| 3 | Threat model | `THREAT_MODEL.md` |
| 4 | Security architecture | `SECURITY_ARCHITECTURE.md` |
| 5 | Backup and restore | NFR-REL-002, ADR-023 |
| 6 | Tenant isolation | FR-ORG-004, `DATABASE_ARCHITECTURE.md` §3 |
| 7 | M1 scope | `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` §1, §1.1, §3 |
| 8 | Clarity for building | — |
| 9 | Testability | — |
| 10 | Other records | — |

Rules for the recommendations:

- **APPROVE:** clear, no contradiction, enough evidence.
- **REVISE:** named points must be corrected.
- **REJECT:** contradicts architecture or security.
- **DEFER:** not needed for M1 parts 1 to 5 now, or not enough evidence.
- **INSUFFICIENT INFORMATION:** the text is not enough to judge.

## 2. Summary

| ADR | Title | Parts | Recommendation | Main reason |
|---|---|---|---|---|
| ADR-001 | Modular monolith | 1 (and all) | **APPROVE** | Clear; module check (ArchUnit) in part 1 |
| ADR-002 | Java 21 with Spring Boot, Go for the agent | 1 to 5 | **APPROVE** for the server; the agent part is judged again in M3 | D-03, D-04 approved; versions are targets (D-32) |
| ADR-004 | PostgreSQL 18 as the only database | 3, 4, 5 | **APPROVE** | One small wording fix (A-4) |
| ADR-005 | Shared tables, program checks, row-level security | 3 | **REVISE** | Approvable core mixed with unfinished proposals (D-64, D-72); ownership text differs from `DATABASE_ARCHITECTURE.md` §3 |
| ADR-006 | Written SQL, Liquibase as a separate forward-only step | 3, 4 | **APPROVE** | Clear and testable; NV-6 matters only in part 7 |
| ADR-009 | Separate names for console and agent, TLS in the server | 1, 5 | **APPROVE** for the M1 scope (console name, test authority, D-79) | Agent and production parts stay with M3 and D-35 |
| ADR-024 | One OpenAPI file, version in the path | None of 1 to 5 | **DEFER** to part 8 | Readiness plan puts the OpenAPI file into part 8 |
| ADR-026 | One repository with CI on GitHub | 1 (local check) | **APPROVE** for "one repository"; CI from M2 (D-45) | No push permission; most documents are not in git |

`INSUFFICIENT INFORMATION`: no record as a whole. Single points without enough text are named in §3 under "Missing evidence".

## 3. Assessments

### 3.1 ADR-001 — Modular monolith

| Field | Description |
|---|---|
| ADR ID | ADR-001 |
| Title | Modular monolith |
| Current status | `PROPOSED` (direction `APPROVED` by D-08) |
| Decision | One server program with seven modules (D-34); module rules enforced in the build (ArchUnit) |
| M1 dependency | Part 1 (one program, one build, module check); the base of all other parts |
| Requirements | NFR-MAINT-003 (clear modules); NFR-MAINT-001 (automatic checks) |
| Acceptance tests | AT-086 (part: forbidden module link blocked by the local command; CI only from M2) |
| Security impact | Fewer network paths. A break-in affects the whole program (stated in the record). Isolation does not depend on module bounds; it depends on ADR-005. |
| Operational impact | One build and one deployment; scales only as a whole |
| Contradictions | None found. D-34 names seven modules (identity, organization, audit, platform, device, enrollment, policy); M1 needs only some of them; the record does not demand that all seven exist in part 1. |
| Missing evidence | Which module dependencies are forbidden is not listed in the record (only "module rules"). The list belongs to part 1 and should be written before the ArchUnit rule. The design target of 1,000 devices is not tested (D-27) and is not relevant to M1. |
| Recommendation | **APPROVE** |
| PO decision | `OPEN` — waiting for the decision of the Product Owner |

Criteria:

| No. | Criterion | Result |
|---|---|---|
| 1 | SRS | Agrees |
| 2 | Tests | AT-086 (part) |
| 3 | Threat model | T-21 |
| 4 | Security architecture | Agrees |
| 5 | Backup | One database and one program make the backup simpler |
| 6 | Isolation | Neutral |
| 7 | M1 | Part 1 |
| 8 | Clarity | Clear except for the list of forbidden links |
| 9 | Testability | ArchUnit |
| 10 | Other records | Agrees with ADR-002 and ADR-013 |

### 3.2 ADR-002 — Java 21 with Spring Boot for the server, Go for the agent

| Field | Description |
|---|---|
| ADR ID | ADR-002 |
| Title | Java 21 with Spring Boot for the server, Go for the agent |
| Current status | `PROPOSED`; its two choices are `APPROVED` as D-03 and D-04 |
| Decision | Server in Java 21 with Spring Boot; agent in Go |
| M1 dependency | Parts 1 to 5 (server only). The agent is not in M1. |
| Requirements | NFR-SEC-008 (known weaknesses; tools for the scan are chosen in part 9); NFR-MAINT-001 |
| Acceptance tests | AT-086 (part); no test checks the language choice itself |
| Security impact | Memory-safe languages; Spring Security for access rules (needed from part 8); fixed versions of generators (from M2 and M3) |
| Operational impact | A Java runtime that needs its own updates; regular Spring Boot upgrades |
| Contradictions | None for M1. The record says "device sign-in worked inside Spring Boot 4.2.0"; it must be repeated with 4.2.1 in M3 (readiness plan §4). This does not affect parts 1 to 5. |
| Missing evidence | The target versions are approved only as targets (D-32): Spring Boot 4.2.1, Gradle 9.9.4 by the wrapper. Their availability was **not checked** in this step; the plan says to read them again on the first day. Installed: Java 21.0.13.1. The system Gradle 4.4.1 cannot be used. |
| Recommendation | **APPROVE** for the server. The agent part (Go 1.27.5; installed 1.26.0) is judged again before M3. |
| PO decision | `OPEN` — waiting for the decision of the Product Owner |

Criteria:

| No. | Criterion | Result |
|---|---|---|
| 1 | SRS | Agrees |
| 2 | Tests | — |
| 3 | Threat model | T-25 (supply chain) |
| 4 | Security architecture | Agrees |
| 5 | Backup | Neutral |
| 6 | Isolation | Neutral |
| 7 | M1 | Server only |
| 8 | Clarity | Clear |
| 9 | Testability | By the build |
| 10 | Other records | Agrees with ADR-001 and ADR-006 |

### 3.3 ADR-004 — PostgreSQL 18 as the only database

| Field | Description |
|---|---|
| ADR ID | ADR-004 |
| Title | PostgreSQL 18 as the only database |
| Current status | `PROPOSED` |
| Decision | One PostgreSQL database for all data; target version 18.7 (D-32) |
| M1 dependency | Parts 3, 4, 5 (connection, migrations, health of the database) |
| Requirements | FR-ORG-004 (isolation through row rules); NFR-OBS-002 (health with the database); NFR-REL-002 (backup, not in M1) |
| Acceptance tests | AT-019, AT-107 (part), AT-099 |
| Security impact | Row-level security as a second isolation layer (ADR-005) |
| Operational impact | One local service in Docker Compose (D-81); operation and backup are later (D-35, ADR-023) |
| Contradictions | **A-4 (wording):** the record says "the installed 18.1 is too old". 18.1 is the installed **client** (`psql`). Under D-81 the database runs in Docker Compose, so the server version comes from the image, not from the computer. It does not change the decision. |
| Missing evidence | Whether an image of PostgreSQL 18.7 is available was **not checked**. The PostgreSQL facts in `DATABASE_ARCHITECTURE.md` §3.2 are from the version-18 documentation, not tried. |
| Recommendation | **APPROVE**; correct A-4 in the next text version |
| PO decision | `OPEN` — waiting for the decision of the Product Owner |

Criteria:

| No. | Criterion | Result |
|---|---|---|
| 1 | SRS | Agrees |
| 2 | Tests | AT-099, AT-107 |
| 3 | Threat model | T-13, T-23 |
| 4 | Security architecture | Agrees |
| 5 | Backup | One database, one backup chain (ADR-023, not in M1) |
| 6 | Isolation | Enables ADR-005 |
| 7 | M1 | Yes |
| 8 | Clarity | Clear |
| 9 | Testability | Yes |
| 10 | Other records | Agrees with ADR-005, ADR-006, and ADR-013 |

### 3.4 ADR-005 — Shared tables with program checks and row-level security

| Field | Description |
|---|---|
| ADR ID | ADR-005 |
| Title | Shared tables with program checks and row-level security |
| Current status | `PROPOSED`; it also carries the proposals of D-64 and D-60/K-2, K-5, K-13, and the addition from D-72 |
| Decision | Shared tables; the organization is checked in the program and by forced row rules; separate database accounts; the context is set only inside a transaction; the real accounts are compared with a list (AR-06, AR-27) |
| M1 dependency | **Part 3** (all accounts, organization and platform context, test table); part 7 (forced row rules on all tables); D-80: partition owner and partition account in part 3 |
| Requirements | FR-ORG-004/1 to /4; FR-AUD-002/1; FR-AUD-004/11 (partition account) |
| Acceptance tests | AT-019, AT-020, AT-107 (part; finished after part 7), AT-121 (the server account cannot use other roles), AT-180 (partition account), AT-193 (planned experiment) |
| Security impact | High. This is the main protection against the most damaging error (RSK-15, T-13). The record states clearly that it does **not** protect against a taken-over server process (AR-23). |
| Operational impact | A database administrator creates the accounts once. More accounts and system users to manage, which matters for one operator (RSK-26). |
| Contradictions | **A-5a:** `DATABASE_ARCHITECTURE.md` §3 says that the migration account "owns the tables". §3.1 says that the partition owner owns the audit tables. ADR-005 and the §3 table do not state this exception. **A-5b:** the record says "CI compares accounts, functions, views, and rights with a list". CI starts only with M2 (D-45); in M1 a local command runs this check (readiness plan part 9). **A-5c:** the partition functions of D-72 and D-80 belong to part 3, but the audit tables, which they create parts for, belong to part 7. The text does not say what part 3 builds before those tables exist (open question OQ-3 of the readiness report). |
| Missing evidence | NV-1 to NV-6 (`DATABASE_ARCHITECTURE.md` §3.2), especially NV-3 (owner of a part created in a definer function) and NV-4 (row rules on direct access to a part). They stay **NOT VERIFIED** until AT-193 (D-80). The proposals of D-64 (operator command) are not final. |
| Recommendation | **REVISE.** Split the record into two parts. (1) The core: shared tables, forced row rules, context only in a transaction, separate accounts, comparison with a list. It can be judged now. (2) The additions of D-64, K-2, K-13, and D-72/D-80, which stay `PROPOSED` and NOT VERIFIED. Correct A-5a and A-5b, and answer A-5c. |
| PO decision | `OPEN` — waiting for the decision of the Product Owner |

Criteria:

| No. | Criterion | Result |
|---|---|---|
| 1 | SRS | Agrees |
| 2 | Tests | AT-019, AT-020, AT-107, AT-121, AT-180 |
| 3 | Threat model | T-13, T-14, T-20 |
| 4 | Security architecture | Agrees |
| 5 | Backup | The restore check account (`DATABASE_ARCHITECTURE.md` §3) is defined before the pilot |
| 6 | Isolation | Core of the isolation |
| 7 | M1 | Part 3 (accounts) and part 7 (row rules) |
| 8 | Clarity | Core clear; additions not final |
| 9 | Testability | Yes, with real accounts |
| 10 | Other records | ADR-006 (owner and forced row rules), ADR-015 (audit) |

### 3.5 ADR-006 — Written SQL through Spring, Liquibase as a separate forward-only step

| Field | Description |
|---|---|
| ADR ID | ADR-006 |
| Title | Written SQL through Spring, Liquibase as a separate forward-only step |
| Current status | `PROPOSED` |
| Decision | Plain SQL with parameters, no object-relational mapper; Liquibase with its own account, as a separate step, never at server start, only forward; usage data off |
| M1 dependency | Part 3 (accounts), part 4 (migrations) |
| Requirements | NFR-DEPLOY-002 (a change is reversed by restoring a backup, not in M1); FR-ORG-004 (visible organization in every query) |
| Acceptance tests | Part 4: "an empty and an earlier database reach the same state" (readiness plan); AT-107 (part); AT-104 (not in M1) |
| Security impact | No hidden queries. The running server has no right to change the structure. Row rules also apply to the migration account, so a data change must check the number of rows; a trial found that a change can affect **no** row without an error (`DATABASE_ARCHITECTURE.md` §6). |
| Operational impact | One more command; forward-only files; a published file is never changed |
| Contradictions | None in the decision. Note A-5a (owner of the audit tables) also affects this record. |
| Missing evidence | **(a)** How the separate step is packaged (own Spring Boot profile or command, or the Liquibase program) is not stated; Liquibase 5.0.5 is named "through Spring Boot". **(b)** NV-6: Liquibase with `SET ROLE` to the partition owner; this matters only when the audit tables are built in part 7. **(c)** The license (FSL 1.1) is read as allowing use; this is not legal advice. **(d)** The part 4 test "an earlier database" needs at least two published change files. |
| Recommendation | **APPROVE**; add (a) and (d) to the plan of part 4 before building |
| PO decision | `OPEN` — waiting for the decision of the Product Owner |

Criteria:

| No. | Criterion | Result |
|---|---|---|
| 1 | SRS | Agrees |
| 2 | Tests | Part 4 criterion; AT-107 |
| 3 | Threat model | T-13, T-25 |
| 4 | Security architecture | Agrees |
| 5 | Backup | Forward-only plus restore (NFR-DEPLOY-002) |
| 6 | Isolation | Visible SQL helps review |
| 7 | M1 | Parts 3 and 4 |
| 8 | Clarity | Packaging open |
| 9 | Testability | Yes |
| 10 | Other records | ADR-005 |

### 3.6 ADR-009 — Separate names for console and agent, TLS ends in the server

| Field | Description |
|---|---|
| ADR ID | ADR-009 |
| Title | Separate names for console and agent, TLS ends in the server |
| Current status | `PROPOSED` |
| Decision | TLS ends in the built-in Tomcat; strict check that connection name and request name match; each route checks the kind of sign-in; TLS 1.2 minimum; no early data. In M1 only the console name, with certificates of a local test authority (D-44, D-79) |
| M1 dependency | Part 1 (TLS); part 5 (`/health` over TLS) |
| Requirements | NFR-SEC-001 (TLS 1.2 or later; no plain HTTP except a redirect of the console) |
| Acceptance tests | AT-080 (part 1); AT-039 (agent, M3) |
| Security impact | Protects traffic (T-11) and later the device key (T-08). D-79 adds conditions: the private key of the test authority is never in the repository; no production certificate or configuration; console and agent rules are not mixed. |
| Operational impact | In production the program renews certificates itself; this is not in M1 and depends on D-35 |
| Contradictions | None for M1. **Open point:** NFR-SEC-001 and AT-080 allow a plain-HTTP redirect of the console. The readiness plan does not say whether M1 serves this redirect or no plain port at all. |
| Missing evidence | The strict name check of Tomcat with Spring Boot 4.2.1 is **not tried**. Where the key of the test authority is stored outside the repository is not stated (D-79 requires only that it is not in the repository). TLS tests have not run (D-79). |
| Recommendation | **APPROVE for the M1 scope** (console name, test authority, TLS 1.2 or later). Renewal, public certificates, and the agent name are judged before M3 and with D-35. |
| PO decision | `OPEN` — waiting for the decision of the Product Owner |

Criteria:

| No. | Criterion | Result |
|---|---|---|
| 1 | SRS | NFR-SEC-001 |
| 2 | Tests | AT-080 |
| 3 | Threat model | T-11, T-12 |
| 4 | Security architecture | Agrees with §2.2 (test build listens only privately) |
| 5 | Backup | TLS files belong to the backup (NFR-REL-002, not in M1) |
| 6 | Isolation | Neutral |
| 7 | M1 | Console name only |
| 8 | Clarity | Clear for M1 |
| 9 | Testability | Scan of AT-080 |
| 10 | Other records | ADR-008 (M3) |

### 3.7 ADR-024 — API described in one OpenAPI file, version in the path

| Field | Description |
|---|---|
| ADR ID | ADR-024 |
| Title | API described in one OpenAPI file, version in the path |
| Current status | `PROPOSED` |
| Decision | One OpenAPI file; version in the path; generated types for console and agent; contract tests for the server; permission checks by hand |
| M1 dependency | **None of parts 1 to 5.** The readiness plan puts the OpenAPI file into part 8 ("OpenAPI file for these routes with a contract test of the server"). The gate report lists ADR-024 under parts 1 to 5; this differs from the plan (A-24). |
| Requirements | — for parts 1 to 5 |
| Acceptance tests | Contract test of part 8 |
| Security impact | One source for allowed fields; generated code checks no permissions (stated) |
| Operational impact | The file must be kept up to date |
| Contradictions | **A-24:** gate report B-2 versus readiness plan part 8. Open question: is `/health` (part 5) described in the OpenAPI file? If yes, the record is needed in part 5. |
| Missing evidence | The generators were not tried with the file (console M2, agent M3) |
| Recommendation | **DEFER** to before part 8, unless the Product Owner wants `/health` in the OpenAPI file |
| PO decision | `OPEN` — waiting for the decision of the Product Owner |

Criteria:

| No. | Criterion | Result |
|---|---|---|
| 1 | SRS | Neutral |
| 2 | Tests | Contract tests later |
| 3 | Threat model | T-09 (strict messages, later) |
| 4 | Security architecture | Agrees |
| 5 | Backup | — |
| 6 | Isolation | — |
| 7 | M1 | Part 8 |
| 8 | Clarity | Clear |
| 9 | Testability | Contract test |
| 10 | Other records | ADR-002 |

### 3.8 ADR-026 — One repository with CI on GitHub

| Field | Description |
|---|---|
| ADR ID | ADR-026 |
| Title | One repository with CI on GitHub |
| Current status | `PROPOSED` |
| Decision | One repository for server, agent, console, and documents; until M2 one local command runs all tests and scans; CI on GitHub from M2 after separate permission to push (D-45) |
| M1 dependency | Part 1 (one build, local check); part 9 (one local command, not in parts 1 to 5) |
| Requirements | NFR-MAINT-001, NFR-SEC-003 (secret scan), NFR-SEC-008 |
| Acceptance tests | AT-086 (local part); AT-081 (secret scan, part 8 and later) |
| Security impact | CI has no signing keys and no server access (stated). D-10 forbids commit and push for now. |
| Operational impact | Depends on one provider; free quota is an `ASSUMPTION` |
| Contradictions | None in the decision. The context "the repository already is on GitHub" is true (`origin` points to GitHub). However, only one commit exists, and most documents of Phases 02 to 04 are not in git. |
| Missing evidence | The tools for the secret and dependency scans are not chosen yet (readiness plan §3: chosen in part 9). Until then AT-086 in part 1 covers only the module check. |
| Recommendation | **APPROVE** for "one repository" and the local command; the CI part stays with M2 (D-45). Risk to report: the work exists only on this computer until a commit is permitted. |
| PO decision | `OPEN` — waiting for the decision of the Product Owner |

Criteria:

| No. | Criterion | Result |
|---|---|---|
| 1 | SRS | Agrees |
| 2 | Tests | AT-086 (part) |
| 3 | Threat model | T-25 |
| 4 | Security architecture | Agrees |
| 5 | Backup | **Risk:** no copy outside the computer |
| 6 | Isolation | — |
| 7 | M1 | Local command only |
| 8 | Clarity | Clear |
| 9 | Testability | Yes |
| 10 | Other records | ADR-001 |

## 4. Findings to be corrected (not corrected in this step)

Later work (2026-12-24): decision package `docs/implementation/PHASE_04_ADR_FINALIZATION_DECISION_PACKAGE.md`, revision proposal `ADR_005_REVISION_PROPOSAL.md`, options `ADR_024_OPTIONS_ANALYSIS.md`. This assessment is kept unchanged as the earlier result.

They stay `OPEN` until the Product Owner decides on the texts.

| No. | Record | Finding | Where |
|---|---|---|---|
| A-4 | ADR-004 | "Installed 18.1 too old" refers to the client, not to the database in Docker Compose | ADR-004, Rationale |
| A-5a | ADR-005, ADR-006 | "Migration owns the tables" versus the partition owner of the audit tables | `DATABASE_ARCHITECTURE.md` §3 and §3.1 |
| A-5b | ADR-005 | "CI compares …" while CI starts with M2 | ADR-005, Rationale |
| A-5c | ADR-005 | The partition functions are in part 3, the audit tables in part 7 | Readiness plan §1, §1.1 |
| A-6 | ADR-006 | Packaging of the separate Liquibase step not stated; the test "earlier database" needs two change files | ADR-006; readiness plan part 4 |
| A-9 | ADR-009 | Plain-HTTP redirect in M1 or not; place of the key of the test authority | NFR-SEC-001; D-79 |
| A-24 | ADR-024 | Gate report lists ADR-024 for parts 1 to 5, the plan puts it into part 8 | Gate report B-2; readiness plan part 8 |
| A-26 | ADR-026 | No copy of the documents outside the computer | Git state |
