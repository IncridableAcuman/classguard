# ClassGuard — Phase 04 Final Implementation Gate Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Final status | **BLOCKED** |
| D-10 | `OPEN`. No permission to write code. |
| Kind of audit | Documents only. **No test was run, nothing was built or measured.** |
| Who checked | (1) The author of the latest texts (AI) checked consistency; this is **not** independent. (2) A separate AI reviewer without the earlier conversation read the documents without changing them. An outside person has not reviewed anything (D-16). |

IDs such as C-1 or H-8 are findings of the separate reviewer. This report repeats only findings that were compared with the documents or marks them as "not checked again." The full review was given in the conversation and is not stored in the repository, as demanded.

## 1. Executive Summary

**BLOCKED.** Reasons, each sufficient alone:

1. **D-10 is not given.**
2. **No decision record is finally approved.** D-08 approved only the direction.
3. **M1 parts 7 to 9 contain contradictions** in tests and requirements (H-8, H-9) and undecided limits (K-7, K-8, K-10, K-11).

What is good: the slice is completely connected to requirements; every functional criterion has a test; no document claims a passed test; the separation of organizations, the 401/503 rules, and the handling of unknown sign-in names agree across documents.

**Parts 1 to 5 of M1** have no known design blocker. They could start after D-10 and the approval of the records they need (§11). Part 6 needs one more answer (place of the hourly records).

**For the pilot,** two critical points are unsolved: the reserve F3 has no technical mechanism (C-1), and the steps for D-69 cannot be carried out as written (C-2).

## 2. Documentation Completeness

| Area | State | Gap |
|---|---|---|
| `docs/product/` | Complete for M1 and slice | `PRODUCT_RISKS.md` has no entry for D-69 or used-up audit storage |
| `docs/requirements/` | 51 functional and 31 non-functional requirements, 194 criteria | 29 findings without approved text (SRS §11.1), 5 defects (§11.2), 11 open points (§11.3) |
| `docs/architecture/` | Complete for M1 | F3, storage state, and agent gate are not designed |
| `docs/implementation/` | Plan for M1 and slice exists | Plan §1 does not contain the work and tests that D-60 adds to M1 |
| Phase 03 final review | Result there: CONDITIONALLY READY | Its conditions are carried on in the plan §8 |
| Readiness audit V2 | Result there: blocked by D-10 and records | Still true |

**Errors found in the latest texts (not corrected in this audit):**

| No. | Error | Place |
|---|---|---|
| E-1 | NFR-OBS-004 is missing in the matrix, although the gap table counts it and reports no gap. The earlier statement "no missing link" was therefore wrong for this row. | Traceability §2 |
| E-2 | F1 has no reserve, but AT-144 and AT-157 use one in M1 | Test plan §3.1 |
| E-3 | K-17 puts the share **inside** the limit; AT-170 and AT-171 add it to the limit, and AT-142 leaves no place for it | Test plan §3.1 |
| E-4 | "The texts are only proposed in the change specification" is out of date | Register, start of §1.3 |
| E-5 | K-6 to K-11 and K-18 to K-20 are not in the register, although it is the valid list | Register §2 |
| E-6 | The rights table has no line for the operational records | `DATABASE_ARCHITECTURE.md` §3 |
| E-7 | AT-142 and AT-156 send failures in parallel; with 4 calculations and 2 seconds, many get 503 and are not counted. Test settings are missing. | Test plan §3.1 |

## 3. Decision Register Status

"With conditions" means `APPROVED WITH CONDITIONS`. It is **not final**.

| ID | Status | Documents | Condition still open | Effect on implementation |
|---|---|---|---|---|
| **D-10** | `OPEN` | Register §2, plan §8 | Permission itself | **Stops everything** |
| D-36 | `APPROVED` | FR-IAM-001, 003 | Second-factor step is open | None for M1 |
| D-37, D-43 | `APPROVED` | SRS §6.1, FR-ORG-001 | — | M1 parts 7, 8 |
| D-38 | `APPROVED` | FR-IAM-008 | How long a used link is kept | Slice, step 1 |
| D-39, D-49 | `APPROVED` | Test plan §2 | — | M1 |
| D-40 | `APPROVED` | Test plan §2 | — | Slice |
| D-41, D-53 | `APPROVED` | SRS §7.1 | — | M1 part 8 |
| D-42, D-50, D-51 | `APPROVED` | FR-IAM-003, `SECURITY_ARCHITECTURE.md` §2.1 | Parts with second factor and recovery come later | M1 part 8 |
| D-44 | `APPROVED` | `SECURITY_ARCHITECTURE.md` §2.2 | Isolated test network (review by a person) | M1 parts 1, 8 |
| D-45 | `APPROVED` | Plan §1 | Permission to push | M2 |
| D-46 | `APPROVED` | SRS | — | None |
| D-47, D-56 | `APPROVED` | SRS §7.5 | — | M1 part 7 |
| D-48 | `APPROVED`, made exact by D-52 | FR-IAM-001 | — | M1 part 8 |
| **D-52** | Version 1 `APPROVED`; version 2 (D-62, D-66) with conditions | FR-IAM-001, ADR-014 | Version 2 is not final. SRS already contains it, so a return to version 1 needs a change of text. | M1 part 8 |
| D-54 | `APPROVED`, made exact by D-61 | FR-IAM-001/3 | — | M1 part 8 |
| D-55 | `APPROVED` | FR-IAM-004/4 | — | M1 part 8 |
| D-57 | `DEFERRED` | Recovery options | Decision before the second factor | None for M1 |
| D-58 | `APPROVED` | FR-IAM-001/5 | Confirm values on the real server | M1 part 8; pilot |
| D-59 | `APPROVED` | Test plan §2 | — | M1, slice |
| D-60/1, /3 | With conditions | FR-AUD-004 | K-7; server limit | M1 parts 7 to 9 |
| D-60/2 | With conditions | FR-AUD-004/2, /3 | K-8; many false `INCOMPLETE` after a restart are possible (H-10) | M1 parts 7 to 9 |
| D-60/4 | With conditions | SRS §7.1 | D-15 | Pilot |
| D-60/5 | With conditions | FR-AUD-004/5, ADR-015 | F1 is not defined exactly (H-8); F3 has no mechanism (C-1) | M1 part 8; pilot |
| D-60/6 | With conditions | NFR-OBS-004 | K-11 | M1 parts 6, 8 |
| D-60/7 | With conditions | FR-IAM-003/3 | Its condition "hash only" was narrowed by K-1 and K-2, but the row does not say so | M1 part 8 |
| D-60/8 | With conditions | FR-AUD-004/4 | — | M1 part 7 |
| D-61 | With conditions | FR-IAM-001/3 | — | M1 part 8 |
| D-62, D-63 | With conditions | FR-IAM-001/5, /6 | Queue length, delayed answers: measured in M1 | M1 part 8 |
| D-64 | With conditions | FR-IAM-008, ADR-005 | Rights only proposed | Slice, step 1 |
| D-65 | With conditions | SRS §7.5, NFR-OBS-004 | Reader of the platform log (PA-19) | Pilot |
| D-66 | With conditions | FR-IAM-001/7 | No numbers for begin and end | Pilot; F1 form in M1 |
| **D-67** | `OPEN` | SRS §11.3 | Answer | Slice |
| **D-68** | `OPEN` | SRS §11.3 | Measurement in M1 | Pilot |
| **D-69** | `OPEN` | Recovery proposal | Answer; proposal must be corrected (C-2) | **Blocker before the pilot** |
| K-1, K-2 | With conditions | FR-IAM-003/3, FR-AUD-001 | An IT Administrator may read the log but not the list of users, and so learns addresses | M1 part 8 |
| K-3 | With conditions | FR-AUD-004/5 | Reserve does not name all needed writes (H-2) | Pilot |
| K-4 | With conditions, values `OPEN` | FR-AUD-004/1 | Measurement; capacity check for new organizations | M1; pilot |
| K-5 | With conditions | FR-IAM-008/5 | — | Slice, step 1 |
| K-12 | With conditions | FR-IAM-001/3; AT-155, AT-163 | — | M1 part 8 |
| K-13 | With conditions | FR-AUD-003/4; AT-164, AT-165 | K-18, K-20 | Slice |
| K-14 | With conditions | FR-ORG-003/4; AT-166 | — | After the slice |
| K-15 | With conditions | FR-IAM-005/3; AT-158, AT-167 | Used code and failure count need storage too (H-2) | Pilot |
| K-16 | With conditions | FR-AUD-004/9; AT-168, AT-169 | Place of the telemetry; holds only while the database runs | M1 part 7; pilot |
| K-17 | With conditions, size `OPEN` | FR-AUD-004/10; AT-170 | Inside or in addition (E-3) | M1 parts 7 to 9 |
| K-6 to K-11 | **Not decided, unchanged** | SRS §11.3 | All | K-7, K-8, K-10, K-11: M1; K-9: slice; K-6: F3 |
| K-18 to K-20 | **Not decided** | SRS §11.3 | All | K-20: slice; K-18, K-19: F3 |

## 4. Requirements Consistency

| Comparison | Result |
|---|---|
| SRS ↔ acceptance tests | Every functional criterion has a test. Contradictions: E-2, E-3, E-7. |
| SRS ↔ traceability | One gap: E-1 |
| Audit requirements ↔ D-60, K-12 to K-17 | All entered. K-17 differs between decision and tests (E-3). |
| MVP ↔ Phase 04 scope | The nine steps agree. AC-04.1 says that sign-in actions create a record; FR-AUD-004 now combines some of them. The MVP definition does not name this exception. |
| M1 plan ↔ requirements | **Not equal:** summaries, limits, own share, operational records, and the M1 tests of §3.1 are missing in the plan §1. Its content is approved (D-33), so an addition needs the Product Owner. |

| Special topic | Result |
|---|---|
| Unknown sign-in names not in logs | Consistent |
| Limits and reserve | Limits partly open; reserve is only a counted number (C-1) |
| Security actions with full storage | Intended, but not complete (H-2) |
| Operator setup and recovery | Clearly separated (D-64, D-57) |
| Separation of organizations | Consistent |
| Device identity and revocation | Consistent except PA-11 (text not approved) |
| Backup and restore | Paths remain that bring access back (H-6, H-7, N-3) |
| 401 and 503 at sign-in | Consistent |
| Repetition and partly performed actions | Consistent for database actions |
| Agent TLS and resumed connections | Rule exists (each route checks the kind of sign-in, ADR-009). **No acceptance test covers a resumed connection.** |
| Second factor and known browser | Consistent for M1. Known browsers and used recovery codes after a restore are not covered (H-7). |

## 5. Architecture Consistency

- 27 records exist, and each is used in the architecture. None is finally approved.
- The decision records and the architecture agree with SRS, except for the two gaps in the rights table (E-6, and the rights for D-64, which are named there as missing).
- **C-1, confirmed in the texts:** ADR-015 demands that the reserve also covers the log files of the database. No architecture document says how. One server with an 80 GB disk (`ASSUMPTION`) holds everything.
- **C-2, confirmed in the texts:** console and agents use one port and one program without a proxy. "Close agent access, open sign-in first" therefore has no defined means.
- **H-1, confirmed:** audit records may not be removed for 1 year. In the first year, the retention run cannot free audit storage. If the audit tables shall be divided by time, this must be decided **before M1 part 7**, because a later change is expensive.

## 6. Security Readiness

| Topic | State |
|---|---|
| Threat model | All NFR-SEC requirements appear, and each threat with tests names them |
| Most serious open risk | A stolen device cannot be revoked if nobody can sign in (D-69) |
| **Larger than described** | An overload of the sign-in (D-52) has the same effect **without** a full disk (H-5). D-69 names only storage. |
| Refused revocation | It is only counted, without device and user. The list demanded by RB-9 cannot be created (C-2). |
| Limits for devices | A stolen device may send up to 10 requests per minute and 5 MB per inventory. Its share of the disk is not limited (H-3). |
| Refused tokens and links | Need the same limits as sign-in (H-4); already named in the options document, but missing in SRS §11.3 |
| Revocation during a failure of the archive | It is confirmed but lost if the server is lost too (H-6) |
| M1 risk | Low: local computer, invented data, no devices |

## 7. Test Readiness

| Check | Result |
|---|---|
| Unique IDs | 171 tests, no repetition; AT-115 is unused on purpose |
| References | No reference to a test or requirement that does not exist |
| Tests marked as passed | None. **State of all: not run.** |
| K-12 to K-17 | AT-155, AT-163 to AT-171, AT-158, AT-153 |
| Measurable results | Mostly. "Similar times" and "behaves as decided" (AT-144, AT-150, AT-161) need numbers before the run. |
| Stages | Clear marks. Mixed in AT-144 and AT-157 (E-2). |
| Not possible as written | AT-142, AT-144, AT-149, AT-156, AT-157, AT-170, AT-171 |

**Missing tests:** resumed TLS connection; really full volumes for data and database log; failure of the archive followed by loss of the server; flood of inventory; flood of refused tokens; overload while a device is stolen; attack below all waiting limits; known browser and recovery code after a restore.

## 8. Remaining Blockers

### 8.1 BLOCKER: before the first code

| No. | Blocker | Solution | Decision of the Product Owner |
|---|---|---|---|
| B-1 | D-10 | Explicit answer | May M1 start, and with which parts? |
| B-2 | Decision records not approved | Final judgment for each | Parts 1 to 5: ADR-001, 002, 004, 005, 006, 009, 024, 026. For M1 as a whole also 010, 012, 013, 014, 015, 025. |

### 8.2 FOUNDATION: inside M1, before the named part

| No. | Point | Solution | Decision of the Product Owner | Before part |
|---|---|---|---|---|
| F-1 | K-11, place of the hourly records | Fixed maximum size, apart from audit log and server log | Confirm place and 90 days | 6 |
| F-2 | Plan §1 without the work of D-60 | Add work and tests | Extend the content of M1 (D-33) | 7 |
| F-3 | Audit tables divided by time (H-1) | Decide now, before tables exist | Yes or no | 7 |
| F-4 | K-17: inside or in addition | Total = failures + share; correct AT-142, AT-170, AT-171 | Confirm "inside" | 7 |
| F-5 | K-7, K-8 | One summary per fixed window of 15 minutes: at most 96 per day and log | Accept; changes D-60/2 | 7 |
| F-6 | F1 not exact (H-8) | F1: if no record can be stored, sign-in and all changes get 503; sessions end by time | Confirm; correct AT-144, AT-157 | 8 |
| F-7 | K-10, table for counting is full | All sign-ins get 503, so that limits never become weaker | Confirm | 8 |
| F-8 | E-1, E-4 to E-7 | Correct the texts | None | 7 |

**Can stay open during M1:** D-67 (no slice yet), D-68 (M1 supplies the measurement), values of K-4 and D-63 (starting values, local only), D-15 (invented data only), D-35 (local computer), D-69 (no devices). Condition for all: M1 stays local, without real data and without devices.

### 8.3 Before the slice

PA-11, PA-14 (RA-19), PA-15 (RA-20), PA-31 (RA-18), questions 9 (rest), 11, 13, and 14 (rest) of the readiness audit §10.2, K-9, K-20, D-67, limits for device data and refused tokens (H-3, H-4), and a test for resumed connections.

### 8.4 BEFORE PILOT

| Point | Needed |
|---|---|
| **C-1, F3** | Separate volumes or fixed sizes, measurement of free space, list of all writers, tests with really full disks; depends on D-35 |
| **C-2, D-69** | Decide the gate for agents, durable list of refused revocations, opening per organization; include overload (H-5) |
| H-2, H-3, K-3, K-6, K-18, K-19 | Complete list of writes in the storage state |
| H-6, H-7, N-3, D-31 | Complete restore rehearsal |
| D-15, D-68, D-35, D-11, D-13, D-14, D-16, D-17, D-24, D-29, D-30, PA-19 | Answers of the Product Owner |

## 9. Deferred Decisions

| ID | State | Until |
|---|---|---|
| D-57: recovery of an operator | `DEFERRED` | Before the second factor |
| D-09: macOS | `DEFERRED` | Before macOS work |
| D-12, D-18, D-19 | `OPEN` | After pilot or slice |
| D-28: Windows versions | `OPEN` | Windows milestone |
| RA-08; second-factor step of D-36; RA-27; N-1, N-2, N-4, N-5 | Open | Before the function concerned |

None of them was closed by this audit.

## 10. Phase 04 Initial Scope

Agrees with D-33 and `MVP_DEFINITION.md` §6. The slice starts only after M1.

| Step | Requirements | Tests | Missing approval |
|---|---|---|---|
| 1. Operator creates an organization | FR-IAM-008, FR-ORG-001 | AT-013, AT-100, AT-147, AT-148, AT-159, AT-160 | PA-15; question 9 |
| 2. Owner accepts the invitation | FR-ORG-002, FR-IAM-001 | AT-001, AT-016 (part), AT-114 | Question 11 |
| 3. Linux device enrolls | FR-DEV-001, FR-DEV-002, FR-AGENT-001 | AT-022, AT-023, AT-035 | Limits for refused tokens (H-4) |
| 4. Own identity | FR-DEV-002, FR-AGENT-002, FR-AGENT-003 | AT-024, AT-025, AT-037, AT-039 | PA-11 |
| 5. Device sends its status | FR-MON-001, FR-INV-001 | AT-042, AT-052, AT-057 | Question 14; H-3 |
| 6. Online or offline | FR-MON-002, FR-ADM-001 | AT-058, AT-075 | PA-14 |
| 7. Revoke | FR-DEV-004 | AT-028, AT-169 | — |
| 8. Revoked device is refused | FR-DEV-004/1, /2 | AT-029, AT-126 (planned) | PA-11 |
| 9. Lifecycle in the audit log | FR-AUD-001 to FR-AUD-003 | AT-070 to AT-072, AT-164, AT-165 | PA-31, question 13, K-20 |

The "administrator of the organization" is the Owner in the slice. The second factor is missing there, so the slice runs only in the separate test build (D-44).

## 11. Implementation Authorization Status

| Part | Status | Evidence |
|---|---|---|
| M1 parts 1 to 5 | Not authorized. No known design blocker. | B-1, B-2 |
| M1 part 6 | Not authorized | B-1, B-2, F-1 |
| M1 parts 7 to 9 | **Blocked** | F-2 to F-8 |
| M1 part 10 | Follows the other parts | — |
| Slice | **Blocked** | §8.3 |
| Pilot | **Blocked** | §8.4 |

**Total: BLOCKED.** `CONDITIONALLY READY` was not chosen: the permission is missing, no decision record is approved, and the tests of M1 contradict its decisions. No implementation plan was made, because it is demanded only for `READY FOR IMPLEMENTATION`.

## 12. Recommended Next Step

1. The Product Owner answers F-1 to F-7 (seven short answers).
2. The texts are corrected, including E-1 to E-7, and the changed parts are checked again independently.
3. The Product Owner judges the decision records of B-2.
4. The Product Owner decides D-10. **A smaller start is possible:** only parts 1 to 5, which do not depend on D-60.
5. Independent of this: a copy of the documents outside this computer. Most of them are not in Git yet, and a commit needs permission.
