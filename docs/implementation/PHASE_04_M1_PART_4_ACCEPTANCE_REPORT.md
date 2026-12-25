# Phase 4 — M1 Part 4 (Liquibase migration program): Acceptance Report

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Authorization | Product Owner, 2026-12-25: "M1 Part 4 — Liquibase. Part 4 ni boshlashga ruxsat beraman" (after D-125) |
| Basis | ADR-006, D-94, D-95, D-118 (H-2), D-119 (AT-195/196 move), D-122 (NV-6), P3-3 (M-3), P3-11 (variant A), C-14, D-121 |
| Status | **ACCEPTED by the Product Owner on 2026-12-25 (D-126).** O-1 (system user) stays open. AT-193 PASS (D-127). The rest of this report is the evidence as it was presented. |

## 1. What was built

| # | Item | Implementation |
|---|---|---|
| 1 | H-2 health check (D-118) | `database/compose.yaml`: `gosu postgres pg_isready -q -h /run/postgresql -d classguard` (Unix socket, local peer line) |
| 2 | Separate migration program (D-94, C-14) | Gradle source set `migration` with its own entry point `uz.classguard.migration.MigrationProgram`. `installMigration` builds `build/migration-dist/` (jar plus `lib/`: Liquibase 5.0.5, pgjdbc, no Spring). Liquibase is not on the server's run-time class path (`verifyRuntimeClasspath`). |
| 3 | Change files (D-95, ADR-006) | `src/migration/resources/db/changelog/`: `0001-structure-version.sql` (one row, application SELECT only) and `0002-context-check.sql` (check table with forced RLS for the organization and platform context; application SELECT/INSERT/DELETE; the version update checks its row count). Formatted SQL, forward only. Usage data is off (`liquibase.analytics.enabled=false`). |
| 4 | Server start check (D-94) | `StructureVersion.EXPECTED = 2`, shared by both programs. The server refuses to start if the version is missing, older or newer (`DatabaseStartupException`, no secret in the message). |
| 5 | Migration account (P3-11) | `roles.sql`: `classguard_migration` LOGIN, no other attributes, CONNECTION LIMIT 2, `lock_timeout` 10 s, CONNECT on `classguard`. Schema `app` is owned by the migration account; the application has USAGE only. `pg_hba.conf`: one `hostssl … classguard_migration … scram-sha-256` line. |
| 6 | Program safety | TLS verify-full, SCRAM with channel binding, loopback URL only. The secret comes only from a file (D-105/D-113, owner = the process user). The program refuses an account that is the application, a superuser, BYPASSRLS, CREATEROLE, or not the owner of `app`. One run at a time (Liquibase lock; a second run waits at most 1 minute). Exit codes: 0 done, 2 settings, 3 database. It ends with an error unless the version equals the expected one. |
| 7 | AT-195/196 moved (D-119) | `MigrationSettings`: migration account = `classguard_app` refused (AT-195). The same file as the optional `classguard.migration.application-password-file`, including a hard link, or a file that cannot be checked, is refused (AT-196). |
| 8 | System user (P3-11 A) | `database/scripts/install-migration-user.sh` (root): user `classguard-migrate` (system user, nologin, no home, not in docker/sudo/adm), `/opt/classguard/migrate` (root:classguard-migrate 750/640), `/etc/classguard/migrate` (700/600; random password, never shown). `setup.sh` sets the migration verifier through `sudo -u classguard-migrate`, so only the verifier leaves that user. `migrate.sh` runs the program as that user. `check-migration-user.sh` checks 11 restrictions. |
| 9 | NV-6 (D-122) | `At193Nv6LiquibaseTest`: own container, roles `cgt_*`, real sign-in of `cgt_migr` (TLS and SCRAM) |

## 2. Build and tests

`./gradlew --no-daemon cleanTest build`, run once on 2026-12-25: **BUILD SUCCESSFUL, 289 tests, 0 failures, 0 errors, 0 skipped** (part 3 had 257).

| New or changed class | Tests | What it shows |
|---|---|---|
| MigrationSettingsTest (new) | 8 | settings, AT-195, AT-196 (same file, hard link, file that cannot be checked), secret file rules, no secret in messages |
| MigrationProgramTest (new) | 8 | empty database gets both files and a second run applies nothing; file 1 first and file 2 later gives a **structure equal** to both at once (tables, columns, constraints, policies, owners, ACLs, RLS, journal); a failed change set is undone (table, data and version change gone, lock released); a changed applied file is refused (checksum); the lock blocks a second run; an account that does not own `app` is refused; the migration account has no rights beyond its schema and the forced RLS also binds it; the check table separates the organization and platform context |
| MigrationProgramProcessTest (new) | 2 | packaged jar as its own process: Main-Class, change files inside, no test change log, no Spring/Tomcat/Hikari/Testcontainers in `lib/`; exit 2 without settings; exit 0 against the migrated database |
| MigrationArchitectureTest (new) | 4 | the program depends only on the JDK, Liquibase and the two shared classes; the server never uses the program or Liquibase; the shared classes use only the JDK |
| At193Nv6LiquibaseTest (new) | 2 | NV-6 variants 1a and 1b (§4) |
| DatabaseStartupTest | 13 (+1) | the server refuses a database that was never migrated, an older and a newer version, and starts at the expected version |
| ApplicationRoleSecurityTest | 29 (+7) | the application cannot create in `app`, drop or relax the RLS of the check table, change the version, or write the journal or lock; the migration account's attributes and its ownership of `app` |
| Parts 1–3, all other classes | unchanged | no regression; every test database is now migrated by the real program (`TestDatabase.migrate()`) |

Every container used the pinned digest. No test container was left. `savdocrm-postgres` was unchanged (same ID and StartedAt).

## 3. H-2 verification (isolated Compose project `classguard-verify`, fake secrets)

| Criterion | Result |
|---|---|
| 1. Compose healthy | **PASS**: healthy 6 s after `start.sh` |
| 2. No FATAL lines in 60 s | **PASS**: 0 FATAL in 60 s, 0 since the start (before: 2 every 5 s) |
| 3. Unhealthy when PostgreSQL does not answer | **PASS**: PostgreSQL frozen with `docker kill --signal=SIGSTOP`, the check returns 2 ("no response"), unhealthy after 12 failures (96 s), healthy again 5 s after SIGCONT. Note: a signal to PID 1 from inside the container is ignored, so the first two attempts did not stop anything and are not counted. The 15 FATAL lines in this window come from the simulation itself (13 checks that timed out, 2 from my host TCP probe). |
| 4. Host verify-full unchanged | **PASS**: `psql sslmode=verify-full require_auth=scram-sha-256 channel_binding=require` as `classguard_app` gives TLSv1.3 |
| 5. Testcontainers unaffected | **PASS**: the tests wait for the log line, not the health check; 289/289 |

Same session, end to end on the Compose database:
- The server refused to start with "no structure version found".
- The packaged migration program ran twice: 2 change sets, then 0, exit 0, no secret in the output.
- The server then started in 2.0 s with 5 `classguard_app` sessions and 0 migration sessions.

Afterwards only the verify project's container, network and volume were removed. The Docker state equals the snapshot from before, and the fake secrets were deleted.

## 4. NV-6 results (PostgreSQL 18.7, Liquibase 5.0.5)

| Point | Result |
|---|---|
| 1a | **CONFIRMED.** `cgt_audit.t6` owner = `cgt_owner`; `databasechangelog` and `databasechangeloglock` owner = `cgt_migr`; `current_user` in change set 2 = `cgt_migr`; a second run applies nothing |
| 1b | Recorded: **no error**. `t6` owner = `cgt_owner`, journal row written by `cgt_migr`, lock released, `cgt_owner` has no right on the journal. The expected 42501 does not occur because Liquibase commits a change set and writes its journal row in a separate transaction, so `SET LOCAL ROLE` has already ended. |

Raw output: `server/build/at193/nv6-evidence.txt` (written again by every build).

## 5. Not done, and open points

| # | Item | State |
|---|---|---|
| O-1 | **The system user `classguard-migrate` does not exist yet.** Creating it needs root, and `sudo` asks for a password. The scripts are ready but **NOT RUN**. The Compose end-to-end run above used my own user with a fake secret. | Needs the Product Owner: run `sudo database/scripts/install-migration-user.sh`, then `database/scripts/setup.sh`, `database/scripts/migrate.sh` and `database/scripts/check-migration-user.sh` |
| O-2 | A change set and its journal row are **not one transaction** (NV-6 1b). If the program is killed in between, the next run fails loudly (for example "relation already exists") instead of skipping, so nothing is applied twice silently. Repair would be by hand. | Risk recorded; proposal: every change file stays transactional and the operator repair is described in part 8 (operations). Not a decision. |
| O-3 | A Liquibase lock left by a killed run blocks the next run for 1 minute, then fails. It is released by an administrator (`UPDATE app.databasechangeloglock SET locked = false`). | Operations note for part 8 |
| O-4 | Forced RLS also binds the migration account (owner). Future data changes in RLS tables must set the context inside the change set, or their row count check fails. | Rule for later change files |
| O-5 | AT-193: every mandatory point now has a result. Changing its status from `PROPOSED` / setting PASS is a Product Owner decision (D-122). | Waiting for the PO |
| O-6 | Name `app` of the schema was "proposed" in DATABASE_ARCHITECTURE §3.1 and is used as written | No change to decisions |
| O-7 | Liquibase's usage data switch was set through `AnalyticsArgs.ENABLED` (key `liquibase.analytics.enabled`). Outbound network traffic was not measured separately. | NOT RUN (network capture) |

## 6. Git

- `206270d` feat(storage): close M1 part 3 and record its acceptance
- `dd8446e` docs: add project README
- Part 4 commit: see the commit that contains this report.
- **Push: FAILED.** The remote is HTTPS (`github.com/IncridableAcuman/classguard`) and there are no credentials on this machine (no `gh`, no credential helper, no SSH key). Per the instruction, no credentials were set up. Local `main` is ahead of `origin/main`.
- `CLASSGUARD_AGENT_GUIDE.md` (the user's untracked file) is not committed.

## 7. ACCEPTANCE REQUEST

The Product Owner is asked to decide:

1. **Accept M1 Part 4** on the evidence above (289/289, H-2 criteria 1–5 PASS, NV-6 run), **or** accept it only after O-1 (system user created and `check-migration-user.sh` all PASS).
2. AT-193: set the status per D-122 now that NV-6 has a result (O-5).
3. Take note of O-2 to O-4 as rules and risks for parts 7 and 8.

Part 5 (health endpoint) is not started until part 4 is accepted.
