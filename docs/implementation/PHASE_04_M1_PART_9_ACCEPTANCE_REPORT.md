# Phase 4 — M1 Part 9 (automated tests and quality gate): Acceptance Report

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Basis | D-136 (part 8 accepted, part 9 permitted), readiness plan §1 row 9, §1.1 row 9, §5; D-45 (no CI before M2), D-138 (one local command with scans), D-60/K-4, D-68, D-70 (values `OPEN`); ACCEPTANCE_TESTS AT-086 (local) |
| Technical status | **PASS** for the scope below. The small-disk tests of §9 are not done (D-142). |
| Status | **ACCEPTED by the Product Owner on 2026-12-25 (D-139; PO number D-138).** Decisions on §13: D-140 (O-9.2), D-141 (O-9.3), D-142 (small-disk tests). Open items B-2, B-3, B-5, B-6 and O-9.1 stay open. |
| Commits | `4fc4886` (one local command, scans, lock files), `7bbf470` (size measurement), `4f0a545` (every table in one isolation list). `cbf265c` (the rest of the part 9 work, committed and pushed by the Product Owner) |

## 1. Scope

Part 9 adds no business function. It checks what parts 1 to 8 built with one local command, closes the test gaps found, and measures sizes. CI on GitHub stays in M2 (D-45).

## 2. The one local command (`scripts/check.sh`)

| Requirement | How | Verified |
|---|---|---|
| Preconditions | Needs `docker`, `git`, `flock` and `od`, a reachable Docker, and Java for the build; if one is missing it stops with exit 2 and a reason | Code review; normal run |
| No parallel builds | `flock` on `$XDG_RUNTIME_DIR/classguard-check.lock`; a second run gets exit 3. Gradle: `org.gradle.parallel=false`, `maxParallelForks = 1`, JUnit parallelism off | Run while the lock was held: exit 3. Wrong argument: exit 2 |
| Backend, architecture, integration, security tests | `./gradlew --no-daemon cleanTest build` (one test process, real PostgreSQL 18.7 through Testcontainers) | Final run (§4) |
| Secret scan | gitleaks v8.30.1 (pinned by digest) over the whole git history, and over the uncommitted changes **including new files git does not ignore** | Self-test plants a fresh token in a temporary repository, both committed and as a new file; both must be found |
| Dependency scan | osv-scanner v2.8.1 (pinned) over `gradle.lockfile` and `settings-gradle.lockfile` (dependency locking for all configurations) | Self-test with guava 32.1.3 must be found |
| Result and exit code | Prints the test totals from the reports, the list of failed steps, then `check PASSED` (exit 0) or `check FAILED` (exit 1) | Final run |

**AT-086 (local):** a failing test fails the build; a secret and a weak dependency are blocked (self-test of each run); a forbidden module link is blocked by the ArchUnit rules (`ModuleRulesFixtureTest`, 10 tests with deliberately wrong fixtures).

## 3. Test inventory

Counts are from the reports of the final run. One test class can serve several categories. The table names each class once.

| # | Category | Test classes (tests) | Requirements, AT |
|---|---|---|---|
| 1 | Platform, start | ServerStartupTest 5, Part2StartupTest 4, HealthEndpointTest 4, DatabaseStartupTest 15, DatabaseOutageTest 1, StructuredLoggingTest 1, ClassGuardLogFormatterTest 3, DockerAccessCheckTest 1 | AT-080, AT-099, part 6 logging |
| 2 | Configuration | ConfigurationValidatorTest 15, StorageConfigurationGuardTest 47, MigrationSettingsTest 8 | AT-194 to AT-197 |
| 3 | Secrets | SecretFilePolicyTest 22, SecretPropertyGuardTest 10 | AT-198 to AT-204 |
| 4 | TLS | TlsProtocolTest 8; TLS 1.3 to the database in StorageIntegrationTest | AT-080 (TLS part) |
| 5 | Database | StorageIntegrationTest 11, DatabaseHealthTest 4, ErrorMappingTest 19, SqlTextCheckTest 37, EarlyLookupTest 2, At193ExperimentsTest 9, At193Nv6LiquibaseTest 2, SizeMeasurementTest 3 | AT-193, AT-206 |
| 6 | Migration | MigrationProgramTest 8, MigrationProgramProcessTest 2, InsecureTestCommandsTest 2, RetentionProgramTest 5 | AT-180 (part) |
| 7 | RLS, tenant isolation | **TenantIsolationTest 5 (new)**, At019CustomerRecordsTest 5, At020ForeignIdentifiersTest 3, At107RightsListTest 5, ApplicationRoleSecurityTest 29 | AT-019, AT-020, AT-107 |
| 8 | Organization | OrganizationCreationTest 5, CanonicalFormTest 5 | AT-013 (without a route) |
| 9–12 | Identity, authentication, sessions, sign-in limits | SignInServiceTest 22, KnownBrowserTest 9, OperatorSignInTest 5, PasswordHashingTest 2, PasswordGateTest 4, ConsoleSessionsTest 14, SessionRouteTest 5, SessionLifecycleRouteTest 10 | AT-001 to AT-003 (API), AT-006, AT-007, AT-101, AT-113 |
| 13 | Concurrency | **SignInConcurrencyTest 14 (new)**, parallel test in SignInServiceTest, parallelWritersGetConsecutivePositions in AuditLogTest | AT-006, FR-IAM-001 |
| 14 | Audit | AuditLogTest 7, AuditSchemaTest 6, ChainValueTest 4, AuditRecordTest 3 | AT-141, AT-142 (parts) |
| 15 | RBAC | Route rules in SessionRouteTest and SessionLifecycleRouteTest (unknown route refused, session needed); NoSecondFactorBypassTest 3 | AT-012 (part: no route with a permission exists yet) |
| 16 | API contract | OpenApiContractTest 4 | part 8.10 |
| 17 | Architecture | ArchitectureTest 19, StorageArchitectureTest 6, MigrationArchitectureTest 4, ModuleRulesFixtureTest 10 | AT-086 (module part) |
| 18 | Security regression | **ErrorResponseTest 5 (new)**, InsecureTestBuildTest 2, HourlyRefusalsTest 3, the regression test in SignInConcurrencyTest | NFR-SEC-006, AT-084, AT-004 |

**Gaps that stay, and why:**
- RBAC: AT-012 needs routes with permissions; the first ones come after M1.
- Foreign identifiers through routes giving 404: no route takes an identifier yet.
- AT-144, AT-161, AT-182 and AT-183 with a small test disk: see §8.

## 4. Test results (real runs)

| Run | Result |
|---|---|
| Full test run with coverage, before the last test was added (`cleanTest test` + JaCoCo, 8 min 34 s) | **465 tests, 0 failed** |
| Final `scripts/check.sh` (after every change of this report, 2026-12-25) | **exit 0, `check PASSED`**: scanner self-test blocks as expected; `cleanTest build` BUILD SUCCESSFUL in 6 min 22 s; **466 tests, 0 failed, 0 skipped**; no secret in history or uncommitted files; no known vulnerability |
| `scripts/check.sh --scans` after the script changes | both scanners block as expected; no secret in history or in uncommitted files; 155 packages, no known vulnerability; exit 0 |
| Stress, part of the concurrency work (§5) | SignInServiceTest 42/42 (30 × 50 parallel attempts), SignInConcurrencyTest 39/39 (30 × 180 parallel attempts) |

## 5. Concurrency verification (sign-in)

| Point | Evidence |
|---|---|
| Defect found | 50 parallel wrong attempts: 6 reached the password check (limit 5). Cause: the T1 decision used two statements under READ COMMITTED; a `wait_start` committed between them was invisible to the first and moved the count window of the second |
| Correction | The T1 decision (waiting time and limits (a), (b), (c)) is **one SQL statement** (`blockedInOneRead`), so it sees one snapshot; T1s take the row lock `app.sign_in_serial ... FOR UPDATE` (C-1, D-137). Isolation stays READ COMMITTED |
| Regression test | `theFormerTwoReadDecisionMissedAWaitingTimeCommittedBetweenItsReads` replays the old race step by step in one transaction. The old second read finds no limit; the new decision blocks |
| Lock and visibility | An attempt waits for the lock and then sees a row committed meanwhile, and also a waiting time committed meanwhile |
| No wrong blocking | 4 earlier failures still let the correct password in. Failures before the end of a waiting time do not count after it |
| Account and network | (a) per network; (c) over all networks: 49 rows pass, 50 block; (b) over all accounts of one network: 49 pass, 50 block, another network stays open |
| Parallel | 3 accounts × 2 networks × 30 parallel attempts, repeated 5 times in the normal build: never more than 5 calculations per pair |
| Repetitions | Temporary 30× repetitions restored to the normal 10 (SignInServiceTest) and 5 (SignInConcurrencyTest) |

## 6. Tenant isolation verification (new `TenantIsolationTest`, real PostgreSQL, real application account)

The test reads the tables from the database, so a new table is covered at once.

| Check | Result |
|---|---|
| Every table has row rules enabled and forced, and exactly one permissive rule for all commands with the same reading and writing condition. Customer tables are bound to `classguard.organization_id`, platform tables to the platform context | PASS |
| Parts of divided audit tables have no rule of their own, and the application has no right on them | PASS |
| Organization A sees all its rows and no row of B, in every customer table (seed rows in every table) | PASS |
| Organization B updates or deletes no row of A in any table | PASS |
| The platform context sees no customer row; an organization context sees no platform row | PASS |
| Without a context the application sees nothing in any table and cannot add a row; `row_security` is on | PASS |
| The context ends with the transaction and never reaches the next user of the connection | PASS (StorageIntegrationTest) |
| No bypass: the application cannot switch row rules off, change structure or rights, or use `set_config` or advisory locks in module SQL | PASS (ApplicationRoleSecurityTest, SqlTextCheckTest) |

## 7. Security verification

| Point | Evidence |
|---|---|
| Secret leakage | gitleaks over history and uncommitted files; secrets only from files with mode 600; logs carry no password, token or exception text (StructuredLoggingTest, SecretFilePolicyTest) |
| TLS | TLS 1.3 only, refused older versions (TlsProtocolTest); TLS 1.3 to PostgreSQL |
| Authentication failures | One 401 `sign_in_refused` for every refusal, equal work; one 503 under load or storage failure |
| Session revocation | Sign-out, ending another session, the 30-minute and 12-hour limits, a disabled account, a suspended organization (ConsoleSessionsTest, SessionLifecycleRouteTest) |
| Password hashing | Argon2id with the `$argon2id$` prefix (PasswordHashingTest) |
| Brute force | Limits (a), (b), (c), waiting time, parallel attempts (§5) |
| Privilege separation | Application, migration and retention accounts with listed rights (AT-107, ApplicationRoleSecurityTest) |
| SQL injection | Parameters only; SqlTextCheck refuses forbidden SQL; **new:** SQL and script text in every sign-in field gives the neutral 401, is not echoed, and changes nothing |
| Audit integrity | The chain can be computed again; the application cannot change or remove records or forge the chain |
| Error responses | **New:** an unexpected failure gives 500 `unexpected` with `requestId` and no message, class, trace, JDBC address or account; storage failure gives 503 without detail |
| Oversized input | **New:** a request above 1 MB gives 413 `too_large`, also without `Content-Length` (chunked); long values within the limit give 401, never 5xx |
| Dependencies | osv-scanner over the lock files; guava lifted to 33.7.2 for tests (GHSA-xxph-c9ww-hj94) |

## 8. Coverage

Measured once with JaCoCo 0.8.14 through a temporary Gradle init script, so the build has no new dependency. Only code that runs in the test process is counted. The separate migration and retention programs, started as processes, are not counted.

| Scope | Line | Branch |
|---|---|---|
| All server code | 1,845 / 2,000 = **92.2 %** | 754 / 878 = **85.9 %** |
| `identity.internal.signin` | 93.2 % | 86.9 % |
| `SignInService` | 97.4 % | 91.9 % |
| `ConsoleSessions` | 95.3 % | 86.8 % |
| `PasswordHashing` / `PasswordGate` | 100 % / 91.7 % | 87.5 % / 90.9 % |
| `audit.internal` | 96.4 % | 90.0 % |
| `platform.internal.storage` | 93.2 % | 88.7 % |
| `platform.internal.secret` | 82.5 % | 79.6 % |
| `platform.internal.web` | 85.2 % | 75.6 % |
| `StorageExceptionHandler` | 55.6 % | 16.7 % |

**Low values:**
- `StorageExceptionHandler`: the mapping of Spring's own 4xx errors is not reached, because the route rules answer before it (shown by a test). The storage mapping is covered in DatabaseOutageTest only for 503.
- `secret`: error paths of file systems (foreign owner, links) are partly covered.

**Proposal (not done):** keep JaCoCo as an optional report in M2 CI, without a minimum value, so that no meaningless tests are written to reach a number.

## 9. Measurements and storage exhaustion (§1.1 row 9)

| Measured | Value (PostgreSQL 18.7, 2,000 rows) |
|---|---|
| `audit.organization_record` | 503 B per row with indexes |
| `audit.platform_record` | 442 B per row |
| `app.sign_in_failure` | 454 B per row |
| `app.telemetry_hour` | 114 B per row (provisional quota 2,160 rows per kind ≈ 0.25 MB per kind) |
| Server log per refused sign-in | 310 B |

Values move by about ±2 % between runs. **They are proposals, not decisions** (D-60/K-4, D-68, D-70 stay `OPEN`).

**Not done in part 9, and why:**
- **Tests with a small test disk for audit storage, counting table and telemetry** (AT-144 F1 with marks, AT-161, AT-182 with start and end marks, AT-183 with a quota). They test start and end marks and table limits whose values are `OPEN` (B-5).
- **What is covered now:**
  - F1 as built in part 8: a missing part or a storage failure gives the 503 and starts the storage state (SignInServiceTest);
  - a failed telemetry write keeps the counts (HourlyRefusalsTest);
  - a sign-out whose record cannot be stored changes nothing (ConsoleSessionsTest).

## 10. Defects found and corrected in part 9 (uncommitted)

| # | Defect | Correction | Test |
|---|---|---|---|
| P9-1 | Sign-in race under READ COMMITTED (§5) | One-statement T1 decision | SignInConcurrencyTest (14) |
| P9-2 | A request above 1 MB was read and answered 401 (NFR-SEC-006 requires a 1 MB limit, SRS §6.1 413) | `ConsoleRequestFilter` refuses above 1 MB with 413 `too_large`, also for chunked bodies | ErrorResponseTest |
| P9-3 | An unexpected failure did not give the SRS §6.1 answer 500 `unexpected` with `requestId` | Catch-all handler; the log gets only the class of the failure | ErrorResponseTest |
| P9-4 | The secret scan of uncommitted changes did not see new, untracked files | `check.sh` scans them too, with a self-test | check self-test |
| P9-5 | No precondition checks and no totals in `check.sh` | Added | Normal run |
| P9-6 | Commit `4f0a545` says "check PASSED (433 tests)", but that run had one failure (P9-1). The message cannot be changed without rewriting history, which is forbidden | Reported here | — |

## 11. Known limitations and open issues

| ID | Issue | Needs |
|---|---|---|
| B-2 | The agent cannot push | The Product Owner pushes |
| B-3 | System user `classguard-migrate` and the retention user and timer are not created (sudo) | Part 10 instructions or the Product Owner |
| B-5 | D-68, D-70, K-4 `OPEN`: counting-table limit, size warnings, final telemetry quota, F1 marks; hence the small-disk tests of §9 | Product Owner decision |
| B-6 | K-19 `OPEN`: removal of audit parts | Product Owner decision |
| O-9.1 | Uncommitted work of part 9 | Stays open by D-139. Note: the work is now in `cbf265c` (pushed by the Product Owner); closing the item is the Product Owner's decision |
| O-9.2 | Regression tests are named by behavior, not by finding ID | **Decided, D-140:** names stay |
| O-9.3 | Coverage is measured once, not in the build | **Decided, D-141:** no gate in M1, figures in M2 CI, no minimum |
| O-9.4 | AT-161, AT-182, AT-183 (small test disk) not done | **Decided, D-142:** wait for D-68, D-70, K-4; stays open with B-5 |

## 12. Git status

- When the report was first written, the part 9 work after `4f0a545` was not committed (instruction: no commit, no push).
- Later the Product Owner committed it as `cbf265c` and pushed it; `main` equals `origin/main`. That commit holds:
  - the code and test files of §10;
  - this report;
  - `CLASSGUARD_AGENT_GUIDE.md` and `CLAUDE.md`.
- The record of the acceptance (this status, the register entries D-139 to D-142, the readiness plan row) is not committed.

## 13. Acceptance request (answered 2026-12-25: D-139 to D-142)

The questions were:

1. Accept part 9 (this unlocks part 10, local instructions).
2. Permit committing and pushing the uncommitted work of §12.
3. O-9.2 (naming of regression tests) and O-9.3 (coverage in M2) as proposed.
4. Whether the small-disk tests of §9 wait for D-68/D-70/K-4 (proposed) or need provisional test values now.
