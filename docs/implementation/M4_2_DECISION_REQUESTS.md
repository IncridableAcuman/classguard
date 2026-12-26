# M4-2 decision requests: the first Linux agent

| Field | Value |
|---|---|
| Date | 2026-12-26 |
| Status | **Questions only.** Nothing of M4-2 is built. No recommendation below is a decision; the Product Owner answers. |
| **Changed by D-167** | The classroom answer (register §1.26, D-167) puts the **Windows** agent first, Linux after it (`docs/product/CLASSROOM_TRACK.md`, milestone C-5). The questions below were written for a Linux agent. Q1 to Q8 and Q10 apply to the first agent whatever its system, but Q4 (key storage: Windows key store or TPM instead of a file), Q8 (service form) and Q9 (where a real device is tested: this machine is Ubuntu, so a Windows device is needed) must be answered for Windows. First question: does M4-2 become the Windows agent (C-5), or does the Linux agent stay as a smaller first step? |
| Starting point | M4-1 server side accepted (register §1.25, D-164). PA-11, D-162, D-163 approved. Open for the agent: D-157, D-161, the agent part of ADR-002, ADR-016 to ADR-021 |
| Roadmap | `ENROLLMENT_AND_AGENT_READINESS.md` §5.3: M4-2 Go agent (key, enrollment, identity files, status file); M4-3 heartbeat, pending → active; M4-4 renewal and 401; M4-5 systemd unit and `.deb`; M4-6 policy delivery |

Facts checked on 2026-12-26 on the development machine: Ubuntu 24.04.3 LTS (the pilot system of NFR-DEPLOY), Go
1.26.0 installed, a TPM 2.0 device present (`/dev/tpmrm0`). The server answers `POST /agent/v1/enroll` on the agent TLS
name with a device key in TLS (`M4_1_DEVICE_ENROLLMENT.md`).

## 1. Questions

Each question has options, a recommendation and what depends on it. Answer by number (for example "Q1 A, Q2 A, …").

### Q1. What does M4-2 contain? (scope)

D-164 says the change from `pending` to `active` is checked "after M4-2". In the roadmap, activation is M4-3, because it
needs the heartbeat route, and the heartbeat needs D-157 and device-key authentication on a second agent route.

- **A.** M4-2 = enrollment only (key, enroll, identity file, status file). The device stays `pending`; `active` is shown
  in M4-3 right after.
- **B.** M4-2 + M4-3 together: enrollment **and** heartbeat, so the device becomes `active` in the same milestone.
  Needs Q2 first.

**Recommendation: A.** Smaller steps, each with its own acceptance; M4-3 follows directly. Choose B if one acceptance
with an `active` device is more important than a smaller step.

### Q2. D-157 (ADR-007): heartbeat over HTTPS polling

Needed for M4-3, or for M4-2 if Q1 is B. Proposal of ADR-007: heartbeat every 60 s ±10 %, offline after 180 s, backoff
from 5 s to 2 min, `policyChanged` and tasks in the heartbeat answer, no WebSocket, gRPC or message broker.

- **A.** Approve as proposed.
- **B.** Long polling now.

**Recommendation: A.** Long polling can use the same request later.

### Q3. ADR-002, agent part: Go

D-83 approved ADR-002 for the server only.

- **A.** Go for the agent: one static program, standard library first; every outside module needs a reason in the
  record and a fixed version; Go 1.26 (installed) as the target version, checked again before the first release.
- **B.** Another language (Rust, C#). D-04 already chose Go.

**Recommendation: A** (D-04).

### Q4. ADR-018: agent state files, and where the private key lives (FR-AGENT-002)

SRS §4.2: on Linux, "file for the service account only; hardware chip if available". This machine has a TPM.

- **A.** Small files under `/var/lib/classguard` (written completely, then renamed); the P-256 private key in a file
  readable by the service account only (`0600`); `keyProtection = "file"` in the enrollment. TPM later, as its own step.
- **B.** The private key in the TPM from the start (`keyProtection = "hardware"`), file only where no TPM exists.

**Recommendation: A for M4-2.** B adds a TPM library and hardware-dependent tests; it fits better after M4-5. The
console already shows the protection level, so a device with a file key stays visible as such.

### Q5. D-161: how the agent learns the server address (`agentAddress`)

The token answer does not return `agentAddress`. The installer needs the agent name.

- **A.** One server setting (`classguard.agent.server-name`, already present) returned as `agentAddress` in
  `POST /api/v1/enrollment-tokens` and shown next to the token in the console.
- **B.** Remove `agentAddress` from the SRS; the address is typed in by hand at installation.

**Recommendation: A.** It is a deployment setting, not token data. Small server and console change; it belongs to
M4-2 because the agent needs it.

### Q6. How the agent receives the token (FR-DEV-002 security)

The SRS says the token is not written to logs or the command history where possible. A command-line argument is
visible in the process list and the shell history.

- **A.** From a file (`--token-file`, deleted by the agent after a successful enrollment) or from standard input; never
  as an argument.
- **B.** As an argument as well, with a warning.

**Recommendation: A.**

### Q7. How the agent trusts the server (FR-AGENT-003)

Production certificates are open (D-35). Until then, the server certificate comes from a local test authority.

- **A.** The system trust list plus one optional own authority, given at installation and stored in `identity`
  (as in AGENT_ARCHITECTURE §5); the agent checks the name; TLS 1.3 preferred, 1.2 minimum.
- **B.** Pin the server key.

**Recommendation: A.** Pinning makes a certificate change risky without a planned rollover.

### Q8. Form of the agent in M4-2

systemd unit and `.deb` are M4-5 (ADR-017, ADR-020).

- **A.** In M4-2 one program, started by hand (`classguard-agent enroll`, `classguard-agent status`); no service, no
  package. ADR-016, ADR-017, ADR-019, ADR-020 and ADR-021 stay `PROPOSED` and are not needed for M4-2.
- **B.** A systemd service already in M4-2.

**Recommendation: A.**

### Q9. "A real Linux device": where the end-to-end check runs

Standing rules: no Docker, Compose, Testcontainers, QEMU/KVM or VM. D-120: the server may run as the developer only
while it listens on loopback only; "DK-A" (own server user `classguard-server`) is mandatory before the agent name is
reachable from the network.

- **A.** For M4-2: this Ubuntu 24.04 machine is the device; the agent talks to the server over loopback; D-120 still
  holds. For the final acceptance with a separate device: B.
- **B.** A second physical Linux machine on the local network. Needs DK-A first (own server user, systemd `User=`).
- **C.** A VM. Needs a change of the standing rule against VMs.

**Recommendation: A for M4-2 development and its tests, B for the acceptance of a real device** (D-164). C only if you
lift the VM rule.

### Q10. Re-enrollment after a refusal (401) or revocation

PA-11: a revoked device needs a new token **and** a new key. AGENT_ARCHITECTURE §4: "Refused → local reset and new
token".

- **A.** In M4-2 the agent refuses to enroll a second time while an `identity` file exists; a local reset command
  (`classguard-agent reset`, administrator only) deletes the identity and the key, so the next enrollment creates a
  new key. Automatic handling of 401 stays in M4-4.
- **B.** The agent re-enrolls automatically when a new token is given.

**Recommendation: A.** It follows PA-11 and cannot reuse an old key by mistake.

### Q11. Housekeeping: status of ADR-008 in the ADR table

The ADR table still shows ADR-008 as `PROPOSED`, but D-156 approved it with nine conditions (register §1.23).

- **A.** Correct the table to `APPROVED WITH CONDITIONS` (D-156). Only the line changes, not the decision.
- **B.** Leave it.

**Recommendation: A.**

## 2. What depends on what

| Answer | Unlocks |
|---|---|
| Q1, Q3, Q4, Q6, Q7, Q8, Q10 | M4-2 can start (Go agent: key, enrollment, identity, status) |
| Q5 | The console shows the agent address next to a new token |
| Q2 (and Q1 B) | Heartbeat and `pending` → `active` (M4-3, or M4-2 with Q1 B) |
| Q9 B | Acceptance on a real separate device; needs DK-A (D-120) before |
| Q11 | Consistent ADR table |

## 3. Not asked here (later milestones)

Renewal of the credential (FR-AGENT-004, M4-4); systemd hardening and `.deb` (ADR-017, ADR-020, M4-5); signed updates
(ADR-016, ADR-019); typed tasks and policy delivery (ADR-021, D-152, M4-6); PA-16 (two records after repeated
enrollment); Windows (D-28) and macOS (D-09).
