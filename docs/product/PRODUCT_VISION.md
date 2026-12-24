# ClassGuard — Product Vision

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Audience | Product owner, executive sponsors, product, architecture, security, commercial teams |
| Related documents | `PRODUCT_MISSION_AND_POSITIONING.md`, `PRODUCT_CAPABILITY_MAP.md`, `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` |

> **Status tags used in this document.** `APPROVED` = explicitly decided by the product owner. `PROPOSED` = recommended but awaiting approval. `ASSUMPTION` = temporary assumption. `OPEN` = requires clarification. `DEFERRED` = intentionally postponed. Sourced facts are marked `VERIFIED` and are not decisions.

## 1. Purpose

This document defines the long-term intent, boundaries, principles, and strategic objectives of **ClassGuard**. It gives every later phase one stable reference for what the product is meant to become, what it must not become, and how success will be judged.

This is a discovery document. It does not select an architecture, technology stack, hosting provider, or implementation approach. `APPROVED`

## 2. Phase 01 baseline

The following items form the Phase 01 baseline. Items marked `APPROVED` are fixed product-owner decisions; items marked `PROPOSED` await confirmation. Later documents refer to these identifiers.

| ID | Decision | Status | Source | Date |
|---|---|---|---|---|
| AD-01 | Target market is universal: small businesses, medium-sized businesses, enterprises, schools, universities, IT training centers, government and public institutions, and organizations with distributed endpoint infrastructure. | `APPROVED` | Phase 01 brief | Not recorded |
| AD-02 | Deployment strategy is hybrid: cloud SaaS, self-hosted/on-premise, and hybrid cloud plus local infrastructure. The product should aim to keep a shared application codebase across deployment models. | `APPROVED` | Phase 01 brief | Not recorded |
| AD-03 | Product direction is a Universal Endpoint Management platform. Core responsibilities are centralized device management, endpoint security, application management, web filtering, policy management, device monitoring, remote administration, software deployment, compliance management, and automation. | `APPROVED` | Phase 01 brief | Not recorded |
| AD-04 | Long-term device scope includes desktops/laptops (Windows, Linux, macOS), servers (Windows Server, Linux Server), mobile (Android, iOS/iPadOS), and future IoT where commercially and technically feasible. Initial implementation focus is Windows, Linux, and macOS endpoints. | `APPROVED` | Phase 01 brief | Not recorded |
| AD-05 | Ownership models are corporate-owned, BYOD, shared, and kiosk. Each model must eventually have different management permissions and privacy boundaries. | `PROPOSED` | Phase 01 brief §3.5. Not in the later lists of approved decisions; the latest Product Owner brief keeps it `PROPOSED` (OQ-032). | Not recorded |
| AD-06 | Guardo PC at `https://guardo.uz/#features` is the reference product named in the Phase 01 brief. Its role as the main benchmark is not confirmed. In any case, ClassGuard must analyze its positioning but must not copy its branding, UI, implementation, or proprietary features. | `OPEN` | Phase 01 brief. The finalization brief of 2026-12-24 lists the benchmark role as `OPEN` (OQ-001). | Not recorded |
| AD-07 | Proposed release frame: MVP (Windows, Linux, macOS desktop/laptop), Release 2 (advanced endpoint management, software deployment, server management, additional security), Release 3 (Android and iOS/iPadOS), Release 4 (IoT and Edge). Stages are proposed, not rigid commitments. | `PROPOSED` | Phase 01 brief, which describes the stages as proposed, not as commitments | Not recorded |
| AD-08 | Phase 01 is documentation-only. It must not create application code, projects, agents, migrations, containers, APIs, production configuration, or commits. | `APPROVED` | Phase 01 brief | Not recorded |
| AD-09 | The eight customer groups listed in AD-01 are all in scope. No segment is excluded at the product-definition level. | `APPROVED` | Phase 01 brief | Not recorded |
| AD-10 | Initial team size is one developer. | `APPROVED` | Product Owner brief "Phase 01 Product Owner Decisions & Finalization" | Recorded 2026-12-24 |
| AD-11 | The development model is solo development. | `APPROVED` | Product Owner brief "Phase 01 Product Owner Decisions & Finalization" | Recorded 2026-12-24 |
| AD-12 | Claude Ultra is the AI development assistant. It is a development resource, not a monetary budget. | `APPROVED` | Product Owner brief "Phase 01 Product Owner Decisions & Finalization" | Recorded 2026-12-24 |

"Recorded" is the date on which the decision was written down here. The approval dates of the earlier decisions are not known.

**Vision and first implementation are separate.** AD-10 to AD-12 limit the speed and size of the first implementation. They do not reduce the long-term scope in AD-01 to AD-04 and AD-09.

## 3. What ClassGuard is — and what it is not

| ClassGuard IS (target state) | ClassGuard IS NOT (near-term non-goal) |
|---|---|
| A commercial UEM platform for mixed-OS endpoints, with one control plane and ownership-aware management. `PROPOSED` | A single-purpose website blocker, classroom control tool, or parental-control product. `PROPOSED` |
| A deployment-flexible product available as SaaS, self-hosted, and hybrid, with documented differences where full parity is not practical. `PROPOSED` | A cloud-only product with an occasional on-premise copy. `PROPOSED` |
| A system of record for device identity, ownership, configuration state, policy state, security posture, and lifecycle events. `PROPOSED` | An identity provider or replacement for Microsoft Entra ID, Okta, Google Workspace, or an HR system. `PROPOSED` |
| A policy and operations layer that coordinates operating-system capabilities and selected third-party security tools. `PROPOSED` | A full endpoint detection and response (EDR) or security operations center (SOC) product in MVP or Release 2. `PROPOSED` |
| A product that supports corporate, BYOD, shared, and kiosk ownership with explicit privacy boundaries. `PROPOSED` | A surveillance product that collects personal content without a defined purpose, consent basis, or retention limit. `PROPOSED` |
| A platform for endpoints and, later, servers, mobile devices, and selected IoT/edge use cases. `PROPOSED` | A network management, ZTNA, backup, PSA, or full IT service management suite. `DEFERRED` |
| A product designed first for reliable day-to-day endpoint administration, with advanced security and automation added in controlled stages. `PROPOSED` | An "all features on day one" platform or an AI-first product with unverified automation. `PROPOSED` |
| A commercial product with transparent licensing, documented support boundaries, and customer data portability. `PROPOSED` | A services business that delivers one-off custom software for each customer. `PROPOSED` |

**Boundary rule:** any request outside the left column needs an approved scope change and a new risk review. `PROPOSED`

## 4. Product vision

> **To make professional endpoint management available to every organization — regardless of its size, device mix, or where its data must live.**

The intended outcome is that a two-person IT team in a school, a growing business with a mixed fleet, and a regulated public institution can all use the same class of trusted management capability. They should not need to choose between a product they can operate and a product that respects their legal and operational constraints. `PROPOSED`

## 5. Product mission

> **Build one trustworthy UEM platform that helps organizations discover, secure, configure, and support managed endpoints from one place, with deployment choices that respect data sovereignty and ownership boundaries.**

The mission has four commitments:

1. **Truthful coverage** — every supported platform, feature, and deployment mode is backed by a tested capability matrix and clear limitations. `PROPOSED`
2. **Safe control** — powerful actions are permissioned, auditable, reversible where possible, and protected against abuse. `PROPOSED`
3. **Ownership-aware privacy** — the rights of the organization and the rights of the device user are defined separately for each ownership model. `PROPOSED`
4. **Operational realism** — the product works for teams with limited staff and for organizations with strict change control. `PROPOSED`

## 6. Positioning statement

**For** IT administrators, security administrators, and organization owners in small, medium, and large organizations, schools, universities, training centers, and public institutions,  
**who** must manage mixed Windows, Linux, and macOS fleets across corporate, personal, shared, and kiosk devices,  
**ClassGuard** is a **Universal Endpoint Management platform**  
**that** provides asset, configuration, policy, security-posture, monitoring, and remote-operations control from one product, and can run as cloud SaaS, self-hosted, or hybrid.  
**Unlike** cloud-only endpoint tools, or suites that depend on a specific identity or productivity ecosystem,  
**ClassGuard** is designed around deployment choice, ownership-aware privacy, and transparent commercial terms. `PROPOSED`

Positioning must be validated with target buyers before public use. The category label "UEM" must be earned by delivered capability, not by messaging alone. `OPEN`

## 7. Core value proposition

ClassGuard must create measurable value in six areas.

| Value area | Customer problem | Intended outcome | Primary beneficiaries |
|---|---|---|---|
| Administrative efficiency | IT teams manage devices with spreadsheets, scripts, multiple consoles, and manual checks. | One place to see, configure, secure, and act on a device; fewer manual steps per lifecycle event. | IT administrators, organization owners |
| Security and compliance | Teams cannot prove that devices meet baseline controls or that access is controlled and logged. | Continuous posture visibility, enforceable baselines, and audit-ready evidence. | Security administrators, auditors, organization owners |
| Distributed-fleet control | Devices operate outside the office network, so domain-based and VPN-dependent management fails. | Management over the internet, with local enforcement and recovery when connectivity is lost. | IT administrators, distributed organizations |
| Privacy and ownership boundaries | BYOD and shared devices create legal and trust risk if IT can see everything. | Management scope that changes by ownership model, with user transparency and selective removal. | End users, privacy and legal teams, IT administrators |
| Data sovereignty and deployment fit | Regulated organizations cannot send management data to a vendor cloud, or must retain local execution. | SaaS, self-hosted, and hybrid choices with documented data and support responsibilities. | Government, public institutions, regulated enterprises |
| Commercial predictability and support | Licensing is opaque, tied to bundles, or costs more than the value for SMB and education buyers. | Clear metrics, predictable renewal, and support fit for the customer's maturity. | Organization owners, procurement, education and public-sector buyers |

## 8. Candidate unique selling propositions

These are **candidate** differentiators. They are not approved marketing claims until evidence exists and the product is tested against the full competitor set.

| ID | Candidate differentiator | Customer value | Evidence required before use | Status |
|---|---|---|---|---|
| USP-01 | Deployment choice without second-class core features | Customers can start on SaaS and move to self-hosted or hybrid without changing ownership boundaries or relearning the product. | Published parity matrix; same-release regression tests for each deployment model; migration guide. | `PROPOSED` |
| USP-02 | Fixed privacy limits by ownership model, including desktops | Certain actions and data collection are never available on personal devices, and no administrator can switch them on. | Documented data boundary per ownership model; selective removal tested; privacy review; **buyer research showing that this matters**; comparison with Intune, NinjaOne, and platform-native controls. | `ASSUMPTION` — unvalidated hypothesis. Managing personal and organization-owned devices differently is **not** unique: Intune and NinjaOne already do so (`VERIFIED: S02, S03, S25`). |
| USP-03 | Strong Linux endpoint and server coverage | Organizations with Linux desktops and servers avoid a separate tool or an "unsupported" platform. | Feature-by-feature Linux matrix; supported-distribution list; server use cases tested. | `PROPOSED` |
| USP-04 | Data sovereignty and air-gapped operation | Public institutions and regulated customers keep management data and control inside approved boundaries. | Self-hosted and air-gapped deployments; offline licensing; no undocumented egress; security review. | `PROPOSED` |
| USP-05 | Transparent per-device commercial model for SMB and education | Buyers can forecast cost and pay for what they manage, without a mandatory productivity-suite bundle. | Published price list; trial and education/public-sector policy; no hidden add-on dependency for core claims. | `PROPOSED` |
| USP-06 | Local language and local support for target regions | Schools and public institutions get support in the languages and time zones they operate in. | Confirmed language list, support hours, local partners, and measurable response targets. | `PROPOSED` |
| USP-07 | Mixed-fleet security operations without a Microsoft/Google lock-in | Mid-market teams get a consistent control plane even when identity and productivity vendors vary. | Tested identity-provider integrations; policy parity; no feature that requires one identity vendor. | `PROPOSED` |

**Rule:** Do not claim "unlimited," "100% coverage," "all platforms," "real-time," or "offline" without a definition and a test condition. `PROPOSED`

## 9. Long-term strategic objectives

| Horizon | Objective | Why it matters | Example evidence of progress |
|---|---|---|---|
| H1 — Core product (MVP to Release 2) | Deliver a dependable core for mixed-OS desktop and laptop management, with ownership-aware controls, audit, and at least one production-grade deployment choice. | Trust is lost faster through unreliable core features than through missing advanced features. | Stable enrollment, inventory, policy, monitoring, remote action, audit, and upgrade paths on all three MVP operating systems. |
| H1 | Prove deployment flexibility in production, not in a slide. | Deployment choice is central to the strategy and to regulated-sector credibility. | SaaS in production; self-hosted design-partner deployments; documented parity and upgrade process. |
| H2 — Depth and scale (Release 2 to Release 3) | Add software deployment, advanced security controls, compliance workflows, automation, server management, and mobile management. | Buyers consolidate tools only when the platform covers the daily work of more than one team. | Measured reductions in manual steps and tool count; successful multi-site rollouts; mobile enrollment at scale. |
| H2 | Build an integration and automation ecosystem. | Customers need the platform to fit their identity, ITSM, SIEM, and reporting systems. | Public API, webhooks, supported integrations, and documented data export. |
| H3 — Platform extension (Release 3 onward) | Extend into selected IoT and edge scenarios only after a separate feasibility and business-case gate. | IoT has different protocols, safety expectations, and commercial models; premature entry would distract from the core. | Approved business case, reference designs, support model, and certification plan before development commitment. |
| H3 | Earn trust in regulated and public-sector markets. | Certifications and audit evidence are buying requirements, not marketing extras. | Independent security assessments, published trust materials, and region-appropriate data residency options. |
| Continuous | Keep the product usable by a small IT team while adding enterprise controls. | The universal market promise fails if enterprise depth makes the product hard to adopt. | Onboarding time, task completion, support load, and feature-discovery metrics tracked by segment. |

No calendar dates are committed in Phase 01. Release dates require estimates from Phase 02 and later architecture work. `OPEN`

## 10. Product principles

These principles guide trade-offs when requirements conflict.

| ID | Principle | Practical meaning | Status |
|---|---|---|---|
| PP-01 | The customer owns its data. | The customer can export its data and is not locked in by opaque formats or contract terms. Vendor access is limited and auditable. | `PROPOSED` |
| PP-02 | Privacy is set by ownership, not by administrator convenience. | BYOD and shared-device data collection is minimised, explained to the user, and separated from corporate data. | `PROPOSED` |
| PP-03 | Least privilege applies to administrators and to the platform. | No standing "do anything" role by default; high-risk actions need explicit permission, and support access needs consent and logging. | `PROPOSED` |
| PP-04 | No silent capability loss across deployment models. | If a feature is not available in a deployment mode, the product states it before purchase and in the UI. No hidden "cloud-only" behavior in a self-hosted core claim. | `PROPOSED` |
| PP-05 | Security is a release gate, not a later hardening task. | Threat model, secure update path, secrets handling, tenant isolation tests, and abuse cases are part of definition of done. | `PROPOSED` |
| PP-06 | Change is staged, observable, and reversible where the platform allows. | Policy, software, and automation rollouts support targeting, approval, phased deployment, and rollback or compensating action. | `PROPOSED` |
| PP-07 | Offline resilience must be explicit. | Devices keep enforcing the last valid policy within defined limits; the product shows when a device is stale and when an action cannot be guaranteed. | `PROPOSED` |
| PP-08 | The agent is visible and explainable. | End users and auditors can see what the agent manages, what it collects, and what it does not collect. | `PROPOSED` |
| PP-09 | Simple by default, powerful on demand. | Core tasks are usable by a small IT team; advanced controls are progressively disclosed, not removed. | `PROPOSED` |
| PP-10 | Open interfaces and portability. | Supported APIs, export formats, and integration points avoid forced lock-in to ClassGuard or to a third-party ecosystem. | `PROPOSED` |
| PP-11 | Evidence over claims. | A platform or feature is "supported" only when it has a capability matrix, test evidence, and documented limitations. | `PROPOSED` |
| PP-12 | Scope discipline before feature breadth. | No advanced domain starts at the cost of core reliability, security, or support quality. | `PROPOSED` |

## 11. Success measures

Phase 01 does not set numerical targets. It defines the measures that Phase 02 must turn into baselines and targets. `OPEN`

| Dimension | Measures |
|---|---|
| Reliability | Device check-in success, policy delivery success, rollback success, agent crash rate, service availability, mean time to recover. |
| Time to value | Time to install first agent, enroll first site, apply first policy, produce first audit export, complete first remote fix. |
| Security | Percentage of managed devices meeting baseline, time to remediate critical findings, high-risk action approval rate, security incidents caused by the platform. |
| Privacy | Percentage of BYOD devices with verified management scope, data access requests resolved, privacy exceptions, complaints. |
| Adoption and retention | Active administrators per tenant, devices under active policy, renewal rate, expansion by site or module, support ticket volume. |
| Commercial | Trial-to-paid conversion, cost to serve per device, gross margin, support cost per tenant, price realization by segment. |
| Ecosystem | API adoption, integration usage, data-export success, number of manual steps replaced. |

## 12. Scope boundaries

### 12.1 Minimum viable scope direction

The MVP should prove one trustworthy core: identity and access, tenant and site structure, ownership-aware enrollment, inventory, baseline policy, baseline security posture, monitoring, remote commands/scripts, audit, reporting, and the licensing and lifecycle foundation. It should target Windows, Linux, and macOS endpoints as approved in AD-04; the release frame in AD-07 is `PROPOSED`. All MVP content is `PROPOSED` until the product owner approves `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md`.

### 12.2 Explicitly deferred from the first release

- Mobile device management for Android and iOS/iPadOS. `DEFERRED` to the Release 3 gate.
- IoT, sensor, gateway, and industrial device management. `DEFERRED` to the Release 4 gate.
- Full EDR, SOC service, managed detection, and incident-response services. `DEFERRED`; integrations may be considered earlier.
- Identity provider or directory replacement. `DEFERRED`.
- Network access control, ZTNA, and full network management. `DEFERRED`.
- Backup, PSA, ticketing, and full IT service management. `DEFERRED`.
- OS imaging and large-scale operating-system deployment. `DEFERRED` pending a separate use-case review.
- Industrial safety certification and specialized regulated vertical features. `DEFERRED`.
- Unverified AI-driven autonomous remediation. `DEFERRED`.

## 13. Assumptions

| ID | Assumption | Impact if wrong | Status |
|---|---|---|---|
| A-01 | Customers value deployment flexibility enough to choose it as a purchase criterion, not only as a compliance checkbox. | The hybrid strategy would increase cost without adding pricing power; positioning must change. | `ASSUMPTION` — validate in Phase 02 discovery. |
| A-02 | A shared application codebase can support SaaS, self-hosted, and hybrid without creating an unsustainable parity burden. | Deployment-specific forks would increase cost and risk; the architecture phase must confirm a viable boundary. | `ASSUMPTION` — architecture feasibility required. |
| A-03 | SMB and education buyers will pay for reliable management even when a narrower free or low-cost tool exists. | The commercial model must be reworked; "cheap Guardo alternative" positioning would be weak. | `ASSUMPTION` — validate with interviews and price tests. |
| A-04 | Organizations will accept an agent on managed endpoints if its behavior is transparent and its resource use is low. | Agentless or lighter deployment options would need earlier consideration. | `ASSUMPTION` — validate with design partners. |
| A-05 | Third-party identity providers and endpoint-security tools can be integrated instead of replaced. | The product scope would expand materially into IAM or EDR, changing the business case. | `ASSUMPTION` — confirm integration requirements in Phase 02. |
| A-06 | The Guardo PC site at `guardo.uz` is the intended reference, even though its current public scope is narrower than the brief's description. | If another product is intended, the competitive analysis must be redone. | `ASSUMPTION` — see OQ-001. |
| A-07 | At least one initial target geography can be served with local language and support before global expansion. | A global-first launch would add cost and operational complexity. | `ASSUMPTION` — requires product-owner decision. |

## 14. Traceability and change control

- Any change to AD-01 through AD-12 requires explicit product-owner approval and a new baseline version. `PROPOSED`
- Any proposed change to release content must update `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md`, `PRODUCT_CAPABILITY_MAP.md`, `PRODUCT_RISKS.md`, and the traceability table in `PHASE_01_DISCOVERY_REPORT.md`. `PROPOSED`
- Assumptions are not promoted to decisions by appearing in several documents. A promotion needs an explicit approval record. `APPROVED`

## 15. Open items linked to other documents

The open questions listed in `OPEN_QUESTIONS.md` are part of this vision baseline. The most material items for the vision are:

- Whether the reference product is correctly identified and whether ClassGuard should position as an adjacent expansion rather than a direct replacement. `OPEN` (OQ-001)
- Which customer segment and geography will be the initial commercial beachhead. `OPEN` (OQ-002)
- Which deployment model is required at MVP general availability. `OPEN` (OQ-003)
- Which operating-system versions and capability levels define "supported" for each release. `OPEN` (OQ-005)
- Which endpoint-security capabilities ClassGuard will build versus integrate. `OPEN` (OQ-007)

## 16. Document approval

This document is not final until the product owner resolves the `OPEN` items that affect the vision and approves the `PROPOSED` principles and candidate differentiators. No approval is implied by this draft. `OPEN`
