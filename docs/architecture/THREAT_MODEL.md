# ClassGuard — Threat Model

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

## 1. Scope

**Valuable targets:** control over devices, update signing keys, customer inventory, user accounts, audit evidence, and backups.

**Attackers considered:** outsiders on the internet, a customer attacking another customer, a normal user of a managed computer, a stolen administrator account, a stolen operator account or server, and a harmful software package.

**Not covered:** attackers with physical access to an unencrypted computer, local administrators, and state-level attackers.

## 2. Trust boundaries

```mermaid
flowchart LR
    subgraph Z1["Not trusted: internet"]
        BR["Browser"]
        NET["Network"]
    end
    subgraph Z2["Partly trusted: managed computer"]
        USR["Normal user"]
        AGT["Agent"]
    end
    subgraph Z3["Trusted: server"]
        SRV["Server program"]
        DB[("Database")]
    end
    subgraph Z4["Highest trust: offline"]
        KEY["Signing and backup keys"]
    end
    BR -->|"TB-1 session"| SRV
    AGT -->|"TB-2 device key"| SRV
    USR -->|"TB-3 file rights"| AGT
    SRV -->|"TB-4 database account"| DB
    KEY -->|"TB-5 signature"| AGT
    NET --- BR
    NET --- AGT
```

TB-5 goes from the offline key directly to the agent. The server only transports signed files and cannot change them.

## 3. Threats

Priority uses likelihood and impact **before** protection: Critical = H/H, High = one H and one M, Medium = M/M or one H and one L, Low = the rest. All values are judgments.

| ID | Area | Threat | Type | L / I | Priority | Protection | Components | Requirements | Tests | Remaining risk |
|---|---|---|---|---|---|---|---|---|---|---|
| T-01 | Agent update | Attacker with server access distributes harmful software | Tampering, elevation | L / H | Medium | Offline signature checked by the agent; no other installation path | A-UPDATE, P-SIGN, B-RELEASE | FR-AGENT-008, NFR-SEC-004 | AT-047, AT-082 | Theft of the signing key |
| T-02 | Agent update | Theft of a signing key | Tampering | L / H | Medium | Offline storage, reserve key in another place, review before signing | P-SIGN | NFR-SEC-004, NFR-SEC-009 | AT-082, AT-087, AT-118 (planned) | High damage until agents have new keys. The end of a stolen key is not specified (AR-17). |
| T-03 | Agent update | Faulty version disables many devices | Denial of service | M / H | High | Trial with automatic return; stages; stop at the first failure in small stages | A-LAUNCH, B-RELEASE | FR-AGENT-008, FR-AGENT-009 | AT-048, AT-049, AT-116, AT-120 | Errors that appear only after confirmation |
| T-04 | Agent update | Known old version with weakness is offered again | Tampering | L / H | Medium | Version must rise; earliest permitted version is signed | A-UPDATE | FR-AGENT-008 | AT-047 | Withheld updates are only visible in the console |
| T-05 | Tasks | Misuse of the platform to run commands | Elevation | M / H | High | Command does not exist in the protocol; fixed task types; no shell | A-SYNC, B-TASK, A-OS | FR-AGENT-006 | AT-045 | Errors in processing permitted values |
| T-06 | Policy | Wrong policy blocks many devices | Denial of service | M / H | High | Preview, verification, check of remote access before the firewall is turned on, confirmation with a new connection, return to the last confirmed value | A-POLICY, B-POLICY | FR-POL-002, FR-POL-005 | AT-062, AT-068, AT-110, AT-111 | Unknown remote-access programs; Windows not tested; sleeping computers (PA-06) |
| T-07 | Enrollment | Stolen token adds an unwanted device | Spoofing | M / M | Medium | Single use, 24 hours, audit, no automatic groups | B-ENROLL | FR-DEV-001, FR-DEV-003 | AT-023, AT-026, AT-126 (planned) | Unwanted device until it is noticed; it sees no other data |
| T-08 | Device | Copied key or disk image | Spoofing | M / M | Medium | Counter, start identifier, use of a replaced key; protected key storage | B-MON, A-CONN | FR-DEV-003, FR-AGENT-002, FR-AGENT-004 | AT-027, AT-037, AT-038, AT-106 | A copy that never connects; the holder of the valid key keeps access until revocation |
| T-09 | Device | Device sends false data | Tampering | M / M | Medium | Data limited to its own record; shown as text; no trust decisions | B-INV, W-CONSOLE | FR-INV-003, NFR-SEC-006 | AT-055, AT-084 | False health state from a controlled computer |
| T-10 | Device | Lost or stolen computer keeps access | Spoofing | M / M | Medium | Revocation on the next request | B-DEVICE | FR-DEV-004 | AT-028, AT-029 | Data on the disk itself |
| T-11 | Network | Attacker reads or changes traffic | Information disclosure | M / H | High | TLS 1.2 or later; no switch to disable checks | A-CONN, B-HTTP | NFR-SEC-001, FR-AGENT-003 | AT-039, AT-080 | Compromised public authority |
| T-12 | Network | Recorded messages are sent again | Replay | L / M | Low | TLS, no early data, counter, task identity | A-SYNC, B-MON | FR-AGENT-006, FR-DEV-003 | AT-044, AT-027 | Low |
| T-13 | Tenant | Query without organization limit shows foreign data | Information disclosure | M / H | High | Program context, row rules, relations, generated tests | B-STORE | FR-ORG-004 | AT-019, AT-020, AT-107 | Errors in the early lookups; a taken-over server process is not stopped |
| T-14 | Tenant | Guessing identifiers of other customers | Information disclosure | M / L | Low | Same 404; recorded; random identifiers | B-STORE, B-AUDIT | FR-ORG-004, FR-IAM-007 | AT-020 | Low |
| T-15 | Accounts | Password guessing or reused passwords | Spoofing | H / H | Critical | Three failure counts, known browsers, second factor, list of common passwords | B-IAM | FR-IAM-002, FR-IAM-003, FR-ORG-002, NFR-SEC-002 | AT-002, AT-004, AT-006, AT-008, AT-016, AT-113 | An owner without a known browser can be locked out by many attempts, for as long as the attack continues. The same holds after 5 own typing errors in a known browser; accepted with D-50. |
| T-16 | Accounts | False website steals password and code | Spoofing | M / H | High | Repeated verification, session limits; passkeys planned | B-IAM | FR-IAM-005 | AT-009 | **Remains until passkeys exist** |
| T-17 | Accounts | Session theft by script in the console | Elevation | L / H | Medium | HttpOnly cookie, content policy, text-only output | W-CONSOLE, B-IAM | FR-IAM-004, NFR-SEC-006 | AT-007, AT-084 | Weakness in a console package |
| T-18 | Accounts | Misuse of recovery | Elevation | L / H | Medium | Contact recorded in advance, only the lost credential, 24 or 72 hours, notice to all users, objection, audit | B-IAM, B-CLI | FR-IAM-006, FR-IAM-008, FR-IAM-009 | AT-010, AT-100, AT-112, AT-135 (planned) | Some trust in the operator; an attacker with an owner account can stop every recovery (D-24). An operator without password or second factor stays locked out until D-57 is decided. The command for an unfinished setup (D-64) must never change a completed account (AT-147, AT-148). |
| T-19 | Operator | Operator or stolen operator account reads or changes customer data | Information disclosure | M / H | High | No customer data in operator role; audit visible to owner | B-IAM, B-OPS | FR-IAM-007, FR-ADM-004, FR-AUD-003 | AT-011, AT-079, AT-122 | Direct server access |
| T-20 | Operator | Change of audit records | Repudiation | L / H | Medium | Add-only rights, chain, hourly outside value, daily comparison | B-AUDIT | FR-AUD-002 | AT-072, AT-073, AT-117, AT-121 | Records after the last outside value |
| T-21 | Server | Break-in through a weakness in the server | Elevation | M / H | High | Small surface, updates, restricted service, limits | P-HOST, B-HTTP | NFR-SEC-008, NFR-SEC-006, NFR-SEC-003 | AT-081, AT-084, AT-086 | Reading all stored customer data |
| T-22 | Server | Overload by many requests or returning devices | Denial of service | M / M | Medium | Limits, waiting times, size limits | B-HTTP, A-SYNC | NFR-SEC-005, NFR-SCALE-002, FR-AUD-004, NFR-OBS-004 | AT-083, AT-093, AT-141, AT-142, AT-144, AT-146, AT-149, AT-156, AT-168, AT-171 | Large network attacks; sign-ins from very many addresses can still cause 503 for everyone, also for known browsers (D-52); full audit storage stops sign-in for everyone (D-66); **if nobody is signed in then, no device can be revoked until storage is free (D-69, not solved, blocker before the pilot);** more than 100 devices were not tested |
| T-23 | Data | Theft of backups | Information disclosure | M / H | High | Encryption before transfer for an offline key | P-HOST | NFR-SEC-010 | AT-088, AT-108 | Loss of the private key makes backups useless |
| T-24 | Data | Restore brings back revoked devices or users | Elevation | M / H | High | Complete log archive, trusted newest recovery point, reconciliation, closed start | B-CLI, B-STORE | NFR-REL-002, FR-DEV-004 | AT-088, AT-103, AT-128, AT-129, AT-139, AT-140 (last four planned) | Revocations of the last minutes; complete procedure not tested |
| T-25 | Build | Harmful package or AI-written error enters the product | Tampering | M / H | High | Scans, few dependencies, human review, second build | P-CI | NFR-SEC-008, NFR-MAINT-001 | AT-086 | Errors that review does not find (RSK-34) |
| T-26 | Privacy | Agent collects more than stated | Information disclosure | L / H | Medium | Fixed fields, strict server, status view | A-INV, B-INV | FR-INV-003, NFR-PRIV-001 | AT-055, AT-094 | Names inside device names |
| T-27 | Local | Normal user changes or stops the agent | Tampering | M / M | Medium | File rights, system service | A-LOCAL, A-OS | FR-AGENT-010, FR-AGENT-007 | AT-050 | Local administrators are not stopped |
| T-28 | Accounts | Forged request from another website | Spoofing | L / M | Low | SameSite cookie and origin check | B-HTTP | FR-IAM-005, NFR-SEC-006 | AT-009, AT-084, AT-101 | Low |
| T-29 | Agent | Weakness in the network part of the agent gives high rights on the computer | Elevation | L / H | Medium | Listed and restricted rights, strict messages, no listening port | A-CONN, A-OS | NFR-SEC-007, FR-AGENT-001, FR-AGENT-006 | AT-035, AT-045, AT-085 | One process with high rights (ADR-017) |

## 4. Risks to accept or reduce before the pilot

| Risk | Proposal |
|---|---|
| Codes can be stolen by false websites (T-16) | Passkeys before the pilot, if possible |
| Full access to the server shows all customer data (T-19, T-21) | State it openly to pilot customers; keep stored data small |
| The agent has high rights and speaks to the network (ADR-017) | Outside review; split after the pilot |
| Restore was only partly tested (T-24) | Complete exercise before the pilot |
| Loss of both signing keys | Two places, tested once per quarter |
| Errors in AI-written code (T-25) | Human review of every change; each security test must fail once when its protection is removed |

## 5. Maintenance

Review this document before the pilot, before every new task type, and after every incident.
