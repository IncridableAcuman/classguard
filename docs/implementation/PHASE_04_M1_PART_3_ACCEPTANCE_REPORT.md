# ClassGuard — M1 Part 3: Acceptance Report and Acceptance Request

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Status | **ACCEPTED by the Product Owner on 2026-12-25 (D-125).** Commit: not permitted yet. AT-193 stays `PROPOSED` until NV-6 (part 4). The rest of this report is the evidence as it was presented. |
| Scope | M1 part 3: PostgreSQL storage (connection, pool, transactions, organization context, roles, row rules), its closure decisions D-117 to D-124, and the evidence. |
| Repository | Branch `main`, HEAD `8124081`; the changes of this report are **not committed** (D-117: commit only with a separate permission). |
| Evidence rule | PASS only for a test or check that really ran on 2026-12-25. `NOT RUN` and `BLOCKED` are stated as such. |

## 1. Decisions (register §1.13)

| ID | Decision | Effect in part 3 |
|---|---|---|
| D-117 (A) | `JdbcSession` correction kept; regression for `query()` and `update()` | Done; **not committed** (separate permission) |
| D-118 (B) | Health check H-2 (`gosu postgres pg_isready` over the Unix socket) | **Not in part 3**: done at the start of part 4 with its five checks |
| D-119 (C) | P3-3 M-3 with C2: the server has no migration account; any migration key refuses the start | Done (§2) |
| D-120 (D) | P3-15 DK-D: time-limited exception for local M1; DK-A mandatory for deployment | Written down; no code or system change; K-24 moved to the first deployment |
| D-121 (E) | D-98 variant B, phased | Part 3 keeps `classguard_app` and `classguard_migration`; other roles in parts 7 and 8 |
| D-122 (F) | P3-1 accepted; AT-193 stays `PROPOSED` until NV-6 (part 4); NV-10 (c) optional | Evidence in §4.4 |
| D-123 (G) | Part 3 K-15 met by `DatabaseOutageTest`; part 3 K-19 moved to part 8 | No code |
| D-124 (H) | Order of D-33 kept (4 → 5 → 6 → 7 → 8) | Part 4 only after acceptance of part 3 |

## 2. Changes of this closure

| File | Change | Decision |
|---|---|---|
| `server/src/main/java/.../storage/JdbcSession.java` | Parameter types checked before the statement (from 2026-12-25 verification) | D-117 |
| `server/src/main/java/.../config/StorageConfigurationGuard.java` | Refuses every `classguard.database.migration.*` key, all spellings and sources, by name only | D-119 (C2) |
| `server/src/main/java/.../config/ConfigurationValidator.java` | Migration keys, the cross-account checks and the read of the migration secret removed | D-119 |
| `server/src/main/java/.../config/ClassGuardConfiguration.java`, `DatabaseAccount.java` | Field `migrationDatabase` removed; comment | D-119 |
| `server/src/main/resources/application.properties` | Migration keys removed from the list; database authority key listed | D-119 |
| `server/scripts/run-local.sh` | No migration arguments and no `migration-db` file; DK-D note | D-119, D-120 |
| `database/setup/roles.sql` | Comment only (D-121); SQL unchanged | D-121 |
| `server/src/test/.../StorageIntegrationTest.java` | `update()` assertion added | D-117 |
| `server/src/test/.../StorageConfigurationGuardTest.java` | 10 new cases for C2 | D-119 |
| `server/src/test/.../ServerStartupTest.java` | Missing-key case uses the application key; new start test with a migration key | D-119 |
| `server/src/test/.../ConfigurationValidatorTest.java` | Migration cases removed; AT-195/196 cross-account cases moved to part 4 (comment) | D-119 |
| `server/src/test/.../support/TestMaterial.java` | No migration arguments | D-119 |
| Documents | Register §1.13; `ACCEPTANCE_TESTS.md` AT-193, AT-195, AT-196; readiness plan part 3 rows; `DATABASE_ARCHITECTURE.md` §3.3; pointer in the part 3 package | All |

**Traceability of moved tests (D-119):** the former part 2 tests `applicationAndMigrationAccountsMustBeSeparate` (AT-195) and `applicationAndMigrationMayNotShareOneFileThroughAHardLink` (AT-196, the D-116 hard-link regression) were removed from the server, because the server no longer has a migration account. They must be written again at the start of the migration program in part 4. D-116 is not reopened.

## 3. Final build

`./gradlew --no-daemon cleanTest build`, run **once** on 2026-12-25, no parallel build: **BUILD SUCCESSFUL** (1 min 5 s); `verifyRuntimeClasspath` PASS (K-13, K-23).

| Test class | Tests | Result |
|---|---|---|
| DatabaseStartupTest | 12 | PASS |
| DatabaseOutageTest | 1 | PASS |
| StorageIntegrationTest | 11 | PASS |
| ApplicationRoleSecurityTest | 22 | PASS |
| At193ExperimentsTest | 9 | PASS |
| ServerStartupTest | 5 | PASS |
| Part2StartupTest | 4 | PASS |
| TlsProtocolTest | 8 | PASS |
| ArchitectureTest, ModuleRulesFixtureTest, StorageArchitectureTest | 35 | PASS |
| ConfigurationValidatorTest, SecretPropertyGuardTest, StorageConfigurationGuardTest | 71 | PASS |
| SecretFilePolicyTest, DockerAccessCheckTest | 23 | PASS |
| ErrorMappingTest, SqlTextCheckTest | 56 | PASS |
| **Total** | **257** | **257 PASS, 0 failures, 0 errors, 0 skipped** |

Every test container was created from `postgres:18.7@sha256:5bf055c7e002b432aea71501b03b09c53097f68e4456a87529efb48637fae579` (the digest of `compose.yaml`); no other PostgreSQL image was used. No test container remained after the run.

## 4. Evidence

### 4.1 Local database through the scripts (isolated Compose project `classguard-verify`, fake secrets)

`prepare-tls.sh`, `start.sh` (healthy after 6 s, only `127.0.0.1:5442`), `setup.sh` twice with the same result (K-12). From the computer with `psql` 18.1:

| Check | Result |
|---|---|
| `verify-full`, right authority, `require_auth=scram-sha-256`, `channel_binding=require` | PASS (PostgreSQL 18.7) |
| By IP (`127.0.0.1`), TLSv1.3 | PASS |
| Other authority / wrong host name / no TLS / TLS 1.2 only / client asking for md5 or password | Each refused: PASS |
| `classguard_migration`, `postgres` over the network, application to another database, wrong password | Each refused: PASS |
| `pg_hba_file_rules`, `password_encryption=scram-sha-256`, verifier `SCRAM-SHA-256$`, role attributes, no membership, ACLs | As designed |
| Secret values in database log, container environment and arguments | None |

### 4.2 Real server through `run-local.sh`, after D-119

Started in 2.3 s without a `migration-db` file and without migration arguments. `pg_stat_activity`: 5 sessions `classguard_app` / `classguard-server` / TLSv1.3; **0 sessions and 0 log lines of `classguard_migration`**; no secret in the server log; no migration argument in the process command line. The start warning of `DockerAccessCheck` appears (D-120). The same check before D-119 also showed 0 migration sessions.

### 4.3 Coverage of the part 3 criteria (package §B16, §B21, §C11)

| Criterion | State | Evidence |
|---|---|---|
| K-1, K-2 | PASS | No test container or verification resource left; containers, volumes and networks equal before and after; `savdocrm-postgres` unchanged |
| K-3 | PASS | `refusesEveryMigrationKey`, `refusesMigrationKeysFromEnvironmentVariables`, `refusesAMigrationKeyAtTheStartAndShowsNoValue` |
| K-4, K-5 | PASS | §4.1, §4.2; AT-198 method of part 2 |
| K-6, K-7, K-9, K-10, K-11 | PASS | DatabaseStartupTest, StorageIntegrationTest, ApplicationRoleSecurityTest; start 2.3 s (limit 10 s). The AT-200 to AT-204 IDs are not reserved |
| K-8 | PASS | `refusesADatabaseHostThatIsNotLoopback` |
| K-12 | PASS | §4.1 |
| K-13, K-23 | PASS | `verifyRuntimeClasspath` |
| K-14 | PASS | Architecture tests with breaking fixtures |
| K-15 | Met by D-123 | `answers503WhileTheDatabaseIsDownAndRecoversAfterItsRestart`; `/health` in part 5 |
| K-16 | Results recorded; AT-193 `PROPOSED` (D-122) | §4.4 |
| K-17 | PASS | DatabaseStartupTest messages name key and reason, never a value |
| K-18 | PASS | §3 |
| K-19 | Moved to part 8 (D-123) | — |
| K-20 | Not applicable in part 3 (D-121: partition roles in part 7) | — |
| K-21, K-22 | PASS | StorageConfigurationGuardTest; `startsWithTheDatabaseAndHasExactlyOneDataSourceAndTransactionManager` |
| K-24 | Moved to the first deployment (D-120) | — |
| K-25 | PASS | `fakeServerWithoutTlsReceivesNoCredential`, `refusesAServerWithACertificateOfAnotherAuthority` |

### 4.4 AT-193 (PostgreSQL 18.7; same result in two runs on 2026-12-25)

| Point | Result |
|---|---|
| NV-1 to NV-5, NV-8, NV-9, NV-10 (a, b), NV-11 | `CONFIRMED` (as expected in package §C5; no design change) |
| NV-6 | `NOT RUN` (Liquibase, part 4) |
| NV-10 (c) | `NOT RUN` (optional, pilot) |

Raw output (temporary file names removed):

```
PostgreSQL 18.7 (Debian 18.7-1.pgdg13+5) on x86_64-pc-linux-gnu, compiled by gcc (Debian 14.2.0-19) 14.2.0, 64-bit
NV-1 (a) attach by owner => attached
NV-1 (b) owner of parent, not of part => ERROR:  42501: must be owner of table p_b
NV-1 (c) owner of part, not of parent => ERROR:  42501: must be owner of table rec
NV-2 (a) in a transaction block => ERROR:  25001: ALTER TABLE ... DETACH CONCURRENTLY cannot run inside a transaction block
NV-2 (b) in a function => ERROR:  25001: ALTER TABLE ... DETACH CONCURRENTLY cannot be executed from a function
NV-2 (c) control, autocommit => 0
NV-3 owner of p_2027_03 => cgt_owner
NV-4 (a) no right on the part => ERROR:  42501: permission denied for table p_a
NV-4 (b) part without own rules => 00000000-0000-0000-0000-000000000001 | part=2 | parent=1
NV-4 (c) part with own rules => 00000000-0000-0000-0000-000000000001 | part=1
NV-5 (a) with part => ready | 00000000-0000-0000-0000-0000000000ff | probe rows=0
NV-5 (b) without part => not ready
NV-8 (a) without membership => ERROR:  42501: must be able to SET ROLE "cgt_fnown"
NV-8 (b) with membership SET TRUE => cgt_fnown
NV-9 relacl of p_2027_04 => {cgt_owner=arwdDxtm/cgt_owner,cgt_app=r/cgt_owner}
NV-9 proacl of g => {cgt_owner=X/cgt_owner}
NV-10 (a) roles seen from another database => cgt_app,cgt_fnown,cgt_maint,cgt_migr,cgt_owner
NV-10 (b) CREATE ROLE in pg_dump => 0
NV-10 (b) cgt_ roles in pg_dumpall --roles-only => 5
NV-11 (a) owner without context => 0
NV-11 (b) row_security off => ERROR:  42501: query would be affected by row-level security policy for table "p_a"
NV-11 control as superuser => 2
```

Design notes from the results (for part 7): direct access to a part bypasses the rules of the parent (NV-4 b), so parts get no direct rights and their own rules; `DETACH CONCURRENTLY` cannot run inside function 2 (NV-2); emptiness of a part cannot be proven with `count(*)` by the owner (NV-11).

## 5. Open risks (not hidden)

| Risk | State |
|---|---|
| T3-16: Docker rights of the server user | Accepted for local M1 only (D-120); ends before pilot, production, non-local deployment or the first network-exposed endpoint |
| Same operating system user for server and migration | The full benefit of D-119 needs separate users (P3-11, part 4; DK-A at deployment) |
| Health check log noise | Remains until part 4 starts (D-118) |
| AT-193 | `PROPOSED` until NV-6 (part 4) |
| Cross-account checks of AT-195/196 | Absent until the migration program of part 4 (no practical gap: `classguard_migration` is `NOLOGIN`) |
| Uncommitted work | All changes of part 3 closure are only in the working tree until the Product Owner permits a commit |

## 6. Acceptance request

The Product Owner is asked to decide:

1. **Accept M1 part 3** on the evidence of §3 and §4, with the open risks of §5.
2. **Permit the commit** of the part 3 closure (D-117 and D-119 code, tests, documents), or keep it uncommitted.

After acceptance: part 4 starts with D-118 (H-2), the migration program with its own user (P3-11), the moved AT-195/196 cases, and NV-6.
