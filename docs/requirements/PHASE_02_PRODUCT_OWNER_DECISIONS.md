# ClassGuard — Phase 02 Product Owner Decisions

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | **Answered on 2026-12-24.** Statuses were updated; the other text shows the state before the answer. |
| Valid list | `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` |

D-01 to D-19 keep the numbers from `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. D-20 to D-34 are new. That document was not changed; where recommendations differ, **this document is newer**.

## 1. Needed to approve Phase 02

| ID | Question | Options | Recommendation | Consequences and risks | Depends on | Status |
|---|---|---|---|---|---|---|
| D-01 | Is the MVP definition valid? | Approve; change; reject | Approve, with the answers to D-21, D-26, and D-27 | Without approval, there is no fixed scope | — | `APPROVED` |
| D-02 | May the reviewed corrections be entered? | All in the **recommended wording**; some; none | All in the recommended wording of `PHASE_02_CORRECTION_REVIEW.md`, **not** in the wording of the first proposal | The first wording would open ways to take over accounts | D-05, D-06, D-07, D-20 to D-23, D-25, D-26 | `APPROVED` |
| D-05 | How does the system find the account at sign-in? | A: unique sign-in name of the organization, address, password. B: addresses unique on the whole platform, with verification | A | A: one more field for users. B: needs an e-mail service and reveals conflicts | — | `APPROVED` |
| D-06 | Which backup method? | A: continuous archiving with completeness check. B: daily export with a separate journal | A | A: more storage and a fixed procedure. B: up to 24 hours of loss | D-22 | `APPROVED` |
| D-07 | What happens if turning on the firewall would block remote access? | A: do not turn it on, report service and port. B: warn only. C: no firewall setting in the MVP | A; only system services count | A: some computers stay without a firewall until somebody acts. C: smaller MVP | Test on Windows | `APPROVED` |
| D-20 | How far may the operator help to recover an owner account? | A: contact recorded in advance, only the lost credential is replaced, notice to all users, 24 hours, 72 hours for an only owner. B: first proposal. C: no recovery by the operator | A | A: slower help. B: the operator can take over an account. C: an only owner can lose the organization for ever | — | `APPROVED` |
| D-21 | Is password reset a new must-have (FR-IAM-009)? | Yes; no | Yes. `MVP_DEFINITION.md` §12 demands naming what is delayed; proposal: the status view for device users (FR-AGENT-011, SHOULD), if time is short. The separate notice text (MR-25) stays necessary. | Without it, a forgotten password ends access | D-20 | `APPROVED` |
| D-22 | How much may be lost when the server fails? | A: at most 5 minutes. B: nearly nothing, by a synchronous outside copy. C: 24 hours, as now | A for the pilot | A: a revocation of the last minutes must be repeated. B: changes wait when the outside copy is unreachable (seen in the experiment). C: too much for revocations | — | `APPROVED` |
| D-23 | How are sign-in attempts limited? | A: account with address, address alone, and a higher limit for the whole account; known browsers count separately. B: as in the SRS now | A | B lets anyone lock out an administrator | — | `APPROVED` |
| D-25 | When does a faulty agent version stop? | A: first failure in small groups; lost connection counts if the earlier version connects again. B: lost connection never counts. C: it always counts | A | B: a version that breaks networking spreads. C: sleeping laptops stop releases | — | `APPROVED` |
| D-26 | May devices be shown as "being checked" for up to 8 minutes after a server failure? | Yes; no | Yes; AC-06.2 needs an exception | Without it, many false offline messages appear after each failure | — | `APPROVED` |
| D-27 | How deep shall three functions go: automatic copy detection, hourly correction of settings, load with 1,000 devices? | A: keep all. B: keep the first two, and make 1,000 devices a design target without a mandatory test. C: reduce all to the MVP definition | B | A: more work for one developer. C: weaker control | D-01 | `APPROVED` |
| D-28 | What is the Windows milestone, and is Windows 10 included? | A: Windows 11 only, own milestone after the Linux slice. B: additionally Windows 10 22H2 | Keep open until pilot customers were asked; working basis: A | B: more tests for a system whose general support has ended | OQ-005 | `OPEN` |

## 2. Technology

| ID | Question | Options | Recommendation | Consequences and risks | Depends on | Status |
|---|---|---|---|---|---|---|
| D-03 | Server language | Java 21 and Spring Boot; Go | **Java 21 and Spring Boot** | Two languages in the project. The planned device sign-in worked in a trial with Java 21 and Tomcat 11. | — | `APPROVED` |
| D-04 | Agent language | Go; Java | **Go** | Developer must learn or deepen Go | — | `APPROVED` |
| D-08 | Other decision records (ADR-001, ADR-003 to ADR-026), corrected; React with TypeScript, PostgreSQL | Together; one by one | Together, **after** correction | The present texts contain known errors | D-02, D-03 | `APPROVED` (direction only) |
| D-32 | Exact versions and tools for development | List in the readiness plan §3; other versions | Approve as **target versions**; final after build and tests | Newest versions of TypeScript and PostgreSQL are deliberately not used | D-03, D-04 | `APPROVED` (target versions) |

**Why this recommendation**

| Topic | Assessment |
|---|---|
| Java and Spring Boot for the server | The Product Owner states that experience exists. One person must be able to check security code that AI writes. The Phase 03 comparison showed nearly equal languages, so experience decides. |
| Go for the agent | One small program without a separate runtime on customer computers; simple creation for Linux and Windows. |
| Risks of two languages | Two sets of tools, updates, and security notices; more switching; the same rule could be programmed differently on both sides. |
| Shared definitions of the protocol? | **Necessary.** One OpenAPI file is the only source. No shared program library. |
| Generated or written by hand? | Generate types and basic code for both sides from this file. Permission checks and limits stay written by hand. |
| Security of generated contracts | Fewer differences between server and agent. The tool becomes part of the supply chain, so its version is fixed. Generated code does **not** check permissions. |
| Special points | Signatures and checksums cover exact bytes, not newly created JSON. The server calculates the policy checksum; the agent only returns it (CR-17). Unknown fields are handled as in CR-12 on both sides. |
| Trial | Device certificates and separate rules on one port were tested with Java 21 and Tomcat 11.0.27, without Spring. The setup inside Spring Boot is not tested. See `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` §4. |

## 3. Needed before Phase 04

| ID | Question | Recommendation | Depends on | Status |
|---|---|---|---|---|
| D-33 | What do the first milestone and the first slice contain? | The ten parts and nine steps of the readiness plan. Compared with `MVP_DEFINITION.md` §6, the slice grows: the operator creates the organization, and the owner signs in by invitation. This removes a contradiction (PA-28). | D-01 | `APPROVED` |
| D-34 | Which server modules? | Seven of the eight suggested names, with "platform" made smaller; **no** "notification" module in the MVP | D-08 | `APPROVED` |
| D-10 | Start Phase 04? | **Not now.** Only after D-01 to D-08, D-20 to D-23, D-25 to D-27, and D-32 to D-34 are decided, the documents are corrected, and the result is checked | All above | `OPEN` |

## 4. Can wait

| ID | Question | Options | Recommendation | Risk if forgotten | Latest point | Status |
|---|---|---|---|---|---|---|
| D-09 | macOS after the pilot (ADR-027) | Confirm; other order | Confirm; the orders already name this sequence | None now | Before macOS work | `DEFERRED` |
| D-11 | Hosted pilot on one server | Yes; installation at the customer | Yes | Late costs | Before hosting is bought | `PROPOSED` |
| D-12 | Launch model (OQ-003) | Hosted; at the customer; both | Decide after the pilot | None now | Before the launch | `OPEN` |
| D-13 | Budget (OQ-018) | Any amount | State an upper limit | Pilot without money for hosting or review | Before the pilot | `OPEN` |
| D-14 | Ownership models of devices (OQ-032) | Confirm; change | Confirm the four models | Unclear rights over private devices | Before the pilot | `PROPOSED` |
| D-15 | Retention and privacy (OQ-015, OQ-027) | Legal advice; own rules | Legal advice | Violation of law | Before the pilot | `OPEN` |
| D-16 | Outside security review by a person | Yes; no | Yes | All reviews so far were made by AI | Before outside devices | `OPEN` |
| D-17 | First market (OQ-002) | Segments of the vision | Decide with pilot customers | Unsuitable pilot | Before the pilot | `OPEN` |
| D-18 | Software deployment and patching (OQ-031, OQ-034) | MVP; Release 2 | Release 2 | Larger MVP | After the Windows agent | `OPEN` |
| D-19 | Deadline (OQ-033); role of Guardo (OQ-001) | Any | After the first slice | None now | Any time | `OPEN` |
| D-24 | What happens if an attacker controls an owner account and stops each recovery? | A: written emergency procedure with suspension and the recorded contact. B: no help | A | Organization stays with the attacker | Before the pilot | `OPEN` |
| D-29 | Availability target and alerts for the operator | A: 99% per month without night support, outside check with a message. B: no target | A | Failures and missing backups stay unnoticed | Before the pilot | `OPEN` |
| D-30 | Is the role Read-only Operator needed in the pilot? | Keep; Release 2 | Ask pilot customers; keep until then | Small additional work | Before the pilot | `OPEN` |
| D-31 | What happens if the state after a restore cannot be proven? | A: no device is admitted; all enroll again. B: admit with a warning | A | A: much work in a rare case. B: revoked devices could return | Before the pilot | `PROPOSED` |

## 5. Short form of an answer

Use the text in `docs/product/PRODUCT_OWNER_DECISION_PACKET.md` §9.

This permits only the correction of the documents. It does **not** start Phase 04; D-10 needs its own answer.
