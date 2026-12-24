# ClassGuard — Product Mission and Positioning

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `PRODUCT_VISION.md` (baseline AD-01 to AD-09) |
| Companion documents | `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md`, `COMPETITOR_ANALYSIS.md`, `PRODUCT_CAPABILITY_MAP.md` |

> **Status tags:** `APPROVED` = decided by the product owner; `PROPOSED` = recommended, awaiting approval; `ASSUMPTION` = temporary assumption; `OPEN` = requires clarification; `DEFERRED` = postponed. Sourced facts are marked `VERIFIED` and are not decisions.

## 1. Purpose

This document turns the product vision into a mission, a market position, a set of audience-specific messages, and a differentiation plan. It also defines what ClassGuard must not claim. It is a positioning baseline for Phase 02 requirements and later go-to-market work. It does not finalize pricing or brand identity. `PROPOSED`

## 2. Mission in operational terms

ClassGuard's mission is to give an organization one trustworthy place to manage the full working life of its endpoints, without forcing an unacceptable choice between control, privacy, and deployment location. `PROPOSED`

| Mission commitment | What the product must do | What would violate the commitment |
|---|---|---|
| Truthful coverage | Publish a tested capability matrix per operating system, release, and deployment model. Mark limitations in the UI and documentation. | Marketing "all platforms" while critical functions silently fail or are absent. |
| Safe control | Require least privilege, explicit approval for high-risk actions, audit trails, and rollback or compensating controls where possible. | A default administrator role that can run unreviewed destructive commands on every device. |
| Ownership-aware privacy | Define what data is collected and which actions are allowed for corporate, BYOD, shared, and kiosk devices. | Treating a personal phone or laptop as equivalent to a corporate desktop. |
| Operational realism | Design for intermittent connectivity, limited IT staff, controlled change windows, and air-gapped environments where promised. | Requiring permanent internet access for basic management when a self-hosted or offline mode was sold. |
| Commercial clarity | Make license metrics, support boundaries, renewals, and add-ons clear before purchase. | Charging separately for a capability required to deliver a core promise that was already sold. |

## 3. Category and frame of reference

ClassGuard competes in the category that the market calls **Unified Endpoint Management (UEM)**. The approved name for the product direction is *Universal* Endpoint Management (AD-03). The category sits between device management, endpoint security, and IT operations. Buyers compare it with:

- Cloud UEM suites such as Microsoft Intune, JumpCloud, and Miradore. `VERIFIED: S02, S03, S09, S10, S15, S16`
- Deployment-flexible UEM and endpoint tools such as ManageEngine Endpoint Central, Fleet, and Ivanti solutions. `VERIFIED: S06, S07, S08, S11, S12, S13, S30, S32, S33`
- IT-operations and patch-first platforms such as NinjaOne and Action1. `VERIFIED: S18, S20, S21, S23, S24`
- Apple-focused and expanding endpoint platforms such as Iru, formerly Kandji. `VERIFIED: S27, S28, S29`
- Narrow classroom-management tools such as Guardo PC. `VERIFIED: S01`

**Category caution.** The reference product's official site currently describes a classroom tool for blocking websites and games, not a UEM suite. ClassGuard should not define its category around Guardo. Guardo is a useful reference for a narrow, high-value education use case and for simple onboarding, but it is not the benchmark for UEM breadth. `PROPOSED` (see OQ-001)

### 3.1 Positioning map

```mermaid
quadrantChart
    title UEM positioning: breadth vs deployment flexibility
    x-axis "Cloud-only or cloud-first" --> "Self-hosted or deployment-flexible"
    y-axis "Narrow point capability" --> "Broad UEM platform"
    quadrant-1 "Broad and deployment-flexible"
    quadrant-2 "Broad but cloud-bound"
    quadrant-3 "Narrow and cloud-bound"
    quadrant-4 "Narrow but local or flexible"
    "ClassGuard target": [0.82, 0.82]
    "Microsoft Intune": [0.16, 0.86]
    "ManageEngine Endpoint Central": [0.82, 0.86]
    "Fleet": [0.78, 0.68]
    "Ivanti UEM/EPM": [0.86, 0.80]
    "JumpCloud": [0.18, 0.74]
    "NinjaOne": [0.14, 0.68]
    "Action1": [0.12, 0.48]
    "Miradore": [0.12, 0.58]
    "Iru (formerly Kandji)": [0.14, 0.70]
    "Guardo PC": [0.12, 0.16]
```

**How to read the chart.** Positions are a qualitative assessment by the author from the reviewed public sources, not a measured score. The horizontal axis shows the primary go-to-market deployment mode, not every possible option. A product can support more than one mode. The chart must be refreshed after hands-on trials. `ASSUMPTION`

The upper-right area is not empty: ManageEngine, Fleet, and Ivanti already offer broad management with self-hosted or flexible deployment. ClassGuard cannot claim "the only flexible UEM." Its differentiation must be narrower and evidence-based. The candidates, all unvalidated, are: fixed privacy limits (USP-02), deployment parity, Linux and mixed-fleet depth, transparent commercial terms, and fit for SMB, education, and public institutions. `PROPOSED`

## 4. Positioning statement

> **For** IT administrators, security administrators, and organization owners in small, medium, and large organizations, schools, universities, IT training centers, and public institutions  
> **who** must manage mixed Windows, Linux, and macOS fleets across corporate, personal, shared, and kiosk devices, and may need management data to stay in a chosen location,  
> **ClassGuard** is a **Universal Endpoint Management platform**  
> **that** provides ownership-aware enrollment, inventory, policy, security posture, monitoring, remote operations, audit, and reporting from one product, available as SaaS, self-hosted, or hybrid.  
> **Unlike** cloud-only endpoint tools, or suites tied to a single identity or productivity ecosystem,  
> **ClassGuard** is designed to make deployment location a customer choice, keep personal-device boundaries explicit, and provide predictable commercial terms. `PROPOSED`

**Conditions for using this statement externally:**

1. The named capabilities must exist in the release being sold. `PROPOSED`
2. The deployment choices must be available in the same commercial release, or the statement must name the release. `PROPOSED`
3. "Ownership-aware" must be backed by a published data and action matrix. `PROPOSED`
4. Legal review must approve claims about data location and sovereignty. `OPEN`

## 5. Ideal customer profile for initial focus

The target market is universal (AD-01). A universal target does not mean equal go-to-market investment in every segment at launch. The recommended initial focus is a **beachhead** of buyers who feel the mixed-OS, privacy, and deployment constraints most acutely and who can be served without building low-value enterprise customizations.

| Beachhead candidate | Why it fits | Evidence needed | Status |
|---|---|---|---|
| Mid-sized organizations with mixed Windows/Linux/macOS fleets, 100–2,000 endpoints | Enough complexity to need UEM; not enough staff for multiple specialist tools; may need self-hosted or hybrid. | Interview evidence, willingness to pay, current tool spend. | `PROPOSED` |
| Schools, universities, and IT training centers | Shared and kiosk devices, tight budgets, privacy duties for minors, classroom web-control needs, and low tolerance for complexity. | Pilot evidence; procurement constraints; student-data review. | `PROPOSED` |
| Public institutions and regulated organizations that require local data or air-gapped operation | Deployment flexibility solves a hard constraint that cloud-only tools cannot solve. | Legal and procurement validation; pilot in a controlled environment. | `PROPOSED` |
| Distributed SMBs with remote or multi-site endpoints | Cloud or hybrid management is a direct operational need; no VPN-dependent tools. | Willingness to pay per device and support expectations. | `PROPOSED` |

Large enterprises remain in scope, but they should be served as the product matures, with mature RBAC, integrations, scale evidence, and support commitments. Selling enterprise-wide replacement before those exist is a high delivery risk. `PROPOSED`

## 6. Market position by segment

| Segment | Primary positioning emphasis | Message to avoid | Status |
|---|---|---|---|
| Small business | "One simple console for your computers; start quickly, pay for what you manage." | "Enterprise-grade complexity included." | `PROPOSED` |
| Medium-sized business | "Replace manual scripts and scattered tools across your mixed fleet without a six-month project." | "Rip and replace everything on day one." | `PROPOSED` |
| Enterprise | "A deployment-flexible control plane with granular delegation, audit, integrations, and scale." | "We do everything Intune does." | `PROPOSED` |
| Schools | "Manage shared and student devices, enforce learning-only browsing where needed, protect student privacy." | "Monitor everything students do." | `PROPOSED` |
| Universities | "Manage departmental diversity — Windows, Linux, macOS, shared labs, and personal devices — with local control." | "One central team must control every faculty decision." | `PROPOSED` |
| IT training centers | "Keep lab computers ready, consistent, and restricted to approved learning resources, even when the internet fails." | "A consumer parental-control tool." | `PROPOSED` |
| Government and public institutions | "Keep management data and execution inside your approved boundary, with audit-ready records." | "Cloud-first by default." | `PROPOSED` |
| Distributed organizations | "Manage devices wherever they are, without depending on a corporate network." | "VPN required." | `PROPOSED` |

## 7. Messaging pillars

Each pillar must be supported by product evidence before external use.

| Pillar | Customer promise | Proof points required | Claim risk if unsupported |
|---|---|---|---|
| One place for the mixed fleet | "See and manage Windows, Linux, and macOS endpoints from one control plane." | Tested feature matrix; single inventory model; consistent policy and audit across operating systems. | High — competing suites already make this claim; gaps are easy to expose. |
| Deployment on your terms | "Run in our cloud, in your data center, or across both." | Production SaaS; self-hosted release; hybrid design; parity statement; backup and upgrade guidance. | High — "hybrid" is often used loosely. |
| Privacy by ownership | "Manage the device without claiming the person." | Published ownership model; data minimisation; selective wipe; user-visible agent behavior. | Medium — legal and trust risk if claimed before design is proven. |
| Operations with guardrails | "Change at scale without losing control." | Approval, staged rollout, effective-policy view, rollback, complete audit trail. | Medium — requires evidence of reliability at scale. |
| Predictable commercial terms | "Pay for what you manage; know what is included." | Public metric, price list, support boundaries, renewal terms, education/public-sector policy. | Medium — must align with actual cost to serve. |
| Built for public institutions and schools | "Meet the constraints of public and education environments." | Data-residency options, procurement documents, accessibility, retention controls, local support. | High — certification and legal claims need proof. |

## 8. Differentiation strategy

### 8.1 Where ClassGuard should compete

1. **Deployment-flexible core, not cloud-only with exceptions.** The product must make SaaS, self-hosted, and hybrid a real choice for the core management functions. `PROPOSED`
2. **Ownership-aware privacy.** Corporate, BYOD, shared, and kiosk models must have distinct enrollment, data-collection, action, and offboarding rules. This is a required product capability. It is not unique in itself, because competitors already manage personal and organization-owned devices differently (`VERIFIED: S02, S03, S25`). Only the narrower idea in USP-02, limits that no administrator can switch on, may differentiate, and it is an untested hypothesis. `ASSUMPTION`
3. **Linux-first class coverage.** Linux should not be a checkbox. It must cover the daily operational jobs that competing products often leave to scripts. `PROPOSED`
4. **Mid-market usability with enterprise controls.** The product must be operable by a small team and still support delegated administration, approval, and audit. `PROPOSED`
5. **Transparent commercial model.** A per-device subscription with clear editions and no mandatory productivity-suite bundle is a strong fit for SMB, education, and public buyers. `PROPOSED`
6. **Regional fit.** Initial priorities should include languages, payment methods, support hours, and data-location needs for the chosen launch regions. `PROPOSED`

### 8.2 Where ClassGuard should not compete head-on

| Competitor strength | Recommended response | Status |
|---|---|---|
| Microsoft Intune is bundled with Microsoft 365 and tied to Entra ID. | Do not attack Microsoft ecosystems directly. Win where the identity suite is absent, mixed, too costly, or where self-hosted/air-gapped control is required. | `PROPOSED` |
| ManageEngine Endpoint Central has broad UEM and on-premises depth at low per-endpoint prices. | Do not compete only on price or feature count. Test whether ClassGuard can compete on fixed privacy limits (USP-02), deployment parity, usability, support experience, and transparent packaging. | `PROPOSED` |
| Fleet is open source, API-first, and has strong technical trust. | Do not copy its open-source model by default. Test whether ClassGuard can compete on commercial usability, supported SMB/education onboarding, fixed privacy limits (USP-02), and predictable support; integrate rather than dismiss. | `PROPOSED` |
| JumpCloud combines identity and device management. | Do not become an identity provider. Integrate with identity providers and position ClassGuard as the endpoint control plane. | `PROPOSED` |
| NinjaOne and Action1 offer strong patch and IT-operations workflows. | Do not position ClassGuard as an RMM or patch-only tool. Integrate with ITSM and security tools; match the core operational workflows first. | `PROPOSED` |
| Guardo PC has a simple classroom web-blocking offer at a low local price. | Treat it as an adjacent product and a lesson in simplicity, not as the definition of ClassGuard. Do not dismiss the education need; offer a broader UEM platform where web control is one capability among many. | `PROPOSED` |
| Iru and other Apple-centric products have deep Apple workflows. | Match baseline Apple management first; differentiate with mixed-OS and deployment flexibility, not with Apple-only claims. | `PROPOSED` |

## 9. Competitive alternatives and buying criteria

Buyers do not compare only against UEM products. They compare against:

- Doing nothing beyond manual scripts, local administrator accounts, and spreadsheets. `PROPOSED`
- Using operating-system-native tools and free tiers. `PROPOSED`
- Buying a bundle from their identity or productivity vendor. `PROPOSED`
- Adding a point tool for one pain, such as patching, remote support, or web filtering. `PROPOSED`
- Using an open-source tool with internal engineering effort. `PROPOSED`

The most important buying criteria to influence are:

1. Does it manage our actual operating systems and versions, with the functions we need? `ASSUMPTION`
2. Can it run in the location our policy requires? `ASSUMPTION`
3. Can we protect personal data on BYOD and shared devices? `ASSUMPTION`
4. Can a small team operate it without a long implementation? `ASSUMPTION`
5. Is the total cost, including add-ons and support, predictable? `ASSUMPTION`
6. Can we trust the agent, the vendor, and the update process? `ASSUMPTION`

These criteria must be tested through interviews in Phase 02. They are not validated purchase drivers yet. `OPEN`

## 10. Brand and naming considerations

- "ClassGuard" suggests education and protection. That can help in schools but may make enterprise buyers question whether the product is a serious UEM platform. `ASSUMPTION`
- The name must be checked for trademark, domain, and existing-product conflicts in target markets before brand investment. `OPEN` (OQ-017)
- The brand should avoid visual or verbal similarity to Guardo or any named competitor. This follows the no-copy rule in the Phase 01 brief, which applies whatever is decided about Guardo's role (AD-06). `APPROVED`
- Product messaging for enterprise and public-sector buyers should lead with the UEM category and platform scope, then show education as one supported market. `PROPOSED`
- The brand should not promise "complete protection" or "total control," because endpoint management cannot guarantee security against all threats. `PROPOSED`

## 11. What ClassGuard must not claim

| Prohibited claim | Why | Alternative |
|---|---|---|
| "Replaces antivirus/EDR" | Not in scope for MVP or Release 2 without a separate approved security strategy. | "Coordinates with your endpoint security tools and reports posture." |
| "100% tamper-proof" | Absolute security claims are not credible and cannot be proven. | "Designed to resist common user bypasses; tested against defined threats." |
| "Works identically on every OS" | Platform APIs and management models differ. | "Same tasks, with a published capability matrix by OS." |
| "Runs fully offline indefinitely" | Policy expiry, clock, revocation, and updates create limits. | "Enforces the last valid policy for a defined period and reports staleness." |
| "AI-powered autonomous IT" | AI automation is not committed in the approved scope. | "Rule-based automation with approval and audit; AI under evaluation." |
| "GDPR/HIPAA/ISO certified" | A product is not certified in the way this phrasing suggests; scope and legal basis matter. | "Supports controls that help customers meet their obligations; independent assessments are listed in the trust center." |
| "The only UEM with self-hosting" | Competitors already offer self-hosted or flexible deployment. | "A deployment-flexible UEM with a documented parity plan." |
| "Direct Guardo replacement for all needs" | Guardo's published scope is narrower than UEM. | "A broader UEM platform for organizations that outgrow single-purpose tools." |

## 12. Positioning validation plan

Phase 02 should test the positioning with a small, diverse buyer panel before public launch claims are fixed.

| Test | Method | Decision it informs | Status |
|---|---|---|---|
| Segment priority | 15–25 interviews across SMB, education, public sector, and enterprise IT. | Beachhead choice and message order. | `PROPOSED` |
| Deployment demand | Questions on data-location constraints, air-gap needs, and willingness to operate self-hosted software. | MVP deployment scope and self-hosted investment. | `PROPOSED` |
| Privacy value | Questions on BYOD rules, works councils, student privacy, and current collection practices. | Ownership-model data matrix and privacy requirements. | `PROPOSED` |
| Price sensitivity | Van Westendorp-style questions and feature-bundle comparisons without publishing a price. | Packaging and price direction. | `PROPOSED` |
| Message comprehension | Show positioning statements and ask buyers to restate the product category and value. | Whether "UEM" or a more specific category phrase performs better. | `PROPOSED` |
| Replacement barriers | Current tools, switching costs, migration needs, and must-have integrations. | Migration scope and partnership strategy. | `PROPOSED` |

These tests require product-owner approval of budget and participant access. No field research has been done in Phase 01 beyond desk research. `OPEN`

## 13. Assumptions and open items

| Item | Statement | Status |
|---|---|---|
| Market assumptions | Demand for deployment flexibility, ownership-aware privacy, and transparent pricing is not yet validated with buyers. | `ASSUMPTION` |
| Guardo reference | The brief calls Guardo a UEM product; the reviewed site positions it as a classroom web/game blocker. Confirm the intended reference. | `OPEN` (OQ-001) |
| Beachhead | The recommended focus segments are proposals, not approved exclusions of other segments. | `PROPOSED` |
| Pricing | No price is approved. All public competitor prices are benchmarks, not ClassGuard prices. | `OPEN` |
| Claims | External messaging must not use the candidate USPs until the evidence in `PRODUCT_VISION.md` exists. | `PROPOSED` |

## 14. Approval record

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve mission and positioning statement as the Phase 01 baseline | Approve with the caveats in §10 and §11. | Pending | — |
| Approve initial beachhead focus | Mixed-OS mid-market, education, public institutions needing local control, and distributed SMBs. | Pending | — |
| Approve validation plan for Phase 02 | Run interviews and price tests before public positioning is fixed. | Pending | — |
