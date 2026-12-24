# ClassGuard — Volume of the Audit Log: Variants for D-60

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| For | Product Owner |
| Status | D-60: `OPEN`. **This document decides nothing.** All numbers are proposals or assumptions; nothing was measured. |
| Blocks | M1 part 8 (sign-in foundation), part 9 (its tests), and part 7 (audit chains), because ADR-015 waits for the answer |
| Newer document | **The Product Owner has answered:** register §1.3 and `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. This document shows the state before. |

## 1. Problem

| Fact | Source |
|---|---|
| Every sign-in attempt creates an audit record | FR-IAM-001/3 |
| Every record stays for 1 year | SRS §7.1 |
| After a limit is reached, further attempts are refused, but each one would still be recorded | FR-IAM-003, FR-AUD-001/1 |
| Sign-in has no limit for the number of requests that are already blocked | NFR-SEC-005 |
| Records of one organization wait for each other, because they form a chain | ADR-015 |

**One attacker without an account can therefore fill the storage.** If the database disk is full, the whole service stops.

**Calculated example.** `ASSUMPTION`: 1 KB for each record with its index.

| Blocked requests per second | Records per day | Storage per day | Storage per year |
|---|---|---|---|
| 1 | 86,400 | 0.09 GB | 32 GB |
| 10 | 864,000 | 0.9 GB | 315 GB |
| 100 | 8.64 million | 8.6 GB | 3.2 TB |

The log archive for backups needs additional storage. Two more damages are possible: real events are hidden among millions of records, and sign-ins of the attacked organization wait for its chain.

**Other sources without an account:** refused enrollment tokens and refused links are recorded too. They are not part of M1 part 8, but need the same protection before their routes are built.

**Not affected:** requests with 503 during overload create no audit record; they are only counted in the measurements. That rule is itself not yet confirmed (§10, question 6).

## 2. Variants for recording

| Variant | How it works | Advantages | Disadvantages |
|---|---|---|---|
| **A. Individual** | Each blocked attempt is one record | Complete; simplest; fits FR-AUD-001/1 without change | The problem of §1 stays. Needs another protection, for example a hard request limit. |
| **B. Aggregated** | All failed attempts are collected; one summary for each period | Smallest log | Details of the first failures are lost, although they are the most useful ones |
| **C. Hybrid (proposed)** | Up to the limit, each failure is one record. The start of the waiting time is one record, as today. Blocked attempts are only counted. One summary follows at the end of the waiting time. | Details where they matter; few records under attack | More complex than A; needs a counter; the number in a summary cannot be proven attempt by attempt |
| **D. Two logs** | Blocked attempts go individually to the server log with a fixed size; the audit log gets only the summary | Details for some days, without load on the chain | Two places to search; the server log is not protected against alteration; network addresses are stored in one more place |

**Proposed content of a summary** (B, C, D): kind of limit; first and last time; number of blocked attempts; network address, or for limit (c) the number of different addresses; organization and account if they are known; "complete" yes or no. **Never** typed text or a hash of it (D-54).

## 3. Limiting the volume

The hybrid alone is not enough: an attacker with 1,000 addresses can still create about 50 real failures for each address in 15 minutes. That is up to 5 million records per day, unless the four password calculations are slower than that. Therefore layers are needed.

| Layer | Mechanism | Needed with |
|---|---|---|
| 1 | Blocked attempts are only counted (§2) | B, C, D |
| 2 | Upper limit for individual failure records for each log and hour. Above it, failures are also only counted, and the summary says so. **Starts of waiting times and summaries have own upper limits too:** an attacker with 1,000 addresses and invented accounts could otherwise create about 1 million of them per day. | All |
| 3 | Upper limit for open counters. Above it, one common counter for "other addresses" is used. Otherwise the counters themselves could fill the memory. | B, C, D |
| 4 | Warning at a set growth and at 80% of the disk (`OBSERVABILITY_AND_OPERATIONS.md` §3) | All |

An attack on one organization must not use up the limit of another one. Therefore each organization and the platform have their own limit in layer 2.

## 4. Connection with the sign-in limits

| Case | Record in variant C | Answer (D-52) |
|---|---|---|
| Failure below the limit | Individual | 401 |
| Limit (a), (b), or (c) is reached | "Waiting time started," once | 401 |
| Further attempts during the waiting time | Counted only | 401 |
| End of the waiting time | One summary, only if attempts were blocked | — |
| Known browser ends after its own 5 failures | Individual, with the reason (D-50) | 401 |
| Overload | None; measurement only | 503 |

- The answer to the caller must be the same whether an attempt is recorded, counted, or above a limit of the log.
- **Writing the record must not be visible in the response time.** At present, no text decides whether a record is written before or after the answer. Before: no loss, but possibly a visible time. After: no visible time, but a stop of the server can lose a record.
- An additional limit for requests from one address **before** the sign-in (for example with 401 without any work) is possible. It protects the processor, but does not replace this decision.

## 5. Integrity

| Question | Assessment |
|---|---|
| Does a summary fit the chain? | Yes. It is a normal record with its own chain value; ADR-015 does not change. |
| Can somebody change the counter before the summary is written? | Yes, whoever controls the server. The same already holds for records after the last outside value (FR-AUD-002). |
| What happens to counters if the server stops? | In memory: lost; the next record must say "count not complete." In the database: kept, but each blocked attempt causes a write, without growth of the table. |
| Is retention still verifiable? | Yes, no change |

## 6. Retention

| Variant | Effect |
|---|---|
| Everything 1 year, as today | One rule; affordable only with layers 1 and 2 |
| Failures 90 days, everything else 1 year | Smaller, less personal data. But deletion from the middle of a chain breaks the check of FR-AUD-002/3; failures would need their own chain. |
| Individual failures in the server log for some days (variant D) | Small; no protection against alteration |

The legal review of all times is open (D-15). **Proposal:** keep 1 year for now and limit the number, because a second chain is more work and a new risk.

## 7. Behavior when storage is full

Present rule: if the record cannot be stored, an administrative action is not performed (FR-AUD-001). For sign-in, nothing is defined.

| Variant | Behavior | Assessment |
|---|---|---|
| F1. Stop | No sign-in and no change while records cannot be stored | No action without a record. **But an attacker could stop the whole service by filling the log.** |
| F2. Continue | Sign-in works without a record | Service stays; **an attacker could hide actions** by filling the log |
| **F3. Reserve (proposed)** | A part of the storage is reserved for important events. When the normal part is full, blocked attempts and simple failures are only counted. Important events use the reserve. If the reserve is full too, F1 holds. | No unrecorded important action, and an attacker without an account cannot reach F1 through sign-in, **but only if** starts of waiting times and summaries are limited too (§3). More complex; needs a test. |

In all variants, devices keep their last policy, and the operator gets a warning early. How the operator is told is open (D-29).

## 8. Events that must never be lost

These are always individual records, in every variant, and are not counted against the limit of layer 2 (one exception is named in the list):

- successful sign-in and sign-out;
- early end of a known browser;
- start of a waiting time, **up to an own upper limit** for each log and hour. Above it, starts are counted in a summary;
- second factor: registration, reset, recovery, use of a recovery code;
- every administrative change, also refused ones by a signed-in user;
- foreign-access attempts by a signed-in user;
- creation of an organization, operator setup, retention, result of the audit check, restore;
- enrollment, revocation, and suspected copies of devices.

**A successful sign-in after many failures** is the most important sign of a successful attack. It must be visible next to the summary. Repeated refusals of one revoked device are a separate question (RA-18, with PA-31). The same mechanism could be used there.

## 9. Proposed tests

None is entered in the test plan. No test was run.

| No. | Scenario | Expected result |
|---|---|---|
| 1 | One address sends 100,000 blocked attempts | Number of records stays below the limit; the summary contains the correct number |
| 2 | 1,000 addresses attack one organization, also with invented accounts | All limits of layers 2 and 3 hold, also for starts and summaries; the reserve is not used; "other addresses" is used; other organizations are recorded normally |
| 3 | Correct sign-in in the middle of an attack | Individual record; also present if the limit of the log is reached |
| 4 | Stop the server during an attack | No important record is missing; the summary is marked as not complete |
| 5 | Fill the normal part of the storage, then the reserve | Behavior of the chosen variant; a warning exists; no important action without a record |
| 6 | Alter or remove a summary in the database | The next check finds it (AT-072, AT-073) |
| 7 | Compare answers and times: recorded, counted, above the limit | No visible difference (FR-IAM-001/6) |
| 8 | Type a password as name during an attack | Neither text nor hash in summary, counter, or log |
| 9 | Daily retention with summaries | The chain stays verifiable (FR-AUD-002/3) |

## 10. Questions for the Product Owner

| No. | Question | Proposal |
|---|---|---|
| 1 | Which variant for recording: A, B, C, or D? | C |
| 2 | How often is a summary written? | At the end of each waiting time (15 minutes); for a longer attack, once per waiting time |
| 3 | How large is the limit for individual failures? | Starting value 1,000 per hour for each organization and for the platform; confirmed by measurement |
| 4 | How long are the records kept? | 1 year, as today, until D-15 is answered |
| 5 | What happens when storage is full: F1, F2, or F3? | F3 |
| 6 | Is a request with 503 only counted, without an audit record? | Yes |
| 7 | May starts of waiting times be combined above a limit? This changes FR-IAM-003/3. | Yes |
| 8 | May a blocked attempt be recorded or counted after the answer? | Yes for counting; no for the important events of §8 |

**After the answer** these texts change: FR-IAM-001/3, FR-IAM-003/3, FR-AUD-001/1, SRS §7.1 and §7.4, NFR-SEC-005; AT-003, AT-070, and new tests from §9; ADR-014 and ADR-015; `BACKEND_ARCHITECTURE.md` §4; `DATABASE_ARCHITECTURE.md` §3 and §5; `OBSERVABILITY_AND_OPERATIONS.md` §3.
