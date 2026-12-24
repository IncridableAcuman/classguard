# ClassGuard — Phase 04: D-75, K-21, and Conditions of F-1, F-3, F-4, F-7

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Basis | Second answer of the Product Owner to `PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` |
| Decisions | D-75 and D-77 (new, for K-21) `APPROVED WITH CONDITIONS`; conditions named for D-70, D-72, D-73; D-71 `APPROVED`; D-76 confirmed. **None is final.** |
| D-10 | `OPEN`. No code was written. |
| Kind of work | Documents only. **No test was run; nothing was built or measured; nothing is marked as passed.** All checks were made by the author of the changes (AI) and are **not** independent. |
| Changes | 74, CH-441 to CH-514, in `PHASE_04_DECISION_ENTRY_CHANGELOG.md` §9, each with old text, new text, reason, and decision IDs |

## 1. Decisions of the Product Owner

Register: `PRODUCT_OWNER_DECISION_REGISTER.md` §1.5 (new). §1.4 (first answer, D-75 `REVISE`) and the history were **not changed**; a pointer and an appended history sentence were added. The next free ID, **D-77**, was used for the decision on K-21; K-21 keeps its row in §2 with the state "answered with conditions (D-77)".

| ID | Point | Status |
|---|---|---|
| D-75 | F-6 version 2: F1 with levels N, S, Z | `APPROVED WITH CONDITIONS` |
| D-77 | K-21: the same 503 when the audit record of a sign-in cannot be stored | `APPROVED WITH CONDITIONS` |
| D-70 | F-1: telemetry, now with written conditions | `APPROVED WITH CONDITIONS` |
| D-73 | F-4: share of K-17, now with written conditions | `APPROVED WITH CONDITIONS` |
| D-72 | F-3: partitions, with the partition account as an additional condition | `APPROVED WITH CONDITIONS` |
| D-71 | F-2: work of D-60 in M1 | `APPROVED` (not final) |
| D-76 | F-7: 503 for all sign-ins when the table for counting is full | `APPROVED WITH CONDITIONS` |

## 2. F-6 (D-75): levels N, S, Z

Entered as **FR-AUD-004/12**; FR-AUD-004/5 points to it; ADR-015; AT-157, AT-176, AT-182.

| | N: normal | S: storage problem has begun, records can still be stored | Z: no audit record can be stored |
|---|---|---|---|
| Sign-in | Normal | Same 503 before any check; no session, no token | Same |
| Sign-out, ending a session, revoking a device, disabling a user | Normal | Performed with the conditions of K-3: change and record in one transaction; success only after both are stored | 503, not performed (K-16); after a refused sign-out the browser removes its cookie and says that the server session may still be open |
| Other changes | Normal | 503, not performed | 503, not performed |
| Session end by time | Always | Always | Always |

S begins at the start mark, or when the next part of the audit tables cannot be created in time (D-72); it ends only above the end mark. In M1 only sign-in, sign-out, and ending sessions exist; revoking and disabling come later, and F1 is not permitted there without D-67. The space between start mark and Z is **counted, not guaranteed** (C-1 is unchanged).

## 3. K-21 (D-77): solution

Entered as **FR-IAM-001/8**; FR-AUD-004/4; ADR-014; AT-181.

1. **Records before the answer.** The password step answers only after every record the attempt needs is stored: for a success, session and audit record in one transaction; for a failure below the limits, its audit record and its row for counting; above the limits, its row for counting.
2. **Same 503.** If one of them cannot be stored, a correct password, a wrong password, an unknown account, and an unknown organization get the same 503 as at overload and in the storage state.
3. **Not a success.** No session, token, cookie, or known browser; no end of an earlier session (D-55); no reset of a count; no record of success. A row for counting that was stored still counts, so no limit becomes weaker.
4. **Storage state at once.** The failure starts the storage state, so following requests get the 503 before any check. Before the password step, the server also reads the latest result of its storage check.

**Check against D-52, D-66, D-36:**

| Decision | Result |
|---|---|
| D-52 | Consistent with version 2: one 503 for every cause, before every 401, with no addition. **Finding K-23 (`OPEN`):** D-77 extends version 2, which is not final; version 1 (`APPROVED`) names only overload. |
| D-66 | Consistent: the failure starts the storage state, after which every sign-in gets 503 before any check; no new audit record is needed. |
| D-36 | "Always the same neutral 401" holds for every answer that is a 401; D-36 already says that D-52 comes first. **Part of K-23:** D-36 names only overload as the reason for 503; a refused sign-in can now also get 503 for D-77. |
| D-60/8 | Narrowed, not contradicted: it **permits** recording failures after the answer; D-77 does not use this permission in the password step. The first start of a waiting time stays after the answer (FR-IAM-003/3). |

**Remaining gap K-22 (`OPEN`, not hidden):** above the limits, a wrong password needs only its row for counting, no audit record. If **only** the audit storage fails and no check has found it yet, wrong passwords still get 401, but the first correct one gets 503. That one request shows a correct password, until the storage state begins. The storage check makes the time short; it does not close it. Ways, **not chosen**: every failure in the password step also writes to the audit storage, or the storage check runs before every password step. AT-181 shows and reports this case and does not count it as passed.

## 4. Conditions of F-1 (D-70) and F-4 (D-73)

| F-1 condition | Where entered |
|---|---|
| Storage apart from the audit log | §7.1 OperationalRecord; NFR-OBS-004; ADR-025 |
| 90 days | Same |
| Own bounded quota; value `OPEN` | Same; measured in M1 part 9 |
| Never the critical reserve of the audit log or its last part | Same; AT-183 |
| No secret credentials (password, token, key, session identifier, hash of typed text) | §7.1; AT-179, AT-183 |
| A full or failed telemetry store does not break security actions, does not start the storage state; lost counts stay in memory | NFR-OBS-004; ADR-025; operations §3; AT-183 |
| Volume and limits measured in M1 | Readiness plan §1.1, parts 6 and 9 |

| F-4 condition | Where entered |
|---|---|
| In the own audit log of each organization | FR-AUD-004/10 |
| Never beyond the limit of the log | FR-AUD-004/1, /10; AT-142, AT-170, AT-171 |
| Never the quota of another organization, the platform log, or the reserve | FR-AUD-004/10; AT-170, AT-141 |
| Normal records cannot take the share, also while it is free | FR-AUD-004/10; AT-170 |
| The share is bounded | FR-AUD-004/10 |
| Size `OPEN` until the measurement in M1 | FR-AUD-004/10; register K-17 |

## 5. Partition account: privilege model (D-72)

Full text: `DATABASE_ARCHITECTURE.md` §3.1 and the account table in §3; ADR-005 addition; AT-180. **Design only, not tested.**

**Why two roles:** PostgreSQL allows creating, attaching, detaching, and removing a part only for the owner of the tables; this has to be confirmed with PostgreSQL 18.7 in M1 part 3. A login account that owned the audit tables could change every audit record. Therefore the tables are owned by a role that cannot sign in, and the login account may only call two functions of that role.

| Element | Rights | Never |
|---|---|---|
| Partition owner (no sign-in) | Owns the audit tables, their parts, and the two functions | Sign-in; superuser; creating roles or databases; bypassing row rules; replication |
| Partition account (login) | Connect; use the schema of the functions; run the two functions | Any right on a table, also reading; other functions; superuser; creating roles or databases; bypassing row rules; replication; inheriting other roles |
| Function 1 | Creates the missing parts up to at most 3 months ahead; names come from the date, never from the input; fixed search path | Changing a record |
| Function 2 | Removes the part of one month only if the month is older than the retention, the part is empty, and the retention record exists | Removing anything else |
| Application, Liquibase, retention, backup, operator command | Cannot run the two functions | — |
| Migration | Changes the structure of the audit tables through the owner role; a written exception on the AT-107 list, like the function owner | — |
| Credential | Own secret in a file of an own system user; never in the configuration of the server or Liquibase; changed separately | — |
| Errors | Repeated in the next run; counted in the telemetry; a failed creation of the next part inside the set time before the month end gives **level S**; a missing present part gives Z | — |
| Tests in M1 | AT-180 (rights), AT-107 (list), AT-176 (failure), AT-177 (lifecycle) | — |

The set time before the month end is a setting; its value is `OPEN`. **An interpretation, to be checked:** "a failed creation leads to S" was read as "inside the set time"; outside that time a failure gives only a warning, because at least two future months exist.

## 6. Changed files

| File | Changes |
|---|---|
| `docs/requirements/SRS.md` | Status; FR-IAM-001/7 (levels), new /8 (K-21); FR-AUD-004/4, /5, /10, /11 (failed creation gives S), new /12 (F1); §7.1 OperationalRecord; NFR-OBS-004; verification lists; §11.3 (D-75, K-21 answered; K-22, K-23 new) |
| `docs/requirements/ACCEPTANCE_TESTS.md` | Status; AT-157, AT-170, AT-176; new AT-180 to AT-183 |
| `docs/requirements/REQUIREMENTS_TRACEABILITY.md` | Version; §1, §2 lists; §4: 197 criteria, 162 tests; §5 rows |
| `docs/architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md` | Lists; numbers by type (Security 40, Recovery 19, total 162) |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-005 addition; ADR-014 (D-77); ADR-015 (D-75, open list); ADR-025 (D-70); all stay `PROPOSED` |
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | Status; pointer in §1.4; new §1.5; §2 rows D-75, K-21, K-22, K-23; history appended |
| `docs/architecture/DATABASE_ARCHITECTURE.md` | Account table; new §3.1; §5.1 rows "Creation" and "Missing part" |
| `docs/architecture/OBSERVABILITY_AND_OPERATIONS.md` | Partition condition with S and Z; telemetry failure |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Status; §1.1 parts 3, 6, 7, 8, 9; notes; §8 |
| `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` | §2.4, §7.3, §8 |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | New §9: CH-441 to CH-514 |
| `docs/implementation/PHASE_04_D75_K21_DECISIONS_REPORT.md` | New: this report |

No source code, schema, migration, dependency, Docker, CI, or runtime configuration was touched. No reset, clean, stash, commit, or push. Git before and after: branch `main`, commit `e7ce375`, nothing staged. A copy of `docs/` from before this step was kept outside the repository for comparison.

## 7. Effect on the scope of M1

- The ten parts and their order of D-33 are **unchanged**; "Not in M1" is unchanged; nothing of the slice or the pilot moves into M1.
- **Part 3:** partition owner, partition account, two functions, own system user and credential; AT-180 and AT-107 (part).
- **Part 6:** telemetry with the conditions of F-1; AT-183.
- **Part 7:** share with the conditions of F-4; lifecycle of parts with a safe S.
- **Part 8:** F1 levels N, S, Z (F-6); K-21; F-7; AT-181, AT-182.
- **Part 9:** storage exhaustion for audit storage, parts, table for counting, and telemetry; measurement also of the telemetry quota and the marks of F1.
- In total, 29 tests of §3.1 now run with their M1 part (25 before). Scope is **not marked final**.
- **K-18 to K-20:** no new decision; nothing of them is shown as approved or added to M1.

## 8. Open points

**Unchanged, as demanded:** D-10, D-67, D-68, D-69 `OPEN`; technical proof of F3 (C-1); all findings of the independent reviewer; decision records of B-2 not approved; K-6, K-9, K-18 to K-20.

| ID | Point | Latest point |
|---|---|---|
| K-22 | One request can still show a correct password before the storage state begins (§3) | Before M1 part 8 |
| K-23 | D-77 needs D-52 version 2 as base; D-36 and version 1 name only overload | Before D-52 version 2 is final |
| Values | Telemetry quota, start and end marks of F1, set time before the month end, share size (K-17), K-4, D-68 | Measurement in M1, then decision |
| Interpretation | "Failed creation → S" read as "inside the set time" (§5) | Independent check |
| D-69 | Three causes stop every sign-in: overload, storage state (now also started by a K-21 failure), full table for counting. Not solved | Blocker before the pilot |

## 9. Consistency (author's check, not independent)

| Comparison | Result |
|---|---|
| SRS ↔ tests | Every test of §3 names only existing criteria (FR-IAM-001/1 to /8, FR-AUD-004/1 to /12); for every test and every requirement it covers, the requirement lists the test. Two gaps found and corrected (AT-181 for FR-AUD-004 and NFR-SEC-005, CH-511 to CH-514). |
| SRS ↔ traceability and mapping | Equal for FR-IAM-001, FR-IAM-004, FR-AUD-004, FR-ORG-005, NFR-SEC-005, NFR-OBS-004 |
| Test IDs | 162 in §3, no repetition; no reference to a missing test |
| ADRs | 005, 014, 015, 025 follow D-72, D-77, D-75, D-70; all `PROPOSED` |
| Register | D-77 new and unique; earlier answer and history kept; nothing `FINAL` |
| M1 readiness, D-60 specification | Agree with the register and the stages of the tests |
| Test results | **None run, none marked as passed** |

## 10. Recommendations for the independent check

1. **K-21/K-22:** try to find any path where a correct and a wrong password still differ (status, header, cookie, time, side effects such as counts, known browser, end of an earlier session), especially with only the audit storage broken and above the limits.
2. **Privilege model:** confirm on PostgreSQL 18.7 that partitions need table ownership; that a role without sign-in can own the tables; that `SECURITY DEFINER` functions with fixed search path cannot be misused through their input; that the migration exception is as narrow as written.
3. **F1 levels:** check that every action of FR-AUD-004/4 has a defined result in N, S, and Z, and that S cannot be left and entered again with small changes (end mark higher than start mark).
4. **Telemetry:** check that no path lets a full telemetry store delay or refuse a security action, or makes telemetry use the audit reserve.
5. **F-4:** check that no order of parallel requests lets normal records use a free share, or one organization use another's share.
6. **D-36, D-52, D-66, D-60/8:** judge the findings K-23 and the narrowing of D-60/8.
7. **Interpretation of "failed creation → S"** (§5).
8. Then the Product Owner decides K-22, K-23, the values after M1, the decision records of B-2, and D-10. A commit needs separate permission.
