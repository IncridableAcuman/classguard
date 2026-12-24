# ClassGuard — Phase 01 Audit Report

| Field | Value |
|---|---|
| Audit date | 2026-12-24 |
| Scope | 13 Phase 01 documents in `docs/product/`, at commit `e7ce375` on `main` |
| Type | Audit only. No Phase 01 document was modified. |
| Readiness decision | **CONDITIONALLY READY** (§12) |

**Limit on independence.** The auditor is the same AI assistant that wrote seven of the 13 documents and edited two others in the previous session. The audit therefore relied on checks that can be repeated: scripts, direct quotations, and fresh retrieval of sources. It does not replace a review by a second person, which is recommended for §5 and §7.

**Result terms.** PASS: evidence supports it. WARNING: usable, but with a defect. FAIL: contradicts evidence or an instruction. NOT VERIFIED: could not be established.

## 1. Executive Summary

| Question | Answer |
|---|---|
| Overall status | Complete as a document set. Not yet reliable as a baseline. |
| Completeness | 13 of 13 documents exist and address their brief. |
| Ready for approval? | Direction: yes. MVP scope, differentiation claim, and competitor data: not until corrected or decided. |
| Findings | 0 critical, 6 high, 13 medium, 5 low, 1 info |

**Main strengths**

- The four approved strategic decisions are kept in all documents. No document removes a segment, deployment model, or device class.
- IDs are sound: 128 capabilities, 28 risks, 30 open questions, 15 assumptions, and 46 sources, with no undefined reference found.
- No capability depends on one from a later release.
- Platform-owner constraints (Apple, Google, Microsoft) are identified and mostly well sourced.
- Assumptions are usually labeled, and external claims are restrained.

**Main weaknesses**

1. **Demand is unproven.** No buyer was interviewed, and team size and budget are unknown. The scope cannot be called realistic.
2. **The MVP is both too broad and missing key value.** It lists 59 capabilities but leaves out software installation and patching, which the project's own personas and competitor analysis expect.
3. **The leading differentiator is overstated.** Microsoft documentation already in the source list describes management methods that differ by device ownership.
4. **Some competitor facts are wrong or out of date**, including two that supported "opportunities" for ClassGuard.
5. **Foundational items are missing**: administrator recovery, key and secret management, consent records, and device import.

## 2. Document Inventory

| Document | Exists | Quality | Issues | Status |
|---|---|---|---|---|
| `PRODUCT_VISION.md` | Yes | Good | Some approval labels broader than the evidence (F-06, F-07); mixed product category name (F-20) | WARNING |
| `PRODUCT_MISSION_AND_POSITIONING.md` | Yes | Good | Differentiator evidence (F-04); positioning chart is opinion, and says so | WARNING |
| `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` | Yes | Good | Hypotheses only (F-01); Wave 1 conflicts with MVP (F-03) | WARNING |
| `COMPETITOR_ANALYSIS.md` | Yes | Fair | Incorrect or outdated entries (F-08, F-09, F-12, F-19) | FAIL for the affected entries; otherwise WARNING |
| `STAKEHOLDER_ANALYSIS.md` | Yes | Good | No teacher role (F-03); approval design conflicts with release plan (F-05) | WARNING |
| `USER_PERSONAS.md` | Yes | Good | Composite personas, not validated; workflows exceed the MVP (F-02) | WARNING |
| `PRODUCT_CAPABILITY_MAP.md` | Yes | Good | Missing foundations (F-14); dependency modeling (F-13) | WARNING |
| `DEVICE_LIFECYCLE.md` | Yes | Good | No server, mobile, or IoT lifecycle (F-17); no security-response stage | WARNING |
| `DEPLOYMENT_MODELS.md` | Yes | Good | Single-tenant SaaS missing (F-16); legal section can now be updated (F-18) | WARNING |
| `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` | Yes | Good | MVP size and value (F-02); Windows Home (F-10) | WARNING |
| `PRODUCT_RISKS.md` | Yes | Fair | No named owners, dates, or dependencies; missing risks (F-15) | WARNING |
| `OPEN_QUESTIONS.md` | Yes | Good | Two key questions missing (F-02, F-16) | WARNING |
| `PHASE_01_DISCOVERY_REPORT.md` | Yes | Good | "Viable" conclusion too strong (F-01); workspace statement outdated (F-24) | WARNING |

## 3. Strategic Alignment Results

| Approved decision (audit brief §1) | Evidence | Result |
|---|---|---|
| 1. All organization types | AD-01, AD-09; eight segments in the segment document §3. Sequencing is explicitly "not a removal." | PASS |
| 2. Hybrid deployment direction | AD-02; `DEPLOYMENT_MODELS.md` covers all three models. SaaS-first is marked PROPOSED. | PASS. "Hybrid" itself remains undefined (OQ-004). |
| 3. Universal Endpoint Management Platform | AD-03. Positioning uses "Unified Endpoint Management." | WARNING (F-20) |
| 4. Desktop, laptop, servers, mobile, future IoT | AD-04; R2.3 servers, R3 mobile, R4 IoT | PASS |
| Initial focus: Windows, Linux, macOS | AD-04; MVP covers all three | PASS for intent. Depth on macOS is conditional (OQ-006). |

**Ownership models: confirmation needed.** The two instructions differ:

- The Phase 01 brief placed corporate-owned, BYOD, shared, and kiosk in §3.5, under the heading "Approved Strategic Decisions" and the sentence "The following decisions have already been approved."
- The audit brief lists four approved decisions. Ownership models are not among them, and must stay PROPOSED unless explicit approval exists in the documentation or conversation.

The first brief appears to meet that test, so AD-05 was not invented. Because the newer list omits it, this audit treats the status as **NOT VERIFIED** until the Product Owner confirms it (F-06). The detailed rules, including the "Never" boundaries, are correctly marked PROPOSED.

## 4. Critical Findings

No finding is rated CRITICAL, because nothing has been built or sold and every issue can be corrected in documents or by a decision.

### HIGH

| ID | Affected document | Description | Evidence | Business impact | Recommended action |
|---|---|---|---|---|---|
| F-01 | Discovery report §1; segments; vision | **Viability and demand are not demonstrated.** The report calls the idea "viable… if it starts narrow." | The same report lists "customer interviews… market sizing, effort estimates" as not done. OQ-018 is open. | Investment could be based on an untested belief. | Replace "viable" with "worth validating." Interview buyers before fixing scope. |
| F-02 | Scope §3; personas; open questions | **The MVP omits core buyer value, and no open question asks about it.** | Competitor analysis §7.1 lists patch and software lifecycle as table stakes. UP-01 workflow 4 "installs the standard software set." Scope §3.2 moves both to R2.1. `OPEN_QUESTIONS.md` has no matching question. | Weak trials; difficult to charge for. | Add a decision on a small software and update slice (§5.5). |
| F-03 | Segments §6; scope §4; stakeholders; personas | **MVP-E does not complete the education case.** It adds domain rules only. | UP-04 also expects session cleanup (DEV-11, R2.2), course software (R2.1), and separate teacher capabilities. No teacher role exists in the stakeholder list, although WEB-05 names one. | A school pilot could fail even with web filtering. | Define the smallest complete classroom scenario, or move schools out of Wave 1. |
| F-04 | Vision USP-02; discovery report §4; competitor analysis §7.2 | **"Ownership-aware privacy" is presented as the strongest differentiator with thin evidence.** | Microsoft's page (S02) lists "personally owned with a work profile," "corporate owned work profile," "fully managed," and "dedicated" methods. NinjaOne's FAQ (S25) says wipe depends on "ownership model." | The main message could be disproved by a buyer. | Narrow the claim to what may be distinct: fixed limits that administrators cannot change, on desktops as well as mobile. Test it with buyers. |
| F-05 | OQ-024; IAM-09; RMT-01; stakeholders §6.1 | **Protection arrives after the power it should control.** | OQ-024 recommends second-person approval for "large bulk scripts." Scripts ship in the MVP; IAM-09 ships in R2. | One stolen administrator account could run code on the whole fleet. | Bring a minimal approval into the MVP, or set a low fixed device limit for scripts until R2. |
| F-14 | Capability map | **Foundational capabilities are missing.** | See §7.2. For example, stakeholders §4 (SH-03) requires a recovery path for administrator lock-out, but no capability provides it. | Lock-out, unrecoverable keys, or failed migrations. | Add the items in §7.2 to the map. |

### MEDIUM

| ID | Affected document | Description | Evidence | Business impact | Recommended action |
|---|---|---|---|---|---|
| F-06 | Vision AD-05; lifecycle | Approval status of ownership models needs confirmation. | §3 above | Unclear baseline | Product Owner confirms or changes to PROPOSED. |
| F-07 | Vision; capability map; lifecycle | Some APPROVED labels go beyond the evidence. | The 19 domains and 11 stages were a requested document structure, not product decisions. AD-07 combines APPROVED with stages the brief calls "proposed stages, not rigid commitments." Guardo is APPROVED as the reference in AD-06 but an ASSUMPTION in A-06. | Suggestions may be mistaken for decisions | Relabel as PROPOSED; align AD-06 and A-06. |
| F-08 | Competitor analysis §4.1, §6 | **Iru: Linux is said not to be listed.** The current pricing page lists it. | Fresh retrieval of S27 | A listed "opportunity" is invalid | Correct the row and the opportunity. |
| F-09 | Competitor analysis §4.1, §7.3 | **Action1: "quote only" above 200 endpoints is uncertain.** A search excerpt attributed to its pricing page shows from $4 per endpoint per month for 200–1,000 endpoints, plus a support fee. Other Action1 pages still say custom quote. | The page itself returned HTTP 403 again | Incorrect price comparison | Mark NOT VERIFIED; check manually in a browser. |
| F-10 | Scope §10; lifecycle §4.4; capability map §5 | **Windows Home conclusion is not settled.** The documents rely on one page that omits Home. Intune's page lists Windows 11 Home as supported. | S42 compared with S02 | BYOD scope may be wrong | Mark NOT VERIFIED; include in FC-2. |
| F-11 | Capability map §5; lifecycle §2 | A Windows enrollment limit is missing: standard users and the built-in administrator account cannot enroll through built-in management. | Microsoft Learn, *Mobile device enrollment* (N-1) | Self-enrollment may fail for ordinary users | Add to constraints and FC-2. |
| F-13 | SEC-02, WEB-03, MDM-01 | **Dependency modeling blocks Windows and Linux on Apple.** SEC-02 covers all three systems but depends on MDM-01, which depends on an Apple certificate. MDM-01 is also P0 while its inclusion is an open question. | Capability map §3.7, §3.18; OQ-006 | False critical path | Split enforcement by OS; make MDM-01 conditional. |
| F-15 | Risk register | Generic owners, no time frame for likelihood, no dependency field, and missing risks. | §9.2 | Risks cannot be managed | Extend the register. |
| F-16 | Deployment models; OQ-013 | **Single-tenant SaaS is not covered.** The segment document's OQ-013 asks about tenancy options, but the central register reduced it to regions and residency. | `TARGET_MARKET…` §7 compared with `OPEN_QUESTIONS.md` §3 | Regulated buyers often ask about it; affects design | Restore the question; describe the option. |
| F-17 | Lifecycle | Differences for servers, mobile, and IoT are not described. There is no security-response stage, only a "Suspended" state. | Lifecycle §2, §4 | Later phases lack input | Add a platform view and a response path. |
| F-18 | Deployment models §4; RSK-22 | The legal section relied on press. **The official text is available** and supports the main point, but adds a database-registration duty that is not mentioned. | §7.4 | Incomplete compliance input | Update from the official text; keep counsel review. |
| F-19 | Competitor analysis §5.2 | Web-filtering cells are unreliable. Miradore is "Yes," but its profile documentation indicates iOS only, with separate methods for Android. Intune is "Not verified," although Microsoft documents this function in Defender for Endpoint. | N-3, N-4 | Web control may be overestimated as a gap | Change to "Partial" and add notes. |
| F-21 | All documents | Labels outside the permitted five are used as conclusions: ANALYSIS appears 27 times. VERIFIED is explained as a source marker. | Script count | Breaks the labeling rule | Convert ANALYSIS to PROPOSED or ASSUMPTION. |

### LOW and INFO

| ID | Severity | Affected document | Description | Evidence and impact | Recommended action |
|---|---|---|---|---|---|
| F-12 | LOW | Competitor analysis; discovery report §4; RSK-07 | S31 is cited for Ivanti's on-premises option, but that page does not state it. S32 does ("on-prem Endpoint Manager"). | Correct conclusion, weak citation | Cite S32. |
| F-20 | LOW | Vision; positioning | "Unified" and "Universal" are both used for the category. | Approved wording is "Universal" | Choose one external term. |
| F-22 | LOW | Five documents | The six Mermaid diagrams were not rendered. | §10.3 | Render them before publishing. |
| F-23 | LOW | Discovery report §8 | DR-07 asks for MVP approval "subject to feasibility checks" that would run after approval. | Approval could be read as final | Use a two-step approval. |
| F-24 | LOW | Discovery report §2 | It says the workspace is not a Git repository. One now exists, with a GitHub remote. | Outdated. Strategy documents are now stored remotely. | Update the text; confirm the repository's visibility is intended. |
| F-25 | INFO | This report | Same author for much of the material and the audit. | See the opening note | Obtain a second human review. |

## 5. MVP Scope Assessment

All classifications here are audit recommendations (PROPOSED). They do not change the release plan.

### 5.1 What the 59 capabilities are

They are **high-level capability descriptions**, not 59 independent deliverables:

- **Uneven size.** "Saved views" (CORE-04) and "Apple management channel" (MDM-01) each count as one.
- **Not independent.** Most cannot be used without the enrollment, identity, and task-delivery foundation.
- **Multiplied by OS.** At least 16 need separate work on Windows, macOS, and Linux: AGT-01, AGT-03 to AGT-07, DEV-01, DEV-02, DEV-05, SEC-01 to SEC-03, MON-02, RMT-01, RMT-02, NOT-02. (Auditor's estimate.)
- **Not prioritized enough.** 44 of 59 are P0, which leaves little room to decide what gives way.

**Conclusion:** the scope is excessively broad for a first usable product from an early-stage team. That judgment is qualitative. Team capacity is unknown (OQ-018), so no duration or cost can be stated.

### 5.2 Classification summary

| Recommendation | Count | Capabilities |
|---|---|---|
| MUST HAVE | 30 | CORE-01, CORE-02, CORE-07, IAM-01, IAM-02, IAM-04, TEN-01 to TEN-04, DEV-01 to DEV-05, AGT-01 to AGT-04, POL-01 to POL-03, POL-05, SEC-01 to SEC-03, MON-01, RMT-01, AUT-02, AUD-01 |
| SHOULD HAVE | 21 | CORE-03, CORE-05, CORE-06, IAM-03, IAM-05, IAM-06, TEN-05, AGT-05 to AGT-07, POL-04, MON-03, MON-04, RMT-02, CMP-01, CMP-02, NOT-01, AUD-02, LIC-01, LIC-02, MDM-01 |
| COULD HAVE | 6 | CORE-04, CORE-08, APP-01, MON-02, AUT-01, NOT-02 |
| OUT OF MVP | 2 | LIC-03, LIC-04 |

### 5.3 Assessment of each capability

Value and complexity: H high, M medium, L low. These are expert judgments, not estimates of effort. Dependencies are taken from the capability map.

| ID | Capability | Value | Complexity | Depends on | Security implication | Operational need | Essential for first usable product? | Recommendation |
|---|---|---|---|---|---|---|---|---|
| CORE-01 | Administration console | H | M | — | Web attack surface | Availability | Yes. Basic console only | MUST HAVE |
| CORE-02 | Device task delivery | H | H | — | Instructions must be authentic | Queue monitoring | Yes. Everything depends on it | MUST HAVE |
| CORE-03 | Public API | M | M | IAM-02, IAM-05 | Token misuse | Versioning, limits | No. Internal use first; publish later | SHOULD HAVE |
| CORE-04 | Search and saved views | M | L | — | Respect scope | None special | No. Basic search belongs to CORE-01 | COULD HAVE |
| CORE-05 | Localization | M | M | — | None special | Translation upkeep | No. Depends on first market (OQ-002) | SHOULD HAVE |
| CORE-06 | Customer data export | M | L | IAM-02 | Bulk data leak | None special | No. Simple file export is enough | SHOULD HAVE |
| CORE-07 | Platform operations view | M | M | — | Must hide customer content | On-call duty | Yes. Needed to run any SaaS | MUST HAVE |
| CORE-08 | Self-hosted lifecycle | M | H | — | Customer-run patching | High support load | No. Preview only (OQ-003) | COULD HAVE |
| IAM-01 | Administrator accounts with MFA | H | M | — | Primary defense | Recovery process | Yes. Needs administrator recovery (G-1) | MUST HAVE |
| IAM-02 | Predefined roles with scope | H | M | TEN-02 | Least privilege | None special | Yes. A few fixed roles | MUST HAVE |
| IAM-03 | Single sign-on | M | M | IAM-01 | Trust in identity provider | Customer setup help | No. Depends on first customers (OQ-028) | SHOULD HAVE |
| IAM-04 | Step-up verification | H | L | IAM-01 | Limits stolen sessions | None special | Yes. Before any script function | MUST HAVE |
| IAM-05 | Service credentials | M | M | IAM-02 | Secret handling | Rotation | No. Follows CORE-03 | SHOULD HAVE |
| IAM-06 | Controlled vendor support access | H | M | IAM-02, AUD-01 | Vendor misuse | Support process | No. Until built: no vendor access to content | SHOULD HAVE |
| TEN-01 | Tenant lifecycle and isolation | H | H | — | Isolation failure is severe | Provisioning | Yes. Foundation | MUST HAVE |
| TEN-02 | Organization structure | H | M | TEN-01 | Scope boundary | None special | Yes. Keep the hierarchy shallow | MUST HAVE |
| TEN-03 | Device groups | H | M | TEN-02 | Wrong target risk | None special | Yes. Static groups first | MUST HAVE |
| TEN-04 | Retention and privacy settings | M | M | TEN-01 | Privacy control | Deletion jobs | Yes. Fixed defaults first | MUST HAVE |
| TEN-05 | Tenant closure | M | M | CORE-06, DEV-05 | Complete deletion | Evidence | No. Documented manual process at first | SHOULD HAVE |
| DEV-01 | Enrollment | H | H | AGT-01, AGT-02, TEN-02 | Leaked enrollment codes | Support load | Yes. Foundation | MUST HAVE |
| DEV-02 | Hardware and software inventory | H | M | DEV-01 | Data minimization | Storage growth | Yes. First visible value | MUST HAVE |
| DEV-03 | Ownership classification | H | M | DEV-01, TEN-04 | Enforces limits | Correct classification | Yes. Subject to F-06 | MUST HAVE |
| DEV-04 | Device record and timeline | H | M | DEV-02 | Scope checks | None special | Yes. Simple timeline | MUST HAVE |
| DEV-05 | Retirement and release | H | M | DEV-01, CORE-02 | Orphaned control | Unconfirmed cases | Yes. Foundation | MUST HAVE |
| AGT-01 | Signed agent packages | H | H | — | Signing keys | Signing service | Yes. Three packaging systems | MUST HAVE |
| AGT-02 | Device identity and protected communication | H | H | — | Core trust | Credential renewal | Yes. Foundation | MUST HAVE |
| AGT-03 | Controlled agent updates | H | H | AGT-01, CORE-02 | Largest outage risk | Release control | Yes. Cannot be added safely later | MUST HAVE |
| AGT-04 | Offline operation | H | M | AGT-02, POL-01 | Stale policy | None special | Yes. Last policy persists | MUST HAVE |
| AGT-05 | Tamper resistance | M | H | AGT-02 | Bypass | False alarms | No. Basic protection first; full if MVP-E | SHOULD HAVE |
| AGT-06 | Agent transparency view | M | L | DEV-03 | Transparency | Text upkeep | No. Becomes MUST if BYOD is offered | SHOULD HAVE |
| AGT-07 | Agent health and diagnostics | H | M | AGT-02 | Diagnostic data leak | Support tool | No. Basic version and error state | SHOULD HAVE |
| POL-01 | Policy authoring and templates | H | M | TEN-02 | Unsafe settings | Template upkeep | Yes. Few templates | MUST HAVE |
| POL-02 | Targeting | H | M | POL-01, TEN-03, DEV-03 | Wrong target risk | None special | Yes. Foundation | MUST HAVE |
| POL-03 | Delivery and enforcement evidence | H | M | POL-02, CORE-02 | False assurance | None special | Yes. Core promise | MUST HAVE |
| POL-04 | Effective policy and conflicts | M | M | POL-02 | Unexpected result | None special | No. Avoid by simple precedence at first | SHOULD HAVE |
| POL-05 | Versioning and rollback | H | M | POL-01, AUD-01 | Traceable change | None special | Yes. Needed to recover | MUST HAVE |
| SEC-01 | Security posture visibility | H | M | DEV-02 | Data accuracy | OS changes | Yes. Main reason to buy | MUST HAVE |
| SEC-02 | Baseline enforcement | H | H | POL-02, SEC-01, MDM-01 | Can lock users out | Recovery help | Yes. Few settings; per OS (F-13) | MUST HAVE |
| SEC-03 | Missing-update visibility | H | M | DEV-02 | Accuracy | Update data source | Yes. Strong value at lower risk | MUST HAVE |
| APP-01 | Unwanted-software detection | M | L | DEV-02 | Privacy on BYOD | List upkeep | No. A report can replace it | COULD HAVE |
| MON-01 | Connection state and staleness | H | L | AGT-02 | Trust in data | None special | Yes. Foundation | MUST HAVE |
| MON-02 | Basic health | M | L | DEV-02 | Low | Thresholds | No. Useful, not decisive | COULD HAVE |
| MON-03 | Alert rules | H | M | MON-01, NOT-01 | Alert fatigue | Tuning | No. A few fixed alerts | SHOULD HAVE |
| MON-04 | Fleet dashboard | H | M | MON-01, SEC-01 | Scope checks | None special | No. One simple page | SHOULD HAVE |
| RMT-01 | Audited script execution | H | H | CORE-02, IAM-04, AUD-01, AUT-02 | Highest-risk function | Audit review | Yes. Needs limits and approval (F-05) | MUST HAVE |
| RMT-02 | Basic device actions | H | M | CORE-02, IAM-02 | Lock misuse | None special | No. Restart and sync first | SHOULD HAVE |
| CMP-01 | Compliance rules and state | H | M | SEC-01, POL-03 | False assurance | Rule upkeep | No. Can start as posture status | SHOULD HAVE |
| CMP-02 | Evidence export | M | L | CMP-01, AUD-01 | Sensitive export | None special | No. File export | SHOULD HAVE |
| AUT-01 | Scheduled tasks | M | M | RMT-01 | Unattended change | Failure handling | No. First cut | COULD HAVE |
| AUT-02 | Bulk-action limits | H | M | CORE-02, IAM-02 | Limits damage | Default limits | Yes. Before scripts | MUST HAVE |
| NOT-01 | Console and email notifications | H | L | CORE-01 | Data in email | Delivery service | No. Email for key alerts | SHOULD HAVE |
| NOT-02 | End-user notices | M | L | AGT-06 | Low | Text upkeep | No. Could wait except BYOD | COULD HAVE |
| AUD-01 | Protected audit log | H | M | IAM-01 | Tamper detection | Retention | Yes. Foundation | MUST HAVE |
| AUD-02 | Standard reports | H | M | DEV-02, CMP-01 | Scope checks | None special | No. Two or three reports | SHOULD HAVE |
| LIC-01 | Plans and entitlements | M | M | TEN-01 | Low | None special | No. Manual flags work for a pilot | SHOULD HAVE |
| LIC-02 | Usage metering | M | L | LIC-01, DEV-01 | Low | Disputes | No. Simple device count | SHOULD HAVE |
| LIC-03 | Trial | M | M | LIC-01 | Trial abuse | Follow-up | No. Create trials manually | OUT OF MVP |
| LIC-04 | Self-hosted and offline licensing | L | M | LIC-01, CORE-08 | License tampering | Renewal help | No. Needed for self-hosted GA, not a preview | OUT OF MVP |
| MDM-01 | Apple management channel (macOS first) | H | H | DEV-01, AGT-02 | Certificate and key custody | Yearly renewal | No. Conditional on FC-1 (OQ-006) | SHOULD HAVE |

### 5.4 Major dependencies and scope risks

| Topic | Assessment |
|---|---|
| Foundation chain | TEN-01, IAM-01/02, AGT-01/02, CORE-02, AUD-01, then DEV-01, then all others. A delay here delays everything. |
| Highest-complexity items | CORE-02, CORE-08, TEN-01, DEV-01, AGT-01, AGT-02, AGT-03, AGT-05, SEC-02, RMT-01, MDM-01. Eight of these eleven are MUST. |
| External dependency | MDM-01 needs a certificate granted by Apple. SEC-02 on macOS depends on it. |
| Three OSs at once | The approved focus includes all three. It does not say that all must reach the same depth on the same day. That choice belongs to the Product Owner. |
| Self-hosted preview | CORE-08 and LIC-04 add a second operating model before the first one is proven. |
| Safety before scripts | IAM-04, AUT-02, and AUD-01 must precede RMT-01; see also F-05. |

### 5.5 Can an MVP without patching and software deployment provide enough value?

**For a design-partner pilot: yes.** Inventory, security posture, missing-update visibility, and audited scripts solve a real problem for organizations that have no tool today.

**For general commercial sale: probably not.** The project's own evidence points against it:

- Competitor analysis §7.1 calls patch and software lifecycle table stakes.
- UP-01, a high-priority persona, installs standard software for each new employee.
- Action1 offers patching free for the first 200 endpoints. Small buyers can compare directly.
- Using scripts to install software moves the risk to the function that is hardest to protect.

This is reasoning from desk research. Only buyers can confirm it.

| Option | Content | Advantage | Disadvantage |
|---|---|---|---|
| A. Keep the plan | 59 capabilities, no patching or deployment | No replanning | Broad, but with weak purchase value |
| **B. Pilot, then commercial MVP** (auditor's recommendation) | Pilot: the 30 MUST items. Commercial MVP: SHOULD items plus a small slice: install and remove a verified package, and enforce OS updates, starting on Windows | Earlier learning; stronger offer | Needs parts of SWD-01, SWD-02, and SEC-04 earlier, with a simple staged rollout |
| C. Add full patching and deployment | 59 plus R2.1 items | Strongest offer | Unrealistic for a small team |

### 5.6 Feasibility conclusion

**The MVP is technically plausible, but its scope is not shown to be feasible.** Reduce the first usable product to the MUST set, confirm capacity, and decide between options A, B, and C before writing detailed requirements.

## 6. Competitor Research Quality

All ten requested products are covered. Most sources are official vendor pages. No publication dates are recorded, only one access date. No product was tested.

"Rechecked" means that the page was retrieved again on 2026-12-24, during this audit or the preceding session.

### 6.1 Verified

| Claim | Source | Note |
|---|---|---|
| Guardo PC: scope, Windows 10/11, 5,000 UZS, 7-day trial | S01, https://guardo.uz/ | Rechecked; vendor claims |
| Intune: Plan 1 $8, Plan 2 $4, Suite $10; bundle changes from July 2026 | S05 | Rechecked |
| Intune: Windows Server only as nonproduction preview | S02, updated 2026-07-01 | Rechecked |
| Endpoint Central: four editions from $1.32 to $2.82, 25 endpoints free, minimum 50 | S06 | Rechecked |
| Endpoint Central: cloud and on-premises differences (DLP, EDR) | S07 | Rechecked |
| JumpCloud: $9 and $13 packages, $5 device management | S10 | Rechecked |
| Fleet: free self-hosted, $7 Premium, managed cloud from 700 hosts, air-gapped option | S11, S12 | Rechecked |
| Miradore: prices, 50 free devices, no Linux | S15, S17 | Rechecked |
| NinjaOne: $1.50 to $3.75, cloud-native, no native install blocking | S24, S25 | Rechecked; price applies to its commercial instance |

### 6.2 Partially verified

| Claim | Problem |
|---|---|
| Action1: 200 free endpoints | Consistent in several Action1 pages, but the pricing page cannot be retrieved by tools |
| Ivanti: on-premises option | Supported by S32, not by the cited S31 |
| Miradore: web filtering "Yes" | Listed on the pricing page; platform coverage appears limited (N-3) |
| Intune: tvOS and visionOS | Not found in the list of supported systems as retrieved from S02 |
| Endpoint Central: application control "edition-dependent" | S07 shows it as an add-on for paid editions |

### 6.3 Outdated or incorrect

| Claim | Current evidence |
|---|---|
| Iru does not list Linux | S27 now lists Linux |
| Action1 has no published paid price | Conflicting: a search excerpt shows from $4 per endpoint per month; other pages say custom quote |

### 6.4 Unsupported or not verified

| Claim | Reason |
|---|---|
| No reviewed product has a consistent ownership model | Contradicted in part by S02 and S25 (F-04) |
| JumpCloud patch and platform details | S09 could not be retrieved in this audit |
| Positioning chart coordinates | Author's opinion, labeled as an assumption |
| Fleet managed-cloud threshold is an opening for ClassGuard | Reasonable inference; no buyer evidence |

### 6.5 New research in this audit

Accessed 2026-12-24. These sources are not part of the original documents.

| ID | Source | Used for |
|---|---|---|
| N-1 | Microsoft Learn, *Mobile device enrollment*, updated 2025-08-04: https://learn.microsoft.com/en-us/windows/client-management/mobile-device-enrollment | Enrollment limits (F-11) |
| N-2 | Lex.uz, Law ZRU-1125 of 26 March 2026, Russian text: https://lex.uz/ru/docs/8104580 and https://lex.uz/ru/doc-passport/8104580 | Data location (F-18) |
| N-3 | Miradore, *Configuration profiles*: https://www.miradore.com/knowledge/features/configuration-profiles/ (search excerpt only) | Web filtering (F-19) |
| N-4 | Microsoft Learn, *Web content filtering*: https://learn.microsoft.com/en-us/defender-endpoint/web-content-filtering (search excerpt only) | Web filtering (F-19) |
| N-5 | Action1 pricing: https://action1.com/pricing (search excerpt only) | Price conflict (F-09) |

## 7. Security and Compliance Gaps

### 7.1 Coverage

| Area | Result | Evidence |
|---|---|---|
| Role-based access and least privilege | PASS at discovery level | IAM-02, IAM-08, PP-03, stakeholders §6.2 |
| Tenant isolation | PASS at discovery level | TEN-01; isolation tests in scope §3.5 |
| Agent authentication and device identity | PASS at discovery level | AGT-02; lifecycle stage 3 |
| Auditability and administrative accountability | PASS at discovery level | AUD-01, IAM-06, RMT-06 |
| Remote command authorization | WARNING | IAM-04 and AUT-02 exist; second approval arrives after scripts (F-05) |
| Secure communication | WARNING | One phrase in AGT-02. No statement on server-to-server or relay traffic. |
| Zero-trust principles | WARNING | Not named as a ClassGuard principle; partly present through PP-03 and AGT-02 |
| Secrets management | FAIL | Only the words "secrets handling" in PP-05 |
| Data protection | FAIL | No requirement for encryption of stored data or backups |
| Privacy | WARNING | Strong boundaries; no consent record or process for personal-data requests |

FAIL here means that the area is absent from the documents, not that a system is insecure.

### 7.2 Missing foundational capabilities

| Gap | Missing item | Why it is needed |
|---|---|---|
| G-1 | Administrator recovery and emergency access | Required by stakeholders §4 (SH-03); no capability provides it |
| G-2 | Key and secret management, including Apple push certificates, signing keys, integration secrets, and later recovery keys | Loss or theft affects every device |
| G-3 | Protection of stored data and backups | Basis for customer trust |
| G-4 | Consent and notice record | Lifecycle and UP-05 require agreement; nothing stores the proof |
| G-5 | Handling of personal-data requests | Listed as a success measure in the vision §11, but no capability exists |
| G-6 | Import and migration | Segments §5 lists it; UP-02 workflow 6 depends on it |
| G-7 | Vulnerability reporting, security advisories, and incident process | Assumed by RSK-13 and RSK-17, but not planned as a deliverable |
| G-8 | Agent and server version compatibility | Stated as a deployment constraint, but has no capability or owner |
| G-9 | Teacher or classroom role | Needed for MVP-E |

G-1 to G-3 belong in the first usable product. G-4 is required before BYOD is offered.

### 7.3 Ownership and privacy boundaries

| Topic | Result | Comment |
|---|---|---|
| Different boundaries for each model | PASS | Lifecycle §4.3 |
| Remote wipe limits | PASS | Never for BYOD; approval for others |
| Transparency | PASS | AGT-06; sequence diagram |
| Personal data separation on desktops | WARNING | Correctly identified as weak; the solution is a reduced mode, not real separation |
| Enrollment consent | WARNING | Flow described; no record (G-4). In employment and schools, consent may not be a sufficient legal basis. Counsel must decide. |
| Administrator permissions on personal devices | PASS | Stakeholders §6.2, rule 7 |
| Approval status | NOT VERIFIED | F-06 |

### 7.4 Uzbekistan: legal information by reliability

| Class | Content |
|---|---|
| **Official source, read through an extraction tool in Russian (N-2)** | Law ZRU-1125 of 26 March 2026 restates Article 27¹. Storage in Uzbekistan is mandatory for biometric data, genetic data, and data of users of telecom operators working in the country. Other personal data may be stored and processed abroad if one of three conditions is met: a country recognized as adequate; standard contractual clauses or binding corporate rules that meet official requirements; or international standards from an approved list. Databases under mandatory local storage must be registered in the State Register. |
| **Secondary sources only (S45)** | The list of 49 countries; breach notification within 24 and 72 hours. |
| **Unverified assumptions** | That private customers therefore have no legal need for local hosting. That public bodies follow the same rule. That ClassGuard will hold no data in the mandatory categories. |
| **Requires qualified counsel** | Role of ClassGuard as operator or processor; children's data; employee monitoring; public-sector rules; the condition that applies to hosting outside the country. |

This table reports text. It is not legal advice.

## 8. External Dependencies

| Dependency | Needed for | Prerequisite | Verified? |
|---|---|---|---|
| Apple MDM vendor certificate | MDM-01 (MVP) | Account Holder of an Apple developer program requests it from Apple. Approval criteria and duration are not published on the page. | Requirement: yes (S35). Outcome: NOT VERIFIED |
| Apple push certificate per customer setup | MDM-01 | Yearly renewal with the same account | Yes (S34) |
| Apple push service access | macOS, iOS | Network access for servers and devices; no isolated operation | Yes (S34) |
| Apple business programs in Uzbekistan | DEV-09, R3 | Listed as available | Yes (S38); practical use NOT VERIFIED |
| Android Management API | R3 | Registration, permitted use, and quota; up to 500 devices initially | Yes (S39, S40); approval NOT VERIFIED |
| Android Enterprise in Uzbekistan | R3 | Listed as available | Yes (S41) |
| Windows built-in management | SEC-02 option | One server per device; administrator needed to enroll | Yes (S42, N-1); Windows Home NOT VERIFIED |
| Code signing for Windows and macOS | AGT-01 | Legal entity and verified identity | NOT VERIFIED; no source in the documents |
| Antivirus vendors' treatment of the agent | AGT-01, RMT-01 | Possible false detections | NOT VERIFIED; not mentioned in the documents |
| Linux distributions | AGT-01, SEC-02 | Selected versions | NOT VERIFIED (OQ-005) |
| Cloud hosting provider | SaaS | Region, contract, payment | OPEN (OQ-013) |
| Email delivery | NOT-01 | Provider and sender reputation | Not mentioned |
| Payment processing in the launch market | LIC-05 | Local methods | Not mentioned |
| Web category and patch data | WEB-04, SWD-03 | Supplier contract | OPEN |

## 9. Risks and Open Questions Review

### 9.1 Quality of the 28 risks

| Check | Result |
|---|---|
| Specific | PASS for most. RSK-03 and RSK-04 are general. |
| Likelihood defined | WARNING. High, medium, and low are described, but without a time frame. |
| Impact defined | PASS |
| Mitigation actionable | PASS for most |
| Owner identified | WARNING. Roles only; no named person. |
| Dependencies identified | FAIL. No field exists. |
| Rating consistent | WARNING. RSK-13, 14, 15, and 18 are raised above their calculated priority. The reason is stated, but the scale has no level for "unlikely but catastrophic." |

### 9.2 Missing risks

1. Security products block or quarantine the agent.
2. Misuse by vendor staff or theft of a vendor account. It is described in the stakeholder document but absent from the register.
3. Vendor continuity: what happens to customers if ClassGuard stops operating.
4. Loss or expiry of a customer's Apple push certificate, which can require re-enrollment.
5. Delay in obtaining signing identities or platform accounts for the company's jurisdiction.

### 9.3 Questions that block Phase 02

| Question | In register? | Reason |
|---|---|---|
| OQ-018 Capacity, budget, timeline | Yes, urgency 1 | Determines whether any scope is realistic |
| OQ-002 First segment and geography | Yes, urgency 1 | Determines requirements, law, and languages |
| OQ-008 Classroom web filtering | Yes, urgency 1 | Changes MVP scope |
| OQ-003 First deployment model | Yes, urgency 1 | Changes MVP scope |
| OQ-001 Reference product | Yes, urgency 1 | Quick confirmation |
| **Patching and software deployment in the MVP** | **No (F-02)** | Largest effect on commercial value |
| **Status of ownership models** | **No (F-06)** | Foundation for privacy requirements |

Early in Phase 02, before the related requirements: OQ-005, OQ-006, OQ-007, OQ-009, OQ-013, OQ-015, OQ-021, OQ-026. The remaining questions are correctly placed.

## 10. Cross-Document Consistency

### 10.1 Automated checks

| Check | Result |
|---|---|
| Capability IDs: 128, unique, all references defined | PASS |
| Release counts: 59, 2, 48, 7, 5, 7 | PASS |
| Release 2 waves: 16 + 19 + 13 = 48 | PASS |
| Dependencies never point to a later release or wave | PASS |
| Risk IDs: 28; heat map matches the table | PASS |
| Open questions: 30; assumptions: 15 | PASS |
| Source IDs S01 to S46 defined | PASS |
| File references exist; table column counts match | PASS |

### 10.2 Contradictions

| Topic | Conflict | Finding |
|---|---|---|
| Product category | "Universal" and "Unified" | F-20 |
| Guardo as reference | APPROVED in AD-06, ASSUMPTION in A-06, OPEN in OQ-001 | F-07 |
| OQ-013 | Tenancy included in one document, missing in the register | F-16 |
| OQ-024 | Approval recommended for scripts before the feature exists | F-05 |
| MDM-01 | P0 for the MVP, but optional in OQ-006 | F-13 |
| Education in Wave 1 | Needs exceed MVP and MVP-E | F-03 |
| Windows Home | Not listed (S42) but supported by Intune (S02) | F-10 |
| Git status | "Not a Git repository" is outdated | F-24 |

No duplicate capability was found. CMP-01 and SEC-01 overlap at first use: both show whether a device meets expectations. The difference needs a clear definition.

### 10.3 Mermaid diagrams

Six diagrams in five documents were read line by line. Block structure, participants, and node references are consistent, and no syntax error was seen. **They were not rendered.** No renderer is installed, installation was prohibited, and sending project content to an online renderer was avoided. Status: NOT VERIFIED.

### 10.4 Status labels

Proposed scope, priorities, and recommendations are generally not presented as approved. Exceptions are listed in F-07. Labels outside the permitted set are covered by F-21.

### 10.5 Deployment feasibility

| Question | Result |
|---|---|
| Can a cloud-first MVP, self-hosted preview, and later hybrid follow one another? | PASS, if the shared codebase is designed for self-hosting from the start. Retrofitting would be costly. |
| Are models distinguished? | Multi-tenant SaaS, self-hosted, and hybrid: yes. Single-tenant SaaS: no (F-16). |
| Main operational effect | The vendor must support old versions and customer-run servers (RSK-17). |
| Main security effect | Customers apply security fixes themselves; relays add another trusted component. |
| Main architectural effect | Core functions cannot rely on one cloud provider. This is recorded as a constraint, not a design. |
| Preview cost | Not estimated. It competes with the MVP for the same team. |

### 10.6 Lifecycle coverage

| Audit stage | Covered? |
|---|---|
| Discovery, enrollment, authentication, policy assignment, monitoring, maintenance, ownership transfer, decommissioning | Yes |
| Provisioning | Yes, as Registration and Configuration |
| Software management | Partly, inside Maintenance |
| Security response | Partly; only the Suspended state and lost-device case |
| Retirement | Yes, combined with Decommissioning and Secure Removal |

| Platform | Lifecycle differences described? |
|---|---|
| Windows, macOS, Linux | Partly, in capability map §5 rather than in the lifecycle |
| Servers | No; only general statements about maintenance windows |
| Android, iOS/iPadOS | Partly; platform constraints only |
| IoT | No. Acceptable at this stage, but should be stated as DEFERRED |

## 11. Recommended Corrections

None of these corrections has been applied.

| ID | Priority | Issue | Recommended Change | Affected Document |
|---|---|---|---|---|
| C-01 | 1 | F-02 | Add a blocking question on software and update functions in the MVP, with options A to C | `OPEN_QUESTIONS.md`, `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` |
| C-02 | 1 | F-01 | Replace the "viable" conclusion with a hypothesis; list the evidence needed | `PHASE_01_DISCOVERY_REPORT.md` |
| C-03 | 1 | F-14 | Add capabilities for gaps G-1 to G-9 | `PRODUCT_CAPABILITY_MAP.md` |
| C-04 | 1 | F-05 | Bring minimal approval forward or define a script device limit | `PRODUCT_CAPABILITY_MAP.md`, `OPEN_QUESTIONS.md` |
| C-05 | 1 | F-04 | Narrow USP-02 and correct the competitor statement | `PRODUCT_VISION.md`, `COMPETITOR_ANALYSIS.md`, `PHASE_01_DISCOVERY_REPORT.md` |
| C-06 | 1 | F-03 | Define a complete classroom scenario or move schools to a later wave | `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md`, `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md`, `STAKEHOLDER_ANALYSIS.md` |
| C-07 | 1 | F-06, F-07 | Record the ownership decision; correct approval labels | `PRODUCT_VISION.md`, `PRODUCT_CAPABILITY_MAP.md`, `DEVICE_LIFECYCLE.md`, `OPEN_QUESTIONS.md` |
| C-08 | 2 | F-08, F-09, F-12, F-19 | Correct Iru, Action1, Ivanti, and web-filtering entries | `COMPETITOR_ANALYSIS.md`, `PRODUCT_RISKS.md`, `PHASE_01_DISCOVERY_REPORT.md` |
| C-09 | 2 | F-13 | Split SEC-02 and WEB-03 by OS; make MDM-01 conditional | `PRODUCT_CAPABILITY_MAP.md` |
| C-10 | 2 | F-10, F-11 | Correct Windows Home status; add enrollment limits | `PRODUCT_CAPABILITY_MAP.md`, `DEVICE_LIFECYCLE.md`, `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` |
| C-11 | 2 | F-15 | Add named owners, time frame, dependencies, and five risks | `PRODUCT_RISKS.md` |
| C-12 | 2 | F-16 | Add single-tenant SaaS; restore the tenancy question | `DEPLOYMENT_MODELS.md`, `OPEN_QUESTIONS.md` |
| C-13 | 2 | F-18 | Use the official legal text; add the registration duty | `DEPLOYMENT_MODELS.md`, `COMPETITOR_ANALYSIS.md`, `PRODUCT_RISKS.md` |
| C-14 | 2 | F-17 | Add platform differences and a security-response path | `DEVICE_LIFECYCLE.md` |
| C-15 | 3 | F-20, F-21 | Unify the category name and status labels | All |
| C-16 | 3 | F-22 to F-24 | Render diagrams; use two-step approval; update the workspace note | Several |

## 12. Phase 01 Readiness Decision

# CONDITIONALLY READY

**Why not "Approved for Product Owner Review."** The scope would be approved without knowing capacity, and the documents do not raise the question of patching and software deployment as a decision. Several facts that support differentiation are wrong or overstated.

**Why not "Not Ready."** All documents exist, strategy is consistent, structure and traceability are sound, and the defects are limited. They can be corrected without repeating discovery.

**What this means.** The strategic direction, stakeholders, and general structure can be reviewed now. The MVP scope, release plan, and differentiation should not be approved until the priority 1 corrections and the decisions in §13 are complete.

## 13. Product Owner Decisions Required

| # | Decision | Options | Auditor's view |
|---|---|---|---|
| 1 | Team, budget, and timeline | A range is enough | Decide first |
| 2 | First segment and geography | See OQ-002 | No recommendation without capacity |
| 3 | Patching and software deployment | A, B, or C (§5.5) | B |
| 4 | Education in the first wave | Complete classroom scenario, or later wave | Depends on decision 2 |
| 5 | First deployment model | SaaS, self-hosted, or both | SaaS; preview only if capacity allows |
| 6 | Ownership models | Confirm as APPROVED, or change to PROPOSED | Confirm the four models; keep detailed rules PROPOSED |
| 7 | Depth on macOS and Linux in the first release | Equal, or staged | Staged, with published limits |
| 8 | Reference product | Confirm Guardo PC | Local education reference only |
| 9 | Permission to apply corrections C-01 to C-16 | All, selected, or none | All priority 1 and 2 items |

## 14. Phase 02 Entry Criteria

Phase 02 may start when every condition is met and the Product Owner has given explicit approval.

| # | Criterion | Measure |
|---|---|---|
| E-1 | Decisions recorded | Decisions 1 to 8 are in the decision log with name and date |
| E-2 | Priority 1 corrections | C-01 to C-07 completed and reviewed |
| E-3 | Competitor facts | C-08 completed; no entry known to be wrong |
| E-4 | MVP baseline | Each MVP capability has one classification, and the total fits the stated capacity |
| E-5 | Buyer evidence | At least five interviews in the chosen segment, or a recorded decision to accept the risk (proposed threshold) |
| E-6 | Risk ownership | Every Critical and High risk has a named person |
| E-7 | External requests | A responsible person and start date exist for the Apple certificate request |
| E-8 | Legal review | Counsel for the first market has been identified and given a question list |
| E-9 | Consistency | Automated ID and count checks pass; six diagrams render |
| E-10 | Second review | A person other than the author has reviewed §5 and §7 |

---

**End of audit.** Phase 02 has not been started.
