# ClassGuard — Open Questions

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Purpose | Single register of unresolved decisions (OQ) and assumptions (A) for all Phase 01 documents |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. Every question is `OPEN`. Recommendations are `PROPOSED` and do not count as decisions.

## 1. How to use this register

An answer becomes a decision only when the product owner records it in §5. Other documents then refer to the decision instead of the question.

| Urgency | Meaning |
|---|---|
| **1 — High** | Has the largest effect on scope. Phase 02 may start with the reversible working assumption in `MVP_DEFINITION.md` §11; the table there gives the latest point to decide. |
| **2 — During Phase 02** | Needed before the related requirements are fixed. |
| **3 — Later** | Can wait for architecture or a later release gate. |

## 2. Question register by category

Every question has the status `OPEN`. "Urgency" uses the levels in §1. "Recommended owner" names a role that should decide. It does not name a person, and it does not mean that this role exists today (AD-10).

### 2.1 Product Owner decisions

| ID | Question | Status | Urgency | Why it matters | If the decision is delayed | Recommendation | Recommended owner |
|---|---|---|---|---|---|---|---|
| OQ-001 | Is Guardo PC at `guardo.uz` the intended reference? Its site shows a classroom web blocker, while the brief describes an endpoint-management product. | `OPEN` | 1 | Sets the competitive baseline. | Competitor and positioning work may target the wrong product. | Confirm it as a local education reference; use Endpoint Central as the main UEM benchmark. | Product Owner |
| OQ-002 | Which segment **and** geography come first? | `OPEN` | 1 | Drives almost every other answer. | Interviews, languages, law, and scope cannot be fixed. | Medium-sized mixed-OS organizations; plus schools and training centers if launching in Uzbekistan. | Product Owner |
| OQ-018 | What monetary budget is available? | `OPEN` | 1 | Hosting, signing, security testing, and legal review cost money. Team size is decided (AD-10, AD-11). | External items cannot be ordered, and the MVP exit criteria cannot be met. | State a range for each item in scope document §3.8; scope follows capacity. | Product Owner |
| OQ-032 | Are the four ownership models (corporate, BYOD, shared, kiosk) approved? | `OPEN` | 1 | Foundation for privacy rules. They appear in the Phase 01 brief §3.5 but not in the later list of approved decisions. | Privacy rules and device records may need rework. | Confirm the four models; keep the detailed rules `PROPOSED`. | Product Owner |
| OQ-033 | What is the target timeline for the MVP? | `OPEN` | 1 | The scope cannot be judged as realistic without it. | No commitment can be given to testers, customers, or partners. | Set it after a first prototype has shown the actual pace. | Product Owner |

### 2.2 Business and commercial decisions

| ID | Question | Status | Urgency | Why it matters | If the decision is delayed | Recommendation | Recommended owner |
|---|---|---|---|---|---|---|---|
| OQ-012 | What are the license metric, editions, and price? | `OPEN` | 2 | Affects shared and BYOD economics. | No price test; metering rules may change late. | Per managed device; one license per shared device. Test before publishing. | Product Owner, Commercial |
| OQ-017 | Is the name "ClassGuard" available and suitable beyond education? | `OPEN` | 3 | A conflict would force a rename. The current name is temporary. | Rebranding becomes more expensive with each public use. | Start the search now because it is inexpensive; decide before branding. Needed: before public launch. | Product Owner, Legal |
| OQ-019 | What are the support hours, languages, and channels, and who supports self-hosted customers? | `OPEN` | 2 | Cost and promise. | Pilot customers get unclear promises. | Start with launch-market languages and business hours. | Commercial, Support |
| OQ-020 | Which certifications are pursued, and when? | `OPEN` | 3 | Enterprise and public buyers often ask for certificates. | Enterprise and public sales start later. | Security test before launch; certification according to buyer demand. Needed: before enterprise sales. | Product Owner, Commercial |
| OQ-025 | Is an MSP or partner role needed? | `OPEN` | 3 | Affects tenant design and sales channels. | Tenant design may need later changes. | Defer, but keep tenant design open to it. Needed: R2 planning. | Product Owner, Commercial |
| OQ-030 | Which languages does the first release support? | `OPEN` | 3 | Affects texts, support, and the first market. | Texts may need to be reworked. | Follow OQ-002. Needed: MVP design. | Product Owner |

### 2.3 MVP scope decisions

| ID | Question | Status | Urgency | Why it matters | If the decision is delayed | Recommendation | Recommended owner |
|---|---|---|---|---|---|---|---|
| OQ-007 | Which security functions are built, and which are integrated? | `OPEN` | 2 | Prevents drift into EDR. | Scope may drift into security products. | Build posture, baseline, patch, and web control. Integrate antivirus and EDR. | Product Owner, Security |
| OQ-008 | Is a classroom offer part of the first release, and how complete must it be? | `OPEN` | 1 | Schools are expected to need web rules, a teacher role, session cleanup, and course software. MVP-E covers only the first two. | Schools stay an unclear target, and web filtering cannot be planned. | Decide with scope document §4.1 after a walkthrough with a school. If the gaps are not acceptable, move schools to a later wave. | Product Owner |
| OQ-009 | Which ownership models are supported at MVP, and how deep is desktop BYOD? | `OPEN` | 2 | Legal and technical limits. | Enrollment and privacy requirements stay incomplete. | Corporate in full; shared and kiosk basic; BYOD as compliance check. | Product, Legal |
| OQ-022 | When do servers arrive, and are they licensed differently? | `OPEN` | 3 | Servers need stricter safeguards and may need another price. | Server buyers get no answer; little effect on the MVP. | R2.3; earlier if customers need it. Needed: R2 planning. | Product Owner |
| OQ-028 | Is single sign-on required at MVP? | `OPEN` | 2 | Small buyers may not need it; larger ones insist. | Sign-in requirements may change late. | Keep it; first optional cut if the first customers are small. | Product Owner |
| OQ-031 | Does the MVP include a part of software deployment? | `OPEN` | 1 | It strongly affects the reason to buy. The current plan places it in R2.1. | The commercial MVP cannot be defined. | Options A, B, and C in scope document §3.6. The current placement stays until decided. | Product Owner |
| OQ-034 | Does the MVP include a part of OS patch management? | `OPEN` | 1 | The market treats it as standard. The current plan places it in R2.1. | The commercial MVP cannot be defined. | Options A, B, and C in scope document §3.6. It can be decided separately from OQ-031. | Product Owner |

### 2.4 Security and privacy decisions

| ID | Question | Status | Urgency | Why it matters | If the decision is delayed | Recommendation | Recommended owner |
|---|---|---|---|---|---|---|---|
| OQ-010 | How are users of shared and kiosk devices represented? | `OPEN` | 2 | Affects audit, privacy, and licensing. | Audit and licensing rules for shared devices stay unclear. | Record the device and room by default; person only when required and justified. | Product, Legal |
| OQ-011 | How long does policy stay valid offline, and what happens then? | `OPEN` | 2 | Balances security and continuity. | Offline behavior cannot be specified or tested. | Restrictions stay in force; the device is marked stale; the limit is configurable. | Product, Security |
| OQ-015 | Which privacy, consent, and child-data rules apply? | `OPEN` | 2 | Legal precondition for BYOD and school pilots. | BYOD and school pilots cannot start lawfully with confidence. | Engage counsel for each launch market. | Legal |
| OQ-023 | Is the Read-only Operator strictly read-only? | `OPEN` | 2 | Avoids hidden privileges. | The permission model stays ambiguous. | Yes. Create separate limited task roles if needed. | Product Owner |
| OQ-024 | Which actions need a second person's approval by default, and what limits apply to scripts until that approval exists? | `OPEN` | 2 | Scripts are planned for the MVP, approval (IAM-09) for R2. Intune already offers second-administrator approval for scripts and wipe (S53). | Script execution must stay out of any pilot. | From R2: wipe, large bulk scripts, audit-retention changes, owner changes. Until then: a fixed low device limit that administrators cannot raise. Alternative: move a minimal IAM-09 into the MVP. | Security, Product |
| OQ-027 | What are the default retention periods for each data type? | `OPEN` | 2 | Privacy, cost, and audit needs. | Storage, deletion, and privacy notices cannot be fixed. | Short for activity data, longer for audit data; set with counsel. | Legal, Security |

### 2.5 Deployment decisions

| ID | Question | Status | Urgency | Why it matters | If the decision is delayed | Recommendation | Recommended owner |
|---|---|---|---|---|---|---|---|
| OQ-003 | Which deployment model is generally available at MVP? | `OPEN` | 1 | Changes scope, testing, and support. | Operating duties, tests, and first costs stay unknown. | SaaS, with a self-hosted preview for 2–3 partners. Reverse the order if a public contract comes first. | Product Owner |
| OQ-004 | What does "hybrid" mean? | `OPEN` | 2 | Four different products are possible. | "Hybrid" may be promised with different meanings. | Variant H-A, cloud control with local relay. | Product Owner, Architect |
| OQ-013 | Which hosting regions, residency options, and tenancy forms (shared or single-tenant SaaS) are needed? | `OPEN` | 2 | Follows geography and law. | Hosting cost and legal checks cannot start. | One region near the first market; shared SaaS first; single-tenant only on confirmed demand. | Product Owner, Legal |
| OQ-016 | Is air-gapped operation a commitment? | `OPEN` | 3 | Public-sector buyers may ask for it; it affects design. | Public-sector offers stay unclear; little effect on the MVP. | Windows and Linux only, from Release 2. Needed: before any public-sector offer. | Product Owner |

### 2.6 Technical feasibility questions

| ID | Question | Status | Urgency | Why it matters | If the decision is delayed | Recommendation | Recommended owner |
|---|---|---|---|---|---|---|---|
| OQ-005 | Which OS versions and Linux distributions are supported, at what level, and in which order do the three systems reach full depth? | `OPEN` | 2 | Defines test effort and promises. One developer cannot deepen three systems at the same time. | Test effort stays open, and work may spread across three systems. | Starting list in scope document §10. Order: Linux for the first slice, Windows for the first pilot, then macOS (`MVP_DEFINITION.md` §7). | Product, Engineering |
| OQ-006 | Is Apple's management channel included at MVP? | `OPEN` | 2 | Without it, macOS is expected to be visibility only. | macOS depth stays unknown, and the Apple lead time starts later. | Include, subject to FC-1; request the certificate now. | Product Owner, Architect |
| OQ-014 | Is remote desktop built, licensed, or integrated? | `OPEN` | 3 | Remote desktop is specialized and security-sensitive. | No effect before R2.2 planning. | Compare options before R2.2; it is specialized and security-sensitive. Needed: R2 planning. | Product Owner, Architect |
| OQ-026 | What fleet and tenant sizes must each release support? | `OPEN` | 2 | Drives architecture. | Performance targets may be guessed. | Set from the beachhead; do not assume enterprise scale at MVP. | Product, Architect |

### 2.7 Customer validation questions

| ID | Question | Status | Urgency | Why it matters | If the decision is delayed | Recommendation | Recommended owner |
|---|---|---|---|---|---|---|---|
| OQ-021 | Must ClassGuard replace existing tools or coexist with them? | `OPEN` | 2 | Windows permits one management server through its built-in client. `VERIFIED: S42` | Pilot planning may fail on devices that are already managed. | Coexist at MVP; offer replacement from R2.1. | Product Owner |
| OQ-029 | Which IoT use case justifies Release 4? | `OPEN` | 3 | Release 4 has no confirmed customer need. | None before the Release 4 gate. | None documented yet; require three committed customers. Needed: R4 gate. | Product Owner |
| OQ-035 | Are external testers and pilot customers available? | `OPEN` | 2 | One developer cannot test every device type, and cannot confirm demand alone. | The product may be built without evidence of demand. | List possible contacts for each segment before choosing the beachhead. | Product Owner |

## 3. Overview by urgency

| Urgency | Questions | Count |
|---|---|---|
| 1 — High | OQ-001, OQ-002, OQ-003, OQ-008, OQ-018, OQ-031, OQ-032, OQ-033, OQ-034 | 9 |
| 2 — During Phase 02 | OQ-004, OQ-005, OQ-006, OQ-007, OQ-009, OQ-010, OQ-011, OQ-012, OQ-013, OQ-015, OQ-019, OQ-021, OQ-023, OQ-024, OQ-026, OQ-027, OQ-028, OQ-035 | 18 |
| 3 — Later | OQ-014, OQ-016, OQ-017, OQ-020, OQ-022, OQ-025, OQ-029, OQ-030 | 8 |

## 4. Changes to question IDs

- **OQ-018:** Asked about team, budget, and timeline. The team is decided (AD-10, AD-11). It now covers the budget only.
- **OQ-033:** New. Takes the timeline from OQ-018.
- **OQ-031:** Covered software deployment and OS updates. It now covers software deployment only.
- **OQ-034:** New. Takes OS patch management from OQ-031.
- **OQ-035:** New. Availability of external testers and pilot customers.

## 5. Decision log

The complete list of decisions, with status and source, is in `PRODUCT_VISION.md` §2. AD-05 and AD-07 are `PROPOSED`, and AD-06 is `OPEN`.

| Decision ID | Related question | Decision | Status | Decided by | Date |
|---|---|---|---|---|---|
| AD-10 | OQ-018 (team part) | One developer | `APPROVED` | Product Owner | Recorded 2026-12-24 |
| AD-11 | OQ-018 (team part) | Solo development | `APPROVED` | Product Owner | Recorded 2026-12-24 |
| AD-12 | — | Claude Ultra as AI development assistant | `APPROVED` | Product Owner | Recorded 2026-12-24 |
| D-01 to D-35 | Several | Decisions of Phase 02 and Phase 03 | See the register | Product Owner | `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` |
| D-27 | OQ-026 (MVP part) | Test with 100 simulated devices before the pilot; its result sets the approved limit. Sizes of later releases stay `OPEN`. | `APPROVED` | Product Owner | 2026-12-24 |

## 6. Assumption register

| ID | Assumption | Source | How to test |
|---|---|---|---|
| A-01 | Customers treat deployment choice as a buying criterion. | `PRODUCT_VISION.md` | Interviews |
| A-02 | One codebase can serve all deployment models. | `PRODUCT_VISION.md` | Architecture phase, FC-5 |
| A-03 | Small and education buyers will pay despite free tools. | `PRODUCT_VISION.md` | Price tests |
| A-04 | Organizations accept a transparent, light agent. | `PRODUCT_VISION.md` | Design partners |
| A-05 | Identity and security tools can be integrated, not replaced. | `PRODUCT_VISION.md` | Integration interviews |
| A-06 | `guardo.uz` is the intended reference. | `PRODUCT_VISION.md` | OQ-001 |
| A-07 | At least one launch geography can be served in its language. | `PRODUCT_VISION.md` | OQ-002, OQ-019 |
| A-08 | Segment sizes are planning proxies. | `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` | Market sizing |
| A-09 | Segment priorities are hypotheses. | `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` | Interviews |
| A-10 | Schools accept a broader platform if it is simple and affordable. | `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` | School pilot |
| A-11 | The company can obtain Apple and Google management approval. | `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` | Submit requests |
| A-12 | macOS control needs Apple's management channel; an agent alone is not enough. | `PRODUCT_CAPABILITY_MAP.md` | FC-1 |
| A-13 | Students and shared-device users do not have administrator rights. | `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` | School interviews |
| A-14 | Desktop systems lack a consistent work/personal separation. | `DEVICE_LIFECYCLE.md` | Technical review |
| A-15 | Windows and Linux management can work without internet access. | `DEPLOYMENT_MODELS.md` | Self-hosted preview |

## 7. Suggested decision session

The nine urgency 1 questions can be discussed in one meeting, in this order: OQ-018 (budget), OQ-002 (market), OQ-031 and OQ-034 (software and patching), OQ-008 (education), OQ-003 (deployment), OQ-032 (ownership), OQ-001 (reference), OQ-033 (timeline). The timeline comes last because it depends on the other answers. `PROPOSED`
