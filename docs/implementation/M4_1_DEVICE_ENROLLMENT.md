# M4-1: device enrollment on the server

Built on 2026-12-26 after the answer "D-110 A, D-158 A, D-159 and D-160 approved; build M4-1" (register §1.24).
Two builds existed (`feat/part1`, `feat/part2`); on 2026-12-26 they were unified on `feat/m4-1-unified` with
`feat/part2` as the base, parts of `feat/part1` ported, and the gaps of `M4_1_IMPLEMENTATION_PLAN.md` §15 closed.
This file records the unified build. **Not accepted:** the Product Owner accepts a part.

## 1. What exists

| Area | Built |
|---|---|
| Agent TLS name (D-158 A) | Optional settings `classguard.agent.server-name`, `classguard.agent.certificate-file`, `classguard.agent.private-key-file` (all three or none). One port, a second `SSLHostConfig` with `optional_no_ca` and `DeviceKeyTrustManager` (D-156), TLS 1.3 and 1.2, `strictSni` |
| Device key (D-156) | Exactly one self-signed EC P-256 certificate (subject = issuer, signature verified with its own key); no authority named, dates not checked, identity never decided by TLS. Fingerprint: SHA-256 of the DER SubjectPublicKeyInfo (`platform.api.DeviceKeys`) |
| Route separation (ADR-009) | `AgentNameFilter`: `/agent/` only on the agent name, nothing else there, 404 otherwise; agent bodies at most 64 KiB, no chunked bodies (413). `RouteRule.Access.ENROLLMENT` (only for `/agent/` patterns): the route needs a device key in the TLS connection (else 401 `credential_refused`, before any work); a request with a device key never reaches a console route |
| `POST /agent/v1/enroll` (FR-DEV-002) | Body: token, publicKey (Base64 SPKI DER, must equal the connection key), name, os, osVersion, agentVersion, keyProtection. 201 new device / 200 repeat, `{deviceId, fingerprint, expiresAt}` with `no-store`. Organization only from the token (lookup by hash, then `FOR UPDATE` in the organization). One neutral 401 for every refusal; 422 with the field for invalid facts |
| Device and credential | `device.internal.DeviceEnrollment` is the only writer: device `pending`, `corporate`, revision 1, event `enrolled`, record `device.enrolled`; credential with `started_at` (expiry computed: start + 90 days); token `used` with `device_id`, record `enrollment.token_used`; all in one transaction |
| Key already in use (AC-05.3) | No lookup of credentials across organizations: the UNIQUE fingerprint (23505) refuses, the transaction is rolled back, the token stays open, the refusal is recorded. Only 23505 counts as "key in use"; deadlocks and serialization failures stay storage errors |
| Suspended organization | Refused (`organization_suspended`); to be confirmed by the PO (not in the plan) |
| Repeat (PA-11 proposed rule) | Same token and key within 24 hours of the use: the same device while pending or active and the credential not ended; no audit record (D-160 proposal, plan §7.4), only an operational log line; revoked or retired: refused (`revoked`). PA-11 stays open |
| Limits (D-159) | 10 failures per direct address (IPv6 /64) in 15 minutes, checked and counted in one step, at most 100,000 networks (fail closed); successes and invalid requests give their count back; 429 `limit_reached` with `Retry-After`. Console: 300 requests per actor per minute on **every** signed-in `/api` route (`ConsoleLimitFilter`, Q5) |
| Refusal records (D-160) | `enrollment.refused` with reason `unknown`, `key_not_proven`, `organization_suspended`, `cancelled`, `expired`, `key_in_use`, `used` or `revoked`; token's organization, unknown token in the platform log; 200/hour and 2,000/day as single records (own family), then counted as `ENROLLMENT_REFUSED` (own window column, apart from sign-in). Never the token, its hash or the key |
| Database (`0018-enrollment.sql`, version 18) | Insert rights on `app.device` / `app.device_credential`, `UPDATE (used_at, device_id)` on tokens; **restrictive insert policies** (device pending with no lifecycle time; credential not ended, never used); `enrollment_refused` window columns; one SECURITY DEFINER lookup `lookup.enrollment_token(hash)` returning organization and id only |
| Console | Used tokens link to their device; pending devices; Credential card on device details (fingerprint, state, start, expiry, first use, end, protection) |
| Contract | `api/openapi.yaml`: `/agent/v1/enroll`, the general console limit, `EnrollmentToken.deviceId`, `DeviceDetails.credential` |

Not built (open decisions): heartbeat and activation (D-157), `agentAddress` (D-161), PA-16, any other agent route,
the Go agent (M4-2). Not ported from `feat/part1`: `AgentTlsTest` (full-server TLS test); the TLS behaviour is covered
by `AgentTlsNameTest`, `DeviceKeyTrustManagerTest` and the E2E run.

**Time-zone fix (2026-12-26, change file 0019, structure version 19).** `+ interval '90 days'` in a table check depends on the session time zone (the JDBC driver takes it from the JVM): across a change of daylight saving time it is 2159 or 2161 hours, while the server writes exactly 2160. This hit the known-browser checks of 0005 (sign-in 503 with the JVM in `America/New_York`); 0019 rewrites them in hours (`user_known_browser_lifetime`, `operator_known_browser_lifetime`). The credential's end is computed, not stored, so no credential check exists. `TimeZoneIndependentChecksTest` refuses any check with a day, month or year interval.

## 2. Checks (2026-12-26, no Docker)

| Check | Result |
|---|---|
| Backend | Full suite on native PostgreSQL 18.1 (`-Pclassguard.test.native-postgres=/usr/lib/postgresql/18/bin`, `support/NativeCluster`); 3 tests need the container itself (`exec`) and are skipped, never counted as passed. Numbers: `AUTONOMOUS_PROGRESS.md` |
| Database-backed redemption | `EnrollmentRedemptionDatabaseTest` (real storage, audit log and device registration): enrollment, repeat without record, key of another organization refused with the token open, restrictive policies, own refusal counter, network limit |
| Console | Type check; Vitest |
| End to end | Playwright against the insecure-test server on native PostgreSQL with the agent TLS name and real P-256 device keys: `device-enrollment.spec.ts` (enroll, repeat, refusals, expiry, race, tenant isolation, revoke, audit, 429, name separation) and the other specs; no token or key in the server log, no `ERROR` |

## 3. How to repeat the end-to-end run

As in `M3_CONSOLE_E2E.md` §3, with the three `classguard.agent.*` settings (a certificate for the agent name from the
same test authority) and `CLASSGUARD_E2E_URL`, `CLASSGUARD_E2E_ACCOUNTS`, `CLASSGUARD_E2E_AGENT_NAME`, optionally
`CLASSGUARD_E2E_PSQL` (superuser psql arguments, to age a token and read refusal reasons) and
`CLASSGUARD_E2E_EVIDENCE`. Accounts: `owner@`, `admin@` (name "Ilhom IT"), `reader@` in `e2e-school`, `other@` in
`e2e-other`. The failure key file must be text. The D-159 limit is in memory: restart the server before a second run.
