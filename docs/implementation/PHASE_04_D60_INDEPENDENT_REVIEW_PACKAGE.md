# ClassGuard — Package for the Independent Check of D-60 to D-69

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| State | **The independent check has NOT taken place.** |
| Decisions | D-60 to D-66: `APPROVED WITH CONDITIONS`, not final. D-67, D-68, D-69: `OPEN`. D-57: `DEFERRED`. D-10: `OPEN`. |
| Author | Claude (AI), in one working session. The author must not be the reviewer. |

## 1. Rules for the reviewer

1. The reviewer did not write these texts. An AI reviewer starts without the conversation of the author. For the pilot, a person from outside is still needed.
2. The reviewer only reads. Findings go into §6 or an own document.
3. Trust the texts, not the summaries. The register is valid if documents differ.
4. No test was run and no size was measured. A statement that says otherwise is an error.

## 2. What to read

| Order | Document | Part |
|---|---|---|
| 1 | `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | D-52, D-54, D-58, §1.3, D-57, D-67 to D-69 |
| 2 | `docs/requirements/SRS.md` | FR-IAM-001, 003, 004, 005, 008; FR-ORG-001, 003, 005; FR-DEV-004; FR-AUD-001 to 004; §6.1; §7.1, §7.4, §7.5; NFR-SEC-005; NFR-OBS-001 to 004; §11.3 |
| 3 | `docs/requirements/ACCEPTANCE_TESTS.md` | §3.1; AT-003, 006, 013, 021, 070, 073, 098, 100, 113; AT-172 |
| 4 | `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-005, 014, 015, 025 |
| 5 | `docs/requirements/REQUIREMENTS_TRACEABILITY.md` | §1, §2, §5 |
| 6 | `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` | §2, §3.1, §7, §8 |
| 7 | `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` | All |
| History | `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §5 to §7 (CH-220 and later) |

## 3. Questions

| Area | Questions |
|---|---|
| **A. Decisions** | Does one decision contradict another, mainly D-54, D-60/7, D-61, K-1, K-2, and K-12? Is every condition of the Product Owner in the register? Is version 1 of D-52 unchanged and clearly different from version 2? |
| **B. Audit and telemetry** | Is a 503 only in telemetry? Can telemetry be mistaken for evidence? Can a flood remove the hourly record? |
| **C. Separation of organizations** | Can one organization see names, numbers, or a reached limit of another? Does an attack on one take storage from others? |
| **D. Size and denial of service** | Which kind of record still has no limit? Can parallel requests, a restart, or a change of hour or day pass a limit? Can an attacker suppress the records about existing accounts? |
| **E. Full disk** | Is the order clear: normal, reserve, storage state, last part, refusal? Is there a state in which something is confirmed but not stored? Can the return block itself? Do the log files of the database fit into the reserve? |
| **F. Second factor and revocation** | Can the check of one session be used in another? Can a user believe that a refused revocation worked? |
| **G. S3** | Can the command change a completed account in any order of steps, also in parallel with the completion? Does an old link or password work after a new link? Is recovery clearly outside? |
| **H. Consistency** | Does each new criterion have a test that can fail? Does each test belong to a requirement or risk? Do ADR and architecture texts say the same as SRS? |
| **I. Open risks** | Is D-69 shown as unsolved everywhere? Are K-6 to K-11 unchanged? Is F1 for the slice nowhere permitted? |

## 4. Points that the author considers weak

The author asks for special attention here. **None of them is solved.**

1. **Summaries have no limit yet (K-8).** Until then, "the log cannot be filled without end" is not proven. AT-156 and AT-171 say so.
2. **Attack without a waiting time (K-7):** above 200 records per hour it is counted, but no text says when a summary is written.
3. **K-18:** owners cannot start to read the audit log during the storage state.
4. **K-19:** retention could be blocked by the same full storage that it should free.
5. **First start of the day (K-1):** the record is written after the answer. Whether the time still shows an existing account must be measured (AT-150, AT-153).
6. **K-20 and K-17** contain an interpretation of the author: the time range is the clock hour, and the own share holds only the first starts per day and account.
7. **F3 was not designed in detail.** How PostgreSQL keeps space for important records is not proven. This is the largest technical uncertainty before the pilot.
8. **Sign-out with a used-up last part is refused (K-16).** The session then stays open until its time limit.
9. **`DATABASE_ARCHITECTURE.md` §3** does not contain the new rights for D-64; they are only a proposal in ADR-005.

## 5. Checks of the author (not independent)

| Check | Result |
|---|---|
| Script: links between requirements, criteria, tests, and stories | 51 functional and 31 non-functional requirements, 194 criteria, 151 tests in §3; no missing link. It proves links, not correctness. |
| Lost identifiers compared with the state before | None in SRS, tests, register, or decision records |
| All ADRs `PROPOSED`, D-10 `OPEN` | Yes |

## 6. Result of the check

To be filled in by the reviewer.

| No. | Area | Place | Finding | Severity (blocker, important, small) | Proposal |
|---|---|---|---|---|---|
| | | | | | |

**Overall result:** — &nbsp; **Reviewer:** — &nbsp; **Date:** —
