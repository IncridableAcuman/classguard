# ClassGuard — Product Scope and Release Strategy

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `PRODUCT_CAPABILITY_MAP.md`, `DEPLOYMENT_MODELS.md`, `DEVICE_LIFECYCLE.md`, `PRODUCT_RISKS.md` |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. The four-stage frame (AD-07) and all stage content are `PROPOSED`. Facts are `VERIFIED: Sxx`.

## 1. Recommendation in brief

> **The MVP scope was approved on 2026-12-24 (D-01):** `MVP_DEFINITION.md` contains 33 of the 66 capabilities below; the other 33 move to Release 2. It replaces the MVP content of this document.

1. **Keep the four stages** and their order. `PROPOSED`
2. **Define the MVP as "trustworthy visibility and baseline control"** for Windows, macOS, and Linux: 66 candidate capabilities. Remote desktop and wipe are held for Release 2. Patching and software deployment are currently placed in Release 2, but **whether a part of them belongs in the MVP is an open Product Owner decision** (OQ-031, OQ-034, §3.6). For one developer, this list is too large as a first step; §3.7 recommends a smaller start. `PROPOSED`
3. **Launch the MVP on SaaS**, with self-hosted as a limited design-partner preview. This is a recommendation; the decision is `OPEN` (OQ-003).
4. **Decide on education now.** Schools buy web filtering, which is not in the core MVP. If they are in the first wave, the complete classroom scenario in §4.1 is needed; MVP-E alone does not cover it. If not, remove them from the first wave. `PROPOSED` (OQ-008)
5. **Split Release 2 into three waves.** With 51 capabilities it is too large to deliver safely in one step. `PROPOSED`
6. **Start external approvals early.** Apple and Google control access that ClassGuard cannot obtain by engineering effort alone. `PROPOSED`

The team is one developer (AD-10, AD-11), supported by an AI assistant (AD-12). The budget (OQ-018) and the timeline (OQ-033) are unknown, so no dates or costs are given.

## 2. Release overview

```mermaid
flowchart LR
    MVP["MVP<br/>See and baseline<br/>Windows, macOS, Linux"]
    MVPE["MVP-E (optional)<br/>Classroom web control<br/>Windows"]
    R21["R2.1<br/>Change at scale<br/>patch, software, wipe"]
    R22["R2.2<br/>Protect and support<br/>web, apps, remote desktop"]
    R23["R2.3<br/>Servers and automation"]
    R3["R3<br/>Android, iOS, iPadOS"]
    R4["R4<br/>IoT and Edge"]
    MVP --> R21 --> R22 --> R23 --> R3 --> R4
    MVP -.-> MVPE
    MVPE -.-> R22
```

| Release | Customer promise | Capabilities |
|---|---|---|
| MVP | "I know every computer, its security state, and what was done to it, and I can apply a baseline." | 66 |
| MVP-E | "My classroom stays on lesson sites, even offline." | 3 |
| R2 | "I can keep software current, support users remotely, and manage servers." | 51 |
| R3 | "Phones and tablets are in the same console, with personal data left alone." | 7 |
| R4 | "Gateways and connected devices are visible and controlled." | 5 |
| Later | Not scheduled | 7 |

## 3. MVP

### 3.1 In scope

| Outcome | Main capabilities |
|---|---|
| A safe tenant with controlled administrators | TEN-01 to TEN-05, IAM-01 to IAM-06, IAM-10 |
| Devices enrolled with the correct ownership | DEV-01 to DEV-05, DEV-12, AGT-01 to AGT-08, MDM-01 (conditional) |
| Policies that report the truth | POL-01 to POL-05 |
| Security state visible, baseline enforced where possible | SEC-01 to SEC-03, SEC-11 (macOS, conditional), CMP-01, CMP-02, APP-01 |
| Daily monitoring and action | MON-01 to MON-04, RMT-01, RMT-02, AUT-01, AUT-02, NOT-01, NOT-02 |
| Accountability | AUD-01, AUD-02 |
| A product that can be sold and operated | CORE-01 to CORE-08, CORE-10 to CORE-12, LIC-01 to LIC-04 |

Seven of these 66 were added or separated after the Phase 01 audit. Six fill foundational gaps (CORE-10 to CORE-12, IAM-10, AGT-08, DEV-12) and one results from separating macOS enforcement (SEC-11). The audit also judged the MVP too broad for a first product. **The list is therefore a set of candidates, not an approved scope.** The audit's MUST/SHOULD/COULD proposal is in `PHASE_01_AUDIT_REPORT.md` §5, with changes in `PHASE_01_CORRECTIONS_REPORT.md` §3.

### 3.2 Out of scope, with interim guidance

| Not in MVP | Release | What a customer does until then |
|---|---|---|
| OS and application patching | R2.1 (OQ-034) | See missing updates (SEC-03); use OS-native update settings |
| Software deployment | R2.1 (OQ-031) | Keep the current method. Scripts (RMT-01) can help on a few devices, but their interim limits make them unsuitable for fleet-wide deployment. |
| Remote wipe and recovery-key custody | R2.1 | Lock (RMT-02); use existing key storage |
| Remote desktop | R2.2 | Keep the current remote-support tool |
| Application blocking | R2.2 | Detect unwanted software (APP-01) |
| Web filtering | MVP-E or R2.2 | Keep the current filter |
| Server management | R2.3 | Keep current tools. Do not market server support, even if the agent installs. |
| Mobile | R3 | Keep the current mobile product |

**Commercial consequence.** Competitors list patching and software deployment as standard (`COMPETITOR_ANALYSIS.md` §7.1). At MVP, ClassGuard can win design partners and small customers, but it cannot replace a mature UEM. Sales must position it accordingly until R2.1. `PROPOSED`

### 3.3 If the MVP must be smaller

Remove in this order; P0 items stay. `PROPOSED`

1. AUT-01 Scheduled tasks
2. CORE-04 Saved views (keep basic search)
3. APP-01 Unwanted-software detection
4. MON-02 Basic health
5. LIC-03 Automated trial (create trials manually)
6. IAM-03 Single sign-on, **only** if the first customers are small (OQ-028)

Do not reduce: ownership rules, audit log, step-up verification, bulk-action limits, or controlled agent updates. They are difficult to add later, and omitting them creates the most serious risks (RSK-13, RSK-14, RSK-16).

### 3.4 Ownership models at MVP

| Model | MVP support |
|---|---|
| Corporate-owned | Full MVP scope |
| Shared | Room-based grouping, minimized user data; no session cleanup until R2.2 |
| Kiosk | Classification and baseline only; no single-application lock |
| BYOD | Reduced compliance-check mode on supported desktop editions (OQ-009) |

This follows AD-05 (`PROPOSED`, OQ-032), which expects the four models "eventually," without overstating the first release.

### 3.5 Exit criteria

| Area | Condition for general availability |
|---|---|
| Script safeguards | The interim controls in capability map §3.12 are tested, including attempts to bypass the device limit |
| Administrator recovery | Loss of all administrators is rehearsed and recovered with full evidence |
| Coverage | Published OS matrix, with test evidence for each supported version |
| Reliability | Enrollment, policy, and update success rates meet Phase 02 targets in a pilot |
| Recovery | A faulty agent update is halted and recovered in a drill |
| Security | Independent penetration test completed; no open critical or high findings |
| Isolation | Automated cross-tenant access tests pass |
| Privacy | Boundary matrix (`DEVICE_LIFECYCLE.md` §4.3) verified by test and reviewed by counsel for the launch market |
| Operations | Backup restore, incident response, and support process rehearsed |
| Customers | Design partners use it in daily work and agree to act as references |

### 3.6 Open decision: software and updates in the MVP

The project's own evidence questions the current placement. The competitor analysis (§7.1) calls patching and software deployment standard in the market. Persona UP-01 installs a standard software set for every new employee. No buyer has been asked. `OPEN` (OQ-031 for software deployment, OQ-034 for OS patching)

| Option | Content | Advantage | Disadvantage |
|---|---|---|---|
| A. Keep the current placement | Both stay in R2.1 | No replanning | Weak reason to buy the MVP |
| B. Pilot first, then a commercial MVP with a small slice | Pilot with the most essential capabilities. The commercial MVP adds installing and removing a verified package, and enforcing OS updates, starting on Windows. | Earlier learning; stronger offer | Needs parts of SWD-01, SWD-02, SEC-04, and a simple staged rollout earlier |
| C. Full patching and deployment in the MVP | All related R2.1 items | Strongest offer | Largest scope and highest delivery risk |

The audit favors B. **No option has been chosen, and no capability has been moved.** The two functions can be decided separately. The choice depends on the budget (OQ-018), the timeline (OQ-033), and buyer interviews. With one developer (AD-10), option C is not realistic, and option B is realistic only after the first steps in §3.7 work.

### 3.7 Recommended first steps for one developer

The long-term scope and the release plan do not change. This section recommends an order inside the MVP. All of it is `PROPOSED`.

| Step | Goal | Capabilities |
|---|---|---|
| **0. Prototypes** | Answer the riskiest technical questions with test devices only | AGT-01, AGT-02, AGT-03, CORE-02; FC-1 to FC-3 |
| **1. Visibility** | A small pilot sees its devices and their security state. ClassGuard changes no settings. | CORE-01, CORE-02, CORE-07, CORE-10, CORE-11, IAM-01, IAM-02, IAM-04, IAM-10, TEN-01 to TEN-04, DEV-01 to DEV-05, AGT-01 to AGT-03, SEC-01, SEC-03, MON-01, AUD-01 |
| **2. Baseline control** | A few reversible settings, one operating system first | POL-01, POL-02, POL-03, POL-05, AGT-04, SEC-02 |
| **3. Commercial MVP** | Daily use, reports, and support functions | The items marked MVP LATER in the decisions report |

Rules for these steps:

1. **One operating system reaches full depth first.** The other two follow and remain part of the initial focus (AD-04). The order is `OPEN` (OQ-005).
2. **No scripts in steps 1 and 2.** RMT-01 needs the decision in OQ-024 and an independent security review first.
3. **An agent that only reads data is still sensitive.** It runs with high rights and can be updated remotely. An outside person must review agent trust and tenant isolation before any outside device is enrolled.
4. **Steps are not releases.** The capability map still assigns these items to the MVP.
5. **Prototypes need separate approval.** This document does not authorize any development.

The full assessment and matrix are in `PHASE_01_PRODUCT_OWNER_DECISIONS_REPORT.md` §3 and §4.

### 3.8 Development resources

| Resource | Status |
|---|---|
| One developer | `APPROVED` (AD-10, AD-11) |
| Claude Ultra as AI assistant | `APPROVED` (AD-12) |
| Budget for infrastructure, domain and hosting, paid APIs, monitoring and backup, and security audit | `OPEN` (OQ-018) |
| Delivery timeline | `OPEN` (OQ-033) |
| External testers and pilot customers | `OPEN` (OQ-035) |

Claude Ultra does not replace engineering judgment, testing, security review, or operations. A person remains responsible for each of them.

## 4. MVP-E: the education decision

**The conflict.** The segment document proposes schools and training centers for Wave 1. Their first need is web control in classrooms, as Guardo PC's offer shows. `VERIFIED: S01` The vision lists no web filtering in its MVP direction. Without a decision, the first wave would be offered a product that does not solve its main problem.

| Option | Content | Advantage | Disadvantage |
|---|---|---|---|
| A. Core MVP only | Move education to Wave 2 | Smallest scope; clear mid-market focus | Loses an accessible local segment and its feedback |
| **B. Core MVP + MVP-E** | Add WEB-01, WEB-02, and IAM-11 for Windows | Serves schools; proves offline policy and tamper resistance under real pressure | Additional work; web filtering is technically demanding |
| C. Education first | Build classroom control before UEM breadth | Fastest local revenue | Competes directly with a narrow, inexpensive product; contradicts the platform positioning |

**Recommendation: B, if the first market is Uzbekistan or a similar one where education access is strong, and only after §4.1 is resolved. Otherwise A.** C is not recommended. `PROPOSED` (OQ-002, OQ-008)

Limits of MVP-E: Windows only; domain-level rules; a stated list of tested browsers; standard-user accounts only. A student with local administrator rights is outside the promise. Guardo PC states a similar limit for administrator accounts. `VERIFIED: S01`

### 4.1 What a complete classroom scenario needs

Web rules alone do not serve persona UP-04. The table compares the candidate scenario with the current plan. `PROPOSED`; no school has confirmed it.

| Need | Capability | Current release | In MVP-E? |
|---|---|---|---|
| Rooms and shared devices | TEN-02, DEV-03 | MVP | Yes |
| Allowed sites by room and time, also offline | WEB-01, WEB-02, AGT-04, AGT-05 | MVP and MVP-E | Yes |
| Teacher starts and ends a lesson rule set | IAM-11 | MVP-E | Yes |
| Teacher grants a temporary site | WEB-05 | R2.2 | **No** |
| Clean state between students | DEV-11 | R2.2 | **No** |
| Course software installed | SWD-01, SWD-02 | R2.1 | **No** (OQ-031) |
| Games and other programs blocked | APP-02 | R2.2 | **No** |
| Privacy limits for students | TEN-04, WEB-06 | MVP and R2.2 | Partly; browsing history must not be collected in MVP-E |

**Consequence.** With MVP-E as planned, a school would still need another way to clean sessions and install software. The Product Owner can (1) accept this limited offer for a pilot, (2) bring the missing items forward, or (3) move schools to a later wave. This is part of OQ-008. No item has been moved. `OPEN`

Before any choice, at least one school and one training center should walk through a real lesson with the team. This is a future discovery task. `PROPOSED`

## 5. Release 2

Each wave is releasable and has value by itself. `PROPOSED`

| Wave | Theme | Capabilities | Why in this order |
|---|---|---|---|
| **R2.1** (18) | Change at scale | POL-06, POL-07, POL-08, IAM-07, IAM-08, IAM-09, CORE-09, SEC-04, SEC-05, SEC-07, SWD-01, SWD-02, SWD-03, DEV-06, DEV-07, DEV-13, TEN-07, NOT-03 | Rings and approvals come first; then the table-stakes gap closes |
| **R2.2** (20) | Protect and support | WEB-03 to WEB-07, APP-02 to APP-05, RMT-03 to RMT-06, SEC-06, SEC-08, SEC-09, SWD-04, SWD-05, DEV-09, DEV-11 | Builds on exceptions and approvals from R2.1 |
| **R2.3** (13) | Servers and automation | DEV-08, DEV-10, MON-05, AUT-03, AUT-04, CMP-03, CMP-04, CMP-05, AUD-03, AUD-04, AUD-05, NOT-04, LIC-05 | Servers need maintenance windows, approvals, and terminal access first |

Self-hosted general availability and the H-A relay are planned within Release 2 (`DEPLOYMENT_MODELS.md` §8). `PROPOSED`

If most early customers run Linux servers, move DEV-08 and MON-05 ahead of R2.2. `PROPOSED` (OQ-022)

## 6. Release 3 — mobile

| Constraint | Evidence | Consequence |
|---|---|---|
| Google directs new products to the Android Management API and accepts no new custom device controllers. | `VERIFIED: S39` | Android scope is limited to what Google offers. |
| Initial Android quota is up to 500 devices with a business justification; growth requires a Google application. Monitoring-only products are prohibited. | `VERIFIED: S40` | Approval is a release dependency. |
| Apple requires a vendor certificate granted on request, and a yearly push certificate for each customer setup. | `VERIFIED: S34, S35` | The work begins at MVP for macOS. |
| Apple and Android programs list Uzbekistan as available. | `VERIFIED: S38, S41` | No regional blocker identified; per-feature availability needs testing. |
| Mobile management needs Apple and Google cloud services. | `VERIFIED: S34`. For Android, this is concluded from S39. `ASSUMPTION` | No air-gapped mobile. |

**Gate:** R2.1 is stable, both approvals are granted, BYOD privacy is reviewed, and customers have committed to mobile. `PROPOSED`

Mobile could move ahead of R2.3 if BYOD phones, rather than servers, decide sales. The order of R2.3 and R3 should follow customer evidence. `PROPOSED`

## 7. Release 4 — IoT and Edge

IoT has different protocols, safety duties, device lifetimes, and buyers. No IoT customer need was documented in Phase 01.

**Gate:** a named use case with at least three committed customers (OQ-029), a separate business case, and a security model for devices without an agent. `PROPOSED`

**First step if approved:** Linux-based gateways, because they extend server support (IOT-02). Industrial control devices stay `DEFERRED`.

## 8. Dependencies and lead items

| Item | Needed for | Outside our control? | Start |
|---|---|---|---|
| Apple developer membership and MDM vendor certificate | MDM-01 | Yes | On approval of Phase 01 |
| Code-signing identities for Windows and macOS | AGT-01 | Partly | Phase 02 |
| Legal entity able to sign platform agreements | Both items above | Partly | Now |
| Android Enterprise approval and quota | MDM-02 | Yes | During R2 |
| Web category data supplier | WEB-04 | Yes | R2.1 |
| Third-party patch catalog: build or license | SWD-03 | Partly | R2.1 |
| Privacy counsel for launch markets | DEV-03, TEN-04 | Partly | Phase 02 |
| Trademark check | Public launch | Partly | Now (OQ-017) |

## 9. Feasibility checks before the MVP baseline is fixed

These are investigations, not product development. Each needs separate approval. `PROPOSED`

| ID | Question | If the answer is no |
|---|---|---|
| FC-1 | Can macOS baseline settings be enforced through Apple's channel in SaaS and self-hosted? | Ship macOS as visibility only and say so (OQ-006) |
| FC-2 | How does ClassGuard behave on a Windows device already managed by Intune? Only one management server is allowed. `VERIFIED: S42` Which functions work on Windows Home, and how can users without administrator rights enroll? `VERIFIED: S47` for the restriction | Use the agent only on such devices; publish the reduced scope |
| FC-3 | Which Linux distributions can meet a common baseline? | Narrow the supported list (OQ-005) |
| FC-4 | Can domain filtering resist bypass by standard users in the main browsers? (MVP-E) | Limit the claim or defer MVP-E |
| FC-5 | Can one general administrator install and upgrade a self-hosted instance? | Delay self-hosted availability |

## 10. Supported operating systems — starting proposal

| OS | Proposal | Reason |
|---|---|---|
| Windows 11 (Pro, Enterprise, Education) | Supported | Current versions |
| Windows 10 22H2 | Supported with a published end date | General support ended on 14 October 2025. Organizations can buy security updates for at most three years. `VERIFIED: S43` Schools are likely to keep it. `ASSUMPTION` |
| Windows Home | **NOT VERIFIED**; assume agent visibility only until FC-2 | Not listed by Microsoft's management overview and policy reference (`VERIFIED: S42, S51`), but listed by Intune (`VERIFIED: S02`) |
| macOS | Current and two previous major versions | Common practice. `ASSUMPTION` |
| Linux | Two or three long-term-support distributions, chosen by customer evidence | Limits test effort |

All entries are `OPEN` until OQ-005 is resolved.

## 11. Scope control

1. New scope is recorded with its segment, evidence, and the item it displaces. `PROPOSED`
2. One customer's request does not change a release unless it serves the chosen beachhead. `PROPOSED`
3. No release begins while the previous one fails its reliability or security criteria (PP-12). `PROPOSED`
4. A change in this document is reflected in the capability map, risks, and discovery report. `PROPOSED`

## 12. Approval

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve MVP scope and exclusions | Do not approve as final yet. Decide OQ-018, OQ-031, OQ-033, and OQ-034 first. Review the steps in §3.7. | Pending | — |
| Choose option A, B, or C for software and updates (§3.6) | Open; the audit favors B | Pending | — |
| Choose education option A, B, or C | B for an Uzbekistan-first launch, after deciding on §4.1; otherwise A | Pending | — |
| Approve three waves for Release 2 | Approve | Pending | — |
| Approve gates for Releases 3 and 4 | Approve | Pending | — |
| Authorize feasibility checks FC-1 to FC-5 | Approve during Phase 02 | Pending | — |
