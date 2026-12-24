# ClassGuard — Phase 01 Corrections Report

| Field | Value |
|---|---|
| Document type | Corrections report |
| Date | 2026-12-24 |
| Source of truth | `PHASE_01_AUDIT_REPORT.md`, corrections C-01 to C-14 |
| Baseline | Commit `e7ce375`, branch `main` |
| Status | `PROPOSED`, awaiting Product Owner review |

## 1. Executive Summary

**Completed.** Thirteen of the fourteen approved corrections were applied in full. C-11 was applied except for one part: named risk owners. No name can be entered until the team is known.

**Main results**

- The capability map now covers the nine missing foundations. It grew from 128 to 139 capabilities. The MVP candidate list grew from 59 to 66.
- Windows and Linux baseline enforcement no longer waits for Apple.
- Remote scripts now have interim limits and are described as not ready for fleet-wide production use.
- The product is described as "worth validating," not as "viable."
- Ownership-aware management is no longer presented as unique.

**Deferred.** C-15 and C-16 were not in the approved scope (§7).

**Remaining blockers.** Seven Product Owner decisions are needed before Phase 02 (§6). The most important are capacity, first market, and software and updates in the MVP. No customer evidence exists yet.

**Important side effect.** The audit judged the MVP too broad, yet it now has seven more candidates. They are missing foundations and one split item, not new ideas. This makes the scope decision more urgent.

## 2. Correction Matrix

| Finding ID | Priority | Affected Document | Original Issue | Action | Result |
|---|---|---|---|---|---|
| C-01 (F-02) | 1 | `OPEN_QUESTIONS.md`, `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` | No question asked whether software deployment and patching belong in the MVP | Added OQ-031 and scope §3.6 with options A to C. No capability was moved. | Completed; decision `OPEN` |
| C-02 (F-01) | 1 | `PHASE_01_DISCOVERY_REPORT.md` | "Viable product idea" had no customer evidence | Changed to a hypothesis; added a table of evidence needed | Completed |
| C-03 (F-14) | 1 | `PRODUCT_CAPABILITY_MAP.md` | Nine foundational gaps | Added nine capabilities for G-1 to G-9 (§3) | Completed |
| C-04 (F-05) | 1 | `PRODUCT_CAPABILITY_MAP.md`, `OPEN_QUESTIONS.md` | Scripts planned before second-person approval | Added seven interim controls and extended OQ-024 | Completed; limit values `OPEN` |
| C-05 (F-04) | 1 | `PRODUCT_VISION.md`, `COMPETITOR_ANALYSIS.md`, `PHASE_01_DISCOVERY_REPORT.md` | Ownership-aware privacy presented as the strongest difference | Narrowed USP-02 to fixed limits and marked it as an unvalidated hypothesis | Completed |
| C-06 (F-03) | 1 | `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md`, `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md`, `STAKEHOLDER_ANALYSIS.md` | School offer incomplete | Defined the classroom scenario (scope §4.1), a candidate Teacher role (SH-10), and a condition for Wave 1 | Completed; choice `OPEN` |
| C-07 (F-06, F-07) | 1 | `PRODUCT_VISION.md`, `PRODUCT_CAPABILITY_MAP.md`, `DEVICE_LIFECYCLE.md`, `OPEN_QUESTIONS.md` | Approval labels went beyond the evidence | AD-05, AD-06, and AD-07 are now `PROPOSED`; domains and stages relabeled; added OQ-032 | Completed; confirmation `OPEN` |
| C-08 (F-08, F-09, F-12, F-19) | 2 | `COMPETITOR_ANALYSIS.md`, `PRODUCT_RISKS.md`, `PHASE_01_DISCOVERY_REPORT.md` | Wrong or weak competitor entries | Corrected as listed in §5 | Completed; Action1 price NOT VERIFIED |
| C-09 (F-13) | 2 | `PRODUCT_CAPABILITY_MAP.md` | Windows and Linux depended on Apple | Split SEC-02 and WEB-03; made MDM-01 conditional | Completed |
| C-10 (F-10, F-11) | 2 | `PRODUCT_CAPABILITY_MAP.md`, `DEVICE_LIFECYCLE.md`, `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` | Windows Home conclusion not settled; enrollment limit missing | Marked NOT VERIFIED; added the limit; extended FC-2 | Completed |
| C-11 (F-15) | 2 | `PRODUCT_RISKS.md` | No time frame, dependencies, or named owners; five risks missing | Added RSK-29 to RSK-33, a time frame, and a table of timing and dependencies | **Partly completed**; named owners `OPEN` |
| C-12 (F-16) | 2 | `DEPLOYMENT_MODELS.md`, `OPEN_QUESTIONS.md` | Single-tenant SaaS missing | Described the option; restored tenancy in OQ-013 | Completed; choice `OPEN` |
| C-13 (F-18) | 2 | `DEPLOYMENT_MODELS.md`, `COMPETITOR_ANALYSIS.md`, `PRODUCT_RISKS.md` | Legal text based on press | Used the official text (S48); added the registration duty | Completed; counsel review `OPEN` |
| C-14 (F-17) | 2 | `DEVICE_LIFECYCLE.md` | No platform differences or security response | Added §4.5 and §4.6 | Completed |

### Edits outside the audit's document lists

These small edits prevent contradictions caused by the corrections above.

| Document | Edit | Cause |
|---|---|---|
| `PRODUCT_MISSION_AND_POSITIONING.md` | Three lines: baseline wording, Ivanti source, uniqueness claim | C-05, C-07, C-08 |
| `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` | Ownership statement and Ivanti source | C-05, C-08 |
| `PHASE_01_DISCOVERY_REPORT.md` | Counts, legal finding, and decision list | C-01, C-03, C-04, C-06, C-07, C-11, C-13 |
| `PRODUCT_SCOPE_AND_RELEASE_STRATEGY.md` | Counts, wave contents, and script guidance | C-03, C-04, C-07, C-09 |
| `PRODUCT_RISKS.md` | RSK-07 and RSK-16 wording | C-04, C-05 |
| `DEVICE_LIFECYCLE.md` | Capability references in the stage table | C-03, C-09 |

`USER_PERSONAS.md` was not changed.

## 3. Capability Changes

"Classification" shows priority and release. The second value is the audit's proposed MVP category. All classifications remain `PROPOSED`.

### 3.1 Added

| Capability ID | Old Classification | New Classification | Reason |
|---|---|---|---|
| CORE-10 Key and secret management | None | P0, MVP; MUST | G-2. Agent enrollment depends on it. |
| CORE-11 Protection of stored data and backups | None | P0, MVP; MUST | G-3 |
| IAM-10 Administrator recovery | None | P0, MVP; MUST | G-1; required by the stakeholder analysis (SH-03) |
| CORE-12 Security advisories and incident process | None | P1, MVP; SHOULD | G-7 |
| AGT-08 Version compatibility | None | P1, MVP; SHOULD | G-8 |
| DEV-12 Consent and notice record | None | P1, MVP; SHOULD | G-4. **BYOD must not be offered without it.** |
| IAM-11 Classroom role | None | P0, MVP-E; optional | G-9 |
| TEN-07 Personal-data requests | None | P1, R2 | G-5 |
| DEV-13 Import and migration | None | P1, R2 | G-6 |
| SEC-11 Baseline enforcement (macOS) | Part of SEC-02 | P1, MVP; SHOULD, conditional | Split required by C-09 |
| WEB-07 Domain lists on macOS | Part of WEB-03 | P1, R2 | Split required by C-09 |

### 3.2 Changed

| Capability ID | Old Classification | New Classification | Reason |
|---|---|---|---|
| MDM-01 | P0, MVP; SHOULD | **P1**, MVP; SHOULD, conditional | Its inclusion is an open question (OQ-006), so it cannot be a P0 item. New dependency: CORE-10. |
| SEC-02 | P0, MVP; MUST | Unchanged, but limited to Windows and Linux | Dependency on MDM-01 removed |
| WEB-03 | P0, R2 | Unchanged, but limited to Linux | Dependency on MDM-01 removed |
| RMT-01 | P0, MVP; MUST | Unchanged, with interim limits | New dependencies: IAM-02 and DEV-03 |
| AGT-01, IAM-05, SEC-05 | — | Unchanged | New dependency: CORE-10 |
| WEB-02, WEB-05 | — | Unchanged | Teacher (SH-10) added as a user; in WEB-02 it replaces Department Manager |

### 3.3 Special dependency cases

| Capability | Result |
|---|---|
| IAM-05 | Stays SHOULD. CORE-03 (SHOULD) needs it. It depends on two MUST items. |
| LIC-01 | Stays SHOULD. LIC-02 (SHOULD) needs it. |
| SEC-02 | **Conflict resolved.** This MUST item no longer depends on a SHOULD item. |
| MDM-01 | Only SEC-11 depends on it in the MVP. Both are SHOULD. |

The MVP candidate list now has 33 MUST, 25 SHOULD, 6 COULD, and 2 OUT items, 66 in total. The OUT items (LIC-03, LIC-04) remain in the map's MVP list, because removing them is part of the scope decision.

## 4. Security Improvements

No architecture or technology was selected. The table lists requirements and open decisions.

| Topic | Position after the corrections | Still open |
|---|---|---|
| Administrator recovery | IAM-10 added | Who may approve recovery |
| Key and secret management | CORE-10 added | Method, in the architecture phase |
| Stored data and backups | CORE-11 added | Method, in the architecture phase |
| Agent identity | AGT-02, already present | Threat model |
| Remote command authorization | RMT-01 needs its own permission, scope, and step-up verification | — |
| Script safeguards | Seven interim controls, including limits per run and per administrator | Limit values (OQ-024) |
| Approval workflow | IAM-09 stays in R2 | Move a minimal version forward? (OQ-024) |
| Audit logging | AUD-01 is a condition for scripts and recovery | Retention (OQ-027) |
| Tenant isolation | TEN-01, already present | Test method |
| Least privilege | IAM-02, already present; Teacher role kept narrow | — |
| Accountability of vendor staff | IAM-06, already present; RSK-30 added | Vendor role design |
| Incident handling | CORE-12 and lifecycle §4.6 added | Response times |

**Are the interim controls enough?** They are sufficient for a pilot with limited device numbers. They are **not** sufficient for fleet-wide use, because a stolen, fully authenticated account could still act within the limit. This is a judgment, not a tested result.

## 5. Competitor Research Corrections

All sources were accessed on 2026-12-24.

### 5.1 Corrected claims

| Competitor | Claim | Verified evidence | Official source | Confidence |
|---|---|---|---|---|
| Iru | Linux support | The Linux page labels management of Ubuntu and Red Hat devices "Coming soon" | https://www.iru.com/solutions/linux | High |
| Ivanti | On-premises option | The page says "on-prem Endpoint Manager" | https://www.ivanti.com/lp/uem/contact/epm-to-the-cloud | High |
| Miradore | Web filtering | The profile is documented for supervised iOS devices only | https://www.miradore.com/knowledge/features/configuration-profiles/ | High for iOS; medium for the Android methods, which come from a search excerpt |
| Microsoft | Web filtering | Category filtering on Windows, macOS, and Linux in Defender for Endpoint, a separate product | https://learn.microsoft.com/en-us/defender-endpoint/web-content-filtering | High |
| Microsoft Intune | Different handling of personal and organization-owned devices | Separate enrollment methods; app-only management with selective wipe | https://learn.microsoft.com/en-us/intune/fundamentals/what-is-intune | High |
| NinjaOne | Ownership affects wipe | The FAQ says wipe depends on the "ownership model" | Source S25 in `COMPETITOR_ANALYSIS.md` | High |
| Microsoft Intune | Second-administrator approval | Available for scripts and device wipe | https://learn.microsoft.com/en-us/intune/fundamentals/role-based-access-control/multi-admin-approval | Medium; read as a search excerpt |

**Correction to the audit report.** Finding F-08 says Iru's pricing page lists Linux. A closer check shows that this is a navigation link to the "Coming soon" page. The documents use the more precise wording. The audit report itself was not changed.

### 5.2 Not verified

| Claim | Reason |
|---|---|
| Action1 price above 200 endpoints | The page returned HTTP 403 again, and other information conflicts. No figure is used. |
| Management of Windows Home | Microsoft pages differ (S02 compared with S42 and S51) |
| JumpCloud platform details (S09) | The page could not be opened during the audit and was not rechecked |

### 5.3 Status of ClassGuard's possible advantages

| Group | Items |
|---|---|
| Already offered by competitors | Deployment choice; BYOD management; ownership-based actions; second-administrator approval |
| Possible advantage | Local relay in a hybrid model; easier self-hosting for smaller customers |
| Unvalidated hypothesis | Privacy limits that no administrator can switch on, including on desktops (USP-02) |
| Needs customer research | Whether buyers value any of these enough to pay |

## 6. Product Owner Decisions

None of these was decided during the corrections.

### 6.1 Needed before Phase 02

| Decision | Current status | Reference |
|---|---|---|
| Team size, budget, and delivery timeline | `OPEN` | OQ-018, DR-01 |
| First customer segment and geography | `OPEN` | OQ-002, DR-02 |
| Software deployment and OS updates in the MVP: option A, B, or C | `OPEN`; currently in R2.1 | OQ-031, DR-14 |
| Classroom offer: limited, complete, or later | `OPEN` | OQ-008, DR-03 |
| Cloud-first launch | `PROPOSED` | OQ-003, DR-04 |
| Approval of the four ownership models | `PROPOSED` | OQ-032, DR-15 |
| Role of Guardo PC | `PROPOSED` (AD-06) | OQ-001, DR-05 |

### 6.2 Needed during Phase 02

| Decision | Current status | Reference |
|---|---|---|
| Final MVP scope | `PROPOSED`; wait for OQ-018 and OQ-031 | DR-07 |
| Script limits, or earlier second-person approval | `OPEN` | OQ-024 |
| macOS depth in the MVP | `OPEN` | OQ-006 |
| Commercial positioning | `PROPOSED` | DR-06 |
| Hosting regions and single-tenant SaaS | `OPEN` | OQ-013 |
| Named risk owners | `OPEN` | `PRODUCT_RISKS.md` §3.7 |

## 7. Deferred Findings

| Item | Why it remains |
|---|---|
| C-15 (F-20, F-21): category name and status labels | Priority 3, not in the approved scope. The `ANALYSIS` label is still in use. |
| C-16 (F-22): diagram rendering | Not in the approved scope; see §8 |
| C-16 (F-23): two-step MVP approval | Not in the approved scope. DR-07 already says that MVP scope must wait. |
| C-16 (F-24): outdated Git note in the discovery report | Not in the approved scope |
| F-25: second human review | Needs a person. The corrections have the same author as the audit. |
| Positioning text that still recommends competing on ownership-aware privacy (`PRODUCT_MISSION_AND_POSITIONING.md` §§2, 4, and 8) | Commercial positioning is a Product Owner decision |

## 8. Cross-Document Validation

The checks were run with local scripts on the corrected documents.

| Check | Result |
|---|---|
| All 13 original documents exist | Passed |
| Files changed | 12 changed. `USER_PERSONAS.md` and the audit report are identical to their starting versions. |
| Broken references (questions, assumptions, risks, sources, feasibility checks, capabilities) | None found |
| References to missing files | None, once this report exists |
| Duplicate IDs | None found |
| Capability counts | 139 in total; 66 MVP, 3 MVP-E, 51 R2, 7 R3, 5 R4, 7 Later. The map and scope document agree. |
| Release 2 waves | 18, 20, and 13; every R2 capability is assigned |
| Dependency conflicts | None: no later release, lower priority in the same release, lower MVP category, or cycle |
| Risk heat map | Matches the 33 risks |
| Table structure and code blocks | No errors found |
| Contradictory terminology | Approval labels corrected. "Unified" and "Universal" are still mixed (C-15). |
| Mermaid diagrams | **Rendering NOT VERIFIED.** No renderer is installed, and installation is not allowed. The six diagrams are unchanged. |
| Source code, commits, and pushes | No source code exists in the project. Nothing was committed or pushed. |

These checks find structural errors. They cannot show that a statement is true or that a scope is right.

## 9. Final Status

**PARTIALLY COMPLETED**

Thirteen corrections are complete. C-11 is incomplete only because named risk owners need a Product Owner decision. Completed corrections can still contain open decisions; those are listed in §6 and were kept open on purpose.

Phase 02 has not started and requires explicit approval.
