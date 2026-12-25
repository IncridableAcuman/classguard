# Phase 4 — M1 Part 5 (health route): Acceptance Report

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Basis | D-124 (order of the parts), D-126 (part 4 accepted, part 5 may start), SRS §6.4, NFR-OBS-002, D-91, D-96, D-123, AT-099 |
| Status | **READY FOR PRODUCT OWNER ACCEPTANCE.** This report does not accept part 5. |

## 1. What was built

| Item | Implementation |
|---|---|
| Route | `GET /health` (`platform.internal.web.HealthController`): no sign-in, HTTPS only (the server has no plain port, D-91). Body `{"status":"ok"}` with 200 or `{"status":"failed"}` with 503; `Cache-Control: no-store`. No version, component or reason. |
| Meaning | Healthy = a pool connection reads the structure version and it equals the version of this build (`platform.internal.storage.DatabaseHealth`). |
| Protection of the database | The route is public. At most one check runs at a time (own thread), a result is reused for 2 s, and an answer never waits more than 3 s. Many requests therefore make at most one database query every 2 s. |
| Other health routes | none: `/readiness`, `/live`, `/actuator/*` give 404 (D-96); other methods on `/health` give 405 without details |

## 2. Tests

`./gradlew --no-daemon cleanTest build`, 2026-12-25: **BUILD SUCCESSFUL, 297 tests, 0 failures, 0 errors, 0 skipped** (part 4: 289).

| Class | Tests | What it shows |
|---|---|---|
| HealthEndpointTest (new) | 4 | exact body and headers over TLS without sign-in; no other health route, only GET, plain HTTP not served; wrong structure version → 503 `failed`, recovers; **AT-099**: database stopped → 503 `failed` after **5.0 s** (limit 30 s), no internal detail, recovers after the restart without a server restart, no secret in the output |
| DatabaseHealthTest (new) | 4 | healthy only with the expected version; a hanging database is reported within the limit and not checked twice at the same time; reuse for 2 s; 20 parallel requests → 1 check |
| All others | 289 | no regression |

No test container was left behind.

## 3. Open points

| # | Item |
|---|---|
| O-1 | Part 4's O-1 (system user `classguard-migrate`) is still open; it does not affect part 5. |
| O-2 | AT-099 asks for "reported within 30 seconds". The test measures the time from the stop to the first 503 seen by polling every 0.5 s. A monitoring system outside the server is not part of M1 (D-29). |

## 4. ACCEPTANCE REQUEST

The Product Owner is asked to accept M1 Part 5 (`/health`, AT-099 PASS with 5.0 s). Part 6 (logging) starts only
after this acceptance.
