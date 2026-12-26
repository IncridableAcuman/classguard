# ClassGuard — Communication Architecture

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

## 1. Options

| Option | Delay | Work for one developer | Behind proxies | Fits the MVP? |
|---|---|---|---|---|
| **HTTPS polling with the heartbeat** | Up to about 66 seconds | Lowest: one request type | Good | **Yes, chosen** |
| Long polling | Seconds | Medium: many open requests, time limits | Mostly good | Possible later without a new protocol |
| WebSocket | Below 1 second | High: connection state, reconnection, load | Sometimes blocked | No need |
| Server-Sent Events | Below 1 second | Medium; one direction only | Sometimes delayed by proxies | No need |
| gRPC | Depends on use | Medium; extra tools, HTTP/2 needed end to end | Weakest | No need |

The tightest requirements are 3 minutes for a policy and 5 minutes for inventory. Polling meets all of them. The heartbeat is needed in any case (ADR-007).

**Revocation** does not depend on the interval. The server refuses every request that arrives after the revocation (FR-DEV-004/1). A device that sends nothing also gets nothing.

## 2. Overview

```mermaid
flowchart LR
    subgraph PC["Managed computer"]
        AG["Agent"]
    end
    subgraph SRV["Server, agent address"]
        TLS["TLS and device key"]
        CHK["Credential, state,<br/>organization, limits"]
        HB["Heartbeat"]
        PL["Policy"]
        RS["Results and inventory"]
        PK["Signed packages"]
    end
    AG -->|"1. outgoing HTTPS only"| TLS
    TLS --> CHK
    CHK --> HB
    CHK --> PL
    CHK --> RS
    CHK --> PK
    HB -->|"2. tasks, policy changed"| AG
```

## 3. Connection

- TLS 1.3 is preferred, and TLS 1.2 is the minimum. The agent checks the server certificate and name with the system's trust list, plus an own authority if configured.
- **Device identity:** the agent presents a self-made certificate that carries only its public key. The TLS connection proves that the agent holds the private key. The server compares the key's fingerprint with the database on **every request**, not only when the connection starts. No certificate authority for devices exists that could be stolen (ADR-008). **TLS accepts any self-made P-256 certificate, and this alone gives no permission.** The fingerprint is the SHA-256 value of the public key. There are three kinds of sign-in: a session (console), a known device key (agent), and enrollment (unknown key together with a valid token). Only the enrollment route accepts an unknown key.
- Keys use ECDSA P-256, because common hardware chips support this type. `ASSUMPTION`
- Console and agent have separate names and certificates on one port. In a trial with Spring Boot 4.2.0 and Tomcat 11, different names in connection and request were refused with 400. The strict check of names (`strictSni`) must stay on. After a resumed connection the name check alone is not enough, so each route also checks the kind of sign-in. The trial must be repeated with 4.2.1, including enrollment with an unknown key.
- An expired device certificate is accepted by TLS. The end of a credential is therefore checked in the database.
- **Proxies:** normal company proxies work. Proxies that open encrypted traffic break the device identity, so the agent address must be excluded there.
- **Wrong device clock:** certificate checks use the device clock. A new server certificate is therefore used only 48 hours after it was issued, so that a clock that is one day behind still works.

## 4. Enrollment

```mermaid
sequenceDiagram
    actor AD as IT Administrator
    participant C as Console
    participant S as Server
    participant A as Agent
    AD->>C: create token
    C->>S: POST /api/v1/enrollment-tokens
    S-->>C: token, shown once
    AD->>A: install package, enter address and token
    A->>A: create key pair
    A->>S: POST /agent/v1/enroll with token and facts, using the new key
    S->>S: key in message equals key of connection
    alt token valid
        S->>S: one transaction: use token, create device as pending, store key, audit
        S-->>A: device identity, fingerprint, expiry
    else token bad
        S-->>A: 401, neutral
    end
    Note over A,S: Answer lost: same token and same key give the same device
    A->>S: first heartbeat
    S->>S: pending to active
```

The token is typed in or read from a file. It is not passed as a program argument, because other users could see it.

## 5. Heartbeat and reconnection

```mermaid
sequenceDiagram
    participant A as Agent
    participant S as Server
    loop every 60 seconds, up to 10 percent variation
        A->>S: POST /agent/v1/heartbeat (counter, start identifier, version, policy checksum)
        S->>S: check key, state, organization, copy signs
        S-->>A: server time, tasks, policy changed
    end
    A--xS: network fails
    loop 5 seconds, doubled up to 2 minutes including random variation
        A--xS: try again
    end
    Note over S: more than 90 seconds without contact: offline (D-157).<br/>After a server interruption: being checked, at most 8 minutes
    A->>S: heartbeat
    S-->>A: current tasks and newest policy
    A->>S: queued results
```

**Copy detection.** Each agent start creates a random start identifier, and every attempt increases the counter. The server marks a suspected copy when an earlier start identifier appears again after a newer one, or when the counter does not rise within one start. Two running copies alternate, so this is found after about three heartbeats. A restored snapshot gives the same signal.

**Use of a replaced key.** A thief could copy a key and renew it first. Therefore the use of a replaced key within 90 days after its successor was first used also marks the device. The request is still refused with 401. Older keys and keys of revoked or retired devices are only refused and recorded. The system cannot tell which computer is the real one. A marked device gets no tasks and no new policy.

**Replay protection**

| Level | Protection |
|---|---|
| Connection | TLS prevents replay of recorded traffic. Early data (0-RTT) is not used. |
| Heartbeat | Rising counter |
| Key renewal | Signature with the new key over device identity, present key, and new key |
| Task | Identity, device, and remaining lifetime. The agent stores finished identities until their expiry and measures time since receipt, not by the clock. |
| Update | Signed version number that must rise |

## 6. Policy delivery

```mermaid
sequenceDiagram
    actor AD as IT Administrator
    participant S as Server
    participant A as Agent
    AD->>S: preview assignment
    S-->>AD: number of devices by system
    AD->>S: confirm, after verification
    S->>S: store assignment and audit record
    A->>S: heartbeat with the last policy checksum
    S-->>A: policy changed
    A->>S: GET /agent/v1/policy
    S-->>A: effective settings with source, new checksum
    A->>A: save original value once, apply, read again
    alt firewall change and no new connection for 5 minutes
        A->>A: return to the last confirmed value
    end
    A->>S: POST /agent/v1/policy-results
    S-->>AD: applied, failed, pending, or not supported
```

The device always receives the complete current policy, never a series of changes. Skipped versions are therefore no problem. The server calculates the checksum from settings, values, and the source policy and version of each. The agent only returns it. A change of group membership or a restored database therefore also leads to a new delivery.

## 7. Errors and limits

| Answer | Agent behavior |
|---|---|
| 401 | Stop tasks. Try the earlier key once, if it still exists (7 days). Then ask at most once per hour, using both keys in turn. |
| 403 suspended, 429, 503 | Wait for the stated time |
| 4xx for a result | Discard this result, write to the log, continue |
| Unknown field in the frame of an answer | Ignore it and continue. Unknown task types and unknown fields inside a task are refused. An unknown policy setting is reported as "not supported." |
| 5xx, network error | Waiting times as in §5 |

Request limits are in SRS NFR-SEC-005. After an outage, the server can answer with 503 and a different waiting time for each device, which spreads the return over at most 5 minutes. With the longest waiting time of 2 minutes, the return stays within 8 minutes.
