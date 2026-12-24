# ClassGuard — Stakeholder Analysis

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `PRODUCT_VISION.md`, `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` |
| Boundary | High-level responsibilities and interactions only. Detailed RBAC permissions are `DEFERRED` to Phase 02. |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. Role definitions below are `PROPOSED` unless marked otherwise. They are not a final permission matrix.

## 1. Purpose

This document identifies the people and roles that interact with ClassGuard, what they are responsible for, and how they depend on each other. It exists to prevent a common UEM design failure: treating every administrator as equivalent and giving the platform broad access because "IT needs it." `PROPOSED`

The stakeholder list comes from the Phase 01 brief. Supporting roles such as identity-provider administrators, legal/privacy officers, and procurement are included as adjacent stakeholders because they influence requirements even though they are not primary platform users. `PROPOSED`

## 2. Stakeholder map

```mermaid
flowchart TB
    subgraph Vendor["Vendor / platform side"]
        PSA["Platform Super Admin"]
        PSupport["Vendor Support (controlled access)"]
    end
    subgraph Customer["Customer organization"]
        Owner["Organization Owner"]
        OrgAdmin["Organization Administrator"]
        ITAdmin["IT Administrator"]
        SecAdmin["Security Administrator"]
        Auditor["Auditor"]
        DeptMgr["Department Manager"]
        RO["Read-only Operator"]
        EU["End User"]
    end
    subgraph Adjacent["Adjacent stakeholders"]
        IdP["Identity Provider Admin"]
        Legal["Legal / Privacy / DPO"]
        Proc["Procurement / Finance"]
        ITSM["ITSM / SIEM / Security Operations"]
    end
    PSA -->|"platform tenancy, health, controlled support"| Owner
    PSupport -->|"time-limited, approved support access"| OrgAdmin
    Owner -->|"appoints, funds, sets policy boundaries"| OrgAdmin
    OrgAdmin -->|"delegates scoped administration"| ITAdmin
    OrgAdmin -->|"delegates security configuration"| SecAdmin
    OrgAdmin -->|"grants scoped read access"| Auditor
    OrgAdmin -->|"grants department scope"| DeptMgr
    OrgAdmin -->|"grants limited view or task access"| RO
    ITAdmin -->|"manages devices, policies, software"| EU
    SecAdmin -->|"sets security controls, investigates"| EU
    DeptMgr -->|"approves exceptions and software for department"| ITAdmin
    Auditor -->|"reviews evidence"| OrgAdmin
    IdP -->|"identity, groups, SSO, provisioning"| OrgAdmin
    Legal -->|"sets privacy and retention requirements"| Owner
    Proc -->|"contracts, purchase, renewal"| Owner
    ITAdmin -->|"alerts, tickets, events, logs"| ITSM
    EU -->|"consents, requests help, uses self-service"| ITAdmin
```

This diagram shows primary relationships. It does not define permissions or data flow. `PROPOSED`

## 3. Stakeholder summary

| ID | Stakeholder | Side | Primary outcome they need | Typical scope | High-risk boundary |
|---|---|---|---|---|---|
| SH-01 | Platform Super Admin | Vendor | Keep the platform healthy, secure, and correctly provisioned across tenants. | Platform infrastructure, tenant lifecycle metadata, service health, support tooling. | Must not silently read or change customer endpoint data. |
| SH-02 | Organization Owner | Customer | Achieve the business outcome, control cost and risk, and remain accountable for the account. | Whole tenant, plan, billing, owner assignment, legal settings. | Does not perform routine device operations by default. |
| SH-03 | Organization Administrator | Customer | Configure and run the organization's ClassGuard workspace safely. | Tenant settings, structure, users, roles, identity integration, delegation. | Not automatically allowed to perform every endpoint action. |
| SH-04 | IT Administrator | Customer | Keep devices enrolled, configured, updated, and working. | Device groups, enrollment, policies, software, monitoring, remote actions within scope. | Destructive or high-privilege actions need explicit permission and safeguards. |
| SH-05 | Security Administrator | Customer | Reduce endpoint risk and produce evidence of control. | Security policies, web filtering, application control, vulnerability response, security reports. | Investigative access to personal data must respect ownership boundaries. |
| SH-06 | Auditor | Customer or external | Verify that controls operated as described. | Read-only evidence, audit logs, reports, policy history, exceptions. | No production changes; access is scoped and time-bound where required. |
| SH-07 | Department Manager | Customer | Get department-level visibility and approve local requests without owning the whole tenant. | Department or site scope, software/exception approvals, cost or asset views. | No tenant-wide device or security control by default. |
| SH-08 | Read-only Operator | Customer | View status or support a limited task without the ability to change the fleet. | Read-only views and possibly approved limited actions in a narrow scope. | No general remote execution, policy change, or data export by default. |
| SH-09 | End User | Customer's workforce, student, or other device user | Do their work or study with minimal friction, clear privacy, and effective support. | Own device or session, self-service, consent and privacy information. | Cannot change organization policy or view other users' devices. |

## 4. Detailed stakeholder profiles

### SH-01 — Platform Super Admin

**Who they are.** A vendor-side operator responsible for the ClassGuard platform as a service and, where applicable, the vendor's own self-hosted reference operation. This role belongs to the vendor, not the customer. `PROPOSED`

**Responsibilities**

- Provision, suspend, and retire tenants according to contract and policy. `PROPOSED`
- Monitor platform health, capacity, service levels, and security events. `PROPOSED`
- Manage platform-level configuration, feature flags, and release rollout. `PROPOSED`
- Support tenant recovery in approved break-glass scenarios. `PROPOSED`
- Ensure that platform staff access is inventoried, approved, and audited. `PROPOSED`

**Interactions**

- With the Organization Owner for tenant lifecycle and major incidents.
- With the Organization Administrator for approved support access.
- With vendor security, legal, and privacy teams.
- With identity and infrastructure providers used to operate the service.

**Boundaries and risks**

- A platform administrator who can read all customer device data creates a severe trust risk. Default access should exclude endpoint content. Any support access to a customer tenant should be request-based, time-limited, and visible to the customer. `PROPOSED`
- The customer must be able to see which vendor personnel accessed the tenant, when, why, and what they did. `PROPOSED`
- Platform administration must be separated from ordinary customer administration in UI, API, and audit. `PROPOSED`

**Success measures:** platform availability, security incidents caused by admin access, time to resolve platform incidents, completeness of support-access audit. `PROPOSED`

### SH-02 — Organization Owner

**Who they are.** The person or role holding commercial and legal accountability for the ClassGuard tenant. In a small business this may be the founder or office manager. In a larger organization it may be an IT director with delegated budget. `PROPOSED`

**Responsibilities**

- Create or accept ownership of the tenant and agree to contract terms. `PROPOSED`
- Set the organization's high-level data, retention, and acceptable-use boundaries in line with legal advice. `PROPOSED`
- Appoint organization administrators and at least one backup owner. `PROPOSED`
- Approve plan changes, renewals, and major feature adoption. `PROPOSED`
- Act as the final escalation point for cross-department disputes. `PROPOSED`

**Interactions**

- With ClassGuard commercial and support contacts.
- With the Organization Administrator for delegated operation.
- With procurement, finance, legal, and privacy officers.
- With department leaders for adoption and scope.

**Boundaries and risks**

- The owner should not need to be a technical operator. A "break-glass" owner can be too powerful if compromised. Strong authentication and recovery procedures are required. `PROPOSED`
- Only a verified owner should be able to change billing ownership or delete the tenant. These actions need confirmation and audit. `PROPOSED`

**Success measures:** renewal, realized value, adoption, legal/privacy incidents, cleanup of unused roles. `PROPOSED`

### SH-03 — Organization Administrator

**Who they are.** The customer-side administrator who configures the ClassGuard tenant and delegates work. This is often the IT manager or a senior IT administrator in a medium or large organization. `PROPOSED`

**Responsibilities**

- Maintain organization hierarchy, sites, departments, and groups. `PROPOSED`
- Manage users, roles, identity integrations, SSO, and provisioning. `PROPOSED`
- Create and maintain administrative scopes and delegation. `PROPOSED`
- Approve high-risk actions and exception processes where the organization requires it. `PROPOSED`
- Manage tenant-level retention, export, and integration settings. `PROPOSED`
- Monitor administrative activity and respond to access reviews. `PROPOSED`

**Interactions**

- With the owner for policy boundaries and plan decisions.
- With IT and security administrators for delegation.
- With the identity-provider administrator for SSO, groups, and user lifecycle.
- With the auditor for evidence requests.
- With vendor support for approved troubleshooting.

**Boundaries and risks**

- Organization Administrator should not automatically inherit every endpoint action. Delegation should limit both accidental damage and abuse. `PROPOSED`
- Role changes and permission grants should be visible to the owner and auditor. `PROPOSED`
- A single administrator must not be able to lock out the organization. A documented recovery path and at least two privileged administrators are required. `PROPOSED`

**Success measures:** time to onboard users and sites, permission review completion, orphaned accounts, setup errors, time to resolve access incidents. `PROPOSED`

### SH-04 — IT Administrator

**Who they are.** The hands-on operator who enrolls devices, configures policies, deploys software, responds to alerts, and supports end users. This is the most frequent daily user of ClassGuard. `PROPOSED`

**Responsibilities**

- Discover and enroll devices; resolve enrollment failures. `PROPOSED`
- Maintain device inventory, groups, tags, and ownership attributes within assigned scope. `PROPOSED`
- Apply configuration and compliance policies; investigate non-compliance. `PROPOSED`
- Deploy, update, and remove approved software within scope. `PROPOSED`
- Monitor device health and alerts; troubleshoot with remote commands, scripts, or desktop support. `PROPOSED`
- Onboard and offboard devices; execute ownership transfer and decommissioning. `PROPOSED`
- Document exceptions and escalate to security or the owner.

**Interactions**

- With end users for support and device handover.
- With the security administrator for incident response and policy alignment.
- With the department manager for local approvals.
- With the organization administrator for role and scope changes.
- With ITSM and SIEM systems through integrations.

**Boundaries and risks**

- The role needs broad operational capability within its scope but not tenant-wide billing or owner privileges. `PROPOSED`
- Remote scripts, desktop sessions, and wipe actions are high-impact. They need logging, clear prompts, and an approval option for sensitive scopes. `PROPOSED`
- A helpdesk operator who only needs to view a device or reset a password should not receive full IT Administrator rights. See SH-08. `PROPOSED`

**Success measures:** time to resolve tickets, first-contact resolution, enrollment success, policy delivery success, rollback rate, unauthorized-action incidents. `PROPOSED`

### SH-05 — Security Administrator

**Who they are.** The person accountable for endpoint security posture, web and application controls, security investigations, and compliance evidence. In smaller organizations, this may be the same person as the IT administrator. `PROPOSED`

**Responsibilities**

- Define security baselines for each platform and ownership model. `PROPOSED`
- Configure endpoint security controls, web filtering, application allow/block rules, and device-control policies. `PROPOSED`
- Triage security alerts and coordinate endpoint incident response. `PROPOSED`
- Review vulnerability and patch-exposure information; prioritize remediation with IT. `PROPOSED`
- Approve exceptions with an expiry date and supporting rationale. `PROPOSED`
- Produce evidence for audits, regulators, and customers. `PROPOSED`
- Review sensitive capability use, such as remote sessions or personal-device data access.

**Interactions**

- With IT administrators for remediation and policy rollout.
- With the organization administrator for role boundaries and retention.
- With the auditor and privacy/legal teams.
- With SIEM, EDR, vulnerability-management, and service-management tools.
- With department managers for risk acceptance in their area.

**Boundaries and risks**

- Security tools can easily cross privacy boundaries. Security access to BYOD or shared-device data must be limited to what the ownership model allows. `PROPOSED`
- Break-glass security access should be auditable and reviewed after use. `PROPOSED`
- Security administrators should not be the only people able to unblock critical business operations. Emergency change procedures are needed. `PROPOSED`

**Success measures:** baseline coverage, time to remediate critical findings, exception ageing, false-positive rate, audit findings, privacy incidents. `PROPOSED`

### SH-06 — Auditor

**Who they are.** An internal auditor, external assessor, compliance officer, or customer security reviewer. They may need access for a limited period and a defined scope. `PROPOSED`

**Responsibilities**

- Review policies, configuration history, device compliance evidence, exceptions, and audit logs. `PROPOSED`
- Confirm that access and change controls operated as documented. `PROPOSED`
- Export or preserve evidence for an assessment. `PROPOSED`
- Report gaps and follow up on remediation. `PROPOSED`

**Interactions**

- With the organization administrator for access and scope.
- With IT and security administrators for explanations.
- With the owner for findings and remediation accountability.
- With external assessors under controlled access.

**Boundaries and risks**

- Auditor access must be read-only and should not expose personal data beyond the approved scope. `PROPOSED`
- Time-bound access and export logging are important for sensitive evidence. `PROPOSED`
- An auditor should not be able to change policy or delete logs. `PROPOSED`

**Success measures:** time to retrieve evidence, completeness of audit trail, access expiry compliance, successful assessments. `PROPOSED`

### SH-07 — Department Manager

**Who they are.** A business, academic, or regional manager responsible for a subset of users, devices, budget, or operations. This role appears mainly in medium and large organizations and in universities with federated departments. `PROPOSED`

**Responsibilities**

- View device, compliance, and cost information for their department or site. `PROPOSED`
- Approve software requests and policy exceptions within an assigned scope. `PROPOSED`
- Confirm device ownership and business need for local assets. `PROPOSED`
- Coordinate local adoption and communicate changes to staff. `PROPOSED`

**Interactions**

- With IT administrators for device and software needs.
- With the security administrator for risk exceptions.
- With the organization owner for budget and headcount changes.
- With department users for communication.

**Boundaries and risks**

- A manager should not receive unrestricted access to employee personal devices or personal data. `PROPOSED`
- Approval authority must be limited by department, site, and value or risk thresholds. `PROPOSED`
- Manager approval must not bypass security controls without a time-limited exception. `PROPOSED`

**Success measures:** approval turnaround, stale approvals, local compliance, unused license or device counts. `PROPOSED`

### SH-08 — Read-only Operator

**Who they are.** A helpdesk agent, trainee, observer, or business stakeholder who needs visibility but not full control. The brief lists this role as "Read-only Operator"; the name implies a person who can operate within a very limited scope, so the exact boundary needs definition in Phase 02. `OPEN`

**Responsibilities**

- View approved dashboards, device status, basic inventory, and alerts within scope. `PROPOSED`
- Run approved reports or exports if explicitly granted. `PROPOSED`
- Escalate issues to an IT administrator. `PROPOSED`
- Optionally perform a narrow, audited action such as sending a notification or starting an approved task, if the product owner chooses to allow it. `OPEN`

**Interactions**

- With IT administrators for escalation.
- With end users for basic status questions.
- With the auditor or manager for report requests.

**Boundaries and risks**

- Read-only access is not automatically harmless: inventory can reveal sensitive information, and exports can leak data. `PROPOSED`
- The role must not inherit remote execution, policy changes, software deployment, or user administration. `PROPOSED`
- If any limited action is allowed, it should be a separate capability, not a hidden extension of "read-only." `PROPOSED`

**Success measures:** least-privilege compliance, escalation quality, unauthorized access attempts. `PROPOSED`

### SH-09 — End User

**Who they are.** The employee, contractor, student, teacher, or other person using a managed device or session. They may use a corporate device, a personal device under BYOD, a shared device, or a kiosk. `PROPOSED`

**Responsibilities**

- Enroll or register a device only through an approved flow and provide informed consent where required. `PROPOSED`
- Follow acceptable-use and security policies. `PROPOSED`
- Report loss, theft, or suspected compromise promptly. `PROPOSED`
- Use self-service only for their own device or session. `PROPOSED`
- Raise support requests and provide enough information to resolve issues.
- Report privacy concerns or unexpected agent behavior.

**Interactions**

- With IT administrators for enrollment, support, software, and offboarding.
- With the security administrator indirectly through policy and incident response.
- With the department manager for approvals.
- With the agent and self-service interface for transparency and status.

**Boundaries and risks**

- End users need clear, plain-language information about what the organization can see and do on each device type. `PROPOSED`
- BYOD users must have a clear path to remove the management profile and understand what happens to work data. `PROPOSED`
- Shared and kiosk users may have no personal account. The product must still define session boundaries and prevent one user from seeing another user's data. `PROPOSED`
- Coercion or hidden monitoring will damage trust and may be unlawful. `PROPOSED`

**Success measures:** enrollment completion, self-service success, privacy complaints, support satisfaction, time to resolve access issues. `PROPOSED`

### SH-10 — Teacher (candidate role)

**Status.** `PROPOSED`. This role was not in the Phase 01 brief. It is needed only if the classroom scenario is approved (OQ-008).

| Classroom role | Who | May do | May not do |
|---|---|---|---|
| Administrator (SH-04) | School IT | Enroll devices, create rules, assign teachers to rooms | — |
| **Teacher (SH-10)** | Teacher or instructor | Start and end an approved rule set in an assigned room; grant a temporary site within permitted limits (WEB-05, planned for R2.2); see whether devices received the rule | Create policies, run scripts, connect remotely, view browsing history, see other rooms |
| Student (SH-09) | Student | Use the device; see that rules are active | Change or remove rules |

**Boundaries and risks**

- A teacher sees device state, not a record of what an individual student does. `PROPOSED`
- Every teacher action is recorded. `PROPOSED`
- Whether the school needs this role, and what teachers expect from it, has not been checked with any teacher. `OPEN`

## 5. Adjacent stakeholders

These roles are not primary platform users but directly affect requirements. `PROPOSED`

| Stakeholder | Why they matter | ClassGuard interaction |
|---|---|---|
| Identity provider administrator | Owns SSO, groups, and user lifecycle; changes can break access or sync. | SCIM/SSO configuration, group mapping, error visibility, change communication. |
| Legal, privacy, or data-protection officer | Sets lawful basis, retention, monitoring limits, and cross-border rules. | Data inventory, retention controls, consent records, processor terms, data export, DPIA support. |
| Procurement and finance | Controls purchase, renewal, and vendor risk review. | Clear pricing, security documentation, contract terms, invoices, purchase-order support. |
| Works council or employee representative body | May need consultation on monitoring and BYOD controls in some jurisdictions. | Transparency materials, data-minimisation evidence, configuration options. |
| CIO, CISO, or executive sponsor | Owns overall risk and budget. | Dashboards, compliance evidence, business-value reporting. |
| IT service management and security operations teams | Receive tickets, alerts, logs, and incident context. | Webhooks, API, SIEM/ITSM integrations, stable event schemas. |
| External assessor or regulator | May request evidence or test controls. | Controlled auditor access, exportable evidence, audit trail. |
| Implementation partner or reseller | Helps the customer configure and operate the product. | Delegated administration, partner permissions, clear support boundaries. |

## 6. Interaction model and separation of duties

### 6.1 Core interaction patterns

| Pattern | Who initiates | Who receives | Required product behavior |
|---|---|---|---|
| Delegation | Organization Owner or Organization Administrator | IT, Security, Manager, Auditor, Read-only Operator | Scoped grant with clear role, target, duration, and audit entry. |
| High-risk action approval | IT or Security Administrator | Organization Administrator, Security Administrator, or Department Manager as configured | Explicit approval or second-person check for selected actions; no silent continuation. |
| Support access | Vendor support or customer administrator | Tenant administrator or owner | Request, approval, time limit, visible banner, detailed audit. |
| Exception request | End User, IT Administrator, or Department Manager | Security or Organization Administrator | Request, risk statement, expiry, review, and evidence. |
| Incident escalation | IT Administrator or monitoring automation | Security Administrator and responders | Alert with context, ownership, timeline, and response actions. |
| End-user support | End User | IT Administrator or Read-only Operator | Scoped case context, device view, self-service steps. |
| Offboarding | Organization Administrator or HR/identity process | IT Administrator | Triggered device/user lifecycle actions with approval and evidence. |
| Audit request | Auditor | Organization Administrator | Read-only scoped access and export. |

### 6.2 Separation-of-duties rules to consider

These are design directions, not final permissions. `PROPOSED`

1. **Tenant ownership and routine operations should be separable.** The owner can appoint administrators without becoming a daily operator. `PROPOSED`
2. **Security policy and high-risk execution should be separable.** A security administrator may define policy without being the only person able to execute destructive actions. `PROPOSED`
3. **Vendor platform administration must be separate from customer administration.** Support access is explicit, limited, and logged. `PROPOSED`
4. **Evidence access must not require giving the auditor write access.** `PROPOSED`
5. **A manager's approval does not override security policy silently.** Exceptions need time limits and review. `PROPOSED`
6. **No single administrator should be able to permanently destroy the tenant or its audit history without a recovery path.** `PROPOSED`
7. **BYOD and personal-device access should require a specific role capability, not just general administrator status.** `PROPOSED`

### 6.3 Actions that are likely to need stronger safeguards

The following are candidates for step-up authentication, explicit permission, reason capture, second-person approval, or extra logging. Final treatment is `DEFERRED` to Phase 02. `PROPOSED`

- Device wipe, factory reset, or recovery-key access. `PROPOSED`
- Bulk remote script execution or terminal access. `PROPOSED`
- Remote desktop sessions on personal or shared devices. `PROPOSED`
- Changing security baselines or disabling protection. `PROPOSED`
- Granting or removing Organization Owner or Organization Administrator roles. `PROPOSED`
- Exporting personal or large volumes of device data. `PROPOSED`
- Changing retention, deleting audit logs, or closing a tenant. `PROPOSED`
- Vendor support elevation into a customer tenant. `PROPOSED`
- Creating an automatable API token with destructive permissions. `PROPOSED`

## 7. Open questions

| ID | Question | Why it matters | Status |
|---|---|---|---|
| OQ-023 | What exactly may a "Read-only Operator" do? Is the role strictly read-only, or may it perform limited approved actions? | The role name suggests limited operation, but the brief places it next to read-only roles. Ambiguity can create accidental privilege. | `OPEN` |
| OQ-025 | Does the customer need an MSP or partner role inside a tenant? | Partner delegation changes permission and tenancy design. | `OPEN` |
| OQ-024 | Which high-risk actions require second-person approval by default? | Affects workflows, support load, and emergency response. | `OPEN` |
| OQ-010 | How should shared-device and kiosk users be represented when they have no personal identity? | Affects audit attribution, policy targeting, and privacy. | `OPEN` |
| OQ-015 | What consent and transparency must be shown to BYOD and shared-device users? | Legal basis and product UX depend on jurisdiction and customer policy. | `OPEN` |

OQ-024 and OQ-025 are separate decisions: approval design and partner delegation should not be merged by assumption. `OPEN`

## 8. What is intentionally not decided here

- A final role and permission matrix. `DEFERRED`
- Whether roles are system-defined, custom, or both. `DEFERRED`
- Exact approval chains and thresholds. `DEFERRED`
- Authentication methods for each role beyond the general requirement of MFA for privileged users. `DEFERRED` to architecture/security design.
- Support-access service-level commitments. `DEFERRED` to commercial and operations planning.
- Tenant and role behavior for MSPs or resellers. `DEFERRED` pending OQ-025.

## 9. Approval

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve the nine stakeholder definitions as the working baseline. | Approve; keep RBAC details deferred. | Pending | — |
| Approve the separation-of-duties directions in §6.2. | Approve as design guardrails for Phase 02. | Pending | — |
| Clarify the Read-only Operator role. | Recommend strictly read-only, with separate limited task roles if needed. | Pending | — |
