# ClassGuard — User Personas

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `STAKEHOLDER_ANALYSIS.md`, `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` |
| Basis | Working personas based on desk research and domain analysis. They are not based on real individuals and have not yet been validated by interviews. |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. Personas and workflows are `PROPOSED` unless marked otherwise. All personas are composites.

## 1. Why these personas

The six personas cover the main buyer, operator, and user viewpoints required by the brief: a small-business IT administrator, an enterprise IT administrator, a security administrator, a school IT administrator, an employee using a BYOD device, and an organization owner. Together they test whether ClassGuard can be simple enough for a small team, controlled enough for an enterprise, safe enough for a security team, practical enough for a school, respectful enough for a BYOD user, and accountable enough for an owner who signs the contract. `PROPOSED`

Each persona includes goals, frustrations, responsibilities, expected workflows, product implications, and a definition of success. They are intended to drive user stories and acceptance criteria in Phase 02.

## 2. Persona summary

| ID | Persona | Role | Organization context | Primary tension | Priority for Phase 02 requirements |
|---|---|---|---|---|---|
| UP-01 | Dilnoza Karimova | Small-business IT administrator | 45-person logistics company; 60 endpoints; Windows, macOS, and a few Linux machines; cloud SaaS. | "I need control without a full-time IT team." | High |
| UP-02 | Marcus Chen | Enterprise IT administrator | 12,000 endpoints; six regions; Windows-heavy with macOS and Linux engineering teams; hybrid deployment. | "I need scale and reliability without losing local control or breaking change windows." | High |
| UP-03 | Priya Nair | Security administrator | 2,500-employee technology company; hybrid fleet; BYOD for contractors; regulated customer audits. | "I need evidence and enforcement without turning BYOD into surveillance." | High |
| UP-04 | Aisha Rakhimova | School IT administrator | 1,200 students; 240 shared lab and staff computers; limited budget; two campuses. | "I need classrooms to work, and I need to protect students' data." | High |
| UP-05 | Tom Becker | BYOD employee | Sales consultant using a personal laptop and phone for work; home and client sites. | "I need work access without giving my employer my personal life." | High |
| UP-06 | Elena Vasquez | Organization owner | 180-person professional services company; client security requirements; three offices. | "I need predictable cost and proof that we are in control." | Medium–High |

## 3. Persona profiles

### UP-01 — Dilnoza Karimova, Small-Business IT Administrator

| Attribute | Detail |
|---|---|
| Age and location | 34; Tashkent, Uzbekistan |
| Role | Office manager with IT responsibilities; the only person responsible for computers and accounts |
| Organization | Logistics company; 45 employees; 60 endpoints: 48 Windows laptops, 8 Macs, 4 Linux workstations; two offices; no dedicated security team |
| Technical comfort | Comfortable with Microsoft 365, basic networking, and scripts copied from guides; not a developer or full-time systems administrator |
| Current tools | Manual setup, spreadsheets, local administrator accounts, Windows Update, a free remote-support tool, and ad-hoc WhatsApp messages for support |
| Deployment reality | Cloud tools are preferred; data-location rules are light; management must work for remote drivers and office staff |

**Goals**

- Get every computer under basic, consistent control without a six-month project. `PROPOSED`
- Reduce the time spent fixing computers and answering "my disk is full" or "this update failed" questions. `PROPOSED`
- Know which devices exist, who uses them, and which lack encryption or updates. `PROPOSED`
- Set up a new employee and retire a leaving employee's device in a predictable way. `PROPOSED`
- Keep monthly cost predictable for the owner.

**Frustrations**

- Tools that assume a team of specialists, use obscure terminology, or need a consultant to configure. `ASSUMPTION`
- Separate consoles for Windows, Mac, and security, with no single device view. `ASSUMPTION`
- Alerts that fire constantly without telling her what to do. `ASSUMPTION`
- Not knowing whether a policy reached a laptop that was offline during the change. `ASSUMPTION`
- Having to choose between an expensive enterprise tool and a free tool that lacks basic controls. `ASSUMPTION`

**Responsibilities**

- Set up and reset devices; manage local accounts and access. `PROPOSED`
- Assign computers to employees and maintain an informal asset list. `PROPOSED`
- Ensure operating-system updates and basic security settings are on. `PROPOSED`
- Handle support requests and coordinate with the owner on purchases. `PROPOSED`

**Expected workflows**

1. **First setup:** creates a tenant, invites her technician/backup, sets up two sites, and downloads an enrollment package.
2. **Bulk enrollment:** installs the agent on the remaining devices or sends a link to remote employees; watches enrollment status until every device reports.
3. **Baseline in a day:** applies templates for disk encryption, screen lock, automatic updates, firewall, and prohibited apps, then reviews non-compliant devices.
4. **New employee:** creates or syncs the user, adds the laptop to the right group, installs the standard software set, and sends a first-day checklist.
5. **Leaver:** disables the account, collects or locks the device, removes company data, and updates the asset record.
6. **Weekly review:** opens a simple dashboard of offline devices, missing updates, encryption gaps, and open alerts; assigns follow-up to herself or a vendor.

**Product implications**

- Guided setup with templates and plain-language explanations. `PROPOSED`
- A single device page showing ownership, user, OS, compliance, checks, alerts, and recent activity. `PROPOSED`
- Safe defaults, bulk actions with confirmation, and clear rollback options where possible. `PROPOSED`
- Actionable alerts with suggested next steps, not only raw events. `PROPOSED`
- Simple reports the owner can understand. `PROPOSED`

**Success measure:** all endpoints enrolled within days, baseline controls visible on one screen, and no more than a few hours per week spent on routine device administration. `PROPOSED`

**Privacy note:** she has no interest in reading personal files; she wants device health and company-control status. She needs the product to keep her out of areas that are irrelevant to her work. `PROPOSED`

---

### UP-02 — Marcus Chen, Enterprise IT Administrator

| Attribute | Detail |
|---|---|
| Age and location | 41; Singapore; global responsibilities |
| Role | Senior endpoint administrator in a 12,000-employee enterprise; one of 14 IT administrators and 4 security administrators |
| Organization | Manufacturing and services; six regions; 9,000 Windows endpoints, 2,200 macOS devices, 600 Linux workstations, and a growing server estate |
| Technical comfort | Expert in endpoint management, identity, scripting, and automation; evaluates via proofs of concept and API tests |
| Current tools | Legacy on-premises management, a cloud MDM for mobile, scripts, a patching point tool, and SIEM dashboards |
| Deployment reality | Hybrid; some sites require local data or cannot depend on WAN connectivity; existing tools cannot be removed immediately |

**Goals**

- Manage the mixed fleet with fewer consoles and fewer manual handoffs. `PROPOSED`
- Roll out policy and software in stages without disrupting production or shift workers. `PROPOSED`
- Delegate everyday work to regional IT teams without giving them global power. `PROPOSED`
- Get reliable inventory and compliance data that his automation can query. `PROPOSED`
- Keep some operations available during network or internet loss. `PROPOSED`
- Migrate at a controlled pace without losing history or rebuilding everything from zero. `PROPOSED`

**Frustrations**

- Products that demo well but fail under realistic scale, offline conditions, or policy conflicts. `ASSUMPTION`
- "Self-hosted" products that have fewer features than the cloud version or need undocumented manual steps. `ASSUMPTION`
- Unclear effective-policy behavior when multiple policies overlap. `ASSUMPTION`
- Script execution with no approval, logging, or safe retry. `ASSUMPTION`
- Vendor lock-in through proprietary formats or missing export and API access. `ASSUMPTION`
- Having to write one custom script per operating system for a basic task. `ASSUMPTION`

**Responsibilities**

- Own policy architecture, enrollment standards, and operating-system baselines. `PROPOSED`
- Maintain device groups, automation, and integrations with identity and ITSM. `PROPOSED`
- Approve or review high-risk changes and support regional escalations. `PROPOSED`
- Plan upgrades, migrations, and disaster recovery for endpoint management. `PROPOSED`
- Mentor regional administrators and keep documentation current. `PROPOSED`

**Expected workflows**

1. **Policy change:** drafts a new baseline, previews affected devices and conflicts, runs a pilot ring, reviews failures and exceptions, then expands in stages with a rollback plan.
2. **Regional delegation:** creates a scoped role and group for a site, confirms which devices and actions are in scope, and audits the first tasks.
3. **Integration:** connects an identity provider for groups and user lifecycle, then configures webhooks or API calls to push compliance events into the SIEM and tickets into ITSM.
4. **Offline site:** confirms policies continue to enforce at a branch during a WAN outage, checks whether devices are stale, and reconciles changes when connectivity returns.
5. **Incident:** searches by device, user, policy, or change ID; reviews timeline and audit; runs a controlled remediation script after approval.
6. **Migration:** imports devices and groups in batches, runs both tools side by side, compares state, and removes the old agent in approved waves.

**Product implications**

- Effective-policy simulation, precedence, and conflict explanations. `PROPOSED`
- Scoped RBAC, SSO, SCIM, service accounts, and detailed audit events. `PROPOSED`
- API-first access for inventory, compliance, audit, and task status, with documented limits and pagination. `PROPOSED`
- Staged rollout, maintenance windows, retries, and rollback or compensating actions. `PROPOSED`
- A published matrix that shows exactly which features work in SaaS, self-hosted, and hybrid, and on each OS. `PROPOSED`

**Success measure:** fewer consoles, measurable reduction in manual handoffs, and successful staged changes with no unplanned production incidents. `PROPOSED`

**Privacy note:** he handles corporate devices but may also have contractors with BYOD. He supports a clear ownership model that limits what regional IT teams can see. `PROPOSED`

---

### UP-03 — Priya Nair, Security Administrator

| Attribute | Detail |
|---|---|
| Age and location | 37; Bengaluru, India |
| Role | Senior security administrator in a 2,500-employee technology company; works with four IT administrators and a privacy officer |
| Organization | Hybrid workforce; Windows, macOS, Linux; 400 contractor-owned devices under BYOD; customer security audits |
| Technical comfort | Expert in endpoint security, network controls, identity, and audit evidence; comfortable with APIs and SIEM queries |
| Current tools | Endpoint protection suite, vulnerability scanner, SIEM, spreadsheet-based exception tracker, and separate web gateway |
| Deployment reality | Cloud-first where permitted; one business unit requires self-hosted data handling |

**Goals**

- Define and prove a baseline that fits each device class and ownership model. `PROPOSED`
- Find risky devices quickly and remediate them without waiting for manual reports. `PROPOSED`
- Give IT teams clear, prioritized actions instead of a flood of raw findings. `PROPOSED`
- Produce audit evidence without a two-week evidence-collection project. `PROPOSED`
- Allow business exceptions with an owner, expiry, and rationale. `PROPOSED`
- Avoid collecting personal data from BYOD devices beyond what the organization needs.

**Frustrations**

- Security tools that assume full control of every device, including personal ones. `ASSUMPTION`
- Alerts without asset context, ownership, or business impact. `ASSUMPTION`
- Exceptions living in spreadsheets, with no expiry or audit trail. `ASSUMPTION`
- Web filtering or app control that breaks work and creates a backlog of urgent exceptions. `ASSUMPTION`
- Audit exports that do not match the control or the period requested. `ASSUMPTION`
- Unclear boundaries between what the platform reports and what it can actually enforce on each OS. `ASSUMPTION`

**Responsibilities**

- Own endpoint security baselines, application control, web filtering, and device-control standards. `PROPOSED`
- Triage security alerts and coordinate endpoint incident response with IT. `PROPOSED`
- Maintain the risk register and exception process. `PROPOSED`
- Support customer audits, internal audits, and incident post-mortems. `PROPOSED`
- Review sensitive capability use, such as remote sessions or access to personal-device metadata. `PROPOSED`

**Expected workflows**

1. **Baseline design:** selects a baseline for corporate Windows, corporate macOS, Linux servers, and BYOD, adjusting controls by ownership and data sensitivity.
2. **Coverage review:** opens a compliance view by policy and group; sees devices with failing controls and assigns remediation to the right IT team.
3. **Web or app exception:** receives a request from a department manager; reviews the reason, approves a scoped and time-limited exception, and schedules review.
4. **Incident:** receives a high-risk alert, reviews the device timeline, approves an isolation or collection action within policy, and exports evidence to the SIEM and case system.
5. **Audit:** generates a control report with policy history, device state at the review date, exceptions, and remediation evidence.
6. **Exception review:** reviews expiring exceptions and risk acceptances; renews, closes, or escalates each one.

**Product implications**

- Continuous compliance evaluation with clear status, reason codes, and evidence. `PROPOSED`
- Ownership-aware policy scoping and data minimisation by default. `PROPOSED`
- Risk-based prioritization, exception workflow with expiry, and integration with SIEM and ITSM. `PROPOSED`
- Audit exports with control mapping, time period, scope, and integrity information. `PROPOSED`
- Explicit "not supported on this OS or ownership model" messages, not silent success. `PROPOSED`

**Success measure:** baseline coverage, time to remediate critical issues, closed-loop exception handling, audit findings, and zero privacy incidents caused by excessive collection. `PROPOSED`

**Privacy note:** she believes security and privacy are not opposites. She wants BYOD controls that protect company data without exposing the employee's personal apps, messages, or files. `PROPOSED`

---

### UP-04 — Aisha Rakhimova, School IT Administrator

| Attribute | Detail |
|---|---|
| Age and location | 29; Samarkand, Uzbekistan |
| Role | Informatics teacher with additional IT duties; supported by one part-time technician |
| Organization | Private school with two campuses; 1,200 students; 240 shared lab and staff computers; mixed Windows 10/11 and a small number of Macs; one computer lab per campus |
| Technical comfort | Comfortable with everyday Windows support, classroom software, and basic networking; not a server administrator |
| Current tools | Local administrator accounts, manual software installation, a separate classroom web blocker, paper asset lists, and shared folders for lesson files |
| Deployment reality | Limited budget; unreliable internet in one building; strong duty to protect student data; teachers need control without full IT rights |

**Goals**

- Keep students focused on approved learning sites and tools during class. `PROPOSED`
- Make shared computers reset cleanly between classes and between students. `PROPOSED`
- Get every lab computer enrolled and consistent without visiting each room manually. `PROPOSED`
- Keep classroom rules working when the internet drops. `PROPOSED`
- Protect student information and prevent teachers or students from seeing data they should not see. `PROPOSED`
- Stay within a small annual budget and avoid a complex procurement process.

**Frustrations**

- Students bypass blocks by changing browsers or settings. `ASSUMPTION`
- Software installations and updates take hours that she does not have. `ASSUMPTION`
- A previous tool worked only when the internet was available, so lessons stopped when the connection failed. `ASSUMPTION`
- Tools that require a server administrator or an annual consultant. `ASSUMPTION`
- Parent and staff concerns about monitoring; she needs clear limits and simple explanations. `ASSUMPTION`
- Being compared with a cheap, single-purpose blocking tool when she also needs inventory, updates, and shared-device cleanup. `ASSUMPTION`

**Responsibilities**

- Prepare lab computers for lessons and install course software. `PROPOSED`
- Maintain website allow/block rules for different age groups and classes. `PROPOSED`
- Manage shared student accounts or kiosk sessions and clean up between classes. `PROPOSED`
- Handle basic hardware and software support for staff and students. `PROPOSED`
- Coordinate with school leadership on acceptable use, privacy, and incidents. `PROPOSED`

**Expected workflows**

1. **Room setup:** creates a campus and room, adds computers by a short enrollment code, and applies a shared-lab template.
2. **Lesson rules:** chooses an allow-list for an exam or programming class, applies it to the room for a time window, and confirms every computer received it.
3. **Offline lesson:** the internet fails mid-class; last approved rules continue, and the dashboard marks affected devices as offline rather than showing false success.
4. **Temporary access:** a teacher requests a specific site for a lesson; Aisha approves a time-limited exception instead of opening the whole category.
5. **Shared-device cleanup:** at period end, the session ends, temporary files are removed, and the next student starts in a clean state.
6. **Decommission:** an old lab computer is retired; company or school data is wiped, the agent is removed, and the asset list is updated.

**Product implications**

- Campus, room, and class hierarchy with simple shared-device and kiosk templates. `PROPOSED`
- Offline, tamper-resistant policy and clear delivery confirmation. `PROPOSED`
- Web filtering by schedule and room, with temporary teacher-controlled exceptions. `PROPOSED`
- Strong separation between administrator, teacher, observer, and student capabilities. `PROPOSED`
- Student-privacy defaults, minimal logging, and retention controls. `PROPOSED`
- Low-friction packaging and pricing suitable for a small institution. `PROPOSED`

**Success measure:** teachers can start a lesson quickly, rules hold during outages, shared computers are clean between classes, and the school can show a clear privacy boundary for student data. `PROPOSED`

**Privacy note:** Aisha does not want to monitor student screens or read student files. She needs to control where students can browse on school-owned devices and to prove that the school collects only what it needs. `PROPOSED`

---

### UP-05 — Tom Becker, Employee Using a BYOD Device

| Attribute | Detail |
|---|---|
| Age and location | 31; Berlin, Germany |
| Role | Sales consultant; uses a personal laptop and personal phone for work; travels to client sites |
| Organization | 500-person software company with a BYOD policy for sales and contractor roles |
| Technical comfort | Above average; uses multiple cloud apps; cares about privacy and device performance |
| Device reality | Personal Windows 11 laptop and Android phone; no corporate device provided; uses personal email, photos, banking, and social accounts on the same devices |
| Current tools | Microsoft 365, a CRM web app, a password manager, and email access to corporate systems |

**Goals**

- Access work email, CRM, and files from his personal devices without carrying two laptops. `PROPOSED`
- Keep his personal data separate from the company's management. `PROPOSED`
- Know exactly what the company can see and do on his devices before he enrolls. `PROPOSED`
- Get help quickly if an app stops working or he loses access. `PROPOSED`
- Leave the company without losing personal photos, files, and app data. `PROPOSED`

**Frustrations**

- Enrollment flows that require "full control" of a personal phone or laptop. `ASSUMPTION`
- Vague answers to "Can IT see my photos?" or "Can they read my messages?" `ASSUMPTION`
- Losing access to work apps because a compliance check failed with no explanation or fix path. `ASSUMPTION`
- Having to contact IT for every small change. `ASSUMPTION`
- Slow or heavy agents that drain battery and slow down his personal use. `ASSUMPTION`
- Having to remove the management profile without knowing whether work data was removed. `ASSUMPTION`

**Responsibilities**

- Enroll his personal device through the approved BYOD flow and keep work apps updated. `PROPOSED`
- Follow the acceptable-use policy and report loss or theft promptly. `PROPOSED`
- Keep his device passcode and operating system current. `PROPOSED`
- Use self-service for approved apps and basic fixes.

**Expected workflows**

1. **BYOD enrollment:** receives an invitation from IT, reads a plain-language summary of what will be managed, and explicitly consents before installing the agent or work profile.
2. **Work access:** signs in with company SSO; work apps appear in a separate work area, and the company cannot access personal apps or files.
3. **Compliance issue:** his phone is out of date; he opens self-service, sees the exact issue and fix, updates the phone, and regains access without opening a ticket.
4. **Lost device:** reports the loss from another device; IT can remove company data from the work container without wiping his personal content.
5. **Offboarding:** receives notice that work access will end and a clear checklist of what will be removed and what stays on his device.
6. **Privacy question:** opens an agent page showing exactly what is collected, what is not collected, last check-in, and who can access the data.

**Product implications**

- Transparent consent with a readable data-and-action summary before enrollment. `PROPOSED`
- Strong separation of work and personal data on supported platforms, with selective removal by default. `PROPOSED`
- Self-service diagnostics that explain how to fix common compliance issues. `PROPOSED`
- Lightweight agent behavior and clear privacy indicators. `PROPOSED`
- A clean offboarding path that does not leave hidden agents or residual work data. `PROPOSED`
- No personal content collection for security or inventory purposes. `PROPOSED`

**Success measure:** Tom can enroll in minutes, understands the boundary, keeps his personal data, and gets a clear fix or exit path when something changes. `PROPOSED`

**Privacy note:** trust is the product requirement. If Tom believes the company can see his photos or messages, he will refuse BYOD or try to bypass the agent. `PROPOSED`

---

### UP-06 — Elena Vasquez, Organization Owner

| Attribute | Detail |
|---|---|
| Age and location | 46; Madrid, Spain |
| Role | Managing partner and owner of a 180-person professional services company |
| Organization | Three offices; 200 endpoints across Windows and macOS; a small IT team; some contractors use personal devices; clients require security questionnaires and incident notifications |
| Technical comfort | Business user; understands risk, budgets, and contracts, not endpoint configuration |
| Current situation | Signs off on IT spending; receives occasional status reports from the IT manager; has no independent view of device risk or compliance |

**Goals**

- Know that client data is protected on company devices and that the company can answer client security questionnaires. `PROPOSED`
- Keep IT cost predictable and understand what the company gets for the money. `PROPOSED`
- Know about major risks and incidents in business language, not raw technical alerts. `PROPOSED`
- Ensure the company can continue operating if a key IT person leaves or a device is lost. `PROPOSED`
- Avoid a lock-in that would make changing vendors or bringing IT in-house expensive. `PROPOSED`

**Frustrations**

- Being asked to approve a tool she cannot see or explain to clients. `ASSUMPTION`
- Surprise add-on costs and renewal price increases. `ASSUMPTION`
- No clear owner for security tasks; risk sits with her but the work sits with a small team. `ASSUMPTION`
- Reports that are too technical to support a board or client conversation. `ASSUMPTION`
- Not knowing whether a serious incident would be handled and communicated on time. `ASSUMPTION`

**Responsibilities**

- Own the budget, contract, and final risk acceptance for the organization. `PROPOSED`
- Appoint the organization administrator and a backup owner. `PROPOSED`
- Approve policies with legal, privacy, and client-contract impact. `PROPOSED`
- Review security and operational performance at a business level. `PROPOSED`
- Represent the organization in client audits and incident communication. `PROPOSED`

**Expected workflows**

1. **Evaluation:** asks IT and security for a short recommendation; checks total cost, deployment fit, data ownership, and exit terms.
2. **Approval:** signs a clear summary of scope, price, responsibilities, and support boundaries.
3. **Quarterly review:** reads a short dashboard on devices managed, baseline coverage, open critical risks, exceptions, incidents, and spending.
4. **Incident:** receives a concise incident note with business impact, actions taken, owner, and next update time.
5. **Renewal:** reviews usage, value delivered, support performance, and planned changes before renewing.
6. **Vendor change:** requests an export of company data and confirms that devices can be transferred or removed without losing records.

**Product implications**

- An owner-level dashboard and scheduled briefings in plain language. `PROPOSED`
- Transparent plan, usage, renewal, and support information. `PROPOSED`
- Clear data ownership, export, retention, and deletion terms. `PROPOSED`
- Easy appointment of backup owners and recovery if an administrator is unavailable. `PROPOSED`
- Incident communication templates and a clear escalation path. `PROPOSED`
- Procurement-ready security documentation and a trust page. `PROPOSED`

**Success measure:** she can explain the security posture to a client, predict the annual cost, and see that major risks have named owners and deadlines. `PROPOSED`

**Privacy note:** she is accountable for lawful processing but does not want unnecessary employee monitoring. She expects the product to make the boundary visible and auditable, not to hide it in a configuration screen. `PROPOSED`

## 4. Cross-persona insights

| Insight | Personas affected | Requirement implication | Status |
|---|---|---|---|
| Simplicity is not only for small businesses. | All | Guided workflows and clear defaults benefit experts too; advanced controls must be available without cluttering common tasks. | `PROPOSED` |
| The same word can mean different things by ownership model. | Dilnoza, Marcus, Priya, Aisha, Tom | "Inventory," "compliance," and "wipe" must be defined per ownership model and shown in the UI. | `PROPOSED` |
| Trust is created before enrollment, not after. | Tom, Aisha, Elena, Priya | Plain-language consent, transparency pages, and data-boundary summaries are product features, not legal attachments. | `PROPOSED` |
| Offline operation is a classroom and field requirement, not an edge case. | Dilnoza, Marcus, Aisha | Policy enforcement and staleness must be visible and tested; remote actions must show when they cannot be guaranteed. | `PROPOSED` |
| Owners need evidence, not raw telemetry. | Elena, Priya, Aisha | Reporting must offer business-level summaries and audit-level evidence from the same trustworthy data. | `PROPOSED` |
| Administrators need safe power. | Dilnoza, Marcus, Priya | Bulk actions, scripts, and remote desktop must include scope preview, approvals, logging, and rollback where possible. | `PROPOSED` |
| A small team and a large team need different support models. | All | Self-service guidance, templates, and optional assisted onboarding must coexist with enterprise support. | `PROPOSED` |

## 5. Persona validation plan

These personas are working hypotheses. Phase 02 should validate them with at least the following interviews. `PROPOSED`

| Persona | Minimum interviews | Key questions |
|---|---|---|
| UP-01 Small-business IT administrator | 4–6 | What tasks take the most time? What would make a trial succeed or fail in the first week? What is the monthly budget threshold? |
| UP-02 Enterprise IT administrator | 4–6 | What are the hard requirements for scale, delegation, offline sites, and API access? What would block a proof of concept? |
| UP-03 Security administrator | 4–6 | Which controls are mandatory? How are exceptions handled? What evidence do auditors request? What is off-limits on BYOD? |
| UP-04 School IT administrator | 4–6 | How are classrooms and shared devices organized? What happens during internet outages? What are the student-privacy constraints? |
| UP-05 BYOD employee | 5–8 | What would you need to read before enrolling? What would make you uninstall or bypass the agent? What does offboarding need to look like? |
| UP-06 Organization owner | 3–5 | What information do you need for approval and renewal? What would make you leave a vendor? What client or legal questions must the product answer? |

Interview recruitment, consent, and data handling must follow the organization's privacy rules. Do not record personal data from interviewees without consent. `PROPOSED`

## 6. Open items

| Item | Status |
|---|---|
| Personas are not yet validated by real interviews. | `OPEN` |
| The organization sizes and device counts are illustrative planning assumptions. | `ASSUMPTION` |
| Local legal and cultural context for target regions is not yet researched. | `OPEN` (OQ-002, OQ-015) |
| Quantified success thresholds for each workflow will be set in Phase 02. | `OPEN` |

## 7. Approval

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve the six personas as working requirements inputs. | Approve as composites pending interview validation. | Pending | — |
| Approve persona validation in Phase 02. | Include the interviews in the Phase 02 plan. | Pending | — |
