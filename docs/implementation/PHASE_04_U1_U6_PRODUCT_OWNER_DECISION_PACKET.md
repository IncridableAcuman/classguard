# ClassGuard — U-1 to U-6: Decision Packet for the Product Owner

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Status** | **`READY FOR PRODUCT OWNER DECISION`** (M1 parts 1 and 2 stay `PARTIALLY READY`) |
| Source | `PHASE_04_M1_FINAL_DECISIONS_AND_BACKUP_GATE.md` §2 (U-1 to U-6); D-34, D-104 |
| Nature | Analysis only. No code, test, dependency, graph change, backup, or secret. **No ADR, SRS, register entry, or graph was changed.** One changelog entry (CH-621). |
| Fixed rules (not reopened) | D-104: only approved direct dependencies; no use of an API through a transitive dependency; no access to inner packages; every permitted link checked by an architecture test |

## 1. Executive summary

| U | Recommendation | Needed before |
|---|---|---|
| U-1 identity → audit | **Variant A:** direct dependency on the audit API, synchronous, in the same transaction | M1 part 8 (sign-in); decide with U-3 now if possible |
| U-2 modules → platform | **Variant 2:** platform has a public contract package; each module that uses or implements it has its own approved arrow to it | M1 part 1 (module check) |
| U-3 role of platform | **Variant B:** limited module of technical basis and contracts, no business rules | **M1 part 1** |
| U-4 enrollment, policy → audit | `DEFERRED UNTIL BEFORE RELEVANT IMPLEMENTATION` (enrollment: before M3; policy: before its own milestone) | Not M1 |
| U-5 tasks and releases | Not modules now; D-34 unchanged; decide with the first task type or the first agent update | Not M1 |
| U-6 API and inner part | **Variant C with the package layout of A:** one Gradle project; per module an `api` package and an `internal` package; ArchUnit rules | **M1 part 1** |

**New findings (recorded, not corrected):**

| No. | Finding | Conflicts with |
|---|---|---|
| N-1 | `PHASE_04_IMPLEMENTATION_READINESS.md` §2 repeats "Use of a lower module through a higher one is also permitted" with the status `APPROVED` (D-34) | D-104 (transitive use forbidden). `BACKEND_ARCHITECTURE.md` §2 was already marked (CH-620); the readiness plan was not. |
| N-2 | `PHASE_04_IMPLEMENTATION_READINESS.md` §1, part 2: "secrets only from files or environment" | D-105 (never an environment variable) |
| N-3 | The component names of `BACKEND_ARCHITECTURE.md` §4 (B-IAM, B-ORG, B-MON, …) are not the module names of D-34. The readiness plan §2 maps them, for example B-MON and B-INV to device. | No conflict; the mapping must be used by the architecture test (U-6) |

For the plan to follow D-104 and D-105, N-1 and N-2 need a correction. The Product Owner decides whether it is made.

## 2. U-1 — identity → audit

**Facts**

- The graph has identity → organization → audit, but no identity → audit (`BACKEND_ARCHITECTURE.md` §2). Under D-104, identity may not use audit through organization.
- These events need a record (FR-IAM-001/3, SRS §7.4):
  - sign-in success and failure;
  - sign-out;
  - known-browser ends;
  - waiting-time starts.
- The readiness plan §2 says of audit: "Other modules may only add records". That rule assumes the other modules call audit.
- A change and its audit record are one transaction; a refusal is recorded in its own transaction afterwards (`BACKEND_ARCHITECTURE.md` §3 step 5).
- The password step answers only after its records are stored. If they cannot be stored, a correct and a wrong password get the same 503 (D-77, FR-IAM-001/8).
- In the storage state, sign-in gets 503 before any check, with no new record (D-66). Sign-out still works in that state (FR-IAM-004/5).
- D-60 limits single failure records; above the limits they are summarized.
- K-22 (one remaining gap of D-77) and K-23 stay as recorded.
- D-75: the first proposal is `REVISE`; version 2 aligns with D-66.

**Assumptions:** audit is lower than identity and does not need identity. This holds for the present graph.

**Variants**

| | A: identity → audit API | B: identity defines a port, audit implements it | C: an orchestration layer writes the record |
|---|---|---|---|
| Direction | identity → audit (downward; same as organization → audit) | audit → identity (audit depends on the port of identity) | layer → identity, layer → audit |
| Module bounds | Clear; audit has one API for all modules | Inverts the graph: audit must know every module that has records; it becomes a hub | New layer that is not in D-34; business order moves out of identity |
| Transaction | Same transaction, as for organization | Possible in the same transaction | Possible only if the layer owns the transaction. If done by events after the commit, sign-in succeeds without a record. |
| Audit write fails | Exception, rollback, the same 503 for every password result (D-77) | Same as A, if the port is synchronous | With events: **breaks D-77 and FR-IAM-001/3**. Synchronous: as A, but with more parts. |
| D-60, D-66, D-75, D-77, K-21 | Fits: identity decides single record or count (D-60); storage check before the password (D-66); same 503 (D-77) | Fits, if synchronous | Only the synchronous form fits |
| Testing | One ArchUnit rule; integration test with a failing audit write | Rules in both directions; more test doubles | Extra layer to test |
| Complexity | Lowest | Medium | Highest |

**Recommendation: A**, synchronous and in the same transaction. It keeps every 503 rule. Variant C with events is **not** recommended, because a failed record could leave a successful sign-in.

| If accepted | If rejected |
|---|---|
| New approved arrow identity → audit; an ArchUnit rule; the same pattern later for enrollment and policy (U-4) | B: audit gains a port per module and the graph inverts. C: D-34 needs a new layer. Without any link, part 8 cannot write sign-in records. |

**Question U-1:** Is the direct dependency identity → audit (API only, synchronous, same transaction) approved?

## 3. U-2 — modules → platform

**Facts**

Platform defines these interfaces (`BACKEND_ARCHITECTURE.md` §2):

| Interface | Implemented by |
|---|---|
| Jobs, totals | "all modules" |
| Record a refusal or a foreign-access attempt | audit |
| Server commands: first operator, restore checks | identity "and others" |
| Organization and permission of the present request | identity, device |

Only audit → platform is drawn. Platform is also configuration, database access, health, and jobs (readiness plan §2). Every module needs at least configuration and database access.

**Java side**

- The plan is one Gradle build, with no JPMS (`module-info.java`) named anywhere. A "dependency" is therefore an `import` of a type, checked by ArchUnit, not by the compiler.
- **Compile time:** identity implements `platform.api.RequestContextProvider`, so identity imports platform. That is identity → platform.
- **Run time:** platform receives the implementation through Spring injection, as an interface or a list of interfaces. Platform never imports identity, so there is no platform → identity link and no cycle.

**Variants**

| Variant | Graph (text) |
|---|---|
| 1: platform as an implicit base, allowed for everybody without arrows | `* → platform` (one rule, no arrows) |
| 2: explicit arrows to a public contract part of platform | `identity → platform.api`, `organization → platform.api`, `device → platform.api`, `audit → platform.api`, later `enrollment → platform.api`, `policy → platform.api`; nobody → `platform.internal` |
| 3: per interface a separate approval | `identity → platform.api` (request context, commands), `device → platform.api` (request context, jobs), … one row per interface |

These rows are examples for the decision. **They are not approved.**

| | 1 | 2 | 3 |
|---|---|---|---|
| Fit with D-104 rule 4 (explicit links) | Weak: implicit | Good | Good |
| Effort | Lowest | Low (one row per module) | High (one row per interface) |
| Risk that platform becomes "a place for everything" | High | Low, if U-3 B | Low |

**Recommendation: Variant 2**, together with U-3 B.

| If accepted | If rejected |
|---|---|
| Up to six new approved arrows to `platform.api`, each with an ArchUnit rule; the interfaces of §2 become legal | Variant 1: D-104 rule 4 is weakened. Variant 3: many small decisions. No variant: the module check of part 1 fails as soon as a module reads its configuration. |

**Question U-2:** Is "every module may use `platform.api`, never `platform.internal`" approved as one arrow per module (Variant 2)?

## 4. U-3 — role of platform

**Facts**

- The readiness plan §2 judged platform "too broad", and limited it to: "Only technical basis: configuration, database access, health, jobs. No business rules".
- Components: B-STORE, B-JOBS, B-OPS, B-CLI, B-HTTP (basis).

| | A: common base for everybody | B: limited module (technical basis and contracts) | C: composition root and start only |
|---|---|---|---|
| Coupling | High; anything can land there | Medium; only technical contracts | Lowest, in theory |
| Cycle risk | High (business code in platform calls modules) | Low (platform calls modules only through injected interfaces) | Low |
| Independence | Weak | Good | Good, but each module would need its own configuration and database code |
| Testing | Hard to keep small | Rules: platform imports no business module; nothing imports `platform.internal` | Simple |
| Next modules | Easy, but they grow platform | Easy: one new arrow to `platform.api` | Every module repeats the basis |
| Modular monolith | Erodes it | Fits ADR-001 and the readiness plan §2 | Contradicts the plan: configuration, database access, and jobs are platform (part 2 and part 3 build them there) |

**Recommendation: B.** Platform contains technical basis and contracts, never a business rule, and imports no business module. Composition, meaning the Spring start class, may stay in the root package and is not counted as a module.

| If accepted | If rejected |
|---|---|
| U-2 Variant 2 follows; ArchUnit rules "platform imports no business module" and "no business rule in platform" (the second only by review) | A: D-104 loses force. C: parts 2 and 3 have no home for configuration and database access. |

**Question U-3:** Is platform the limited module of Variant B (technical basis and contracts, no business rules, no import of business modules)?

## 5. U-4 — enrollment and policy → audit

**Facts**

- Enrollment events:
  - token creation;
  - enrollment of a device (one transaction with the audit record, `COMMUNICATION_ARCHITECTURE.md`).
- Policy events: publish, assign, restore (SRS).
- Enrollment is in the slice (step 3), in M3 of the proposed small steps (readiness plan §6). Policy is needed only after the Windows port (readiness plan §2).
- **Not in M1:** devices, agent, policies.

**Assessment:** neither link is used in M1 parts 1 to 10. If U-1 A is approved, the same pattern applies; only the approval is missing.

**Recommendation:** `DEFERRED UNTIL BEFORE RELEVANT IMPLEMENTATION`: enrollment → audit before M3, policy → audit before the policy milestone.

| If accepted | If rejected (decide now) |
|---|---|
| The module check of part 1 forbids both links until approved; no effect on parts 1 and 2 | Two more arrows now; no effect on M1 either |

**Question U-4:** Are enrollment → audit and policy → audit deferred until before their implementation?

## 6. U-5 — tasks and releases

**Facts**

- D-34 approved seven modules: identity, organization, audit, platform, device, enrollment, policy.
- The readiness plan §2: "Missing in the suggestion: tasks and agent releases (B-TASK, B-RELEASE). Tasks are added with the first task type, releases when updates are built."
- ADR-001: "tasks and releases are added when they are built".
- The graph draws "tasks and releases (later) → device", and two device interfaces name "tasks" as an implementer.
- M1 excludes releases and devices.

**Assumptions:**

- The first task type (inventory, update, or retirement) is not in the first slice; it only reads facts.
- The interface "a device ends: cancel tasks" has only policy and tasks as implementers. In the slice (step 7, revocation), it may have no implementer yet.

**Answers**

| Question | Answer |
|---|---|
| Separate modules? | Two components (B-TASK, B-RELEASE); whether one or two modules is open |
| Milestone | After the slice; not M1 to M3 |
| Part of an existing module? | Possible (tasks under device), but B-TASK stores several task kinds for several modules; a decision is better made with the first task type |
| Too complex now? | Yes; no M1 part needs them |

**Recommendation:** keep D-34 unchanged. The graph node "tasks and releases (later)" is not part of the M1 module check. Defer until the first task type or the first agent update.

| If accepted | If rejected |
|---|---|
| Part 1 checks only the seven modules | A new module decision now, without a requirement in M1 |

**Question U-5:** Are tasks and releases deferred, with D-34 unchanged and the graph node outside the M1 check?

## 7. U-6 — module API and inner part

**Facts**

- The fixed dependencies are Spring Boot 4.2.1, Gradle wrapper 9.9.4, and ArchUnit 1.5.1 (readiness plan §3).
- One Gradle build is planned, with one package per module (`BACKEND_ARCHITECTURE.md` §9).
- No new dependency (for example Spring Modulith) may be added without approval.

| | A: `api` and `internal` packages | B: API as own Gradle subproject | C: one project, package bounds, ArchUnit |
|---|---|---|---|
| Gradle | Unchanged | 2 subprojects per module (14+); conflicts with "one Gradle build" (§9) | Unchanged |
| Java visibility | Public types in `api`; `internal` types public only where Spring needs it | Compiler enforces the bounds | Package-private where possible |
| Spring injection | Works; package-private beans are allowed | Works; more wiring | Works |
| ArchUnit | Simple rules on package names | Partly unnecessary | Required for everything |
| Cycles | `slices().should().beFreeOfCycles()` | Gradle refuses cycles | As A |
| Later split | Good | Best | Good |

**Recommendation: C, with the package layout of A.** It is the simplest form that is still enforced; it needs no new dependency and keeps one build.

**Example of the naming convention.** The base package is not decided yet; `<base>` is a placeholder.

```text
<base>.platform.api        public contracts (configuration, jobs, request context, ...)
<base>.platform.internal   implementation
<base>.identity.api        what other approved modules may call
<base>.identity.internal   everything else: services, repositories, web
<base>.organization.api / .internal
<base>.audit.api / .internal
<base>.Application         start class; not a module
```

**Example rules.** This is an illustration in this document only; no code was written.

```java
// 1. Nobody outside a module touches its internal part (D-104 rule 5)
noClasses().that().resideOutsideOfPackage("<base>.identity..")
    .should().dependOnClassesThat().resideInAPackage("<base>.identity.internal..");
// 2. Only approved direct links (D-104 rules 1-4), one rule per module
classes().that().resideInAPackage("<base>.identity..")
    .should().onlyDependOnClassesThat().resideInAnyPackage(
        "<base>.identity..", "<base>.organization.api..", /* approved list */
        "java..", "org.springframework..");
// 3. No cycles between modules
slices().matching("<base>.(*)..").should().beFreeOfCycles();
// 4. Platform imports no business module (U-3 B)
noClasses().that().resideInAPackage("<base>.platform..")
    .should().dependOnClassesThat().resideInAnyPackage("<base>.identity..", /* ... */);
```

**Open choices in U-6:**

- the name of `<base>`;
- whether table entities may appear in an `api` package (proposal: no, the API exchanges plain values);
- which outside libraries each module may use (proposal: a common list).

| If accepted | If rejected |
|---|---|
| Part 1 can write the module check (AT-086, module part) | B: the build plan of §9 changes. Without a decision, part 1 has no testable definition of "inner". |

**Question U-6:** Is Variant C with `api` and `internal` packages approved, and what is the base package name?

## 8. Part 2: acceptance test gap

**Requirements covered by part 2:**

- the criterion of part 2: "a missing or wrong value prevents the start and names the key, never the value";
- NFR-SEC-003 (secrets outside the source and replaceable without a new version);
- D-105 (secret files);
- D-106 (administrator file; it matters from part 3 only).

**Existing tests:**

| Test | Usable for part 2? |
|---|---|
| AT-081 (NFR-SEC-002, NFR-SEC-003: stored passwords, secret scan, replacing each secret) | Only partly; its password part needs parts 7 and 8. **Not reused and not changed.** |
| AT-086 | Not for configuration |

**Missing tests.** These are proposed, not written, and no ID is taken. The next free range is **AT-194 to AT-199**, because the highest existing ID is AT-193.

| Proposed | Checks | Source |
|---|---|---|
| AT-194 | A missing required value: the start is refused, and the message names the key | Part 2 criterion |
| AT-195 | A wrong value (form or range): refused; the key is named, the value is not | Part 2 criterion |
| AT-196 | A secret is read from its file; a missing or unreadable file: refused, no value shown | D-105 |
| AT-197 | A secret offered as an environment variable or a command argument is not accepted | D-105 |
| AT-198 | After each refused start: no secret value in the log, the error output, or the process arguments | D-105 |
| AT-199 | Replacing a secret file takes effect after a restart, without a new build | NFR-SEC-003 |

**Dependence on part 1:** all six need the program, its start, and the test setup of part 1. They can be written only after part 1 works.

**Open question:** should the server refuse to start if a secret file is wider than 600, or its directory wider than 700? D-105 sets the modes, but not the reaction.

**Question P2:** Are AT-194 to AT-199 (or a subset) accepted as the tests of part 2, and does the server refuse wider file modes?

## 9. D-103 backup

Unchanged; not audited again:

- GPG 2.4.4 is present. AES256 is listed, but not tried with a real archive.
- No external disk or independent storage is connected; there is only the internal NVMe disk.
- The proposal streams `tar` into GPG, so no plaintext archive is written to disk.
- Only the Product Owner types the passphrase into the GnuPG prompt.
- Creating the backup needs a separate explicit permission.

**The backup is not ready.** A copy on the internal disk is **not** an independent backup.

## 10. Real blockers

| Blocker | Part 1 | Part 2 |
|---|---|---|
| U-3 (role of platform) | Yes | Yes (configuration lives in platform) |
| U-6 (API and inner part, base package) | Yes | Yes |
| U-2 (arrows to `platform.api`) | Yes | Yes |
| U-1 | No (needed before part 8) | No |
| U-4, U-5 | No | No |
| N-1, N-2 (plan contradicts D-104, D-105) | N-1 | N-2 |
| Part 2 tests (§8) | — | Yes |
| D-103 backup: destination, permission, archive | Yes | Yes |
| Authorization to build | Yes | Yes |

## 11. Questions for the Product Owner

1. **U-3:** Is platform the limited module of Variant B?
2. **U-2:** Does every module get one approved arrow to `platform.api` (never `platform.internal`)?
3. **U-6:** Is Variant C with `api` and `internal` packages approved? What is the base package name?
4. **U-1:** Is identity → audit approved (API only, synchronous, same transaction)? It is needed before part 8 and can be decided now.
5. **U-4:** Are enrollment → audit and policy → audit deferred until before their implementation?
6. **U-5:** Are tasks and releases deferred, with D-34 unchanged?
7. **P2:** Are AT-194 to AT-199 accepted, and does the server refuse wider file modes?
8. **N-1, N-2:** May the readiness plan be corrected to follow D-104 and D-105?
9. **D-103:** What is the destination on an independent medium, and is there permission to create the archive?

## 12. Git

| | Start | End |
|---|---|---|
| Branch, HEAD | `main`, `e7ce375` | `main`, `e7ce375` |
| `git status` entries | 28 | 28 |
| Staged | None | None |
| Outside `docs/` | None | None |
| Commit, push | — | None |
