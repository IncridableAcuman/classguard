# B-8 — Decision request: second factor (FR-IAM-002, FR-IAM-005)

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| State | **`PROPOSED` — nothing in this document is built.** It needs the Product Owner's decision. |
| Blocker | B-8 (`AUTONOMOUS_PROGRESS.md`) |
| Sources | ADR-011 (`PROPOSED`); SECURITY_ARCHITECTURE §1 row "Second factor", §1 "Field encryption key", §2.2; SRS FR-IAM-002, FR-IAM-005, FR-IAM-006, FR-IAM-009/4, §6.1 routes, §7.1 SecondFactor; D-44, D-57 |

## 1. What the documents already say (not yet approved)

| Point | Text today | State |
|---|---|---|
| Method | Time-based code (TOTP) first, passkeys next | ADR-011 `PROPOSED` |
| Replay | "A used time step is stored and cannot be used again" | SECURITY_ARCHITECTURE, text only |
| Recovery codes | 10 codes; one use each, recorded (FR-IAM-002/3) | SRS (approved) + SECURITY_ARCHITECTURE |
| Storage | §7.1 SecondFactor: "kind, protected value, used codes", sensitivity S | SRS |
| Key | "Field encryption key (second factors): file on the server, readable only by the service; stored values are encrypted again" | SECURITY_ARCHITECTURE, no algorithm, no rotation |
| Step answer | `POST /api/v1/session` `nextStep`; `register_factor` / `verify_factor` | SRS §6.1, answer of the step `OPEN` |
| Recovery | FR-IAM-006 (owner factor reset, operator recovery with waiting time) | SRS; PA-46, N-2, D-24 open; D-57 `DEFERRED` |

## 2. Decisions needed (smallest set that unblocks building)

| # | Decision | Proposal | Unblocks |
|---|---|---|---|
| Q1 | Approve ADR-011: TOTP as the only factor kind of the MVP | RFC 6238, SHA-1, 6 digits, 30-second step, ±1 step tolerance; the last accepted step is stored per user, and a step ≤ that value is refused (FR-IAM-002/2) | FR-IAM-002/1, /2 |
| Q2 | Registration flow (`POST /api/v1/me/factor`) | After a correct password with no factor: the server creates a 160-bit secret and shows it once as `otpauth://` text; registration is complete only after a correct first code. Then 10 recovery codes are shown once and stored only as Argon2id hashes. | FR-IAM-002 registration, invitation and operator completion |
| Q3 | Sign-in step (`POST /api/v1/session/factor`) and SRS §6.1 step answer | A pending password step (server-side, ≤ 5 minutes, bound to the browser) followed by the code; a wrong code counts as a failure of FR-IAM-003; only after the code is a session opened and the success recorded | Every console session in the normal program |
| Q4 | Field encryption | AES-256-GCM with a 256-bit key read from a file (mode 0400, service user), checked like the other secret files (D-105, D-113); key identifier stored beside each value; rotation re-encrypts all values in one command; the key is in the backup of NFR-REL-002 | Storage of the TOTP secret |
| Q5 | Verification "V" (`POST /api/v1/session/verify`) | A correct TOTP code sets `last_verified_at` of the session (the column and the 5-minute window exist); a recovery code does not count as V | FR-IAM-005/1–3; every route marked V |
| Q6 | Recovery codes | A recovery code replaces one TOTP code at sign-in, never as V; each use is recorded; when 2 or fewer remain, `GET /api/v1/me` shows a notice | FR-IAM-002/3 |
| Q7 | Lost device and owner reset | `POST /api/v1/users/{id}/factor-reset` (owner, V): ends factor, recovery codes, sessions and known browsers; the user registers again at the next sign-in; with a password reset within 7 days the 24-hour delay of FR-IAM-009/4 applies (decide N-1 together with this) | FR-IAM-006 part 1, FR-IAM-009/4 |
| Q8 | Operator recovery | Stays `DEFERRED` (D-57); confirm | — |
| Q9 | Audit events | `factor.registered`, `factor.verification_failed`, `factor.recovery_code_used`, `factor.reset_started`, `factor.reset_effective`; no secret, code or hash in a record (§7.4 Access group) | FR-AUD-001 for the factor |
| Q10 | Acceptance tests | AT-004 (no bypass, exists), AT-005 (one-time code), plus new tests for replay, recovery code once, V window, reset delay | Verification of the above |

## 3. What stays as it is until the decision

- The normal program opens no session (`register_factor`). Every V route answers 403 `verification_required` (M2-C7). Password reset completion answers 403 `verification_required` (`ResetFactorCheck.FactorNotAvailable`).
- Only the insecure-test build replaces these three points. `NoSecondFactorBypassTest` enforces this for sign-in and reset.

## 4. Requirements that wait for B-8

FR-IAM-002 (4 criteria), FR-IAM-005 (3), FR-IAM-006 (5, also needs B-7, PA-46, N-2, D-24), FR-IAM-009/4, completion of the operator setup (FR-IAM-008, also B-7).
