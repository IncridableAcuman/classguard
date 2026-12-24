# ClassGuard — Deployment Architecture

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | **The method for operation is `OPEN`** (D-35). Docker Compose only for local development: `APPROVED` (2026-12-24). The rest is `PROPOSED`. |

## 1. Options for the first deployment

The launch model is an open Product Owner decision (OQ-003). Cloud-first is **not** approved.

| | Hosted by ClassGuard (SaaS) | Installed at the customer | Hybrid with relay |
|---|---|---|---|
| Customer effort | Lowest | Server, updates, backups | Highest |
| Developer effort | Operation and availability for all | Support for different environments and versions | Both, plus a new component |
| Damage of a break-in | All customers | One customer | Both kinds |
| Agent updates and repairs | Fast | Depends on the customer | Depends |
| Data location | One region; must fit the market | Customer decides | Mixed |
| Cost for the developer | Server, domain, backup storage | Low | Highest |
| Fits the MVP | **Yes** | Possible with the same package | No |

**Recommendation (`PROPOSED`, D-11):** run the pilot as **one hosted server**, and keep the package installable at a customer. Reasons: only one version to operate, quick repairs, and no customer server skills needed. If the first pilot customer requires its own server, the same package is installed there. This changes operation, but not the software.

This recommendation needs no final decision on the launch model.

**Decision of the Product Owner (2026-12-24):** the method for production and for installation at a customer is a later architecture decision (D-35). §2, §3, §5, and §6 describe **candidate A**, one Linux server with a system service, because the requirements were checked with it. They are not a decision.

**Every method must keep these properties:**

| Property | Reason |
|---|---|
| TLS of the agent address ends in the server program | Otherwise the device key is lost (ADR-008, ADR-009) |
| The real address of the client reaches the program | Sign-in limits (FR-IAM-003) |
| Server, migration, retention, and backup use separate accounts | AR-23, AT-121 |
| Migration is a separate step before the server starts | §5 |
| The database is not reachable from outside | T-21 |
| Log archive, recovery point, and audit values are outside the server | NFR-REL-002, FR-AUD-002 |
| After a restore, the service starts closed | §6 |

## 2. Topology (candidate A)

```mermaid
flowchart TB
    subgraph NET["Internet"]
        ADM["Administrators"]
        AGT["Agents"]
        CHKR["Availability check"]
    end
    subgraph HOST["One Linux server"]
        FW["Firewall: only 80 and 443 open"]
        APP["classguard-server<br/>Java program, own account"]
        DB[("PostgreSQL<br/>local connection only")]
        FS["Agent packages"]
        MIG["Migration step<br/>own account"]
        BAK["Backup and log archive<br/>own account"]
    end
    subgraph OUT["Outside the server"]
        STO["Encrypted backups, log archive,<br/>recovery point, audit values"]
    end
    subgraph OFF["Offline"]
        KEY["Signing computer"]
    end
    ADM -->|"console name, 443"| FW
    AGT -->|"agent name, 443"| FW
    CHKR -->|"health, 443"| FW
    FW --> APP
    APP --> DB
    APP --> FS
    MIG --> DB
    BAK --> DB
    BAK --> STO
    APP --> STO
    KEY -.->|"signed files, carried by a person"| APP
```

## 3. Server (candidate A)

| Topic | Proposal |
|---|---|
| System | Ubuntu Server 24.04 |
| Size for pilot and load tests | 2 processors, 4 GB memory, 80 GB disk. `ASSUMPTION`; the test with 100 simulated devices checks it. |
| Program | One Java archive and a Java 21 runtime, run by systemd under its own account, with restricted rights. The runtime needs its own security updates. |
| TLS | Ends in the server program (built-in Tomcat, strict check of names switched on). No proxy in front, because it would hide the device key (ADR-009). |
| Certificates | Public authority with automatic renewal, or files provided by the customer |
| Port 80 | Certificate check and redirect of the console only |
| Database | Same server, no network access |
| Remote administration | SSH with keys only, limited to known addresses or a VPN |
| Outgoing connections | Certificate authority, backup storage, optional e-mail |

The server can add to the backup storage but not delete. The storage itself deletes after 35 days (AR-30). Audit values are kept longer than audit records.

## 4. Environments

| Environment | Purpose | Data |
|---|---|---|
| Development | Developer's computer; PostgreSQL in **Docker Compose**; server in a local JVM (D-81); test authority made new for each run, never in a trust store (D-90); HTTPS only, no plain port (D-91); secrets in files outside the repository (D-93) | Invented |
| Separate test build without second factor | Only the own computer or a closed test network; own database with a test mark; never reachable from the internet (D-44) | Invented |
| CI | Automatic tests with a temporary database | Invented |
| Test computers | Virtual machines with clean systems and snapshots | Invented |
| Pilot | Hosted server (`PROPOSED`, D-11) | Real, after outside review only |

**Limit:** the development computer has about 7 GB of memory. A Windows 11 virtual machine needs at least 4 GB. Windows tests need more memory or a second computer directly after the first slice.

## 5. Installation and upgrade (candidate A)

1. Install the package. It creates account, directories, and service.
2. Run the migration step, then the check command: names, certificates, database, disk encryption, backup target.
3. Create the first operator on the command line.
4. **Upgrade:** close access (503) → backup → migration step → new program → health check → open. If the check fails, restore the backup and start the earlier program. Access was closed before the backup, so no confirmed change is lost (AT-104).

An upgrade interrupts the service for a short time. Devices continue with their last policy.

## 6. Restore

The procedure was only partly tested. The complete exercise is a condition for the pilot.

1. **Lock out the old server:** take away its address and its access to storage. Two active servers are forbidden.
2. **Start closed:** users and devices get 503, never 401. A 401 would make agents use their earlier key (AR-22).
3. **Check completeness:** base backup and archive up to the stored position, which must be the newest one.
4. Restore keys, configuration, and TLS files, then the database with this position as mandatory target.
5. For an earlier point only: apply later revocations and other ended access again (`DATABASE_ARCHITECTURE.md` §7).
6. End all sessions, links, tokens, and recoveries; stop releases; increase the restore generation.
7. Compare the audit chains with the outside values, and record the restore.
8. Show the lost period to the operator and all owners.
9. Open in steps: operator, users, devices. `PROPOSED`: devices get tasks only after the owner confirmed step 8.

If step 3, 4, 5, or 7 fails, the service stays closed. What happens then is not decided (D-31).

## 7. Cost items

No prices were researched for hosting.

| Item | Needed from |
|---|---|
| Domain and server | Pilot (the first slice runs locally); depends on D-11, D-13, and D-35 |
| Backup storage outside the server | Pilot |
| Windows signing certificate | Before outside Windows devices |
| Outside security review | Before outside devices |
| Database, server software, CI tools | No license cost expected. `ASSUMPTION` |

## 8. Later growth

Larger server first; then database on its own server; then a second program instance with shared limits. The hybrid relay (variant H-A) stays a Release 2 topic.
