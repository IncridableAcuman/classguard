# ClassGuard — Product Owner Decisions D-82 to D-97: Entry Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Source | Instruction of the Product Owner "Product Owner Decisions Registration & M1 Final Readiness Gate", answering `PHASE_04_NEXT_GATE_REPORT.md` §2 |
| Entered in | `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` §1.7 |
| Changelog | CH-551 to CH-595 (`PHASE_04_DECISION_ENTRY_CHANGELOG.md` §13) |
| State | **None of the decisions is final.** No NOT VERIFIED point was verified. Nothing was built, run, or tried. |

## 1. IDs

The last ID used before this step was D-81 (register §1.6). D-82 was not used anywhere except as the proposed next ID in `PHASE_04_OPEN_QUESTIONS_DECISION_PACKAGE.md` and `PHASE_04_NEXT_GATE_REPORT.md`. The decisions were given D-82 to D-97 in the order of the instruction, without gaps.

| Point | ID | Earlier state | New state |
|---|---|---|---|
| ADR-001 | D-82 | `PROPOSED`; recommended with conditions | `APPROVED WITH CONDITIONS` |
| ADR-002 | D-83 | Same | `APPROVED WITH CONDITIONS` (server) |
| ADR-004 | D-84 | Same | `APPROVED WITH CONDITIONS` |
| ADR-006 | D-85 | Same | `APPROVED WITH CONDITIONS` |
| ADR-009 | D-86 | Same | `APPROVED WITH CONDITIONS` (console and local test TLS) |
| ADR-026 | D-87 | Same | `APPROVED WITH CONDITIONS` |
| ADR-005 | D-88 | `PROPOSED`; recommended `REVISE` | Revision accepted; ADR-005 core `PROPOSED`; ADR-005A created |
| ADR-024 | D-89 | `PROPOSED`; recommended option A | `DEFERRED` |
| OQ-1 | D-90 | `OPEN` | Variant B, `APPROVED WITH CONDITIONS` |
| OQ-2 | D-91 | `OPEN` | Variant A, `APPROVED` |
| OQ-3 | D-92 | `OPEN` | Variant D, `APPROVED WITH CONDITIONS` |
| OQ-4 | D-93 | `OPEN` | Variant B, `APPROVED WITH CONDITIONS`; L-1 to L-3 NOT VERIFIED |
| OQ-5 | **none** | `OPEN` | Answered by **D-72**; text of `DATABASE_ARCHITECTURE.md` §3 aligned (CH-574) |
| OQ-6 | D-94 | `OPEN` | Variant B, `APPROVED WITH CONDITIONS` |
| OQ-7 | D-95 | `OPEN` | Variant A, `APPROVED WITH CONDITIONS` |
| OQ-8 | **none** | `OPEN` | Answered by **D-89** |
| OQ-9 | D-96 | `OPEN` | Variant A, `APPROVED` |
| A-26 | D-97 | Risk | Direction `APPROVED`; nothing done |

## 2. Decisions

The register holds the short form. The full form:

| ID | Context | PO decision | Conditions | Scope | Related | History |
|---|---|---|---|---|---|---|
| D-82 | B-2 | ADR-001 approved with conditions | Permitted module links written in part 1 before the module check; no link permitted by default | M1 part 1 onward | ADR-001; NFR-MAINT-003; AT-086 | New (CH-552); ADR status CH-555, CH-563 |
| D-83 | B-2 | ADR-002 approved with conditions | Server only; agent before M3; Java version and distribution checked at the start and the distribution named; no version change without a check | M1 | ADR-002; D-03, D-04, D-32; NFR-SEC-008; AT-086 | New (CH-552); CH-556, CH-564 |
| D-84 | B-2, A-4 | ADR-004 approved with conditions | A-4 corrected: 18.1 is the `psql` client, not the server in the container | M1 parts 3 to 5 | ADR-004; D-81; AT-099, AT-107 | New (CH-552); CH-557, CH-565, CH-571 |
| D-85 | B-2 | ADR-006 approved with conditions | OQ-6, OQ-7 first; NV-6 before part 7; NOT VERIFIED until then | M1 parts 3, 4, 7 | ADR-006; AT-107, AT-193 | New (CH-552); CH-559, CH-567 |
| D-86 | B-2 | ADR-009 approved with conditions | Only console TLS and local test TLS in M1; agent TLS M3; production TLS D-35 | M1 parts 1, 5 | ADR-009; NFR-SEC-001; AT-080 | New (CH-552); CH-560, CH-568, CH-572 |
| D-87 | B-2 | ADR-026 approved with conditions | One repository; local commands; CI from M2; no CI workflow in M1 | M1 | ADR-026; D-45; NFR-MAINT-001; AT-086 | New (CH-552); CH-562, CH-570 |
| D-88 | `REVISE` | Revision of ADR-005 accepted | ADR-005A rules not final; each with its own state; D-64, D-72 in their real states; database text aligned only; trials not written as approved | M1 part 3 onward | ADR-005, ADR-005A; AT-107, AT-121, AT-180, AT-193 | New (CH-552); CH-558, CH-566, CH-573 to CH-575, CH-592 |
| D-89 | A-24, OQ-8 | ADR-024 option A, deferred | Judged before part 8; one route `/health` (AT-099); no OpenAPI file in parts 1 to 5 | M1 parts 1 to 5 | ADR-024; NFR-OBS-002; AT-099 | New (CH-552); CH-561, CH-569 |
| D-90 | OQ-1 | Variant B | New test authority each run; outside the repository; never in a trust store; never production; key never in the repository | M1 part 1 | ADR-009; D-79; AT-080 | New (CH-552); CH-579, CH-581, CH-588 |
| D-91 | OQ-2 | Variant A | No plain port and no redirect port; HTTPS only, also `/health`; no fallback to HTTP | M1 | NFR-SEC-001; AT-080, AT-099 | New (CH-552); CH-572, CH-579, CH-581, CH-582 |
| D-92 | OQ-3 | Variant D | Part 3: roles, audit schema, rights, AT-193 in a separate test database; functions with the tables in part 7; bounds not otherwise redrawn | M1 parts 3, 7 | D-72, D-80; FR-AUD-004/11; AT-180, AT-193 | New (CH-552); CH-576, CH-577, CH-584 to CH-587 |
| D-93 | OQ-4 | Variant B | One random file per account outside the repository; no default; never in logs or git; least file rights; separate credentials; separate backup handling | Local development | D-81; NFR-SEC-003 | New (CH-552); CH-579 to CH-581 |
| D-94 | OQ-6 | Variant B | Own program, own entry point; no migration at server start; own account; result checked; server waits for the migration | M1 part 4 | ADR-006; AT-107 | New (CH-552); CH-574, CH-578, CH-589 |
| D-95 | OQ-7 | Variant A | Real change files of parts 3 and 4, with responsibility, part, order, recovery, rights, tests | M1 parts 3, 4 | ADR-006; AT-107 | New (CH-552); CH-578, CH-589 |
| D-96 | OQ-9 | Variant A | One route `/health`; no `/readiness`, no `/live`; over TLS | M1 part 5 | NFR-OBS-002; AT-099 | New (CH-552); CH-583, CH-590 |
| D-97 | A-26 | Encrypted archive now; local commit later; push after the privacy check | Separate permissions for commit and push; a commit is not a backup | Documents | ADR-026; D-45 | New (CH-552); CH-593 |

## 3. Points made precise

| Point | Where |
|---|---|
| OQ-1: lifecycle of test authority and server certificate, removal, no trust store, check by the test client | `SECURITY_ARCHITECTURE.md` §6.1 |
| OQ-2: HTTPS only, no fallback | SRS NFR-SEC-001, §6.4; `SECURITY_ARCHITECTURE.md` §6.1; `DEPLOYMENT_ARCHITECTURE.md` |
| OQ-3: objects of part 3, roles and rights, no parent table in part 3, functions of part 7, order of Liquibase, objects of AT-193 | `DATABASE_ARCHITECTURE.md` §3.3; readiness plan §1.1 |
| OQ-4: rules and NOT VERIFIED points L-1 to L-3 | `SECURITY_ARCHITECTURE.md` §6.2 |
| OQ-5: owner of the tables | `DATABASE_ARCHITECTURE.md` §3 (row "Migration") |
| OQ-6, OQ-7: program, change files 1 and 2, order, recovery, rights, tests | `DATABASE_ARCHITECTURE.md` §6 |
| OQ-9: one route | SRS §6.4; readiness plan part 5 |
| A-26: process | `PHASE_04_DOCUMENT_BACKUP_OPTIONS.md` §5 |

## 4. Differences found and how they are handled

| No. | Difference | Handling |
|---|---|---|
| F-1 | The row "Tests in M1" of §3.1 had been cut off from its table when §3.2 was added in the K-22/K-23 round (a defect of the author) | Moved back into the table (CH-577, CH-594) |
| F-2 | "Setup of the accounts" and "Early lookups" stood under §3.2 instead of §3 | New heading §3.4, text unchanged (CH-595) |
| F-3 | Readiness versus liveness: `/health` answers 503 when the database is down (AT-099). A restart tool that reads it as "not alive" would restart a server that is healthy itself. M1 has no such tool, and the method for operation is `OPEN` (D-35). | Recorded; no route added (D-96) |
| F-4 | Whether D-88 is also the final judgment of the ADR-005 core, which D-10 needs for part 3 | `OPEN`; question AQ-1 of the authorization report |
| F-5 | The separate test database of D-92 shares roles with the product database if both are in one PostgreSQL instance (assumption NV-10) | Own test role names, removed afterwards (`DATABASE_ARCHITECTURE.md` §3.3); question AQ-2 |
| F-6 | D-83 demands that the Java distribution be named; D-32 names Temurin, and the installed runtime is "OpenJDK 21.0.13.1" from an unknown distribution | `OPEN`; question AQ-3 |

## 5. Unchanged

D-10 (both answers), D-33, D-35, D-52 v2, D-67, D-68, D-69, D-77, K-6 to K-11, K-22, K-23, K-24, F3 and C-1, and all earlier history. ADR-010, 012, 013, 014, 015, 025 stay `PROPOSED`. Earlier reports were not changed, except for the pointers named in the changelog.
