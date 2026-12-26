# ClassGuard — Backend Architecture

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

## 1. Form

One Java 21 program with Spring Boot, internal modules, and one database (D-03). Each module is one Java package with a small public interface; everything else in it is not visible outside. Each module owns its tables. Other modules never read them directly.

| Topic | Use of Spring Boot | Limit |
|---|---|---|
| Web | Spring MVC on the built-in Tomcat | Agent and console have separate security rules; no proxy may end TLS (ADR-009) |
| Access | Spring Security | Every route needs a declared permission; the default is "refuse" |
| Database | Spring transactions and written SQL | No object-relational mapper (ADR-006) |
| Migration | Liquibase | **Switched off in the running server**; own step with own account |
| Jobs | Spring scheduling | Lock in the database (ADR-013) |
| Health | Own `/health` with "ok" or "failed" | Further technical addresses of Spring Boot are off or only local |
| Settings | Checked at the start | A wrong value prevents the start and names the key, never the value |

Target versions are in `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` §3. They become final only after the foundation build and the integration tests (D-32).

## 2. Module boundaries

Seven modules (D-34). Arrows show permitted use.

```mermaid
flowchart TD
    enrollment --> device
    enrollment --> identity
    policy --> device
    release["tasks and releases (later)"] --> device
    device --> organization
    identity --> organization
    organization --> audit
    device --> audit
    identity --> audit
    policy --> audit
    policy --> platform
    enrollment --> audit
    enrollment --> platform
    identity --> platform
    organization --> platform
    audit --> platform
```

**Rules (D-104, D-107 to D-112):**

- Only the arrows drawn are permitted, as direct dependencies. Using the API of a module through a transitive dependency is forbidden.
- No module reaches the `internal` package of another; an arrow always points to the `api` package (`platform` means `platform.api`).
- Platform holds only technical basis and common technical contracts, and imports no business module (D-109).
- Every arrow, and every forbidden link, is checked by ArchUnit (NFR-MAINT-003).
- An arrow in the other direction is an error.
- device, enrollment, policy → `platform.api` are added when these modules are built (D-108). enrollment → audit is approved by D-155 for token management (direct, same transaction) and built with enrollment → `platform.api` (M4-0); enrollment → device and → identity stay unused until redemption, which D-110 still blocks. policy → audit is approved by D-150 (direct, same transaction); policy → `platform.api` and policy → device (`device.api.GroupReach`: groups and their reach) are built. The node "tasks and releases (later)" is outside M1 and outside D-34 (D-111).

**When a lower module needs a higher one,** the lower module defines an interface, and the higher one implements it. This runs in the same transaction and avoids a circular dependency. Uses:

| Interface defined by | Purpose | Implemented by |
|---|---|---|
| device | A device ends: cancel tasks, end assignments | policy, tasks |
| device | Content of the heartbeat answer: tasks, "policy changed" | policy, tasks |
| platform | Jobs, totals for the operations view | all modules |
| platform | Record a refusal or a foreign-access attempt | audit |
| platform | Server commands: first operator, restore checks. Recovery of an operator is `DEFERRED` (D-57). | identity and others |
| organization | Is the address active? Create the user of an accepted invitation | identity |
| device | Policies of these groups (`GroupPolicies`: group answer, `affectedPolicies`, ending assignments when an assigned group is deleted with confirmation; SRS §6.3, FR-DEV-007) | policy |
| platform | Organization and permission of the present request | identity, device |

## 3. Request path

1. **B-HTTP** ends TLS, sets a request identity, checks size and limits, and decodes the message strictly. The server refuses unknown fields; the agent ignores them in the frame of an answer (FR-AGENT-006/5).
2. **Identity:** console routes read the session; agent routes read the device key from the TLS connection. **Each route checks the kind of sign-in itself** and does not rely on the address that was called.
3. **Permission:** each route has one declared permission or an explicit "none." A test reads all routes from Spring and fails if a declaration is missing (FR-IAM-007/2).
4. **Transaction:** B-STORE opens a transaction limited to one organization or to the platform. The seven permitted ways and the creation of an organization are in `DATABASE_ARCHITECTURE.md` §3.
5. **Module** performs the change and writes the audit record in the same transaction. **A refusal is recorded in its own transaction,** because the refused change is rolled back. It starts only **after** the refused transaction has ended. Inside it, the request could wait for its own lock on the audit chain (shown in a trial). This includes refusals before a module is reached (AR-16).
6. **Answer** uses the common error format of SRS §6.1.

## 4. Important rules by module

| Module | Rules |
|---|---|
| B-IAM | Finds the organization by its sign-in name, then the account in it. Sign-in name and address are first brought into the canonical form of SRS §6.1, by one common function. Every refused password step gets the same 401 (D-36); the answer of the second-factor step is `OPEN`. **Order (D-52): (1)** Is the server overloaded? Then everybody gets 503, and nothing else is checked. The state begins when a sign-in has waited its full time or the queue is full (D-58). It ends as soon as a place is free and no sign-in is waiting. **(2)** Is a limit reached and no valid known browser presented? Then 401 without a calculation, delayed as described in `SECURITY_ARCHITECTURE.md` §2; if the server becomes overloaded during the delay, 503. **(3)** Wait for a free place, **before** the account is searched; if none becomes free in time, 503. **(4)** When a place is free, check the limits again. Attempts of the same account, address, or known browser that are being calculated count as failures until they finish. If a limit is reached, answer as in (2); otherwise check account and password with equal work. A blocked attempt is only counted (FR-AUD-004). The storage state (D-66) is checked together with step (1) and gives the same 503. Failures are counted per account with address, per address, and per account (FR-IAM-003); a known browser has its own count and ends at the events in `SECURITY_ARCHITECTURE.md` §2.1; the last-owner rule locks the organization row before it counts owners |
| B-ORG | Creates organization, owner invitation, and both audit records in one transaction (D-47). The function works without a route, so that AT-013 can run in M1 (D-49). In M1, suspension is checked only at sign-in; its effect on open sessions is `OPEN` (RA-08). The present plan depends on this answer: suspension is checked for sign-in, every session request, and every device request |
| B-ENROLL | The key in the message must be the key of the TLS connection. Token use, device creation, and credential are one transaction. Same token and same key within 24 hours of the use return the same device while it is pending or active and its credential has not ended; a revoked device or an ended credential is refused (PA-11, approved 2026-12-26). A suspended organization is refused (D-162). A repeat has no own audit record (D-163). |
| B-DEVICE | State changes only through one function with the five permitted changes |
| B-MON | Keeps the latest heartbeat and the last 50 start identifiers for at most 7 days; finds copies (`COMMUNICATION_ARCHITECTURE.md` §5) |
| B-POLICY | Compares the checksum that the device returns with the checksum of its present effective policy (FR-POL-003). A suspected copy gets no new policy. Calculates the effective policy per device: stricter value wins, with its source. Versions cannot be changed. |
| B-TASK | Stores inventory, update, and retirement tasks. Policies are not tasks. |
| B-RELEASE | Checks the signed description again on the server; selects stage devices by a stable calculated order; stops at the first failure in stages below 40 devices, otherwise at 5%. A return because the server was not reachable counts if the earlier version connects again, unless the server recorded an interruption in this time (FR-AGENT-009); writes a record in each affected organization |

## 5. Background work

Jobs run inside the server process. A table stores the next start, last result, and a lock, so a second process cannot run the same job (ADR-013).

| Job | Interval |
|---|---|
| Change online devices to offline | 10 seconds |
| End expired tasks; stop failed releases | 1 minute |
| Finish retirements after 30 days; end expired credentials and links | 1 hour |
| Save the last audit values outside the server | 1 hour |
| Retention (own program and account); audit chain check against all outside values | Daily |

**After an outage of the server or database of more than 60 seconds,** no device is judged as offline for at most 8 minutes. Devices without a new heartbeat are shown as "being checked." Further restarts within 30 minutes do not extend this time (FR-MON-002/4).

Jobs run **per organization** with the application account, so that the row rules also apply to them. The list of organizations comes from an early lookup (`DATABASE_ARCHITECTURE.md` §3).

## 6. API

- An OpenAPI file describes both APIs. It is the source for the types of console and agent and for the contract tests of the server (ADR-024). Generated code does **not** check permissions.
- The version is in the path. Within version 1, only additions are allowed. The agent API supports the current and the previous agent version completely. Every older agent with a valid credential can still send heartbeats, renew its credential, and update (NFR-MAINT-004).
- Lists use cursors, and changes use `revision` (SRS §6.1).

## 7. Caching

None at the start. The largest expected load is about 17 heartbeats per second for the design target of 1,000 devices. Only 100 simulated devices are tested before the pilot (D-27). Static console files use normal browser caching. API answers are marked as not storable.

## 8. Web console

- React and TypeScript, built into static files that are part of the server program (ADR-003).
- The console contains no security decision. It hides what the server would refuse.
- The device list asks for changes every 15 seconds while the page is visible (FR-ADM-001/3). **Open (PA-14):** whether such automatic requests count as activity of the user.
- Values from devices are inserted only as text. A strict content security policy forbids inline and foreign scripts.
- Texts are kept in language files; the first language is English (OQ-030 is open).

## 9. Code layout for Phase 04

| Directory | Content |
|---|---|
| `server` | Java program: one Gradle project without subprojects; one package for each module of §2, with `uz.classguard.<module>.api` and `uz.classguard.<module>.internal` (D-112), for example `uz.classguard.platform.api`, `uz.classguard.identity.internal`; start class in `uz.classguard` |
| `server` (separate start commands) | Retention, first operator, restore checks; each with its own system account. **Migration** is an own small program of the same build, not a start command of the server (D-94); the earlier text named it here |
| `database` | Liquibase files as written SQL |
| `agent` | Go: agent, launcher, simulator, signing tool |
| `api` | OpenAPI file, the only common source of the protocol |
| `web` | Console |

These directories are a plan. They have not been created. Server and agent share **no** program library.
