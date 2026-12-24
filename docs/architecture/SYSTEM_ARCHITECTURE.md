# ClassGuard — System Architecture

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

## 1. Summary

ClassGuard is **one server program, one web console, one PostgreSQL database, and one agent per computer**.

- The server is a modular monolith in Java 21 with Spring Boot (ADR-001, ADR-002). It contains the console files (ADR-003) and needs only PostgreSQL (ADR-004).
- The agent is written in Go. One OpenAPI file describes the protocol: agent and console use generated types, and contract tests check the server (ADR-024). It always starts the connection (ADR-007).
- Each device proves its identity with its own key inside the TLS connection (ADR-008).
- The agent carries out only three defined task types and defined settings. A free command does not exist in the protocol (ADR-021).
- The MVP needs one server program and one database on Linux. **How they are installed for operation is `OPEN`** (ADR-022, D-35). Docker Compose is used only for local development.

Not used: microservices, Kubernetes, message broker, separate cache, second database.

## 2. System context

```mermaid
flowchart LR
    OW["Owner, IT Administrator,<br/>Read-only Operator"]
    OP["Platform Operator"]
    CG["ClassGuard server"]
    DEV["Managed computers<br/>with agent"]
    SIGN["Offline signing computer"]
    BK["Backup storage<br/>outside the server"]
    MAIL["E-mail service<br/>(optional)"]
    UP["External availability check"]
    OW -->|"HTTPS, console"| CG
    OP -->|"HTTPS, console and server access"| CG
    DEV -->|"HTTPS with device key"| CG
    SIGN -->|"signed agent versions"| CG
    CG -->|"encrypted backups, audit anchor"| BK
    CG -->|"notices"| MAIL
    UP -->|"health check"| CG
```

Devices accept no incoming connection. The signing computer is never connected to the server automatically.

## 3. Containers

```mermaid
flowchart TB
    subgraph Browser
        WEB["Web console<br/>TypeScript, React"]
    end
    subgraph Host["Server side, Linux"]
        subgraph Proc["ClassGuard server process, Java 21 and Spring Boot"]
            CAPI["Console API"]
            AAPI["Agent API"]
            MOD["Business modules"]
            JOB["Job runner"]
        end
        CLI["Server commands<br/>own program start"]
        MIG["Migration step<br/>Liquibase, own account"]
        PG[("PostgreSQL 18")]
        PKG["Agent packages<br/>(files)"]
    end
    subgraph Computer["Managed computer"]
        LAU["Launcher"]
        WRK["Agent worker, Go"]
        ST["Protected local state"]
    end
    WEB --> CAPI
    WRK --> AAPI
    CAPI --> MOD
    AAPI --> MOD
    JOB --> MOD
    CLI --> MOD
    MOD --> PG
    MIG --> PG
    MOD --> PKG
    LAU --> WRK
    WRK --> ST
```

## 4. Control and device planes

| Plane | Contents | Address | Identity |
|---|---|---|---|
| Control plane | Console, users, policies, audit | `console.<domain>` | User session with second factor |
| Device plane | Enrollment, heartbeat, tasks, results, packages | `agent.<domain>` | Device key |

Both planes run in one process, but they have separate routes, access checks, limits, and TLS settings. A user session is never valid on the device plane, and a device key is never valid on the control plane. They can be split into two processes later without changing the protocol.

## 5. Components

| ID | Component | Responsibility | Document |
|---|---|---|---|
| B-HTTP | Web entry | TLS, routing, limits, input checks, error format | `BACKEND_ARCHITECTURE.md` |
| B-IAM | Access | Users, sessions, second factor, permissions, recovery | `BACKEND_ARCHITECTURE.md` |
| B-ORG | Organizations | Creation, suspension, invitations | `BACKEND_ARCHITECTURE.md` |
| B-DEVICE | Devices | States, credentials, groups, history | `BACKEND_ARCHITECTURE.md` |
| B-ENROLL | Enrollment | Tokens and registration | `BACKEND_ARCHITECTURE.md` |
| B-MON | Monitoring | Heartbeat, connection state, copy detection | `BACKEND_ARCHITECTURE.md` |
| B-INV | Inventory | Facts, software, health | `BACKEND_ARCHITECTURE.md` |
| B-POLICY | Policies | Versions, assignments, effective policy, results | `BACKEND_ARCHITECTURE.md` |
| B-TASK | Tasks | Typed tasks and results | `BACKEND_ARCHITECTURE.md` |
| B-RELEASE | Agent releases | Signature check, stages, stop | `BACKEND_ARCHITECTURE.md` |
| B-AUDIT | Audit | Records, chain, reading | `SECURITY_ARCHITECTURE.md` |
| B-OPS | Operations | Health, measurements, operations view | `OBSERVABILITY_AND_OPERATIONS.md` |
| B-JOBS | Job runner | Daily and frequent jobs | `BACKEND_ARCHITECTURE.md` |
| B-STORE | Data access | Transactions, organization limits, migration step | `DATABASE_ARCHITECTURE.md` |
| B-CLI | Server command line | First operator, backup, restore checks; recovery of an operator is `DEFERRED` (D-57) | `DEPLOYMENT_ARCHITECTURE.md` |
| W-CONSOLE | Web console | All pages for users | `BACKEND_ARCHITECTURE.md` |
| A-LAUNCH | Launcher | Starts the worker, returns to the earlier version | `AGENT_ARCHITECTURE.md` |
| A-CONN | Connection | Device key, TLS, retry, renewal | `AGENT_ARCHITECTURE.md` |
| A-SYNC | Synchronization | Heartbeat, task execution, result queue | `AGENT_ARCHITECTURE.md` |
| A-INV | Collection | Inventory and health | `AGENT_ARCHITECTURE.md` |
| A-POLICY | Settings | Apply, check, reverse | `AGENT_ARCHITECTURE.md` |
| A-UPDATE | Update | Download, verify, install | `AGENT_ARCHITECTURE.md` |
| A-LOCAL | Local state and view | State files, log, status view, removal | `AGENT_ARCHITECTURE.md` |
| A-OS | System adapter | Differences between Linux, Windows, macOS | `AGENT_ARCHITECTURE.md` |
| P-CI | Build and checks | Tests, scans, module rules | `OBSERVABILITY_AND_OPERATIONS.md` |
| P-SIGN | Offline signing | Signs agent versions | `SECURITY_ARCHITECTURE.md` |
| P-HOST | Server host | System, database, certificates, backup | `DEPLOYMENT_ARCHITECTURE.md` |
| P-SIM | Test tools | Simulated agents, controlled clock, test computers | `OBSERVABILITY_AND_OPERATIONS.md` |

**Modules of the server (D-34).** The components are parts of seven modules:

| Module | Components |
|---|---|
| identity | B-IAM |
| organization | B-ORG |
| audit | B-AUDIT |
| platform (technical basis only) | B-HTTP (basis), B-STORE, B-JOBS, B-OPS, B-CLI |
| device | B-DEVICE, B-MON, B-INV |
| enrollment | B-ENROLL |
| policy (later) | B-POLICY |

B-TASK becomes an own module with the first task type, and B-RELEASE when updates are built. A module for notifications does not exist in the MVP.

## 6. Authentication and authorization

```mermaid
sequenceDiagram
    actor U as User
    participant C as Console
    participant S as Server
    participant D as Database
    U->>C: sign-in name, e-mail, and password
    C->>S: POST /api/v1/session
    S->>D: failure counts, organization, account, password hash
    alt refused or waiting time
        S-->>C: always the same 401
    else password correct
        S-->>C: factor needed, short-lived cookie
        U->>C: code
        C->>S: POST /api/v1/session/factor
        S->>D: check code once, create session, audit record
        S-->>C: session cookie, role, permissions
    end
    Note over U,S: Operators use an own route without an organization
    C->>S: later request with cookie
    S->>D: session, user, organization
    S->>S: permission check for this route
    alt sensitive and last check older than 5 minutes
        S-->>C: 403 verification_required
    else allowed
        S->>D: transaction limited to the organization
        S-->>C: result
    end
```

## 7. How it can grow

| Future need | Prepared by | Not built now |
|---|---|---|
| Windows, then macOS | System adapter (A-OS) with one implementation per system | macOS adapter |
| Servers and IoT | Device record with system type and capabilities | Own device classes |
| Mobile devices | Policies are independent of the agent | Apple and Google channels |
| Software deployment, patching | Typed tasks, signed packages, stages | New task types |
| Scripts | Separate permission and task type | Everything in SRS §4.3 |
| Hybrid relay | Agent uses one server address and works offline | Relay |
| More devices | Server process keeps no lasting state of its own; two planes can be split | Several instances (needs shared limits, ADR-014) |

macOS remains an approved product target (AD-04); only its agent comes later (ADR-027).
