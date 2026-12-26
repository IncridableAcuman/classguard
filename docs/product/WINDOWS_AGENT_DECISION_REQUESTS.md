# Windows agent (classroom track C-5 to C-7): decision requests

| Field | Value |
|---|---|
| Date | 2026-12-26 |
| Status | **W1 to W8, W11 and W12 answered** on 2026-12-26 (register §1.27 to §1.29): W1 A (D-169), W2 B (D-157), W3 A (D-28), W4 A (D-170), W5 B (D-171), W6 A (D-172), W7 A (D-173), W8 A (D-174), W11 A (D-161), W12 A (D-175: the Product Owner's own Windows computer). **W9, W10, W13 open.** Nothing of the agent is built. |
| Why | ClassGuard is an alternative to Guardo PC (`guardo.uz`). Register §1.26: education first (D-165), Windows agent first (D-167), only the signed-in account (D-166), lesson schedules (D-168). Without an agent no rule is applied on a computer: this is the critical path. |
| Replaces | `docs/implementation/M4_2_DECISION_REQUESTS.md` (written for Linux) as the next agent sheet; its Linux answers stay valid for the later Linux agent. Takes in CT-1 to CT-5 of `CLASSROOM_TRACK.md` §4 |
| Server today | `POST /agent/v1/enroll` with a device key in TLS (M4-1, accepted server side, D-164); branches and rooms (C-1); website rule sets (C-2, in progress) |

Answer by number, for example "W1 A, W2 B, …". Each question names what depends on it.

## 1. Scope and protocol

### W1. How C-5 is split

C-5 in `CLASSROOM_TRACK.md` is large: enroll, heartbeat, signed rules, enforcement in browsers, timetable, signed-in
account.

- **A.** Two steps. **C-5a:** service, key, enrollment, heartbeat (device becomes `active`), signed-in account, status
  in the console. **C-5b:** fetch and verify the signed rules, enforce them in browsers, timetable offline.
- **B.** One step.

**Recommendation: A.** C-5a gives a real `active` Windows device early (D-164 asks for it); C-5b builds on it.

### W2. D-157 (ADR-007): heartbeat and how fast a rule change arrives (CT-1, CT-3)

Guardo states "within 30 seconds". ADR-007 proposes HTTPS polling every 60 s.

- **A.** Polling every 60 s ±10 % (ADR-007 as written): a change arrives within about a minute.
- **B.** Polling every 30 s ±10 %: within about 30 s, like Guardo; twice the requests (1,000 computers ≈ 33 requests
  per second, small for the server).
- **C.** Long polling (the server holds the request until a change or 60 s): a change arrives in seconds; more server
  connections held open.

All options: offline after 3 missed heartbeats; backoff 5 s to 2 min after errors; every agent route needs the device
key in TLS (ADR-009), checked against the credential on every request (D-156 conditions 5, 6).

**Recommendation: B** for the pilot (simple, matches Guardo); C later on the same route if needed.

### W3. Windows versions (D-28, CT-2)

- **A.** Windows 10 22H2 and Windows 11 (23H2, 24H2), 64-bit x86; ARM later.
- **B.** Windows 11 only.

**Recommendation: A.** Schools still run many Windows 10 computers; Guardo supports 10 and 11.

### W4. ADR-002 agent part: Go on Windows

- **A.** Go (D-04), built on this Linux machine for Windows (`GOOS=windows`); outside modules only with a reason and a
  fixed version. One module is needed: `golang.org/x/sys/windows` (service control, registry, user sessions, CNG). Go
  1.26 (installed).
- **B.** C# / .NET for Windows.

**Recommendation: A** (D-04; one language for Windows and the later Linux agent).

## 2. Security on the computer

### W5. Where the device key lives (FR-AGENT-002, SRS §4.2: "system key store; hardware chip if available")

- **A.** In the Windows key store (CNG), not exportable; in the TPM through the Microsoft Platform Crypto Provider if the
  computer has one, else the software provider. `keyProtection = "hardware"` or `"os_store"`. The agent signs the TLS
  handshake through CNG (own code over `x/sys/windows`).
- **B.** A key file in `C:\ProgramData\ClassGuard`, readable by SYSTEM only and encrypted with the machine's DPAPI;
  `keyProtection = "file"`. TPM later.

**Recommendation: B for C-5a, A before the pilot.** B is quick and safe against students (no read right); A also protects
against copying the disk, but its TLS signing code needs its own review.

### W6. How rules are applied in browsers (CT-4)

Chrome and Edge read managed policies from `HKLM\SOFTWARE\Policies\…`; Firefox from `policies.json`.

- **A.** Chrome, Edge and Firefox are controlled: `block` → `URLBlocklist`; `allow_only` → `URLBlocklist ["*"]` plus
  `URLAllowlist`; private and guest windows turned off (otherwise rules are easy to bypass). Other browsers (Opera,
  Yandex, Brave and others) are stopped by the agent while a rule set is active and reported as an event.
- **B.** Chrome and Edge only (like Guardo); other browsers are only reported.
- **C.** A network filter (DNS or Windows Filtering Platform) for every program.

**Recommendation: A.** B leaves an easy bypass through another browser; C is stronger but much larger and breaks HTTPS
pages less predictably. C can follow later.

### W7. Students as standard users

A local administrator can stop any agent (SRS §10).

- **A.** Requirement for schools: students sign in with standard (non-administrator) accounts; the agent reports when
  the signed-in account is an administrator, and the console shows it.
- **B.** No requirement.

**Recommendation: A.**

### W8. The signed-in account (D-166)

- **A.** Only the account name of the interactive session now (for example `PC12\student`), sent with the heartbeat and
  kept only as the latest value on the device; no history, no screen, no browsing list.
- **B.** Also the display name.

**Recommendation: A** (D-166, least data).

## 3. Installation and operation

### W9. Room code for installation (CT-5)

Guardo installs many computers with one room code. Today a ClassGuard token is used once, within 24 hours (D-155).

- **A.** A **room enrollment code**: created for one room, usable up to N times (default 50, at most 500) within 7 days,
  each use recorded, cancellable; the device lands directly in the room. Changes D-155 for this kind of code only.
- **B.** Only single-use tokens; the administrator creates many at once (the console can already create several).

**Recommendation: A.** Installing 30 computers with 30 tokens is not practical; the risk (a leaked code enrolls foreign
computers) is limited by N, the 7 days, the records and cancellation.

### W10. Installer and signing (C-7)

- **A.** An MSI package (Windows Installer, silent mode `msiexec /i … /qn ROOMCODE=… SERVER=…`), signed with a
  code-signing certificate (yearly cost, about 200 to 500 USD; an EV certificate avoids SmartScreen warnings).
- **B.** An unsigned EXE for the pilot.

**Recommendation: A**, with the certificate bought before the pilot; until then a test signature on test computers only.

### W11. Server address and trust (D-161, D-35)

- **A.** The installer receives the server's agent name (`agentAddress`, shown in the console next to the code, D-161 A)
  and, until production certificates exist (D-35), the test authority's certificate; the agent checks the server name,
  TLS 1.3 preferred, 1.2 minimum.
- **B.** Address typed by hand.

**Recommendation: A.**

### W12. Where a real Windows computer is tested

Standing rules: no VM, no Docker. D-120: the server runs as the developer only while it listens on loopback; before the
agent name is reachable from the network the server needs its own user (DK-A).

- **A.** Development and unit tests on this Linux machine (Windows build, Go tests for the logic); a real Windows
  computer on the local network for the end-to-end check, after DK-A (own server user, systemd) and a test certificate
  for the server's LAN name.
- **B.** A Windows VM (needs the VM rule lifted).

**Recommendation: A.** Please name the Windows computer to use (your own PC or a school computer).

### W13. Updates of the agent (ADR-016, ADR-019)

- **A.** No self-update in C-5; a new version is installed with the MSI again. Rule sets are signed (Ed25519, C-4) and
  verified by the agent from the first version; agent self-update with a reserve key before the pilot ends.
- **B.** Self-update from the first version.

**Recommendation: A.** ADR-019 asks that the signature format be in the first released agent: that holds for rule sets.

## 4. What depends on what

| Answers | Unlocks |
|---|---|
| W1, W2, W3, W4, W5, W7, W8, W11 | C-5a: a Windows computer enrolls, becomes `active`, shows the signed-in account |
| W6, W13 (and C-3, C-4 built) | C-5b: rules applied in browsers, timetable offline |
| W9, W10 | C-7: installation of a room in one step |
| W12 | End-to-end check on a real computer (D-164) |

Not asked here: application and game blocking, teacher's class mode, Telegram alerts (not chosen in D-168); Android
app and billing (CT-6); macOS (D-09).
