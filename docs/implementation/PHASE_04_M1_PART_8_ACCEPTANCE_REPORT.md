# Phase 4 — M1 Part 8 (sign-in foundation): Acceptance Report

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Basis | D-130 (part 7 accepted), readiness plan §1 row 8 and §2 row 8, D-132 (K-22 variant 3), D-133 (Argon2id library), D-134 (ADR-024 for part 8), D-135 (sign-in measurement), D-41, D-50 to D-55, D-58, D-60 to D-63, D-66, D-74 to D-77, SECURITY_ARCHITECTURE §2, §2.2, DATABASE_ARCHITECTURE §3, SRS FR-IAM-001 to FR-IAM-004, FR-IAM-007, FR-AUD-004, NFR-OBS-004, NFR-SEC-006 |
| Status | **ACCEPTED by the Product Owner on 2026-12-25 (D-136); choices C-1 to C-8 confirmed (D-137).** |
| Commits | `2b15ec3` (8.1), `f393f42` (8.2), `a7aa629`, `87a0618` (8.3), `83e0f49`, `e34afd3`, `a571d66` (8.4), `022b885`, `2b02e9b` (8.5), `f28f068` (8.6), `c7f1ceb` (8.7), `df302c0` (8.8), `315aec2` (8.9), `83cec90` (8.10), `16fac47` (8.11), fixes `d37b217` (strict JSON) and `5a49f56` (limits for parallel attempts) |

## 1. What was built

| Item | Implementation |
|---|---|
| Passwords (ADR-012, D-133) | Argon2id through BouncyCastle 1.87; about 27 ms per check on the developer computer. Passwords are stored only with the `$argon2id$` prefix. |
| Password gate (D-52, D-58, D-63) | 4 parallel calculations, 2 s longest wait, a queue of 16. A full gate or a full wait gives the overload state; the state ends as soon as a place is free and nobody waits. |
| Early lookups (change file `0006`) | Function owner `classguard_lookup_owner`. `lookup.sign_in_account` and `lookup.user_session` (later also `lookup.user_known_browser`, change file `0007`) are `SECURITY DEFINER` functions with a fixed search path. They find the account without an organization context and return only the columns the step needs. |
| Password step (D-132) | T0 reads the storage state and gives 503 before any check. T1 commits a `pending` attempt row. The password check runs outside every transaction. T2 writes every result and closes the row in one transaction. The answer comes only after T2 (D-77). Every refusal is the same 401 `sign_in_refused`. Overload, storage state and every storage failure give the same 503 `overloaded`, without `Retry-After`. |
| Limits (FR-IAM-003) | (a) account and address 5 in 15 minutes; (b) address 50 in 15 minutes; (c) account 50 password failures in 1 hour; 15 minutes of waiting time. An IPv6 address counts as its /64 network. The counting key is an HMAC from a secret file (`classguard.sign-in.failure-key-file`, at least 32 bytes). Operators have a key of their own kind. **Parallel attempts (fix `5a49f56`):** T1 of every password step is serialized by the lock of one row (`app.sign_in_serial`, change file `0010`). Under that lock T1 checks the waiting time and the limits, so an attempt whose limit is already reached is blocked before any calculation. |
| Audit of sign-in (FR-AUD-004/1, /2, /10) | Single records up to 200 per hour and 2,000 per day per log. Above that, failures, blocked attempts and combined starts are counted in 15-minute UTC windows. The first start of a waiting time per day and existing account is a single record. An unknown organization, unknown account or wrong form is recorded only with the reason, never with the typed text. |
| Storage state, F1 (FR-AUD-004/6, /11, /12) | A failed T2 or a missing present audit part starts the storage state. From then on, every sign-in gets the 503 before any check. The state ends only after a successful check. |
| Routes (Spring Security) | `POST /api/v1/session`, `POST /api/v1/operator-session`, `GET /api/v1/me`, `DELETE /api/v1/session`. Every other route is refused (`denyAll`). A changing request needs exactly the console's `Origin` (403 `origin_refused`) and JSON (415). Security headers are set. **Strict JSON (fix `d37b217`):** an unknown field or a value of the wrong type gives 400 `malformed`, also on sign-in (AT-084). |
| Sessions (FR-IAM-004) | Cookies `__Host-cg_user` and `__Host-cg_operator` (`Secure`, `HttpOnly`, `SameSite=Strict`, path `/`, no domain). Only the SHA-256 hash of the value is stored. Limits: 30 minutes without activity and 12 hours in any case; both hold without storage. A complete sign-in ends the earlier session of either kind in this browser (D-55). Two session cookies end both sessions and give 401. Sign-out stores the end and its audit record in one transaction, otherwise 503. A disabled account or a suspended organization ends the session. `GET /api/v1/me` shows user, organization (empty for an operator), role and permissions of SRS §5. |
| Normal program and second factor (SECURITY_ARCHITECTURE §2.2) | The normal program answers a correct password with `nextStep: register_factor` and opens no session. An architecture test keeps every completion by password alone out of the normal program. |
| Separate insecure-test build (AT-004 build part) | Source sets `insecureTest` and `insecureTestMigrate`, with `classguard-insecure-test.jar` and its own migration and retention commands. The jars are not part of `assemble`. Only this build completes a sign-in by password, and it starts only on a database with the test mark and a private address. It shows a warning at start and sends the header `X-ClassGuard-Build`. The normal server, migration and retention refuse a marked database. |
| Operator sign-in | Same order, limits and neutral answers as for users; records go to the platform log. Operator accounts are created directly in the test data, as the readiness plan says. |
| Known browsers (FR-IAM-003/3 to /6, D-50, D-51) | Cookie `__Host-cg_browser`, at most 8 values. The hash is bound to the sign-in name, the address and the value. Valid for 90 days, and a later sign-in does not extend this. A known browser has its own limit of 5 failures in 15 minutes. When that limit is reached, the browser is ended with a record and a waiting time (a) starts. A known browser can sign in during a waiting time of (a) to (c). |
| Deletion of failed sign-ins (D-41, D-53, DATABASE_ARCHITECTURE §3) | A separate program `classguard-retention.jar` with its own role `classguard_retention`: one connection, no bypass, timeouts, and only the rights of change file `0008`. It deletes rows older than 24 hours in batches of 10,000 and writes one platform record per run. It refuses the application account, superuser or `BYPASSRLS`, a test database, and another structure version. It is started by command and in tests. |
| OpenAPI (ADR-024, D-134) | `api/openapi.yaml` (OpenAPI 3.1) for the four routes. A contract test checks two things: the `/api` routes of the server and of the file are the same, and real HTTPS requests and answers agree with the file. The test-only library is `com.atlassian.oai:openapi-request-validator-core` 3.0.0, the new name of `swagger-request-validator-core` (Maven relocation). |
| Sign-in measurement (NFR-OBS-004, D-135) | Sign-ins refused with 503 are counted in memory and written once per finished hour to `app.telemetry_hour` (change file `0009`). The quota is provisional: at most 2,160 rows per kind and nothing older than 90 days. A failed write blocks nothing and the counts stay in memory. |
| Structure version | 10 (`StructureVersion.EXPECTED`). |

## 2. Not built in part 8, and why

| Item | Reason |
|---|---|
| Limit of the counting table and its 503 (D-76, F-7); `table_full` in the telemetry | The value of the limit is `OPEN` (D-68). |
| Sizes of audit log, server log and counting table with warnings (NFR-OBS-004) | The limits are `OPEN` (D-68, D-70, K-4). |
| System user `classguard-retention`, its password setup in `database/scripts`, daily timer | Like B-3, this needs `sudo` on the computer. The program and the account in the database exist. |
| Removal of expired sessions, known browsers and links | These belong to later tasks of the daily retention run; rights for them come with those tasks. |
| Operator command (setup of operator accounts) | The readiness plan creates operator accounts directly in the test data in part 8. |
| Second factor, recovery (FR-IAM-002) | Later part. Until then the normal program opens no session at all. |
| AT-012 "the build fails for a route without a permission entry" | Every route that is not listed is refused at run time (`denyAll`), and the contract test fails the build for a route that is not in `api/openapi.yaml`. A separate list of permission entries per route does not exist yet: the four routes need only a session or nothing. Building it with the first route that needs a permission is proposed (choice C-8). |

## 3. Tests

`./gradlew cleanTest build`, 2026-12-25: **BUILD SUCCESSFUL, 429 tests, 0 failures, 0 errors** (part 7: 343). All database tests use real PostgreSQL 18.7 with the real accounts over TLS.

| Class | Tests | What it shows |
|---|---|---|
| `PasswordHashingTest`, `PasswordGateTest` | 2, 4 | Argon2id form; parallel limit, longest wait, queue limit, end of the overload state. |
| `EarlyLookupTest` | 2 | The lookup functions return only their columns and work without an organization context. |
| `SignInServiceTest` (AT-002, AT-003, AT-006, AT-113 parts) | 13 | Success with session and record; the normal program opens no session; every refusal is the same and records only the reason; a suspended organization refuses the correct password. Limit (a) holds and the waiting time ends after 15 minutes (controlled clock). Limits (b) and (c) hold. **Of 50 parallel attempts at most 5 are calculated.** Failures above the record limit are counted. Overload comes first and leaves nothing. A failure in T2 gives 503 and the storage state. A missing audit part gives 503. Refusals are counted for the telemetry. |
| `OperatorSignInTest` | 5 | Operator success, normal program, neutral refusals in the platform log, waiting time, key of its own kind. |
| `KnownBrowserTest` (AT-113 part) | 9 | 90 days without extension; sign-in during a waiting time; own limit, end and waiting time; no effect for another account or after 90 days; hash only; operators; at most 8 values. |
| `ConsoleSessionsTest` (AT-007 service part) | 14 | 30 minutes and 12 hours with a controlled clock, also when the end cannot be stored; disabled account or suspended organization; sign-out with one record, or nothing; ending only this browser's session; operator sessions. |
| `SessionRouteTest` (AT-001, AT-004, AT-084, AT-101 parts) | 5 | Normal build over HTTPS: `register_factor` without a cookie; the same 401 without a waiting time; exact `Origin` and JSON; routes without a session refused; headers; no credential and no typed value in the log. |
| `SessionLifecycleRouteTest` (AT-001 API part, AT-007 route part) | 10 | Insecure-test build: cookie, `/me`, read-only role, sign-out, D-55 across both kinds, two cookies, other cookies, the session value in no log line, operator flow. |
| `OpenApiContractTest` | 4 | Route list equals the file; user, operator and error answers agree with the file; unknown field and wrong type give 400. |
| `InsecureTestBuildTest`, `InsecureTestCommandsTest`, `NoSecondFactorBypassTest` (AT-004 build part) | 2, 2, 3 | The test build refuses an unmarked database and a public address; its commands run only on a marked database; the normal commands refuse it; no bypass in the normal program. |
| `RetentionProgramTest` (AT-021 part) | 5 | 25-hour rows deleted, 23-hour rows kept, one platform record; 10,001 rows in batches; wrong settings refused without showing values; only the rights of its task; test database refused. |
| `HourlyRefusalsTest` | 3 | One row per finished hour and kind; quota and 90 days; a failed write keeps the counts. |
| `At107RightsListTest` (AT-107 part) | 5 | The real database equals the written list, with the new roles, tables, functions and rights. |

## 4. Choices made by the agent (please check)

| # | Choice | Basis |
|---|---|---|
| C-1 | T1 of all password steps is serialized by one row lock (`app.sign_in_serial`). Advisory locks stay refused for modules. At most 4 T1 can wait (the gate), so the 5 s `lock_timeout` is not reached. | FR-AUD-004/7, AT-006; D-132 unchanged |
| C-2 | Ending an earlier session by a new sign-in (D-55) writes no audit record; it is not in the list of FR-AUD-004/4. If that end cannot be stored, the sign-in answers 503 without a cookie. | FR-AUD-004/4, FR-IAM-001/8 |
| C-3 | Failures with a valid known browser never count for (a) to (c), also after the browser was ended. | FR-IAM-003/3, /4 |
| C-4 | The audit action for the end of a known browser is `access.known_browser_ended` (the form `area.event` forbids `known_browser.ended`). | Part 7 choice of the action form |
| C-5 | Operator permissions are `org.manage`, `service.view` and `release.manage`; the API role `read_only` is shown as `read_only_operator`. | SRS §5 |
| C-6 | Retention deletes by `occurred_at` older than exactly 24 hours, in batches of 10,000, one platform record per run. | D-41, D-53 |
| C-7 | Telemetry is written every 5 minutes for finished hours; the counts of the running hour are lost when the server stops. | D-135 |
| C-8 | A list of permission entries per route (AT-012) is built with the first route that needs a permission. | AT-012, FR-IAM-007/2 |

## 5. Open items

| # | Item |
|---|---|
| O-1 | D-68, D-70: limit of the counting table, sizes and warnings; the telemetry quota is provisional. |
| O-2 | Retention: system user, password setup, daily timer (`sudo`, like B-3). |
| O-3 | AT-001 E2E (console, M2), AT-004 rest (second factor), AT-005. |
| O-4 | AT-081 secret scan and AT-084 for long values and script code are not tested as such in part 8. |
| O-5 | B-2: the agent cannot push to GitHub; the owner pushes. |

## 6. Acceptance request

The Product Owner is asked to decide whether **M1 Part 8 is ACCEPTED**, and to confirm or change choices C-1 to C-8. The next part starts only after this decision.
