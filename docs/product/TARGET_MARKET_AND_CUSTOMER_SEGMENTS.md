# ClassGuard — Target Market and Customer Segments

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `PRODUCT_VISION.md` (AD-01, AD-05, AD-09) and `COMPETITOR_ANALYSIS.md` |
| Research basis | Desk research only; buyer interviews are not yet complete |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. Facts are `VERIFIED: Sxx` (see `COMPETITOR_ANALYSIS.md` §9). Segment conclusions are `PROPOSED` unless marked otherwise.

## 1. Purpose and approach

This document defines the customer segments in the approved universal market (AD-01, AD-09), the problems each segment must solve, and the requirements that follow. It does not exclude any approved segment. It ranks segments to guide **sequencing**, not to remove them from the product strategy. `PROPOSED`

Because no primary buyer research has been completed, the segment profiles are working hypotheses. They must be tested with interviews before they are used for pricing, roadmap commitments, or go-to-market investment. `OPEN`

### 1.1 Segmentation dimensions

| Dimension | Why it matters | Segments affected |
|---|---|---|
| Organization size and IT capacity | Determines onboarding effort, support needs, and tolerance for complexity. | Small, medium, enterprise |
| Industry and regulatory context | Determines data residency, privacy, procurement, and evidence needs. | Schools, universities, training centers, government/public institutions |
| Endpoint mix | Determines which OS capabilities and integrations are deciding factors. | All; especially mixed-OS organizations and Linux-heavy estates |
| Ownership mix | Determines privacy boundaries, enrollment methods, and licensing. | All; especially education, healthcare-style shared use, and BYOD-heavy organizations |
| Network and data-location constraints | Determines whether SaaS, self-hosted, or hybrid is required. | Government, public institutions, regulated enterprises, air-gapped sites |
| Distribution model | Determines whether the buyer needs multi-site or multi-tenant delegation. | Distributed organizations, MSP-managed customers |

### 1.2 Requirements notation

Each segment includes:

- **Main problems** — the pain the segment is trying to remove.
- **Business requirements** — outcomes the buyer needs for approval.
- **Technical requirements** — conditions the product must meet.
- **Expected features** — capabilities the buyer will look for first.
- **Purchasing motivation** — why the buyer acts now and what value justifies the purchase.
- **Deployment preference** — the likely starting point, not a restriction.
- **Buying risk** — the concern most likely to block a purchase.

## 2. Market context

The reviewed market shows five pressures that shape demand. Finding type: analysis, based on `COMPETITOR_ANALYSIS.md`.

1. **Management is consolidating.** Buyers compare UEM platforms with separate patching, remote support, security, and identity tools. (Sources: S06, S09, S24, S25, S27)
2. **Cloud-first is common, but local control remains a requirement.** Intune, JumpCloud, Miradore, Action1, NinjaOne, and Iru are cloud-based in the reviewed sources. Endpoint Central, Fleet, and Ivanti offer on-premises or flexible deployment. (Sources: S03, S06, S07, S12, S16, S19, S25, S30, S32)
3. **Free tiers and low entry prices set price expectations.** Action1 offers 200 endpoints free, Miradore up to 50, and Endpoint Central up to 25. (Sources: S06, S15, S18)
4. **Education has a visible low-cost specialist offer.** Guardo PC offers classroom web blocking at 5,000 UZS per computer per month. It validates a need, but it is not a full UEM benchmark. (Source: S01)
5. **Ownership and privacy are unresolved in many deployments.** BYOD, shared, and kiosk devices raise different legal and trust questions. Intune and NinjaOne already treat personal and organization-owned devices differently (S02, S03, S25). Whether buyers want stronger, fixed limits is unknown. `ASSUMPTION`

No reliable market-size estimate, growth rate, or share figure is used in this phase. Those numbers require a separate market-sizing exercise with sourced data. `OPEN`

## 3. Segment overview

| ID | Segment | Size proxy | Ownership mix | IT maturity | Recommended focus | Likely deployment start |
|---|---|---|---|---|---|---|
| SEG-01 | Small business | 1–50 employees; 10–100 devices | Mostly corporate; some BYOD | Low; owner or one IT generalist | Early commercial focus | SaaS |
| SEG-02 | Medium-sized business | 50–1,000 employees; 100–2,000 devices | Corporate plus BYOD; some shared | Medium; small IT team | Primary beachhead candidate | SaaS or hybrid |
| SEG-03 | Enterprise organization | 1,000+ employees; multi-site or global | All four models | High; specialist teams | Later expansion | Hybrid or self-hosted; SaaS in some units |
| SEG-04 | School | 5–200 staff; 50–2,000 devices | Shared, kiosk, student and staff devices | Low to medium | Education beachhead candidate | SaaS or self-hosted |
| SEG-05 | University | 500–10,000+ staff; tens of thousands of devices | All four models; departmental autonomy | Medium to high | Education expansion | Hybrid or self-hosted; SaaS for some faculties |
| SEG-06 | IT training center | 5–100 staff; 20–500 devices | Shared, kiosk, some corporate | Low to medium | Early specialist focus | SaaS |
| SEG-07 | Government and public institution | 100–10,000+ staff | Corporate, shared, kiosk | Medium to high; procurement-led | Regulated-sector beachhead candidate | Self-hosted or hybrid |
| SEG-08 | Distributed endpoint infrastructure organization | Multi-site, remote, branch, or federated | All four models | Medium to high | Cross-cutting priority | SaaS or hybrid |

The size ranges are planning proxies, not approved market definitions. `ASSUMPTION`

## 4. Segment profiles

### SEG-01 — Small business

| Dimension | Detail |
|---|---|
| Typical buyer | Owner, office manager, or a single IT administrator/generalist. |
| Main problems | No dedicated endpoint team; devices are set up manually; patching and security depend on user action; software and hardware records are incomplete; a breach or lost device has no response plan; tool budgets are small. |
| Business requirements | Fast setup without a consultant; clear ownership of devices; predictable monthly cost; protection against common risks; simple onboarding and offboarding; no complex procurement. |
| Technical requirements | Lightweight installation; easy enrollment with a short code or link; automatic policy delivery over the internet; Windows, Linux, and macOS support; offline policy enforcement; simple reports; exports; minimal server administration. |
| Expected features | Device inventory, software inventory, basic configuration policies, security posture (encryption, firewall, updates), alerts, remote commands, simple software deployment, audit log, user management with MFA. |
| Purchasing motivation | Save time, stop relying on manual work, avoid a costly incident, and satisfy a customer or insurer requirement for basic controls. |
| Deployment preference | SaaS by default. Self-hosted only if a trusted adviser or an industry requirement demands local data. |
| Buying risk | Low tolerance for setup effort, unclear value, or features that need an expert to operate. |
| What ClassGuard must prove | First value within a short trial; transparent price; reliable baseline controls; no requirement for a full-time administrator. |
| Priority | `PROPOSED` early commercial segment; not a source of complex custom requirements. |

### SEG-02 — Medium-sized business

| Dimension | Detail |
|---|---|
| Typical buyer | IT manager or small IT operations team; sometimes a security lead or finance owner. |
| Main problems | Mixed OS fleet across office and remote workers; manual scripts and spreadsheets; shadow IT; inconsistent patching and encryption; slow onboarding and offboarding; no reliable evidence for audits or customers; several point tools that do not share data. |
| Business requirements | Replace key manual processes and reduce tool count; demonstrate security posture to customers or auditors; shorten device onboarding and support time; control software and remote actions; keep costs predictable; support remote and multi-site work; delegate safely to team leads. |
| Technical requirements | Reliable agent at scale; policy targeting by user, device, group, and site; staged rollout and rollback; role-based access; SSO; audit export; API/webhooks; Windows, macOS, and Linux baseline; remote script execution; software deployment; server support is valued but not always required at first. |
| Expected features | Inventory, policy management, security baselines, compliance status, patch visibility, software deployment, remote support, automation, reporting, notifications, identity integration, and multi-site hierarchy. |
| Purchasing motivation | Reduce risk and administrative cost; replace fragmented tools; pass a customer security review; enable hybrid work; avoid an enterprise-only price or implementation project. |
| Deployment preference | SaaS is acceptable for most. Hybrid or self-hosted is chosen when data location, network, or integration requirements demand it. |
| Buying risk | Fear of a long migration, poor cross-platform depth, missing integrations, or a product that cannot grow with the organization. |
| What ClassGuard must prove | Deployment flexibility without extra cost; reliable mixed-OS workflows; ownership-aware BYOD; integration with the existing identity and ITSM tools; a clear migration path. |
| Priority | `PROPOSED` primary beachhead segment. |

### SEG-03 — Enterprise organization

| Dimension | Detail |
|---|---|
| Typical buyer | End-user computing, IT operations, security, risk, and procurement functions; often a formal evaluation committee. |
| Main problems | Large multi-site fleet; regulatory and internal audit obligations; fragmented regional IT; legacy tools; complex delegation; high-risk privileged actions; inconsistent configuration across business units; need to integrate with identity, ITSM, SIEM, and security tooling; pressure to reduce cost and tool sprawl. |
| Business requirements | Enterprise-grade access control and segregation of duties; proof of security and availability; data-location options; integration and API depth; migration support; clear support model; predictable scaling and licensing; plan for coexistence with existing tools. |
| Technical requirements | Granular RBAC and scoped administration; SSO, SCIM, and group synchronization; high-availability or resilient deployment options; audit export to SIEM; high-volume device and software inventory; policy approvals; reporting; server coverage; API rate limits and service levels that support automation. |
| Expected features | Advanced policy and compliance, broad OS support, software and patch management, remote administration, security controls, workflow automation, integrations, advanced reporting, delegated administration, and multi-tenant or business-unit separation where needed. |
| Purchasing motivation | Reduce risk, pass audits, consolidate vendors, standardize controls, support mergers and regional teams, and satisfy data-sovereignty or exit-strategy requirements. |
| Deployment preference | Hybrid or self-hosted for regulated or global units; SaaS accepted where policy allows. |
| Buying risk | Vendor viability, security of the agent, tenant isolation, support depth, product-roadmap uncertainty, and ability to exit without losing data. |
| What ClassGuard must prove | Scale evidence, independent security assessments, enterprise support, roadmap credibility, migration approach, and deployment parity. Do not pursue full enterprise replacement before these exist. |
| Priority | `PROPOSED` expansion segment after mid-market and regulated-sector proof. |

### SEG-04 — School

| Dimension | Detail |
|---|---|
| Typical buyer | Principal, IT coordinator/teacher, district IT, or procurement officer. |
| Main problems | Shared student devices and labs; kiosk-like use; websites and games distract from lessons; limited IT staff; tight budgets; student privacy obligations; devices leave the site; inconsistent software; no time for complex setup; intermittent internet. |
| Business requirements | Fast room or class setup; simple controls teachers can use; rules that survive student tampering and work offline; protection of student data; role separation between administrators, teachers, and observers; low total cost; and support for grants or public procurement if required. |
| Technical requirements | Shared and kiosk ownership profiles; session reset; web filtering by room, class, user, or schedule; offline policy; signed policies; signed agent; browser coverage; selective and full wipe controls; audit logs; data minimisation for minors; accessibility; local language. |
| Expected features | Room/computer organization, shared-device mode, web allow/block lists and categories, classroom controls, app control, basic inventory, remote commands, alerts, easy imaging or software installation where feasible, and clear reports. |
| Purchasing motivation | Improve lesson focus, reduce IT workload, meet child-safety and data-protection duties, and avoid the cost and complexity of enterprise tools. |
| Deployment preference | SaaS for single schools and small groups; self-hosted or hybrid for districts or public networks with data-localisation or connectivity constraints. |
| Buying risk | Privacy and child-data concerns, low budget, low tolerance for classroom disruption, and procurement requirements that a small vendor may not meet. |
| What ClassGuard must prove | Safe defaults for minors, strong ownership boundaries, offline classroom control, simple setup, and a price that fits education budgets. |
| Priority | `PROPOSED` education beachhead segment, with additional privacy review. |

### SEG-05 — University

| Dimension | Detail |
|---|---|
| Typical buyer | Central IT, faculty IT, research computing, security, and procurement; decisions are often federated. |
| Main problems | Departmental autonomy creates many tools and policies; mixed Windows, macOS, Linux, servers, and personal devices; research equipment and licensed software need special handling; student and staff data have different rules; central IT cannot impose a single rigid model; identity is complex and federated; some units require local data control. |
| Business requirements | Delegated administration by faculty or department; strong SSO and group integration; policy templates with local exceptions; mixed-OS and server coverage; support for research and lab devices; clear data boundaries; support for shared and personal devices; transparent cost allocation. |
| Technical requirements | Hierarchical tenancy or scoped administration; group-based targeting; policy inheritance and exceptions; SSO/SCIM; API and reporting; Linux and macOS depth; server coverage; self-hosted or hybrid options; audit and data export; integration with existing service management and security tools. |
| Expected features | Departmental scoping, role-based delegation, configuration baselines, software deployment, research software packaging, Linux package support, security posture, compliance evidence, remote support, and reporting by department or cost centre. |
| Purchasing motivation | Reduce duplication across faculties, improve security consistency without removing local control, support diverse research environments, and meet audit and data-protection requirements. |
| Deployment preference | Hybrid or self-hosted is common for central or regulated data; SaaS may be accepted for some departments. Multiple deployment modes may coexist. |
| Buying risk | Central control versus faculty autonomy, integration with federated identity, cost allocation, procurement complexity, and support for niche research software. |
| What ClassGuard must prove | Delegation that respects local authority, strong group integration, Linux and macOS depth, server management, and clear tenancy and data-residency choices. |
| Priority | `PROPOSED` education expansion after school and mid-market proof. |

### SEG-06 — IT training center

| Dimension | Detail |
|---|---|
| Typical buyer | Owner, center manager, lead instructor, or small IT support team. |
| Main problems | Multiple classrooms and branches; many shared computers; students install or open distractions; each room may need different rules and software; limited technical staff; classes start and stop frequently; internet outages disrupt lessons; equipment is often old or inconsistent; low willingness to pay per computer. |
| Business requirements | Very fast setup; classroom-level control; reliable offline rules; simple per-computer cost; easy reset between classes; support for different course requirements; low training burden for staff; ability to add or remove computers without complex contracts. |
| Technical requirements | Room and branch hierarchy; shared/kiosk profiles; schedule-based policy; web allow/block; app allow/block; software installation; session cleanup; offline enforcement; simple remote commands; low agent footprint; automatic recovery after network loss; essential hardware information. |
| Expected features | Out-of-the-box classroom templates, web filtering, room groups, live status, rule delivery confirmation, software catalog for courses, basic security posture, and simple reports. |
| Purchasing motivation | Protect teaching time, reduce manual setup, keep computers usable, and control cost per classroom. |
| Deployment preference | SaaS with optional local enforcement. Self-hosted is unlikely unless required by a public customer or network constraint. |
| Buying risk | Price sensitivity, low technical capacity, and comparison with narrow classroom tools such as Guardo PC. |
| What ClassGuard must prove | Simplicity comparable to a specialist classroom tool, plus a clear reason to choose a broader platform: reliability, ownership-aware management, more platform coverage, and growth path. |
| Priority | `PROPOSED` fast-entry education segment; useful design-partner source for usability and offline behavior. |

### SEG-07 — Government and public institution

| Dimension | Detail |
|---|---|
| Typical buyer | IT department, security officer, procurement, and sometimes a data-protection officer or works council. |
| Main problems | Strict procurement and data-management rules; legacy systems; limited ability to use foreign or public cloud services; long change windows; audit and records-retention duties; distributed offices; sensitive endpoints; need to prove control and accountability; budget cycles; sometimes air-gapped networks. |
| Business requirements | Data ownership and residency; no undocumented data egress; support for on-premises or air-gapped operation; formal support and escalation; audit-ready logs; access control and segregation of duties; retention controls; accessibility and local language; vendor security evidence; clear exit and data-portability plan. |
| Technical requirements | Self-hosted deployment; offline license activation; proxy and restricted-network support; secure update process with controlled release cadence; strong RBAC and step-up authentication; SSO with government identity providers; SIEM export; backup and restore guidance; long-term version support; signed policies and agents. |
| Expected features | Full audit trail, configuration baselines, security posture, patch visibility, compliance reporting, remote administration, software deployment, and controlled update management. Advanced security, servers, and reporting are often required early. |
| Purchasing motivation | Meet legal and audit obligations, replace unsupported legacy tools, reduce operational risk, and prove accountability to oversight bodies. |
| Deployment preference | Self-hosted or hybrid; air-gapped for classified or isolated networks. SaaS only when policy explicitly allows it. |
| Buying risk | Vendor security, procurement eligibility, data-location guarantees, long support commitments, and ability to exit. Certifications and local presence may be mandatory. |
| What ClassGuard must prove | Security architecture review, deployment evidence, support commitments, product roadmap stability, and compliance with the buyer's legal and procurement requirements. Do not claim compliance without local legal review. |
| Priority | `PROPOSED` regulated-sector beachhead, but only with a realistic support and compliance plan. |

### SEG-08 — Distributed endpoint infrastructure organization

| Dimension | Detail |
|---|---|
| Typical buyer | IT operations, infrastructure, or security leader responsible for remote offices, field teams, retail, logistics, clinics, or branch networks. |
| Main problems | Devices are outside the corporate network; VPN dependency fails; intermittent connectivity; many sites with different local conditions; limited on-site IT; hardware and software visibility is incomplete; slow incident response; inconsistent security; local execution or local data storage may be required; some sites are managed by partners. |
| Business requirements | Internet-based management without VPN; local enforcement during outages; site-level visibility and delegation; efficient bandwidth use; remote troubleshooting; reliable software and policy delivery; ownership and location context; partner or regional access controls. |
| Technical requirements | Outbound-only agent connectivity where needed; offline policy and task queues; site and network-aware targeting; bandwidth and caching considerations; remote shell, file transfer, and desktop; health monitoring; resilient enrollment and recovery; multi-site reporting; proxy support. |
| Expected features | Remote device management, offline enforcement, site dashboards, automated remediation, software deployment, remote support, alerts, and compliance evidence across sites. |
| Purchasing motivation | Reduce travel and downtime, standardize remote sites, remove VPN bottlenecks, and gain a single view of a dispersed estate. |
| Deployment preference | SaaS or hybrid; self-hosted at a central data center when local execution or network boundaries require it. |
| Buying risk | Connectivity gaps, bandwidth cost, local legal constraints, partner access, and whether offline behavior is truly reliable. |
| What ClassGuard must prove | Offline behavior, clear staleness indicators, low-bandwidth operation, site-level delegation, and remote support that works without inbound network access. |
| Priority | `PROPOSED` cross-cutting priority that validates hybrid deployment and offline design. |

## 5. Cross-segment requirements

These requirements appear in multiple segments and should shape the MVP definition.

| Cross-segment need | Segments most affected | Product implication | Status |
|---|---|---|---|
| Simple first value | Small business, training center, school | Guided onboarding, templates, clear setup progress, and short time to first managed device. | `PROPOSED` |
| Mixed-OS baseline | Medium business, university, enterprise | Windows, Linux, and macOS must each pass a published baseline matrix before release. | `PROPOSED` |
| Ownership-aware privacy | School, university, medium business, distributed organization | Separate data and action rules for corporate, BYOD, shared, and kiosk devices. | `PROPOSED` |
| Deployment choice | Government, university, regulated enterprise | Real self-hosted or hybrid option, not a checkbox; documented parity and offline licensing. | `PROPOSED` |
| Offline operation | School, training center, distributed organization | Local enforcement of last valid policy, visible staleness, and safe recovery. | `PROPOSED` |
| Delegated administration | University, enterprise, distributed organization | Scoped roles and site or department separation without allowing unauthorized cross-unit control. | `PROPOSED` |
| Audit and evidence | Government, enterprise, university, medium business | Immutable audit trail, exportable reports, retention controls, and clear ownership of data. | `PROPOSED` |
| Integration and portability | Medium business, enterprise, university, government | SSO, group sync, API, webhooks, SIEM and ITSM integrations, and data export. | `PROPOSED` |
| Support fit | Small business, school, training center | Self-service guidance and responsive support in the customer's language and time zone. | `PROPOSED` |
| Migration and coexistence | Medium business, enterprise, university | Import from spreadsheets and common tools; plan for running alongside an existing UEM. | `PROPOSED` |

## 6. Recommended sequencing

This is a go-to-market and requirements-focus recommendation, not a removal of any approved segment. `PROPOSED`

| Wave | Segments | Rationale | Evidence required to proceed |
|---|---|---|---|
| Wave 1 — Design partners | Medium-sized mixed-OS organizations; schools and training centers; one regulated/public pilot | These groups expose mixed-OS, ownership, privacy, offline, and deployment constraints early. They are reachable for feedback and have concrete pain. | 8–12 active design partners; documented workflows; willingness to pay signal; privacy and security review. **Schools and training centers join Wave 1 only if the complete classroom scenario is approved** (scope document §4.1, OQ-008); otherwise they move to Wave 2. |
| Wave 2 — Commercial expansion | Small businesses; more schools and training centers; distributed SMBs; public institutions with local-data needs | Validate onboarding, support cost, pricing, self-hosted operations, and channel fit. | Repeatable onboarding, acceptable support cost, positive unit economics, referenceable customers. |
| Wave 3 — Enterprise and university | Universities and large enterprises | Requires stronger RBAC, integrations, scale evidence, certifications, and support commitments. | Scale tests, security assessment, integration coverage, enterprise support model, and migration playbook. |
| Wave 4 — Specialized and global | Regulated global enterprises, partner-managed fleets, assisted public-sector programs | Needs localization, data-residency regions, partner tooling, and formal compliance evidence. | Approved business case per region and segment; partner and compliance readiness. |

### 6.1 Segment prioritization criteria

Use these criteria to compare opportunities when resources are limited:

1. **Pain intensity** — does the segment have a costly, frequent, or compliance-driven problem? `PROPOSED`
2. **Fit with approved strategy** — does the opportunity need mixed-OS, ownership-aware, or deployment-flexible management? `PROPOSED`
3. **Ability to serve** — can ClassGuard support the segment without unapproved custom work? `PROPOSED`
4. **Time to value** — can the customer reach a useful outcome quickly? `PROPOSED`
5. **Willingness and ability to pay** — is there a budget and a clear approval path? `PROPOSED`
6. **Reference value** — will success help win other customers in the same or adjacent segment? `PROPOSED`
7. **Support cost** — can the segment be served at a sustainable cost with the planned support model? `PROPOSED`
8. **Risk** — can legal, privacy, security, and delivery risks be controlled? `PROPOSED`

## 7. Assumptions and open questions

| ID | Item | Status |
|---|---|---|
| OQ-002 | Which segment and geography are the initial beachhead? The recommendation above needs product-owner approval. | `OPEN` |
| OQ-012 | What license metric fits each segment, especially shared, kiosk, and BYOD? Per-user pricing can penalize shared-device models; per-device pricing may overcharge BYOD. | `OPEN` |
| OQ-013 | Which data-residency and tenancy options do government, universities, and regulated enterprises require? | `OPEN` |
| OQ-015 | What privacy constraints apply to schools and BYOD in target jurisdictions? Legal review is required. | `OPEN` |
| A-08 | Segment sizes and device counts in this document are planning proxies, not market facts. | `ASSUMPTION` |
| A-09 | Buyer priorities in each segment are informed hypotheses from competitor research and domain knowledge, not interview results. | `ASSUMPTION` |
| A-10 | Schools and training centers will accept a broader UEM platform if the classroom workflow is simple and the price is competitive with narrow tools. | `ASSUMPTION` — validate in pilots. |

## 8. Approval

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve the segment definitions and requirement profiles as Phase 01 working baselines. | Approve; mark as hypotheses until buyer interviews are complete. | Pending | — |
| Approve Wave 1 design-partner mix. | Medium mixed-OS organizations, schools/training centers (only with a complete classroom scenario, OQ-008), and one regulated pilot. | Pending | — |
| Approve primary and secondary research in Phase 02. | Budget and run the interviews and price tests in `PRODUCT_MISSION_AND_POSITIONING.md` §12. | Pending | — |
