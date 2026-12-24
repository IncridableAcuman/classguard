# ClassGuard — Product Owner Decision Packet

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Status | **Answered on 2026-12-24.** 18 decisions approved; kept as background |
| Phase 04 | **Not ready, not started** |

This packet combines all earlier decision lists. Valid answers are in the decision register. The audit reports were not changed.

> **Answered on 2026-12-24.** Valid are the answers in `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Statuses and answers below were entered; all other text shows the state before the answer. The state of the conditions in §10 is now in `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` §8.

## 1. Summary

- **34 decisions** are open. **19** are needed before Phase 04; 15 can wait until the Windows port, the pilot, or later.
- The scope of the MVP and the basic structure can be approved. The present texts of requirements and architecture still contain known errors.
- The recommended technology is supported by its makers and fits together according to the sources. The most uncertain part, device sign-in with certificates, **worked inside Spring Boot** in a trial.
- Restoring a backup is **not** safe yet. This blocks the pilot, but not the development on the own computer.
- No recommendation is an approval. Evidence is sufficient for 13 decisions, partly sufficient for 12, and insufficient for 9.

**Smallest useful answer:** §9 contains a sentence that can be copied.

## 2. Decision lists compared

| Document | Decisions | State |
|---|---|---|
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | D-01 to D-19 | Older |
| `docs/requirements/PHASE_02_PRODUCT_OWNER_DECISIONS.md` | D-01 to D-34 | Newer |
| This packet | D-01 to D-34 | Newest |

No number is used for two different decisions, no number is missing, and all statuses are equal. These recommendations changed:

| ID | Older list | Now | Reason |
|---|---|---|---|
| D-02 | Approve the first correction proposal | Approve only the reviewed wording | The first wording opened security gaps |
| D-03 | Depends on experience | Java 21 and Spring Boot | The Product Owner named existing experience |
| D-05 | Name of the organization | **Unique** sign-in name | Names may be duplicated |
| D-06 | Continuous archiving | The same, with completeness check | Restore experiment |
| D-07 | Refuse and report the port | The same, but only system services count | A normal user could otherwise prevent the firewall |
| D-08 | Approve together | Approve together **after correction** | Known errors in the texts |
| D-10 | After D-01 to D-08 | After all decisions of groups 1 to 4 | New decisions D-20 to D-34 |
| D-28 | Windows 11 only | **Stays open**; not needed for Phase 04 | No customer data exists |
| D-32 | Exact versions, with Flyway | **Target versions**, with Liquibase | Complete set was not built; the Product Owner named Liquibase |

**One error was found:** the newer list lets D-02 depend on "D-20 to D-26." This includes D-24, although D-24 may wait until the pilot. Correct is: D-20 to D-23, D-25, and D-26.

## 3. All decisions

Every decision needs the Product Owner. "Evidence" says whether the facts are sufficient to decide now.

| ID | Group | Question | Recommendation | Depends on | Evidence | Status |
|---|---|---|---|---|---|---|
| D-01 | 1 | Is `MVP_DEFINITION.md` the valid scope of the MVP? | Approve, together with the answers to D-21, D-26, and D-27 | D-21; decide together with D-26 and D-27 | Yes | `APPROVED` |
| D-02 | 1 | May the reviewed corrections be entered in the requirements? | A, in the wording of `PHASE_02_CORRECTION_REVIEW.md` | D-05, D-06, D-07, D-20 to D-23, D-25, D-26 | Yes | `APPROVED` |
| D-03 | 2 | Which language does the server use? | A | — | Yes | `APPROVED` |
| D-04 | 2 | Which language does the agent use? | A | — | Partly | `APPROVED` |
| D-05 | 1 | How does the system find the account at sign-in? | A | — | Yes | `APPROVED` |
| D-06 | 3 | Which backup method is used? | A | D-22 | Partly | `APPROVED` |
| D-07 | 1 | What happens if turning on the firewall would block remote access? | A; only system services count | Windows test for the Windows part | Partly | `APPROVED` |
| D-08 | 3 | Are the other architecture decisions valid (ADR-001, ADR-003 to ADR-026)? | A | D-02, D-03, D-06 | Partly | `APPROVED` (direction only) |
| D-09 | 5 | Does macOS come after the pilot (ADR-027)? | Confirm | — | Yes | `DEFERRED` |
| D-10 | 4 | May Phase 04 start? | **Not now** | All of groups 1 to 4, and the conditions in §10 | No | `OPEN` |
| D-11 | 5 | Does the pilot run hosted on one server? | A | D-06, D-13 | Partly | `PROPOSED` |
| D-12 | 5 | Which launch model is used (OQ-003)? | Decide after the pilot | D-11 | No | `OPEN` |
| D-13 | 5 | What is the budget (OQ-018)? | State an upper limit | — | No | `OPEN` |
| D-14 | 5 | Which ownership models of devices are valid (OQ-032)? | Confirm | D-15 | Yes | `PROPOSED` |
| D-15 | 5 | Which rules apply to retention and privacy (OQ-015, OQ-027)? | Legal advice | Pilot country | No | `OPEN` |
| D-16 | 5 | Does a person outside the project review security? | Yes, before outside devices | D-13 | Yes | `OPEN` |
| D-17 | 5 | Which market comes first (OQ-002)? | Decide with pilot customers | — | No | `OPEN` |
| D-18 | 5 | Do software deployment and patching belong to the MVP (OQ-031, OQ-034)? | Release 2 | D-01 | Yes | `OPEN` |
| D-19 | 5 | Is there a deadline (OQ-033), and what is the role of Guardo (OQ-001)? | After the first slice | — | No | `OPEN` |
| D-20 | 1 | How far may the operator help to recover an owner account? | A | — | Partly | `APPROVED` |
| D-21 | 1 | Is password reset a new must-have (FR-IAM-009)? | Yes. If time is short, delay the status view for device users (FR-AGENT-011). | D-20 | Yes | `APPROVED` |
| D-22 | 1 | How much data may be lost if the server fails? | A for the pilot | — | Partly | `APPROVED` |
| D-23 | 1 | How are failed sign-ins limited? | A | — | Partly | `APPROVED` |
| D-24 | 5 | What happens if an attacker controls an owner account and stops each recovery? | A | D-20 | Partly | `OPEN` |
| D-25 | 1 | When does a release with a faulty agent version stop? | A | — | Partly | `APPROVED` |
| D-26 | 1 | May devices be shown as "being checked" for up to 8 minutes after a server failure? | Yes | Decide together with D-01 | Yes | `APPROVED` |
| D-27 | 1 | How deep shall copy detection, hourly correction of settings, and the load test with 1,000 devices go? | B | Decide together with D-01 | Partly | `APPROVED` |
| D-28 | 5 | What is the Windows milestone, and is Windows 10 included? | **Keep open** until pilot customers were asked. Working basis: Windows 11 only. | OQ-005; answers from pilot customers | No | `OPEN` |
| D-29 | 5 | Which availability is promised, and how does the operator learn of failures? | A | D-11 | No | `OPEN` |
| D-30 | 5 | Is the role Read-only Operator needed in the pilot? | Keep until pilot customers were asked | D-01 | No | `OPEN` |
| D-31 | 5 | What happens if the state after a restore cannot be proven? | A | D-06 | Yes | `PROPOSED` |
| D-32 | 2 | Which target versions are used? | A. The versions become final only after the foundation build and the integration tests pass (§4.4). | D-03, D-04 | Partly | `APPROVED` (target versions) |
| D-33 | 4 | What do the first milestone and the first slice contain? | A | D-01 | Yes | `APPROVED` |
| D-34 | 3 | Which modules does the server have? | A | D-08 | Yes | `APPROVED` |

**Groups:** 1 = Needed to approve Phase 02 (11); 2 = Needed for the technology stack (3); 3 = Needed to approve the architecture (3); 4 = Needed to start Phase 04 (2); 5 = Can wait: Windows port, pilot, or later (15).

### 3.1 Group 1: Needed to approve Phase 02

#### D-01: Is `MVP_DEFINITION.md` the valid scope of the MVP?

| Field | Content |
|---|---|
| Options | Approve; change; reject |
| Recommendation | Approve, together with the answers to D-21, D-26, and D-27 |
| Reason | The audit found no Release 2 capability in it; all 33 capabilities have requirements. |
| Technical effects | Fixes what is built and what is not. |
| Security effects | Security items of the MVP become binding. |
| Depends on | D-21; decide together with D-26 and D-27 |
| Evidence sufficient? | **Yes.** Checked by script and reviewer |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | Approved, together with D-21, D-26, and D-27 |

#### D-02: May the reviewed corrections be entered in the requirements?

| Field | Content |
|---|---|
| Options | A: all in the recommended wording; B: some; C: none |
| Recommendation | A, in the wording of `PHASE_02_CORRECTION_REVIEW.md` |
| Reason | 33 of 44 original texts have errors. The recommended texts were written to remove them. |
| Technical effects | SRS, stories, tests, and matrix change. The 29 findings of §6 need text as well. |
| Security effects | The original wording would permit takeover of accounts and unlimited guessing. |
| Depends on | D-05, D-06, D-07, D-20 to D-23, D-25, D-26 |
| Evidence sufficient? | **Yes.** Reviewed as text; no product exists to test it |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | Approved: all corrections in the wording of `PHASE_02_CORRECTION_REVIEW.md` |

#### D-05: How does the system find the account at sign-in?

| Field | Content |
|---|---|
| Options | A: unique sign-in name of the organization, address, password; B: addresses unique on the whole platform, with verification |
| Recommendation | A |
| Reason | Works without an e-mail service. Organization names may be duplicated today, so a separate unique name is necessary. |
| Technical effects | One more field and one more unique value. Operators get a separate sign-in. |
| Security effects | A: nobody can occupy a foreign address. An unknown organization must be refused like a wrong password. |
| Depends on | — |
| Evidence sufficient? | **Yes.** Follows from the texts |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: unique sign-in name of the organization, address, password |

#### D-07: What happens if turning on the firewall would block remote access?

| Field | Content |
|---|---|
| Options | A: do not turn it on, and report service and port; B: only warn; C: no firewall setting in the MVP |
| Recommendation | A; only system services count |
| Reason | Administrators must not lose access to their own computers. |
| Technical effects | The agent must know open ports and rules on two systems. |
| Security effects | A leaves some computers without a firewall until somebody acts. B can lock out administrators. |
| Depends on | Windows test for the Windows part |
| Evidence sufficient? | **Partly.** Linux: documented behavior. **Windows: not tested** |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: do not turn on the firewall, report service and port; only system services count |

#### D-20: How far may the operator help to recover an owner account?

| Field | Content |
|---|---|
| Options | A: contact recorded in advance, only the lost credential is replaced, notice to all users, 24 hours, 72 hours for an only owner; B: first proposal; C: no help |
| Recommendation | A |
| Reason | Balances help against abuse. |
| Technical effects | More fields, notices, and waiting times. |
| Security effects | B permits the operator to take over an account. A keeps some trust in one person. |
| Depends on | — |
| Evidence sufficient? | **Partly.** The danger is shown in the text. The waiting times are a judgment. |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: contact recorded in advance, only the lost credential, notice to all users, 24 or 72 hours |

#### D-21: Is password reset a new must-have (FR-IAM-009)?

| Field | Content |
|---|---|
| Options | Yes; no |
| Recommendation | Yes. If time is short, delay the status view for device users (FR-AGENT-011). |
| Reason | A forgotten password now ends access for ever. |
| Technical effects | One more requirement, two routes, one story. |
| Security effects | The link alone must not replace the second factor. |
| Depends on | D-20 |
| Evidence sufficient? | **Yes.** Gap confirmed in the SRS |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | Yes, FR-IAM-009 is a must-have. If time is short, FR-AGENT-011 is delayed. |

#### D-22: How much data may be lost if the server fails?

| Field | Content |
|---|---|
| Options | A: at most 5 minutes; B: nearly nothing, by a synchronous outside copy; C: 24 hours, as now |
| Recommendation | A for the pilot |
| Reason | Good protection with moderate effort. |
| Technical effects | B stops changes if the outside copy is unreachable (seen in the experiment). |
| Security effects | In all cases, the newest revocations can be lost and must be checked by owners. |
| Depends on | — |
| Evidence sufficient? | **Partly.** Loss since the last archived file was shown; 5 minutes with real outside storage was not tested |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: at most 5 minutes, for the pilot |

#### D-23: How are failed sign-ins limited?

| Field | Content |
|---|---|
| Options | A: account with address, address alone, higher limit for the whole account, own count for known browsers; B: as in the SRS now |
| Recommendation | A |
| Reason | B lets anyone lock out an administrator who is known by address. |
| Technical effects | A new stored value for known browsers. |
| Security effects | A limits guessing from many addresses as well. |
| Depends on | — |
| Evidence sufficient? | **Partly.** The logic was reviewed. The numbers were not measured. |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: three counts and known browsers |

#### D-25: When does a release with a faulty agent version stop?

| Field | Content |
|---|---|
| Options | A: first failure in small groups, and a lost connection counts if the earlier version connects again; B: lost connection never counts; C: it always counts |
| Recommendation | A |
| Reason | The two reviewers disagreed; A combines both concerns. |
| Technical effects | The agent must report what happened after the return. |
| Security effects | B lets a version that breaks networking spread. |
| Depends on | — |
| Evidence sufficient? | **Partly.** Small groups: calculated. The combined rule is new and not tested. |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: first failure in small groups; a lost connection counts if the earlier version connects again |

#### D-26: May devices be shown as "being checked" for up to 8 minutes after a server failure?

| Field | Content |
|---|---|
| Options | Yes; no |
| Recommendation | Yes |
| Reason | Avoids many false offline messages. |
| Technical effects | AC-06.2 needs an exception. |
| Security effects | The state must be shown honestly, neither online nor offline. |
| Depends on | Decide together with D-01 |
| Evidence sufficient? | **Yes.** Calculated from the waiting times |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | Yes, at most 8 minutes |

#### D-27: How deep shall copy detection, hourly correction of settings, and the load test with 1,000 devices go?

| Field | Content |
|---|---|
| Options | A: keep all; B: keep the first two, and make 1,000 devices a design target; C: only what the MVP definition demands |
| Recommendation | B |
| Reason | The pilot has at most 50 devices. A large load test does not help it. |
| Technical effects | Copy detection and correction stay complete. AT-089 and AT-093 run with a smaller number; the performance with 1,000 devices is **not proven**. |
| Security effects | B has clear limits; see §3.6. C gives weaker control over copied keys. |
| Depends on | Decide together with D-01 |
| Evidence sufficient? | **Partly.** The effort was not measured |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | **B.** Copy detection and automatic correction stay. The performance test with 1,000 devices is not a must for the MVP. Before the pilot, a test with 100 simulated devices is run and an approved limit is set. |

### 3.2 Group 2: Needed for the technology stack

#### D-03: Which language does the server use?

| Field | Content |
|---|---|
| Options | A: Java 21 and Spring Boot; B: Go |
| Recommendation | A |
| Reason | The Product Owner states that experience exists. The comparison was nearly equal, so experience decides. |
| Technical effects | ADR-002 and server parts of the architecture must be rewritten. Two languages are maintained. |
| Security effects | One person must be able to check security code. Spring Security brings tested functions. |
| Depends on | — |
| Evidence sufficient? | **Yes.** Device sign-in worked inside Spring Boot 4.2.0 (§4.3) |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | Java 21 with Spring Boot |

#### D-04: Which language does the agent use?

| Field | Content |
|---|---|
| Options | A: Go; B: Java |
| Recommendation | A |
| Reason | One file without a separate runtime; builds for all target systems from Linux. |
| Technical effects | Protocol types are generated from one OpenAPI file. |
| Security effects | Fewer parts on customer computers that need updates. |
| Depends on | — |
| Evidence sufficient? | **Partly.** Builds for five targets worked. Nothing was run on Windows or macOS. |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | Go |

#### D-32: Which target versions are used?

| Field | Content |
|---|---|
| Options | A: list in §4.1 as **proposed target versions**; B: other versions |
| Recommendation | A. The versions become final only after the foundation build and the integration tests pass (§4.4). |
| Reason | All fit together according to the sources. |
| Technical effects | TypeScript stays at 5.9.3 for now. The migration tool is Liquibase, as named by the Product Owner. |
| Security effects | The list contains current security corrections. The installed PostgreSQL 18.1 and Go 1.26.0 are too old. |
| Depends on | D-03, D-04 |
| Evidence sufficient? | **Partly.** Compatibility was read and partly tested; the complete set was not built together |
| Product Owner needed? | Yes |
| Status | `APPROVED` (target versions) |
| Answer of the Product Owner | Approved as **target versions**. Final versions are set after the foundation build and the integration tests. **Liquibase** is the migration tool; migration is a separate step with its own database user. |

### 3.3 Group 3: Needed to approve the architecture

#### D-06: Which backup method is used?

| Field | Content |
|---|---|
| Options | A: continuous archiving with completeness check; B: daily export with a separate journal |
| Recommendation | A |
| Reason | B loses up to 24 hours, and an export can be empty without an error. |
| Technical effects | More storage and a fixed restore procedure. ADR-023 changes. |
| Security effects | A is safe only with a trusted, newest recovery point outside the server (§7). |
| Depends on | D-22 |
| Evidence sufficient? | **Partly.** Database behavior tested; outside storage and complete procedure not tested |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: continuous archiving with completeness check |

#### D-08: Are the other architecture decisions valid (ADR-001, ADR-003 to ADR-026)?

| Field | Content |
|---|---|
| Options | A: direction now, final approval of the corrected texts later; B: one by one |
| Recommendation | A |
| Reason | The present texts contain known errors. |
| Technical effects | Includes one program with modules, PostgreSQL with row rules, React with TypeScript, REST with OpenAPI. Docker Compose is planned for local development; operation is a system service (ADR-022). |
| Security effects | Nine security findings must be corrected before the first slice. |
| Depends on | D-02, D-03, D-06 |
| Evidence sufficient? | **Partly.** The direction is sufficiently checked. The corrected texts do not exist yet. |
| Product Owner needed? | Yes |
| Status | `APPROVED` (direction only) |
| Answer of the Product Owner | **Direction approved.** Existing decision records are not finally approved before they are corrected and checked again. |

#### D-34: Which modules does the server have?

| Field | Content |
|---|---|
| Options | A: seven modules without "notification"; B: all eight suggested modules; C: other division |
| Recommendation | A |
| Reason | Customer notifications belong to Release 2. |
| Technical effects | "platform" contains only the technical basis. |
| Security effects | Clear limits make it easier to check who may change what. |
| Depends on | D-08 |
| Evidence sufficient? | **Yes.** Compared with the 15 components of the architecture |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: seven modules |

### 3.4 Group 4: Needed to start Phase 04

#### D-33: What do the first milestone and the first slice contain?

| Field | Content |
|---|---|
| Options | A: ten parts and nine steps of the readiness plan; B: smaller slice of `MVP_DEFINITION.md` §6 |
| Recommendation | A |
| Reason | Removes a contradiction: the slice could create an operator without a task. |
| Technical effects | Two more functions: create organization, invite owner. |
| Security effects | The slice has no second factor and runs only on own devices. |
| Depends on | D-01 |
| Evidence sufficient? | **Yes.** Compared with the MVP definition |
| Product Owner needed? | Yes |
| Status | `APPROVED` |
| Answer of the Product Owner | A: ten parts of the foundation, nine steps of the slice |

#### D-10: May Phase 04 start?

| Field | Content |
|---|---|
| Options | Yes; no |
| Recommendation | **Not now** |
| Reason | Decisions and corrected documents are missing. |
| Technical effects | — |
| Security effects | Building on known errors would make them expensive. |
| Depends on | All of groups 1 to 4, and the conditions in §10 |
| Evidence sufficient? | **No.** The corrected documents do not exist |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | **Not permitted for now.** |

### 3.5 Group 5: Can wait: Windows port, pilot, or later

#### D-28: What is the Windows milestone, and is Windows 10 included?

| Field | Content |
|---|---|
| Options | A: Windows 11 only, own milestone after the Linux slice; B: additionally Windows 10 22H2 |
| Recommendation | **Keep open** until pilot customers were asked. Working basis: Windows 11 only. |
| Reason | General support of Windows 10 ended on 14 October 2025. |
| Technical effects | A Windows test computer is needed. |
| Security effects | B means supporting a system with limited security updates. |
| Depends on | OQ-005; answers from pilot customers |
| Evidence sufficient? | **No.** No customer data exists. Needed before the Windows port, not for the Linux slice. |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Stays open. Decided from customer needs before the Windows milestone starts. |

#### D-09: Does macOS come after the pilot (ADR-027)?

| Field | Content |
|---|---|
| Options | Confirm; other order |
| Recommendation | Confirm |
| Reason | The orders of the Product Owner name this sequence. |
| Technical effects | The agent language must keep macOS possible. |
| Security effects | None now |
| Depends on | — |
| Evidence sufficient? | **Yes.** Build for macOS worked; signing not checked |
| Product Owner needed? | Yes |
| Status | `DEFERRED` |
| Answer of the Product Owner | Not answered |

#### D-11: Does the pilot run hosted on one server?

| Field | Content |
|---|---|
| Options | A: yes; B: installation at the customer |
| Recommendation | A |
| Reason | Least work for one person. |
| Technical effects | Hosting must be bought. |
| Security effects | All customers depend on one server and one operator. |
| Depends on | D-06, D-13 |
| Evidence sufficient? | **Partly.** Prices were not checked |
| Product Owner needed? | Yes |
| Status | `PROPOSED` |
| Answer of the Product Owner | Not answered |

#### D-12: Which launch model is used (OQ-003)?

| Field | Content |
|---|---|
| Options | Hosted; at the customer; both |
| Recommendation | Decide after the pilot |
| Reason | Pilot results are missing. |
| Technical effects | None now |
| Security effects | None now |
| Depends on | D-11 |
| Evidence sufficient? | **No.** Pilot needed |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-13: What is the budget (OQ-018)?

| Field | Content |
|---|---|
| Options | Any amount |
| Recommendation | State an upper limit |
| Reason | Hosting, signing, and outside review cost money. |
| Technical effects | Limits hosting |
| Security effects | Without money there is no outside review. |
| Depends on | — |
| Evidence sufficient? | **No.** Only the Product Owner knows it |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-14: Which ownership models of devices are valid (OQ-032)?

| Field | Content |
|---|---|
| Options | Confirm the four models; change |
| Recommendation | Confirm |
| Reason | Already used in the documents. |
| Technical effects | The MVP accepts only "corporate." |
| Security effects | Private devices need other rights. |
| Depends on | D-15 |
| Evidence sufficient? | **Yes.** Consistent in the documents |
| Product Owner needed? | Yes |
| Status | `PROPOSED` |
| Answer of the Product Owner | Not answered |

#### D-15: Which rules apply to retention and privacy (OQ-015, OQ-027)?

| Field | Content |
|---|---|
| Options | Legal advice; own rules |
| Recommendation | Legal advice |
| Reason | The audit cannot judge law. |
| Technical effects | Retention times can change. |
| Security effects | Personal data of employees is processed. |
| Depends on | Pilot country |
| Evidence sufficient? | **No.** No legal check |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-16: Does a person outside the project review security?

| Field | Content |
|---|---|
| Options | Yes; no |
| Recommendation | Yes, before outside devices |
| Reason | All reviews so far were made by AI. |
| Technical effects | Corrections may follow. |
| Security effects | The agent has high rights on customer computers. |
| Depends on | D-13 |
| Evidence sufficient? | **Yes.** The need is clear; provider and price are open |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-17: Which market comes first (OQ-002)?

| Field | Content |
|---|---|
| Options | Segments of the vision |
| Recommendation | Decide with pilot customers |
| Reason | No customer was asked. |
| Technical effects | None now |
| Security effects | Schools need stricter privacy. |
| Depends on | — |
| Evidence sufficient? | **No.** Customers needed |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-18: Do software deployment and patching belong to the MVP (OQ-031, OQ-034)?

| Field | Content |
|---|---|
| Options | MVP; Release 2 |
| Recommendation | Release 2 |
| Reason | Keeps the MVP small. |
| Technical effects | Large additional work if MVP. |
| Security effects | Remote installation is a high risk. |
| Depends on | D-01 |
| Evidence sufficient? | **Yes.** Checked against the MVP definition |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-19: Is there a deadline (OQ-033), and what is the role of Guardo (OQ-001)?

| Field | Content |
|---|---|
| Options | Any |
| Recommendation | After the first slice |
| Reason | No effect on the architecture. |
| Technical effects | None now |
| Security effects | None now |
| Depends on | — |
| Evidence sufficient? | **No.** Only the Product Owner knows it |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-24: What happens if an attacker controls an owner account and stops each recovery?

| Field | Content |
|---|---|
| Options | A: written emergency procedure with suspension and recorded contact; B: no help |
| Recommendation | A |
| Reason | Otherwise the organization stays with the attacker. |
| Technical effects | A written procedure, no new function. |
| Security effects | Must itself not become a way to take over an account. |
| Depends on | D-20 |
| Evidence sufficient? | **Partly.** Danger shown in the text; procedure not written |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-29: Which availability is promised, and how does the operator learn of failures?

| Field | Content |
|---|---|
| Options | A: 99% per month without night support, outside check with a message; B: no target |
| Recommendation | A |
| Reason | One person cannot watch a page. |
| Technical effects | An outside check service |
| Security effects | Missing backups would otherwise stay unnoticed. |
| Depends on | D-11 |
| Evidence sufficient? | **No.** 99% was not measured |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-30: Is the role Read-only Operator needed in the pilot?

| Field | Content |
|---|---|
| Options | Keep; Release 2 |
| Recommendation | Keep until pilot customers were asked |
| Reason | No story uses it. |
| Technical effects | Small additional work |
| Security effects | A role with few rights is useful. |
| Depends on | D-01 |
| Evidence sufficient? | **No.** Customers needed |
| Product Owner needed? | Yes |
| Status | `OPEN` |
| Answer of the Product Owner | Not answered |

#### D-31: What happens if the state after a restore cannot be proven?

| Field | Content |
|---|---|
| Options | A: no device is admitted, all enroll again; B: admit with a warning |
| Recommendation | A |
| Reason | Revoked devices could otherwise return. |
| Technical effects | Much work in a rare case. |
| Security effects | Only A stays closed in case of doubt. |
| Depends on | D-06 |
| Evidence sufficient? | **Yes.** The danger was shown in the experiment |
| Product Owner needed? | Yes |
| Status | `PROPOSED` |
| Answer of the Product Owner | Not answered |

### 3.6 Limits of D-27, option B

| Function | What stays | What it does **not** do |
|---|---|---|
| Copy detection | Contradicting counters or an old key mark the device. It then gets no tasks and no new policy. | It does not find a copy that never connects. It cannot say which computer is the real one. A restored snapshot can cause a false alarm. The holder of the valid key keeps access until somebody revokes the device. |
| Hourly correction | A changed setting is found and corrected within 60 minutes, also without a connection | Up to 60 minutes without protection. After three corrections it stops until an administrator acts (PA-23). A local administrator can stop or deceive the agent. Only the settings of the MVP are covered. |
| 1,000 devices | Design target; limits, waiting times, and spread of the return stay mandatory | **No proven performance** with 1,000 devices. Many devices returning at once can overload the server. |

**Conditions of option B**

1. A smaller load test stays mandatory before the pilot. Proposal: 100 simulated devices, twice the pilot size.
2. No more real devices than tested are admitted, and nothing larger is promised.
3. NFR-PERF-001, NFR-PERF-002, NFR-SCALE-001, NFR-SCALE-002, AT-089, and AT-093 need new text. This also changes the number in CR-43.
4. The test with 1,000 devices becomes mandatory before the product grows beyond the tested number.

## 4. Technology

Checked on **2026-12-24**. "NOT VERIFIED" means that the official pages which were read do not say it.

### 4.1 Proposed target versions

These are targets, not final versions (§4.4).

| Technology | Recommended | Official facts | Supported until | Important limits | Source |
|---|---|---|---|---|---|
| Java (Temurin) | 21, now 21.0.13.1 | Newest correction of November 2026; installed on the computer | At least September 2031 | Java 25 is supported longer (2033) but not needed | adoptium.net/support |
| Spring Boot | 4.2.1 | Released 2026-12-18 | Date for 4.2: NOT VERIFIED officially. General rule: at least 12 months for each minor version. endoflife.date names 2027-12-31. | Regular change to newer minor versions is necessary | GitHub release v4.2.1; wiki "Supported Versions" |
| Gradle | 9.9.4 | Corrects two serious security problems in Gradle itself (9.3 and 8.9 of 10) | NOT VERIFIED | Older 9.x versions on the computer must not be used; only the wrapper with checksum | docs.gradle.org, release notes 9.9.4 |
| PostgreSQL | 18.7 | Released 2026-11-12; corrects many security problems, also in access checks | 14 November 2030 | Installed is 18.1, which is **too old**. Moving from 18.1 needs no export, but some indexes may need to be rebuilt. | postgresql.org, versioning and release notes 18.7 |
| Liquibase | 5.0.5 (set by Spring Boot 4.2.1) | Named by the Product Owner. PostgreSQL 18 is a verified version (page for 5.0.4). | NOT VERIFIED | License FSL 1.1, not a classic open-source license: forbidden is only a product that competes with Liquibase. Sends usage data by default; this must be switched off. | docs.liquibase.com; fsl.software; Maven Central |
| Go | 1.27.5 | Released 2026-12-08 with security corrections | Until two newer main versions exist | Installed is 1.26.0, which is **too old** | go.dev, release history |
| React | 19.3.1 | Released 2026-10-14; newest version | NOT VERIFIED | None found for our use | github.com/facebook/react/releases; react.dev/versions |
| TypeScript | 5.9.3 | Available in the official package register | Security corrections for 5.9: NOT VERIFIED | **Not the newest line** (7.1.2). Reason in §4.2. Check again before the web console starts. | registry.npmjs.org; TypeScript releases |

### 4.2 Compatibility

| Combination | Result | Label | Basis |
|---|---|---|---|
| Spring Boot 4.2 with Java 21 | Supported: Java 17 to 27 | VERIFIED | System requirements (page for 4.2.0) |
| Spring Boot 4.2 with Gradle 9.9.4 | Supported: 8.14 or later, and 9.x | VERIFIED | Gradle plugin page (4.2.0) |
| Gradle 9.9.4 with Java 21 | Supported: runs on Java 17 to 27 | VERIFIED | Gradle compatibility matrix |
| Spring Boot 4.2.1, Java 21, Gradle 9.9.4 built together | Not built | NOT_TESTED | No dependency was downloaded |
| PostgreSQL 18 with JDBC driver 42.7.15 | The driver supports 8.2 and later, with Java 8 and later. PostgreSQL 18 is not named separately. | VERIFIED in general; 18 by name: NOT VERIFIED | jdbc.postgresql.org |
| PostgreSQL 18.1 with driver 42.7.14 | Connection, row rules, and organization per transaction worked | EXPERIMENTALLY_TESTED | Own trial; the recommended versions are newer |
| Driver 42.7.15 in Spring Boot 4.2.1 | Is the version set by Spring Boot; contains security corrections | VERIFIED | Dependency list of 4.2.1 |
| Liquibase with PostgreSQL 18 | 18 is named as verified; 19 is not | VERIFIED | Community page for 5.0.4 |
| Liquibase 5.0.4 with PostgreSQL 18.1 | SQL files with row rules and functions worked. The application account was refused. A second run changed nothing. A changed old file was refused. Of two first runs at the same time, one ended with an error; the database was correct. | EXPERIMENTALLY_TESTED | Own trial without Spring; the target versions are newer |
| Liquibase in Spring Boot | Runs at the start of the server by default. **Must be switched off there** and run as a separate step with its own account (AR-23). | VERIFIED | Spring Boot documentation |
| React 19.3 with TypeScript 5.9.3 | Type definitions demand TypeScript 5.6 or later | VERIFIED | Package data of `@types/react` 19.3.4 |
| TypeScript 7.1.2 with chosen tools | **Does not fit:** `openapi-typescript` 7.13.0 demands 5.x, and `typescript-eslint` 8.77.0 demands less than 6.1 | VERIFIED | Package data |
| Go 1.27 for target systems | Linux kernel 3.2 or later; Windows 10 and Server 2016 or later; macOS 13 or later | VERIFIED | go.dev, minimum requirements |
| Go builds from Linux | Linux and Windows (Intel/AMD and ARM), macOS (ARM) worked | EXPERIMENTALLY_TESTED | Go 1.26.0 with a tool from the Go distribution; files were not run on Windows or macOS |
| Signing of Windows and macOS programs | Not checked | NOT_TESTED | Needed before the pilot |

### 4.3 Device certificates inside Spring Boot

New trial with **Spring Boot 4.2.0**, Spring Security 7.2.0, Tomcat 11.0.27, and Java 21.0.13.1, for TLS 1.2 and 1.3. It used libraries that were already on the computer, ran outside the project, and was deleted. It closes the point that `PHASE_04_IMPLEMENTATION_READINESS.md` §4 names as not tested.

| Case | Result |
|---|---|
| Console without certificate | Works |
| Agent address without certificate | Refused during connection |
| Known device key | Accepted |
| Unknown device key | 401 |
| Revoked, on an open connection | Next request 401 |
| Revoked, on a resumed connection | 401 |
| Device certificate used for a console function | 401 |
| Agent function called by the console address | 401 |
| Different names in connection and request | 400 |

**Limits:** version 4.2.1 was not used. No load, no real network, and no proxy in front of the server were tested. A proxy that ends TLS would break this design.

### 4.4 Complete set

The makers support the single parts, but the complete set was **not** built together. Until then, D-32 has only partly sufficient evidence.

**Condition for final versions:** the versions are fixed only when all points are met:

1. The foundation builds with exactly these versions from an empty folder.
2. Migrations run on an empty PostgreSQL 18.7.
3. The integration tests pass with the real application account.
4. The device certificate trial is repeated with Spring Boot 4.2.1.
5. A check for known vulnerabilities shows no open serious problem.

Go, React, and TypeScript are fixed in the same way when their part begins. If a point fails, the version changes, and the Product Owner is informed.

## 5. Findings compared

### 5.1 What the numbers mean

| Number | Meaning | Counted in 51? |
|---|---|---|
| 36 | Findings of the requirements reviewer (PA-01 to PA-36) | Yes |
| 14 | Additional findings of the correction reviewer (PA-37 to PA-50) | Yes |
| 1 | Restore experiment (PA-51) | Yes |
| **51** | 36 + 14 + 1: all findings of the Phase 02 audit | — |
| 30 | Findings of the Phase 03 security review (AR-01 to AR-30) | No, separate list |
| 44 | **Corrections, not findings** (CR-01 to CR-44) | No |
| 29 | Findings from the 51 without a correction text | Yes, part of the 51 |
| 11 | First findings of Phase 03 (F-01 to F-11); all are contained in corrections or tests | No |
| 41 | Missing items (MR-01 to MR-41); work items, not findings | No |

### 5.2 Counted twice?

The numbers are correct, but **the two lists overlap**. 81 entries (51 + 30) are not 81 problems.

- **9** findings of the audit describe the same problem as a security finding.
- **14** overlap partly. They concern the same topic but another defect, often an error in the proposed correction.
- **28** are independent.
- Result: **72 different entries.** This is a judgment by comparing the contents, not an exact measurement.

| Same problem | Leading number |
|---|---|
| PA-01: No way back after a forgotten password | AR-10 |
| PA-02: Automatic stop of a bad agent update cannot work at pilot size | AR-19 |
| PA-04: Restoring a backup breaks device trust | AR-02, AR-22 |
| PA-08: One "policy version" cannot describe several combined policies | AR-04 |
| PA-09: Original setting value can be lost | AR-09 |
| PA-10: Access recovery cannot be completed through the API and may be invisible | AR-10 |
| PA-13: Sign-in limit lets anyone lock out administrators | AR-26 |
| PA-20: Audit protection promises more than its method gives | AR-15 |
| PA-25: Agents more than one version old have no way forward | AR-07 |

### 5.3 Register of all findings

The first column is the only number to use. "Same" means: work on it only under the leading number.

| ID | Severity | Finding | Source | Relation |
|---|---|---|---|---|
| AR-01 | Critical | Restored server cannot authenticate users | Security review | Leading |
| AR-02 | High | Restore brings back ended access | Security review | Leading |
| AR-03 | High | Backup fails or is empty | Security review | Leading |
| AR-04 | High | Policy version is not unique | Security review | Leading |
| AR-05 | High | Copied key avoids copy detection by renewal | Security review | Leading |
| AR-06 | High | Database accounts do not work as described | Security review | Leading |
| AR-07 | High | New server fields can cut off all agents | Security review | Leading |
| AR-08 | High | Firewall can still lock out administrators | Security review | Leading |
| AR-09 | High | Reversal restores the wrong value | Security review | Leading |
| AR-10 | High | Recovery can be abused and is incomplete | Security review | Leading |
| AR-11 | High | An organization can occupy foreign e-mail addresses | Security review | Leading |
| AR-12 | High | Devices are shown offline after a server failure | Security review | Leading |
| AR-13 | High | Service restrictions conflict with agent tasks | Security review | Leading |
| AR-14 | High | Failed update can damage identity and policy | Security review | Leading |
| AR-15 | Medium | Audit protection is overstated | Security review | Leading |
| AR-16 | Medium | Refused actions may leave no record | Security review | Leading |
| AR-17 | Medium | Reserve key does not stop a thief | Security review | Leading |
| AR-18 | Medium | Linux repository is a second update path | Security review | Leading |
| AR-19 | Medium | Automatic stop does not work for small groups | Security review | Leading |
| AR-20 | Medium | Connection check can confirm too early | Security review | Leading |
| AR-21 | Medium | Revocation limit is formulated wrongly | Security review | Leading |
| AR-22 | Medium | Restore can lock out renewed devices | Security review | Leading |
| AR-23 | Medium | One server process holds all database rights | Security review | Leading |
| AR-24 | Medium | Screen lock can be shown wrongly as "on" | Security review | Leading |
| AR-25 | Medium | Owners do not see agent releases | Security review | Leading |
| AR-26 | Medium | Sign-in limits can lock out administrators | Security review | Leading |
| AR-27 | Medium | Row rules have gaps | Security review | Leading |
| AR-28 | Low | Normal users cannot read the status file | Security review | Leading |
| AR-29 | Low | Answer times may reveal foreign identifiers | Security review | Leading |
| AR-30 | Low | Storage rules contradict each other | Security review | Leading |
| PA-01 | High | No way back after a forgotten password | Requirements reviewer | Same as AR-10 |
| PA-02 | High | Automatic stop of a bad agent update cannot work at pilot size | Requirements reviewer | Same as AR-19 |
| PA-03 | High | Protection states have no definition of "on", especially on Windows | Requirements reviewer | Partly AR-24 |
| PA-04 | High | Restoring a backup breaks device trust | Requirements reviewer | Same as AR-02, AR-22 |
| PA-05 | High | Harmful firewall settings are neither producible in the test nor detected in reality | Requirements reviewer | Partly AR-08 |
| PA-06 | High | Ordinary disconnection is treated as failure and removes protection or updates | Requirements reviewer | Independent |
| PA-07 | High | Windows is the first pilot system but has no acceptance milestone | Requirements reviewer | Independent |
| PA-08 | High | One "policy version" cannot describe several combined policies | Requirements reviewer | Same as AR-04 |
| PA-09 | High | Original setting value can be lost | Requirements reviewer | Same as AR-09 |
| PA-10 | High | Access recovery cannot be completed through the API and may be invisible | Requirements reviewer | Same as AR-10 |
| PA-11 | High | Revoked device may get its credential again by repeating enrollment | Requirements reviewer | Independent |
| PA-12 | Medium | Windows 10 silently dropped | Requirements reviewer | Independent |
| PA-13 | Medium | Sign-in limit lets anyone lock out administrators | Requirements reviewer | Same as AR-26 |
| PA-14 | Medium | Open console may never time out | Requirements reviewer | Independent |
| PA-15 | Medium | First owner invitation cannot be reissued | Requirements reviewer | Independent |
| PA-16 | Medium | Repeated enrollment leaves two active records | Requirements reviewer | Independent |
| PA-17 | Medium | Retirement and removal are incomplete for offline, revoked and locally uninstalled devices | Requirements reviewer | Independent |
| PA-18 | Medium | Group membership changes bypass repeated verification | Requirements reviewer | Independent |
| PA-19 | Medium | Platform-level audit records have no reader | Requirements reviewer | Independent |
| PA-20 | Medium | Audit protection promises more than its method gives | Requirements reviewer | Same as AR-15 |
| PA-21 | Medium | Operations view cannot show the failure of its own database | Requirements reviewer | Independent |
| PA-22 | Medium | Nobody is told when something fails; no availability target | Requirements reviewer | Independent |
| PA-23 | Medium | Coexistence rule contradicts repeated correction | Requirements reviewer | Independent |
| PA-24 | Medium | Task expiry and time limits have no values | Requirements reviewer | Independent |
| PA-25 | Medium | Agents more than one version old have no way forward | Requirements reviewer | Same as AR-07 |
| PA-26 | Medium | SRS adds functions that the MVP definition does not contain | Requirements reviewer | Independent |
| PA-27 | Medium | No package download and no upload of releases | Requirements reviewer | Independent |
| PA-28 | Medium | First slice is inconsistent about accounts and audit reading | Requirements reviewer | Independent |
| PA-29 | Medium | Several tests cannot be run or judged as written | Requirements reviewer | Partly AR-21 |
| PA-30 | Medium | Data collection starts without a duty to inform the device user | Requirements reviewer | Independent |
| PA-31 | Low | Audit event list is incomplete | Requirements reviewer | Independent |
| PA-32 | Low | Long suspension breaks the reactivation promise | Requirements reviewer | Independent |
| PA-33 | Low | Role change: two different effects | Requirements reviewer | Independent |
| PA-34 | Low | Device history ends before its own retention time | Requirements reviewer | Independent |
| PA-35 | Low | No story for the Read-only Operator | Requirements reviewer | Independent |
| PA-36 | Low | Shared changes without revision | Requirements reviewer | Independent |
| PA-37 | High | Organization names are not unique but are used for sign-in | Correction reviewer | Partly AR-11 |
| PA-38 | High | Operator can replace both credentials of an only owner | Correction reviewer | Partly AR-10 |
| PA-39 | High | Owner can take over a co-owner | Correction reviewer | Partly AR-10 |
| PA-40 | High | Guessing from many addresses is not limited | Correction reviewer | Partly AR-26 |
| PA-41 | High | Versions that break networking do not stop a release | Correction reviewer | Partly AR-19 |
| PA-42 | Medium | Keeping only the latest heartbeat removes data for copy detection | Correction reviewer | Independent |
| PA-43 | Medium | Automatic check of encrypted backups is impossible with an offline key | Correction reviewer | Partly AR-03 |
| PA-44 | High | Restore to an earlier time reactivates ended access | Correction reviewer | Partly AR-02 |
| PA-45 | Medium | Failure of log archiving can stop the service | Correction reviewer | Partly AR-02 |
| PA-46 | Medium | Attacker with an owner account can stop every recovery | Correction reviewer | Independent |
| PA-47 | Medium | No update path for the launcher and unclear package check without a repository | Correction reviewer | Partly AR-18 |
| PA-48 | Low | New tests have no VS-1 mark | Correction reviewer | Independent |
| PA-49 | Low | A copied credential can report a removal | Correction reviewer | Independent |
| PA-50 | Low | Forgotten password of a Platform Operator is not covered | Correction reviewer | Partly AR-10 |
| PA-51 | High | A restore from an incomplete archive starts without a warning | Restore experiment | Partly AR-02, AR-03 |

## 6. The 29 findings without text

These texts can be written only after D-02. "Extended" and "corrected" mean that the present test is not sufficient.

| Finding | Requirement | When | Document to change | Needed change | Test |
|---|---|---|---|---|---|
| PA-07: Windows is the first pilot system but has no acceptance milestone | NFR-DEPLOY-003 | Windows port | SRS §4 and §8; MVP definition §7 | Own Windows milestone with results per test | AT-123 |
| PA-11: Revoked device may get its credential again by repeating enrollment | FR-DEV-002, FR-DEV-004 | First slice | SRS FR-DEV-002 | Repetition only while the device is not revoked; proof of the private key | AT-126 |
| PA-12: Windows 10 silently dropped | NFR-DEPLOY-003 | Before the Windows port (D-28) | SRS NFR-DEPLOY-003 | Name Windows versions, builds, and processor type | AT-096, AT-123 |
| PA-14: Open console may never time out | FR-IAM-004, FR-ADM-001 | First slice | SRS FR-IAM-004 | Automatic requests are not activity | AT-124 |
| PA-15: First owner invitation cannot be reissued | FR-ORG-001, FR-ORG-002 | First slice | SRS FR-ORG-001, §6.3 | Operator can issue the first invitation again; list of open invitations | AT-132 |
| PA-16: Repeated enrollment leaves two active records | FR-DEV-003 | Before policies | SRS FR-DEV-003 | Action "retire the earlier record" | AT-125 |
| PA-17: Retirement and removal are incomplete for offline, revoked and locally uninstalled devices | FR-DEV-004, FR-DEV-005, FR-AGENT-010 | Before retirement is built | SRS FR-DEV-005, FR-AGENT-005, §6.5 | End behavior of a revoked agent; state after local removal; cancellation of a retirement | AT-032, extended |
| PA-18: Group membership changes bypass repeated verification | FR-DEV-007, FR-IAM-005 | Before policies | SRS FR-DEV-007, FR-IAM-005, §6 | Repeated verification if a policy is affected; one list of sensitive actions | AT-130 |
| PA-19: Platform-level audit records have no reader | FR-AUD-003, FR-AUD-001 | Before the pilot | SRS FR-AUD-003, §5 | Operator may read platform records only | AT-134 |
| PA-21: Operations view cannot show the failure of its own database | FR-ADM-004 | Before the operations view | SRS FR-ADM-004; AT-079 | Database failure is shown by `/health`, not by the view | AT-079, corrected; AT-099 |
| PA-22: Nobody is told when something fails; no availability target | NFR-OBS-002, NFR-REL-002 | Before the pilot | SRS §8 | Availability target and alert for the operator (D-29) | AT-131; check of the alert in AT-099, extended |
| PA-23: Coexistence rule contradicts repeated correction | FR-POL-004 | Before policies | SRS FR-POL-004 and §4.2 | At most three corrections, then stop until an administrator acts | AT-067, extended |
| PA-24: Task expiry and time limits have no values | FR-AGENT-006 | Before tasks | SRS FR-AGENT-006 | Table with expiry for each task type | AT-133 |
| PA-26: SRS adds functions that the MVP definition does not contain | FR-DEV-003, FR-POL-004, NFR-SCALE-001 | With approval of the MVP | MVP definition §3; SRS NFR-SCALE-001 | Record the answer to D-27 | AT-089, adapted |
| PA-27: No package download and no upload of releases | FR-AGENT-001, FR-AGENT-009 | Before the pilot | SRS FR-AGENT-001 | Where packages are stored, downloaded, and checked | AT-036, extended |
| PA-28: First slice is inconsistent about accounts and audit reading | FR-IAM-008, FR-AUD-003 | First slice | MVP definition §6; ACCEPTANCE_TESTS §3 | Exact content of each test in the slice (D-33) | AT-100, AT-074 (part) |
| PA-30: Data collection starts without a duty to inform the device user | FR-INV-003, NFR-PRIV-001 | Before the pilot | SRS §10; pilot documents | Notice text for employees | Review; no program test |
| PA-31: Audit event list is incomplete | FR-AUD-001 | First slice | SRS §7.4 | Add password change, cancelled invitation, operator command | AT-070 |
| PA-32: Long suspension breaks the reactivation promise | FR-ORG-001, FR-AGENT-004 | Before the pilot | SRS FR-ORG-001 | Limit of the promise after a long suspension | AT-014, extended |
| PA-33: Role change: two different effects | FR-ORG-003 | Before several users | SRS FR-ORG-003 | One effect of a role change | AT-017, corrected |
| PA-34: Device history ends before its own retention time | FR-ORG-005, FR-DEV-005 | Before the pilot | SRS §7.1 | History ends with the device; show the date | AT-021, extended |
| PA-35: No story for the Read-only Operator | FR-IAM-007 | After D-30 | USER_STORIES | Story for the Read-only Operator, or remove the role | AT-011 |
| PA-36: Shared changes without revision | FR-POL-002, FR-DEV-007 | Before policies | SRS §6 | Add `revision` to assignments and group members | AT-034, AT-062, extended |
| PA-43: Automatic check of encrypted backups is impossible with an offline key | NFR-REL-002, NFR-SEC-010 | Before the pilot | SRS NFR-REL-002; DATABASE_ARCHITECTURE §7 | Check before encryption; monthly restore with the offline key | AT-108, corrected |
| PA-46: Attacker with an owner account can stop every recovery | FR-IAM-006 | Before the pilot | SRS FR-IAM-006; written procedure | Emergency procedure (D-24) | AT-135 |
| PA-47: No update path for the launcher and unclear package check without a repository | FR-AGENT-001, FR-AGENT-009 | Before updates | SRS FR-AGENT-009; AGENT_ARCHITECTURE §2 | Update of the launcher; check of a single package | AT-036, AT-119 |
| PA-48: New tests have no VS-1 mark | NFR-MAINT-001 | First slice | ACCEPTANCE_TESTS §3 | Mark the new tests that belong to the slice | Script check of the table |
| PA-49: A copied credential can report a removal | FR-AGENT-010, FR-DEV-003 | Before retirement is built | SRS FR-AGENT-010 | Refuse a removal reported by a suspected copy | AT-138 |
| PA-50: Forgotten password of a Platform Operator is not covered | FR-IAM-008 | Before the second factor | SRS FR-IAM-008 | Server command also for a forgotten password | AT-100, extended |

**Needed for the first slice:** PA-11, PA-14, PA-15, PA-28, PA-31, PA-48.

## 7. Backup and restore

The experiments show how PostgreSQL 18.1 behaves with artificial data. They do **not** show that ClassGuard is safe; no ClassGuard program exists.

| Problem | Seen in the experiment | Proposed protection | Not shown |
|---|---|---|---|
| Old recovery point | The database opens without a warning | The point must be the newest one in the archive; otherwise the service stays closed | The check itself does not exist |
| Revocation goes back | A revoked device was active again | Apply later revocations from the complete archive. This worked in the experiment. | Procedure with real data; revocations that were never archived stay lost |
| Device key is valid again | The replaced key was stored as valid again. The restore generation does not help. | Apply replaced keys again as well | This step was not tested; a real agent was not used |
| Sessions and tokens return | An ended session and a used token were usable again | End all of them after every restore. This worked in the experiment. | Invitation and recovery links |
| Two servers at the same time | **Not tested** | The old server loses address and access to storage before the new one starts | Everything; only a rule on paper |

**What is needed where**

| Topic | Development on the own computer | Pilot and operation |
|---|---|---|
| Data | Only artificial data | Data of real organizations |
| Backup | None needed; the database can be created again | Continuous archiving outside the server |
| Trusted recovery point | Not needed | **Mandatory** |
| Restore in case of doubt | Create the database again | Stay closed (D-31) |
| Restore exercise | Not needed | Before the pilot, then every month |
| Tests AT-088, AT-102 to AT-104, AT-108, AT-128, AT-129, AT-131, AT-139, AT-140 | Not needed for the first slice | **All must pass before the first outside device** |

**Rule:** real customer data must not be used in the development system.

## 8. Unsolved problems

| Problem | Affects | Solution |
|---|---|---|
| Requirements and architecture contain known errors | Phase 04 | Correction after D-02, D-03, and D-08 |
| Architecture describes a Go server | Phase 04 | Rewrite after D-03 |
| 29 findings without text | Phase 04 and later | §6 |
| Complete set of tools not built together | First milestone | First step of the milestone |
| No Windows test computer; firewall and removal on Windows not tested | Windows port | Get a test computer |
| Complete restore not tested | Pilot | Exercise with a real program |
| Numbers such as 50 failures or 72 hours not measured | Pilot | Adjust with experience |
| All reviewers are AI models | Pilot | D-16 |
| Budget, law, first customers | Pilot | D-13, D-15, D-17 |
| Is Docker Compose meant only for development, or also for operation? ADR-022 plans a system service. | Pilot | Answer with D-08 or D-11. Assumed: only development |
| All work since the first commit exists only on one computer | **Now** | A commit; needs the permission of the Product Owner |

## 9. Order of approval

```mermaid
flowchart LR
    S1["Step 1: scope<br/>D-01, D-21, D-26, D-27"]
    S2["Step 2: security rules<br/>D-05, D-07, D-20, D-22, D-23, D-25"]
    S3["Step 3: technology<br/>D-03, D-04, D-32"]
    S4["Step 4: requirements and backup<br/>D-06, D-02"]
    S5["Documents are corrected and checked"]
    S6["Step 5: architecture and plan<br/>D-08, D-34, D-33"]
    S7["Step 6: start<br/>D-10"]
    S1 --> S4
    S2 --> S4
    S3 --> S5
    S4 --> S5
    S5 --> S6
    S6 --> S7
```

Steps 1 to 4 can be answered in **one message**. D-08 can only be approved as a direction in the same message, D-33 and D-34 completely; the corrected architecture is then shown again. **D-10 is always a separate answer.**

**Text to copy:**

> "D-01, D-02, D-04 to D-07, D-20 to D-23, D-25, D-26, D-33, and D-34 approved as recommended. D-03: Java. D-08: approved as a direction. D-27: B with its conditions. D-32: approved as target versions. D-28 stays open. Phase 04 is not approved."

Other answers are possible for each number, for example "D-07: C."

**Effect of this answer:** only documents are corrected. No code is written.

## 10. Conditions for Phase 04

| No. | Condition | State | Proof |
|---|---|---|---|
| 1 | Decisions of groups 1 to 3 and D-33 are made | Open | Answer of the Product Owner |
| 2 | Accepted corrections are in SRS, stories, and tests | Open | Comparison with the list of 44 |
| 3 | The 29 findings have text; those of the first slice are complete | Open | §6 |
| 4 | Architecture describes the approved technology; AR-06, AR-07, AR-11, AR-12, AR-16, AR-21, AR-23, AR-26, and AR-27 are corrected | Open | New review |
| 5 | All links are checked again; no gap | Open | Script |
| 6 | A reviewer who did not write the changes finds no critical or high error in the parts for the first slice | Open | Report |
| 7 | The Product Owner approves the start (D-10) | Open | Separate answer |

**Not needed for Phase 04, but for the pilot:** Windows computer, complete restore exercise, outside review by a person, budget, legal advice.

## 11. Sources and method

Official pages were read on 2026-12-24: docs.spring.io, github.com/spring-projects, docs.gradle.org, adoptium.net, postgresql.org, jdbc.postgresql.org, docs.liquibase.com, fsl.software, go.dev, react.dev, github.com/facebook/react, github.com/microsoft/TypeScript, registry.npmjs.org, repo1.maven.org. endoflife.date is not an official source and is used only where marked.

Trials ran outside the project with programs and libraries that were already installed. Nothing was added to the project, and the trial files were deleted.
