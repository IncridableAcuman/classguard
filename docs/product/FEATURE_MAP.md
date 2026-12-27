# ClassGuard feature map

The Product Owner's feature map: each section lists functions with their state. A change that builds or completes a
function updates its line here in the same commit. Decisions are in
[`../architecture/PRODUCT_OWNER_DECISION_REGISTER.md`](../architecture/PRODUCT_OWNER_DECISION_REGISTER.md); what was
built and checked is in [`../implementation/AUTONOMOUS_PROGRESS.md`](../implementation/AUTONOMOUS_PROGRESS.md).

States:

| Mark | Meaning |
|---|---|
| 🟢 | Built: server, console and tests |
| 🟡 | Partly built: the note says what is missing |
| 🔵 | In progress |
| 🔴 | Not built |

"Not accepted" in a note: built, but not yet accepted by the Product Owner.

Only the sections the Product Owner has given in this repository's sessions are listed so far: 3, 15, 17 and 19
(added 2026-12-27). The other sections are added as they are given.

## 3. Organization Management

Tashkilotlar va ularning ichki tuzilmasini boshqarish.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 3.1 | Organization management | 🟢 | Operator page Organizations: list, create, change (D-192) |
| 3.2 | Multi-tenant architecture | 🟢 | Every customer table carries its organization (FR-ORG-004) |
| 3.3 | Tenant isolation | 🟢 | Forced row rules on every table; TenantIsolationTest, At019CustomerRecordsTest |
| 3.4 | Organization activation / suspension | 🟢 | Suspend with a reason, reactivate (D-192); message at sign-in; enrollment refused (D-162) |
| 3.5 | Organization settings | 🟢 | Owner's organization settings page; the organization's language (D-236) |
| 3.6 | Branch management | 🟢 | Rooms page: create, rename, delete branches (0021) |
| 3.7 | Building management | 🟢 | Buildings panel on the Rooms page (0029) |
| 3.8 | Floor management | 🟢 | Floors of a building; a room's place is building and floor (0029) |
| 3.9 | Room / Classroom management | 🟢 | Rooms and room page: computers, enrollment codes, live state, timetable, website rules |
| 3.10 | Department management | 🟢 | Departments page and department page: members and rooms (D-189, D-190) |
| 3.11 | Group management | 🟢 | Groups page and group page; adding a computer shows the effect first |
| 3.12 | Organization hierarchy | 🟢 | Structure page: branch → building → floor → room with computers, filter by department |
| 3.13 | Organization audit | 🟢 | Audit log, narrowed by person and target; every change above is recorded |

## 15. Reports

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 15.1 | Device reports | 🟢 | Reports page (2026-12-26) |
| 15.2 | Organization reports | 🟢 | Reports page (2026-12-26) |
| 15.3 | User activity reports | 🟢 | Reports page (2026-12-26) |
| 15.4 | Security reports | 🟢 | Reports page (2026-12-26) |
| 15.5 | Policy compliance reports | 🟢 | Reports page (2026-12-26) |
| 15.6 | Application reports | 🟢 | Reports page (2026-12-26) |
| 15.7 | Web filtering reports | 🟢 | Reports page (2026-12-26) |
| 15.8 | Scheduled reports | 🟢 | Daily or weekly, runs kept 90 days; e-mailed as CSV to chosen users (D-237, not accepted) |
| 15.9 | Export reports | 🟢 | CSV with `data.export`, printed page as PDF; no Excel (Product Owner, 2026-12-27) |

## 17. Subscription & Licensing

Kelajakda ClassGuard tijoriy mahsulot sifatida sotilishi uchun.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 17.1 | Subscription plans | 🟢 | Operator's Subscriptions page: plans (D-218 to D-221, not accepted) |
| 17.2 | Organization licensing | 🟢 | A plan applied to an organization; read-only after the grace period (not accepted) |
| 17.3 | Device limits | 🟢 | Enrollment refused when the plan's computers are full (not accepted) |
| 17.4 | License activation | 🟢 | One-time activation codes entered by the Owner (not accepted) |
| 17.5 | License expiration | 🟢 | Banner when it ends soon, grace, then read-only (D-220, not accepted) |
| 17.6 | Billing management | 🟢 | Invoices created and cancelled by the operator (not accepted) |
| 17.7 | Payment integration | 🟡 | Payments are recorded by the operator; no online payment provider (D-221) |
| 17.8 | Subscription history | 🟢 | History on the Owner's and the operator's pages (not accepted) |
| 17.9 | Usage statistics | 🟢 | Totals on the operator's Subscriptions page (not accepted) |

## 19. Integration & API

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 19.1 | REST API | 🟢 | Read-only API tokens `cg_…` for other programs (D-227, not accepted) |
| 19.2 | OpenAPI documentation | 🟢 | `GET /api/v1/api-description`; API reference page in the console (D-234, not accepted) |
| 19.3 | API versioning | 🟢 | `/api/v1` paths and the `API-Version: 1` header (D-227, not accepted) |
| 19.4 | Webhooks | 🟢 | Signed HTTPS calls for alerts and audit records, retries, delivery log (D-228, not accepted) |
| 19.5 | External identity provider | 🔴 | Deferred by the Product Owner (D-231) |
| 19.6 | LDAP / Active Directory | 🔴 | Deferred by the Product Owner (D-231) |
| 19.7 | SIEM integration | 🟢 | Syslog RFC 5424 over TLS (D-229, not accepted) |
| 19.8 | Monitoring integrations | 🟢 | `GET /metrics` for Prometheus with a monitoring token (D-230, not accepted) |
| 19.9 | External reporting integration | 🟢 | Reports and data read with API tokens (D-227, not accepted) |
