# ClassGuard — Product Owner Decisions: D-10 and Q-1 to Q-4

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Source | Instruction of the Product Owner, "M1 Decisions Finalization & ADR Approval Gate", answering `PHASE_04_FOUNDATION_IMPLEMENTATION_REPORT.md` §11 and §12 |
| Entered in | `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` §1.6 (new), §2 (D-10 row kept with both answers), §3; readiness plan §1, §1.1, §3, §8; `DATABASE_ARCHITECTURE.md` §3.1; `ARCHITECTURE_DECISION_RECORDS.md` (pointer only) |
| Changelog | CH-535 to CH-547 (`PHASE_04_DECISION_ENTRY_CHANGELOG.md` §11) |
| State | **None of these decisions is final. No code is permitted before the ADR approval gate is closed.** |

The questions Q-1 to Q-4 received the new IDs D-78 to D-81, so that the register keeps one kind of ID for decisions.

## 1. Decisions

| ID | Question | Before | Now | Conditions |
|---|---|---|---|---|
| D-10 | May Phase 04 start? | `OPEN`: "not permitted for now" (kept as history) | `APPROVED WITH CONDITIONS`: M1 parts 1 to 5 only | Order and bounds of the parts unchanged; no move to parts 6 to 10; nothing that depends on a decision record without its final judgment; no security decision without approval is built on an assumption; frontend not in M1; production decisions open; no commit or push |
| D-78 (Q-1) | Frontend foundation in M1? | Open question | **Rejected** | No React foundation or web console in M1; Node.js and frontend dependencies not installed for M1; the frontend starts after a separate decision; D-33 unchanged |
| D-79 (Q-2) | TLS with a local test authority in part 1? | Open question | `APPROVED WITH CONDITIONS` | Isolated development and test environment only; the private key of the test authority is never in the repository; no production certificates or TLS configuration; TLS tests must really run later; console and agent TLS are not mixed; only for M1 |
| D-80 (Q-3) | Partition account in part 3? | Open question | `APPROVED WITH CONDITIONS` | Own owner role and login account; least rights; `EXECUTE` removed from `PUBLIC`; safe `search_path`; separate from Liquibase and application accounts; login account never a member of the owner; no superuser. NV-1 to NV-6 stay **NOT VERIFIED** until AT-193 and its tests have run |
| D-81 (Q-4) | What runs in Docker Compose? | Open question | `APPROVED` | PostgreSQL in Docker Compose; server in a local JVM; no frontend, no agent in M1; no server or frontend service in Compose; production by D-35 |

## 2. Consequences

| Consequence | Where |
|---|---|
| The first answer to D-10 stays readable in the register and in the changelog | Register header, §1.6, §2, §3; CH-536 to CH-539 |
| The readiness plan §8 row 7 shows the conditional permission; row 6 (final approval of the records) stays open | CH-540, CH-541 |
| The `PROPOSED` status of every decision record is unchanged | `ARCHITECTURE_DECISION_RECORDS.md` |
| `PHASE_04_FOUNDATION_IMPLEMENTATION_REPORT.md` is a report of its time; it is not changed | — |

## 3. Open points related to these decisions

| No. | Point | Decision |
|---|---|---|
| OQ-1 | Where the key of the test authority is kept outside the repository | D-79 |
| OQ-2 | Plain-HTTP redirect of the console in M1, or no plain port | D-79, NFR-SEC-001 |
| OQ-3 | Partition functions in part 3 before the audit tables of part 7 exist | D-80 |
| OQ-4 | Administrator credential of the local database without a secret in the repository | D-81 |

Details: `PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md`.

## 4. Unchanged

D-35, D-52 v2, D-67, D-68, D-69, D-77, K-6 to K-11, K-22, K-23, K-24, F3 and C-1, and B-2 stay as they were. Nothing was marked final or passed.
