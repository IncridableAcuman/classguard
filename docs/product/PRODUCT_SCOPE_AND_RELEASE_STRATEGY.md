# ClassGuard — Product Scope and Release Strategy

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `PRODUCT_CAPABILITY_MAP.md`, `DEPLOYMENT_MODELS.md`, `DEVICE_LIFECYCLE.md`, `PRODUCT_RISKS.md` |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. The four-stage frame is `APPROVED` as a planning frame (AD-07). All stage content is `PROPOSED`. Facts are `VERIFIED: Sxx`.

## 1. Recommendation in brief

1. **Keep the four stages** and their order. `PROPOSED`
2. **Define the MVP as "trustworthy visibility and baseline control"** for Windows, macOS, and Linux: 59 capabilities, with patching, software deployment, remote desktop, and wipe held for Release 2. `PROPOSED`
3. **Launch the MVP on SaaS**, with self-hosted as a limited design-partner preview. `PROPOSED` (OQ-003)
4. **Decide on education now.** Schools buy web filtering, which is not in the core MVP. If they are in the first wave, add the small MVP-E increment. If not, remove them from the first wave. `PROPOSED` (OQ-008)
5. **Split Release 2 into three waves.** With 48 capabilities it is too large to deliver safely in one step. `PROPOSED`
6. **Start external approvals early.** Apple and Google control access that ClassGuard cannot obtain by engineering effort alone. `PROPOSED`

No dates are given. Team size and budget are unknown (OQ-018).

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
| MVP | "I know every computer, its security state, and what was done to it, and I can apply a baseline." | 59 |
| MVP-E | "My classroom stays on lesson sites, even offline." | 2 |
| R2 | "I can keep software current, support users remotely, and manage servers." | 48 |
| R3 | "Phones and tablets are in the same console, with personal data left alone." | 7 |
| R4 | "Gateways and connected devices are visible and controlled." | 5 |
| Later | Not scheduled | 7 |

## 3. MVP

### 3.1 In scope

| Outcome | Main capabilities |
|---|---|
| A safe tenant with controlled administrators | TEN-01 to TEN-05, IAM-01 to IAM-06 |
| Devices enrolled with the correct ownership | DEV-01 to DEV-05, AGT-01 to AGT-07, MDM-01 |
| Policies that report the truth | POL-01 to POL-05 |
| Security state visible, baseline enforced where possible | SEC-01 to SEC-03, CMP-01, CMP-02, APP-01 |
| Daily monitoring and action | MON-01 to MON-04, RMT-01, RMT-02, AUT-01, AUT-02, NOT-01, NOT-02 |
| Accountability | AUD-01, AUD-02 |
| A product that can be sold and operated | CORE-01 to CORE-08, LIC-01 to LIC-04 |

### 3.2 Out of scope, with interim guidance

| Not in MVP | Release | What a customer does until then |
|---|---|---|
| OS and application patching | R2.1 | See missing updates (SEC-03); use OS-native update settings |
| Software deployment | R2.1 | Use audited scripts (RMT-01) |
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

This satisfies AD-05, which requires the four models "eventually," without overstating the first release.

### 3.5 Exit criteria

| Area | Condition for general availability |
|---|---|
| Coverage | Published OS matrix, with test evidence for each supported version |
| Reliability | Enrollment, policy, and update success rates meet Phase 02 targets in a pilot |
| Recovery | A faulty agent update is halted and recovered in a drill |
| Security | Independent penetration test completed; no open critical or high findings |
| Isolation | Automated cross-tenant access tests pass |
| Privacy | Boundary matrix (`DEVICE_LIFECYCLE.md` §4.3) verified by test and reviewed by counsel for the launch market |
| Operations | Backup restore, incident response, and support process rehearsed |
| Customers | Design partners use it in daily work and agree to act as references |

## 4. MVP-E: the education decision

**The conflict.** The segment document proposes schools and training centers for Wave 1. Their first need is web control in classrooms, as Guardo PC's offer shows. `VERIFIED: S01` The vision lists no web filtering in its MVP direction. Without a decision, the first wave would be offered a product that does not solve its main problem.

| Option | Content | Advantage | Disadvantage |
|---|---|---|---|
| A. Core MVP only | Move education to Wave 2 | Smallest scope; clear mid-market focus | Loses an accessible local segment and its feedback |
| **B. Core MVP + MVP-E** | Add WEB-01 and WEB-02 for Windows | Serves schools; proves offline policy and tamper resistance under real pressure | Additional work; web filtering is technically demanding |
| C. Education first | Build classroom control before UEM breadth | Fastest local revenue | Competes directly with a narrow, inexpensive product; contradicts the platform positioning |

**Recommendation: B, if the first market is Uzbekistan or a similar one where education access is strong. Otherwise A.** C is not recommended. `PROPOSED` (OQ-002, OQ-008)

Limits of MVP-E: Windows only; domain-level rules; a stated list of tested browsers; standard-user accounts only. A student with local administrator rights is outside the promise. Guardo PC states a similar limit for administrator accounts. `VERIFIED: S01`

## 5. Release 2

Each wave is releasable and has value by itself. `PROPOSED`

| Wave | Theme | Capabilities | Why in this order |
|---|---|---|---|
| **R2.1** (16) | Change at scale | POL-06, POL-07, POL-08, IAM-07, IAM-08, IAM-09, CORE-09, SEC-04, SEC-05, SEC-07, SWD-01, SWD-02, SWD-03, DEV-06, DEV-07, NOT-03 | Rings and approvals come first; then the table-stakes gap closes |
| **R2.2** (19) | Protect and support | WEB-03 to WEB-06, APP-02 to APP-05, RMT-03 to RMT-06, SEC-06, SEC-08, SEC-09, SWD-04, SWD-05, DEV-09, DEV-11 | Builds on exceptions and approvals from R2.1 |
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
| Mobile management needs Apple and Google cloud services. | `VERIFIED: S34`; `ANALYSIS` for Android, from S39 | No air-gapped mobile. |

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
| FC-2 | How does ClassGuard behave on a Windows device already managed by Intune? Only one management server is allowed. `VERIFIED: S42` | Use the agent only on such devices; publish the reduced scope |
| FC-3 | Which Linux distributions can meet a common baseline? | Narrow the supported list (OQ-005) |
| FC-4 | Can domain filtering resist bypass by standard users in the main browsers? (MVP-E) | Limit the claim or defer MVP-E |
| FC-5 | Can one general administrator install and upgrade a self-hosted instance? | Delay self-hosted availability |

## 10. Supported operating systems — starting proposal

| OS | Proposal | Reason |
|---|---|---|
| Windows 11 (Pro, Enterprise, Education) | Supported | Current versions |
| Windows 10 22H2 | Supported with a published end date | General support ended on 14 October 2025. Organizations can buy security updates for at most three years. `VERIFIED: S43` Schools are likely to keep it. `ASSUMPTION` |
| Windows Home | Agent visibility only | Not listed for built-in management. `VERIFIED: S42` |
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
| Approve MVP scope and exclusions | Approve, subject to feasibility checks | Pending | — |
| Choose education option A, B, or C | B for an Uzbekistan-first launch; otherwise A | Pending | — |
| Approve three waves for Release 2 | Approve | Pending | — |
| Approve gates for Releases 3 and 4 | Approve | Pending | — |
| Authorize feasibility checks FC-1 to FC-5 | Approve during Phase 02 | Pending | — |
