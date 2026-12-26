# M4-1: device enrollment on the server

Built on 2026-12-26 after the answer "D-110 A, D-158 A, D-159 and D-160 approved; build M4-1" (register §1.24).
Two builds existed (`feat/part1`, `feat/part2`); on 2026-12-26 they were unified on `feat/m4-1-unified` with
`feat/part2` as the base, parts of `feat/part1` ported, and the gaps of `M4_1_IMPLEMENTATION_PLAN.md` §15 closed.
This file records the unified build.

**Status (2026-12-26, register §1.25, D-164):** the **server-side** enrollment is **accepted**. Not accepted, and
checked only after M4-2: end-to-end work with a real Linux device, and a device moving from `pending` to `active`
(needs the heartbeat, D-157). M4-1 does not mean that a Linux agent exists or is ready: every "device" below is a
test client with its own P-256 key, not the ClassGuard agent.

## 1. What exists

| Area | Built |
|---|---|
| Agent TLS name (D-158 A) | Optional settings `classguard.agent.server-name`, `classguard.agent.certificate-file`, `classguard.agent.private-key-file` (all three or none). One port, a second `SSLHostConfig` with `optional_no_ca` and `DeviceKeyTrustManager` (D-156), TLS 1.3 and 1.2, `strictSni` |
| Device key (D-156) | Exactly one self-signed EC P-256 certificate (subject = issuer, signature verified with its own key); no authority named, dates not checked, identity never decided by TLS. Fingerprint: SHA-256 of the DER SubjectPublicKeyInfo (`platform.api.DeviceKeys`) |
| Route separation (ADR-009) | `AgentNameFilter`: `/agent/` only on the agent name, nothing else there, 404 otherwise; the raw and the decoded path must agree (`/%61gent/`, `/agent;x/` never cross); agent bodies at most 64 KiB, no chunked bodies (413). `RouteRule.Access.ENROLLMENT` (only for `/agent/` patterns): only on the agent name and never with a console session (else 401 `credential_refused`); a request without a device key reaches enrollment and is refused and recorded as `key_not_proven`; a request on the agent name or with a device key never reaches a console route |
| `POST /agent/v1/enroll` (FR-DEV-002) | Body: token, publicKey (Base64 SPKI DER, must equal the connection key), name, os, osVersion, agentVersion, keyProtection. 201 new device / 200 repeat, `{deviceId, fingerprint, expiresAt}` with `no-store`. Organization only from the token (lookup by hash, then `FOR UPDATE` in the organization). One neutral 401 for every refusal; 422 with the field for invalid facts |
| Device and credential | `device.internal.DeviceEnrollment` is the only writer: device `pending`, `corporate`, revision 1, event `enrolled`, record `device.enrolled`; credential with `started_at` (expiry computed: start + 90 days); token `used` with `device_id`, record `enrollment.token_used`; all in one transaction |
| Key already in use (AC-05.3) | No lookup of credentials across organizations: the UNIQUE fingerprint (23505) refuses, the transaction is rolled back, the token stays open, the refusal is recorded. Only 23505 counts as "key in use"; deadlocks and serialization failures stay storage errors |
| Suspended organization (D-162, approved) | A new enrollment is refused: the same neutral 401, recorded with reason `organization_suspended` |
| Repeat (PA-11, approved; D-163) | Same token and same key within 24 hours of the use: the same device while it is `pending` or `active` and its credential has not ended (200). Revoked or retired device: refused (`revoked`); ended credential, another key or after 24 hours: refused (`used`). The old key stays bound to its ended credential (unique fingerprint), so a revoked device needs a new token **and** a new key (`key_in_use` otherwise). A repeat writes no audit record, only the log line `enrollment repeated: device <id>` (no token, hash, key or address), and passes the address limit like every request (D-163) |
| Limits (D-159) | 10 failures per direct address (IPv6 /64) in 15 minutes, checked and counted in one step, at most 100,000 networks (fail closed); successes and invalid requests give their count back; 429 `limit_reached` with `Retry-After`. Console: 300 requests per actor per minute on **every** signed-in `/api` route (`ConsoleLimitFilter`, Q5) |
| Refusal records (D-160) | `enrollment.refused` with reason `unknown`, `key_not_proven`, `organization_suspended`, `cancelled`, `expired`, `key_in_use`, `used` or `revoked`; token's organization, unknown token in the platform log; 200/hour and 2,000/day as single records (own family), then counted as `ENROLLMENT_REFUSED` (own window column, apart from sign-in). Never the token, its hash or the key |
| Database (`0018-enrollment.sql`; `0020-enrollment-fresh-inserts.sql`, version 20) | Insert rights on `app.device` / `app.device_credential`, `UPDATE (used_at, device_id)` on tokens; **restrictive insert policies** (device pending with no lifecycle time; credential not ended, never used; since 0020 both start within 5 minutes of the database time); `enrollment_refused` window columns; one SECURITY DEFINER lookup `lookup.enrollment_token(hash)` returning organization and id only |
| Console | Used tokens link to their device; pending devices; Credential card on device details (fingerprint, state, start, expiry, first use, end, protection) |
| Contract | `api/openapi.yaml`: `/agent/v1/enroll`, the general console limit, `EnrollmentToken.deviceId`, `DeviceDetails.credential` |

Not built (open decisions): heartbeat and activation (D-157), `agentAddress` (D-161), PA-16, any other agent route,
the Go agent (M4-2; decision sheet `M4_2_DECISION_REQUESTS.md`). Not ported from `feat/part1`: `AgentTlsTest` (full-server TLS test); the TLS behaviour is covered
by `AgentTlsNameTest`, `DeviceKeyTrustManagerTest` and the E2E run.

**Time-zone fix (2026-12-26, change file 0019, structure version 19).** `+ interval '90 days'` in a table check depends on the session time zone (the JDBC driver takes it from the JVM): across a change of daylight saving time it is 2159 or 2161 hours, while the server writes exactly 2160. This hit the known-browser checks of 0005 (sign-in 503 with the JVM in `America/New_York`); 0019 rewrites them in hours (`user_known_browser_lifetime`, `operator_known_browser_lifetime`). The credential's end is computed, not stored, so no credential check exists. `TimeZoneIndependentChecksTest` refuses any check with a day, month or year interval.

## 2. Checks (2026-12-26, no Docker)

Last full run, on `main` after the audit fixes and the two tests for §1.25: see the table below. 3 tests need the
container itself (`exec`) and are skipped, never counted as passed. Runs on native PostgreSQL 18.1
(`-Pclassguard.test.native-postgres=/usr/lib/postgresql/18/bin`, `support/NativeCluster`); the image is 18.7.

| Check | Result |
|---|---|
| Backend, full suite | 739 tests in 96 classes, 0 failed, 3 skipped (At193Experiments nv10, At193Nv6 nv6a and nv6b: need the container) |
| Console | Type check clean; Vitest 91/91 |
| End to end | Playwright 32/32 against the insecure-test server on native PostgreSQL, agent TLS name, real P-256 device keys, after migrating a database with rows from structure version 18 to 20; no token or key in the server log, no `ERROR` |

Evidence per decision (test classes in `server/src/test/java/uz/classguard/`, specs in `console/e2e/`):

| Decision | Evidence |
|---|---|
| D-110 (rest) | `EnrollmentRedemptionDatabaseTest.anEnrollmentStoresAPendingDeviceItsCredentialTheTokenUseAndTheRecordsAndARepeatOnlyAnswers`; E2E "a device enrolls with a token: 201, pending, credential, token used and linked, visible in the console" |
| D-158 | `AgentTlsNameTest`, `DeviceKeyTrustManagerTest`, `AgentNameFilterTest`, `RouteRulesTest`; E2E "the agent route does not answer on the console name" |
| D-159 | `EnrollmentRedemptionTest.theEleventhFailureFromOneNetworkIsLimitedBeforeAnyWork`, `aFullLimitTableIsOverloadedNotLimited`, `ConsoleLimitFilterTest`; `EnrollmentRedemptionDatabaseTest.theNetworkLimitRefusesTheEleventhFailureWithAWaitingTime`; E2E "network limit (D-159)" |
| D-160 | `EnrollmentRedemptionTest` (one reason per refusal); `EnrollmentRedemptionDatabaseTest` (200 single records, then `enrollment_refused` counted); E2E "audit: enrollment and every refusal are recorded with a reason, never with a token or key" |
| PA-11 | `EnrollmentRedemptionTest.aRepeatWithTheSameKeyWithin24HoursGivesTheSameDevice`, `anotherKeyALateRepeatAndARevokedDeviceAreRefused`; `EnrollmentRedemptionDatabaseTest.aRevokedDeviceOrAnEndedCredentialNeedsANewTokenAndANewKey` (old token and key: `revoked`; new token with the old key: `key_in_use`, token stays open; new token and new key: a new device; ended credential: `used`); E2E "the same token and key again answers the same device (200)" and "after revocation the repeat is refused" |
| D-162 | `EnrollmentRedemptionTest` (suspended organization → `organization_suspended`, nothing created) |
| D-163 | `EnrollmentRedemptionDatabaseTest` (a repeat adds no audit record); `EnrollmentRedemptionTest.aRepeatFromALimitedNetworkIsLimitedBeforeAnyWork` (the limit applies to a repeat) and `aRepeatIsASuccessAndDoesNotCountForTheLimit`; E2E: no `enrollment.repeated` record, and the token values and keys of the run appear 0 times in the server log |
| D-164 | All of the above; not covered: a real Linux device and `pending` → `active` (after M4-2) |

## 3. How to repeat the end-to-end run

As in `M3_CONSOLE_E2E.md` §3, with the three `classguard.agent.*` settings (a certificate for the agent name from the
same test authority) and `CLASSGUARD_E2E_URL`, `CLASSGUARD_E2E_ACCOUNTS`, `CLASSGUARD_E2E_AGENT_NAME`, optionally
`CLASSGUARD_E2E_PSQL` (superuser psql arguments, to age a token and read refusal reasons) and
`CLASSGUARD_E2E_EVIDENCE`. Accounts: `owner@`, `admin@` (name "Ilhom IT"), `reader@` in `e2e-school`, `other@` in
`e2e-other`. The failure key file must be text. The D-159 limit is in memory: restart the server before a second run.
