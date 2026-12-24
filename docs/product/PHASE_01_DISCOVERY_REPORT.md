# ClassGuard — Phase 01 Discovery Report

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Complete draft; awaiting product owner review |
| Date | 2026-12-24 |
| Next phase | Phase 02 — Requirements Engineering (SRS). **Not started; requires explicit approval.** |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. Facts are `VERIFIED: Sxx` (see `COMPETITOR_ANALYSIS.md` §9).

## 1. Conclusion

ClassGuard is **worth validating, but its viability is not shown**. The working hypothesis is that it can succeed if it starts narrow. `ASSUMPTION` The approved strategy covers eight customer groups, three deployment models, and four device classes. The market already has capable products in every one of these areas, including products that can be self-hosted.

The position to test is a deployment-flexible UEM for mixed Windows, macOS, and Linux estates with privacy limits that administrators cannot switch off. It is unproven. No customer has been interviewed, and no effort has been estimated.

**Evidence needed before calling the product viable:**

| Evidence | Source |
|---|---|
| Buyers in one segment confirm the problem and would replace or add a tool | Interviews |
| Buyers accept a price that covers support and development | Price tests |
| One developer can deliver the chosen first step | Prototypes; budget (OQ-018); timeline (OQ-033) |
| At least one difference matters to buyers | Interviews; comparison with named competitors |
| macOS and Windows management work as assumed | FC-1, FC-2 |

**Seven decision requests with high effect are open** (§8). The team is now decided: one developer with an AI assistant (AD-10 to AD-12). See `PHASE_01_PRODUCT_OWNER_DECISIONS_REPORT.md`.

## 2. Work performed

- Inspected the workspace. It was not a Git repository and contained six Phase 01 documents. They were kept as the basis.
- Researched vendor, platform-owner, government, and legal-press sources.
- Rechecked Guardo PC, Intune, Endpoint Central, Fleet, Miradore, and JumpCloud pricing pages. The other competitor facts were carried over from the earlier draft and were not rechecked.
- Defined 139 capabilities in 19 domains and checked that no capability depends on one from a later release.
- Defined the device lifecycle, deployment models, release strategy, 35 risks, and 35 open questions.

**Not done:** customer interviews, product trials, legal review, market sizing, effort estimates, and technical tests. No code, configuration, or commit was created.

## 3. Documents

| Document | State | Content |
|---|---|---|
| `PRODUCT_VISION.md` | Existing; corrected after the audit | Vision, boundaries, principles, baseline decisions |
| `PRODUCT_MISSION_AND_POSITIONING.md` | Existing; corrected after the audit | Mission, positioning, claims to avoid |
| `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` | Existing; corrected after the audit | Eight segments |
| `COMPETITOR_ANALYSIS.md` | Existing, updated | Ten products including Guardo PC; new finding CF-08; sources S34–S53 |
| `STAKEHOLDER_ANALYSIS.md` | Existing; corrected after the audit | Nine stakeholders; one candidate role (Teacher) |
| `USER_PERSONAS.md` | Existing, unchanged | Six personas |
| `PRODUCT_CAPABILITY_MAP.md` | New | 139 capabilities |
| `DEVICE_LIFECYCLE.md` | New | Eleven stages, four ownership models |
| `DEPLOYMENT_MODELS.md` | New | SaaS, self-hosted, hybrid |
| `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` | New | MVP and release recommendation |
| `PRODUCT_RISKS.md` | New | Risk register |
| `OPEN_QUESTIONS.md` | New | Questions, assumptions, decision log |
| `PHASE_01_DISCOVERY_REPORT.md` | New | This report |

## 4. Competitor findings

1. **Guardo PC is a classroom web blocker, not a UEM.** It supports Windows 10/11 and costs 5,000 UZS per computer per month. `VERIFIED: S01` It is a good example of simplicity, not a benchmark for scope.
2. **ManageEngine Endpoint Central is the closest benchmark.** It offers cloud and on-premises editions from $1.32 per endpoint per month. `VERIFIED: S06` ClassGuard is unlikely to win on price or number of features. `ASSUMPTION`
3. **Self-hosting is not unique.** Fleet and Ivanti offer it too. `VERIFIED: S12, S32`
4. **Microsoft is widening its bundle** in Microsoft 365 E3 and E5 from July 2026. `VERIFIED: S05` Customers already paying for it are difficult first targets.
5. **Fleet offers managed cloud only from 700 hosts.** `VERIFIED: S11` Smaller customers without server skills are a possible opening. `ASSUMPTION`
6. **Managing devices differently by ownership is not unique.** Intune and NinjaOne already do so. `VERIFIED: S02, S03, S25` A narrower idea remains untested: privacy limits that no administrator can switch on, applied to desktops as well as mobile. `ASSUMPTION`
7. **Two competitor facts are uncertain or changing.** Action1's price above 200 endpoints is NOT VERIFIED. Iru announces Linux management as "Coming soon." `VERIFIED: S52`

## 5. Findings that change the plan

| Finding | Effect |
|---|---|
| Apple's management depends on Apple's push service and on a certificate granted on request. `VERIFIED: S34, S35` | Request it early. Air-gapped Mac and iPhone management cannot be promised. |
| Google directs new products to its own cloud API, with quotas and approval. `VERIFIED: S39, S40` | Release 3 depends on Google. |
| A Windows device accepts only one management server through its built-in client. `VERIFIED: S42` | Coexistence with Intune is limited and must be tested. |
| Uzbek law ZRU-1125 (2026) limits mandatory local storage to three data categories, and requires registration of such databases (S48, official text; not reviewed by a lawyer). | Local hosting may be a preference rather than a legal need for many private customers. Counsel must confirm. |
| Schools are proposed as first customers, but the MVP had no web filtering. | Internal conflict. MVP-E adds web rules and a teacher role, but not session cleanup or course software (OQ-008). |
| Release 2 contains 51 capabilities. | Split into three waves. |
| Scripts were planned before second-person approval. | Interim limits are defined; scripts are not ready for fleet-wide production use until approval exists (OQ-024). |
| Software deployment and patching are outside the MVP, although the market treats them as standard. | Two open decisions (OQ-031, OQ-034). |
| The team is one developer (AD-10). | The 66 MVP candidates are too many for a first step. Smaller steps are recommended (scope document §3.7). |

## 6. Scope recommendation

| Release | Recommendation |
|---|---|
| **MVP** | 66 candidate capabilities, not an approved scope: enrollment, inventory, ownership rules, baseline policy, posture, monitoring, audited scripts, audit, compliance evidence. SaaS first, with a self-hosted preview, is `PROPOSED` (OQ-003). |
| **MVP-E** | Optional classroom web control on Windows, if schools are in the first wave. |
| **Release 2** | R2.1 patching, software, and wipe; R2.2 web, applications, and remote desktop; R2.3 servers and automation. Self-hosted general availability. |
| **Release 3** | Android and iOS/iPadOS after platform approvals and customer commitment. |
| **Release 4** | IoT only after a separate business case. |

As currently placed, the MVP will not replace a mature UEM. It suits design partners and smaller customers until patching and software deployment are available (OQ-031, OQ-034).

## 7. Main risks

| ID | Risk | Response |
|---|---|---|
| RSK-01 | Scope overload | One beachhead, gates, cut order, small first steps |
| RSK-26 | One person holds all knowledge | One operating system in depth first; external security review |
| RSK-13 | Compromise of the platform reaches all customers | Threat model, step-up verification, bulk limits, independent tests |
| RSK-14 | Faulty update disables many devices | Staged updates with automatic halt |
| RSK-17 | Customers leave self-hosted servers unpatched | Version visibility, simple upgrades, support policy |
| RSK-08 | Apple or Google withholds or changes access | Early requests, macOS fallback |
| RSK-05, 06 | Bundling and price pressure | Avoid Microsoft-centered buyers; test prices |

The complete register is in `PRODUCT_RISKS.md`.

## 8. Decisions requested

Each item is a request, not a decision. It stays open until the Product Owner records an answer in `OPEN_QUESTIONS.md` §5.

### 8.1 Highest effect on scope

Phase 02 can use the working assumptions in `MVP_DEFINITION.md` §11 until these are decided.

| ID | Decision | Recommendation | Related |
|---|---|---|---|
| DR-01 | Budget and timeline (team size is decided in AD-10) | Provide a budget range; set the timeline after a first prototype | OQ-018, OQ-033 |
| DR-02 | First segment and geography | Medium mixed-OS organizations; add schools and training centers if starting in Uzbekistan | OQ-002 |
| DR-03 | Classroom offer | Decide using scope document §4.1; MVP-E alone is incomplete | OQ-008 |
| DR-04 | First deployment model | SaaS, with self-hosted preview | OQ-003 |
| DR-05 | Role of Guardo PC | Local education reference, not the UEM benchmark | OQ-001 |
| DR-14 | Software deployment and OS updates in the MVP | Open: options A, B, C (scope document §3.6) | OQ-031, OQ-034 |
| DR-15 | Approval of the four ownership models | Confirm; detailed rules stay `PROPOSED` | OQ-032 |

### 8.2 Can be approved together

| ID | Decision | Recommendation |
|---|---|---|
| DR-06 | Vision, principles, and positioning | Approve as a baseline, subject to interviews |
| DR-07 | Capability map | Approve the structure and IDs only; the MVP scope waits for DR-01 and DR-14 |
| DR-08 | Three waves for Release 2; gates for Releases 3 and 4 | Approve |
| DR-09 | "Never" privacy boundaries (`DEVICE_LIFECYCLE.md` §4.3) | Approve |
| DR-10 | Hybrid as cloud control with local relay; air-gapped for Windows and Linux only | Approve |
| DR-11 | Read-only Operator is strictly read-only | Approve |
| DR-12 | Start external items: Apple certificate, trademark search, privacy counsel | Approve now |
| DR-13 | Customer interviews and feasibility checks FC-1 to FC-5 in Phase 02 | Approve |

## 9. Unresolved questions

`OPEN_QUESTIONS.md` holds 35 questions: 9 with high effect, 18 for Phase 02, and 8 later. It also lists 15 assumptions with a way to test each.

## 10. Traceability

| Brief task | Document | Baseline inputs |
|---|---|---|
| 1 Product vision | `PRODUCT_VISION.md`, `PRODUCT_MISSION_AND_POSITIONING.md` | AD-03 |
| 2 Competitors | `COMPETITOR_ANALYSIS.md` | AD-06 |
| 3 Segments | `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` | AD-01, AD-09 |
| 4 Stakeholders | `STAKEHOLDER_ANALYSIS.md` | — |
| 5 Personas | `USER_PERSONAS.md` | — |
| 6 Capabilities | `PRODUCT_CAPABILITY_MAP.md` | AD-03, AD-04 |
| 7 Lifecycle | `DEVICE_LIFECYCLE.md` | AD-05 |
| 8 Deployment | `DEPLOYMENT_MODELS.md` | AD-02 |
| 9 Scope and releases | `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` | AD-04, AD-07 |
| 10 Risks and questions | `PRODUCT_RISKS.md`, `OPEN_QUESTIONS.md` | — |

## 11. Recommended next phase

**Phase 02 — Requirements Engineering (SRS)**, based on `MVP_DEFINITION.md`. The current plan is in `PHASE_01_FINALIZATION_REPORT.md`. Original suggested order:

1. Record the decisions in `OPEN_QUESTIONS.md` §5.
2. Interview target buyers and update segments and personas.
3. Run the approved feasibility checks.
4. Write requirements by capability ID, with measurable targets and acceptance criteria.
5. Produce the OS support matrix, permission model, data inventory, and threat model.

Phase 01 ends here. Phase 02 will not begin without explicit approval.
