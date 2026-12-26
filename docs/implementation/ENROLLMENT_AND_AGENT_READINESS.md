# Enrollment and Linux agent: readiness and decision package (2026-12-25)

**Update 2026-12-25:** the Product Owner decided D-155 (conditionally, M4-0 only) and D-156 (conditionally, nine
conditions); see register §1.23. M4-0 is built: `docs/implementation/M4_0_ENROLLMENT_TOKENS.md`. The rest of this
document is the analysis as written before those decisions. **Update 2026-12-26:** token retention built; decision
requests D-110 (rest), D-159, D-160, D-161 and the M4-1 dependency map: `docs/implementation/M4_1_DECISION_REQUESTS.md`.

This is analysis only. **Nothing here is approved.** No enrollment, token, credential, agent route or agent code
was built: D-110 (enrollment → audit) and B-11 (agent ADRs) still block them. Each decision below can be approved or
rejected on its own. "SRS" means approved requirement text; "ARCH" means the `PROPOSED` design documents
(`COMMUNICATION_ARCHITECTURE.md`, `AGENT_ARCHITECTURE.md`); "ADR" gives the status as checked in the register.

## 1. Verified status

| Item | Status (checked 2026-12-25) | Blocks |
|---|---|---|
| D-110, enrollment → audit | `DEFERRED` ("before M3"); the policy part was decided by D-150 | Every enrollment change (FR-AUD-004/4: enrollment is recorded before the answer) |
| ADR-002, Go agent | Server part only `APPROVED WITH CONDITIONS` (D-83); agent part "judged again before M3" | Any agent code |
| ADR-007, HTTPS polling | `PROPOSED` | Heartbeat, policy, tasks |
| ADR-008, device key in TLS | `PROPOSED` | Enrollment, every agent route |
| ADR-009, agent TLS | Console TLS only (D-86); "agent TLS: judged before M3"; trial to repeat with Spring Boot 4.2.1 | Agent address |
| ADR-016 to ADR-021 (launcher, rights, state files, signatures, packages, typed tasks) | `PROPOSED` | Later agent milestones (§6) |
| AGENT_ARCHITECTURE, COMMUNICATION_ARCHITECTURE | `PROPOSED` (direction approved, D-08) | Details |
| PA-11 (a revoked device enrolling again), PA-16 (two records after repeated enrollment) | PA-11 approved 2026-12-26 (register §1.25); PA-16 open | FR-DEV-002/003 details |
| D-35, production TLS and certificates | `OPEN` | Production agent address, not local work |

## 2. Evidence: TLS trial with the server's Tomcat (ADR-008, ADR-009)

ADR-009 says: "The trial with device keys must be repeated with Spring Boot 4.2.1 in M3." The server uses Spring
Boot 4.2.1 with Tomcat 11.0.30. A throwaway program in the scratch area used the server's own Tomcat jars: one
port, two TLS names (console, agent), certificates from a test authority, and P-256 device keys made with OpenSSL.
It is not product code and was not committed.

| # | Case | Result |
|---|---|---|
| A | Agent name, `certificateVerification=optional_no_ca`, no other setting | **Every self-signed device key refused** (`certificate_unknown`): JSSE still checks the client certificate against the JDK trust list. The server also names about 150 public root authorities to the client, so a standard client chooses **no** device key |
| B | Same, plus a device-key trust manager (`trustManagerClassName`) that accepts exactly one self-signed EC P-256 certificate and names no authorities | Accepted over TLS 1.3 and TLS 1.2. The server reads the key; SHA-256 over its SubjectPublicKeyInfo equals OpenSSL's value |
| C | B with an **expired** device certificate | Accepted by TLS. As ADR-008 says, the end of a credential must be decided by the database |
| D | B without a client key | The connection works without identity, so every device route must refuse a request without a key |
| E | Console name with a client key offered | The server asks for no certificate, so browsers are never asked |
| F | TLS name agent with Host console; TLS name console with Host agent; no TLS name with Host agent | 400 in all three (`strictSni=true` accepted by the connector) |
| G | TLS 1.1 | Refused |
| H | RSA client key; a chain signed by an authority | Refused by the trust manager of B |

Not tested: resumed TLS sessions (ARCH already requires each route to check the kind of sign-in) and a real Go
client. Go's `crypto/tls` sends a client certificate when the server names no authorities, or always through
`GetClientCertificate`.

**Consequence for ADR-008.** The design works on the present stack, but **only with an own trust manager** on the
agent name. The ADR text "TLS accepts any self-made P-256 certificate" is not true by default. The trust manager
becomes security-relevant code:
- it never decides who the device is (the fingerprint lookup does);
- it must refuse anything but one self-signed P-256 certificate;
- it must never be used for the console name.

This belongs in the conditions of the ADR-008 approval (D-156).

## 3. Enrollment lifecycle (FR-DEV-001, FR-DEV-002, FR-DEV-004; ARCH §4)

| Step | API, module | Console | Records | Security boundary | Audit | Failure, retry, expiry | Isolation |
|---|---|---|---|---|---|---|---|
| 1 Operator starts | `POST /api/v1/enrollment-tokens` (session, `device.enroll`, count 1–50, label); **enrollment** module | "Enroll devices" page: count, label, tokens shown once, copy, the server's agent address; notice "only organization-owned devices" (FR-DEV-006/2) | — | Session + permission; 409 above 200 open tokens | `enrollment.token_created` (count, label; never the token) | Storage state: 503 | Session's organization only |
| 2 Token made | same | List: `GET` with state, `DELETE` to cancel (409 used) | `enrollment_token`: id, organization, label, **SHA-256 hash**, created by, `expires_at` (+24 h), state open, used or cancelled, `used_by_device`, `public_key_fingerprint` | ≥128 bits (FR-DEV-001/3); recommend 256 bits like invitations | `enrollment.token_cancelled` | Expired after 24 h without a job (checked on use) | Row rules like every table |
| 3 Token reaches the device | Out of band: the administrator types it at install or uses a file, never a program argument (ARCH §4, FR-DEV-002 security) | Shows the token once; warns that it is a secret | — | Who holds the token can enroll **one** device (FR-DEV-001 security) | — | Lost token: cancel it and make a new one | — |
| 4 Agent proves possession | `POST /agent/v1/enroll` on the agent name, TLS with the **new** device key; body: token, public key, basic facts, agent version | — | — | TLS proves the key; the key in the body must equal the key of the connection | — | Bad, used, expired or cancelled token: one neutral 401 `credential_refused` (FR-DEV-002/3) | — |
| 5 Server checks | enrollment: lookup by token hash outside the organization context (like `lookup.invitation`), then work **inside** the token's organization; token row `FOR UPDATE` | — | — | The organization comes only from the token row | `enrollment.refused` (reason inside the record, not in the answer) | Parallel use of one token: the row lock serializes; the second sees "used" | Token's organization only |
| 6 Device created | enrollment → device (approved arrow), one transaction | Device appears as **pending** | `device` (state pending, ownership corporate, `suspected_copy` false); token used | — | `device.enrolled` before the answer (FR-AUD-004/4) | Lost answer: the same token and key within 24 h give **the same device** (FR-DEV-002/4); the same token with another key: 401 (FR-DEV-002/5) | — |
| 7 Credential | Same transaction | Key protection shown (FR-AGENT-002/3) | `device_credential`: SHA-256 of the SubjectPublicKeyInfo (`fingerprint`, already **unique across all organizations**: AC-05.3), `key_protection`, `started_at`, end after 90 days | The private key never leaves the device (AC-05.2) | part of `device.enrolled` | — | — |
| 8 Visible | Existing device routes | Existing device list and details | — | — | — | — | Existing |
| 9 Communication | `POST /agent/v1/heartbeat` (ADR-007) | Connection state, last seen | `last_seen_at`, counter, start identifier | Fingerprint looked up on **every request** (ARCH §3) | First heartbeat: pending → active (`device.activated`) | Backoff of FR-AGENT-005 | Organization from the credential, never from the body (FR-AGENT-003) |
| 10 Revocation | Existing `POST /api/v1/devices/{id}/revoke` | Existing | Credential ended | Every later request gets 401 (FR-DEV-004/1) | Existing | Works in the storage state (FR-DEV-004/4) | Existing |

## 4. Enrollment security questions

| Question | Recommendation | Evidence |
|---|---|---|
| Token randomness | 256 bits from `SecureRandom`, Base64url without padding: the same as invitation links (`InvitationSecrets`) | FR-DEV-001/3 asks for ≥128 bits; RFC 4086 (randomness requirements) |
| Storage | SHA-256 hex only; a slow hash is not needed for 256 random bits | FR-DEV-001/1; DATABASE_ARCHITECTURE §4, as for invitations and password resets |
| Expiry, single use, cancellation | 24 h; used once; cancelled tokens refused with the same answer | FR-DEV-001/2, FR-DEV-002/3 |
| Organization binding | Only through the token row; no organization field in the request | FR-AGENT-003 security |
| Replay | TLS without early data; a repeat with the same token and key gives the same answer (idempotent), another key 401 | RFC 8446 §8 (0-RTT replay) and Appendix E.5; FR-DEV-002/4, /5 |
| Device identity | UUID made by the server; the credential is the device key, never a server secret | FR-DEV-002 description; ADR-008 |
| Key type | ECDSA P-256 (≈128-bit strength) | NIST SP 800-57 Part 1 Rev. 5, Table 2; FIPS 186-5; ARCH §3 (`ASSUMPTION` because of hardware support) |
| Fingerprint | SHA-256 over the DER SubjectPublicKeyInfo, 64 hex (the column already exists) | Same construction as `pin-sha256` in RFC 7469 §2.4 |
| Renewal | `POST /agent/v1/credential` with proof by the new key; the old key ends at first use of the new one; earlier key kept 7 days | FR-AGENT-004 |
| Revocation and compromise | Credential ends at once. A replaced key used within 90 days marks a suspected copy | FR-DEV-004, FR-DEV-003/3 |
| Abuse and limits | A per-address limit in memory on `/agent/v1/enroll` (ADR-014); failed enrollments measured (NFR-OBS-003) and recorded. **The values are `OPEN`** | ADR-014, NFR-OBS-003 |
| Interrupted enrollment | Agent repeats with the same token and key until it gets an answer; after 24 h a new token is needed | FR-DEV-002 alternative flow |
| Shared or static secrets | None. User sessions never authenticate devices; the agent name never accepts a session cookie | ADR-008, ADR-009 |

**Gaps that the SRS leaves open** (part of D-155):
1. **Abuse limits.** No values exist for the limits on `/agent/v1/enroll`.
2. **Record when the 24 h repeat window has passed.** The SRS does not say what happens when a token was used and the same key repeats after 24 h. It is refused, but which record does it leave?
3. **PA-11.** Repeated enrollment by a revoked device.
4. **PA-16.** Two records after a repeated enrollment.

## 5. Linux agent (B-11)

### 5.1 Minimum responsibilities

| Responsibility | Requirement | Notes |
|---|---|---|
| Enrollment with a locally made key | FR-DEV-002, FR-AGENT-002 | Key file 0600 in `/var/lib/classguard`, reported as `file` protection; TPM later (ARCH §2) |
| Identity and state | ADR-018 | Small files, written completely then renamed |
| Server check | FR-AGENT-003 | System trust list plus an optional own authority; no switch to turn the check off (AC-13.1) |
| Heartbeat | FR-MON-001, ADR-007 | Every 60 s, ±10 %, counter and start identifier (FR-DEV-003) |
| Policy | FR-POL-003 to 005 | Only after the policy routes exist; typed settings only (ADR-021) |
| Status | FR-AGENT-011 | A public file without secrets in `/run/classguard` |
| 401 handling | FR-AGENT-004/005 | Stop tasks, try the earlier key once, then at most hourly |
| Logs | FR-AGENT-007 | At most 50 MB; never a token, key or credential |
| Removal | FR-AGENT-010 | A one-time system unit, not the agent itself |
| Never | AGENT_ARCHITECTURE §1 | No shell, no free commands, no listening port (AC-10.4) |

### 5.2 Protocol (values from the SRS and ARCH)

| Topic | Value |
|---|---|
| Transport | HTTPS polling (ADR-007); no WebSocket, gRPC or broker |
| Authentication | Device key in TLS (ADR-008) plus a fingerprint lookup on every request; the organization from the credential |
| Interval | Heartbeat 30 s ±10 %; offline after 90 s without contact (D-157) |
| Retry | 5 s, doubled up to 2 min with random variation; follow waiting times on 403, 429 or 503 (FR-AGENT-005) |
| Duplicates | Enrollment idempotent; renewal "the same new key again gives the same answer"; task results "409 other final result" |
| Replay | TLS without early data; rising counter; signed renewal proof; task lifetime (ARCH §5) |
| Clock | The server sends `serverTime`; a new server certificate is used only 48 h after issue (ARCH §3) |
| Versions | `/agent/v1` in the path (ADR-024); the agent ignores unknown fields in the answer frame (SECURITY_ARCHITECTURE) |
| Limits | Per device in memory (ADR-014); values `OPEN` |

### 5.3 Milestones, each testable alone

| # | Milestone | Needs approved first | Test without a VM |
|---|---|---|---|
| M4-0 | Server: enrollment tokens (routes, table, console page, audit) | D-155, D-110 | Unit, PostgreSQL, browser (token shown once, cancel, list) |
| M4-1 | Server: agent name with the device-key trust manager; `/agent/v1/enroll` | D-156, D-158 | A Java or Go test client against the insecure-test build |
| M4-2 | Go agent: key, enrollment, identity files, status file | ADR-002 agent part, ADR-018 | Go unit tests; an end-to-end run against the local server |
| M4-3 | Heartbeat, pending → active, copy signs | D-157 | Go and server tests; two clients with one key show the copy sign |
| M4-4 | Renewal and 401 handling | — | Clock-controlled tests |
| M4-5 | systemd unit with restrictions, `.deb` | ADR-017, ADR-020 | `systemd-analyze security` locally; installation on Ubuntu is `DEFERRED` (VM) |
| M4-6 | Policy delivery and results | ADR-021, D-152 | Server and agent tests; real system settings need the VM |

## 6. Decision requests

| ID | Question | Options | Recommendation | Blocks |
|---|---|---|---|---|
| **D-155** | Enrollment → audit (the remaining part of D-110) and the enrollment-token design of §3 and §4 | A: direct and synchronous like D-107 and D-150; B: an interface in enrollment implemented by audit | **A** (as D-150). Tokens: 256 bits, SHA-256, 24 h, the 200 limit; limit values decided at M4-1 | M4-0 and everything after |
| **D-156** | Approve ADR-008 with the conditions of the trial (§2) | A: approve with an own trust manager (exactly one self-signed P-256 certificate, no authority names, agent name only, never decides identity); B: own device authority (ARCH alternative); C: signed requests | **A**. B adds a very valuable key; C needs correct clocks or stored random values (ADR-008 rationale) | M4-1 |
| **D-157** | Approve ADR-007 (HTTPS polling with the heartbeat) | A: polling; B: long polling now | **A**; long polling can use the same request later | M4-3 |
| **D-158** | Approve the agent part of ADR-009 | A: one port, two names, `strictSni`, a sign-in kind check on every route; B: two ports | **A**: the trial confirms the name check on Tomcat 11.0.30 | M4-1 |

Further approvals before later milestones: the agent part of ADR-002 (Go), and ADR-016 to ADR-021. PA-11 and PA-16
before FR-DEV-003 is built.

## 7. Open policy and group decisions

### PA-36: assignment revision

| Criterion | A: `revision` in the body | B: `If-Match` / ETag | C: add and remove operations |
|---|---|---|---|
| API consistency | **Same as every other change in this API** (`revision` in PATCH bodies, 409 `old_revision`) | New convention, used nowhere else | Changes the SRS contract (replacement of the set) |
| Backward compatibility | Optional field: old clients keep working | Optional header | New request shape |
| Protection | Complete when sent | Complete when sent | No overwrite, but no conflict notice either |
| Console work | Small: send `policy.revision` (it is already loaded) | Read the ETag header from GET | Compute the difference |
| Database | None: the policy revision is already raised by every assignment | None | None |
| Audit | Unchanged | Unchanged | Possibly two records per change |
| Testing | As for PATCH | Header handling as well | More cases |

**Recommendation: A.** Make it **required** after a transition, so that the guard does not depend on the client.
Not built until PA-36 is approved.

### D-151: confirm the three remaining points

| Point | Recommendation | Reason |
|---|---|---|
| 409 `state_conflict`, field `confirm` | Accept | The error list has no own code; `field` already carries reasons in this API (POL-C5); the console relies on it |
| `group.deleted` with a count, plus one `policy.assignment_changed` per policy, same request | Accept | Each policy's own history shows why its assignment ended; one request ID ties them together (checked in SQL) |
| Cascade kept as a safety net | Accept | It never fires in the application path, but keeps the database consistent if a later code path forgets the step |

### D-152: effective settings

The SRS already answers most of it:
- **Who computes:** the server. FR-POL-003/1: "the server calculates it from the complete effective policy: settings, values, and the source policy and version of each".
- **The rule:** FR-POL-002/2: firewall on wins, and the shorter lock time wins.
- **Which version:** the current published version of each assigned policy. A restore makes a new version, so the checksum changes.
- **Inventory:** the rule does not depend on it. Support per system is reported by the agent as "not supported" (FR-POL-004).

**What is really open:** the source when two policies give the same winning value (both turn the firewall on, or both set 10 minutes).
- **A (recommended):** name every policy that sets the winning value, sorted, so no arbitrary order is invented.
- **B:** a single source, chosen by a stated order.

**What can be built before an agent:** a server function and its tests. With no device, nothing in the console can show it (vertical-slice rule, D-149), so it waits for M4-6.

### D-153: delivery states

| State | Defined by | Needs the agent |
|---|---|---|
| Published | FR-POL-001 | No (built) |
| Assigned | FR-POL-002 | No (built) |
| Eligible | FR-POL-002 step 4: "each **active** device that is **not a suspected copy** receives them after its next heartbeat" | Devices only |
| Queued | Not defined; a pull protocol has no queue | — |
| Delivered | FR-POL-003: the heartbeat reports the checksum of the last policy received; equal to the current checksum = delivered | Yes |
| Acknowledged | Same as delivered (the checksum is the acknowledgement) | Yes |
| Applied, failed, not supported, pending | FR-POL-004/1, per setting with version, time and reason; "failed, needs attention" and "reversed: server not reachable" (FR-POL-005) | Yes |

**Recommendation.** Use the SRS terms only: eligible, delivered, and the per-setting results. Drop "queued" and "acknowledged". "Eligible" is defined by the SRS; with no device it is always 0, so the console keeps today's wording until devices exist.

### D-154: policy search

SRS §6.3 lists only `cursor` for `GET /api/v1/policies`; FR-POL-001 names no search. The decision request stays as written (A: name search and an active/archived filter). It blocks nothing else.
