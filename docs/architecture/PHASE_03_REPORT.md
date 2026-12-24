# ClassGuard — Phase 03 Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Result | **READY FOR PRODUCT OWNER REVIEW** |

This status covers the review only. Phase 04 needs the approvals in §5.

## 1. Preflight

| Check | Result |
|---|---|
| Phase 01 and 02 documents | Present; unchanged since the end of Phase 02 |
| `PHASE_02_FINAL_REVIEW_REPORT.md` | Does not exist |
| Approval of MVP and requirements | Not explicitly recorded. The Phase 03 brief builds on them and confirms the order Linux, Windows, then macOS after the pilot. The documents therefore stay `PROPOSED`. |
| Budget | "Limited," according to the brief. The amount is still open (OQ-018). |
| Decisions that block architecture | None |

## 2. Architecture in short

| Topic | Proposal |
|---|---|
| Form | One Go server program, one PostgreSQL database, one web console |
| Agent | Go; small launcher plus worker; Linux first |
| Communication | HTTPS requests from the agent every 54 to 60 seconds |
| Device identity | Own key per device inside the TLS connection; checked on every request |
| Isolation | Checks in the program, rules in the database, and linked keys |
| Tasks | Four fixed types; free commands do not exist |
| Updates | Signed offline; stages; automatic return |
| Operation | One Linux server; hosted pilot recommended, launch model open |

The most important property: **a stolen server is not enough to install software on managed computers.** It would still expose stored customer data.

## 3. Result in numbers

| Item | Count |
|---|---|
| Documents | 12 |
| Decision records | 27 (26 `PROPOSED`, 1 `DEFERRED`, 0 `APPROVED`) |
| Components | 28 |
| Requirements with a component | 79 of 79 |
| Threats | 29 |
| Findings in the requirements | 11 |

## 4. Findings in the requirements

The list is in `ARCHITECTURE_REQUIREMENTS_MAPPING.md` §4. The most important ones:

- **F-04:** Enabling the Ubuntu firewall can block SSH.
- **F-06:** Restoring a backup would trust revoked devices again.
- **F-01:** The same e-mail address in two organizations makes sign-in ambiguous.
- **F-09:** Heartbeat and revocation times contradict each other slightly.

The Phase 02 documents were not changed.

## 5. Decisions for the Product Owner

**Needed before Phase 04**

| No. | Decision | Recommendation |
|---|---|---|
| 1 | MVP definition and requirements | Approve |
| 2 | Go for server and agent (ADR-002). How much experience does the developer have with Go, Java, or TypeScript? | Go, unless Java experience is much stronger |
| 3 | The other decision records | Approve together |
| 4 | Correct the SRS and tests for F-01 to F-11 | Approve as the first step of Phase 04 |

**Can wait**

| Decision | Latest point |
|---|---|
| Launch model: hosted, customer server, or hybrid (OQ-003) | Before hosting is bought |
| Budget (OQ-018), ownership models (OQ-032), retention and privacy (OQ-015, OQ-027) | Before the pilot |
| Software deployment and patching (OQ-031, OQ-034) | After the Windows agent |
| Deadline (OQ-033), Guardo's role (OQ-001) | Not needed for the architecture |

## 6. Risks before implementation

| Risk | Action |
|---|---|
| Go experience is unknown | Decide no. 2 |
| Update and return are the most difficult agent part | Build and test before policies |
| Isolation error | Generate the isolation test together with the first routes |
| Errors in AI-written security code | Small changes; human review; check that tests can fail |
| Installed Go version 1.26.0 is behind the newest patches | Use the newest supported version in Phase 04 |
| Windows tests need more memory than available | Second computer or more memory directly after the slice |
| All documents exist only on one computer | Commit after review |

## 7. Feasibility for one developer

**Realistic for the first slice.** It needs one program, one database, and one agent on one system, without paid services. The most demanding parts are the agent update, the Windows adapter, and restore. None of them is part of the first slice.

## 8. Validation

| Check | Result |
|---|---|
| Diagrams | All parsed without error; the visual layout was not checked |
| Decision, requirement, test, component, and finding references | No undefined reference |
| Requirements and components | Complete in both directions |
| Earlier documents | Unchanged |
| Practical proof | **None.** Nothing was built or measured. |

## 9. First steps of Phase 04

1. Correct the requirements (decision no. 4).
2. Create repository structure and CI. Coding begins here.
3. Database with isolation rules and the generated isolation test.
4. Sign-in and session, then tokens and enrollment.
5. Linux agent with heartbeat, then device list and revocation.
6. Demonstration of the first slice.

Phase 04 has not been started.
