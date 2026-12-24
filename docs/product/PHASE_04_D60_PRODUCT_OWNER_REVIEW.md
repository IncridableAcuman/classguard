# ClassGuard — D-60: Review Package for the Product Owner

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| For | Product Owner |
| Subject | The eight questions in `docs/product/PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md` §10, and the five interpretations in `docs/implementation/PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md` §7 |
| State | D-60: `OPEN`. D-10: `OPEN`. **This package approves nothing, and no other document was changed.** |
| Newer document | **The Product Owner has answered:** register §1.3 and `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. This package shows the state before. |

Numbers are calculated or assumed. Nothing was measured, and no test was run.

## 1. Short answer

| No. | Question | Recommendation |
|---|---|---|
| 1 | Way of recording | **C** (hybrid) |
| 2 | Time of the summary | As proposed, with a rule for a stop of the server |
| 3 | Upper limit | **Changed:** 200 per hour **and** 2,000 per day instead of 1,000 per hour |
| 4 | Retention | 1 year, as proposed |
| 5 | Full storage | **F3,** with two more answers (state of the whole platform, share for each organization) |
| 6 | 503 without an audit record | Yes, but one combined record per hour with overload |
| 7 | Combine starts of waiting times | Yes, with separate limits; the first one per account and day is always kept |
| 8 | Count after the answer | Yes for counting only |

**Six points are new since the options document:**

1. **My earlier limit of 1,000 records per hour was too high.** In the worst case it needs 184 GB per year; the pilot server has 80 GB (`ASSUMPTION`).
2. **A signed-in user can also fill the log.** The options document looked only at attackers without an account.
3. **The server log has the same problem.** It writes a line for every request, and no text limits its size or its time.
4. **A "reserve" inside the database is only a counted limit.** It does not help if something else fills the disk.
5. **The table for counting failures has no size limit** (§7, G-5).
6. **The answer at full storage could reveal a correct password** if it is not designed carefully (question 5).

## 2. The eight questions

"Question" and "Proposal" are the exact texts of the options document.

### Question 1

> Which variant for recording: A, B, C, or D?

**Proposal there:** C

| Variant | Requirements | Tests | Decision records | M1 |
|---|---|---|---|---|
| **A.** Individual | FR-AUD-001/1 stays. NFR-SEC-005 needs a hard request limit for sign-in. | New: hard limit | ADR-014 | Part 8 becomes larger |
| **B.** Aggregated | FR-IAM-001/3, FR-AUD-001/1, SRS §7.4 change | AT-003, AT-070 change; new: summary | ADR-015 | Part 8 becomes larger |
| **C.** Hybrid | The same texts as B, and FR-IAM-003/3 (question 7) | The same as B; new: change from single records to counting | ADR-014, ADR-015 | Part 8 becomes larger; part 7 has one more kind of record |
| **D.** Two logs | As B; also retention and personal data for the server log (SRS §7.1, §7.2) | As B; new: size and content of the server log | ADR-015, ADR-025 | Parts 6 and 8 become larger |

**A contradicts itself under attack.** Without a hard limit, the storage fills. With a hard limit, the requests above it are not recorded, so the log is not complete either.

**Recommendation: C.** It keeps the useful first failures and the start of the waiting time.

### Question 2

> How often is a summary written?

**Proposal there:** At the end of each waiting time (15 minutes); for a longer attack, once per waiting time

| Alternative | Assessment |
|---|---|
| At the end of each waiting time | Few records; up to 15 minutes late |
| Every minute | Faster, but up to 15 times more records |
| Only at the end of the attack | "End" is not defined; a long attack stays invisible |

**Recommendation: as proposed.** Condition: after a stop of the server, the next summary says "count not complete." During the waiting time, the record of its start is already visible.

**Affects:** FR-IAM-003, SRS §7.4; new test with a server stop; ADR-015; M1 part 8.

### Question 3

> How large is the limit for individual failures?

**Proposal there:** Starting value 1,000 per hour for each organization and for the platform; confirmed by measurement

Calculated with 1 KB per record (`ASSUMPTION`) and an attack that never stops:

| Limit | One log per year | 21 logs per year (20 organizations and the platform) |
|---|---|---|
| 1,000 per hour | 8.8 GB | **184 GB** |
| 200 per hour, without a daily limit | 1.8 GB | 37 GB |
| **200 per hour and 2,000 per day** | 0.7 GB | **15 GB** |

The archive for backups needs additional space.

**Recommendation: changed to 200 per hour and 2,000 per day for each log.** Starts for existing accounts, starts for unknown accounts, starts for addresses, and summaries get own limits, for example 500 per day each. Together this is about **31 GB per year** in the worst case for failures, starts, and summaries. Other records come in addition. All are settings with starting values.

**Remaining weakness:** an attacker can use up the limit of an organization first and then attack one account. One address can use up the daily limit in 10 hours; details are then missing for the rest of the day. **Condition:** when a limit of the log is reached, one record is written at once. After that, one summary per hour follows, also if no waiting time was started. Otherwise an attack that stays below the sign-in limits would be invisible.

**Affects:** NFR-SEC-005 or a new requirement; new load test; ADR-014, ADR-015; M1 part 8.

### Question 4

> How long are the records kept?

**Proposal there:** 1 year, as today, until D-15 is answered

| Alternative | Assessment |
|---|---|
| 1 year for all | No change; one chain; more network addresses are kept |
| 90 days for failures | Less personal data. Needs a second chain, because records cannot be removed from the middle of a chain (FR-AUD-002/3). |

**Recommendation: as proposed.** A shorter time later is possible for the whole log without a new chain.

**Affects:** nothing now. With 90 days for failures: FR-AUD-002, AT-073, AT-117, ADR-015, and **M1 part 7.**

### Question 5

> What happens when storage is full: F1, F2, or F3?

**Proposal there:** F3

| Variant | Requirements | Tests | Decision records | M1 |
|---|---|---|---|---|
| **F1.** Stop | FR-AUD-001 already says it for administrative actions; sign-in is added | New: full storage | ADR-015 | Part 8, small |
| **F2.** Continue | **Breaks** FR-AUD-001 for sign-in | New: full storage | ADR-015 | Part 8, small |
| **F3.** Reserve | FR-AUD-001 and a new rule for important events | New: normal part full, then reserve full | ADR-015, ADR-025 (warning) | Parts 7 and 8; more work |

**What F3 cannot do.** Audit records, all other data, and the log archive use the same disk. If the archive or other data fills it, the database stops, and no reserve helps. F3 therefore needs two checks: the counted size of the log, and the free space on the disk.

**Missing answer 1: what does a sign-in get when no record can be stored?** A 503 only for the failed record would be dangerous: a correct password would give 503, a wrong one 401. Proposed: "storage full" is one state of the whole platform. It is checked **before** limits, account, and password, and every sign-in gets the same 503. **This extends D-52 and FR-IAM-001/5 and needs an own approval.**

**Missing answer 2: what happens if one organization uses up its share?** Each organization needs an own share of the reserve; otherwise one of them could stop all others.

| Variant | Behavior | Disadvantage |
|---|---|---|
| Sign-in for this organization is refused | Simple | An answer that differs shows that the organization exists. **Not recommended.** |
| **Common share (proposed)** | Its successful sign-ins use a common share of the platform. Changes in this organization are refused until space is free. The operator gets a warning. | The organization cannot be changed for a time; the common share also has an end |

**Recommendation: F3 with the two checks and these two answers.** F2 is not recommended, because an attacker could hide actions.

### Question 6

> Is a request with 503 only counted, without an audit record?

**Proposal there:** Yes

| Alternative | Assessment |
|---|---|
| Only counted | No growth during an attack; the addresses of the attackers are not known |
| One audit record for each | The same storage problem as D-60 itself |

**Recommendation: yes.** Condition: overload is combined per hour into **one record in the platform log** with first start, last end, and number of refused requests, at most 24 per day. Details stay in the server log, and a warning is given. The server log alone is not enough, because a flood removes its oldest lines.

**Affects:** FR-IAM-001/5 (the mark `PROPOSED` is removed), NFR-OBS-003; AT-002, AT-098; ADR-025; M1 parts 6 and 8.

### Question 7

> May starts of waiting times be combined above a limit? This changes FR-IAM-003/3.

**Proposal there:** Yes

Without it, 1,000 addresses with invented accounts can create about 1 million records per day.

**Recommendation: yes,** with separate limits for accounts that exist, for unknown ones, and for addresses (limit (b)). In addition, **the first start of each day for each existing account is always individual.** Otherwise invented accounts, or an attack on one account from many addresses, could push out the warning about a real one. This difference is only inside the log and never visible in an answer.

**Affects:** FR-IAM-003/3; AT-006, AT-113; ADR-015; M1 part 8.

### Question 8

> May a blocked attempt be recorded or counted after the answer?

**Proposal there:** Yes for counting; no for the important events of §8

| Alternative | Assessment |
|---|---|
| Before the answer | Nothing is lost, but the waiting for the audit chain can be visible in the response time |
| After the answer, only for counting | No visible time; a stop of the server can lose some counts |
| After the answer, for everything | **An important event can be lost** |

**Recommendation: as proposed.** Condition: the place for a password calculation is given back **before** the server waits for the audit chain. Otherwise an attack on one organization would slow the sign-in of all others.

**Affects:** FR-IAM-001/3; new tests for a server stop and for equal times; `BACKEND_ARCHITECTURE.md` §4; ADR-015; M1 part 8.

## 3. The five interpretations

The Product Owner gave an initial answer. **The conditions were not named.** The following conditions are therefore proposals.

| No. | Interpretation | Initial answer | Proposed conditions |
|---|---|---|---|
| I-1 | No hash of an unknown account | With conditions | (a) This holds for the **audit log,** summaries, and server log. (b) The table for counting keeps its protected hash for 24 hours (D-41, D-53). |
| I-2 | Delayed 401 at a limit | With conditions | (a) The delay uses no password calculation. (b) Number and time are limited. (c) The Product Owner must accept one exception expressly, **because it does not completely fulfill D-52:** above the number, the time can show a limit, but never whether an account exists. (d) The delay includes the time for the audit record. |
| I-3 | Meaning of "overloaded" | With conditions | (a) It begins after the full waiting time or with a full queue, and ends when a place is free and nobody waits. (b) Values are measured in M1. (c) Question 6 makes it visible. |
| I-4 | Server command refused if an operator exists | `REVIEW REQUIRED` | See §4 |
| I-5 | Refused creation only in the platform log; 503 not in the audit log | With conditions | (a) A wrong form is recorded without the typed text. (b) A reader for the platform log exists before the pilot (PA-19 is `OPEN`). (c) Question 6: one combined record per hour is not a record of a single 503. |

**Important for I-1:** if no hash were kept anywhere, unknown accounts could not be counted. They would then behave differently from real ones, and an attacker could find out which accounts exist. This would break FR-IAM-003/5 and D-52.

### Comparison with the variants of D-60

| Interpretation | A | B | C | D | F1 to F3 |
|---|---|---|---|---|---|
| **I-1** No hash | Fits; repeated attacks on the same unknown name cannot be connected | Fits; the summary says only "unknown account" | Fits, as B | Fits only if the server log follows the same rule | No influence |
| **I-2** Delay | **Difficult:** every blocked attempt waits for the audit chain, so times differ | Good: counting is fast | Good | Good | With a full log, times must stay equal |
| **I-3** Overload | No conflict | No conflict | No conflict | No conflict | F1 and F3 use the same 503; the cause must be visible to the operator |
| **I-4** Command refused | Individual record | Individual | Individual | Individual | Uses the reserve in F3 |
| **I-5** Refused creation; 503 | Fits | Fits | Fits | Fits; the server log can show the 503 | A refused creation is important and uses the reserve in F3 |

**Result:** variant C fits all five. Variant A conflicts with I-2.

## 4. I-4: Setup of the first operator after an expired link

**At present this is part of D-57 (`DEFERRED`):** FR-IAM-008 and question 2 in `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md` §7 say so. **Proposal: decide only this part now.** The case is different, because nobody ever completed the account. Recovery of a completed account stays `DEFERRED`. The link is valid for only 1 hour, so this case will happen in practice.

| Variant | How it works | Security | Requirements and tests | M1 |
|---|---|---|---|---|
| **S1.** As now | Command is refused; a new installation is needed | Safest against misuse; but a small mistake destroys the installation | None | None |
| **S2.** New link (**proposed**) | While the account is not completed, the command creates a new link. The old one ends. | No new power: whoever can run the command could create the first account anyway | FR-IAM-008/3 and /4; AT-100 | Rights table in part 7: the command may at present only read and add, and must also change the link |
| **S3.** S2, and the address can be corrected | As S2; also solves a typing error in the address | As S2 | As S2 | As S2, and the right to change the address of an account that is not completed |
| **S4.** Longer link, for example 24 hours | Fewer expired links | A stolen link works longer; the case still exists | FR-IAM-008; **changes the approved text of 1 hour** | Small |
| **S5.** Setup directly on the command line, without a link | No link that can be stolen | Password on the terminal; the second factor needs a display there | FR-IAM-008; **changes D-38** | Larger |

**Recommendation: S3** with these rules:

1. It works only while the account is "not completed." Afterwards the command is refused, as now.
2. There is always at most one operator account and one valid link.
3. New link and end of the old one happen in one step. If the old link is used at the same moment, exactly one of them wins. The new link also removes a password that was already set and ends every unfinished sign-in of this account. Otherwise somebody with the old link could still register the second factor.
4. Each use, also a refused one, is recorded with the time and the system user, but without the link.
5. The link appears only on the terminal, never in a log.
6. The database itself refuses a change of a completed account by the command.

**Warning sign:** if the command is refused, but nobody completed the account knowingly, somebody else used the link. Then the installation must be treated as taken over and set up again.

**Decision records:** ADR-005 (rights of the command). D-38 stays valid with S2 and S3.

## 5. Audit log and operational data

| Point | Audit log | Table for counting | Operational data (server log, measurements) |
|---|---|---|---|
| Purpose | Prove who did what | Apply the sign-in limits | Find failures and load |
| May an entry be lost? | Important events: no | Yes, but the limits must survive a restart | Yes |
| Protection | Chain and outside value | Rights of the database | Rights of the computer |
| Retention | 1 year | Use for 24 hours | **Not defined** |
| Size limit | **This decision** | **None;** only deleted daily | **Not defined** |
| Typed text or its hash | Never | Protected hash only | Never |
| Network address | Yes | Yes | Not planned at present; needed for D |
| Reader | Owner, IT Administrator; platform log: `OPEN` (PA-19) | Nobody | Operator |

**Proposed rule:** an event belongs to the audit log if it shows an action of a person or changes the security state. If it shows only amount or load, it is operational data.

| Event | Audit log | Operational data |
|---|---|---|
| Successful sign-in; sign-out | Individual | Count |
| Failure below the limit | Individual, up to the limits of question 3 | Count |
| Start of a waiting time | Individual, up to a limit (question 7) | Count |
| Blocked attempt | Only in the summary | Count |
| 503 at overload | No single records; one platform record per hour with overload | Start, end, number |
| Request refused before sign-in (400, 403 `origin_refused`, 413, 415) | — | Count |
| Refused creation of an organization | Platform log, individual | — |
| Permission refusal of a signed-in user | Individual; repetition: §7, G-1 | Count |
| Full storage, use of the reserve | Individual, when it begins and ends | Warning |

**The server log needs its own limit.** It writes a line for every request, also for a blocked one. Proposed: a fixed maximum size; the oldest lines are removed first. Then a flood removes older lines, but does not stop the service. Therefore nothing that must be kept may stand only there.

## 6. Risks

Likelihood and damage: L low, M medium, H high; without protection → with the recommended answers. This is a judgment, not a measurement.

| Risk | Without | With | Remaining |
|---|---|---|---|
| Attacker without an account fills the audit log | H / H | L / M | Limits must be enforced correctly under load |
| Flood fills the server log | M / H | L / L | Older lines are lost |
| Attack fills the table for counting | M / H | M / H | G-5 is open; password calculations slow the growth, but this was not measured |
| Signed-in user fills the log | M / H | M / M | Stays also after the combination in G-1, until lower request limits exist. The person is known and can be disabled. |
| Something else fills the disk | M / H | M / H | **Not solved by D-60;** needs warnings (D-29) and disk planning (D-35) |
| Parallel attempts pass the limits | H / H | L / M | Second check before the calculation is entered (`BACKEND_ARCHITECTURE.md` §4); not tested |
| Parallel attempts block the chain of one organization | M / M | L / M | Changes in this organization can still wait for a moment |
| Overload keeps everybody out | M / H | M / H | **Accepted with D-52:** very many addresses can cause it, and D-60 does not change this |
| Real attack is hidden in the mass | H / M | L / M | Details above the limits are missing |
| Important event is lost at a stop of the server | L / H | L / M | Only counts can be lost |
| Important event is lost at full storage | M / H | L / H | Only if the reserve is also full; then the action is refused |

### Presence of important events for each variant

| Situation | A | B | C | D |
|---|---|---|---|---|
| First failures before a success | Yes | **No,** only a number | Yes, up to the limit | Yes, for some days |
| Success during an attack | Yes, but hard to find | Yes | Yes | Yes |
| Every blocked attempt | Yes, until the storage is full | No | Number | Some days |
| Service during a long attack | **At risk** | Safe | Safe | Safe if the server log is limited |

## 7. Gaps that the eight questions do not cover

| No. | Gap | Proposal |
|---|---|---|
| G-1 | A signed-in user may send 300 requests per minute (NFR-SEC-005). If each one is recorded, also as a successful change, this is up to 432,000 records per day, about 0.4 GB. They would use the reserve. | The same refusal of the same person is combined after 20 records per hour. Successful changes, sign-ins, and sign-outs are not combined. They need a lower request limit for each user and organization, and a warning. **Without it, this risk stays.** |
| G-2 | Size and retention of the server log are not defined | Fixed maximum size, for example 2 GB, and at most 30 days |
| G-3 | Repeated refusals of a revoked device (RA-18) | Same mechanism; decide with PA-31 before the slice |
| G-4 | The table for counting: the application may only read and add, not change | Count blocked attempts in memory. No new right is needed. |
| G-5 | The table for counting also grows during an attack: 1,000 addresses can add up to 4.8 million rows per day, and the archive keeps them for 35 days. The limits of question 3 do not apply to it. | Measure in M1. Limit and behavior at the limit are open; rows may not simply be dropped, because the sign-in limits need them. |

## 8. Effect on M1

| Part | What the recommended answers change |
|---|---|
| 6. Logging | Size limit of the server log; measurement of overload |
| 7. Data model | New kinds of audit records (summary, storage). The form of the chain stays the same. With S2 or S3: rights of the server command. |
| 8. Sign-in | Counters, limits, summaries, reserve, equal times |
| 9. Tests | New tests (§9) |

**ADR-014 and ADR-015** can be extended and checked again after the answers. They stay `PROPOSED`. ADR-025 needs the size limit of the server log, and ADR-005 the rights for S2 or S3. All other decision records for M1 stay as they were judged.

**A smaller first step is possible:** M1 could contain C with limits and F1, and add the reserve (F3) before the pilot. In M1 only test data exists, so F1 cannot hurt anybody. This saves work, but it must not be forgotten.

## 9. Tests after the decision

Proposals. The nine tests in the options document §9 stay; these are added or made exact:

| Scenario | Expected result | Needed for |
|---|---|---|
| Attack for a simulated day with 1,000 addresses, known and invented accounts | No limit of question 3 or 7 is exceeded; the first start of each day for every attacked existing account is visible | 1, 3, 7 |
| Success after the limit of the log is reached | Individual record | 1, 5 |
| Stop of the server during counting | Next summary says "not complete"; no important event is missing | 2, 8 |
| Log full, share of one organization full, reserve full, disk full | Correct behavior in each case; correct and wrong passwords and all organizations always get the same answer | 5 |
| Failures that stay below the sign-in limits, from many addresses | One record when the limit of the log is reached, then one summary per hour | 2, 3 |
| Overload for 10 minutes | No record for single requests; one platform record with start, end, and number | 6 |
| Attack on one organization while another one signs in | The other one is not slowed by the audit chain | 8 |
| Flood of refused requests | Server log keeps its maximum size | G-2 |
| Signed-in user repeats a refused action 10,000 times | Combined after the limit; a successful change is still individual | G-1 |
| New setup link while the account is not completed; old and new link at the same moment; command after completion | Exactly one link works; completed account is unchanged | S2, S3 |

## 10. Answer form

Every line can be changed. **Nothing holds before the Product Owner answers.**

> 1: C.
> 2: as proposed; "not complete" after a stop.
> 3: 200 per hour and 2,000 per day; three kinds of starts and summaries 500 per day each; one record at once when a limit is reached.
> 4: 1 year.
> 5: F3 with the check of the disk; "storage full" gives 503 for every sign-in before all other checks; common share for organizations. (Or: F1 in M1, F3 before the pilot.)
> 6: yes; one combined platform record per hour with overload.
> 7: yes; separate limits; first start per account and day always individual.
> 8: yes for counting only; the calculation place is given back first.
> I-1, I-2, I-3, I-5: approved with the conditions in §3.
> I-4: S3; this part is taken out of D-57.
> G-1, G-2, G-4: as proposed. G-3: with PA-31. G-5: measured in M1, then decided.

After the answer, the texts named here are entered and checked. The decision records for M1 and D-10 stay separate decisions.

## 11. Check record

| Check | Result |
|---|---|
| The eight questions and proposals equal the options document | Yes (script) |
| Independent review (one AI model, read-only) | 9 points: 4 high, 5 medium. All were compared with the sources and corrected; the corrections were checked only by the author. |
| All 60 earlier files in `docs/` | Same SHA-256 checksum as before |
| Changed files | None; only this file is new |
| D-60, D-10 | `OPEN` |
| Repository | `main`, `e7ce375`; 12 changed files and 48 files that are not in Git yet; nothing staged. No reset, clean, stash, commit, or push. |
