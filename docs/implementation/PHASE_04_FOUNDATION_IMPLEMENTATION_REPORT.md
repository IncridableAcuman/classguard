# ClassGuard — Phase 04 Foundation: Preflight Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Final status** | **`BLOCKED`** |
| Reason | D-10 is `OPEN` ("Not permitted for now", `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` §2). The instruction says that, while D-10 is `OPEN`, no code is written and only this report is created. |
| Work done | Preflight only: documents and git state were read, and installed tool versions were read with version commands. **No code, dependency, build configuration, migration, Docker file, or configuration was created or changed. No build or test was run.** |

## 1. D-10 and permission

| Check | Result |
|---|---|
| Place of the register | `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. The instruction names `docs/product/PRODUCT_OWNER_DECISION_REGISTER.md`; that file does not exist. |
| D-10 | `OPEN`. Question "May Phase 04 start?", answer "**Not permitted for now.**", latest point "After the conditions in the readiness plan §8". The register header also says "Phase 04: **Not permitted (D-10)**". |
| §3 of the register | "**Nothing** permits code, dependencies, a database schema, or the start of Phase 04." |
| Gate report | `PHASE_04_FINAL_IMPLEMENTATION_GATE_REPORT.md`: total `BLOCKED`; M1 parts 1 to 5 "Not authorized. No known design blocker." (B-1, B-2) |
| Consequence | Steps 3 to 6 of the instruction (backend, frontend, local development, validation) were **not performed**. |

## 2. Git state (read only)

| Item | State |
|---|---|
| Branch | `main` |
| HEAD | `e7ce375` "computer guard project" |
| Staged | Nothing |
| Modified (tracked) | 12 files in `docs/product/` (unchanged since the start of these sessions) |
| Untracked | `docs/architecture/`, `docs/implementation/`, `docs/requirements/`, and 13 files in `docs/product/` |
| Files outside `docs/` | **None**, neither tracked nor untracked. No existing build, code, or configuration can be reused. |

No reset, clean, stash, commit, or push was used.

## 3. Created and changed files

| File | Change |
|---|---|
| `docs/implementation/PHASE_04_FOUNDATION_IMPLEMENTATION_REPORT.md` | **Created:** this report |
| Any other file | **Not changed** |

## 4. Backend architecture (planned, not built)

From the approved and proposed documents; nothing exists yet.

| Topic | Source | State |
|---|---|---|
| Modular monolith, Java 21, Spring Boot | D-03, D-34, ADR-001, ADR-002 | Decisions `APPROVED`; ADRs `PROPOSED` (D-08: direction only) |
| Modules: identity, organization, audit, platform (technical basis only), device, enrollment, policy | D-34; readiness plan §2 | `APPROVED`. The instruction lists platform, organization, identity, device, audit; enrollment and policy come later. `notification` is not created. |
| M1 parts 1 to 10 and their order | D-33; readiness plan §1 and §1.1 | `APPROVED`; additions of D-71 not final |
| Liquibase separately, own account, never at server start | D-32, ADR-006 | `APPROVED` / `PROPOSED` |
| Accounts of part 3 (application, migration, retention, operator command, function owner; partition owner and account from D-72) | `DATABASE_ARCHITECTURE.md` §3, §3.1 | `PROPOSED`; partition points NOT VERIFIED |

## 5. Frontend architecture

**Not part of M1.** The readiness plan §1 says "**Not in M1:** devices, agent, web console, …", and §3 says "React, Go, and their tools are not installed for M1." The console starts with M2 (readiness plan §6, "M2 organization and sign-in in the console"). The frontend foundation in the instruction is therefore **outside the approved scope of D-33** (open question Q-1).

## 6. Docker Compose

Approved only for local development (register §1, ADR-022). Readiness plan §3: "Runs the local database; the server runs directly." No file was created. Production and installation at a customer stay `OPEN` (D-35).

## 7. Dependency versions

Approved **target** versions (D-32), not final; nothing was installed.

| Tool | Target (readiness plan §3) | Installed (read on 2026-12-24) |
|---|---|---|
| Java | 21 (Temurin) | OpenJDK 21.0.13.1 |
| Spring Boot | 4.2.1 | — |
| Gradle | 9.9.4 through the wrapper with checksum | 4.4.1 (system; unusable, as the plan says) |
| PostgreSQL | 18.7 | `psql` 18.1 (client) |
| Liquibase | 5.0.5 (through Spring Boot) | — |
| Node.js | 24 | 24.13.0 (npm 11.6.2) |
| Go | 1.27.5 (slice) | 1.26.0 |
| Docker Compose | — | 5.0.1 |

The plan says that versions are read again on the first day of Phase 04.

## 8. Start instructions

None: nothing exists that can be started.

## 9. Tests

| Test | State |
|---|---|
| Backend compile, unit tests | **Not run**: no code (D-10) |
| Frontend typecheck, lint, tests, build | **Not run**: no code (D-10; Q-1) |
| Docker Compose validation | **Not run**: no file |
| Acceptance tests | **None run, none passed** |

## 10. Security limits

- No secret, `.env`, token, password, or key was created.
- No bypass, test switch, or fake sign-in exists.
- The second factor bypass of the separate test build (D-44) exists only as a requirement.

## 11. Missing decisions and permissions

### 11.1 Before any code (M1 parts 1 to 5)

| No. | Needed | Owner |
|---|---|---|
| P-1 | **D-10:** permission to start, and for which parts | Product Owner |
| P-2 | **B-2:** final judgment of ADR-001, 002, 004, 005, 006, 009, 024, 026 (D-08 approved only the direction) | Product Owner |
| P-3 | Permission to add dependencies and the Gradle wrapper (register §3) | Product Owner (part of D-10) |
| P-4 | Answers to Q-1 to Q-4 (§12) | Product Owner |

### 11.2 Before M1 parts 6 to 9

ADR-010, 012, 013, 014, 015, 025 (B-2); K-22, K-23, K-24; D-52 v2 and D-77 final or not; independent review of the changed texts (packages exist, review not done); the NOT VERIFIED PostgreSQL points (AT-193) before the partition account of part 3.

### 11.3 Later, unchanged

D-67 (slice); D-68, D-69, F3 without technical proof (C-1), D-15, D-35 (pilot).

### 11.4 Risk outside the plan

All documents exist only on this computer; most are not in git. A commit needs permission.

## 12. Open questions about the instruction

| No. | Question | Why |
|---|---|---|
| Q-1 | Should the frontend foundation be built in M1 although D-33 excludes the web console from M1? This would be a change of scope that the Product Owner must approve. | The instruction asks for it; readiness plan §1 and §3 exclude it |
| Q-2 | Should M1 part 1 include TLS with a local test authority, as the plan demands? | The instruction does not name TLS; readiness plan §1, part 1, does (D-44) |
| Q-3 | M1 part 3 sets up all database accounts, and after D-71 and D-72 also the partition owner and account. The instruction says not to implement the partition privilege model. Is part 3 then built without them, and the partition account added later? | Conflict between the instruction and §1.1 of the readiness plan |
| Q-4 | Does Docker Compose run only PostgreSQL? | The instruction allows backend and frontend services "if needed"; the plan says the server runs directly |

## 13. Recommendations for the next step

1. The Product Owner decides D-10. The smallest safe start, as the gate report proposes: **M1 parts 1 to 5 only** (server start with TLS, configuration, database connection and accounts, migrations, health), with no business code.
2. Before that: final judgment of the eight decision records of B-2 for parts 1 to 5.
3. Answer Q-1 to Q-4. If the frontend shall start early, record it as a change of D-33.
4. Run the independent reviews that are already prepared (`PHASE_04_D60_INDEPENDENT_REVIEW_PACKAGE.md`, `PHASE_04_K22_K23_INDEPENDENT_REVIEW_PACKAGE.md`).
5. Permit a commit of the documents, or make a copy outside this computer.
6. After permission: read the versions again (readiness plan §3), then build part 1, then validate. Nothing of this has been started.

## 14. Final gate

**`BLOCKED`.** Missing: D-10 (P-1) and the decision records of B-2 (P-2). No core and no foundation work was started; D-10 was not extended; nothing was committed or pushed.
