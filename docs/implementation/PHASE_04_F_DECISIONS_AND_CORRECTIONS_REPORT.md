# ClassGuard — Phase 04: Decisions F-1 to F-7 and Corrections E-1 to E-7

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Basis | Answers of the Product Owner to `PHASE_04_FINAL_IMPLEMENTATION_GATE_REPORT.md` §8.2 (F-1 to F-7) and its error list §2 (E-1 to E-7) |
| Decisions | D-70 to D-76. D-71 `APPROVED`; D-70, D-72, D-73, D-74, D-76 `APPROVED WITH CONDITIONS`; D-75 `REVISE`. **None is final.** |
| D-10 | `OPEN`. No code was written. |
| Kind of work | Documents only. **No test was run; nothing was built or measured.** All checks below were made by the author of the changes (AI) and are **not** independent. |
| Changes | 75, CH-366 to CH-440, in `PHASE_04_DECISION_ENTRY_CHANGELOG.md` §8, each with old text, new text, reason, and source |

## 1. Decisions

New IDs D-70 to D-76; no existing ID was used again. Entered in `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` §1.4 (and D-75 also in §2).

| Point | ID | Status | Content | Conditions |
|---|---|---|---|---|
| F-1 | D-70 | `APPROVED WITH CONDITIONS` | Hourly records (K-11) in an own store with a fixed maximum size, apart from audit log and server log; 90 days; oldest removed first | Not audit evidence (D-60/6); size after the measurement in M1. **No further condition was named in writing** (§7, question 1). |
| F-2 | D-71 | `APPROVED` | Work and tests of D-60 are added to M1 (readiness plan §1.1) | The ten parts of D-33 stay; the added texts are not final |
| F-3 | D-72 | `APPROVED WITH CONDITIONS` | Audit tables divided by calendar month (UTC) | The design requirements of §5 |
| F-4 | D-73 | `APPROVED WITH CONDITIONS` | The share of K-17 is **inside** the limit: failures + share ≤ limit | Size of the share `OPEN`. **No further condition was named in writing** (§7, question 1). |
| F-5 | D-74 | `APPROVED WITH CONDITIONS` | One summary per log and fixed 15-minute UTC window; at most 96 per day and log; changes D-60/2 | The rules of §5.2 |
| F-6 | D-75 | `REVISE` | The first proposal is **not approved** | Version 2: §3 |
| F-7 | D-76 | `APPROVED WITH CONDITIONS` | Full table for counting failures: 503 for every sign-in | The rules of §5.3 |

## 2. E-1 to E-7

Each point was checked again against the documents before it was changed. All seven were confirmed.

| No. | Check | Correction | Files | Changes | Decisions |
|---|---|---|---|---|---|
| E-1 | Confirmed: traceability §2 had 30 of the 31 rows of SRS §8; NFR-OBS-004 was missing | Row added (tests AT-145, AT-149, AT-161, AT-175, AT-178, AT-179); a note under the gap table says that the earlier "None" was wrong for this matrix | Traceability §2, §4 | CH-404, CH-407, CH-439 | D-60/6, D-70, D-76 |
| E-2 | Confirmed: F1 has no reserve and no last part, but AT-144 used up "the reserve" in M1 and AT-157 promised a sign-out that is confirmed | AT-144: M1 part without a reserve, with start and end marks; "similar times" replaced by a value fixed before the run. AT-157: in M1, sign-out with no storable record gets 503 and is not confirmed; the session ends by its time limit; sign-out **before** storage is used up waits for D-75 | `ACCEPTANCE_TESTS.md` | CH-392, CH-395 | D-60/5, D-60/K-16, D-66, D-75 |
| E-3 | Confirmed: AT-170 and AT-171 added the share to the limit; AT-142 demanded exactly 200 failures, which leaves no place for the share | AT-142: failures = limit − share, total ≤ limit; AT-170: unknown accounts get only limit − share; AT-171: total of failures and first starts ≤ limit. FR-AUD-004/1 and /10 say "inside" | `ACCEPTANCE_TESTS.md`, `SRS.md` | CH-370, CH-373, CH-390, CH-396, CH-397 | D-73, D-60/K-17 |
| E-4 | Confirmed: the register said the texts were "only proposed in the change specification"; they are entered as `PROPOSED` in SRS, tests, and ADRs | Sentence replaced; it also says that the separate AI review is not the independent check | Register §1.3 | CH-422 | D-60 to D-66 |
| E-5 | Confirmed: K-6 to K-11 and K-18 to K-20 stood only in SRS §11.3 | Added to the register §2 with their state; answered points keep their row | Register §2 | CH-424 | D-70, D-74, D-76 |
| E-6 | Confirmed: the rights table had no line for operational records | Lines for operational records and for marks of summary windows; a partition account (`PROPOSED`) | `DATABASE_ARCHITECTURE.md` §3 | CH-426 to CH-428 | D-70, D-72, D-74 |
| E-7 | Confirmed: AT-142 and AT-156 send many failures in parallel; with 4 calculations and 2 seconds, many would get 503 and would not count | Test settings (queue, waiting time, controlled clock); the run is valid only without 503, or (AT-156) with every 503 shown in the telemetry and not counted | `ACCEPTANCE_TESTS.md` | CH-390, CH-394 | D-58, D-63 |

Gate report §7 named also AT-150 and AT-161 as "need numbers before the run". **They were not changed** (not in E-1 to E-7).

## 3. F-6, version 2 (proposal for D-75, `REVISE`)

**Not approved and not entered in SRS.** Only AT-144 and AT-157 were limited to what F1 can really do (E-2).

**Why the first proposal fails:** it refused sign-in **and all changes** with 503 as soon as no record could be stored, and named only the time limits of sessions. K-3 demands that sign-out, ending a session, revoking a device, and disabling a user still work while the reserve is used up; K-15 keeps the repeated check of the second factor; K-16 refuses them only when nothing can be stored at all.

**Scope:** only local tests of M1 with invented data (D-60/5). Not the slice (D-67 `OPEN`), not the pilot (F3 mandatory).

**Levels.** F1 has no separate reserve. Instead, the storage state of D-66 begins at a counted **start mark** before storage is used up and ends only above a higher **end mark** (FR-AUD-004/6). The space between the start mark and the real end acts as the last part of K-3. It is **only a counted value, not a guarantee** (the same weakness as C-1); a real full disk can come first and then level Z follows at once.

- **N** normal. **S** storage state (start mark reached, records can still be stored). **Z** no record can be stored (disk full, missing part of D-72, database refuses).

| Case | N | S | Z | Decisions |
|---|---|---|---|---|
| New sign-in | Normal | Same 503 for everyone **before** limits, account, and password; no audit record needed | Same | D-66, D-52 v2, FR-IAM-001/7 |
| Ordinary changes | Normal; change and record in one transaction | 503 `overloaded`, not performed | Same | K-3, FR-AUD-004/4 |
| Sign-out | Normal | **Works**: end of session and record in one transaction; success after the commit | 503, not performed, not confirmed; the browser removes its cookie and says the session on the server may still be open | K-3, K-16 |
| Session end by time | Always (30 minutes / 12 hours); needs no storage | Same | Same | FR-IAM-004/2, /5 |
| Ending other sessions on purpose | Normal | Works like sign-out | 503 | K-3, K-16 |
| Revoking a device | Not in M1 | Works like sign-out, after the repeated check | 503; device stays active and is shown as active | K-3, K-15, K-16 |
| Disabling a user ("remove") | Not in M1 | Same | 503 | K-3, K-14, K-16 |
| Repeated check of the second factor | Not in M1 | Possible for a signed-in user in the own session; gives no result of the action | Refused if its own write fails | K-15 |
| **Audit record not stored** | — | — | Answer 503 `overloaded`, same as overload, no `Retry-After`; the transaction is rolled back; the refusal is counted in memory and in the hourly telemetry; repeating after an unclear result has no second effect | FR-AUD-001, FR-AUD-004/9, D-60/6 |
| **Condition for a successful answer** | Change and its audit record are committed together in one durable database transaction **before** any 2xx is sent; never "accepted, written later" | Same | No 2xx | D-60/8, K-3, K-16 |

**Not solvable between the decisions (`OPEN`, K-21):** if storing the record of a **successful** sign-in fails unexpectedly in level N (after the password check), the answer must be 503 (FR-AUD-004/4, D-60/8), while a wrong password gets 401. The difference shows that the password was correct, which D-52 and D-66 forbid. The storage state removes the case only when the failure is foreseen (start mark, missing part). Possible ways, **not chosen:** store a failure record before answering 401 too; or answer 401 instead of 503 for this one case. Both change an approved decision, so the Product Owner must decide.

**Also for the Product Owner:** whether a counted start mark without a physical reserve is acceptable as "F1" in M1, and that sign-out at level Z leaves the server session open until its time limit (accepted in K-16, but in F1 this happens earlier than in F3).

## 4. M1: changes and effect on scope

`PHASE_04_IMPLEMENTATION_READINESS.md` §1.1 was added (CH-432) and the status updated (CH-431); §8 was updated (CH-433, CH-434).

| Demanded by F-2 | Where in M1 | Tests (M1 part) |
|---|---|---|
| D-60 audit limits | Part 7 | AT-141, AT-142, AT-156, AT-171 |
| Summaries | Part 7 (15-minute UTC windows, marks) | AT-006, AT-143, AT-173, AT-174, AT-175 |
| Telemetry | Part 6 | AT-145, AT-179 |
| F1 local tests | Parts 8, 9 | AT-144 (F1), AT-157 (F1) |
| K-12 to K-17 tests | Parts 7, 8 | K-12: AT-155, AT-163; K-16: AT-169 (existing events); K-17: AT-142, AT-170, AT-171. K-13, K-14 have no M1 part; K-15 needs the second factor |
| K-18 to K-20 approved requirements | — | **None is approved; nothing was added.** They stay `OPEN`. |
| Audit partition design | Parts 3 (account) and 7 | AT-176, AT-177 (without restore) |
| Storage exhaustion tests | Part 9 | AT-144 (F1), AT-161, AT-176, plus AT-178 for the full table |

**Effect on D-33:** the ten parts, their order, and "Not in M1" stay. Parts 3, 6, 7, 8, and 9 become larger: one more database account, and 25 tests of §3.1 run with their M1 part. Nothing from the slice or the pilot moves into M1. This is an extension of the content, approved by F-2; **the scope is not marked final**, because the texts it relies on (D-70, D-72 to D-74, D-76) are not final and D-75 is open. The 41 tests of the slice (test plan §2) were not changed.

## 5. Technical requirements entered

### 5.1 F-3 (D-72): partitions

Full text: `DATABASE_ARCHITECTURE.md` §5.1; requirement FR-AUD-004/11; ADR-015.

| Topic | Requirement in short |
|---|---|
| Strategy | Range partitioning by storing time (UTC), one part per month, organization and platform audit tables; **no default part** |
| Keys | Unique keys contain the partition key; chain order kept by the lock on the chain state and proven by the daily check across parts |
| Creation | Own partition account, daily and by command; the present month plus at least two ahead; warning when fewer |
| Closing | After month end, outside value stored, daily check passed; no new record, no change |
| Retention | 1 year (temporary, D-60/4); deletion also inside the oldest part (FR-ORG-005/1); a part is removed only when empty and after its record; **the first year frees nothing (H-1)** |
| Indexes | On the parent table; count for sizes; measured in M1 |
| Backup and restore | Covered by base backup and log archive; the restore check compares parts and chain before anyone is admitted; not tested |
| Missing part or failed creation | Storage state at once: 503 **before** the password check, events of FR-AUD-004/4 not performed, warning; AT-176 |

**Found while writing:** monthly parts alone would keep records up to one month beyond the retention, which contradicts FR-ORG-005/1; therefore deletion inside the oldest part is required. A missing part would without the storage state give 503 only for correct passwords (see K-21); therefore it starts the storage state.

### 5.2 F-5 (D-74): summaries

FR-AUD-004/2, /3; AT-006, AT-143, AT-173 to AT-175.

| Topic | Rule |
|---|---|
| Window | Fixed 15 minutes in UTC from :00, :15, :30, :45; independent of the local zone and of waiting times |
| Limit | One summary per log and window with counted events; at most 96 per log and UTC day; combined starts are inside it (K-8) |
| Repetition | A mark per log and window is stored at the first counted event; the database refuses a second summary; catch-up after a start writes one `INCOMPLETE` for each marked window |
| Overflow | A counter stops at its highest value; the summary gets `INCOMPLETE` with reason `overflow` |
| Summary not written | Mark stays; tried again at each following window end; keeps its own window; never merged; counted as missing in the telemetry |

### 5.3 F-7 (D-76): full table for counting

FR-IAM-001/7, SRS §6.1 and §7.1, NFR-OBS-004, ADR-014, ADR-025, `OBSERVABILITY_AND_OPERATIONS.md` §3.1; AT-149, AT-178.

| Topic | Rule |
|---|---|
| 503 | Every sign-in request, also with a known browser and as operator, gets the same 503 before any check |
| No way around limits | No row younger than 24 hours is removed; no limit is skipped, lowered, or moved to memory |
| Telemetry | Refused requests are counted in memory and written once per hour into the own store of D-70; never one row per request |
| Recovery | Written steps (§3.1 of the operations document): confirm, run the deletion command, wait or raise the setting after a storage check, return below the end mark. **Not tried.** Same effect as D-69 while it holds. |

## 6. Changed files

| File | Changes |
|---|---|
| `docs/requirements/SRS.md` | Status; FR-IAM-001/7; FR-AUD-004 main flow, /1, /2, /3, /10, new /11; §6.1; §7.1; NFR-OBS-004; NFR-SEC-005; verification lists; §11.3 (K-7, K-8, K-10, K-11 answered; D-75, K-21 added) |
| `docs/requirements/ACCEPTANCE_TESTS.md` | Status; AT-006, AT-142, AT-143, AT-144, AT-149, AT-156, AT-157, AT-170, AT-171; new AT-173 to AT-179 |
| `docs/requirements/REQUIREMENTS_TRACEABILITY.md` | Version; §1 rows; §2 NFR-OBS-004 (E-1); §4 numbers (195 criteria, 158 tests) and note; §5 rows D-70 to D-76, K-21 |
| `docs/architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md` | Test lists; numbers by type (total 158) |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-014, ADR-015, ADR-025: proposals; all stay `PROPOSED` |
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | Status; §1.3 sentence (E-4); new §1.4; §2: D-75 and K-6 to K-11, K-18 to K-21 (E-5); history |
| `docs/architecture/DATABASE_ARCHITECTURE.md` | Rights table (E-6); partition account; new §5.1 |
| `docs/architecture/OBSERVABILITY_AND_OPERATIONS.md` | Three conditions; new §3.1 |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Status; new §1.1; §8 |
| `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` | New §2.4; §7.3; §8 |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | New §8 with CH-366 to CH-440 |
| `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` | New: this report |

**Not changed on purpose:** the gate report, the readiness audits, the independent review package, and the storage recovery proposal (history and open D-69). No source code, schema, migration, dependency, Docker, CI, or runtime configuration was touched. No reset, clean, stash, commit, or push. A copy of `docs/` before the changes was kept outside the repository for comparison.

## 7. Open points

**Kept `OPEN` or unchanged, as demanded:** D-10, D-67, D-68, D-69; K-6, K-9; K-18 to K-20 and their independent check; the technical proof of F3 (C-1); the findings of the separate reviewer (C-1, C-2, H-1 to H-10, N-1 to N-5), none deleted. K-7, K-8, K-10 (behavior only), and K-11 are answered **with conditions** and keep their rows.

| New or remaining | Point | Latest point |
|---|---|---|
| D-75 | F1 in M1, version 2 (§3) | Before M1 part 8 |
| K-21 | 503 after a correct password when storing fails unexpectedly | Before M1 part 8 |
| D-69 | Now three causes block every sign-in: overload (H-5), storage (D-66), full table (D-76) | Blocker before the pilot |
| Sizes | K-4, K-17, D-68, telemetry store, start and end marks: only test values | Measurement in M1, then decision |
| Gate §4, §7 | MVP AC-04.1 names no exception for summaries; AT-150 and AT-161 need numbers; `PRODUCT_RISKS.md` has no entry for D-69 | Before the independent check |

## 8. Consistency of the documents

Checked by script and by reading, by the author; **not independent.**

| Comparison | Result |
|---|---|
| SRS ↔ tests | Every test in §3.1 names only existing criteria (FR-AUD-004/1 to /11 exist); for every test and every requirement it covers, the requirement lists the test. One gap found and corrected (AT-175 → NFR-OBS-004, CH-438 to CH-440). |
| SRS ↔ traceability | 31 of 31 non-functional rows; FR-IAM-001, FR-AUD-004, FR-ORG-005, NFR-SEC-005, NFR-OBS-004 equal in SRS, traceability, and mapping |
| Test IDs | 158 tests in §3, no repetition; no reference to a missing test in any document; AT-115 unused on purpose; AT-172 stays planned |
| ADRs | 014, 015, 025 follow D-73, D-74, D-76, D-72, D-70; status `PROPOSED` |
| Decision register | D-70 to D-76 unique; D-75 `REVISE`; nothing `FINAL` |
| M1 readiness | §1.1 matches the stages of §3.1; D-33 parts unchanged |
| D-60 specification | §2.4 points to the answers; §2.3 stays as history |
| Test results | **No test was run. Nothing is marked as passed.** |

## 9. Next decisions of the Product Owner

1. **D-75:** approve, change, or refuse F-6 version 2 (§3), including the counted start mark without a physical reserve.
2. **K-21:** choose how a failed storing after a correct password is answered.
3. Name the conditions of F-1 (D-70) and F-4 (D-73) in writing, if there are any beyond those entered.
4. Accept the partition account (D-72) as an additional database account in M1 part 3.
5. Independent check of the changed texts (§6), then decide whether D-60 to D-66 and D-70 to D-76 become final and judge ADR-005, 014, 015, 025.
6. Decision records of gate report B-2, and D-10. A start with parts 1 to 5 only is still possible; they do not depend on these changes, except the partition account in part 3.
7. Permission for a commit: most documents still exist only on this computer.
