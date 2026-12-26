# M4-1 readiness: decision requests D-110, D-159, D-160, D-161 and dependency map (2026-12-26)

**Nothing in this document is approved.** It prepares Product Owner decisions; every status below is the one in
`docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` on 2026-12-26. "Approved text" means SRS text entered under
D-02 or a register row with status `APPROVED` / `CONDITIONALLY APPROVED`.

M4-1 means: the server side of enrollment (`POST /agent/v1/enroll`, FR-DEV-002): redemption of a token, creation of a
pending device and its credential, on the agent TLS name of D-156/D-158, with its console counterpart (D-149).

## 1. D-110: authorization of redemption, device registration and credential issuance

**Approved today.** D-155 (`CONDITIONALLY APPROVED`, M4-0 only): token management, enrollment → audit direct and
synchronous. Its condition: "Does **not** authorize device registration, credential issuance, a redemption endpoint or
agent authentication (D-110 stays for these)". D-156 (`CONDITIONALLY APPROVED`): the device-certificate model of
ADR-008 with nine conditions; "does not authorize the Linux agent".

**Implementation facts.** No `/agent` route exists (`NoEnrollmentBypassTest`; E2E: `/agent/v1/enroll` is 404). The
application account has no right on `used_at` / `device_id` of tokens and only SELECT on `app.device` and
`app.device_credential` (`At107RightsListTest`). The arrows enrollment → device and enrollment → identity are approved in
BACKEND_ARCHITECTURE §2 but unused.

**What the Product Owner is asked to separate.**

| Capability | Covered by | Still needs |
|---|---|---|
| Token management (create, list, cancel, retention) | D-155 | Acceptance of M4-0 |
| Redemption: token hash lookup, single use under row lock, neutral 401 (FR-DEV-002/3) | — | **D-110 (this request)**, D-159, D-160, PA-11 |
| Device registration: `app.device` row, state pending, ownership corporate | — | **D-110** |
| Credential issuance: `app.device_credential` with the SHA-256 fingerprint of the device key (the key never leaves the device, AC-05.2) | D-156 for the model | **D-110**, D-158 (the agent TLS name the key is presented on) |
| Agent authentication on every later route (heartbeat, inventory, policy) | D-156 for the model | D-157 (ADR-007), ADR-002 agent part; **not** part of this request |

**Options.**
- **A (recommended):** authorize M4-1 = redemption + device registration + credential issuance on the server, under the
  nine conditions of D-156, once D-158 is approved; with the database rights this needs (application: INSERT on
  `app.device` and `app.device_credential`, UPDATE of `used_at`, `device_id` on tokens) and the console slice of §6.
  Agent authentication for other routes stays with D-157 / M4-3.
- **B:** authorize redemption only in the insecure-test build (a test client, no production route). Less risk now,
  but the same code must be reviewed again later, and nothing usable reaches the console (conflicts with D-149).
- **C:** keep D-110 closed until the Go agent ADRs (ADR-002 agent part, ADR-018) are approved. Safest, but M4-1 and
  everything after it waits.

**Security impact of A.** A stolen token gives one unwanted pending device (FR-DEV-001 security; T-07). A pending device
receives nothing until a heartbeat exists (D-157), and no group or policy automatically (FR-DEV-003/2). The trust
manager of D-156 becomes security-relevant code and needs its own review (D-16 is still `OPEN`).

**Exact question:** *Do you authorize option A (server-side redemption, pending device creation and credential
issuance under D-156's nine conditions, after D-158), while agent authentication of all other agent routes stays
blocked until D-157?*

## 2. D-159: rate limits around enrollment

**Approved text that already exists.** NFR-SEC-005 (SRS §8): "Enrollment: 10 failures per address in 15 minutes.
Agent: 10 requests per device per minute on average. Console: 300 requests per user per minute. Requests above a limit,
except at sign-in, receive 429 with a waiting time." SRS §1: numbers are starting values, not measured. SRS §6.1: 429
`limit_reached` with waiting time; at overload 503 first. SECURITY_ARCHITECTURE §8: "the address comes from the direct
connection, never from a request header, because no proxy is placed in front"; DEPLOYMENT_ARCHITECTURE: no proxy,
because it would hide the device key (ADR-009). ADR-014 (`PROPOSED`): limits in memory, lost on restart.

**Implementation facts.** No request limiter exists in the server (only the sign-in failure counting of FR-IAM-003 in the
database). Token routes therefore have no limit today; the 300/user/minute console limit of NFR-SEC-005 is not built for
**any** console route.

**Recommendation per operation.**

| Operation | Key | Value | Basis |
|---|---|---|---|
| Token creation, listing, cancellation | Signed-in user | The general console limit, 300 per user per minute | NFR-SEC-005; the 200-open-token limit (409) already bounds what creation can do |
| Redemption failures (`POST /agent/v1/enroll`) | Direct network address (IPv6 /64, as FR-IAM-003) | 10 failures per 15 minutes, then 429 with `Retry-After` | NFR-SEC-005 |
| Redemption attempts per token | Token hash | No own limit: one success ends the token; a failure per token is already bounded by the address limit | FR-DEV-001/2 |

- **Proxies:** none in front (approved deployment architecture), so only the direct address counts; `Forwarded` /
  `X-Forwarded-For` are ignored. If a proxy is ever introduced, that is a new architecture decision (it would also break
  the device key in TLS).
- **Persistence:** in memory (ADR-014). A restart resets counts; with 256-bit tokens guessing is hopeless anyway, so the
  limit protects the database and the audit log, not the secret.
- **Concurrency:** check-and-count in one atomic step (ADR-014 proposal from D-60), so parallel requests cannot pass it.
- **Observability:** refused requests counted in the hourly operational records (NFR-OBS-004), never with a token,
  hash or key; one audit summary per window for repeated refusals (see D-160).

**Exact question:** *Do you confirm the NFR-SEC-005 values for enrollment (10 failures per direct address per 15
minutes, 429 with waiting time) and that the token routes fall under the general console limit of 300 per user per
minute, both kept in memory (ADR-014) and keyed by the direct connection address only?*

## 3. D-160: refused attempts with ended tokens

**Approved text.** FR-DEV-002/3 [AC-05.4]: "False, used, expired, and cancelled tokens get the same refusal, and each
is recorded." SRS §7.4: enrollment events "token … used, refused". FR-AUD-004/4: failed attempts may be recorded after
the answer; FR-AUD-004/1–2 bound the volume of failure records (single records up to a limit, then one summary per
15-minute window). K-9 (`OPEN`): "a signed-in user fills the log with refusals" (proposal: combine equal refusals).

**Implementation facts.** A token row keeps its organization after its end and now stays 30 days after it
(`EnrollmentTokenRetention`). An early lookup by hash (DATABASE_ARCHITECTURE §3.4, "hash of an enrollment token →
organization, token, state, end") is designed but not built. The register text of D-160 mentions only the repeat
after 24 hours; the SRS already requires each refusal to be recorded.

**Recommended model.**

| Case | Answer | Record | Log |
|---|---|---|---|
| Unknown hash (also a token deleted by retention) | Same 401 `credential_refused` | `enrollment.refused`, reason `unknown`, address | Platform log (no organization can be named) |
| Expired, cancelled or used token, also the repeat after 24 h | Same 401 | `enrollment.refused`, reason `expired` / `cancelled` / `used`, target = token, address | The token's organization |
| Same token and key within 24 h (FR-DEV-002/4) | Same device again | `enrollment.repeated` | The token's organization |

- **Volume:** single records up to the FR-AUD-004/1 limits per log, then counted into the 15-minute summary (same
  machinery as sign-in failures). Combined with D-159 (10 failures per address per 15 minutes), one address can produce
  at most 10 single records per window. This closes the audit-storage attack without sampling.
- **Privacy:** never the token, its hash or the public key in a record; the answer never says which reason applied.
- **Attribution:** an ended token is attributed to its organization only while its row exists (30 days after the end);
  after that it is "unknown" in the platform log. Owners see refusals of their own tokens; nothing tells an attacker
  whether a token ever existed.

**Exact question:** *Do you approve this model: every refusal recorded (as FR-DEV-002/3 already requires), in the
token's organization while its row exists and otherwise in the platform log, as single records up to the FR-AUD-004
limits and then as 15-minute summaries?*

## 4. D-161: `agentAddress` in the token creation answer

**Approved text.** SRS §6.3 lists `agentAddress` in the answer of `POST /api/v1/enrollment-tokens`.
ENROLLMENT_AND_AGENT_READINESS §3 step 1: the console shows "the server's agent address" with the tokens.

**Implementation facts.** Not returned (`EnrollmentTokenController`, test `creationReturnsEachValueOnceWithNoStoreAndNoAgentAddress`).
No agent address exists: the agent TLS name is part of D-158 (`OPEN`); production certificates belong to D-35 (`OPEN`).

**Analysis.**
- The address is a property of the **deployment** (the agent TLS name and port of D-158), the same for every token and
  every organization. It is not token metadata (no column) and not an organization setting (one server, one name).
- Returning it with the tokens is convenient for the administrator (token and address are what the installer needs)
  and creates no coupling beyond one read-only server setting.
- It is needed when a person installs an agent: M4-2 (Go agent) at the latest. The M4-1 endpoint does not need it; the
  M4-1 console slice benefits from it.

**Options.** A: a server setting (for example `classguard.agent.address`), required once the agent name exists, and
returned as `agentAddress`; absent before. B: remove `agentAddress` from SRS §6.3 and show the address elsewhere.

**Recommendation: A**, decided together with D-158.

**Exact question:** *Do you approve `agentAddress` as one deployment setting (the agent TLS name of D-158), returned by
token creation once the agent endpoint exists and absent until then?*

## 5. Dependency map for M4-1

| Item | Status (register / SRS) | Classification for M4-1 | Source |
|---|---|---|---|
| D-110 (redemption, device, credential) | Kept closed by D-155's condition | **Hard blocker** | Register §1.23 D-155 |
| D-158 (agent part of ADR-009) | `OPEN` | **Hard blocker**: no agent TLS name, no endpoint | Register §2 ("Before M4-1") |
| D-159 (limits) | `OPEN` | **Hard blocker** for the endpoint | Register §2 ("Before the enrollment endpoint") |
| D-160 (refusal records) | `OPEN` | **Hard blocker** for the endpoint | Register §2 ("Before the enrollment endpoint") |
| PA-11 (revoked device repeats enrollment) | Open | **Hard blocker**: the repeat rule of FR-DEV-002/4 must refuse a revoked device | SRS §11.1 ("First slice"), AT-126 |
| D-156 (ADR-008) | `CONDITIONALLY APPROVED` | Satisfied; its nine conditions become acceptance criteria | Register §1.23 |
| D-161 (`agentAddress`) | `OPEN` | Not a blocker for the endpoint; needed for the console install guidance, at the latest M4-2 | SRS §6.3 |
| D-157 (ADR-007 heartbeat) | `OPEN` | Not M4-1 (devices stay pending); hard blocker of M4-3 | Register §2 ("Before M4-3") |
| PA-16 (two records after repeated enrollment) | Open | Required before pilot / FR-DEV-003; not M4-1 | SRS §11.1 ("Before policies"), AT-125 |
| ADR-002 agent part, ADR-016 to ADR-021 | `PROPOSED` | Unrelated to the server endpoint; M4-2 (ADR-002, ADR-018), M4-5 (ADR-017, ADR-020), M4-6 (ADR-021), updates (ADR-016, ADR-019) | ADR register, readiness §5.3 |
| PA-36, D-151, D-152, D-153, D-154 | Open / `PROPOSED` | Unrelated (policy) | Register §2 |
| B-7 operator bootstrap | Proposal only | Required before pilot; unrelated to enrollment | AUTONOMOUS_PROGRESS B-7 |
| B-8 second factor | ADR-011 `PROPOSED` | Required before pilot; token routes have no "V", redemption uses no session | SRS §6.3, B-8 |
| B-10 foreign-access logging | `OPEN` | Required before pilot (FR-ORG-004/3); affects token cancel today as well | AUTONOMOUS_PROGRESS B-10 |
| B-12 counting-table limit (D-68) | `OPEN` | Unrelated (sign-in) | FR-IAM-001/7 |
| N-1 | Open | Unrelated (password reset) | SRS §11.2 |
| D-15 retention times | `OPEN` | Can be resolved later (before pilot); the 30 days are a constant | SRS §7.2 |

## 6. Milestones after the approvals

1. **M4-1a** (needs D-110 A, D-158, D-159, D-160, PA-11): agent TLS name with the D-156 trust manager; early lookup by
   token hash; `POST /agent/v1/enroll` (single use under row lock, idempotent repeat, neutral 401, limits, records);
   pending device + credential in one transaction with `device.enrolled` before the answer (FR-AUD-004/4).
   **Console in the same slice:** token list shows "used" with a link to the device; device list and details show the
   pending device, `never_connected`, key fingerprint and key protection; token page shows `agentAddress` if D-161 is A.
   Tests: Java test client against the insecure-test build; native PostgreSQL rights; Playwright.
2. **M4-1b:** revoked-device and copy rules of FR-DEV-003/FR-DEV-004 as far as PA-11/PA-16 decide.
3. **M4-2 onward:** as in ENROLLMENT_AND_AGENT_READINESS §5.3 (Go agent, heartbeat after D-157, renewal, packaging,
   policy delivery).
