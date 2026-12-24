# ClassGuard — Phase 01 Finalization Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted Phase 01 documents |
| Result | **READY FOR IMPLEMENTATION PLANNING** (not for production) |

## 1. Decisions confirmed

| ID | Decision | Status |
|---|---|---|
| AD-10, AD-11 | One developer, solo development | `APPROVED` |
| AD-12 | Claude Ultra as AI assistant | `APPROVED` |
| AD-03 | Universal Endpoint Management | `APPROVED` |
| AD-04 | Windows, Linux, and macOS as initial systems | `APPROVED` |
| AD-02 | Hybrid deployment ambition | `APPROVED` |

## 2. Decisions still open

| Decision | Status | Blocks Phase 02 or 03? |
|---|---|---|
| Monetary budget (OQ-018) | `OPEN` | No. Blocks the pilot. |
| Delivery deadline (OQ-033) | `OPEN` | No |
| Ownership models (AD-05, OQ-032) | `PROPOSED` | No |
| Cloud-first launch (OQ-003) | `OPEN` | No, if one application can run both ways |
| Guardo as main benchmark (AD-06, OQ-001) | `OPEN` (was `PROPOSED`) | No |
| Software deployment in MVP (OQ-031) | `OPEN` | No |
| OS patching in MVP (OQ-034) | `OPEN` | No |

`MVP_DEFINITION.md` §11 gives a reversible assumption, its consequence, and the latest decision point for each. The other questions are in `OPEN_QUESTIONS.md`.

## 3. Remaining blockers

| Blocks | What is missing |
|---|---|
| Scope freeze | Product Owner approval of `MVP_DEFINITION.md`, including the OS order in §7 |
| Phase 04 | An approved architecture (Phase 03) |
| Pilot | Budget for signing, hosting, and outside review; a Windows test computer or enough memory for a virtual machine; pilot organizations (OQ-035) |

## 4. MVP recommendation

- **Scope:** 30 must-have and 3 should-have capabilities in 14 features. 33 earlier MVP candidates move to Release 2.
- **First slice:** sign in, enroll a real Linux computer, see its heartbeat and state, revoke it, and read the audit trail.
- **Systems:** Linux for the slice, Windows directly afterwards and first in the pilot, then macOS.
- **Not in the MVP:** scripts, remote desktop, software deployment, patching, web filtering, BYOD.

## 5. Readiness by phase

| Phase | State | Reason |
|---|---|---|
| 02 Essential Requirements | **Ready** | Scope, slice, and assumptions are defined |
| 03 Architecture and Technical Design | **Conditionally ready** | Needs the Phase 02 requirements |
| 04 Implementation | **Not ready** | No architecture or technology decision exists |

## 6. Execution order

| Phase | Output | Limit |
|---|---|---|
| **02** | Testable requirements, roles, logical data and interfaces, acceptance tests | MVP only; one working session |
| **03** | One architecture document: style, technologies, agent, protocol, identity, data, deployment, threat model, test strategy | One working session; each decision with reason and one rejected alternative |
| **04a** | Repository foundation: structure, CI, empty backend, console, and agent, database | **Coding begins here** |
| **04b** | First vertical slice on Linux | Demonstration in `MVP_DEFINITION.md` §6 |
| **04c** | Agent on Windows with the same slice | Before any new feature |
| **04d** | Remaining must-have features, in this order: second factor and roles, inventory and health, groups and lifecycle, updates, policies, backups | |
| **05** | Outside review, then pilot | Needs budget and pilot organizations |

**Actual coding begins** with the first task of Phase 04a, after the Product Owner approves the Phase 03 document. The first commit contains the repository structure and CI, not a feature.

## 7. Effort ranges

Claude does the writing; the developer decides, reviews, and tests on real devices. The two are shown separately because review is the limit.

| Step | Claude working time | Developer time |
|---|---|---|
| Phase 02 | 0.5–1 hour | 1–3 hours |
| Phase 03 | 0.5–1 hour | 2–4 hours |
| 04a and 04b | 3–8 hours | 17–48 hours |
| 04c and 04d | 20–50 hours | 95–285 hours |

**Assumptions**

- Claude writes about 1,000 tokens in 7 seconds. The hours above are mostly for building, testing, and correcting.
- The slice needs 5,000–8,000 lines, and the remaining must-have scope 25,000–45,000 lines. These are judgments.
- A person carefully reviews 200–400 lines per hour. Device tests need 4–8 hours for the slice and 30–60 hours for the rest.
- Not included: macOS, should-have items, waiting for signing identities, outside review, legal advice, and the pilot.

Confidence is low for 04c and 04d. **The ranges must be recalculated after the slice.** They are not a deadline (OQ-033).

## 8. Phase 01 final status

**Complete.** The scope freeze takes effect with Product Owner approval of `MVP_DEFINITION.md`.
