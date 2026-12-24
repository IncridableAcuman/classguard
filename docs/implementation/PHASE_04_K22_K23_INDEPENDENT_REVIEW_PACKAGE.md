# ClassGuard — Independent Review Package: K-22, K-23, Partition Rules

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| For | A reviewer who has **not** seen the conversation in which these texts were written |
| Rights of the reviewer | **Read only.** Do not change, create, move, or delete any file. Do not run builds, tests, databases, or commands that write. Report findings as text to the Product Owner. |
| State of the texts | All `PROPOSED`. K-22, K-23, K-24 `OPEN`. D-52 v2, D-75, D-77 `APPROVED WITH CONDITIONS`, not final. D-10 `OPEN`: no code exists. **No test has ever been run.** |

## 1. What ClassGuard is (short)

A device management service: one Java/Spring Boot server with PostgreSQL. Sign-in uses the sign-in name of an organization, an address, and a password (Argon2id, at most 4 calculations at a time). Audit records are kept per organization in a hash chain. The first milestone (M1) runs only locally with invented data.

## 2. Files to read

| Priority | File | Parts |
|---|---|---|
| 1 | `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` | All: the subject of the review |
| 1 | `docs/requirements/SRS.md` | FR-IAM-001 (criteria 5 to 8), FR-IAM-003, FR-IAM-004, FR-AUD-001, FR-AUD-004 (criteria 1 to 12), §6.1 (codes), §7.1 (SignInFailure, OperationalRecord), §11.3 |
| 1 | `docs/architecture/DATABASE_ARCHITECTURE.md` | §3 (accounts and rights), §3.1, §3.2, §5.1 |
| 1 | `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | §1.1 (D-36), §1.2 (D-52 v1, D-50, D-55, D-58), §1.3 (D-60 to D-66, K-1 to K-17), §1.4, §1.5, §2 |
| 2 | `docs/requirements/ACCEPTANCE_TESTS.md` | §3.1 (AT-141 to AT-183), §4 (AT-184 to AT-193) |
| 2 | `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-005, ADR-014, ADR-015, ADR-025 |
| 2 | `docs/architecture/OBSERVABILITY_AND_OPERATIONS.md` | §3, §3.1, §3.2 |
| 2 | `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | §1, §1.1, §8 |
| 3 | `docs/implementation/PHASE_04_D75_K21_DECISIONS_REPORT.md`, `PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` | Background of D-70 to D-77 |
| 3 | `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §8 to §10 (CH-366 to CH-534): old and new texts |
| 3 | `docs/implementation/PHASE_04_FINAL_IMPLEMENTATION_GATE_REPORT.md` | Earlier findings C-1, C-2, H-1 to H-10 (still valid) |

## 3. Decisions and requirements in scope

| ID | Content in short | State |
|---|---|---|
| D-36 | Refused sign-in: always the same 401; at overload D-52 first | `APPROVED` |
| D-52 v1 | Overload: 503 for all sign-in requests, before 401 | `APPROVED` |
| D-52 v2 | v1 + storage state (D-66) + time exception (D-62) | With conditions |
| D-66 | Storage nearly used up: 503 for every sign-in before any check | With conditions |
| D-72 | Audit tables divided by month; partition account; failed creation → safe S | With conditions |
| D-75 | F1 levels N, S, Z (FR-AUD-004/12) | With conditions |
| D-76 | Table for counting full: 503 for every sign-in | With conditions |
| D-77 | K-21: the same 503 for correct and wrong passwords when a needed record cannot be stored (FR-IAM-001/8) | With conditions |
| K-22 | Remaining gap of D-77; four variants, variant 3 recommended (report §2) | `OPEN` |
| K-23 | Base of D-77 in D-52 v2; classification of four 503 causes (report §3) | `OPEN` |
| K-24 | "Present part cannot accept a record → S" versus Z of FR-AUD-004/12 | `OPEN` |

## 4. Technical assumptions made by the author

| No. | Assumption |
|---|---|
| A-1 | The password calculation can run outside any database transaction without weakening the limits, because the attempt row of T1 is already committed |
| A-2 | The counted row per log and 15-minute window can be stored in the same parts and quota as the audit records, so that it fails together with them |
| A-3 | Session and known-browser tables fail together with other tables in nearly all real cases (same database and volume); only table-specific faults remain (R-1) |
| A-4 | The rate of updates of the window row is limited by the 4 parallel password calculations |
| A-5 | A test write that is undone shows that a part accepts rows; free space is covered by the counted quota |
| A-6 | 7 days before the start of the next month is a sufficient safety deadline for one operator |
| A-7 | Every database error in the sign-in path can be mapped to one fixed 503 without a different header or connection handling |
| A-8 | A crash after T2 and before the answer leaves a session that nobody can use and that ends after 30 minutes without activity |

## 5. NOT VERIFIED points

From `DATABASE_ARCHITECTURE.md` §3.2. The PostgreSQL 18 documentation was read; version 18.7 was not checked, and nothing was tried.

| No. | Point |
|---|---|
| NV-1 | Attaching a part needs ownership of the parent and of the new table (read from a summary of `sql-altertable`, not from the text) |
| NV-2 | `DETACH PARTITION ... CONCURRENTLY` cannot run in a transaction block, and therefore not in a function (summary) |
| NV-3 | A table created inside a `SECURITY DEFINER` function is owned by the function owner |
| NV-4 | Which rights and row rules apply when a part is accessed directly instead of through the parent; whether row rules of the parent apply to parts |
| NV-5 | An undone test write inside a function proves that a part can accept records |
| NV-6 | Liquibase works with `SET ROLE` to the partition owner and `INHERIT FALSE` |
| NV-7 | All performance and storage effects of variant 3 (no measurement exists) |

## 6. Open questions for the Product Owner (for context)

1. K-22: variant 3 or another one; accept R-1 and R-2?
2. K-23: decide D-52 v2, D-66, D-76, D-77 together as one "503 family"; new wording for D-36?
3. K-24: S or Z when the present part cannot accept a record?
4. Value of the safety deadline (proposed: 7 days).

## 7. Questions for the reviewer

Answer each with: agree / disagree / cannot judge, the reason, and the file and section.

**K-22**

1. Is there any path in variant 3 where a correct password, a wrong password, and an unknown account still get different answers (status, body, header, cookie, connection, time, or a side effect visible later, such as a count, a known browser, or the end of an earlier session)?
2. Is A-1 correct: can the limits become weaker when the password calculation runs between two transactions?
3. Is the conservative attempt row (counted as a failure until T2) acceptable with D-50 (known browser ends after 5 failures) and D-23?
4. Does the window row (A-2) break the volume limits of D-60, the order of the audit chain, or D-74 (one summary per window)?
5. Are the crash cases in report §2.3 complete and correct?
6. Is R-1 really small, or are there common faults that affect only session tables?
7. Is the timing difference R-2 testable as AT-186 describes?
8. Is variant 4 correctly rejected?

**K-23**

9. Is the classification of the four 503 causes (report §3.2) complete? Is there a fifth cause (for example a refused connection to the database, or overload of the database itself)?
10. Do D-36, D-52 v1, D-52 v2, D-66, D-76, and D-77 contradict each other anywhere beyond what K-23 states?
11. Is the fallback analysis correct: without v2, would the system have to answer 401 (variant 4)?

**Partition rules**

12. Is the deadline rule measurable and testable (AT-190)? Is 7 days sensible?
13. Is the "ready" check (bounds, indexes, row rules, owner, rights, test write) sufficient?
14. Is the return rule to N safe from switching back and forth (AT-192)?
15. K-24: which reading is right, and what does it change for sign-out (K-3, K-16)?

**Privilege model**

16. Can the partition account, the application account, or the Liquibase account change or remove an audit record through the design of `DATABASE_ARCHITECTURE.md` §3.1, directly or through the two functions?
17. Are the functions safe against a hostile `search_path`, a hostile input, and objects created by others in their schema?
18. Is the lock handling of function 1 and function 2 safe for audit writes, given the documented lock levels?
19. Which NOT VERIFIED points (NV-1 to NV-6) could make the model fail, and what would replace it?

**General**

20. Does any document claim that a test passed, or that a decision is final? (It must not.)
21. Do SRS, tests, traceability, ADRs, register, readiness plan, and D-60 specification agree for FR-IAM-001/7, /8 and FR-AUD-004/11, /12?

## 8. Form of the result

One list of findings, each with: number, severity (critical, high, medium, low), file and section, the text concerned, why it is wrong or risky, and a proposed correction. Separate "confirmed in the text" from "assumed". Do not repeat findings that the documents already list as open (K-22, K-23, K-24, NV-1 to NV-7, C-1, C-2) unless something new is found about them.
