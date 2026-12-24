# ClassGuard — Phase 04: K-22 and K-23 Analysis, Partition Failure → S

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Basis | Instruction of the Product Owner of this step; D-36, D-52 (v1, v2), D-66, D-72, D-75, D-76, D-77; `PHASE_04_D75_K21_DECISIONS_REPORT.md` |
| State | **K-22, K-23, and the new K-24 stay `OPEN`.** The recommendation in §2 is not approved. D-52 v2 and D-77 are not final. D-10 `OPEN`. |
| Kind of work | Documents only. **No test was run; nothing was built, measured, or tried on PostgreSQL.** Facts about PostgreSQL were read from the official documentation for version 18; version 18.7 itself was not checked. All other checks are by the author (AI) and not independent. |
| Changes | 20, CH-515 to CH-534 (`PHASE_04_DECISION_ENTRY_CHANGELOG.md` §10), plus this report and the review package |

## 1. Invariant

**If an audit record cannot be stored reliably, a correct password, a wrong password, and an account that does not exist get the same external answer.** "Same" means status, body apart from `requestId`, every header, no `Set-Cookie`, the same handling of the connection, and a response time that does not show the result. A 503 is never a successful authentication.

### 1.1 Where D-77 (FR-IAM-001/8) still breaks it

| No. | Cause | Why the answers differ |
|---|---|---|
| G-1 | A wrong password above the limits writes only its row for counting | If only the audit storage fails, a wrong password gets 401 and the first correct one gets 503 (K-22) |
| G-2 | The storage check is earlier than the real write | The storage can fail between them (race); the check only shortens the time |
| G-3 | The table for counting and the audit storage can fail separately | Counter fails: wrong passwords get 503. If a success needs no counter write, a correct password still gets in, and **wrong guesses are neither answered with 401 nor counted**, so the limits stop working |
| G-4 | A success writes session and known browser as well | A fault only in these tables affects only correct passwords |
| G-5 | Different work after the check | Success writes more rows and takes the chain lock; a failure above the limit takes none → time difference |
| G-6 | Error paths of the server | A database error can produce another status, body, header, or a closed connection, unless every error maps to the one 503 |

### 1.2 Failure domains

| Failure | Affects audit writes | Affects counter writes | Detected before the check? |
|---|---|---|---|
| Database not reachable, log of the database (WAL) full | Yes | Yes | Often |
| Counted quota of the log reached (start mark) | Yes (by rule) | No | Yes (counted) |
| Present part missing, wrong right, lock timeout on the audit table | Yes | No | Partly |
| Separate volume of the audit storage full (F3 with separate volumes) | Yes | No | Not always: an insert can succeed until a new page is needed |
| Table for counting full (D-76) | No | Yes | Yes (counted) |
| Right, lock, or disk of the table for counting | No | Yes | Partly |
| Fault only in session or known-browser tables | No | No | No |

## 2. K-22: variants

All variants keep D-77: no session, token, cookie, or known browser on a 503; no reset of a count; the failure starts the storage state at once; every database error in the sign-in path becomes the one 503.

### 2.1 Variant 1: storage check before the password check only

**Model:** before the password calculation, the server reads the storage state (in memory, refreshed at least every second) and deterministic facts (present part ready, counted quota below the start mark, table for counting below its limit). Any problem → 503 before any check. After the check, D-77 as entered.

| | |
|---|---|
| Security | Closes every failure that exists before the request and is visible to the check |
| Weak points | G-1 remains for faults the check does not see; G-2 (race) remains; G-3 remains; G-4 remains |
| Transactions | Unchanged: one transaction after the check |
| Crashes | As today |
| Tests | AT-184, AT-186 |
| Cost | A read of memory and the catalog; no extra write |

### 2.2 Variant 2: durable marker of the attempt before the check

**Model:** before the password calculation, transaction T1 writes and commits an attempt row in the table for counting **and** a marker in the audit storage. If T1 fails → 503 before the check, equal for all. After the check, D-77 as entered.

| | |
|---|---|
| Security | Closes faults that exist at T1, in both domains; closes G-3 (counter fails → 503 before the check) |
| Weak points | A fault between T1 and the closing write still separates success from failure above the limit (G-1, G-2). One marker row per attempt in the audit storage **breaks the volume limits of D-60** (an attack fills it), unless the marker is bounded |
| Transactions | T1 (commit) → check outside any transaction → closing transaction |
| Crashes | A marker without closing must be cleaned and counted as a failure |
| Tests | AT-184, AT-185 (shows the remaining race), AT-187, AT-188 |
| Cost | One more commit per attempt; unbounded audit growth unless bounded |

### 2.3 Variant 3 (recommended): attempt row before the check, symmetric closing transaction

**Model:**

| Step | Content | On error |
|---|---|---|
| T0 (no write) | Read the storage state as in variant 1: overload, storage state, start mark, present and next part ready, table for counting below its limit | 503 before any check |
| T1 (commit) | Insert an **attempt row** in the table for counting (protected hash, request number, "pending"). It counts as a failure until T2 says otherwise. | 503 before the check; starts the state "table for counting failed" |
| Check | Password calculation (also the equal work for unknown accounts), **outside every database transaction**, so that no connection is held during the wait of up to 2 seconds (D-58) | — |
| T2 (commit, one transaction) | **Every result writes into the audit storage of its log and closes the attempt row.** Success: session, known browser if any, record of success, attempt row closed. Failure below the limits: failure record, attempt row stays a failure. Failure above the limits: update of the **counted row of the 15-minute window** of this log (D-74), which lies in the audit storage (same parts, same quota), attempt row stays a failure | Rollback; the same 503 for all; starts the storage state |
| Answer | Only after T2 is committed and durable | — |

| | |
|---|---|
| Security | G-1 closed: every result needs a write in the same audit storage. G-2 closed for the audit storage: the real write decides, not the check. G-3 closed: a counter failure is found in T1 before the check, so no guess is checked without being counted. G-6 closed by the rule "every error → the one 503" |
| Weak points | **R-1 (G-4):** a fault only in session or known-browser tables still affects only correct passwords. These tables are in the same database and volume, so only table-specific faults remain (broken rights after a mistake, corruption, a lock). **R-2 (G-5):** success still writes more and takes the chain lock; the time difference must be measured (FR-IAM-001/6). **R-3:** the counted row of the window is one row per log and window; parallel failures of one log wait for each other. **R-4:** the window row is an audit-storage write but not an audit record of the chain; the summary at the end of the window is still the record |
| Transactions | T1 and T2 are separate commits. No transaction is open during the password calculation. T2 uses the lock order of `DATABASE_ARCHITECTURE.md` §3; the chain lock is taken only when a chain record is written |
| Crashes | Before T1: no trace, no answer, equal for all. After T1, before T2: the attempt row counts as a failure (conservative), no session. After T2, before the answer: a success has a session the browser never received; it ends after 30 minutes without activity; the record of success exists and is true; a repetition is a new attempt. Failures are recorded |
| Side effects | The count of failures above the limits becomes durable instead of in memory, so summaries after a stop are more often complete (fewer `INCOMPLETE`, H-10). This changes the proposal of ADR-014 ("blocked sign-ins counted in memory") for failures above the limits; blocked attempts without a password check stay in memory |
| Tests | AT-184 to AT-188, AT-186 for all four causes, AT-181 (existing) |
| Cost (not measured) | One more commit per attempt (T1) and one row update per failure above the limits. The password calculation (up to 4 at a time, D-63) limits the rate, so the window row sees at most a few parallel updates per log. Each update leaves an old row version for cleanup and writes to the database log. Attempt rows of successes are closed in T2. To be measured in M1 part 9 |

### 2.4 Variant 4 (rejected): 401 instead of 503 when storing fails

Every result gets the same 401 when storing fails. It is equal, but it contradicts D-77 (approved: 503), tells users that a correct password is wrong, and, if the failure is counted, locks out real users and ends known browsers (D-50). Not recommended.

### 2.5 Recommendation

**Variant 3**, with T0 of variant 1 as an early exit. It is the only variant that closes G-1, G-2 (for the audit storage), G-3, and G-6 without unbounded audit growth. R-1 and R-2 remain and need the decision of the Product Owner: accept R-1 as a residual risk, or also write a session-domain row for every failure (more cost; not proposed). **Not approved; K-22 stays `OPEN`.** If approved, it changes M1 parts 7 and 8 (`PHASE_04_IMPLEMENTATION_READINESS.md` §1.1, note) and FR-IAM-001/8, FR-AUD-004/2, ADR-014.

### 2.6 Equality of the 503 answer

Required in every variant, tested by AT-186:

- status 503, code `overloaded`, fixed message; only `requestId` differs, with a fixed length;
- the same header names and values; no `Retry-After`, no `Set-Cookie` (also no deletion of a cookie), no different `Connection` handling;
- 503 before the check is fast for everyone; 503 after T2 comes after the password calculation, like 401 — the time therefore does not depend on the password; the largest permitted difference is fixed before each run.

## 3. K-23: D-36, D-52, D-66, D-77

### 3.1 The decisions

| Decision | State | What it says about 503 |
|---|---|---|
| D-36 | `APPROVED` | Refused sign-in: always the same 401. "At overload, D-52 comes first." |
| D-52 v1 | `APPROVED` (history kept, §1.2 of the register) | Overload: 503 for all sign-in requests, before 401 |
| D-52 v2 | `APPROVED WITH CONDITIONS`, **not final** | v1 + D-66 (storage) + D-62 (time exception) |
| D-66 | With conditions | Storage nearly used up: 503 for every sign-in before any check |
| D-76 | With conditions | Table for counting full: 503 for every sign-in |
| D-77 (K-21) | With conditions, **not final** | Storing fails: the same 503 for correct and wrong |

### 3.2 The four causes

| Cause | Which requests get 503 | Same answer | Internal telemetry | Session or token | Recovery |
|---|---|---|---|---|---|
| **Overload** (D-48, D-52 v1, D-63) | Every sign-in request while the queue is full or a request waited its full time | Yes, before every 401 | Hourly record "overload" with start, end, number | Never | By itself when a place is free and nobody waits |
| **Audit reserve or start mark used up** (D-66, D-60/5, FR-AUD-004/6, /12) | Every sign-in in S and Z; other changes in S and Z; K-3 actions only in Z | Yes, before any check | Hourly record "storage state"; record "begins" and "ends" in the platform log if storable | Never | Only above the end mark and after the record "storage state ends" is stored |
| **Audit storage failure** (D-77, D-72: missing or not ready part, lock timeout, volume) | The request whose T2 fails (variant 3), then every sign-in, because the storage state starts | Yes; before the check after the start of the state | Hourly record "audit storage failure" with kind, no account | Never | As the row above; for parts also FR-AUD-004/11 |
| **Table for counting failed or full** (D-76; T1 of variant 3) | Every sign-in request | Yes, before the check | Hourly record "table for counting" with kind (full or failed) | Never | Full: below the end mark (`OBSERVABILITY_AND_OPERATIONS.md` §3.1). Failed: after a successful test write in the table |

No answer shows which cause holds (FR-IAM-001/7). A 503 is never an attempt that succeeded; a stored attempt row still counts (D-77).

### 3.3 Result

| Check | Result |
|---|---|
| D-36 against the four causes | Agrees **only if** "D-52 comes first" is read as "every cause of the 503 family comes first". D-36 names only overload. |
| D-52 v1 | Covers only overload. Kept unchanged. |
| D-52 v2 | Covers overload and storage; it does not name D-76 and D-77, which are separate decisions on top of it. |
| D-66 | Agrees with all four causes |
| D-77 | Agrees with D-66; depends on v2 for its precedence over 401 |

**Not solved (K-23 `OPEN`):** if D-52 v2 is not made final, the causes 2 to 4 have no approved rule that puts 503 before 401. The only fallback in the approved texts would be the 401 of D-36, which is variant 4 (rejected in §2.4).

**Proposals, not approved, not entered as decisions:**

1. The Product Owner decides D-52 v2, D-66, D-76, and D-77 **together** as one rule, the "503 family": four causes, one answer, before every 401 and before every check of the credentials, never a session.
2. D-36 gets the wording "when a cause of the 503 family holds, it comes first" instead of "at overload". D-36 itself stays `APPROVED`; the change would be a new decision with its own ID.
3. Until then, M1 part 8 cannot be finished, because its tests (AT-144, AT-178, AT-181) rely on v2.

## 4. Partition failure → S

Rule of the Product Owner, entered as FR-AUD-004/11 (`PROPOSED`), `DATABASE_ARCHITECTURE.md` §3.1 and §5.1, `OBSERVABILITY_AND_OPERATIONS.md` §3.2.

| Rule | Entered as |
|---|---|
| The present part cannot accept a record → storage state at once | FR-AUD-004/11. **K-24 (`OPEN`):** the rule says S, but FR-AUD-004/12 defines this state as Z (no record can be stored), where sign-out is refused (K-16). Entered: the state begins at once, its level is Z while nothing can be stored. To be confirmed. |
| Next part not ready before the safety deadline → S | FR-AUD-004/11 |
| Failed creation → alert and recovery start | FR-AUD-004/11; operations §3.2 |
| The deadline is watched also while the present part works | Check at start and at least every 5 minutes |
| Return to N only after existence and writability are checked | Both parts ready (checked again, never from a stored result), storage above the end mark, record "storage state ends" stored in the present part |

**Proposed measurable deadline:** the part of the next month must be *ready* **7 days before the start of the next month, 00:00 UTC**. Urgent alert at 14 days; alert at every failed run; normal target: the present month and the next two exist.

- **Ready** means the part exists with the exact bounds of the month, its indexes, forced row rules, the partition owner as owner, only the rights of the list, and a test write in it succeeded.
- **Why 7 days:** the system is run by one person (RSK-26). A week leaves time to correct a cause after an absence, while S never comes earlier than needed. The value is a proposal.

**Limits of the check (NOT VERIFIED):** a test write that is undone proves that the part exists and accepts rows, not that the disk has free space. Free space is covered by the counted quota and the storage state.

## 5. PostgreSQL privilege analysis

Details: `DATABASE_ARCHITECTURE.md` §3.1 (model) and §3.2 (facts and NOT VERIFIED points).

| Topic | Rule | Basis |
|---|---|---|
| Table owner | Partition owner (no sign-in) owns the audit tables, their parts, the schema, and the two functions | Owner, schema owner, or superuser can drop a table (documented) |
| Creating parts | Function 1: new table, matching `CHECK`, forced row rules, then `ATTACH PARTITION` | `ATTACH` needs `SHARE UPDATE EXCLUSIVE` on the parent, `PARTITION OF` needs `ACCESS EXCLUSIVE` (documented). Ownership needed for attaching: **NOT VERIFIED** |
| Removing parts | Function 2 with conditions; short lock waiting time; quiet hour | `DROP TABLE` and `DETACH` take `ACCESS EXCLUSIVE` on the parent (documented); `CONCURRENTLY` not in a transaction: **NOT VERIFIED** |
| `SECURITY DEFINER` | Both functions; owner of created parts expected to be the partition owner | Owner of new objects "normally the role that executed the creation statement" (documented); for a definer function: **NOT VERIFIED** |
| Schema rights | Nobody else has `CREATE` on the schema of the audit tables and functions | `public` without `CREATE` for `PUBLIC` in new databases since 15 (documented) |
| `search_path` | `pg_catalog`, own schema, `pg_temp` last | Documented recommendation |
| Execution right | `REVOKE EXECUTE ... FROM PUBLIC`, then only to the partition account | New functions are executable by `PUBLIC` (documented) |
| Application account | No right on the functions or on any part directly; reads and adds audit records through the parent only | Rights and row rules on direct access to a part: **NOT VERIFIED** |
| Liquibase account | Member of the partition owner with `INHERIT FALSE`, `SET TRUE`; uses it only for structure | Options documented; behavior with Liquibase **NOT VERIFIED** |
| Partition login account | Connect, schema usage, execute of the two functions; never a member of the owner; not superuser, no `BYPASSRLS` | Owners bypass row rules unless forced and can change the force (documented) |

All NOT VERIFIED points are planned test AT-193 (M1 part 3).

## 6. New tests

Planned in `ACCEPTANCE_TESTS.md` §4 (not in §3), because K-22 has no approved requirement text. Status `PROPOSED`; **not run, not passed.**

| Test | Checks | Latest point |
|---|---|---|
| AT-184 | Audit storage failure found before the password check | Before M1 part 8 |
| AT-185 | Failure between check and write | Before M1 part 8 |
| AT-186 | Equality of all 503 answers for correct, wrong, unknown, for all four causes | Before M1 part 8 |
| AT-187 | Crash at every point of T1, check, T2, answer; no session on 503 | Before M1 part 8 |
| AT-188 | Failure of the table for counting | Before M1 part 8 |
| AT-189 | Start mark (F1) and reserve (F3) used up | M1; pilot |
| AT-190 | Safety deadline passed | Before M1 part 7 |
| AT-191 | Failed creation of a part | Before M1 part 7 |
| AT-192 | Return from S and Z | Before M1 part 8 |
| AT-193 | NOT VERIFIED PostgreSQL points as experiments | M1 part 3 |

Existing tests that already cover parts of the list: AT-181 (no session or token on 503), AT-176 (failed creation, now with the deadline), AT-178 (full table), AT-144, AT-182.

## 7. Independent review package

`docs/implementation/PHASE_04_K22_K23_INDEPENDENT_REVIEW_PACKAGE.md`. It is written for a reviewer who has not seen this conversation and may only read files. **The review has not taken place.**

## 8. Changed files

| File | Change |
|---|---|
| `docs/requirements/SRS.md` | FR-AUD-004/11 (deadline, return); §11.3 K-22, K-23 pointers, K-24 new |
| `docs/requirements/ACCEPTANCE_TESTS.md` | §4: AT-184 to AT-193; AT-176 uses the deadline |
| `docs/requirements/REQUIREMENTS_TRACEABILITY.md`, `docs/architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md` | 30 planned tests |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-014: proposal for K-22 (not approved) |
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | §2: K-22, K-23 pointers; K-24 new. D-52 v1 and all history unchanged |
| `docs/architecture/DATABASE_ARCHITECTURE.md` | §3.1 model made exact; new §3.2; §5.1 deadline |
| `docs/architecture/OBSERVABILITY_AND_OPERATIONS.md` | New §3.2 |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | §1.1 note on the possible effect; nothing entered |
| `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` | §2.4 pointer |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §10: CH-515 to CH-534 |
| `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md`, `PHASE_04_K22_K23_INDEPENDENT_REVIEW_PACKAGE.md` | New |

No source code, schema, migration, dependency, Docker, CI, or runtime configuration was touched. No reset, clean, stash, commit, or push; git before and after: `main`, `e7ce375`, nothing staged. A copy of `docs/` before this step is kept outside the repository.

## 9. Remaining blockers

| Blocker | For |
|---|---|
| D-10 `OPEN` | Everything |
| Decision records of B-2 not approved | M1 |
| K-22 (choice of variant; R-1, R-2), K-23 (503 family), K-24 (S or Z) | M1 parts 7 and 8 |
| D-52 v2 and D-77 not final | M1 part 8 |
| NOT VERIFIED PostgreSQL points (AT-193) | M1 part 3 |
| Values: deadline 7 days, telemetry quota, marks, share, K-4, D-68 | Measurement in M1, then decision |
| D-67 | Slice |
| D-68, D-69, F3 without technical proof (C-1) | Pilot |
| Independent review of this step | Before any of the above becomes final |
