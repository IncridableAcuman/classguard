# ClassGuard --- Agent Development Guide

> **Purpose:** This file is the persistent module map and
> development-direction reference for AI coding agents working on
> ClassGuard. Read it before planning or implementing any feature. Keep
> it updated when the Product Owner explicitly changes scope or
> decisions.

## 1. Product identity

ClassGuard is intended to become a **Universal Endpoint Management
(UEM)** platform for organizations of different sizes and types,
including SMB, enterprise, education, and public-sector organizations.

It is **not only a classroom-management product**.

### Long-term device scope

-   Desktop computers
-   Laptops
-   Servers
-   Mobile devices (Android/iOS)
-   Architecture extensible to IoT devices

### Initial implementation scope

-   Start with Linux endpoints.
-   Add Windows support before the pilot.
-   Add macOS after the pilot.
-   Server, Android/iOS, and IoT support belong to later phases unless
    the Product Owner changes this scope.

### Product and architecture direction

-   Begin with a modular monolith; do not introduce microservices
    without an explicit architectural decision.
-   Backend: Java 21 + Spring Boot.
-   Endpoint agent: Go.
-   Frontend: React + TypeScript, introduced in a later authorized
    phase.
-   Database: PostgreSQL.
-   Initial development team: one developer supported by AI coding
    agents.
-   The working product name "ClassGuard" is temporary.

## 2. Core development principles

1.  **Business logic first.** Prioritize working product capabilities
    over infrastructure polish or repeated documentation cycles.
2.  **Module by module.** Normally, one focused implementation prompt
    should deliver one coherent module or a clearly bounded module
    increment.
3.  **Inspect before changing.** Read the current repository, relevant
    ADRs, SRS, acceptance criteria, module APIs, and existing tests
    before editing.
4.  **Preserve existing work.** Do not overwrite concurrent changes or
    refactor unrelated code.
5.  **No invented product decisions.** Treat unresolved decisions as
    OPEN/PROPOSED. Ask the Product Owner when a decision materially
    affects behavior, security, data ownership, or scope.
6.  **Contract-first module boundaries.** Other modules may depend only
    on an approved module's `.api` package, never its `.internal`
    implementation.
7.  **Security is product functionality.** Tenant isolation,
    authorization, credential protection, auditability, and least
    privilege must be implemented when relevant---not postponed as
    deployment hardening.
8.  **Tests must be real.** Never report PASS unless the relevant test
    actually ran and passed. Clearly distinguish written tests from
    executed tests.
9.  **Avoid unnecessary infrastructure churn.** Do not start/restart
    Docker or PostgreSQL for every small code change. Use unit and
    DB-less tests during development, then group database integration
    checks into planned verification runs.
10. **Keep documentation proportional.** Update existing
    SRS/ADR/decision records when needed; do not create repetitive,
    oversized documents for routine implementation.

## 3. Core product module map --- 18 modules

This is the product capability map, not a command to implement all
modules immediately. The actual implementation order must respect
current architecture, dependencies, approved scope, and phase gates.

### A. Core Platform

  -----------------------------------------------------------------------
  \#                      Module                  Main responsibility
  ----------------------- ----------------------- -----------------------
  1                       Identity &              Sign-in, sign-out,
                          Authentication          password lifecycle,
                                                  sessions, account
                                                  authentication

  2                       Organization Management Organizations, tenant
                                                  lifecycle,
                                                  organization-level
                                                  settings

  3                       User Management         Create, update,
                                                  deactivate, and manage
                                                  organization users

  4                       RBAC & Authorization    Roles, permissions,
                                                  authorization checks,
                                                  scope enforcement

  5                       Audit & Activity Log    Record and query
                                                  security-sensitive and
                                                  business-critical
                                                  actions
  -----------------------------------------------------------------------

### B. Device Management

  -----------------------------------------------------------------------
  \#                      Module                  Main responsibility
  ----------------------- ----------------------- -----------------------
  6                       Device Enrollment       Securely register and
                                                  bind endpoints to an
                                                  organization

  7                       Device Inventory        Hardware, operating
                                                  system, software, and
                                                  device facts

  8                       Device Lifecycle        Device state
                                                  transitions, revoke,
                                                  retire, disable,
                                                  recovery rules

  9                       Agent Communication     Authenticated and
                                                  secure communication
                                                  between Go agents and
                                                  backend

  10                      Device Monitoring       Online/offline state,
                                                  last contact, health,
                                                  and operational status
  -----------------------------------------------------------------------

### C. Configuration & Control

  -----------------------------------------------------------------------
  \#                      Module                  Main responsibility
  ----------------------- ----------------------- -----------------------
  11                      Policy Management       Define, assign,
                                                  version, and evaluate
                                                  device policies

  12                      Task & Command          Manage explicitly
                          Management              typed, allowlisted
                                                  device tasks and
                                                  command lifecycle

  13                      Compliance Management   Evaluate device posture
                                                  against organization
                                                  requirements

  14                      Configuration           Manage supported
                          Management              operating-system and
                                                  endpoint configuration
                                                  settings
  -----------------------------------------------------------------------

### D. Enterprise Management

  -----------------------------------------------------------------------
  \#                      Module                  Main responsibility
  ----------------------- ----------------------- -----------------------
  15                      Notification Management In-product and
                                                  operational
                                                  notifications

  16                      Reporting & Analytics   Operational reports,
                                                  summaries, and
                                                  analytics

  17                      Integration Management  Controlled integrations
                                                  with external systems
                                                  and services

  18                      Administration & System Platform-wide
                          Settings                administration and
                                                  centrally managed
                                                  settings
  -----------------------------------------------------------------------

## 4. Extended capability roadmap

These capabilities may become separate modules or bounded subdomains
after the core product is established. Do not silently add them to the
initial MVP.

-   Software Deployment
-   Patch Management
-   Remote Support
-   Vulnerability Management
-   Mobile Device Management (Android/iOS)
-   Server Management
-   License Management
-   Backup & Recovery
-   IoT Management

The Product Owner and architecture decisions determine whether each
capability becomes a standalone module, a subdomain, or an integration.

## 5. Suggested implementation sequence

This is a planning sequence, not permission to bypass current phase
gates.

  -----------------------------------------------------------------------
  Stage                               Capabilities
  ----------------------------------- -----------------------------------
  0                                   Complete and obtain acceptance for
                                      the currently active M1
                                      database/storage work

  1                                   Identity & Authentication,
                                      Organization Management, User
                                      Management, RBAC & Authorization,
                                      Audit

  2                                   Device Enrollment, Device
                                      Inventory, Device Lifecycle

  3                                   Agent Communication, Device
                                      Monitoring

  4                                   Policy Management, Task & Command
                                      Management, Configuration
                                      Management

  5                                   Compliance Management, Notification
                                      Management

  6                                   Reporting & Analytics,
                                      Administration & System Settings,
                                      Integration Management

  7+                                  Software Deployment, Patch
                                      Management, Remote Support,
                                      Vulnerability Management, Mobile,
                                      Server, IoT, and other approved
                                      capabilities
  -----------------------------------------------------------------------

**Important current gate:** M1 Part 3 PostgreSQL/storage integration
must be fully verified and explicitly accepted by the Product Owner
before proceeding to Part 4 and Part 5. Do not start later gated work
just because implementation appears nearly complete.

## 6. Authentication and account-provisioning product rule

ClassGuard must **not provide public self-registration**.

-   No public `register` endpoint or open sign-up flow.
-   A user account is created by an authorized administrator or
    responsible person.
-   The initial platform administrator must be provisioned through a
    secure, explicitly designed bootstrap process; never use a default
    `admin/admin` credential.
-   Organization administrators may manage users only inside their own
    organization and within their granted permissions.
-   Delegated managers may create or manage users only when explicitly
    granted the relevant permissions and scope.
-   Regular users cannot create accounts or elevate their own
    privileges.
-   Initial credentials or temporary passwords must be delivered
    securely.
-   Store passwords only as strong, salted password hashes; never store
    or log plaintext passwords.
-   Require a password change on first login when using temporary
    credentials.
-   Password reset must be an authorized, auditable process.
-   Apply account status checks, login throttling/lockout protections,
    secure session/token handling, and audit events.
-   Never trust a role, organization ID, or permission supplied by the
    client without server-side authorization.

This rule is a product requirement. Implementation details such as exact
token format, MFA, invitation flow, password policy, and session
duration must follow approved requirements/ADRs or be raised as explicit
decisions---not guessed.

## 7. Required definition of done for each module

A module is not complete merely because its classes or endpoints exist.
For each module, the agent must:

1.  **Review context**
    -   Inspect relevant SRS requirements, ADRs, decision register,
        acceptance tests, and existing implementation.
    -   Identify dependencies and allowed module API boundaries.
    -   List unresolved decisions that block safe implementation.
2.  **Define the module contract**
    -   State responsibility and explicit non-responsibilities.
    -   Define public API contracts and events, if any.
    -   Define data ownership and cross-module interactions.
    -   Avoid leaking internal entities or repositories across module
        boundaries.
3.  **Implement complete vertical functionality**
    -   Domain model and business rules.
    -   Persistence and migrations when authorized.
    -   Application/service logic.
    -   API endpoints and validation where required.
    -   Authentication and authorization checks.
    -   Tenant isolation and data-scope enforcement.
    -   Audit events for sensitive actions.
    -   Consistent error handling and API responses.
4.  **Test**
    -   Unit tests for domain/business rules.
    -   Integration tests for persistence and transaction behavior.
    -   Security tests for authorization, tenant isolation, and invalid
        inputs.
    -   Architecture tests for module boundaries and dependency rules.
    -   Regression tests for affected existing behavior.
    -   Run the relevant tests and report exact outcomes.
5.  **Verify and report**
    -   Run the appropriate build/check command.
    -   Report files/components changed, endpoints/contracts added,
        migrations, tests executed, and actual results.
    -   List known limitations and unverified behavior.
    -   Update only the necessary existing documentation and
        traceability records.
    -   Do not claim the module is accepted; Product Owner acceptance is
        separate.

## 8. Mandatory architecture and security constraints

-   Preserve the modular-monolith architecture unless an approved ADR
    changes it.
-   Use the established namespace `uz.classguard`.
-   Each business module uses `<module>.api` and `<module>.internal`
    boundaries according to the existing project structure.
-   Cross-module dependencies must use approved `.api` contracts only.
-   Platform is a technical foundation/common-contract layer; business
    modules must not depend on other business modules through Platform
    as a shortcut.
-   Enforce tenant isolation on every tenant-owned data access path.
    Never rely only on frontend filtering.
-   Enforce authorization on the server for every protected operation.
-   Apply least privilege to application and migration database roles.
-   Keep secrets out of source control, logs, command-line arguments,
    process metadata, and ordinary environment variables where the
    approved secret-file design applies.
-   Do not add arbitrary shell execution or unrestricted remote
    commands. Device tasks must be explicitly typed and allowlisted.
-   Agent identity, enrollment, communication, and update mechanisms
    must be designed against spoofing, replay, unauthorized enrollment,
    and tampering.
-   Sensitive operations must produce reliable audit records according
    to approved transaction and audit requirements.
-   Do not introduce Redis, message brokers, Kubernetes, microservices,
    or other infrastructure without an approved need and decision.

## 9. Repository and execution safety rules

AI coding agents must follow these rules:

-   Never run `git reset`, `git clean`, or `git stash`.
-   Never discard, overwrite, or silently revert existing or concurrent
    working-tree changes.
-   Do not commit or push unless the Product Owner explicitly asks.
-   Do not modify `.env` files or create/store real secrets in the
    repository.
-   Do not change branches or rewrite Git history without explicit
    permission.
-   Do not delete containers, volumes, images, or caches to resolve a
    local issue without explicit permission.
-   Do not restart Docker or begin another image pull when an existing
    pull is running unless explicitly authorized.
-   Do not run overlapping Gradle builds/tests that may interfere with
    each other.
-   Prefer focused tests during development; perform planned full
    integration verification as a grouped run.
-   If an operation could destroy data, affect another project, or alter
    shared local infrastructure, stop and request approval.

## 10. Current project checkpoint

Update this section after each significant milestone. The values below
describe the checkpoint at the time this guide was created and must be
re-verified against the repository before acting.

-   Checkpoint 2026-12-25 (later): M1 Part 3 **ACCEPTED** (D-125).
    M1 Part 4 (Liquibase migration program) **ACCEPTED (D-126)**;
    AT-193 PASS (D-127). M1 Part 5 (`/health`) ACCEPTED (D-128). M1 Part 6 (logging)
    ACCEPTED (D-129). Part 7 ACCEPTED (D-130). Active work: M1 Part 8 (sign-in)
    (`docs/implementation/PHASE_04_M1_PART_4_ACCEPTANCE_REPORT.md`).
-   Final `./gradlew --no-daemon cleanTest build`: 289 tests, 0 failures,
    0 skipped, on PostgreSQL `18.7` (pinned digest).
-   Commits on local `main`: `206270d` (Part 3 closure), `dd8446e`
    (README), `78594d6` (Part 4). **Push not possible yet**: no GitHub
    credentials on this machine (HTTPS remote, no `gh`, no SSH key).
-   Open: system user `classguard-migrate` not created yet (needs sudo:
    `database/scripts/install-migration-user.sh`).
-   Order: Part 5 (`/health`), then Parts 6, 7, 8 (D-33, D-124).
    Authentication is built in Part 8. Progress log:
    `docs/implementation/AUTONOMOUS_PROGRESS.md`.

## 11. How to use this file

At the start of a ClassGuard task, the AI agent should:

1.  Read this file.
2.  Inspect `git status` and the current branch without modifying them.
3.  Read the relevant current ADR/SRS/decision and acceptance-test
    documents.
4.  Verify the current checkpoint from actual repository state; this
    file may be stale.
5.  State the exact module/phase being worked on and its dependencies.
6.  Implement only the authorized scope.
7.  Report actual test results and unresolved decisions.

When this file conflicts with a newer explicit Product Owner decision or
an approved ADR, the newer approved decision takes precedence. Do not
silently rewrite this file to make an unresolved decision appear
approved.
