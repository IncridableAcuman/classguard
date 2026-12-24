# ClassGuard — Competitor Analysis

| Field | Value |
|---|---|
| Phase | 01 — Product Discovery & Product Vision |
| Document status | Draft for product owner review |
| Research date | 2026-12-24 |
| Research method | Desk research using vendor-owned product pages, documentation, and pricing pages |
| Scope | Guardo PC, Microsoft Intune, ManageEngine Endpoint Central, JumpCloud, Fleet, Miradore, plus Action1, NinjaOne, Iru (formerly Kandji), and Ivanti as additional relevant alternatives |

> **Status tags:** `APPROVED`, `PROPOSED`, `ASSUMPTION`, `OPEN`, `DEFERRED`. Facts taken from a source are marked `VERIFIED: Sxx`. Source identifiers are defined in §9. "Finding type" shows whether a row is a sourced fact or an analysis. It is separate from the decision status.

## 1. Scope, method, and limits

### 1.1 What was compared

The analysis compares products on platform coverage, management capabilities, security, application and software management, deployment model, remote administration, pricing (where public), target customer, and limitations. It also examines the reference product named in the brief, Guardo PC at `https://guardo.uz/#features`. `APPROVED` scope (AD-06)

The comparison includes six named products from the brief and four additional alternatives that are relevant to specific buyer needs:

- **Action1** for cloud-native patch, vulnerability, and software workflows. `PROPOSED` inclusion
- **NinjaOne** for cloud-native IT operations and remote monitoring and management (RMM). `PROPOSED` inclusion
- **Iru (formerly Kandji)** for an Apple-first platform expanding to Windows and Android, with Linux announced as "Coming soon". `PROPOSED` inclusion
- **Ivanti** for large-enterprise UEM with on-premise, cloud, and hybrid migration options. `PROPOSED` inclusion

### 1.2 Evidence standard

- For the product comparison, only vendor-official pages, official documentation, and official pricing pages are used. Section 9.0 lists separate platform, government, press, and law-firm sources used for feasibility and legal context. No third-party review sites, analyst reports, or hands-on trials were used in this baseline. `PROPOSED` methodology
- Prices are public list or "starting at" prices on the research date. They exclude taxes, promotions, regional differences, partner margins, and negotiated terms. `VERIFIED: S05, S06, S10, S11, S15, S18, S24, S27`
- "Not listed" or "not in reviewed sources" means the capability was not found on the reviewed official pages. It does **not** prove the capability is absent from the product. `PROPOSED` rule
- Plans and packaging change often. Re-check prices and features before any external use. `OPEN`
- The analysis is not a hands-on product test. It does not measure performance, usability, support quality, or security. `OPEN`

## 2. Executive findings

| ID | Finding | Evidence | Implication for ClassGuard | Finding type | Status |
|---|---|---|---|---|---|
| CF-01 | **Guardo PC is not a full UEM platform in its current public positioning.** Its official site markets classroom control: blocking websites and games, room/branch rules, live status, and tamper-resistant rules for Windows 10/11. | `VERIFIED: S01` | Do not treat Guardo as the UEM benchmark. Confirm whether the brief intended this product or a different product. Position ClassGuard as a broader UEM platform, not a one-for-one Guardo replacement. | Analysis | `OPEN` (OQ-001) |
| CF-02 | **Deployment flexibility is real in the market, but not universal.** ManageEngine, Fleet, and Ivanti offer self-hosted or deployment-flexible options. Intune, JumpCloud, Miradore, Action1, NinjaOne, and Iru are cloud-based in the reviewed sources. | `VERIFIED: S03, S06, S07, S12, S13, S16, S19, S20, S25, S30, S32` | "Self-hosted" alone is not a unique differentiator. ClassGuard must prove parity and usability across deployment modes. | Analysis | `PROPOSED` |
| CF-03 | **The cloud UEM leaders win on ecosystem integration and bundling, not on deployment choice.** Intune is tied to Microsoft Entra ID and Microsoft 365 licensing; JumpCloud combines device management with identity. | `VERIFIED: S03, S04, S05, S09, S10` | Avoid head-on ecosystem fights. Target mixed-identity fleets, organizations outside the Microsoft bundle, and customers with data-location constraints. | Analysis | `PROPOSED` |
| CF-04 | **Endpoint Central is the closest broad, low-cost, deployment-flexible benchmark.** It lists cloud and on-premise editions, a wide OS matrix, and entry pricing from $1.32 per endpoint per month for 50 endpoints. | `VERIFIED: S06, S07` | ClassGuard cannot differentiate on feature count or lowest price. It needs a sharper value proposition. Candidates to test are fixed privacy limits (USP-02), simpler operations, transparent packaging, support quality, and proven parity. | Analysis | `PROPOSED` |
| CF-05 | **There is a gap between "patch and IT operations" tools and full UEM.** Action1 and NinjaOne are strong in patching, monitoring, and automation, but the reviewed sources do not show the full mixed-OS UEM scope proposed for ClassGuard. NinjaOne does adapt some actions to the ownership model. | `VERIFIED: S18, S19, S21, S24, S25` | Do not drift into becoming only an RMM or patch tool. Integrate with those workflows where useful; keep UEM breadth and ownership models as the core. | Analysis | `PROPOSED` |
| CF-06 | **The SMB and education segment is price-sensitive and has meaningful free tiers.** Action1 offers 200 endpoints free; Miradore offers up to 50 devices free; Endpoint Central offers a free edition for up to 25 endpoints. | `VERIFIED: S06, S15, S18` | "Cheap" cannot be the only wedge. The commercial model must show value beyond a free tier or a narrow low-cost blocker. Preserve a viable free trial without building the business on an unlimited free tier. | Analysis | `PROPOSED` |
| CF-07 | **Price models differ: per endpoint, per device, per user, and quote-only.** ClassGuard's choice of license metric will materially affect shared, kiosk, and BYOD economics. | `VERIFIED: S05, S06, S10, S11, S15, S18, S24, S27` | Decide the license metric before packaging. Per-device fits endpoint management; shared/kiosk and BYOD need policy tests. See OQ-012. | Analysis | `OPEN` |
| CF-08 | **Microsoft is widening its bundle.** Its pricing page states that from July 2026 Remote Help, Advanced Analytics, and Intune Plan 2 capabilities move into Microsoft 365 E3; E5 additionally receives Endpoint Privilege Management, Cloud PKI, and Enterprise Application Management. | `VERIFIED: S05` | Organizations already on E3/E5 are poor first targets. Focus on mixed estates, education, and self-hosting needs. See RSK-05. | Analysis | `PROPOSED` |

## 3. Reference product analysis — Guardo PC

### 3.1 Verified facts from the official site

The official homepage title translates as "Blocking sites and games in a computer class — Guardo PC." The content is in Uzbek. `VERIFIED: S01`

| Area | What the official site states on 2026-12-24 | Status |
|---|---|---|
| Problem it addresses | A teacher with many computers cannot watch every screen; students open YouTube and games during lessons. | `VERIFIED: S01` |
| Core features | Block whole domains or exact pages; allow-only mode; different rules per room and branch; live status (online, who is sitting at the computer, rule delivery); event history. | `VERIFIED: S01` |
| Tamper resistance | Rules are digitally signed; student accounts cannot change them; fake rules or rules from another computer are rejected. | `VERIFIED: S01` |
| Stated limitation | Rules restrict student accounts; administrator accounts are not restricted. | `VERIFIED: S01` |
| Offline behavior | The last rules keep working without internet; they update when the internet returns. | `VERIFIED: S01` |
| Rule delivery | Rule changes reach all computers in about 30 seconds, according to the vendor. This is a vendor claim, not independently tested. | `VERIFIED: S01` (claim) |
| Supported platform | Windows 10 and 11 (64-bit). Browsers: Chrome and Edge. Yandex Browser and Firefox are "in testing." | `VERIFIED: S01` |
| Administration | Web panel at `app.guardo.uz`; vendor opens the panel for the customer; one-command agent installation with a room code; admin and observer users can be added. | `VERIFIED: S01` |
| Data and backup | Data is encrypted and stored in a separate location, according to the vendor. No technical detail is published. | `VERIFIED: S01` (claim) |
| Coming soon | "Blocking programs and games" is listed as coming soon for the Start plan. | `VERIFIED: S01` |
| Target customers | Learning centers, schools, and IT courses with computer classrooms. | `VERIFIED: S01` |
| Deployment model | Vendor-hosted cloud panel; no self-hosted option is listed on the reviewed page. | `VERIFIED: S01` |
| Price | 5,000 Uzbek som per computer per month. Annual payment gives two months free and requires at least 10 computers. Seven-day free trial from the day the first computer is connected. | `VERIFIED: S01` |
| Price condition | For the first 10 centers, the price is stated as unchanged through the end of 2027. | `VERIFIED: S01` |
| Contact and location | Khoresm region, Yangiariq district, Uzbekistan; Telegram, phone, and email contacts are published. | `VERIFIED: S01` |

### 3.2 What is not shown on the reviewed official site

The following capabilities are part of the ClassGuard brief and UEM category, but were **not found** on the reviewed Guardo PC page: hardware and software inventory, asset lifecycle, operating-system patch management, third-party application patching, application packaging and deployment, disk-encryption management, device control, vulnerability management, mobile device management, server management, remote desktop control, compliance frameworks, automation workflows, API or webhook integrations, custom reporting, multi-tenant delegated administration, or self-hosted deployment. Finding type: analysis, based on `VERIFIED: S01`

This does not prove the vendor has no other products or unpublished capabilities. It does show that Guardo PC cannot be used as the primary benchmark for a commercial UEM platform. Finding type: analysis.

### 3.3 What ClassGuard can learn from Guardo PC

| Observation | Lesson for ClassGuard | Status |
|---|---|---|
| The offer is simple to understand: block distractions in a classroom, in minutes. | Keep the first-use experience outcome-focused. A buyer should understand the first valuable task quickly. | `PROPOSED` |
| Pricing is per connected computer, with no hidden fees, and billing follows actual connected computers. | Per-device pricing is intuitive for endpoint management and aligns cost with value. Validate the model for shared and BYOD devices. | `PROPOSED` |
| Rules are signed, enforced offline, and visible in events. | Trust is created by tamper resistance, offline enforcement, and clear evidence of what happened. These should be core product principles. | `PROPOSED` |
| Room and branch structure mirrors how schools organize devices. | Organization hierarchy must reflect real operating units such as site, room, department, and lab, not only a flat device list. | `PROPOSED` |
| The product is narrow and cloud-only. | Breadth and deployment choice are clear differences from Guardo PC. Fixed privacy limits (USP-02) are an untested hypothesis. | `PROPOSED` |

### 3.4 Reference conclusion

**ClassGuard should be positioned as an adjacent, broader UEM platform — not as a direct Guardo clone and not as a "Guardo replacement" for every customer.** Guardo validates a narrow education pain and a simple commercial model. It does not validate the full UEM product described in the brief. `PROPOSED`

Before the vision is frozen, the product owner must confirm whether `guardo.uz` is the intended reference or whether the brief refers to another product. `OPEN` (OQ-001)

## 4. Competitor profiles

### 4.1 Profile summary

| Product | Category and positioning | Platforms in reviewed official sources | Deployment in reviewed official sources | Public pricing in reviewed sources (2026-12-24) | Primary customer focus |
|---|---|---|---|---|---|
| **Guardo PC** | Classroom website/game blocking panel | Windows 10/11 64-bit; Chrome and Edge; Firefox/Yandex in testing | Vendor-hosted SaaS panel | 5,000 UZS/computer/month; annual plan requires at least 10 computers; 7-day trial | Schools, learning centers, IT courses `VERIFIED: S01` |
| **Microsoft Intune** | Cloud-based UEM for devices and apps; part of Microsoft's endpoint security and Zero Trust stack | Android, iOS/iPadOS, Linux, macOS, Windows, Chrome OS, tvOS, visionOS; Windows Server only as non-production Insider Preview | Cloud/SaaS only | Plan 1 from $8.00/user/month annual standalone; Plan 2 add-on $4.00; Suite $10.00; many organizations receive Plan 1 through Microsoft 365 E3/E5 | Organizations in the Microsoft ecosystem; SMB to enterprise and education `VERIFIED: S02, S03, S04, S05` |
| **ManageEngine Endpoint Central** | Broad UEM and endpoint security; unified management, patching, and IT operations | Windows, macOS, Linux, Android, iOS/iPadOS, tvOS, Chrome OS; servers priced separately | Cloud and on-premises; separate edition matrices | Professional from $1.32/endpoint/month ($795/year for 50); Enterprise $1.57 ($945); UEM $1.82 ($1,095); Security $2.82 ($1,695); free up to 25 endpoints; paid minimum 50 | SMB, mid-market, enterprise, MSPs, public sector `VERIFIED: S06, S07, S08` |
| **JumpCloud** | Identity, access, and device management platform | macOS, Windows, Linux, iOS/iPadOS, Android | Cloud-based SaaS | Device Management & MDM $9/user/month annual ($11 monthly); Device Identity Management $13 annual; à la carte MDM $5 + optional modules | Startups to enterprise; organizations wanting directory and device management together `VERIFIED: S09, S10` |
| **Fleet** | Open-source MDM and endpoint management; API- and infrastructure-as-code-oriented | macOS, iOS, iPadOS, Android, Windows, Linux, ChromeOS | Self-hosted (cloud, on-premise, air-gapped) and managed cloud | Free tier at $0; Premium $7.00/host/month billed annually; Custom quote | Technical IT and security teams, enterprises, regulated and air-gapped environments `VERIFIED: S11, S12, S13, S14` |
| **Miradore** | Cloud UEM for SMB; easy enrollment and device management | Android, iOS/iPadOS, macOS, Windows | Cloud-based SaaS | Free up to 50 devices after trial; Premium $2.75/device/month annual ($3.30 monthly); Premium+ $3.95 annual ($4.75 monthly); 14-day trial | SMBs, education, non-profits, partners/MSPs `VERIFIED: S15, S16, S17` |
| **Action1** | Cloud-native patch management, vulnerability remediation, software deployment, remote access | Windows, macOS, Linux endpoints and servers | Cloud-native SaaS; no on-premises infrastructure or VPN required | First 200 endpoints free forever with no feature limits; price above 200 endpoints is **NOT VERIFIED** (conflicting information) | SMBs, MSPs, enterprises, government, regulated industries `VERIFIED: S18, S19, S20, S21, S22, S23` |
| **NinjaOne** | Cloud-native unified IT operations: endpoint management, patching, remote access, backup, ticketing | Windows, macOS, Linux desktops/laptops/servers/VMs; Android, iOS, iPadOS via MDM; SNMP network devices | Cloud-native SaaS; multi-tenant | Public range: from $1.50/device/month at 10,000 endpoints to $3.75 at 50 or fewer endpoints; full pricing by quote | Internal IT teams and MSPs, mid-market to large enterprise, distributed and regulated environments `VERIFIED: S24, S25` |
| **Iru (formerly Kandji)** | Endpoint management and security; Apple-first, now listing Windows and Android; identity and compliance products | Apple devices (macOS, iOS, iPadOS, tvOS, visionOS); Windows and Android listed for endpoint management; Linux (Ubuntu, Red Hat) announced as "Coming soon" | Cloud/SaaS | Quote only; annual contracts; 14-day trial for several products | Apple-heavy and cloud-forward organizations, mid-market to enterprise `VERIFIED: S27, S28, S29, S52` |
| **Ivanti** | Enterprise UEM, endpoint management, and security; automation and digital employee experience | Windows, macOS, Linux, ChromeOS, iOS, Android, IoT across the product family | On-premises Endpoint Manager; cloud UEM/Neurons; hybrid migration path | Not publicly listed on the reviewed pages; quote only | Large enterprises, regulated industries, public sector with complex or legacy environments `VERIFIED: S30, S31, S32, S33` |

**Notes to the table**

- Intune's Plan 1 standalone price is from the official pricing FAQ: "$8.00/user/month" and requires an Entra ID tenant. Intune Plan 2 includes Tunnel for MAM, specialty/shared device management, and FOTA updates. `VERIFIED: S05`
- From July 2026, Microsoft 365 E3 and E5 include more than Intune Plan 1 (see CF-08). The standalone add-on prices remain listed. `VERIFIED: S05`
- JumpCloud's pricing page shows both package and à la carte prices; the figures in the table are the listed annual per-user rates. `VERIFIED: S10`
- Fleet's free tier is the self-hosted open-source product. The Premium comparison lists managed cloud as a Premium feature; the deployment page states every deployment option includes the same features. The pricing page also limits managed cloud to customers with 700 or more hosts, so smaller customers must self-host. The exact packaging boundary must be confirmed with the vendor before use. `VERIFIED: S11, S12, S13`
- Action1's pricing page returned HTTP 403 to the research reader. The free-200-endpoint statement is taken from official Action1 pages and search-index excerpts of the official pricing page. The paid price is not verified: a search excerpt attributed to the pricing page shows a starting price per endpoint, while other Action1 pages describe custom quotes. No figure is used here. Check the page manually in a browser. `VERIFIED: S18` with retrieval caveat
- Iru was formerly Kandji. Its pricing page lists Apple, Windows, and Android coverage. Linux management is labeled "Coming soon" and is not currently available. Kandji's earlier documentation listed Apple operating systems only. This reflects a product transition and should be re-checked. `VERIFIED: S27, S28, S29, S52`
- The Ivanti product family includes separate on-premises and cloud products. Do not assume every feature exists in every deployment mode without a specific edition check. Finding type: analysis, based on `VERIFIED: S30, S32, S33`

## 5. Capability comparison

### 5.1 How to read the comparison

| Symbol | Meaning |
|---|---|
| **Yes** | The capability is described for the product in the reviewed official sources. Scope, edition, and platform limits may still apply. |
| **Partial** | The capability exists for only some platforms, editions, or use cases, or is described narrowly in the reviewed sources. |
| **Not listed** | The capability was not found in the reviewed official sources. It may still exist; absence is not proven. |
| **No (model)** | The deployment model is not offered according to the reviewed sources. |

This table is a market-orientation aid, not a procurement specification. Verify edition and OS details with each vendor before a competitive claim. `PROPOSED`

### 5.2 Domain comparison

| Product | Desktop agent management | Mobile MDM | Patch / vulnerability | Software deployment | Remote support / control | Web filtering | App allow / block | Compliance and reporting | Automation | Self-hosted |
|---|---|---|---|---|---|---|---|---|---|---|
| **Guardo PC** | Partial — Windows only, web-control agent | Not listed | Not listed | Not listed | Not listed | Yes — domain/page allow and block | Partial — app/game blocking "coming soon" | Partial — live status and events | Not listed | No |
| **Microsoft Intune** | Yes | Yes | Yes — update and patch management; broader security via Microsoft ecosystem | Yes | Yes — Remote Help is an add-on or selected plan | Partial — category filtering is documented in Microsoft Defender for Endpoint, a separate product, on Windows, macOS, and Linux (S49) | Partial — app protection and managed app policies | Yes | Partial — scripts, deployment rings; broader automation via ecosystem | No |
| **ManageEngine Endpoint Central** | Yes | Yes | Yes — OS, third-party, and vulnerability features by edition | Yes | Yes — edition-dependent | Not verified in reviewed sources | Yes — edition-dependent | Yes | Yes | Yes — on-premises editions |
| **JumpCloud** | Yes | Yes | Yes — Windows, macOS, Linux (Ubuntu), Chrome browser noted | Yes | Yes — Remote Access add-on | Not verified in reviewed sources | Not verified in reviewed sources | Yes | Partial — workflows and policies; depth by module | No |
| **Fleet** | Yes | Yes | Yes — patching and vulnerability workflows; plan-dependent | Yes — Premium | Partial — lock/wipe; remote control not listed | Not listed | Partial — app management and binary authorization; plan-dependent | Yes | Yes — API, webhooks, scripts, infrastructure as code | Yes |
| **Miradore** | Yes | Yes | Yes | Yes | Yes — Premium+ | Partial — profile documented for supervised iOS only; other methods on Android (S50) | Yes | Yes | Yes | No |
| **Action1** | Yes — Windows, macOS, Linux; server coverage | Not listed | Yes | Yes | Partial — browser-based remote desktop for Windows in reviewed page | Not listed | Not listed | Yes — patch and vulnerability reporting | Yes | No |
| **NinjaOne** | Yes — Windows, macOS, Linux, servers, VMs | Yes — via NinjaOne MDM | Yes | Yes | Yes | Not listed | Partial — detect and remove; native install blocking not supported per FAQ | Yes | Yes | No |
| **Iru (formerly Kandji)** | Yes — Apple, Windows; Linux "Coming soon" (S52) | Yes — mobile enrollment listed | Yes | Yes | Not listed | Not listed | Yes — app blocking listed | Yes | Yes | No |
| **Ivanti** | Yes — product-family dependent | Yes | Yes | Yes | Yes | Not verified in reviewed sources | Not verified in reviewed sources | Yes | Yes | Yes — Endpoint Manager on-premises; hybrid migration path |

**Footnotes and cautions**

- Intune's Remote Help and advanced analytics are not all included in Plan 1; plan and add-on details must be checked. `VERIFIED: S04, S05`
- Intune already manages personal and organization-owned devices through separate methods, and can manage only work apps on personal devices. Ownership-based management is therefore not a gap. `VERIFIED: S02, S03`
- Endpoint Central's on-premises and cloud editions are not identical. The official matrix shows differences, for example endpoint DLP on-premises only and EDR as a cloud add-on. `VERIFIED: S07`
- JumpCloud's patch coverage is described for Windows, macOS, and Linux (Ubuntu), and Chrome browsers; do not generalize to all Linux distributions. `VERIFIED: S09`
- Fleet's free tier and Premium tier have different features. The official pricing table lists managed cloud under Premium, while the deployment page says every deployment option includes the same features. Treat this as a packaging question to verify. `VERIFIED: S11, S12`
- NinjaOne's FAQ states that it does not natively block installations; it can detect new installs and automate removal or flagging. `VERIFIED: S25`
- Iru's expanded platform coverage is recent and tied to its rebrand from Kandji. Verify current platform scope and edition details before comparison. `VERIFIED: S27, S28, S29`
- Ivanti's portfolio includes multiple products. A capability shown for one product does not guarantee it in every deployment mode. Finding type: analysis.

## 6. Limitations and opportunities by competitor

| Product | Main limitations observed in reviewed sources | Opportunity for ClassGuard | Finding type | Evidence | Status |
|---|---|---|---|---|---|
| **Guardo PC** | Narrow classroom web-control scope; Windows 10/11 only; Chrome/Edge main browsers; cloud panel only; app/game blocking not yet available; no UEM domains listed. | Offer a broader UEM platform with ownership-aware, offline-capable web control as one capability. Keep the simple first-use experience and clear per-device pricing. Do not attack a narrow product as if it were a full suite. | Analysis | `VERIFIED: S01` | `ASSUMPTION` |
| **Microsoft Intune** | Cloud-only; depends on Microsoft Entra ID and often on Microsoft 365 licensing; advanced capabilities are split across plans and add-ons; Windows Server is supported only as a non-production Insider Preview; value is strongest inside the Microsoft ecosystem. | Serve mixed-identity and non-Microsoft environments; provide true self-hosted or hybrid options; simplify packaging; cover Linux and servers without requiring a productivity-suite bundle. | Analysis | `VERIFIED: S02, S03, S04, S05` | `ASSUMPTION` |
| **ManageEngine Endpoint Central** | Very broad portfolio; cloud and on-premises features differ; pricing and feature access vary by edition and add-on; deployment and configuration can be complex for smaller teams. | Hypotheses to test: a simpler operating model, fixed privacy limits (USP-02), clear deployment parity, and support experience. Publish an honest parity matrix instead of claiming identical features everywhere. | Analysis | `VERIFIED: S06, S07` | `ASSUMPTION` |
| **JumpCloud** | Cloud-based; per-user pricing may not align with shared, kiosk, or multi-device environments; device management is one part of a broader identity platform. | Offer a per-device endpoint model and strong shared/kiosk/BYOD controls; integrate with identity providers rather than replacing them; serve on-premises and air-gapped needs. | Analysis | `VERIFIED: S09, S10` | `ASSUMPTION` |
| **Fleet** | Open-source self-hosting requires operational skill; some key functions are Premium; remote control and web filtering are not prominent in reviewed sources; success depends on API- and code-oriented workflows. | Provide a turnkey commercial experience for SMB, education, and public-sector teams, with guided setup, approval workflows, and support. Use open interfaces and export so customers are not locked in. | Analysis | `VERIFIED: S11, S12, S13` | `ASSUMPTION` |
| **Miradore** | Cloud-based; reviewed platform list covers Android, iOS/iPadOS, macOS, and Windows, not Linux; server management and advanced security are not emphasized in reviewed sources; remote support requires Premium+. | Cover Linux endpoints and servers, advanced security and compliance, and self-hosted or hybrid deployment while keeping SMB simplicity. | Analysis | `VERIFIED: S15, S16, S17` | `ASSUMPTION` |
| **Action1** | Cloud-native only; reviewed material emphasizes patch, vulnerability, and software workflows; mobile MDM and broad UEM domains are not listed; remote desktop is described for Windows. | Offer full endpoint lifecycle and ownership-aware management in one platform. Avoid competing as a cheaper patch-only tool; integrate with patching where customers already use it. | Analysis | `VERIFIED: S18, S19, S21, S22` | `ASSUMPTION` |
| **NinjaOne** | Cloud-native only; oriented toward IT operations and MSP workflows; app install blocking is not native per FAQ; mobile management is a separate MDM module; no public self-hosted option. | Serve data-sovereignty and on-premises needs; make privacy boundaries for BYOD and shared devices first-class; provide web filtering and full UEM lifecycle in the base platform. | Analysis | `VERIFIED: S24, S25` | `ASSUMPTION` |
| **Iru (formerly Kandji)** | Quote-only annual contracts; cloud-based; strongest heritage is Apple; Linux management is announced as "Coming soon," not as available; the current platform expansion is in transition from the Kandji brand. | Offer transparent pricing, proven mixed-OS depth (the Linux gap is likely to close), self-hosted or hybrid deployment, and a simpler path for cost-sensitive and public-sector buyers. | Analysis | `VERIFIED: S27, S28, S29, S52` | `ASSUMPTION` |
| **Ivanti** | Large, multi-product portfolio; quote-only pricing; migration from legacy on-premises tools and configuration complexity can increase delivery effort; feature availability depends on product and deployment mode. | Offer a more coherent, easier-to-adopt product with clear packaging, modern onboarding, and deployment parity. Target mid-market and public-sector buyers who do not need a multi-product enterprise estate, and enterprises that want a simpler secondary control plane. | Analysis | `VERIFIED: S30, S31, S32, S33` | `ASSUMPTION` |

## 7. Competitive implications for ClassGuard

### 7.1 Table-stakes capabilities

These capabilities are widely available in the reviewed UEM market. ClassGuard must deliver them reliably before it can compete on differentiators. `PROPOSED`

| Table-stakes area | Evidence from competitors | Consequence for ClassGuard |
|---|---|---|
| Cross-OS enrollment and inventory | Intune, Endpoint Central, JumpCloud, Fleet, Miradore, NinjaOne, and Iru all manage multiple operating systems. | A Windows-only or macOS-only release is not competitive in the stated UEM category. Each supported OS must meet a published baseline. |
| Policy and configuration management | Present in all broad UEM and MDM products reviewed. | Policy authoring, targeting, delivery evidence, and exceptions are mandatory in MVP. |
| Patch and software lifecycle | Endpoint Central, Fleet, Miradore, Action1, NinjaOne, JumpCloud, and Intune list patching or software deployment. | Basic monitoring and inventory are not enough. Software and patch workflows must arrive by Release 2 at the latest (whether part belongs in the MVP is `OPEN`, OQ-031, OQ-034) and be credible on all supported desktop platforms. |
| Remote support and administration | Endpoint Central, JumpCloud, Miradore, Action1, NinjaOne, and Intune list remote support or remote access. | Script and command execution should be in MVP. Remote desktop, file transfer, and session audit should follow in Release 2. |
| Security posture and compliance evidence | Most broad products list compliance, encryption, security settings, or reporting. | Baseline posture, continuous compliance state, audit logs, and exports are required in MVP. |
| Automation and integrations | Endpoint Central, Fleet, Miradore, Action1, NinjaOne, JumpCloud, and Iru list automation, API, or workflow features. | API access, webhooks, scheduled actions, and integration paths must be on the roadmap from the start, even if the full workflow builder comes later. |
| Mobile management | Intune, Endpoint Central, JumpCloud, Fleet, Miradore, NinjaOne, and Ivanti list mobile management. | Mobile cannot be permanently deferred if ClassGuard claims to be a UEM platform. Release 3 is a reasonable first mobile commitment. |
| On-premises or flexible deployment | Endpoint Central, Fleet, and Ivanti offer on-premises or flexible deployment. | Self-hosting is already a market option. ClassGuard must be clear about what is available in each deployment mode and at which release. |

### 7.2 Possible differentiators (not validated)

| Potential differentiator | Why competitors do not close it completely | Proof ClassGuard needs | Status |
|---|---|---|---|
| Deployment parity for the core product | Flexible competitors still show edition and feature differences across deployment modes. | A tested parity matrix per release, not a promise that every feature is identical. | `PROPOSED` |
| Fixed privacy limits by ownership model (narrowed USP-02) | **Partly closed already.** Intune offers separate methods for personal and organization-owned devices, and app-only management with selective wipe for BYOD. `VERIFIED: S02, S03` NinjaOne states that wipe depends on the ownership model. `VERIFIED: S25` What was not found in the reviewed sources is a published list of actions that no administrator can enable. Absence is not proof. | Buyer interviews, a detailed comparison, a published model, and an independent privacy review. | `ASSUMPTION` |
| Mid-market usability with enterprise controls | Broad flexible suites can be complex; simple tools may lack delegated administration, approvals, and audit. | Measured onboarding and task completion by a small IT team, plus RBAC, approval, and audit evidence. | `PROPOSED` |
| Linux and server depth in the same control plane | Many products list Linux, but the depth varies; some iOS/Android-focused or Apple-first products give Linux little attention. | A Linux feature matrix, supported distributions, server use cases, package and patch evidence, and headless operations. | `PROPOSED` |
| Transparent per-device pricing for SMB and education | Some products use per-user pricing or quote-only enterprise sales; free tiers vary. | A public price list, clear edition boundaries, predictable renewal, and an education/public-sector policy. | `PROPOSED` |
| Local language and local support | Global vendors may not prioritize every target region or language. | Confirmed language coverage, support hours, local partners, and approved response targets. | `PROPOSED` |

**Caution:** Each differentiator is a hypothesis until buyer research and product evidence confirm it. Competitors can copy features; execution, trust, and distribution are harder to copy. `ASSUMPTION`

### 7.3 Price benchmarks (not ClassGuard pricing)

| Product | Public benchmark on 2026-12-24 | Billing unit | Notes |
|---|---|---|---|
| Guardo PC | 5,000 UZS/computer/month | Device | Annual option requires at least 10 computers and adds two free months. `VERIFIED: S01` |
| Microsoft Intune | $8.00 Plan 1; $4.00 Plan 2; $10.00 Suite | User/month, annual | Standalone plans; many customers receive Plan 1 through Microsoft 365. Requires Entra ID. `VERIFIED: S05` |
| ManageEngine Endpoint Central | $1.32 (Professional), $1.57 (Enterprise), $1.82 (UEM), $2.82 (Security) | Endpoint/month, annual | Entry prices for 50 endpoints; free up to 25; paid minimum 50. `VERIFIED: S06` |
| JumpCloud | $9 Device Management & MDM; $13 Device Identity Management; $5 à la carte MDM plus modules | User/month, annual | Monthly rates are higher. Device Identity includes identity and MFA features. `VERIFIED: S10` |
| Fleet | $0 Free; $7.00 Premium | Host/month, annual | Premium includes paid features and support. Free is self-hosted. `VERIFIED: S11, S13` |
| Miradore | $2.75 Premium; $3.95 Premium+ | Device/month, annual | Monthly prices are $3.30 and $4.75. Free up to 50 devices after trial. `VERIFIED: S15` |
| Action1 | First 200 endpoints free; paid price **NOT VERIFIED** | Endpoint | No feature limits on the free tier according to official material; verify directly. `VERIFIED: S18` |
| NinjaOne | $1.50 to $3.75 | Device/month | Public range varies with volume; full pricing by quote. `VERIFIED: S24` |
| Iru (formerly Kandji) | Quote only | User/device-based quote | Annual contracts; 14-day trial. `VERIFIED: S27` |
| Ivanti | Quote only | Not published on reviewed pages | Product-family and edition complexity. `VERIFIED: S30, S31, S33` |

These numbers are external benchmarks, not approved ClassGuard prices. Do not convert Guardo's price into another currency for positioning without a defined exchange-rate date and local price research. `OPEN` (OQ-012)

### 7.4 Competitive watch list

| Trigger to monitor | Why it matters | Review cadence |
|---|---|---|
| Microsoft changes Intune or Microsoft 365 plan contents | Bundle changes can reset buyer expectations and price benchmarks. | Quarterly and before each major pricing decision. |
| ManageEngine changes cloud/on-premises parity or entry pricing | Endpoint Central is the closest broad, low-cost, flexible benchmark. | Quarterly. |
| Fleet changes free/Premium boundaries or managed cloud packaging | Affects the open-source alternative and technical-buyer comparison. | Quarterly. |
| Action1, NinjaOne, or Miradore expand into full UEM, or any competitor publishes fixed privacy limits | Blurs the boundary between IT-operations point tools and UEM. | Quarterly. |
| Iru finishes its expansion beyond Apple | Changes the Apple-centric and mixed-OS competitive landscape. | Quarterly. |
| Guardo expands beyond classroom web blocking | Changes the adjacent education reference and local price anchor. | Before any education go-to-market decision. |
| New platform policies from Apple, Google, or Microsoft | Can add prerequisites or change what third-party UEM products may do. | Continuous through platform-owner documentation. |

## 8. Open questions from competitor analysis

| Question | Why it matters | Status |
|---|---|---|
| Is `guardo.uz` definitely the reference product, given its narrower public scope? | The positioning and differentiation sections depend on this answer. | `OPEN` (OQ-001) |
| Is ClassGuard expected to replace existing endpoint tools, or coexist with them? | Coexistence changes integration and migration requirements; replacement sets a higher parity bar. | `OPEN` (OQ-021) |
| Will ClassGuard integrate with Microsoft Intune, or compete with it directly? | This affects MVP integrations, migration tooling, and messaging. | `OPEN` (OQ-021) |
| Which three competitors will appear in the most deals for the chosen beachhead? | Research cannot be prioritised without the beachhead segment. | `OPEN` (OQ-002) |
| What is the minimum acceptable evidence for a competitive claim? | Prevents unverified public claims and legal risk. | `PROPOSED` rule in §1.2; approval needed. |

## 9. Sources

All sources were accessed on **2026-12-24**. Vendor pages are official unless noted. Prices and features change; re-verify before external publication.

| ID | Source and type | URL | Used for |
|---|---|---|---|
| S01 | Guardo PC — official product homepage and pricing (Uzbek) | https://guardo.uz/ | Features, platform, pricing, target market, deployment, offline behavior, support browsers, contact location. The `#features` anchor returns the same page. |
| S02 | Microsoft Learn — Operating systems and browsers supported by Microsoft Intune (official documentation) | https://learn.microsoft.com/en-us/intune/fundamentals/ref-supported-platforms | Supported platforms; Windows Server Insider Preview limitation. |
| S03 | Microsoft Learn — What is Microsoft Intune? (official documentation) | https://learn.microsoft.com/en-us/intune/fundamentals/what-is-intune | Cloud-only model; MDM and MAM; Entra ID dependency; core scope. |
| S04 | Microsoft Learn — Microsoft Intune licensing (official documentation) | https://learn.microsoft.com/en-us/intune/fundamentals/licensing | Plan structure, bundle inclusion, device-only licensing, admin access. |
| S05 | Microsoft — Microsoft Intune pricing (official pricing page) | https://www.microsoft.com/en-us/security/business/microsoft-intune-pricing | Plan prices, add-on prices, Entra ID requirement, plan differences. |
| S06 | ManageEngine — Endpoint Central pricing (official pricing page) | https://www.manageengine.com/products/desktop-central/pricing.html | Editions, entry prices, free tier, minimum purchase, cloud and on-premises options, add-ons. |
| S07 | ManageEngine — Endpoint Central cloud edition comparison matrix (official documentation) | https://www.manageengine.com/products/desktop-central/cloud/edition-comparison-matrix.html | Supported OS list, cloud vs on-premises differences, Windows/macOS/Linux differences. |
| S08 | ManageEngine — Endpoint Central features (official product page) | https://www.manageengine.com/products/desktop-central/features.html | Feature scope: patching, remote administration, and unified endpoint management. |
| S09 | JumpCloud — Unified Endpoint Management (official product page) | https://www.jumpcloud.com/platform/unified-endpoint-management | Platforms, cloud-based model, patch coverage, remote access, compliance reporting. |
| S10 | JumpCloud — Pricing (official pricing page) | https://jumpcloud.com/pricing | Package and à la carte pricing, trial length, education/non-profit/partner pricing availability. |
| S11 | Fleet — Pricing (official pricing page) | https://fleetdm.com/pricing | Free and Premium prices, feature tiers, deployment-related entries. |
| S12 | Fleet — Deployment (official product page) | https://fleetdm.com/deployment | Managed cloud and self-hosted options; air-gapped support; shared feature statement. |
| S13 | Fleet — Open source (official product page) | https://fleetdm.com/lp/open-source | MIT license, paid `/ee` features, self-hosted and managed cloud, supported OS list, API and IaC claims. |
| S14 | Fleet — Device management (official product page) | https://fleetdm.com/device-management | Multi-platform UEM scope, software management, reporting, patching. |
| S15 | Miradore — Plans and pricing (official pricing page) | https://www.miradore.com/plans-pricing | Plans, prices, trial, supported platforms, feature matrix, remote support boundary. |
| S16 | Miradore — Unified Endpoint Management (official product page) | https://www.miradore.com/device-management/unified-endpoint-management-uem | Cloud-based UEM scope, supported platforms, SMB positioning, BYOD and automation. |
| S17 | Miradore — System requirements (official knowledge base) | https://www.miradore.com/knowledge/getting-started/system-requirements | Supported OS list (Android, iOS/iPadOS, macOS, Windows). |
| S18 | Action1 — Pricing (official pricing page) | https://www.action1.com/pricing | First 200 endpoints free; paid price above 200 not verified. Page returned HTTP 403 to the research reader; statement corroborated by official pages S19–S23 and search-index excerpts. |
| S19 | Action1 — Cloud patch management (official product page) | https://www.action1.com/patch-management/cloud | Cloud-first architecture; no on-premises infrastructure or VPN; agent-based model. |
| S20 | Action1 — Autonomous endpoint management (official product page) | https://www.action1.com/autonomous-endpoint-management | Fully cloud-native; no on-premises hardware or infrastructure. |
| S21 | Action1 — Patch management (official product page) | https://www.action1.com/patch-management | Windows, macOS, Linux patching; cloud-native scope. |
| S22 | Action1 — Software deployment (official product page) | https://www.action1.com/software-deployment | Software deployment scope; endpoint reach; retry while offline; cloud-native delivery. |
| S23 | Action1 — Frequently asked questions (official page) | https://action1.com/frequently-asked-questions | Cloud-based design and scalability statements. Page returned HTTP 403 to the research reader; official search-index excerpts were used. |
| S24 | NinjaOne — Pricing (official pricing page) | https://www.ninjaone.com/pricing | Public price range, quote-only full pricing, per-device model, trial. |
| S25 | NinjaOne — Endpoint management FAQs (official documentation) | https://www.ninjaone.com/endpoint-management/faqs | Platforms, cloud-native and multi-tenant model, mobile MDM scope, automation, app blocking limitation, remote access, supported roles. |
| S26 | Kandji/Iru — Pricing (official pricing page, redirects to Iru) | https://www.kandji.io/pricing | Confirms rebrand to Iru and quote-only modular pricing. |
| S27 | Iru — Pricing (official pricing page) | https://iru.com/pricing | Product scope, Apple/Windows/Android coverage, quote-only pricing, annual commitments, 14-day trial. |
| S28 | Kandji — Device requirements (official support documentation) | https://support.kandji.io/kb/device-requirements | Historical Apple platform scope: macOS versions, iOS/iPadOS, tvOS, visionOS. |
| S29 | Kandji — Homepage (official page, shows Iru rebrand) | https://kandji.io/ | Rebrand from Kandji to Iru; continuity of product names. |
| S30 | Ivanti — Unified Endpoint Management solutions (official product page) | https://www.ivanti.com/solutions/unified-endpoint-management | Platform coverage, lifecycle scope, enterprise UEM positioning. |
| S31 | Ivanti — Endpoint Manager (official product page) | https://www.ivanti.com/products/endpoint-manager | Client-based UEM scope and platform coverage. |
| S32 | Ivanti — EPM to cloud migration page (official page) | https://www.ivanti.com/lp/uem/contact/epm-to-the-cloud | States "on-prem Endpoint Manager"; hybrid migration path between on-premises Endpoint Manager and cloud options. |
| S33 | Ivanti — Neurons for UEM (official product page) | https://www.ivanti.com/products/ivanti-neurons-for-unified-endpoint-management | Cloud UEM, automation, discovery, desktop/mobile/IoT scope. |

### 9.0 Platform, security, and legal sources

These sources support feasibility, risk, and deployment statements in the other Phase 01 documents. Accessed on 2026-12-24.

| ID | Source and type | URL | Used for |
|---|---|---|---|
| S34 | Apple Platform Deployment — push notifications for device management (official documentation) | https://support.apple.com/guide/deployment/dep2de55389a/web | Dependency on Apple's push service; yearly certificate renewal; network needs. |
| S35 | Apple Developer Account Help — MDM vendor CSR signing certificate (official documentation) | https://developer.apple.com/help/account/certificates/mdm-vendor-csr-signing-certificate | Certificate granted to program Account Holders on request. |
| S36 | Apple Developer — Removed commands and profiles (official documentation) | https://developer.apple.com/documentation/devicemanagement/removed-commands-and-profiles | Older software-update commands removed; declarative replacements. |
| S37 | Apple Platform Deployment — Filter content (official documentation) | https://support.apple.com/guide/deployment/dep1129ff8d2/web | Content-filter options; no supervision needed on Mac. |
| S38 | Apple Business — Feature availability (official documentation) | https://support.apple.com/en-ca/guide/business/feature-availability-axmef1c47twq/web | Uzbekistan listed with device management and zero-touch deployment. |
| S39 | Google — Play EMM API registration (official documentation) | https://developers.google.com/android/work/play/emm-api/register | No new custom device policy controllers; Android Management API for new products. |
| S40 | Google — Android Management API permissible usage (official documentation) | https://developers.google.com/android/management/permissible-usage | Quotas, approval, prohibited uses. |
| S41 | Google — Android Enterprise country availability (official help page) | https://support.google.com/work/android/answer/6270910 | Uzbekistan listed. |
| S42 | Microsoft Learn — Mobile device management overview (official documentation) | https://learn.microsoft.com/en-us/windows/client-management/mdm-overview | Third-party servers supported; editions; one management server only. |
| S43 | Microsoft Learn — Windows 10 Extended Security Updates (official documentation) | https://learn.microsoft.com/en-us/windows/whats-new/extended-security-updates | End-of-support date; three-year maximum for organizations. |
| S44 | CISA — Advisory AA25-163A (government advisory) | https://www.cisa.gov/news-events/cybersecurity-advisories/aa25-163a | Exploitation of a remote-management product against downstream customers. |
| S45 | Kun.uz — Personal data transfers, 4 August 2026 (**third-party press**) | https://kun.uz/en/news/2026/08/04/uzbekistan-approves-49-countries-for-simplified-personal-data-transfers | List of 49 countries and breach-notification periods. Superseded by S48 for the localization rule. |
| S46 | Bond Stone — Data localisation in Uzbekistan (**third-party law firm; read only as a search excerpt**) | https://bondstonelaw.com/data-localisation-in-uzbekistan/ | Secondary corroboration only; superseded by S48. |
| S47 | Microsoft Learn — Mobile device enrollment, updated 2025-08-04 (official documentation) | https://learn.microsoft.com/en-us/windows/client-management/mobile-device-enrollment | Accounts that cannot enroll. |
| S48 | Lex.uz — Law ZRU-1125 of 26 March 2026, Russian text (**official legal source**, read through an extraction tool) | https://lex.uz/ru/docs/8104580 | Article 27¹ on data location; database registration. |
| S49 | Microsoft Learn — Web content filtering in Defender for Endpoint, updated 2026-12-14 (official documentation) | https://learn.microsoft.com/en-us/defender-endpoint/web-content-filtering | Platforms, browsers, required plans. |
| S50 | Miradore — Configuration profiles (official knowledge base) | https://www.miradore.com/knowledge/features/configuration-profiles/ | Web content filter for supervised iOS devices. |
| S51 | Microsoft Learn — Policy CSP, updated 2026-10-23 (official documentation) | https://learn.microsoft.com/en-us/windows/client-management/mdm/policy-configuration-service-provider | Windows editions for policy settings. |
| S52 | Iru — Linux solution page (official product page) | https://www.iru.com/solutions/linux | Linux management labeled "Coming soon." |
| S53 | Microsoft Learn — Multi Admin Approval in Intune (official documentation; read as a search excerpt) | https://learn.microsoft.com/en-us/intune/fundamentals/role-based-access-control/multi-admin-approval | Second-administrator approval for scripts and device wipe. |

S48 is the official text, but it was read in Russian through a tool and has not been reviewed by a lawyer. S45, S46, and S48 must not be used as legal advice.

### 9.1 Source quality notes

- **Vendor documentation** (S02, S03, S04, S07, S14, S17, S25, S28) is used for supported platforms, architecture, and feature limits where vendors describe their own products precisely. These are still vendor claims, not independent tests. `PROPOSED`
- **Vendor pricing pages** are authoritative for list prices on the access date, but they are dynamic and may show regional or promotional amounts. `PROPOSED`
- **Vendor product pages** are marketing material. Capability claims from these pages should be validated in a trial or proof of concept before they become ClassGuard requirements or public comparison claims. `PROPOSED`
- No third-party analyst reports or review-site ratings are used. Their omission is intentional: this baseline distinguishes official vendor claims from independent analysis, and no independent analysis has been commissioned yet. `PROPOSED`
- Guardo PC's page is in Uzbek. The translations in §3 are working translations, not certified translations. Finding type: analysis.

## 10. Revision requirement

This document must be revised when any of the following happens: the product owner resolves OQ-001 or OQ-002; a competitor changes pricing or packaging; a new competitor enters the chosen beachhead; or ClassGuard begins external comparison claims. `PROPOSED`
