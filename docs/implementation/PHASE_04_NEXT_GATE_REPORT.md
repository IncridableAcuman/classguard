# ClassGuard — Phase 04: Next Gate (Decision Packages for M1 Parts 1 to 5)

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Final status** | **`READY FOR PRODUCT OWNER DECISION`** |
| Meaning | Every point the Product Owner must decide for parts 1 to 5 now has a package with variants and a recommendation. **Nothing is decided, approved, or final. M1 code does not start.** Some recommendations carry trials as conditions (OQ-3, OQ-4); these trials can only run after permission. |
| Nature | Documents only. No code, dependency, wrapper, schema, migration, Compose file, configuration, test, or PostgreSQL change. No backup, commit, or push. |

## 1. Packages

| File | Content |
|---|---|
| `PHASE_04_ADR_FINALIZATION_DECISION_PACKAGE.md` | ADR-001, 002, 004, 006, 009, 026: 14 checks each, conditions, recommendation |
| `docs/architecture/ADR_005_REVISION_PROPOSAL.md` | ADR-005 split into core and additions; roles, owners, membership, `SECURITY DEFINER`, `PUBLIC`, `search_path`, forced row rules; old and new |
| `docs/architecture/ADR_024_OPTIONS_ANALYSIS.md` | Options A, B, C for OpenAPI |
| `PHASE_04_OPEN_QUESTIONS_DECISION_PACKAGE.md` | OQ-1 to OQ-9; deep analysis of OQ-3 and OQ-4 |
| `PHASE_04_DOCUMENT_BACKUP_OPTIONS.md` | A-26: commit, push, and backup compared |

## 2. Decisions needed from the Product Owner

| No. | ID | Question | Recommendation | Variants |
|---|---|---|---|---|
| 1 | ADR-001 | Modular monolith | APPROVE WITH CONDITIONS (list of module links in part 1) | Approve, with conditions, revise, reject, defer |
| 2 | ADR-002 | Java 21, Spring Boot; Go | APPROVE WITH CONDITIONS (server; agent part before M3; versions; Java distribution) | Same |
| 3 | ADR-004 | PostgreSQL 18 | APPROVE WITH CONDITIONS (A-4; container version) | Same |
| 4 | ADR-006 | Written SQL, Liquibase | APPROVE WITH CONDITIONS (OQ-6, OQ-7; NV-6 before part 7) | Same |
| 5 | ADR-009 | TLS | APPROVE WITH CONDITIONS (console and local test TLS only) | Same |
| 6 | ADR-026 | One repository | APPROVE WITH CONDITIONS (local command; CI with M2) | Same |
| 7 | ADR-005 | Revision | Accept the proposal (core plus ADR-005A), then judge the core | Accept, change, reject |
| 8 | ADR-024 | OpenAPI | Option A (judge before part 8) | A, B, C |
| 9 | OQ-1 | Key of the test authority | B (new for each run, outside the repository) | A, B, C |
| 10 | OQ-2 | Plain HTTP | A (no plain port) | A, B |
| 11 | OQ-3 | Partition functions | D (foundation and trials in part 3; functions in part 7); needs permission to move content between parts | A, B, C, D |
| 12 | OQ-4 | Administrator credential | B (generated files outside the repository, one per account) | A to E |
| 13 | OQ-5 | Owner of the audit tables | **Already answered by D-72**; permit the text correction | — |
| 14 | OQ-6 | Liquibase step | B (own small program in the same build) | A, B, C |
| 15 | OQ-7 | Change files | A (real files of parts 3 and 4) | A, B, C |
| 16 | OQ-8 | `/health` in OpenAPI | Decided with ADR-024 (no separate ID) | — |
| 17 | OQ-9 | Routes | A (one route `/health`) | A, B |
| 18 | A-26 | Backup | Encrypted archive now; local commit next; push only after checking visibility | Options 1 to 5 |

Answers would get the IDs D-82 onward, following the register. OQ-5 and OQ-8 need no new ID.

## 3. Readiness

### 3.1 Decision records

| Ready for a decision | Needs revision first | Deferred |
|---|---|---|
| ADR-001, 002, 004, 006, 009, 026 | ADR-005 (proposal exists) | ADR-024 (recommended option A) |

### 3.2 Open questions

| Ready for a decision | Need a trial after the decision |
|---|---|
| OQ-1, OQ-2, OQ-5, OQ-6, OQ-7, OQ-8, OQ-9 | OQ-3 (AT-193: NV-1 to NV-6, NV-8, NV-9), OQ-4 (L-1 to L-3) |

### 3.3 Parts 1 to 5

| Part | Status now | Needed |
|---|---|---|
| 1 | `BLOCKED BY ADR` | ADR-001, 002, 009, 026; OQ-1, OQ-2 |
| 2 | `BLOCKED BY ADR` | ADR-001, 002 |
| 3 | `BLOCKED BY ADR`; partition part `NOT VERIFIED` | ADR-004, 005 (revision), 006; OQ-3, OQ-4, OQ-5; then the trials |
| 4 | `BLOCKED BY ADR` | ADR-006, 004; OQ-6, OQ-7 |
| 5 | `BLOCKED BY ADR` | ADR-001, 002, 009; ADR-024 option; OQ-9 |

## 4. Consistency check of this step

| Check | Result |
|---|---|
| Status of every decision record | Unchanged (`PROPOSED`, ADR-022 `OPEN`, ADR-027 `DEFERRED`) |
| History of earlier decisions | Unchanged; D-10 keeps both answers |
| `OPEN` decisions, OQ-1 to OQ-9 | None closed |
| References to files, AT, FR/NFR, T-xx in the new files | Checked against the repository |
| New NOT VERIFIED points | NV-8, NV-9, NV-10 (revision proposal §5); L-1 to L-3 (OQ-4) |
| Found differences, left `OPEN` | A-24 (ADR-024 listed for parts 1 to 5); A-5a (owner text of §3); "readiness" without a route (OQ-9); the readiness plan puts the partition functions in part 3 (OQ-3) |
| Changelog | §12: CH-548 to CH-550 (pointers only). The new files are listed here. |

## 5. Files

| File | Change |
|---|---|
| The five packages of §1 and this report | New |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | Pointer (CH-548) |
| `docs/architecture/ADR_M1_APPROVAL_ASSESSMENT.md` | Pointer (CH-549) |
| `docs/implementation/PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md` | Pointer (CH-550) |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §12 |

## 6. Git

| | Start | End |
|---|---|---|
| Branch, HEAD | `main`, `e7ce375` | `main`, `e7ce375` |
| Staged | Nothing | Nothing |
| Entries in `git status` | 28 | 28 (all changes inside untracked folders of `docs/`) |
| Files outside `docs/` | None | None |

## 7. Next step

1. The Product Owner answers the 18 points of §2, as far as wanted.
2. If the trials of OQ-3 and OQ-4 are permitted, they become the first work after the start permission, inside part 3, with a written result.
3. A new gate then states which parts may be built. No code before that gate.
