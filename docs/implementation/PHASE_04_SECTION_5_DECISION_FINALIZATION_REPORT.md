# ClassGuard — Phase 04: Finalization of the Decisions about §5

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Basis | Answers of the Product Owner to `docs/product/PHASE_04_SECTION_5_PRODUCT_OWNER_REVIEW.md` |
| Overall status | **BLOCKED** |
| D-10 | `OPEN`. M1 was not started. |
| Newer document | D-60 and the interpretations in §7 were answered: register §1.3 and `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. This report shows the state before. |

## 1. Result

| Part | Status | Reason |
|---|---|---|
| Foundation (M1), parts 1 to 6 and 10 | CONDITIONALLY READY | Text is complete; final approval of the decision records is missing |
| Foundation (M1), part 7 | **BLOCKED** | It creates the audit chains and therefore needs ADR-015, which waits for D-60 |
| Foundation (M1), parts 8 and 9 | **BLOCKED** | D-60: volume of the audit log; part 9 runs the tests of part 8 |
| Start of M1 | **BLOCKED** | D-60, decision records, D-10 |
| First slice | **BLOCKED** | §3 |
| Pilot | **BLOCKED** | §3 |

## 2. Decisions that were accepted

| ID | Rule | Decision | Status |
|---|---|---|---|
| D-50 | 1 | Own limit ends a known browser; both kinds of failures count together | `APPROVED` with conditions |
| D-51 | 2 | 90 days without extension | `APPROVED` |
| D-52 | 3 | Variant B: overload gives 503 for every sign-in and comes before the 401 | `APPROVED` |
| D-53 | 4 | 24 hours of use, then deletion by the next daily run | `APPROVED` with conditions |
| D-54 | 5 | No typed text of unknown accounts in the log | `APPROVED` with conditions |
| D-55 | 6 | One session in one browser | `APPROVED` with conditions |
| D-56 | 7 | Address of the owner only in the log of the organization | `APPROVED` |
| D-57 | 8 | Variant C: recovery of an operator is decided later | **`DEFERRED`** |
| D-58 | 9 | At most 2 seconds of waiting | `APPROVED` with conditions |
| D-59 | 10 | AT-004 and AT-021 in part in the slice | `APPROVED` |

The conditions stand completely in the register §1.2. **41 decisions are `APPROVED`,** 32 before and 9 new.

### 2.1 401 and 503

| Case | Answer |
|---|---|
| Overload, whatever else is true | 503 |
| No overload; wrong credentials, state of the account, or a reached limit | The same neutral 401 |

- D-36, D-48, and D-52 now agree. The register names D-52 at D-36 and D-48. RA-24 stays unchanged in the old report; the register explains it.
- `Retry-After` and waiting times were removed from the sign-in answers. Device routes keep their waiting time, because agents need it.
- **Additional design for the condition "no internal state":** a 401 at a limit is delayed to a similar time as after a password check. Without this, the fast answer would show that a limit is reached. The method was not tested; AT-002 measures it.
- **Remaining limit:** the number of delayed answers is limited, so that they cannot exhaust the server. Above it, the time can show a reached limit, but not whether an account exists.

### 2.2 Operator recovery

- The unapproved rule "present password needed" was removed from the API table. **No frontend document exists** (RA-23), so nothing had to be changed there.
- The recovery option was removed from FR-IAM-008, AT-100, the rights of the server command, and the security architecture.
- Variants and consequences: `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md`.

### 2.3 Check of D-42

The decision itself is correctly `APPROVED`. The sentence "not extended by later sign-ins" stood in its row before the Product Owner had confirmed it. It was removed there and is now D-51.

### 2.4 Correction found by the audit

The limits were checked only once, before the waiting for a password calculation. Many parallel attempts could have passed them. They are now checked again directly before the calculation, and running attempts are counted (`BACKEND_ARCHITECTURE.md` §4, AT-006).

## 3. `OPEN` and `DEFERRED`

| Point | Question | State | Blocks |
|---|---|---|---|
| **D-60** | Records of repeated blocked sign-ins | `OPEN` | **M1 parts 7 to 9** |
| D-10 | Permission to start | `OPEN` | M1 |
| D-08 | Final approval of the decision records | Direction only | M1 |
| PA-11 | Second enrollment of a revoked device | `REVIEW REQUIRED` | Slice |
| PA-14, RA-19 | Automatic requests and activity | `REVIEW REQUIRED` | Slice |
| PA-15, RA-20 | First invitation again | `REVIEW REQUIRED` | Slice |
| PA-31, RA-18 | Additional audit events | `REVIEW REQUIRED` | Slice |
| Question 9, rest | Retention of a used setup link | `OPEN` | Slice |
| Question 11 (RA-15) | What an invitation shows | `OPEN` | Slice |
| Question 13 (RA-16) | Log for foreign access | `OPEN` | Slice |
| Question 14, rest | Facts and history in the slice | `OPEN` | Slice |
| **D-57** (question 15, PA-50) | Recovery of an operator | **`DEFERRED`** | Second factor, pilot |
| RA-08; second-factor step of D-36; RA-27; N-1, N-2, N-4, N-5; D-24 | See the V2 report §3.3 | `OPEN` | Their function |
| D-28 | Windows milestone | `OPEN` | Windows |
| N-3, D-11, D-13 to D-17, D-29 to D-31, D-35, PA-19 | See the register §2 | `OPEN` or `PROPOSED` | Pilot |

## 4. New blocker: volume of the audit log (D-60)

**Problem:** every blocked sign-in would create a record that stays for 1 year. One attacker without an account could fill the storage.

**Proposal, not decided:** `docs/product/PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md`

| Question | Proposal |
|---|---|
| Recording | Variant C: individual up to the limit, then only counted, with one summary for each waiting time |
| Volume | Own upper limit for each organization and for the platform |
| Full storage | Variant F3: a reserve for important events |
| Important events | Always individual, for example a successful sign-in after many failures |
| Retention | 1 year, until the legal review (D-15) |

## 5. Decision records for M1

"Recommended" means: requirements, approved decisions, and the available evidence fit together. **Nothing was approved.** All records stay `PROPOSED`. Sources were read earlier on 2026-12-24 and were not read again; no M1 program exists, so the evidence is documents and small trials.

| ADR | Subject | Judgment | Evidence | Missing or condition |
|---|---|---|---|---|
| 001 | One modular server | **Recommended** | D-34, NFR-MAINT-003 | — |
| 002 | Java and Go | **Recommended,** languages only | D-03, D-04; trial with Spring Boot 4.2.0 | Versions stay targets (D-32) |
| 004 | PostgreSQL 18 | **Recommended** | D-32; trial with 18.1 | 18.7 is tested in M1; if it fails, the version changes |
| 005 | Row rules | **Limited to M1** | FR-ORG-004; rights in `DATABASE_ARCHITECTURE.md` §3; trial with 18.1 | Tables of the slice; question 13; AT-121 is not in M1 |
| 006 | Written SQL, Liquibase | **Recommended** | D-32; trial with Liquibase 5.0.4 | Written SQL is still `PROPOSED` in the readiness plan §3, so the approval must name it |
| 009 | TLS in the server | **Limited to M1:** TLS of the console address ends in the server | NFR-SEC-001, D-44; trial with 4.2.0 | Not included: agent address and device keys (repeat the trial in M3), public certificates (D-35). AT-080 now also checks for plain HTTP. |
| 010 | Sessions on the server | **Limited to M1** | D-42, D-50, D-51, D-55 | RA-08 and PA-14 stay open. The context sentence about suspension was corrected. |
| 012 | Argon2id | **Limited to M1** | NFR-SEC-002, D-52, D-58 | Additional library, parameters, waiting time, and queue are checked and measured in M1 |
| 013 | Jobs | **Limited to M1** | D-41, D-53 | The database lock was not tried; the daily start depends on D-35 |
| 014 | Limits | **Not yet** | D-36 and D-52 fit | D-60 can add a limit or counters |
| 015 | Audit | **Not yet** | D-47, D-54, D-56 fit | D-60 can change records and behavior at full storage |
| 024 | OpenAPI | **Limited to M1:** file and contract test of the server | SRS §6 | Test tool not chosen; generators not tested (M2, M3) |
| 025 | Logs and measurements | **Limited to M1:** logs, `/health`, sign-in counts | NFR-OBS-001, NFR-OBS-002 | Outside check depends on D-29 |
| 026 | Repository and CI | **Limited to M1:** one repository, one local command | D-45 | Scanners not chosen; free quota and the blocking of merges on GitHub not checked |

**Result:** 4 recommended, 8 recommended for the content of M1 only, 2 not yet. "Limited" means: the Product Owner can approve the named content now, and the rest later. No record is recommended as proven by tests of the product.

## 6. Blockers before M1

| No. | Blocker | Who |
|---|---|---|
| 1 | D-60: volume of the audit log. Then the texts named there are entered and checked. | Product Owner |
| 2 | Final approval of the decision records (§5) | Product Owner |
| 3 | D-10: permission to start | Product Owner |

**Parts 1 to 6 do not depend on D-60.** Part 7 creates the audit chains and waits for ADR-015, unless the Product Owner approves the chain format separately. An earlier start of parts 1 to 6 would also need D-10.

## 7. Points that the Product Owner should confirm

| No. | Point | Why |
|---|---|---|
| 1 | D-54: **no hash** in the log | The review offered two ways, and the answer named none (register §1.2) |
| 2 | Delayed 401 at a limit (§2.1), **with one exception:** if the maximum number of delayed answers is reached, the time can show a reached limit | The method is new, and the exception does not completely fulfill D-52 |
| 3 | "Overloaded" means: a sign-in waited its full time, or the queue is full | D-52 does not define the word |
| 4 | The server command is refused if an operator exists, also if the first link expired unused | Follows from D-57. Consequence: a new test installation. |
| 5 | A refused creation of an organization is recorded only in the platform log; a request with 503 creates no audit record | These two rules were named in the review (E-3) and were not answered. They stand in the texts, but are **not** approved. |

## 8. Changed files

| Kind | Files |
|---|---|
| New (3) | `docs/product/PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md`, `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md`, this report |
| Changed in `docs/architecture/` (7) | `ARCHITECTURE_DECISION_RECORDS.md`, `BACKEND_ARCHITECTURE.md`, `DATABASE_ARCHITECTURE.md`, `PRODUCT_OWNER_DECISION_REGISTER.md`, `SECURITY_ARCHITECTURE.md`, `SYSTEM_ARCHITECTURE.md`, `THREAT_MODEL.md` |
| Changed in `docs/implementation/` (3) | `PHASE_04_DECISION_ENTRY_CHANGELOG.md`, `PHASE_04_FINAL_READINESS_AUDIT_V2.md`, `PHASE_04_IMPLEMENTATION_READINESS.md` |
| Changed in `docs/product/` (2) | `MVP_DEFINITION.md`, `PHASE_04_SECTION_5_PRODUCT_OWNER_REVIEW.md` |
| Changed in `docs/requirements/` (3) | `ACCEPTANCE_TESTS.md`, `REQUIREMENTS_TRACEABILITY.md`, `SRS.md` |

86 changes with old and new text: `PHASE_04_DECISION_ENTRY_CHANGELOG.md` §4 (CH-134 to CH-219). In the V2 report and the review, only one line that points to this report was added. The other 42 earlier files have the same checksum as before.

## 9. Checks

| Check | Result |
|---|---|
| Independent auditor (one AI model, read-only) | 11 points: 2 high, 5 medium, 4 low. All were compared with the sources and corrected. |
| Judgment of the 14 decision records | From the auditor; its evidence was compared with the sources and accepted |
| Requirements, criteria, tests | 50 and 30 requirements; 177 criteria (175 before); 120 tests; 41 in the slice |
| Lost requirements, tests, decisions, or findings | None (script) |
| Criteria without a test; circular dependencies; unknown numbers; broken tables | None (script) |
| D-10; decision records | `OPEN`; none approved |
| Code, dependencies, database schema, Docker, CI | Not touched |

**Limit:** the corrections after the audit were checked only by the author and by script. No acceptance test was run, because no product exists.

**Repository:** branch `main`, commit `e7ce375`; 12 changed files and 47 files that are not in Git yet, all in `docs/`; nothing staged. No reset, clean, stash, commit, or push was used. **All work since the first commit exists only on this computer.**

## 10. Next steps

1. The Product Owner answers the questions of D-60 and looks at §7.
2. The answers are entered and checked.
3. The Product Owner approves the decision records.
4. The Product Owner decides about D-10 separately.
