# ClassGuard — Phase 01 Product Owner Decisions Report

| Field | Value |
|---|---|
| Document type | Decisions and feasibility report |
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted Phase 01 corrections and cleanup |
| Next phase | Phase 02. **Not started; requires explicit approval.** |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. All assessments and recommendations in this report are `PROPOSED`.

> **Superseded in part.** `PHASE_01_FINALIZATION_REPORT.md` updates the open decisions and the readiness result, and `MVP_DEFINITION.md` updates the MVP recommendation. The matrix in §4 remains the source for ratings.

**Summary**

- Three decisions were recorded: one developer, solo development, and Claude Ultra as AI assistant.
- The budget and the timeline are unknown. No cost or date is estimated here.
- The 66 MVP items in the plan are too many for one developer as a first step.
- The recommended start is a **visibility pilot** with 25 capabilities that changes no device settings. Six more add basic control.
- The long-term vision and all approved strategic decisions are unchanged.

## 1. Confirmed Product Owner Decisions

### 1.1 Recorded in this task

| ID | Decision | Status | Source | Date |
|---|---|---|---|---|
| AD-10 | Team size: one developer | `APPROVED` | Product Owner brief for this task | Recorded 2026-12-24 |
| AD-11 | Development model: solo development | `APPROVED` | Product Owner brief for this task | Recorded 2026-12-24 |
| AD-12 | AI assistant: Claude Ultra, a development resource and not a monetary budget | `APPROVED` | Product Owner brief for this task | Recorded 2026-12-24 |

### 1.2 Approved earlier and unchanged

| ID | Decision | Status |
|---|---|---|
| AD-01, AD-09 | All organization types are in scope | `APPROVED` |
| AD-02 | Hybrid deployment: SaaS, on-premise, and hybrid | `APPROVED` |
| AD-03 | Universal Endpoint Management | `APPROVED` |
| AD-04 | Desktop, laptop, server, mobile, and future IoT; first focus on Windows, Linux, and macOS | `APPROVED` |
| AD-08 | Phase 01 is documentation only | `APPROVED` |

`PRODUCT_VISION.md` §2 is the authoritative list, with sources.

## 2. Unknown and Unresolved Decisions

| ID | Decision | Status |
|---|---|---|
| OQ-018 | Monetary budget | `OPEN` |
| OQ-033 | MVP delivery timeline | `OPEN` |
| AD-05 (OQ-032) | Ownership models: corporate-owned, BYOD, shared, kiosk | `PROPOSED` |
| AD-06 (OQ-001) | Guardo PC as the main benchmark | `PROPOSED` |
| DR-04 (OQ-003) | Cloud-first launch | `PROPOSED` |
| AD-07 | Exact release plan | `PROPOSED` |
| OQ-031 | Software deployment in the MVP | `OPEN` |
| OQ-034 | OS patch management in the MVP | `OPEN` |
| OQ-017 | Final product name and trademark check | `OPEN` |

For `PROPOSED` items, the related question stays `OPEN` until an answer is recorded.

**ID changes.** OQ-018 and OQ-031 each contained two decisions that now have different answers or can be decided separately. The timeline moved to OQ-033, and patching moved to OQ-034. OQ-035 is new and asks about testers and pilot customers.

## 3. Solo-Developer Feasibility Assessment

These are expert judgments. Nothing was built or measured, and platform statements without a source are `ASSUMPTION`.

### 3.1 Overall finding

**One developer can plausibly build a narrow first product. One developer cannot plausibly build, secure, operate, and support the full 66-item MVP on three operating systems as a first step.**

The main limits are:

1. **Three systems multiply the work.** The audit found at least 16 MVP capabilities that need separate work on each system.
2. **Writing code is only one part.** Testing on real devices, security review, operations, and support still need a person.
3. **Some controls assume two people.** Nobody can independently review a change, and nobody can take over during an absence.
4. **Some steps depend on others**, such as Apple, signing providers, security testers, and lawyers.

### 3.2 Answers to the seven questions

| Question | Answer |
|---|---|
| 1. Realistic for one developer? | Console, roles, inventory, device record, posture reports, and audit log, if limited to a few variants. The device agent is realistic for one system first. |
| 2. Significant work for each OS? | Agent packages, updates, and protection (AGT-01, AGT-03, AGT-05); enrollment and removal (DEV-01, DEV-05); inventory and posture (DEV-02, SEC-01, SEC-03); enforcement (SEC-02, SEC-11); scripts and actions (RMT-01, RMT-02); web, application, software, and patch functions |
| 3. Privileged agent or kernel level? | See §3.3 |
| 4. Substantial security risk? | Task delivery (CORE-02), keys (CORE-10), tenant isolation (TEN-01), enrollment (DEV-01), agent trust and updates (AGT-01 to AGT-03), enforcement (SEC-02), scripts (RMT-01), wipe (DEV-07), recovery keys (SEC-05), remote desktop (RMT-04), software deployment (SWD-02), and patching (SEC-04) |
| 5. External infrastructure or paid services? | See §5.2 |
| 6. What should be postponed? | Scripts, remote desktop, application control, wipe, self-hosted general availability, servers, and mobile. Mobile and servers stay in the approved long-term scope. |
| 7. What can prototypes validate? | See §3.4 |

### 3.3 Level of access on the device

| Level | Capabilities | Remark |
|---|---|---|
| Agent with high rights expected | AGT-01, AGT-03 to AGT-05, DEV-01, DEV-05, SEC-02, RMT-01, RMT-02, SWD-02, SEC-04, SEC-08, and parts of SEC-01 | The agent becomes a valuable target for attackers |
| Management channel of the platform owner | SEC-11, MDM-01 to MDM-08 | Needs approval by Apple or Google |
| Possibly low-level or kernel-related work | Strong forms of AGT-05, APP-02 to APP-04, SEC-06, WEB-01, SEC-10 | Built-in OS mechanisms may avoid it. This must be researched before any commitment. |
| No device rights | Console, tenants, roles, audit, reports, licensing | Server side only |

No MVP CANDIDATE is expected to need a custom kernel component. `ASSUMPTION`

### 3.4 Prototypes before full implementation

Each prototype uses test devices only and needs separate approval.

| Prototype question | Related | Decision it supports |
|---|---|---|
| Can one signed agent enroll, report inventory, and update itself safely on the first system? | AGT-01 to AGT-03, DEV-01, DEV-02 | Actual pace; OQ-033 |
| Does a failed agent update recover without a visit to the device? | AGT-03 | Whether any pilot is safe |
| Which posture data can be read reliably on each system? | SEC-01, SEC-03, FC-3 | OQ-005 |
| Can macOS settings be enforced through Apple's channel? | FC-1, MDM-01 | OQ-006 |
| How does the agent behave next to Intune and on Windows Home? | FC-2 | OQ-021 |
| Can a simple domain filter resist bypass? | FC-4, WEB-01 | OQ-008 |

### 3.5 What one person changes in existing requirements

| Existing requirement | Conflict | Possible handling |
|---|---|---|
| Independent penetration test before general availability (scope document §3.5) | Needs an outside party and probably money | Decide the security part of OQ-018 |
| Recovery that no single person can misuse unnoticed (IAM-10) | On the vendor side, there is only one person | Inform the customer automatically; keep a record that cannot be changed unnoticed |
| Separate vendor roles (RSK-30) | The same person builds and operates | No standing access to customer content |
| Rehearsed operations and support | No replacement during absence | Do not promise continuous support |
| SaaS and self-hosted preview together | Two operating models for one person | Start with one; the choice remains OQ-003 |

On OQ-003: SaaS makes one person responsible for availability and for all customers' data. Self-hosting moves operations to customers but adds installation support and more versions. Neither removes the work.

## 4. Revised MVP Recommendations

### 4.1 Recommended order

| Step | Content | Move on when |
|---|---|---|
| 0. Prototypes | AGT-01, AGT-02, AGT-03, CORE-02, and the first feasibility checks | Enrollment, update, and recovery work repeatedly on test devices. Before any outside device is enrolled, an outside person has reviewed agent trust and tenant isolation. |
| 1. Visibility pilot | 25 capabilities: secure base, enrollment, inventory, posture, audit | Pilot users trust the data, and no serious security finding is open |
| 2. Baseline control | 6 more capabilities: policies and a few reversible settings | Settings can be applied and reversed safely |
| 3. Commercial MVP | MVP LATER items, plus the result of OQ-031 and OQ-034 | Exit criteria in scope document §3.5 are met |

One operating system reaches full depth first. Windows is the likely candidate, because the classroom increment and option B in the scope document also start there. The order is `OPEN` (OQ-005), and all three systems stay in the initial focus.

**Limits of this recommendation.** A visibility pilot is useful for learning, but it is probably not enough to sell. Thirty-one capabilities are still a large amount of work for one person. Only the first prototype can show the real pace.

### 4.2 Result by category

| Recommendation | All capabilities | Of the 66 MVP items in the map |
|---|---|---|
| MVP CANDIDATE | 31 | 31 |
| MVP LATER | 28 | 28 |
| RESEARCH REQUIRED | 18 | 4 |
| RELEASE 2 | 43 | 3 |
| RELEASE 3 | 7 | 0 |
| DEFERRED | 12 | 0 |
| **Total** | 139 | 66 |

The categories are recommendations. **No release assignment in `PRODUCT_CAPABILITY_MAP.md` was changed.** IoT is Release 4 in the plan; the matrix shows it as DEFERRED because the requested categories do not include Release 4.

"RESEARCH REQUIRED" means that a decision, test, or review must come first. It does not mean rejected.

### 4.3 Prioritization matrix: MVP CANDIDATE

| Capability | Business Value | Engineering Complexity | Security Risk | Dependencies | Recommendation | Note |
|---|---|---|---|---|---|---|
| CORE-01 Administration console | High | Medium | Medium | — | MVP CANDIDATE | Step 1. Basic console only |
| CORE-02 Device task delivery | High | High | High | — | MVP CANDIDATE | Steps 0 and 1. Prototype first |
| CORE-07 Platform operations view | Medium | Medium | Medium | — | MVP CANDIDATE | Step 1. Simple health view |
| CORE-10 Key and secret management | High | High | High | — | MVP CANDIDATE | Step 1. Needed before the first signed agent |
| CORE-11 Protection of stored data and backups | High | Medium | High | CORE-10 | MVP CANDIDATE | Step 1. Restore must be tested |
| IAM-01 Administrator accounts with MFA | High | Medium | High | — | MVP CANDIDATE | Step 1 |
| IAM-02 Predefined roles with scope | High | Medium | High | TEN-02 | MVP CANDIDATE | Step 1. A few fixed roles |
| IAM-04 Step-up verification | High | Low | Medium | IAM-01 | MVP CANDIDATE | Step 1 |
| IAM-10 Administrator recovery and emergency access | High | Medium | High | IAM-01, AUD-01 | MVP CANDIDATE | Step 1. Simple documented process first |
| TEN-01 Tenant lifecycle and isolation | High | High | High | — | MVP CANDIDATE | Step 1. Isolation tests from the start |
| TEN-02 Organization structure | High | Medium | Low | TEN-01 | MVP CANDIDATE | Step 1. Shallow structure |
| TEN-03 Device groups | High | Medium | Medium | TEN-02 | MVP CANDIDATE | Step 1. Static groups first |
| TEN-04 Retention and privacy settings | Medium | Medium | Medium | TEN-01 | MVP CANDIDATE | Step 1. Fixed defaults first |
| DEV-01 Enrollment | High | High | High | AGT-01, AGT-02, TEN-02 | MVP CANDIDATE | Step 1. One OS first |
| DEV-02 Hardware and software inventory | High | Medium | Medium | DEV-01 | MVP CANDIDATE | Step 1. First visible value |
| DEV-03 Ownership classification | High | Medium | Medium | DEV-01, TEN-04 | MVP CANDIDATE | Step 1. Model needs approval (OQ-032) |
| DEV-04 Device record and timeline | High | Medium | Low | DEV-02 | MVP CANDIDATE | Step 1. Simple page |
| DEV-05 Retirement and release | High | Medium | Medium | DEV-01, CORE-02 | MVP CANDIDATE | Step 1 |
| AGT-01 Signed agent packages | High | High | High | CORE-10 | MVP CANDIDATE | Step 0. Needs signing identity |
| AGT-02 Device identity and protected communication | High | High | High | — | MVP CANDIDATE | Step 0. Core of trust |
| AGT-03 Controlled agent updates | High | High | High | AGT-01, CORE-02 | MVP CANDIDATE | Step 0. Hard to add safely later |
| SEC-01 Security posture visibility | High | Medium | Low | DEV-02 | MVP CANDIDATE | Step 1. Main visible benefit |
| SEC-03 Missing-update visibility | High | Medium | Low | DEV-02 | MVP CANDIDATE | Step 1 |
| MON-01 Connection state and staleness | High | Low | Low | AGT-02 | MVP CANDIDATE | Step 1 |
| AUD-01 Protected audit log | High | Medium | High | IAM-01 | MVP CANDIDATE | Step 1 |
| AGT-04 Offline operation | High | Medium | Medium | AGT-02, POL-01 | MVP CANDIDATE | Step 2 |
| POL-01 Policy authoring and templates | High | Medium | Medium | TEN-02 | MVP CANDIDATE | Step 2. Few templates |
| POL-02 Targeting | High | Medium | High | POL-01, TEN-03, DEV-03 | MVP CANDIDATE | Step 2 |
| POL-03 Delivery and enforcement evidence | High | Medium | Medium | POL-02, CORE-02 | MVP CANDIDATE | Step 2 |
| POL-05 Versioning and rollback | High | Medium | Medium | POL-01, AUD-01 | MVP CANDIDATE | Step 2 |
| SEC-02 Baseline enforcement (Windows and Linux) | High | High | High | POL-02, SEC-01 | MVP CANDIDATE | Step 2. Few reversible settings, one OS first |

### 4.4 Prioritization matrix: MVP LATER

| Capability | Business Value | Engineering Complexity | Security Risk | Dependencies | Recommendation | Note |
|---|---|---|---|---|---|---|
| CORE-03 Public API | Medium | Medium | Medium | IAM-02, IAM-05 | MVP LATER | After the internal interface is stable |
| CORE-04 Search and saved views | Medium | Low | Low | — | MVP LATER | Basic search belongs to CORE-01 |
| CORE-05 Localization | Medium | Medium | Low | — | MVP LATER | Depends on OQ-002 and OQ-030 |
| CORE-06 Customer data export | Medium | Low | Medium | IAM-02 | MVP LATER | Simple file export |
| CORE-12 Security advisories and incident process | High | Medium | Medium | — | MVP LATER | Basic contact and process before any outside pilot |
| IAM-03 Single sign-on | Medium | Medium | Medium | IAM-01 | MVP LATER | Only if first buyers need it (OQ-028) |
| IAM-05 Service credentials | Medium | Medium | High | IAM-02, CORE-10 | MVP LATER | With CORE-03 |
| IAM-06 Controlled vendor support access | High | Medium | High | IAM-02, AUD-01 | MVP LATER | Until then, no vendor access to customer content |
| TEN-05 Tenant closure | Medium | Medium | Medium | CORE-06, DEV-05 | MVP LATER | Manual process first |
| DEV-12 Consent and notice record | High | Low | Medium | DEV-03, AUD-01 | MVP LATER | Required before BYOD is offered |
| AGT-05 Tamper resistance | Medium | High | Medium | AGT-02 | MVP LATER | Basic protection first |
| AGT-06 Agent transparency view | Medium | Low | Low | DEV-03 | MVP LATER | Required before BYOD is offered |
| AGT-07 Agent health and diagnostics | High | Medium | Medium | AGT-02 | MVP LATER | Basic error state first |
| AGT-08 Version compatibility | Medium | Medium | Medium | AGT-03 | MVP LATER | Before self-hosted use |
| POL-04 Effective policy and conflicts | Medium | Medium | Low | POL-02 | MVP LATER | Simple precedence first |
| MON-02 Basic health | Medium | Low | Low | DEV-02 | MVP LATER | Useful, not decisive |
| MON-03 Alert rules | High | Medium | Low | MON-01, NOT-01 | MVP LATER | A few fixed alerts |
| MON-04 Fleet dashboard | High | Medium | Low | MON-01, SEC-01 | MVP LATER | One simple page |
| RMT-02 Basic device actions | High | Medium | High | CORE-02, IAM-02 | MVP LATER | After AUT-02; restart and synchronize first |
| AUT-02 Bulk-action limits | High | Medium | Medium | CORE-02, IAM-02 | MVP LATER | Must exist before any bulk action |
| CMP-01 Compliance rules and state | High | Medium | Low | SEC-01, POL-03 | MVP LATER | Starts as posture status |
| CMP-02 Evidence export | Medium | Low | Medium | CMP-01, AUD-01 | MVP LATER | File export |
| NOT-01 Console and email notifications | High | Low | Medium | CORE-01 | MVP LATER | Needs an email service |
| NOT-02 End-user notices | Medium | Low | Low | AGT-06 | MVP LATER | With AGT-06 |
| AUD-02 Standard reports | High | Medium | Medium | DEV-02, CMP-01 | MVP LATER | Two or three reports |
| APP-01 Unwanted-software detection | Medium | Low | Low | DEV-02 | MVP LATER | A report can replace it at first |
| LIC-01 Plans and entitlements | Medium | Medium | Low | TEN-01 | MVP LATER | Manual flags are enough for a pilot |
| LIC-02 Usage metering | Medium | Low | Low | LIC-01, DEV-01 | MVP LATER | Simple device count |

### 4.5 Prioritization matrix: research and Release 2 items close to the MVP

| Capability | Business Value | Engineering Complexity | Security Risk | Dependencies | Recommendation | Note |
|---|---|---|---|---|---|---|
| RMT-01 Audited script execution | High | High | High | CORE-02, IAM-02, IAM-04, AUD-01, AUT-02, DEV-03 | RESEARCH REQUIRED | Decide OQ-024; threat model and independent review first |
| SEC-11 Baseline enforcement (macOS) | Medium | High | High | POL-02, SEC-01, MDM-01 | RESEARCH REQUIRED | Depends on FC-1 and OQ-006 |
| MDM-01 Apple management channel (macOS first) | High | High | High | DEV-01, AGT-02, CORE-10 | RESEARCH REQUIRED | Depends on FC-1 and Apple's approval |
| CORE-08 Self-hosted lifecycle | Medium | High | High | — | RESEARCH REQUIRED | FC-5. High support load for one person |
| WEB-01 Domain allow and block lists (Windows) | High | High | Medium | POL-02, AGT-04, AGT-05 | RESEARCH REQUIRED | FC-4. Education demand open (OQ-008) |
| SWD-01 Package repository | High | Medium | High | IAM-02, AUD-01 | RESEARCH REQUIRED | Open decision (OQ-031) |
| SWD-02 Install, update, and remove | High | High | High | SWD-01, CORE-02, POL-06 | RESEARCH REQUIRED | Open decision (OQ-031); start with one OS |
| SEC-04 OS patch management | High | High | High | SEC-03, POL-06 | RESEARCH REQUIRED | Open decision (OQ-034); start with one OS |
| AUT-01 Scheduled tasks | Medium | Medium | High | RMT-01 | RELEASE 2 | After RMT-01 |
| LIC-03 Trial | Medium | Medium | Low | LIC-01 | RELEASE 2 | Create trials manually until then |
| LIC-04 Self-hosted and offline licensing | Low | Medium | Medium | LIC-01, CORE-08 | RELEASE 2 | Needed for self-hosted general availability |
| WEB-02 Rules by room and time | High | Medium | Low | WEB-01, TEN-02 | RELEASE 2 | Earlier only if OQ-008 is decided for schools |
| IAM-11 Classroom role | High | Medium | Medium | IAM-02, WEB-02 | RELEASE 2 | Earlier only if OQ-008 is decided for schools |
| IAM-09 Second-person approval | High | Medium | High | IAM-04 | RELEASE 2 | Earlier if scripts move forward (OQ-024) |
| POL-06 Staged rollout and maintenance windows | High | High | Medium | POL-03, POL-05 | RELEASE 2 | A simple form is needed earlier with OQ-031 or OQ-034 |

### 4.6 Prioritization matrix: remaining capabilities by group

| Capability | Business Value | Engineering Complexity | Security Risk | Dependencies | Recommendation | Note |
|---|---|---|---|---|---|---|
| Policy depth: POL-07, POL-08 | Medium | Medium | Low | AUD-01, POL-02, POL-04 | RELEASE 2 | — |
| Identity depth: IAM-07, IAM-08 | Medium | Medium | High | IAM-02, IAM-03 | RELEASE 2 | — |
| Connections and routing: CORE-09, NOT-03, NOT-04, AUD-04 | Medium | Medium | Medium | AUD-01, CORE-03, MON-03, NOT-01 | RELEASE 2 | NOT-04 depends on launch region |
| Personal-data requests: TEN-07 | Medium | Medium | Medium | CORE-06, TEN-04 | RELEASE 2 | Manual process until then |
| Device changes: DEV-06, DEV-07, DEV-10, DEV-11, DEV-13 | High | Medium | High | CORE-02, DEV-01, DEV-02, DEV-03, DEV-05, IAM-09, POL-01 | RELEASE 2 | Wipe needs second-person approval; import may help first customers earlier |
| Zero-touch enrollment: DEV-09 | Medium | High | Medium | DEV-01, MDM-01 | RELEASE 2 | Needs platform-owner programs |
| Encryption keys and local administrators: SEC-05, SEC-08 | High | High | High | AUD-01, CORE-10, IAM-04, SEC-02 | RELEASE 2 | Lost or stolen keys cause serious harm |
| Vulnerability exposure: SEC-07 | High | High | Low | DEV-02, SEC-03 | RESEARCH REQUIRED | Data source, quality, and cost are unknown |
| Removable-device control: SEC-06 | Medium | High | Medium | POL-02 | RESEARCH REQUIRED | OS mechanisms must be tested |
| Security-tool integration: SEC-09 | Medium | Medium | Medium | CORE-09, SEC-01 | RELEASE 2 | — |
| Wider web filtering: WEB-03, WEB-04, WEB-05, WEB-06, WEB-07 | Medium | High | Medium | MDM-01, POL-08, TEN-04, WEB-01, WEB-02 | RELEASE 2 | After FC-4; WEB-04 needs a paid or licensed category source |
| Application control: APP-02, APP-03, APP-04, APP-05 | Medium | High | High | AGT-05, MDM-01, POL-02, POL-07, POL-08 | RESEARCH REQUIRED | Built-in OS mechanisms or low-level work; can block needed programs |
| Third-party updates: SWD-03 | High | High | High | SEC-07, SWD-02 | RESEARCH REQUIRED | Catalog must be built or licensed |
| Software convenience: SWD-04, SWD-05 | Medium | Medium | Medium | SWD-02 | RELEASE 2 | — |
| Remote desktop and terminal: RMT-04, RMT-05, RMT-06 | High | High | High | AUD-01, DEV-03, IAM-04, IAM-09, RMT-01, TEN-04 | RESEARCH REQUIRED | Build, license, or integrate (OQ-014) |
| Script library: RMT-03 | Medium | Low | High | IAM-09, RMT-01 | RELEASE 2 | After RMT-01 and IAM-09 |
| Servers: DEV-08, MON-05 | High | High | High | DEV-02, MON-03, POL-06 | RELEASE 2 | Long-term scope is approved (AD-04) |
| Automation and compliance depth: AUT-03, AUT-04, CMP-03, CMP-04, CMP-05 | Medium | High | High | AUT-02, CMP-01, CMP-02, CORE-09, DEV-06, IAM-07, MON-03, SWD-02 | RELEASE 2 | — |
| Reports and billing: AUD-03, AUD-05, LIC-05 | Medium | Medium | Low | AUD-02, LIC-02, NOT-01 | RELEASE 2 | LIC-05 needs a payment provider |
| Mobile: MDM-02 to MDM-08 | High | High | High | DEV-03, DEV-07, MDM-01, POL-02 | RELEASE 3 | Needs Apple and Google approval; long-term scope is approved (AD-04) |
| IoT and Edge: IOT-01 to IOT-05 | Low | High | High | AGT-02, DEV-02, DEV-08, MON-03, POL-06, TEN-02 | DEFERRED | Stays in the vision as Release 4, after its gate (OQ-029) |
| Later items: TEN-06, SEC-10, SWD-06, MON-06, AUT-05, LIC-06, IOT-06 | Low | High | Medium | AUT-03, IAM-08, IOT-04, LIC-05, MON-02, SEC-09, SWD-02, TEN-01 | DEFERRED | No release assigned |

## 5. Infrastructure and Budget Assumptions

### 5.1 Development resources

| Resource | State | Reference |
|---|---|---|
| Solo developer | Confirmed, `APPROVED` | AD-10, AD-11 |
| Claude Ultra | Confirmed, `APPROVED` | AD-12 |
| Infrastructure budget | Unknown, `OPEN` | OQ-018 |
| Domain and hosting budget | Unknown, `OPEN` | OQ-018 |
| Paid API budget | Unknown, `OPEN` | OQ-018 |
| Monitoring and backup budget | Unknown, `OPEN` | OQ-018 |
| Security audit budget | Unknown, `OPEN` | OQ-018 |
| Delivery timeline | Unknown, `OPEN` | OQ-033 |
| External testers | Unknown, `OPEN` | OQ-035 |
| Pilot customers | Unknown, `OPEN` | OQ-035 |

### 5.2 External items that may cost money

No prices were researched. The table shows when each item becomes necessary.

| Item | Needed for | First needed |
|---|---|---|
| Test devices or virtual machines for each system | All agent work | Step 0 |
| Code-signing identities | AGT-01 | Before devices outside the developer's control |
| Apple developer membership and vendor certificate | MDM-01, SEC-11 | FC-1 |
| Hosting, domain, and email delivery | SaaS, NOT-01 | Step 1, if SaaS is chosen |
| Monitoring and separate backup storage | CORE-07, CORE-11 | Step 1 |
| Independent security review | Agent, identity, isolation | Before a pilot with outside devices |
| Privacy counsel | DEV-03, TEN-04 | Before BYOD or school pilots |
| Trademark search | OQ-017 | Before public launch |
| Patch catalog, web categories, vulnerability data | SWD-03, WEB-04, SEC-07 | Release 2 |

### 5.3 What Claude Ultra can and cannot do

| It can support | A person remains responsible for |
|---|---|
| Drafts of code, tests, and documents | Understanding and accepting every change |
| Finding possible errors | Security decisions and independent review |
| Explaining platform documentation | Testing on real devices |
| Repeated routine work | Operations, incidents, customer support, and legal duties |

Customer data, keys, and secrets must not be placed in prompts. `PROPOSED` The related risks are RSK-34 (too much trust in AI-generated work), RSK-26 (one person holds all knowledge, now Critical), and RSK-35 (unknown budget).

## 6. Open Questions by Category

All 35 questions are `OPEN`. `OPEN_QUESTIONS.md` §2 contains the full text, the reason, the effect of delay, and the recommended owner of each question.

| Category | Questions | Needed before Phase 02 |
|---|---|---|
| 1. Product Owner decisions | OQ-001 reference product; OQ-002 first segment and geography; OQ-018 budget; OQ-032 ownership models; OQ-033 timeline | All five |
| 2. Business and commercial | OQ-012 license metric and price; OQ-017 product name; OQ-019 support; OQ-020 certifications; OQ-025 partner role; OQ-030 languages | — |
| 3. MVP scope | OQ-007 build or integrate security; OQ-008 classroom offer; OQ-009 ownership depth; OQ-022 servers; OQ-028 single sign-on; OQ-031 software deployment; OQ-034 OS patching | OQ-008, OQ-031, OQ-034 |
| 4. Security and privacy | OQ-010 shared-device users; OQ-011 offline policy; OQ-015 privacy and child data; OQ-023 Read-only Operator; OQ-024 approvals and script limits; OQ-027 retention | — |
| 5. Deployment | OQ-003 first deployment model; OQ-004 meaning of hybrid; OQ-013 regions and tenancy; OQ-016 air-gapped operation | OQ-003 |
| 6. Technical feasibility | OQ-005 versions and OS order; OQ-006 Apple channel; OQ-014 remote desktop; OQ-026 fleet size | — |
| 7. Customer validation | OQ-021 replace or coexist; OQ-029 IoT use case; OQ-035 testers and pilot customers | — |

## 7. Remaining Blockers

| Blocker | Effect | What resolves it |
|---|---|---|
| Budget unknown | External items cannot be planned | OQ-018, even as a range or an upper limit |
| Timeline unknown | No commitments are possible | OQ-033, after a first prototype |
| First market unknown | Interviews, language, and law stay open | OQ-002 |
| Software deployment and patching undecided | The commercial MVP cannot be defined | OQ-031, OQ-034 |
| Classroom offer undecided | School demand and web filtering cannot be planned | OQ-008 |
| First deployment model unconfirmed | Operating duties stay unknown | OQ-003 |
| Ownership models and reference product unconfirmed | Privacy and positioning work rests on proposals | OQ-032, OQ-001 |
| No customer evidence | Demand is not shown | OQ-035 and interviews |
| No independent review | One author wrote and checked all documents | An outside reader |

## 8. Phase 01 Readiness Recommendation

**READY FOR PRODUCT OWNER REVIEW**

The documents are consistent and record the decisions known today. This status covers the review only. **Phase 02 should not start yet**: the nine urgency 1 questions are still open.

If the Product Owner wants the shortest useful path, three answers would help most: an upper budget limit (OQ-018), the first market (OQ-002), and agreement to the order of steps in §4.1.
