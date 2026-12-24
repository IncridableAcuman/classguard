# ClassGuard — Product Capability Map

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `PRODUCT_VISION.md`, `STAKEHOLDER_ANALYSIS.md`, `COMPETITOR_ANALYSIS.md` |
| Consumed by | `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` and the Phase 02 SRS |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. The 19 domains come from the documentation structure requested in the Phase 01 brief; as a product structure they are `PROPOSED`. Every capability, priority, and release assignment below is `PROPOSED`. Facts are `VERIFIED: Sxx` (see `COMPETITOR_ANALYSIS.md` §9).

## 1. How to read this map

> **The MVP scope was approved on 2026-12-24 (D-01):** see `MVP_DEFINITION.md` §2. It is valid where the texts differ. The Release column below still shows the earlier 66 candidates; 33 of them moved to Release 2.

A capability describes something a customer can do or rely on. It does not describe a component, technology, or design. Technology choices are `DEFERRED` to the architecture phase.

| Column | Meaning |
|---|---|
| Purpose | What the capability does. |
| Business value | Why a customer would pay for it or require it. |
| Users | Stakeholder IDs from `STAKEHOLDER_ANALYSIS.md` (SH-01 Platform Super Admin, SH-02 Owner, SH-03 Organization Admin, SH-04 IT Admin, SH-05 Security Admin, SH-06 Auditor, SH-07 Department Manager, SH-08 Read-only Operator, SH-09 End User; SH-10 Teacher is a `PROPOSED` candidate role). |
| Depends on | Capabilities that must exist first. |
| Priority | Importance within its release: **P0** release is not viable without it; **P1** important, removable only with approval; **P2** valuable, first to be cut. |
| Release | Expected phase: **MVP**, **MVP-E**, **R2**, **R3**, **R4**, or **Later** (`DEFERRED`, no release assigned). |

**MVP-E** is an optional education increment on top of the MVP. It is built only if education is confirmed in the first go-to-market wave (OQ-002, OQ-008). See `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` §4.

Support on an operating system is never implied by a row in this map. Per-OS coverage is outlined in §5 and must become a tested matrix in Phase 02 (PP-11).

## 2. Domain overview

```mermaid
flowchart TB
    subgraph F["Foundation"]
        CORE["1 Core Platform"]
        IAM["2 Identity and Access"]
        TEN["3 Organization and Tenant"]
        LIC["17 Subscription and Licensing"]
        AUD["16 Audit and Reporting"]
    end
    subgraph E["Endpoint base"]
        AGT["5 Agent Management"]
        DEV["4 Device Management"]
        POL["6 Policy Management"]
        MON["11 Device Monitoring"]
    end
    subgraph C["Control and protection"]
        SEC["7 Endpoint Security"]
        WEB["8 Web Filtering"]
        APP["9 Application Control"]
        SWD["10 Software Deployment"]
        RMT["12 Remote Administration"]
        CMP["13 Compliance"]
    end
    subgraph O["Orchestration"]
        AUT["14 Automation"]
        NOT["15 Notifications"]
    end
    subgraph X["Platform extension"]
        MDM["18 Mobile Device Management"]
        IOT["19 IoT and Edge"]
    end
    F --> E
    E --> C
    C --> O
    E --> X
```

## 3. Capability catalog

### 3.1 Core Platform (CORE)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| CORE-01 | Administration console | One web interface for all administrative work. | Replaces several consoles and spreadsheets. | SH-02 to SH-08 | — | P0 | MVP |
| CORE-02 | Device task delivery | Queue, deliver, retry, expire, and report the outcome of every instruction sent to a device. | Administrators know what really happened, not only what was requested. | SH-04, SH-05 | — | P0 | MVP |
| CORE-03 | Public API | Documented access to inventory, compliance, audit, and task status. | Enables automation and avoids lock-in (PP-10). | SH-03, SH-04 | IAM-02, IAM-05 | P1 | MVP |
| CORE-04 | Search and saved views | Find devices, users, policies, and events by attribute. | Shortens routine investigation. | SH-04, SH-05, SH-08 | — | P1 | MVP |
| CORE-05 | Localization | Console, agent messages, and guides in the launch languages. | Entry condition for local schools and public buyers (USP-06). | All | — | P1 | MVP |
| CORE-06 | Customer data export | Export the organization's data in documented formats. | Exit assurance; supports PP-01. | SH-02, SH-03 | IAM-02 | P1 | MVP |
| CORE-07 | Platform operations view | Health, capacity, and release state of the service without exposing customer content. | Keeps service levels without breaching tenant trust. | SH-01 | — | P0 | MVP |
| CORE-08 | Self-hosted lifecycle | Supported install, upgrade, backup, and restore procedures for a customer-run instance. | Makes self-hosting a product, not a consulting project. | SH-03 | — | P1 | MVP |
| CORE-09 | Webhooks and connectors | Send events to ITSM, SIEM, and chat systems. | Fits ClassGuard into existing processes. | SH-03, SH-05 | CORE-03 | P1 | R2 |
| CORE-10 | Key and secret management | Protect, rotate, revoke, and recover signing keys, Apple push certificates, integration secrets, and later recovery keys, with audited access. | Loss or theft of one key can affect every device. | SH-01, SH-03, SH-05 | — | P0 | MVP |
| CORE-11 | Protection of stored data and backups | Protect stored customer data and backups against unauthorized reading, and prove that backups can be restored. | Basis of customer trust in any deployment model. | SH-01, SH-02, SH-05 | CORE-10 | P0 | MVP |
| CORE-12 | Security advisories and incident process | Receive vulnerability reports, publish advisories, and inform affected customers. | Self-hosted customers must know when to patch; SaaS customers must know when they are affected. | SH-01, SH-02, SH-05 | — | P1 | MVP |

### 3.2 Identity and Access Management (IAM)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| IAM-01 | Administrator accounts with MFA | Authenticate administrators with a mandatory second factor for privileged roles. | An attacker who takes over the console controls the fleet; this is the first barrier. | SH-01 to SH-08 | — | P0 | MVP |
| IAM-02 | Predefined roles with scope | Limit what a role can do and on which sites, groups, or devices. | Safe delegation. | SH-03 | TEN-02 | P0 | MVP |
| IAM-03 | Single sign-on | Sign in through the customer's identity provider. | Common procurement requirement; central offboarding. | SH-03 | IAM-01 | P1 | MVP |
| IAM-04 | Step-up verification | Re-verify the administrator before a high-risk action. | Limits damage from a stolen session. | SH-03, SH-04, SH-05 | IAM-01 | P0 | MVP |
| IAM-05 | Service credentials | Scoped, expiring, revocable credentials for integrations. | Automation without shared passwords. | SH-03 | IAM-02, CORE-10 | P1 | MVP |
| IAM-06 | Controlled vendor support access | Customer-approved, time-limited, logged vendor access. | Trust in SaaS; needed for public-sector sales. | SH-01, SH-02, SH-03 | IAM-02, AUD-01 | P0 | MVP |
| IAM-07 | User and group provisioning | Synchronize users and groups from the identity provider. | Removes manual joiner/leaver work. | SH-03 | IAM-03 | P1 | R2 |
| IAM-08 | Custom roles | Compose roles from individual permissions. | Enterprise and university delegation. | SH-03 | IAM-02 | P1 | R2 |
| IAM-09 | Second-person approval | Require another authorized person for selected actions. | Separation of duties; limits insider risk (OQ-024). | SH-03, SH-05, SH-07 | IAM-04 | P0 | R2 |
| IAM-10 | Administrator recovery and emergency access | Restore access after the loss of an administrator or second factor, through a verified, audited process that no single person can misuse unnoticed. | Prevents permanent lock-out from the whole fleet. | SH-02, SH-03 | IAM-01, AUD-01 | P0 | MVP |
| IAM-11 | Classroom role | Let a teacher apply approved rules to assigned rooms only, without other administrator rights. | Teachers can work without waiting for IT. | SH-10 | IAM-02, WEB-02 | P0 | MVP-E |

### 3.3 Organization and Tenant Management (TEN)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| TEN-01 | Tenant lifecycle and isolation | Create, suspend, and close tenants, with no data crossing between them. | Precondition for any SaaS sale. | SH-01, SH-02 | — | P0 | MVP |
| TEN-02 | Organization structure | Model sites, departments, and rooms. | Mirrors how schools and multi-site firms work. | SH-03 | TEN-01 | P0 | MVP |
| TEN-03 | Device groups | Static and attribute-based groups for targeting. | Policies scale beyond individual devices. | SH-04 | TEN-02 | P0 | MVP |
| TEN-04 | Retention and privacy settings | Control how long each data type is kept and who may view it. | Supports legal duties; differs by ownership model. | SH-02, SH-03 | TEN-01 | P0 | MVP |
| TEN-05 | Tenant closure | Export, release devices, and delete data with evidence. | Clean exit; supports PP-01. | SH-02 | CORE-06, DEV-05 | P1 | MVP |
| TEN-06 | Partner delegation | Let an MSP or reseller manage several customers with separation. | Opens a channel for small customers (OQ-025). | SH-03 | TEN-01, IAM-08 | P2 | Later |
| TEN-07 | Personal-data requests | Find, export, correct, or delete data about one person, within legal retention limits. | Supports privacy duties without manual database work. | SH-02, SH-03 | CORE-06, TEN-04 | P1 | R2 |

### 3.4 Device Management (DEV)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| DEV-01 | Enrollment | Bring a device under management by code, link, or bulk installer. | Time to first value. | SH-04, SH-09 | AGT-01, AGT-02, TEN-02 | P0 | MVP |
| DEV-02 | Hardware and software inventory | Keep a current record of device attributes and installed software. | Replaces spreadsheets; feeds all other domains. | SH-04, SH-05, SH-06 | DEV-01 | P0 | MVP |
| DEV-03 | Ownership classification | Mark each device as corporate, BYOD, shared, or kiosk and restrict data and actions accordingly. | Core differentiator (USP-02); legal safety. | SH-03, SH-04, SH-09 | DEV-01, TEN-04 | P0 | MVP |
| DEV-04 | Device record and timeline | One page with owner, state, policies, alerts, and history. | Faster support and investigation. | SH-04, SH-05, SH-08 | DEV-02 | P0 | MVP |
| DEV-05 | Retirement and release | End management, remove policies and agent, keep a record. | Prevents orphaned agents and unused licenses. | SH-04 | DEV-01, CORE-02 | P0 | MVP |
| DEV-06 | Guided ownership transfer | Reassign a device to another user, unit, or ownership model with a data-cleanup check. | Prevents data leaking to the next user. | SH-04, SH-07 | DEV-03, DEV-05 | P1 | R2 |
| DEV-07 | Remote wipe | Erase a lost or retired organization-owned device. | Limits data loss. | SH-04, SH-05 | DEV-03, IAM-09, CORE-02 | P0 | R2 |
| DEV-08 | Server management profile | Treat servers as a class with maintenance windows, no user session, and stricter safeguards. | Extends one console to IT operations. | SH-04, SH-05 | DEV-02, POL-06 | P0 | R2 |
| DEV-09 | Zero-touch enrollment | Enroll new devices automatically at first start, using platform-owner programs. | Removes hands-on preparation. | SH-04 | DEV-01, MDM-01 | P1 | R2 |
| DEV-10 | Unmanaged device discovery | Find devices that should be enrolled but are not. | Closes blind spots. | SH-04, SH-05 | DEV-02 | P2 | R2 |
| DEV-11 | Shared session cleanup | Return a shared or kiosk device to a clean state between users. | Privacy between students; ready classrooms. | SH-04, SH-09 | DEV-03, POL-01 | P1 | R2 |
| DEV-12 | Consent and notice record | Store which notice a user saw, which version, and when they agreed or declined. | Proof for BYOD enrollment; must exist before BYOD is offered. | SH-03, SH-06, SH-09 | DEV-03, AUD-01 | P1 | MVP |
| DEV-13 | Import and migration | Import devices and groups from files or common tools, and run beside an existing product during a transition. | Removes a main barrier to switching. | SH-03, SH-04 | DEV-01, DEV-02 | P1 | R2 |

### 3.5 Agent Management (AGT)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| AGT-01 | Signed agent packages | Install a verifiable agent on Windows, Linux, and macOS. | Trust; avoids operating-system warnings. | SH-04, SH-09 | CORE-10 | P0 | MVP |
| AGT-02 | Device identity and protected communication | Give each device its own revocable identity and encrypted connection. | Prevents fake devices and forged instructions. | SH-01, SH-05 | — | P0 | MVP |
| AGT-03 | Controlled agent updates | Update agents in stages, with halt and recovery. | A faulty agent update can disable a whole fleet. | SH-01, SH-04 | AGT-01, CORE-02 | P0 | MVP |
| AGT-04 | Offline operation | Keep enforcing the last valid policy and reconcile later. | Classrooms and branches with weak connectivity. | SH-04, SH-09 | AGT-02, POL-01 | P0 | MVP |
| AGT-05 | Tamper resistance | Detect and resist interference by standard users. | Policies stay in force on shared devices. | SH-05 | AGT-02 | P0 | MVP |
| AGT-06 | Agent transparency view | Show the device user what is managed and collected. | BYOD acceptance; supports PP-08. | SH-09 | DEV-03 | P0 | MVP |
| AGT-07 | Agent health and diagnostics | Report version, errors, and resource use. | Lower support cost. | SH-01, SH-04 | AGT-02 | P1 | MVP |
| AGT-08 | Version compatibility | Define which agent and server versions work together, and warn before support ends. | Avoids losing contact with devices after an upgrade. | SH-01, SH-04 | AGT-03 | P1 | MVP |

### 3.6 Policy Management (POL)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| POL-01 | Policy authoring and templates | Create policies from ready-made baselines. | A small team can start safely. | SH-04, SH-05 | TEN-02 | P0 | MVP |
| POL-02 | Targeting | Assign policies by site, group, OS, and ownership model. | Right control on the right device. | SH-04, SH-05 | POL-01, TEN-03, DEV-03 | P0 | MVP |
| POL-03 | Delivery and enforcement evidence | Show pending, applied, failed, and not supported per device. | No false success. | SH-04, SH-05, SH-06 | POL-02, CORE-02 | P0 | MVP |
| POL-04 | Effective policy and conflicts | Explain which setting wins on a device and why. | Prevents hours of troubleshooting. | SH-04, SH-05 | POL-02 | P0 | MVP |
| POL-05 | Versioning and rollback | Keep history and return to an earlier version. | Fast recovery from mistakes. | SH-04, SH-06 | POL-01, AUD-01 | P0 | MVP |
| POL-06 | Staged rollout and maintenance windows | Release changes in rings with stop conditions. | Protects production. | SH-04 | POL-03, POL-05 | P0 | R2 |
| POL-07 | Impact preview | Show affected devices and conflicts before publishing. | Safer change at scale. | SH-04, SH-05 | POL-04 | P1 | R2 |
| POL-08 | Exceptions with expiry | Grant scoped, time-limited exceptions with an owner and reason. | Replaces untracked spreadsheets. | SH-05, SH-07 | POL-02, AUD-01 | P1 | R2 |

### 3.7 Endpoint Security (SEC)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| SEC-01 | Security posture visibility | Report encryption, firewall, screen lock, update, and antivirus state. | Answers "are we protected?" with data. | SH-02, SH-05, SH-06 | DEV-02 | P0 | MVP |
| SEC-02 | Baseline enforcement (Windows and Linux) | Apply core settings where the OS and ownership model allow. | Turns visibility into control. | SH-05 | POL-02, SEC-01 | P0 | MVP |
| SEC-03 | Missing-update visibility | List devices with missing OS updates or an unsupported OS version. | Shows patch risk before patching is offered. | SH-04, SH-05 | DEV-02 | P0 | MVP |
| SEC-04 | OS patch management | Approve, schedule, and verify OS updates. | Table stakes among UEM competitors. | SH-04, SH-05 | SEC-03, POL-06 | P0 | R2 |
| SEC-05 | Encryption with recovery-key custody | Enable encryption and hold recovery keys under audited access. | Lost-laptop protection without lock-outs. | SH-04, SH-05 | SEC-02, IAM-04, AUD-01, CORE-10 | P0 | R2 |
| SEC-06 | Removable-device control | Restrict USB storage and similar devices. | Reduces data loss and malware entry. | SH-05 | POL-02 | P1 | R2 |
| SEC-07 | Vulnerability exposure | Match installed software to known vulnerabilities. | Prioritizes remediation. | SH-05 | DEV-02, SEC-03 | P1 | R2 |
| SEC-08 | Local administrator control | Limit and rotate local administrator access. | Closes the simplest policy bypass. | SH-04, SH-05 | SEC-02, AUD-01 | P1 | R2 |
| SEC-09 | Security-tool integration | Show the status of third-party antivirus or EDR and act on it. | Coordinates tools instead of replacing them (OQ-007). | SH-05 | CORE-09, SEC-01 | P1 | R2 |
| SEC-10 | Native EDR and network isolation | Detect and contain attacks directly. | High value, but a separate product discipline. | SH-05 | SEC-09 | P2 | Later |
| SEC-11 | Baseline enforcement (macOS) | Apply core settings on Macs through Apple's management framework. Conditional on OQ-006 and FC-1; otherwise macOS is visibility only. | Same control for mixed fleets. | SH-05 | POL-02, SEC-01, MDM-01 | P1 | MVP |

### 3.8 Web Filtering (WEB)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| WEB-01 | Domain allow and block lists (Windows) | Restrict browsing by domain, including allow-only mode, and keep working offline. | Main purchase trigger for computer classrooms. | SH-04, SH-05 | POL-02, AGT-04, AGT-05 | P0 | MVP-E |
| WEB-02 | Rules by room and time | Apply rules to a room for a lesson or schedule. | Fits teaching practice. | SH-04, SH-10 | WEB-01, TEN-02 | P0 | MVP-E |
| WEB-03 | Domain lists on Linux | Extend the same policy to Linux desktops. | One rule set for mixed fleets. | SH-04, SH-05 | WEB-01 | P0 | R2 |
| WEB-04 | Category filtering | Block by content category instead of lists. | Less manual maintenance. Needs a data supplier. | SH-05 | WEB-01 | P1 | R2 |
| WEB-05 | Temporary access | Time-limited opening of a site by an authorized teacher or manager. | Avoids permanent holes. | SH-04, SH-07, SH-10 | WEB-02, POL-08 | P1 | R2 |
| WEB-06 | Minimized web reporting | Show blocked events and totals, not full browsing history by default. | Evidence without surveillance (PP-02). | SH-05, SH-06 | WEB-01, TEN-04 | P1 | R2 |
| WEB-07 | Domain lists on macOS | Extend the same policy to Macs through Apple's filter options. | One rule set for mixed fleets. | SH-04, SH-05 | WEB-01, MDM-01 | P1 | R2 |

### 3.9 Application Control (APP)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| APP-01 | Unwanted-software detection | Flag prohibited or unapproved software from inventory. | Immediate value with no risk of blocking work. | SH-04, SH-05 | DEV-02 | P1 | MVP |
| APP-02 | Application blocking (Windows) | Prevent listed applications from running. | Classrooms, kiosks, and security policy. | SH-05 | POL-02, AGT-05 | P0 | R2 |
| APP-03 | Allow-only mode | Permit only approved applications, with an observe-first stage. | Strong control for kiosks and sensitive roles. | SH-05 | APP-02, POL-07 | P1 | R2 |
| APP-04 | Application blocking (macOS and Linux) | Extend blocking within platform limits. | Mixed-fleet consistency. | SH-05 | APP-02, MDM-01 | P2 | R2 |
| APP-05 | Application request and approval | Let users ask for blocked or new software. | Fewer tickets and less shadow IT. | SH-07, SH-09 | APP-02, POL-08 | P2 | R2 |

### 3.10 Software Deployment (SWD)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| SWD-01 | Package repository | Store verified packages with version and integrity data. | Trusted source for all installs. | SH-04 | IAM-02, AUD-01 | P0 | R2 |
| SWD-02 | Install, update, and remove | Deliver software silently and report the result. | Largest time saving for IT teams. | SH-04 | SWD-01, CORE-02, POL-06 | P0 | R2 |
| SWD-03 | Third-party application updates | Keep common applications current. | Reduces exposure; standard in competing products. | SH-04, SH-05 | SWD-02, SEC-07 | P1 | R2 |
| SWD-04 | Self-service catalog | Let users install approved software. | Fewer tickets. | SH-09 | SWD-02 | P1 | R2 |
| SWD-05 | Local distribution | Share downloads inside a site. | Saves bandwidth in schools and branches. | SH-04 | SWD-02 | P2 | R2 |
| SWD-06 | OS imaging | Install a complete operating system. | Useful for labs, but a separate discipline. | SH-04 | SWD-02 | P2 | Later |

### 3.11 Device Monitoring (MON)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| MON-01 | Connection state and staleness | Show online, offline, and out-of-date devices honestly. | All other data is only as good as its age (PP-07). | SH-04, SH-08 | AGT-02 | P0 | MVP |
| MON-02 | Basic health | Track disk space, memory, uptime, and battery where available. | Prevents common support cases. | SH-04 | DEV-02 | P1 | MVP |
| MON-03 | Alert rules | Raise alerts on defined conditions with suggested next steps. | Moves IT from reacting to preventing. | SH-04, SH-05 | MON-01, NOT-01 | P0 | MVP |
| MON-04 | Fleet dashboard | Summarize coverage, posture, and open issues. | One screen for a daily check. | SH-02, SH-04, SH-08 | MON-01, SEC-01 | P0 | MVP |
| MON-05 | Service and process monitoring | Watch critical services, mainly on servers. | Makes server support credible. | SH-04 | DEV-08, MON-03 | P1 | R2 |
| MON-06 | Experience analytics | Score performance and stability trends. | Supports hardware planning. | SH-02, SH-04 | MON-02 | P2 | Later |

### 3.12 Remote Administration (RMT)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| RMT-01 | Audited script execution | Run a script on selected devices and collect results. | Covers needs that have no dedicated feature yet. | SH-04 | CORE-02, IAM-02, IAM-04, AUD-01, AUT-02, DEV-03 | P0 | MVP |
| RMT-02 | Basic device actions | Restart, lock, synchronize, or send a message. | Everyday support. | SH-04 | CORE-02, IAM-02 | P0 | MVP |
| RMT-03 | Script library with review | Keep versioned, approved scripts. | Reuse with less risk. | SH-04, SH-05 | RMT-01, IAM-09 | P1 | R2 |
| RMT-04 | Remote desktop | View or control a screen, with user consent rules by ownership model. | Avoids travel; expected by buyers (OQ-014). | SH-04, SH-09 | DEV-03, IAM-04, AUD-01 | P0 | R2 |
| RMT-05 | Remote terminal and file transfer | Interactive troubleshooting and file exchange. | Needed for servers and Linux. | SH-04 | RMT-01, IAM-09 | P1 | R2 |
| RMT-06 | Session evidence | Record who connected, when, why, and what was done. | Accountability for sensitive access. | SH-05, SH-06 | RMT-04, TEN-04 | P0 | R2 |

**Conditions for script execution before second-person approval exists.** RMT-01 is planned for the MVP, while IAM-09 is planned for Release 2. Until IAM-09 is available, RMT-01 must not be described as ready for fleet-wide production use. The following requirements are minimum interim controls. `PROPOSED`

1. The function is off for every tenant until an authorized administrator turns it on.
2. It needs its own permission, limited to assigned sites or groups, and step-up verification (IAM-04).
3. A fixed upper limit applies to the number of devices per run **and** per administrator within a period. Splitting a run must not bypass it. The values are `OPEN` (OQ-024).
4. Administrators cannot raise the limit themselves.
5. The run records who, why, the script content, the targets, and each result (AUD-01).
6. A running action can be stopped. Other administrators are notified when a run starts.
7. It is never available on BYOD devices or to service credentials (IAM-05). Scheduled tasks (AUT-01) count toward the same limits.

These controls limit damage; they do not prevent misuse by a fully authenticated account. If the Product Owner requires fleet-wide scripts in the first release, a minimal form of IAM-09 must move forward with them (OQ-024).

### 3.13 Compliance Management (CMP)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| CMP-01 | Compliance rules and state | Evaluate devices against rules and give reasons. | Shows which devices need work. | SH-05, SH-06 | SEC-01, POL-03 | P0 | MVP |
| CMP-02 | Evidence export | Export state, policy history, and dates for a chosen scope. | Shortens audits and customer questionnaires. | SH-05, SH-06 | CMP-01, AUD-01 | P0 | MVP |
| CMP-03 | Guided and automatic remediation | Correct selected deviations. | Closes the loop. | SH-04, SH-05 | CMP-01, AUT-03 | P1 | R2 |
| CMP-04 | Framework mapping | Relate rules to recognized control sets. | Speaks the auditor's language. | SH-05, SH-06 | CMP-02 | P2 | R2 |
| CMP-05 | Compliance signal sharing | Give device state to an identity provider for access decisions. | Links device health to access. | SH-05 | CMP-01, CORE-09 | P2 | R2 |

### 3.14 Automation (AUT)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| AUT-01 | Scheduled tasks | Run approved actions at a set time. | Removes repetitive work. | SH-04 | RMT-01 | P1 | MVP |
| AUT-02 | Bulk-action limits | Preview scope, cap the number of devices, and stop a running action. | Contains mistakes and account misuse. | SH-03, SH-04, SH-05 | CORE-02, IAM-02 | P0 | MVP |
| AUT-03 | Event-triggered actions | Run an approved action when a condition occurs. | Faster correction. | SH-04, SH-05 | MON-03, AUT-02 | P1 | R2 |
| AUT-04 | Joiner and leaver workflows | Start device tasks when a user joins or leaves. | Reliable onboarding and offboarding. | SH-03, SH-04 | IAM-07, SWD-02, DEV-06 | P1 | R2 |
| AUT-05 | Visual workflow builder | Compose multi-step workflows without code. | Wider adoption by small teams. | SH-04 | AUT-03 | P2 | Later |

### 3.15 Notifications (NOT)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| NOT-01 | Console and email notifications | Deliver alerts and administrative notices. | Problems are seen without watching the console. | SH-02 to SH-05 | CORE-01 | P0 | MVP |
| NOT-02 | End-user notices | Tell users about restarts, policy changes, and remote access. | Fewer surprises; transparency. | SH-09 | AGT-06 | P1 | MVP |
| NOT-03 | Routing and digests | Group, silence, escalate, and summarize. | Prevents alert fatigue. | SH-04, SH-05 | NOT-01, MON-03 | P1 | R2 |
| NOT-04 | Chat channels | Deliver to messaging tools used in launch regions. | Reaches small teams where they work. | SH-04 | NOT-01, CORE-09 | P2 | R2 |

### 3.16 Audit and Reporting (AUD)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| AUD-01 | Protected audit log | Record every administrative, vendor, and high-risk action so that later alteration is detectable. | Foundation of accountability. | SH-02, SH-05, SH-06 | IAM-01 | P0 | MVP |
| AUD-02 | Standard reports | Inventory, posture, compliance, and activity reports with export. | Immediate answers for owners and auditors. | SH-02, SH-06, SH-07 | DEV-02, CMP-01 | P0 | MVP |
| AUD-03 | Scheduled owner briefing | Periodic plain-language summary. | Shows value at renewal. | SH-02 | AUD-02, NOT-01 | P1 | R2 |
| AUD-04 | Log forwarding | Send audit and security events to a SIEM. | Enterprise and public-sector requirement. | SH-05 | AUD-01, CORE-09 | P1 | R2 |
| AUD-05 | Custom reports | Build reports from selected fields. | Reduces one-off requests. | SH-04, SH-06 | AUD-02 | P2 | R2 |

### 3.17 Subscription and Licensing (LIC)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| LIC-01 | Plans and entitlements | Control which features and limits a customer has. | Enables editions without separate products. | SH-01, SH-02 | TEN-01 | P0 | MVP |
| LIC-02 | Usage metering | Count licensed devices by transparent rules. | Predictable bills (OQ-012). | SH-01, SH-02 | LIC-01, DEV-01 | P0 | MVP |
| LIC-03 | Trial | Time-limited evaluation with a clear end state. | Main entry path for small buyers. | SH-02 | LIC-01 | P1 | MVP |
| LIC-04 | Self-hosted and offline licensing | Activate and renew without a permanent connection. | Required for restricted networks (OQ-016). | SH-03 | LIC-01, CORE-08 | P1 | MVP |
| LIC-05 | Self-service billing | Purchase, pay, and renew online. | Lowers sales cost; manual invoicing is enough at first. | SH-02 | LIC-02 | P1 | R2 |
| LIC-06 | Partner billing | Consolidated billing for resellers. | Supports the channel. | SH-01 | LIC-05, TEN-06 | P2 | Later |

License state must never switch off security enforcement or block the export of customer data. `PROPOSED`

### 3.18 Mobile Device Management (MDM)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| MDM-01 | Apple management channel (macOS first) | Manage Macs through Apple's device-management framework. | Needed for credible macOS control; reused for iPhone and iPad. Conditional on OQ-006 and FC-1. | SH-04 | DEV-01, AGT-02, CORE-10 | P1 | MVP |
| MDM-02 | Android enrollment | Enroll work-profile and fully managed devices. | Opens mobile and BYOD phones. | SH-04, SH-09 | DEV-03 | P0 | R3 |
| MDM-03 | Android policy and apps | Apply restrictions and distribute work apps. | Daily mobile administration. | SH-04, SH-05 | MDM-02, POL-02 | P0 | R3 |
| MDM-04 | iOS/iPadOS enrollment | Enroll personal and organization-owned devices. | Completes mobile coverage. | SH-04, SH-09 | MDM-01, DEV-03 | P0 | R3 |
| MDM-05 | iOS/iPadOS policy and apps | Apply configuration and distribute work apps. | Daily mobile administration. | SH-04, SH-05 | MDM-04, POL-02 | P0 | R3 |
| MDM-06 | Selective removal | Remove work data only from a personal device. | BYOD trust. | SH-04, SH-09 | MDM-02, MDM-04 | P0 | R3 |
| MDM-07 | Lost-device actions | Locate, lock, or erase within ownership limits. | Loss response. | SH-04, SH-05 | MDM-02, MDM-04, DEV-07 | P1 | R3 |
| MDM-08 | Mobile kiosk and shared tablets | Lock devices to selected apps or shared sessions. | Education, retail, field work. | SH-04 | MDM-03, MDM-05 | P1 | R3 |

MDM-01 is listed in this domain because it is a mobile-management technology, but it is needed for macOS enforcement. Whether it is part of the MVP is `OPEN` (OQ-006). It is therefore not rated P0, and no Windows or Linux capability in the MVP depends on it.

**Dependency rule for Release 3.** MDM-04 (P0, R3) needs MDM-01 (P1). If MDM-01 is left out of the MVP, it becomes a condition for starting MDM-04 and must be delivered first. The priorities stay as they are. `PROPOSED`

Three Release 2 capabilities also serve Macs: SEC-05, DEV-09, and APP-04. For these, the Apple channel is a condition for the macOS part only. Their Windows and Linux parts do not wait for it. `PROPOSED`

### 3.19 IoT and Edge Management (IOT)

| ID | Capability | Purpose | Business value | Users | Depends on | Priority | Release |
|---|---|---|---|---|---|---|---|
| IOT-01 | IoT device registry | Record devices that cannot run a full agent. | Visibility first, low risk. | SH-04 | DEV-02, TEN-02 | P0 | R4 |
| IOT-02 | Gateway management | Manage Linux-based gateways as edge nodes. | Natural extension of server support. | SH-04 | DEV-08, IOT-01 | P0 | R4 |
| IOT-03 | Device credentials | Issue, rotate, and revoke device identities. | Main security weakness in IoT fleets. | SH-05 | IOT-01, AGT-02 | P0 | R4 |
| IOT-04 | Telemetry and alerts | Collect selected readings and raise alerts. | Operational insight. | SH-04 | IOT-02, MON-03 | P1 | R4 |
| IOT-05 | Firmware updates | Deliver verified firmware with staged rollout. | Security of long-lived devices. | SH-04, SH-05 | IOT-03, POL-06 | P1 | R4 |
| IOT-06 | Industrial integrations | Work with industrial equipment. | Only with a proven business case (OQ-029). | SH-04 | IOT-04 | P2 | Later |

## 4. Summary by release

| Release | P0 | P1 | P2 | Total |
|---|---|---|---|---|
| MVP | 46 | 20 | 0 | 66 |
| MVP-E | 3 | 0 | 0 | 3 |
| R2 | 12 | 31 | 8 | 51 |
| R3 | 5 | 2 | 0 | 7 |
| R4 | 3 | 2 | 0 | 5 |
| Later | 0 | 0 | 7 | 7 |
| **All** | 69 | 55 | 15 | **139** |

The counts show breadth, not effort. No effort estimate exists in Phase 01. The team is one developer (AD-10); the budget (OQ-018) and timeline (OQ-033) are unknown.

**Release and first step are different.** The release column shows the long-term plan and was not changed for the solo-developer review. The recommended order inside the MVP is in the scope document §3.7. `PROPOSED`

The MVP count includes gaps found by the Phase 01 audit (CORE-10 to CORE-12, IAM-10, AGT-08, DEV-12) and the macOS split (SEC-11). These items were missing, not newly requested. The final MVP scope remains a Product Owner decision.

## 5. Expected platform differences at MVP

The same capability will not behave identically on every OS (PP-11). This table sets expectations and lists what Phase 02 must confirm by feasibility tests. `ASSUMPTION` unless a source is given.

| Area | Windows | macOS | Linux |
|---|---|---|---|
| Management route | Agent and/or the built-in Windows management client, which can talk to third-party servers. `VERIFIED: S42` | Agent alone is expected to be insufficient for enforced settings; Apple's management channel is needed. | Agent; there is no common management framework across distributions. |
| Edition limits | Pro, Enterprise, and Education editions are supported. `VERIFIED: S42, S51` **Windows Home: NOT VERIFIED.** Both pages omit it, but Intune lists Windows 11 Home as supported. `VERIFIED: S02` | Depth depends on the enrollment method. | Depends on distribution, desktop, and package system. |
| Enrollment rights | Standard users and the built-in administrator account cannot enroll through the built-in client; an administrator account is needed. `VERIFIED: S47` | Depends on the enrollment method; to be tested. | Installing an agent is expected to need administrator rights. |
| Coexistence | Only one management server per device through the built-in client. `VERIFIED: S42` A device already in Intune cannot also use that route for ClassGuard. | Assume one management server per device. | No platform restriction expected. |
| External dependency | None identified for agent-based functions. | Apple's push service must be reachable by server and devices; its certificate is renewed yearly. `VERIFIED: S34` | Package sources reachable or mirrored. |
| Posture visibility | High | High | Medium; varies by distribution |
| Settings enforcement | High on supported editions | High with the management channel, low without | Medium |
| Web filtering | Planned first (WEB-01) | Possible through Apple's filter plug-ins; Apple states Macs do not need supervision for them. `VERIFIED: S37` Approval flow must be tested. | Feasible; browser and distribution variety raises test effort |

## 6. Dependency observations

1. **Five capabilities carry most of the product:** device identity (AGT-02), task delivery (CORE-02), scoped roles (IAM-02), ownership classification (DEV-03), and the audit log (AUD-01). Weakness in any of them spreads to every domain. `PROPOSED` first focus for Phase 02.
2. **Safeguards must precede power.** Bulk-action limits (AUT-02) and step-up verification (IAM-04) are prerequisites of script execution, not later improvements. `PROPOSED`
3. **Patching and software deployment wait for staged rollout** (POL-06). Shipping them without rings would conflict with PP-06. `PROPOSED`
4. **The Apple channel is critical for macOS enforcement only** (SEC-11). It needs a certificate that Apple grants on request. `VERIFIED: S35` The application should start early. Windows and Linux do not depend on it. `PROPOSED`
5. **Server management is not "desktop plus."** It needs maintenance windows and stricter approval first. `PROPOSED`

## 7. Open items

| ID | Effect on this map |
|---|---|
| OQ-002, OQ-008 | Decide whether MVP-E is built. |
| OQ-005 | Decides the OS versions and distributions behind every row. |
| OQ-006 | Decides macOS depth at MVP (MDM-01, SEC-11). |
| OQ-007 | Sets the limit of the SEC domain. |
| OQ-012 | Defines LIC-02 counting rules. |
| OQ-014 | Decides whether RMT-04 is built, licensed, or integrated. |
| OQ-024 | Sets the script limits and decides whether a minimal IAM-09 moves to the MVP. |
| OQ-028 | Decides whether IAM-03 stays in the MVP. |
| OQ-031 | Decides whether parts of SWD-01 and SWD-02 move to the MVP. Until then they stay in R2. |
| OQ-032 | Confirms the ownership models behind DEV-03. |
| OQ-034 | Decides whether a part of SEC-04 moves to the MVP. Until then it stays in R2. |

## 8. Approval

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve the capability catalog as the Phase 02 requirement structure. | Approve the structure and IDs; IDs become the trace root for the SRS. | Pending | — |
| Approve priorities and release assignments. | Do not approve MVP assignments until OQ-018, OQ-031, OQ-033, and OQ-034 are decided. | Pending | — |
