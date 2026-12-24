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
| **1 — Before Phase 02** | The SRS would rest on a guess. |
| **2 — During Phase 02** | Needed before the related requirements are fixed. |
| **3 — Later** | Can wait for architecture or a later release gate. |

## 2. Urgency 1 — needed before Phase 02 begins

| ID | Question | Why it matters | Recommendation | Decides |
|---|---|---|---|---|
| OQ-001 | Is Guardo PC at `guardo.uz` the intended reference? Its site shows a classroom web blocker, while the brief describes an endpoint-management product. | Sets the competitive baseline. | Confirm it as a local education reference; use Endpoint Central as the main UEM benchmark. | Product Owner |
| OQ-002 | Which segment **and** geography come first? | Drives almost every other answer. | Medium-sized mixed-OS organizations; plus schools and training centers if launching in Uzbekistan. | Product Owner |
| OQ-003 | Which deployment model is generally available at MVP? | Changes scope, testing, and support. | SaaS, with a self-hosted preview for 2–3 partners. Reverse the order if a public contract comes first. | Product Owner |
| OQ-008 | Is classroom web filtering part of the first release? | Schools will not buy without it; the core MVP does not include it. | Add MVP-E (Windows) if schools are in the first wave. | Product Owner |
| OQ-018 | What are the team, budget, and target timeline? | Without them, scope cannot be judged as realistic. | Provide a range; scope follows capacity. | Product Owner |

## 3. Urgency 2 — needed during Phase 02

| ID | Question | Why it matters | Recommendation | Decides |
|---|---|---|---|---|
| OQ-004 | What does "hybrid" mean? | Four different products are possible. | Variant H-A, cloud control with local relay. | Product Owner, Architect |
| OQ-005 | Which OS versions and Linux distributions are supported, and at what level? | Defines test effort and promises. | Starting list in scope document §10. | Product, Engineering |
| OQ-006 | Is Apple's management channel included at MVP? | Without it, macOS is expected to be visibility only. | Include, subject to FC-1; request the certificate now. | Product Owner, Architect |
| OQ-007 | Which security functions are built, and which are integrated? | Prevents drift into EDR. | Build posture, baseline, patch, and web control. Integrate antivirus and EDR. | Product Owner, Security |
| OQ-009 | Which ownership models are supported at MVP, and how deep is desktop BYOD? | Legal and technical limits. | Corporate in full; shared and kiosk basic; BYOD as compliance check. | Product, Legal |
| OQ-010 | How are users of shared and kiosk devices represented? | Affects audit, privacy, and licensing. | Record the device and room by default; person only when required and justified. | Product, Legal |
| OQ-011 | How long does policy stay valid offline, and what happens then? | Balances security and continuity. | Restrictions stay in force; the device is marked stale; the limit is configurable. | Product, Security |
| OQ-012 | What are the license metric, editions, and price? | Affects shared and BYOD economics. | Per managed device; one license per shared device. Test before publishing. | Product Owner, Commercial |
| OQ-013 | Which hosting regions and residency options are needed? | Follows geography and law. | One region near the first market; more on evidence. | Product Owner, Legal |
| OQ-015 | Which privacy, consent, and child-data rules apply? | Legal precondition for BYOD and school pilots. | Engage counsel for each launch market. | Legal |
| OQ-019 | What are the support hours, languages, and channels, and who supports self-hosted customers? | Cost and promise. | Start with launch-market languages and business hours. | Commercial, Support |
| OQ-021 | Must ClassGuard replace existing tools or coexist with them? | Windows permits one management server through its built-in client. `VERIFIED: S42` | Coexist at MVP; offer replacement from R2.1. | Product Owner |
| OQ-023 | Is the Read-only Operator strictly read-only? | Avoids hidden privileges. | Yes. Create separate limited task roles if needed. | Product Owner |
| OQ-024 | Which actions need a second person's approval by default? | Safety versus speed. | Wipe, large bulk scripts, audit-retention changes, owner changes. | Security, Product |
| OQ-026 | What fleet and tenant sizes must each release support? | Drives architecture. | Set from the beachhead; do not assume enterprise scale at MVP. | Product, Architect |
| OQ-027 | What are the default retention periods for each data type? | Privacy, cost, and audit needs. | Short for activity data, longer for audit data; set with counsel. | Legal, Security |
| OQ-028 | Is single sign-on required at MVP? | Small buyers may not need it; larger ones insist. | Keep it; first optional cut if the first customers are small. | Product Owner |

## 4. Urgency 3 — can wait

| ID | Question | Recommendation | Needed by |
|---|---|---|---|
| OQ-014 | Is remote desktop built, licensed, or integrated? | Compare options before R2.2; it is specialized and security-sensitive. | R2 planning |
| OQ-016 | Is air-gapped operation a commitment? | Windows and Linux only, from Release 2. | Before any public-sector offer |
| OQ-017 | Is the name "ClassGuard" available and suitable beyond education? | Start the search now because it is inexpensive; decide before branding. | Before public launch |
| OQ-020 | Which certifications are pursued, and when? | Security test before launch; certification according to buyer demand. | Before enterprise sales |
| OQ-022 | When do servers arrive, and are they licensed differently? | R2.3; earlier if customers need it. | R2 planning |
| OQ-025 | Is an MSP or partner role needed? | Defer, but keep tenant design open to it. | R2 planning |
| OQ-029 | Which IoT use case justifies Release 4? | None documented yet; require three committed customers. | R4 gate |
| OQ-030 | Which languages does the first release support? | Follow OQ-002. | MVP design |

## 5. Decision log

No decision has been recorded since the approved baseline AD-01 to AD-09 (`PRODUCT_VISION.md` §2).

| Decision ID | Question | Decision | Decided by | Date |
|---|---|---|---|---|
| — | — | — | — | — |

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

The five urgency 1 questions can be settled in one meeting, in this order: OQ-018 (capacity), OQ-002 (market), OQ-008 (education), OQ-003 (deployment), OQ-001 (reference). Capacity comes first because it limits the other answers. `PROPOSED`
