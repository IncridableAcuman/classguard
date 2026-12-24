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

**Priority:** *Critical* = H/H. *High* = one H and one M. *Medium* = M/M or H with L. *Low* = the rest. Owners are roles and must be assigned to named people in Phase 02. `OPEN`

## 2. The risks that matter most

| ID | Why it leads the list |
|---|---|
| RSK-01 | The approved ambition covers eight segments, three deployment models, and four device classes. Trying to serve all of them at once is the most likely way to fail. |
| RSK-13 | A UEM platform can run code on every customer device. If it is compromised, every customer is compromised. |
| RSK-14 | One faulty agent or policy update can disable thousands of computers at once. |
| RSK-08 | Apple and Google decide what a management product may do, and their approval is outside our control. |
| RSK-05 | Microsoft is moving more endpoint features into bundles that many customers already pay for. |

## 3. Risk register

### 3.1 Product risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-01 | **Scope overload.** The universal strategy spreads a team of unknown size too thin. | H | H | Critical | One beachhead (OQ-002); release gates; cut order in scope document §3.3; three R2 waves | MVP list grows; P0 items slip | Product Owner |
| RSK-02 | **MVP fails to satisfy its first buyers**, because patching, deployment, and web filtering come later. | M | H | High | Education decision (OQ-008); honest positioning; design partners who accept the scope; R2.1 follows directly | Trials end with "missing feature" | Product Manager |
| RSK-03 | **Simplicity is lost** while adding enterprise controls. | M | M | Medium | PP-09; usability tests with UP-01 and UP-04 in each release | First setup needs support | Product Design |
| RSK-04 | **Personas and needs are wrong**, because no interviews have taken place. | H | M | High | Interviews before the SRS is fixed; keep hypotheses labeled | Interviews contradict documents | Business Analyst |

### 3.2 Market risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-05 | **Bundling pressure.** Microsoft states that from July 2026 Remote Help, Advanced Analytics, and Intune Plan 2 features move into Microsoft 365 E3, with further modules in E5. `VERIFIED: S05` | H | M | High | Avoid Microsoft-centered customers; target mixed estates, education, and self-hosting needs | Prospects answer "we already have Intune" | Commercial Lead |
| RSK-06 | **Price squeeze** between free tiers, low-cost suites (from $1.32 per endpoint), and local tools (5,000 UZS per computer). `VERIFIED: S01, S06, S15, S18` | H | M | High | Price tests; local price levels; control of support cost; compete on value | Discounts decide deals | Commercial Lead |
| RSK-07 | **Weak differentiation.** Endpoint Central, Fleet, and Ivanti already offer deployment choice. `VERIFIED: S06, S12, S31` | M | H | High | Prove USP-02 (ownership-aware privacy) and usability; avoid "only" claims | Buyers cannot repeat the difference | Product Manager |

### 3.3 Technical and cross-platform risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-08 | **Platform-owner dependency.** Apple grants the vendor certificate on request; Google controls Android access and quotas. `VERIFIED: S35, S39, S40` | M | H | High | Apply early; ensure the legal entity qualifies; keep a visibility-only fallback for macOS | Application unanswered or rejected | Product Owner |
| RSK-09 | **Platform rules change.** Apple has already removed older update commands in favor of a newer method. `VERIFIED: S36` | H | M | High | Track beta releases; build on current methods only; reserve capacity for each OS release | Failures on beta versions | Engineering Lead |
| RSK-10 | **Uneven OS depth.** Linux variety and macOS limits create gaps against the promise of one console. | H | M | High | Published matrix (PP-11); short distribution list; "not supported" shown in the console | Growing number of special cases | Product Architect |
| RSK-11 | **Conflict with existing management.** Windows accepts one management server through its built-in client. `VERIFIED: S42` | M | M | Medium | Detect at enrollment; coexistence mode; FC-2 | Trials fail on managed devices | Product Architect |
| RSK-12 | **Deployment parity cost.** Three models multiply testing and support. | H | M | High | One codebase; parity classes; phased introduction | Self-hosted lags behind SaaS | Product Architect |

### 3.4 Security risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-13 | **Platform compromise.** Attackers have used a remote-management product to reach its customers' networks. `VERIFIED: S44` | M | H | High; **treat as Critical** | Threat model in Phase 02; MFA and step-up; signed instructions; bulk limits; independent tests; incident plan | Findings repeat; unusual bulk actions | Security Lead |
| RSK-14 | **Destructive update or policy** disables many devices. | M | H | High; **treat as Critical** | AGT-03 stages with automatic halt; own fleet first; tested recovery | Agent errors rise after release | Engineering Lead |
| RSK-15 | **Tenant data leak** between SaaS customers. | L | H | Medium; **treat as High** | Isolation tests in each release; external review | Cross-tenant test fails | Security Lead |
| RSK-16 | **Administrator misuse or account takeover** at a customer. | M | H | High | Scoped roles, step-up, bulk limits, protected audit log, second-person approval in R2 | Off-hours bulk actions | Security Lead |
| RSK-17 | **Unpatched self-hosted servers** remain exposed. | H | H | Critical | Version visibility, advisories, simple upgrades, supported-version policy, no inbound internet exposure by default | Old versions in the field | Support Lead |
| RSK-18 | **Supply-chain or signing-key compromise.** | L | H | Medium; **treat as High** | Protected signing, component inventory, reproducible release records | Unexplained build differences | Security Lead |
| RSK-19 | **Policy bypass by local administrators.** | H | M | High | State the limit openly; standard-user baseline; SEC-08 in R2 | Tamper events | Product Architect |

### 3.5 Legal and privacy risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-20 | **Unlawful or excessive monitoring** by a customer using ClassGuard. | M | H | High | "Never" boundaries (`DEVICE_LIFECYCLE.md` §4.3); transparency view; safe defaults | Requests for hidden monitoring | Legal / Privacy |
| RSK-21 | **Children's data** is handled without the required basis. | M | H | High | Counsel review before school pilots; device-level instead of student-level events | School cannot name its legal basis | Legal / Privacy |
| RSK-22 | **Wrong reading of data-location law.** Uzbek rules changed in 2026; Phase 01 used press and law-firm summaries only (S45, S46). | M | M | Medium | Review the official text; keep hosting regions flexible (OQ-013) | Regulator guidance differs | Legal / Privacy |
| RSK-23 | **Personal data lost by a wipe** on a personal device. | L | H | Medium | Full wipe is not available for BYOD; ownership change requires re-enrollment | Ownership errors found in audits | Product Architect |
| RSK-24 | **Name or design conflict.** "ClassGuard" is unchecked and shares the "guard" element with the reference product. | M | M | Medium | Trademark search before branding (OQ-017); independent design (AD-06) | Conflict found in search | Legal |

### 3.6 Operational risks

| ID | Risk | L | I | Priority | Mitigation | Early sign | Owner |
|---|---|---|---|---|---|---|---|
| RSK-25 | **Support cost exceeds revenue**, especially for small and self-hosted customers. | H | M | High | Guided setup, diagnostics, support tiers, minimum purchase | Tickets per device rise | Support Lead |
| RSK-26 | **Lack of specialists** in Windows, macOS, and Linux internals and security. | M | H | High | Confirm team before committing scope (OQ-018); reduce platforms rather than quality | One person holds all knowledge | Product Owner |
| RSK-27 | **SaaS outage or data loss** removes control over customer fleets. | M | H | High | Offline policy, tested restore, status page, realistic service commitments | Restore drill fails | Operations Lead |
| RSK-28 | **Procurement barriers.** Public buyers and enterprises ask for certifications and references that a new vendor lacks. | H | M | High | Certification plan (OQ-020); start with smaller buyers; prepare security documentation | Rejected at pre-qualification | Commercial Lead |

## 4. Heat map

| Likelihood \ Impact | L | M | H |
|---|---|---|---|
| **H** | — | RSK-04, 05, 06, 09, 10, 12, 19, 25, 28 | **RSK-01, 17** |
| **M** | — | RSK-03, 11, 22, 24 | RSK-02, 07, 08, 13, 14, 16, 20, 21, 26, 27 |
| **L** | — | — | RSK-15, 18, 23 |

Four risks (RSK-13, 14, 15, 18) are handled above their calculated priority, because the damage would reach customers' own systems.

## 5. Actions before or during Phase 02

| Action | Addresses | Suggested role |
|---|---|---|
| Choose one beachhead segment and geography | RSK-01, 02, 04 | Product Owner |
| Confirm team, budget, and legal entity | RSK-08, 26 | Product Owner |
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
