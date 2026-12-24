# ClassGuard — Phase 04 Final Readiness Audit, Version 2

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Replaces | The statuses in `PHASE_04_FINAL_READINESS_AUDIT.md`. Its findings RA-01 to RA-31 stay as the source. |
| Basis | D-36 to D-49 are entered in requirements, tests, and architecture |
| Overall status | **BLOCKED** |
| Phase 04 | Not started. **D-10 is not approved.** |
| Newer document | `docs/implementation/PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md` contains the answers to §5 and the valid statuses. This report shows the state before. |

**Statuses:** READY; CONDITIONALLY READY (small, named points are missing); NOT READY (text is missing, but needs no decision); BLOCKED (a decision of the Product Owner is needed first).

## 1. Result

| Part | Before | Now | What is missing |
|---|---|---|---|
| Foundation (M1), text | BLOCKED | **CONDITIONALLY READY** | Look at the rules in §5; final approval of the decision records |
| Foundation (M1), start | BLOCKED | **BLOCKED** | D-10 |
| First slice | BLOCKED | **BLOCKED** | §3.1 |
| Pilot | BLOCKED | **BLOCKED** | §3.3 |

**The most important change:** no known product question blocks the text of the foundation any more. The remaining steps before M1 are approvals, not design work.

## 2. Approved decisions

32 decisions are `APPROVED`: 18 earlier ones and D-36 to D-49. D-08 is approved only as a direction, and D-32 only as target versions. Valid list: `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`.

| ID | Entered as |
|---|---|
| D-36 | Same neutral 401 for every refused password step |
| D-37, D-43 | One canonical form for sign-in name and address (SRS §6.1) |
| D-38 | Setup link completes only the account of the server command |
| D-39, D-40, D-49 | Stages of AT-011, AT-012, AT-013, and AT-016 (test plan §2) |
| D-41 | Failed sign-ins: 24 hours |
| D-42 | Known browser: `SECURITY_ARCHITECTURE.md` §2.1 |
| D-44 | Separate test build only in isolation; no way around the second factor in production; TLS in M1 |
| D-45 | CI on GitHub from M2, after separate permission to push |
| D-46 | Four criteria confirmed |
| D-47 | Two audit records with fixed fields and without secrets (SRS §7.5) |
| D-48 | Overload: 503 |

All old and new texts: `PHASE_04_DECISION_ENTRY_CHANGELOG.md`.

## 3. Blockers and open decisions

The Product Owner decides all points in this section.

### 3.1 BLOCKER for the first slice

| Point | Question | State | Blocks step |
|---|---|---|---|
| PA-15, RA-20 | May the operator issue the first invitation again, and through which route? | `REVIEW REQUIRED` | 1 |
| Question 9, rest | How long is a used setup link kept? Proposed: 30 days | `OPEN` | 1 |
| Question 11 (RA-15) | What does an invitation show, and does accepting sign the person in? | `OPEN` | 2 |
| PA-11 | May a revoked device enroll again with the same request? | `REVIEW REQUIRED` | 4, 8 |
| PA-14, RA-19 | Do automatic requests count as activity, and how are they marked? | `REVIEW REQUIRED` | 6 |
| Question 14, rest | Does FR-ADM-002 (facts and history) belong to the slice? | `OPEN` | 5, 9 |
| Question 13 (RA-16) | Which log records foreign access? | `OPEN` | AT-020 |
| PA-31, RA-18 | Which events are added, and may repeated refusals be combined? | `REVIEW REQUIRED` | 8, 9 |

**Not a blocker, but recommended now:** question 15 (PA-50), a forgotten password of an operator.

### 3.2 BLOCKER for the start

| Point | State |
|---|---|
| D-10: permission to start Phase 04 | **Not approved** |
| Final approval of the records for M1: ADR-001, 002, 004, 005, 006, 010, 012 to 015, 024 to 026 | `PROPOSED` |

### 3.3 OPEN for later

| Point | Latest point |
|---|---|
| RA-08: effect of a suspension on open sessions | Before suspension is built |
| D-36 for the second-factor step; RA-27 | Before the second factor |
| N-1 | Before password reset |
| N-2, D-24 | Before operator recovery |
| N-4, N-5 | Before policies, updates, and health data |
| Other additions in `docs/product/PHASE_04_PREPARATION_REPORT.md` §6.3 | Before the function concerned |
| D-28 | Before the Windows milestone |
| N-3, D-11, D-13, D-29, D-31, D-35, PA-19 | Before the pilot |

The other open decisions are in the register §2, and the other findings with their deadlines in `SRS.md` §11.1.

## 4. Readiness by area

### 4.1 Backend

| Area | M1 | Slice | Missing |
|---|---|---|---|
| Module boundaries, package structure | READY | READY | — |
| API contract | CONDITIONALLY READY | BLOCKED | OpenAPI file is written in M1; slice: questions 11, PA-14, PA-15 |
| Database model | READY | BLOCKED | Slice: question 9 and question 13 |
| Security configuration | CONDITIONALLY READY | BLOCKED | M1: rules in §5; slice: PA-14 |
| Migration strategy | READY | READY | — |
| Tests | CONDITIONALLY READY | BLOCKED | Scanners are chosen in M1; slice: AT-124, AT-126, AT-132 are `PROPOSED` |

### 4.2 Frontend (starts with M2)

| Area | Status | Missing |
|---|---|---|
| Structure, components, tests | NOT READY | Frontend architecture document (RA-23) |
| Sign-in flow | BLOCKED | Question 11 |
| Organization context | CONDITIONALLY READY | `GET /api/v1/me` is now complete; screens are missing |
| Navigation by role | CONDITIONALLY READY | Table of screens and permissions |
| API client, error handling | NOT READY | Error codes exist now; text for each code and the OpenAPI file are missing |
| State management | BLOCKED | PA-14 |

### 4.3 Security

| Topic | Status | Missing |
|---|---|---|
| Sign-in and session | CONDITIONALLY READY (M1); BLOCKED (slice) | §5; PA-14, question 11 |
| Second factor | BLOCKED, outside the slice | D-36 for this step, RA-27 |
| Recovery | BLOCKED, outside the slice | N-1, N-2, D-24, PA-50 |
| Permissions | READY | — |
| Isolation of organizations | READY (M1); BLOCKED (slice) | Question 13 |
| Enrollment and revocation | BLOCKED | PA-11, PA-31 |
| Audit | READY (M1); BLOCKED (slice) | PA-31, question 13 |
| Agent communication | CONDITIONALLY READY | Certificate trial with Spring Boot 4.2.1, also for enrollment |
| Backup, restore, deployment | BLOCKED for the pilot | N-3, D-31, D-35 |
| Observability | CONDITIONALLY READY | PA-19, D-29 before the pilot |

## 5. Rules that the Product Owner should look at

The decisions demanded rules for these points, or they follow from the design. The exact wording is new. **A change is easy now and expensive after M1.**

| No. | Rule | Effect |
|---|---|---|
| 1 | "Suspicious activity" means 5 failures in 15 minutes from the known browser itself | Five typing errors end the protection of this browser. If somebody attacks the account at the same time, the user must wait. |
| 2 | The 90 days are not extended by later sign-ins | Every browser becomes unknown after 90 days |
| 3 | A blocked address gets 401 also during overload; everybody else gets 503 | A blocked attacker cannot cause overload. D-48 says "equal for everyone," so please confirm this exception. |
| 4 | Failed sign-ins are deleted once per day | They can exist for almost 48 hours |
| 5 | An unknown organization or account is recorded without the typed text | A password in the wrong field does not reach the log, but the log does not show what was typed |
| 6 | A new sign-in ends an earlier session in the same browser | Operator and owner need two browsers for a demonstration |
| 7 | The platform log contains identity and sign-in name of the organization, but not the address of the owner | Less personal data in the platform log |
| 8 | Recovery of an operator demands the present password | Follows from question 15 being open |
| 9 | A sign-in waits at most 2 seconds for a free password calculation | Starting value, not measured |
| 10 | AT-004 and AT-021 in part were added to the slice | They follow from D-44 and D-41; the list has 41 tests |

## 6. Corrections without a decision

| State | Findings |
|---|---|
| Entered | RA-03, RA-04, RA-05, RA-11, RA-12, RA-13, RA-14, RA-17, RA-22, RA-24, RA-26, RA-28, RA-29, RA-30, RA-31 |
| Entered in part; the rest needs an answer | RA-08 (suspension), RA-18 (event; only `id` and fixed codes of the audit list were entered), RA-21 (FR-ADM-002) |
| Entered with a decision | RA-01, RA-02, RA-06, RA-07, RA-09, RA-10 |
| Not entered on purpose | RA-23: the frontend document depends on questions 9, 11, and 14 and on PA-14 |
| Open | RA-15, RA-16, RA-19, RA-20, RA-25, RA-27 |

## 7. Tests and traceability

| Check (script) | Before | Now |
|---|---|---|
| Functional and non-functional requirements | 50 and 30 | 50 and 30 |
| Acceptance criteria | 166 | 175 |
| Tests | 120, and 19 planned | 120, and 19 planned |
| Tests of the slice | 35 | 41, and 3 that wait for approval |
| Routes | 64 | 65 |
| Lost requirements, criteria, tests, stories, routes, entities, or decisions | — | **None** |
| Criteria without a test; circular dependencies | None | None |

**No test was run, because no product exists.**

## 8. Independent check

Three independent AI reviewers read the changed documents after the texts were entered.

| Review | Result |
|---|---|
| Requirements and tests | 1 high, 7 medium, 8 low |
| Architecture and readiness | 6 blockers for M1, 1 question, 8 smaller points |
| Corrected texts | 5 text defects for M1, 1 later, 4 minor |

All findings about texts were corrected. Examples: the 90 days could be extended without end; a blocked attacker could keep all password calculations busy; a password typed in the wrong field could reach the audit log; the test build had no commands to prepare its database.

**Limit:** the corrections after the third review were checked only by the author and by script. The reviewers are AI models and do not replace a review by a person (D-16).

## 9. Next steps

1. The Product Owner looks at §5 and answers §3.1.
2. The answers are entered, and the frontend architecture document is written.
3. A short independent check covers these changes.
4. The Product Owner approves the decision records for M1.
5. The Product Owner decides about D-10 separately. M1 does not need the answers for the slice. Therefore steps 4 and 5 are also possible before step 2, if the Product Owner wants this.

## 10. Repository

| Check | Result |
|---|---|
| Files outside `docs/` | None changed |
| Code, dependencies, database schema, Docker, CI | Not touched |
| Commit, push, reset, stash, clean | Not used |

**Risk:** all work since the first commit exists only on this computer.
