# ClassGuard — Phase 04: Implementation Authorization Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Final status** | **`PARTIALLY READY`** |
| Meaning | Parts 1 and 2 have all their decisions and may be put to an authorization review; only entry checks remain. Part 3 is blocked by AQ-1 and by L-1 to L-3; parts 4 and 5 depend on part 3. **This report authorizes nothing.** D-10 permits at most M1 parts 1 to 5, and only after the ADR approval gate is closed. |
| Nature | Documents only. No code, dependency, wrapper, schema, migration, Compose file, configuration, test, trial, secret, archive, commit, or push. |

## 1. Approved (by a decision; none final)

| Work | Decision |
|---|---|
| M1 parts 1 to 5 as the only permitted scope | D-10 (with conditions) |
| Server in Java 21 with Spring Boot; modular monolith; one repository with local commands | D-82, D-83, D-87 |
| PostgreSQL 18 in Docker Compose; server in a local JVM | D-81, D-84 |
| Written SQL; Liquibase as an own program, real change files 1 and 2 | D-85, D-94, D-95 |
| Console TLS and local test TLS; test authority made new for each run; HTTPS only | D-79, D-86, D-90, D-91 |
| One route `/health`; no OpenAPI file in parts 1 to 5 | D-89, D-96 |
| Partition owner and partition maintenance account in part 3; functions in part 7 | D-72, D-80, D-92 |
| Local secrets as files outside the repository | D-93 |
| Backup direction for the documents | D-97 |

## 2. Conditional

| Work | Open condition |
|---|---|
| Part 1 | List of permitted module links first (D-82); versions read again and the Java distribution named (D-83) |
| Part 3 | ADR-005 core: final judgment open (AQ-1); L-1 to L-3 before the setup (D-93) |
| Part 7 (not permitted) | NV-6 tried first (D-85); NV-1 to NV-5, NV-8, NV-9 results (D-92) |
| Agent TLS, production TLS | M3 and D-35 (D-86) |
| CI | M2 (D-45, D-87) |
| Commit, push, archive | Separate permissions (D-97) |

## 3. NOT VERIFIED

| Point | Where tried |
|---|---|
| NV-1 to NV-6, NV-8, NV-9; NV-10 (assumption) | AT-193 in a separate test database (part 3) |
| L-1, L-2, L-3; delivery of the secret files to the server and to Liquibase | Local trials before the setup of part 3 |
| Availability of Spring Boot 4.2.1, Gradle 9.9.4, ArchUnit 1.5.1, the PostgreSQL 18.7 image | First day of the part |
| `keytool` sufficient for the test authority | Part 1 |

## 4. Ready for an authorization review

| Work | Why | Not before |
|---|---|---|
| **Part 1** | All records and questions decided | The entry checks of §2 |
| **Part 2** | All records and questions decided | The entry checks of part 1 |

**Not ready:** part 3 (AQ-1; L-1 to L-3); parts 4 and 5 (through part 3).

## 5. Blockers

| Blocker | Affects |
|---|---|
| AQ-1 ADR-005 core without a final judgment | Part 3 |
| L-1 to L-3 not tried | Part 3 |
| No permission to run Docker, PostgreSQL, or builds for trials | Parts 1 to 3 (entry checks and trials) |
| D-10: code only after the ADR approval gate is closed; whether the gate counts as closed per part is not stated (AQ-4) | Parts 1 to 5 |
| ADR-010, 012, 013, 014, 015, 025; K-22, K-23, K-24; D-52 v2, D-77; K-6 to K-11 | Parts 6 to 10 (not permitted) |
| D-67; D-68, D-69, F3 and C-1, D-35 | Slice; pilot |
| Documents only on this computer (A-26; D-97 not carried out) | Everything |

## 6. Questions for the Product Owner

| No. | Question |
|---|---|
| AQ-1 | Is D-88 also the final judgment of the ADR-005 core (as needed by D-10 for part 3), or does the core need its own decision? |
| AQ-2 | AT-193 in a separate test database of the same PostgreSQL instance: are own test role names enough (`DATABASE_ARCHITECTURE.md` §3.3), or is a separate instance wanted? |
| AQ-3 | Which Java distribution is named: Temurin (D-32), or the installed one after checking it? |
| AQ-4 | Is the ADR approval gate closed for parts 1 and 2 now, so that their building can be authorized? |
| AQ-5 | Permission to run the entry checks (version reads) and the local trials L-1 to L-3 and AT-193, which need Docker and PostgreSQL |
| AQ-6 | When is the encrypted archive of D-97 made, and by whom? |

## 6a. Answers D-98 to D-103 (2026-12-24)

AQ-1 to AQ-6 were answered (register §1.8). Evidence and the new state: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md`. **Still no authorization to build.**

## 7. Validation of this step

| Check | Result |
|---|---|
| D-IDs | D-82 to D-97 without gaps; OQ-5 and OQ-8 without own ID |
| ADR statuses | 001, 002, 004, 006, 009, 026 `APPROVED WITH CONDITIONS`; 005 `PROPOSED` (revision accepted); 024 `DEFERRED`; all others unchanged |
| References | File names, ADR, D, OQ, FR/NFR, AT, NV, L references of the new files checked against the repository |
| History | D-10 first answer, earlier ADR statuses, earlier texts: in the register and the changelog (CH-551 to CH-595) |
| NOT VERIFIED | No point verified or written as approved |
| Defects found | F-1, F-2 corrected (moved row, new heading); F-3 to F-6 recorded (finalization report §4) |

## 8. Files

| File | Change |
|---|---|
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | Status row, §1.7 new, §3 |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | Header, overview, status rows of eight records, ADR-004 A-4, ADR-005 A-5b, ADR-009 |
| `docs/architecture/DATABASE_ARCHITECTURE.md` | §3 owner row and CI, §3.1, §3.3 new, §3.4 heading, §6 |
| `docs/architecture/SECURITY_ARCHITECTURE.md` | §6 row, §6.1 and §6.2 new |
| `docs/architecture/DEPLOYMENT_ARCHITECTURE.md` | Development row |
| `docs/architecture/ADR_005_REVISION_PROPOSAL.md` | Status |
| `docs/requirements/SRS.md` | NFR-SEC-001, §6.4 `/health` |
| `docs/requirements/ACCEPTANCE_TESTS.md` | AT-193 |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Parts 1, 4, 5; §1.1 parts 3 and 7; §8 row 6 |
| `docs/implementation/PHASE_04_DOCUMENT_BACKUP_OPTIONS.md` | §5 new |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §13: CH-551 to CH-595 |
| `docs/architecture/ADR_005A_PRIVILEGE_EXTENSIONS.md` | New |
| `docs/implementation/PHASE_04_PRODUCT_OWNER_DECISIONS_FINALIZATION_REPORT.md` | New |
| `docs/implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md` | New |
| `docs/implementation/PHASE_04_IMPLEMENTATION_AUTHORIZATION_REPORT.md` | New: this report |

## 9. Git

| | Start | End |
|---|---|---|
| Branch, HEAD | `main`, `e7ce375` | `main`, `e7ce375` |
| Staged | Nothing | Nothing |
| Entries in `git status` | 28 | 28 (all changes inside `docs/`) |
| Files outside `docs/` | None | None |

No reset, clean, stash, commit, or push.
