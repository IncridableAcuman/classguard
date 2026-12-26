# M4-1 — Real device enrollment (2026-12-26)

| Field | Value |
|---|---|
| Authority | Register §1.24: D-110 option A (rest), D-158, D-159, D-160 `APPROVED` 2026-12-26; §1.25: PA-11, D-162, D-163, D-164; D-155, D-156 (§1.23); FR-DEV-002, AC-05.2 to AC-05.4, AT-023 to AT-025 |
| Status | Server side **accepted** on 2026-12-26 (D-164); real Linux device and pending → active after M4-2. Current state: `M4_1_DEVICE_ENROLLMENT.md`. Docker/Testcontainers and VM checks `DEFERRED` |
| Not done | A real ClassGuard agent (M4-2, not approved): the "device" of every check below is a **test client**, not the agent on a real device. D-161 `OPEN`: no `agentAddress`. Agent authentication on any other route, heartbeat and activation wait for D-157 (every enrolled device stays `pending`) |

> **Changed after this record (2026-12-26, `feat/m4-1-unified`):** the agent route is an `ENROLLMENT` route rule (device key required, 401 before any work); `lookup.device_fingerprint_taken` is removed (only the unique fingerprint refuses a key in use); 0018 has restrictive insert policies; a repeat writes no `enrollment.repeated` record; refusals above the limits are counted as `ENROLLMENT_REFUSED`, not `OVER_LIMIT`; the console limit covers every signed-in route. Current state: `M4_1_DEVICE_ENROLLMENT.md`.

## 1. What exists

| Layer | Content |
|---|---|
| Route | `POST /agent/v1/enroll` (JSON: `token`, `publicKey`, `name`, `os`, `osVersion`, `agentVersion`, `keyProtection`), only on the agent TLS name. 201 new device / 200 the same device again (PA-11), both `{deviceId, fingerprint, expiresAt}` with `no-store`; 401 `credential_refused` for every refusal; 422 `invalid_value` with the field; 429 `limit_reached` with `Retry-After`; 413 above 64 KiB or without a length; 503 in the storage state; 404 on the console name |
| TLS (D-156, D-158) | One port, two TLS names, `strictSni`. On the agent name: TLS 1.3/1.2, client certificate `optional_no_ca`, trust manager accepts exactly one self-signed EC P-256 certificate (signature checked, no validity dates, no authority names sent). Agent routes answer only when Host is the agent name; console routes never on it. Settings: `classguard.agent.server-name`, `.certificate-file`, `.private-key-file` (all or none; lower-case DNS name with two labels, not `localhost`) |
| Proof of key | `publicKey` (DER SubjectPublicKeyInfo, Base64, P-256 only, exact re-encoding) must equal the key of the TLS connection; otherwise `key_not_proven`. The private key never reaches the server (AC-05.2) |
| Transaction | Token row `FOR UPDATE` in the token's organization (found by SHA-256 through `lookup.enrollment_token`); checks: organization active, not cancelled, not used (else repeat rule), not expired, key not used by any device (`lookup.device_fingerprint_taken`, plus the unique index: a race ends as `key_in_use`). Then device (`pending`, `corporate`), credential (fingerprint = SHA-256 of the key; 90 days from start), device event `enrolled`, token `used` with `used_at` and `device_id` (only from `open`), audit `device.enrolled` and `enrollment.token_used` — one transaction |
| Repeat (PA-11) | Same token and same key within 24 h of the use, device `pending` or `active`, credential not ended → 200 with the same device and `enrollment.repeated`. Another key → `used`; after 24 h → `used`; revoked or retired device → `revoked` |
| Refusals (D-160) | `enrollment.refused` with `details.reason` (`unknown`, `used`, `expired`, `cancelled`, `key_not_proven`, `key_in_use`, `revoked`, `organization_suspended`) in the token's organization log, or the platform log if the token is unknown; result `refused`, actor kind `device` without id. Single records up to 200/h and 2,000/day per log (FR-AUD-004/1), then counted as `OVER_LIMIT` in the 15-minute summary. Never the token, its hash or the key |
| Limits (D-159) | 10 failed attempts per network (IPv4 address, IPv6 /64) in a sliding 15 minutes, in memory, then 429 before any work. Successes (new and repeated) and 422 do not count. At most 100,000 networks; when full and nothing has expired, the request is limited (fails closed). Token routes: 300 requests per user and minute (429) |
| Database | Change file `0018-enrollment.sql` (structure version 18): `classguard_app` gets INSERT on `app.device` and `app.device_credential` and UPDATE of `used_at`, `device_id` on `app.enrollment_token`; two SECURITY DEFINER lookups owned by `classguard_lookup_owner`, EXECUTE only for `classguard_app`, column-only SELECT rights |
| Modules | `device.api.DeviceRegistration` (implemented only by `device.internal.DeviceEnrollment`), `platform.api.DeviceKeys`, `SlidingWindowLimit`, `ConsoleRequestLimit`, `audit.api.FailureFamily`. `EnrollmentBoundaryTest`: only `DeviceEnrollment` inserts devices and credentials, only `EnrollmentRedemption` marks tokens used, the enrollment routes are exactly the five listed |
| Console | Enrollment tokens: a used token links to its device ("View device"; plain text without `device.read`). Devices: "Pending enrollment" switch with its own explanation and empty state. Device details: pending notice, **Credential** card (state, SHA-256 fingerprint, key protection, issued, expires, first used, ended with reason) — never a key |
| Contract | `api/openapi.yaml`: `/agent/v1/enroll`, schemas `Enrolled`, `Credential`, token `deviceId`, 429 on token routes. `OpenApiContractTest` compares `/api` and `/agent` routes |

## 2. Verification

| Check | Result |
|---|---|
| Backend unit and slice tests (non-Docker, 37 Testcontainers classes excluded) | 457/457 PASS (after the fix below) |
| Real TLS on embedded Tomcat (`AgentTlsNameTest`) | 6/6 PASS: P-256 over TLS 1.3 and 1.2; no authority names; console name never asks for a certificate; RSA, P-384 and authority-signed chains refused; Host ≠ TLS name → 400; TLS 1.1 refused |
| Change files 0001–0018 on native PostgreSQL 18.1 | PASS; rights checked (INSERT device yes, DELETE no; UPDATE `device_id` yes, `token_hash` no; EXECUTE on both lookups) |
| Console unit tests | 90/90 PASS (token link, pending list and empty state, credential card valid/ended, no key shown) |
| Browser + agent E2E (`console/e2e/device-enrollment.spec.ts`, insecure-test server on native PostgreSQL, agent name `agent.classguard.test`) | **10/10 PASS**, whole suite 32/32, three runs: enroll 201 → token used and linked → device pending with credential in the console; repeat 200 same device; 401 for replay with another key, unknown, cancelled, key in use, key without proof (no certificate, other certificate); RSA key refused in TLS; 422 does not use the token; expired token 401; race for one token → exactly 201 + 401 and one device; other organization's token enrolls only there, 404 across; revoke in the console → credential "Ended (revoked)" → repeat 401; audit `device.enrolled` (actor = device), `token_used`, `repeated`, refusals with all reasons (read from the database); 429 with `Retry-After` exactly after the 10th failure, also for a valid token; agent route 404 on the console name |
| Secrets | The 17 token values and public keys of the run: 0 hits in the server log, 0 in a full data dump of the database. No `ERROR` line, no 5xx |
| Defect found by E2E | A repeated enrollment (200) counted as a failure for the D-159 limit. Fixed (`EnrollmentRedemption.redeem`), unit test `aRepeatIsASuccessAndDoesNotCountForTheLimit` (fails on the old code) |
| `DEFERRED` | All Testcontainers tests (incl. `At107RightsListTest`, database integration), VM checks |
| Deviation | `OpenApiContractTest` (a Testcontainers test) was started **once by mistake** without the exclusion script and ran on Docker: 4/4 PASS. Against the mission's instruction; not counted as the deferred Docker validation. No container was left behind |

How to repeat: `M3_CONSOLE_E2E.md` §3, plus a P-256 certificate and key for the agent name (SAN), the three
`classguard.agent.*` settings, and `CLASSGUARD_E2E_AGENT_NAME` (optional `CLASSGUARD_E2E_PSQL` for the expiry and
reason checks). The network limit is in memory: restart the server between runs.

## 3. Known limits (honest status)

- **No real device yet.** Acceptance asks for "a real device"; there is no agent (M4-2). The test client does what the
  agent will do (own key, TLS proof, token), but it is not the agent, and no VM was used.
- Devices stay `pending`: activation needs the first heartbeat, which needs agent authentication (D-157).
- The D-159 counters are per server process and are lost on restart (approved as in-memory).
- `agentAddress` is not returned (D-161 `OPEN`); the installer must be given the agent name by other means.
- Docker-based tests were updated where needed but not run.
