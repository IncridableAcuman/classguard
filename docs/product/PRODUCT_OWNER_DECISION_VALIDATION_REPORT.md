# ClassGuard — Product Owner Decision Validation Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Checked | Decision packet, both older decision lists, readiness plan, Phase 02 and Phase 03 final reports, backup review |
| Result | **The packet is ready for the answer of the Product Owner.** |
| Decisions approved | **None** |
| Phase 04 | **Not ready, not started** |

## 1. Summary

| Group | Number | Meaning |
|---|---|---|
| Ready | 9 | Evidence is sufficient, or the open part is a pure choice |
| Ready with a condition | 9 | Can be answered now; the condition stays part of the answer |
| Must stay open | 9 | Information is missing |
| Can be answered at any time | 7 | Not needed for Phase 04 |
| **Total** | 34 |  |

**Valid document for answers:** `docs/product/PRODUCT_OWNER_DECISION_PACKET.md`. The two older lists now point to it.

## 2. Contradictions found

| No. | Contradiction | Solution | State |
|---|---|---|---|
| 1 | The Product Owner names **Liquibase**; the plan named Flyway | Liquibase is entered as target. It worked with PostgreSQL 18.1 in a trial outside the project. | Corrected in packet and plan |
| 2 | D-28 was needed for Phase 04, but no customer data exists | Moved to the group that can wait; stays `OPEN`. Working basis: Windows 11. | Corrected in packet, plan, and newer list |
| 3 | D-32 was offered as final versions, although the set was never built together | Now "proposed target versions" with five conditions | Corrected in packet, plan, and newer list |
| 4 | D-02 depended on D-24, which can wait | Dependency removed | Corrected in the newer list; the packet was already right |
| 5 | D-08 was offered for full approval, although the texts contain known errors | Only the direction can be approved now | Corrected in the packet |
| 6 | D-27 B did not name its limits | Limits and four conditions added (packet §3.6) | Corrected in the packet |
| 7 | CR-43 demands a test with 1,000 devices; D-27 B makes this number a design target | If B is chosen, CR-43 keeps its method but gets a smaller number | Noted in the packet; text after the answer |
| 8 | "Infrastructure: Docker Compose" and ADR-022 (system service without containers) | Assumed: Compose only for local development | **Question to the Product Owner**, not needed for the first milestone |
| 9 | The plan said that Spring Boot with device certificates was not tested | A later trial with 4.2.0 worked | Corrected in the plan |
| 10 | Phase 02 final report names D-28 as necessary; Phase 03 final report names older conditions | Audit reports stay unchanged as history; the packet is valid | Not changed on purpose |
| 11 | ADR-002 names Go for the server; D-03 recommends Java | ADR-002 is rewritten after D-03 | Open until the answer |

After the corrections, numbers and statuses are equal in all three lists, and no circular dependency exists.

## 3. Decisions

### 3.1 Ready

| ID | Question | Recommendation |
|---|---|---|
| D-01 | Is `MVP_DEFINITION.md` the valid scope of the MVP? | Approve, together with the answers to D-21, D-26, and D-27 |
| D-02 | May the reviewed corrections be entered in the requirements? | A, in the wording of `PHASE_02_CORRECTION_REVIEW.md` |
| D-03 | Which language does the server use? | A |
| D-05 | How does the system find the account at sign-in? | A |
| D-21 | Is password reset a new must-have (FR-IAM-009)? | Yes. If time is short, delay the status view for device users (FR-AGENT-011). |
| D-26 | May devices be shown as "being checked" for up to 8 minutes after a server failure? | Yes |
| D-27 | How deep shall copy detection, hourly correction of settings, and the load test with 1,000 devices go? | B |
| D-33 | What do the first milestone and the first slice contain? | A |
| D-34 | Which modules does the server have? | A |

### 3.2 Ready with a condition

| ID | Question | Recommendation | Condition |
|---|---|---|---|
| D-04 | Which language does the agent use? | A | Windows and macOS builds were made but not run. |
| D-06 | Which backup method is used? | A | Direction only. Safe restore is proven before the pilot. |
| D-07 | What happens if turning on the firewall would block remote access? | A; only system services count | Linux first; the Windows part needs a test computer. |
| D-08 | Are the other architecture decisions valid (ADR-001, ADR-003 to ADR-026)? | A | **Direction only.** Corrected texts are shown again for final approval. |
| D-20 | How far may the operator help to recover an owner account? | A | Waiting times are starting values. |
| D-22 | How much data may be lost if the server fails? | A for the pilot | 5 minutes must be proven with real outside storage. |
| D-23 | How are failed sign-ins limited? | A | Numbers are starting values. |
| D-25 | When does a release with a faulty agent version stop? | A | The combined rule must pass AT-120 and AT-127. |
| D-32 | Which target versions are used? | A. The versions become final only after the foundation build and the integration tests pass (§4.4). | **Target versions only**; see §5. |

### 3.3 Must stay open

| ID | Question | Missing information |
|---|---|---|
| D-10 | May Phase 04 start? | Corrected and checked documents |
| D-12 | Which launch model is used (OQ-003)? | Results of the pilot |
| D-13 | What is the budget (OQ-018)? | Amount from the Product Owner |
| D-15 | Which rules apply to retention and privacy (OQ-015, OQ-027)? | Legal advice for the pilot country |
| D-17 | Which market comes first (OQ-002)? | Talks with possible customers |
| D-19 | Is there a deadline (OQ-033), and what is the role of Guardo (OQ-001)? | Decision of the Product Owner; no technical need |
| D-28 | What is the Windows milestone, and is Windows 10 included? | **Operating systems of pilot customers.** Needed before the Windows port. |
| D-29 | Which availability is promised, and how does the operator learn of failures? | Expectation of pilot customers |
| D-30 | Is the role Read-only Operator needed in the pilot? | Need of pilot customers |

### 3.4 Can be answered at any time

| ID | Question | Recommendation |
|---|---|---|
| D-09 | Does macOS come after the pilot (ADR-027)? | Confirm |
| D-11 | Does the pilot run hosted on one server? | A |
| D-14 | Which ownership models of devices are valid (OQ-032)? | Confirm |
| D-16 | Does a person outside the project review security? | Yes, before outside devices |
| D-18 | Do software deployment and patching belong to the MVP (OQ-031, OQ-034)? | Release 2 |
| D-24 | What happens if an attacker controls an owner account and stops each recovery? | A |
| D-31 | What happens if the state after a restore cannot be proven? | A |

### 3.5 Decisions checked again

| ID | Result |
|---|---|
| D-01 | Consistent. Must be answered together with D-21, D-26, and D-27, because they change the scope or a criterion. |
| D-02 | Consistent. Valid are only the texts in `PHASE_02_CORRECTION_REVIEW.md`. Four corrections depend on other answers: CR-01 on D-05, CR-20 on D-07, CR-25 on D-20, CR-29 on D-06 and D-22. |
| D-03 | Sufficient evidence. Device sign-in worked in Spring Boot 4.2.0. |
| D-04 | Direction is sound. Agent service on Windows was not tested. |
| D-08 | Direction only. ADR-002 and ADR-023 change; nine security findings must be corrected. |
| D-27 | B is acceptable for security **only with the four conditions**. It lowers the proof of performance, not the protection of single devices. |
| D-28 | Stays `OPEN`. |
| D-32 | Target versions only. |
| D-33 | Consistent. The slice is larger than in the MVP definition, so that document needs a change after the answer. |
| D-34 | Consistent. Seven modules; tasks and releases are added when updates are built. |

## 4. The 29 findings without text

**None is solved.** For all 29, the text in requirements or architecture is missing. Tests exist only as proposals or must be extended; none was run.

**Before the first slice: 6**

| Finding | Needed for | Document | Test |
|---|---|---|---|
| PA-14: Open console may never time out | M1 | SRS FR-IAM-004 | AT-124 |
| PA-28: First slice is inconsistent about accounts and audit reading | M1 | MVP definition §6; ACCEPTANCE_TESTS §3 | AT-100, AT-074 (part) |
| PA-31: Audit event list is incomplete | M1 | SRS §7.4 | AT-070 |
| PA-48: New tests have no VS-1 mark | M1 | ACCEPTANCE_TESTS §3 | Script check of the table |
| PA-15: First owner invitation cannot be reissued | M2 | SRS FR-ORG-001, §6.3 | AT-132 |
| PA-11: Revoked device may get its credential again by repeating enrollment | M3 | SRS FR-DEV-002 | AT-126 |

M1 is the foundation, M2 organization and sign-in, M3 enrollment. It is simpler to write all six texts before Phase 04.

**Later: 23**

| Latest point | Number | Findings |
|---|---|---|
| Before tasks | 1 | PA-24 |
| Before the second factor | 1 | PA-50 |
| Before several users | 1 | PA-33 |
| Before policies | 4 | PA-16, PA-18, PA-23, PA-36 |
| Before the operations view | 1 | PA-21 |
| Before updates | 1 | PA-47 |
| Before retirement is built | 2 | PA-17, PA-49 |
| Windows port | 1 | PA-07 |
| Before the Windows port (D-28) | 1 | PA-12 |
| Before the pilot | 8 | PA-19, PA-22, PA-27, PA-30, PA-32, PA-34, PA-43, PA-46 |
| With the answers to D-01 and D-27 | 1 | PA-26 |
| After D-30, before the pilot | 1 | PA-35 |

Documents and tests for each finding: packet §6.

## 5. Limits of the target versions (D-32)

Java 21, Spring Boot 4.2.1, Gradle 9.9.4, PostgreSQL 18.7, Liquibase 5.0.5, Go 1.27.5, React 19.3.1, TypeScript 5.9.3.

- **The complete set was not built together.** Trials used partly older versions: Spring Boot 4.2.0, PostgreSQL 18.1, Liquibase 5.0.4, Go 1.26.0.
- **They become final only after** a clean foundation build, migrations on an empty PostgreSQL 18.7, passed integration tests, a repeated certificate trial, and a check for known vulnerabilities.
- **TypeScript 5.9.3** is not the newest line. Whether it still gets security corrections is NOT VERIFIED.
- **Liquibase:** it must not run at the start of the server, because this would need the strong database account there. Usage data must be switched off. The license permits our use as we understand it; this is not legal advice.
- **On the computer:** PostgreSQL 18.1 and Go 1.26.0 are too old. Nothing was updated.

## 6. Architecture direction

Kept ready, **all `PROPOSED`**:

| Part | Direction | Decision |
|---|---|---|
| Server | Java 21 and Spring Boot | D-03 |
| Web console | React and TypeScript | D-08 (ADR-003) |
| Database | PostgreSQL | D-08 (ADR-004) |
| Agent | Go | D-04 |
| Database changes | Liquibase with SQL files | D-32; fits ADR-006 |
| Interface | REST with OpenAPI | D-08 (ADR-024) |
| Infrastructure | Docker Compose for local development | D-08; operation: see §2, no. 8 |
| First system | Linux | D-33 |

## 7. Conditions for Phase 04

1. Answers to the 18 decisions of groups 1 to 4 without D-10.
2. The accepted corrections and the six texts of §4 are entered.
3. The architecture describes the approved technology, and the nine security findings for the slice are corrected.
4. Links and numbers are checked again, and an independent reviewer finds no critical or high error in the parts for the slice.
5. Separate approval of the start (D-10).

**Not needed:** D-28, Windows computer, backup and restore, budget, legal advice. They are needed for the Windows port or the pilot.

## 8. Repository

| Check | Result |
|---|---|
| Branch | `main`, equal to `origin/main`; commit `e7ce375` |
| `git diff --stat` | 12 changed files, 528 lines added, 225 removed; all from Phase 01 |
| `git diff --check` | 2 notes: spaces at the end of a line in `PRODUCT_MISSION_AND_POSITIONING.md:73` and `PRODUCT_VISION.md:78`. They are intended line breaks and were not changed. |
| New files not in Git | 38, including this report |
| Files outside `docs/` | None |
| Numbers and links between documents | No undefined number, no missing document |
| Commit, push, reset, stash, checkout, clean | Not used |

**Changed in this step:** the packet, `PHASE_04_IMPLEMENTATION_READINESS.md`, `PHASE_02_PRODUCT_OWNER_DECISIONS.md`, and `PRODUCT_OWNER_DECISION_REGISTER.md`. **New:** this report. Audit reports, requirements, and architecture were not changed.

| Folder | Changed | New |
|---|---|---|
| `docs/product/` | `COMPETITOR_ANALYSIS.md`, `DEPLOYMENT_MODELS.md`, `DEVICE_LIFECYCLE.md`, `OPEN_QUESTIONS.md`, `PHASE_01_DISCOVERY_REPORT.md`, `PRODUCT_CAPABILITY_MAP.md`, `PRODUCT_MISSION_AND_POSITIONING.md`, `PRODUCT_RISKS.md`, `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md`, `PRODUCT_VISION.md`, `STAKEHOLDER_ANALYSIS.md`, `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` | `MVP_DEFINITION.md`, `PHASE_01_AUDIT_REPORT.md`, `PHASE_01_CLEANUP_REPORT.md`, `PHASE_01_CORRECTIONS_REPORT.md`, `PHASE_01_FINALIZATION_REPORT.md`, `PHASE_01_PRODUCT_OWNER_DECISIONS_REPORT.md`, `PRODUCT_OWNER_DECISION_PACKET.md`, `PRODUCT_OWNER_DECISION_VALIDATION_REPORT.md` |
| `docs/requirements/` | — | `ACCEPTANCE_TESTS.md`, `PHASE_02_CORRECTION_REVIEW.md`, `PHASE_02_FINAL_REVIEW_REPORT.md`, `PHASE_02_INDEPENDENT_AUDIT_REPORT.md`, `PHASE_02_MISSING_REQUIREMENTS.md`, `PHASE_02_PRODUCT_OWNER_DECISIONS.md`, `PHASE_02_REPORT.md`, `PHASE_02_TRACEABILITY_AUDIT.md`, `REQUIREMENTS_TRACEABILITY.md`, `SRS.md`, `USER_STORIES.md` |
| `docs/architecture/` | — | `AGENT_ARCHITECTURE.md`, `ARCHITECTURE_DECISION_RECORDS.md`, `ARCHITECTURE_REQUIREMENTS_MAPPING.md`, `BACKEND_ARCHITECTURE.md`, `BACKUP_RESTORE_SECURITY_REVIEW.md`, `COMMUNICATION_ARCHITECTURE.md`, `DATABASE_ARCHITECTURE.md`, `DEPLOYMENT_ARCHITECTURE.md`, `OBSERVABILITY_AND_OPERATIONS.md`, `PHASE_03_FINAL_REVIEW_REPORT.md`, `PHASE_03_REPORT.md`, `PRODUCT_OWNER_DECISION_REGISTER.md`, `REQUIREMENTS_CORRECTION_PROPOSAL.md`, `SECURITY_ARCHITECTURE.md`, `SECURITY_REVIEW_FINDINGS.md`, `SYSTEM_ARCHITECTURE.md`, `TECHNOLOGY_COMPARISON.md`, `THREAT_MODEL.md` |
| `docs/implementation/` | — | `PHASE_04_IMPLEMENTATION_READINESS.md` |

**Risk:** all work since the first commit exists only on this computer.

## 9. Answer of the Product Owner

The text to copy is in packet §9. It approves neither D-28 nor Phase 04.
