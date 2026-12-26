# ClassGuard — Database Architecture

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

## 1. Choice

One PostgreSQL 18 database holds all data. Target version: 18.7 (D-32, ADR-004). Agent packages are files; the database stores their checksums.

This document describes logic. Table definitions are written in Phase 04.

## 2. Areas

| Area | Entities (SRS §7.1) | Owner module | Limited to organization |
|---|---|---|---|
| Access | User, SecondFactor, Session, KnownBrowser, PasswordReset, RecoveryRequest | B-IAM | Yes |
| Operators | Operator account, second factor, sessions, known browsers, setup links | B-IAM | No; **own tables**, open only in the platform context (§3) |
| Organization | Organization, Invitation | B-ORG | Yes |
| Devices | Device, DeviceCredential, DeviceHeartbeat, DeviceEvent, DeviceGroup | B-DEVICE, B-MON | Yes |
| Enrollment | EnrollmentToken | B-ENROLL | Yes |
| Inventory | DeviceInventory (facts as one document, software as rows) | B-INV | Yes |
| Policies | Policy, PolicyVersion, PolicyAssignment, PolicyExecution | B-POLICY | Yes |
| Tasks | DeviceTask | B-TASK | Yes |
| Releases | AgentRelease | B-RELEASE | No |
| Audit | AuditEvent, chain state | B-AUDIT | Yes, plus one platform chain |
| Internal | Jobs, sign-in failures, schema version, restore generation, server interruptions | B-JOBS, B-IAM | No |

Role and Permission are fixed in the program and have no table.

```mermaid
erDiagram
    ORGANIZATION ||--o{ USER : has
    ORGANIZATION ||--o{ DEVICE : has
    ORGANIZATION ||--o{ DEVICE_GROUP : has
    ORGANIZATION ||--o{ POLICY : has
    ORGANIZATION ||--o{ AUDIT_EVENT : has
    ORGANIZATION ||--o{ ENROLLMENT_TOKEN : has
    USER ||--o{ SESSION : opens
    DEVICE ||--|{ DEVICE_CREDENTIAL : uses
    DEVICE ||--o| DEVICE_INVENTORY : reports
    DEVICE ||--o{ DEVICE_EVENT : has
    DEVICE ||--o{ DEVICE_TASK : receives
    DEVICE }o--o{ DEVICE_GROUP : member
    POLICY ||--o{ POLICY_VERSION : has
    POLICY ||--o{ POLICY_ASSIGNMENT : assigned
    DEVICE_GROUP ||--o{ POLICY_ASSIGNMENT : receives
    DEVICE ||--o{ POLICY_EXECUTION : reports
    POLICY_VERSION ||--o{ POLICY_EXECUTION : result
```

## 3. Tenant isolation

Three layers (ADR-005). **They protect against errors in the program. They do not protect against an attacker who controls the server process,** because this process may choose every organization (AR-23).

1. **Program:** data access needs one of two explicit contexts, *organization* or *platform*. A call without a context, or outside a transaction, is an error.
2. **Database rules:** row-level security is active and forced on every organization table. The organization is set **only inside a transaction**, never for the whole connection, because connections are reused. Without it, no row is visible. The rules treat a missing and an empty value alike: in a trial, a reused connection had an empty value, and a simple rule ended with an error.
3. **Relations:** foreign keys contain the organization as well, so a device cannot be put into a foreign group. This is needed because PostgreSQL's own reference checks do not follow row rules [1].

**The platform context** is for work without an organization: operator sign-in, the platform audit chain (also sign-ins with an unknown organization), releases, jobs, failure counts, and server interruptions. It opens only these tables, **never customer rows**.

**The only ways to open an organization context:**

1. a valid session,
2. the lookup at sign-in,
3. a valid invitation, reset, or recovery link,
4. an accepted device key,
5. a valid enrollment token,
6. a job or the retention run, for one organization after the other,
7. an operator route with `org.manage`, only for the organization that is named in the route.

**Creating an organization** uses way 7: the server generates the identity, opens the context of this new organization, and writes organization, owner invitation, state of the audit chain, and audit record. In the same transaction it changes to the platform context and writes the platform record (SRS §7.5). **Lock order for every transaction:** data rows first, then chains of organizations by ascending identity, the platform chain last.

**Rights for the tables of the foundation (M1).** R = read, A = add, C = change, D = delete. Everything not listed is refused. Nobody has `TRUNCATE`.

| Data | Context | Application | Retention | Operator command |
|---|---|---|---|---|
| Organization | Organization | R A C, but the sign-in name can only be added | R | — |
| User | Organization | R A C | R D | — |
| Session, known browser of a user | Organization | R A C D | R D | — |
| Invitation | Organization | R A C | R D | — |
| Audit records of an organization | Organization | R A | R A D | — |
| State of the organization's chain | Organization | R A C | R C | — |
| Failed sign-in | Platform | R A | R D | — |
| Operator account | Platform | R C | R | R A |
| Operator session, known browser of an operator | Platform | R A C D | R D | — |
| Operator setup link | Platform | R C | R D | R A |
| Platform audit records | Platform | R A | R A D | R A |
| Operational records (hourly telemetry, D-70) | Platform | R A | R D | — |
| Marks of summary windows (D-74) | Organization; platform for the platform log | R A C | R D | — |
| State of the platform chain | Platform | R C | R C | R C |
| Jobs | Platform | R C | R C | — |
| Structure version, test mark | Both | R | R | R |
| Enrollment token (0016, 0017) | Organization | R A C (state and cancellation only) | R (only organization, id, state and end columns) D | — |

The tables of the slice are added to this list when they are built. **Not in this table yet:** the operator command needs additional rights for an account that is not completed (D-64). They are a proposal in ADR-005. The audit tables are divided by month (§5.1); the rights hold for all their parts, and only the partition account below creates or removes a part.

| Database account | Used by | Rights |
|---|---|---|
| Migration | Liquibase step only, an own small program (D-94) | Owns schema `app` (name proposed) and its tables, **not** the audit tables, which the partition owner owns (D-72, §3.1); changes the structure; changes audit tables only after `SET ROLE` to the partition owner (NV-6: verified on 18.7 with Liquibase 5.0.5 on 2026-12-25, variant 1a; see the part 4 acceptance report). Earlier text: "Owns the tables; changes the structure" |
| Application | Running server, also its jobs | Read and write within the present context. Audit records: add and read. State of the audit chain: read and update. Structure version: read. No `TRUNCATE`; no structure. |
| Retention | Separate program, daily | Deletes expired data, one organization at a time, and in one more run the platform data (failed sign-ins, operator sessions, setup links, platform audit records); adds the audit record about it |
| Backup | Separate system service | Physical copy and log archive |
| Partition maintenance (`PROPOSED`, D-72) | Separate program, daily, and by command; never the running server; own system user | Only: call the two partition functions of §3.1. No right on any table. Needs a written exception in the list that AT-107 compares. |
| Partition owner (`PROPOSED`, D-72) | Nobody can sign in | Owns the audit tables and their parts and the two partition functions; nothing else |
| Function owner | Nobody can sign in | Owns the early lookups below; may bypass row rules; only the needed column rights, and the right to create in the separate schema of the lookups |
| Operator command | Server command for the first operator; recovery is `DEFERRED` (D-57) | Only: add an operator account and its setup link, platform audit |
| Restore check | Checks and reconciliation after a restore, while the service is closed | Read all data; apply ended access again; add audit records. Exact list before the pilot. |

The running server has only the application account. The other accounts **must** belong to other system users, so that the server process cannot use them. Only AT-121 can prove this. No account of the running server is a superuser or may bypass row rules [1].

### 3.1 Partition account (D-72)

`APPROVED WITH CONDITIONS`, not final; a design, **not tested**. D-80: may be built in M1 part 3 within these bounds; the points of §3.2 stay NOT VERIFIED until AT-193 has run. D-92: the two functions are built with the audit tables in part 7; part 3 builds only roles, the audit schema, and rights (§3.3). Basis: the PostgreSQL 18 documentation says that only the owner, the owner of the schema, or a superuser can drop a table, and that `ALTER TABLE` needs the owner; the rule that attaching needs the owner of the parent and of the new part is read from a summary of the page and is **NOT VERIFIED** (§3.2). A login account that owns the audit tables could change every audit record. Therefore the owner cannot sign in, and the login account gets only two narrow functions.

| Element | Rule |
|---|---|
| Partition owner | Role without sign-in. Owns the audit tables of organizations and of the platform, their parts, and the two functions. Not superuser; may not create roles or databases, bypass row rules, or replicate. The migration account may change the structure of these tables through this role; this is a written exception on the list of AT-107, like the function owner. |
| Partition account | Login account for the maintenance program only. Not superuser; no creation of roles or databases; may not bypass row rules or replicate; does not inherit rights of other roles; a low limit of connections. Rights: connect, use the schema of the two functions, run them. **No right on any table, also not read.** |
| Function 1 | Creates the missing parts from the present month up to the number of months set (at most 3 ahead). Names and ranges are calculated inside the function from the date; no name comes from the input. Fixed search path; every name with its schema. **Method:** create the new table, add a `CHECK` constraint equal to the bounds, enable and force row rules, then `ATTACH PARTITION`. The documentation says that `ATTACH PARTITION` needs only `SHARE UPDATE EXCLUSIVE` on the parent, while `CREATE TABLE ... PARTITION OF` needs `ACCESS EXCLUSIVE`, which would stop audit writes. Short lock waiting time; on timeout, retry. |
| Function 2 | Removes the part of one named month only if the month has ended more than the retention ago, the part is empty, and the record of the retention run exists. Otherwise it refuses and changes nothing. **Lock:** dropping a part needs `ACCESS EXCLUSIVE` on the parent (documentation). `DETACH ... CONCURRENTLY` cannot run in a transaction block, so not in a function (read from a summary, NOT VERIFIED). Therefore function 2 runs with a short lock waiting time at a quiet hour; a waiting audit write that times out is a storage failure and gives the same 503 (K-22). |
| Separation | Application, Liquibase, retention, backup, and operator command cannot run the two functions. The partition account cannot use any other function, table, or right. |
| Credential | Own secret, only in a file of the own system user of the program, never in the configuration of the server or of Liquibase; changed separately from the other accounts. |
| Errors | Every failure is an alert at once, is repeated in the next run (at least hourly after a failure), and is counted in the telemetry. If the next part is not ready at the safety deadline, the safe level S begins (FR-AUD-004/11); if the present part cannot accept a record, the storage state begins at once, at level Z while nothing can be stored (K-24). The functions never change a record. |
| Rights by default | Remove `EXECUTE` of both functions from `PUBLIC` (the documentation says that new functions are executable by `PUBLIC`), then give it only to the partition account. The schema of the functions and of the audit tables gets no `CREATE` for anybody else; its owner is the partition owner, because the owner of a schema can drop its tables. |
| Search path | Fixed in each function: `pg_catalog`, the own schema, `pg_temp` last, as the documentation recommends for `SECURITY DEFINER`. |
| Migration | Member of the partition owner with `INHERIT FALSE` and `SET TRUE` (options documented for `GRANT`): it does not use the rights automatically, but can switch to the role for a migration. The same power exists today, because migration owns the tables; an owner can also switch off forced row rules. The audit chain detects changes of records. |
| Never | The partition account is never a member of the partition owner: as owner it could change every audit record. |
| Tests in M1 | AT-180 (rights), AT-107 (list of accounts and rights), AT-176 (failure), AT-177 (lifecycle) |

### 3.2 PostgreSQL 18 facts and NOT VERIFIED points

Read on 2026-12-24 from the official documentation for version 18 (`postgresql.org/docs/18`: `sql-createtable`, `sql-altertable`, `sql-createfunction`, `ddl-partitioning`, `ddl-rowsecurity`, `ddl-schemas`, `sql-grant`, `sql-droptable`, `ddl-priv`). Version 18.7 itself was not checked; nothing was tried.

| Point | State |
|---|---|
| A table created with `CREATE TABLE` is owned by the user issuing the command | Documented |
| `CREATE TABLE ... PARTITION OF` takes `ACCESS EXCLUSIVE` on the parent | Documented |
| `ATTACH PARTITION` needs only `SHARE UPDATE EXCLUSIVE` on the parent and `ACCESS EXCLUSIVE` on the new part; a matching `CHECK` constraint avoids the scan | Documented |
| `DETACH PARTITION` without `CONCURRENTLY` and `DROP TABLE` of a part take `ACCESS EXCLUSIVE` on the parent | Documented |
| Only owner, schema owner, or superuser can drop a table | Documented |
| Without a default part, a row that fits no part gives an error | Documented |
| New functions are executable by `PUBLIC`; it must be revoked | Documented |
| `SECURITY DEFINER`: search path without schemas writable by others, `pg_temp` last | Documented |
| `GRANT role ... WITH INHERIT FALSE, SET TRUE` | Documented |
| Owners bypass row rules unless they are forced; superusers and `BYPASSRLS` always bypass | Documented |
| New databases since version 15 give `PUBLIC` no `CREATE` on schema `public` | Documented in other words ("in PostgreSQL 15 and later, the default configuration supports this") |
| Attaching needs ownership of the parent and of the new part | **NOT VERIFIED** (read from a summary, not the text) |
| `DETACH ... CONCURRENTLY` not in a transaction block | **NOT VERIFIED** (read from a summary) |
| A part created inside a `SECURITY DEFINER` function is owned by the function owner | **NOT VERIFIED** (the documentation says only "normally the role that executed the creation statement") |
| Whose rights and row rules apply when a part is read directly, not through the parent; whether row rules of the parent are applied to a part | **NOT VERIFIED** (not stated). Design: nobody except the owner has a right on a part, and every part has its own forced row rules |
| Whether a test write inside a function, undone with an exception block, proves that a part can accept records (it does not prove free disk space) | **NOT VERIFIED** |
| Behavior of Liquibase with `SET ROLE` to the partition owner | **NOT VERIFIED** |

All NOT VERIFIED points are experiments for M1 part 3 (planned test AT-193).

### 3.3 Build order of the partition model (D-92)

`APPROVED WITH CONDITIONS`, not final. Nothing is built. Schema names are proposals.

| Step | Where | Content |
|---|---|---|
| One-time setup (part 3, phased by D-121) | By the database administrator, before the first migration; not a Liquibase file. **D-121 (2026-12-25):** part 3 creates only application and migration (`NOLOGIN` until part 4); each other role, schema and membership of this row is created in the part that first needs it (partition owner, partition maintenance, `audit`, membership of migration: part 7; function owner, retention, operator command: part 8), with its own tests | Target state: roles: application, migration, retention, operator command, function owner, partition owner (no sign-in), partition maintenance, with the attributes of §3 and §3.1. Schemas `app` (owner: migration) and `audit` (owner: partition owner). No `CREATE` for others; `EXECUTE` and `CREATE` of `PUBLIC` removed; default rights. Memberships: migration in the partition owner with `INHERIT FALSE, SET TRUE`; partition maintenance in no role |
| Change files of part 3 | Liquibase program, migration account | Files of §6 (structure version, check table). **No audit parent table and no partition function in part 3** |
| Trials (part 3) | **Separate temporary PostgreSQL instance** (D-99; earlier text: separate test database) | AT-193 |
| Change files of part 7 | Liquibase program; audit objects after `SET ROLE` to the partition owner (NV-6) | Audit parent tables; first parts; forced row rules on each; function 1 (create parts) and function 2 (remove a part); `EXECUTE` removed from `PUBLIC`, given to partition maintenance; rights of application and retention on the parents |

**AT-193 in a separate temporary PostgreSQL instance** (D-99; earlier: "in the separate test database") tries, on its own test objects (a test owner without sign-in, a test login account, a test parent table with parts, a test definer function): NV-1 to NV-6 of §3.2 and NV-8, NV-9 of `ADR_005A_PRIVILEGE_EXTENSIONS.md`; NV-10 is checked as far as possible. Roles belong to the whole PostgreSQL instance, not to one database (assumption, NV-10). So a separate database in the same instance is not enough isolation (D-99): the trials use a temporary container of their own; the test roles also get names that the product never uses; container and roles are removed after the trials. **The SQL steps and expected results of each point are not specified yet; AT-193 cannot run before they are** (`docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md` §6). Results are written down; where a point fails, the design is changed before part 7.

**Tests:** the role and rights part of AT-180 in part 3, the function part in part 7.


### 3.4 Setup of the accounts and early lookups

The text of this section is unchanged; it stood after §3.1 before §3.2 and §3.3 were added.

**Setup of the accounts.** The migration account cannot create a role that bypasses row rules (tested). Therefore a database administrator creates all accounts once, before the first migration. The migration account may assign functions to the function owner. With this right it could bypass the rules itself, so it is on the list that CI checks. Each early lookup has a fixed search path, and only the accounts that need it may run it.

**Early lookups.** Some values must be found before the organization is known. Each is one database function with one narrow purpose and returns only what is needed:

| Lookup by | Used for | Returns |
|---|---|---|
| Sign-in name of the organization and address | Sign-in | Identity and state of the organization; identity, state, and password hash of the account |
| Identifiers of all organizations | Jobs, retention, release stages; no names | Identities |
| Hash of a session | Each console request | Organization, account, times |
| Fingerprint of a device key, also a replaced one | Each agent request; copy detection | Organization, device, state, end, "replaced" yes or no |
| Hash of an enrollment token | Enrollment | Organization, token, state, end |
| Hash of an invitation, reset link, or recovery link | Use of the link | Organization, link, state, end |
| Hash of a known browser | Failure count | Account, end |
| Unknown identifier | Only to record a foreign-access attempt (FR-ORG-004/3); runs for every unknown identifier, and the record is written after the answer | "Exists elsewhere" yes or no. **Open** (`PHASE_04_FINAL_READINESS_AUDIT.md` §10.2, question 13): which log records it |
| Identifier, display name, sign-in name, state, device count | List of organizations, only with `org.manage` | These five values |
| Totals per organization | Operations view; no names of devices or users | Numbers only |

**CI (in M1 the local command, D-45) compares the real database with a list** of all functions, views, roles, and rights. Everything not listed fails the build (AT-107). Views use the rights of the caller. Every table must have forced row rules or a written exception.

## 4. Rules for data

- Identifiers are random-looking UUIDs. They are not secrets.
- Times are stored in UTC by the server.
- **The sign-in name of an organization is unique on the platform.** E-mail addresses are unique only within an organization (D-05). Both are stored and compared only in the canonical form of SRS §6.1 (D-37, D-43). The sign-in name never changes. Display names may be duplicated.
- Tokens, links, and sessions are stored as SHA-256 hashes, because they have high randomness. Passwords use Argon2id. Second-factor secrets are encrypted with a key outside the database.
- A failed sign-in stores a hash of sign-in name and address that is made with a key outside the database, so that addresses cannot be guessed from it. After 24 hours it is no longer used, and the next daily run deletes it, in normal operation at most 48 hours after the failure (D-41, D-53).
- Every account has its own value for a known browser. The hash also contains the canonical sign-in name and address (for operators a fixed mark and the address). It can therefore be checked before the account is searched, and a value has no effect for another account.
- Parallel changes use `revision`. The last-owner rule and the audit chain use row locks.

## 5. Volume

| Data | At the design target of 1,000 devices (not tested) | Handling |
|---|---|---|
| Heartbeats | 1.4 million per day | Only the latest is kept, as one update per heartbeat. In addition, the last 50 start identifiers with their highest counter stay for at most 7 days for copy detection. |
| Software | About 500,000 rows `ASSUMPTION` | Replaced only when changed |
| Device events | Low | Index by device and time; retention 180 days |
| Audit | Low in normal use. During an attack limited by FR-AUD-004; sizes `OPEN` until the measurement in M1 | Divided by month (§5.1); index by organization and time; retention 1 year |

### 5.1 Audit tables divided by time (D-72)

`APPROVED WITH CONDITIONS` (F-3), not final; these are **design requirements**, not a schema. No table, migration, or schema exists.

| Topic | Requirement |
|---|---|
| Strategy | PostgreSQL declarative range partitioning of the audit records of organizations and of the platform by the server time of storing (UTC), one part per calendar month. Summaries are normal records of the chain and are in the same parts. **No default part:** a row outside every part is refused, never stored somewhere else. The time is set by the server, so no record arrives late in a closed month. |
| Keys | Every unique key contains the partition key, as PostgreSQL demands. The order of a chain (organization, position) is therefore unique only inside a part; the lock on the state of the chain (§3) keeps it unique overall, and the daily check proves that positions go on without gap or repetition over the boundary of two parts. |
| Creation | The partition account creates parts in advance through function 1 of §3.1: the present month and at least the next two must always exist. The run is daily and idempotent, and can be started by command. A warning comes when fewer than two future months exist. The running server never changes the structure. |
| Closing | A month is closed after its end, when the outside value of the chain after its last record is stored and the daily check of the month has passed. A closed part gets no new record (its range is in the past) and no change. Its result is stored as the start value for the check of the next month. |
| Retention | 1 year (D-60/4, temporary until D-15). The daily run deletes expired records also inside the oldest part (FR-ORG-005/1) and stores the last removed position (FR-AUD-002). A part is removed only when it is empty and after the retention record is stored (K-19 `OPEN`: place of this record with used-up storage). **In the first year nothing is freed (H-1).** |
| Indexes | Defined on the parent table, so that every new part has them: (organization, time) for reading, (organization, position) for the chain, time for the platform log. Indexes count for the sizes of FR-AUD-004/1 and are part of the measurement in M1 (K-4). |
| Backup and restore | Base backup and archive of the database log contain all parts (§7). The restore check compares the list of parts with the expected months and checks the chain over all parts before anyone is admitted. After a restore to an earlier time, missing future parts are created before the service opens; parts that were removed later come back and are removed again by retention. Nothing of this is tested (AT-177, restore part: before the pilot). |
| Missing part or failed creation | A failed creation gives an alert at once; if the next part is not ready at the safety deadline (7 days before the start of the next month, FR-AUD-004/11), level S begins (records still possible). A missing present part counts as used-up storage (level Z, FR-AUD-004/11, /12): the storage state begins at once, sign-in gets the same 503 **before** the password check, so that no answer shows whether a password was correct; every event of FR-AUD-004/4 is refused with 503 and not performed; failures that would be recorded after the answer are counted in the telemetry. The partition run is repeated, and the operations view shows the condition (`OBSERVABILITY_AND_OPERATIONS.md` §3). Tested by AT-176. |
| Not decided here | Division of the telemetry and of the table for counting (not part of D-72); exact values of the sizes (K-4, D-68). |

## 6. Migrations

Tool: **Liquibase** (chosen by the Product Owner, 2026-12-24).

- Written SQL files with a number, which only move forward (ADR-006). Published files are never changed; Liquibase refuses a changed file.
- **Separate step with the migration account, before the new server starts.** In the running server, Liquibase is switched off. The server refuses to start if the structure does not have the expected version.
- Only one migration step runs at a time. In a trial, one of two simultaneous first runs ended with an error.
- The usage data that Liquibase sends by default are switched off.
- **Own program (D-94, `APPROVED WITH CONDITIONS`).** Liquibase runs as an own small program of the same build, with its own entry point, its own system user, and the migration account. The server program has no migration step. The program ends with an error unless every file was applied and the structure version is the expected one. The server refuses to start while the structure version is not the expected one, so it never runs before the migration has ended. The application account has no right to change the structure.
- **Change files of parts 3 and 4 (D-95, `APPROVED WITH CONDITIONS`).** They are real files of the product and, once published, never changed. Nothing is written yet.

| File | Part | Responsibility | Owner and rights | Checked by |
|---|---|---|---|---|
| 1 | 3 | Structure version: one row with the expected version | Owner: migration. Application, retention, operator command: read | Part 4 criterion; start check of the server |
| 2 | 3 | Check table for the organization and platform context, with forced row rules | Owner: migration. Application: the rights needed by the check of part 3 | Part 3 criterion; AT-107 (part) |

Order: file 1 before file 2; later parts only add files after them. Recovery: forward-only. In M1 a wrong file is corrected by a new file, and the local database can be reset (part 10); from the pilot, the backup made directly before is restored (NFR-DEPLOY-002). The part 4 test applies both files to an empty database, and file 1 first and file 2 later to another; tables, owners, rights, and row rules must then be equal. If the check table is not needed later, a new file removes it.
- A backup is made directly before every migration, after access was closed. Going back means restoring it (NFR-DEPLOY-002).
- **Changing data needs care.** Forced row rules also apply to the migration account. In a trial, a change ended without an error and changed **no row**. Such a migration runs per organization, or lifts the forced rule for this table and sets it again in the same transaction. It always checks the number of changed rows.
- CI tests each migration on an empty database and on one with data of two organizations, and compares accounts, rights, and row rules with the list (§3).

License: FSL 1.1. Our use is permitted as we understand it; this is not legal advice.

## 7. Backup and restore

Decisions: D-06, D-22. Details and limits: `BACKUP_RESTORE_SECURITY_REVIEW.md`. **Nothing of this is built or completely tested.**

| Topic | Rule |
|---|---|
| Method | Daily physical base backup and continuous archiving of the database log outside the server (ADR-023) |
| Content | Database, field encryption key, configuration, TLS files. **Never** a signing key or the private backup key. Agent packages are registered again by the operator. |
| Encryption | Before transfer, for a public key; the private key is offline |
| Check | Each backup is checked before encryption, because the private key is offline. Row numbers are compared with the same snapshot; an empty backup causes an alarm. Once per month, a complete restore is done with the offline key (AT-108). |
| Recovery point | After each confirmed file, position, time, checksums, restore generation, and last audit value are stored outside. The server can add entries but not change or delete them. |
| Target | At most 5 minutes of loss and 4 hours to restore (NFR-REL-002). Not tested with real outside storage. |
| Kept for | 35 days; then the storage itself deletes |

**Restoring goes back in time.** Therefore, before anyone is admitted:

1. The archive must be complete up to the stored position, and this position must be the newest one. Otherwise the service stays closed.
2. All sessions, links, open tokens, and recoveries end. Agent releases stop.
3. For an earlier point: later revocations, disabled users, suspensions, removed roles, cancelled tokens, and replaced device keys are applied again from the newest archived state.
4. Owners are told the lost period.

Changes that were not archived before the failure are lost, including revocations. If the state cannot be proven, the procedure is not decided yet (D-31).

## Source

[1] PostgreSQL, row security policies: https://www.postgresql.org/docs/current/ddl-rowsecurity.html (accessed 2026-12-24)
