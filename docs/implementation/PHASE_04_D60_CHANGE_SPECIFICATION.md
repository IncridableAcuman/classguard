# ClassGuard — D-60: Decisions, Change List, and Test Requirements

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Version | 3. Version 1 had K-1 to K-5 open, version 2 K-12 to K-17. All replaced texts are in `PHASE_04_DECISION_ENTRY_CHANGELOG.md` §6 and §7. |
| Basis | Answers of the Product Owner to `docs/product/PHASE_04_D60_PRODUCT_OWNER_REVIEW.md`, to K-1 to K-5 of version 1, and to K-12 to K-17 of version 2 |
| D-60 to D-66 | `APPROVED WITH CONDITIONS`. **Not final.** |
| D-10 | `OPEN`. Nothing was started. |
| State of the texts below | **Entered** on 2026-12-24 in `SRS.md`, `ACCEPTANCE_TESTS.md`, the traceability, and ADR-005, 014, 015, and 025, all as `PROPOSED`. **Valid is the text there;** §3 to §6 show the preparation, §3.1 the differences. |

No number was measured, and no test was run. The size of 31 GB per year in the review package is only a calculation with an assumed record size of 1 KB.

## 1. Documented decisions

The complete texts with all conditions are in `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` §1.3.

| ID | Short text |
|---|---|
| D-60/1 to D-60/8 | Hybrid recording; summary every 15 minutes with `INCOMPLETE`; 200 per hour and 2,000 per day, and a server limit; 1 year for now; F3 before the pilot, F1 only in M1; 503 only in telemetry; first start per account and day; important events before the answer |
| D-61 | No hash of an unknown account in audit and server logs; protected hash only in the table for counting |
| D-62 | Exception to D-52: the time can show a reached limit during a large attack |
| D-63 | Measurable criteria for overload |
| D-64 | Variant S3 for a setup that was not completed; taken out of D-57 |
| D-65 | Refused creation in the platform log; 503 in telemetry |
| D-66 | Addition to D-52 (version 2): 503 for every sign-in when the audit storage is nearly used up |

## 2. Points that the answers leave open

### 2.1 Answered: K-1 to K-5

The Product Owner answered on 2026-12-24. All five are `APPROVED WITH CONDITIONS`, not final. The complete texts are in the register §1.3. The table below stays as the history of the questions.

| No. | Point | Why it matters | Proposal |
|---|---|---|---|
| **K-1** | **Which accounts keep their first start of the day?** D-60/7 says "each account." If invented accounts are included, an attacker can create records without end, and D-60/3 has no effect. If only real accounts are included, the record itself shows that the account exists. | Two conditions of the answers pull in different directions | Only real accounts, and only in the log of their own organization, which its owners read. They already see the list of users. Platform log, server log, and telemetry never show the difference. |
| **K-2** | **May the log of an organization name a real account?** FR-AUD-001 demands actor and target. D-60/7 says that the account is stored as a protected hash and that normal logs do not show whether an account exists. | An owner cannot react to a hash | Same rule as K-1: name in the log of the own organization. The hash stays only in the table for counting (D-61). |
| **K-3** | **What may a signed-in person do while D-66 holds?** D-66 speaks only about sign-in. Changes are refused without a record (FR-AUD-001). Then a stolen device could not be revoked, and a sign-out could fail. | Security actions must not be blocked by an attack | Sign-out, ending sessions, revoking a device, and disabling a user use a last protected part of the reserve. Other changes are refused; reading works. |
| **K-4** | **Value and division of the server limit** (D-60/3) | One attacked organization must not use up the limit of all others | Each log keeps a guaranteed part; only the rest is shared. Value after the measurement in M1. |
| **K-5** | **S3 and a password that was already set.** With the second factor, a setup can stop after the password. D-64 says that the password of an existing account is not changed. | If the old password stays, somebody with the old link could finish the setup | "Existing account" means a **completed** account. The unfinished data of a setup is deleted with the new link. |

### 2.2 New points from these answers

**The Product Owner answered K-12 to K-17** on 2026-12-24: `APPROVED WITH CONDITIONS`, not final. The complete texts are in the register §1.3. The table stays as the history of the questions. Two answers differ from the proposal: K-13 demands that the fact of reading is never lost, so the record is stored before the content and contains no number of requests; K-17 adds an own upper limit.

| No. | Point | Why it matters | Proposal |
|---|---|---|---|
| **K-12** | **Does "no separate audit record for unknown accounts" hold for every failure, or only for the first start of the day?** | D-54 and D-60/1 demand single records for failures below the limit, also for unknown accounts, without typed text | Only for the start of the waiting time (K-1). Single failures of unknown accounts stay, inside the limits. |
| **K-13** | **How is reading the audit log recorded?** This demand is new; FR-AUD-003 and §7.4 do not contain it. | One record for each page and filter would itself fill the log | One record per person and hour with the number of requests. While D-66 holds, reading is only counted and recorded afterwards. |
| **K-14** | **"Removing a user."** ClassGuard has no function to delete a user. An owner can only **disable** one (FR-ORG-003); the data is deleted 90 days later. | A new delete function would extend the MVP | "Remove" means "disable." No new function. |
| **K-15** | **Second factor again before revoking or disabling** (FR-IAM-005). This check is close to a sign-in, but D-66 stops only sign-in. | If D-66 also stopped the check, K-3 could not work | The check stays possible for people who are already signed in. **Limit:** if nobody is signed in, nobody can revoke a device until space is free. |
| **K-16** | **What happens when the last protected part is also used up?** K-3 demands that these actions work, and also that nothing is confirmed before it is stored. | Both are not possible on a completely full disk | Then these actions are refused with 503, and nothing is confirmed. The browser removes its cookie at sign-out, but the page says that the session on the server may still be open. |
| **K-17** | **The first start of the day counts for the limit of the organization** (K-1). If an attacker uses up this limit first, the record about a real account is missing. | The most useful warning could be suppressed | The limit of each organization contains an own part that only these records may use |

### 2.4 Answered by F-1 to F-7 (D-70 to D-76)

Added on 2026-12-24. Complete texts: register §1.4 and `PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md`. The tables below in §2.3 stay as history.

| Point | Answer | Entered in |
|---|---|---|
| K-7, K-8 | D-74: summary per fixed 15-minute UTC window, at most 96 per day and log; replaces "at the end of each waiting time" of D-60/2 | FR-AUD-004/2, /3; AT-006, AT-143, AT-173 to AT-175 |
| K-10 | D-76: at the limit, 503 for every sign-in; value `OPEN` (D-68) | FR-IAM-001/7; §7.1; AT-149, AT-178 |
| K-11 | D-70: own store, fixed size, 90 days | §7.1; NFR-OBS-004; AT-179 |
| K-17 (inside or in addition) | D-73: inside | FR-AUD-004/1, /10; AT-142, AT-170, AT-171 |
| H-1 | D-72: division by month | FR-AUD-004/11; `DATABASE_ARCHITECTURE.md` §5.1; AT-176, AT-177 |
| F1 exact (H-8) | D-75: first `REVISE`; version 2 answered with conditions (levels N, S, Z) | FR-AUD-004/12; AT-144, AT-157, AT-176, AT-182 |
| K-21 | D-77: same 503 for correct and wrong passwords | FR-IAM-001/8; AT-181. Open: K-22, K-23 |
| K-22, K-23, K-24 | Analysis and proposals, **not approved** (`docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md`) | Planned tests AT-184 to AT-193 |

### 2.3 Still open from version 1

| No. | Point | Why it matters | Proposal |
|---|---|---|---|
| K-6 | **One organization uses up its part of the reserve.** The question was in the review package and was not answered. | A special answer for one organization would show that it exists | A common part of the platform is used for its successful sign-ins; changes in this organization are refused; the operator is warned. Before F3 is built. |
| K-7 | **Attack below the sign-in limits.** The answers do not mention a summary without a waiting time. | Many addresses with few failures each start no waiting time. Above 200 records per hour, this attack would be invisible. | One record at once when the limit of a log is reached; then one summary per hour |
| K-8 | **Limits for combined starts and for summaries.** Not answered | They can also grow | 500 per day for each kind and log, as a starting value |
| K-9 | **Signed-in user fills the log** (G-1 of the review). Not answered | Up to 432,000 records per day for one user | Combine equal refusals; lower limits for changes. Before the slice. |
| K-10 | **Limit of the table for counting, and what happens at the limit** | Rows may not simply be removed, because the sign-in limits need them | Value from the measurement in M1. At the limit, the platform state of D-66 is one possible answer. |
| K-11 | **Storage and retention of telemetry** | A flood removes the oldest lines of the server log, and with them the only trace of an overload | Hourly records are stored apart from the request lines, in a fixed maximum size. Retention proposed: 90 days. |

**Consequence of D-66 that must be known:** while the state holds, the operator cannot sign in either. The storage can then be freed only with access to the server. The steps must be written down and tried before the pilot.

## 3. Requirements to change

"Present" is shortened; "new" is the exact proposal. Marks such as (K-1) show that the text depends on an open point.

| No. | Place in `SRS.md` | Present | New |
|---|---|---|---|
| R-1 | FR-IAM-001/3 | "Every attempt creates an audit record … How repeated blocked attempts are recorded is `OPEN` (D-60)." | "Failures up to the limits of FR-AUD-004 create one audit record each. Blocked attempts are only counted and stand in a summary. For an unknown organization or account, or a wrong form, the record contains only the reason, the network address, and the request number, never the typed text and no hash of it (D-61)." |
| R-2 | FR-IAM-001/5 | "Such a request is not an attempt (`PROPOSED` …)." | "Such a request is not an attempt and creates no audit record. It is counted in the telemetry (D-65)." |
| R-3 | FR-IAM-001/5 | Overload: full waiting time or full queue | Add: "The number of parallel calculations, the longest waiting time, the length of the queue, and the number of delayed answers are settings with documented values (D-63)." |
| R-4 | FR-IAM-001, new criterion 7 | — | "If the storage for the audit log is nearly used up, every sign-in request gets the same 503 as at overload, before limits, account, and password are checked. The state needs no new audit record and ends only when enough storage is free again (D-66)." |
| R-5 | FR-IAM-001/6 | "**Exception, to be confirmed by the Product Owner:** …" | "**Exception (D-62):** if the maximum number of delayed answers is reached, the time can show a reached limit, but never whether an account exists." |
| R-6 | FR-IAM-003/3 | "The start of a waiting time is recorded." | "The start of a waiting time is recorded. Above the limits of FR-AUD-004, starts are combined; the first start of each day for each **existing** account stays a single record in the log of its organization, inside the limit of this log. For unknown accounts, no such record is created (D-60/K-1; order inside the limit: K-17). At the end of each waiting time with blocked attempts, one summary is written." |
| R-7 | FR-IAM-008, alternative flow | "An operator account already exists: the command is refused and changes nothing …" | "The account is not completed: the command creates a new link and can correct the address. In the same step, the old link ends, temporary credentials end, and a stored password hash is deleted (D-60/K-5). The account is completed: the command is refused and changes nothing. Recovery is not built (D-57)." |
| R-8 | FR-IAM-008/3 | "… each use of the command is recorded." | Add: "A refused use is recorded too. The link never appears in a log." |
| R-9 | FR-IAM-008, new criterion 5 | — | "A new link makes the old one useless at once. At most one operator account and one valid link exist. The command never changes a completed and activated account (D-64, D-60/K-5). Data of an unfinished setup never opens a session, contains no password as plain text, and becomes valid only when the setup is completed." |
| R-21 | FR-AUD-001, main flow | "The system stores actor, action, target, result …" | Add: "A failed sign-in to an **existing** account names its sign-in address, only in the log of its organization. For everything else that was typed, R-1 holds (D-60/K-2)." |
| R-22 | FR-AUD-003, new criterion 4 | — | "Reading the audit log is recorded (form: K-13)." In §7.4, add to "Administration": "audit log read." |
| R-23 | FR-IAM-004, FR-DEV-004, FR-ORG-003, alternative flows | — | Add to each: "While the storage state of D-66 holds, this action still works. It is confirmed only after the change and its record are stored (D-60/K-3; K-14 to K-16)." |
| R-10 | FR-AUD-001/1 | "Each action … creates exactly one record …" | Add: "**Exception:** failed and blocked sign-ins above the limits of FR-AUD-004 stand in a summary." |
| R-11 | FR-AUD-001, alternative flow | "The record cannot be stored: the administrative action is not performed." | Add: "The same holds for a sign-in and every other event of the list in FR-AUD-004/4: no successful answer is given before the record is stored." |
| R-12 | **New: FR-AUD-004 — Volume and storage of the audit log** (MUST) | — | See below |
| R-13 | FR-ORG-001/6 and §7.5 | "… only in the platform log … (`PROPOSED` …)" | The mark is removed (D-65). Add: "A wrong form is recorded without the typed text." |
| R-14 | §6.1, codes | 503 `overloaded` | Add: "The same code is used for the state of D-66; no answer shows the difference." The two lines about D-60 under "`OPEN`" are removed. |
| R-15 | §7.1 SignInFailure | Retention only | Add: "Maximum size: value open (K-10)." |
| R-16 | §7.1 AuditEvent | 1 year | "1 year; temporary technical rule until D-15 is answered (D-60/4)" |
| R-17 | §7.1, new entity "OperationalRecord" | — | Hour, kind (overload, storage state, size), first start, last end, number; no account and no typed text; not part of the audit chain; retention open (K-11) |
| R-18 | §7.4 | List of events | Add to "Access": "summary of blocked sign-ins." Add to "Platform": "setup link created again; use of the reserve begins and ends, if a record can be stored." |
| R-19 | NFR-SEC-005 | Sign-in limits | Add: "The size of the records is limited by FR-AUD-004." |
| R-20 | **New: NFR-OBS-004 — Operational records** | — | "Overload is recorded once per hour with start, end, and number of refused requests. Size of audit log, server log, and table for counting is measured, with a warning before each limit. The server log has a maximum size; its oldest lines are removed first (D-60/6)." |

### 3.1 Comparison of the 23 changes with K-12 to K-17

| Change | Effect of K-12 to K-17 | Entered |
|---|---|---|
| R-1 | K-12: also server log and telemetry; hash only for counting | FR-IAM-001/3 |
| R-2 to R-5 | None | FR-IAM-001/5, /6, /7 |
| R-6 | K-12, K-17: none for unknown accounts; own share; record after the answer | FR-IAM-003/3 |
| R-7 to R-9 | None | FR-IAM-008 |
| R-10 | K-13: second exception (reading) | FR-AUD-001/1 |
| R-11 | K-16: refusal is counted in telemetry | FR-AUD-001 |
| R-12 | K-16, K-17: new criteria 9 and 10 | FR-AUD-004/1 to /10 |
| R-13 to R-17, R-19, R-20 | None | FR-ORG-001/6, §6.1, §7.1, §7.5, NFR-SEC-005, NFR-OBS-004 |
| R-18 | K-13: "audit log read" | §7.4 |
| R-21 | K-12: only existing accounts | FR-AUD-001 |
| R-22 | K-13: form decided | FR-AUD-003/4 |
| R-23 | K-14, K-15, K-16 | FR-IAM-004/5, FR-DEV-004/4, FR-ORG-003/4 |
| **R-24, new** | K-15: repeated check of the second factor | FR-IAM-005/3 |

**Checked for contradictions by the author:** D-54, D-60/1, D-61, and K-12 agree: a failure of an unknown account is recorded without text and without hash. K-2 names only existing accounts. K-14 uses the present function FR-ORG-003.

**New points found during the entry (not decided):**

| No. | Point | Entered for now | Proposal |
|---|---|---|---|
| **K-18** | May an owner start to read the audit log in the storage state? | No record, no content: 503. A user who already has a record for this hour can go on. | Let the reading record use the last part: at most one per user and hour, so it cannot be used up by an attack |
| **K-19** | Retention and freeing storage must write a record themselves | Nothing is deleted if the record cannot be stored | A small own place for these two records |
| **K-20** | "Time range" in K-13 | The clock hour of reading | Confirm. The range of the filter would need one record for each filter. |

### 3.2 FR-AUD-004, proposed criteria (state of version 2)

1. A log creates at most 200 single records for failed sign-ins per hour and 2,000 per day. A common limit holds for the whole server. Each organization, the platform log, the telemetry, and the reserve have an own guaranteed size (D-60/K-4). **All sizes are `OPEN` until the measurement in M1.**
2. Above a limit, failures are counted. The number, first and last time, and kind of limit stand in a summary at the end of each waiting time of 15 minutes (K-7 for attacks without a waiting time).
3. If the server stopped or a count is not complete, the summary has the state `INCOMPLETE`. After a start, every waiting time without a summary gets one.
4. These events are always single records and are stored before a successful answer: successful sign-in, sign-out, early end of a known browser, changes of second factor or password, every administrative change, enrollment and revocation, creation of an organization, operator setup, retention, audit check, restore.
5. A reserve is kept for the events of criterion 4. Failed sign-ins and summaries cannot use it. Its last part is kept for sign-out, ending a session, revoking a device, and disabling a user (D-60/K-3). **Before the pilot this is mandatory; in local tests of M1, the service may stop instead (F1).**
6. The storage state of D-66 begins before the reserve is used up, and ends only at a lower level than the one at which it began.
7. All limits also hold for parallel requests and for attacks with many accounts.
8. The steps when a limit is reached, and a controlled way to free the reserve on the server, are written down. Freeing removes no record before its retention ends, and it is recorded itself.

## 4. Test requirements

**Entered** in `ACCEPTANCE_TESTS.md` §3.1, each with precondition, action, expected result, and a security rule. New for K-12 to K-17: AT-163 (unknown accounts), AT-164 and AT-165 (reading, pages), AT-166 (disabling), AT-167 (second factor and revocation), AT-168 (last reserve), AT-169 (interruption, repetition), AT-170 (own share), AT-171 (all kinds together). Planned for D-69: AT-172.

New numbers; the present highest number is AT-140. All are `PROPOSED`. "Demanded" marks the cases that the Product Owner named.

| Test | Type | Covers | Action | Expected result | Stage | Demanded |
|---|---|---|---|---|---|---|
| AT-141 | Security | FR-AUD-004/1 | Attack several organizations and unknown organizations at the same time, from one and from many addresses | No log exceeds its limit, and the server limit holds; an organization that is not attacked still gets its single records | M1 | Yes |
| AT-142 | Security | FR-AUD-004/1, /7, FR-IAM-003/1 | Send 1,000 failures in parallel when 199 records of the hour exist; repeat at the daily limit | Exactly 200 and 2,000 single records; the count in the summary is correct; sign-in limits hold | M1 | Yes |
| AT-143 | Recovery | FR-AUD-004/2, /3 | Stop the server hard during a waiting time, before the summary | After the start, exactly one summary with `INCOMPLETE` exists; no single record is missing; the chain is valid | M1 | Yes |
| AT-144 | Recovery | FR-IAM-001/7, FR-AUD-004/6 | Use up the normal part, then the reserve, then free storage slowly. In each state, sign in with correct, wrong, and unknown data and as operator. | While the state holds, every sign-in gets the same 503 with the same headers and similar times; nothing demands a new audit record; no change between the states at every small difference; then normal sign-in, with a valid chain | F1: M1. F3: **before the pilot** | Yes |
| AT-145 | Integration | NFR-OBS-004, FR-AUD-001/3, FR-IAM-001/3 | Cause overload, blocked attempts, unknown accounts, and a refused creation; search all stores | 503 only in telemetry, once per hour; refused creation only in the platform log; no typed text and no hash of an unknown account outside the table for counting; no log shows whether an account exists, except as decided in K-1 | M1 | Yes |
| AT-146 | Security | FR-AUD-004/5 | Flood with failures, summaries, starts, and normal application data; try to use the reserve with each | Only the events of criterion 4 use the reserve; it cannot be changed through any interface | **Before the pilot** | Yes |
| AT-147 | Security | FR-IAM-008/3, /5 | Create a link, create a new one with a corrected address, use the old one; use both at the same moment; stop a setup after the password and create a new link | The old link gets the neutral refusal at once; exactly one account and one link; unfinished data is gone; every use is recorded without the link | Slice, step 1 | Yes |
| AT-148 | Security | FR-IAM-008/4, /5 | Run the command for a completed operator, with the same and another address | Refused and recorded; address, password, second factor, sessions, and known browsers are unchanged | Slice, step 1 | Yes |
| AT-149 | Load | §7.1 SignInFailure, NFR-OBS-004 | Attack with many addresses and invented accounts until the limit of the table is reached | The size stays below the limit; a warning is given; sign-in limits still work; no answer shows whether an account exists | Measured in M1; limit before the pilot | Yes |
| AT-150 | Security | FR-IAM-001/6 | Exceed the maximum number of delayed answers; compare times of known and unknown accounts; watch memory and connections | Only a reached limit can be seen, never an account; memory and connections stay limited; other routes still answer | M1 | Yes (D-62) |
| AT-151 | Load | FR-IAM-001/5 | Reach each criterion of overload alone: parallel calculations, waiting time, queue | The state begins and ends exactly at the documented values | M1 | — |
| AT-152 | Integration | FR-AUD-004/4 | Make storing the record fail for each event of criterion 4 | No successful answer, and the change does not exist | M1 for existing events | — |
| AT-153 | Security | FR-IAM-003/3, FR-AUD-004/1 | Cause starts of waiting times for an existing account twice on one day and once on the next, and for unknown accounts in a real and in an unknown organization | One single record per day for the existing account, only in its organization; **none** for unknown accounts; every record counts for the limit | M1 | Yes |
| AT-154 | Isolation | FR-AUD-001, FR-AUD-003 | Attack an existing account; read the logs as Owner and IT Administrator of this organization, as Read-only Operator, as a user of another organization, and as Platform Operator | The sign-in address is visible only for the first two; all others are refused or see nothing; reading is recorded | Log: M1. Reading: slice | Yes |
| AT-155 | Security | FR-IAM-001/3, FR-AUD-001/3 | Type marked texts and a password as organization and as address, below and above the limits and at overload; search audit logs, server log, telemetry, and error messages | No typed text of an unknown account and no hash of it anywhere, except the protected hash in the table for counting | M1 | Yes |
| AT-156 | Load | FR-AUD-004/1, /7 | Attack 5,000 existing and invented accounts of one organization in parallel | The log stays below its hourly and daily limit; other organizations are recorded normally | M1 | Yes |
| AT-157 | Recovery | FR-IAM-004, FR-AUD-004/5 | While the storage state holds, sign out and let a session reach its time limit; use the old session | The session has ended on the server; success is answered only after storing; a new sign-in gets 503 | F1: M1. F3: **before the pilot** | Yes |
| AT-158 | Recovery | FR-DEV-004, FR-ORG-003, FR-IAM-005 | While the storage state holds, a signed-in owner confirms the second factor, revokes a device, and disables a user; the last owner is tried too | Both work and are recorded; the device gets 401; the sessions of the user end; the last-owner rule holds | **Before the pilot** | Yes |
| AT-159 | Security | FR-IAM-008/3, /5 | Use the new link of S3 twice, twice at the same moment, and after 1 hour | Exactly one use works | Slice, step 1 | Yes |
| AT-160 | Security | FR-IAM-008/5 | Stop a setup after the password; try to sign in with it; create a new link; search database, logs, and memory files on the disk for the old password and its hash | No sign-in; after the new link, the hash is gone; no plain text anywhere. Backups can still contain the hash for up to 35 days. | Slice, step 1; complete with the second factor | Yes |
| AT-161 | Load | §7.1, NFR-OBS-004 | Fill the server log and the table for counting: with and without indexes in the calculation of size, with parallel writing, during the retention run, and with a full disk | Sizes are measured and reported; the service behaves as decided; no row that a sign-in limit needs is lost | M1: measurement. Limits (D-68): before the pilot | Yes |
| AT-162 | Recovery | FR-AUD-004/6, /8 | Free the reserve with the written steps, by a person who did not write them | Normal sign-in returns; no record is missing; the chain is valid; the action is recorded | **Before the pilot** | Yes |

**The eleven cases that the Product Owner demanded with K-1 to K-5**

| Case | Test |
|---|---|
| No first record of the day for an unknown account | AT-153 |
| Name of an existing account only for permitted readers of its own organization | AT-154 |
| Unknown typed text in no log | AT-155 |
| Many accounts cannot pass the limit of an organization | AT-156 |
| Sign-out and end of a session with a used-up reserve | AT-157 |
| Revoking a device and removing a user with a used-up reserve | AT-158 (disable, K-14) |
| No successful answer if an important action was not stored | AT-152 |
| Old link of an unfinished setup is invalid | AT-147 |
| New link works only once | AT-159 |
| S3 does not touch a completed operator account | AT-148 |
| Temporary credentials end | AT-160 |

**Existing tests to change**

| Test | Change |
|---|---|
| AT-002 | Refers to D-62; storage state moves to AT-144 |
| AT-003 | "One record for each attempt" → "one record for each failure below the limits"; the mark `OPEN` is removed |
| AT-006, AT-113 | Start of a waiting time: single or combined; summary at the end |
| AT-013 | Refused creation with a wrong form: no typed text |
| AT-021 | Deletion also when the table is at its limit |
| AT-070 | Summary as a new kind of record; exception for combined failures |
| AT-073 | Changing a summary is found |
| AT-074 | Reading the log creates its own record (K-13) |
| AT-098 | Hourly telemetry |
| AT-100 | "Run the command again" is divided: account not completed (AT-147) and completed (AT-148) |

## 5. Traceability after the entry

| Requirement | Decision | Tests |
|---|---|---|
| FR-IAM-001/3 | D-60/1, D-61, D-60/K-2 | AT-003, AT-145, AT-155 |
| FR-IAM-001/5 | D-63, D-65 | AT-002, AT-151 |
| FR-IAM-001/6 | D-62 | AT-002, AT-150 |
| FR-IAM-001/7 (new) | D-66 | AT-144 |
| FR-IAM-003/3 | D-60/2, D-60/7, D-60/K-1 | AT-006, AT-113, AT-143, AT-153 |
| FR-IAM-004, FR-DEV-004, FR-ORG-003 (alternative flows) | D-60/K-3 | AT-157, AT-158 |
| FR-IAM-008/3 to /5 | D-64, D-60/K-5 | AT-100, AT-147, AT-148, AT-159, AT-160 |
| FR-AUD-001/1 | D-60/1, D-60/8 | AT-070, AT-152 |
| FR-AUD-001, FR-AUD-003/4 (new) | D-60/K-2 | AT-154 |
| FR-AUD-004/1, /7 (new) | D-60/3, D-60/K-1, D-60/K-4 | AT-141, AT-142, AT-156 |
| FR-AUD-004/2, /3 (new) | D-60/2 | AT-143 |
| FR-AUD-004/4 (new) | D-60/8 | AT-152 |
| FR-AUD-004/5 (new) | D-60/5, D-60/K-3 | AT-146, AT-157, AT-158 |
| FR-AUD-004/6, /8 (new) | D-66, D-60/K-3 | AT-144, AT-162 |
| FR-ORG-001/6 | D-65 | AT-013, AT-145 |
| NFR-OBS-004 (new) | D-60/6; D-68 `OPEN` | AT-098, AT-145, AT-149, AT-161 |
| §7.1 retention of the audit log | D-60/4 | AT-021 |

**Also needed:** a user story and a product criterion for FR-AUD-004 and NFR-OBS-004; the slice list, because AT-147, AT-148, AT-159, and AT-160 belong to step 1 and the M1 tests run in every build (at present 41 tests); `ARCHITECTURE_REQUIREMENTS_MAPPING.md`. `REQUIREMENTS_TRACEABILITY.md` is created again by script after the entry.

## 6. Decision records: proposed changes

All stay `PROPOSED`. No record was changed.

| ADR | Proposed text | Depends on |
|---|---|---|
| **ADR-014** Limits | "Blocked sign-ins are counted in memory; their waiting time stays in the database. The number of records has a limit for each log and for the server. A stop of the server loses counts, and the summary is then `INCOMPLETE` (D-60). Overload has measurable criteria (D-63). Sizes for each organization and for the server are set after the measurement in M1 (D-60/K-4)." | K-8, K-10, D-68 |
| **ADR-015** Audit | "Failed sign-ins above a limit stand in a summary, which is a normal record of the chain. Important events are stored before the answer and have a reserve. When the reserve is nearly used up, sign-in stops for everybody (D-66). The form of the chain does not change. Retention of 1 year is temporary (D-60/4). A failed sign-in names an existing account only in the log of its organization (D-60/K-2). The last part of the reserve is kept for sign-out, ending sessions, revoking devices, and disabling users (D-60/K-3). Reading the log is recorded." | K-6, K-7, K-12 to K-17 |
| **ADR-025** Logs and measurements | "The server log has a maximum size. Hourly records of overload and storage are kept apart from request lines, are not audit evidence, and contain no account. A warning comes before each limit. Telemetry has an own size (D-60/K-4)." | K-11, D-29, D-68 |
| **ADR-005** Row rules and accounts | "The server command may add the first operator account and its link. While the account is not completed, it may also change the address and replace the link. **The database itself refuses every change of a completed account,** so that a mistake in the command cannot take it over (D-64). With a new link, the command deletes the unfinished credentials of the setup, and nothing else (D-60/K-5)." | — |

**Effect on ADR-005:** the rights table in `DATABASE_ARCHITECTURE.md` §3 gives the command only "read" and "add." It would need "change" for the setup link, for the account only in the state "not completed," and "delete" for the unfinished credentials of this account. This is a new exception and belongs to the list that AT-107 compares. No schema was changed.

**Other architecture texts to change after the answers:** `SECURITY_ARCHITECTURE.md` §2 and §9; `BACKEND_ARCHITECTURE.md` §4 and §5; `DATABASE_ARCHITECTURE.md` §3 to §5; `OBSERVABILITY_AND_OPERATIONS.md` §2 and §3; `DEPLOYMENT_ARCHITECTURE.md` (division of the disk); `THREAT_MODEL.md` T-15, T-20, T-22.

## 7. Boundaries of M1 and pilot

### 7.1 Overload criteria (D-63)

| Criterion | Value | State |
|---|---|---|
| Parallel password calculations | 4 | Starting value, not measured |
| Longest waiting time | 2 seconds | Starting value (D-58), not measured |
| Length of the queue | — | `OPEN`; from the measurement in M1 |
| Number of delayed 401 answers | — | `OPEN`; from the measurement in M1 |
| Begin | Full waiting time or full queue | Entered in FR-IAM-001/5 |
| End | A place is free and nobody waits | Entered in FR-IAM-001/5 |

### 7.2 Measurement in M1

| Measured | How | Result is used for |
|---|---|---|
| Size of one audit record with index and archive | 100,000 invented records | Replaces the assumption of 1 KB |
| Growth of audit log, server log, and table for counting during an attack, with indexes | Attack for a simulated day (AT-156, AT-161) | All sizes of D-60/K-4; K-8, K-10; D-68 |
| Parallel writing, retention run, and full disk | AT-161 | Behavior at the limits |
| Largest number of failed sign-ins per second | Load on the developer computer | Growth of the table; confirmed on the real server |
| Queue, waiting time, memory | AT-150, AT-151 | §7.1 |

### 7.3 Stages

| Stage | Permitted | Mandatory |
|---|---|---|
| M1, local, only invented data | F1 with levels N, S, Z (FR-AUD-004/12, D-75) | D-60/1 to /4 and /6 to /8; measurement; proposals for all size limits |
| Slice | Only own devices in the isolated test environment. F1: **Not permitted without an own decision (D-67, `OPEN`).** | D-64 with AT-147 and AT-148 |
| **Pilot** | F1 is **not** permitted | F3; AT-144, AT-146, AT-157, AT-158, and AT-162 completely; limits of server log and table (D-68); written and tried steps to free storage; confirmed values on the real server; D-15 looked at again |

## 8. Risks that are not solved

| Risk | State |
|---|---|
| K-6, K-9, K-18 to K-20, K-22, K-23, D-67, D-68 | Need an answer or a measurement. K-7, K-8, K-10 (behavior), K-11, K-21, F1: answered with conditions (D-70, D-74 to D-77) |
| **Nobody is signed in while D-66 holds** | **Not solved (D-69), blocker before the pilot.** No device can be revoked until space is free. Every session ends after 12 hours at the latest, so this becomes certain in a longer state. |
| Very many addresses can keep the server overloaded | Accepted with D-52 |
| D-66 stops sign-in for everybody, also for the operator | Follows from the decision; needs written steps |
| Other data or the backup archive fills the same disk | The reserve does not help; depends on D-29 and D-35 |
| Details above the limits are missing | Accepted with D-60/1 |
| Counts are lost at a stop of the server | Accepted with `INCOMPLETE` |
| The time can show a reached limit | Accepted with D-62; tested by AT-150 |
| Legal retention | D-15 `OPEN` |

## 9. Preparation of the independent check

**The check has not taken place.** Package for the reviewer: `docs/implementation/PHASE_04_D60_INDEPENDENT_REVIEW_PACKAGE.md`. The checks of the author are not an independent check.

## 10. Changed files and repository

| File | Change in version 3 |
|---|---|
| `docs/requirements/SRS.md` | R-1 to R-24; new FR-AUD-004, NFR-OBS-004, and §11.3 |
| `docs/requirements/ACCEPTANCE_TESTS.md` | New §3.1 (AT-141 to AT-171), AT-172 in §4; nine present tests changed |
| `docs/requirements/USER_STORIES.md` | US-041 |
| `docs/requirements/REQUIREMENTS_TRACEABILITY.md` | §1 to §4 created again by script; new §5 |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-005, 014, 015, 025: proposals and history; all `PROPOSED` |
| `docs/architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md` | Two new requirements, numbers |
| `SECURITY_ARCHITECTURE.md`, `BACKEND_ARCHITECTURE.md`, `DATABASE_ARCHITECTURE.md`, `OBSERVABILITY_AND_OPERATIONS.md`, `THREAT_MODEL.md` (all in `docs/architecture/`) | Only sentences that still said "`OPEN` (D-60)" or would contradict the new text |
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | K-12 to K-17; D-69 as `OPEN` |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Conditions; D-69 as blocker before the pilot |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §7 with old and new texts |
| `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` | New: proposal for D-69 |
| `docs/implementation/PHASE_04_D60_INDEPENDENT_REVIEW_PACKAGE.md` | New: package for the reviewer |

No code, schema, migration, dependency, Docker, CI, or configuration was touched.

**Repository:** branch `main`, commit `e7ce375`; 12 changed files and 51 files that are not in Git yet, all in `docs/`; nothing staged. No reset, clean, stash, commit, or push was used.

## 11. Next steps

1. Independent check with the package of §9.
2. The Product Owner answers K-18 to K-20, and K-7, K-8, K-10, and K-11 before M1 parts 7 to 9.
3. After that, the Product Owner can make D-60 to D-66 final and judge ADR-005, 014, 015, and 025.
4. D-67 before the slice; D-68 and D-69 before the pilot.
5. D-10 stays a separate decision.
