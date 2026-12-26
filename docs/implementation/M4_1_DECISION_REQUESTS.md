# M4-1 readiness: decision requests D-110, D-158, D-159, D-160, D-161, PA-11 and dependency map (2026-12-26)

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

---

# Part II: verification, D-158, PA-11 and the answer sheet (2026-12-26, second pass)

§1–§6 above are unchanged. This part checks their claims against the SRS, the register and the code, adds the two
missing analyses (D-158, PA-11) and ends with numbered questions (§12). **Still nothing is approved.**

## 7. Verification of §1–§5

| Claim | Result | Evidence |
|---|---|---|
| NFR-SEC-005: enrollment 10 failures per address in 15 min; console 300 per user per minute; 429 with waiting time | **Verified, verbatim.** SRS §1: all numbers are starting values, not measured. The register row D-159 still says "values to be measured with the endpoint", so the PO question is whether the starting values are built as they are | SRS §8 NFR-SEC-005, §1, §6.1 (429 `limit_reached`) |
| Address from the direct connection only, no proxy | **Verified.** Every controller uses `getRemoteAddr()`; no `RemoteIpValve`, no `forward-headers-strategy`; the console has no development proxy (`console/vite.config.ts`). `FailureKey` already reduces IPv6 to /64 | SECURITY_ARCHITECTURE §8; DEPLOYMENT_ARCHITECTURE §1 |
| No request limiter exists | **Verified.** No 429 / `limit_reached` anywhere in `server/src/main` | grep |
| One process, so in-memory limits are exact | **Holds for candidate A only** (one server). ADR-014 is `PROPOSED` and says "several instances would need shared limits"; the hosting method is D-35 (`OPEN`) | ADR-014; DEPLOYMENT_ARCHITECTURE §1 |
| D-160: "single records up to the FR-AUD-004/1 limits … same machinery as sign-in failures" | **Partly wrong.** FR-AUD-004/1 (200 per hour, 2,000 per day per log) is written for **failed sign-ins**. The code counts only `signin.*` actions (`JdbcAuditLog.FAILURE_ACTIONS`) and `CountedKind` has only sign-in kinds. Enrollment refusals therefore need a decision: own budget or shared with sign-in (§9.2, Q7), and a new counted kind (one migration of the window tables) | SRS FR-AUD-004/1–2; `JdbcAuditLog`, `CountedKind` |
| D-160: "one address can produce at most 10 single records per window" | **True per address, not per log.** Many addresses (botnet, many IPv6 /64s) are bounded only by the per-log limit. That limit is the real protection against storage exhaustion; the address limit only slows one source | FR-AUD-004/7 ("all limits also hold … for many organizations") |
| `fingerprint` unique across organizations (AC-05.3) | **Verified**, and permanent: the UNIQUE constraint covers ended credentials too. A key, once used, can never be registered again (relevant to PA-11) | `0014-device.sql` |
| The token row can answer the repeat rule (FR-DEV-002/4, /5) | **Verified**: `device_id` on the token, and the credential fingerprint of that device. No new token column is needed | `0016-enrollment-token.sql` |
| Documentation drift | ADR-008's own status line still says `PROPOSED` though D-156 approved it with conditions; COMMUNICATION_ARCHITECTURE §3 still says "TLS accepts any self-made P-256 certificate", which the trial disproved (readiness §2 case A). To correct together with the D-158 answer; not changed now because the ADR statuses are the PO's | ADR register; readiness §2 |
| Docker-rights exception | **Not in §5 and relevant:** D-120 (DK-D) ends "before … the first network-exposed endpoint (for example agent communication)". M4-1 tested on loopback with a Java client stays inside it; a real agent on another machine (M4-2) does not | Register D-120; `application.properties` (`127.0.0.1`) |

## 8. D-158: agent TLS and endpoint architecture

**Approved today.** D-86: ADR-009 approved with conditions for console TLS and local test TLS only; "Agent TLS: M3;
production TLS: D-35". D-156 (`CONDITIONALLY APPROVED`): the device-key model, conditions (1) agent HTTPS endpoint only,
(3) no authorities for this trust model, (8) console and agent TLS boundaries separate, (9) TLS ≤1.1 refused. D-90/D-44:
local test authority, new per run. DEPLOYMENT_ARCHITECTURE: TLS ends in the server program, `strictSni` on, no proxy;
console and agent both on 443 in candidate A.

**Implementation facts.** One Tomcat connector, one certificate (`classguard.tls.certificate-file`), bound to
`127.0.0.1:8443` (D-81). No agent name, no client-certificate setting, no trust manager. Readiness §2 trial on the
server's own Tomcat 11.0.30 / Spring Boot 4.2.1 (the version ADR-009 asked for): two names on one port work; `strictSni`
gives 400 for name/Host mismatch in all three directions; the console name never asks for a client certificate; TLS 1.1
refused. Not tested: TLS session resumption across names, a Go client.

**The exact certificate model (two different certificates on the agent name).**

| Direction | Certificate | Source in M4-1 (local) | Source in production | Validation |
|---|---|---|---|---|
| Server → agent | Server certificate for the **agent name** | Local test authority of the run (D-90), second name next to the console name | **D-35** (public authority or customer files) | Agent: system trust list, plus an own authority if configured (COMMUNICATION §3) |
| Agent → server | Self-signed EC P-256 certificate made by the device, carrying only its key | The agent / Java test client | Same | Server: D-156 trust manager on the agent name only: exactly one self-signed P-256 certificate, no authority names sent, `certificateVerification` optional; identity = SHA-256 of SubjectPublicKeyInfo looked up in the database on every request (D-156 (4)–(6)) |
| Console | Server certificate for the console name; **no** client certificate requested | Unchanged (D-86) | D-35 | Browser |

**Relation to D-156.** D-156 approves *what* the device presents and how it is checked; it presupposes an agent TLS name
it does not create ("no agent endpoint (D-158 open)"). D-158 decides *where* that check runs. Without D-158, D-156
cannot be built; D-158 adds no new trust: it must not weaken any of D-156's nine conditions.

**Options.**
- **A (recommended): one port, two TLS names (SNI), `strictSni=true`.** Console name: current setup. Agent name: own
  certificate, D-156 trust manager, client certificate optional (enrollment needs an unknown key, other routes a known
  one, a request without key is refused by the route). Each route additionally checks the kind of sign-in (session /
  known device key / enrollment), because a resumed TLS session can bypass the name check. `/agent/**` answers only on
  the agent name, `/api/**` and the console only on the console name. *Consequences:* production uses 443 for both,
  which school and company firewalls normally allow; matches every architecture document; the trial already passed.
  Risk sits in configuration (strict SNI, the trust manager bound to one host config) → architecture tests must pin it.
- **B: two ports** (two connectors, e.g. 443 console / 8444 agent). *Consequences:* stronger isolation (separate TLS
  session caches, no dependence on `strictSni`), simpler reasoning; but a second port is often blocked outbound in school
  and company networks, or needs a second IP address to use 443 twice; contradicts DEPLOYMENT_ARCHITECTURE and the
  firewall diagram; `agentAddress` must carry a port.
- **C: two processes / a proxy.** Excluded by ADR-009 and D-156 (TLS must end in the server program; a proxy hides the key).

**Security implications of A.** (1) Misconfiguration risk: the trust manager must be attached to the agent host config
only → test that the console name never sends a CertificateRequest. (2) Resumption: route-level sign-in-kind check is
mandatory (already ARCH text). (3) Early data (0-RTT) off. (4) The agent name, once reachable from the network, ends the
D-120 exception: M4-1 stays on loopback; M4-2 needs DK-A (own server user) first.

**Sub-decisions that are only settings (no question):** local agent name, e.g. `agent.localhost`, made by the per-run
test authority; the port is the server's port.

**Dependencies.** Needs D-156 (satisfied). Feeds D-110 (endpoint), D-161 (`agentAddress` = agent name and port).
Does not need D-35 for M4-1 (local certificates); production certificates stay with D-35.

## 9. Further analysis of D-159 and D-160

### 9.1 D-159 points the PO answer must cover

| Point | Recommendation | Why it matters |
|---|---|---|
| What counts as a failure | Every 401 refusal of `/agent/v1/enroll` (unknown, used, expired, cancelled token, wrong key, key not equal to the TLS key, revoked device). 400 malformed is not counted (touches neither database nor audit) | Defines the counter |
| Window | As FR-IAM-003: 10 failures in a rolling 15 minutes, then every request from that address 429 with `Retry-After` until the 15 minutes after the 10th failure end | SRS gives the number, not the window shape |
| **Valid token while the address is limited** | **Refused with 429 too** (literal NFR-SEC-005: "requests above a limit receive 429"). Consequence: in a school behind one NAT address, a person who sends 10 bad tokens blocks enrollment for that school for up to 15 minutes. Alternative: check valid tokens anyway; then the limit no longer slows guessing and every request still costs a lookup | Real classroom risk; PO choice (Q4) |
| Size of the in-memory table | Bounded (like D-76 for sign-in): at the bound, new addresses get 503 `overloaded` with waiting time, no entry is evicted early | Otherwise many addresses grow memory without limit (storage/memory DoS) |
| Console limit | One general limit for **all** signed-in `/api/v1` routes, keyed by actor (user or operator), 300 per minute, 429 with `Retry-After`; not only the token routes | NFR-SEC-005 is general; building it only for tokens creates two rules. Sign-in keeps FR-IAM-003 (401, no 429) |
| Agent limit (10 per device per minute) | Not M4-1: enrollment has no device identity yet | Belongs to the heartbeat milestone (D-157) |
| Persistence | In memory; a restart resets (ADR-014). Acceptable: 256-bit tokens cannot be guessed; the limit protects database and audit volume | — |

### 9.2 D-160 points the PO answer must cover

| Point | Recommendation | Consequence of the alternative |
|---|---|---|
| Routing | §3 unchanged: token's organization while its row exists (30 days after its end), else platform log; never token, hash or key | Platform-only: owners never see attacks on their tokens |
| **Volume budget** | **Own budget** for `enrollment.refused`, with the FR-AUD-004/1 numbers (200 per hour, 2,000 per day per log), separate from sign-in failures; above it an own counted kind in the 15-minute summary (at most 96 per log and day) | Shared budget: a flood of bad tokens in the platform log would push out the single records of sign-in attacks against unknown organizations, which FR-AUD-004 forbids ("hide an attack") |
| Attempts refused by the address limit (429) | Only counted (summary of the platform log; the token is not looked up) | Recording each would reopen the storage attack |
| Server-wide limit and guaranteed sizes | Stay with FR-AUD-004/1 and K-4 (sizes `OPEN`); the enrollment budget is inside the log's guaranteed size, never the reserve | — |
| Timing | Both cases do the same work (one lookup, one record) before the answer; the answer is identical | Recording only known tokens would make the time differ |
| `enrollment.repeated` (same token and key within the window) | A single record in the organization; it is not a failure, so it does not use the budget; bounded because the address limit does not apply to successes → cap: one record per token per hour, further repeats counted | Unbounded repeats from a looping agent |

## 10. PA-11: revoked-device re-enrollment

**Approved / proposed text.** SRS §11.1 PA-11 (Open, "First slice"): "Repetition only while the device is not revoked;
proof of the private key". AT-126 (`PROPOSED`): "Enroll, revoke, repeat the same request within 24 hours; enroll with a
public key without its private key → both refused and recorded." FR-DEV-004/2: "A revoked device cannot become active
again; it must enroll again." FR-DEV-003/1–2: re-enrollment = new identity, link to the earlier record, no inheritance;
FR-DEV-003/3: keys of revoked or retired devices "are only refused and recorded". BACKEND_ARCHITECTURE B-ENROLL: "a
revoked device must not be returned". The register lists the PA-11 text as `REVIEW REQUIRED`.

**Implementation facts.** Revocation already ends every open credential (`end_reason = 'revoked'`, `DeviceLifecycle`)
and sets the device `revoked`; `fingerprint` is UNIQUE for ever; `app.device.earlier_device_id` exists.

**Recommended behaviour (option A).**

| Case | Answer | Record |
|---|---|---|
| Lost answer, same token and key, device pending or active, credential not ended, within the window | Same `deviceId` (FR-DEV-002/4) | `enrollment.repeated` |
| Same token and key after the device was revoked or retired | 401, same as every refusal | `enrollment.refused`, reason `device_revoked` / `device_retired`, target the old device |
| New token, **old key** of a revoked or retired device | 401; the new token is **not** consumed | `enrollment.refused`, reason `key_ended` |
| New token, new key | New device (new UUID), pending, no group, no policy (FR-DEV-003/2) | `device.enrolled`; link to the earlier record only by the hardware hint of FR-DEV-003/1 (M4-1b / PA-16) |
| Public key in the body ≠ key of the TLS connection (no proof of possession) | 401 | `enrollment.refused`, reason `key_mismatch` |

**Old identity and history.** The revoked device keeps its UUID, state `revoked`, its ended credential and all audit
records and events; nothing is merged into the new device, nothing is reactivated, and retention (§7.1, D-15) treats it
as any revoked device. The console shows the new device as a separate device; the link (`possibleEarlierDevice`) is a
hint, never proof (FR-DEV-003 security).

**Options.** A as above (recommended; it is exactly the SRS §11.1 proposal plus the key rule FR-DEV-003/3 already
implies). B: let a revoked device return to `pending` with a new token (same identity): contradicts FR-DEV-004/2 and
FR-DEV-003/1. C: accept the old key with a new token for convenience: contradicts FR-DEV-003/3 and the UNIQUE
fingerprint; a stolen key would survive revocation. **Security:** A guarantees that revocation is final for a key and
an identity; the cost is that the agent must create a new key pair for every re-enrollment (normal in M4-2).

**Window of FR-DEV-002/4 (open detail, needed for PA-11 and D-160).** "Within 24 hours" does not say from when.
Recommended: 24 hours from the successful enrollment (`used_at`); the token row exists for 30 days after it, so the
check needs no new column. Alternative: until the token's own `expires_at` (a token used at hour 23 would give a 1-hour
repeat window).

## 11. Verified dependency graph and classification

```mermaid
graph LR
  D156["D-156 ADR-008<br/>COND. APPROVED"] --> D158["D-158 agent TLS"]
  D158 --> D110["D-110 rest"]
  D158 --> D161["D-161 agentAddress"]
  D159["D-159 limits"] --> D160["D-160 refusal audit"]
  PA11["PA-11 + 24 h window"] --> D160
  D110 --> M41a["M4-1a endpoint + console"]
  D159 --> M41a
  D160 --> M41a
  PA11 --> M41a
  D161 -.-> M41a
  PA16["PA-16"] --> M41b["M4-1b copies / links"]
  M41a --> M41b
  D120["D-120 ends: DK-A user"] --> M42["M4-2 Go agent on a network"]
  M41a --> M42
  D157["D-157 ADR-007"] --> M43["M4-3 heartbeat"]
  D35["D-35 hosting, prod certs"] --> PILOT["Pilot"]
  D16["D-16 outside review"] --> PILOT
```

| Class | Items |
|---|---|
| **Hard blockers (no M4-1 code can start)** | D-110 rest (redemption, device, credential), D-158 (no agent TLS name, no endpoint) |
| **Needed before the endpoint is implemented** (behaviour of its code paths) | D-159, D-160, PA-11 with the 24 h window. In practice answered together with the two above |
| **Needed for M4-1 console completeness, at the latest M4-2** | D-161 |
| **Needed before M4-2** | D-120 → DK-A (agent reachable from another machine) |
| **Needed before pilot** | D-35, D-16, PA-16, B-7, B-8, B-10, D-15, D-69, F3 reserve and K-4 sizes, ADR-014 final |
| **Unrelated to M4-1** | D-157 (M4-3), D-151 to D-154, PA-36, ADR-016 to ADR-021, B-12, N-1, K-9 (console refusals; bounded indirectly by the console limit) |

## 12. Answer sheet for the Product Owner

Answer each with its number and "yes", "no", or the alternative letter. Recommended answers in **bold**.

| # | Decision | Question | Recommended |
|---|---|---|---|
| Q1 | D-110 | Authorize option A: server-side redemption, pending device and credential under D-156's nine conditions, with the database rights it needs; agent authentication of other routes stays with D-157? | **Yes (A)** |
| Q2 | D-158 | Approve option A: one port, two TLS names with `strictSni`; the D-156 trust manager only on the agent name; the console never requests a client certificate; routes check the kind of sign-in; agent server certificate from the local test authority until D-35; M4-1 stays on loopback? | **Yes (A)** |
| Q3 | D-159 | Build NFR-SEC-005 as stated for enrollment: 10 refused attempts (401) per direct address (IPv6 /64) in 15 minutes, then 429 with `Retry-After`, in memory, bounded table, no header-based address? | **Yes** |
| Q4 | D-159 | While an address is limited, are valid tokens refused too (literal NFR-SEC-005; accepts up to 15 minutes of lockout behind a shared NAT), or still accepted? | **Refused too** |
| Q5 | D-159 | Build the console limit (300 per actor per minute, 429) for all signed-in `/api/v1` routes in M4-1, not only the token routes? | **Yes, all routes** |
| Q6 | D-160 | Record every refusal in the token's organization while its row exists, otherwise in the platform log, never with token, hash or key (§3)? | **Yes** |
| Q7 | D-160 | Give enrollment refusals their own volume budget (200 per hour, 2,000 per day per log, then 15-minute summaries), separate from sign-in failures, with 429-refused attempts only counted? | **Yes, own budget** |
| Q8 | D-161 | `agentAddress` = one deployment setting (agent TLS name and port of D-158), returned by token creation once the agent endpoint exists, absent before? | **Yes (A)** |
| Q9 | PA-11 | Approve the text: "A repeat returns the same device only while it is pending or active and its credential has not ended; otherwise the same 401, recorded. A revoked or retired device enrolls again only with a new token and a new key, as a new device; the old record, its ended credential and its history stay unchanged; the key of a revoked or retired device is never accepted again." | **Yes (A)** |
| Q10 | FR-DEV-002/4 | The 24-hour repeat window counts from the successful enrollment (`used_at`)? | **Yes** |

**Approval wording** (copy, adjust, and paste back; the register is updated only from such an answer):

> D-110: APPROVED option A for M4-1. D-158: APPROVED option A. D-159: APPROVED, Q4 = refused too, Q5 = all routes.
> D-160: APPROVED with own budget. D-161: APPROVED option A. PA-11: APPROVED text of Q9. FR-DEV-002/4 window: from `used_at`.

After such an answer: register rows updated, ADR-008 and ADR-009 status lines and COMMUNICATION_ARCHITECTURE §3
corrected, then M4-1a as in §6.
