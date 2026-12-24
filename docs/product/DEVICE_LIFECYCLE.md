# ClassGuard — Device Lifecycle

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `PRODUCT_VISION.md` (AD-05), `STAKEHOLDER_ANALYSIS.md`, `PRODUCT_CAPABILITY_MAP.md` |
| Boundary | Business-level lifecycle. State machines, protocols, and data models are `DEFERRED` to later phases. |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. The eleven stages come from the structure requested in the Phase 01 brief and are `PROPOSED`. The four ownership models are `PROPOSED` until confirmed (AD-05, OQ-032). All rules below are `PROPOSED` unless marked otherwise. Facts are `VERIFIED: Sxx`.

## 1. Lifecycle overview

```mermaid
stateDiagram-v2
    [*] --> Discovered
    [*] --> Enrolling: direct enrollment
    Discovered --> Enrolling: approved for management
    Discovered --> Ignored: excluded with a reason
    Enrolling --> Authenticated: token and device verified
    Enrolling --> Rejected: invalid, expired, or no consent
    Authenticated --> Registered: ownership and unit assigned
    Registered --> Configured: baseline applied
    Configured --> Active: policies confirmed
    Active --> Maintenance: planned change
    Maintenance --> Active
    Active --> Stale: no contact within limit
    Stale --> Active: contact restored
    Active --> Suspended: lost, stolen, or under investigation
    Stale --> Suspended
    Suspended --> Active: recovered
    Active --> Transferring: new user, unit, or ownership
    Transferring --> Registered: cleanup verified
    Active --> Retiring: end of management
    Stale --> Retiring
    Suspended --> Retiring
    Retiring --> Removed: removal confirmed
    Retiring --> RemovalUnconfirmed: device not reachable
    RemovalUnconfirmed --> Removed: confirmed or accepted by an authorized role
    Removed --> [*]
```

Two states exist to keep the record honest: **Stale** (the last known state may no longer be true) and **Removal unconfirmed** (removal was requested but not proven).

## 2. The eleven stages

| # | Stage | Goal | Entry | Exit | Main roles | Capabilities | First release |
|---|---|---|---|---|---|---|---|
| 1 | Discovery | Know which devices should be managed. | Asset list, import, or detection. | Approved or excluded. | SH-04 | DEV-10, DEV-13 | Manual list at MVP; import and detection in R2 |
| 2 | Enrollment | Start management through an approved route. | Valid invitation, code, or installer. | Agent or management profile installed. | SH-04, SH-09 | DEV-01, AGT-01, DEV-12, MDM-01 (macOS, conditional) | MVP |
| 3 | Authentication | Prove that the device and the enrolling person are entitled. | Enrollment request. | Unique device identity issued, or rejection logged. | SH-04, SH-09 | AGT-02, IAM-01 | MVP |
| 4 | Registration | Create the record and fix the ownership model. | Verified identity. | Owner, unit, and ownership recorded. | SH-04 | DEV-02, DEV-03 | MVP |
| 5 | Configuration | Bring the device to its baseline. | Registered. | Baseline applied, or failures listed. | SH-04, SH-05 | POL-01, SEC-02, SEC-11 (macOS) | MVP |
| 6 | Policy assignment | Apply the correct policies by group and ownership. | Baseline in place. | Every policy shows applied, failed, or not supported. | SH-04, SH-05 | POL-02 to POL-04 | MVP |
| 7 | Monitoring | Keep state, posture, and alerts current. | Active. | Continuous. | SH-04, SH-05, SH-08 | MON-01 to MON-04, CMP-01 | MVP |
| 8 | Maintenance | Change the device safely. | Planned change or alert. | Change verified or reverted. | SH-04 | RMT-01, POL-06, SEC-04, SWD-02 | Scripts at MVP; patching and software in R2 |
| 9 | Ownership transfer | Move the device without exposing earlier data. | Change request. | Cleanup verified; new assignment active. | SH-04, SH-07 | DEV-06 | Retire and re-enroll at MVP; guided in R2 |
| 10 | Decommissioning | Plan the end of management. | Device retired, sold, lost, or user leaves. | Approved removal method. | SH-04, SH-02 | DEV-05 | MVP |
| 11 | Secure removal | Remove organization data and control, and prove it. | Approved decommissioning. | Evidence recorded; license released. | SH-04, SH-05, SH-06 | DEV-05, DEV-07, MDM-06 | Agent and policy removal at MVP; wipe in R2; selective mobile removal in R3 |

## 3. Rules that apply to every device

1. **Ownership is set before policy.** A device with unknown ownership receives the most restrictive data-collection profile until it is classified.
2. **Enrollment credentials are limited** by time, number of uses, and target unit. A leaked classroom code must not allow unlimited enrollment.
3. **A re-enrolled device is recognized** and linked to its earlier record, so history and license counts stay correct.
4. **Ownership never changes silently.** Moving from BYOD to corporate, or the reverse, requires removal and a new enrollment, because the person's rights change.
5. **Offline is not failure.** The last valid policy stays in force for a defined period (OQ-011), and the console shows the age of the data.
6. **"Requested" and "confirmed" are different.** The console never reports a wipe or removal as complete without confirmation from the device.
7. **The audit record outlives the device record** for the retention period set by the organization (OQ-027).
8. **License expiry does not remove protection** or block data export.

## 4. Ownership models

### 4.1 Definitions

| Model | Definition | Device owner | Typical user | Default stance |
|---|---|---|---|---|
| Corporate-owned | Bought or leased by the organization and assigned to a person or role. | Organization | One named user | Full management, with disclosed monitoring |
| BYOD | Personal device used for work. | Individual | The owner | Minimum management; personal data out of reach |
| Shared | Organization device used by many people in turn. | Organization | Students, shift workers | Full device management; minimal data about each user |
| Kiosk | Organization device with one fixed purpose. | Organization | Public or anonymous | Locked down; no user profile |

### 4.2 Lifecycle by ownership model

| Stage | Corporate-owned | BYOD | Shared | Kiosk |
|---|---|---|---|---|
| 1. Discovery | Purchase list, import, later detection. | Never detected or scanned. The user starts the process. | Room or lab list. | Site list. |
| 2. Enrollment | By IT, bulk installer, or later zero-touch. | By the user, after reading a plain-language summary and agreeing. | By IT, in bulk with a room code. | By IT, before installation on site. |
| 3. Authentication | Device identity plus an authorized enroller. | Device identity plus the user's own sign-in. | Device identity; the device is not tied to one person. | Device identity only. |
| 4. Registration | User, unit, and asset number. | User and minimum device facts. No serial-based asset tracking unless justified. | Room and unit; no permanent user. | Location, purpose, responsible contact. |
| 5. Configuration | Full baseline. | Only settings needed to protect work access. | Baseline plus standard-user sessions and cleanup. | Baseline plus single-purpose mode. |
| 6. Policy assignment | By unit, role, and OS. | Limited BYOD policy set; other policies cannot be assigned. | By room and schedule. | By site and purpose; change windows. |
| 7. Monitoring | Full posture, software inventory, health. | Compliance facts for work access only. | Device posture; session data minimized. | Availability, tampering, health. |
| 8. Maintenance | Scheduled; the user is informed. | User performs updates with guidance. No unattended remote control. | Between lessons or shifts. | In maintenance windows; unattended access allowed. |
| 9. Transfer | Cleanup, then reassign. | Not applicable: the person leaves the program instead. | Change of room or unit; sessions cleaned. | Change of site or purpose; reconfigure. |
| 10. Decommissioning | Return, resale, or disposal process. | Triggered by the user or by the end of work. | Retirement by room or batch. | Site closure or replacement. |
| 11. Secure removal | Full wipe allowed with safeguards. | Work data and management only. **Full wipe is never offered.** | Full wipe. | Full wipe. |

### 4.3 Data and action boundaries

This is the starting point for the published boundary matrix required by USP-02. It needs legal review in each launch jurisdiction (OQ-015).

| Data or action | Corporate | BYOD | Shared | Kiosk |
|---|---|---|---|---|
| Hardware and OS facts | Yes | Minimum needed for compliance | Yes | Yes |
| Full software inventory | Yes | No; only work-related checks | Yes | Yes |
| Personal files, messages, photos, keystrokes | **Never** | **Never** | **Never** | **Never** |
| Full browsing history | Off by default; needs a documented purpose | Never | Off by default | Off by default |
| Blocked-site events | Yes, disclosed | Never | Yes, by device rather than by person by default | Yes |
| Location | Off by default; lost-device use only | Never | Off by default | Registered site only |
| Script execution | Yes, with safeguards | No | Yes, with safeguards | Yes, with safeguards |
| Remote desktop | User is informed; consent by default | Only when the user starts it | User is informed when a session is active | Unattended allowed, logged |
| Lock | Yes | Work access only | Yes | Yes |
| Full wipe | Yes, with step-up or approval | **Never** | Yes, with step-up or approval | Yes, with step-up or approval |
| User can remove management | No | **Yes, at any time**; work access ends | No | No |

**Never** means the product does not offer the function. It is not a configurable option. This makes the privacy promise verifiable. `PROPOSED`

### 4.4 Feasibility caution for BYOD laptops

Phones offer platform features that separate work and personal areas. Desktop systems do not offer an equivalent that is consistent across Windows, macOS, and Linux. An agent with system-level rights on a personal laptop is technically powerful even when the product limits itself. `ASSUMPTION`

Two Windows limits also matter for personal laptops:

- **Windows Home: NOT VERIFIED.** Microsoft's management overview and policy reference list Pro, Enterprise, and Education, but not Home. `VERIFIED: S42, S51` Intune lists Windows 11 Home as supported. `VERIFIED: S02` FC-2 must test which functions work.
- **Enrollment rights.** Standard users and the built-in administrator account cannot enroll through the built-in client. `VERIFIED: S47` A person without administrator rights on the laptop may need help.

**Recommendation:** at MVP, offer BYOD on desktops as a reduced *compliance check* mode: no scripts, no remote desktop, no software inventory. Present full work/personal separation only with mobile support in Release 3. `PROPOSED` (OQ-009)

### 4.5 Differences by platform

Platforms do not offer the same management mechanisms. This table states what is known and what must be tested. `ASSUMPTION` unless a source is given.

| Stage | Windows, macOS, Linux computers | Servers (R2.3) | Android, iOS/iPadOS (R3) | IoT (R4) |
|---|---|---|---|---|
| Enrollment | Agent; built-in Windows client and Apple framework where used | Agent, installed by an administrator or by automation; no end user | Only through platform-owner programs. `VERIFIED: S34, S39` | `DEFERRED` |
| Identity | One device, usually one user | Machine only; linked to an owner team | Device, often with a separate work area | `DEFERRED` |
| Policy | Depth differs by OS; see capability map §5 | Stricter change control; no user-facing settings | Limited to what the platform allows | `DEFERRED` |
| Monitoring | Posture and health | Service availability is most important | Compliance; limited technical detail | `DEFERRED` |
| Maintenance | Outside working hours | Agreed maintenance windows; restart needs approval | OS updates controlled by the platform | `DEFERRED` |
| Transfer | Cleanup, then reassign | Change of owner team or purpose; no user cleanup | Usually reset and enroll again | `DEFERRED` |
| Removal | Agent removal; full wipe depends on the OS. A competitor states that script-based actions on computers are not equivalent to a secure wipe. `VERIFIED: S25` | Wipe is exceptional and needs approval; data retention is checked first | Work data only on personal devices | `DEFERRED` |
| Isolated network | Windows and Linux agent functions expected to work; Apple channel not available | Same as Windows and Linux | Not available | `DEFERRED` |

### 4.6 Security response

Security response can start in any managed state. It is a path, not a twelfth stage. `PROPOSED`

| Step | What happens | Who | Capability | Available |
|---|---|---|---|---|
| 1. Detect | An alert, user report, or external tool signals a problem | SH-04, SH-05, SH-09 | MON-03; SEC-09 later | MVP; tool integration in R2 |
| 2. Assess | Review device record, ownership model, and recent actions | SH-05 | DEV-04, AUD-01 | MVP |
| 3. Contain | Mark as Suspended, lock, and revoke the device's access to ClassGuard | SH-04, SH-05 | RMT-02, AGT-02 | MVP |
| 4. Correct | Run an approved action or re-enroll | SH-04 | RMT-01 within its interim limits; SEC-04, SWD-02 later | Limited at MVP |
| 5. Erase, if required | Wipe organization-owned devices; remove only work data on personal devices | SH-05 with approval | DEV-07, IAM-09, MDM-06 | R2 and R3 |
| 6. Recover | Return to Active after a verified check, or retire | SH-04, SH-05 | CMP-01, DEV-05 | MVP |
| 7. Record | Keep the timeline and evidence | SH-05, SH-06 | AUD-01, CMP-02 | MVP |

**Limit at MVP:** ClassGuard can support a response, but it cannot isolate a device from the network (SEC-10, `DEFERRED`) or wipe it. Customers need another tool for that.

## 5. Key scenarios

### 5.1 BYOD enrollment and exit

```mermaid
sequenceDiagram
    actor U as Device owner
    actor A as IT Administrator
    participant C as ClassGuard
    participant D as Personal device
    A->>C: Create BYOD invitation
    C->>U: Send invitation
    C->>U: Show what is managed, collected, and never collected
    alt User agrees
        U->>C: Accept and sign in
        C->>D: Enroll with the BYOD profile only
        D-->>C: Report compliance facts
        C-->>U: Show status and transparency view
    else User declines
        C->>A: Record decline without device data
    end
    Note over U,D: Later, the user leaves or changes their mind
    U->>D: Remove management
    D->>D: Remove work data and policies
    D-->>C: Confirm removal
    C->>A: Work access ended
```

### 5.2 Exceptional cases

| Situation | Expected behavior |
|---|---|
| Device lost or stolen | Mark as suspended, lock, and revoke its access. Wipe when available and permitted (R2). If the device never reconnects, the state stays "unconfirmed." |
| Device offline beyond the limit | Mark as stale, exclude it from "compliant" totals, and alert. |
| Agent removed or damaged | Missing contact leads to an alert. Reinstall links to the existing record. |
| Hardware part replaced | Match on several attributes; ask an administrator when the result is uncertain. |
| Cloned disk image | Detect duplicate identities and require re-enrollment. Common in computer labs. |
| User leaves without returning the device | Suspend access, start the recovery process, and wipe if policy allows. |
| Organization closes its tenant | Release every device, export data, delete, and provide evidence (TEN-05). |
| Self-hosted server is lost | Devices keep the last policy; recovery comes from backup. Without a backup, devices must be re-enrolled. |
| Device already managed by another product | Detect it, explain the limits, and offer a coexistence or migration path (OQ-021). |

## 6. Lifecycle measures

| Stage | Measure |
|---|---|
| Enrollment | Success rate, time to complete, failure reasons |
| Policy | Share of policies confirmed, time to confirmation |
| Monitoring | Share of devices with current data, stale device count |
| Maintenance | Success rate, rollback rate |
| Removal | Share confirmed, age of unconfirmed removals, licenses released |

Targets are set in Phase 02. `OPEN`

## 7. Open items

| ID | Question |
|---|---|
| OQ-009 | Which ownership models are supported at MVP, and how deep is desktop BYOD? |
| OQ-010 | How are users of shared and kiosk devices represented? |
| OQ-011 | How long does the last policy stay valid offline, and what happens afterwards? |
| OQ-015 | Which consent, notice, and child-data rules apply? |
| OQ-027 | What are the default retention periods? |
| OQ-032 | Are the four ownership models approved? |

## 8. Approval

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve the lifecycle and common rules. | Approve as input to the SRS. | Pending | — |
| Approve the "Never" boundaries in §4.3. | Approve as product rules, not settings. | Pending | — |
| Approve the reduced BYOD mode for desktops at MVP. | Approve; revisit with mobile support. | Pending | — |
