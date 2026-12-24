# ClassGuard — Phase 02 Final Review Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Result | **CONDITIONALLY READY** |
| Phase 04 | **Not ready, not started** |

## 1. Summary

- The scope of the MVP is sound, and all links between documents are complete.
- The requirements must not be approved without corrections. Some would lead to wrong software.
- **The first correction proposal must not be entered as written either.** Only 11 of 44 texts can stay unchanged. Some would permit the operator or an owner to take over an account.
- A backup can be restored without an error message and still bring back revoked devices. This was shown in an experiment.

| Findings | Critical | High | Medium | Low | Total |
|---|---|---|---|---|---|
| This audit (PA) | 0 | 18 | 24 | 9 | 51 |
| Phase 03 security review (AR), confirmed | 1 | 13 | 13 | 3 | 30 |

The lists overlap and must not be added together.

## 2. Critical and high findings

| Finding | Problem | Solution |
|---|---|---|
| AR-01 (Critical) | The key for second factors is in no backup. After loss of the server, nobody can sign in. | CR-29 |
| PA-51 | Incomplete archive is restored without a warning | §5; MR-28 |
| PA-04, PA-44 | A restore brings back ended access | §5; CR-29 |
| PA-01, PA-10, PA-38, PA-39 | Password reset is missing; recovery is incomplete or permits takeover | D-20, D-21 |
| PA-37 | Organization names may be duplicated but shall be used for sign-in | D-05 |
| PA-40 | The proposed sign-in limit permits unlimited guessing | D-23 |
| PA-11 | A revoked device can repeat its enrollment | MR-09 |
| PA-02, PA-41 | A faulty agent version is not stopped | D-25 |
| PA-03, PA-07 | Windows: no definition of "on" and no milestone | MR-03, MR-15, D-28 |
| PA-05, PA-06 | Firewall: real damage is not noticed; a sleeping laptop counts as a failure | D-07, MR-12 |
| PA-08, PA-09 | Several policies have no common version; the original value can be lost | CR-17, CR-18, CR-26 |

The other high findings from Phase 03 (AR-03, AR-05 to AR-07, AR-12 to AR-14) concern mainly the architecture. See `PHASE_02_TRACEABILITY_AUDIT.md` §5.

## 3. Medium and low findings

33 findings are listed in `PHASE_02_INDEPENDENT_AUDIT_REPORT.md` §9. The most important ones: a page that refreshes itself keeps the session open (PA-14); nobody can read platform records (PA-19); the operator is not told about failures (PA-22); archive failure can stop the database (PA-45).

**29 findings of this audit have no correction in the 44 entries.** They need additional text after D-02.

## 4. Corrections

| Final recommendation | Number |
|---|---|
| `ACCEPT` | 11 |
| `ACCEPT_WITH_MODIFICATION` | 29 |
| `NEEDS_PRODUCT_OWNER_DECISION` | 4 (CR-01, CR-20, CR-25, CR-29) |
| `REJECT` | 0 |
| `NEEDS_MORE_EVIDENCE` | 0 |
| **Total** | **44** |

The audit changed two assessments of the independent reviewer (CR-11, CR-38) from `ACCEPT` to `ACCEPT_WITH_MODIFICATION`.

## 5. Backup and restore

### 5.1 Experiments

`EXPERIMENTALLY_TESTED` with PostgreSQL 18.1 in isolated temporary databases without real data. All were deleted.

| Case | Result |
|---|---|
| Complete archive | All revocations, ended sessions, and used tokens stayed |
| Revocation directly before the failure, not yet archived | **Lost** |
| Revocation 12 seconds before the failure (archiving every 5 seconds) | Stayed |
| Synchronous outside copy | The last revocation stayed as well |
| Synchronous copy unreachable | The change **waited** and was not visible to others |
| Log file missing or damaged | Database **started without refusing**; revoked devices active again |
| Log file missing, with the last archived position as mandatory target | Database **refused to start** ; also with a damaged file |
| Stored position too old | Database **started without a warning**; revoked devices, ended sessions, and used tokens were valid again |
| Checking the archive with `pg_waldump` up to this position | Missing and damaged files were found; the complete archive passed |
| Damaged base backup, checked with `pg_verifybackup` | Found |
| Restore to an earlier time | Later revocations were missing; a renewed device had its **old key** again |
| Later revocations taken from the complete archive and applied again | Successful |

**Observed recovery point:** the last completely archived log file. The loss is the time since then. Zero loss is **not** claimed: the synchronous copy was tested on one computer with one kind of failure only.

**A trap for the procedure:** the stored position may contain only what was *confirmed as archived*. In one run, a position one step too new made even a complete archive fail.

### 5.2 Answers

| No. | Question | Answer | Evidence |
|---|---|---|---|
| 1 | What is in the backup? | Now: a daily export of the database. Field key, configuration, and TLS files are missing. | DOCUMENT_REVIEWED |
| 2 | Is log archiving on? | **No.** It is only proposed (D-06). No product database exists. | VERIFIED |
| 3 | Are logs stored outside the server? | Not planned today; part of the proposal | DOCUMENT_REVIEWED |
| 4 | Can completeness be checked? | Yes, with a position stored outside. No document demands it yet. | EXPERIMENTALLY_TESTED |
| 5 | Is the permitted loss defined? | Yes: 24 hours (NFR-REL-002). Proposal: 5 minutes. | VERIFIED |
| 6 | Can revocations be reconstructed safely? | Up to the last archived position, yes. Later ones, no. | EXPERIMENTALLY_TESTED |
| 7 | Can restored devices use old keys? | **Yes.** After an earlier recovery point, the old key is valid again. | Database state tested; agent not tested |
| 8 | Do sessions stay valid? | **Yes**, sessions ended after the recovery point are open again. | EXPERIMENTALLY_TESTED |
| 9 | Do links and tokens stay valid? | **Yes**, a used token was unused again. | EXPERIMENTALLY_TESTED for tokens; links work the same way (ASSUMED) |
| 10 | Does the restore generation prevent reuse? | **No, not as described.** It was planned only for policies. Sessions, links, and tokens must be bound to it. It cannot recognize old device keys; this needs steps 5 and 6 below. | DOCUMENT_REVIEWED |

### 5.3 Proposed restore procedure

Status: `PROPOSED`. Steps 3 to 5 were partly tested; the complete procedure was not.

**Always, during normal operation:** a regular base backup with its checksums; archiving outside the server at least every 5 minutes; after each confirmed file, the position, time, and restore generation are stored in outside storage that the server cannot change or delete.

1. **Lock out the old server.** Take away its address and access to storage. Two active servers are forbidden.
2. **Start closed.** Users and devices get 503, never 401.
3. **Check completeness.** Base backup and archive up to the stored position. The position must also be the **newest** one: if the archive contains later files, it is too old. An error means: stop.
4. **Restore with the position as mandatory target.** If the database refuses, stop.
5. **For an earlier time only:** restore the newest state separately. Apply its later revocations, disabled users, suspensions, removed roles, cancelled tokens, and replaced device keys again.
6. **End everything that is short-lived.** All sessions, invitations, enrollment tokens, recovery and reset links end. Agent releases stop. The restore generation increases.
7. **Compare the audit chain** with the values stored outside, and record the restore.
8. **Name the gap.** The operator and all owners see the lost period. Owners check revocations of this period.
9. **Open in steps:** first the operator, then users, then devices. Devices get tasks only after the owner confirmed step 8.

**Closed in case of doubt:** if step 3, 4, 5, or 7 cannot be completed, nobody is admitted. The operator either finds a complete archive, or ends **all** device credentials, and all devices enroll again (D-31). There is no option "open anyway."

### 5.4 Remaining limits

- Revocations of the last minutes can be lost. Only step 8 catches them.
- An attacker who controls the server can write false data before it is archived.
- Encryption, real outside storage, large databases, and the 4-hour limit were not tested.

Needed tests: AT-088, AT-102 to AT-104, AT-108, AT-128, AT-129, AT-131, AT-139, AT-140. Details: `docs/architecture/BACKUP_RESTORE_SECURITY_REVIEW.md`. Status: `NOT_TESTED`.

## 6. Links between documents

49 functional and 30 non-functional requirements, 39 stories, 100 tests, 149 criteria, 33 capabilities. No duplicate, broken, or missing link (`VERIFIED`). **This proves only the structure.** Nine tests do not prove what they name (`DOCUMENT_REVIEWED`).

## 7. Consistency with Phase 03

- All 30 security findings have a disposition: 9 before the first slice, 13 before the function is built, 8 before the pilot. No finding is solved.
- The architecture documents need the same corrections, additionally for policy checksum, recovery, and restore.
- `PHASE_03_FINAL_REVIEW_REPORT.md` says that this report does not exist. That was correct at that time.
- The technology recommendation is now Java 21 and Spring Boot for the server and Go for the agent. It stays `PROPOSED`.

## 8. Remaining uncertainties

| Topic | Label |
|---|---|
| Firewall, screen lock, and removal on Windows and Ubuntu desktop | NOT_TESTED |
| Device certificates with Java 21 and Tomcat 11 | EXPERIMENTALLY_TESTED; setup in Spring Boot NOT_TESTED |
| 1,000 devices, 4 hours to restore, amount of data | ASSUMED |
| Numbers in the corrected texts (50 failures, 72 hours, 8 minutes) | PROPOSED |
| Legal rules, Windows versions of pilot customers | Outside this audit |
| Shared errors of all AI reviewers | Only an outside review by a person can reduce this |

Eleven disagreements between the reviewers are listed in `PHASE_02_INDEPENDENT_AUDIT_REPORT.md` §8. Six need the Product Owner.

## 9. Product Owner decisions

`PHASE_02_PRODUCT_OWNER_DECISIONS.md` contains 34 decisions. For Phase 02, these are needed: D-01, D-02, D-05 to D-07, D-20 to D-23, and D-25 to D-28. For technology and Phase 04: D-03, D-04, D-08, D-32 to D-34.

## 10. Conditions for Phase 04

1. The decisions named in §9 are made.
2. The recommended texts and the 29 uncovered findings are entered in SRS, stories, and tests.
3. The architecture documents are corrected.
4. The matrix is created again, and the check shows no gap.
5. The architecture is changed to the approved server language.
6. The Product Owner approves the start (D-10).

A Windows test environment is needed before the Windows milestone, and the outside review before outside devices.

## 11. Validation of this audit

| Check | Result |
|---|---|
| Six documents exist | VERIFIED |
| 44 corrections, each exactly once | VERIFIED |
| 30 security findings with a disposition | VERIFIED |
| All identifiers defined, none duplicated | VERIFIED |
| New tests linked to requirements and stories | VERIFIED |
| No decision marked as approved; statuses equal to the first register | VERIFIED |
| Diagrams | None were added |
| Earlier documents unchanged | VERIFIED by checksum |
| Product tests | Not executed; no product exists |
