# M4-1: device enrollment on the server

Built on 2026-12-26 after the answer "D-110 A, D-158 A, D-159 and D-160 approved; build M4-1" (register §1.24).
**Not accepted:** the Product Owner accepts a part; this file only records what was built and checked.

## 1. What exists

| Area | Built |
|---|---|
| Agent TLS name (D-158 A) | Optional settings `classguard.agent.server-name`, `classguard.agent.tls.certificate-file`, `classguard.agent.tls.private-key-file` (all three or none; the key follows the secret-file rules). One port, a second `SSLHostConfig` for the agent name with `optional_no_ca` and `DeviceKeyTrustManager` (D-156), TLS 1.2 and 1.3, `strictSni` |
| Device key (D-156) | The trust manager accepts exactly one self-signed EC P-256 certificate, names no authority, does not check dates and never decides identity. Fingerprint: SHA-256 over the DER SubjectPublicKeyInfo (`platform.api.AgentKey`) |
| Route separation | `AgentRequestFilter`: the agent name serves only `/agent/`, the console name never serves `/agent/` (404). Agent requests need a device key (401 `credential_refused`), JSON only (415), at most 1 MB (413). `RouteRule.enrollment` is the only kind of rule allowed under `/agent/`; a session never reaches it and a device key never reaches a console route |
| `POST /agent/v1/enroll` (FR-DEV-002) | Body: token, publicKey (base64 SPKI DER, must equal the connection key), name, os, osVersion, agentVersion, keyProtection. Answer 200 `{deviceId, fingerprint, expiresAt}` with `no-store`. Organization only from the token row (looked up by hash, then locked `FOR UPDATE`). One neutral 401 for every refusal |
| Device and credential | `device.internal.DeviceEnrollment` is the only writer: device `pending`, `corporate`, revision 1, event `enrolled`; credential with `expires_at = started_at + 90 days` (database check); the token becomes `used` with `device_id` |
| Repeat (PA-11 proposed rule) | Same token and same key within the token's 24 hours: the same device while it is pending or active (`enrollment.repeated`); a revoked or retired device is refused (`device_ended`). PA-11 stays open |
| Limits (D-159) | 10 failures per direct address (IPv6 /64) in 15 minutes, in memory, reserved before the work starts; then 429 `limit_reached` with `Retry-After`. Token routes: 300 requests per user per minute |
| Refusal records (D-160) | `enrollment.refused` with reason `unknown`, `expired`, `cancelled`, `used`, `key_mismatch`, `key_in_use` or `device_ended`; in the token's organization, for an unknown token in the platform log; 200 per hour and 2000 per day per family as single records, then counted as `ENROLLMENT_REFUSED` in the 15-minute windows. Never the token, its hash or the key |
| Database (`0018-enrollment.sql`, structure version 18) | `device_credential.expires_at`, insert rights for the application account, `enrollment_refused` window columns, SECURITY DEFINER lookups `lookup.enrollment_token(hash)` and `lookup.device_credential(fingerprint)` |
| Console | Used tokens link to their device; device details have a Credential card (status valid, expired, ended or none; key protection; fingerprint in groups of four; issued and valid until) and a "waiting for the first heartbeat" notice for pending devices; empty states no longer say enrollment is unavailable |
| Contract | `api/openapi.yaml`: agent server, `/agent/v1/enroll`, `deviceKey` mutual-TLS scheme, 429 on token routes, `EnrollmentToken.deviceId`, credential fields of `DeviceDetails` |

**Time-zone fix (2026-12-26, change file 0019, structure version 19).** The audit found that `+ interval '90 days'`
in a table check depends on the session time zone, which the JDBC driver takes from the JVM: across a change of
daylight saving time it is 2159 or 2161 hours, while the server writes exactly 2160. With the JVM in
`America/New_York`, enrollment failed with 500 (`device_credential_lifetime`) and sign-in with 503
(`user_known_browser_check`, from 0005, older than M4-1). 0019 rewrites the three 90-day checks in hours
(`device_credential_lifetime`, `user_known_browser_lifetime`, `operator_known_browser_lifetime`); no row or right
changes. `TimeZoneIndependentChecksTest` (Docker, DEFERRED) refuses any check with a day, month or year interval.

Not built (open decisions): heartbeat and activation (D-157), `agentAddress` (D-161), the second-record rule PA-16, any other agent route, the Go agent (M4-2).

## 2. Checks

| Check | Result |
|---|---|
| Backend, non-Docker | 509 tests in 59 classes PASS, including `AgentTlsTest` (20, real server and TLS handshakes), `DeviceEnrollmentServiceTest` (17), `DeviceKeyTrustManagerTest` (8), `FailureLimitTest`, `UserMinuteLimitTest`, `EnrollmentBoundaryTest` |
| Backend, Docker | **DEFERRED**: 34 Testcontainers classes, including `At107RightsListTest` with the 0018 rights |
| Database | All 18 change files applied on native PostgreSQL 18.1 |
| Console | Type check; 88 unit tests PASS; build |
| End to end | Playwright 29 of 29 PASS against the insecure-test server on native PostgreSQL (structure version 18), with a real agent TLS name and a TLS client per device key (openssl P-256). New spec `device-enrollment.spec.ts` (7): enroll, repeat, other key, false token, key mismatch, console views, cross-organization 404, read-only role, name separation, revoke then repeat refused, 429 after 10 failures |
| Evidence | Audit: `device.enrolled`, `enrollment.token_used`, `enrollment.repeated` with actor `device`; refusals with reasons `used`, `key_mismatch`, `device_ended` in the organization log and `unknown` in the platform log. The token value was found neither in the server log nor in a full `pg_dump`, its hash once; none of the 11 device private keys appears in either. Server log: no `ERROR` |

Tomcat warns at start that JSSE TLS 1.3 has no post-handshake authentication. The agent name asks for the key in the
first handshake (chosen by SNI), so this does not apply; TLS 1.3 with a device key passes in `AgentTlsTest` and E2E.

## 3. How to repeat the end-to-end run

As in `M3_CONSOLE_E2E.md` §3, and in addition: start the server with the three `classguard.agent.*` settings (a
certificate for `agent.localhost` from the same test authority) and run
`CLASSGUARD_E2E_ACCOUNTS=<dir> CLASSGUARD_E2E_CA=<ca.crt> NODE_EXTRA_CA_CERTS=<ca.crt> npm run e2e`. The client
connects to 127.0.0.1 with the agent name as SNI, because `agent.localhost` may resolve to `::1` only.
