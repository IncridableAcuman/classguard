# ClassGuard — ADR-024 (OpenAPI): Options for M1

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | Analysis. **ADR-024 stays `PROPOSED`;** nothing is approved. |
| Question | Is ADR-024 needed for M1 parts 1 to 5? Open questions OQ-8 and A-24 (`ADR_M1_APPROVAL_ASSESSMENT.md`) |

## 1. Facts from the documents

| Fact | Source |
|---|---|
| ADR-024: one OpenAPI file, version in the path; generated types for console and agent; contract tests for the server; generators not tried (console M2, agent M3) | ADR-024 |
| The OpenAPI file is built in **part 8**: "OpenAPI file for these routes with a contract test of the server" | Readiness plan §1 |
| The gate report lists ADR-024 under the records for parts 1 to 5 | Gate report B-2 (finding A-24) |
| The only route of parts 1 to 5 is `GET /health`: no sign-in, answer `status` only, 503 when not healthy | SRS §6.4, NFR-OBS-002, AT-099 |
| `/health` has **no version in its path**, unlike `/api/v1/…` | SRS §6.4 |
| No route `/readiness` exists in the SRS. Part 5 is called "Health and readiness", but its criterion names only `/health` and AT-099 (OQ-9) | Readiness plan §1 |
| Generators and their versions (`openapi-typescript` 7.13.0, `oapi-codegen` 2.9.0) are needed only by console and agent | Readiness plan §3 |

**Documentation and building are separate.** Describing a route in OpenAPI does not build it, and building a route does not need OpenAPI. None of the options below adds or removes a route.

## 2. Options

### Option A — ADR-024 after parts 1 to 5 (judged before part 8)

| Topic | Effect |
|---|---|
| M1 scope | None; matches the readiness plan |
| Security | `/health` is protected by its own requirement (no details, no sign-in) and by AT-099; no generated code exists |
| Tests | AT-099 tests the route; no contract test before part 8 |
| Maintenance | None before part 8 |
| Complexity | Lowest |
| Dependencies | None |
| Part | 8 |

### Option B — a minimal OpenAPI file for `/health` only

`/readiness` does not exist in the SRS. Adding it would be a new requirement (OQ-9), so it is not part of this option.

| Topic | Effect |
|---|---|
| M1 scope | Brings the start of the file from part 8 to part 5. This is a change of the content of parts (D-10: bounds unchanged), so it needs a decision. |
| Security | Small benefit: the fixed answer (`status` only) is written in a machine-readable form. Risk: a schema check library would be a new dependency in part 5. |
| Tests | A contract test of one route; AT-099 stays the main test |
| Maintenance | Low; the file also decides a question early: is `/health`, which has no version, part of the versioned file? |
| Complexity | Low, but ADR-024 must be approved before part 5 |
| Dependencies | Possibly a test library for the contract test (not chosen) |
| Part | 5 |

### Option C — every API of parts 1 to 5 in OpenAPI

| Topic | Effect |
|---|---|
| M1 scope | Parts 1 to 5 have only `/health`, so C is the same as B in content. It differs only in that the rule binds every later route from the start. |
| Security | As B |
| Tests | As B |
| Maintenance | As B, plus the rule that no route exists without its description |
| Complexity | As B |
| Dependencies | As B |
| Part | 5 |

## 3. Recommendation

**Option A.** Reasons:

1. Parts 1 to 5 have one route without a version and without sign-in. Its answer is fixed by the SRS and tested by AT-099.
2. Options B and C would move content from part 8 into part 5. D-10 does not allow a change of the bounds of the parts without a decision.
3. The real use of the file (types for console and agent, contract tests of sign-in routes) begins in part 8, M2, and M3.

Consequence: finding A-24 is solved by removing ADR-024 from the list of records needed for parts 1 to 5. ADR-024 is judged before part 8.

**PO decision:** `OPEN`. Choose A, B, or C. If B or C is chosen, it is also decided whether `/health` (without a version) belongs to the versioned file.
