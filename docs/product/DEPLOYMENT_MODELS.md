# ClassGuard — Deployment Models

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Date | 2026-12-24 |
| Depends on | `PRODUCT_VISION.md` (AD-02), `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md`, `COMPETITOR_ANALYSIS.md` |
| Boundary | Business and operational comparison only. Infrastructure architecture and technology selection are `DEFERRED`. |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. The three models and the shared-codebase aim are `APPROVED` (AD-02). Everything else is `PROPOSED` unless marked otherwise. Facts are `VERIFIED: Sxx`.

## 1. Definitions

| Model | Working definition | Typical buyer |
|---|---|---|
| **Cloud SaaS** | The vendor runs one multi-tenant service. Customers use the console and install agents. | Small and medium businesses, training centers, single schools |
| **Self-hosted** | The customer runs the complete product in its own data center or private cloud and operates it with vendor documentation and support. | Public institutions, regulated enterprises, some universities |
| **Hybrid** | Part of the service runs in the vendor cloud and part runs on the customer's premises. | Multi-site organizations, enterprises, universities |

**Tenancy inside SaaS.** SaaS can be offered in two forms:

| Form | Description | Benefit | Cost |
|---|---|---|---|
| Multi-tenant (baseline above) | Customers share one service with logical separation | Lowest price and simplest operation | Strong isolation tests are essential |
| Single-tenant | The vendor runs a separate instance for one customer | Stronger separation; own update window or region possible | Higher price; more versions to operate |

Single-tenant SaaS is not self-hosting: the vendor still operates it and processes the data. Whether to offer it is `OPEN` (OQ-013). It is not part of any release. If it is offered later, it should reuse the self-hosted version experience instead of becoming a separate product. `PROPOSED`

### 1.1 "Hybrid" needs one agreed meaning

The approved strategy names hybrid deployment but does not define it. Four different products could be meant: `OPEN` (OQ-004)

| Variant | Description | Main benefit | Relative effort |
|---|---|---|---|
| H-A: Cloud control with local relay | The console stays in the cloud. A local component caches content and relays traffic. | Saves bandwidth; tolerates short outages | Lowest |
| H-B: Cloud control with local data | The console is in the cloud. Selected sensitive data stays on site. | Data location | High |
| H-C: Federated instances | Sites run their own instance; a central view aggregates them. | Site autonomy | High |
| H-D: Mixed estate | Some units use SaaS and others self-host, under one contract with no technical link. | Commercial flexibility | Low |

**Recommendation:** define Release 2 hybrid as **H-A**, permit **H-D** commercially from the start, and evaluate H-B and H-C only with a paying design partner. `PROPOSED`

### 1.2 Air-gapped operation

Air-gapped operation is a strict form of self-hosting with no internet connection. It is not a fourth model. It has platform limits that no vendor can remove:

- **macOS, iOS, iPadOS:** Apple's management framework depends on Apple's push service, which servers and devices must reach. `VERIFIED: S34` In a fully isolated network, the Apple management channel is therefore not available.
- **Android:** new management products are directed to Google's Android Management API, a Google-operated service. `VERIFIED: S39` The same conclusion applies.
- **Windows and Linux:** agent-based management can work in isolation if packages, updates, and licenses are transferred by an offline process. `ASSUMPTION`

**Recommendation:** promise air-gapped support for **Windows and Linux only**, and state this limit before purchase (PP-04). USP-04 must be worded accordingly. `PROPOSED` (OQ-016)

## 2. Comparison

| Dimension | Cloud SaaS | Self-hosted | Hybrid (H-A) |
|---|---|---|---|
| **Infrastructure ownership** | Vendor | Customer | Vendor for the control service; customer for local relays |
| **Data ownership** | Customer owns the data; vendor processes it under contract | Customer owns and holds the data; vendor has no access by default | Customer owns the data; the vendor cloud holds management data and relays hold cached content |
| **Data location** | Vendor hosting region (OQ-013) | Chosen by the customer | Vendor region plus local cache |
| **Updates** | Vendor, continuous and staged | Customer installs released versions within a supported window | Vendor updates the cloud; relays update within a compatibility window |
| **Version variety** | One version | Several versions in the field | Small variety, limited to relays |
| **Network connectivity** | Devices need outbound internet access | Devices need access to the customer's server; internet access depends on platform and features | Devices use a relay or the internet |
| **Offline operation: device** | Last valid policy remains in force | Same | Same |
| **Offline operation: site** | No new changes until the connection returns | Full function inside the local network | Cached content is available; new policy waits |
| **Administration** | Vendor runs the platform; customer runs its tenant | Customer does both | Shared; needs a clear responsibility split |
| **Tenant isolation** | Critical: many customers in one service | One organization per instance; internal separation by scope | Same as SaaS, plus relay-to-tenant binding |
| **Scalability** | Vendor responsibility | Customer capacity, guided by vendor sizing advice | Vendor for control; relays spread load by site |
| **Operational complexity for customer** | Low | High | Medium |
| **Operational complexity for vendor** | High (availability, security, support) | High (many versions and environments, limited visibility) | Highest (both, plus compatibility) |
| **Backup and recovery** | Vendor | Customer, with supported procedures | Vendor for service; relays are replaceable |
| **Support diagnostics** | Direct, under controlled access (IAM-06) | Customer sends a reviewed diagnostic package | Mixed |
| **Commercial model** | Subscription | Subscription license with support | Subscription plus relay entitlement |
| **Time to first value** | Shortest | Longest | Medium |

## 3. Shared responsibility

| Responsibility | SaaS | Self-hosted | Hybrid (H-A) |
|---|---|---|---|
| Servers, storage, network | Vendor | Customer | Vendor; customer for relays |
| Product security fixes | Vendor builds and applies | Vendor builds; **customer applies** | Vendor; customer enables relay updates |
| Availability of the service | Vendor | Customer | Vendor |
| Backup | Vendor | Customer | Vendor |
| Administrator accounts and roles | Customer | Customer | Customer |
| Policies and actions on devices | Customer | Customer | Customer |
| Apple push certificate and platform accounts | Customer, with vendor guidance | Customer, with vendor guidance | Customer, with vendor guidance |
| Lawful basis and user notice | Customer | Customer | Customer |
| Incident notification | Vendor informs the customer | Vendor publishes advisories; customer investigates | Both |

The most dangerous row is **security fixes in self-hosted installations**. Attackers have exploited unpatched remote-management servers and reached downstream customers through them. `VERIFIED: S44` The vendor needs an advisory channel, visible version status, and a published end-of-support policy. `PROPOSED`

## 4. Data residency and legal context

ClassGuard processes personal data in every model: administrator accounts, device users, activity events, and possibly data about minors.

| Topic | Finding | Status |
|---|---|---|
| Uzbekistan: localization | Law ZRU-1125 of 26 March 2026 restates Article 27¹. Storage in Uzbekistan is mandatory for biometric data, genetic data, and data of users of telecom operators working in the country. Other personal data may be stored abroad if one of three conditions is met: the country is recognized as adequate; standard contractual clauses or binding corporate rules are followed; or listed international standards are followed. | Official text, S48, read in Russian through a tool. Legal interpretation is `OPEN`. |
| Uzbekistan: registration | Databases that fall under mandatory local storage must be registered in the State Register of Personal Databases. | Official text, S48. Whether ClassGuard or a customer would ever hold such data is `OPEN`. |
| Uzbekistan: transfers | A July 2026 resolution reportedly lists 49 countries with adequate protection, including the United States, the United Kingdom, Germany, and Singapore. Breaches in cross-border transfers reportedly require notice within 24 hours. | Third-party source S45; the resolution itself was not reviewed. `OPEN` |
| European Union | Personas UP-05 and UP-06 assume EU customers. Processor terms, transfer rules, and employee-monitoring rules will apply. | Not researched in Phase 01. `OPEN` |
| Children's data | Schools raise duties in every jurisdiction. | Not researched in Phase 01. `OPEN` |

**Implication for strategy.** On the wording of S48, Uzbek law appears no longer to force most private customers to choose local hosting. Counsel must confirm this, including any separate rules for public bodies. Demand for self-hosting would then come from internal policy, public-sector procurement, connectivity, and trust, rather than from a general legal duty. This weakens a purely legal argument for self-hosting in that market and makes assumption A-01 more important to test. `ASSUMPTION`

No statement about legal compliance may be published without local legal review. `PROPOSED`

## 5. Fit by segment

| Segment | First choice | Alternative | Main reason |
|---|---|---|---|
| SEG-01 Small business | SaaS | — | No server skills |
| SEG-02 Medium business | SaaS | Hybrid | Branch bandwidth or policy |
| SEG-03 Enterprise | Hybrid or self-hosted | SaaS by unit | Control and integration |
| SEG-04 School | SaaS | Self-hosted for districts | Budget and skills |
| SEG-05 University | Self-hosted or hybrid | SaaS by faculty | Autonomy and local data |
| SEG-06 Training center | SaaS | Hybrid | Unstable internet |
| SEG-07 Government | Self-hosted | Air-gapped (Windows and Linux) | Procurement and policy |
| SEG-08 Distributed organization | SaaS | Hybrid | No VPN dependency |

These preferences are hypotheses taken from `TARGET_MARKET_AND_CUSTOMER_SEGMENTS.md` and need interviews. `ASSUMPTION`

## 6. Parity policy

Competitors show that parity is difficult. Endpoint Central's cloud and on-premises editions differ, for example in EDR availability. `VERIFIED: S06, S07` ClassGuard should therefore promise **published parity**, not identical products. `PROPOSED`

| Class | Rule | Examples |
|---|---|---|
| **Core — always equal** | Same behavior in every model and the same release. | Enrollment, inventory, ownership rules, policy, audit, compliance, export |
| **Conditional — equal if a dependency is available** | Works when the external service can be reached. The console explains when it cannot. | Apple channel, Android, third-party patch catalog, web categories |
| **Model-specific** | Exists only where it makes sense. | Vendor support access (SaaS), instance upgrade and backup tools (self-hosted), relays (hybrid) |

A parity table is published with each release. A core capability that lacks self-hosted support blocks the "generally available" label for that capability. `PROPOSED`

## 7. Movement between models

Customers will change their minds, so movement should be a designed path. `PROPOSED`

| Path | Expectation | Main difficulty |
|---|---|---|
| SaaS to self-hosted | Supported from Release 2 | Devices must trust a new server; Apple enrollment may need to be repeated |
| Self-hosted to SaaS | Supported from Release 2 | Version gap; legal review of data transfer |
| Any model to another vendor | Data export from the MVP | Device release must be confirmed |

Until this is tested, sales material must not promise movement "without re-enrollment." `PROPOSED`

## 8. Introduction by release

| Release | SaaS | Self-hosted | Hybrid |
|---|---|---|---|
| MVP | General availability | Limited preview with 2–3 design partners | H-D only (commercial) |
| R2 | Mature service | General availability; air-gapped Windows and Linux | H-A relay |
| R3 | Adds mobile | Mobile only with access to Apple and Google services | Extended by demand |
| R4 | Adds IoT | Adds IoT | Edge nodes reuse relay experience |

**Why not all three at once?** Self-hosting multiplies test environments, versions, and support paths before the core is proven. Building the MVP so that it *can* be self-hosted, and proving it with a few partners, protects AD-02 without carrying the full cost. This refines the timing of an approved strategy and needs explicit approval. `PROPOSED` (OQ-003)

If the first contracted customer is a public institution, the order should be reversed: self-hosted first, SaaS second. `PROPOSED`

## 9. Constraints for the architecture phase

These are requirements for the architecture, not design choices.

1. One application codebase serves all models (AD-02). `APPROVED`
2. No core function may depend on a service that is available only from one cloud provider. `PROPOSED`
3. Every outbound connection is documented and can be disabled where the platform allows. `PROPOSED`
4. Devices never require inbound connections from the internet. `PROPOSED`
5. Tenant isolation is testable and tested in each release. `PROPOSED`
6. A small self-hosted instance can be operated by one general administrator. `PROPOSED`
7. Agents and servers of different supported versions work together. `PROPOSED`

## 10. Open items

| ID | Question |
|---|---|
| OQ-003 | Which model is generally available at MVP? |
| OQ-004 | What does "hybrid" mean? |
| OQ-013 | Which hosting regions, residency options, and tenancy forms (shared or single-tenant) are needed? |
| OQ-016 | Is air-gapped operation a commitment, and for which platforms? |
| OQ-019 | Who supports self-hosted customers, when, and in which languages? |

## 11. Approval

| Decision requested | Recommendation | Owner decision | Date |
|---|---|---|---|
| Approve hybrid variant H-A for Release 2 | Approve | Pending | — |
| Approve SaaS-first MVP with a self-hosted preview | Approve unless a public-sector contract comes first | Pending | — |
| Limit air-gapped commitments to Windows and Linux | Approve | Pending | — |
| Approve the published-parity policy | Approve | Pending | — |
