# ClassGuard — Product Risks

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | All Phase 01 documents |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. Ratings are expert judgment without quantitative data (`ASSUMPTION`). Mitigations are `PROPOSED`. Facts are `VERIFIED: Sxx`.

## 1. Rating method

| Level | Likelihood | Impact |
|---|---|---|
| **H** | Expected unless action is taken | Threatens the product, the company, or customers' safety |
| **M** | Plausible | Delays a release or loses a segment |
| **L** | Unlikely | Can be absorbed |

**Priority:** *Critical* = H/H. *High* = one H and one M. *Medium* = M/M or H with L. *Low* = the rest. Likelihood is judged for the period from Phase 02 until twelve months after the first general release. `PROPOSED` Owners are roles. The team is one developer (AD-10), so most of these roles have no separate person today. **Named owners are not assigned**; this needs a Product Owner decision. `OPEN`

## 2. The risks that matter most

| ID | Why it leads the list |
|---|---|
| RSK-01 | The approved ambition covers eight segments, three deployment models, and four device classes. Trying to serve all of them at once is the most likely way to fail. |
| RSK-26 | One developer builds, secures, operates, and supports the product. There is no replacement. |
| RSK-13 | A UEM platform can run code on every customer device. If it is compromised, every customer is compromised. |
| RSK-14 | One faulty agent or policy update can disable thousands of computers at once. |
| RSK-08 | Apple and Google decide what a management product may do, and their approval is outside our control. |
| RSK-05 | Microsoft is moving more endpoint features into bundles that many customers already pay for. |

## 3. Risk register

### 3.1 Product risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-01 | **Scope overload.** The universal strategy is far larger than one developer can build at once (AD-10). | H | H | Critical | One beachhead (OQ-002); release gates; cut order in scope document §3.3; three R2 waves; small first step (scope document §3.7) | MVP list grows; P0 items slip | Product Owner |
| RSK-02 | **MVP fails to satisfy its first buyers**, because patching, deployment, and web filtering come later. | M | H | High | Education decision (OQ-008); honest positioning; design partners who accept the scope; R2.1 follows directly | Trials end with "missing feature" | Product Manager |
| RSK-03 | **Simplicity is lost** while adding enterprise controls. | M | M | Medium | PP-09; usability tests with UP-01 and UP-04 in each release | First setup needs support | Product Design |
| RSK-04 | **Personas and needs are wrong**, because no interviews have taken place. | H | M | High | Interviews before the SRS is fixed; keep hypotheses labeled | Interviews contradict documents | Business Analyst |

### 3.2 Market risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-05 | **Bundling pressure.** Microsoft states that from July 2026 Remote Help, Advanced Analytics, and Intune Plan 2 features move into Microsoft 365 E3, with further modules in E5. `VERIFIED: S05` | H | M | High | Avoid Microsoft-centered customers; target mixed estates, education, and self-hosting needs | Prospects answer "we already have Intune" | Commercial Lead |
| RSK-06 | **Price squeeze** between free tiers, low-cost suites (from $1.32 per endpoint), and local tools (5,000 UZS per computer). `VERIFIED: S01, S06, S15, S18` | H | M | High | Price tests; local price levels; control of support cost; compete on value | Discounts decide deals | Commercial Lead |
| RSK-07 | **Weak differentiation.** Endpoint Central, Fleet, and Ivanti already offer deployment choice. `VERIFIED: S06, S12, S32` | M | H | High | Test the narrowed USP-02 with buyers; prove usability; avoid "only" claims | Buyers cannot repeat the difference | Product Manager |

### 3.3 Technical and cross-platform risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-08 | **Platform-owner dependency.** Apple grants the vendor certificate on request; Google controls Android access and quotas. `VERIFIED: S35, S39, S40` | M | H | High | Apply early; ensure the legal entity qualifies; keep a visibility-only fallback for macOS | Application unanswered or rejected | Product Owner |
| RSK-09 | **Platform rules change.** Apple has already removed older update commands in favor of a newer method. `VERIFIED: S36` | H | M | High | Track beta releases; build on current methods only; reserve capacity for each OS release | Failures on beta versions | Engineering Lead |
| RSK-10 | **Uneven OS depth.** Linux variety and macOS limits create gaps against the promise of one console. | H | M | High | Published matrix (PP-11); short distribution list; "not supported" shown in the console | Growing number of special cases | Product Architect |
| RSK-11 | **Conflict with existing management.** Windows accepts one management server through its built-in client. `VERIFIED: S42` | M | M | Medium | Detect at enrollment; coexistence mode; FC-2 | Trials fail on managed devices | Product Architect |
| RSK-12 | **Deployment parity cost.** Three models multiply testing and support. | H | M | High | One codebase; parity classes; phased introduction | Self-hosted lags behind SaaS | Product Architect |
| RSK-29 | **Security products block the agent.** Antivirus or EDR tools may treat an agent with system rights as harmful. | M | M | Medium | Sign the agent; test with common products; contact vendors early; publish guidance | Agents disappear after an antivirus update | Engineering Lead |

### 3.4 Security risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-13 | **Platform compromise.** Attackers have used a remote-management product to reach its customers' networks. `VERIFIED: S44` | M | H | High; **treat as Critical** | Threat model in Phase 02; MFA and step-up; signed instructions; bulk limits; independent tests; incident plan | Findings repeat; unusual bulk actions | Security Lead |
| RSK-14 | **Destructive update or policy** disables many devices. | M | H | High; **treat as Critical** | AGT-03 stages with automatic halt; own fleet first; tested recovery | Agent errors rise after release | Engineering Lead |
| RSK-15 | **Tenant data leak** between SaaS customers. | L | H | Medium; **treat as High** | Isolation tests in each release; external review | Cross-tenant test fails | Security Lead |
| RSK-16 | **Administrator misuse or account takeover** at a customer. | M | H | High | Scoped roles, step-up, bulk limits, protected audit log, interim script limits until second-person approval in R2 (capability map §3.12) | Off-hours bulk actions | Security Lead |
| RSK-17 | **Unpatched self-hosted servers** remain exposed. | H | H | Critical | Version visibility, advisories, simple upgrades, supported-version policy, no inbound internet exposure by default | Old versions in the field | Support Lead |
| RSK-18 | **Supply-chain or signing-key compromise.** | L | H | Medium; **treat as High** | Protected signing, component inventory, reproducible release records | Unexplained build differences | Security Lead |
| RSK-19 | **Policy bypass by local administrators.** | H | M | High | State the limit openly; standard-user baseline; SEC-08 in R2 | Tamper events | Product Architect |
| RSK-30 | **Misuse by vendor staff or theft of a vendor account.** | M | H | High | No standing access to customer content; IAM-06; separate vendor roles; review of access logs | Vendor access without a customer request | Security Lead |

### 3.5 Legal and privacy risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-20 | **Unlawful or excessive monitoring** by a customer using ClassGuard. | M | H | High | "Never" boundaries (`DEVICE_LIFECYCLE.md` §4.3); transparency view; safe defaults | Requests for hidden monitoring | Legal / Privacy |
| RSK-21 | **Children's data** is handled without the required basis. | M | H | High | Counsel review before school pilots; device-level instead of student-level events | School cannot name its legal basis | Legal / Privacy |
| RSK-22 | **Wrong reading of data-location law.** Uzbek rules changed in 2026. The official text was read through a tool (S48), but no lawyer has interpreted it. The registration duty for locally stored databases could be overlooked. | M | M | Medium | Obtain a legal interpretation of S48, including registration and public-sector rules; keep hosting regions flexible (OQ-013) | Regulator guidance differs | Legal / Privacy |
| RSK-23 | **Personal data lost by a wipe** on a personal device. | L | H | Medium | Full wipe is not available for BYOD; ownership change requires re-enrollment | Ownership errors found in audits | Product Architect |
| RSK-24 | **Name or design conflict.** "ClassGuard" is unchecked and shares the "guard" element with the reference product. | M | M | Medium | Trademark search before branding (OQ-017); independent design (AD-06) | Conflict found in search | Legal |

### 3.6 Operational risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-25 | **Support cost exceeds revenue**, especially for small and self-hosted customers. | H | M | High | Guided setup, diagnostics, support tiers, minimum purchase | Tickets per device rise | Support Lead |
| RSK-26 | **One person holds all knowledge.** One developer covers three operating systems, security, operations, and support (AD-10). Illness or absence stops everything. | H | H | Critical | One operating system in depth first; written recovery instructions; external specialist review for security; no service promise that needs a second person | Fixes wait for one person | Product Owner |
| RSK-27 | **SaaS outage or data loss** removes control over customer fleets. | M | H | High | Offline policy, tested restore, status page, realistic service commitments | Restore drill fails | Operations Lead |
| RSK-28 | **Procurement barriers.** Public buyers and enterprises ask for certifications and references that a new vendor lacks. | H | M | High | Certification plan (OQ-020); start with smaller buyers; prepare security documentation | Rejected at pre-qualification | Commercial Lead |
| RSK-31 | **Vendor continuity.** If ClassGuard stops operating, customers could lose control of managed devices. | M | H | High | Data export from the MVP; documented agent removal; published end-of-service terms | Funding or team gaps | Product Owner |
| RSK-32 | **Loss or expiry of a customer's Apple push certificate.** It must be renewed every year with the same account. `VERIFIED: S34` Enrollment may have to be repeated. | M | M | Medium | Expiry warnings; recorded account owner; CORE-10 | Certificate close to expiry | Support Lead |
| RSK-33 | **Delay in signing identities or platform accounts** for the company's legal form or country. | M | H | High | Confirm requirements now; start applications early; keep an agent-only fallback | Application needs unexpected documents | Product Owner |
| RSK-34 | **Too much trust in AI-generated work.** Claude Ultra can speed up work, but errors in security-sensitive parts may stay unnoticed when one person requests and accepts them. | M | H | High | Human review of every change; tests written from requirements; independent review of agent, identity, and isolation; no customer data or secrets in prompts | Changes accepted without understanding | Product Owner |
| RSK-35 | **Unknown budget.** Hosting, signing, security testing, and legal review may not be affordable when they are needed. | M | H | High | Decide OQ-018 before committing to customers; start with steps that need little external spending | External items postponed repeatedly | Product Owner |

### 3.7 Timing, dependencies, and named owners

"Relevant from" shows when the risk can first cause harm. "Depends on" lists the decisions, capabilities, or other risks that change it. Named owners need a Product Owner decision. `PROPOSED`

| ID | Relevant from | Depends on | Named owner |
|---|---|---|---|
| RSK-01 | Phase 02 | OQ-002, OQ-018, OQ-033 | Not assigned |
| RSK-02 | First sale | OQ-008, OQ-031, OQ-034 | Not assigned |
| RSK-03 | Phase 02 | OQ-002 | Not assigned |
| RSK-04 | Phase 02 | OQ-002; interviews | Not assigned |
| RSK-05 | First sale | OQ-002, OQ-021 | Not assigned |
| RSK-06 | First sale | OQ-012, OQ-031, OQ-034 | Not assigned |
| RSK-07 | First sale | USP-02; interviews | Not assigned |
| RSK-08 | Phase 02 | OQ-006; FC-1; RSK-33 | Not assigned |
| RSK-09 | Development | RSK-08 | Not assigned |
| RSK-10 | Development | OQ-005; FC-3 | Not assigned |
| RSK-11 | Development | OQ-021; FC-2 | Not assigned |
| RSK-12 | Development | OQ-003, OQ-004; FC-5 | Not assigned |
| RSK-13 | First customer devices | CORE-10, IAM-04, AUT-02, CORE-12 | Not assigned |
| RSK-14 | First customer devices | AGT-03, AGT-08 | Not assigned |
| RSK-15 | First customer devices | TEN-01, CORE-11 | Not assigned |
| RSK-16 | First customer devices | OQ-024; IAM-04, AUT-02, IAM-09 | Not assigned |
| RSK-17 | First customer devices | CORE-08, CORE-12 | Not assigned |
| RSK-18 | Development | CORE-10, AGT-01 | Not assigned |
| RSK-19 | First customer devices | AGT-05, SEC-08; A-13 | Not assigned |
| RSK-20 | Phase 02 | OQ-015, OQ-032; DEV-03, AGT-06 | Not assigned |
| RSK-21 | Phase 02 | OQ-008, OQ-015 | Not assigned |
| RSK-22 | Phase 02 | OQ-013, OQ-015 | Not assigned |
| RSK-23 | First customer devices | OQ-032; DEV-03 | Not assigned |
| RSK-24 | Phase 02 | OQ-017 | Not assigned |
| RSK-25 | First customer devices | OQ-012, OQ-019 | Not assigned |
| RSK-26 | Phase 02 | AD-10; OQ-005, OQ-018 | Not assigned |
| RSK-27 | First customer devices | CORE-07, CORE-11, AGT-04 | Not assigned |
| RSK-28 | First sale | OQ-020 | Not assigned |
| RSK-29 | Development | AGT-01; RSK-33 | Not assigned |
| RSK-30 | First customer devices | IAM-06, AUD-01 | Not assigned |
| RSK-31 | First customer devices | OQ-018; CORE-06, DEV-05 | Not assigned |
| RSK-32 | First customer devices | CORE-10; RSK-08 | Not assigned |
| RSK-33 | Phase 02 | OQ-018; legal entity | Not assigned |
| RSK-34 | Development | AD-12; OQ-018 | Not assigned |
| RSK-35 | Phase 02 | OQ-018 | Not assigned |

## 4. Heat map

| Likelihood \ Impact | L | M | H |
|---|---|---|---|
| **H** | — | RSK-04, 05, 06, 09, 10, 12, 19, 25, 28 | **RSK-01, 17, 26** |
| **M** | — | RSK-03, 11, 22, 24, 29, 32 | RSK-02, 07, 08, 13, 14, 16, 20, 21, 27, 30, 31, 33, 34, 35 |
| **L** | — | — | RSK-15, 18, 23 |

Four risks (RSK-13, 14, 15, 18) are handled above their calculated priority, because the damage would reach customers' own systems.

## 5. Actions before or during Phase 02

| Action | Addresses | Suggested role |
|---|---|---|
| Choose one beachhead segment and geography | RSK-01, 02, 04 | Product Owner |
| Confirm budget, timeline, and legal entity | RSK-08, 26, 35 | Product Owner |
| Request the Apple MDM vendor certificate | RSK-08 | Product Owner |
| Conduct interviews with target buyers | RSK-04, 06, 07 | Business Analyst |
| Obtain legal review for launch jurisdictions and schools | RSK-20, 21, 22 | Legal / Privacy |
| Produce a threat model as part of the SRS | RSK-13 to 19 | Security Lead |
| Run a trademark search | RSK-24 | Legal |

## 6. Review

The register is reviewed at the end of each phase and before each release gate. Closing or accepting a Critical risk needs a recorded product-owner decision. `PROPOSED`

## 7. Approval

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve the register as the baseline | Approve; assign named owners | Pending | — |
| Approve elevated handling of RSK-13, 14, 15, and 18 | Approve | Pending | — |
