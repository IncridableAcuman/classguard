# Phase 4 — M1 Part 6 (structured logging): Acceptance Report

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Basis | D-124 (order), D-128 (part 5 accepted, part 6 may start), readiness plan §1 row 6, NFR-OBS-001, OBSERVABILITY_AND_OPERATIONS §2, ADR-025 (`PROPOSED`), AT-071 (part) |
| Status | **READY FOR PRODUCT OWNER ACCEPTANCE.** This report does not accept part 6. |

## 1. What was built

| Item | Implementation |
|---|---|
| Structured lines | `platform.internal.logging.ClassGuardLogFormatter` (Spring Boot `logging.structured.format.console`): one JSON object per line. The filter is an **allow-list of fields**: `time`, `level`, `logger`, `thread`, `message`, `request`, `organization`, and for request lines `method`, `route`, `status`, `duration_ms`. For a failure, `error` holds exception classes and stack frames **without messages** (driver or library messages can hold values). Any other context key or key-value pair is dropped. Line breaks are escaped, so one event stays one line. |
| Request number | `platform.internal.web.RequestLogFilter`: a new random number for each request. It is put into the context of all of that request's log lines and into the response header `X-Request-Id`, so a failure can be followed. A number sent by the client is ignored. |
| Request line | One line per request with method, route **pattern** (never the path or query string, so no value from a URL is logged), status and duration. No header and no body. |

## 2. Not built in part 6, and why

| Item | Reason |
|---|---|
| Measurement of failed and overloaded sign-ins | Sign-in exists only from part 8. The readiness plan says this part is "finished after part 8". No speculative counters were built. |
| Telemetry store of D-60 (readiness §1.1, row 6: hourly records, own quota, 90 days) | Its quota and sizes are `OPEN` (D-68, D-70, ADR-025 `PROPOSED`); its table belongs to the data model. Stopped as dependent on an open decision; nothing was built. |
| Log size limit | In deployment the system journal holds standard output; journal limits belong to deployment (D-29), not M1. |

## 3. Tests

`./gradlew --no-daemon cleanTest build`, 2026-12-25: **BUILD SUCCESSFUL, 301 tests, 0 failures, 0 errors, 0 skipped** (part 5: 297). Every earlier test now runs with the JSON log format: no regression.

| Class | Tests | What it shows |
|---|---|---|
| ClassGuardLogFormatterTest (new) | 3 | permitted fields only (a secret in a context key or key-value pair is dropped); exception classes and frames without messages (a secret in an SQL message is not written); line breaks escaped, no forged fields |
| StructuredLoggingTest (new) | 1 | the running server over TLS: every line is JSON with permitted fields; the request line carries the number from `X-Request-Id`; the route is `/health` for `/health?password=…` and a pattern for an unknown path; query value, path value and a client-sent request number never appear; no secret of the run appears (AT-071, part) |

## 4. Open points

| # | Item |
|---|---|
| O-1 | An unmatched request is logged with the route `/**` (the pattern of Spring Boot's static-resource handler; the server has no static files). It is a pattern, not a value. Turning that handler off is possible later and is not needed for part 6. |
| O-2 | `message` is written as the code wrote it. Messages of libraries (Spring, Tomcat, Hikari, pgjdbc) are kept as they are; no secret was found in any test output. AT-071 is completed after part 8 with sign-in data. |
| O-3 | Part 4's O-1 (system user `classguard-migrate`) is still open. |

## 5. ACCEPTANCE REQUEST

The Product Owner is asked to accept M1 Part 6 (structured logging with request number, AT-071 part). Part 7 (data
model with organization) starts only after this acceptance.
