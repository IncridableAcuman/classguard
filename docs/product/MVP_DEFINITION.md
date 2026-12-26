# ClassGuard — MVP Definition

| Field | Value |
|---|---|
| Document type | Scope baseline for implementation |
| Version | 1.1 |
| Date | 2026-12-24 |
| Status | **Scope `APPROVED`** by the Product Owner on 2026-12-24 (D-01, with D-21, D-26, D-27, and D-33). The scope is frozen; changes follow §12. |
| Requirements | `docs/requirements/SRS.md` |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. The scope in §1 to §6, §9, and §10 is `APPROVED`. §7 and §11 keep their own status. Limits and times are starting values. None was measured.

**Relation to the capability map.** `PRODUCT_CAPABILITY_MAP.md` places 66 capabilities in the MVP. This document contains the approved, smaller MVP: 30 must-have and 3 should-have capabilities. The other 33 move to Release 2. **This document decides what is in the MVP.** The release column of the map still shows the earlier plan.

## 1. Product boundaries

**The MVP in one sentence:** an administrator enrolls Windows and Linux computers, sees their real state, applies a few reversible settings, and can prove who did what.

| The MVP is | The MVP is not |
|---|---|
| A working UEM core for any type of organization | A classroom product |
| For corporate-owned desktops and laptops | For BYOD, kiosk rules, servers, mobile, or IoT |
| One deployable application with clear internal modules | A set of microservices |
| Able to run as SaaS or on a customer's server | A supported self-hosted or hybrid offer |
| Ready for a small, supervised pilot | Ready for general sale or production at scale |

The long-term scope in AD-01 to AD-04 is unchanged.

## 2. Capability classification

IDs refer to `PRODUCT_CAPABILITY_MAP.md`. "MF" numbers refer to the features in §3.

| Group | Capability | Class | IDs | Feature |
|---|---|---|---|---|
| A | Authentication | MVP MUST HAVE | IAM-01, IAM-04, IAM-10 | MF-01 |
| A | User management | MVP MUST HAVE | IAM-01, IAM-02 | MF-02 |
| A | RBAC (fixed roles) | MVP MUST HAVE | IAM-02 | MF-02 |
| A | Custom roles, branch and room scopes, delegated administration | MVP (D-185 to D-188, 2026-12-26) | IAM-07 | MF-02 |
| A | Single sign-on | RELEASE 2 | IAM-03 | — |
| A | Organization management (one level) | MVP MUST HAVE | TEN-02 | MF-03 |
| A | Multi-tenancy (isolation) | MVP MUST HAVE | TEN-01, TEN-04 | MF-03 |
| A | Administrator audit | MVP MUST HAVE | AUD-01 | MF-04 |
| B | Device enrollment | MVP MUST HAVE | DEV-01 | MF-05 |
| B | Device identity | MVP MUST HAVE | AGT-02 | MF-05 |
| B | Device inventory | MVP MUST HAVE | DEV-02 | MF-07 |
| B | Device status and heartbeat | MVP MUST HAVE | MON-01 | MF-06 |
| B | Device lifecycle (active, revoked, retired) | MVP MUST HAVE | DEV-03, DEV-05 | MF-08 |
| B | Device grouping (static) | MVP MUST HAVE | TEN-03 | MF-09 |
| C | Agent installation | MVP MUST HAVE | AGT-01 | MF-10 |
| C | Secure registration and device identification | MVP MUST HAVE | DEV-01, AGT-02 | MF-05 |
| C | Heartbeat reporting | MVP MUST HAVE | MON-01 | MF-06 |
| C | Basic inventory collection | MVP MUST HAVE | DEV-02 | MF-07 |
| C | Secure communication with backend | MVP MUST HAVE | AGT-02, CORE-02 | MF-05, MF-13 |
| C | Agent update | MVP MUST HAVE | AGT-03 | MF-11 |
| C | Local status view for the device user | MVP SHOULD HAVE | AGT-06 | MF-14 |
| D | Policy creation, assignment, versioning | MVP MUST HAVE | POL-01, POL-02, POL-05 | MF-12 |
| D | Policy synchronization and execution status | MVP MUST HAVE | POL-03, AGT-04, SEC-02 | MF-12 |
| D | Policy audit history | MVP MUST HAVE | POL-05, AUD-01 | MF-04, MF-12 |
| D | Conflict explanation, policy inheritance | RELEASE 2 | POL-04 | — |
| E | Online/offline status, last seen | MVP MUST HAVE | MON-01 | MF-06 |
| E | Hardware inventory, OS information | MVP MUST HAVE | DEV-02 | MF-07 |
| E | Basic health: encryption, firewall, screen lock | MVP MUST HAVE | SEC-01 | MF-07 |
| E | Missing OS updates | MVP SHOULD HAVE | SEC-03 | MF-14 |
| E | Device activity history | MVP MUST HAVE | DEV-04 | MF-07 |
| E | Alert rules and email | RELEASE 2 | MON-03, NOT-01 | — |
| F | Device credentials, TLS, secret management | MVP MUST HAVE | AGT-02, CORE-10 | MF-05, MF-13 |
| F | Rate limiting, permission enforcement | MVP MUST HAVE | IAM-02, CORE-07 | MF-02, MF-13 |
| F | Audit logs | MVP MUST HAVE | AUD-01 | MF-04 |
| F | Backups and restore | MVP MUST HAVE | CORE-11 | MF-13 |
| F | Data export (CSV) | MVP SHOULD HAVE | CORE-06 | MF-14 |
| G | Software deployment | RELEASE 2 | SWD-01, SWD-02 | OQ-031 stays `OPEN` |
| G | OS patch management | RELEASE 2 | SEC-04 | OQ-034 stays `OPEN` |
| G | Remote desktop | RELEASE 2 | RMT-04 | — |
| G | Script execution | RELEASE 2 | RMT-01 | Highest risk; OQ-024 |
| G | Web filtering | RELEASE 2 | WEB-01 to WEB-07 | OQ-008 stays `OPEN` |
| G | Application control | RELEASE 2 | APP-02 to APP-05 | — |
| G | Compliance management | RELEASE 2 | CMP-01 to CMP-05 | — |
| G | Server management | RELEASE 2 | DEV-08, MON-05 | — |
| G | Mobile device management | RELEASE 3 | MDM-02 to MDM-08 | — |
| G | IoT management | DEFERRED | IOT-01 to IOT-05 | After its business gate |

The administration console (CORE-01) is part of every feature.

**33 capabilities moved from MVP to Release 2:** CORE-03, CORE-04, CORE-05, CORE-08, CORE-12, IAM-03, IAM-05, IAM-06, TEN-05, DEV-12, AGT-05, AGT-07, AGT-08, POL-04, SEC-11, APP-01, MON-02, MON-03, MON-04, RMT-01, RMT-02, CMP-01, CMP-02, AUT-01, AUT-02, NOT-01, NOT-02, AUD-02, LIC-01, LIC-02, LIC-03, LIC-04, MDM-01.

## 3. MVP features

Order is build order within each group. Features marked **S** have a part in the first vertical slice (§6). Test types are explained in §9.

### MF-01 Sign-in and sessions — S

- **Purpose:** only known administrators can reach device data.
- **Story:** As an administrator, I sign in with a password and a second factor, so that a stolen password is not enough.
- **Acceptance:**
  - AC-01.1 Valid credentials open a session; invalid ones give one neutral message.
  - AC-01.2 Repeated failures are slowed and recorded.
  - AC-01.3 Sign-out and expiry end the session on the server.
  - AC-01.4 A second factor is mandatory for all administrators before any outside device is enrolled.
  - AC-01.5 A sensitive action (revoke device, change role, change policy) asks for verification again.
  - AC-01.6 A lost second factor is recovered by a documented process that informs every owner.
  - AC-01.7 A forgotten password is replaced through a reset by an owner; the second factor stays necessary (D-21).
- **Depends on:** MF-13.
- **Security:** password hashing, session theft, account guessing, recovery misuse.
- **Tests:** unit, integration, negative security tests.

### MF-02 Users and fixed roles — S (two roles)

- **Purpose:** each person receives only the rights they need.
- **Story:** As an owner, I invite a colleague with a role, so that they cannot change what they should only see.
- **Acceptance:**
  - AC-02.1 An owner can invite, change, and disable users.
  - AC-02.2 Every server operation checks the role; hiding a button is not enough.
  - AC-02.3 The last active owner cannot be removed.
  - AC-02.4 Disabling a user ends their sessions.
- **Depends on:** MF-01, MF-03.
- **Security:** privilege escalation, forgotten accounts.
- **Tests:** a permission table that tests every role against every operation.

### MF-03 Organization and tenant isolation — S

- **Purpose:** customers can never see each other's data.
- **Story:** As a customer, I see only my organization, so that I can trust a shared service.
- **Acceptance:**
  - AC-03.1 Every customer record belongs to exactly one organization.
  - AC-03.2 A request for another organization's record is answered as "not found" and recorded.
  - AC-03.3 The platform operator can create and suspend an organization.
  - AC-03.4 Retention uses fixed defaults and is enforced automatically.
- **Depends on:** none.
- **Security:** the most damaging type of error in a shared service.
- **Tests:** automated access attempts between two organizations for every operation, on every build.

### MF-04 Audit log — S

- **Purpose:** show who did what, when, and to which device.
- **Story:** As an owner, I read a list of administrative actions, so that I can investigate a change.
- **Acceptance:**
  - AC-04.1 Sign-in, user, role, enrollment, revocation, and policy actions create a record with actor, action, target, result, and server time.
  - AC-04.2 The application offers no way to edit or delete a record.
  - AC-04.3 Later alteration can be detected by a check.
  - AC-04.4 Records contain no passwords, tokens, or keys.
- **Depends on:** MF-01, MF-03.
- **Security:** manipulation of evidence, secrets in logs.
- **Tests:** integration test for each action; alteration test.

### MF-05 Enrollment and device identity — S

- **Purpose:** every device is known, unique, and revocable.
- **Story:** As an IT administrator, I create an enrollment token and use it once on a computer, so that only approved devices join.
- **Acceptance:**
  - AC-05.1 A token is single-use, expires after 24 hours, and is shown only once.
  - AC-05.2 The device creates its own private key, and the key never leaves the device.
  - AC-05.3 Each device receives its own credential; no secret is shared between devices.
  - AC-05.4 A used, expired, or false token is refused and recorded.
  - AC-05.5 A revoked device is refused on its next contact.
  - AC-05.6 A credential used on two computers is detected automatically when both connect; the device is marked and receives no tasks and no new policy. The limits are documented (D-27).
- **Depends on:** MF-03, MF-13.
- **Security:** false devices, stolen tokens, cloned disks.
- **Tests:** integration, negative security tests, test on a real operating system.

### MF-06 Heartbeat and connection state — S

- **Purpose:** show honestly whether data is current.
- **Story:** As an IT administrator, I see which devices are online and when the others were last seen.
- **Acceptance:**
  - AC-06.1 The agent reports every 60 seconds.
  - AC-06.2 A device is shown as offline after 90 seconds without a report (D-157; earlier 180). After a failure of the server, it is shown as "being checked" for at most 8 minutes (D-26).
  - AC-06.3 "Last seen" uses the server's time, not the device's time.
  - AC-06.4 After a network failure, the agent reconnects by itself with increasing, varied waiting times.
- **Depends on:** MF-05.
- **Security:** false reports, overload by many devices at once.
- **Tests:** integration with a controlled clock; network interruption test.

### MF-07 Inventory, basic health, and device record — S (basic facts)

- **Purpose:** answer "what do we have, and is it protected?"
- **Story:** As an IT administrator, I open a device and see its hardware, system, protection state, and history.
- **Acceptance:**
  - AC-07.1 Name, model, serial number, processor, memory, disk, OS version, and agent version are shown.
  - AC-07.2 Installed software is listed with version.
  - AC-07.3 Disk encryption, firewall, and screen lock show "on," "off," or "unknown"; "unknown" is never shown as "on."
  - AC-07.4 Every value shows when it was collected.
  - AC-07.5 The device record lists enrollment, state, inventory, and policy events.
  - AC-07.6 The agent collects none of the items marked "Never" in `DEVICE_LIFECYCLE.md` §4.3.
- **Depends on:** MF-05, MF-06.
- **Security:** inventory is valuable to attackers; privacy.
- **Tests:** comparison with the real system on every supported OS version; payload check for AC-07.6.

### MF-08 Lifecycle and ownership

- **Purpose:** a device can leave management cleanly.
- **Story:** As an IT administrator, I retire a sold computer, so that it stops reporting and its history remains.
- **Acceptance:**
  - AC-08.1 States are pending, active, revoked, and retired; only defined changes are possible.
  - AC-08.2 Retiring reverses the applied settings where possible, removes the agent, and ends the credential.
  - AC-08.3 The ownership field exists with four values; only "corporate" can be selected in the MVP (OQ-032).
- **Depends on:** MF-05, MF-13.
- **Security:** a retired device must lose access.
- **Tests:** all state changes, including forbidden ones; removal on a real system.

### MF-09 Static groups

- **Purpose:** manage many devices as one.
- **Story:** As an IT administrator, I put devices into a group and assign a policy to it.
- **Acceptance:**
  - AC-09.1 A group can be created, renamed, and deleted, and devices can be added or removed.
  - AC-09.2 Before a group change, the console shows which policies are affected.
- **Depends on:** MF-03, MF-05.
- **Security:** an error in a group affects many devices.
- **Tests:** unit, integration.

### MF-10 Agent installation — S (development package)

- **Purpose:** install a trustworthy agent in a few minutes.
- **Story:** As an IT administrator, I install one package and enter a token.
- **Acceptance:**
  - AC-10.1 The agent runs as a system service and starts after a restart.
  - AC-10.2 The package and its origin can be verified before installation.
  - AC-10.3 Uninstalling removes the service, files, and credential.
  - AC-10.4 The agent opens no network port on the device.
- **Depends on:** MF-05, MF-13.
- **Security:** false packages; an agent with high rights.
- **Tests:** install, restart, and uninstall on clean systems of each supported version.

### MF-11 Agent update

- **Purpose:** repair errors without visiting each device.
- **Story:** As the platform operator, I release an update to a few devices first and stop it if it fails.
- **Acceptance:**
  - AC-11.1 The agent accepts only updates with a valid signature and never an older version unless approved.
  - AC-11.2 A failed update returns to the working version without a visit.
  - AC-11.3 An update goes to a small group first and can be stopped.
- **Depends on:** MF-10, MF-13.
- **Security:** the most powerful path into every device.
- **Tests:** false signature, interrupted update, broken version, stop during rollout.

### MF-12 Policies

- **Purpose:** move from seeing to managing.
- **Story:** As an IT administrator, I require an active firewall for a group and see which devices comply.
- **Acceptance:**
  - AC-12.1 The MVP offers at most three reversible settings; the proposals are firewall on and screen-lock time. The firewall is not turned on if this would block remote access; the reason is shown (D-07).
  - AC-12.2 Every change creates a new version; an earlier version can be restored.
  - AC-12.3 Each device shows pending, applied, failed, or not supported, with version and time.
  - AC-12.4 An offline device keeps its last policy and receives the current one after reconnecting.
  - AC-12.5 If two policies set the same value, the stricter one applies, and the device record shows which.
  - AC-12.6 The agent runs only defined settings; it accepts no free commands.
  - AC-12.7 A setting that was changed on the device is found and corrected automatically within 60 minutes. After 3 corrections in 24 hours the agent stops and reports it (D-27).
- **Depends on:** MF-07, MF-09, MF-11.
- **Security:** a wrong policy can lock out many users.
- **Tests:** apply and reverse on real systems; offline test; restart test.

### MF-13 Platform base — S (partly)

- **Purpose:** keep the service safe and recoverable.
- **Story:** As the platform operator, I can see that the service works and restore it after a failure.
- **Acceptance:**
  - AC-13.1 All communication uses TLS; the agent refuses invalid certificates.
  - AC-13.2 Secrets are outside the source code and can be replaced.
  - AC-13.3 Signing keys are kept apart from the running service.
  - AC-13.4 Sign-in, enrollment, and agent operations have request limits.
  - AC-13.5 Every task sent to a device has an identity, an expiry time, and a result, and repeating it does no harm.
  - AC-13.6 A backup has been restored successfully on an empty system.
  - AC-13.7 A health view shows service, database, and backup state without customer content.
- **Depends on:** none.
- **Security:** leaked keys, overload, data loss.
- **Tests:** restore drill, secret scan in CI, limit tests.

### MF-14 Should-have items

These can be cut without breaking the MVP. The first to be cut is the last in the table.

| Item | Purpose and story | Acceptance | Depends on | Security | Tests |
|---|---|---|---|---|---|
| Local status view (AGT-06) | As a device user, I can see that my computer is managed and what is collected. | AC-14.1 A local command or page shows organization, connection, and collected data types. | MF-05, MF-08 | Shows no credential | Real system |
| Missing OS updates (SEC-03) | As an IT administrator, I see devices with missing updates. | AC-14.2 The number and date of the check are shown; "unknown" is possible. | MF-07 | Reveals weak devices; limit by role | Comparison with the real system |
| CSV export (CORE-06) | As an owner, I export the device list. | AC-14.3 The export respects role and organization, is recorded, and is safe to open in a spreadsheet. | MF-02, MF-07 | Bulk data leak, formula injection | Permission and content tests |

## 4. Out of scope for the MVP

- Free scripts, remote desktop, remote wipe, software deployment, and OS patching.
- Web filtering, application control, and the classroom offer.
- Compliance reports, alerts by email, public API, and single sign-on.
- BYOD, shared, and kiosk behavior; servers; mobile; IoT.
- Billing, trials, and license enforcement.
- Supported self-hosted installation, local relay, and air-gapped operation.

**Kept open by design:** tenant and ownership fields, a common device model for all systems, typed device tasks, versioned policies, and no dependence on one cloud provider. These let later functions be added without a rewrite. No other preparation for the future is built now.

## 5. User roles

| Role | Based on | Can do |
|---|---|---|
| Platform Operator | SH-01 | Create and suspend organizations, release agent updates, view service health. No access to customer device data by default. |
| Owner | SH-02 | Everything inside the organization, including users and the audit log |
| IT Administrator | SH-04 | Devices, enrollment, groups, policies; reads the audit log |
| Read-only Operator | SH-08 | Views devices and policies; changes nothing |

The remaining roles in `STAKEHOLDER_ANALYSIS.md` follow in Release 2.

## 6. First vertical slice (VS-1)

**Goal:** one real computer appears in a real console through a real, secured connection. No mocked data or screens.

The slice starts after the foundation (M1) and follows D-33. Details: `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` §6.

| Step | What happens | Works when |
|---|---|---|
| 1 | The Platform Operator creates an organization and gets the invitation of its owner | AC-03.3 (creation) |
| 2 | The owner accepts and signs in with sign-in name, address, and password | AC-01.1 to AC-01.3 |
| 3 | The owner creates an enrollment token, and the agent is installed on a Linux computer | AC-05.1, AC-10.1, AC-10.4 |
| 4 | The device enrolls and receives its own identity | AC-05.2 to AC-05.4 |
| 5 | The device sends heartbeats and basic facts | AC-06.1, AC-06.4, AC-07.1 (without model and serial number) |
| 6 | The console shows the device as online or offline | AC-03.1, AC-03.2, AC-06.2 (without "being checked"), AC-06.3 |
| 7 | The owner revokes the device | AC-05.5 |
| 8 | The device cannot sign in again, and repeated enrollment does not help | AC-05.5 |
| 9 | The owner reads each of these actions in the audit log or the device history | AC-04.1, AC-04.2, AC-04.4 |

**Final demonstration:** create an organization, accept the invitation, and sign in. On a clean virtual machine, install, enroll, and see the device online. Disconnect the network and see it offline within about three minutes. Reconnect and see it online again. Revoke it and see it refused. Read all events. Automated tests cover the same path in CI.

**Allowed simplifications:** only the roles Platform Operator and Owner, no second factor (only in a separate test build in an isolated test environment, D-44), a second organization for the isolation test, a development package without automatic update, and simple console design.

**Not allowed even in the slice:** shared device secrets, unencrypted communication, passwords in plain text, disabled certificate checks, or missing organization checks.

**Limit:** VS-1 runs only on the developer's own test devices.

## 7. Operating system recommendation

**Recommendation: build VS-1 on Linux, then port the agent to Windows before adding more features. Windows is the first system for a pilot. macOS follows.** Linux for the slice is `APPROVED` (D-33). The Windows milestone and its versions are `OPEN` until customers were asked (D-28, OQ-005). The macOS order is `DEFERRED` (D-09).

| Criterion | Linux | Windows | macOS |
|---|---|---|---|
| Market share, desktop, November 2026 [1][2] | Uzbekistan 12.5%; world 6.1% | Uzbekistan 79.4%; world 76% | Uzbekistan 8.0%; world 16.1% (macOS and OS X together) |
| Test access today | The development computer runs Ubuntu 24.04 | Needs a virtual machine or a second computer; Windows 11 requires at least 4 GB of memory [3], and the development computer has about 7 GB | Needs Apple hardware `ASSUMPTION` |
| Signing before outside use | Own package-signing key `ASSUMPTION` | Certificate: typically 150–300 USD per year; Microsoft's cheaper service accepts individuals only from the USA and Canada [4] | Apple membership and notarization; not verified, Apple's page was unreachable |
| Installation warnings | Few `ASSUMPTION` | Warnings for new files until reputation is built, even when signed [4] | Blocked or warned without notarization `ASSUMPTION` |
| Service and key storage | Simple service model; hardware key storage varies | Own service model and key store; more work | Own service model and privacy permissions; most restrictions |
| Difficulty for the slice | Low | Medium | High |
| Commercial value | Low to medium | Highest | Medium |

StatCounter measures web traffic, not managed company devices, and its monthly values for Uzbekistan vary strongly. Only the clear lead of Windows is used here.

**Why not Windows first?** Most of the slice does not depend on the operating system: identity, enrollment, heartbeat, storage, and console. On Linux, this part can be built and tested on the existing computer without cost.

**Risk of this order:** Linux success can hide Windows problems. Therefore the plan is to port to Windows directly after VS-1; the milestone needs D-28, and Phase 03 may choose only an agent technology that supports all three systems.

**macOS remains an approved initial target (AD-04).** It is not required for the first pilot, because it needs Apple hardware and membership and the budget is unknown. A read-only macOS agent is the next step after the pilot. Baseline control on macOS depends on Apple's channel (OQ-006).

Sources, accessed 2026-12-24:
[1] StatCounter, Uzbekistan: https://gs.statcounter.com/os-market-share/desktop/uzbekistan
[2] StatCounter, worldwide: https://gs.statcounter.com/os-market-share/desktop/worldwide
[3] Microsoft, Windows 11 requirements: https://learn.microsoft.com/en-us/windows/whats-new/windows-11-requirements
[4] Microsoft, code-signing options: https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/code-signing-options

## 8. Primary workflows

1. **Set up:** operator creates organization → owner signs in with second factor → owner invites administrators.
2. **Enroll:** administrator creates token → installs agent → device appears as active.
3. **Observe:** administrator filters by state → opens a device → checks health and history.
4. **Control:** administrator creates policy → assigns it to a group → checks the result per device → restores an earlier version if needed.
5. **Respond:** administrator revokes a lost or suspicious device → device is refused → the action is in the audit log.
6. **Retire:** administrator retires a device → settings are reversed → agent is removed → history remains.

## 9. Security requirements and tests

| ID | Requirement | Proven by |
|---|---|---|
| SR-01 | All traffic is encrypted, and certificates are checked | AC-13.1 |
| SR-02 | Each device has its own revocable credential | AC-05.2, AC-05.3, AC-05.5 |
| SR-03 | Every operation checks organization and role on the server | AC-02.2, AC-03.2 |
| SR-04 | Administrators use a second factor | AC-01.4 |
| SR-05 | The agent runs only defined and validated tasks | AC-12.6, AC-13.5 |
| SR-06 | Agent packages and updates are signed; keys are kept apart | AC-10.2, AC-11.1, AC-13.3 |
| SR-07 | No secrets in code, logs, or AI prompts | AC-04.4, AC-13.2; review checklist |
| SR-08 | Administrative actions are recorded and protected | AC-04.1 to AC-04.3 |
| SR-09 | Public entry points have request limits | AC-01.2, AC-13.4 |
| SR-10 | Only necessary data is collected | AC-07.6, AC-03.4 |
| SR-11 | Data can be restored | AC-13.6 |
| SR-12 | An outside person reviews agent trust, updates, and isolation **before any outside device is enrolled** | Written result without open serious findings |

**Test types:** unit; integration with a real database; negative security tests; permission and isolation tests on every build; agent tests on clean real or virtual systems; manual recovery drills.

## 10. MVP acceptance and success criteria

**The MVP is complete when:**

1. All must-have acceptance criteria pass on the published Windows and Linux versions.
2. Isolation and permission tests pass on every build.
3. A broken agent update has been stopped and recovered in a drill.
4. A backup has been restored on an empty system.
5. The outside review (SR-12) has no open serious findings.

**The pilot is successful when** (starting values, to be confirmed in Phase 02):

| Measure | Target |
|---|---|
| Pilot size | 1 to 3 organizations, 20 to 50 devices in total |
| First device visible after opening the guide | Within 15 minutes, without help |
| Successful enrollments | At least 95% |
| Correct inventory in a manual sample | At least 95% of the checked values |
| Devices lost because of an agent update | None |
| Use | An administrator opens the console in at least three of four weeks |
| Demand | At least one organization wants to continue and names the next function it needs |

## 11. Working assumptions for open questions

These assumptions allow work to continue. **They are not decisions**, and each question stays `OPEN`.

| Question | Working assumption | If the answer is different | Latest point to decide |
|---|---|---|---|
| OQ-003 Cloud-first launch | One application that runs in both ways; development is local; no model is announced | Low effect before the pilot | Before hosting is bought |
| OQ-018 Budget | No spending through VS-1 | Pilot waits for signing, hosting, and review | Before the pilot |
| OQ-033 Deadline | None; progress is measured by finished steps | A fixed date would reduce scope, not security | After VS-1 |
| OQ-031 Software deployment | Release 2 | Adds a large feature after MF-11; the task model already allows it | After the Windows port |
| OQ-034 OS patching | Release 2; missing updates are only shown | Same as above | After the Windows port |
| OQ-032 Ownership models | Field for four values; only corporate is active | Small change to the list; BYOD needs new privacy work | Before the pilot |
| OQ-001 Guardo benchmark | Not used to define scope | No effect on the MVP | Any time |
| OQ-002 First market | English console; texts kept separate for translation | Languages and legal review change | Before choosing pilot customers |
| OQ-008 Classroom offer | Not in the MVP | Adds web filtering, a large feature | Before Release 2 |
| OQ-005 OS order | §7 | Changing the first system before VS-1 costs little | Before the Windows milestone (D-28) |

## 12. Change control

A new must-have item enters the MVP only if the Product Owner approves it and names what leaves or what is delayed. Security requirements are never removed to save time.

| Change | Decision | What is delayed |
|---|---|---|
| Password reset (FR-IAM-009, AC-01.7) is a new must-have | D-21, 2026-12-24 | If time is short: the local status view (FR-AGENT-011). The notice text for employees stays necessary. |
| AT-012 and AT-013 belong to the foundation; parts of AT-004, AT-011, AT-016, and AT-021 to the slice; TLS belongs to the foundation | D-39, D-40, D-41, D-44, D-59, 2026-12-24 | The foundation and the slice become slightly larger |
| Recovery of an existing Platform Operator is not built for now | D-57 (`DEFERRED`), 2026-12-24 | Decision before the second factor |
| Copy detection and automatic correction of settings are part of the MVP; the performance test with 1,000 devices is not | D-27, 2026-12-24 | Before the pilot, a test with 100 simulated devices sets the approved limit |
