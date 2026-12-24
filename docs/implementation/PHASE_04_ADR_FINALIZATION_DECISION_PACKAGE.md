# ClassGuard — Decision Package: ADR-001, 002, 004, 006, 009, 026

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| For | The Product Owner: final judgment of six decision records needed by M1 parts 1 to 5 (B-2) |
| State | All six stay **`PROPOSED`**. **A recommendation here is not an approval.** No status was changed. |
| Basis | `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` (1.3-draft): the full text of each record was read. Also read: SRS, ACCEPTANCE_TESTS, THREAT_MODEL, SECURITY_ARCHITECTURE, DATABASE_ARCHITECTURE, SYSTEM_ARCHITECTURE, the readiness plan, and the register §1.6 (D-10, D-78 to D-81) |
| Earlier assessment | `docs/architecture/ADR_M1_APPROVAL_ASSESSMENT.md` (kept unchanged). This package uses a finer set of answers: where the earlier text said "APPROVE" with notes, this package names the notes as conditions. |
| Independence | Written by the same AI that wrote much of the text. **Not an independent check.** Nothing was built or tried. |

## 0. Summary for the decision

| ADR | Recommendation | Conditions (short) | Parts |
|---|---|---|---|
| ADR-001 | **APPROVE WITH CONDITIONS** | Write the list of permitted module links before the module check of part 1 | 1 |
| ADR-002 | **APPROVE WITH CONDITIONS** | Approval covers the server; the agent part is judged again before M3; versions read again on the first day (D-32) | 1 to 5 |
| ADR-004 | **APPROVE WITH CONDITIONS** | Correct finding A-4; the version used is the one of the container | 3 to 5 |
| ADR-006 | **APPROVE WITH CONDITIONS** | Packaging of the separate step decided (OQ-6); two change files for the part 4 test (OQ-7); NV-6 before part 7 | 3, 4 |
| ADR-009 | **APPROVE WITH CONDITIONS** | Approval covers only console TLS and local test TLS (D-79); agent and production TLS stay open | 1, 5 |
| ADR-026 | **APPROVE WITH CONDITIONS** | Approval covers one repository and the local command; CI stays with M2 (D-45); the backup risk A-26 is decided separately | 1 |

`INSUFFICIENT INFORMATION`: none of the six as a whole.

Answers the Product Owner can give for each record: `APPROVED`, `APPROVED WITH CONDITIONS`, `REVISE`, `REJECTED`, `DEFERRED`.

## 1. ADR-001 — Modular monolith

| No. | Check | Result |
|---|---|---|
| 1 | Problem and context | One developer builds and operates; seven modules (D-34); small load (design target of 1,000 devices, not tested, D-27) |
| 2 | Decision | One program with module rules checked in the build (ArchUnit) |
| 3 | Alternatives | Microservices, one program without module rules, serverless functions. All three are named with reasons. "Without module rules" is rejected by NFR-MAINT-003. |
| 4 | SRS | NFR-MAINT-003 (clear modules, automatic check); NFR-MAINT-001 |
| 5 | Tests | AT-086 (forbidden module link blocked; in M1 by the local command, CI only from M2) |
| 6 | Threat model | T-21 (break-in affects the whole program, stated in the record) |
| 7 | Security architecture | Agrees; isolation does not depend on module bounds (§7) |
| 8 | Database architecture | Agrees: one transaction for a change and its audit record (§3, lock order) |
| 9 | Backup and restore | One program and one database make one backup chain (ADR-023) |
| 10 | Isolation | Neutral; isolation is ADR-005 |
| 11 | M1 parts 1 to 5 | Part 1: one program, one build, module check |
| 12 | Building and testing | ArchUnit 1.5.1 (target); testable |
| 13 | Other records | Agrees with ADR-002, ADR-013, ADR-014 |
| 14 | Missing evidence | **The list of permitted links between modules does not exist.** Without it, the rule of part 1 cannot be written. |

**Recommendation: APPROVE WITH CONDITIONS.** Condition: the list of modules and their permitted links is written and approved as part of part 1, before the ArchUnit rule.

**PO decision:** `OPEN`.

## 2. ADR-002 — Java 21 with Spring Boot for the server, Go for the agent

| No. | Check | Result |
|---|---|---|
| 1 | Problem and context | The Product Owner knows Java and Spring and must review security code. The agent needs one program file for several systems. |
| 2 | Decision | Server in Java 21 with Spring Boot (D-03); agent in Go (D-04) |
| 3 | Alternatives | Go for both, Rust, C#, Node.js; the comparison (`TECHNOLOGY_COMPARISON.md`) was nearly equal, so experience decides |
| 4 | SRS | NFR-SEC-008 (dependencies checked); NFR-MAINT-001 |
| 5 | Tests | AT-086 (part); no test checks the language itself |
| 6 | Threat model | T-25 (supply chain: generated types and their tool versions are fixed) |
| 7 | Security architecture | Spring Security for access rules (from part 8); Argon2id needs an additional library (readiness plan §3; part 8) |
| 8 | Database architecture | Agrees with written SQL through Spring (ADR-006) |
| 9 | Backup and restore | Neutral |
| 10 | Isolation | Neutral |
| 11 | M1 parts 1 to 5 | All five, server only |
| 12 | Building and testing | Gradle 9.9.4 through the wrapper with a checksum (target). The system Gradle 4.4.1 cannot be used. |
| 13 | Other records | Agrees with ADR-001, ADR-006, ADR-024 |
| 14 | Missing evidence | **(a)** The target versions (Spring Boot 4.2.1, Gradle 9.9.4) were not checked again in this step (D-32: read again on the first day). **(b)** D-32 names Temurin; the installed runtime is "OpenJDK 21.0.13.1" of an unknown distribution. **(c)** The device sign-in trial was with Spring Boot 4.2.0 (M3; not needed for parts 1 to 5). |

**Recommendation: APPROVE WITH CONDITIONS.** Conditions:

1. The approval covers the server choice. The agent choice (D-04) stays as decided, but its technical points (Go 1.27.5, generators) are judged again before M3.
2. The versions are read again on the first day of building, under the rule of the readiness plan §3.
3. The Java distribution is named (Temurin, as in D-32, or another one with a reason).

**PO decision:** `OPEN`.

## 3. ADR-004 — PostgreSQL 18 as the only database

| No. | Check | Result |
|---|---|---|
| 1 | Problem and context | Strongly related data; transactions, isolation rules, job tables |
| 2 | Decision | One PostgreSQL database; target 18.7 (D-32) |
| 3 | Alternatives | MySQL, SQLite (no row-level security), document database, extra time-series database |
| 4 | SRS | FR-ORG-004, NFR-OBS-002, NFR-REL-002 (later) |
| 5 | Tests | AT-019, AT-099, AT-107 (part) |
| 6 | Threat model | T-13 (row rules as the second line), T-23 (backups, later) |
| 7 | Security architecture | Agrees (§6: one secret per account; §7) |
| 8 | Database architecture | Agrees (§1, §3) |
| 9 | Backup and restore | One database, one chain (ADR-023, not in M1) |
| 10 | Isolation | Enables ADR-005 |
| 11 | M1 parts 1 to 5 | Parts 3, 4, 5 |
| 12 | Building and testing | PostgreSQL in Docker Compose (D-81) |
| 13 | Other records | Agrees with ADR-005, ADR-006, ADR-013 |
| 14 | Missing evidence | **A-4:** "the installed 18.1 is too old" refers to the client program, not to the database in the container. Whether an image of 18.7 exists was not checked. The facts of `DATABASE_ARCHITECTURE.md` §3.2 come from the documentation of version 18 and were not tried. |

**Recommendation: APPROVE WITH CONDITIONS.** Conditions:

1. Correct A-4: the server version is the version of the container image, fixed in the local setup.
2. If 18.7 is not available as an image on the first day, the rule "corrections within the same line" of the readiness plan §3 applies.

**PO decision:** `OPEN`.

## 4. ADR-006 — Written SQL through Spring, Liquibase as a separate forward-only step

| No. | Check | Result |
|---|---|---|
| 1 | Problem and context | Isolation and locks must be visible in review; the Product Owner chose Liquibase |
| 2 | Decision | Plain SQL with parameters; Liquibase as a separate step with its own account, never at server start, only forward, usage data off |
| 3 | Alternatives | Object-relational mapper, query builder with generated code, Flyway, migration at server start |
| 4 | SRS | FR-ORG-004 (organization visible in every query); NFR-DEPLOY-002 (return by backup, later) |
| 5 | Tests | Part 4 criterion "an empty and an earlier database reach the same state"; AT-107 (part) |
| 6 | Threat model | T-13, T-25 |
| 7 | Security architecture | Agrees (§6: one secret per account) |
| 8 | Database architecture | Agrees with §6: forced row rules apply to the migration account; a data change must check the number of rows (a trial found a change of **no** row without an error); only one migration at a time; the server refuses to start with the wrong structure version |
| 9 | Backup and restore | Forward-only; return by restoring the backup made directly before (NFR-DEPLOY-002; not in M1) |
| 10 | Isolation | Visible SQL helps review; finding A-5a (owner of the audit tables) concerns the migration account (see `docs/architecture/ADR_005_REVISION_PROPOSAL.md`) |
| 11 | M1 parts 1 to 5 | Parts 3 and 4 |
| 12 | Building and testing | Liquibase 5.0.5 "through Spring Boot" (readiness plan §3) |
| 13 | Other records | ADR-005 (owner and forced rules) |
| 14 | Missing evidence | **(a)** How the separate step is packaged is not stated (OQ-6). **(b)** NV-6: Liquibase with `SET ROLE` to the partition owner (needed only in part 7). **(c)** The license FSL 1.1 is read as permitting our use; not legal advice. **(d)** The part 4 test needs at least two published change files (OQ-7). **(e)** `DATABASE_ARCHITECTURE.md` §6 says "CI tests each migration"; until M2 this is the local command (D-45). |

**Recommendation: APPROVE WITH CONDITIONS.** Conditions:

1. OQ-6 and OQ-7 are decided before part 4.
2. NV-6 is tried (AT-193) before the audit tables are migrated (part 7).
3. "CI" in §6 is read as "the local command" until M2.

**PO decision:** `OPEN`.

## 5. ADR-009 — Separate names for console and agent, TLS ends in the server

### 5.1 Separation of the four kinds of TLS

| Kind | Content | In M1 | Covered by |
|---|---|---|---|
| **Console TLS** | TLS 1.2 or later in the built-in Tomcat; no early data; console name | **Yes** | ADR-009, NFR-SEC-001, AT-080 |
| **Local development and test TLS** | Certificates of a local test authority; isolated environment; its key never in the repository; no production certificate or configuration | **Yes** | D-79, D-44 |
| **Agent TLS** | Second name; device key in the TLS connection; strict name check; check of the kind of sign-in for each route | **No** (M3) | ADR-008, ADR-009, AT-039 |
| **Production TLS** | Public certificates, renewal by the program, method for operation | **No** | D-35 (`OPEN`) |

### 5.2 Checks

| No. | Check | Result |
|---|---|---|
| 1 | Problem and context | Browsers must not be asked for a device key |
| 2 | Decision | Two names; TLS ends in the server; strict name check; route checks the kind of sign-in; TLS 1.2 minimum; no early data |
| 3 | Alternatives | One name, proxy in front, two processes |
| 4 | SRS | NFR-SEC-001 (TLS 1.2 or later; plain HTTP only as a redirect of the console) |
| 5 | Tests | AT-080 (part 1). AT-039 belongs to M3. |
| 6 | Threat model | T-11, T-12; T-08 (later) |
| 7 | Security architecture | Agrees with §2.2: the test build listens only on the own computer or one private address |
| 8 | Database architecture | Neutral |
| 9 | Backup and restore | TLS files belong to the backup (NFR-REL-002, later). The local test authority is not backed up as a production secret. |
| 10 | Isolation | Neutral |
| 11 | M1 parts 1 to 5 | Part 1 (TLS), part 5 (`/health` over TLS) |
| 12 | Building and testing | Scan of AT-080; certificates of the local test authority |
| 13 | Other records | ADR-008 (M3) |
| 14 | Missing evidence | The strict name check of Tomcat with Spring Boot 4.2.1 was not tried (needed with two names, M3). Place of the key of the test authority (OQ-1). Plain port or not (OQ-2). TLS tests have not run (D-79). |

**Recommendation: APPROVE WITH CONDITIONS.** Conditions:

1. The approval covers console TLS and local test TLS only (§5.1, first two rows).
2. Agent TLS is judged before M3, and production TLS with D-35. Nothing of these two is added to M1.
3. OQ-1 and OQ-2 are decided before part 1.

**PO decision:** `OPEN`.

## 6. ADR-026 — One repository with CI on GitHub

| No. | Check | Result |
|---|---|---|
| 1 | Problem and context | The repository is on GitHub (`origin` points to GitHub; checked with `git remote -v`) |
| 2 | Decision | One repository for server, agent, console, documents; one local command until M2; CI on GitHub from M2 after permission to push (D-45) |
| 3 | Alternatives | Several repositories, own CI server |
| 4 | SRS | NFR-MAINT-001, NFR-SEC-003, NFR-SEC-008 |
| 5 | Tests | AT-086 (local part); AT-081 (secret scan, later) |
| 6 | Threat model | T-25 |
| 7 | Security architecture | CI has no signing keys and no server access |
| 8 | Database architecture | "CI compares the real database with a list" (§3) is, until M2, the local command |
| 9 | Backup and restore | **Risk A-26:** one commit exists; most documents are not in git; nothing is outside this computer. See `PHASE_04_DOCUMENT_BACKUP_OPTIONS.md`. |
| 10 | Isolation | Neutral |
| 11 | M1 parts 1 to 5 | Part 1 (one build, module check). The local command of part 9 is not in parts 1 to 5. |
| 12 | Building and testing | The scan tools are chosen in part 9 (readiness plan §3) |
| 13 | Other records | ADR-001 |
| 14 | Missing evidence | Free quota of CI is an `ASSUMPTION`; visibility of the repository on GitHub (public or private) was not checked |

**Recommendation: APPROVE WITH CONDITIONS.** Conditions:

1. The approval covers one repository and the local command; CI stays with M2 (D-45).
2. The backup risk A-26 is decided separately; this approval gives no permission to commit or push.

**PO decision:** `OPEN`.

## 7. What a "yes" permits

An approval of the six records **does not** permit code for part 3 by itself: ADR-005 (part 3) needs its revision first (`docs/architecture/ADR_005_REVISION_PROPOSAL.md`). With the six records approved, parts 1, 2, 4, and 5 depend only on the open questions named in `PHASE_04_OPEN_QUESTIONS_DECISION_PACKAGE.md`. Part 4 also needs a database; this is decided in the next gate (`PHASE_04_NEXT_GATE_REPORT.md`).
