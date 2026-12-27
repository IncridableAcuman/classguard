# ClassGuard — Product Owner Decision Register

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | **Valid list of all decisions.** 41 `APPROVED` on 2026-12-24 (18 in §1, 14 in §1.1, 9 in §1.2). 7 more are `APPROVED WITH CONDITIONS` (§1.3); they are **not final** before an independent check. D-70 to D-76 (§1.4): D-71 `APPROVED`, five `APPROVED WITH CONDITIONS`, D-75 `REVISE` at first; in the second answer (§1.5), D-75 and D-77 (K-21) `APPROVED WITH CONDITIONS`, and the conditions of D-70, D-72, D-73, and D-76 were named. **None of them is final.** D-10 (second answer) and D-78 to D-81 (answers to Q-1 to Q-4): §1.6, not final. D-82 to D-97 (fourth answer, §1.7): decision records and OQ-1 to OQ-9, not final. D-98 to D-103 (fifth answer, §1.8): AQ-1 to AQ-6, not final. D-104 to D-106 (sixth answer, §1.9): module rule, secret files, administrator file, not final. D-107 to D-114 (seventh answer, §1.10): U-1 to U-6, permissions of secret files, tests of part 2, not final. D-115 (ninth answer, §1.11): answer to plain HTTP on the HTTPS port, not final. D-116 (tenth answer, §1.12): acceptance of M1 part 2. D-117 to D-124 (eleventh answer, §1.13, 2026-12-25): closure decisions of M1 part 3 (A to H). D-126, D-127 (twelfth answer, §1.14, 2026-12-25): M1 part 4 accepted, AT-193 PASS. D-128, D-129 (§1.15): M1 parts 5 and 6 accepted. D-130, D-131 (§1.16): M1 part 7 accepted, choices A-1 to A-5 confirmed. D-132, D-133 (§1.17): K-22 variant 3, BouncyCastle 1.87 for Argon2id. D-125 (§1.13): acceptance of M1 part 3; part 4 permitted. The others are not decided. |
| Phase 04 | **M1 parts 1 to 5 permitted with conditions (D-10, second answer, §1.6). No code before the ADR approval gate is closed.** First answer: not permitted. |

Background, options, and limits of each question are in `docs/product/PRODUCT_OWNER_DECISION_PACKET.md`. If another document differs, this register is valid.

## 1. Approved by the Product Owner

| ID | Question | Decision | Status | Entered in |
|---|---|---|---|---|
| D-01 | Is `MVP_DEFINITION.md` the valid scope of the MVP? | Approved, together with D-21, D-26, and D-27 | `APPROVED` | MVP definition |
| D-02 | May the reviewed corrections be entered in the requirements? | Approved: all corrections in the wording of `PHASE_02_CORRECTION_REVIEW.md` | `APPROVED` | SRS, stories, tests, traceability |
| D-03 | Which language does the server use? | Java 21 with Spring Boot | `APPROVED` | ADR-002, `BACKEND_ARCHITECTURE.md` |
| D-04 | Which language does the agent use? | Go | `APPROVED` | ADR-002, `AGENT_ARCHITECTURE.md` |
| D-05 | How does the system find the account at sign-in? | A: unique sign-in name of the organization, address, password | `APPROVED` | FR-IAM-001, FR-ORG-001 |
| D-06 | Which backup method is used? | A: continuous archiving with completeness check | `APPROVED` | NFR-REL-002, ADR-023 |
| D-07 | What happens if turning on the firewall would block remote access? | A: do not turn on the firewall, report service and port; only system services count | `APPROVED` | FR-POL-005/5, `AGENT_ARCHITECTURE.md` §6 |
| D-08 | Are the other architecture decisions valid (ADR-001, ADR-003 to ADR-026)? | **Direction approved.** Existing decision records are not finally approved before they are corrected and checked again. | `APPROVED` (direction only) | All decision records |
| D-20 | How far may the operator help to recover an owner account? | A: contact recorded in advance, only the lost credential, notice to all users, 24 or 72 hours | `APPROVED` | FR-IAM-006 |
| D-21 | Is password reset a new must-have (FR-IAM-009)? | Yes, FR-IAM-009 is a must-have. If time is short, FR-AGENT-011 is delayed. | `APPROVED` | FR-IAM-009, AC-01.7 |
| D-22 | How much data may be lost if the server fails? | A: at most 5 minutes, for the pilot | `APPROVED` | NFR-REL-002 |
| D-23 | How are failed sign-ins limited? | A: three counts and known browsers | `APPROVED` | FR-IAM-003 |
| D-25 | When does a release with a faulty agent version stop? | A: first failure in small groups; a lost connection counts if the earlier version connects again | `APPROVED` | FR-AGENT-009 |
| D-26 | May devices be shown as "being checked" for up to 8 minutes after a server failure? | Yes, at most 8 minutes | `APPROVED` | FR-MON-002/4, AC-06.2 |
| D-27 | How deep shall copy detection, hourly correction of settings, and the load test with 1,000 devices go? | **B.** Copy detection and automatic correction stay. The performance test with 1,000 devices is not a must for the MVP. Before the pilot, a test with 100 simulated devices is run and an approved limit is set. | `APPROVED` | NFR-SCALE-001, AT-089, AT-093, SRS §10 |
| D-32 | Which target versions are used? | Approved as **target versions**. Final versions are set after the foundation build and the integration tests. **Liquibase** is the migration tool; migration is a separate step with its own database user. | `APPROVED` (target versions) | Readiness plan §3, ADR-006 |
| D-33 | What do the first milestone and the first slice contain? | A: ten parts of the foundation, nine steps of the slice | `APPROVED` | MVP definition §6, test plan §2 |
| D-34 | Which modules does the server have? | A: seven modules | `APPROVED` | `BACKEND_ARCHITECTURE.md` §2 |

**Two more statements of the Product Owner (2026-12-24)**

| Topic | Decision | Status | Entered in |
|---|---|---|---|
| Docker Compose | Only for local development | `APPROVED` | ADR-022, `DEPLOYMENT_ARCHITECTURE.md` |
| Method for production and for installation at a customer | Left for a later architecture decision; new number D-35 | `OPEN` | ADR-022 |

### 1.1 Decisions for the start of the implementation

D-36 to D-40 were initial decisions first. The Product Owner approved them with their conditions on 2026-12-24, together with nine recommendations (D-41 to D-49). The old and new texts are in `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md`.

| ID | Question | Decision | Status | Entered in |
|---|---|---|---|---|
| D-36 | What does a refused sign-in answer when a limit is reached? | Always the same neutral 401. The internal limits stay. **At overload, D-52 comes first.** | `APPROVED` | FR-IAM-001, FR-IAM-003, NFR-SEC-005, ADR-014 |
| D-37 | Which form does the sign-in name of an organization have? | `a` to `z`, `0` to `9`, `-`; 3 to 40 characters; it can never be changed | `APPROVED` | FR-ORG-001, SRS §6.1 |
| D-38 | How is the first operator account completed? | Only an account that the server command created can be completed, with a token for one use and a limited time | `APPROVED` | FR-IAM-008, SRS §6.2 |
| D-39 | Which tests are added to the foundation? | AT-012 and AT-013 | `APPROVED` | Test plan §2, readiness plan §1 |
| D-40 | Which tests are added to the first slice? | The needed parts of AT-011 and AT-016 | `APPROVED` | Test plan §2, readiness plan §6 |
| D-41 | How long are failed sign-ins kept? | 24 hours. **Made exact by D-53.** | `APPROVED` | SRS §7.1, ADR-013 |
| D-42 | When does a known browser end? | After 90 days or a password change; not at sign-out. **Conditions:** it can be ended on the server; safe cookie and storage; sign-out ends the session; rules for suspicious activity, reset of the second factor, and recovery. **Added separately:** D-50, D-51. | `APPROVED` | FR-IAM-003, `SECURITY_ARCHITECTURE.md` §2.1 |
| D-43 | How are capital letters and `-` treated? | No difference between capital and small letters in address and sign-in name; `-` not at the beginning or end. **Condition:** one canonical rule | `APPROVED` | SRS §6.1 |
| D-44 | Is there a separate test build without the second factor, and does TLS belong to the foundation? | Yes to both. **Condition:** only in an isolated test environment; no way around the second factor in production | `APPROVED` | FR-IAM-002, `SECURITY_ARCHITECTURE.md` §2.2 |
| D-45 | When does CI on GitHub start? | With M2, after separate permission to push | `APPROVED` | Readiness plan §1, ADR-026 |
| D-46 | Are FR-IAM-003/4 and /5, FR-ORG-001/4, and FR-ORG-002/4 confirmed? | Yes | `APPROVED` | SRS (no change of text) |
| D-47 | Which log records the creation of an organization? | The log of the organization and the platform log. **Condition:** defined fields, no secrets | `APPROVED` | SRS §7.5, ADR-015 |
| D-48 | What does sign-in answer when the server is overloaded? | 503, equal for everyone. **Made exact by D-52.** | `APPROVED` | FR-IAM-001, ADR-012 |
| D-49 | How does AT-013 run in the foundation? | Inside the server without a route; the answer 409 is checked in M2 | `APPROVED` | AT-013, readiness plan §1 |

**`REVIEW REQUIRED`, not approved:** the texts for PA-11, PA-14, PA-15, and PA-31 (PA-11 was approved on 2026-12-26, §1.25). **`OPEN`:** RA-08 (effect of a suspension on open sessions) and the points in `docs/implementation/PHASE_04_FINAL_READINESS_AUDIT_V2.md` §3.

### 1.2 Decisions about the ten rules

The Product Owner answered `docs/product/PHASE_04_SECTION_5_PRODUCT_OWNER_REVIEW.md` on 2026-12-24. R5-01 to R5-10 are the numbers of the rules there.

| ID | Rule | Decision with its conditions | Status | Entered in |
|---|---|---|---|---|
| D-50 | R5-01 | A known browser ends after 5 own failures in 15 minutes. **Conditions:** password and second-factor failures count together; the longer lock-out during a continuing attack is named as an accepted risk | `APPROVED` | FR-IAM-003, T-15, AT-113 |
| D-51 | R5-02 | The 90 days of a known browser are not extended by later sign-ins | `APPROVED` | FR-IAM-003, AT-113 |
| D-52 | R5-03 | Variant B. Refusal because of credentials, state of the account, or a limit: the same neutral 401. Overload: 503 for all sign-in requests; it comes before the 401. **Conditions:** no answer shows whether a user exists or an internal security state; no `Retry-After` or other addition without a security analysis. **This is version 1; version 2 adds D-62 and D-66.** | `APPROVED` | FR-IAM-001/5 and /6, SRS §6.1, AT-002 |
| D-53 | R5-04 | Failed sign-ins are not used after 24 hours; the next daily run deletes them. **Conditions:** the text names 48 hours in normal operation and 35 days in backups | `APPROVED` | SRS §7.1, AT-021 |
| D-54 | R5-05 | Unknown organizations and accounts are recorded without the typed text. **Conditions:** see the note below; made exact by D-61 | `APPROVED` | FR-IAM-001/3, AT-003 |
| D-55 | R5-06 | A sign-in ends an earlier session in the same browser. **Conditions:** only a complete sign-in; own criterion and test; other browsers stay | `APPROVED` | FR-IAM-004/4, AT-007 |
| D-56 | R5-07 | The address of the first owner stands only in the log of the organization | `APPROVED` | SRS §7.5, AT-013 |
| D-58 | R5-09 | A sign-in waits at most 2 seconds for a password calculation. **Conditions:** a setting, not a promise; upper limit for waiting sign-ins; confirmed on the real server. Criteria for overload: D-63 | `APPROVED` | FR-IAM-001/5, AT-002 |
| D-59 | R5-10 | AT-004 and AT-021 belong to the slice in part | `APPROVED` | Test plan §2 |

**Note on D-54.** The review offered two ways to fulfill the condition: a hash with an own key that is never shown, or no hash. The answer did not name one. **No hash** was entered, because it fulfills both and was the proposal of the review. The Product Owner can still change this.

R5-08 is D-57 (`DEFERRED`), see §2. D-52 also replaces the words "for everyone" of RA-24 in the first readiness audit; that report stays unchanged as history.

### 1.3 Decisions about the audit log and related points

The Product Owner answered `docs/product/PHASE_04_D60_PRODUCT_OWNER_REVIEW.md` on 2026-12-24. **None of these decisions is final.** Their texts are entered as `PROPOSED` in `SRS.md`, `ACCEPTANCE_TESTS.md`, the traceability, and ADR-005, 014, 015, and 025 (`docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`, version 3). A separate AI reviewer read them for `PHASE_04_FINAL_IMPLEMENTATION_GATE_REPORT.md`; that is not the independent check that would make them final, and no person outside the project has checked them (D-16).

**D-60: volume of the audit log**

| Part | Decision | Conditions of the Product Owner | Status |
|---|---|---|---|
| D-60/1 | Variant C: single records up to the limit, then counting and a summary | — | `APPROVED WITH CONDITIONS` |
| D-60/2 | Summary at the end of each waiting time of 15 minutes | If the server stops or the count is not complete, the state `INCOMPLETE` is kept | `APPROVED WITH CONDITIONS` |
| D-60/3 | 200 single records per hour and 2,000 per day for each log | In addition a common limit for the whole server; its value is `OPEN` | `APPROVED WITH CONDITIONS` |
| D-60/4 | Retention of 1 year | Temporary technical rule until D-15 is answered; then checked again | `APPROVED WITH CONDITIONS` |
| D-60/5 | Variant F3: reserve for important events | F1 is permitted temporarily in local tests of M1. **F3 is mandatory before the pilot.** | `APPROVED WITH CONDITIONS` |
| D-60/6 | No audit record for a 503; one combined record for each hour with overload | The combined record is operational and security telemetry, not audit | `APPROVED WITH CONDITIONS` |
| D-60/7 | Starts of waiting times may be combined; the first one per account and day stays single | The account is stored as a protected hash. Normal audit and server logs contain nothing that shows whether an account exists. | `APPROVED WITH CONDITIONS` |
| D-60/8 | Normal attempts may be recorded after the answer | Important security and lifecycle events are stored reliably before a successful answer is given | `APPROVED WITH CONDITIONS` |

**Related decisions**

| ID | Question | Decision with its conditions | Status |
|---|---|---|---|
| D-60 | How are repeated blocked sign-ins recorded without filling the audit log? | D-60/1 to D-60/8 above | `APPROVED WITH CONDITIONS` |
| D-61 | Is a hash of an unknown account kept (I-1)? | Not in audit and server logs. **Condition:** the table for counting failures must keep a protected hash | `APPROVED WITH CONDITIONS` |
| D-62 | May the response time show a reached limit during a large attack (I-2)? | Yes, as a documented exception to D-52. **Condition:** exhaustion of resources and denial of service are tested separately | `APPROVED WITH CONDITIONS` |
| D-63 | When is the server overloaded (I-3)? | Measurable criteria: length of the queue, longest waiting time, number of parallel requests, and limits for start and end. Values that are not measured are `OPEN` | `APPROVED WITH CONDITIONS` |
| D-64 | What happens if the setup link of the first operator expires (I-4)? | Variant S3: while the account is not completed, the server command creates a new single-use link, the old one ends at once, and a wrong address can be corrected. **Conditions:** an existing operator account cannot be replaced or taken over; its password and other sign-in data are not changed; each use is recorded in the platform log | `APPROVED WITH CONDITIONS` |
| D-65 | Where are a refused creation and a 503 recorded (I-5)? | Refused creation: platform log. 503: operational telemetry | `APPROVED WITH CONDITIONS` |
| D-66 | What does sign-in answer when the storage for the audit log is nearly used up? | **Addition to D-52, version 2.** If the risk is detected that the reserve will be used up, every sign-in gets the same 503 before any check of account or password. **Conditions:** the answer shows neither account nor password; the state is visible in telemetry; it needs no new audit record when the storage is used up; after the reserve is restored, the service returns safely | `APPROVED WITH CONDITIONS` |

**Answers to K-1 to K-5 of the change specification**

These are additions to D-60 and D-64. They were given on 2026-12-24 and are **not final.**

| Part | Question | Decision with its conditions | Status |
|---|---|---|---|
| D-60/K-1 | Which accounts keep their first start of the day? | Only accounts that really exist, and only in the log of their own organization. **Conditions:** no such record for unknown accounts; the record also counts for the limit of the organization; no organization sees records of another one; many accounts cannot fill the log without end | `APPROVED WITH CONDITIONS` |
| D-60/K-2 | May the log of an organization name a real account? | Yes, with its sign-in address. **Conditions:** only an account that exists; unknown typed text never enters audit or server logs; visible only for this organization; the right to read is limited, and reading is recorded too; the protected hash stays separate in the table for counting | `APPROVED WITH CONDITIONS` |
| D-60/K-3 | What works while the reserve is used up? | Sign-out, ending a session, revoking a device, and removing a user. **Conditions:** no successful answer before the security result is stored reliably; F3, the return to normal, and a controlled way to free the reserve on the server are written down and tested before the pilot | `APPROVED WITH CONDITIONS` |
| D-60/K-4 | How large is the server limit? | No number now. After the measurement in M1 these are set: guaranteed size for each organization, size for platform log, size for telemetry, reserve, server limit, warnings, and steps when a limit is reached | `APPROVED WITH CONDITIONS`; values `OPEN` |
| D-60/K-5 | What is an "existing account" in D-64? | Only a completed and activated operator account; S3 cannot touch it. For an unfinished setup: the old link ends, a new single-use link is created, the address can be corrected, temporary credentials end, and a stored password hash is deleted. No password is ever stored as plain text. **Preferred:** the final credentials are created only when the setup is completed | `APPROVED WITH CONDITIONS` |

**Answers to K-12 to K-17 of the change specification**

Given on 2026-12-24, after K-1 to K-5. **Not final.** The texts are entered as `PROPOSED` in SRS, tests, and decision records.

| Part | Question | Decision with its conditions | Status |
|---|---|---|---|
| D-60/K-12 | How are failures of unknown accounts recorded? | No single first record of the day. Normal failures may be recorded up to the limit, without the typed text. Unknown typed text never enters audit or server logs. Only the table for counting contains the protected hash. Checked against D-54 and D-61: no contradiction | `APPROVED WITH CONDITIONS` |
| D-60/K-13 | How is reading the audit log recorded? | At most one record per user and hour. Pages create no own record. Combining must not lose the fact of reading. The record contains user, organization, time range, and kind of action. Permission and separation of organizations stay | `APPROVED WITH CONDITIONS` |
| D-60/K-14 | What does "removing a user" mean? | The existing function for disabling. No delete function and no new state. The same word is used in requirements, tests, and decision records. Disabling is recorded | `APPROVED WITH CONDITIONS` |
| D-60/K-15 | Does the repeated check of the second factor work while the reserve is used up? | Yes, for signed-in users, within their session and permission. A successful check does not make the revocation successful; its result must be stored reliably | `APPROVED WITH CONDITIONS` |
| D-60/K-16 | What happens when the last reserve is used up too? | A new important action is refused with 503 and never confirmed. Rules for repetition and return after a partly finished or unclear result. Every change of a security state is stored before success is answered | `APPROVED WITH CONDITIONS` |
| D-60/K-17 | How are records about existing accounts protected? | Own share inside the limit of the organization. Other records cannot use it. It has its own upper limit. Size after the measurement in M1. The behavior at the limit is documented (FR-AUD-004/10) | `APPROVED WITH CONDITIONS`; size `OPEN` |

D-64 was taken out of D-57. Recovery of a completed operator account stays `DEFERRED`.

### 1.4 Answers to F-1 to F-7 of the final gate report

The Product Owner answered `docs/implementation/PHASE_04_FINAL_IMPLEMENTATION_GATE_REPORT.md` §8.2 on 2026-12-24. **None of these decisions is final.** Texts: `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md`; entered as `PROPOSED`.

| ID | Point | Decision with its conditions | Status |
|---|---|---|---|
| D-70 | F-1: place of the hourly records (K-11) | Own store with a fixed maximum size, apart from audit log and server log; retention 90 days; not audit evidence (D-60/6). Size after the measurement in M1. The Product Owner named no further condition in writing. | `APPROVED WITH CONDITIONS` |
| D-71 | F-2: work of D-60 in M1 | The plan of M1 is extended (readiness plan §1.1). The ten parts and their order of D-33 stay. | `APPROVED` (not final; the added texts are checked independently) |
| D-72 | F-3: audit tables divided by time (H-1) | Yes. **Conditions:** design requirements for partition strategy, creation and closing, retention, indexes, backup and restore, and a missing or failed part (`DATABASE_ARCHITECTURE.md` §5.1). Decided before M1 part 7. | `APPROVED WITH CONDITIONS` |
| D-73 | F-4: share of K-17 | **Inside** the limit: total = failures + share ≤ limit. AT-142, AT-170, AT-171 corrected. Size of the share `OPEN` (K-17). | `APPROVED WITH CONDITIONS` |
| D-74 | F-5: K-7, K-8 | One summary per log and fixed 15-minute window in UTC; at most 96 per day and log; changes D-60/2. **Conditions:** UTC window; 96 per day per log; no repeated summary; overflow; summary not written (FR-AUD-004/2, /3). `INCOMPLETE` of D-60/2 stays. | `APPROVED WITH CONDITIONS` |
| D-75 | F-6: exact F1 (H-8) | **The first proposal is not approved.** It refused sign-out and the other actions of K-3 as soon as no record could be stored. Version 2 (in line with K-3, K-15, K-16, D-66) is proposed in the report §3; conflict K-21 is `OPEN`. | `REVISE` (first answer; see §1.5) |
| D-76 | F-7: full table for counting (K-10) | Every sign-in gets 503, so that limits never become weaker. **Conditions:** 503 for all sign-in requests; no way around the limits; 503 telemetry in an own limited resource; written recovery steps (`OBSERVABILITY_AND_OPERATIONS.md` §3.1). Values `OPEN` (D-68). | `APPROVED WITH CONDITIONS` |

### 1.5 Second answer: D-75, K-21, and conditions of F-1, F-3, F-4, F-7

The Product Owner answered `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 and §9 on 2026-12-24. **None of these decisions is final.** Texts: `docs/implementation/PHASE_04_D75_K21_DECISIONS_REPORT.md`; entered as `PROPOSED`. §1.4 stays unchanged as the first answer.

| ID | Point | Decision with its conditions | Status |
|---|---|---|---|
| D-75 | F-6, version 2: F1 in M1 | Levels **N** (normal), **S** (storage problem has begun, records can still be stored), **Z** (no audit record can be stored). Sign-in: N normal; S and Z 503; a sign-in without a stored audit record gives no session and no token. Sign-out, ending a session, revoking a device, disabling a user: in S with the conditions of K-3; in Z 503 if the security state cannot be stored reliably. Success only after the change and its audit record are stored reliably. | `APPROVED WITH CONDITIONS` |
| D-77 | K-21: sign-in when the audit record cannot be stored | The same 503 for a correct and a wrong password. **Conditions:** the result of the credentials is never visible from outside; a 503 is never a successful authentication; consistency with D-52, D-66, and D-36 is checked. Findings of that check: K-22, K-23 (§2). | `APPROVED WITH CONDITIONS` |
| D-70 | F-1: telemetry | **Conditions:** storage apart from the audit log; 90 days; own bounded quota (value `OPEN`); never the critical reserve of the audit log; no secret credentials; a full telemetry store never breaks a security action; volume and limits measured in M1 | `APPROVED WITH CONDITIONS` |
| D-73 | F-4: share of K-17 | **Conditions:** inside the own audit log of each organization; never beyond the limit of the log; never the quota of another organization; normal records cannot take the share; the share is bounded; size `OPEN` until the measurement in M1 | `APPROVED WITH CONDITIONS` |
| D-72 | F-3: partition strategy | Confirmed. **Additional conditions:** a new database account in M1 part 3, only for the lifecycle of parts; not superuser; separate from the application and Liquibase accounts; own protected credential; permission tests in M1; a failed creation leads to a safe state S. Privilege model: `DATABASE_ARCHITECTURE.md` §3.1 | `APPROVED WITH CONDITIONS` |
| D-71 | F-2: work of D-60 in M1 | Confirmed | `APPROVED` (not final) |
| D-76 | F-7: full table for counting | Confirmed: 503 for every sign-in | `APPROVED WITH CONDITIONS` |

### 1.6 Third answer: D-10 and the questions Q-1 to Q-4

The Product Owner answered `docs/implementation/PHASE_04_FOUNDATION_IMPLEMENTATION_REPORT.md` §11 and §12 on 2026-12-24. Details: `docs/implementation/PHASE_04_PRODUCT_OWNER_DECISIONS_UPDATE.md`. **None of these decisions is final. No code is written before the ADR approval gate is closed** (`docs/implementation/PHASE_04_ADR_APPROVAL_GATE_REPORT.md`). The first answer to D-10 ("not permitted for now", `OPEN`) stays in §2 and in the changelog.

| ID | Point | Decision with its conditions | Status |
|---|---|---|---|
| D-10 | May Phase 04 start? (second answer) | **Only M1 parts 1 to 5.** Conditions: order and bounds of the parts (D-33) unchanged; no move to parts 6 to 10; nothing that depends on a decision record is built before that record has its final judgment; no security decision without approval is built on an assumption; the frontend is not in M1; decisions about production stay open; no permission to commit or push | `APPROVED WITH CONDITIONS` |
| D-78 | Q-1: frontend foundation in M1 | **Rejected.** No React foundation and no web console in M1; Node.js and frontend dependencies are not installed for M1; the frontend starts only after a separate decision of the Product Owner. D-33 unchanged; nothing of the frontend is added to parts 1 to 5 | `REJECTED` (the request) |
| D-79 | Q-2: local TLS in M1 part 1 | TLS with a local test authority. Conditions: only an isolated development and test environment; the private key of the test authority is never added to the repository; no production certificates; no production TLS configuration; TLS tests must later really run; the TLS rules of console and agent are not mixed. Valid only for M1 | `APPROVED WITH CONDITIONS` |
| D-80 | Q-3: partition account in M1 part 3 | May be built within its bounds: own partition owner role; own partition login account; least rights; `EXECUTE` removed from `PUBLIC`; safe `search_path`; separate from the Liquibase and application accounts; the partition login account is never a member of the owner role; no superuser. NV-1 to NV-6 (`DATABASE_ARCHITECTURE.md` §3.2) stay **NOT VERIFIED** until AT-193 and its tests have really run | `APPROVED WITH CONDITIONS` |
| D-81 | Q-4: local development model | PostgreSQL in Docker Compose; server in a local JVM; no frontend and no agent in M1; no server or frontend service in Docker Compose. Production: D-35 (`OPEN`) | `APPROVED` |

### 1.7 Fourth answer: decision records and open questions OQ-1 to OQ-9

The Product Owner answered `docs/implementation/PHASE_04_NEXT_GATE_REPORT.md` §2 on 2026-12-24. All rows were added on that day; earlier states and full texts: `docs/implementation/PHASE_04_PRODUCT_OWNER_DECISIONS_FINALIZATION_REPORT.md`. **None of these decisions is final. `APPROVED WITH CONDITIONS` never means final.** A decision does not prove a technical behavior: every NOT VERIFIED point stays NOT VERIFIED until its trial has run. OQ-5 has no own ID (answered by D-72); OQ-8 has no own ID (answered by D-89).

| ID | Title | Context | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-82 | ADR-001 modular monolith | B-2 | Approved with conditions | The permitted links between modules are written in M1 part 1, before the module check; no link is permitted by default | M1 part 1 onward | ADR-001; NFR-MAINT-003; AT-086 | `APPROVED WITH CONDITIONS` |
| D-83 | ADR-002 server technology | B-2 | Approved with conditions | Covers only the server choice; the agent technology is judged again before M3; Java version and distribution are checked again at the start of M1 and the distribution is named in the documents; no version is changed without a check | M1 | ADR-002; D-03, D-04, D-32; NFR-SEC-008 | `APPROVED WITH CONDITIONS` |
| D-84 | ADR-004 PostgreSQL 18 | B-2; finding A-4 | Approved with conditions | A-4 corrected: "18.1" is the installed `psql` client, not the server in the container; client and server versions are not mixed | M1 parts 3 to 5 | ADR-004; D-32, D-81; AT-099, AT-107 | `APPROVED WITH CONDITIONS` |
| D-85 | ADR-006 written SQL, Liquibase | B-2 | Approved with conditions | OQ-6 and OQ-7 are decided first (D-94, D-95); NV-6 is tried before part 7 starts; until its result exists the behavior stays NOT VERIFIED | M1 parts 3, 4, 7 | ADR-006; OQ-6, OQ-7; AT-107, AT-193 | `APPROVED WITH CONDITIONS` |
| D-86 | ADR-009 TLS | B-2 | Approved with conditions | In M1 only console TLS and local test TLS. Agent TLS: M3. Production TLS: separate decision (D-35). M1 scope not extended | M1 parts 1, 5 | ADR-009; D-79, D-90, D-91; NFR-SEC-001; AT-080 | `APPROVED WITH CONDITIONS` |
| D-87 | ADR-026 repository | B-2 | Approved with conditions | One repository; local build and test commands; CI from M2 (D-45); no CI workflow in M1 | M1 | ADR-026; D-45; NFR-MAINT-001; AT-086 | `APPROVED WITH CONDITIONS` |
| D-88 | ADR-005 revision | Finding `REVISE`; `docs/architecture/ADR_005_REVISION_PROPOSAL.md` | Revision proposal accepted: ADR-005 (core ownership and privilege model) and ADR-005A (additional privilege rules) | No rule of ADR-005A becomes final by this; each rule is marked approved by an existing decision, proposed, NOT VERIFIED, or deferred (`docs/architecture/ADR_005A_PRIVILEGE_EXTENSIONS.md`); D-64 and D-72 keep their real states; ownership in `DATABASE_ARCHITECTURE.md` is aligned in the text only; rules that need a PostgreSQL trial are not written as approved | M1 part 3 onward | ADR-005, ADR-005A; D-64, D-72, D-80; OQ-5; AT-107, AT-121, AT-180, AT-193 | `APPROVED WITH CONDITIONS` (the revision) |
| D-89 | ADR-024 OpenAPI | `docs/architecture/ADR_024_OPTIONS_ANALYSIS.md` | Option A: deferred | Judged again before part 8; parts 1 to 5 have only `/health`, checked by AT-099; no OpenAPI file for M1 parts 1 to 5. Also answers OQ-8 | M1 parts 1 to 5 | ADR-024; OQ-8; NFR-OBS-002; AT-099 | `APPROVED` (decision to defer); ADR-024 `DEFERRED` |
| D-90 | OQ-1 test authority | D-79 | Variant B | New test authority for each relevant run; material outside the repository; never in a system or browser trust store; never a production authority; private key never in the repository | M1 part 1 | ADR-009; D-79; NFR-SEC-001, NFR-SEC-003; AT-080 | `APPROVED WITH CONDITIONS` |
| D-91 | OQ-2 plain HTTP | NFR-SEC-001 | Variant A | No plain HTTP port in M1, no redirect port; HTTPS is the only transport, also for `/health`; no fallback to HTTP when TLS fails | M1 | ADR-009; NFR-SEC-001, NFR-OBS-002; AT-080, AT-099 | `APPROVED` |
| D-92 | OQ-3 partition functions | D-72, D-80; D-10 | Variant D | Part 3: roles, the minimal structure of the audit schema, rights, AT-193 trials in a separate test database. No partition function in part 3; the two functions are built with the audit tables in part 7. The bounds of parts 3 and 7 are not redrawn otherwise. AT-193 has not run; every untested behavior stays NOT VERIFIED | M1 parts 3, 7 | ADR-005, ADR-005A; D-72, D-80; FR-AUD-004/11; AT-180, AT-193 | `APPROVED WITH CONDITIONS` |
| D-93 | OQ-4 local database secrets | D-81 | Variant B | One random secret file per account outside the repository; no default password; never in logs or git history; least file rights; administrator, Liquibase, application, and partition credentials separate; backup of the files handled separately. **L-1, L-2, L-3 NOT VERIFIED** | Local development only | ADR-005; D-81; NFR-SEC-003 | `APPROVED WITH CONDITIONS` |
| D-94 | OQ-6 Liquibase step | ADR-006 | Variant B | Own small program in the same build, own entry point; the server never migrates at start; own database account; the application account has no migration right; the result is checked; the server does not start before the migration has ended | M1 part 4 | ADR-006; D-85; AT-107 | `APPROVED WITH CONDITIONS` |
| D-95 | OQ-7 change files | ADR-006 | Variant A | The real change files of parts 3 and 4 are the main artefact; responsibility, part, order, recovery, ownership and rights, and tests are written for each (`DATABASE_ARCHITECTURE.md` §6) | M1 parts 3, 4 | ADR-006; D-85; AT-107 | `APPROVED WITH CONDITIONS` |
| D-96 | OQ-9 health route | SRS §6.4 | Variant A | One route `/health`, as in the SRS; no `/readiness`, no `/live`; meaning as in SRS and AT-099; served over TLS | M1 part 5 | NFR-OBS-002; AT-099 | `APPROVED` |
| D-97 | A-26 backup of the documents | `docs/implementation/PHASE_04_DOCUMENT_BACKUP_OPTIONS.md` | Encrypted archive now; local commit later; push only after the privacy of the repository is checked | Commit and push each need a separate permission; a commit is not an independent backup. No archive, commit, or push was made | Documents | ADR-026; D-45 | `APPROVED` (direction) |

### 1.8 Fifth answer: AQ-1 to AQ-6

The Product Owner answered `docs/implementation/PHASE_04_IMPLEMENTATION_AUTHORIZATION_REPORT.md` §6 on 2026-12-24. Evidence of the permitted checks: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md`. **None of these decisions is final, and none authorizes building.** D-72, D-88, and D-97 keep their meaning.

| ID | Title | Context | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-98 | AQ-1 ADR-005 core | D-88; D-10 | D-88 accepted the revision proposal; **it is not the final approval of the ADR-005 core** | ADR-005 stays `PROPOSED`; the rules of ADR-005A keep their own states; the core needs its own approval of the Product Owner; until then it blocks M1 part 3 | M1 part 3 | ADR-005, ADR-005A; D-88 | `APPROVED` (clarification) |
| D-99 | AQ-2 instance for AT-193 | D-92; assumption NV-10 | AT-193 runs in a **separate temporary PostgreSQL instance**, not in a separate database of the development instance | Not the existing development instance; a temporary container; test role names differ from product names; container and test roles are removed afterwards; no product schema, database, or role is touched; results shown with evidence | AT-193 | D-92; AT-193 | `APPROVED WITH CONDITIONS` |
| D-100 | AQ-3 Java distribution | D-32, D-83 | **Chosen (2026-12-24): Ubuntu OpenJDK 21.0.13.1** (vendor Ubuntu; package `openjdk-21-jre-headless`; `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`). Earlier answer: Eclipse Temurin 21 LTS recommended, final choice after the check | The difference in build and vendor to Temurin is kept on record; the Temurin target of D-32 stays in the history; the installation and the system configuration are not changed | M1 | ADR-002; D-32, D-83 | `APPROVED` (choice made; earlier `APPROVED WITH CONDITIONS` with the choice open) |
| D-101 | AQ-4 parts 1 and 2 | D-10 | After the ADR gate conditions are checked, parts 1 and 2 may move to the request for implementation authorization | Building does not start now | M1 parts 1, 2 | ADR-001, 002, 004, 009, 026 | `APPROVED WITH CONDITIONS` |
| D-102 | AQ-5 checks with Docker and PostgreSQL | D-93, D-99 | Permitted: reading versions; trials L-1 to L-3; AT-193 in a separate instance | Only fake random test secrets; files outside the repository and removed; no real credential; no secret value in a report; temporary resources removed | Checks only | D-93, D-99; AT-193 | `APPROVED WITH CONDITIONS` |
| D-103 | AQ-6 encrypted archive | D-97 | The archive is made before the first building starts; responsible: the owner and developer; it is carried out by an AI agent only with a separate permission; stored outside the repository; the key never in the repository. **Changed by the Product Owner on 2026-12-24 (instruction "M1 Backend Implementation, Part 1"):** connecting an external HDD, SSD, or USB device is **not** required to start M1; the archive is no longer a blocker of the start of building. GitHub is not declared a disaster recovery system; the backup and restore requirements of PostgreSQL (NFR-REL-002) are unchanged | No archive, key, or destination in this step. Remote `origin` (GitHub) exists; nothing is pushed; the work exists only on this computer (risk recorded) | Documents | D-97 | `APPROVED WITH CONDITIONS` (blocker of the start removed by the Product Owner) |

### 1.9 Sixth answer: rules for M1 parts 1 and 2

The Product Owner decided on 2026-12-24. Report: `docs/implementation/PHASE_04_M1_FINAL_DECISIONS_AND_BACKUP_GATE.md`. **None of these decisions is final; none authorizes building or a backup.**

| ID | Title | Context | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-104 | Module dependencies (condition of D-82) | `BACKEND_ARCHITECTURE.md` §2 | Basis: the graph of §2. (1) A module talks to another only through an approved **direct** dependency. (2) Using the API of another module through a transitive dependency is forbidden. (3) `identity → organization → audit` does not give identity the use of the audit API. (4) A needed direct link, for example `identity → audit`, must be in the graph and approved by the Product Owner. (5) No module reaches the inner packages or repositories of another. (6) Every permitted dependency is checked by architecture tests. | No new link is added by assumption; unclear links are listed and decided by the Product Owner (report §2) | M1 part 1 onward | ADR-001; D-82; NFR-MAINT-003; AT-086 | `APPROVED WITH CONDITIONS` |
| D-105 | Secret files | L-1 to L-3 (D-102) | Server and Liquibase read their secret from a file; never an environment variable or a command argument; never in logs, error messages, `docker inspect`, or Compose metadata; files outside the repository; files 600, directory 700; one secret file per account | Evidence only for `postgres:18.7` and Docker 29.1.5; other images and runtimes may need their own check | M1 parts 2 onward; local development | D-93, D-102; NFR-SEC-003 | `APPROVED WITH CONDITIONS` |
| D-106 | Administrator secret file | D-93 | Not removed automatically after the first start; removed only under an approved lifecycle and recovery process; permission and owner are controlled; whether it belongs to a backup is a separate security decision; a secret is never backed up in plaintext | No file is made now | M1 part 3 onward | D-93, D-103 | `APPROVED WITH CONDITIONS` |

### 1.10 Seventh answer: U-1 to U-6, D-113, D-114

The Product Owner decided on 2026-12-24 (source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24); analysis: `docs/implementation/PHASE_04_U1_U6_PRODUCT_OWNER_DECISION_PACKET.md`, `docs/implementation/PHASE_04_U1_U6_DECISION_CLOSURE_CHECKLIST.md`). **None is final; none authorizes building.** D-103 stays open.

| ID | Title | Basis | Decision | Remaining conditions | M1 part | Documents | Status |
|---|---|---|---|---|---|---|---|
| D-107 | U-1: identity → audit | D-104; FR-IAM-001/3; D-66, D-77 | Variant A: identity has a direct dependency on the audit API; the audit record is written synchronously in the same transaction; if it is not stored, the sign-in is not successful; D-66 and D-77 hold; writing later through events is not chosen | — | 7, 8 | ADR-001; readiness plan §2 | `APPROVED` |
| D-108 | U-2: dependencies on platform | D-104 | Every module uses `platform.api` only through an explicitly approved direct dependency; no transitive use; no module uses `platform.internal`; platform depends on no business module; checked by ArchUnit | **Eighth answer (2026-12-24):** every module has a direct dependency on `platform.api`, only as far as it needs it; approved for M1: identity, organization, audit → `platform.api`; device, enrollment, policy → `platform.api` when they are built. Earlier condition: arrows approved per module before first use | 1 onward | ADR-001; readiness plan §2 | `APPROVED` |
| D-109 | U-3: bounds of platform | Readiness plan §2 ("only technical basis") | Platform holds only technical basis and common contracts; no business rules; imports no business module; never a general service in place of a business module | — | 1 onward | ADR-001; readiness plan §2 | `APPROVED` |
| D-110 | U-4: enrollment → audit, policy → audit | D-104 | Deferred: enrollment → audit before M3; policy → audit before the implementation of policy; no new dependency now | Decision before M3, and before policy | Not M1 | — | `APPROVED` (the items themselves are `DEFERRED`) |
| D-111 | U-5: tasks and releases | D-34 | D-34 unchanged; tasks and releases are not part of M1; decided before the first task type or agent update | Decision at that time | Not M1 | — | `APPROVED` (the items themselves are `DEFERRED`) |
| D-112 | U-6: Gradle and packages | D-104; ADR-001; readiness plan §3 | One Gradle project; no subprojects; per module `<base>.<module>.api` and `<base>.<module>.internal`; ArchUnit checks the bounds; no access from outside to `internal` | **The Java namespace `<base>` is `OPEN`** and must be approved before code needing a package name is written in part 1 | 1 onward | ADR-001; readiness plan §2; `BACKEND_ARCHITECTURE.md` §9 | `APPROVED` (eighth answer, 2026-12-24: Java namespace **`uz.classguard`**, e.g. `uz.classguard.identity.api`, `uz.classguard.identity.internal`; earlier `APPROVED WITH CONDITIONS` with the namespace open) |
| D-113 | Permissions of secret files | D-105; L-1 to L-3 | The start is refused if (1) the file, or (2) its directory, gives any right to group or others; (3) the owner of the file must be the user that runs the program; (4) a secret file or directory reached through a symlink is refused; (5) no exception for root | Applies only to the secret files of the server and Liquibase; delivery into the PostgreSQL container is outside and is decided with part 3 | 2 onward | `SECURITY_ARCHITECTURE.md` §6.2 (entered in the eighth answer); ACCEPTANCE_TESTS §4; readiness plan §1 | `APPROVED` |
| D-114 | Tests of part 2 | Part 2 criterion; D-105; D-113; NFR-SEC-003 | Mandatory for part 2: AT-194 (missing required value refused; only the key named), AT-195 (invalid value refused; no secret value shown), AT-196 (secret read from a file), AT-197 (no secret accepted from an environment variable or a command argument), AT-198 (no secret in logs or error messages). AT-199 (replacing a secret without a new build) is recommended, not mandatory; its coverage is compared with AT-081 later | The IDs are **not reserved** and no test text is written; steps and expected results are written with part 2 | 2 | ACCEPTANCE_TESTS §4; readiness plan §1 | `APPROVED` |

**Open in this answer:** the Java namespace (D-112); the arrows to `platform.api` per module (D-108); D-103 (backup) unchanged: storage, executor, encryption and key custody, content, permission to create. **Eighth answer (2026-12-24):** namespace `uz.classguard` and the M1 arrows to `platform.api` decided; D-103 stays open and remains the condition "archive before the first building".

### 1.11 Ninth answer: AT-080 and plain HTTP

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-115 | Plain HTTP request on the HTTPS port | AT-080 result of M1 part 1 (`PHASE_04_M1_FINAL_READINESS_REPORT.md` §7d) | The fixed answer `HTTP/1.1 400` of Tomcat ("requires TLS") to a plain HTTP request on the HTTPS port is **accepted**. Reasons: no separate plain HTTP listener is opened; the server works only over HTTPS on 127.0.0.1 or ::1; TLS 1.0 and 1.1 are refused, TLS 1.2 and 1.3 work; the plain request is not performed; no redirect and no unprotected API answer is given; the answer states that HTTPS is required | Valid for the local M1 server; a change of the server, the address rules, or the hosting (D-35) needs a new check | M1 | NFR-SEC-001; D-91; AT-080 | `APPROVED` |

### 1.12 Tenth answer: acceptance of M1 part 2

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-116 | Acceptance of M1 part 2 (P3-0) | Product Owner, instructions of 2026-12-24: "M1 Part 3 — Comprehensive Readiness …" §1 ("M1 Part 2: ACCEPTED") and "M1 Part 3 — Final Decision Resolution …" §2 ("Men Part 2 ni ACCEPTED deb aniq e'lon qilganman"). Evidence: `./gradlew cleanTest build` 95 tests, 95 PASS, 0 skipped; AT-194 to AT-198 PASS; AT-199 OPTIONAL; hard-link weakness corrected with a regression test (`docs/implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md` §7f) | M1 part 2 (configuration and secret checks) is **accepted** | A later change of part 2 code (for example P3-3) is a new decision with its own regression tests and does not reopen this one | M1 part 2 | D-105, D-113, D-114; `ACCEPTANCE_TESTS.md` §4 | `APPROVED` |

### 1.13 Eleventh answer: closure of M1 part 3 (A to H)

Source of every row: Product Owner, instruction "M1 Part 3 bo'yicha qarorlarim" of 2026-12-25, answering the decision table A to H of the same day; decisions, changes and evidence: `docs/implementation/PHASE_04_M1_PART_3_ACCEPTANCE_REPORT.md` §1 to §4. The evidence behind each row is in that report. D-117 to D-124 do not accept part 3 by themselves; its acceptance is the separate row D-125.

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-117 | A: parameter check of the storage session | Integration test of 2026-12-25: a type that is not allowed became `StorageException.Failed` and made the transaction rollback-only | The correction in `JdbcSession` is **kept**: allowed parameter types are checked before the statement, so a wrong type is an `IllegalArgumentException` (a programming error), never a database failure. A regression assertion covers `query()` and `update()` | **No commit** until the Product Owner gives a separate permission (A-commit: not given) | M1 part 3 | B-STORE contract (P3-12); `StorageSession` | `APPROVED` |
| D-118 | B: health check of the local database without log noise | `pg_isready -h 127.0.0.1` makes two `pg_hba` refusals (FATAL) every 5 s, about 35,000 log lines a day, which hide real failed sign-ins | **H-2:** the Compose health check runs `pg_isready` as the operating system user `postgres` over the Unix socket (`gosu postgres pg_isready -h /run/postgresql -d classguard`). H-0, H-1 (still refused by `peer` as root) and H-3 (hiding FATAL) are rejected | Done **at the start of part 4**, not in part 3. Pass only if: Compose becomes healthy; no FATAL from the health check in 60 s; unhealthy when PostgreSQL is stopped; `verify-full` from the computer still works; Testcontainers unchanged. Until then, that `gosu` works with the dropped capabilities is NOT VERIFIED | `database/compose.yaml`; part 4 | D-81 | `APPROVED` |
| D-119 | C: P3-3, server without the migration account (closes C-3) | `ConfigurationValidator` required the migration keys and read the migration secret, although the server never uses it | **M-3 with C2:** the server has no migration account. It neither requires nor reads `classguard.database.migration.*`; **any such key, in any spelling and from any source, refuses the start** and is named without its value (K-3). The migration credential is used only by the separate migration program of part 4 | **D-116 is not reopened** (its own text foresees this change). The part 2 checks "both accounts with the same name" (AT-195) and "one file for both accounts, also through a hard link" (AT-196, D-105; former regression test `applicationAndMigrationMayNotShareOneFileThroughAHardLink`) **move to the start of the migration program in part 4**, with their own tests there. The full benefit needs separate operating system users (D-120, P3-11) | M1 part 3 (server); part 4 (migration program) | D-93, D-94, D-105, D-116; AT-195, AT-196; P3-11 | `APPROVED` |
| D-120 | D: P3-15, Docker rights of the server user (C-19, C-21) | The server runs as the developer, who is in the groups `docker` and `sudo`; Docker rights equal root rights (T3-16) | **DK-D for local M1 only:** a written, time-limited exception; the server keeps running as the developer. **DK-A is mandatory for every deployment:** own user `classguard-server`, not in `docker`, no `sudo`, no access to the Docker socket, no login shell (systemd `User=`, `NoNewPrivileges=true`) | Holds only while (1) the server listens only on loopback; (2) no real or production data is used; (3) the risk is written down (this row; the start warning of `DockerAccessCheck` stays). **Ends at the latest before** the pilot, any production use, any non-local deployment, or the first network-exposed endpoint (for example agent communication), whichever comes first. **Not a security approval for production.** K-24 moves to the acceptance of the first deployment; C-21 is closed (the part 1 runner is not changed) | Local M1 | T3-16; P3-11; D-35 | `APPROVED WITH CONDITIONS` |
| D-121 | E: D-98, ADR-005 core as variant B, phased | D-98 (core needs its own approval); package §B4, §C4 | **Variant B, phased:** the role model of variant B is the target. Part 3 keeps exactly `classguard_app` (login) and `classguard_migration` (`NOLOGIN` until part 4). Every other role (partition owner, partition maintenance, function owner, retention, operator command) is created **only in the part that first needs it**, by its own reviewed setup step with its own tests; no role is created in advance | **Changes the timing** in D-33 (part 3 row: "setup of all accounts"), D-72 (additional condition: account "in M1 part 3") and D-80 (account "may be built" in part 3): those roles now come with parts 7 and 8. The other content of D-33, D-72, D-80 and D-92 stays. P3-14 moves to part 7; P3-16 and P3-17 move to part 7 or 8, decided there (C-17, C-18, C-20 with them) | M1 parts 3, 7, 8 | D-33, D-72, D-80, D-88, D-92, D-98; ADR-005 | `APPROVED` |
| D-122 | F: P3-1, AT-193 specification | AT-193 run on PostgreSQL 18.7 (2026-12-25): NV-1 to NV-5, NV-8, NV-9, NV-10 (a, b), NV-11 `CONFIRMED`; NV-6 and NV-10 (c) `NOT RUN` | The AT-193 **specification is accepted** (package §11, §B17, §C5). AT-193 **stays `PROPOSED`** and is not PASS until NV-6 has run (part 4, with P3-4b). NV-10 (c) is an **optional** point of the pilot and not needed for AT-193 | The `ACCEPTANCE_TESTS.md` row names NV-1 to NV-6 and NV-8 to NV-11 (C-2). The evidence is kept in the part 3 acceptance report | M1 parts 3, 4 | D-80, D-92, D-99; AT-193 | `APPROVED` |
| D-123 | G: part 3 criteria K-15 and K-19 | Package §B16 | **Part 3 K-15:** `DatabaseOutageTest` (503 while the database is down, recovery after its restart) is sufficient for part 3; the `/health` check belongs to part 5. **Part 3 K-19** ("the setup can set the test mark") is not a part 3 criterion; it **moves to part 8**, where the separate test build needs a database marked for tests (FR-IAM-002/4). No test mark is built now | "K-15" and "K-19" here are the criteria of the part 3 package §B16, **not** the open points K-15 and K-19 of SRS §11.3 | M1 parts 3, 5, 8 | FR-IAM-002 | `APPROVED` |
| D-124 | H: order of M1 parts | D-33 | The order of D-33 stays: part 4, then 5 (`/health`), 6 (logging), 7 (data model), 8 (sign-in). Part 4 starts only after the Product Owner has accepted part 3; authentication is not built before part 8 | — | M1 | D-33 | `APPROVED` |
| D-125 | Acceptance of M1 part 3 | Product Owner, instruction of 2026-12-25 ("M1 Part 3: ACCEPTED"), on the evidence of `docs/implementation/PHASE_04_M1_PART_3_ACCEPTANCE_REPORT.md`: `./gradlew cleanTest build` 257 tests, 257 PASS, 0 skipped, on PostgreSQL 18.7 (pinned digest) | M1 part 3 (PostgreSQL storage) is **accepted**. D-117 to D-124 stay as decided | AT-193 stays `PROPOSED` until NV-6 has run (D-122). The open risks of the report §5 are carried into the next parts. The closure changes stay **uncommitted** (no commit permission). Part 4 is permitted (same instruction) | M1 part 3; start of part 4 | D-117 to D-124 | `APPROVED` |

### 1.14 Twelfth answer: acceptance of M1 part 4 and AT-193

Source of both rows: Product Owner, answer of 2026-12-25 to the acceptance request of `docs/implementation/PHASE_04_M1_PART_4_ACCEPTANCE_REPORT.md` §7 ("Hozir ACCEPTED"; AT-193: "PASS deb belgilash").

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-126 | Acceptance of M1 part 4 | Evidence of the part 4 report: `./gradlew cleanTest build` 289 tests, 289 PASS; H-2 criteria 1 to 5 PASS; end-to-end run on Compose; NV-6 run | M1 part 4 (Liquibase migration program, structure version, H-2, AT-195/196 in the migration program) is **accepted now** | Open point O-1 stays open: the system user `classguard-migrate` is not created yet (needs root); `install-migration-user.sh` and `check-migration-user.sh` run later. O-2 to O-4 of the report are carried into parts 7 and 8. Part 5 may start | M1 part 4; start of part 5 | D-94, D-95, D-118, D-119, D-124, P3-11 | `APPROVED` |
| D-127 | AT-193 result | NV-1 to NV-6, NV-8, NV-9, NV-10 (a, b), NV-11 have recorded results with evidence (parts 3 and 4 reports); NV-10 (c) optional, not run | AT-193 is **PASS** | NV-10 (c) stays optional for the pilot (D-122). The NV-6 1b finding (a change set and its journal row are two transactions) is a recorded risk, not a failure | AT-193 | D-99, D-122 | `APPROVED` |

### 1.15 Thirteenth and fourteenth answers: acceptance of M1 parts 5 and 6

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-128 | Acceptance of M1 part 5 | Product Owner, answer of 2026-12-25 ("ACCEPTED") to `docs/implementation/PHASE_04_M1_PART_5_ACCEPTANCE_REPORT.md` §4: 297 tests PASS; AT-099 PASS (5.0 s) | M1 part 5 (`GET /health`) is **accepted** | Part 6 (logging) may start (D-124 order) | M1 part 5; start of part 6 | D-91, D-96, D-123, D-124 | `APPROVED` |
| D-129 | Acceptance of M1 part 6 | Product Owner, answer of 2026-12-25 ("ACCEPTED") to `docs/implementation/PHASE_04_M1_PART_6_ACCEPTANCE_REPORT.md` §5: 301 tests PASS | M1 part 6 (structured logging with request number, allow-list of fields) is **accepted** | Sign-in measurements are finished in part 8; the telemetry store waits for D-68/D-70 (still `OPEN`). Part 7 may start | M1 part 6; start of part 7 | D-124, ADR-025 | `APPROVED` |

### 1.16 Fifteenth answer: acceptance of M1 part 7

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-130 | Acceptance of M1 part 7 | Product Owner, answer of 2026-12-25 ("ACCEPTED") to `docs/implementation/PHASE_04_M1_PART_7_ACCEPTANCE_REPORT.md` §6: 343 tests PASS; AT-013 (M1 part), AT-019, AT-020 (database part), AT-107 (part) | M1 part 7 (audit chains with monthly parts and function 1, organization creation, identity, operator and job tables) is **accepted** | Function 2 waits for K-19 (`OPEN`); sizes wait for K-4, D-68 | M1 part 7; start of part 8 | D-72, D-92, D-129 | `APPROVED` |
| D-131 | Choices A-1 to A-5 of the part 7 report | Same answer ("Hammasi tasdiq") to report §4 | Confirmed as built: chain value format version 1; length limits (display name 200, recovery contact 500, detail value 500); e-mail check rule; a refusal for a used name records the canonical sign-in name; /64 network for IPv6 in failed sign-ins | A change of the chain value format needs a new version | M1 part 7 and later | FR-AUD-002, SRS §6.1, D-65, FR-IAM-003 | `APPROVED` |

### 1.17 Sixteenth answer: decisions for M1 part 8

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-132 | K-22: password step | Product Owner, answer of 2026-12-25 ("Variant 3") to `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §2.3 | Variant 3. T0 reads the storage state without writing; 503 before any check. T1 commits an attempt row ("pending", counted as a failure) in the table for counting. The password check runs outside every transaction. T2, one transaction, writes every result into the audit storage of its log and closes the attempt row; above the limits it updates the counted row of the 15-minute window (D-74). The answer comes only after T2 | D-77 stays; every database error in the sign-in path gives the one 503; a pending row without a closing counts as a failure | M1 part 8 | K-22, D-74, D-77, AT-184 to AT-188 | `APPROVED` |
| D-133 | Library for Argon2id (ADR-012) | Same answer ("BouncyCastle 1.87") | `org.bouncycastle:bcprov-jdk18on:1.87`, pinned in `libs.versions.toml`, used through `Argon2PasswordEncoder` of Spring Security (BOM) | Not managed by the Spring Boot BOM: its version is checked with the dependency scan of part 9 | M1 part 8 and later | ADR-012, D-32 | `APPROVED` |
| D-134 | ADR-024 for M1 part 8 (judged again as D-89 required) | Product Owner, answer of 2026-12-25 in the session ("Approve for Part 8"; contract test "Library, test only") | ADR-024 is **approved for part 8**: one OpenAPI 3.1 file `api/openapi.yaml` for the part 8 routes (`POST /api/v1/session`, `POST /api/v1/operator-session`, `GET /api/v1/me`, `DELETE /api/v1/session`), version in the path; a contract test of the server checks real HTTPS answers against the file with `com.atlassian.oai:swagger-request-validator-core` (test only, pinned in `libs.versions.toml`; since 3.0.0 published under its new name `com.atlassian.oai:openapi-request-validator-core` by Maven relocation, which is pinned) | `/health` is not in the file (its answer stays fixed by AT-099); generators for console and agent are tried in M2 and M3; permission checks stay hand-written; the library is never on the run-time class path of a program | M1 part 8 and later routes | ADR-024, D-89, A-24, readiness plan §1 part 8 | `APPROVED` |
| D-135 | Sign-in measurement of part 8 (NFR-OBS-004, AT-149 "M1: measurement") | Product Owner, answer of 2026-12-25 in the session ("Own table, provisional cap") | Sign-ins refused with 503 are counted in memory per hour and kind (`overloaded`, `storage`, `table_full`) and written once per finished hour to the own table `app.telemetry_hour` (start, end, number; no account, no typed text, no hash), apart from audit log and server log. At most 2,160 rows per kind (90 days × 24 hours) and none older than 90 days; the oldest is removed first. A failed write never blocks a sign-in, never starts the storage state; the counts stay in memory | The quota is **provisional** until measured; the final values of D-68/D-70 stay `OPEN`. `table_full` is produced only when the limit of the counting table exists (D-76, value D-68 `OPEN`). Counts of the running hour are lost when the server stops | M1 part 8 | NFR-OBS-004, D-70, D-76, D-68, D-129, ADR-025 | `APPROVED` |

### 1.18 Seventeenth answer: acceptance of M1 part 8

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-136 | Acceptance of M1 part 8 | Product Owner, answer of 2026-12-25 ("ACCEPTED") to `docs/implementation/PHASE_04_M1_PART_8_ACCEPTANCE_REPORT.md` §6: 429 tests PASS | M1 part 8 (sign-in foundation) is **accepted** | Open items O-1 to O-5 of the report stay open (D-68/D-70 values, retention system user and timer, second factor, AT-081/AT-084 rest, B-2). Part 9 may start | M1 part 8; start of part 9 | D-132 to D-135 | `APPROVED` |
| D-137 | Choices C-1 to C-8 of the part 8 report | Same answer ("Confirm all") to report §4 | Confirmed as built: one row lock for T1 (C-1); no audit record and 503 without cookie when an earlier session cannot be ended (C-2); known-browser failures never count for (a) to (c) (C-3); action `access.known_browser_ended` (C-4); operator permissions (C-5); retention by `occurred_at` older than 24 h in batches of 10,000 (C-6); telemetry every 5 minutes, running hour lost at stop (C-7); per-route permission list with the first route that needs a permission (C-8) | — | M1 part 8 and later | AT-006, AT-012, FR-AUD-004/4 | `APPROVED` |
| D-138 | Scans for secrets and weak dependencies (readiness plan §3, part 9) | Product Owner, answer of 2026-12-25 in the session ("gitleaks + osv-scanner"; "In the one local command") | Secret scan: gitleaks v8.30.1; dependency scan: osv-scanner v2.8.1. Both free, run as Docker images pinned by digest, from `scripts/check.sh`, the one local command (lock file, Gradle `cleanTest build`, both scans). Gradle dependency locking is on (`server/gradle.lockfile`), read by the dependency scan. A finding fails the check | Reason: no paid service (§7), no library in the build, gitleaks scans git history offline, osv-scanner reads the Gradle lock files. The dependency scan needs network (osv.dev). Gradle `build` alone stays offline-capable. Each run first proves that both scanners block a planted secret and a known weak library (AT-086) | M1 part 9 and later | readiness plan §3, §5, §7; AT-086; NFR-SEC-008 | `APPROVED` |

### 1.19 Eighteenth answer: acceptance of M1 part 9

The Product Owner numbered these answers D-138 to D-141. D-138 was already taken (scans, above), so by the Product Owner's rule (no overwriting, new decisions get new IDs) they are entered as D-139 to D-142, in the same order.

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-139 | Acceptance of M1 part 9 (PO number D-138) | Product Owner, answer of 2026-12-25 to `docs/implementation/PHASE_04_M1_PART_9_ACCEPTANCE_REPORT.md` §13: final `scripts/check.sh` exit 0, 466 tests, 0 failed, 0 skipped, scans without finding | M1 part 9 (automated tests and quality gate) is **accepted**; the result of the final check and of the scans stays in the report as evidence | Acceptance covers part 9 only; open items B-2, B-3, B-5, B-6, O-9.1 are **not** closed. Earlier parts keep their acceptance unchanged. Part 10 is prepared by a readiness audit first; it does not start yet | M1 part 9 | D-136, D-138 | `APPROVED` |
| D-140 | Names of regression tests (O-9.2; PO number D-139) | Same answer | The present names of the regression tests stay; no change only to rename tests after finding IDs | — | M1 | readiness plan §5 | `APPROVED` |
| D-141 | Coverage (O-9.3; PO number D-140) | Same answer | Coverage is not a gate of the M1 build; its figures are planned for M2 CI; no minimum percentage now | — | M1, M2 CI | D-45 | `APPROVED` |
| D-142 | Small-disk tests (PO number D-141) | Same answer | AT-161, AT-182, AT-183 are not done now; no provisional limits are entered before D-68, D-70 and K-4 are decided; the agent decides no `OPEN` item | — | M1 | D-68, D-70, K-4, B-5 | `APPROVED` |

### 1.20 Nineteenth answer: decisions for M1 part 10

Answers of 2026-12-25 to Q-1 to Q-4 of `docs/implementation/PHASE_04_M1_PART_10_READINESS_REPORT.md` §8.

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-143 | Audit part maintenance on the local database (Q-1) | Product Owner, answer of 2026-12-25 ("(a) avtomatik taymer") | Audit parts are made automatically by a timer: the present month and the next two, idempotent | Existing parts and records are never touched; least database rights; failures logged without secrets; audit retention and integrity rules unchanged; the agent sets no limit of D-68, D-70, K-4 | M1 local | D-72, D-92, DATABASE_ARCHITECTURE §3, §5.1, FR-AUD-004/11 | `APPROVED` |
| D-144 | systemd units on the local computer (Q-2) | Same answer ("HA") | systemd service and timer for audit part maintenance and for retention may be installed on the local Ubuntu 24.04 computer | Local M1 only; **not a production deployment decision**; each service runs as its own restricted system user; root only for installation; secrets and database credentials only from protected files; check and uninstall instructions | M1 local | D-41, D-53, D-72, B-3 | `APPROVED` |
| D-145 | Acceptance on a clean computer (Q-3) | Same answer ("(a)") | Part 10 proves on a clean Ubuntu 24.04: setup, PostgreSQL start, migration, server start, `/health` answers, `scripts/check.sh` passes, service and timer state checked. **No sign-in** in part 10 | No first-account mechanism in part 10; no public registration; no default password; no new route, command or default account. The safe bootstrap of the first Super Admin is recorded as a later functional task (one-time token or another safe mechanism, audit record, repeated attempts refused) | M1 part 10 | R-5, SECURITY_ARCHITECTURE | `APPROVED` |
| D-146 | The clean computer (Q-4) | Same answer | An Ubuntu 24.04 virtual machine, independent of the developer system | No secret, database volume, configuration or file outside the repository prepared in advance | M1 part 10 | — | `APPROVED` |
| D-147 | Scope of part 10 and the reset | Same answer | Part 10: part maintenance program and timer, retention system user and timer, a script that prepares the secret files safely, local setup of PostgreSQL and the server, migration and start, a safe reset of the local database, README, troubleshooting and security text, proof on the virtual machine | Reset: explicit confirmation, local only, refuses a production database, warns of data loss, never automatic or hidden. Code changes start only after B-3 is proven by the Product Owner's real output. Commits and pushes only with permission | M1 part 10 | readiness plan §1 row 10, DATABASE_ARCHITECTURE §7 | `APPROVED` |

### 1.21 Twentieth answer: frontend and the rule of backend and frontend together

IDs D-139 to D-147 are used by the answers to M1 parts 9 and 10, so these get the next free IDs.

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-148 | Start of the web console (ends B-13) | Product Owner, mission "M3 Device Management Console — frontend implementation + backend integration" of 2026-12-25: "The Product Owner has now explicitly authorized frontend development"; "If ADR-003 proposes React and TypeScript and no conflicting approved decision exists: use the proposed React architecture. Update the ADR status" | The separate decision required by D-78 is given: the web console is built now, with React and TypeScript, delivered by the server (ADR-003, now `APPROVED`). Location `console/`; the server serves the built files from its own HTTPS origin (`classguard.console.directory`) | Existing server-side sessions, exact-Origin rule and content policy unchanged; no second authentication; no credential or session value in browser storage | M3 onward | D-78, ADR-003, B-13 | `APPROVED` |
| D-149 | Backend and frontend are built together | Same mission, §1 "BACKEND + FRONTEND MUST BE DEVELOPED TOGETHER" | Every business capability is built as one vertical slice: server endpoint, console screen, real integration, workflow check, backend and frontend tests, documentation. A capability is not complete with its endpoint alone; no frontend-only simulations | Report backend and frontend test counts separately | All later modules | D-148 | `APPROVED` |

### 1.22 Twenty-first answer: policy → audit

Asked during the policy mission of 2026-12-25, because D-110 deferred policy → audit "before the implementation of policy".

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-150 | Policy → audit (the policy part of D-110 U-4) | Product Owner, answer of 2026-12-25 in the policy mission ("Direct link (Recommended)") | policy uses `audit.api` directly, like D-107: every policy change writes its audit record synchronously in the same transaction; no stored record means no change | enrollment → audit stays deferred by D-110; policy → organization is not permitted (no transitive use, D-104) | policy module | D-104, D-107, D-110 | `APPROVED` |

### 1.23 Twenty-second answer: enrollment tokens (M4-0) and the device key in TLS

Mission "M4-0: Enrollment Token Management" of 2026-12-25. Both decisions are conditional; nothing else is approved by them.

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-155 | Enrollment architecture for token management (the enrollment part of D-110 U-4, as far as M4-0 needs it) | Product Owner, M4-0 mission of 2026-12-25; analysis `docs/implementation/ENROLLMENT_AND_AGENT_READINESS.md` §3, §4 | Tokens: 256 bits from a cryptographically secure source; only the SHA-256 hash stored; lifetime 24 hours; consumed at most once; the organization comes from the token record, never from the client; only authorized operators create and manage tokens; creation, display and revocation are audited; the raw value is shown once, right after creation. enrollment → audit is direct and synchronous (like D-107, D-150) | Does **not** authorize device registration, credential issuance, a redemption endpoint or agent authentication (D-110 stays for these). Still `OPEN`: rate limits of the enrollment endpoint (D-159), audit of repeated attempts after the end (D-160), PA-11, PA-16 | M4-0 only | D-110, D-149, FR-DEV-001; built as recorded in `docs/implementation/M4_0_ENROLLMENT_TOKENS.md` | `CONDITIONALLY APPROVED` |
| D-156 | ADR-008, device certificate architecture | Product Owner, M4-0 mission of 2026-12-25; trial in `docs/implementation/ENROLLMENT_AND_AGENT_READINESS.md` §2 | Approved with nine conditions: (1) agent HTTPS endpoint only, console TLS unchanged; (2) only the approved self-signed P-256 device certificate model; (3) no certificate authorities configured for this trust model; (4) TLS validation never determines device identity; (5) identity and credential validity checked against server records; (6) revoked, expired or replaced credentials refused by application-level validation even after a successful handshake; (7) proof of possession and cryptographic certificate verification kept; (8) console and agent TLS boundaries separate; (9) TLS 1.1 and older refused | Does **not** authorize the Linux agent. Nothing of it is built in M4-0: there is no agent endpoint (D-158 open) | Agent TLS, when built | ADR-008, ADR-009, D-158 | `CONDITIONALLY APPROVED` |

### 1.24 Twenty-third answer: device enrollment on the server (M4-1)

Answer of 2026-12-26 to `docs/implementation/M4_1_DECISION_REQUESTS.md`: D-110 A, D-158 A, D-159 and D-160 approved;
build M4-1. D-157, D-161, PA-16 and every agent route other than `POST /agent/v1/enroll` stay open. **Canonical record:**
the answer was first entered twice, by two sessions on two branches (`feat/part2` 10:32, `feat/part1` 10:59); both
agreed on these four decisions and differed only on PA-11. On 2026-12-26 the two entries were joined into this one, and
PA-11 is recorded only once, with the Product Owner's own answer, in §1.25.

| ID | Title | Decision | Conditions | Scope | Built as | Status |
|---|---|---|---|---|---|---|
| D-110 (rest) | Redemption, device registration and credential issuance | A: server-side redemption (`POST /agent/v1/enroll`), a pending device and its credential, under the nine conditions of D-156, on the agent TLS name of D-158; application rights: INSERT on `app.device` and `app.device_credential`, UPDATE of `used_at`, `device_id` of tokens; with the console slice | Agent authentication of every other agent route stays blocked until D-157 | M4-1 | `docs/implementation/M4_1_DEVICE_ENROLLMENT.md` | `APPROVED` |
| D-158 | Agent part of ADR-009 | A: one port, two TLS names (console, agent), `strictSni`; each route checks the kind of sign-in (agent routes only on the agent name, console routes never there) | Production certificates stay with D-35 | Agent TLS | same | `APPROVED` |
| D-159 | Rate limits around enrollment | NFR-SEC-005 values: 10 failed enrollments per direct address (IPv6 as /64) in 15 minutes, then 429 `limit_reached` with `Retry-After`; 300 requests per user and minute on console routes; in memory (ADR-014); only the direct connection address (`Forwarded`, `X-Forwarded-For` ignored); check and count in one step | Numbers are starting values (SRS §1) | Enrollment endpoint, console routes | same | `APPROVED` |
| D-160 | Records of refused enrollment attempts | Every refusal is `enrollment.refused` with a reason, in the token's organization while its row exists (30 days after its end), otherwise in the platform log; single records up to the FR-AUD-004/1 limits, then counted; never the token, its hash or the key; the answer never names the reason | — | Enrollment endpoint | same | `APPROVED` |

### 1.25 Twenty-fourth answer: PA-11, suspended organization, repeat audit, acceptance of M4-1

Answer of 2026-12-26 ("A bo'yicha qarorlar", points 1 to 4) to the questions after the M4-1 build. It is the only
record of PA-11.

| ID | Title | Decision | Conditions | Scope | Evidence | Status |
|---|---|---|---|---|---|---|
| PA-11 | A revoked device repeats enrollment (SRS §11.1) | A repeat returns the existing device only with the same token and the same device key, within 24 hours of the token's use, while the device is `pending` or `active` and its credential has not ended. A revoked device, or one whose credential has ended, is never made usable again with the old token or key: the repeat is refused. A new enrollment needs a new token and a new key | The key must be proven (the key in the request is the key of the TLS connection) | FR-DEV-002, FR-DEV-004; AT-126 | Built in M4-1; tests in `M4_1_DEVICE_ENROLLMENT.md` §2 | `APPROVED` |
| D-162 | Enrollment for a suspended organization | A new enrollment for a suspended organization is refused: the same neutral 401, recorded as `enrollment.refused` with reason `organization_suspended` | — | FR-DEV-002, FR-ORG-001 (AC-03.3) | same | `APPROVED` |
| D-163 | Audit of a repeated enrollment | A repeat (PA-11) creates **no** own audit record (the enrollment and the token use were recorded once); it is observed through the operational log or telemetry | (1) no secret in the log: never the token, its hash, the key or its private part; (2) the rate limit stays in force for repeats (D-159) | FR-DEV-002/4, D-160 | same | `APPROVED WITH CONDITIONS` |
| D-164 | Acceptance of M4-1 | The **server-side** enrollment (endpoint, device and credential, limits, records, console slice) is accepted | Not accepted: end-to-end work with a real Linux device and the change of a device from `pending` to `active`; both are checked after M4-2 (D-157). M4-1 does not mean that a Linux agent exists or is ready | M4-1 | `M4_1_DEVICE_ENROLLMENT.md` | `ACCEPTED` (server side only) |

### 1.26 Twenty-fifth answer: education first, after the comparison with Guardo PC

Answer of 2026-12-26. (First entered on the `feat/classroom` branch as D-162 to D-165; renumbered to D-165 to D-168 when merged into `main`, because §1.25 already uses D-162 to D-164.) The Product Owner asked that ClassGuard offer the capabilities of Guardo PC (`guardo.uz`,
`app.guardo.uz`; inventory in `docs/product/CLASSROOM_TRACK.md` §1) and better ones, then chose in four questions.

| ID | Question | Decision | Changes | Status |
|---|---|---|---|---|
| D-165 | Where do the classroom capabilities go (website block and allow lists, rules per room and branch, fast signed rule delivery)? | **Education first**: the classroom capabilities come before the other UEM work. | D-01 (MVP_DEFINITION.md §4: web filtering, the classroom offer) and OQ-008 for these capabilities; the order of milestones after M4 | `APPROVED` |
| D-166 | Guardo shows who sits at a computer and offers screen viewing; SRS §7.3 forbids user names and screen content. | **Only the signed-in user**: the name of the account signed in now is shown; no history of it is kept; no screen viewing, no screen content. | SRS §7.3 for this one value; everything else of §7.3 stays | `APPROVED` |
| D-167 | Which operating system does the first agent support? | **Windows first**, Linux after it. | SRS §4.1 order (Linux VS-1 first); which Windows versions stays open (D-28) | `APPROVED` |
| D-168 | Which capabilities beyond Guardo? | **Lesson schedules**: rules by timetable (other sites allowed by lesson and time, free in breaks). Not chosen: class mode and screen lock by the teacher, application and game blocking, reports and Telegram alerts. | New capability | `APPROVED` |

These answers do not approve: an agent route other than `POST /agent/v1/enroll` (D-157 stays open), the Windows
versions (D-28), production certificates (D-35), the delivery time of rule changes, the enforcement method in
browsers, an Android app, billing. They are listed as open points in `docs/product/CLASSROOM_TRACK.md` §4.

### 1.27 Twenty-sixth answer: Windows agent, W1 to W6

Answer of 2026-12-26 to `docs/product/WINDOWS_AGENT_DECISION_REQUESTS.md`: "W1 A, W2 B, W3 A, W4 A, W5 B, W6 A". W7 to
W13 are not answered and stay open (students as standard users, signed-in account detail, room enrollment code,
installer and signing, server address and trust, test computer, agent updates).

| ID | Question | Decision | Changes | Status |
|---|---|---|---|---|
| D-169 | How is C-5 split? (W1) | **Two steps.** C-5a: service, device key, enrollment, heartbeat (`pending` → `active`), signed-in account, status in the console. C-5b: fetch and verify the signed rules, apply them in browsers, timetable offline | `CLASSROOM_TRACK.md` C-5 | `APPROVED` |
| D-157 | Heartbeat and delivery time of a rule change (W2; ADR-007) | **B: HTTPS polling every 30 s ±10 %** (a change arrives within about 30 s, like Guardo). Offline after 3 missed heartbeats; backoff 5 s to 2 min after errors; `policyChanged` and tasks in the heartbeat answer; every agent route needs the device key in TLS (ADR-009), checked against the credential on every request (D-156 conditions 5, 6). Long polling may follow later on the same route | ADR-007 (60 s → 30 s); SRS FR-MON-001, FR-MON-002 (offline after 90 s instead of 180 s), §1 overview | `APPROVED` |
| D-28 | Which Windows versions? (W3) | **Windows 10 22H2 and Windows 11 (23H2, 24H2), 64-bit x86**; ARM later | SRS NFR-DEPLOY-003; answers PA-12 | `APPROVED` |
| D-170 | Agent part of ADR-002 (W4) | **Go** (D-04), built on Linux for Windows (`GOOS=windows`); outside modules only with a reason and a fixed version; `golang.org/x/sys/windows` allowed (service control, registry, user sessions, key store); Go 1.26 as the target version, checked again before the first release | ADR-002 (agent part); D-83 stays the server part | `APPROVED` |
| D-171 | Where the device key lives on Windows (W5) | **B: a key file** in `C:\ProgramData\ClassGuard`, readable by SYSTEM only, encrypted with the machine's DPAPI; `keyProtection = "file"`. The Windows key store or TPM (option A) is not chosen now; it needs its own decision | SRS §4.2 Windows key storage is met in the weaker form "file" until then | `APPROVED` |
| D-172 | How rules are applied in browsers (W6) | **A:** Chrome, Edge and Firefox through their managed policies: `block` → `URLBlocklist`; `allow_only` → `URLBlocklist ["*"]` plus `URLAllowlist`; private and guest windows turned off. Other browsers are stopped by the agent while a rule set is active and reported as an event | `CLASSROOM_TRACK.md` CT-4 | `APPROVED` |

### 1.28 Twenty-seventh answer: Windows agent, W7, W8, W11

Answer of 2026-12-26 to `docs/product/WINDOWS_AGENT_DECISION_REQUESTS.md`: "W7 A, W8 A, W11 A". W9, W10, W12 and W13 stay
open.

| ID | Question | Decision | Changes | Status |
|---|---|---|---|---|
| D-173 | Students as standard users (W7) | Schools must let students sign in with standard (non-administrator) accounts; a local administrator can stop any agent (SRS §10). The agent reports when the account signed in now is an administrator, and the console shows it | SRS §7.3 (one more value), C-5a | `APPROVED` |
| D-174 | The signed-in account in detail (W8; refines D-166) | Only the account name of the interactive session now (for example `PC12\student`), sent with the heartbeat and kept only as the latest value on the device; no display name, no history, no screen, no browsing list | SRS §7.3 | `APPROVED` |
| D-161 | Server address and trust for the agent (W11) | **A:** the token answer returns `agentAddress`, the server's agent TLS name (one deployment setting, `classguard.agent.server-name`), shown in the console next to the token or room code; the installer receives it. Until production certificates exist (D-35) the installer also receives the test authority's certificate. The agent checks the server certificate and name; TLS 1.3 preferred, 1.2 minimum | SRS §6.3 (`agentAddress`); built with C-5a | `APPROVED` |

### 1.29 Twenty-eighth answer: the Windows test computer (W12)

Answer of 2026-12-26: "W12 A — o'zimning Windows kompyuterim" (the Product Owner's own Windows computer).

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-175 | Where a real Windows computer is tested (W12) | **A:** development and unit tests on the Linux development machine (Windows build of the agent, Go tests); the end-to-end check on the **Product Owner's own Windows computer** on the local network | Before the agent name is reachable from the network, D-120 ends for that run: the server runs as its own user `classguard-server` (DK-A: not in `docker`, no `sudo`, systemd `User=`, `NoNewPrivileges=true`), with a test certificate for the server's LAN name; only test data; the Product Owner performs the steps that need `sudo` and the Windows administrator. No VM | `APPROVED` |

### 1.30 Twenty-ninth answer: Windows agent, W9, W10, W13

Answer of 2026-12-26: "W9 A, W10 A, W13 A". With it every question of `docs/product/WINDOWS_AGENT_DECISION_REQUESTS.md`
is answered.

| ID | Question | Decision | Changes | Status |
|---|---|---|---|---|
| D-176 | Room code for installation (W9; CT-5) | **A: room enrollment code.** Created for one room; usable up to N times (default 50, at most 500) within 7 days; each use recorded; cancellable; the device lands directly in the room. Stored only as a hash, shown once, at least 128 bits, like a token | **Changes D-155 for this kind of code only**: single-use 24-hour tokens stay as they are. SRS FR-DEV-001 (alternative flow, criterion 4) | `APPROVED` |
| D-177 | Installer and signing (W10; C-7) | **A:** an MSI package (Windows Installer) with a silent mode (`msiexec /i … /qn ROOMCODE=… SERVER=…`), signed with a code-signing certificate bought before the pilot (yearly cost, about 200 to 500 USD; an EV certificate avoids SmartScreen warnings); until then a test signature, on test computers only | C-7 | `APPROVED` |
| D-178 | Updates of the agent (W13; ADR-016, ADR-019) | **A:** no self-update in C-5; a new version is installed with the MSI again. Rule sets are signed (Ed25519, C-4) and verified by the agent from its first version; agent self-update with a reserve key is built before the pilot ends | ADR-016 and ADR-019 stay `PROPOSED` until the self-update work | `APPROVED` |

### 1.31 Thirtieth answer: the Linux side of the Windows test (D-175)

Answer of 2026-12-26 to two questions asked while preparing the LAN test: "Faqat agent porti" and "Mavjud 5432 klaster".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-179 | How does the agent API reach the local network while the server listens only on loopback (D-81, D-91)? | **Only an agent port:** an own HTTPS connector on one IPv4 address of the local network (`classguard.agent.network-address`, `classguard.agent.network-port`) that knows only the agent TLS name; on that port only agent routes on the agent name answer, whatever TLS name or Host a client sends. The console and `/health` stay on the loopback address of D-81 | D-81 changes for this connector only; not a wildcard or loopback address; a port of its own; the firewall lets only the test computer in; test data only (D-175) | `APPROVED` |
| D-180 | Where is the database of the LAN test? | **In the existing PostgreSQL 18 cluster on port 5432** of the developer computer: the ClassGuard roles (`setup/roles.sql`) and an own test-marked database `classguard_lan`; the other databases of that cluster are not touched | The cluster needs a TLS certificate valid for `127.0.0.1` and `localhost` (the server checks `verify-full`) and `hostssl` lines for the ClassGuard accounts only; both are root steps by the Product Owner; a client of another database that checks the old certificate by name would notice the change | `APPROVED` |

### 1.32 Thirty-first answer: identity module completion (B-8, notices, unusual sign-in)

Answer of 2026-12-26 to three questions asked when the Product Owner asked to complete the identity module (map items 1.1 to 1.17): "B-8 ni tasdiqlayman", "Faqat konsol ichida", "Yangi brauzer + yangi tarmoq".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-181 | B-8: second factor (ADR-011, `B8_SECOND_FACTOR_DECISION_REQUEST.md` Q1 to Q10) | **Approved as proposed:** TOTP only (RFC 6238, SHA-1, 6 digits, 30 s, ±1 step, a used step is refused); registration with a first correct code, then 10 recovery codes shown once and stored as Argon2id hashes; sign-in step after the password (pending step ≤ 5 minutes, bound to the browser, a wrong code counts for FR-IAM-003); secret encrypted with AES-256-GCM, key from a file checked like the other secret files; a TOTP code sets the verification time "V", a recovery code never does; owner factor reset ends factor, codes, sessions and known browsers; audit actions of Q9 | Q8: operator recovery stays `DEFERRED` (D-57). N-1 is decided with Q7: a password reset within 7 days of a factor reset waits 24 hours (FR-IAM-009/4) | `APPROVED` |
| D-182 | How are users told about security events while the server sends no e-mail? | **Only inside the console:** security notices stored per user, shown in the console (count and list, marked read by the user). E-mail verification is the acceptance of the invitation link (the link reaches only the invited address); SMTP is a later decision | No secret, code or token in a notice; a notice is never the only record (the audit record stays) | `APPROVED` |
| D-183 | What is an unusual sign-in? | **New browser and new network:** a complete sign-in from a browser that is not a known browser of the account **and** from a network (IPv4 /24, IPv6 /64) not used in a successful sign-in of the account in the last 90 days. It is recorded (`access.unusual_sign_in`) and gives a notice to the user and to every active owner of the organization | The first sign-in of an account is not unusual; detection never refuses or delays a sign-in | `APPROVED` |
| D-184 | Own sessions, sign-in history and forced sign-out (map items 1.12 to 1.14) | Built under existing approvals (FR-IAM-004, FR-ORG-003, FR-AUD-003): a user sees and ends own sessions and sees own sign-in history (last 90 days); an owner ends all sessions of another user of the organization without disabling the account | Recorded in the audit log; a user never sees another user's sessions; an owner cannot end operator sessions | `APPROVED` |

### 1.33 Thirty-second answer: authorization and access control (map section 2)

Answer of 2026-12-26, when the Product Owner asked to build map section 2 in full (items 2.1 to 2.12): "To'liq (Tavsiya)", "Ko'rmaydi (Tavsiya)", "Ha, chegara bilan (Tavsiya)". It changes SRS §5 ("roles are fixed in the MVP") and moves custom roles from RELEASE 2 (MVP_DEFINITION §2) into the current work.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-185 | Custom roles (map 2.10) | **Yes, now:** an organization defines its own roles as a name and a set of its permission codes (`user.manage`, `audit.read`, `device.read`, `device.enroll`, `device.manage`, `group.manage`, `policy.read`, `policy.manage`, `data.export`); the three built-in roles stay (owner = administrator, IT administrator = operator, read-only = viewer, map 2.9) | At most 50 custom roles; names unique regardless of capital letters; a role given to a user or an open invitation cannot be deleted; changes recorded (`role.created`, `role.changed`, `role.deleted`) and need "V"; Platform Operator permissions never in a custom role | `APPROVED` |
| D-186 | Branch and room level access (map 2.5 to 2.8) | **Scope per user:** the whole organization, or up to 12 branches and 12 rooms. A limited user reaches only devices in rooms of its scope; **devices in no room are not seen** by limited users. Routes for the whole organization (audit, groups, generic policies, enrollment tokens, creating and deleting branches, departments, changing rule set content, the organization time zone) answer 403 `scope_insufficient` to a limited user | An owner always has the whole organization; a deleted branch or room removes its scope rows but the user stays limited (never widened); a change of scope ends the user's sessions; rule sets stay the organization's library (read by all, content changed only with the whole organization), a limited user assigns them only to its own rooms | `APPROVED` |
| D-187 | Delegated administration (map 2.12) | **Yes, bounded:** a holder of `user.manage` sees only users within its scope and manages only users whose permissions it holds and whose scope lies within its own; it gives no role or scope beyond its own; only an owner manages or gives the owner role | A limited actor must give a limited scope; a user it sees but does not cover is shown read-only; every change needs "V" and is recorded | `APPROVED` |
| D-188 | Permission inheritance (map 2.11) | **Two kinds:** a branch in a scope brings every room of the branch, also rooms made later; a managing permission brings its reading one (`device.enroll`, `device.manage`, `group.manage` → `device.read`; `policy.manage` → `policy.read`) | No role-to-role inheritance (a custom role is a flat set) | `APPROVED` |

### 1.34 Thirty-third answer: organization structure (map section 3)

Answer of 2026-12-26 to four questions asked when the Product Owner asked to complete map section 3 (organization
management): "Bino, qavat ixtiyoriy", "Alohida o'lcham", "Yo'q, filial va xonada", "Operator sahifasi + egaga xabar".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-189 | Which location structure has an organization? | **Branch → building → floor → room, building and floor optional:** a room is always in a branch; it may name a building of that branch and a floor of that building. Existing rooms stay as they are (no building) | Names unique in their parent regardless of capital letters; a building or floor with rooms (or a building with floors) cannot be deleted; a room changes its building and floor only within its branch | `APPROVED` |
| D-190 | What is a department? | **A dimension of its own, not a location:** a department (for example a faculty) has rooms and users; a room and a user are in at most one department; a department may have rooms of several branches | A department is for responsibility, filters and reports; it gives no access by itself (access stays roles and scopes, D-185 to D-188) | `APPROVED` |
| D-191 | Do site rules and timetables go to buildings and floors? | **No:** rules stay per branch and room (D-165); building and floor are for order and filters only | C-4 and C-5b are not changed | `APPROVED` |
| D-192 | Where are organizations managed (map 3.1, 3.4)? | **An operator page in the console** (list, create, suspend with a reason, reactivate) and, for a suspended organization, a clear message to its users at sign-in instead of the neutral refusal | The message names only that the organization is suspended, not the reason; operator actions stay in the platform log (FR-IAM-007) | `APPROVED` |

### 1.35 Thirty-fourth answer: employee directory (map 4.12)

Answer of 2026-12-26 to three questions asked when the Product Owner asked to continue map section 4 (user and
employee management; 4.1 to 4.11 were built before): "Every console user (Tavsiya)", "Job title, Work phone,
Department, Branch / room", "No, active only (Tavsiya)".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-193 | Who opens the employee directory? | **Every console user of an organization**, without a permission; read only | Lists the whole organization, also for a reader whose scope is limited (a scope limits devices and rooms, not who sees colleagues); not a platform operator (empty list); no state, revision, sessions or links; changes stay on the Users page (user.manage) | `APPROVED` |
| D-194 | Which work details does a person have in it? | **Name, e-mail, role, department (D-190), branches and rooms of the scope (D-186), job title, work phone** | Job title and work phone are new optional fields, set by the person in the profile or by user.manage; built after the department and scope part | `APPROVED` |
| D-195 | Are disabled users in the directory? | **No, active people only** | Disabled users stay visible on the Users page for user.manage | `APPROVED` |

### 1.36 Thirty-fifth answer: policy management levels (map section 7)

Answer of 2026-12-26 to four questions asked when the Product Owner asked to continue with map section 7 (policy
management, 7.1 to 7.19): "Eng yaqini yutadi (Tavsiya)", "Ha, ustuvorlik bilan (Tavsiya)", "Qurilma istisnosi > dars >
qolgani (Tavsiya)", "Hozircha yo'q (Tavsiya)".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-196 | Which website rule set does a computer follow when several levels have one (map 7.5 to 7.10)? | **The nearest level wins**: computer exception, group, room, branch, organization; the console names the level and lists every level that reaches the computer | A level replaces the farther ones completely (no merging of lists) | `APPROVED` |
| D-197 | Do static groups get website rule sets, and what if a computer is in several (map 7.8, 7.11, 7.12)? | **Yes, with a priority 1 to 100** between room and computer; the highest priority wins | Priorities are unique in the organization: a second group with a priority in use is refused (409 `priority_taken`), so no tie can arise | `APPROVED` |
| D-198 | Which rules apply during a lesson? | **Computer exception > lesson of the room > the nearest other level** | A computer with an exception gets no lessons (for example the teacher's computer) | `APPROVED` |
| D-199 | Do the generic policies (screen lock, firewall) get the same levels? | **Not now**: they stay assigned to groups; levels, priority and compliance are built for website rules | The agent does not apply generic settings yet (B-11) | `APPROVED` |

### 1.37 Thirty-sixth answer: remote device management (map section 11)

Answer of 2026-12-26 to four questions asked when the Product Owner asked to build map section 11: "Power + session
+ diagnostics (Tavsiya)", "Fixed command catalog (Tavsiya)", "Keep out for now (Tavsiya)", "Defer to Release 2
(Tavsiya)".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-200 | Which remote actions come first (map 11.1 to 11.4, 11.11)? | **Typed device tasks (FR-AGENT-006): lock, restart, shut down, sign out, and troubleshooting as a fixed set of read-only checks**, for one device or a whole room | device.manage and a fresh verification ("V"); within the actor's scope (D-186); each task has an identifier, an expiry and one final result, is delivered to the agent of the device key only and is recorded; the person at the computer gets a 60-second warning before a restart or shutdown | `APPROVED` |
| D-201 | What is remote command execution (map 11.6)? | **A fixed catalog of named, read-only commands the agent knows** (network configuration, route table, connection to the server, disk space, running services, flushing the DNS cache); no free text | SRS §4.3 and FR-AGENT-006 criterion 3 (AC-12.6) stay: no task runs a free command or script; output is limited and recorded with the task | `APPROVED` |
| D-202 | Screen viewing, remote assistance, remote desktop (map 11.7 to 11.9)? | **Not now:** D-166 stays (no screen content); they go to Release 2 with their own design | — | `APPROVED` |
| D-203 | Remote file transfer (map 11.10)? | **Release 2**, as MVP_DEFINITION says | — | `APPROVED` |
| D-204 | Remote configuration (map 11.5)? | Policies and rule sets already reach devices; the first slice adds no separate configuration task | Recorded as a consequence of D-200 (the Product Owner chose the option without it) | `APPROVED` |

### 1.38 Thirty-seventh answer: monitoring and telemetry (map section 10)

Answer of 2026-12-26 to four questions asked when the Product Owner asked to continue with map section 10 (monitoring
and telemetry, 10.1 to 10.13): "Har 5 daqiqada, umumiy (Tavsiya)", "7 kun aniq + 90 kun soatlik (Tavsiya)",
"Qoidaviy chegaralar (Tavsiya)", "Tashkilot + qurilma sahifasi (Tavsiya)". First entered as D-200 to D-203, renumbered
because §1.37 took those numbers; the comment of change file 0036 (already applied, not changed) still says D-200 to
D-203.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-205 | What does the agent send and how often (map 10.2 to 10.5, 10.8, 10.10)? | **Every 5 minutes, general values only**: processor use (average and highest of the period), memory used and total, system disk used and total, network bytes sent and received in the period, system uptime, agent uptime, whether applying the website rules fails | No process names, site addresses, file names or accounts; only an active device that is not a suspected copy; a sample less than 4 minutes after the last is refused (429) | `APPROVED` |
| D-206 | How long are metrics kept (map 10.11, 10.12)? | **5-minute samples 7 days, hourly averages and highs 90 days**, older removed automatically | Removed when the device reports, in the same transaction; no separate job | `APPROVED` |
| D-207 | What is a problem (map 10.6, 10.9)? | **Fixed rules computed by the server**: system disk free below 10 % (warning) or 5 % (critical); memory or processor above 90 % for 15 minutes; website rules cannot be applied (critical); agent started 3 or more times in 24 hours; online without metrics for 15 minutes; offline more than 24 hours | No disk SMART or battery now | `APPROVED` |
| D-208 | Where is it shown (map 10.1, 10.7, 10.13)? | **A Monitoring page for the organization** (online/offline counts, computers with problems, branch and room filter) **and charts on the device page** (processor, memory, disk, network for 24 hours, 7 or 90 days) | Problems in the console only, no e-mail; a limited user sees only computers in its rooms (D-186) | `APPROVED` |

### 1.39 Thirty-eighth answer: dashboard and analytics (map section 14)

Answer of 2026-12-26 to four questions asked when the Product Owner asked to build map section 14 (dashboard and
analytics, 14.1 to 14.11): "Tayyor vidjetlar, yoq/o'chir (Tavsiya)", "Faqat sozlama statistikasi (Tavsiya)", "Kunlik
yig'indi, 1 yil (Tavsiya)", "CSV serverdan, PDF chop etish orqali (Tavsiya)".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-209 | How is the dashboard customised (map 14.1, 14.10)? | **Ready widgets each user switches on or off and orders**: devices, online and offline, security, rules compliance, applications, web filtering, organization, history | Saved per user; a widget whose permission the user lacks is not shown; the dashboard is the start page | `APPROVED` |
| D-210 | What are web filtering statistics based on (map 14.8)? | **The settings only**: rule sets, lists, where they are assigned, how many computers follow them | No visited or blocked site is collected (privacy) | `APPROVED` |
| D-211 | How is history kept (map 14.9)? | **One line per organization and day, kept one year**: computers, active, online, seen in 24 hours, open alerts, computers with unwanted software, rules compliance; charts for 30, 90 and 365 days | Written every hour for the current day (time zone of the organization's timetable), older than 365 days removed by the same job; for whole-organization readers | `APPROVED` |
| D-212 | How do exports work (map 14.11)? | **CSV from the server per widget; PDF is the printed dashboard** (browser "save as PDF") | No new dependency; each CSV export is recorded (`dashboard.exported`); a limited reader exports only what it reaches | `APPROVED` |

### 1.40 Thirty-ninth answer: backup and recovery (map section 16)

Answer of 2026-12-26 to four questions asked when the Product Owner asked to build map section 16 (backup and
recovery, 16.1 to 16.8): "Papka (NAS/disk) (Tavsiya)", "Ochiq kalit (age) (Tavsiya)", "30 kun (Tavsiya)", "Platform
operatorga (Tavsiya)". D-06 (continuous archiving with a completeness check) and D-22 (at most 5 minutes of loss)
stay; this answer chooses where, how and how long.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-213 | Where is the backup kept (map 16.1, 16.2)? | **A folder outside the server's disk** (a second disk or a NAS share mounted on the server); its path is configured. S3-compatible storage is a later addition | A separate program `classguard-backup` on the host under its own system user, through a replication role and slot of the database (the database container stays unchanged); a daily base backup checked with `pg_verifybackup`, and the write-ahead log streamed continuously and written to the folder at least every minute | `APPROVED` |
| D-214 | How is the backup encrypted (map 16.3)? | **With a public key (age)**: the server holds only the public key; the private key stays offline and is given only for a restore or a restore test | Every file of the folder is encrypted before it is written there; a checksum of every encrypted file is kept in the folder | `APPROVED` |
| D-215 | How long is the backup kept (map 16.4)? | **30 days**: any point of the last 30 days can be restored; older base backups and the log before the oldest kept base backup are removed automatically | The newest base backup older than 30 days is kept as the start of the window | `APPROVED` |
| D-216 | Who sees the state of the backup (map 16.6, 16.7)? | **The Platform Operator** (`service.view`) on a "Backup" page: last base backup, last log written, verification, last restore test, configuration backup, free space, warnings | Organization administrators do not see it; the page reads the state file of the backup program and shows no secret | `APPROVED` |
| D-217 | What does a restore do (map 16.5, 16.7, D-31)? | **Only a complete chain is restored, up to its newest point**; with a gap or a damaged file the restore refuses (D-31 A). After the restore every session, open invitation, enrollment token, room enrollment code, password reset and known browser ends | A consequence of D-06, D-31 and BACKUP_RESTORE_SECURITY_REVIEW §3; the configuration files (16.8) are backed up encrypted with the same key; a restore test is run with the private key and recorded, and the page warns after 35 days without one | `APPROVED` |

### 1.41 Fortieth answer: subscription and licensing (map section 17)

Answer of 2026-12-26 to four questions asked when the Product Owner asked to build map section 17 (subscription and
licensing, 17.1 to 17.9, "so that ClassGuard can be sold as a commercial product"): "Plans with device limit
(Recommended)", "Operator + activation code (Recommended)", "Grace, then read-only (Recommended)", "Manual records now
(Recommended)". This lifts "billing" from the open points of §1.26 (CT-6) for these items only.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-218 | How is ClassGuard priced and limited (map 17.1 to 17.3)? | **Plans with a device limit**: the Platform Operator keeps plans (name, device limit, period in days, price in UZS) and archives old ones; each organization has one subscription with a plan, a device limit and an end | A new organization starts with a trial of 30 days and 10 devices; an organization created before this answer has no subscription and no limit until the operator gives it one; computers waiting or active count against the limit | `APPROVED` |
| D-219 | How is a subscription activated (map 17.4)? | **By the Platform Operator directly, or with a one-time activation code** that the operator issues for one organization and a plan, and the organization's owner (`organization.manage`) enters in the console | A code is shown once, stored only as a hash, valid 30 days, can be cancelled; activating the same plan before the end extends from the end, otherwise from now | `APPROVED` |
| D-220 | What happens at the end and at the limit (map 17.3, 17.5)? | **Warnings from 14 days before the end; 7 days of grace after it; then read-only**: no new computer enrolls and every change in the console is refused (403 `subscription_expired`), except signing in and out, the user's own account and entering an activation code | Enrolled computers keep receiving and applying their rules (lessons are not disrupted); at the device limit only a new enrollment is refused (`device_limit_reached`) | `APPROVED` |
| D-221 | How are payments handled (map 17.6 to 17.8)? | **Recorded by the Platform Operator**: an invoice (plan, periods, amount) is issued and later marked paid (bank transfer, cash, card or other, with a reference), which applies the plan; or cancelled | No online payment, merchant account or card data in ClassGuard now; Payme or Click come later behind the same "payment recorded" step; every step is in the audit log and in the subscription history | `APPROVED` |

### 1.42 Forty-first answer: alert e-mail and escalation (map 12.7, 12.10)

Answer of 2026-12-26 to two questions asked when the Product Owner sent map section 12 (notifications and alerts):
"Umumiy SMTP (Tavsiya)", "Vaqt bo'yicha (Tavsiya)". This lifts "SMTP is a later decision" of D-182 for alert e-mail
only, and moves escalation (NOT-03) from RELEASE 2 into the current work. Change file 0046 names these decisions
D-218 and D-219 in its comment; those numbers belong to §1.41 and an applied change file is never changed.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-225 | How are alert e-mails sent (map 12.7)? | **Through the organization's own SMTP server**: host, port 25, 465, 587 or 2525, `starttls` or `tls`, an optional user name and password, the sender address; set with `policy.manage` and the whole organization; a test e-mail goes to the asking user. Each user turns e-mail on for their own account; one e-mail per user per check lists the alerts opened on computers the user reaches, of kinds the user did not mute | Never unencrypted, the certificate and name are checked; the password is stored encrypted (AES-256-GCM, key derived from the server key of D-105) and never answered back; no connection to loopback, link-local or multicast addresses; failures are stored as fixed reasons, never the server's text; up to five attempts, history kept 30 days; changes and tests are audited | `APPROVED` |
| D-226 | What happens to an alert nobody handles (map 12.10)? | **Escalation after a delay**: an open alert nobody acknowledged for the organization's delay (30 minutes by default, 5 to 1440, 0 = off) is marked escalated once; every active owner gets one notice in the console per check and, when e-mail is on, one e-mail listing the escalated alerts | No second escalation level; the delay is part of the alert settings (`policy.manage`, whole organization, audited) | `APPROVED` |

### 1.43 Forty-second answer: accounts only by the administrator, with a one-time password

Request of 2026-12-26 (in Uzbek): ClassGuard is given to organizations, schools and learning centres as a subscription,
so nobody may sign up or log in on their own; the administrator creates the login and password, a one-time one, which
the person later changes to their own. Answers to the two follow-up questions: "To'liq almashtirish (Tavsiya)",
"Ha, 2FA qolsin (Tavsiya)". This replaces the invitation links of FR-ORG-002 and the reset links of FR-IAM-009.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-232 | How does a person get an account and a first password? | **The administrator creates the account (e-mail, name, role, scope) and the server generates a one-time password**, shown once; invitation links and password reset links leave the console; an administrator's password reset gives a new one-time password and ends the user's sessions | No sign-up; the second factor stays: password, then the authenticator, then the user must set an own password (until then the session reaches only `GET /api/v1/me`, `PUT /api/v1/me/initial-password` and sign-out, else 403 `password_change_required`); later changes on the profile page; change file 0048 `password_change_required`. The Platform Operator's first owner of a new organization follows in the next step | `APPROVED` |

### 1.44 Map section 18: jobs, maintenance mode and features per organization (map 18.6, 18.10, 18.11)

Built on 2026-12-26 in 9abd074 within the Platform Operator's administration (FR-ADM-004). These rows record the
choices of that commit, which already names them; they are not yet accepted by the Product Owner.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-222 | How does the operator manage the scheduler (map 18.6)? | **Run now, pause and resume per background job** on the Operations page; each job shows OK, running, late (15 minutes after it was due), last run failed or paused | "Run now" makes the job due, so the next check of any server claims it; a paused job is claimed by no server (change file 0050); `org.manage`; every action is in the platform audit log | `PROPOSED` |
| D-223 | What does maintenance mode do (map 18.10)? | **Organization users may sign in and read; every change (POST, PUT, PATCH, DELETE under `/api/`) answers 503 `maintenance`**, except signing out; the console shows the operator's message and the start time | The Platform Operator and the agents are not affected; the message is required (at most 500 characters); `org.manage`, audited; other servers see a change within a few seconds | `PROPOSED` |
| D-224 | Which product areas can be turned off per organization (map 18.11)? | **Five: classroom live view, unwanted software, reports, remote actions, e-mail alerts**; all on by default. A turned-off area disappears from the organization's console, its routes answer 403 `feature_disabled` and its background work skips the organization | Set by the Platform Operator per organization (`org.manage`, audited); no per-user or percentage flags | `PROPOSED` |

### 1.45 Map section 19: integration and API (map 19.1 to 19.9)

Request of 2026-12-27: the map rows of section 19 (REST API done, OpenAPI documentation partly done, versioning
planned, webhooks, external identity provider, LDAP / Active Directory, SIEM, monitoring and external reporting not
done). Answers of the Product Owner to four questions of the same day (in Uzbek): "Tasdiqlayman (Tavsiya)" for the API
token design, "Ha, oddiy (Tavsiya)" for webhooks, "Keyinroq (Tavsiya)" for the identity provider and LDAP, "Ikkalasi
(Tavsiya)" for SIEM and monitoring. D-228 to D-230 (webhooks, SIEM, monitoring) record those steps.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-227 | How do other programs read ClassGuard data (map 19.1 to 19.3, 19.9)? | **API tokens of an organization, sent as `Authorization: Bearer cg_…`**: a user with `user.manage` and the whole organization creates one after a recent verification, gives it a name, a lifetime of 1 to 366 days (90 by default) and some of the reading permissions `device.read`, `policy.read`, `audit.read`, `data.export` that the user holds; the value is shown once, only its SHA-256 is stored; at most 20 active tokens | A token reads only (GET), reaches the whole organization, never the own-account routes (`/api/v1/me…`), the token routes or the operator routes (403 `token_not_allowed`); a token together with a session cookie is refused; revoking stops it at once; creating and revoking are audited (`token.created`, `token.revoked`). `GET /api/v1/api-description` gives the OpenAPI description of the build; every `/api/` answer carries `API-Version: 1`; a breaking change gets `/api/v2` while `/api/v1` stays at least 12 months, announced by `Deprecation` and `Sunset`. Console: the Integrations page. Change file 0051 | `APPROVED` |
| D-228 | How are other programs told about events (map 19.4)? | **Webhooks**: a user with `user.manage` and the whole organization names up to 10 HTTPS addresses (public addresses only, port 443 or 1024 to 65535), each with the events it wants: alert opened, escalated, closed, and every audit record (this one needs `audit.read`); each event is one signed POST (`X-ClassGuard-Signature: t=…,v1=` HMAC-SHA-256 of `t.body`) | The secret (`whsec_…`) is shown when made or renewed, never stored: derived from the server key, the organization, the address and its version. Up to six attempts within about nine hours, then failed; deliveries kept 30 days and listed per address; test button; turning on starts at the current end. Changes audited (`webhook.*`). An installation in a closed network may allow private addresses (`classguard.integration.private-addresses`). Job `integration_dispatch` every minute; change file 0052 | `APPROVED` |
| D-229 | How does the organization's SIEM get the audit log and alerts (map 19.7)? | **Syslog over TLS**: one server per organization (host, port 6514 by default, optional PEM of the own authority), set by a user with `user.manage`, `audit.read` and the whole organization; every audit record and alert change is one RFC 5424 message (facility local0, severity from the event, structured data `classguard@32473`, the event as JSON) with RFC 5425 framing | Only TLS with the host name checked; public addresses only (as D-228); turning on starts at the current end, no old records; sent count, last send and last failure shown; test message; changes audited (`siem.changed`). Same job and change file as D-228 | `APPROVED` |
| D-230 | How does the Platform Operator's monitoring system watch the server (map 19.8)? | **Prometheus**: `GET /metrics` in the Prometheus text format, with the token of the secret file `classguard.monitoring.token-file` (at least 32 characters) as `Authorization: Bearer`; without that setting the route answers 404, a missing or wrong token 401. Health stays `GET /health` without a token | Only platform totals: server and database up, structure version, maintenance, state and last finish of each job, backup and log archive, organizations, devices and users per organization state, refusals of the request limits, number of warnings; never a name or id of an organization, user or device. Only the SHA-256 of the token is kept in memory. The operations page says whether the metrics are set up and how to turn them on | `APPROVED` |
| D-231 | Are an external identity provider (OIDC, SAML) and LDAP / Active Directory part of the MVP (map 19.5, 19.6)? | **Not now**: sign-in stays the own password with the second factor and the one-time first password (D-232) | Taken up again on request of pilot customers; the classroom track and the Windows agent come first | `DEFERRED` |

### 1.46 Map 18.7: request limits for every caller

Built on 2026-12-27. NFR-SEC-005 named an agent limit ("10 requests per device per minute on average") that was not
yet enforced; the console, enrollment and contact form limits already were (D-159). Not yet accepted by the Product
Owner.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-233 | How is the agent limit of NFR-SEC-005 enforced, and what does the operator see (map 18.7)? | **100 requests per device key in a sliding 10 minutes** (10 a minute on average; a normal agent sends about 6), checked before any route work: above it 429 `limit_reached` with `Retry-After`, which the agent already honours. The operations view lists every limit (console 300 per user per minute, agent, enrollment 10 failures per network in 15 minutes, contact form 5 per network per hour) with the requests it refused in the running hour and the last 24 hours | In memory (ADR-014), lost on restart; counts only, never an account, address or device; enrollment keeps its own limit per network; at most 20,000 device keys held, beyond that 503 `overloaded`; values are starting values (SRS §1), not settings | `PROPOSED` |

### 1.47 Map 18.8: API documentation for other programs

Built on 2026-12-27 on top of the API description of D-227 (map 19.2). Not yet accepted by the Product Owner.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-234 | What API documentation does an organization get (map 18.8)? | **The served description says what each route needs, and the console documents it**: `GET /api/v1/api-description` adds `x-classguard-access` to every operation (access kind, permission, verification, whole organization, and whether an API token may call it), taken from the route rules the server enforces. The Integrations page has a getting-started guide (token, `Authorization` header, an example `curl`, pages, errors, the limit of 300 requests a minute) and an API reference where each route opens to its access, parameters, request fields and answers; routes for tokens can be filtered; the whole description downloads as JSON | The file `api/openapi.yaml` is not changed by this; nothing new is public (the description stays for signed-in users and tokens); example answers per route are not written | `PROPOSED` |

### 1.48 Map 20: requirement gaps closed in the console alone

Built on 2026-12-27 on routes the server already had. Not yet accepted by the Product Owner.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-235 | How does the console close the console-only gaps of map section 20? | **Seven changes, no server change**: the device list and a device page read again every 30 s while visible (FR-ADM-001/3); adding a device to a group from its page first shows the affected devices and policies (`previewOnly`, FR-DEV-007 AC-09.2); the escalation delay offers 5 and 10 minutes (D-226); an owner resets another user's second factor from Manage with a reason (FR-IAM-006/1); the profile shows the own factor (set up, since when, recovery codes left, a warning at 3 or fewer) and creates 10 new recovery codes after confirmation, shown once (FR-IAM-006); the dashboard history also charts active and online computers and computers with unwanted software, and every CSV export uses the period chosen in the history (D-211, D-212); the audit log narrows to one person and one target with "Only this", kept in the address as `?actor=` and `?target=` (FR-AUD-003) | Names in the address are only for showing; the server filters by id. Still open in map 20 because they need the server: device CSV export (FR-ADM-003), organization device counts, inventory request, health and OS update views | `PROPOSED` |

### 1.49 Map 20.16: the language of texts the server writes

Asked on 2026-12-27 with three options (organization language, each user's language, English for now); the Product
Owner chose the organization language ("tashkilot tili").

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-236 | In which language does the server write e-mails, reports and CSV files? | **The organization's language**: each organization has one language, Uzbek (Latin), Russian or English, Uzbek for a new and an existing organization; the Owner changes it in the organization settings. Alert e-mails, report e-mails, report titles, sections and columns, and CSV files follow it | The console keeps each person's own choice (browser or switcher, map 20.16); data such as names, programs and audit codes stay as they are; the change is audited (`organization.changed`, language before and after) | `APPROVED` |

### 1.50 Map 15.8: scheduled reports by e-mail

Asked on 2026-12-27 after the Reports section (map 15) was found already built: now that an organization can have its
own e-mail (D-225), should a schedule also send the finished report? The Product Owner chose "Yes, e-mail
(Recommended)"; asked in the same round, Excel export was declined ("No, CSV is enough (Recommended)").

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-237 | May a scheduled report be e-mailed (map 15.8)? | **Yes, to chosen users of the organization, as a CSV attachment through the organization's own e-mail (D-225)**: a schedule names up to 20 users; each run is stored as before and then queued once per recipient; the e-mail queue keeps only the run, and the CSV is attached when the message is sent (a removed run removes its messages). This lifts "nothing is e-mailed" of D-182 for scheduled reports | A recipient is an active user of the whole organization with the report's permission and `data.export` (e-mailing a CSV takes data out like a download), checked when chosen and again at each run (a user who lost it is skipped and shown struck through); only a user with `data.export` chooses recipients; needs the e-mail set up and on and the operator's `email_alerts` switch (D-224) on; the picker shows names only, never addresses; changes are audited (`report.schedule_created` with the count, `report.schedule_changed`) and each e-mailed run is audited (`report.emailed`, system, with recipients and skipped counts); no Excel file | `APPROVED` |

### 1.51 Map 20: server gaps of the device list and the organizations list

Built on 2026-12-27. Not yet accepted by the Product Owner.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-238 | How are the device export (FR-ADM-003) and the device counts of the organizations list built? | **`GET /api/v1/device-export`** (`data.export`, and `device.read` in the handler) writes every device the list filters find, within the reader's reach (D-186), in the list's order, as CSV (UTF-8 with byte order mark; id, name, system, system version, state, connection, last seen, agent version, ownership, branch, room); formula-like values get an apostrophe (AC-14.3); no devices give the heading line; recorded as `device.exported` with the filters and the row count in the same transaction. The Devices page has "Export CSV" with the current filters. The operator's organizations list shows the devices that are not retired, counted in each organization's own context like the operations view (D-222) | At most 50,000 devices per file, more is 422 `export_too_large` (as the audit export); one transaction per listed organization for the counts (a page is at most 50) | `PROPOSED` |

### 1.52 Map 20: protection state, missing updates and inventory on request

Built on 2026-12-27 (change file 0056). Not yet accepted by the Product Owner.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-239 | How are basic health (FR-INV-002), missing OS updates (FR-INV-004) and the inventory on request (FR-INV-001) built? | **As an optional `protection` part of the inventory report and a new task kind `inventory`.** The agent reads disk encryption, firewall and screen lock as on, off or unknown with a reason, and the number of missing system updates with the time of the search; a false "on" is never reported. Windows: BitLocker `ProtectionStatus` of the system drive, `Enabled` of all three firewall profiles (on only when all are on), screen lock on only when the machine inactivity policy locks it, otherwise unknown "can be changed by the user"; updates by a Windows Update search (nothing downloaded or installed). Linux: a `crypt` layer under the root file system; ufw, firewalld or an empty nftables ruleset; screen lock unknown; `apt-get -s upgrade` or `dnf check-update`. The update search runs at most every 20 hours. The server stores the latest state (absent keeps it) and writes "protection received" or "protection changed: firewall on → off" into the device history (not the audit log, SRS §7.4). `POST /api/v1/devices/{id}/inventory-request` (`device.manage`, no fresh verification as in SRS §6.3) creates the task; the agent sends its report at once. The device page shows the state and "Collect inventory now" | Values come from the device and may be false; macOS reports every part unknown; readings use numbers and booleans, never translated texts; not tested on a real Windows computer yet (D-175) | `PROPOSED` |

### 1.53 Answer of 2026-12-27: policy delivery to agents

Asked on 2026-12-27 after the map 20 server gaps: should policy delivery (FR-POL-003 to FR-POL-005) start, and with which answers to D-152 and D-153? The Product Owner answered "Yes, start policy delivery with the recommendations".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-152 | Source of an effective setting when several policies give the winning value | **Variant A: name all of them, sorted by name** (with their versions). Computed on the server from the current published versions (FR-POL-003/1) | — | `DECIDED` |
| D-153 | Delivery states the console shows | **Only the SRS terms**: created, published, assigned; eligible = an active device that is not a suspected copy in an assigned group (a label, not a stored state); delivered = the checksum the heartbeat reports equals the current one; per setting pending, applied, failed, not supported (FR-POL-004/005). No "queued" and no "acknowledged" | — | `DECIDED` |
| D-240 | How do policies reach the agent and how do results come back (FR-POL-002 to FR-POL-005)? | **Inside the signed rules document, not a separate `GET /agent/v1/policy`.** The rules document gets `settings`: per managed setting its winning value (firewall on wins, the shortest screen-lock time wins) and every source policy with its version (D-152); the checksum the heartbeat already compares covers rules and settings together. The Windows agent turns all three firewall profiles on and sets the machine inactivity limit (`InactivityTimeoutSecs`). It keeps the original value once and restores it when no policy manages the setting any more. It refuses the firewall while a remote-access service runs (Remote Desktop only when connections are allowed) with "failed: remote access would be blocked". It reverses a firewall change with "reversed: server not reachable" when the server is not reached within 5 minutes. It does not retry a setting that failed for the same rules, and rereads every 60 minutes; after 3 corrections in 24 hours it reports "failed: managed by another tool". Linux and macOS report not supported. `POST /agent/v1/policy-results` stores the latest result per device and setting (change file 0057) and writes changes to the device history. `GET /api/v1/devices/{id}/setting-results` (`device.read`) and `GET /api/v1/policies/{id}/results` (`policy.read`, pages of 100, filter by result; no result yet = pending) feed the device page ("Device settings from policies") and the policy page ("Results on computers") | Deviates from SRS §6.3, which names a separate policy route; not tested on a real Windows computer yet (D-175); the reversal needs contact with the server, so a computer that is offline for other reasons also reverses | `PROPOSED` |

### 1.54 Answer of 2026-12-27: security e-mail and e-mail verification (map 1.16, 1.17)

Asked on 2026-12-27 when the Product Owner sent map section 1 (identity). Answers "Console + e-mail (Recommended)"
and "Code at first sign-in (Recommended)". D-244 lifts "only inside the console" of D-182 for security notices;
D-243 replaces "e-mail verification is the acceptance of the invitation link" of D-182, which D-232 had left empty.
They were first entered as D-240 and D-241, which change file 0058 still names in its comment (an applied change
file is never changed); D-240 is used by the managed device settings (FR-POL-004/005, change file 0057).

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-243 | How is the e-mail address of an account verified? | **A 6-digit code at the first sign-in**: when the organization's e-mail is on, a user whose address is not verified gets a code by e-mail after signing in and enters it in the console; the account is then verified. Without e-mail the account stays "not verified", is shown so, and works | The code lives 15 minutes, 5 wrong entries end it, a new one at most every minute; stored only as a hash; a changed address is not verified again until its code is entered | `APPROVED` |
| D-244 | Are security notices also e-mailed? | **Yes, through the organization's own e-mail (D-225)**: every security notice (unusual sign-in, password changed or reset, second factor reset, recovery code used, sessions ended by an owner) is also queued as an e-mail to the address of the user it is for, in the organization's language (D-236), when the organization's e-mail is set up and on | No secret, code, token or link in the e-mail; the console notice and the audit record stay; no e-mail when e-mail is off or not set up | `APPROVED` |

## 2. Not decided

| ID | Question | Recommendation or answer | Latest point | Status |
|---|---|---|---|---|
| D-09 | Does macOS come after the pilot (ADR-027)? | Confirm | Before macOS work | `DEFERRED` |
| D-10 | May Phase 04 start? | **First answer: not permitted for now** (`OPEN`). Second answer (2026-12-24, §1.6): M1 parts 1 to 5 only, with conditions; no code before the ADR approval gate is closed | After the conditions in the readiness plan §8 | Answered with conditions (§1.6) |
| D-11 | Does the pilot run hosted on one server? | A | Before hosting is bought | `PROPOSED` |
| D-12 | Which launch model is used (OQ-003)? | Decide after the pilot | Before the launch | `OPEN` |
| D-13 | What is the budget (OQ-018)? | State an upper limit | Before the pilot | `OPEN` |
| D-14 | Which ownership models of devices are valid (OQ-032)? | Confirm | Before the pilot | `PROPOSED` |
| D-15 | Which rules apply to retention and privacy (OQ-015, OQ-027)? | Legal advice | Before the pilot | `OPEN` |
| D-16 | Does a person outside the project review security? | Yes, before outside devices | Before outside devices | `OPEN` |
| D-17 | Which market comes first (OQ-002)? | Decide with pilot customers | Before the pilot | `OPEN` |
| D-18 | Do software deployment and patching belong to the MVP (OQ-031, OQ-034)? | Release 2 | After the Windows agent | `OPEN` |
| D-19 | Is there a deadline (OQ-033), and what is the role of Guardo (OQ-001)? | After the first slice | Any time | `OPEN` |
| D-24 | What happens if an attacker controls an owner account and stops each recovery? | A | Before the pilot | `OPEN` |
| D-28 | What is the Windows milestone, and is Windows 10 included? | Stays open. Decided from customer needs before the Windows milestone starts. | Before the Windows milestone | **Decided** on 2026-12-26 (§1.27): Windows 10 22H2 and Windows 11, 64-bit x86 |
| D-29 | Which availability is promised, and how does the operator learn of failures? | A | Before the pilot | `OPEN` |
| D-30 | Is the role Read-only Operator needed in the pilot? | Keep until pilot customers were asked | Before the pilot | `OPEN` |
| D-31 | What happens if the state after a restore cannot be proven? | A | Before the pilot | `PROPOSED` |
| D-57 | How does an existing Platform Operator get access again after losing password or second factor (R5-08, PA-50, question 15)? | Variant C: decided later. Not built until then. An account that was never completed is no longer part of this question: D-64. Variants: `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md` | Before the second factor | `DEFERRED` |
| D-67 | May F1 (stop when no record can be stored) also be used in the first slice? | F1 is permitted only in local tests of M1 (D-60/5). The slice needs an own decision. | Before the slice | `OPEN` |
| D-68 | Which size limits do the server log and the table for counting failures get? | After the measurement in M1; retention, indexes, parallel writing, and a full disk are tested | Before the pilot | `OPEN` |
| D-69 | How is a device revoked if storage is used up and nobody can sign in? | **Known risk, not solved.** Proposal: `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` | **Blocker before the pilot** | `OPEN` |
| D-35 | Which method is used for production and for installation at a customer? | No recommendation yet; candidates in ADR-022 | Before the pilot is prepared; with D-11 and D-13 | `OPEN` |
| D-75 | F-6: exact behavior of F1 in M1 | First proposal not approved; version 2 in `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 | Before M1 part 8 | Was `REVISE`; version 2 answered with conditions (§1.5) |
| P3-0 to P3-13 | M1 part 3: ADR-005 core variant (D-98), AT-193 specification, connection tests, server account only, dependencies, test instances, passwords into PostgreSQL, TLS of the database connection, system users, B-STORE contract | `docs/implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md` §14.4; recommendation for D-98: variant B | Before M1 part 3 | **Partly decided on 2026-12-25 (§1.13):** D-98 → D-121, P3-1 → D-122, P3-3 → D-119, P3-15 → D-120; P3-14, P3-16, P3-17 moved to parts 7 and 8 (D-121); P3-11 stays for part 4. The rest stays as stated in the package |
| D-151 | Policies of a group on the server side. **Narrowed on 2026-12-25:** SRS §6.3 already requires `policies` in `GET /api/v1/groups`, `confirm` with "409 confirmation missing" on `DELETE /api/v1/groups/{id}`, and `affectedPolicies` (FR-DEV-007, AC-09.2), so these are built (`a95a38b`, `b547d55`) through `device.api.GroupPolicies`, which device defines and policy implements (BACKEND_ARCHITECTURE §2, no new arrow). Still open: (a) the 409 code `state_conflict` with field `confirm`, because the error list has no own code; (b) audit as `group.deleted` plus one `policy.assignment_changed` per policy (reason `group_deleted`); (c) the database cascade kept as a safety net only | Confirm (a) to (c), or name changes. Analysis: `docs/implementation/GROUP_POLICY_INTEGRITY.md` §3. **Recommendation (2026-12-25): accept all three:** (a) `field` already carries reasons in this API and the console relies on it; (b) each policy's history shows why its assignment ended, one request ID ties them (checked in SQL); (c) never fires in the application path but keeps the database consistent. Blocks nothing; `docs/implementation/ENROLLMENT_AND_AGENT_READINESS.md` §7 | Before the pilot | `PROPOSED` |
| D-152 | Effective settings of a device with several policies (FR-POL-002/2, AT-062: the stricter value applies; the device record names the policy). Where is it computed and shown, and through which route? SRS §6.3 has no field for it in the device details | **Recommendation:** the policy module computes it (firewall on wins; the shortest screen-lock time wins) through the interface of D-151 and the device details show the value with the policy that set it. Not built: no device exists (D-110) and delivery needs the agent (B-11). **Analysis 2026-12-25:** FR-POL-003/1 already places the computation on the server (checksum over settings, values, source policy and version), from the current published versions; it does not depend on inventory ("not supported" comes from the agent, FR-POL-004). Really open: the source when two policies give the same winning value. A: name all of them, sorted (recommended); B: one by a stated order. Nothing to show in the console before devices exist (D-149), so it waits for the policy delivery milestone (M4-6). `docs/implementation/ENROLLMENT_AND_AGENT_READINESS.md` §7 | Before the agent delivers policies | `DECIDED` (§1.53, 2026-12-27) |
| D-153 | State "eligible for delivery". The policy mission asks the console to separate created, published, assigned, eligible for delivery, delivered and applied. The SRS defines no state "eligible for delivery" | A: eligible = a published version that is assigned to a group with at least one pending or active device (a label only, no stored state). B: no such state until the agent protocol (ADR-007) defines delivery. Now the console shows created, published, assigned (with the device count of the preview) and shows delivered and applied as "not available". **Corrected 2026-12-25:** FR-POL-002 step 4 defines it: "each **active** device that is **not a suspected copy**" (so A must not count pending devices). "Queued" does not exist in a pull protocol; "delivered" and "acknowledged" are the same: the heartbeat checksum equals the current one (FR-POL-003); applied, failed, not supported and pending are per setting (FR-POL-004/005) and need the agent. **Recommendation:** use only these SRS terms; drop "queued" and "acknowledged". `docs/implementation/ENROLLMENT_AND_AGENT_READINESS.md` §7 | Before the agent work | `DECIDED` (§1.53, 2026-12-27) |
| D-154 | Search, filter and sort of the policy list. SRS §6.3 defines only the cursor for `GET /api/v1/policies`; archived policies are not listed (their pages stay readable) | A: name search and a state filter (active or archived), sort by name. B: as now. **Recommendation A** (small; makes archived history findable). Checked again on 2026-12-25: FR-POL-001 and §6.3 name no search; blocks nothing else | Before the pilot | `OPEN` |
| D-155 | Enrollment → audit (the remaining part of D-110, `DEFERRED` "before M3") and the enrollment-token design: FR-DEV-001/002, FR-AUD-004/4 (enrollment recorded before the answer). Current state: nothing built; the `device` and `device_credential` tables exist, no token table, no agent route | A: enrollment → audit directly and in the same transaction, like D-107 and D-150. B: an interface in enrollment implemented by audit. Tokens: 256 bits from `SecureRandom` (FR-DEV-001/3 asks ≥128; same as invitations), stored as SHA-256 only, 24 h, once, 200 open per organization, organization only from the token row, row lock against parallel use, one neutral 401. **Recommendation A** with these token values. Still open inside: limit values on `/agent/v1/enroll` (ADR-014), the record of a repeat after 24 h, PA-11, PA-16. `docs/implementation/ENROLLMENT_AND_AGENT_READINESS.md` §3–§4, §6 | Before any enrollment work (M4-0); blocks B-11 | **Decided** by the Product Owner on 2026-12-25 (§1.23): `CONDITIONALLY APPROVED` for M4-0 only |
| D-156 | Approve ADR-008 (device key in TLS, fingerprint SHA-256 over SubjectPublicKeyInfo) with conditions from a trial on the server's Tomcat 11.0.30 (2026-12-25): with `optional_no_ca` alone, self-signed device keys are **refused** and about 150 public authorities are named to clients; with an own trust manager that accepts exactly one self-signed P-256 certificate and names no authority, TLS 1.3 and 1.2 work, expired certificates pass TLS (the database must decide), RSA keys and chains are refused | A: approve with the own trust manager as a condition (agent name only, never decides identity, reviewed as security code). B: an own device authority. C: signed requests. **Recommendation A.** Cryptographic parameters (P-256, SHA-256) need the PO's confirmation; ARCH marks P-256 `ASSUMPTION`. `docs/implementation/ENROLLMENT_AND_AGENT_READINESS.md` §2 | Before M4-1 (agent routes) | **Decided** by the Product Owner on 2026-12-25 (§1.23): `CONDITIONALLY APPROVED` with nine conditions |
| D-157 | Approve ADR-007 (HTTPS polling: heartbeat 60 s ±10 %, offline after 180 s, backoff 5 s to 2 min, `policyChanged` and tasks in the heartbeat answer) | A: approve. B: long polling now. **Recommendation A**; long polling can reuse the same request later. No WebSocket, gRPC or broker | Before M4-3 (heartbeat) | **Decided** on 2026-12-26 (§1.27): `APPROVED`, option B (polling every 30 s) |
| D-158 | Approve the agent part of ADR-009 (D-86 covers console TLS only): one port, two TLS names, `strictSni`, route checks the kind of sign-in. The trial confirmed 400 for a TLS name and Host that differ, no client-certificate request on the console name, TLS 1.1 refused | A: one port, two names. B: two ports. **Recommendation A**. Production certificates stay with D-35. **Analysis 2026-12-26:** two certificates on the agent name (server certificate: local test authority until D-35; device: self-signed P-256 under the D-156 trust manager); B (two ports) would leave 443 and is often blocked outbound in schools; the agent name on a network ends the D-120 exception. `docs/implementation/M4_1_DECISION_REQUESTS.md` §8, answer sheet §12 | Before M4-1 | **Decided** on 2026-12-26 (§1.24): `APPROVED` (A) |
| D-159 | Rate limits of the enrollment endpoint (`POST /agent/v1/enroll`, FR-DEV-002), left open by D-155 | Per address and per token, in memory (ADR-014); values to be measured with the endpoint. Not needed for M4-0: no enrollment endpoint exists. **Analysis 2026-12-26:** NFR-SEC-005 already names starting values (enrollment: 10 failures per address in 15 minutes; console: 300 requests per user per minute; 429 with waiting time) and the architecture has no proxy, so only the direct address counts. Recommendation: confirm these values, in memory, for the endpoint and (general console limit) for the token routes; no request limiter exists in the server yet. `docs/implementation/M4_1_DECISION_REQUESTS.md` §2 | Before the enrollment endpoint | **Decided** on 2026-12-26 (§1.24): `APPROVED` |
| D-160 | Audit of repeated attempts with a token after its end (the same token and key after 24 hours; FR-DEV-002/4 covers only the 24 hours), left open by D-155 | Proposal: the same neutral 401 as every refusal, recorded as `enrollment.refused` with reason `expired`, once per attempt. **Analysis 2026-12-26:** FR-DEV-002/3 already requires every refusal to be recorded; recommended: in the token's organization while its row exists (30 days after the end), otherwise in the platform log; single records up to the FR-AUD-004 limits, then 15-minute summaries; never the token, hash or key. `docs/implementation/M4_1_DECISION_REQUESTS.md` §3 | Before the enrollment endpoint | **Decided** on 2026-12-26 (§1.24): `APPROVED` |
| D-161 | `agentAddress` in the answer of `POST /api/v1/enrollment-tokens` (SRS §6.3). M4-0 does not return it: no agent address exists (D-158 open), and naming one would suggest that enrollment works | A: add it once the agent address is configured (with D-158). B: drop it from the SRS. **Recommendation A** — one deployment setting (the agent TLS name), not token or organization data; not needed by the endpoint, needed at the latest for M4-2 installation. `docs/implementation/M4_1_DECISION_REQUESTS.md` §4 | With D-158 | **Decided** on 2026-12-26 (§1.28): `APPROVED` (A) |
| D-110 (rest) | Redemption (`POST /agent/v1/enroll`), device registration and credential issuance, which D-155 leaves closed ("D-110 stays for these"). Agent authentication of the other agent routes is **not** part of it (D-157) | A: authorize server-side redemption, pending device and credential under the nine conditions of D-156, after D-158. B: insecure-test build only. C: wait for the Go agent ADRs. **Recommendation A.** Dependency map (hard blockers for M4-1: D-110, D-158, D-159, D-160, PA-11): `docs/implementation/M4_1_DECISION_REQUESTS.md` §1, §5 | Before M4-1 | **Decided** on 2026-12-26 (§1.24): `APPROVED` (A) |

**Open points of the change specification (E-5).** They were in `SRS.md` §11.3 only; this list is valid for all decisions, so they are here too. Answered points keep their row.

| ID | Question | Answer or proposal | Latest point | Status |
|---|---|---|---|---|
| K-6 | One organization uses up its part of the reserve | Proposal: common part of the platform for its sign-ins; changes refused | Before F3 is built | `OPEN` |
| K-7 | Attack that starts no waiting time | D-74: counted in the summary of the window | M1 | Answered with conditions (D-74) |
| K-8 | Limit for combined starts and summaries | D-74: at most 96 summaries per log and day | M1 | Answered with conditions (D-74) |
| K-9 | A signed-in user fills the log with refusals | Proposal: combine equal refusals | Before the slice | `OPEN` |
| K-10 | Limit of the table for counting and behavior at the limit | Behavior: D-76. Value: D-68 | Behavior M1; value before the pilot | Behavior answered with conditions (D-76); value `OPEN` |
| K-11 | Storage and retention of the hourly records | D-70 | M1 | Answered with conditions (D-70) |
| K-18 | May an owner start to read the audit log in the storage state? | Proposal: reading record uses the last part | Before F3 is built | `OPEN` |
| K-19 | Retention and freeing storage need a place for their own record | Proposal: small own place | Before F3 is built | `OPEN` |
| K-20 | "Time range" of a reading record | Entered: clock hour; confirm | Before reading is built | `OPEN` |
| K-21 | Unexpected storage failure after a correct password gives 503, a wrong password 401 | D-77: same 503 for both (FR-IAM-001/8) | Before M1 part 8 | Answered with conditions (D-77) |
| K-22 | Remaining gap of D-77: above the limits, a wrong password writes no audit record, so one request can still show a correct password before the storage state begins | **Decided: variant 3 (D-132, 2026-12-25).** Variants: `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §2 | Before M1 part 8 | `DECIDED` (D-132) |
| K-23 | D-77 extends D-52 version 2, which is not final; D-36 and version 1 name only overload | Decide together with D-52 version 2. Classification and proposals: `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §3 | Before D-52 version 2 is final | `OPEN` |
| K-24 | "Present part cannot accept a record → S" (D-72) and Z of FR-AUD-004/12 name the same state differently | Entered: storage state at once, level Z while nothing can be stored | Before M1 part 7 | `OPEN` |

## 3. What the approvals do not contain

- **D-08** approves no single decision record.
- **D-02** covers the 44 corrections. It does not cover the 29 findings without a text (SRS §11).
- **D-32** fixes no final version.
- **Nothing** permits code, dependencies, a database schema, or a migration yet. D-10 (second answer, §1.6) permits M1 parts 1 to 5 only after the ADR approval gate is closed. Six records are `APPROVED WITH CONDITIONS` (D-82 to D-87) and none is final; D-88 is **not** the final approval of the ADR-005 core (D-98); the core needs its own approval before M1 part 3. Building needs a separate authorization. Earlier text: "Nothing permits code, dependencies, a database schema, or the start of Phase 04."

## 4. History

The first version of this list contained D-01 to D-19 with older recommendations. D-20 to D-34 came from `docs/requirements/PHASE_02_PRODUCT_OWNER_DECISIONS.md`. D-35 to D-60 were added on 2026-12-24. The sentence about the 90 days stood in the row of D-42 before the Product Owner had confirmed it; it was moved to D-51. D-60 was `OPEN` in §2 until the Product Owner answered it; D-61 to D-66 were added with the same answer. The answers to K-1 to K-5 and the open questions D-67 and D-68 followed later on the same day, then the answers to K-12 to K-17 and the open question D-69. Version 1 of D-52 stays unchanged in §1.2. Still on 2026-12-24, the answers to F-1 to F-7 of the final gate report followed as D-70 to D-76 (§1.4), and the open points K-6 to K-11 and K-18 to K-21 were added to §2 (E-5). Then the second answer followed (§1.5): D-75 version 2, D-77 for K-21, and the conditions of D-70, D-72, D-73, D-76; K-22 and K-23 were added to §2. On 2026-12-25, the eleventh answer (§1.13) added D-117 to D-124 for the closure of M1 part 3; D-33, D-72, D-80, D-98 and D-116 were not rewritten, the new rows state what changes.

On 2026-12-26 the M4-1 answer, which two sessions had entered twice (§1.24 and §1.25, differing only on PA-11), was joined into one canonical §1.24; §1.25 now holds the Product Owner's answer on PA-11, D-162 (suspended organization), D-163 (no audit record for a repeat) and D-164 (server-side acceptance of M4-1). The classroom answer (education first) was entered on another branch as D-162 to D-165 and renumbered to D-165 to D-168 (§1.26) when it was merged into `main`. The Windows agent answer (W1 to W6) decided D-28 and D-157 and added D-169 to D-172 (§1.27). W7, W8 and W11 added D-173 and D-174 and decided D-161 (§1.28). W12 added D-175 (§1.29): the end-to-end check runs on the Product Owner's own Windows computer, after DK-A. W9, W10 and W13 added D-176 (room enrollment code, an exception to D-155), D-177 (MSI, signing) and D-178 (no agent self-update in C-5) (§1.30). The LAN test answer added D-179 (agent network port, D-81 changed for it only) and D-180 (database in the existing 5432 cluster) (§1.31). The authorization answer added D-185 to D-188 (§1.33; SRS §5 changed, custom roles moved from RELEASE 2). The organization structure answer added D-189 to D-192 (§1.34).

### 1.55 Answer of 2026-12-27: a user's activity for delegated administrators (map 4.10)

Asked on 2026-12-27 when the Product Owner sent map section 4: the Activity tab of a user reads the audit log, which
D-186 keeps for the whole organization and `audit.read`, so a limited administrator could not see it. Answer "A".

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-242 | Who sees the activity of a user (map 4.10)? | **Whoever may manage the user** (D-187): a holder of `user.manage` sees the audit records whose actor is a user it manages, also without `audit.read` and with a limited scope; a holder of `audit.read` with the whole organization keeps the full audit log | Only records with that user as actor; read-only, newest first, pages of at most 50; reading is recorded like any audit reading (once per reader and hour); a user outside the reader's reach answers 404; details of the records are not shown | `APPROVED` |

### 1.56 Answer of 2026-12-27: online payment of invoices (map 17.7)

Asked on 2026-12-27 when the Product Owner asked to build the payment integration of map 17.7: which provider and
what is paid. Answers "Both Payme and Click" and "Issued invoices only (Recommended)". D-245 replaces "No online
payment" of D-221; the recorded payment of D-221 stays for bank transfers and cash.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-245 | How is an invoice paid online (map 17.7)? | **With Payme Business or CLICK, for issued invoices only**: the Platform Operator still issues the invoice (plan, periods, amount, D-221); the owner (`organization.manage`, whole organization) presses "Pay with Payme" or "Pay with Click" on an open invoice and goes to the provider's page; card details stay with the provider. The provider calls the server (Payme Merchant API at `POST /payment/payme`, CLICK SHOP-API at `POST /payment/click/prepare` and `/complete`); when it confirms, the invoice is paid with method `payme` or `click` and the provider's transaction as reference, and its plan applies exactly like a recorded payment. | The invoice is found by its number; the amount must be the invoice's exactly. One waiting or done transaction per invoice; repeated calls get the first answer; a Payme transaction not performed in 12 hours is cancelled (reason 4); a performed payment is not cancelled online (refunds through the operator). Each provider is offered only when its settings are present (`classguard.payment.payme.merchant-id`, `...key-file`, optional `...login`, `...checkout-url`; `classguard.payment.click.service-id`, `...merchant-id`, `...secret-key-file`; optional `classguard.payment.return-url`); a partly set provider refuses the start. The provider transactions are a platform table (change file 0059). The payment is audited as a system action in the organization and is in the subscription history. The CLICK field formats follow CLICK's published integration module, not a confirmed specification: check with CLICK's test environment before going live. | `APPROVED` (PO, 2026-12-27) |

### 1.57 Answer of 2026-12-27: the operator setup command for production

Asked on 2026-12-27 when the Product Owner asked for a command that makes Platform Operator accounts in production:
a setup link (D-64) or a one-time password, as for users since the decision of 2026-12-26. Answer "One-time password
(Recommended)". D-246 changes the means of D-64 (a link becomes a one-time password) and keeps its conditions. It
answers questions 1 to 4 of `docs/implementation/B7_OPERATOR_BOOTSTRAP_PROPOSAL.md` in that form.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-246 | How is a Platform Operator account made in production (FR-IAM-008, B-7)? | **By the operator setup command with a one-time password**: the server administrator runs `classguard-operator-setup --action=create --email=… --name=…` on the server (own jar `classguard-operator-setup.jar`, own database account `classguard_operator_setup`, no network route). It makes an active account and prints a one-time password once (stored only as a hash). At the first sign-in the operator registers the authenticator and must set an own password before anything else (`password_change_required`, the same as users). `--action=reissue` prints a new one-time password for an account that has not yet set its own one; its sessions and known browsers end and an unfinished second factor and recovery codes are removed | D-64 kept: an account with an own password is never changed or taken over, also by the database (restrictive row rules of change file 0060 for the command's account); every use, refused ones included, is a platform record (`operator.created`, `operator.password_reissued`, `operator.setup_refused`); the operator's first own password is `operator.password_set`; no password is ever logged or recorded; the normal command refuses a test database; the insecure-test build has its own command for test databases only | `APPROVED` (PO, 2026-12-27) |

### Access recovery by the Platform Operator (map 1.11, FR-IAM-006)

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-247 | How does an owner regain access when no other owner can help (FR-IAM-006 steps 2 to 6)? D-232 took links out of the console, but the SRS named a recovery link | **A one-time code instead of a link**: the operator checks the identity through the organization's recovery contact, names the active owner by e-mail, what was lost (password, factor, both) and how the contact was reached; the server shows a one-time code once (stored as an Argon2id hash). Waiting time 24 hours, 72 for an only owner or both lost; every user of the organization is told (console and e-mail) and any owner may stop it. When the time has passed: a lost password (or both) gets the code as its one-time password, for both the factor is removed too; a lost factor accepts the code once at the second step after the correct password (7 days), then a new factor is registered | The waiting time starts again while the organization is suspended and after more than 1 hour without the job (the job checks every minute); a contact changed by an owner is used only after 7 days; the owner edits the contact on the organization settings page; every step is recorded. D-24 (an attacker with an owner account stops every recovery) stays `OPEN`; operator recovery stays `DEFERRED` (D-57) | `APPROVED` (PO, 2026-12-27) |

### Device tags (map 5.16)

The PO answered on 2026-12-27 ("yes, build both with your defaults") to the proposal in the map section 5 check.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-248 | How do device tags work (map 5.16)? | **Free labels on a computer, set by whoever holds `device.manage`**, within its scope (D-186): at most 10 tags per computer, each 1 to 30 characters (letters, digits, space, `-`, `_`, `.`), the same tag twice on one computer is refused regardless of capital letters. Tags are a filter of the Devices page (`tag`, exact match regardless of capital letters) and of its CSV export, a column of the Devices report (15.1), and the organization's tags in reach are listed for the filter (`GET /api/v1/device-tags`, `device.read`) | A tag gives no access and no rules (access stays roles and scopes, rules stay groups, rooms and branches); a change needs the device's revision, is a history entry and the audit record `device.tags_changed`; no "V". Reports keep their period as the only filter: a tag filter per report is not built | `APPROVED` (PO, 2026-12-27) |

### Key change of the rules signing key (map 7.17)

The PO asked on 2026-12-27 ("7.17 kalit almashtirishni qil"). The way below is the builder's default; the PO has not chosen between ways yet.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-249 | How is the rules signing key changed without computers refusing their rules (map 7.17)? | **Announce first, switch when every computer knows the key**: the server administrator sets the next key beside the current one (`classguard.rules.signing-next-key-file`, PEM PKCS#8 Ed25519, refused without the current key or with the same key id). The current key goes on signing; every rules document also carries `nextKey {keyId, publicKey}`, so it is part of the checksum and every agent fetches it once and keeps it (`rules-key-next.pem`). Each agent names the keys it trusts with every rules request (header `ClassGuard-Rules-Keys`); the server keeps the last list per device (change file 0066) and the Operations page shows, for computers seen in the last 7 days, how many trust the next key and how many active computers name no keys. When all do, the administrator makes the next key the current one and removes the old one; an agent switches on the first document signed by the next key and then forgets the old key | A key is taken only from a document signed by a key the agent already trusts; the announced id must match the public key; the agent never trusts more than two keys; the list per device holds only public key ids and is rewritten only when it changes or after an hour; the switch itself stays a manual server setting (no automatic switch, no new private key made by the server); a computer that was off during the whole change needs the key installed again, as today | `PROPOSED` (built, PO acceptance open) |

### Dashboard by branch or room (map 20.2)

The PO asked on 2026-12-27 ("20.2 ni qil"). The way below is the builder's default; the PO has not chosen between ways yet.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-250 | How does the dashboard show one branch or room, and where do its numbers lead (map 20.2)? | **A branch or room in the address of the dashboard** (`?branchId=` or `?roomId=`, a room wins over its branch, as on the monitoring page): the device widgets, compliance and the computers following rule sets count only computers in rooms of that place; the CSV of a widget uses the same place and its record names it (`branch_id`, `room_id`). **Numbers are links** to the list they count with the same place: computers by state, connection and system to the device list (which now also filters by `branchId`), alerts to the alerts page, unwanted software to its page, compliance and its branch bars to the compliance page of that branch | A computer without a room belongs to no branch; departments and groups cross branches, so they show 0 for a place; rule sets, assignments, timetable totals and the daily history stay those of the whole organization (the page says so); a limited reader still counts only what it reaches, also when it names another place; the place picker is shown with `device.read` | `PROPOSED` (built, PO acceptance open) |

### Agent log from the console (map 6.14)

The PO asked on 2026-12-27 to go on with the next section; the way below is the builder's default.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-251 | How does an administrator read a computer's agent log (map 6.14)? | **One more read-only command of the fixed catalog (D-201)**: `agent_log` returns the last 15 000 characters of `agent.log`, starting with the end of `agent.log.1` when the current file is shorter, cut at a whole line. It is sent and shown like the other commands (device page, `device.manage`, output as plain text, kept with the task) | No new task kind and no change file; the agent reads only these two files of its data directory; the server removes control characters and keeps at most 16 000 characters, as for every command; `launcher.log` is not included; the log holds no passwords or keys (NFR-OBS-001) | `PROPOSED` (built, PO acceptance open) |

### Linux agent: rules and package (map 6.1, 6.4)

The PO's agent list of 2026-12-27 asks for the server's rules to be applied on Linux; the way below is the builder's default.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-253 | How does the Linux agent apply website rules (map 6.1, changes D-240's "Linux reports not supported" for website rules)? | **The browsers' managed policy files, the same values as on Windows (D-172):** Chrome, Chromium and Edge read every JSON file in `/etc/opt/chrome`, `/etc/chromium`, `/etc/chromium-browser` and `/etc/opt/edge` `…/policies/managed/`, so the agent owns `classguard.json` there and removes it when no rule set is active. Firefox reads one `/etc/firefox/policies/policies.json`: the agent changes only `WebsiteFilter` and `DisablePrivateBrowsing`, keeps every other key, and leaves a file that is not valid JSON alone (reported as rules not applied). Firefox's own DNS over HTTPS is turned off and locked while a rule set is active (on Windows too), so that it cannot pass by the DNS filter (map 8.13). Firefox is stopped after its policies change; while a rule set is active the other browsers (Opera, Brave, Vivaldi, Yandex, …) are stopped. **Device settings (D-240) on Linux too:** the firewall is turned on with `ufw --force enable`, or `systemctl enable --now firewalld` where there is no ufw; the screen-lock time is GNOME's `idle-delay` with the lock on, written to the dconf system database `local` and locked so the user cannot change it (the standard `/etc/dconf/profile/user` is created when missing, a profile without `system-db:local` is refused). The original is kept and put back as on Windows; the firewall is refused while ssh, xrdp, VNC, AnyDesk, TeamViewer or RustDesk runs | Files are root-owned, mode 0644, written atomically; Chromium counts as managed on Linux (not stopped as on Windows); Firefox from Flatpak and browsers in a user's home directory are not covered; a computer without ufw or firewalld, or without dconf (KDE, XFCE), reports the setting as not supported; checked in an Ubuntu 24.04 VM (files written and removed), not yet in a running browser | `PROPOSED` (built, PO acceptance open) |
| D-254 | How is the agent installed on Linux (map 6.4)? | **A Debian package built per server, like the MSI (D-177):** `agent/packaging/linux/build-deb.sh` takes the server name, its certificate authority, the rules key and the update keys (built into the program), for amd64 or arm64. It installs `/opt/classguard` (program, `server-ca.pem`, `rules-key.pem`, `server`), the systemd unit `classguard-agent.service` (the launcher as root, `Restart=always`) and `/usr/sbin/classguard-enroll`. Enrollment with the room code (D-176): `CLASSGUARD_ROOM_CODE` during the installation, or `sudo classguard-enroll <code>` afterwards; the code goes to the agent on standard input, never on a command line. An upgrade keeps the device and its key and takes over a new rules key; removal runs `classguard-agent uninstall` (browser policies and service go); purge also removes `/var/lib/classguard` | Not signed (an apt repository with a signing key is later work); RPM (Fedora, openSUSE) not built; the console does not offer the .deb for download yet (only the MSI); `classguard-agent install`/`setup` without the package write their own unit to `/etc/systemd/system` | `PROPOSED` (built, PO acceptance open) |
| D-264 | How do schools get the Linux package (map 6.4)? | **Like the MSI (D-177), one ready installer per system:** the Platform Operator uploads the .deb built with `build-deb.sh` on the Agent releases page (card "Linux package"); it must start like a Debian package (`!<arch>` then `debian-binary`, else 409 `not_deb`) and replaces only the earlier Linux package. Users with `device.enroll` see it next to a new room code with the download and `sudo CLASSGUARD_ROOM_CODE=<code> apt install ./<file>`. API: `system` (`windows`, the default, or `linux`) on `POST /api/v1/agent-installers` and as `?system=` on `GET /api/v1/agent-installer` and `/file`; change file 0070 adds the column | amd64 only; the package is not signed (its SHA-256 is shown); old clients without `system` keep getting the Windows installer | `PROPOSED` (built, PO acceptance open) |
| D-267 | How is the agent protected against removal (map 6.15)? | **The PO chose on 2026-12-27: a one-time code from the console.** A holder of `device.manage` with a recent verification creates it on the device page (`POST /api/v1/devices/{id}/removal-code`): 12 characters A-Z and 2-7 shown once as XXXX-XXXX-XXXX, open for 24 hours, a new one replaces the old, stored only as SHA-256 of `<device id>:<code>` (change file 0073); cancelling is possible; both are audited and in the device history. While it is open every heartbeat answer carries a permit signed with the rules key (purpose `removal-permit`, device id, hash, expiry); the agent keeps it in its data directory and checks it, the code and the expiry itself, so removal also works offline once the permit arrived. An enrolled computer is removed only with the code: Windows `msiexec /x <msi> /qn REMOVALCODE=<code>` (a refused removal is rolled back; the Uninstall button of Windows settings is hidden because it cannot ask for the code), Linux `sudo CLASSGUARD_REMOVAL_CODE=<code> apt remove classguard-agent` (prerm fails without it) | Protects against removal through the package only: an administrator of the computer can still stop or delete the service by force, as with any agent; no code without a rules signing key (409 `rules_key_missing`); a computer that never got the permit cannot be removed with the code (it must be online once after the code was created); the MSI change is not yet built with wixl and not run on Windows | `APPROVED` (way: PO 2026-12-27; built, acceptance open) |

### Signed device tasks (map 11)

The PO's list "Kompyuterlarni boshqarish imkoniyatlari" of 2026-12-27 (item 9) asks for a signing and checking of
remote tasks; the way below is the builder's default.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-256 | How are remote tasks signed and checked (map 11, open point of D-200)? | **With the rules signing key (C-4, D-178, D-249):** each task the server delivers carries a document (purpose `device-task`, format 1, task id, device id, kind, command, issue and expiry time), its exact bytes in base64, the Ed25519 signature and the key id. The agent checks it with the rules keys of its installation, the next key of a key change included, and runs only the signed kind and command, only when the document names its own device and the task id it was given. An unsigned, changed, foreign or more than 24 hours expired task is refused and reported as failed with the reason. Without a signing key the server delivers tasks unsigned, and the device page warns that computers refuse them | No new key and no change file; the purpose field keeps a task document from being taken for rules and the other way round; replay is stopped by the agent's task journal (24 hours) and the expiry check after it; agents older than this version ignore the signature | `PROPOSED` (built, PO acceptance open) |

### The server's TLS certificate while running (map 13.14)

The PO's list of unfinished modules of 2026-12-27 (Audit & Security) asks for the TLS certificate to be reloaded
while the server runs; the way below is the builder's default.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-255 | How does a new TLS certificate of the server take effect (map 13.14)? | **The server checks its certificate and key files every minute and loads a changed pair without a restart:** the console name through its Spring SSL bundle, the agent name (D-158, D-179) through Tomcat's reload on every connector that has it. The Operations page shows per name the end of validity (warning under 30 days, red under 7), when it was loaded and the reason of a refused change | A changed pair is used only after the checks: the key file passes the secret-file rules, both files are PEM, the key belongs to the first certificate, the certificate is valid now and, for the agent name, names it. A refused pair is logged once with its reason code, never with content, and the earlier certificate keeps serving. Open connections keep their session. The bundle now carries TLS 1.3 and 1.2 itself (with a named bundle Spring Boot ignored `server.ssl.enabled-protocols`; Tomcat's default had the same two) | `PROPOSED` (built, PO acceptance open) |

### DNS filtering and block statistics (map 8.13 to 8.15)

The PO's list "Saytlarni bloklash va internet nazorati" of 2026-12-27 (items 8 and 10) asks for filtering at DNS
level and for blocking statistics that respect privacy ("all blocked URLs need not be collected; aggregate statistics
are possible"). On 2026-12-27 the PO chose "DNS filter + counts" and "free open lists" for categories.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-261 | How is DNS filtering done (map 8.13)? | **A DNS filter in the agent, next to the browser policies (D-172 stays).** While the organization's switch "DNS filter" is on (Website rules page, `policy.manage` for the whole organization; the signed rules carry `dnsFilter: true`), the agent answers DNS on 127.0.0.1 (and ::1 on Windows) and points the computer's DNS at itself: the filter first, then the computer's own servers. It answers "no such domain" for the domains of the active rule set in `block` mode and their subdomains, and passes everything else to the computer's own servers. Windows: netsh per connected adapter, and whether the adapter had servers by hand or from DHCP is kept. Linux: `/etc/resolv.conf` becomes a link to the agent's file | The original settings are kept on disk before the first change and put back when the switch goes off, when the agent stops, at the next start after a crash, and on uninstall. A stopped filter makes the computer fall through to its own servers after a timeout, so the internet keeps working. Pages (host and path) and "allow only" rule sets stay with the browser policies (DNS sees only names). Firefox's own DNS over HTTPS is turned off and locked while a rule set is active (12e367c). Not tested on a real Windows computer (D-175). The DNS port taken by another program leaves the computer's DNS alone, logged once an hour | `PROPOSED` (built, PO acceptance open) |
| D-262 | What blocking statistics are kept (map 8.14, 8.15; widens D-210)? | **Only counts:** the agent's DNS filter counts blocked lookups per rule set and day of the computer's clock (the same name again within a minute counts once) and sends the totals of the last 14 days every 15 minutes (`PUT /agent/v1/web-blocks`). The server keeps the larger of the stored and the sent value per device, rule set and day, for 180 days. The console shows totals per day, rule set and room for 7, 30 or 90 days | No domain, address, time of day or account is kept on the computer's disk, sent or stored; the names seen within the last minute live only in the agent's memory. A limited reader (D-186) counts only computers in rooms it reaches. The room is the one a computer is in now. Without the DNS filter nothing is counted (browsers report no blocks) | `PROPOSED` (built, PO acceptance open) |
| D-263 | Where do site categories come from and how are they blocked (map 8.6 to 8.10; answers WEB-04)? | **Free open lists (UT1, Université Toulouse Capitole, CC BY-SA 4.0), blocked by the agent's DNS filter (D-261).** A fixed catalog of 17 categories (adult, gambling, games, social networks, chat, dating, audio and video, shopping, advertising, malware, phishing, cryptomining, VPN and proxies, anonymizers, pirated software, drugs, violence). The Platform Operator (`release.manage`) uploads each category's UT1 `domains` file or `.tar.gz`; the server keeps only the first 8 bytes of the SHA-256 of each domain, sorted, at most 10 million per category. A "block" rule set names categories; the signed rules name each list's SHA-256, the agent downloads it (`GET /agent/v1/site-categories/{id}`), checks it and blocks a name when it or a parent domain is in the list | Categories need the DNS filter on; browsers get no category lists (too long for policies). "Allow only" sets cannot carry categories. A category without a loaded list blocks nothing. The attribution is shown next to the lists. The lists are updated only when the operator uploads a newer file (no automatic download from the internet) | `PROPOSED` (built, PO acceptance open) |

### Program rules (map 9.2 to 9.4)

The PO answered on 2026-12-27 (list "Kompyuterlarni boshqarish imkoniyatlari", item 3): "block list + allow-only mode",
which changes D-168 for application blocking.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-257 | How are programs blocked or allowed (map 9.2 to 9.4; changes D-168)? | **Program rules inside website rule sets:** each rule set gets a program mode (`off`, `block`, `allow_only`) and up to 200 entries, each a program file name (`steam.exe`) or a folder (`C:\Games\`, `/opt/games/`). They are published with the set's versions and travel in the signed rules document (`appMode`, `apps` of the set, only when the mode is not `off`), so they follow organization, branch, room and lesson timetables like the website rules. Every 2 seconds the agent closes programs in a signed-in user's session that the active set forbids: `block` closes listed programs; `allow_only` closes every program that is not listed, except programs in the Windows folder, ClassGuard itself and a few fixed system folders (Windows Defender, touch keyboard, Edge WebView). Services and system processes are never touched. A set may now hold only program rules; a set with sites "allow only" still needs a site | Linux supports `block` only (`allow_only` is logged as not supported); the agent writes each closed program to its log (readable with the `agent_log` command), and no list of used programs goes to the server (privacy); change file 0069; not run on a real Windows computer yet | `PROPOSED` (PO chose the approach 2026-12-27; built, acceptance open) |
| D-258 | How are programs installed and removed from the console (map 9.7 to 9.12; changes D-18 for software deployment)? | **Signed install and uninstall tasks:** an IT administrator (`device.manage`, fresh verification) uploads an .msi or .exe installer (at most 128 MiB, 512 KiB parts); the server checks it starts like a Windows Installer file or a Windows program and records its SHA-256. A deployment to a computer, room, branch or the whole organization creates one D-256 signed task per active computer (at most 2000), living 7 days. The signed install task names the package with size and SHA-256 and one fixed switch set (msi: `msiexec /i /qn /norestart`; nsis `/S`; inno `/VERYSILENT /SUPPRESSMSGBOXES /NORESTART`; quiet `/quiet /norestart`); the agent downloads the file only while its task is open, refuses any other size or hash, and treats exit codes 0 (and for msi 1641, 3010) as success. Uninstall names a program as the Windows list of installed programs shows it; the agent removes it with `msiexec /x {product}` or its `QuietUninstallString` and refuses a program with only an interactive removal. No free command line anywhere | Windows only (Linux reports not supported); suspected copies and inactive computers are skipped; at most 4 downloads at a time (503 with Retry-After); audit `software.package_ready`, `device.task_created`; change file 0071; not run on a real Windows computer yet | `PROPOSED` (PO chose "build now" 2026-12-27; built, acceptance open) |
| D-269 | How are files sent to computers (map 11.10, item 8 of the device control list; changes D-203)? | **Server → computer only, through signed file tasks:** an IT administrator (`device.manage`, fresh verification to start an upload) uploads a file of at most 128 MiB; its name must be a plain file name (no folder, none of `\ / : * ? " < > \|`, no leading or trailing dot, no reserved Windows name such as CON). A deployment of kind `file` to a computer, room, branch or the organization creates one D-256 signed task per active computer, living 7 days, naming the file with size and SHA-256. The agent downloads it only while the task is open, refuses any other size or hash, and writes it into the fixed ClassGuard folder: `%PUBLIC%\Documents\ClassGuard` on Windows (every user of the computer can open it), `/srv/classguard/files` on Linux; a file of the same name is replaced. The agent never runs a received file, and nothing goes from the computer to the server | Files are stored as software packages of type `file` (change file 0075) and share upload, archive, download limits and status lists with D-258; no deletion of files on computers yet; not run on a real Windows computer yet | `PROPOSED` (PO chose "server → computer only" 2026-12-27; built, acceptance open) |
| D-270 | How is the screen of a computer shown remotely (map 11.7, 11.8; items 5 to 7 of the device control list; changes D-166 and D-202 for screen content)? | **Only with consent, view only:** a user with `device.manage` and a fresh verification asks for a session of one active computer; a D-256 signed task of kind `screen` names the session and the viewer. The agent service starts a helper in the signed-in user's session, which asks with the viewer's name (No is the default; no answer within 60 seconds counts as no answer). After yes a banner with the viewer's name and a stop button stays on top while the helper sends about one JPEG picture a second (at most 1280 pixels wide). The server keeps only the latest picture in memory and never stores or logs it; only the user who asked can see it. A request expires after 3 minutes without an answer; a session ends after 60 minutes, 60 seconds without the viewer, 45 seconds without a picture, by the viewer, or by the person at the computer. One open session per computer. Audit: `screen.session_requested`, `_accepted`, `_refused`, `_ended` (with reason and length) | Windows only (other systems answer not supported); nobody signed in counts as no answer; the pictures live in one server process (a second server instance would not see them); control of mouse and keyboard is not built; change file 0076; not run on a real Windows computer yet | `PROPOSED` (PO chose "only with consent" 2026-12-27; built, acceptance open) |
| D-272 | How does an IT person control a computer remotely (map 11.9; items 6 and 7 of the device control list)? | **Only inside a screen session with consent (D-270), and only when asked for:** the request has a "control" choice; it is part of the D-256 signed screen task, and the question and the banner on the computer name it. The viewer's inputs are a fixed set, checked by the server, the agent and the helper alike: left and right clicks and double clicks at a share of the picture, scrolling, typed text up to 200 characters without control characters, and 26 keys and combinations (no Windows key, no Ctrl+Alt+Del, no function keys but F4 with Alt and F5). They wait in server memory (at most 200) until the agent fetches them (long poll of 10 seconds) and the helper plays them with SendInput at the signed-in user's rights, so Windows keeps them away from elevated windows and the UAC prompt. Nothing typed is stored or audited: the session and its end record keep only the number of inputs | Change file 0078; Windows only; one server process (as D-270); no file copy, clipboard sharing or drawing on the screen; not run on a real Windows computer yet | `PROPOSED` (built 2026-12-27 on the PO's "only with consent"; acceptance open) |
| D-271 | Disk SMART and battery health (map 10.9; changes "not now" of D-207)? | **Now, from what the computer's system reports:** the agent reads about once an hour each physical disk's own verdict (Linux: `smartctl`, when smartmontools is installed; Windows: the storage health status and reliability counters), temperature, wear and power-on hours, and the battery's charge, full capacity against design capacity and cycles; the reading travels with the next metrics sample and replaces the stored one (change file 0077). New problems and alert kinds: `disk_health` (critical when a disk reports failing; warning when it warns, has used 90 % of its rated life or is at 70 °C or more) and `battery_worn` (warning below 50 % of the design capacity). The device page shows the disks and the battery | Nothing is installed: without smartmontools a Linux computer reports no disks. A reading older than 3 days raises nothing. No serial numbers are sent. Not run on a real computer yet (D-175) | `PROPOSED` (built, PO acceptance open; PO chose "build both" on 2026-12-27) |

### Go and container image scans (map 21.9, 21.10)

The PO asked on 2026-12-27 for Go vulnerability scanning and container image scanning in CI; the way below is the
builder's default.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-265 | How are the Go programs and the container images checked for known vulnerabilities (map 21.9, 21.10)? | **`govulncheck` v1.1.4 for every Go module in the CI Go job (`scripts/govulncheck.sh`), the agent also as built for Windows; Trivy 0.76.2 (pinned by digest) in `scripts/check.sh --scans` for the images in the compose files.** A reachable Go finding, or a HIGH or CRITICAL image finding that has a fix, fails CI. Go is pinned to 1.26.12 with a `toolchain` line in each go.mod: with 1.26.0 the agent and qa reached 30 standard-library vulnerabilities and backup 1 | Each scanner has a self-test that must find a planted weakness (x/text v0.3.5, alpine 3.12.0). Accepted image findings are listed one by one with the file they are in (`.trivyignore.yaml`), never by package or severity: today the 30 Go standard-library findings of `usr/local/bin/gosu` in the postgres image, which only switches the user at container start and parses no input; the image's Debian packages have none. Also added: the checked TOTP test value of `accessRecovery.test.tsx` to `.gitleaksignore` (the secret scan failed on it) | `PROPOSED` (built, PO acceptance open; the gosu exception needs the PO's eye) |

### Server log in the console (map 18.9)

The PO asked on 2026-12-27 for a console log viewer; the way below is the builder's default.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-266 | How does the Platform Operator read the server log in the console (map 18.9)? | **The server keeps its newest 5 000 log lines in memory and `GET /api/v1/operations/log` (service.view) returns them newest first; the Server log page (from Operations) filters by lowest level, text and request number, pages back, follows every 5 seconds and downloads the shown lines as JSON lines** | Each kept line is formatted by the same filter of permitted fields as the host log (NFR-OBS-001): nothing appears that the host log would not have; a line is cut at 16 000 characters. Memory only: empty after a restart, each server of several shows its own; older lines stay in the host log (journal). Reading is not recorded in the audit log, like the other operations views | `PROPOSED` (built, PO acceptance open) |

### Server-wide settings (map 18.1)

The PO asked on 2026-12-27 for the server-wide settings page without naming the settings; the choice below is the builder's default.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-268 | Which server-wide settings can the Platform Operator change in the console (map 18.1)? | **Three, kept in `app.service_setting` (change file 0074) and changed on the Server settings page (`GET` with service.view, `PUT /api/v1/operations/settings` with org.manage):** (1) the support contact (name, e-mail, phone, https link), shown on the sign-in page through the open `GET /api/v1/public-settings` and on every user's profile page; (2) an announcement (≤ 500 characters, information or warning, optional end) shown as a banner to every signed-in user of every organization; (3) the language given to an organization created from then on (uz, ru, en). The page also lists the startup settings of the settings file read only | Every change carries the revision read (409 `revision_conflict` when someone changed it meanwhile), is checked field by field (422 with the field) and recorded as `service.settings_changed` with the changed fields. Unlike maintenance mode the announcement blocks nothing. The settings file stays the only place for ports, TLS, database and secrets (they need a restart); secret files are shown only as set or not set, never their path. Each server reads the settings again within a few seconds of a change | `PROPOSED` (built, PO acceptance open) |

### Console screen reader check and wording (map 20.15, 20.16)

The PO asked on 2026-12-27 for the screen reader and translation work of the console; the way below is the builder's default.

| ID | Question | Decision | Conditions | Status |
|---|---|---|---|---|
| D-274 | How are the console's screen reader support and translations checked and fixed before people review them (map 20.15, 20.16)? | **Screen reader:** every page is titled after its top heading in the chosen language; after a page change focus goes to the new page's heading; on a phone the closed menu is out of reach (`inert`), the opened one takes focus and Escape returns it to the menu button. A Playwright check reads Chromium's own accessibility tree on 23 pages and the sign-in page in uz, ru and en. **Wording:** Uzbek writes o', g' and the tutuq belgisi with the ASCII apostrophe (the console's majority, 1 495 to 29, and what a keyboard types); user texts carry no developer words (seven texts rewritten: "heartbeat" became "contact with the server", decision numbers removed, and two texts that still said the server does not accept the first contact corrected); a glossary of 15 key terms is enforced by a test. A CSV review sheet (2 600+ texts with the pages that show them) is made for native reviewers | Not a run of a real screen reader: Orca is on the build machine but would take over the desktop, and schools use Windows; the NVDA steps for the PO are in `docs/product/CONSOLE_REVIEW.md`. The standard Latin letter is oʻ (U+02BB); the ASCII apostrophe is kept for typing and search, and the PO may choose otherwise. The glossary records the terms the dictionaries already used; a native reviewer may change them | `PROPOSED` (built, PO acceptance open) |
| D-273 | What does the computers list offer, compared with Guardo (map 5.17, 5.21)? | **The PO asked on 2026-12-27 to match Guardo's computers page and do better where possible; the builder's way:** the list shows the room with its branch, the account signed in at the last report (kept, greyed, while offline) and the computer's own IPv4 addresses, which the agent now reports with the inventory (adapters that are up, with a hardware address and not virtual: at most 8 with 4 addresses; name, MAC, IPv4; change file 0079), instead of Guardo's public address that is the same for every computer behind one router. The search finds the name, the signed-in account or the start of an IP address. The page shows how many computers (of the chosen branch or room) are online. With `device.manage` several active computers of the page can be selected and get lock, sign out, restart or shut down at once: one task per computer through the existing route, each audited, a refused verification stops the rest, the computers that refused are named | No bulk revoke or retire (they need a reason per computer and stay on the device page); no "active program" column: D-205 keeps process names out of telemetry, so it needs the PO's own decision; Wake-on-LAN and the attention screen lock follow as their own steps | `PROPOSED` |
