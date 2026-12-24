# ClassGuard — Phase 01 Cleanup Report

| Field | Value |
|---|---|
| Document type | Cleanup report |
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus the uncommitted corrections C-01 to C-14 |
| Status | `PROPOSED`, awaiting Product Owner review |

**Main result.** No duplicated rows, IDs, or paragraphs were found in the files. The cleanup did find conflicting statuses and claims, and these were corrected.

**Likely source of the reported duplicates.** The corrections are not committed. A Git diff therefore shows the old row (marked `-`) next to the new row (marked `+`). Only the new row exists in the file.

## 1. Files Inspected

- All 13 Phase 01 documents
- `PHASE_01_AUDIT_REPORT.md` and `PHASE_01_CORRECTIONS_REPORT.md`
- The Git status, branch, history, and diff

The previous run had modified 12 of the 13 documents (all except `USER_PERSONAS.md`) and added the corrections report.

## 2. Files Modified

| File | Lines changed or added | Reason |
|---|---|---|
| `COMPETITOR_ANALYSIS.md` | 12 | Unproven differentiation claims; Iru and Intune wording; link to OQ-031 |
| `PRODUCT_MISSION_AND_POSITIONING.md` | 6 | Unproven differentiation claims; product name; no-copy rule |
| `PRODUCT_VISION.md` | 4 | Baseline heading, AD-06 status, product name |
| `PRODUCT_CAPABILITY_MAP.md` | 2 | Dependency rule for MDM-04 (one paragraph and a blank line) |
| `PHASE_01_CORRECTIONS_REPORT.md` | 2 | AD-06 status made consistent |
| `OPEN_QUESTIONS.md` | 1 | AD-06 added to the items awaiting confirmation |
| `PHASE_01_DISCOVERY_REPORT.md` | 1 | Cloud-first launch marked `PROPOSED` |

The other seven Phase 01 documents and the audit report were not changed in this run.

## 3. Duplicate Content Removed

**None, because none was found.** A script compared all lines in each document for exact and near-identical text, and compared the first column of every table. It reported only repeated table headers and similar rows about different items, such as Android and iOS.

| Item | Definition rows found | Result |
|---|---|---|
| IAM-05, LIC-01, SEC-02, MDM-01 | 1 each | No duplicate |
| AD-05, AD-06, AD-07, USP-02 | 1 each | No duplicate |
| Action1, Miradore, Iru | 1 in each of the four comparison tables | No duplicate |
| Status-tag explanations | At most 1 per document | No duplicate |

SEC-02 and SEC-11, and WEB-03 and WEB-07, look similar but are intentional splits by operating system (C-09).

## 4. Conflicting Statuses Resolved

| Item | Conflict | Resolution |
|---|---|---|
| Vision §2 | The heading and column said "Approved," but some rows are `PROPOSED` | Renamed to "Phase 01 baseline" and "Baseline item" |
| AD-06 | One cell contained both `APPROVED` and `ASSUMPTION` | One status: `PROPOSED` (OQ-001). The no-copy rule still applies. |
| Cloud-first launch | Stated without a status in the discovery report | Marked `PROPOSED` (OQ-003) |
| Patching timing | The competitor analysis did not mention the open MVP decision | Linked to OQ-031 |
| USP-02 | Marked as a hypothesis in the vision, but presented as a clear advantage in several other places | These places now call it untested or unvalidated |
| Product name | "Unified" was used for ClassGuard, while AD-03 says "Universal" | ClassGuard is "Universal." "Unified" remains only as the market's category name. |

**How statuses work together.** A decision has its status in `PRODUCT_VISION.md` §2. Its question in `OPEN_QUESTIONS.md` stays `OPEN` until the Product Owner answers. These two labels do not conflict.

### Approved decisions, unchanged

| Decision | Reference | Status |
|---|---|---|
| All organization types | AD-01, AD-09 | `APPROVED` |
| Hybrid deployment direction | AD-02 | `APPROVED` |
| Universal Endpoint Management | AD-03 | `APPROVED` |
| Desktop, laptop, server, mobile, and future IoT scope; first focus on Windows, Linux, and macOS | AD-04 | `APPROVED` |

AD-08 (documentation-only phase) also stays `APPROVED`.

## 5. Product Decisions Left Open

| Decision | Status | Reference |
|---|---|---|
| Four ownership models | `PROPOSED` | AD-05, OQ-032 |
| Guardo PC as the main benchmark | `PROPOSED` | AD-06, OQ-001 |
| Exact release plan | `PROPOSED` | AD-07 |
| MVP capability classifications | `PROPOSED` | DR-07 |
| Software deployment and patching in the MVP | `OPEN` | OQ-031 |
| Cloud-first launch | `PROPOSED` | OQ-003 |
| Team, budget, and timeline | `OPEN` | OQ-018 |
| First segment and geography | `OPEN` | OQ-002 |
| Classroom offer | `OPEN` | OQ-008 |

## 6. Capability Dependency Validation

| Check | Result |
|---|---|
| Unique capability IDs | 139 of 139 |
| Dependencies that point to missing capabilities | None |
| Dependencies on a later release, and cycles | None |
| MUST items that depend on a lower category | None |
| Totals | 66 MVP, 3 MVP-E, 51 R2, 7 R3, 5 R4, 7 Later; they match the rows and the scope document |

| Capability | Finding |
|---|---|
| IAM-05 | P1, SHOULD. CORE-03, also P1 and SHOULD, needs it. No conflict. |
| LIC-01 | P0 in the map, but SHOULD in the audit proposal. LIC-02 has the same values, so there is no dependency conflict. The difference between the two scales is a Product Owner decision. |
| SEC-02 | Does not depend on MDM-01. macOS enforcement is in SEC-11. |
| MDM-01 | P1 and conditional (OQ-006). |
| MDM-04 | **Found in this run.** This P0 item in Release 3 depends on MDM-01 (P1). A rule was added: MDM-01 must be delivered before MDM-04 starts. No priority was changed. |

## 7. Competitor Data Validation

This run checked consistency with the sources already recorded. No web page was opened again.

| Topic | Result |
|---|---|
| Rows per competitor | One in each comparison table |
| Conflicting prices | None |
| Action1 | 200 free endpoints; paid price NOT VERIFIED; no figure given |
| Iru | Linux is described as "Coming soon" in all relevant places |
| Miradore | Web filtering is "Partial": documented for supervised iOS devices |
| Intune | Ownership-based management is now acknowledged in the feature notes as well |
| Differentiation | §7.2 is now titled "Possible differentiators (not validated)" |
| Source references | All official source links were kept |

## 8. Remaining Issues

| Issue | Why it remains |
|---|---|
| The `ANALYSIS` label appears 25 times, although it is not one of the five status labels | Part of C-15, which has not been approved. Each case needs a judgment between `PROPOSED` and `ASSUMPTION`. |
| The discovery report says the workspace is not a Git repository | True when written, now outdated. Part of C-16, not approved. |
| Named risk owners are missing | Needs a Product Owner decision |
| The visual layout of the diagrams was not checked | Syntax was checked: all six diagrams passed the Mermaid 11.17.2 parser from a copy already on this computer. A broken test diagram was rejected as expected. |
| No customer evidence | Interviews have not started |
| No independent review | The same author wrote and checked the corrections |

## 9. Final Readiness Status

**CLEANUP COMPLETED**

The conflicts found in the documents have been resolved, and no Product Owner decision was made. This status covers document consistency only. **Phase 01 is not ready for Phase 02** until the urgency 1 questions in `OPEN_QUESTIONS.md` §2 are answered.
