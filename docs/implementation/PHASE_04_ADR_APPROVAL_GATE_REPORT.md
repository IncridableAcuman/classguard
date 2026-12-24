# ClassGuard — Phase 04: ADR Approval Gate for M1 Parts 1 to 5

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Final status** | **`READY FOR PRODUCT OWNER ADR REVIEW`** |
| Meaning | The decisions are entered, the eight records are assessed, and the readiness of parts 1 to 5 is shown. **No code is permitted**, because no record has its final judgment (D-10, second answer). This is not `READY FOR IMPLEMENTATION`. |
| Nature | Documents only. No code, dependency, Gradle wrapper, schema, migration, Docker Compose file, or configuration was created. No test or PostgreSQL experiment was run. Nothing is marked final or passed. |

## 1. Decisions entered

| ID | Decision | Status |
|---|---|---|
| D-10 | M1 parts 1 to 5 only, with conditions; the first answer ("not permitted for now") is kept | `APPROVED WITH CONDITIONS` |
| D-78 | Q-1: no frontend in M1 | `REJECTED` (the request) |
| D-79 | Q-2: local TLS with a test authority in part 1 | `APPROVED WITH CONDITIONS` |
| D-80 | Q-3: partition account in part 3; NV-1 to NV-6 stay NOT VERIFIED | `APPROVED WITH CONDITIONS` |
| D-81 | Q-4: PostgreSQL in Docker Compose, server in a local JVM | `APPROVED` |

Details: `PHASE_04_PRODUCT_OWNER_DECISIONS_UPDATE.md`; register §1.6.

## 2. Decision records

Full assessment: `docs/architecture/ADR_M1_APPROVAL_ASSESSMENT.md`. These are recommendations only; every record stays `PROPOSED`.

| ADR | Recommendation | Needed before |
|---|---|---|
| ADR-001 | APPROVE | Part 1 |
| ADR-002 | APPROVE (server); agent part again before M3 | Part 1 |
| ADR-004 | APPROVE; wording fix A-4 | Part 3 |
| ADR-005 | **REVISE:** split the core from the unfinished proposals; correct A-5a and A-5b; answer A-5c | Part 3 |
| ADR-006 | APPROVE; state the packaging of the separate step (A-6) | Parts 3, 4 |
| ADR-009 | APPROVE for the M1 scope; agent and production parts later | Part 1 |
| ADR-024 | DEFER to part 8, unless `/health` belongs to the OpenAPI file | Part 8 (or part 5) |
| ADR-026 | APPROVE for one repository and the local command; CI with M2 | Part 1 |

## 3. Readiness of parts 1 to 5

Details: `PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md`.

| Part | Status | Needs the Product Owner | Needs more evidence or text |
|---|---|---|---|
| 1 Server start | `BLOCKED BY ADR` | ADR-001, 002, 009, 026; OQ-1, OQ-2 | Versions available; strict name check of Tomcat not tried |
| 2 Configuration | `BLOCKED BY ADR` | ADR-001, 002 | — |
| 3 Database and accounts | `BLOCKED BY ADR`; partition part `NOT VERIFIED` | ADR-004, 005, 006; OQ-3, OQ-4 | NV-1 to NV-6 (AT-193, inside part 3); image of PostgreSQL 18.7 |
| 4 Migrations | `BLOCKED BY ADR` | ADR-006, 004; OQ-6 | Two change files for the "earlier database" test (OQ-7) |
| 5 Health | `BLOCKED BY ADR` | ADR-001, 002, 009; OQ-8 | Readiness route or not (OQ-9) |

## 4. Blockers that remain

| Blocker | Affects |
|---|---|
| B-2: no final judgment of the records | Parts 1 to 5 (eight records), M1 as a whole (also 010, 012, 013, 014, 015, 025) |
| OQ-1 to OQ-9 | Parts 1, 3, 4, 5 |
| Findings A-4, A-5a, A-5b, A-5c, A-6, A-9, A-24, A-26 | Texts of the records |
| NV-1 to NV-6 | Partition part of part 3 |
| K-22, K-23, K-24, D-52 v2, D-77, K-6 to K-11 | Parts 7 and 8 (not permitted) |
| D-67; D-68, D-69, F3 and C-1, D-35 | Slice; pilot |
| No commit permission: the documents exist only on this computer | Everything (risk A-26) |

## 5. Files

| File | Change |
|---|---|
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | Header, §1.6 new, D-10 row with both answers, §3 |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Part 1 (D-79), §1.1 part 3 (D-80), §3 (D-78, D-81), §8 rows 6 and 7 |
| `docs/architecture/DATABASE_ARCHITECTURE.md` | §3.1: D-80 |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | Pointer to the assessment; no status changed |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §11: CH-535 to CH-547 |
| `docs/implementation/PHASE_04_PRODUCT_OWNER_DECISIONS_UPDATE.md` | New |
| `docs/architecture/ADR_M1_APPROVAL_ASSESSMENT.md` | New |
| `docs/implementation/PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md` | New |
| `docs/implementation/PHASE_04_ADR_APPROVAL_GATE_REPORT.md` | New: this report |

The findings A-4 to A-26 were not corrected in the records; they wait for the decision of the Product Owner.

## 6. Git

| | Before | After |
|---|---|---|
| Branch, HEAD | `main`, `e7ce375` | `main`, `e7ce375` |
| Staged | Nothing | Nothing |
| Entries in `git status` | 28 | 28: the changed files lie in the untracked folders `docs/architecture/` and `docs/implementation/` |
| Files outside `docs/` | None | None |

No reset, clean, stash, commit, or push. A copy of `docs/` before this step is kept outside the repository.

## 7. Decisions needed from the Product Owner

1. Final judgment of ADR-001, 002, 004, 006, 009, 026 (recommended: approve).
2. ADR-005: accept the revision (split into core and proposals), then judge the core.
3. ADR-024: defer to part 8, or include `/health` in the OpenAPI file.
4. Answers to OQ-1 to OQ-9, at least OQ-3 (partition functions before the audit tables) and OQ-4 (local administrator credential).
5. Whether the findings A-4 to A-26 are corrected in the texts.
6. Permission to commit the documents, or another copy outside this computer.

After 1 to 4: a new gate, where a part with all its records judged may be built. That gate is not part of this step.
