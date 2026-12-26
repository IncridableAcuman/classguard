# ClassGuard — Architecture Decision Records

| Field | Value |
|---|---|
| Version | 1.3-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

The Product Owner approved the **direction** (D-08) and chose Java 21 with Spring Boot for the server (D-03) and Go for the agent (D-04). ADR-005, 014, 015, and 025 contain proposals from D-60 to D-68; a decision of the Product Owner there is **not** an approval of the record. **No text below is finally approved:** ADR-001, 002, 004, 006, 009, and 026 are `APPROVED WITH CONDITIONS` (D-82 to D-87), which is not final; ADR-005 has an accepted revision (D-88) with the additions in ADR-005A; ADR-024 is `DEFERRED` (D-89). Otherwise: each corrected record needs a new check and a separate approval. The method for operation in ADR-022 is `OPEN` (D-35). Assessment of ADR-001, 002, 004, 005, 006, 009, 024, and 026 for M1 parts 1 to 5 (recommendations only, **no approval**): `ADR_M1_APPROVAL_ASSESSMENT.md`. Revision proposal of ADR-005: `ADR_005_REVISION_PROPOSAL.md`; options for ADR-024: `ADR_024_OPTIONS_ANALYSIS.md`. Both are proposals; the records below are unchanged. "Solo effort" means the relative difficulty for one developer.

## Overview

| ADR | Decision | Status |
|---|---|---|
| ADR-001 | Modular monolith | `APPROVED WITH CONDITIONS` (D-82), not final |
| ADR-002 | Java 21 with Spring Boot for the server, Go for the agent | `APPROVED WITH CONDITIONS` (D-83) for the server, not final; agent part (Go, also for Windows) `APPROVED` (D-170, 2026-12-26) |
| ADR-003 | React and TypeScript console, delivered by the server | `APPROVED` (D-148, 2026-12-25) |
| ADR-004 | PostgreSQL 18 as the only database | `APPROVED WITH CONDITIONS` (D-84), not final |
| ADR-005 | Shared tables with program checks and row-level security | `PROPOSED`; revision accepted (D-88); additions in ADR-005A |
| ADR-006 | Written SQL through Spring, Liquibase as a separate forward-only step | `APPROVED WITH CONDITIONS` (D-85), not final |
| ADR-007 | HTTPS polling with the heartbeat | `APPROVED` (D-157, 2026-12-26) with a heartbeat every 30 s |
| ADR-008 | Device key in the TLS connection, stored as fingerprint | `PROPOSED` |
| ADR-009 | Separate names for console and agent, TLS ends in the server | `APPROVED WITH CONDITIONS` (D-86) for console and local test TLS, not final |
| ADR-010 | Sessions stored on the server | `PROPOSED` |
| ADR-011 | Time-based codes first, passkeys next | `PROPOSED` |
| ADR-012 | Argon2id for passwords | `PROPOSED` |
| ADR-013 | Jobs inside the server with a database table | `PROPOSED` |
| ADR-014 | No separate cache; limits in memory | `PROPOSED` |
| ADR-015 | Linked audit records per organization with an external anchor | `PROPOSED` |
| ADR-016 | Launcher and worker with two kept versions | `PROPOSED` |
| ADR-017 | One restricted privileged agent process | `PROPOSED` |
| ADR-018 | Small files for agent state | `PROPOSED` |
| ADR-019 | Offline Ed25519 signatures with a reserve key | `PROPOSED` |
| ADR-020 | System packages for the first installation, without a permanent package source | `PROPOSED` |
| ADR-021 | Typed settings and tasks, no free commands | `PROPOSED` |
| ADR-022 | Method for operation: open; Docker Compose only for local development | `OPEN` |
| ADR-023 | Continuous archiving with a trusted recovery point | `PROPOSED` |
| ADR-024 | API described in one OpenAPI file, version in the path | `APPROVED` for M1 part 8 (D-134); earlier `DEFERRED` (D-89) |
| ADR-025 | Structured logs, local measurements, outside availability check | `PROPOSED` |
| ADR-026 | One repository with CI on GitHub | `APPROVED WITH CONDITIONS` (D-87), not final |
| ADR-027 | macOS agent after the pilot | `DEFERRED` |

## ADR-001: Modular monolith

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-82, 2026-12-24), not final. Open condition: the permitted links between modules are written in M1 part 1 before the module check; no link is permitted by default. Rule of D-104: only approved **direct** dependencies; no use through a transitive one; no access to inner packages; each link checked by architecture tests. Unclear links of the graph were decided on 2026-12-24: identity → audit approved (D-107); arrows to `platform.api` only per approved module, platform imports no business module (D-108, D-109); enrollment and policy → audit deferred (D-110); tasks and releases not in M1, D-34 unchanged (D-111); one Gradle project with `<base>.<module>.api` and `.internal`, checked by ArchUnit (D-112, Java namespace `uz.classguard`, eighth answer). M1 links: identity → organization, identity → audit, organization → audit, and identity, organization, audit → `platform.api`. The status of the record is unchanged. Review when a module is added or D-34 changes. Earlier: `PROPOSED` |
| Context | One developer builds and operates the product. The MVP starts with seven modules (D-34); tasks and releases are added when they are built. It has a design target of 1,000 devices (not tested, D-27). |
| Alternatives | Microservices; one program without module rules; serverless functions |
| Advantages | One build, one deployment, simple transactions, easy tests |
| Disadvantages | Modules can grow together if nobody checks; scales as a whole |
| Security | Fewer network paths; a break-in affects the whole program |
| Operating cost | Lowest |
| Solo effort | Low |
| Rationale | The load is small. Consistent changes with audit records need one transaction. Module rules in the build (ArchUnit) keep a later split possible. Seven modules (D-34). |

## ADR-002: Java 21 with Spring Boot for the server, Go for the agent

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-83, 2026-12-24) for the **server** only, not final. Java distribution chosen: Ubuntu OpenJDK 21.0.13.1 (D-100); the difference to the Temurin target of D-32 is on record. Open conditions: Java version checked again at the start of M1; no version changed without a check. The agent part is judged again before M3. **Agent part `APPROVED` (D-170, 2026-12-26):** Go, built on Linux for Windows; `golang.org/x/sys/windows` allowed; other outside modules only with a reason and a fixed version. Earlier: `PROPOSED` |
| Context | The Product Owner has experience with Java and Spring and must be able to check security code. The agent needs a single program file for several systems. |
| Alternatives | Go for both sides; Rust; C#; Node.js |
| Advantages | Tested functions for access, transactions, and jobs; the reviewer knows the language; small agent without a runtime; agent builds for Linux, Windows, and macOS worked in a trial |
| Disadvantages | Two languages and two sets of tools; no shared program code; more memory; the Java runtime needs own updates; regular change of Spring Boot versions |
| Security | Memory-safe languages. Spring Security for access rules. Generated protocol types become part of the supply chain, so their tool versions are fixed. |
| Operating cost | Low: one program file plus a Java runtime |
| Solo effort | Medium: two languages |
| Rationale | D-03 and D-04. The comparison in `TECHNOLOGY_COMPARISON.md` was nearly equal, so experience decides. Device sign-in worked inside Spring Boot 4.2.0; it must be repeated with the final version. |

## ADR-003: React and TypeScript console, delivered by the server

| Field | Content |
|---|---|
| Status | `APPROVED` (D-148, 2026-12-25): the Product Owner explicitly authorized frontend development in the M3 console mission, which is the separate decision D-78 required; no approved decision conflicts. Applied in `console/`: React 19, TypeScript, Vite build, React Router; the server delivers the built files from its own HTTPS origin (`ConsoleFiles`, setting `classguard.console.directory`), so sessions, the exact-Origin rule and the content policy stay as they are. Earlier: `PROPOSED` |
| Context | SRS §6 requires a JSON API. The console needs lists, filters, previews, and live state. |
| Alternatives | Pages created on the server with small scripts; Vue; Svelte; native application |
| Advantages | Uses the same API as tests; much documentation; good AI support |
| Disadvantages | Many development packages; separate build step |
| Security | Package supply chain; strict content policy needed; the server delivers the files with fixed security headers. The headers are listed in `SECURITY_ARCHITECTURE.md` §2. |
| Operating cost | None: static files inside the server program |
| Solo effort | Medium |
| Rationale | The API is needed anyway. Pages created on the server would need a second way of access. |

## ADR-004: PostgreSQL 18 as the only database

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-84, 2026-12-24), not final. Condition A-4 entered below (client and server version). Review when 18.7 is not available as an image or a new major version is considered. Earlier: `PROPOSED` |
| Context | Data is strongly related and needs transactions, isolation rules, and job tables. |
| Alternatives | MySQL; SQLite; a document database; an additional time-series database |
| Advantages | Row-level security; strong transactions; documents and search included |
| Disadvantages | Needs operation and backup |
| Security | Row rules as a second isolation layer |
| Operating cost | Low: one local service |
| Solo effort | Low |
| Rationale | One database covers every need of the MVP. SQLite has no row-level security. Target version 18.7 (D-32). The installed 18.1 is the `psql` **client** on the developer computer; the server runs in the container (D-81), and its version is the version of the image. Client and server versions are checked separately (A-4, D-84). |

## ADR-005: Shared tables with program checks and row-level security

| Field | Content |
|---|---|
| Status | `PROPOSED`. **Revision accepted (D-88, 2026-12-24):** this record is the core (ownership and privilege model, `ADR_005_REVISION_PROPOSAL.md` §2); the additions are ADR-005A (`ADR_005A_PRIVILEGE_EXTENSIONS.md`), each rule with its own state. The rows "Proposal from …" and the addition from D-72 below belong to ADR-005A and are kept here as history. D-88 is **not** the final approval of the core (D-98, 2026-12-24); the core stays `PROPOSED` and needs its own approval of the Product Owner before M1 part 3. |
| Context | Isolation is the most damaging possible error (RSK-15). |
| Alternatives | One database per customer; one schema per customer; program checks only |
| Advantages | Program check and database rules work separately; one migration for all |
| Disadvantages | Every query needs the organization; tests must cover the rules |
| Security | Protects even if one check is forgotten. Does **not** protect against a taken-over server process, which may choose every organization (AR-23). Needs separate accounts that cannot bypass the rules. |
| Operating cost | Low |
| Solo effort | Medium |
| Rationale | Separate databases multiply migrations and backups. Program checks alone have no second line. Work without an organization has its own platform context. A database administrator creates the accounts once. The context is set only inside a transaction, and CI (in M1 the local command, D-45) compares accounts, functions, views, and rights with a list (AR-06, AR-27). The permitted ways to open an organization context and the rights for each table are listed in `DATABASE_ARCHITECTURE.md` §3. |
| Proposal from D-64 and D-60/K-5 | **S3 (operator setup) and recovery are separate.** S3 works only while the operator account is not completed: the server command may add the account, replace its link, correct the address, and delete the unfinished credentials. **The database itself refuses every change of a completed account by this command,** so that a mistake in the command cannot take it over. Recovery of a completed account needs own rights and is not built (D-57, `DEFERRED`). The new rights "change" and "delete" are exceptions for the list that AT-107 compares. |
| Proposal from D-60/K-2 and K-13 | The name of an attacked existing account and the records about reading stand only in the log of the organization and follow its row rules. The table for counting belongs to the platform and contains only a protected hash. |
| History | Before D-64, the command could only read and add; an expired link was part of D-57. |

**Addition from D-72 (2026-12-24), `PROPOSED`:** a partition account and a role without sign-in that owns the audit tables; the account may only call two functions of this role. Privilege model: `DATABASE_ARCHITECTURE.md` §3.1.

## ADR-006: Written SQL through Spring, Liquibase as a separate forward-only step

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-85, 2026-12-24), not final. Conditions: OQ-6 and OQ-7 decided (D-94, D-95); NV-6 tried before M1 part 7, NOT VERIFIED until then. Review when NV-6 fails or the tool changes. Earlier: `PROPOSED` |
| Context | Isolation and locks must be visible in review. The Product Owner chose Liquibase. |
| Alternatives | Object-relational mapper; query builder with generated code; Flyway; migration at the start of the server |
| Advantages | Exact and readable queries; the running server has no right to change the structure |
| Disadvantages | More typing for simple cases; errors in SQL are found by tests with a real database, not when building |
| Security | No hidden queries; parameters everywhere. Own account for migrations; row rules also apply to it, so data changes must check the number of rows. Liquibase is off in the running server, and its usage data are switched off. |
| Operating cost | Low |
| Solo effort | Low to medium |
| Rationale | Reviewing AI-written code is easier when the SQL is visible. Changes are written as SQL files, not in the format of the tool. A generator would be an additional dependency. The license of Liquibase (FSL 1.1) forbids only competing products, as we read it; this is not legal advice. |

## ADR-007: HTTPS polling with the heartbeat

| Field | Content |
|---|---|
| Status | `APPROVED` (D-157, 2026-12-26): polling every 30 s ±10 % (option B of the Windows agent sheet), offline after 3 missed heartbeats, backoff 5 s to 2 min; long polling may follow on the same route |
| Context | Tasks must arrive within minutes. Heartbeats every 30 seconds (D-157; earlier 60). |
| Alternatives | Long polling; WebSocket; Server-Sent Events; gRPC |
| Advantages | One simple request type; works through common proxies; easy to test |
| Disadvantages | Delay of up to one minute; constant small traffic |
| Security | Small attack surface; the device opens every connection |
| Operating cost | Lowest |
| Solo effort | Low |
| Rationale | All time limits in the SRS are met. Long polling can be added to the same request later. |

## ADR-008: Device key in the TLS connection, stored as fingerprint

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | Each device needs a revocable identity without a shared secret. |
| Alternatives | Own certificate authority; signed requests; secret tokens |
| Advantages | Private key never leaves the device; TLS prevents replay; no authority key to steal; immediate revocation |
| Disadvantages | TLS must end in the server program; breaks with proxies that open traffic; expired certificates are accepted by TLS, so the database decides |
| Security | Strong proof on each connection; check on every request. TLS accepts unknown keys without giving any permission; only enrollment with a token uses them. |
| Operating cost | Low |
| Solo effort | Medium |
| Rationale | Signed requests need correct device clocks or stored random values. An own authority adds a very valuable key without a benefit here. A trial with Spring Boot 4.2.0 worked for TLS 1.2 and 1.3. |

## ADR-009: Separate names for console and agent, TLS ends in the server

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-86, 2026-12-24) for **console TLS and local test TLS in M1** only, not final. Agent TLS: judged before M3. Production TLS: D-35. Review at M3 and with D-35. Earlier: `PROPOSED` |
| Context | Browsers must not be asked for a device key. |
| Alternatives | One name; proxy in front; two processes |
| Advantages | Clear separation of rules; real client address; no proxy to maintain |
| Disadvantages | The program renews certificates itself |
| Security | Connection name and request name must match (strict check in Tomcat). In addition, each route checks the kind of sign-in, because a resumed connection can avoid the name check. Three kinds of sign-in exist: session, known device key, enrollment. TLS 1.2 is the minimum (NFR-SEC-001); early data is not used. |
| Operating cost | Low |
| Solo effort | Low |
| Rationale | A proxy would hide the device key or need a trusted header. This limits every method for operation (D-35). In M1 only the console address exists, with certificates of a local test authority (D-44), made new for each run (D-90); no plain port (D-91); only console TLS and local test TLS (D-86). The trial with device keys must be repeated with Spring Boot 4.2.1 in M3. The source of public certificates depends on D-35. |

## ADR-010: Sessions stored on the server

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | Access must end at once after sign-out or disabling. The effect of a suspension on open sessions is `OPEN` (RA-08). |
| Alternatives | Signed tokens (JWT) in the browser |
| Advantages | Immediate end; no secret in page scripts |
| Disadvantages | One database read per request |
| Security | No long-lived token to steal. Separate cookies for users, operators, and known browsers. A known browser is a record on the server, can be ended there at any time, and gives no access (D-42). It ends after its own 5 failures (D-50) and after 90 days without extension (D-51). A complete sign-in ends an earlier session of the same browser (D-55). |
| Operating cost | None |
| Solo effort | Low |
| Rationale | Signed tokens cannot be ended early without a server list, which removes their advantage. Spring Security checks the session; an own table stores only its hash. A ready-made session store may be used only if it does the same. |

## ADR-011: Time-based codes first, passkeys next

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | All users need a second factor (FR-IAM-002). |
| Alternatives | Passkeys only; SMS; e-mail codes; external identity service |
| Advantages | Works on every phone, offline, without cost |
| Disadvantages | Can be stolen by false websites |
| Security | Weaker than passkeys; repeated use is blocked. Only a separate test build in an isolated environment works without the second factor (D-44). |
| Operating cost | None |
| Solo effort | Low |
| Rationale | Simplest complete solution. Passkeys are the first security improvement after the slice, before the pilot if possible. The documentation of Spring Security does not name authenticator-app codes, so own code is expected. |

## ADR-012: Argon2id for passwords

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | NFR-SEC-002 requires a slow, memory-hard method. Parameters: `SECURITY_ARCHITECTURE.md` §2. |
| Alternatives | bcrypt; scrypt; PBKDF2 |
| Advantages | Recommended by OWASP; adjustable |
| Disadvantages | Uses memory at sign-in |
| Security | Limit on parallel calculations needed. At overload, every sign-in gets the same 503, before limits and account are checked (D-48, D-52). Waiting time (starting value 2 seconds) and number of waiting sign-ins are limited (D-58). |
| Operating cost | None |
| Solo effort | Low |
| Rationale | Current recommendation. Spring Security contains this method but needs an additional library for it; this is checked in the foundation. An own implementation is not permitted. |

## ADR-013: Jobs inside the server with a database table

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | A few small periodic jobs exist. |
| Alternatives | Message broker; separate worker; system timer |
| Advantages | No extra service; visible in the operations view |
| Disadvantages | Heavy jobs could slow requests |
| Security | No new access path |
| Operating cost | None |
| Solo effort | Low |
| Rationale | The load is very small. Spring starts the jobs, and a lock in the database prevents double runs. Jobs run per organization. Retention is a separate program with its own account (AR-23). One more retention run deletes platform data, among them failed sign-ins: unused after 24 hours, deleted by the next daily run (D-41, D-53). In M1, the retention program is started by command and in tests; its daily start depends on D-35. |

## ADR-014: No separate cache; limits in memory

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | One server process handles about 17 heartbeats per second at the design target of 1,000 devices. |
| Alternatives | Redis; limits in the database |
| Advantages | No extra service |
| Disadvantages | Limits restart with the program; several instances would need shared limits |
| Security | Sign-in failures are in the database and survive a restart. A reached sign-in limit gives the same 401 as every refused sign-in; other limits give 429 (D-36). At overload, 503 comes first (D-52). Records of failed sign-ins have their own limits (D-60). |
| Operating cost | None |
| Solo effort | Low |
| Rationale | A cache adds errors with old permissions and has no benefit at this size. |
| Proposal from D-60 to D-63 | Blocked sign-ins are counted in memory; the start of a waiting time stays in the database. A stop of the server loses counts, and the summary is then `INCOMPLETE`. Limits hold for each log and for the server; existing accounts have an own share with an own upper limit (D-60/K-17). A limit is checked and used in one step, so that parallel requests cannot pass it. Overload has measurable criteria (D-63). Sizes are `OPEN` until the measurement in M1 (D-60/K-4, D-68). |
| Proposal from D-77 (K-21) | The password step answers only after the records it needs are stored (success: session and audit record; failure: record below the limit and row for counting). Otherwise a correct and a wrong password get the same 503, and nothing counts as a success. A failure starts the storage state at once. Remaining gap K-22; base K-23 (D-52 version 2). `APPROVED WITH CONDITIONS`, not final. **Proposal for K-22 (variant 3, not approved):** a committed attempt row in the table for counting before the password check, and one closing transaction that writes into the audit storage for every result, also above the limits (a counted row per log and window); resolution report §2. |
| Proposal from D-73, D-74, D-76 | The share of existing accounts is **inside** the limit of the log (D-73). Counting uses fixed windows of 15 minutes in UTC; one summary per log and window, at most 96 per day; a mark in the database per log and window makes the summary after a stop exact and prevents a second one (D-74). The table for counting failures has a limit; at the limit every sign-in gets the same 503 before any check, and no row is removed early (D-76). All `APPROVED WITH CONDITIONS`, not final. |
| D-52, both versions | **Version 1** (`APPROVED`): at overload, every sign-in gets the same 503 before limits and account. **Version 2** (`APPROVED WITH CONDITIONS`): version 1, and in addition the same 503 when the audit storage is nearly used up (D-66), and the exception for the time of delayed answers (D-62). If version 2 is not made final, version 1 stays valid. |
| History | Before D-60, this record said that an additional limit for the audit log is `OPEN`. |

## ADR-015: Linked audit records per organization with an external anchor

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | Later alteration must be detectable (FR-AUD-002). |
| Alternatives | Normal table; external log service; write-once storage only |
| Advantages | Detects change, removal, and insertion before the last outside value |
| Disadvantages | Writes in one organization wait for each other for a moment |
| Security | The operator can still alter records after the last outside value. Owners can copy the value of their own chain. |
| Operating cost | Low: one small file per hour |
| Solo effort | Medium |
| Rationale | Good protection without a paid service. The daily check compares with all outside values. Refusals are written in an own transaction after the refused one has ended (AR-15, AR-16). The creation of an organization is written in both chains in one transaction, always locked in the same order (D-47); the address of the owner stands only in the log of the organization (D-56). Unknown names are recorded without typed text and without a hash (D-54). Records of repeated blocked sign-ins and the behavior with full storage: see the proposals below. |
| Proposal from D-60: volume | Failed sign-ins above a limit stand in a summary, which is a normal record of the chain; the form of the chain does not change. Unknown accounts are never named (D-61, K-12); existing ones only in the log of their organization (K-2). Reading is one record per user and hour, stored before the content is shown, because records can never be changed later (K-13). Retention of 1 year is temporary until D-15. |
| Proposal from D-60/5, D-66, K-3, K-15, K-16: storage | Order: normal part, reserve, storage state, last part, refusal. **F1** (no reserve; refuse when nothing can be stored) is permitted only in local tests of M1; for the first slice it is `OPEN` (D-67). **F3** (reserve) is mandatory before the pilot. In the storage state, sign-in gets 503 (D-66); sign-out, ending a session, the repeated check of the second factor, revoking a device, and disabling a user use the last part. If that is used up too, they get 503. Change and record are one transaction, so that no partly performed action exists. The reserve must also cover the log files of the database, not only the tables. |
| Proposal from D-72: storage by month | Audit tables of organizations and of the platform are divided by calendar month (UTC), with no default part. Parts are created in advance by an own account; the application cannot change the structure. A missing part counts as used-up storage (FR-AUD-004/11). Retention deletes inside the oldest part and removes a part only when it is empty. The chain goes over all parts. Design: `DATABASE_ARCHITECTURE.md` §5.1. **In the first year, this frees no storage (H-1); it makes later removal cheap and keeps the structure stable.** |
| Not solved | Nobody signed in while storage is used up (D-69, blocker before the pilot); K-6, K-9, K-18, K-19, K-22, K-23. K-7, K-8 (D-74), F1 in M1 (D-75), and K-21 (D-77) are answered with conditions. |
| Proposal from D-75: F1 | Only in local tests of M1. Levels N, S (storage state, records still possible), Z (no record possible). Sign-in: 503 in S and Z. Sign-out, ending a session, revoking, disabling: in S with change and record in one transaction (K-3); in Z 503 (K-16). A failed creation of the next part starts S; a missing present part means Z (FR-AUD-004/11, /12). |
| History | Before D-60, number of records and behavior with full storage were `OPEN`. |

## ADR-016: Launcher and worker with two kept versions

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | A broken agent must repair itself without a visit. |
| Alternatives | System package manager only; agent replaces itself; container |
| Advantages | Same method on all systems; safe with power loss |
| Disadvantages | Two programs; package manager does not know the running version |
| Security | Launcher is small and rarely changed, but it is **not** a security boundary, because it uses the same account |
| Operating cost | Low |
| Solo effort | High |
| Rationale | The package manager gives no automatic return after a failed start. Self-replacement fails if the new version does not run. State files are copied before a trial; counter and finished tasks never go back (AR-14). The update path of the launcher is open (PA-47). |

## ADR-017: One restricted privileged agent process

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | Facts and settings need administrator rights. |
| Alternatives | Normal process with a small privileged helper; several services |
| Advantages | Simple; fewer internal interfaces |
| Disadvantages | An error in network code has high rights |
| Security | Service restrictions, memory-safe language, strict messages; a split is the first improvement after the pilot |
| Operating cost | None |
| Solo effort | Low, a split would be high |
| Rationale | An own internal interface is also a source of errors. The outside review must judge this decision. The exact list of paths must be checked on a real system (AR-13). Removal runs as a separate one-time unit. |

## ADR-018: Small files for agent state

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | The agent stores little data and must survive power loss. |
| Alternatives | SQLite; system registry |
| Advantages | No dependency; easy to inspect |
| Disadvantages | No queries; own care for complete writing; the public status file needs its own directory |
| Security | Rights through the file system |
| Operating cost | None |
| Solo effort | Low |
| Rationale | Less than 10 MB of simple data. |

## ADR-019: Offline Ed25519 signatures with a reserve key

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | The update path controls every device. |
| Alternatives | The Update Framework (TUF); signature by CI; system signatures only |
| Advantages | Simple and the same on all systems; server break-in is not enough |
| Disadvantages | Manual step per release; weaker protection against withheld updates than TUF |
| Security | Loss of both keys means manual repair of each device. A stolen key needs a statement of the reserve key that ends it, and a limit for version jumps (AR-17). Both are not specified yet; the format must be in the first released agent. |
| Operating cost | Low: two storage places |
| Solo effort | Medium |
| Rationale | TUF protects better, but its roles and expiry dates are hard to operate for one person. The signed description can be extended later. |

## ADR-020: System packages for the first installation, without a permanent package source

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | Administrators expect normal installation and removal. |
| Alternatives | Script download; store only; container |
| Advantages | Known tools; clean removal; mass installation possible |
| Disadvantages | Different tools per system; Windows certificate costs money |
| Security | Origin can be verified. No package source stays on the device, so a system update cannot install a stopped version (AR-18). |
| Operating cost | Medium: Windows certificate |
| Solo effort | Medium |
| Rationale | A script download teaches unsafe habits. Later versions use ADR-016. |

## ADR-021: Typed settings and tasks, no free commands

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | A management platform is an attractive attack tool (RSK-13). |
| Alternatives | Scripts with approval; general configuration language |
| Advantages | Limits damage after a server break-in; easy to test |
| Disadvantages | Every new setting needs a new agent version |
| Security | Central protection of the product |
| Operating cost | None |
| Solo effort | Medium |
| Rationale | Required by FR-AGENT-006. Three task types; policies are delivered separately. Unknown fields in the frame of an answer are ignored, inside a task they are refused (AR-07). Release 2 needs a new decision. |

## ADR-022: Method for operation: open; Docker Compose only for local development

| Field | Content |
|---|---|
| Status | `OPEN` (D-35). Docker Compose only for local development: `APPROVED`. |
| Context | The Product Owner decided on 2026-12-24: Docker Compose is used only for local development. The method for production and for installation at a customer is a later architecture decision. |
| Alternatives | **A:** Linux server with a system service (earlier recommendation); **B:** containers; **C:** managed services of a provider; **D:** different methods for hosted and customer servers |
| Advantages | The decision can use the results of the foundation and the first slice |
| Disadvantages | Installation guide, upgrade, and restore can be written completely only after the decision |
| Security | Every method must keep the properties in `DEPLOYMENT_ARCHITECTURE.md` §1, above all: TLS ends in the server program, and accounts stay separate |
| Operating cost | Depends on the decision |
| Solo effort | A is the lowest known effort `ASSUMPTION` |
| Rationale | Nothing in the foundation or the first slice depends on it. It must be decided before the pilot is prepared, together with D-11 and D-13. |

## ADR-023: Continuous archiving with a trusted recovery point

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | At most 5 minutes of loss are allowed (D-22). A restore must not bring back ended access. |
| Alternatives | Daily export with an own security journal (earlier proposal); disk snapshots; synchronous outside copy |
| Advantages | Little loss; no self-made journal; a complete archive contains all revocations |
| Disadvantages | More storage; fixed procedure; a delayed archive can fill the disk |
| Security | Database alone gives no warning for a gap or an old recovery point, so the position is stored outside, and the service stays closed in case of doubt. Private key is offline. |
| Operating cost | Medium: outside storage |
| Solo effort | Medium to high |
| Rationale | D-06. A daily export loses up to 24 hours, and with forced row rules it can be empty without an error (AR-03). The complete procedure was **not** tested. |

## ADR-024: API described in one OpenAPI file, version in the path

| Field | Content |
|---|---|
| Status | `APPROVED` for M1 part 8 (D-134, 2026-12-25): file `api/openapi.yaml` without `/health`, contract test with a test-only library. Earlier: `DEFERRED` (D-89, 2026-12-24): judged again before M1 part 8. M1 parts 1 to 5 have only `/health` (AT-099) and no OpenAPI file. Earlier: `PROPOSED` |
| Context | Console, tests, and server must agree. |
| Alternatives | Code first; GraphQL; versions in headers |
| Advantages | Generated types for console and agent; contract tests for the server; good for review |
| Disadvantages | File must be kept up to date |
| Security | One source for allowed fields. Generated code does not check permissions; these checks are written by hand. |
| Operating cost | None |
| Solo effort | Low |
| Rationale | Server and agent use different languages, so this file is the only common source. The generators were not tested with our file; the trial comes before their first use (console: M2, agent: M3). |

## ADR-025: Structured logs, local measurements, outside availability check

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | One person watches the system. |
| Alternatives | Complete monitoring platform; paid service |
| Advantages | Little operation |
| Disadvantages | Limited history and evaluation |
| Security | Measurements and technical addresses of Spring Boot are not public |
| Operating cost | Very low |
| Solo effort | Low |
| Rationale | Can be connected to a monitoring platform later without changes. M1 needs only logs and `/health`; the outside check and its target depend on D-29. |
| Proposal from D-60/6, D-65, and D-68 | Overload and storage are recorded once per hour, apart from the request lines, so that a flood does not remove them. These records are **not** audit evidence and contain no account, no typed text, and no hash. Refusals that cannot be stored in the audit log are counted here. The server log has a maximum size, and a warning comes before each limit. Sizes and retention are `OPEN` (D-68, K-10, K-11). |
| Proposal from D-70 and D-76 | The hourly records are kept in an own table with an own bounded quota (value `OPEN`), apart from audit log and server log, for 90 days; the oldest is removed first; they never use the reserve of the audit log and contain no secret; a full or failed telemetry store never blocks a security action or starts the storage state (D-70). Refused requests (503) are counted in memory and written once per hour; they never create one row per request and use no other store (D-76). Sizes: after the measurement in M1. |
| History | Before D-60, this record had no size limits and no separate operational records. |

## ADR-026: One repository with CI on GitHub

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-87, 2026-12-24), not final. Conditions: one repository; local build and test commands; CI from M2 (D-45); no CI workflow in M1. Review at M2 and with the permission to push. Earlier: `PROPOSED` |
| Context | The repository already is on GitHub. |
| Alternatives | Several repositories; own CI server |
| Advantages | Common changes in one step |
| Disadvantages | CI depends on one provider |
| Security | CI has no signing keys and no server access |
| Operating cost | Low; free quota `ASSUMPTION` |
| Solo effort | Low |
| Rationale | Protocol, server, and agent change together. Until M2, one local command runs all tests and scans. CI on GitHub starts with M2, after separate permission to push (D-45). |

## ADR-027: macOS agent after the pilot

| Field | Content |
|---|---|
| Status | `DEFERRED` |
| Context | macOS is an approved initial target (AD-04) but needs Apple hardware, membership, and Apple's management channel. |
| Alternatives | macOS together with Linux; macOS dropped |
| Advantages | Focus on the first pilot |
| Disadvantages | Later evidence for macOS |
| Security | None now |
| Operating cost | Later: hardware and membership |
| Solo effort | High |
| Rationale | The Phase 03 brief sets this order; the Product Owner has not confirmed it separately (D-09). The system adapter and Go keep the way open. |
