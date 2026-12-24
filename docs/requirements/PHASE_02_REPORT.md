# ClassGuard — Phase 02 Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Result | **CONDITIONALLY READY** for Phase 03 |

**The condition:** the Product Owner approves `docs/product/MVP_DEFINITION.md` and these requirements. The Phase 02 brief calls the MVP "approved," but the definition was finished at the same time as the brief arrived. It is therefore still marked `PROPOSED`.

## 1. Readiness gate

| Check | Result |
|---|---|
| MVP scope defined | Yes: 30 must-have and 3 should-have capabilities |
| First vertical slice defined | Yes: `MVP_DEFINITION.md` §6 |
| Open decisions wrongly marked `APPROVED` | None found |
| Decisions that block requirements | None. Reversible assumptions are in `MVP_DEFINITION.md` §11. |

## 2. Result

| Item | Count |
|---|---|
| Functional requirements | 49 (46 MUST, 3 SHOULD) |
| Non-functional requirements | 30 (10 about security) |
| User stories | 39 |
| Acceptance criteria of functional requirements | 149 |
| Acceptance tests | 100, of which 30 for the first slice |
| Logical API operations | 59 |
| Logical entities | 22 |

| Functional module | IAM | ORG | DEV | AGENT | INV | MON | POL | AUD | ADM |
|---|---|---|---|---|---|---|---|---|---|
| Requirements | 8 | 5 | 7 | 11 | 4 | 2 | 5 | 3 | 4 |

**Coverage:** all 33 MVP capabilities and all 62 product criteria have at least one requirement and one test. Backups (CORE-11) are covered only by non-functional requirements.

## 3. Security

- `SRS.md` §9 assigns all requested topics to requirements.
- Free remote commands are excluded. The agent accepts four defined task types only.
- An outside review is needed before the first outside device (NFR-SEC-009).

## 4. Gaps and conflicts found while writing

| Finding | Resolution |
|---|---|
| No way to create the first operator account | New requirement FR-IAM-008 |
| A firewall policy could cut devices off from the server | Automatic reversal, FR-POL-005 |
| A lost server answer could use up a token | Safe repetition, FR-DEV-002 |
| Repeated correction could fight with another management tool | Stop after 3 corrections, FR-POL-004 |
| Two owners could remove each other at the same moment | Criterion FR-ORG-003/3 |
| One operator could recover an account unnoticed | 24-hour waiting time and notice, FR-IAM-006 |
| Closing an organization is not in the MVP, but a pilot customer can ask for deletion | Manual procedure needed before the pilot; `SRS.md` §10 |

## 5. Unresolved questions

| Question | Effect on requirements | Needed before |
|---|---|---|
| OQ-005 System order and versions | NFR-DEPLOY-003 | Approval of this phase |
| OQ-003 First deployment model | NFR-DEPLOY-001 keeps both ways possible | Buying hosting |
| OQ-011 Offline validity of policies | FR-POL-003 | Pilot |
| OQ-015, OQ-027 Privacy rules and retention | `SRS.md` §7 | Pilot |
| OQ-026 Fleet size | NFR-SCALE-001 | Pilot |
| OQ-032 Ownership models | FR-DEV-006 | Pilot |
| OQ-018 Budget | Signing, e-mail service, hosting, outside review | Pilot |

## 6. Missing external dependencies

- Windows test computer, or more memory for a virtual machine: needed directly after the first slice.
- Windows signing certificate: needed before outside devices.
- E-mail service: optional for the slice; otherwise a manual step.
- Outside security reviewer and pilot organizations.

## 7. Decisions for Phase 03

1. Architecture style and module boundaries.
2. Backend, console, and agent technologies; the agent must support Linux, Windows, and later macOS.
3. Device credential: certificate-based connection or signed requests.
4. Way of delivering tasks: with the heartbeat (assumed here) or through a permanent connection.
5. Kind of second factor, session method, and password hashing.
6. Database, isolation method, and method of the audit chain.
7. Agent package format, update method, and storage of signing keys.
8. Deployment for development and pilot; reference system for load tests.
9. Threat model for agent trust, updates, and isolation.
10. Test tools, CI, simulated agents, and controlled clock.

## 8. Limits of this result

- The scripts prove that links between IDs exist. They do not prove that the requirements are right.
- Times, limits, and retention periods are judgments, not measurements.
- Operating-system details in `SRS.md` §4 have not been tested.
- No other person has reviewed the documents.

Phase 03 has not been started.
