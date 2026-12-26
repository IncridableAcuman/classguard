# M4-0 — Enrollment token management (2026-12-25)

| Field | Value |
|---|---|
| Authority | D-155 `CONDITIONALLY APPROVED` for M4-0 only (register §1.23); FR-DEV-001, AC-05.1, AT-022; SRS §6.3, §7.1 |
| Status | Built and verified locally; **not accepted** (Product Owner acceptance pending). Docker and VM checks `DEFERRED` |
| Not built (D-110) | Redemption (`POST /agent/v1/enroll`), device registration, credential or certificate issuance, agent authentication, heartbeat, any agent code |
| Later (2026-12-26) | Redemption, device registration and the credential were built in M4-1 (`M4_1_ENROLLMENT.md`); agent authentication, heartbeat and agent code are still not built |

## 1. What exists

| Layer | Content |
|---|---|
| Routes | `POST /api/v1/enrollment-tokens` (`count` 1–50, optional `label` ≤ 100) → 201 `{tokens: [{id, token, label, expiresAt}]}` with `Cache-Control: no-store`; `GET /api/v1/enrollment-tokens` (`state` open/expired/used/cancelled, `cursor`, `limit`) → metadata only; `DELETE /api/v1/enrollment-tokens/{id}` → 204. All: session and `device.enroll` (Owner, IT Administrator), no "V" (SRS §6.3) |
| Errors | 404 `not_found` for unknown and foreign tokens alike; 409 `state_conflict` field `count` (more than 200 open), field `used` (cancel a used token); 422 `invalid_value` with the field; 400 `malformed`; 503 in the storage state |
| Module | `uz.classguard.enrollment` (internal: `EnrollmentTokens`, `TokenSecrets`, controller, routes). Arrows: audit (D-155), platform (D-108). The approved arrows to device and identity are not used |
| Table | `app.enrollment_token` (change file 0016, structure version 16) |
| Console | Page **Enrollment tokens** (`/enrollment-tokens`, navigation entry for `device.enroll`) |
| Audit | `enrollment.token_created` per token (details: `expires_at`, `created_together`, `shown_once`, `label`), `enrollment.token_cancelled` (detail `expired_before`); target kind `enrollment_token`. Never the value or its hash |

## 2. Security properties and where they are enforced

| Property | Enforcement | Evidence |
|---|---|---|
| 256 random bits | `TokenSecrets`: `SecureRandom`, 32 bytes, Base64url (43 characters) | Unit test decodes 32 bytes; E2E checks the pattern |
| Only the hash is stored | Insert writes SHA-256 hex; table check `^[0-9a-f]{64}$` refuses anything else | Unit test; PostgreSQL: a raw value is refused; after the browser run neither value was in a full `pg_dump` and each hash matched one row |
| Shown once | Value only in the 201 answer (`no-store`); list has no value or hash; console keeps it in component memory only | Controller and E2E tests (list text, reload, local and session storage) |
| 24 hours | Server computes it; table check `expires_at = created_at + 24 hours` | Unit test; PostgreSQL refuses 25 h; all 8 tokens of the run: 24 h |
| Used once | State `used` needs `used_at` and `device_id`; `used_at < expires_at`; the application account has **no right** on `used_at` or `device_id` | PostgreSQL: setting used is refused (rights, then check); `NoEnrollmentBypassTest` forbids code that marks a token used |
| Organization from the server | Only the session's organization; row rules on the table; no organization field in any request | PostgreSQL: another organization and the platform context see 0 rows and cannot insert; E2E: foreign cancel = 404 like an unknown identity, token stays open |
| Limit of 200 open | Count under a lock of the organization row (`FOR NO KEY UPDATE`) | Unit test of the order; PostgreSQL: a second lock waits (`NOWAIT` fails) |
| Parallel or repeated cancel | Token row `FOR UPDATE`; a cancelled token answers 204 without a second record | PostgreSQL two-session race; E2E: one cancellation record after two cancels |
| No leaks | `Created.toString()` hides the value; errors never echo the request; the request log has route and status only | Unit and controller tests; the server log of the run contained neither value |
| No device, no credential | No insert into `app.device` or `app.device_credential` anywhere; no `/agent` route | `NoEnrollmentBypassTest`; E2E: 0 devices; `/agent/v1/enroll` not found |

## 3. Decisions made inside the scope

- **Repeated cancel** answers 204 without a second audit record (idempotent; the SRS names only "409 already used").
- **An expired token can be cancelled** ("an unused token can be cancelled", FR-DEV-001), recorded with `expired_before: true`.
- **"Display" is audited by the creation record**: the value is displayed only in the answer to that request (`shown_once: true`). Listing is a read and is not recorded, like other reads.
- **`agentAddress` is not returned** (D-161 open): no agent address exists.

## 4. Open and follow-up

- D-157, D-158, D-159, D-160, D-161, PA-11, PA-16, ADR-016 to ADR-021, the agent part of ADR-002: `OPEN`. Decision requests for D-110 (rest), D-159, D-160, D-161: `M4_1_DECISION_REQUESTS.md`.
- Retention of tokens 30 days after their end (SRS §7.1): **built 2026-12-26** (§6). The value stays `PROPOSED` with all retention times (SRS §7.2, D-15).
- Membership of devices, redemption and everything in the agent: blocked by D-110.

## 5. Verification (2026-12-25)

| Check | Result |
|---|---|
| Backend without Docker | 426 tests PASS (22 new); 34 Testcontainers classes `DEFERRED` (`At107RightsListTest`, `At019CustomerRecordsTest`, `TenantIsolationTest`, `OpenApiContractTest` updated or covering the table automatically) |
| Change file 0016 on native PostgreSQL 18.1, as `classguard_app` | 12 checks as intended (§2); grants equal the At107 list; two-session races as in §2 |
| Console | 86 unit tests PASS (13 new); type check; production build |
| Browser, real server and PostgreSQL | 22 Playwright tests PASS (6 new) |
| OpenAPI against the route table | Identical |
| Docker, Testcontainers, VM | `DEFERRED` |

## 6. Retention and closeout audit (2026-12-26)

| Topic | Content |
|---|---|
| Rule | SRS §7.1 EnrollmentToken "30 days after end"; FR-ORG-005 (daily run, number recorded, twice = no effect; no record, no deletion) |
| End of a token | `least(expires_at, coalesce(cancelled_at, used_at, expires_at))`: used → `used_at`; cancelled before expiry → `cancelled_at`; cancelled after expiry or never touched → `expires_at`. An open token before expiry is never deleted |
| Cut-off | Deleted when the end is **strictly** more than 30 days before the start of the run (like `SignInFailureRetention`); exactly 30 days: kept until the next run |
| Where | `uz.classguard.enrollment.internal.retention.EnrollmentTokenRetention`, called by `RetentionProgram` after the sign-in failures; the server never runs it |
| Isolation | Organization ids from `lookup.organization_ids` (ids only, retention account only); each organization in its own context: the row rules of the table decide, plus `organization_id = ?` in the statement |
| Audit | One `retention.enrollment_tokens_deleted` (actor system, `deleted`, `before`) in the organization log per deleting batch of at most 1,000, in the same transaction; one platform record per run with totals; organizations without deletions get no record. Audit records are never deleted (the account has no right) |
| Rights (0017) | Retention: SELECT only on `organization_id, id, state, expires_at, cancelled_at, used_at`, DELETE; organization audit records SELECT, INSERT; organization chain SELECT, UPDATE of the position columns. No right on hash, label or creator |
| Failures | Any database failure ends the program with exit code 3 and the message names the SQLSTATE or class, never a value; the batch whose record failed is not deleted |
| Output | `retention: done; N failed sign-in(s) deleted; M enrollment token(s) deleted in X of Y organization(s)` (the first part is unchanged for the VM script) |

**Verification on native PostgreSQL 18.1** (all change files applied as `classguard_migration`; the program run as
`classguard_retention` over TLS `verify-full`):

| Check | Result |
|---|---|
| End per state; just before / exactly at / beyond the cut-off; open unexpired; cancelled after expiry | Exactly the tokens beyond the cut-off deleted; just-before and exactly-at kept |
| Second run | 0 deleted, only the platform record |
| Isolation | Platform context deletes nothing; the context of A cannot delete B's rows; B untouched by A's batch |
| Rights | Hash, label, creator unreadable; UPDATE, INSERT, TRUNCATE of tokens refused; DELETE/UPDATE of audit records refused; user, invitation, device tables and `organization_list` refused; insert into B's audit log from A's context refused by the row rule |
| Race: cancel first | Retention waits for the row lock, then deletes the (now cancelled, still ended) token; the cancellation record stays |
| Race: retention first | The cancel waits, then finds no row (404) |
| Record cannot be stored (chain missing) | Exit code 3; the token stays |
| Fixture of the deferred `RetentionProgramTest` replayed | All its expected values met |
| Regression | Backend 435 non-Docker tests PASS; console 86 unit PASS, type check, build; Playwright 22 of 22 PASS against the insecure-test server on structure version 17 (native PostgreSQL); after the run neither token value was in the server log or a full `pg_dump`, each hash once |

**Closeout audit:** no discrepancy found against D-155, D-156 (nothing of it built, as stated), SRS §6.3 and §7.1. Added
test: a client-sent `organizationId` is refused with 400 (`EnrollmentTokenControllerTest`, strict reader as in the
server). Recorded deviations stay: `agentAddress` (D-161), foreign-access records (B-10), console request limit (D-159,
NFR-SEC-005). **Acceptance recommendation:** M4-0 is ready for the Product Owner's acceptance; it is not accepted.
