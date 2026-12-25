# ClassGuard — M1 Part 3: Readiness, ADR-005 Core and AT-193 Decision Package

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | **READY FOR PRODUCT OWNER DECISION.** Every recommendation here is `PROPOSED`. **Part B (second round) is valid where it differs from Part A**, and §B21 is valid over Part B. The only decision recorded is D-116 (acceptance of part 2, an explicit decision of the Product Owner, §B2); nothing else is `APPROVED` or final. |
| Decided (2026-12-25) | **Closure decisions D-117 to D-124** (register §1.13): D-98 → variant B, phased (D-121); P3-1 accepted, AT-193 stays `PROPOSED` (D-122); P3-3 → M-3 with C2 (D-119); P3-15 → DK-D for local M1 only, DK-A for deployment (D-120); K-15 and K-19 of §B16 (D-123); health check H-2 at the start of part 4 (D-118). Where this package differs, those rows are valid. Results and evidence: `PHASE_04_M1_PART_3_ACCEPTANCE_REPORT.md` |
| Source | Instruction "M1 Part 3 — Comprehensive Readiness, ADR-005 and AT-193 Decision Package" (2026-12-24) |
| Scope | Analysis and specification only. No code, no database, no role, no migration, no dependency, no container was created or started. |
| Evidence rule | **Documented** = read in the official documentation on 2026-12-24 (§15). **Checked** = read on this computer on 2026-12-24. **NOT VERIFIED** = not tried. A decision of the Product Owner is not evidence of a behavior. |

Contents: §1 facts, §2 scope of part 3, §3 ADR-005 core, §4 connection, §5 transactions, §6 data access, §7 credentials, §8 start and migration, §9 PostgreSQL configuration, §10 privilege matrix, §11 AT-193 specification, §12 connection tests of part 3, §13 traceability and contradictions, §14 dependency graph, acceptance criteria, risks, decisions, readiness, review.

## 1. Starting facts compared with the repository

| No. | Fact in the instruction | Repository or computer (2026-12-24) | Result |
|---|---|---|---|
| 1.1 | Part 1 `ACCEPTED` | `PHASE_04_M1_FINAL_READINESS_REPORT.md` §7e; D-115 `APPROVED`; AT-080 `ACCEPTED` | Matches |
| 1.2 | Part 2 `ACCEPTED` | §7f: "acceptance by the Product Owner pending"; **no decision ID** records the acceptance | **Difference (C-1).** The instruction states the acceptance; it is recorded here as the statement of the Product Owner, not as an entry made by the author. Proposal P3-0 |
| 1.3 | 95/95 PASS; AT-194–198 PASS; AT-199 OPTIONAL | `ACCEPTANCE_TESTS.md` §4 rows, §7f | Matches |
| 1.4 | D-104 to D-114 exist | Register §1.9, §1.10 | Matches |
| 1.5 | Java 21, Spring Boot 4.2.1, Gradle 9.9.4 | Checked in the build | Matches |
| 1.6 | Library versions | Checked in `spring-boot-dependencies-4.2.1.pom` (local cache): HikariCP **7.1.0**, PostgreSQL driver 42.7.15, Liquibase 5.0.5, Testcontainers 2.0.5. The BOM has the modules `spring-boot-jdbc`, `spring-boot-starter-jdbc`, `spring-boot-liquibase`, `spring-boot-starter-liquibase`, `spring-boot-testcontainers` | Matches readiness §3; **HikariCP is not named there** (C-9) |
| 1.7 | PostgreSQL in Docker Compose | `database/compose.yaml` exists, never started; image `postgres:18.7` by tag | Matches |
| 1.8 | PostgreSQL version | postgresql.org (§15): 18.7 is the current minor of 18, released 2026-11-12, supported until 2030-11-14 | Supported, current |
| 1.9 | Image available | `docker image inspect postgres:18.7`: **no such image** on this computer | **Difference (C-6).** It must be pulled again before part 3; L-1 to L-3 were run with it earlier |
| 1.10 | Docker | Server 29.1.5 (same as the evidence of D-105); port 5442 free | Matches |
| 1.11 | Other containers | One container of another project is running; it was not touched | Recorded |
| 1.12 | Two blockers: D-98, AT-193 | D-98: ADR-005 core `PROPOSED`, blocks part 3. AT-193: no steps (`PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md` §6) | Matches |
| 1.13 | Meaning of AT-193 | `ACCEPTANCE_TESTS.md` row AT-193: **experiments on every NOT VERIFIED point of `DATABASE_ARCHITECTURE.md` §3.2** (NV-1 to NV-6), in a temporary instance (D-99). NV-8 to NV-10 are added by §3.3 of that document and ADR-005A §5, not by the row (proposal: the row names them, P3-1). It is **not** a test of the database connection | **Difference (C-2).** §11 specifies AT-193 as written; the connection cases asked in the instruction are specified separately in §12 |

## 2. What part 3 is

Readiness plan §1 and §1.1, D-80, D-92, D-95, D-99:

| In part 3 | Not in part 3 |
|---|---|
| One-time setup of the roles and the schemas `app` and `audit` with rights (by the database administrator, not by Liquibase) | Audit tables and partition functions (part 7, D-92) |
| Database connection of the server with the application account | Liquibase program (part 4, D-94) |
| Organization and platform context, checked with one test table (change file 2, D-95) | Data model (part 7) |
| Change files 1 (structure version) and 2 (check table) are written as real files (D-95) | `/health` (part 5) |
| AT-193 experiments in a temporary instance (D-99) | Sign-in, retention program, operator command (part 8) |
| AT-107 (part), AT-180 (roles and rights part) | Backups (pilot) |

Finished when: "Checked with one test table; AT-107 (part) is finished after part 7. The setup can set the test mark." The NV results block **part 7**, not part 3 (`PHASE_04_M1_FINAL_READINESS_REPORT.md` §3).

## 3. ADR-005 core (D-98)

### 3.1 What the core decides

`ADR_005_REVISION_PROPOSAL.md` §2: shared tables; three layers (explicit context in the program; row-level security enabled **and forced** on every organization and audit table; relations contain the organization); context only inside a transaction; the server uses one account that owns nothing, is not a superuser and has no `BYPASSRLS`; roles with owners, memberships and rights (§2.2 to §2.6); comparison of the real rights with a list (AT-107, AT-121).

The text to be approved is **§2 of `ADR_005_REVISION_PROPOSAL.md`** (the core), not the rows of the present ADR-005 that belong to ADR-005A. Connection pool, transactions and data access are **not** part of ADR-005. Data access is ADR-006 (`APPROVED WITH CONDITIONS`, D-85). The other topics are new questions of part 3 (§4 to §9).

### 3.2 Findings in the core

| ID | Finding | Severity | Proposal |
|---|---|---|---|
| A5-1 | `PUBLIC` gets `CONNECT` and `TEMPORARY` on every database by default (Documented, ddl-priv). §2.5 removes only schema `CREATE` and function `EXECUTE` | Medium | Add: `REVOKE CONNECT, TEMPORARY ON DATABASE … FROM PUBLIC`; give `CONNECT` to each named login role; give `TEMPORARY` to nobody |
| A5-2 | The migration role is a member of the function owner, which bypasses row rules. So the migration role can bypass row rules too; §3.4 says so. The early lookups are built only from part 8 (5A-20) | Medium | Part 3 creates the function owner **without** `BYPASSRLS` and **without** the membership of migration. Both are added in part 8 by a separately reviewed setup step (least rights in time) |
| A5-3 | Retention and operator command get login roles in part 3, but their programs come in part 8; the partition maintenance program comes in part 7 (D-92) | Low | Create them `NOLOGIN` in part 3; `LOGIN` and the secret only when their program exists. **For partition maintenance this deviates from D-72 and D-80** ("own partition login account" in part 3) and needs the explicit answer of the Product Owner (part of D-98 variant B); otherwise it stays `LOGIN` as decided |
| A5-4 | The server configuration of part 2 requires the **migration** account and reads its secret file (`ConfigurationValidator` lines 63–64 and 168: `secretFiles.read`, then `destroy`). The design says: "The other accounts **must** belong to other system users, so that the server process cannot use them" (`DATABASE_ARCHITECTURE.md` §3); own system user of the migration program: `DATABASE_ARCHITECTURE.md` §6 (not the text of D-94) | **High** (design; no database exists yet, so nothing is exposed) | Not a change of the ADR text but of part 2 code (P3-3): the server keeps only the application account; the migration keys move to the migration program (part 4). The checks "names differ" and "files differ, also by hard link" of AT-195 and AT-196 move to a check that needs no secret (names and file identity only) or to the migration program. **P3-3 alone is configuration hygiene:** while both programs run as the same system user, the server process can still read the migration file; a real boundary needs P3-11 |
| A5-5 | With `SET TRUE` on the partition owner, migration can change audit records | Known, accepted in §3.1 | Unchanged; the audit chain detects changes |
| A5-6 | The rows "Proposal from D-64 / D-60" stay in the ADR text as history | Low | Unchanged (history is kept); the core is judged only by §2 of the proposal |
| A5-7 | Role-level limits (time limits, `search_path`) are not named | Low | Add to the setup: `ALTER ROLE … SET search_path`, `statement_timeout`, `lock_timeout`, `idle_in_transaction_session_timeout` (§4.2) |

### 3.3 Variants for D-98

| | A: approve the core as written | **B: approve with corrections A5-1 to A5-4, A5-7** | C: leave `PROPOSED`, revise again |
|---|---|---|---|
| Advantage | Fastest | Closes the found gaps before any role exists | Most time to think |
| Disadvantage | Keeps A5-1, A5-2, A5-4 | Five small changes to the text | Part 3 stays blocked; no new information is expected without trials |
| Security | Medium gaps remain | Least rights in time and per account | — |
| Effort | None | Low (text) | Medium |
| Testability | Same | AT-107 and AT-180 check the corrections | — |
| **Recommendation** | | **B** | |

Variant D (not recommended): approve the core and leave the function owner and schema `lookup` completely to part 8. It is close to B; B keeps the role in part 3 without rights, so that the list of AT-107 is complete from the start. A5-4 is decided separately (P3-3, P3-11), because it is code, not ADR text.

Reason: the core itself is sound. The findings are additions, not changes of direction. The NOT VERIFIED points concern ADR-005A (partition model, part 7), not the core.

## 4. Database connection

### 4.1 Pool

| | **A: HikariCP through `spring-boot-starter-jdbc`** | B: no pool (`DriverManagerDataSource`) | C: other pool (Tomcat JDBC, DBCP2) |
|---|---|---|---|
| Advantage | Default of Spring Boot; version from the BOM (7.1.0); simple; documented settings | No library | — |
| Disadvantage | One more library | A new connection for every transaction; no limit; no timeout on waiting | Not the default; another set of settings |
| Security | Limit and waiting time protect against exhaustion | No limit | Same as A |
| Solo effort | Low | Lowest, but wrong in operation | Medium |
| **Recommendation** | **A** | | |

The data source is **built by our own code** from the checked configuration of part 2 and replaces the auto-configured one. `spring.datasource.password` is refused by the guard of D-105 and stays refused. **Carried over from part 2 (§7f):** every other `spring.datasource.*` and `spring.sql.init.*` key is refused at start as well (the server has only its own keys), so that the auto-configuration of Spring Boot cannot open a second connection or run SQL files; added to AT-195 as a regression case. The password goes to the pool as a `String`: it stays in memory until the end of the process (risk R-6, low; the same is true for every JDBC driver).

### 4.2 Values for M1 (proposals; measured in part 9)

**Superseded by Part B (§B4, §B13, §B15, §B17, §B18) and §B21.** Kept as history.

| Setting | Value | Reason |
|---|---|---|
| Maximum connections | 5 | One developer; 7.7 GB of memory |
| Minimum idle | 1 | Fast first request |
| Waiting time for a connection | 5 s, then error → 503 in the common format | No hanging request |
| Validation | JDBC `isValid` (no own query) | Default of HikariCP |
| Maximum life | 30 min | Default order of magnitude; no server-side limit exists; measured in part 9 |
| Leak detection | 20 s in tests only | Finds a connection that was not returned |
| On the **application** role only (database side) | `statement_timeout` 5 s, `lock_timeout` 2 s, `idle_in_transaction_session_timeout` 10 s; `transaction_timeout` (exists in 18, Documented) 15 s. Not on the migration role (a migration may need longer) | Bounded work even if the program forgets a limit |
| Address | `127.0.0.1:5442` only (D-81) | Loopback. **The address pattern of part 2 accepts any host;** part 3 must restrict it to loopback in M1. Connection and socket time limits are set as data source properties, because the address may carry no parameters |

### 4.3 Behavior

**Superseded by Part B (§B4, §B13, §B15, §B17, §B18) and §B21.** Kept as history.

| Case | Proposal | Variant not chosen |
|---|---|---|
| Database not reachable at start | **Start refused** after at most 10 s; message names the key and the reason, never a value. Needed anyway: the server checks the structure version at start (D-94) | Start without database and wait: needs a degraded state; not needed in M1 |
| Database lost while running | Requests that need it get 503 in the common format; the pool reconnects by itself; `/health` reports "failed" within 30 s (NFR-OBS-002, part 5) | — |
| Pool used up | Waiting ends after 5 s → 503; counted (part 6) | Unbounded queue |
| Stop | Web server stops first (graceful, no new requests), then the pool closes; open transactions end with rollback | — |

## 5. Transactions

| Rule | Proposal | Basis |
|---|---|---|
| Manager | One `DataSourceTransactionManager` for the one database | ADR-006 |
| Boundary | Only the storage service of platform (B-STORE) opens a transaction, with one context: organization or platform. **One defined switch exists:** creating an organization (way 7) writes in the context of the new organization and then, in the same transaction, changes to the platform context for the platform record (`DATABASE_ARCHITECTURE.md` §3; `BACKEND_ARCHITECTURE.md` §4, B-ORG). No other switch. Modules do not use `@Transactional`; they call B-STORE through a contract in `platform.api` that contains **no** Spring or JDBC type (D-108); this contract is written before part 3 code (P3-12) | `BACKEND_ARCHITECTURE.md` §3 step 4 |
| Context | `set_config('<name>', <value>, true)` as the first statement: valid **only for the present transaction** (Documented, functions-admin). Rules treat missing and empty alike | `DATABASE_ARCHITECTURE.md` §3 |
| Without a transaction | Data access outside a transaction is an error in the program, and the rules return no row | §3 layer 1 |
| identity → audit | Same transaction, synchronous (D-107) | D-107 |
| Refusal record | Its **own** transaction, started **after** the refused one has ended. Not `REQUIRES_NEW` inside the refused one: that could wait for its own lock on the audit chain | `BACKEND_ARCHITECTURE.md` §3 step 5 |
| Nesting | None. A second B-STORE call inside a transaction is an error, except the defined switch above | Simplicity |
| Read only | `readOnly = true` for pure reads; that the driver then sends a read-only transaction depends on its setting `readOnlyMode` (NOT VERIFIED) | Safety |
| Rollback | Every exception ends with rollback, also checked exceptions | No partial write |
| Isolation | `READ COMMITTED` (default) with row locks in the fixed order: data rows, organization chains by ascending identity, platform chain last | `DATABASE_ARCHITECTURE.md` §3 |
| Deadlock, serialization (`40P01`, `40001`) | No automatic repetition in M1; 503, counted. Repetition is decided after measurement | Fixed lock order; a repetition could write twice |
| Time limit | Database limits on the role (§4.2) plus the Spring time limit of the transaction | Two lines |

## 6. Data access

ADR-006 has already decided "written SQL through Spring, no object-relational mapper" (D-85). The variants are shown only to confirm it:

| | **A: `JdbcClient` of Spring with written SQL** | B: Spring Data JPA / Hibernate 7.4.18 | C: jOOQ 3.21.10 |
|---|---|---|---|
| Fit with forced row rules and context | Visible in every query | Hidden queries; context and lazy loading outside the transaction are dangerous | Visible, but generated code |
| N+1 risk | Only if written so | High (lazy loading) | Low |
| New dependency | `spring-jdbc` (inside the starter of §4.1) | Hibernate and JPA | jOOQ and generator |
| Decision | **Already ADR-006 (D-85)** | Against ADR-006 | Against ADR-006 |

Rules for the modules:

- Each module owns its tables and its SQL in its own `internal` package; no other module reads them (`BACKEND_ARCHITECTURE.md` §1).
- No row or table type leaves `internal`; the `api` package has only own value types.
- Platform owns the connection, the transactions and the context (technical basis, D-109); it knows no business table.
- Every SQL uses parameters; no text joins with input. Every name has its schema.
- Structure changes only through change files (part 4); the running server never changes the structure.

**New ArchUnit rules for part 3** (proposals):

| Rule | Checks |
|---|---|
| R3-1 | Only `uz.classguard.platform.internal..` uses `javax.sql.DataSource`, `java.sql.Connection`, `org.springframework.jdbc.datasource..` and the transaction manager (row mappers in other `internal` packages may use `java.sql.ResultSet` and `SQLException`) |
| R3-2 | `JdbcClient` and `org.springframework.jdbc..` are used only in `..internal..` packages |
| R3-3 | No class in `..api..` depends on `java.sql..` or `org.springframework.jdbc..` |
| R3-4 | No class outside the platform storage uses `@Transactional` (all through B-STORE) |
| R3-5 | No class of the server uses `liquibase..` (D-94: the server never migrates) |
| R3-6 | Each rule has a fixture that breaks it (as in part 1) |

## 7. Credentials

### 7.1 Accounts

| Account | Program | Secret file | Part | Rotation |
|---|---|---|---|---|
| Database administrator | A person, once (setup) | The file of the container (D-93, D-106), not removed automatically | 3 | Manual; procedure later (D-106) |
| Application | Server | Own file, only in the server configuration | 3 | Replace the file, `ALTER ROLE … PASSWORD`, restart the server (AT-199, AT-081) |
| Migration | Migration program (part 4) | Own file, only in its configuration (A5-4) | 4 | Same, separately |
| Retention, operator command, partition maintenance | Own programs | Own files | `NOLOGIN` until their program exists (A5-3) | Same |
| Function owner, partition owner | — | None (`NOLOGIN`) | 3 | — |

### 7.2 Rules (D-105, D-106, D-113, part 2)

| Rule | State |
|---|---|
| Secret only from a file; files 600, directory 700, owner = process user, no symbolic link, no root exception | Built and PASS in part 2 (AT-196) |
| No secret from an environment variable, an argument, a system property, `spring.application.json`, or an added configuration file | PASS (AT-197) |
| No secret in logs, errors, `--debug`, TRACE | PASS (AT-198) |
| Application and migration use different names and different files, also through a hard link | PASS (AT-195, AT-196) |
| JDBC address without parameters and without credentials | PASS (AT-195) |
| **The server holds only the application secret** | **Not met today (A5-4)** |
| Delivery of the password to the pool | Part 3; NOT VERIFIED |
| Delivery of the passwords **into PostgreSQL** at setup | **Open (P3-6).** Documented: a plain password in `CREATE/ALTER ROLE` "will be transmitted to the server in cleartext, and it might also be logged in the client's command history or the server log"; a password already in SCRAM form "is stored as-is" |

### 7.3 Setting passwords in PostgreSQL (P3-6)

| | **A: the setup computes the SCRAM form from the secret file and sends only that** | B: psql `\password` typed by hand | C: plain password in SQL |
|---|---|---|---|
| Secret on the wire or in a log | No plain value | No plain value | Plain value, may be logged |
| Repeatable, scripted | Yes | No | Yes |
| Effort | Small own setup tool (needs the SCRAM calculation; library or own code: NOT VERIFIED) | None | None |
| **Recommendation** | **A**, or B for M1 if the tool is too much | | Never |

## 8. Start and migration lifecycle (D-94)

```mermaid
sequenceDiagram
    participant Admin as Database administrator (once)
    participant DB as PostgreSQL 18.7
    participant Mig as Migration program (part 4)
    participant Srv as Server
    Admin->>DB: roles, schemas, rights (setup, not Liquibase)
    Mig->>DB: change files in order, with the migration account
    Mig-->>Mig: ends with error unless all files applied and version expected
    Srv->>DB: connect with the application account
    Srv->>DB: read structure version
    alt version is the expected one
        Srv-->>Srv: start
    else different or not readable
        Srv-->>Srv: refuse start, name the reason
    end
```

| Question | Proposal |
|---|---|
| Migration at server start | Never: no Liquibase class in the server (R3-5); Liquibase is used through its own library API in the migration program, not through the auto-configuration of Spring Boot. The module `spring-boot-liquibase` is not added (NOT VERIFIED: that the auto-configuration is only in that module in Spring Boot 4) |
| Failed migration | The migration program ends with an error; the server then refuses to start (version not expected) |
| Version compatibility | Exactly one expected version, built into the server; no range in M1 |
| Repeating | Liquibase skips applied files and refuses changed ones; two parallel runs: the lock of Liquibase; only one at a time (`DATABASE_ARCHITECTURE.md` §6) |
| Going back | Forward-only; in M1 a new file corrects, the local database may be reset (part 10); from the pilot, restore of the backup made directly before (NFR-DEPLOY-002) |
| Rights | Migration: structure in `app`; application: no structure. Checked by AT-180, AT-107 and §12 |

Change file 1 (structure version) is needed already in part 3 for the start check; the Liquibase program comes in part 4. Proposal P3-8: in part 3 the two files are applied by the test setup as plain SQL in the temporary instance; from part 4 only by the migration program.

## 9. PostgreSQL configuration (`database/compose.yaml`)

| Topic | Present | Assessment | Proposal |
|---|---|---|---|
| Image | `postgres:18.7` by tag | Current minor (1.8); a tag can be moved | Pin by digest after the pull (P3-9) |
| Image on the computer | Missing (1.9) | Part 3 needs network for the pull | Permission to pull (P3-9) |
| Data | Named volume `classguard-pgdata` | Survives restarts; **not a backup** | Unchanged; backup is a pilot topic |
| Checksums | Default of initdb in 18 (Documented) | Good | Unchanged |
| Health check | `pg_isready` as `postgres` on 127.0.0.1 | Enough for local | Unchanged |
| Port | `127.0.0.1:5442` | Loopback only | Unchanged |
| Secret | File through Compose secrets (L-1 to L-3) | Matches D-105 | Unchanged |
| Inside the container | Socket sign-in without password (L-3; image documentation: "trust authentication locally") | Anyone with Docker rights is administrator | Known (L-3); accepted for local only |
| From outside | Password check SCRAM-SHA-256 (image documentation: default when the method is not set) | Good | Unchanged |
| Privileges | `no-new-privileges` | Good | Unchanged |
| Resources | No limit | One developer, 7.7 GB | Optional: `mem_limit: 1g` (P3-10) |
| Durability settings | Defaults (`fsync` on) | Good | Never `fsync=off` |
| Logging of statements | Default (no statement logging) | Good for §7.3 | Keep `log_statement = none` during setup (`ddl` would log `ALTER ROLE … PASSWORD`); a failed statement can still be logged by `log_min_error_statement`, so variant A of §7.3 is preferred |
| Transport | No TLS on loopback | **Contradiction C-4** with NFR-SEC-001 "All traffic uses TLS" | P3-7 |

## 10. Privilege matrix (part 3 objects)

**Superseded by Part B (§B4, §B13, §B15, §B17, §B18) and §B21.** Kept as history.

Y = has, — = has not. Roles by `ADR_005_REVISION_PROPOSAL.md` §2.2 with the corrections A5-1 to A5-3. Names are proposals.

| Right | Administrator | Migration | Application | Retention, operator command | Function owner | Partition owner | Partition maintenance | `PUBLIC` |
|---|---|---|---|---|---|---|---|---|
| Login | Yes, setup only | Yes | Yes | `NOLOGIN` in part 3 | No | No | `LOGIN` as decided (D-72, D-80), or `NOLOGIN` until part 7 if the Product Owner accepts A5-3 for it; always `NOINHERIT` and a low `CONNECTION LIMIT` (§3.1) | — |
| Superuser, `CREATEROLE`, `CREATEDB`, `REPLICATION` | Superuser | — | — | — | — | — | — | — |
| `BYPASSRLS` | (superuser) | — | — | — | — in part 3; from part 8 (A5-2) | — | — | — |
| `CONNECT` on the database | Y | Y | Y | — while `NOLOGIN` | — | — | Y when `LOGIN` | **— (A5-1)** |
| `TEMPORARY` on the database | Y | — | — | — | — | — | — | **— (A5-1)** |
| Owns schema | — | `app` | — | — | `lookup` (part 8) | `audit` | — | — |
| `CREATE` on `app` | — | Y (owner) | — | — | — | — | — | — |
| `CREATE` on `audit` | — | through `SET ROLE` (NV-6) | — | — | — | Y (owner) | — | — |
| `USAGE` on `app` | — | Y | Y | Y (when `LOGIN`) | — | — | — | — |
| `USAGE` on `audit` | — | through `SET ROLE` | rights of part 7 | — | — | Y (owner) | Y (5A-04) | — |
| Schema `public` | Not used; `CREATE` and `USAGE` removed from `PUBLIC` | | | | | | | |
| Structure version table | — | Owner (D-95) | `SELECT` | `SELECT` | — | — | — | — |
| Check table (forced row rules) | — | Owner; bound by the forced rules | `SELECT, INSERT` (what the check needs) | — | — | — | — | — |
| `UPDATE`, `DELETE` in part 3 | — | — | — (nothing needs it yet) | — | — | — | — | — |
| `TRUNCATE`, `REFERENCES`, `TRIGGER` | — | — | — | — | — | — | — | — |
| `EXECUTE` on own functions | — | — | named only | named only | — | — | named only | **—**: `ALTER DEFAULT PRIVILEGES FOR ROLE <migration>, <partition owner> REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC`, **without** `IN SCHEMA` (a rule per schema cannot remove a global default; Documented, sql-alterdefaultprivileges) |
| Rights on tables created later | — | Each change file grants the rights of its tables explicitly; default rights of migration give `PUBLIC` nothing (5A-15) | | | | | | |
| Memberships | — | partition owner `INHERIT FALSE, SET TRUE`; function owner from part 8 | none | none | none | none | **never** partition owner | — |
| `search_path` (on the role) | — | `app` | `app` | `app` | — | — | — | — |

Protection against SQL injection at database level: the application account cannot change the structure, cannot read another organization (forced row rules), has no `TRUNCATE`, and cannot run functions it is not given. This limits the damage, but does not replace parameters in every query.

## 11. AT-193: full specification (proposal)

### 11.1 Goal

AT-193 proves or disproves the eight PostgreSQL behaviors on which the partition design of part 7 rests (NV-1 to NV-6, NV-8, NV-9), and NV-10 as far as possible. It is an **experiment**: a disproved point is not a failure of the product; it requires a change of the design before part 7 (`ACCEPTANCE_TESTS.md` row AT-193).

| Result of a point | Meaning |
|---|---|
| `CONFIRMED` | The observed result equals the expectation below |
| `REFUTED` | Different result; the design row named in the point must be changed before part 7 |
| `NOT RUN` | Not executed, with the reason |

**AT-193 PASS** = every mandatory point has `CONFIRMED` or `REFUTED` with evidence; the clean-up has passed; no product object was touched. **AT-193 FAIL** = a mandatory point has no result, the evidence is incomplete, or the clean-up or the isolation failed.

| Point | Mandatory in part 3 |
|---|---|
| NV-1, NV-2, NV-3, NV-4, NV-5, NV-8, NV-9 | Yes |
| NV-6 | Yes. It needs only the Liquibase 5.0.5 library or command, not the migration program of part 4, so it runs in part 3 as well. **This needs the dependency or tool decision P3-4b;** if the Product Owner refuses it in part 3, NV-6 is excluded from the AT-193 result of part 3 by a decision and must have a result before part 7 (D-85) |
| NV-10 | Logical dump part: yes; physical backup part: optional. (a) and (b) are documented behavior (roles belong to the instance; `pg_dump` dumps no roles); the trial confirms them on 18.7 |

### 11.2 Environment and isolation (D-99)

| Item | Rule |
|---|---|
| Instance | A **new temporary container** `postgres:18.7` (same digest as §9), name prefix `cgt-at193-`, label `classguard.test=at193`. The image does not start without a password: `POSTGRES_PASSWORD_FILE` points to a mounted **fake random secret** (file 600, directory 700, outside the repository, deleted afterwards); **never** `POSTGRES_HOST_AUTH_METHOD=trust`, never a password in an environment variable (D-105). A port is published (on `127.0.0.1`, random) only for NV-6. The image declares a volume, so an anonymous volume is created: removed with `--rm` or `docker rm -v` |
| Never | The development volume `classguard-pgdata`; the host clusters on 5432 and 5433; containers of other projects |
| Roles | Only names starting with `cgt_`, which the product never uses |
| Access | As `postgres` through `docker exec … psql` on the socket inside the container (L-3). Other roles are simulated **only with `SET SESSION AUTHORIZATION`**, never with `SET ROLE` from the superuser: after `SET ROLE`, a later `SET ROLE` is checked against the superuser session and a missing membership would not be noticed. Every step records `session_user` and `current_user`. NV-6 uses a real login with a second fake password file, same rules |
| SQL | Kept as test files in the repository (no secret); each step records `session_user`, `current_user`, SQLSTATE **and the message**. `42501` is shared by all privilege, owner and row-rule errors, so an expected refusal passes only with the expected message (for example "must be owner of table", "must be able to SET ROLE"); any other code or message = FAIL of the point |
| Order | One point after the other in one container. Roles are created **once per container** (they belong to the instance); memberships are reset between points. Schemas, tables and functions are created per point in its own database `cgt_nv<n>`; a point that needs an object of another point creates it again |
| Evidence | For each point: SQL, output, SQLSTATE, `pg_class.relowner`, `relacl`, `proacl` (`NULL` means the default, which includes `EXECUTE` for `PUBLIC`), row counts; image digest; `SELECT version()`. Never a password verifier: `pg_dumpall --roles-only --no-role-passwords` |
| Clean-up | Stop and remove the container with its volume; check `docker ps -a --filter label=classguard.test=at193` and `docker volume ls` that nothing remains; shred the fake secret files |
| On failure | The container is still removed (`finally`); the result is `FAIL` with the reason |

### 11.3 Common test objects

**Superseded by Part B (§B4, §B13, §B15, §B17, §B18) and §B21.** Kept as history.

```text
roles:   cgt_owner   NOLOGIN                         (partition owner)
         cgt_maint   LOGIN NOINHERIT                 (partition maintenance; never member of cgt_owner)
         cgt_migr    LOGIN; member of cgt_owner WITH INHERIT FALSE, SET TRUE
         cgt_app     LOGIN                           (application)
         cgt_fnown   NOLOGIN BYPASSRLS               (function owner; NV-8 only)
schemas: cgt_audit   owner cgt_owner
         cgt_app     owner cgt_migr
table:   cgt_audit.rec (org uuid, at timestamptz, pos bigint) PARTITION BY RANGE (at), owner cgt_owner,
         ROW LEVEL SECURITY enabled and forced,
         policy: org = nullif(current_setting('cgt.org', true), '')::uuid
         cgt_lookup  owner cgt_fnown; CREATE granted to cgt_migr (NV-8)
         cgt_scratch owner postgres; CREATE for cgt_app, USAGE for cgt_owner (NV-1 b, c)
rights:  cgt_app:   USAGE on cgt_audit, SELECT and INSERT on cgt_audit.rec (parent only)
         cgt_maint: CONNECT, USAGE on cgt_audit, EXECUTE only on the test functions
```

### 11.4 Points

| Point | Steps (role in brackets) | Expected (hypothesis) | If refuted |
|---|---|---|---|
| **NV-1** Owner needed to attach a part | (a) [cgt_owner] create `p_a` like the parent, add `CHECK` of the bounds, `ATTACH PARTITION`. (b) [cgt_app, with `CREATE` on a scratch schema] create `p_b`; [cgt_owner] attach `p_b`. (c) [cgt_app] attach its own `p_b` to the parent | (a) success; (b) and (c) refused with `42501` and "must be owner of table" | Function 1 (5A-10) must create the part as its owner by another method |
| **NV-2** `DETACH … CONCURRENTLY` in a transaction | (a) [cgt_owner] `BEGIN; ALTER TABLE … DETACH PARTITION p_a CONCURRENTLY;`. (b) the same inside a PL/pgSQL function | Both refused with `25001` (not in a transaction block) | Function 2 (5A-11) can use `CONCURRENTLY`; lock plan changed |
| **NV-3** Owner of a part created in a `SECURITY DEFINER` function | [cgt_owner] create function `cgt_audit.mk()` `SECURITY DEFINER`, fixed `search_path`, creates and attaches `p_c`; revoke `EXECUTE` from `PUBLIC`, grant to cgt_maint. [cgt_maint] call it; read `pg_class.relowner` of `p_c` | Owner = cgt_owner | 5A-12 changed: function sets the owner explicitly |
| **NV-4** Rights and row rules on direct access to a part | Insert rows of two organizations. (a) [cgt_app] `SELECT` from `p_a` directly. (b) grant `SELECT` on `p_a` (no row rules on `p_a`); set the context of org 1; count rows read through `p_a`. (c) enable and force row rules with the policy on `p_a`; repeat (b) | (a) refused `42501`; (b) rows of **both** organizations visible (rules of the parent do not apply on direct access); (c) only org 1 | If (b) shows only org 1, the per-part rules are still kept (no harm); if (a) succeeds, part rights are changed |
| **NV-5** Proof value of an undone test write | [cgt_owner] function that sets the context to a probe organization and inserts a probe row **through the parent** for the present time inside `BEGIN … EXCEPTION`, then raises an own probe signal. Only `23514` and the probe signal are caught; any other code is a FAIL of the point. (a) with the part present; (b) with the present part detached | (a) no probe row remains; the function reports "ready". (b) the insert fails with `23514` (no partition found for the row); the function reports "not ready". **Free disk space is not proven** (limit recorded) | 5A-14 changed |
| **NV-6** Liquibase with `SET ROLE` | [cgt_migr, real login, Liquibase 5.0.5, usage data switched off with `liquibase.analytics.enabled=false` and checked; journal tables in `cgt_app`] one change set in its transaction: `SET LOCAL ROLE cgt_owner; CREATE TABLE cgt_audit.t6 (…);`, then a second change set records `current_user`. Read `pg_class.relowner` of `t6` and of `DATABASECHANGELOG`, `DATABASECHANGELOGLOCK` | `t6` owned by cgt_owner; the journal tables owned by cgt_migr; `current_user` of the second change set is cgt_migr (the role did not leak); a second run applies nothing; no network connection for usage data | 5A-09 changed (for example a separate step for audit objects) |
| **NV-8** Giving a function to the function owner | [cgt_migr] create function in `cgt_lookup` (§11.3). (a) without membership: `ALTER FUNCTION … OWNER TO cgt_fnown`. (b) with membership `INHERIT FALSE, SET TRUE`: the same | (a) refused `42501` with "must be able to SET ROLE"; (b) success. Documented: "you must be able to SET ROLE to the new owning role, and that role must have CREATE privilege on the function's schema" | 5A-21 changed |
| **NV-9** Default rights and objects made by definer functions | [cgt_owner] `ALTER DEFAULT PRIVILEGES IN SCHEMA cgt_audit GRANT SELECT ON TABLES TO cgt_app`, and **without `IN SCHEMA`** `ALTER DEFAULT PRIVILEGES REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC`. Create again (in this database) the definer function of NV-3; [cgt_maint] call it to create `p_d`; read `relacl` of `p_d`. Create a new function as cgt_owner; read `proacl` | `p_d` has `SELECT` for cgt_app (default rights of the **current** role apply, and inside the function that is cgt_owner; Documented: "new object permissions are only affected by the default privileges of the current role"); the new function has a non-`NULL` `proacl` without `PUBLIC` | 5A-15 changed: rights set explicitly in function 1 |
| **NV-10** Roles belong to the instance | (a) create database `cgt_nv10b`; check that the `cgt_` roles are visible there. (b) `pg_dump cgt_nv10` contains no `CREATE ROLE`; `pg_dumpall --roles-only --no-role-passwords` contains them. (c) optional: `pg_basebackup` and start of a copy shows the roles | (a) visible; (b) as said; (c) roles present | 5A-41 and the restore plan changed |

### 11.5 Execution order

1. Pull the image (with permission), record the digest.
2. Start the container (§11.2); wait for `pg_isready`.
3. Create the roles once; create the other common objects (§11.3) in each point's database.
4. Run NV-1, NV-2, NV-3, NV-4, NV-5, NV-6, NV-8, NV-9, NV-10 in this order (NV-6 subject to P3-4b).
5. Save the evidence outside the container in a report under `docs/implementation/` (no secret).
6. Remove the container; check that nothing remains.
7. Enter each result in `DATABASE_ARCHITECTURE.md` §3.2 and ADR-005A §5; change the design rows of refuted points before part 7.

Links: AT-180 (rights of the partition account, part 7 function part), AT-107 (list of rights), AT-121 (other accounts not usable by the server), AT-176 and AT-177 (lifecycle, part 7).

## 12. Connection tests of part 3 (proposal; IDs not reserved)

**Superseded by §B17.3 (Part B): AT-204 is now mandatory at storage level.** Kept as history.

The cases of the instruction §5.4 that are not AT-193. Cases already covered by part 2 are not repeated.

| Case of the instruction | Covered by |
|---|---|
| Secret file missing, wrong permission | AT-196 (part 2), PASS |
| JDBC address contains a password | AT-195 (part 2), PASS |
| Application and migration mixed (name, file, hard link) | AT-195, AT-196, PASS; **database side: AT-200 (e)** |
| Database not available, wrong port, connection timeout | AT-201 |
| Wrong name, wrong password | AT-202 |
| Application account changes the structure | AT-203 |
| Migration account reads data | AT-200 (d) |
| Pool limit reached | AT-204 (optional in part 3) |

| ID (proposed) | Mandatory | Precondition | Action | Expected | Evidence |
|---|---|---|---|---|---|
| AT-200 | Yes | Temporary instance with the roles and files 1, 2 of part 3 | (a) start the server with the application account; (b) in an organization context add and read a row of the check table; (c1) call B-STORE without a context; (c2) with plain JDBC, read the check table without a context; (d) as migration read the check table without context; (e) read `pg_roles`, `pg_auth_members`; (f) the defined switch organization → platform in one transaction, and any other switch | (a) starts; (b) only rows of this organization; (c1) error of the program; (c2) zero rows; (d) zero rows (forced rules bind the owner); (e) attributes and memberships equal §10; (f) the defined switch works, any other is an error | Test report; query output |
| AT-201 | Yes | No database on the address; then a wrong port (both on loopback). An address that does not answer is optional (needs a closed port without answer, not possible on loopback without root rights) | Start the server | Start refused within 10 s; the message names the key and the reason; no secret in any output | Output search for the fake secret (as AT-198) |
| AT-202 | Yes | Wrong account name; then wrong password in the file | Start the server | Start refused; SQLSTATE `28P01`, message without the password; no secret in output | Same |
| AT-205 | Optional | Server running against the temporary instance | Replace the application secret file and the role password; restart the server | Connects with the new value; the old one is refused (closes the open part of AT-199) | Test report |
| AT-203 | Yes | Server running | With the application account: `CREATE TABLE`, `ALTER TABLE`, `DROP TABLE`, `TRUNCATE`, `CREATE` in `public`, temporary table | All refused (`42501`) | SQLSTATE per statement |
| AT-204 | Optional (part 5 or 8) | Pool of 5 | Hold 5 connections; request a sixth | Refused after the waiting time; 503; no hanging thread | Test report |

Security checks in **every** test of §11 and §12: the fake secret appears in no log, error, test report, or process argument, and in no environment of the server process (method of AT-198); the database container receives its secret only as a file (`POSTGRES_PASSWORD_FILE`); the server process has no migration secret (after P3-3); refused operations give `42501` with the expected message.

Isolation: same rules as §11.2. Each test class starts its own temporary instance or uses one per test run, with its own database per test; no test uses the development volume; nothing remains after a failure (`finally`, label check). Testcontainers 2.0.5 (listed in readiness §3) or an own script with the Docker command; decision P3-5. **Testcontainers' PostgreSQL module may pass the password as an environment variable (NOT VERIFIED, §B header);** with it, a generic container with a mounted secret file must be used, or the rule of D-105 for the test container is relaxed by a written decision.

## 13. Traceability and contradictions

### 13.1 Requirements

| Requirement | Part 3 element | Test |
|---|---|---|
| FR-ORG-004/1 to /4 (isolation) | Forced row rules, context only in a transaction, check table | AT-200, AT-107 (part) |
| FR-AUD-002/1 | Audit schema owned by the partition owner | AT-180 (roles), AT-121 (later) |
| FR-AUD-004/11 | Partition roles; NV points | AT-193, AT-180 |
| NFR-SEC-001 | Loopback connection | **C-4, P3-7** |
| NFR-SEC-003 | Secrets from files, replacement | AT-196 to AT-199, AT-081 (part 8) |
| NFR-MAINT-003 | Module rules R3-1 to R3-6 | ArchUnit (AT-086 module part) |
| NFR-OBS-002 | Health and database (part 5) | AT-099 |
| NFR-DEPLOY-002 | Forward-only, backup before migration (pilot) | AT-095, AT-104 (later) |
| D-94, D-95 | Migration program, change files | Part 4 criterion |

### 13.2 Contradictions found

| ID | Between | Description | Proposal |
|---|---|---|---|
| C-1 | Instruction and §7f | Part 2 `ACCEPTED` stated, not recorded with an ID | P3-0 |
| C-2 | Instruction §5 and row AT-193 | AT-193 is the NV experiment, not a connection test | Keep AT-193 as written; connection tests AT-200 to AT-204 (§12) |
| C-3 | Server configuration (part 2) and `DATABASE_ARCHITECTURE.md` §3, D-94 | The server reads the migration secret | A5-4, P3-3 |
| C-4 | NFR-SEC-001 and §9 | "All traffic uses TLS"; the local database connection is plain on loopback; the address check of part 2 refuses all parameters, so `sslmode` cannot be set | P3-7 |
| C-5 | Readiness §1 part 3 and ADR-005 core §2.2 | Login roles for programs of part 8 already in part 3 | A5-3 |
| C-6 | D-105 evidence and the computer | `postgres:18.7` no longer present | P3-9 |
| C-7 | Readiness §3 and the BOM | HikariCP 7.1.0 not named | Name it with P3-4 |
| C-9 | Separate system users (`DATABASE_ARCHITECTURE.md` §3 "must", §3.1; revision §2.2; readiness §1.1 part 3 "own system user") and one developer computer | In M1 everything may run as one system user; then the separation is not real, and D-113 (owner = process user) even forces one owner | P3-11 |
| C-10 | P3-8 and `DATABASE_ARCHITECTURE.md` §3.3 ("Change files of part 3 — Liquibase program, migration account") | Files applied by a test setup in part 3 | P3-8: applied **as the migration role** with the same files; otherwise the owner would be the administrator |
| C-11 | Final readiness §3 (AT-121 a part 3 test) and `ACCEPTANCE_TESTS.md` AT-121 (no M1 stage) | Stage of AT-121 unclear | P3-11 |
| C-12 | §14.2 criterion 3 and readiness §1 part 4, `DATABASE_ARCHITECTURE.md` §6 file 1 ("Part 4 criterion") | The start check of the structure version is part 4 | Criterion 3 of part 3 is only the connection; the version check stays in part 4 |
| C-8 | Backup and part 3 | Roles are not in a dump of one database (NV-10, assumption); a restore must create them | The setup is a versioned, repeatable script without secrets (P3-6), so that roles can be made again |

### 13.3 Backup and restore (D-103)

D-103, as changed by the Product Owner, says that an external disk is **not** required to start M1. NFR-REL-002 and the rules of `BACKUP_RESTORE_SECURITY_REVIEW.md` stay unchanged; their building is a pilot topic (readiness §8). So they are no blocker of part 3. Effects on the design of part 3, recorded so that they are not lost:

| Requirement | Effect on part 3 |
|---|---|
| Restore generation; ending sessions, tokens after restore | Table in part 7; nothing in part 3 |
| Revocations must not be lost; devices reconciled | Part 7 and later |
| PITR, WAL continuity, recovery point | Physical backup (ADR-023), pilot; part 3 does not set `fsync=off` or anything that breaks it |
| Roles not in a database dump (NV-10) | Setup script versioned and repeatable (C-8) |
| Encryption, offsite | Pilot |
| Fail-closed | Server refuses to start with a wrong structure version (§8), a first fail-closed rule |

Risk that stays: the local data and all work exist only on this computer (nothing committed or pushed).

## 14. Plan, criteria, risks, decisions

### 14.1 Dependency graph of part 3

**Superseded by Part B (§B4, §B13, §B15, §B17, §B18) and §B21.** Kept as history.

```mermaid
flowchart TD
    PO["Product Owner decisions P3-0 to P3-10, D-98"] --> DEP["Dependencies: starter-jdbc, driver, test containers (P3-4, P3-5)"]
    PO --> IMG["Image pulled and pinned (P3-9)"]
    PO --> CFG["Server configuration: application account only (P3-3)"]
    IMG --> T193["AT-193 experiments (temporary instance)"]
    IMG --> SETUP["One-time setup script: roles, schemas, rights (§10)"]
    SETUP --> FILES["Change files 1 and 2 (D-95)"]
    DEP --> POOL["Data source and pool (§4)"]
    CFG --> POOL
    POOL --> TX["B-STORE: transactions and context (§5)"]
    FILES --> TX
    TX --> TESTS["AT-200 to AT-203, AT-107 part, AT-180 roles"]
    DEP --> ARCH["ArchUnit R3-1 to R3-6"]
    T193 --> P7["Results for part 7 (not part 3)"]
```

### 14.2 Acceptance criteria of part 3 (proposal)

**Superseded by §B16 (Part B).** Kept as history.

1. The setup script creates the roles, schemas and rights of §10 in an empty instance, repeatably, without any secret in the repository.
2. Change files 1 and 2 exist and are applied in the temporary instance.
3. The server connects only with the application account (the check of the structure version at start stays in part 4, C-12).
3a. The setup can set the test mark (readiness §1, part 3).
4. AT-200 to AT-203 PASS; AT-204 optional.
5. AT-193: mandatory points with a result (NV-6 may be `NOT RUN` until part 4).
6. AT-107 (part) and AT-180 (roles and rights) PASS for the objects of part 3.
7. ArchUnit R3-1 to R3-6 PASS, each with a breaking fixture.
8. AT-194 to AT-198 still PASS; `./gradlew cleanTest build` once, all PASS.
9. No secret in repository, log, process argument or environment; no container or role remains after the tests.

### 14.3 Risks

**Superseded by Part B (§B4, §B13, §B15, §B17, §B18) and §B21.** Kept as history.

| ID | Risk | Level | Handling |
|---|---|---|---|
| R-1 | Server can use the migration secret (A5-4) | High | P3-3 before part 3 code |
| R-2 | `PUBLIC` connects and makes temporary tables (A5-1) | Medium | Setup removes it; AT-107 checks |
| R-3 | Migration can bypass rules through the function owner (A5-2) | Medium | Membership only from part 8 |
| R-4 | Plain password in setup SQL is logged (§7.3) | Medium | P3-6 |
| R-5 | Plain database traffic on loopback (C-4) | Low locally, high for a pilot | P3-7 |
| R-6 | Password as `String` in memory of the server | Low | Accepted; documented |
| R-7 | Tests touch other databases or containers | Medium | Labels, prefixes, random port, no volume (§11.2) |
| R-8 | NV points refuted | Medium (part 7) | Design change before part 7 |
| R-9 | Liquibase auto-configuration in the server | Medium | R3-5; no `spring-boot-liquibase` (NOT VERIFIED) |
| R-10 | Work only on one computer | High (continuity) | Commit and push need the Product Owner |
| R-11 | Image tag moved | Low | Digest (P3-9) |

### 14.4 Decisions for the Product Owner

**Superseded by §B19 (Part B).** Kept as history.

All `READY FOR PRODUCT OWNER DECISION`. IDs P3-x are local to this package; the register gets D-IDs only after an answer.

| ID | Question | Recommendation |
|---|---|---|
| P3-0 | Record the acceptance of part 2 with a decision ID | Yes |
| **D-98** | Approve the ADR-005 core | **Variant B**: approve with A5-1 to A5-4, A5-7 (§3.3) |
| P3-1 | AT-193 specification (§11) | Accept as the specification; points with `CONFIRMED`/`REFUTED`; NV-6 before part 7 |
| P3-2 | Connection tests AT-200 to AT-204 (§12) | Accept; AT-200 to AT-203 mandatory, AT-204 optional |
| P3-3 | Server holds only the application account; migration keys move to the migration program | Yes; small change of part 2 code inside part 3, with regression tests |
| P3-4 | Dependencies: `spring-boot-starter-jdbc` (HikariCP 7.1.0, `spring-jdbc`), `org.postgresql:postgresql` 42.7.15, versions from the BOM | Yes |
| P3-4b | Liquibase 5.0.5 (library in test scope, or its command) for NV-6 already in part 3 | Yes, test scope only; usage data off |
| P3-5 | Test instances: Testcontainers 2.0.5 (`testcontainers-postgresql`) or own Docker script | Testcontainers, test scope only; its helper container noted as a risk (it needs the Docker socket) |
| P3-6 | Setting passwords into PostgreSQL | Variant A (SCRAM form), or B for M1 |
| P3-7 | TLS for the database connection | M1: loopback without TLS as a written exception to NFR-SEC-001; pilot: TLS with certificate check required |
| P3-8 | Change files 1 and 2 in part 3 applied by the test setup **as the migration role** (C-10); from part 4 only by the migration program | Yes |
| P3-9 | Permission to pull `postgres:18.7` and to run temporary containers for tests; pin by digest | Yes |
| P3-10 | Memory limit for the local container | Optional, `1g` |
| P3-11 | Separate system users per program in M1 (C-9) and stage of AT-121 (C-11) | Variant A: own system user for the migration program from part 4, AT-121 in M1 (real boundary, matches the text). Variant B: one system user in M1 as a **written exception** to `DATABASE_ARCHITECTURE.md` §3 and readiness §1.1, AT-121 before the pilot. Recommendation: **A** for migration; partition maintenance with its program in part 7 |
| P3-12 | Contract of B-STORE in `platform.api` (no Spring or JDBC type) written before part 3 code | Yes |
| P3-13 | Every `spring.datasource.*` and `spring.sql.init.*` key refused at start (from §7f) | Yes |
| — | Permission to start part 3 (readiness §8 row 7; §7e: each part needs a separate permission) | Separate answer after the decisions above |

### 14.5 Readiness of part 3

| | Content |
|---|---|
| Ready | Scope (§2); design of connection, transactions, data access, credentials, start and migration (§4 to §8); privilege matrix (§10); AT-193 specification (§11); connection tests (§12); criteria and risks (§14) |
| Waiting for the Product Owner | D-98; P3-0 to P3-10 |
| BLOCKED | Part 3 code: until D-98, P3-0 to P3-13, and the separate permission to start part 3. Part 7: until the AT-193 results |
| Not blockers | Backup and restore (D-103, pilot); NV-6 before part 7 |

**Overall status: READY FOR PRODUCT OWNER DECISION.**

### 14.6 Independent review

An independent reviewer (separate agent, read only) checked the first version against the sources and found 26 points: 4 high, 17 medium, 5 low. All were corrected in this version:

- high:
  - NV-9 used a rule per schema to remove a global default;
  - the temporary container cannot start without a password;
  - the context switch at organization creation was forbidden;
  - separate system users were relaxed without a decision;
- medium:
  - NV-6 was mandatory and yet "not run" was allowed;
  - simulating roles with `SET ROLE`;
  - missing test rights;
  - NV-5 could be misread;
  - roles were created per database;
  - an anonymous volume and password verifiers in the evidence;
  - `log_statement = ddl`;
  - the owner of the version table;
  - partition maintenance quietly made `NOLOGIN`;
  - missing matrix rows;
  - R3-1 contradicted R3-2;
  - the `spring.datasource` carry-over from part 2;
  - incomplete blockers;
  - the stage of AT-121;
  - the scope of the AT-193 row;
- low: wording of A5-4, details of the connection tests, the D-98 variants, the scope of criterion 3, and minor accuracy points.

The reviewer found no status set without authority. Result: `PHASE_04_M1_FINAL_READINESS_REPORT.md` §7g.

## 15. Sources (read 2026-12-24)

| Topic | Source |
|---|---|
| Support of version 18, 18.7 date | postgresql.org/support/versioning; postgresql.org/docs/release/18.7 |
| Default rights of `PUBLIC` | postgresql.org/docs/18/ddl-priv.html |
| Plain password in `CREATE ROLE`; SCRAM form stored as-is | postgresql.org/docs/18/sql-createrole.html |
| Owner change of a function | postgresql.org/docs/18/sql-alterfunction.html |
| Checksums by default | postgresql.org/docs/18/release-18.html |
| Time limits, `transaction_timeout` | postgresql.org/docs/18/runtime-config-client.html |
| `set_config` local to the transaction | postgresql.org/docs/18/functions-admin.html |
| Default rights of the current role | postgresql.org/docs/18/sql-alterdefaultprivileges.html |
| Image: SCRAM default, local trust | github.com/docker-library/docs, postgres/content.md |
| Library versions | Local copy of `spring-boot-dependencies-4.2.1.pom` |

---

# Part B — Final resolution (second round, 2026-12-24)

| Field | Value |
|---|---|
| Source | Instruction "M1 Part 3 — Final Decision Resolution, Contradiction Audit and Implementation Authorization Preparation" (2026-12-24) |
| Status | **READY FOR PRODUCT OWNER DECISION.** Part B completes Part A. Where Part B differs from Part A, **Part B is valid**; the text of Part A is kept as history. Only one decision is entered in the register: the acceptance of part 2 (D-116), which the Product Owner declared explicitly (§B2). |
| Not done | No image pulled, no container started, no database, role, migration, dependency or code. No PostgreSQL experiment has run: every expected result below is a **hypothesis** unless marked Documented. |
| New facts (read 2026-12-24) | **HikariCP README** (defaults):<br>• `connectionTimeout` 30000;<br>• `validationTimeout` 5000;<br>• `idleTimeout` 600000;<br>• `maxLifetime` 1800000;<br>• `maximumPoolSize` 10;<br>• `minimumIdle` "same as maximumPoolSize";<br>• `leakDetectionThreshold` 0;<br>• `keepaliveTime` 120000;<br>• `initializationFailTimeout` 1.<br>**Spring Boot 4.2 reference:** "If you define your own `DataSource` bean, auto-configuration does not occur"; graceful shutdown "is enabled by default with … Tomcat".<br>**Spring Boot 4.0 migration guide:** for Liquibase "you now need to replace that with … `spring-boot-starter-liquibase`".<br>**pgjdbc documentation:**<br>• `sslmode` default `prefer`;<br>• `connectTimeout` default 10 s;<br>• `socketTimeout` and `loginTimeout` default 0 (disabled);<br>• Unix socket only with the added library junixsocket.<br>**Computer:** 7.5 GiB memory, 3.0 GiB available, swap 7.8 GiB (1.9 GiB used), 8 processors. |
| Not verified today | • Default of `spring.sql.init.mode` (page refused);<br>• the Liquibase property that switches off usage data;<br>• how the PostgreSQL module of Testcontainers passes the password;<br>• whether `PGConnection.alterUserPassword` exists in pgjdbc 42.7.15;<br>• default of `password_encryption` in 18 (page not reachable).<br>Each stays NOT VERIFIED and is checked on the first day of part 3. |

## B1. State of the decisions of part 3 (audit)

Read from the full rows of the register.

| Decision | Content (short) | State | Remark |
|---|---|---|---|
| D-08 | Direction of the ADRs | `APPROVED` (direction only) | — |
| D-32 | Target versions; Liquibase separate step | `APPROVED` (targets) | HikariCP not named (C-7) |
| D-33 | Content of M1 (readiness §1) | `APPROVED` | Part 3 row: setup of "application, migration, retention, operator command, function owner" |
| D-45 | CI only from M2 | `APPROVED` | — |
| D-71 (F-2) | Additions of §1.1, part 3: partition owner and partition account, "own system user and own credential" | `APPROVED`; content `APPROVED WITH CONDITIONS` | Basis of PM (§B5) |
| D-72, D-80 | Partition account; "may be built" in part 3 | `APPROVED WITH CONDITIONS` | — |
| D-81 | Compose for the database, server in a local JVM | `APPROVED` | — |
| D-84 | ADR-004 | `APPROVED WITH CONDITIONS` | — |
| D-85 | ADR-006 written SQL, Liquibase separate | `APPROVED WITH CONDITIONS` | Readiness §3 still says `PROPOSED` (C-16) |
| D-88 | Revision of ADR-005 accepted | `APPROVED WITH CONDITIONS` | Not the approval of the core (D-98) |
| D-92 | Part 3: roles, audit schema, rights; functions in part 7 | `APPROVED WITH CONDITIONS` | Text "separate test database" superseded by D-99 |
| D-93 | Administrator credential of the local database | `APPROVED WITH CONDITIONS` | — |
| D-94 | Liquibase as own program of the same build | `APPROVED WITH CONDITIONS` | C-14 |
| D-95 | Change files 1 and 2 | `APPROVED WITH CONDITIONS` | — |
| D-98 | The core needs its own approval; blocks part 3 | `APPROVED` (clarification); **core `PROPOSED`** | Open |
| D-99 | AT-193 in a temporary instance | `APPROVED WITH CONDITIONS` | — |
| D-103 | Archive; an external disk is not required | `APPROVED WITH CONDITIONS` | No blocker |
| D-104, D-107 to D-112 | Module rules | `APPROVED` / `APPROVED WITH CONDITIONS`; D-110 `DEFERRED` | — |
| D-105, D-106 | Secret files; administrator file | `APPROVED WITH CONDITIONS` | — |
| D-113, D-114 | Rights of secret files; tests of part 2 | `APPROVED` | — |
| D-115 | AT-080: 400 answer accepted | `APPROVED` | Register status row says "eighth answer"; the heading says "ninth" (C-13) |
| ADR-005 core, ADR-005A | | `PROPOSED` | ADR-005A rules: each has its own state |
| AT-193 specification | | `PROPOSED` | — |
| P3-0 to P3-13 | | `READY FOR PRODUCT OWNER DECISION` | P3-0: entered as D-116 (§B2) |
| Part 3 | | **BLOCKED** | — |

## B2. P3-0: acceptance of part 2 (entered as D-116)

| Field | Content |
|---|---|
| Decision | **M1 part 2 (configuration and secret checks) is `ACCEPTED`.** |
| Date | 2026-12-24 |
| Source | **Product Owner.** Two instructions:<br>• "M1 Part 3 — Comprehensive Readiness …", §1: "M1 Part 2: ACCEPTED";<br>• "M1 Part 3 — Final Decision Resolution …", §2: "Men Part 2 ni ACCEPTED deb aniq e'lon qilganman". |
| Evidence | `./gradlew cleanTest build` once: 95 tests, 95 PASS, 0 FAIL, 0 SKIPPED. AT-194 to AT-198 PASS. AT-199 OPTIONAL (reading after replacement PASS; effect on a connection NOT VERIFIED). The hard-link weakness was found and corrected, with a regression test. Details: `PHASE_04_M1_FINAL_READINESS_REPORT.md` §7f; `ACCEPTANCE_TESTS.md` §4. |
| Related | D-105, D-113, D-114; readiness plan §1 part 2 |
| Effect | The criterion of part 2 is met. P3-3 may change code of part 2 later. That change would be a new decision with its own regression tests; it does not reopen D-116. |
| ID | D-116, the next free number of the register; no other number changed |

## B3. Contradictions C-1 to C-16

Priority rule used: an approved decision of the register goes before readiness and architecture text, and these go before this package. A newer decision goes before an older one on the same point.

| ID | Content | Source 1 | Source 2 | Kind | Effect: code / database / security | Options | Recommendation | Class | PO needed | Documents to change |
|---|---|---|---|---|---|---|---|---|---|---|
| C-1 | Part 2 acceptance not recorded | PO instructions (§B2) | Final readiness §7f "pending" | Documentation | — / — / — | Enter the decision; leave it | Enter as D-116 | **RESOLVED BY EXISTING APPROVED DECISION** (explicit PO statement), entered in this round | No (already given) | Register, readiness §1, final readiness §7h |
| C-2 | AT-193 is not a connection test; row names only NV-1 to NV-6 | Instruction (round 1) §5 | `ACCEPTANCE_TESTS.md` AT-193; `DATABASE_ARCHITECTURE.md` §3.3 | Documentation | — / — / — | Keep the row; extend the row | Keep the meaning; the row also names NV-8 to NV-10 | **DOCUMENTATION CORRECTION REQUIRED** (row text, with P3-1) | Yes (P3-1: test text) | `ACCEPTANCE_TESTS.md` row AT-193 |
| C-3 | Server reads the migration secret | `ConfigurationValidator` (part 2) | `DATABASE_ARCHITECTURE.md` §3 ("must belong to other system users"); `SECURITY_ARCHITECTURE.md` §6 ("readable only by its system user") | Security | Server configuration loses the migration keys / none / removes a needless secret from the server | P3-3 | Remove in part 3 | **PRODUCT OWNER DECISION REQUIRED** (P3-3) | Yes | Code (part 3); `ACCEPTANCE_TESTS.md` AT-195/196 cases |
| C-4 | NFR-SEC-001 "all traffic TLS" against a plain loopback connection | SRS NFR-SEC-001 | Package §9; `compose.yaml` | Security | Address check / server configuration of PostgreSQL / §B10 | §B10 | Variant B with conditions | **PRODUCT OWNER DECISION REQUIRED** (P3-7) | Yes | Register (exception), SRS unchanged |
| C-5 | Login roles of later programs created in part 3 | Readiness §1 part 3 (D-33) | ADR-005 core §2.2 | Security | — / role attributes / fewer usable accounts | Login now; `NOLOGIN` until the program exists | `NOLOGIN` without rights (§B4) | **PRODUCT OWNER DECISION REQUIRED** (D-98 variant B) | Yes | ADR-005 core §2.2, `DATABASE_ARCHITECTURE.md` §3 |
| C-6 | Image `postgres:18.7` not on the computer | D-105 (evidence with this image) | `docker image inspect` (2026-12-24) | Environment, not documents | — / — / provenance of the image | Pull and pin | §B12 | **PRODUCT OWNER DECISION REQUIRED** (P3-9, permission) | Yes | `compose.yaml` (digest), readiness §3 |
| C-7 | HikariCP not in the library list | Readiness §3 | Spring Boot BOM 4.2.1 | Documentation | — / — / — | Name it | Name it with P3-4 | **DOCUMENTATION CORRECTION REQUIRED** | With P3-4 | Readiness §3 |
| C-8 | Roles are not in a dump of one database | NV-10 (assumption) | Backup review, ADR-023 | Technical | — / repeatable setup / restore completeness | — | Setup script versioned and repeatable; the NV-10 trial stays in AT-193 | **DEFERRED** (restore is a pilot topic, outside M1); the trial stays in part 3 | No | — |
| C-9 | Separate system users required, but one computer and D-113 (owner = process user) | `DATABASE_ARCHITECTURE.md` §3, §3.1; readiness §1.1; `SECURITY_ARCHITECTURE.md` §6 | Developer practice; D-113 | Security | Migration program runs as its own user / none / real separation | §B6 | Variant A from part 4 | **PRODUCT OWNER DECISION REQUIRED** (P3-11) | Yes | `DATABASE_ARCHITECTURE.md` §3 (only if B is chosen) |
| C-10 | Change files applied by a test setup instead of Liquibase | Package P3-8 | `DATABASE_ARCHITECTURE.md` §3.3 | Technical | Test support code / owner of the objects / — | §B11 | As the migration role, same files | **PRODUCT OWNER DECISION REQUIRED** (P3-8) | Yes | `DATABASE_ARCHITECTURE.md` §3.3 note |
| C-11 | Stage of AT-121 | Final readiness §3 (part 3 test) | `ACCEPTANCE_TESTS.md` AT-121 (no M1 stage) | Documentation and security | — / — / proof of separation | M1 (part 4); pilot | Part 4, with P3-11 A | **PRODUCT OWNER DECISION REQUIRED** (P3-11) | Yes | `ACCEPTANCE_TESTS.md` AT-121 stage |
| C-12 | Start check of the structure version | Package Part A, criterion 3 (first version) | Readiness §1 part 4; `DATABASE_ARCHITECTURE.md` §6 file 1 | Documentation (error of the package) | — / — / — | — | Part 4, as approved | **RESOLVED BY EXISTING APPROVED DECISION** (D-33 part 4, D-94); the package was corrected | No | None (package corrected) |
| **C-13 (new)** | Register status row: D-115 "eighth answer"; heading §1.11 "Ninth answer" (the namespace answer is the eighth) | Register line 6 (CH-650) | Register §1.11, §1.10 note | Documentation (own error of CH-650) | — | Correct | "ninth answer" | **DOCUMENTATION CORRECTION REQUIRED**; corrected in this round | No | Register status row |
| **C-14 (new)** | From part 4, Liquibase is a runtime dependency of the one Gradle project, so it would also be on the class path of the server | D-94 ("own program of the same build"), D-112 (one project) | D-94 ("the server never migrates"); package R3-5 | Technical, security | Build layout / — / accidental migration at start | (a) own Gradle source set `migration` with its own dependency configuration (a source set is not a subproject); (b) the class path check only; (c) a second project (against D-112) | (a), plus R3-5, plus a check that the start class path of the server contains no `liquibase` | **DEFERRED TO LATER M1 PART** (part 4); for part 3, Liquibase only in test scope (P3-4b) | Yes, with part 4 | Readiness §1 part 4 |
| **C-15 (new)** | The address check of part 2 accepts any host; D-81 is local only | `ConfigurationValidator` (pattern `JDBC_URL`) | D-81; package §4.2 | Security | Pattern restricted to `127.0.0.1` and `::1` / — / stops a remote database without TLS | Restrict; leave it | Restrict while the exception of P3-7 holds | **PRODUCT OWNER DECISION REQUIRED** (condition of P3-7) | Yes | Code (part 3) |
| **C-16 (new)** | Readiness §3 marks "plain SQL through Spring" `PROPOSED`, but ADR-006 is `APPROVED WITH CONDITIONS` (D-85) | Readiness §3, rules | Register D-85 | Documentation (stale status) | — | Correct the status | Mark it as "ADR-006, D-85, with conditions" | **DOCUMENTATION CORRECTION REQUIRED**; proposed, not changed in this round | No | Readiness §3 |

No contradiction was closed without evidence. Closed in this round: C-1 (D-116), C-12 (the package was corrected), C-13 (register corrected).

## B4. D-98: ADR-005 core, second check

### B4.1 Variants

| | A: as written | **B: with corrections** | C: revise again | D: function owner and `lookup` only in part 8 |
|---|---|---|---|---|
| Text | Revision proposal §2 | §2 plus A5-1, A5-2, A5-3, A5-7 | — | §2 without the function owner in part 3 |
| `PUBLIC` on the database | `CONNECT`, `TEMPORARY` remain (Documented default) | Removed | — | Removed only if added |
| Function owner | Bypasses row rules from part 3 | Created `NOLOGIN`, **no `BYPASSRLS`, no membership** until part 8 | — | Not created |
| Later programs | Login roles in part 3 | `NOLOGIN`, no rights, until the program exists | — | As A |
| Fit with D-33 part 3 ("… function owner") | Yes | Yes (the role exists) | — | **No:** the D-33 row names the function owner in part 3 |
| Fit with "no future rights now" (instruction §7.1) | No | Yes | — | Yes |
| Security | Medium gaps | Least rights in time | — | Like B |
| Effort | — | Low (text) | Medium; no new information without trials | Low, but needs a change of D-33 |
| **Recommendation** | | **B** | | |

The second check confirms B. It is the only variant that gives no right before it is needed **and** stays inside D-33. D-98 is the decision of the Product Owner.

### B4.2 Roles

Y = yes. "Later" = added by its own reviewed setup step in that part, never earlier.

| Role | Login | Superuser, `CREATEDB`, `CREATEROLE`, `REPLICATION` | `BYPASSRLS` | Member of | Owns | Rights (part 3) | Created |
|---|---|---|---|---|---|---|---|
| Database administrator (`postgres` of the container) | Yes, setup only | Superuser | (superuser) | — | The database | All | Image |
| Application | Yes | No | No | none | nothing | `CONNECT`; `USAGE` on `app`; `SELECT` on file 1; check table as needed (§10) | Part 3 |
| Migration | Yes | No | No | Partition owner (`INHERIT FALSE, SET TRUE`); function owner **later** (part 8) | Schema `app`, files 1 and 2 | `CONNECT`; structure in `app` | Part 3 |
| Function owner | No | No | **Later** (part 8) | none | Schema `lookup` **later** | none | Part 3, empty |
| Retention | `NOLOGIN` until part 8 | No | No | none | nothing | none | Part 3, empty |
| Operator command | `NOLOGIN` until part 8 | No | No | none | nothing | none | Part 3, empty |
| Partition owner | No | No | No | none | Schema `audit` (empty in part 3) | none on other objects | Part 3 |
| Partition maintenance | §B5 | No | No | **never** the partition owner | nothing | §B5 | §B5 |

### B4.3 `PUBLIC` (Documented, ddl-priv: `PUBLIC` gets `CONNECT` and `TEMPORARY` on databases, `EXECUTE` on functions, `USAGE` on languages and types; no default on other schemas and tables; schema `public` itself keeps `USAGE` for `PUBLIC` and is handled by its own row)

| Level | Rule (setup, run by the administrator) |
|---|---|
| Database (all statements of this table run in the database `classguard`; `ALTER DEFAULT PRIVILEGES` is per database) | `REVOKE CONNECT, TEMPORARY ON DATABASE classguard FROM PUBLIC;` then `GRANT CONNECT ON DATABASE classguard TO <application>, <migration>;` (database name is a proposal) |
| Schema `public` | `REVOKE ALL ON SCHEMA public FROM PUBLIC;` not used |
| Functions | `ALTER DEFAULT PRIVILEGES FOR ROLE <migration> REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;` and the same `FOR ROLE <partition owner>`, **without `IN SCHEMA`**. Documented: rights given globally cannot be removed per schema |
| Every function created | `REVOKE EXECUTE … FROM PUBLIC` once more, explicitly, in its change file (does not depend on NV-9) |
| Languages, types | `USAGE` for `PUBLIC` stays (needed for SQL and types; no data access) |
| Tables | No default for `PUBLIC`; each change file gives its tables' rights explicitly |

A database-level `REVOKE` acts on the database only; it does not touch schemas. A schema-level `REVOKE` does not remove database rights. Both are therefore needed.

### B4.4 Row-level security and the function owner

| Path to bypass the rules | Who | Closed by |
|---|---|---|
| Superuser | Administrator | Never used by a program. **Not closed against a taken-over process of a user with Docker rights:** Docker rights are equal to root, and the local socket inside the container uses trust sign-in (L-3), so `docker exec … psql -U postgres` gives superuser (C-19, §B21) |
| `SET ROLE` to the partition owner | Migration, from part 3 | Membership only from part 7 (§B21, C-18 note); then `NO FORCE ROW LEVEL SECURITY` on audit tables is possible (known, `DATABASE_ARCHITECTURE.md` §3.1) |
| `BYPASSRLS` | Function owner (from part 8) | `NOLOGIN`; only lookups with a fixed `search_path`; `EXECUTE` only for named roles |
| Owner of a table without `FORCE` | Migration (owner of `app`) | `FORCE ROW LEVEL SECURITY` on every organization table (AT-200 d) |
| Owner can switch `FORCE` off | Migration | Known (`DATABASE_ARCHITECTURE.md` §3.1); the server does not have the migration secret (P3-3, P3-11) |
| `SET ROLE` to the function owner | Migration, from part 8 | Membership only from part 8 (A5-2); listed exception of AT-107 |
| `SECURITY DEFINER` with a name from input or a writable `search_path` | Any caller | Fixed `search_path` (`pg_catalog`, own schema, `pg_temp` last); names calculated inside (5A-06) |

## B5. Partition maintenance (D-72, D-80, D-71)

| Question | Answer from the sources |
|---|---|
| When is it needed? | When the two partition functions and the audit tables exist: **part 7** (D-92). Not part 8. |
| Does it exist in M1? | Yes, in part 7 (AT-177 runs it daily with a controlled clock). |
| Is login needed? | Yes, for its program from part 7 (`DATABASE_ARCHITECTURE.md` §3.1). Before part 7 nothing can use it: the functions do not exist. |
| Scheduled maintenance and operator command: the same task? | No. The operator command adds the first operator (part 8); maintenance only calls the two functions. Own roles, own secrets. |
| Can a `NOLOGIN` role be used safely through another role? | Only by membership. The maintenance role may never be a member of the owner (D-80). If another login role could switch to it, the server or Liquibase could create or remove parts, which D-80 forbids. **No.** |
| Can it wait for part 8? | No reason: its work starts in part 7. |
| Effect on audit and retention? | None before part 7 (no audit table in part 3). From part 7 it is required for the parts and the retention of parts. |

| | **PM-A: as decided** | **PM-B: `NOLOGIN` in part 3, login in part 7** | PM-C: create it only in part 7 |
|---|---|---|---|
| Fit | D-80 "may be built"; D-71 §1.1 "partition account … own credential" in part 3 | Changes the time of the login and the credential, not the rights | Changes D-71 §1.1 (setup in part 3) |
| Security | A login account and a secret exist 4 parts before use (nothing to use: no functions) | No unused credential | Like B |
| Effort | Secret and system user already in part 3 | Small step in part 7 | Setup split |
| **Recommendation** | | **PM-B** | |

PM-B needs the explicit answer of the Product Owner (decision P3-14), because it changes the content of D-71 §1.1 for part 3. **Without that answer, PM-A applies.** This package does not decide it.

## B6. P3-3 and P3-11: system users and secrets

### B6.1 Threat model

The asset: the migration account owns the tables. With it, an attacker can switch off forced rules, read and change every organization, and change the structure. The application account can only act within a context.

| | A: own system user and own secret directory | B: one system user, strict file rights | C: own user and own environment (for example a container for the migration) | D: migration secret only during the migration run |
|---|---|---|---|---|
| Server process taken over: can it read the migration secret? | **No against accidental use or a plain file read; not against a taken-over process of a user that has Docker or `sudo` rights** (Docker is root-equivalent; C-19) | **Yes:** same user, same rights | No | Only during a run |
| Migration program taken over: can it read the application secret? | No | Yes | No | Yes |
| Wrong file rights | Refused by D-113 | Refused by D-113, but gives no separation | Refused | Refused |
| Fit with D-113 (owner = process user) | Fits: each file is owned by its user | Fits, but forces one owner | Fits | Fits |
| Fit with `DATABASE_ARCHITECTURE.md` §3, §6 and `SECURITY_ARCHITECTURE.md` §6 | **Yes** | **No:** needs a written exception | Yes | Partly |
| Start | The server as the developer; the migration with `sudo -u classguard-migrate` (name is a proposal) or a systemd unit with `User=` (later) | One user | Container with its own user | Admin puts the file, removes it afterwards |
| Rotation | Each user rotates its own file; the database password is changed by the administrator (§B9) | Same | Same | Every run |
| Backup | Secrets never in plain text (D-106); each user's directory outside the repository | Same | Same | — |
| Effort for one developer | Medium: one more Linux user (needs `sudo`, by the developer), build output readable by that user (a group `classguard` with read rights) | Low | High | Medium, error-prone |
| **Recommendation** | **A** | Only as a written, time-limited exception | Not for M1 | No |

When it matters: the server holds only the application secret **from part 3** (P3-3). The migration program and its user come in **part 4**. P3-11 must therefore be decided before part 4, not before part 3. Part 3 needs P3-3.

What P3-3 changes in part 2:

- The keys `classguard.database.migration.*` leave the server.
- The checks of AT-195 ("both accounts with the same name") and AT-196 ("one file for both accounts, also through a hard link") move to the start of the migration program (part 4). There they compare the names and the file identity of the application, without reading the application secret. The migration program needs only the path of the application file and the name of the application account, not its content. This is a proposal: with variant A, the migration user cannot even see that file. Fallback: the setup checks that the two roles have different names; the separate directories already guarantee different files.
- The part 2 tests for these cases are changed or moved, with new regression tests. `./gradlew cleanTest build` must pass again.

### B6.2 Application and migration secrets in variant A

| Item | Application | Migration |
|---|---|---|
| Linux user | The developer (runs the server) | `classguard-migrate` (proposal) |
| Directory | `~/.config/classguard/secrets` (700) | `/home/classguard-migrate/.config/classguard/secrets` or `/etc/classguard/migrate` (700, owner `classguard-migrate`) |
| File | `app-db` (600) | `migration-db` (600) |
| Process user (D-113) | Developer user | `classguard-migrate` |
| Can read the other | No | No |

## B7. P3-4, P3-4b, P3-5: dependencies and test instances

### B7.1 JDBC

| Item | Proposal |
|---|---|
| `spring-boot-starter-jdbc` | `implementation`. It brings `spring-boot-jdbc` (the auto-configuration), `spring-jdbc` (`JdbcClient`, transaction manager) and HikariCP 7.1.0. Version from the BOM; no entry with a version in `libs.versions.toml` (rule of the present file) |
| `org.postgresql:postgresql` | `runtimeOnly` (only `java.sql` interfaces are needed at compile time); 42.7.15 from the BOM |
| Transitive | Starter: Spring JDBC, HikariCP, SLF4J (already present). The list is written down when it is added (`./gradlew dependencies`) |
| Known weaknesses | Scan chosen in part 9 (NFR-SEC-008, readiness §3). In part 3: check the GitHub advisories of pgjdbc and HikariCP once by hand and write down the result. **NOT VERIFIED today** |
| Catalog | Libraries without a version, as `archunit` has one only because it is not in the BOM |

### B7.2 Liquibase in test scope (P3-4b, for NV-6)

| Question | Answer |
|---|---|
| Needed? | Only for NV-6. The other points need only `psql` in the container |
| Enough for NV-6? | Yes. The library runs a change log with a real login of `cgt_migr` |
| Can it reach the runtime class path? | Not with `testImplementation`: Gradle does not put it in `runtimeClasspath` or in the boot jar. Spring Boot 4 runs Liquibase only with `spring-boot-starter-liquibase` (Documented, migration guide), which is never added to the server |
| Checks | ArchUnit R3-5; a build check that `runtimeClasspath` contains no `org.liquibase` (a part 3 criterion); usage data switched off (property NOT VERIFIED, to check in the Liquibase 5.0.5 docs before use) |
| Part 4 | See C-14: own source set for the migration program |
| **Recommendation** | `testImplementation("org.liquibase:liquibase-core")`, version from the BOM (5.0.5), if NV-6 must run in part 3. Otherwise NV-6 waits for part 4 (still before part 7, D-85) |

### B7.3 Test instances (P3-5)

| Criterion | **A: Testcontainers 2.0.5 (`GenericContainer`)** | B: own Docker command script | C: separate Compose project | D: one shared test instance for the whole run |
|---|---|---|---|---|
| Isolation | New container, random port, labels | Same, if written carefully | Fixed names and ports; near the development file (risk to touch `classguard-pgdata`) | Weaker: tests share roles |
| Repeatability | High | Medium | Medium | Medium |
| Developer experience | Starts from JUnit; no extra command | Extra command, or `ProcessBuilder` from tests | Extra command | — |
| CI readiness (M2) | Good | Medium | Medium | — |
| Reliability | Waits for the log or the port; known library | Own waiting and cleanup code | Compose health check | — |
| Cleanup | Helper container "Ryuk" removes containers also after a crash of the JVM | `trap` and labels; a JVM crash can leave a container | `down -v` | — |
| Security | Ryuk needs the Docker socket (it can control Docker). The PostgreSQL module of Testcontainers may pass the password as an environment variable (NOT VERIFIED) → use `GenericContainer` with a mounted secret file and `POSTGRES_PASSWORD_FILE` | No helper; same secret file rule | Secret file rule as today | — |
| Dependencies | `testcontainers`, `testcontainers-junit-jupiter`, docker-java (large) | None | None | — |
| Cost for one developer | Low after the start | Medium (own code to maintain) | Medium | — |
| **Recommendation** | **A**, test scope only, with `GenericContainer`, a mounted fake secret file, labels, and a check after the run that no container or volume with the label remains | Fallback if the Product Owner wants no new library | No | No |

Whatever is chosen: one Gradle process, tests in sequence (`maxParallelForks = 1`, as in part 1).

## B8. P3-12: B-STORE contract

### B8.1 Rules

| Topic | Rule |
|---|---|
| Place | Contract in `uz.classguard.platform.api`; implementation in `uz.classguard.platform.internal.storage` |
| Types in the contract | Only own types and JDK types. No Spring and no `java.sql` type (D-108; R3-3) |
| Owner of the transaction | B-STORE only; it starts and ends every transaction; modules never use `@Transactional` (R3-4) |
| Connection | B-STORE takes one connection from the pool for the transaction and returns it at the end. A module never sees a connection |
| Context | First statement of every transaction sets **both** values with `is_local = true`: the organization (or empty) and the platform mark (or empty). Never trusted from an earlier use of the connection. It ends at commit or rollback (Documented). Module SQL may not contain `set_config`, `SET`, `RESET` or transaction control; the session handle refuses such text and is invalid after the callback returns |
| Isolation | `READ COMMITTED`; lock order of `DATABASE_ARCHITECTURE.md` §3 |
| Rollback | Every exception, checked or not |
| Read only | Own access mode `READ_ONLY` |
| Time limit | Per transaction (default 10 s, below the role limit of 15 s) |
| Context switch | Only in the operation "create organization" (way 7): first the new organization, then the platform, in **one** transaction (`DATABASE_ARCHITECTURE.md` §3; `BACKEND_ARCHITECTURE.md` §4 B-ORG). No other switch; a nested call is an error |
| Audit (D-107) | identity → audit: synchronous, the audit record is written with the same session in the same transaction. The audit API receives the session handle of B-STORE (audit → platform and identity → platform are drawn arrows) |
| Refusal | Recorded in its own transaction, started after the refused transaction has ended (`BACKEND_ARCHITECTURE.md` §3 step 5) |
| Outside a transaction | No way to run SQL: the session handle exists only inside the call |

### B8.2 Variants of the contract (signatures only, no code)

| | V1: callback, modules use their own `JdbcClient` | **V2: callback with an own small session handle** | V3: Spring `@Transactional` with an aspect for the context |
|---|---|---|---|
| Sketch | `<T> T inOrganization(OrganizationId id, Access access, Supplier<T> work)`; inside, the module calls its injected `JdbcClient`, which joins the Spring transaction | `<T> T inOrganization(OrganizationId id, Access access, Work<T> work)` with `interface Work<T> { T run(StorageSession s); }` and `StorageSession` with `query(String sql, Map<String,Object> params, RowReader<T> reader)`, `update(...)`, `lockOrganizationChain(...)`; `RowReader` reads an own `Row` type | Annotation plus aspect sets the context |
| No access outside a transaction | **Not enforced:** a module can call `JdbcClient` outside (it would see no rows, but write attempts are possible) | **Enforced:** the handle exists only in the call | Not enforced (self-calls skip the aspect) |
| API free of Spring/JDBC types | Yes | Yes | No (annotation of Spring) |
| Effort | Low | Medium (small wrapper over `JdbcClient` in `platform.internal`) | Low |
| Testability | Medium | High (handle can be checked) | Low |
| **Recommendation** | | **V2** | |

V2 signatures (proposal):

```text
platform.api.Storage
  <T> T inOrganization(OrganizationId organization, Access access, Work<T> work)
  <T> T inPlatform(Access access, Work<T> work)
  <T> T createOrganization(OrganizationId newOrganization, Work<?> inNewOrganization, Work<T> inPlatform)
platform.api.OrganizationId own value type of platform.api (not of organization.api: D-109)
platform.api.Access         READ_ONLY | READ_WRITE
platform.api.Work<T>        T run(StorageSession session)
platform.api.StorageSession query(..), queryOne(..), update(..) → int, context() → Context
platform.api.Row            getString(name), getUuid(name), getLong(name), getInstant(name) …
platform.api.StorageException (sealed)
  Unavailable   — class 08; 57P01, 57P02, 57P03 (restart, shutdown); pool waiting time,
                  recognised by the exception type of HikariCP (it may carry no SQLSTATE)   → 503
  Timeout       — 57014 (statement), 55P03 (lock), 25P03 (idle in transaction),
                  25P04 (transaction_timeout)                                               → 503
  Conflict      — 40P01, 40001; 23505 (the module decides 409 or 503)
  NotPermitted  — 42501 (must never happen: alert, 500)
  StorageFull   — 53100 (disk full); "no partition of relation found for row" recognised by
                  the message and the relation, not by 23514 alone (23514 is every CHECK
                  violation and is otherwise a data error)                                   (part 7, F1 levels)
```

Error mapping is part of part 3. HTTP codes are applied by the web layer later; part 3 tests check the exception types.

## B9. P3-6: passwords into PostgreSQL

| Topic | What happens | Fact or assumption |
|---|---|---|
| Storage | With `password_encryption = scram-sha-256`, the server stores a SCRAM verifier, not the password | Mechanism Documented; default value in 18 NOT VERIFIED today, so it is set explicitly in the setup |
| Plain password in `CREATE/ALTER ROLE … PASSWORD 'x'` | "Transmitted to the server in cleartext, and it might also be logged in the client's command history or the server log" | Documented |
| Verifier sent instead | "If the presented password string is already … SCRAM-encrypted …, then it is stored as-is" | Documented |
| Sign-in of the server (pgjdbc) | SCRAM-SHA-256 handshake; the password itself is not sent | Mechanism of SCRAM; behavior of pgjdbc NOT VERIFIED |
| Application secret | The file of D-105; not related to the database storage | — |

**Storing a hash does not protect the transport, and SCRAM sign-in does not protect the setup SQL.** These are separate.

| Procedure | Plain password in SQL | Log, history | Process arguments, environment | Repeatable | Effort |
|---|---|---|---|---|---|
| **P-A: small Java setup step that reads the secret file, computes the SCRAM verifier and sends `ALTER ROLE … PASSWORD '<verifier>'`** (with `PGConnection.alterUserPassword` if it exists in 42.7.15, otherwise own code following RFC 7677) | No | No plain value | None | Yes | Small |
| P-B: `\password <role>` in `psql` inside the container | No (psql computes the verifier) | Prompt, not in history | None | No (manual) | None |
| P-C: plain SQL read from a file through stdin, with `log_statement = none` | **Yes** | A failed statement may be logged | None | Yes | None |
| Never | `psql -c "… PASSWORD …"` (argument), `POSTGRES_PASSWORD` (environment) | | | | |

**Recommendation: P-A; P-B as a manual fallback in M1.** P-A computes the verifier **on the computer** from the secret file and sends only `ALTER ROLE … PASSWORD 'SCRAM-SHA-256$…'` through `docker exec -i … psql -U postgres` on standard input (the socket inside the container; no host connection to that socket, see §B10 C). The verifier is not secret in the sense of a password, but it is still not written to a log or the repository. Rotation: the same procedure with a new file; then the server restarts. Old connections stay valid until the pool replaces them, so the restart is part of the procedure.

## B10. P3-7: TLS for the local database connection

| | A: TLS required (`sslmode=verify-full`) | **B: written M1 exception for loopback only** | C: Unix socket | D: TLS without check (`sslmode=require`) |
|---|---|---|---|---|
| Reading the traffic | Needs root on the computer, where the secret files are open anyway | Same | Same | Same |
| Fake database on the port (port taken before the container starts) | Refused by the certificate | The server would sign in to it. **A fake server can ask for the plain password** (cleartext or MD5 method); with `sslmode=disable` the driver answers unless it refuses methods weaker than SCRAM on the client side. Whether pgjdbc 42.7.15 has such an option is **NOT VERIFIED**. Impact: the application password is disclosed | — | **Not refused** |
| Certificate lifecycle | Server certificate of PostgreSQL per run (like D-90) and its file rules | None | None | Certificate without value |
| Complexity | Medium: address parameters are refused today (part 2), so the TLS settings go through data source properties | Low | **High and unsafe:** pgjdbc needs junixsocket; the socket inside the container uses trust sign-in (L-3, image documentation), so mounting it on the computer would give administrator access without a password | Low |
| Test | AT with a certificate | Check of the address only | — | — |
| Later (D-35) | Required anyway | Ends there | Not usable remotely | Not enough |
| NFR-SEC-001 | Met | **Not met: an exception** | Not "traffic" over a network, but needs an interpretation | Formally met, without value |
| Recommendation | Required from the pilot or any remote database | **For M1** | No | No |

Conditions of the exception, if the Product Owner gives it:

1. Valid only for M1 on the developer computer, with the database at `127.0.0.1:5442` (D-81).
2. The server refuses every other database host while the exception holds (C-15; test in AT-201).
3. `sslmode=disable` is set explicitly, so the behavior is known (`prefer` would depend on the server).
4. Strong random passwords and SCRAM-SHA-256 on the server (§B9). **Against a fake server this is not enough:** in addition, either the driver refuses every method other than SCRAM (if pgjdbc offers it; NOT VERIFIED), or the server checks before connecting that port 5442 belongs to the Compose container. If neither is possible, the remaining risk (password disclosure to a local process that took the port) is shown to the Product Owner together with variant A.
5. Never valid for a pilot, a hosted server, or a database on another computer.
6. It ends with the decision on D-35, or at the latest when the pilot is prepared, whichever comes first.
7. The text of NFR-SEC-001 is not changed. The exception is a decision in the register.

## B11. P3-8, P3-9, P3-10: files, image, resources

### B11.1 Change files

| Item | Owner and rights |
|---|---|
| Files in the repository (`database/changes/…`, path proposed) | Owned by the developer; readable for the migration user (variant A: group `classguard`, mode 640 or 644, no secret inside); never writable for the migration user |
| Objects they create | Owner: migration role (D-95), also in the part 3 tests: applied after `SET SESSION AUTHORIZATION <migration test role>` in the temporary instance (no secret needed), from part 4 only by the migration program |
| Liquibase journal (from part 4) | Owned by the migration role in schema `app` |

### B11.2 Image (P3-9)

| Item | Proposal |
|---|---|
| Version | 18.7, the current minor of 18 (postgresql.org) |
| Digest | After the pull (permission needed): `postgres:18.7@sha256:<index digest>`. Pin the multi-platform index digest, not the digest of one platform. The same value in `compose.yaml` and in the tests |
| Reproducibility | A digest cannot move; a tag can |
| Weakness scan | Not chosen (part 9). NOT VERIFIED |
| Updates | A new minor of 18: new digest and the tests again. Within the same line no new decision is needed (readiness §3 rule); the digest change is entered in the changelog |
| Going back | The earlier digest stays in the changelog. A minor change keeps the storage format of the volume (rule of the PostgreSQL project, not read again today) |
| Local | The development volume is never used by tests |

### B11.3 Memory (P3-10)

| | None | **1 GiB per container** | 512 MiB |
|---|---|---|---|
| With 7.5 GiB, about 3 GiB free, swap used | A runaway query can push the computer into swap | Defaults of PostgreSQL (`shared_buffers` 128 MB) fit easily; development and one test container: 2 GiB at most | Can be tight while the test instance and Gradle run together |
| Risk of unstable tests | Low | Low | Medium |
| **Recommendation** | | **1 GiB** (`mem_limit: 1g` in Compose; the same for the test container); no processor limit | |

## B12. P3-13: guard for `spring.datasource.*` and `spring.sql.init.*`

| Threat | Bypass paths | Guard | Test | Expected |
|---|---|---|---|---|
| A second connection or other credentials through `spring.datasource.*` | Environment (`SPRING_DATASOURCE_URL`, relaxed binding), command argument, `-D`, `spring.application.json`, added file, `spring.config.import` (also `configtree:`) | Refuse every key with the prefix `spring.datasource.` from any enumerable property source, with the normalization of part 2 | One case per source | Start refused; key named, value not |
| SQL files run at start (`schema.sql`, `data.sql`) | `spring.sql.init.mode=always` from any source | Refuse the prefix `spring.sql.init.`; no `schema.sql` or `data.sql` in the resources (build check) | Same | Same |
| Liquibase or Flyway keys | `spring.liquibase.*`, `spring.flyway.*` | Refuse both prefixes (their modules are never present, so the keys would do nothing; refusing them makes this visible) | Same | Same |
| A second data source | Auto-configuration | Own `DataSource` bean; auto-configuration then backs off (Documented) | Context test: exactly one `DataSource` (ours), one transaction manager, `JdbcClient` available | Pass |
| Disabling too much | Excluding the whole data source auto-configuration could also remove the transaction manager | **Do not exclude** auto-configurations; rely on the back-off and the context test | Context test | Pass |
| Property sources that cannot be listed | Not enumerable sources (for example JNDI, random values) | Not used; documented limit | — | — |

## B13. Operability values for M1 (second check)

| Setting | Default (HikariCP README / pgjdbc) | **Proposal** | Reason |
|---|---|---|---|
| Pool size | 10 | **5, fixed** (minimum idle not set) | The README recommends a fixed pool. One developer; PostgreSQL default 100 connections; memory per connection. Provisional: measured with the overload test of part 8 (D-58) and in part 9 |
| Waiting time for a connection | 30 s | **5 s** → `StorageException.Unavailable` | A request must not wait 30 s. Shorter than any client time limit. Provisional |
| Validation time | 5 s | **2 s** | Must be shorter than the waiting time |
| Idle time | 10 min | Not used (fixed pool) | — |
| Maximum life | 30 min | **30 min** (default) | No limit of the infrastructure exists locally. Part A's reason ("shorter than any limit of the server") was wrong |
| Keepalive | 2 min | **2 min** (default) | Finds broken connections after a restart of the database |
| Leak detection | 0 | **20 s in tests only** | Longer than the longest transaction (15 s); only a log entry |
| Start failure | 1 | **1** (default) | The pool tries one connection at start; failure stops the start. pgjdbc `connectTimeout` **5 s**; HikariCP sets the `loginTimeout` from its waiting time (5 s), which bounds the whole login, so the start ends within about 5 to 10 s; AT-201 allows 10 s |
| Socket time | 0 (none) | **30 s** | A dead connection is noticed; longer than any allowed statement |
| Statement, lock, idle-in-transaction, transaction limits | none | 5 s, 2 s, 10 s, 15 s **on the application role** | Bounded work also if the program forgets a limit |
| Transaction time (B-STORE) | — | 10 s | Below the role limit |
| Restart of the database | — | Broken connections are dropped; requests during the restart fail with `Unavailable`; then normal | Optional test (AT-201 e) |
| Health, readiness, liveness | — | **Part 5** (`/health`, D-96). Part 3 provides only an internal "storage reachable" call | Part boundary |
| Graceful stop | Enabled by default (Documented) | Phase time limit **10 s**, set explicitly (default not stated in the page read) | Known behavior |
| Logs | — | Storage errors with SQLSTATE and the kind, never the SQL parameters or a secret; structured logging is part 6 | Part boundary |
| Metrics | — | Part 6 | — |

## B14. Threat model of part 3

Likelihood is for the developer computer in M1. Levels: Critical = isolation of organizations or all data lost, likely; High = the same effect, possible; Medium = a limited effect, or a large effect that is unlikely; Low = small effect, or very unlikely.

| No. | Threat | Surface | Impact | Likelihood | Mitigation | Remaining | Level | Phase |
|---|---|---|---|---|---|---|---|---|
| T3-1 | Theft of the application credential | Secret file, memory of the server | Reads and writes within any context the server can open | Low | D-105/D-113 rules; no environment or argument | `String` in memory (R-6) | Medium | Part 3 |
| T3-2 | Exposure of the migration credential | Server configuration today | Owner of all tables: switch off forced rules, read every organization | Medium until P3-3 and P3-11 | P3-3 (part 3), P3-11 A (part 4) | Same user before part 4 | **High** | Parts 3, 4 |
| T3-3 | Rights escalation through roles | Memberships, `SET ROLE` | Owner or bypass rights | Low | §B4.2; memberships only in their part; AT-200 (e), AT-107 | Migration `SET TRUE` on the partition owner (known) | Medium | Part 3 |
| T3-4 | `PUBLIC` rights | Database, functions | Any role connects, creates temporary objects, runs functions | Medium (default) | §B4.3 | — | Medium | Part 3 |
| T3-5 | Bypass of row rules | Owner, `BYPASSRLS`, definer functions | Isolation broken | Low | §B4.4; `FORCE`; tests AT-200 (b–d) | Taken-over server process (AR-23, known) | **High** (effect) | Parts 3, 7, 8 |
| T3-6 | SQL injection | Every query | Data of the present context | Low | Parameters only; B-STORE handle; application account without structure rights | Context data | Medium | Part 3 on |
| T3-7 | Connection exhaustion | Pool | Service unavailable | Medium | Pool limit, waiting time, statement limits; AT-204 | Denial of service is possible | Low | Part 3 |
| T3-8 | Fake database | Port 5442 | SCRAM exchange with an attacker; offline guessing | Low | §B10 conditions; strong random passwords | Local only | Low | Part 3 |
| T3-9 | Symbolic link to a secret file | Secret path | Reading another file | Low | D-113, PASS in part 2 | — | Low | Done |
| T3-10 | Bypass of the file owner check | `user.name` | Wrong owner accepted | Low | Numeric UID (part 1 review) | — | Low | Done |
| T3-11 | Password in logs | Setup SQL, server log | Plain password readable | Medium without §B9 | P-A; `log_statement = none` | Failed statement with P-C | Medium | Part 3 |
| T3-12 | Password in process arguments | `psql -c`, CLI | Visible to every user | Low | Forbidden (§B9; D-105) | — | Low | Part 3 |
| T3-13 | Migration without permission | Liquibase in the server class path | Structure changed at start | Low in part 3, medium from part 4 | R3-5; class path check; C-14 | — | Medium | Parts 3, 4 |
| T3-14 | Application account changes the structure | `CREATE`, `ALTER`, `DROP`, `TRUNCATE` | Structure or data destroyed | Low | No ownership, no `CREATE`; AT-203 | — | Low | Part 3 |
| T3-15 | Replay after a restore (old credentials, revocations lost) | Backup | Revoked access valid again | None in M1 (no backup) | Restore generation and reconciliation (backup review) | Pilot | **Deferred** (pilot) | Pilot |

**Critical:** none in part 3. **High:** T3-2, T3-5. **Deferred:** T3-15.

## B15. Implementation order of part 3

```mermaid
flowchart TD
    D["0. PO decisions (§B17) and permission to start"] --> C1["1. Dependencies (P3-4)"]
    D --> C2["2. Configuration: application account only; loopback only (P3-3, C-15)"]
    D --> C13["13. Setup step and change files 1, 2 (P3-6, P3-8)"]
    C2 --> C3["3. Secret delivery to the pool"]
    C1 --> C4["4. DataSource (own bean)"]
    C3 --> C4
    C4 --> C5["5. Pool settings (§B13)"]
    C5 --> C6["6. Transaction manager"]
    C6 --> C7["7. B-STORE V2 (§B8)"]
    C7 --> C8["8. Error mapping"]
    C7 --> C9["9. Internal storage-reachable call (for part 5)"]
    C1 --> C10["10. ArchUnit R3-1 to R3-6 and guard P3-13"]
    C13 --> C11["11. Integration tests AT-200 to AT-205"]
    C8 --> C11
    C11 --> C12["12. Security tests and AT-193"]
```

| No. | Component | Needs | Input | Output | Acceptance | Test | Going back |
|---|---|---|---|---|---|---|---|
| 1 | Dependencies | P3-4 (P3-4b, P3-5) | BOM 4.2.1 | Build with the starter and the driver | Build passes; list of transitive libraries written | `./gradlew dependencies` | Remove the lines |
| 2 | Configuration | P3-3, P3-7, P3-13 | Part 2 code | Only the application account; host loopback only; guard of §B12 | AT-194 to AT-198 still PASS; new cases | Unit and start tests | Revert the files |
| 3 | Secret delivery | 2 | Secret file | Password given to the pool only at creation | No secret in output | AT-198 method | Revert |
| 4 | DataSource | 1, 3 | Configuration | One own bean | Context test (§B12) | Context test | Revert |
| 5 | Pool | 4 | §B13 values | Settings | Values read back in a test | Unit | Revert |
| 6 | Transaction manager | 4 | — | One manager | Context test | Context test | Revert |
| 7 | B-STORE | 6, P3-12 | §B8 | Contract and implementation | AT-200 (b, c1, f) | Integration | Revert |
| 8 | Error mapping | 7 | SQLSTATE | `StorageException` kinds | AT-201, AT-202, AT-204 | Integration | Revert |
| 9 | Storage reachable | 7 | — | Internal call, no route | Used by part 5 | Integration | Revert |
| 10 | Architecture rules | 1 | R3-1 to R3-6 | ArchUnit rules with breaking fixtures | All PASS | ArchUnit | Revert |
| 11 | Integration tests | 8, 13, P3-5, P3-9 | Temporary instance | AT-200 to AT-205 | §B16 | JUnit | Container removed |
| 12 | Security tests, AT-193 | 11, P3-1 | §11, §B16 | Results per NV point | AT-193 PASS rule | Experiments | Container removed |
| 13 | Setup and change files | P3-6, P3-8, D-98 | §B4 | Repeatable setup; files 1 and 2 | Runs twice on an empty instance with the same result | Integration | New instance |

Can run side by side (as work, not as Gradle runs): 10 beside 2–6; 13 beside 1–6. Gradle builds and tests always run **one at a time**. Suggested order for one developer with an AI assistant: 0 → 1 → 2 → 3 → 4 → 5 → 6 → 10 → 13 → 7 → 8 → 9 → 11 → 12, with one full `./gradlew cleanTest build` at the end.

## B16. Acceptance criteria of part 3 (binary; no part 4 content)

| Category | No. | Criterion (PASS only with evidence) |
|---|---|---|
| PostgreSQL lifecycle | K-1 | Every test instance is a new container of the pinned digest; after the run, no container and no volume with the test label remains |
| | K-2 | The development volume, the host clusters on 5432 and 5433, and other containers are untouched (list before and after) |
| Credentials | K-3 | The server configuration has no migration key; a migration key given to the server is refused |
| | K-4 | No secret in any log, error, test report, process argument or environment of the server (AT-198 method over all part 3 tests) |
| | K-5 | Passwords are set by the procedure chosen in P3-6; no plain password is in a log of the instance (search of the log) |
| Connection | K-6 | AT-200 (a) PASS |
| | K-7 | AT-201 (a, b) and AT-202 PASS; the start ends within 10 s |
| | K-8 | A database host other than loopback is refused (if P3-7 B) |
| Pool | K-9 | AT-204 PASS (storage level) |
| Transactions | K-10 | AT-200 (b), (c1), (c2), (f) PASS |
| Roles | K-11 | AT-200 (d), (e) and AT-203 PASS; attributes, memberships and rights equal §B4 and §10 (part of AT-107, part of AT-180) |
| | K-12 | The setup runs twice on an empty instance with the same result |
| Separation of migration | K-13 | `runtimeClasspath` has no Liquibase; ArchUnit R3-5 PASS |
| Module bounds | K-14 | R3-1 to R3-6 PASS, each rule with a breaking fixture |
| Health | K-15 | The internal storage-reachable call answers "reachable" and "not reachable" correctly (no route; `/health` is part 5) |
| Security tests | K-16 | AT-193 PASS by the rule of §11.1 |
| Failure | K-17 | AT-201 and AT-202 messages name the key and the reason, never a value |
| Whole build | K-18 | `./gradlew cleanTest build` once, in one process: all tests PASS, 0 skipped |
| Test mark | K-19 | The setup can set the test mark (readiness §1 part 3) |

Not criteria of part 3: the migration program, the start check of the structure version (part 4); `/health` (part 5); logging and metrics (part 6).

## B17. AT-193 and AT-200 to AT-205 (second check)

### B17.1 AT-193 per point (actual result of every point: `NOT RUN`)

| Point | Feature | Fact or hypothesis | Mandatory | Effect if refuted |
|---|---|---|---|---|
| NV-1 | Owner needed for `ATTACH PARTITION` | Hypothesis (read from a summary only) | Yes | Function 1 changes |
| NV-2 | `DETACH … CONCURRENTLY` in a transaction or function | Hypothesis | Yes | Lock plan of function 2 |
| NV-3 | Owner of a part made in a definer function | Hypothesis ("normally the role that executed") | Yes | Function 1 sets the owner |
| NV-4 | Rights and rules on direct access to a part | Hypothesis | Yes | Rights of parts |
| NV-5 | Proof value of an undone probe write | Hypothesis; free disk space never proven | Yes | Readiness check of parts |
| NV-6 | Liquibase with `SET LOCAL ROLE` | Hypothesis; **the main risk: Liquibase may write its journal in the same transaction, then as the partition owner** | Yes (P3-4b); otherwise before part 7 | Separate step for audit objects |
| NV-8 | Giving a function to the function owner | Requirement Documented ("must be able to SET ROLE … CREATE privilege"); the trial confirms it on 18.7 | Yes | 5A-21 |
| NV-9 | Default rights and objects made in definer functions | Partly Documented ("only affected by the default privileges of the current role"); the definer case is a hypothesis | Yes | Rights set explicitly |
| NV-10 (a, b) | Roles belong to the instance; `pg_dump` has no roles | Documented behavior; trial on 18.7 | Yes | Restore plan |
| NV-10 (c) | A physical copy contains the roles | Hypothesis | **Optional:** needs a physical backup inside the container; does not affect part 3 or 7, only the restore (pilot) | Restore plan |

The difference between mandatory and optional: a point is mandatory when the design of part 7, or the setup of part 3, depends on its result. NV-10 (c) affects only the pilot.

### B17.2 SQL of AT-193 (test text; run only after P3-1, P3-9 and the permission to start)

Run as `postgres` inside the temporary container (`docker exec -i <container> psql -U postgres`), one database per point. Steps marked with a role run after `SET SESSION AUTHORIZATION <role>` and end with `RESET SESSION AUTHORIZATION`; preparation steps run as `postgres`. **Every expected error is checked one statement at a time; if `SET SESSION AUTHORIZATION` fails or `current_user` is not the expected role, the result of the point is invalid (FAIL), never CONFIRMED or REFUTED.** Reads of `pg_class` and `pg_proc` by name must return exactly one row. Role counts compare the exact expected names, not a number. Output: `session_user`, `current_user`, SQLSTATE and message (`\set VERBOSITY verbose`). NOT VERIFIED: that `SET SESSION AUTHORIZATION` to a `NOLOGIN` role is permitted for a superuser. If it is refused, the step runs through a `LOGIN` twin role `cgt_owner_l` that is a member of `cgt_owner` with `SET TRUE`, used only with `SET ROLE` as its last switch.

```sql
-- once per container
CREATE ROLE cgt_owner NOLOGIN;
CREATE ROLE cgt_maint LOGIN NOINHERIT CONNECTION LIMIT 2;
CREATE ROLE cgt_migr  LOGIN;
CREATE ROLE cgt_app   LOGIN;
CREATE ROLE cgt_fnown NOLOGIN BYPASSRLS;

-- per point N: base objects
CREATE DATABASE cgt_nvN;
\c cgt_nvN
REVOKE CONNECT, TEMPORARY ON DATABASE cgt_nvN FROM PUBLIC;
GRANT CONNECT ON DATABASE cgt_nvN TO cgt_app, cgt_maint, cgt_migr;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
CREATE SCHEMA cgt_audit AUTHORIZATION cgt_owner;
CREATE SCHEMA cgt_app   AUTHORIZATION cgt_migr;
GRANT USAGE ON SCHEMA cgt_audit TO cgt_app, cgt_maint;
SET SESSION AUTHORIZATION cgt_owner;
CREATE TABLE cgt_audit.rec (org uuid NOT NULL, at timestamptz NOT NULL, pos bigint NOT NULL)
  PARTITION BY RANGE (at);
ALTER TABLE cgt_audit.rec ENABLE ROW LEVEL SECURITY;
ALTER TABLE cgt_audit.rec FORCE ROW LEVEL SECURITY;
CREATE POLICY rec_org ON cgt_audit.rec
  USING      (org = nullif(current_setting('cgt.org', true), '')::uuid)
  WITH CHECK (org = nullif(current_setting('cgt.org', true), '')::uuid);
GRANT SELECT, INSERT ON cgt_audit.rec TO cgt_app;
CREATE TABLE cgt_audit.p_a (LIKE cgt_audit.rec);
ALTER TABLE cgt_audit.p_a ADD CHECK (at >= '2027-01-01' AND at < '2027-02-01');
RESET SESSION AUTHORIZATION;

-- NV-1 (a) expected: success
SET SESSION AUTHORIZATION cgt_owner;
ALTER TABLE cgt_audit.rec ATTACH PARTITION cgt_audit.p_a FOR VALUES FROM ('2027-01-01') TO ('2027-02-01');
RESET SESSION AUTHORIZATION;
-- NV-1 (b), (c)
CREATE SCHEMA cgt_scratch;
GRANT USAGE, CREATE ON SCHEMA cgt_scratch TO cgt_app;
GRANT USAGE ON SCHEMA cgt_scratch TO cgt_owner;
SET SESSION AUTHORIZATION cgt_app;
CREATE TABLE cgt_scratch.p_b (LIKE cgt_audit.rec);
RESET SESSION AUTHORIZATION;
SET SESSION AUTHORIZATION cgt_owner;   -- (b) expected: 42501 "must be owner of table p_b"
ALTER TABLE cgt_audit.rec ATTACH PARTITION cgt_scratch.p_b FOR VALUES FROM ('2027-02-01') TO ('2027-03-01');
RESET SESSION AUTHORIZATION;
SET SESSION AUTHORIZATION cgt_app;     -- (c) expected: 42501 "must be owner of table rec"
ALTER TABLE cgt_audit.rec ATTACH PARTITION cgt_scratch.p_b FOR VALUES FROM ('2027-02-01') TO ('2027-03-01');
RESET SESSION AUTHORIZATION;

-- NV-2 (database cgt_nv2, p_a attached as in NV-1 a)
SET SESSION AUTHORIZATION cgt_owner;
BEGIN;                                  -- (a) expected: 25001
ALTER TABLE cgt_audit.rec DETACH PARTITION cgt_audit.p_a CONCURRENTLY;
ROLLBACK;
CREATE FUNCTION cgt_audit.det() RETURNS void LANGUAGE plpgsql AS
  $$ BEGIN ALTER TABLE cgt_audit.rec DETACH PARTITION cgt_audit.p_a CONCURRENTLY; END $$;
SELECT cgt_audit.det();                 -- (b) expected: 25001
ALTER TABLE cgt_audit.rec DETACH PARTITION cgt_audit.p_a CONCURRENTLY;  -- (c) control, autocommit: success
RESET SESSION AUTHORIZATION;

-- NV-3 (database cgt_nv3)
SET SESSION AUTHORIZATION cgt_owner;
CREATE FUNCTION cgt_audit.mk(p_from date) RETURNS void LANGUAGE plpgsql SECURITY DEFINER
  SET search_path = pg_catalog, cgt_audit, pg_temp AS $$
DECLARE n text := 'p_' || to_char(p_from, 'YYYY_MM');
        t date := (p_from + interval '1 month')::date;
BEGIN
  EXECUTE format('CREATE TABLE cgt_audit.%I (LIKE cgt_audit.rec)', n);
  EXECUTE format('ALTER TABLE cgt_audit.%I ADD CHECK (at >= %L AND at < %L)', n, p_from, t);
  EXECUTE format('ALTER TABLE cgt_audit.%I ENABLE ROW LEVEL SECURITY', n);
  EXECUTE format('ALTER TABLE cgt_audit.%I FORCE ROW LEVEL SECURITY', n);
  EXECUTE format('ALTER TABLE cgt_audit.rec ATTACH PARTITION cgt_audit.%I FOR VALUES FROM (%L) TO (%L)', n, p_from, t);
END $$;
REVOKE EXECUTE ON FUNCTION cgt_audit.mk(date) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION cgt_audit.mk(date) TO cgt_maint;
RESET SESSION AUTHORIZATION;
SET SESSION AUTHORIZATION cgt_maint;
SELECT cgt_audit.mk('2027-03-01');
RESET SESSION AUTHORIZATION;
SELECT r.rolname FROM pg_class c JOIN pg_roles r ON r.oid = c.relowner
 WHERE c.relname = 'p_2027_03';         -- expected: cgt_owner
-- (the date is an input only in the test; the product calculates it inside)

-- NV-4 (database cgt_nv4, p_a attached)
SET SESSION AUTHORIZATION cgt_owner;
BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-000000000001', true);
INSERT INTO cgt_audit.rec VALUES ('00000000-0000-0000-0000-000000000001', '2027-01-15', 1); COMMIT;
BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-000000000002', true);
INSERT INTO cgt_audit.rec VALUES ('00000000-0000-0000-0000-000000000002', '2027-01-16', 1); COMMIT;
RESET SESSION AUTHORIZATION;
SET SESSION AUTHORIZATION cgt_app;
SELECT count(*) FROM cgt_audit.p_a;     -- (a) expected: 42501 "permission denied for table p_a"
RESET SESSION AUTHORIZATION;
GRANT SELECT ON cgt_audit.p_a TO cgt_app;
SET SESSION AUTHORIZATION cgt_app;
BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-000000000001', true);
SELECT count(*) FROM cgt_audit.p_a;     -- (b) expected: 2 (rules of the parent not applied)
SELECT count(*) FROM cgt_audit.rec;     -- control: 1
COMMIT;
RESET SESSION AUTHORIZATION;
SET SESSION AUTHORIZATION cgt_owner;
ALTER TABLE cgt_audit.p_a ENABLE ROW LEVEL SECURITY;
ALTER TABLE cgt_audit.p_a FORCE ROW LEVEL SECURITY;
CREATE POLICY p_a_org ON cgt_audit.p_a USING (org = nullif(current_setting('cgt.org', true), '')::uuid);
RESET SESSION AUTHORIZATION;
SET SESSION AUTHORIZATION cgt_app;
BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-000000000001', true);
SELECT count(*) FROM cgt_audit.p_a;     -- (c) expected: 1
COMMIT;
RESET SESSION AUTHORIZATION;

-- NV-5 (database cgt_nv5, p_a attached, the test clock is a parameter)
SET SESSION AUTHORIZATION cgt_owner;
CREATE FUNCTION cgt_audit.probe(p_at timestamptz) RETURNS text LANGUAGE plpgsql
  SET search_path = pg_catalog, cgt_audit, pg_temp AS $$
BEGIN
  PERFORM set_config('cgt.org', '00000000-0000-0000-0000-0000000000ff', true);
  BEGIN
    INSERT INTO cgt_audit.rec VALUES ('00000000-0000-0000-0000-0000000000ff', p_at, -1);
    RAISE EXCEPTION 'cgt_probe_ok';
  EXCEPTION
    WHEN check_violation THEN RETURN 'not ready';                 -- 23514
    WHEN raise_exception THEN
      IF SQLERRM = 'cgt_probe_ok' THEN RETURN 'ready'; END IF;
      RAISE;
  END;
END $$;
SELECT cgt_audit.probe('2027-01-15');   -- (a) expected: ready
BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-0000000000ff', true);
SELECT count(*) FROM cgt_audit.rec WHERE pos = -1; COMMIT;   -- expected: 0
ALTER TABLE cgt_audit.rec DETACH PARTITION cgt_audit.p_a;
SELECT cgt_audit.probe('2027-01-15');   -- (b) expected: not ready
RESET SESSION AUTHORIZATION;
-- other errors propagate; any SQLSTATE other than 23514 or the probe signal = FAIL of the point

-- NV-8 (database cgt_nv8)
CREATE SCHEMA cgt_lookup AUTHORIZATION cgt_fnown;
GRANT USAGE, CREATE ON SCHEMA cgt_lookup TO cgt_migr;
SET SESSION AUTHORIZATION cgt_migr;
CREATE FUNCTION cgt_lookup.f() RETURNS int LANGUAGE sql AS 'SELECT 1';
ALTER FUNCTION cgt_lookup.f() OWNER TO cgt_fnown;   -- (a) expected: 42501 "must be able to SET ROLE"
RESET SESSION AUTHORIZATION;
GRANT cgt_fnown TO cgt_migr WITH INHERIT FALSE, SET TRUE;
SET SESSION AUTHORIZATION cgt_migr;
ALTER FUNCTION cgt_lookup.f() OWNER TO cgt_fnown;   -- (b) expected: success
RESET SESSION AUTHORIZATION;
SELECT r.rolname FROM pg_proc p JOIN pg_roles r ON r.oid = p.proowner WHERE p.proname = 'f';
REVOKE cgt_fnown FROM cgt_migr;         -- reset the membership for the next points

-- NV-9 (database cgt_nv9)
SET SESSION AUTHORIZATION cgt_owner;
ALTER DEFAULT PRIVILEGES IN SCHEMA cgt_audit GRANT SELECT ON TABLES TO cgt_app;
ALTER DEFAULT PRIVILEGES REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;      -- no IN SCHEMA
-- create cgt_audit.mk(date) again exactly as in NV-3, then:
GRANT EXECUTE ON FUNCTION cgt_audit.mk(date) TO cgt_maint;
CREATE FUNCTION cgt_audit.g() RETURNS int LANGUAGE sql AS 'SELECT 1';
RESET SESSION AUTHORIZATION;
SET SESSION AUTHORIZATION cgt_maint;
SELECT cgt_audit.mk('2027-04-01');
RESET SESSION AUTHORIZATION;
SELECT relacl FROM pg_class WHERE relname = 'p_2027_04';   -- expected: contains cgt_app=r/cgt_owner
SELECT proacl FROM pg_proc  WHERE proname = 'g';           -- expected: not NULL, no entry "=X/" for PUBLIC

-- NV-10 (database cgt_nv10)
CREATE DATABASE cgt_nv10b;
\c cgt_nv10b
SELECT count(*) FROM pg_roles WHERE rolname LIKE 'cgt\_%';   -- (a) expected: 5
```

```text
NV-10 (b), in the container shell:
  pg_dump -U postgres cgt_nv10 | grep -c 'CREATE ROLE'                                  expected: 0
  pg_dumpall -U postgres --roles-only --no-role-passwords | grep -c '^CREATE ROLE cgt_' expected: 5
NV-10 (c), optional: pg_basebackup into the container, start the copy on another port, count the roles
NV-6 (database cgt_nv6): GRANT cgt_owner TO cgt_migr WITH INHERIT FALSE, SET TRUE (revoked afterwards);
  password of cgt_migr set by P-A or P-B from a fake password file; Liquibase 5.0.5 library from a test,
  real login of cgt_migr over the published port, default schema and journal schema cgt_app,
  usage data off (property NOT VERIFIED). Change log (formatted SQL), variant 1a:
    --liquibase formatted sql
    --changeset cgt:1
    SET LOCAL ROLE cgt_owner;
    CREATE TABLE cgt_audit.t6 (id int);
    RESET ROLE;
    --changeset cgt:2
    CREATE TABLE cgt_app.t6_who AS SELECT current_user::text AS who;
  expected: owner of t6 = cgt_owner; owner of databasechangelog and databasechangeloglock = cgt_migr;
  t6_who.who = cgt_migr; a second run applies nothing.
  Variant 1b (new database): change set 1 without RESET ROLE. Records whether the journal row is written
  while the role is still cgt_owner (expected: failure 42501 on the journal, or a journal row with wrong
  rights). This tests the main risk; 1a tests the mitigated pattern.
Clean-up: docker rm -f -v <container>; docker ps -a --filter label=classguard.test=at193 -q is empty;
  the list of volumes equals the list before the run; the fake secret files are shredded.
```

### B17.3 AT-200 to AT-205 (connection, not AT-193)

| ID | Goal | Prerequisite and setup | Action | Expected | Failure condition | Clean-up | Evidence | Mandatory |
|---|---|---|---|---|---|---|---|---|
| AT-200 | Connection, context, roles | Temporary instance; setup (§B4); files 1 and 2 as the migration role | (a) start; (b) organization context, add and read; (c1) B-STORE without context; (c2) plain JDBC without context; (d) migration reads without context; (e) roles, memberships; (f) the defined switch, and any other | (a) starts; (b) own rows only; (c1) program error; (c2) 0 rows; (d) 0 rows; (e) equal to §B4.2; (f) switch works, any other is an error | Any other result | Container removed | Report, query output | Yes |
| AT-201 | Database not reachable | (a) nothing on the port; (b) wrong port; (c) host not loopback; (d) an address that does not answer (optional); (e) restart of the database while running (optional) | Start; for (e) a request during and after the restart | (a, b) start refused within 10 s; (c) refused by the check (P3-7 B); (d) refused after the connection time; (e) `Unavailable` during, normal after | No refusal, a hang, or a secret in output | — | Output, time | (a–c) yes |
| AT-202 | Wrong credentials | Wrong name; wrong password in the file | Start | Refused; SQLSTATE `28P01`; no secret in output | Start, or a secret in output | Container removed | Output search | Yes |
| AT-203 | Application changes no structure | Running | `CREATE TABLE`, `ALTER`, `DROP`, `TRUNCATE`, `CREATE` in `public`, temporary table | Each `42501` with the expected message | Any success | — | SQLSTATE per statement | Yes |
| AT-204 | Pool exhaustion | Pool of 5 | Hold 5 transactions; start a sixth | `StorageException.Unavailable` after 5 s; no hang; released connections usable again | Hang or another error | — | Time, type | **Yes** (storage level). The 503 of a route comes with the routes |
| AT-205 | Rotation | Running | Replace the file and the role password (§B9); restart | The new password works, the old one is refused | Old works or new fails | Container removed | Report | Optional (AT-199; AT-081 in part 8) |

AT-204 is **proposed** as mandatory (Part A: optional); decided by P3-2. Error mapping (component 8) is part of part 3, and exhaustion is threat T3-7.

## B18. Risk register (valid version)

| ID | Risk | Level | Handling | Phase |
|---|---|---|---|---|
| R-1 | Server can use the migration secret | High | P3-3, P3-11 | 3, 4 |
| R-2 | `PUBLIC` default rights | Medium | §B4.3 | 3 |
| R-3 | Migration bypasses rules through the function owner | Medium | Membership only from part 8 | 3, 8 |
| R-4 | Plain password in setup logs | Medium | P3-6 P-A | 3 |
| R-5 | Plain loopback traffic | Low locally, high for a pilot | P3-7 conditions | 3; pilot |
| R-6 | Password as `String` in memory | Low | Accepted | — |
| R-7 | Tests touch other data | Medium | K-1, K-2 | 3 |
| R-8 | NV points refuted | Medium | Design change before part 7 | 3, 7 |
| R-9 | Liquibase in the server (part 4) | Medium | C-14 (a), R3-5, K-13 | 3, 4 |
| R-10 | Work only on one computer | High (continuity) | Commit and push need the Product Owner | Any time |
| R-11 | Image tag moved | Low | Digest | 3 |
| R-12 | Ryuk with the Docker socket | Low | Only if P3-5 A | 3 |
| R-13 | NOT VERIFIED library facts (§B header) | Medium | Checked on the first day of part 3; a wrong fact changes the plan before code | 3 |
| R-14 | Liquibase journal written as the partition owner (NV-6) | Medium | Experiment; alternative design | 3, 7 |

## B19. Product Owner decisions (valid summary; replaces §14.4)

| ID | Question | Recommendation | Alternatives | Risk without the decision | Documents | PO needed |
|---|---|---|---|---|---|---|
| P3-0 | Acceptance of part 2 | **Entered as D-116** (explicit PO statement, §B2) | — | — | Register | Already given |
| D-98 | ADR-005 core | **B** (§B4.1) | A, C, D | Part 3 stays blocked | ADR records, `DATABASE_ARCHITECTURE.md` §3 | Yes |
| P3-1 | AT-193 specification (§11, §B17.1, §B17.2) and the row text with NV-8 to NV-10 | Accept | Revise | AT-193 cannot run | `ACCEPTANCE_TESTS.md` | Yes |
| P3-2 | AT-200 to AT-205; AT-204 mandatory, AT-205 optional | Accept | Other selection | No connection criteria | `ACCEPTANCE_TESTS.md` | Yes |
| P3-3 | Server with the application account only | Yes, in part 3 | Keep both | T3-2 | Code; AT-195, AT-196 cases | Yes |
| P3-4 | Starter JDBC and driver from the BOM | Yes | — | No connection | Build, readiness §3 | Yes |
| P3-4b | Liquibase in test scope for NV-6 | Yes | NV-6 in part 4 | NV-6 later | Build | Yes |
| P3-5 | Test instances | **A** (Testcontainers, `GenericContainer`, secret file) | B (own script) | No integration tests | Build | Yes |
| P3-6 | Passwords into PostgreSQL | **P-A**, P-B as fallback | P-C | T3-11 | Setup | Yes |
| P3-7 | TLS of the local database connection | **B** with the 7 conditions of §B10 | A | Contradiction C-4 stays | Register (exception) | Yes |
| P3-8 | Change files applied as the migration role in part 3 tests | Yes | — | Wrong owners | `DATABASE_ARCHITECTURE.md` §3.3 | Yes |
| P3-9 | Permission to pull `postgres:18.7` and run temporary containers; pin by digest | Yes | — | Nothing can be tried | `compose.yaml`, tests | Yes |
| P3-10 | Memory 1 GiB per container | Yes | None, 512 MiB | Swapping | `compose.yaml` | Yes |
| P3-11 | Separate system users (C-9) and stage of AT-121 (C-11) | **A** from part 4; AT-121 in part 4 | B as a written exception | T3-2 stays | `DATABASE_ARCHITECTURE.md`, `ACCEPTANCE_TESTS.md` | Yes (before part 4) |
| P3-12 | B-STORE contract | **V2** (§B8.2) | V1, V3 | Context errors | `BACKEND_ARCHITECTURE.md` | Yes |
| P3-13 | Guard of §B12 | Yes | — | Bypass of the configuration model | Code | Yes |
| P3-14 (new) | Partition maintenance `NOLOGIN` until part 7 | **PM-B** | PM-A (applies without an answer) | An unused credential | Readiness §1.1 | Yes |
| C-14 | Liquibase source set in part 4 | (a) | (b), (c) | R-9 | Readiness §1 part 4 | With part 4 |
| — | Permission to start part 3 | After the answers above | — | — | Register D-10 line | Yes |

## B20. Second independent review

A second independent reviewer (separate agent, read only, told not to take over the recommendations of round 1) checked Part B against the sources and the code.

It found 18 points: 4 high, 9 medium, 5 low.

**High**

- D-116, C-13 and §7h were described before they were written. They were written in the same round.
- NV-6 lacked the membership of `cgt_migr` and a password, and tested only the mitigated pattern.
- Docker rights are root-equivalent, so a taken-over developer process can become superuser (C-19).
- The basis of the TLS exception was wrong: a fake server can ask for the plain password.

**Medium**

- What PM-A needs in part 3.
- Read rights of retention and operator command (C-17).
- The migration membership is given early, and ADR-005 core §2.4 conflicts with it (C-18).
- B-STORE enforcement and the context of the connection.
- Error mapping.
- Relaxed binding in the guard.
- How P-A runs.
- Part A sections without pointers.
- Proof that a part is empty under forced rules (NV-11).

**Low**

- Test hazards.
- Start time.
- Detail of the tests.
- Paths of C-9.
- Wording.

All points are corrected in §B21 and in the sections named there. Open points stay open for the Product Owner (C-17, C-18, C-19, P3-14 to P3-17).

The reviewer confirmed:

- the SQL of NV-1, NV-2, NV-3, NV-4, NV-5, NV-8, NV-9 and NV-10;
- the `PUBLIC` model with both levels of `REVOKE`;
- that the Spring guard does not break the auto-configuration;
- that Liquibase stays out of the server class path in part 3;
- that D-103 is respected;
- the part bounds;
- the timing relations;
- that no status was set without authority, except D-116.

Result: `PHASE_04_M1_FINAL_READINESS_REPORT.md` §7h.


## B21. Corrections after the second independent review (valid over Part B)

| No. | Point | Correction |
|---|---|---|
| 1 | D-116, C-13, final readiness §7h were described before they were written | Written in the same round (CH-661 onward); the review saw the state before |
| 2 | NV-6 lacked the membership of `cgt_migr` and a password; it tested only the mitigated pattern | Corrected in §B17.2 (grant, password by P-A/P-B, variants 1a and 1b) |
| 3 | Docker rights are root-equivalent (C-19) | §B4.4 and §B6.1 corrected. **Additional proposal for P3-11 A:** the server runs as a user that is **not** in the group `docker` and has no `sudo`; Docker commands (Compose, tests) run as another user. The migration program runs code built by the developer, so a taken-over developer account can plant code in it: known limit, like AR-23. Both are shown to the Product Owner; not decided here |
| 4 | Fake database and plain password (§B10) | Corrected; remaining risk stated |
| 5 | If PM-A applies (no answer to P3-14), part 3 needs a third system user and secret, and `CONNECT` for the partition account | **P3-14 becomes a condition of part 3.** With PM-A, P3-11 is needed before part 3, §B6.2 gets the partition maintenance user, and K-20 is added: "the partition account exists with exactly the rights of `DATABASE_ARCHITECTURE.md` §3.1 for part 3". PM-B changes the conditions of D-72 and D-80 as well, not only D-71 §1.1 |
| 6 | **C-17 (new):** §B4.2 gives retention and operator command no right, but change file 1 gives them read (D-95; `DATABASE_ARCHITECTURE.md` §6) | Proposal: the read right is granted with `LOGIN` in part 8 (note on D-95, needs the Product Owner); until then file 1 grants read to the application only. **The only source for K-11 is §B4.2 plus this row;** §10 of Part A is history |
| 7 | **C-18 (new):** membership of migration in the partition owner in part 3 gives a right four parts early; ADR-005 core §2.4 says "No other role may create objects in `lookup` or `audit`", but migration must create lookups and give them to the function owner (`DATABASE_ARCHITECTURE.md` §3.4, NV-8) | Proposal: the membership in the partition owner from part 7 (in the AT-193 instance only from the start). The §2.4 sentence is changed to "except the migration role, which creates them and gives them to the owner" (needs the Product Owner with D-98) |
| 8 | V2 "enforced" was not true while R3-1 and R3-2 allowed `JdbcClient` and `ResultSet` in every `internal` package | R3-1 and R3-2 restricted to `uz.classguard.platform.internal.storage..`; module SQL is given as text to the handle; `set_config`, `SET`, transaction control refused (§B8.1); `OrganizationId` in `platform.api` |
| 9 | Error mapping | Corrected (§B8.2) |
| 10 | Guard: relaxed binding ignores `-` and `_` inside a name element (`spring.data-source.url`) | The guard compares names with Spring's own canonical form (`ConfigurationPropertyName.adapt`, `isAncestorOf`), not with a simple prefix; test cases with `-` and `_`; `spring.transaction.*` and `spring.jdbc.*` refused as well. **K-21:** the guard of §B12 PASS for every source and spelling; **K-22:** exactly one `DataSource` (ours) and one transaction manager in the context |
| 11 | P-A could not use the socket from the computer | Corrected (§B9) |
| 12 | Part A sections without pointers | Banner and pointers added |
| 13 | **NV-11 (new, mandatory before part 7):** function 2 must prove that a part is empty, but as the owner under forced rules a `count(*)` without context returns 0 | Experiment: under the partition owner, `SET row_security = off` and the count: expected an error ("query would be affected by row-level security policy"), not 0. Design consequence: emptiness is proven by a method that cannot be filtered (for example a definer function owned by a role with an exception on the AT-107 list, or a count per organization over all organizations). Until NV-11 has run, function 2 is not built |
| 14 | Test hazards (step abort, role counts, one row, per-database default rights, `public` schema) | Corrected (§B17.2, §B4.3) |
| 15 | Start time | Corrected (§B13); AT-204 holds the 5 transactions for less than 10 s (below `idle_in_transaction_session_timeout`) and accepts 5 s ± 1 s |
| 16 | AT-203 messages; AT-201 (c) depends on P3-7 B; AT-200 (c2) account; (f) "any other"; graph node 12 | AT-203 expected messages: "permission denied for schema", "must be owner of table", "permission denied for table" (each statement its own). AT-201 (c) is mandatory only if P3-7 B. AT-200 (c2) as the application account. AT-200 (f) "any other" = a second organization context, or platform → organization. AT-193 (node 12) needs only P3-1, P3-9 and the permission to start, and may run first |
| 17 | C-9 documents to change | With variant A also `SECURITY_ARCHITECTURE.md` §6.2 (place of the secrets). The paths of §B6.2 are proposals; the present local path stays `~/.config/classguard/local-secrets/` for the application |
| 18 | "AT-204 is now mandatory" read like a decision | Corrected to "proposed" |

**New contradictions:**

| ID | Class | PO needed |
|---|---|---|
| C-17 | PRODUCT OWNER DECISION REQUIRED (note on D-95) | Yes |
| C-18 | PRODUCT OWNER DECISION REQUIRED (with D-98) | Yes |
| C-19 Docker rights equal root; the server user may have them | PRODUCT OWNER DECISION REQUIRED (with P3-11) | Yes |

**Changes to the decision list of §B19:**

- P3-14 is now a condition of part 3.
- New P3-15: separation of Docker rights from the server user (proposal under item 3).
- New P3-16: retention and operator command get read on file 1 only with `LOGIN` (C-17).
- New P3-17: migration membership in the partition owner from part 7, and the §2.4 wording (C-18).
- New NV-11: function 2 needs proof that a part is empty.

---

# Part C — Security closure and implementation gate (third round, 2026-12-24)

| Field | Value |
|---|---|
| Source | Instruction "M1 Part 3 — Security Closure, Final Architecture Validation and Implementation Gate" (2026-12-24) |
| Status | **READY FOR PRODUCT OWNER DECISION.** Part C is valid over Parts A and B where it differs. All recommendations are `PROPOSED`. D-98 and P3-1 to P3-17 are not decided. |
| Not done | No code, no Docker command, no image, container, database, role, migration, dependency, or secret. |
| Checked on the computer (read only) | • The developer user is in the groups `sudo`, `docker` and `adm`.<br>• `/var/run/docker.sock` is `root:docker 660`.<br>• Docker runs as root: no rootless socket exists.<br>• `net.ipv4.ip_unprivileged_port_start` = 1024, so a port below 1024 can only be opened with root rights.<br>• systemd 255.<br>• `server/scripts/run-local.sh` (part 1) runs the server as the developer user, so **today the server process has Docker rights.** |
| Read in documentation (2026-12-24) | **Docker:**<br>• "The `docker` group grants root-level privileges to the user" (linux-postinstall);<br>• "only trusted users should be allowed to control your Docker daemon"; a container with the host `/` mounted "can alter your host filesystem without any restriction" (engine/security);<br>• rootless mode runs "the Docker daemon and containers inside a user namespace".<br>**pgjdbc** (use, ssl pages):<br>• `sslmode` `verify-full` "will validate that the certificate is correct" and checks the host name;<br>• `sslrootcert` is a PEM file;<br>• `channelBinding` (`require`, `prefer`, `disable`) is "only supported over SSL connections … using the SCRAM authentication method";<br>• `requireAuth` is a "comma-separated list of acceptable authentication methods", and `!password` refuses cleartext. **The driver version that brought `requireAuth` and `channelBinding` is not stated.**<br>**systemd.exec:** `User=`, `SupplementaryGroups=`, `NoNewPrivileges=` ("can never gain new privileges through `execve()`"). |
| Not read today (DNS failure for postgresql.org) | Key file rules of `ssl-tcp`; SCRAM and channel binding (`sasl-authentication`); `row_security`; libpq `require_auth`. They stay **NOT VERIFIED** and are checked before use. |

## C1. C-19: Docker privilege escalation

### C1.1 Threat model

| Question | Answer |
|---|---|
| 1. Real risk if the server user is in group `docker` | The Docker socket accepts every command from that group (Documented: root-level rights). A taken-over server process can then do two things.<br>(a) Run `docker exec <db> psql -U postgres`: the local socket inside the container uses trust sign-in (L-3, image documentation), so it becomes the **PostgreSQL superuser**. All row rules and all accounts are bypassed.<br>(b) Start a container with host `/` mounted, and so become **root on the computer**: it can read every secret file of every user, including migration and administrator.<br>**Impact: complete. Likelihood: it needs a first compromise of the server.** It is exactly the case AR-23 names, but it goes beyond it: AR-23 assumes the process can choose any organization; Docker rights give it everything. |
| 2. Without access to the socket | The process keeps only its own rights: the application account (within a context, no structure, no bypass) and its own files. A server compromise then stays limited to what AR-23 already accepts. |
| 3. Separate OS users for server and Docker administration | Yes: the server runs as a user **outside** the group `docker` and without `sudo`; the developer keeps both. |
| 4. Local development | §C1.3. |
| 5. systemd with its own user | Yes: a system unit with `User=classguard-server`, no `SupplementaryGroups=`, `NoNewPrivileges=true` (Documented). For M1, `sudo -u classguard-server` from the local runner gives the same separation without a unit. |
| 6. Trust boundary between database container and server | **Container management** (start, stop, `exec`, volumes) belongs to the developer, who is the administrator: trusted and root-equivalent. **The server runtime** reaches the database only over TCP, with the application account, and has no Docker, `sudo`, or administrator file. |
| 7. Does the test process need Docker? | Yes, with Testcontainers (P3-5 A) or a Docker script: it starts containers. So tests run as the developer, with fake secrets only. They are not the server runtime. |
| 8. Separating test and server rights | Tests: developer user, Docker rights, fake secrets in temporary developer directories, temporary containers. Local server runtime: `classguard-server`, no Docker, no `sudo`, real local secrets in its own directory. Later operation (D-35): no Docker rights for the server user at all. |

### C1.2 Variants (P3-15)

| | **DK-A: own server user without Docker and `sudo`** | DK-B: rootless Docker for the developer, server as developer | DK-C: developer leaves group `docker`, uses `sudo docker`; server as developer | DK-D: everything as one user (today) |
|---|---|---|---|---|
| Threat model: server taken over | No Docker, no `sudo`, no other user's files | **Still controls the rootless daemon**, so it is still superuser inside the database container; host root is no longer reachable | No socket; but same user as the one with `sudo`, so a cached `sudo` right or a planted command can be used later | Complete takeover |
| Boundary | OS user and group | User namespace only | Weak (same user) | None |
| Operation | Create one system user and one group; the runner uses `sudo -u` | Install and run rootless Docker | Type `sudo` for each Docker command | — |
| Local development | Slight: the runner asks for the `sudo` password at start | Moderate (different daemon) | Inconvenient | None |
| Testability | Test of the boundary: as `classguard-server`, `docker ps` must fail and `sudo -n true` must fail | Partly | Partly | — |
| Remaining risk | A compromise of the developer account is complete (the developer is the administrator; accepted). Escape from a container through the kernel is not covered | Database superuser reachable | High | Complete |
| **Recommendation** | **DK-A** | Optional addition later; not enough alone | No | Only with a written exception |

**P3-15 (proposal):** variant DK-A. The server runtime user `classguard-server`:

- is not in group `docker`;
- has no `sudo` right (not in group `sudo`, no `sudoers` entry);
- has no read or write right on `/var/run/docker.sock`;
- has a login shell `/usr/sbin/nologin`.

This changes the local runner of part 1 (`run-local.sh`). That is new contradiction **C-21**; the change needs the Product Owner (§C9).

## C2. Fake database and TLS (P3-7)

### C2.1 SCRAM and TLS do different jobs

| Mechanism | Proves | Does not prove |
|---|---|---|
| SCRAM-SHA-256 | That the client knows the password, without sending it. A server that does not know the stored verifier cannot produce a valid final message, so a careful client notices a fake server **after** the exchange (NOT VERIFIED that pgjdbc checks it; the library normally does) | The identity of the server **before** the client answers. A fake server can ask for another method (cleartext, MD5). SCRAM gives no protection of the data stream and, without channel binding, no protection against relaying |
| TLS with `verify-full` | The server holds a key whose certificate is signed by the trusted authority and names the address; this is checked **before** any authentication | Who the client is (SCRAM does that) |
| Channel binding (`SCRAM-SHA-256-PLUS`, `channelBinding=require`) | Ties the SCRAM exchange to this TLS connection; a relay fails | Only with TLS |
| `requireAuth=scram-sha-256` (pgjdbc) | The driver refuses cleartext and MD5 requests | The server identity; and it exists only from an unknown driver version (NOT VERIFIED for 42.7.15) |

### C2.2 Scenario: the real database is down and a local process opens 127.0.0.1:5442

| | **A: TLS `verify-full` + `channelBinding=require` + `requireAuth=scram-sha-256`** | B: Unix socket | C: no TLS, written exception (Part B) | **D: no TLS, privileged loopback port + `requireAuth=scram-sha-256`** |
|---|---|---|---|---|
| Fake server, unprivileged local process | **Refused before authentication:** it has no certificate of the run's authority (the key of the authority is deleted after signing, as D-90) | Refused if the socket directory belongs to the container user; the driver needs junixsocket; the container's local trust must be replaced by SCRAM | **Password given away** if it asks for cleartext; with `requireAuth` only an offline-guessing trace of a SCRAM exchange (useless against a random 256-bit password) | **The port cannot be opened:** below 1024 only root can open a port (checked: 1024); Docker's port helper runs as root and can |
| Fake server, local root or Docker user | Can read the keys anyway: game over in every variant | Same | Same | Same |
| MITM on loopback | Needs root; prevented by TLS and channel binding anyway | No network | Needs root | Needs root |
| Name spoofing | The address `127.0.0.1` is used, not a name; the certificate carries `IP:127.0.0.1` (pgjdbc check of IP names NOT VERIFIED, so also `DNS:localhost`) | — | — | — |
| Start order, retry | The container starts first; on failure the server refuses to start (§B13); no silent retry to another address | Same | Same | Same |
| Certificate lifecycle | New authority and server certificate for PostgreSQL per run (like D-90); key file readable only by the container's PostgreSQL user (rule of `ssl-tcp` NOT VERIFIED today) | None | None | None |
| Complexity | Medium: `ssl=on`, certificate mount, data source properties set by our code (address parameters stay refused) | High | Low | Low: port `127.0.0.1:543:5432` (number proposed) |
| Works with rootless Docker | Yes | — | Yes | **No** (a rootless helper cannot open a port below 1024) |
| NFR-SEC-001 | **Met; no exception needed** | Not network traffic; needs an interpretation | Exception | Exception |
| Later (D-35, pilot) | The same mechanism is required there | Not usable remotely | Ends | Ends |
| Depends on NOT VERIFIED facts | IP name check (fallback `localhost`); `channelBinding` in 42.7.15 (without it TLS still protects) | junixsocket | `requireAuth` | `requireAuth` (without it: protection only by the port rule) |

### C2.3 Recommendation and options for the Product Owner

The Part B recommendation (C: exception) is **withdrawn**. Its basis was wrong: a fake server can ask for the plain password.

| Option | Content | When |
|---|---|---|
| **P3-7 A (recommended)** | TLS for the database connection with `verify-full`, a test authority per run, `requireAuth=scram-sha-256`, `channelBinding=require` (both if present in 42.7.15), loopback only | Meets NFR-SEC-001 without an exception; the same mechanism as the pilot |
| P3-7 D | Written M1 exception: no TLS, PostgreSQL published on a privileged loopback port, `requireAuth=scram-sha-256` required (part 3 is blocked if 42.7.15 lacks it), random passwords, loopback only, rootful Docker only, never outside M1, ends with D-35 or at the pilot | If TLS is judged too costly for M1 |
| Not recommended | C (Part B), B | — |

Either way, a new test: **AT-206 (proposed)** checks that the server refuses the connection to a stand-in server that has a wrong certificate (A) or that asks for cleartext (D). It runs in the temporary instance with a fake listener started by the test.

## C3. P3-3 and P3-11: OS users (final model)

Users (names are proposals):

| User | Groups | Runs | Docker | `sudo` |
|---|---|---|---|---|
| Developer | `sudo`, `docker`, `classguard` | Build, tests (Testcontainers), Compose, setup | Yes | Yes |
| `classguard-server` | `classguard-server` only | The server (part 3 on) | **No** | **No** |
| `classguard-migrate` | `classguard-migrate` only | The migration program, only during a run (part 4) | **No** | **No** |

Permission matrix (r = read, w = write, x = enter):

| Path | Owner:group | Mode | Developer | Server user | Migration user |
|---|---|---|---|---|---|
| Repository | developer | as today | rwx | — | — |
| Installed server program `/opt/classguard/server/` (copied by the runner) | `root:classguard-server` | 0750, files 0640 | via `sudo` | r x (cannot change its own code) | — |
| Installed migration program `/opt/classguard/migrate/` (part 4) | `root:classguard-migrate` | 0750, files 0640 | via `sudo` | — | r x |
| Server secrets `/etc/classguard/server/` | `classguard-server` | 0700, files 0600 | via `sudo` | r w | — |
| Migration secrets `/etc/classguard/migrate/` | `classguard-migrate` | 0700, files 0600 | via `sudo` | — | r w |
| Administrator file of the container (D-93) `~/.config/classguard/local-secrets/` | developer | 0700, files 0600 | r w | — | — |
| TLS material of the server per run (D-90) | `classguard-server` | 0700 / 0600; made **as** the server user | via `sudo` | r w | — |
| Test material (fake) | developer | 0700 / 0600 | r w | — | — |
| `/var/run/docker.sock` | `root:docker` | 0660 | r w | **—** | **—** |

| Topic | Rule |
|---|---|
| D-113 owner check | Each program reads only files owned by its own UID; the matrix fits it |
| Migration user only during the run | Yes: no service, no login shell; started with `sudo -u classguard-migrate` for one run; its secret rests in a directory only it and root can read |
| Server user cannot read the migration secret | Directory 0700 of another user; and no Docker or `sudo` (C1), which was the hole of Part B |
| Rotation | The developer writes the new file with `sudo install -o <user> -m 600`, changes the role password (§B9), restarts that program |
| systemd later | Same users; units with `User=`, `NoNewPrivileges=true` |
| Tests | Never use `/etc/classguard/*`; fake secrets only |
| Backup | Secrets never in plain text (D-106); backup is a pilot topic |
| Part order | `classguard-server`: **part 3** (P3-3 + P3-15). `classguard-migrate`: **part 4** (P3-11) |

Risks: the developer account is the administrator (accepted). Copying the program into `/opt` with `sudo` at every run makes the runner slower (seconds).

## C4. D-98: final consistency check of variant B

| Role | Login | Attributes | Member of | Owns | Rights | Created | Basis |
|---|---|---|---|---|---|---|---|
| Administrator | Yes (setup only, socket inside the container) | Superuser | — | Database | All | Image | D-93 |
| Application | Yes | none | none | nothing | `CONNECT`; `USAGE` on `app`; read file 1; check table | Part 3 | Core §2.2 |
| Migration | Yes | none | partition owner (**part 7**, P3-17) and function owner (**part 8**, A5-2), both `INHERIT FALSE, SET TRUE`, never `ADMIN` | `app`, files 1 and 2 | `CONNECT`; structure in `app` | Part 3 | Core §2.2; D-92 |
| Function owner | No | `BYPASSRLS` from part 8 | none | `lookup` from part 8 | none | Part 3 (empty) | D-33 row 3 |
| Retention | No until part 8 | none | none | nothing | none; read on file 1 with `LOGIN` (P3-16) | Part 3 (empty) | D-33 row 3 |
| Operator command | No until part 8 | none | none | nothing | Same | Part 3 (empty) | D-33 row 3 |
| Partition owner | No | none | none | `audit` | none | Part 3 | D-72, D-80, D-92 |
| Partition maintenance | P3-14: PM-B no until part 7; PM-A yes | `NOINHERIT`, low connection limit | **never** partition owner | nothing | part 7: `CONNECT`, `USAGE` on `audit`, `EXECUTE` on the two functions | Part 3 | D-72, D-80 |

Checks that rights do not pass indirectly:

| Path | Result |
|---|---|
| Membership with `INHERIT TRUE` | None; every membership is `INHERIT FALSE` |
| `ADMIN OPTION` | Never given; no role can grant roles |
| Predefined roles (`pg_read_all_data`, `pg_write_all_data`, `pg_read_server_files`, `pg_write_server_files`, `pg_execute_server_program`, `pg_signal_backend`) | **No product role is a member** (new rule; checked by AT-200 e and AT-107) |
| `CREATEROLE` | No role (in PostgreSQL 16 and later a `CREATEROLE` role administers the roles it creates; NOT VERIFIED today, irrelevant because nobody has it) |
| Default rights | Global revoke of `EXECUTE` from `PUBLIC` for migration and partition owner; table rights explicit per change file |
| `PUBLIC` | `CONNECT` and `TEMPORARY` on the database revoked; schema `public` revoked |
| Application to migration | No path: no membership, no ownership, no function |

**Conflicts with approved text (not hidden):**

| ID | Conflict | Needs |
|---|---|---|
| C-17 | P3-16 against D-95 (file 1: "retention, operator command: read") | Note on D-95 |
| **C-20 (new)** | P3-17 (migration membership in the partition owner from part 7) against `DATABASE_ARCHITECTURE.md` §3.3 (D-92: the one-time setup of part 3 includes "Memberships: migration in the partition owner with `INHERIT FALSE, SET TRUE`") | Change of the D-92 setup row |
| P3-14 | PM-B against D-72 (account "in M1 part 3"), D-80, D-71 §1.1 | Explicit answer |
| C-18 | Core §2.4 against migration creating lookups | Wording with D-98 |

**Final recommendation for D-98 (`PROPOSED`):** variant B, approved **together** with P3-14, P3-16, P3-17 and the §2.4 wording (C-18). If the Product Owner does not want to change D-92, D-95 or D-72, then variant B **without** P3-16 and P3-17 still holds. It gives the read right of file 1 to retention and operator command (`NOLOGIN`, so not usable) and the membership in the partition owner in part 3, as written. That is consistent with all approved text, at the cost of rights that exist early but cannot be used by a login before part 7 or part 8.

## C5. AT-193: execution readiness

| Point | SQL checked | Test role | Prerequisite | Isolation | Expected (hypothesis) | Clean-up | Failure interpretation |
|---|---|---|---|---|---|---|---|
| NV-1 | §B17.2 (second review: correct) | `cgt_owner`, `cgt_app` | Base objects; `cgt_scratch` | Database `cgt_nv1` | a: success; b, c: `42501` with the owner message | Container removed | Other message or a success in b/c: REFUTED; a failed role switch: invalid |
| NV-2 | Correct | `cgt_owner` | p_a attached | `cgt_nv2` | a, b: `25001`; c: success | Same | c fails: invalid (the command itself is broken) |
| NV-3 | Correct | `cgt_owner`, `cgt_maint` | `USAGE` on `cgt_audit` for `cgt_maint` | `cgt_nv3` | Owner `cgt_owner`; exactly one row | Same | Zero rows: invalid |
| NV-4 | Correct | `cgt_owner`, `cgt_app` | Two organizations' rows | `cgt_nv4` | a: `42501`; b: 2; c: 1 | Same | b = 1: REFUTED (harmless, rules kept); a success: REFUTED (rights of parts changed) |
| NV-5 | Correct | `cgt_owner` | p_a attached | `cgt_nv5` | a: ready, 0 probe rows; b: not ready | Same | Another SQLSTATE: invalid |
| NV-6 | §B17.2 corrected (membership, password, variants 1a, 1b) | `cgt_migr` (real login) | P3-4b; fake password file | `cgt_nv6`; published random port | 1a: owners as stated; 1b: recorded either way | Same; password file shredded | No connection: invalid |
| NV-8 | Correct | `cgt_migr` | `cgt_lookup` | `cgt_nv8` | a: `42501` "must be able to SET ROLE"; b: success | Membership revoked | — |
| NV-9 | Correct | `cgt_owner`, `cgt_maint` | Functions created after the default change | `cgt_nv9` | `relacl` contains `cgt_app=r/cgt_owner`; `proacl` without `PUBLIC` | Same | `proacl` `NULL`: REFUTED (explicit revoke stays required anyway, §B4.3) |
| NV-10 a, b | Correct | `postgres` | — | `cgt_nv10`, `cgt_nv10b` | Exact five names visible; dump without roles; roles dump with five names | Same | — |
| NV-10 c | Optional | `postgres` | Physical copy | Inside the container | Roles present | Same | Optional |
| NV-11 | Below | `cgt_owner` | p_a with forced rules and a policy, rows of two organizations | `cgt_nv11` | a: 0 (the trap); b: error `42501` "query would be affected by row-level security policy" | Same | b returns a number: REFUTED (then `row_security = off` is no emptiness check; another method is needed) |

```sql
-- NV-11 (database cgt_nv11; base objects; p_a attached; rows as in NV-4; on p_a:
--        ENABLE and FORCE ROW LEVEL SECURITY and policy p_a_org as in NV-4 (c))
SET SESSION AUTHORIZATION cgt_owner;
SELECT count(*) FROM cgt_audit.p_a;      -- (a) without context, expected: 0 although 2 rows exist
SET row_security = off;
SELECT count(*) FROM cgt_audit.p_a;      -- (b) expected: ERROR 42501 "query would be affected by
                                         --     row-level security policy for table "p_a""
RESET row_security;
RESET SESSION AUTHORIZATION;
SELECT count(*) FROM cgt_audit.p_a;      -- control as postgres (superuser bypasses): 2
```

AT-193 can be accepted as a specification when:

- every point above has SQL, role, prerequisite, expected result and failure interpretation (met);
- every run uses a new container, so it is repeatable (met);
- every result names its effect on the design (met, §B17.1);
- no product database is used (met: `cgt_` names, own container);
- no other container or database is touched (met: labels, list before and after).

All points stay **`NOT RUN`**.

## C6. Dependencies (final check)

| Library | Configuration | Runtime class path of the server | Check |
|---|---|---|---|
| `spring-boot-starter-jdbc` (HikariCP 7.1.0) | `implementation` | Yes (needed) | — |
| `org.postgresql:postgresql` 42.7.15 | `runtimeOnly` | Yes (needed) | First day: does 42.7.15 have `requireAuth` and `channelBinding`? (P3-7) |
| `org.liquibase:liquibase-core` 5.0.5 | `testImplementation` only (P3-4b) | **No** | Build check: `runtimeClasspath` without `org.liquibase` (K-13) |
| Testcontainers 2.0.5 (`testcontainers`, `testcontainers-junit-jupiter`) | `testImplementation` only | **No** | Build check: `runtimeClasspath` without `org.testcontainers` (**K-23, new**) |
| Secret into the test container | A copied or mounted file with `POSTGRES_PASSWORD_FILE`; never `withEnv("POSTGRES_PASSWORD", …)` | — | Exact API of 2.0.5 NOT VERIFIED; checked on the first day |
| Versions | From the BOM; no versions in the catalog | — | — |
| Part 4 | Own source set `migration` for Liquibase (C-14 a) | **No** | Decided with part 4 |

Part 3 never runs Liquibase as a migration; its only use is the NV-6 experiment in a test. The part 3 / part 4 boundary is kept.

## C7. B-STORE and Spring configuration (final check)

| Topic | Rule (adds to §B8, §B12, §B21) |
|---|---|
| Lifecycle of the context | Set at the start of every transaction (both values, `is_local = true`); valid only inside it; cleared by commit or rollback; never read from an earlier use of the connection |
| Session handle | Valid only inside the callback; refuses use after return, from another thread, after a `StorageException` (the transaction is then rollback-only) |
| Text checks | Module SQL containing `set_config`, `SET `, `RESET`, `BEGIN`, `COMMIT`, `ROLLBACK`, `SAVEPOINT` or `;` (more than one statement) is refused. The check is defence in depth; the database rights are the real limit |
| Switch | Only `createOrganization`: organization first, platform second, one transaction; audit records of both (D-107) |
| Audit | The audit API takes the session handle; the record is part of the same transaction; refusal records in a new transaction after the end |
| API types | Only own types and JDK types in `platform.api` (D-108) |
| Guard: names | Every name of every property source is mapped to Spring's canonical form (`ConfigurationPropertySources`, `ConfigurationPropertyName`) and compared with `isAncestorOf` for: `spring.datasource`, `spring.sql.init`, `spring.liquibase`, `spring.flyway`, `spring.jdbc`, `spring.transaction` |
| Guard: sources | Environment, JVM properties, command line, `spring.application.json`, added files, imports; the same tests as AT-197 |
| Not blocking a correct setup | The own `application.properties` contains none of these keys; Spring Boot's defaults are not property sources; the auto-configurations are not excluded, so `JdbcClient` and the transaction manager still come from Spring Boot with our `DataSource` (context test K-22) |

## C8. Documentation contradictions

| ID | State after this round |
|---|---|
| C-1 | Closed (D-116) |
| C-2 | **Open:** changing the AT-193 row is a test text change (P3-1) |
| C-3 | Open (P3-3) |
| C-4 | Open (P3-7; recommendation changed to A, §C2) |
| C-5 | Open (D-98) |
| C-6 | Open (P3-9) |
| C-7 | **Corrected in this round:** HikariCP 7.1.0 added to the library list of readiness §3 (evidence: BOM 4.2.1). The use of HikariCP still needs P3-4 |
| C-8 | Deferred (pilot) |
| C-9, C-11 | Open (P3-11) |
| C-10 | Open (P3-8) |
| C-12 | Closed (package corrected) |
| C-13 | Closed (register corrected) |
| C-14 | Deferred to part 4 |
| C-15 | Open (condition of P3-7) |
| C-16 | **Corrected in this round:** readiness §3 rule now names ADR-006 `APPROVED WITH CONDITIONS` (D-85) as the state (evidence: register D-85) |
| C-17, C-18 | Open (with D-98) |
| C-19 | Open (P3-15) |
| **C-20 (new)** | Open (P3-17 against D-92 setup, §C4) |
| **C-21 (new)** | P3-15 changes `run-local.sh` of the accepted part 1 (server as its own user); needs the Product Owner with P3-15 |

## C9. Decision matrix P3-0 to P3-17 (valid; replaces §B19 and the list in §B21)

| ID | Question | Current state | Recommended | Alternatives | Security impact | Implementation impact | Prerequisite | Affected | PO | Blocks part 3 |
|---|---|---|---|---|---|---|---|---|---|---|
| P3-0 | Part 2 acceptance | **D-116 `APPROVED`** | — | — | — | — | — | Register | Given | No |
| D-98 | ADR-005 core | `PROPOSED` | B, with P3-14, P3-16, P3-17, C-18 wording (§C4) | B without P3-16/17; A; C; D | Least rights | Setup script | — | ADR-005, DB arch §3, §3.3 | Yes | **Yes** |
| P3-1 | AT-193 specification and row text | `PROPOSED` | Accept (§11, §B17, §C5) | Revise | Evidence for part 7 | Test files | P3-9 | AT-193, DB arch §3.2 | Yes | **Yes** |
| P3-2 | AT-200 to AT-206 | `PROPOSED` | AT-200 to AT-204, AT-206 mandatory; AT-205 optional | Other selection | Proof of connection security | Tests | P3-5 | `ACCEPTANCE_TESTS.md` | Yes | **Yes** |
| P3-3 | Server only with the application account | Proposed | Yes | Keep both | Removes the migration secret from the server | Part 2 code and tests changed | — | AT-195, AT-196 | Yes | **Yes** |
| P3-4 | JDBC starter, driver | Proposed | Yes | — | Driver features for P3-7 | Build | — | Readiness §3 | Yes | **Yes** |
| P3-4b | Liquibase in test scope (NV-6) | Proposed | Yes | NV-6 in part 4 | None at runtime (K-13) | Build | — | ADR-006 | Yes | No (NV-6 may wait) |
| P3-5 | Test instances | Proposed | Testcontainers `GenericContainer`, file secret | Own script | Test process has Docker (developer) | Build | P3-15 | — | Yes | **Yes** |
| P3-6 | Passwords into PostgreSQL | Proposed | P-A | P-B, P-C | No plain password in SQL | Setup step | D-98 | — | Yes | **Yes** |
| P3-7 | Database transport | Proposed | **A** (TLS `verify-full`) | D (exception, privileged port) | Fake server refused | PostgreSQL TLS per run | P3-4 (driver check) | NFR-SEC-001 | Yes | **Yes** |
| P3-8 | Change files as migration role in tests | Proposed | Yes | — | Correct owners | Test setup | D-98 | DB arch §3.3 | Yes | **Yes** |
| P3-9 | Pull, pin, temporary containers | Proposed | Yes, digest | — | Provenance | `compose.yaml` | — | — | Yes | **Yes** |
| P3-10 | Memory 1 GiB | Proposed | Yes | None, 512 MiB | Stability | `compose.yaml` | — | — | Yes | No |
| P3-11 | Migration user; AT-121 stage | Proposed | Own user in part 4; AT-121 in part 4 | Exception | Separation of the owner account | Runner of part 4 | P3-15 | DB arch §3, SEC arch §6.2 | Yes | No (part 4) |
| P3-12 | B-STORE contract | Proposed | V2 with §C7 | V1, V3 | No context leak | Platform code | — | BACKEND arch | Yes | **Yes** |
| P3-13 | Configuration guard | Proposed | §C7 | Simple prefix | No bypass | Platform code | — | AT-197 | Yes | **Yes** |
| P3-14 | Partition maintenance login | Proposed | PM-B | PM-A (applies without answer) | No unused credential | Setup | — | D-71, D-72, D-80 | Yes | **Yes** (decides the users of part 3) |
| P3-15 | Docker boundary | Proposed | DK-A | DK-B, DK-C, DK-D | Server cannot reach Docker | `run-local.sh` (C-21) | — | Part 1 runner | Yes | **Yes** |
| P3-16 | Read on file 1 with `LOGIN` | Proposed | Yes (C-17) | Keep D-95 | Fewer early rights | Change file 1 | D-98 | D-95 | Yes | With D-98 |
| P3-17 | Migration membership from part 7 | Proposed | Yes (C-20) | Keep D-92 | Fewer early rights | Setup | D-98 | D-92 | Yes | With D-98 |

**Groups:**

| Group | Decisions | Why |
|---|---|---|
| **A: can be decided now, each alone** | P3-1, P3-2, P3-4, P3-4b, P3-8, P3-9, P3-10, P3-12, P3-13 | No dependency on another open decision |
| **B: only together** | (1) D-98 + P3-14 + P3-16 + P3-17 + C-18 wording (role model); (2) P3-3 + P3-15 + P3-11 + P3-5 (OS and Docker boundary, test process); (3) P3-7 + P3-6 (transport and passwords) | Each set changes the same boundary; a partial answer leaves a gap |
| **C: after evidence** | Design of functions 1 and 2 (5A-10 to 5A-15) after NV-1 to NV-5, NV-9, NV-11; Liquibase with `SET ROLE` after NV-6 (part 4, before part 7); P3-7 D only if `requireAuth` exists in 42.7.15; IP name check for P3-7 A (fallback `localhost`) | Depend on trials or on facts not read today |

## C10. Threat model (additions to §B14)

| No. | Threat | Surface | Impact | Likelihood | Mitigation | Remaining | Level | Phase |
|---|---|---|---|---|---|---|---|---|
| T3-16 | Docker escalation from the server process | Group `docker`, socket | Superuser of the database and root of the computer | Today certain after a compromise (checked: the server runs as a `docker` member) | DK-A (P3-15) | Developer compromise; kernel escape | **High** now; **Low** with DK-A | Part 3 |
| T3-17 | Credential disclosure to a fake database | Port 5442 while the database is down | Application password disclosed | Low (needs a local process at the right time) | P3-7 A (or D) | Local root | **High** without P3-7 A/D; **Low** with A | Part 3 |
| T3-18 | Relay of the SCRAM exchange | Loopback, needs root | Session as the application | Very low | TLS + channel binding (A) | — | Low | Part 3 |
| T3-2 (update) | Migration secret readable by the server | Same user, Docker | Owner rights | — | P3-3 + P3-15 now; P3-11 in part 4 | — | High → Low | Parts 3, 4 |
| T3-5 (update) | Bypass of row rules | Docker `exec` as superuser (was not listed) | Isolation broken | See T3-16 | DK-A | AR-23 | High → Medium | Part 3 |

**Critical:** none. **High until decided:** T3-16, T3-17, T3-2.

## C11. Implementation gate of part 3

| Must be done **before** part 3 starts | State |
|---|---|
| D-98 with group B(1) | Open |
| P3-1, P3-2 | Open |
| P3-3, P3-15 (+ P3-5) with group B(2), and C-21 accepted | Open |
| P3-7 with P3-6 (group B(3)) | Open |
| P3-4, P3-8, P3-9, P3-12, P3-13, P3-14 | Open |
| Separate permission to start part 3 (readiness §8 row 7) | Open |

| Done **inside** part 3, on its first day, before other code | Why |
|---|---|
| Read the NOT VERIFIED facts: `requireAuth`, `channelBinding` and the IP name check in pgjdbc 42.7.15; file API of Testcontainers 2.0.5; Liquibase usage data property; `spring.sql.init.mode` default; `password_encryption` default; `alterUserPassword`; `ssl-tcp` key rules; `row_security` | A wrong fact changes the plan before code exists |
| Create `classguard-server` (developer, with `sudo`) and check: `docker ps` and `sudo -n true` fail as that user | Boundary of DK-A |
| Pull and pin the image | P3-9 |
| Run AT-193 first | Lowers the risk of part 7 early (§B21 item 16) |

| Not needed for part 3 | Latest point |
|---|---|
| P3-11 (migration user), C-14 (source set) | Part 4 |
| P3-10 | Optional |
| NV results for functions 1 and 2, NV-11 | Part 7 |
| Backup and restore (D-103) | Pilot |

**Acceptance criteria:** §B16 K-1 to K-19, §B21 K-20 to K-22, and new:

- **K-23:** `runtimeClasspath` without Testcontainers;
- **K-24:** as `classguard-server`, Docker and `sudo` are refused;
- **K-25:** AT-206 PASS (refusal of a fake server).

## C12. Third independent review

**Not run.** The next instruction of the Product Owner (implementation of part 3, 2026-12-24) replaced this round before the review started. Part C is therefore checked only by its author.
