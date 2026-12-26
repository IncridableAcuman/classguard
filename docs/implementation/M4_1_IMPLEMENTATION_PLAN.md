# M4-1 implementation plan: real device enrollment (2026-12-26)

**Status: plan. Nothing in it is approved.** It may be carried out only after the Product Owner approves the items of
§13. The decisions and their options are in `M4_1_DECISION_REQUESTS.md` (§1–§12); this file says **how** M4-1 would be
built and which technical claims were checked.

**Correction of 2026-12-26 (later): code exists.** This plan was written against `main` at `fbbc098`, when nothing of
M4-1 was built. Since then `main` moved to `719d96a` ("Merge branch 'feat/part1'", with `c4e2e8c` and `7509ad2`, not yet
on `origin`), which contains an M4-1 **backend** (§15). The register on `main` at `719d96a` still shows D-110 (rest),
D-158, D-159, D-160 and D-161 as `OPEN`, and PA-11 Open in SRS §11.1. A merge of `feat/part2` (`b09b2b0`, a second,
independent M4-1 backend) was started in the main worktree and is unresolved. This plan does not resolve or judge that
merge; it is not accepted work.

**A record outside `main`.** Branch `feat/part2` (worktree `classguard-feat2`, commit `96716c2`, not merged) contains
a register section §1.24 that records the answer "Approve D-110 A, D-158, D-159, D-160, PA-11 as recommended" with
status `APPROVED`, and D-161 still `OPEN`. That answer refers to the first-pass recommendations (§1–§5 of the request
document); the later sub-questions (Q4, Q5, Q7, ADR-014, repeat telemetry, Q10, and the summary gap of §7.3 below) are
not in it. This plan follows `main` and treats every item as open; §13 shows per item what that record covers.

Legend for every claim below: **VERIFIED** (checked by running something or by reading code on `main`), **VERIFIED
(static)** (read from code or bytecode, not run in the target setting), **UNVERIFIED** (needs a prototype or a test that
cannot run yet), **CORRECTED** (an earlier statement of ours was wrong).

## 1. Scope

In M4-1: `POST /agent/v1/enroll` on the agent TLS name; token redemption; pending device and its credential in one
transaction; refusal records; enrollment and console request limits; the console changes that make the result usable;
OpenAPI; tests. **Not in M4-1:** the Go agent (M4-2), heartbeat and activation (D-157, M4-3), authentication of any other
agent route, copy detection and the earlier-record link (FR-DEV-003, PA-16), credential renewal, production
certificates (D-35), network exposure of the agent name (D-120).

## 2. Verification of the ten technical claims

Evidence for the TLS items: a scratch trial on 2026-12-26 with the server's own `tomcat-embed-core` 11.0.30, JDK 21.0.13,
OpenSSL 3.0.13 as client, one port, names `console.trial.test` and `agent.trial.test` from a throwaway test authority,
`strictSni=true`, a device-key trust manager on the agent name only. Evidence for the database items: a throwaway native
PostgreSQL 18.1 cluster in the scratch area, `database/setup/roles.sql` and the real change files 0001–0017 applied as
`classguard_migration` (structure version 17), then the proposed 0018 rules tried as `classguard_app` inside a rolled-back
transaction. Neither is product code; nothing was committed or left running.

| # | Claim | Result | Evidence |
|---|---|---|---|
| 1 | Two TLS names on one port work with the embedded Tomcat | **VERIFIED** on Tomcat 11.0.30 alone. **VERIFIED (static)** for Spring Boot 4.2.1: `server.ssl.server-name-bundles` exists (`spring-boot-web-server-4.2.1`), `SslConnectorCustomizer.customize(bundle, Map<name,bundle>)` builds one `SSLHostConfig` per name, and `TomcatWebServerFactory.customizeConnector` calls `customizeSsl` **before** the application's `TomcatConnectorCustomizer`s. **UNVERIFIED:** the whole thing inside the server's Spring context | Trial; `javap` of `spring-boot-tomcat-4.2.1` |
| 1a | `strictSni` is already on | **CORRECTED:** set nowhere in `server/src` (DEPLOYMENT_ARCHITECTURE says "switched on"). With one name it has no effect today; M4-1 must set it | grep |
| 2 | The trust manager can be limited to the agent name | **VERIFIED:** `SSLHostConfig.setTrustManagerClassName` and `setCertificateVerification` are per host config. Console name: no CertificateRequest even when the client offers a key. Agent name: CertificateRequest, **no authority names sent**; self-signed P-256 accepted (fingerprint seen by the servlet equals OpenSSL's SHA-256 of the SubjectPublicKeyInfo); RSA, P-384 and an authority-signed P-256 key refused (alert 46); no key → connection works without identity. Spring's `SslConnectorCustomizer` applies **one** `clientAuth` to every name, so per-name client authentication needs the application's own connector customizer | Trial cases E, B, D, H1–H3; `javap` |
| 2a | Name and Host must match | **VERIFIED:** SNI agent + Host console → 400; SNI console + Host agent → 400; no SNI + Host agent → 400; no SNI + Host console → 200 (the console is the default name). TLS 1.1 refused (`protocol version` alert) | Trial F, G |
| 3 | Resumed TLS sessions cannot bypass identity checks | **VERIFIED, with one finding.** A session made on the agent name is **not** resumed on the console name (full new handshake, no certificate), for TLS 1.3 and 1.2. A session made on the agent name **is** resumed on the agent name, and the request again carries the device certificate **without a new proof of the private key in that connection** (normal TLS). Therefore (a) the database check of the fingerprint on every request (D-156 (5), (6)) is required, and (b) how long agent sessions may be resumed is a security question (§12.3). Tomcat has `setSessionTimeout`, `setSessionCacheSize`, `setDisableSessionTickets` per host config (API **VERIFIED**, behaviour **UNVERIFIED**) | Trial (resumption with `-sess_out`/`-sess_in`) |
| 4 | `Access.ENROLLMENT` fits the route security | **Fits, with three required changes.** (a) `RouteAccess.decide(rule, principal, verification)` sees only the console principal; ENROLLMENT needs the request (name the request came in on, presence of a client key). (b) There is no host concept in `RouteRule`; "agent routes only on the agent name, console routes never there" is best one platform filter for all routes, not a field per rule. (c) `ConsoleRequestFilter` and `SessionCookieFilter` act only on `/api/` (**VERIFIED**): an agent POST passes them without Origin or cookie (correct), but therefore also gets **no body limit**; the agent route needs its own (NFR-SEC-006). Also: `ConsoleRequestFilter` hard-codes the console Origin as `https://localhost:<port>`; with a console-name setting the Origin rule must use it. `RouteRulesTest` keeps a hand-written map "equals its row in the SRS"; the agent route is added to it | `RouteAccess`, `WebSecurityConfiguration`, `ConsoleRequestFilter`, `SessionCookieFilter`, `RouteRulesTest` |
| 5 | A new `device.api` contract respects module boundaries | **VERIFIED.** `ModuleRules` approves enrollment → device, identity, audit, platform. `device.api.GroupReach` already shows the pattern: methods take the caller's `StorageSession` and work inside its transaction and row rules. `device/api/package-info.java` already says enrollment "will create devices through this API". `DeviceCredential` belongs to the device module (DATABASE_ARCHITECTURE §1). enrollment → identity is not needed in M4-1 | `ModuleRules`, `GroupReach`, DATABASE_ARCHITECTURE |
| 6 | The SECURITY DEFINER lookup follows existing conventions | **VERIFIED.** Convention (0012 and six other lookups): owner `classguard_lookup_owner` (NOLOGIN, BYPASSRLS, no other right), column-level SELECT for it, `LANGUAGE sql STABLE SECURITY DEFINER`, `SET search_path = pg_catalog, pg_temp`, `REVOKE ALL … FROM PUBLIC`, EXECUTE only to `classguard_app`; `At107RightsListTest` lists every lookup function with owner and `definer=true`. The proposed `lookup.enrollment_token(text)` written this way returned organization and token without a context, while a direct read gave 0 rows | `roles.sql`, `0012`, `At107RightsListTest`, probe T1, T1b |
| 7 | 0018 keeps tenant isolation and least privilege | **VERIFIED in the probe:** insert into another organization refused by the existing row rule (T5); restrictive INSERT policies refuse an `active` device (T4) and an ended credential (T7) while the existing revoke path still works (T12); the application still cannot change a token label (T9) or delete devices (T15); marking a token of another organization changes 0 rows (T10); `used_at < expires_at` still enforced (T11). **UNVERIFIED** until written: the full `At107RightsListTest` with 0018 (Docker) | Probe T3–T15 |
| 8 | A separate refusal budget fits the audit architecture | **Fits, with work.** `AuditLog.recordFailureWithinLimit(session, record, perHour, perDay)` counts only `JdbcAuditLog.FAILURE_ACTIONS` = `signin.*` actions; the predicate must become a parameter (or a second method). Window tables `app.organization_audit_window` / `app.platform_audit_window` have one column per `CountedKind`; a new kind needs a column and a grant. **Finding (pre-existing, not M4-1):** no code writes the 15-minute **summary records** (FR-AUD-004/2–3); only the counters exist, for sign-in as well. "Then 15-minute summaries" in D-160 therefore depends on a part that is not built; it is not recorded as a gap in the M1 part 8–10 reports | `JdbcAuditLog`, `CountedKind`, `0006-sign-in.sql`; grep for `summarized` in `main`, `retention`, `partition`: none |
| 9 | Repeat behaviour fits the database constraints | **VERIFIED.** `fingerprint` UNIQUE over all organizations and all time: a second credential with the same key in another organization fails with `23505` on `device_credential_fingerprint_key` although the row rules hide the first row (T13). `ErrorMapping` maps 23505 to `StorageException.Conflict` (same class as 40P01, 40001), and `JdbcStorage` does **not** retry, so redemption distinguishes the case by `sqlState()`. PostgreSQL's message names the key value, but the log formatter writes exception classes **without messages** (part 6) and `StorageException` carries only the SQLSTATE: no leak. The token row holds `device_id`, and `(used_at IS NULL) = (device_id IS NULL)` and `used_at < expires_at` hold for redemption (T8, T11). The repeat window `used_at + 24 h` (Q10) needs no new column | Probe T8, T11, T13; `ErrorMapping`, `JdbcStorage`, `ClassGuardLogFormatter` |
| 10 | The planned tests can run without Docker | **Partly.** Runs without Docker: pure unit tests (rules, limiter, trust manager), Mockito-based service tests (as `EnrollmentTokensTest` today; useful but **not acceptance evidence**), TLS tests on an embedded Tomcat without a database (the trial shows Tomcat runs alone; the JUnit form is **UNVERIFIED** until written), console `vitest` and `tsc`, native PostgreSQL rights checks (as above), Playwright against the insecure-test server on native PostgreSQL (recipe used on 2026-12-26 for M4-0). **Cannot run without Docker:** every JUnit database test: `support/TestDatabase` is built only on Testcontainers and has no external-database mode (38 test classes use it today); they are written and recorded **DEFERRED**, never PASS. **UNVERIFIED:** a Playwright spec starting the Java enrollment client as a child process | `TestDatabase`, `EnrollmentTokensTest`, `console/playwright.config.ts` |

## 3. Architecture of the slice

```mermaid
graph LR
  AG["Test client now / Go agent in M4-2"] -->|"TLS, agent name, self-signed P-256 key"| TC["Tomcat: one port, strictSni"]
  BR["Browser"] -->|"TLS, console name, no client key"| TC
  TC --> HB["platform: host boundary filter"]
  HB -->|"/agent/** only on agent name"| EC["enrollment: AgentEnrollmentController"]
  HB -->|"/api/** and console files only on console name"| API["existing console routes"]
  EC --> RD["enrollment: Redemption"]
  RD --> LIM["platform: request limits"]
  RD --> DA["device.api: DeviceEnrollment"]
  RD --> AU["audit.api: AuditLog"]
  DA --> DB[("PostgreSQL, row rules")]
  RD --> DB
```

- **TLS (D-158, D-156).** Spring keeps the console name as today (bundle `server.ssl.bundle`); the agent name is a
  second bundle through `server.ssl.server-name-bundles`. An application `TomcatConnectorCustomizer` in
  `platform.internal` then sets `strictSni=true` on the connector and, on the agent host config only,
  `certificateVerification=optional` and `trustManagerClassName` = the device-key trust manager. Fallback if the
  Spring path fails in the prototype: the customizer builds both host configs itself (as in the trial).
- **Identity on the request.** `platform.api` offers the client key of the connection (from
  `jakarta.servlet.request.X509Certificate`) and the name the request came in on; enrollment never reads Tomcat types.
- **Routes.** `RouteRule.Access.ENROLLMENT` for `POST /agent/v1/enroll`; `RouteAccess.decide` receives the request
  facts; a platform host boundary filter refuses `/agent/**` on the console name and everything else on the agent name
  (404, no detail). An own body limit for `/agent/**` (enrollment: small, value in §12.2).
- **Modules.** enrollment → `device.api.DeviceEnrollment` (creates the pending device, its credential and its
  `device_event` inside the caller's `StorageSession`), enrollment → `audit.api`, enrollment → `platform.api`. No new
  module arrow.

## 4. Implementation sequence: four slices

Every slice ends with its tests, `tsc`/`vitest`, the native checks of §10, a commit (only when authorized), and an entry in
`AUTONOMOUS_PROGRESS.md`. Backend and console change together; **slice 1 has no endpoint and no capability of its own,
so it is delivered only together with slice 2** (no backend endpoint without console integration).

### Slice 1: agent TLS name (D-158, D-156)

Backend: settings `classguard.tls.console.name`, `classguard.tls.agent.name`, `classguard.tls.agent.certificate-file`,
`classguard.tls.agent.private-key-file` in `ConfigurationValidator` / `ClassGuardConfiguration` (required, no defaults,
like the present TLS files); `server.ssl.server-name-bundles`; connector customizer; `DeviceKeyTrustManager` (exactly one
certificate, EC P-256, self-signed and self-verified, `getAcceptedIssuers()` empty, `checkServerTrusted` always refuses);
host boundary filter; `Access.ENROLLMENT`; Origin rule from the console-name setting; agent body limit; the local certificate
preparation issues the agent name too (**to confirm:** which script makes the server's local certificate for E2E runs;
`database/scripts/prepare-tls.sh` is the database's and issues `IP:127.0.0.1, DNS:localhost`). Server stays on
`127.0.0.1` (D-81, D-120). Console: none.

### Slice 2: redemption, pending device, credential (D-110 rest, PA-11, Q10)

Backend:
1. `enrollment.internal.RedemptionRules`: a pure function from (token state and times, linked device state, its
   credential, presented key, TLS key, now) to one decision: `ENROLL`, `REPEAT(deviceId)`, or `REFUSE(reason)`; the cases
   of §8.
2. `enrollment.internal.Redemption`: limiter check (slice 3 adds it; until then a placeholder that cannot be shipped);
   `lookup.enrollment_token(hash)` outside the organization context; then work **inside** the token's organization:
   `SELECT … FOR UPDATE` on the token; read the linked device and credential if `device_id` is set; decide; for `ENROLL`:
   `DeviceEnrollment.createPending(session, …)` (device `pending`, ownership `corporate`, `suspected_copy=false`,
   revision 1; credential with SHA-256 of the SubjectPublicKeyInfo, `key_protection` as reported, `started_at`;
   `device_event` "enrolled"), then token `state='used', used_at, device_id`, then the audit records "token used" and
   `device.enrolled` (SRS §7.4) in the same transaction before the answer (FR-AUD-004/4). On `23505` for the fingerprint:
   roll back, refuse with reason `key_ended`, token untouched.
3. Answer (SRS §6.4): `deviceId`, `fingerprint`, `expiresAt` = `started_at + 90 days` (computed; no column). Every
   refusal: 401 `credential_refused`, identical body and headers.
4. Input checks: `publicKey` is base64url DER SubjectPublicKeyInfo of an EC P-256 key and byte-equal to the TLS key;
   `name` 1–255 characters without control characters; `os` one of `linux`, `windows`, `macos`; `osVersion` ≤100;
   `agentVersion` ≤40; `keyProtection` ≤40 (table checks of 0014); unknown fields 400 (StrictJson). The token is read only
   from the body, never from the address or a header.
5. `NoEnrollmentBypassTest` is **replaced** (not deleted) by a test that allows exactly: inserts into `app.device` /
   `app.device_credential` only in the `DeviceEnrollment` implementation; `used_at` / `device_id` set only in
   `Redemption`; `/agent/**` only in enrollment web; the trust manager referenced only by the connector customizer.

Console (same slice):
- Token list: answer adds `deviceId` (an addition, allowed within version 1); a used token shows "Used <time>" with a
  link to the device.
- Device list and details already show `pending`, `never_connected` and `keyProtection` (verified in the code); add the
  pending hint "waiting for first contact" and update `console.spec.ts`, whose empty-state comment names D-110.
- `possibleEarlierDevice` stays empty (FR-DEV-003, M4-1b).

### Slice 3: limits and refusal records (D-159, D-160)

Backend: `platform` limiter (§6); enrollment address limit; console limit filter; refusal records (§7) with the
parameterized budget and the new counted kind; telemetry through the existing `HourlyRefusals`. Console: the API client
handles 429 `limit_reached` with `Retry-After` ("Too many requests. Try again in N seconds."); `client.test.ts` covers it.

### Slice 4: `agentAddress` (D-161)

Backend: the creation answer of `POST /api/v1/enrollment-tokens` returns `agentAddress` = agent name and port; test
`creationReturnsEachValueOnceWithNoStoreAndNoAgentAddress` changes accordingly. Console: the token reveal card shows the
address with a copy button.

## 5. Database migration 0018 (structure version 17 → 18)

Only after approval; written in the style of 0012 and 0016; checked as in §2.

1. `GRANT SELECT (organization_id, id, token_hash) ON app.enrollment_token TO classguard_lookup_owner`;
   `lookup.enrollment_token(token_hash text) RETURNS TABLE (organization_id uuid, token_id uuid)` as SECURITY DEFINER per
   §2 item 6. It returns nothing else: state, times and device are read afterwards inside the organization with a row lock.
2. `GRANT UPDATE (used_at, device_id) ON app.enrollment_token TO classguard_app` (`state` is already granted).
3. `GRANT INSERT ON app.device, app.device_credential TO classguard_app`, plus restrictive INSERT policies:
   device `state='pending' AND suspected_copy=false` and every lifecycle time and `removal_confirmed` empty; credential
   `ended_at`, `end_reason`, `first_used_at` empty. (`device_event` INSERT exists already.)
4. Column `enrollment_refused integer NOT NULL DEFAULT 0 CHECK (>= 0)` in both audit window tables and in their UPDATE
   grants.
5. Structure version 18 with the existing "exactly one row changed" block; `StructureVersion.EXPECTED = 18`.
6. `At107RightsListTest`: new function line and new rights.

Not added: a fingerprint column on tokens, a credential expiry column, a cross-organization credential lookup (that is
D-157), any DELETE right.

## 6. Request limits and memory bounds (D-159)

- **Enrollment:** key = direct peer address (`getRemoteAddr()`; IPv6 as /64 like `FailureKey`); counts 401 refusals of
  `/agent/v1/enroll` only (400 malformed not counted); 10 in a rolling 15 minutes; then every request from the address gets
  429 `limit_reached` with `Retry-After` until 15 minutes after the 10th failure (Q4 decides whether valid tokens are
  refused too). Check and count in one atomic step.
- **Console:** key = actor (user or operator) of the session; 300 per minute; 429 with `Retry-After`; all signed-in
  `/api/v1` routes (Q5); sign-in keeps FR-IAM-003 (401, no 429).
- **Bounds:** each table has a fixed maximum number of entries (a setting with a documented value); when full, a new key
  gets 503 `overloaded` with waiting time and no entry is evicted early (as D-76 does for sign-in). Expired entries are
  removed by time.
- **Persistence:** memory only; a restart resets counts (ADR-014, `PROPOSED`). One server process assumed (DEPLOYMENT
  candidate A; D-35 open).
- **Headers:** `Forwarded`, `X-Forwarded-For` never read (no `RemoteIpValve`, no `forward-headers-strategy`: verified).

## 7. Refusal records (D-160)

1. **Routing:** known token (row exists, up to 30 days after its end) → the token's organization log, target the token;
   unknown hash → platform log. Reason (`unknown`, `expired`, `cancelled`, `used`, `device_revoked`, `device_retired`,
   `key_ended`, `key_mismatch`, `no_key`) only in the record. Never the token, its hash, the key or the fingerprint.
2. **Budget (Q7):** single records of `enrollment.refused` up to 200 per hour and 2,000 per day per log, counted
   separately from `signin.*`; above it, counted in the new `ENROLLMENT_REFUSED` window column. Requests refused by the
   address limit (429) are only counted (platform window). Never the reserve.
3. **Summaries:** the 15-minute summary records are not built for any kind (§2 item 8). M4-1 can count, exactly as
   sign-in does today; writing summaries is a separate, pre-existing gap (question in §12.4).
4. **Repeats:** a request that returns the same device creates no audit record; it is counted in telemetry (proposal
   of the decision request, §13 D-160).
5. **Timing:** both the known and the unknown case do one lookup and one write before the answer.

## 8. PA-11 and repeat rules (as `RedemptionRules`)

| Case | Answer | Record |
|---|---|---|
| Valid open token, new key not known anywhere, TLS key = body key | 200, new pending device | "token used", `device.enrolled` |
| Same token and key, linked device `pending` or `active`, credential not ended, now < `used_at + 24 h` (Q10) | 200, same `deviceId` | telemetry only |
| Same token and key after the window | 401 | `enrollment.refused` `used` |
| Same token and key, device revoked or retired | 401 | `device_revoked` / `device_retired` |
| Same token, other key | 401 | `used` (FR-DEV-002/5) |
| New token, key of an existing or ended credential (23505) | 401; token stays open | `key_ended` |
| Body key ≠ TLS key, or no TLS key | 401 | `key_mismatch` / `no_key` |
| Unknown, expired, cancelled token | 401 | `unknown` / `expired` / `cancelled` |

The revoked device keeps its UUID, state, ended credential, events and audit records; nothing is merged or reactivated.

## 9. OpenAPI (`api/openapi.yaml`)

`/agent/v1/enroll` under its own tag with a note that it is served only on the agent name; security scheme
`mutualTLS` (OpenAPI 3.1); request and answer schemas as §4 slice 2; responses 401 `credential_refused`, 400, 413, 429 with
`Retry-After`, 503. `agentAddress` in the token creation answer (slice 4); `deviceId` in the token list (slice 2); a shared
429 response on signed-in `/api/v1` routes (slice 3).

## 10. Tests and acceptance criteria

| Kind | Content | Without Docker? |
|---|---|---|
| Unit | `RedemptionRules` (every row of §8, window edges), limiter (concurrency with many threads, bound, `Retry-After`), trust manager (P-256 self-signed accepted; RSA, P-384, chain, wrong self-signature refused; no issuers), key parsing and comparison | Yes |
| TLS | Embedded Tomcat with the real customizer and generated certificates, no database: no CertificateRequest on the console name; agent name accepts the device key; mismatches 400; TLS 1.1 refused; no cross-name resumption; `/agent/**` 404 on the console name and `/api/**` 404 on the agent name | Yes (JUnit form UNVERIFIED until written) |
| Architecture | Replacement of `NoEnrollmentBypassTest`; `ModuleRules` unchanged; `RouteRulesTest` with the agent route | Yes |
| Service (Mockito) | Order of lock, writes and records; refusal paths | Yes, not acceptance evidence |
| Database (JUnit) | Redemption under row rules, parallel use of one token, 23505 path, audit budget, rights list | **No: DEFERRED** (Testcontainers) |
| Native PostgreSQL | 0018 on a scratch cluster with 0001–0017; the probe cases of §2 as a script | Yes |
| Console | `vitest`: token list link, `agentAddress`, 429 message, pending hint; `tsc` | Yes |
| E2E | Playwright on the insecure-test server and native PostgreSQL, with an enrollment test client in the `insecureTest` source set (token read from a file, never an argument): create token → enroll → device pending → token used with link → repeat gives the same device (AT-025) → other key refused → revoke in the console → repeat refused (AT-126) → used/expired/cancelled/invented tokens give four identical 401 and four records (AT-023) → 11th failure 429 (AT-083) → `agentAddress` shown; grep the evidence for token and key | Yes (child-process client UNVERIFIED) |

Acceptance targets on the server side: AT-022, AT-023, AT-025, AT-126 (`PROPOSED`), AT-083 (enrollment and console
parts). AT-024 and AT-028 need the real agent (M4-2, M4-3). No self-acceptance: the PO accepts M4-1.

## 11. Security checklist

- [ ] Trust manager: exactly one self-signed EC P-256 certificate; no issuers; only on the agent name; reviewed as
      security code (D-156).
- [ ] Console name never requests a client certificate; `strictSni=true`; TLS ≥1.2; no early data.
- [ ] Host boundary: `/agent/**` only on the agent name; everything else never there; session cookies never read on
      the agent name.
- [ ] Proof of possession: body key byte-equal to the TLS key; no key → 401.
- [ ] Organization only from the token row; every write under row rules; restrictive insert policies.
- [ ] Single use under `FOR UPDATE`; the second of two parallel requests sees `used`.
- [ ] One 401 for every refusal: same body, headers, work.
- [ ] No token, hash, key or fingerprint in logs, telemetry or audit text; driver messages stay out of the log.
- [ ] Limiter atomic and bounded; direct address only.
- [ ] Separate refusal budget; 429-refused attempts only counted.
- [ ] Revoked or retired device and its key never return.
- [ ] Device facts length- and character-checked; rendered as text in the console.
- [ ] Agent body limit.
- [ ] Server on loopback (D-120).

## 12. Unresolved technical questions

### 12.1 Confirmed architecture facts

Two names on one port, per-name trust manager and client authentication, `strictSni` mismatch handling, TLS 1.1
refusal, no cross-name resumption (Tomcat 11.0.30); Spring 4.2.1 runs its SSL customizer before application connector
customizers; module arrows and the `device.api` pattern; the lookup-function convention; 0018 rules on PostgreSQL 18.1;
23505 under row rules and its mapping; no driver message in the log; console device pages already show the needed fields;
`TestDatabase` is Testcontainers-only.

### 12.2 Assumptions that need a prototype

1. Two names configured through `server.ssl.server-name-bundles` plus the application customizer **inside the server's
   Spring context** (fallback: the customizer builds both host configs).
2. Local names: console `localhost` (keeps the present E2E and Origin), agent e.g. `agent.localhost`; the test client sets
   SNI directly and needs no DNS. Whether a browser or other tool needs `agent.localhost` to resolve: UNVERIFIED.
3. Which script produces the server's local certificate for E2E, and adding the agent name there.
4. Values for the agent body limit and the limiter table bounds (settings; proposed after measurement in the slice).
5. A Playwright spec starting the Java test client as a child process.
6. Behaviour of `setSessionTimeout` / `setDisableSessionTickets` on the agent name.

### 12.3 Security questions for review

1. **Resumption on the agent name:** a resumed session carries the device certificate without a new key proof. With
   the fingerprint check on every request this is safe for identity; should agent sessions still be short (for example one
   hour) or should resumption be disabled on the agent name? Recommendation: keep resumption with a short timeout, check
   in the review.
2. **Enrollment on a resumed session:** the key was proven in the original handshake of the same session. Accept, or
   require a full handshake for `/agent/v1/enroll`? Recommendation: accept (the session secret is bound to that handshake).
3. **Reviewer of the trust manager:** D-156 requires a review as security code; D-16 (outside reviewer) is `OPEN` and
   due before outside devices. Recommendation: in-repository security review in M4-1, outside review before the pilot.
4. **Shared NAT lockout** (Q4) and **limiter memory** when full (503) — accepted risks to confirm with D-159.

### 12.4 Decisions that need explicit Product Owner approval

All of §13. In addition, new from this verification:
- **Summary records (FR-AUD-004/2–3) are not built for any kind.** Proposal: M4-1 counts enrollment refusals into the
  windows like sign-in today; building the summary writer is a separate task before the pilot (it is required by
  FR-AUD-004 for sign-in already). Needs the PO's confirmation because D-160's wording promises summaries.

### 12.5 Deferred to M4-2 or later

Go agent and real-agent tests AT-024, AT-028 (M4-2/M4-3); D-120 → DK-A before the agent name is reachable from the
network (M4-2); heartbeat, activation and agent authentication of other routes (D-157, M4-3); FR-DEV-003 hint and link,
PA-16 (M4-1b / before policies); credential renewal (FR-AGENT-004); production certificates (D-35); agent request limit of
10 per device per minute (M4-3); outside security review (D-16, before the pilot); documentation corrections of ADR-008's
status line and COMMUNICATION_ARCHITECTURE §3 (after the PO's answer).

## 13. Product Owner approval checklist

Status on `main` stays as it is until the PO answers. "feat/part2 record" says whether branch `feat/part2` (`96716c2`,
not merged) already contains the item; that record is not on `main` and is not treated as approval here.

| ☐ | Item | Exact approval asked | feat/part2 record |
|---|---|---|---|
| ☐ | **D-110 (rest)** | Option A: server-side redemption, pending device and credential under D-156's nine conditions, on the agent name of D-158; database rights of §5 (lookup function, UPDATE of `used_at` and `device_id`, INSERT on `app.device` and `app.device_credential` with restrictive insert policies, window column); replacement of `NoEnrollmentBypassTest` by the narrower test of §4; agent authentication of other routes stays with D-157 | Option A and the rights recorded; restrictive policies, window column and test replacement not mentioned |
| ☐ | **D-158** | Option A: one port, console and agent names, `strictSni=true`; trust manager and optional client certificate only on the agent name; host boundary filter; route checks the kind of sign-in; agent certificate from the local test authority until D-35; loopback only in M4-1. Plus the answer to §12.3 item 1 (agent session resumption) | Option A recorded |
| ☐ | **D-159 Q3** | 10 refused enrollments (401) per direct address (IPv6 /64) in 15 minutes, then 429 with `Retry-After`; memory only; bounded table with 503 when full; headers never used | Values recorded; the bound and 503 not mentioned |
| ☐ | **D-159 Q4** | While an address is limited, valid tokens are refused too (accepting up to 15 minutes of lockout behind a shared NAT) — or accepted | Not answered |
| ☐ | **D-159 Q5** | Console limit 300 per actor per minute on **all** signed-in `/api/v1` routes — or only the token routes | Records "token routes under the general console limit"; scope for other routes not stated |
| ☐ | **D-159 ADR-014** | ADR-014's in-memory limits apply to these limits although ADR-014 stays `PROPOSED` | Mentions ADR-014; its status not addressed |
| ☐ | **D-160 Q6** | Token's organization while its row exists, otherwise platform log; never token, hash, key or fingerprint | Recorded |
| ☐ | **D-160 Q7** | Own budget for `enrollment.refused` (200 per hour, 2,000 per day per log), separate from sign-in, new counted kind; 429-refused attempts only counted | Records "single records up to the FR-AUD-004/1 limits"; separate or shared not stated |
| ☐ | **D-160 repeats** | A request that returns the same device creates no audit record, only telemetry | Not answered |
| ☐ | **D-160 summaries** | Accept counting only in M4-1; the summary writer (FR-AUD-004/2–3) is a separate task before the pilot (§12.4) | Not answered |
| ☐ | **D-161** | Option A: `agentAddress` = agent name and port, returned by token creation once the agent name exists | Explicitly left `OPEN` |
| ☐ | **PA-11 Q9** | "A repeat returns the same device only while it is pending or active and its credential has not ended; otherwise the same 401, recorded. A revoked or retired device enrolls again only with a new token and a new key, as a new device; the old record, its ended credential and its history stay unchanged; the key of a revoked or retired device is never accepted again." | Records the first sentence and proof of the key; the new-token/new-key and never-again parts not stated |
| ☐ | **FR-DEV-002/4 Q10** | The 24-hour repeat window counts from the successful enrollment (`used_at`) | Not answered |

Suggested answer (adjust and send):

> D-110 (rest): APPROVED option A with the rights, policies and test replacement of the plan. D-158: APPROVED A, agent
> sessions resumable with a short timeout. D-159: APPROVED Q3; Q4 refused too; Q5 all routes; ADR-014 applies. D-160:
> APPROVED Q6; Q7 own budget; repeats telemetry only; summaries separate before pilot. D-161: APPROVED A. PA-11: APPROVED
> Q9 text. Q10: from `used_at`.

## 14. Constraints while carrying out the plan

No Docker, Docker Compose, Testcontainers, QEMU/KVM or VM runs unless the PO allows them again; database JUnit tests are
written and recorded DEFERRED. No overlapping Gradle runs. Native PostgreSQL only in scratch clusters; existing local
data is not touched. No secrets in the repository, logs or arguments. No `git reset`, `clean`, `stash`, branch switches or
history rewrites; commit and push only when authorized. The two documentation worktrees (`feat/part1`, `feat/part2`) are
not merged by this plan; both append to the end of `AUTONOMOUS_PROGRESS.md`, as `main` does, so merging needs a manual
resolution.

## 15. Code now on `main` (`719d96a`) compared with this plan

Read from the commits on 2026-12-26 (static reading, nothing run; the working tree is in an unresolved merge, so the
code cannot be compiled or tested now). Not accepted; listed so that review and approval see the gap.

| Plan item | Code on `main` | Gap or deviation |
|---|---|---|
| `Access.ENROLLMENT` with route check of the sign-in kind (§3) | Present (`RouteRule.Access.ENROLLMENT`, `RouteAccess` with the device key; console routes refuse a device key) | Matches |
| Migration 0018 (§5) | `0018-enrollment.sql`, structure version 18: INSERT on `app.device` / `app.device_credential`, UPDATE of `used_at` / `device_id`, `enrollment_refused` window column, lookup `lookup.enrollment_token` (returns state and end too) | **Adds** a stored `expires_at` on credentials (plan: computed); **adds** `lookup.device_credential`, which returns organization, device and state of a key in any organization (plan: no cross-organization credential lookup; least privilege to review); **no** restrictive insert policies (plan §5 item 3) |
| Refusal budget (§7) | Own family for `enrollment.refused` and `CountedKind.ENROLLMENT_REFUSED` | Matches Q7. Summary records still not written (pre-existing, §12.4) |
| Repeat (§7 item 4, §8) | Records `enrollment.repeated` in the audit log | Plan proposes telemetry only (open in §13) |
| 23505 handling (§8, §2 item 9) | Every `StorageException.Conflict` is treated as "key in use" | A deadlock or serialization failure (40P01, 40001) would be answered as a refusal; plan: only 23505 |
| Suspended organization | Not checked during redemption | Not in the plan either; to decide (FR-ORG suspension) |
| Limits (§6) | `FailureLimit` (10 per address or /64 in 15 minutes, at most 100,000 addresses, atomic reservation); `UserMinuteLimit` for the token routes | Console limit only on token routes (Q5 open) |
| `NoEnrollmentBypassTest` replacement (§4 slice 2) | Test unchanged | The unchanged test forbids `INSERT INTO app.device` and any `/agent` route, so it is **expected to fail** on `719d96a` (not run) |
| Console slice (§4) | No change under `console/` | Backend endpoint without console integration, against the PO rule "backend and frontend together" |
| OpenAPI (§9) | No change under `api/` | Missing |
| Native database tests (§2 item 10) | `build.gradle.kts` passes `classguard.test.native-database.*` to `AgentTlsTest`; `TestDatabase` itself unchanged | One test can use native PostgreSQL; the rest stays Testcontainers-only |

Whatever happens with the code, the approvals of §13 are still needed before M4-1 counts as authorized, and the gaps
above must be closed before acceptance.
