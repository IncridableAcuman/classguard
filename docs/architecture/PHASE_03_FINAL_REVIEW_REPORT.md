# ClassGuard — Phase 03 Final Review Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Result | **CONDITIONALLY READY** |

The basic structure can be approved. **The architecture must not be built as it is written now.** The status "READY FOR PRODUCT OWNER REVIEW" in `PHASE_03_REPORT.md` was too positive.

## 1. Conditions

1. The Product Owner decides D-01 to D-09 (`PRODUCT_OWNER_DECISION_REGISTER.md`).
2. The approved corrections are entered in the requirements and architecture documents.
3. The changed documents are checked again. Only then can the start of Phase 04 be approved.

## 2. Preflight

| Check | Result |
|---|---|
| Branch and commit | `main`, `e7ce375`; nothing was committed or pushed |
| `MVP_DEFINITION.md` | Exists; `PROPOSED` |
| `PHASE_03_REPORT.md` | Exists |
| `PHASE_02_FINAL_REVIEW_REPORT.md` | **Does not exist.** A final review of Phase 02 was never carried out. This review covers only those requirements that affect the architecture. |
| Phase 01 reports | Audit, corrections, cleanup, decisions, finalization exist |
| Phase 02 audit report | Does not exist, only `PHASE_02_REPORT.md` |

## 3. Main results

| Topic | Result |
|---|---|
| Structure: one server, one database, one agent | Suitable |
| Server language | Go 3.75, Java 3.65 of 5: practically equal. The experience of the developer decides. |
| Security review | 30 findings: 1 critical, 13 high, 13 medium, 3 low |
| Earlier 11 findings | 2 replaced (F-01, F-09), 9 confirmed, some of them extended |
| Corrections | 44 changes to requirements, stories, and tests; 21 new tests; 23 changes to the architecture |

**Most important defects**

- After loss of the server, nobody could sign in, because one key is not in the backup (AR-01).
- A database backup can finish without an error and contain no rows (AR-03, tested).
- The database accounts do not work as described (AR-06, tested).
- The operator could take over an owner account during a suspension (AR-10).
- Turning on the firewall can still lock out administrators (AR-08).

## 4. Can every MVP requirement be implemented?

**Yes, but not all with the present design.**

| Requirement | Problem | Finding |
|---|---|---|
| NFR-REL-002 Backup and restore | Keys, accounts, and state are incomplete | AR-01 to AR-03, AR-22 |
| FR-MON-002, NFR-SCALE-002 | Waiting times do not fit | AR-12 |
| FR-AUD-002 | Recalculated chain is not found | AR-15 |
| FR-AGENT-011 | File cannot be read by normal users | AR-28 |
| FR-ORG-004 and all sign-in functions | Database accounts | AR-06 |
| FR-DEV-005, FR-AGENT-010 | Removal under service restrictions is not worked out | AR-13 |
| FR-IAM-006 | Link and password reset are missing | AR-10 |

The statement in `ARCHITECTURE_REQUIREMENTS_MAPPING.md` §3 that no test is impossible was **wrong**: AT-051, AT-059, AT-073, AT-088, and AT-093 would fail.

## 5. Environment

### Verified on this computer

| Item | Fact |
|---|---|
| System | Ubuntu 24.04.3 LTS, kernel 7.0.0-44, 8 processor threads, 7.7 GB memory, 136 GB free disk |
| Go | 1.26.0. The newest version is 1.27.5; an update is needed. |
| Java | OpenJDK 21.0.13.1; Maven and Gradle are installed |
| PostgreSQL | 18.1; server programs of versions 15 and 16 are also installed |
| Node.js | 24.13.0 |
| Docker | 29.1.5, running; Podman is installed |
| Virtual machines | QEMU and KVM can be used; the software TPM (`swtpm`) is missing |
| Windows test environment | **Not available.** No Windows image was found. Windows 11 needs 4 GB of memory and a TPM. |
| SSH | Active, also through `ssh.socket` |

### Assumptions

| Item | Why not verified |
|---|---|
| Experience of the developer | Only project files were counted: 5 with Spring Boot, 3 with Go, 2 with React |
| 4 GB server is enough for 1,000 devices | No program exists |
| Java meets the TLS design | Tested only with Go |
| Behavior of Windows, macOS, and the service restrictions | No test system |
| Prices, legal rules, pilot customers | Outside this review |

## 6. Validation

| Check | Result |
|---|---|
| 12 architecture documents | Checked for contradictions; 23 passages need changes |
| References to ADRs, requirements, tests, components | No undefined reference |
| 79 requirements | All have a component; §4 shows where the design is insufficient |
| 100 acceptance tests | All have a method; 5 would fail |
| Diagrams | All 13 parse without error; the layout was not checked |
| Module dependencies | No circular dependency |
| Database ownership | Areas have one owner each; accounts are insufficient (AR-06) |
| Security enforcement | Gaps in §3 and §4 |
| Current text of each proposed change | Found in the named file |
| Phase 01, Phase 02, and earlier Phase 03 documents | Unchanged |

## 7. Limits of this review

- The independent reviewer is an AI model, like the author. An outside review by a person is still necessary.
- Experiments covered only PostgreSQL row rules, `pg_dump`, and TLS with Go. They ran outside the project and were deleted or are temporary.
- The corrections are proposals and were not tested.

## 8. Next step

The Product Owner answers the decision register. Phase 04 has not been started.
