# ClassGuard — Phase 04 Preparation Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Task | Enter the decisions of the Product Owner in the documents and check the result |
| Phase 04 | **Not permitted (D-10) and not started** |
| Result | Decisions and 44 corrections are entered. **Not ready to start:** see §7. |

## 1. Summary

- 18 decisions are `APPROVED`: 16 completely, D-08 as a direction, D-32 as target versions.
- The architecture now describes Java 21 with Spring Boot for the server and Go for the agent. **No decision record is finally approved.**
- Two independent AI reviewers found no critical and 9 high problems. 6 were corrected. 3 are defects in approved wording and need an answer (§6).
- No finding is resolved. No test of the product was run, because no product exists.

## 2. Decisions

Valid list: `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`.

| Topic | State |
|---|---|
| Approved | D-01 to D-08, D-20 to D-23, D-25 to D-27, D-32 to D-34 |
| Not permitted for now | D-10 |
| Stays open by decision | D-28 (Windows versions and milestone) |
| **New number D-35, `OPEN`** | Method for production and for installation at a customer. The Product Owner left this for a later decision; only the number is new. |
| Not answered | D-09, D-11 to D-19, D-24, D-29 to D-31 |

## 3. Changes in the requirements

| Item | Before | Now |
|---|---|---|
| Functional requirements | 49 | 50 (new: FR-IAM-009, password reset) |
| Non-functional requirements | 30 | 30 |
| User stories | 39 | 40 (new: US-040) |
| Acceptance criteria | 149 | 166 |
| Acceptance tests | 100 | 120, plus 19 planned tests that are only `PROPOSED` |
| Tests of the first slice | 30 | 35, plus 3 that wait for approval of their texts |

All 44 corrections were entered. Three special cases:

| Correction | What was done |
|---|---|
| CR-14 | Its text differed from the answer to D-25. D-25 was used: a lost connection counts if the earlier version connects again. |
| CR-43 | 100 instead of 1,000 simulated devices, because of D-27 |
| CR-04, CR-05, CR-25 | Their waiting times were combined: 24 hours; 72 hours for an only owner or if both credentials are lost |

AT-118 was not entered as a valid test, because no requirement supports it.

## 4. Changes in the architecture

| Topic | Now |
|---|---|
| Server | Java 21, Spring Boot, seven modules |
| Protocol | One OpenAPI file as the only common source; no shared program code |
| Database | Written SQL; Liquibase as a separate step with its own database user; two contexts (organization, platform); separate accounts |
| Backup | Continuous archiving instead of a daily export with a journal (ADR-023) |
| Operation | Open (ADR-022, D-35). Docker Compose only for local development. |
| Security findings | Corrections for 29 of the 30 findings AR-01 to AR-30 were entered as text. AR-29 needs a measurement during construction. AR-17 is described, but its solution is not decided. |

**Small trial** with PostgreSQL 18.1 in a temporary place, deleted afterwards:

| Question | Result |
|---|---|
| May the migration account create a role that bypasses row rules? | No. An administrator must create it once. |
| Does a data change by the migration account work with forced row rules? | **It ends without an error and changes no row.** |
| Is an empty organization value on a reused connection safe? | A simple rule ends with an error; the corrected rule shows no rows. |
| Can a refusal be recorded inside the refused transaction by a second one? | No, it waits for the lock. It must start afterwards. |

## 5. Independent check

| Review | High | Medium | Low |
|---|---|---|---|
| Requirements | 4 | 8 | 8 |
| Architecture | 5 | 8 | 11 |

- **Corrected:** all five high problems of the architecture and one of the requirements; the medium and low points, except those named here.
- **Need an answer:** three high problems of the requirements (N-1 to N-3 in SRS §11.2).
- **Not corrected on purpose:** AT-013 and AT-016 are missing in the approved list of the slice (question in §6). The header of `BACKUP_RESTORE_SECURITY_REVIEW.md` stays as history.
- **Limit:** the corrections made after the reviews were checked only by the author and by script. Both reviewers are AI models. This does not replace a review by a person (D-16).

**Check by script:** no undefined number, no missing document or section, no broken table, no circular dependency; every criterion names a test. The deadlines and tests of the 29 findings are the same as before.

## 6. Questions to the Product Owner

### 6.1 Defects in the approved wording

| ID | Problem | Proposal |
|---|---|---|
| N-1 | A second password reset can never be completed: the link ends after 1 hour, the reset works only after 24 hours | The link ends 1 hour after it takes effect; both credentials can be set in one step |
| N-2 | The operator cannot see whom to contact for a recovery | One recorded route that shows only owners and the recovery contact |
| N-3 | After a restore to an earlier time, an old password or a removed role could be valid again | Apply all changes of access again, not only revocations |
| N-4 | A sleeping laptop looks like a faulty change (PA-06) | Only time awake with a working network counts; one retry |
| N-5 | "On" is not defined for several firewall profiles or partly encrypted computers (PA-03) | A mixed state is never "on" |

### 6.2 Proposed texts for the first slice

| Finding | Proposed text (`PROPOSED`) | Test |
|---|---|---|
| PA-11 | "Repeating an enrollment returns the device only while it is pending or active. For a revoked or retired device, it is refused and recorded. The device proves possession of its private key." | AT-126 |
| PA-14 | "Automatic requests of an open page are not activity. Only an action of the user extends the session." | AT-124 |
| PA-15 | "As long as an organization has no active owner, the operator can issue the first invitation again. The old link ends. Open invitations are listed." | AT-132 |
| PA-31 | "Add to the event list: password changed, invitation cancelled, server command used by the operator." | AT-070 |

### 6.3 Additions that no approved text contains

They were needed to make approved texts usable, or make them stricter. **Please confirm or reject them.**

| Addition | Reason |
|---|---|
| Route to stop a waiting reset; route for the owner to change the recovery contact | CR-06 and CR-25 demand the function but name no route |
| Fields `effectiveAt`, `contactNote`, `confirmedNoAnswer`, `repeat` | Needed for CR-06, CR-14, CR-25 |
| Password reset records are kept 30 days; known browsers 90 days; the log archive 35 days | Same as invitations, the validity of the browser value, and backups |
| "Access is closed before the backup of an upgrade" (NFR-DEPLOY-002) | AT-104 demands that nothing is lost |
| Before the approved device limit is raised, the test is repeated with the larger number | Follows the idea of D-27; the earlier text demanded 1,000 devices |
| Suspected copy gets 409 when it asks for a policy | CR-08 and CR-16 forbid delivery |
| 72 hours also when both credentials are lost | Combination of CR-04 and CR-25 |
| 17 new acceptance criteria, 6 of them in FR-IAM-009 | They make the corrected texts testable |
| Latest point of D-35: before the pilot is prepared | Installation, upgrade, and restore depend on it |
| Product criteria AC-01.7 and AC-12.7; stricter AC-05.6 | D-21 and D-27 |
| AT-013 and part of AT-016 in the first slice (**not entered**) | The slice builds invitations |

## 7. What is missing before Phase 04

1. Answers to §6. N-3 to N-5 can wait for their deadlines in SRS §11.2.
2. Entry of the approved texts for PA-11, PA-14, PA-15, and PA-31.
3. A new independent check of the parts for the foundation and the first slice.
4. Final approval of the decision records.
5. Separate permission to start (D-10).

**Later:** 22 findings with their own deadlines (SRS §11.1); D-28 before the Windows milestone; D-35, a complete restore exercise, the test with 100 simulated devices, budget, and legal advice before the pilot.

**Smaller open work:** the release column in `PRODUCT_CAPABILITY_MAP.md` and the lists in `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` still show the earlier plan. A note in both documents says that `MVP_DEFINITION.md` is valid.

## 8. Repository

| Check | Result |
|---|---|
| Changed in this step | 24 documents; this report is new |
| Files outside `docs/` | None |
| Code, dependencies, database schema, Docker, CI | Not touched |
| Commit, push, reset, stash, checkout, clean | Not used |
| Audit reports and reviews | Not changed |

**Risk:** all work since the first commit exists only on this computer.
