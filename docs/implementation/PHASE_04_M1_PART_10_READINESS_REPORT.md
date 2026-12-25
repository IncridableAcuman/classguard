# Phase 4 — M1 Part 10 (local instructions): Readiness Report

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Basis | D-139 (part 9 accepted), readiness plan §1 row 10 ("Setup, start, test, reset of the local database. A clean computer works by following the text"), DATABASE_ARCHITECTURE §3 and §7 (local reset), D-81, D-94, D-105, P3-11, P3-15 |
| Status | **Audit done; Q-1 to Q-4 answered (D-143 to D-147); implementation plan in §12.** Part 10 code has not started: it waits for B-3 (§4.1), proven by the Product Owner's real output |
| Result | **Waiting for B-3.** |

## 1. Scope of part 10 (readiness plan §1)

Part 10 writes one text that leads a developer on a clean Ubuntu 24.04 computer from nothing to a running, tested server. Its steps are: setup, start, test, stop, reset of the local database, recovery from usual failures. It adds no business function.

**Acceptance (plan):** a clean computer works by following the text.

## 2. What exists today (checked in the repository and on this computer)

| Item | Present | Checked how | Notes |
|---|---|---|---|
| Local PostgreSQL | `database/compose.yaml` (postgres 18.7 pinned by digest, loopback `127.0.0.1:5442`, read-only, capabilities dropped, TLS only) | File read | No `classguard-local` volume exists on this computer, so the local flow was never run here end to end in this session |
| Secret directory | Scripts require `CLASSGUARD_SECRETS_DIR` with mode 700 and files with mode 600, one link, owned by the user (`common.sh`) | File read | **No script creates the directory or the files `postgres-admin`, `app-db`.** The text must say how, without showing a secret |
| Database TLS | `prepare-tls.sh` / `start.sh`: new authority and server certificate each start; the authority key is deleted | File read | — |
| Roles and rights | `setup.sh` + `setup/roles.sql`; passwords as SCRAM verifiers through standard input | File read | Sets passwords only for `classguard_app` and (if its system user exists) `classguard_migration`. **Not for `classguard_retention` and not for `classguard_partition_maintenance`** |
| Migration | `install-migration-user.sh` (sudo), `migrate.sh` (sudo), `check-migration-user.sh` (sudo); Gradle `installMigration` | File read; `id classguard-migrate` → no such user; `/opt/classguard`, `/etc/classguard` missing | **B-3 open:** the server refuses to start without the structure version, so nothing runs before this step |
| Retention | `classguard-retention.jar` (Gradle `installRetention`), role `classguard_retention`, `pg_hba` line | File read; `id classguard-retention` → no such user | **No install script, no password setup, no systemd service or timer** (O-2 of part 8) |
| Audit parts | Migration made the present month and the next two (`audit.create_parts(2)` in change file 0003); only `classguard_partition_maintenance` may run it later | File read | **No program, system user or timer runs it later.** See §6, finding R-1 |
| Server start | `server/scripts/run-local.sh`: new TLS material per run in a private temporary folder, secrets from files | File read | Makes `sign-in-failure-key` if missing. It warns because it runs as the developer, not a separate server user (P3-15 DK-D, time-limited M1 exception) |
| Health and logs | `GET /health`; structured log lines on standard output with a request number | Tests of parts 5 and 6 | Docker logs of the database are capped at 3 × 10 MB |
| Tests | `scripts/check.sh` (lock, all tests, both scans) | Part 9, D-139 | Needs Docker and network for the dependency scan |
| Stop and start again | Server: Ctrl+C; database: `docker compose ... stop` and `start.sh`, which makes new TLS material while the data volume stays | File read | No text describes it yet |
| Reset of the local database | — | `grep` | **No script.** DATABASE_ARCHITECTURE §7 names it for part 10 |
| Recovery guide | — | — | Missing |
| README | Describes the local flow | File read | **Out of date:** its status table says part 4 is in progress and parts 5 to 8 are planned |
| Tools on this computer | Ubuntu 24.04.3, OpenJDK 21.0.13 at `/usr/bin/java` (the path `migrate.sh` uses), Docker with Compose v5.0.1, OpenSSL, Python 3 | Commands run | Port 5442 is free |

## 3. Checked, and not checked

**Checked:**
- every file named in §2;
- system users and folders on this computer (missing);
- tool versions;
- the free port;
- that the scripts ask for sudo only where noted.

**Not checked:**
- the full flow on a clean computer or virtual machine;
- `install-migration-user.sh`, `check-migration-user.sh` and `migrate.sh` in this session (they need sudo);
- a run of `run-local.sh` against a migrated local database in this session.

## 4. B-3: actions that need sudo (for the Product Owner)

**The agent stops here.** It does not run sudo and does not weaken any rule.

### 4.1 Migration system user (scripts exist, part 4)

| Step | Why | Command (repository root) | Expected | How to check |
|---|---|---|---|---|
| 0 (no sudo) | The install script copies the built program | `(cd server && ./gradlew --no-daemon installMigration)` | `server/build/migration-dist/classguard-migrate.jar` and `lib/` | `ls server/build/migration-dist` |
| 1 (sudo) | The migration account must run as its own system user. Its password file is readable by nobody else, and the user has no login, no home, no docker and no sudo (P3-11, D-94) | `sudo database/scripts/install-migration-user.sh` | "Installed: user classguard-migrate, program /opt/classguard/migrate, secret /etc/classguard/migrate/migration-db (not shown)." | step 2 |
| 2 (sudo) | Proves the user can do nothing beyond the migration | `database/scripts/check-migration-user.sh` (asks for the sudo password) | Every line `PASS`, exit 0 | its output |

After that, as yourself, the local flow continues:
1. `export CLASSGUARD_SECRETS_DIR=…`
2. `database/scripts/start.sh`
3. `database/scripts/setup.sh` (now also sets the migration password)
4. `database/scripts/migrate.sh` (asks for sudo, runs the program as `classguard-migrate`)

Expected result: structure version 10.

### 4.2 Retention system user and daily timer (no script yet)

These need new scripts or files. That is part 10 work, so they are **not prepared as commands to run now**. Planned shape, like 4.1:
- system user `classguard-retention`: system user, own group, no home, `nologin`, no docker, sudo or adm group;
- program in `/opt/classguard/retention`: `root:classguard-retention`, directories 750, files 640;
- secret in `/etc/classguard/retention`: owned by the user, directory 700, file 600;
- verifier set by `setup.sh` the same way as for migration;
- systemd `classguard-retention.service` (`User=classguard-retention`, `NoNewPrivileges=yes`, `ProtectSystem=strict`, `ProtectHome=yes`, `PrivateTmp=yes`) and `classguard-retention.timer` (daily).

Check:
- `systemctl list-timers classguard-retention.timer`;
- a manual `sudo systemctl start classguard-retention.service`, then exit 0 in `journalctl -u classguard-retention`, and one platform record "retention run".

Installing a systemd unit on the developer computer is a system change, so it needs your permission (Q-2).

## 5. Work of part 10 (after permission)

1. **One text** (`docs/LOCAL_DEVELOPMENT.md`, and a short README section that points to it). It covers:
   - requirements;
   - secret directory and files (made with `head -c 32 /dev/urandom | base64` under `umask 077`, never shown);
   - build;
   - B-3 steps;
   - start, setup and migrate;
   - start of the server;
   - check of `/health` with the authority of the run;
   - `scripts/check.sh`;
   - stop and start again;
   - reset;
   - recovery table.
2. **Reset script** for the local database only. It removes the container and the volume `classguard-local_classguard-pgdata` after an explicit confirmation; it refuses any other Compose project.
3. **Retention install and timer** (§4.2), if Q-2 is answered yes.
4. **Audit parts** (R-1), as decided in Q-1.
5. **README status** updated (parts 1 to 9 accepted).
6. **Recovery table** for:
   - port in use;
   - wrong mode of the secret directory;
   - Docker not reachable;
   - structure version mismatch;
   - new TLS material after `start.sh`;
   - expired local authority;
   - sign-in 503 because of the storage state.
7. **Proof:** run the whole text on a clean Ubuntu 24.04 virtual machine (or a new user account; see Q-3) and write down each output.

## 6. Findings of this audit

| ID | Finding | Effect | Needs |
|---|---|---|---|
| R-1 | Audit parts are made only by the migration (present month + 2). Nothing creates later parts, and `classguard_partition_maintenance` has no password setup | On a local database created now, the next part (March 2027) is missing at the safety deadline (7 days before March, 2027-02-22). From then sign-in answers 503 (state S, FR-AUD-004/11), and from 2027-03-01 state Z. A new migration does not help, because change file 0003 runs only once | Q-1 |
| R-2 | No script creates the secret directory and its files | A clean computer cannot follow the README | Part 10 text |
| R-3 | No reset of the local database | Required by readiness plan §1 and DATABASE_ARCHITECTURE §7 | Part 10 script |
| R-4 | README status is out of date | Misleading | Part 10 |
| R-5 | No first account can be made locally: there is no operator command and no setup route (no default password by rule) | Following the text, a developer can start, check health and run tests, but **cannot complete a sign-in** with the normal build | **Decided by D-145: not part 10.** Open item for later: safe Super Admin bootstrap (one-time token or another safe mechanism, audit record, repeated attempts refused) |

## 7. Security limits that part 10 keeps

- Secrets only in files: mode 600, directory 700, never on a command line, in the environment or in Docker metadata, never shown.
- No default Super Admin password; no public registration.
- Migration and retention only as their own system users. The server never migrates and never uses Docker.
- TLS only, both to the server and to the database. Local authorities live for a short time and are never added to a trust store.
- The reset touches only the local Compose project; no `git clean` and no removal outside it.
- No sudo by the agent.

## 8. Questions for the Product Owner (part 10 cannot start before them)

| ID | Question | Options |
|---|---|---|
| Q-1 | How are later audit parts made on the local database (R-1)? | (a) a system user and daily timer for partition maintenance, like retention; (b) a manual command in the text, run monthly; (c) leave it, and the text says the local database must be reset before 2027-02-22 |
| Q-2 | May part 10 install systemd units (retention timer, maybe partition timer) on the developer computer? | yes / no (then a manual daily command in the text) |
| Q-3 | What must "a clean computer works" show in M1, given R-5? | (a) start, `/health`, `scripts/check.sh` all green (no sign-in); (b) also a sign-in, which needs a first-account command, a new function outside part 10 |
| Q-4 | Where is the clean computer for the proof? | a virtual machine with Ubuntu 24.04, or a new user account on this computer |

## 9. Acceptance criteria (proposed, for part 10)

1. One text leads from a clean Ubuntu 24.04 computer to:
   - a running database at structure version 10;
   - a running server whose `/health` answers 200 over TLS;
   - a green `scripts/check.sh`.
2. Every sudo step is marked, explained, and checked by `check-migration-user.sh` (and its retention equivalent if Q-2 is yes).
3. Stop, start again, and reset work as written; the reset refuses anything but the local project.
4. The recovery table covers the failures named in §5.6.
5. No secret is shown or written outside the secret directory and `/etc/classguard/*`.

## 10. Definition of Done (part 10)

- The text, the reset script and the agreed install files are in the repository.
- The whole text was run on the clean computer of Q-4, with the outputs recorded in the part 10 report.
- `scripts/check.sh` is green after the changes.
- B-3 is closed.
- The README is current.
- A part 10 acceptance report is written, and Product Owner acceptance is requested (not given by the agent).

## 11. What blocks the start of part 10

| Blocker | Who |
|---|---|
| B-3 steps 1–2 of §4.1 (sudo) | Product Owner |
| Q-1 to Q-4 | Product Owner |
| B-2 (push) | Product Owner; not blocking the work itself |
| B-5, B-6 (`OPEN` decisions) | Not blocking part 10; they stay open |

## 12. Implementation plan (D-143 to D-147; starts only after B-3)

### 12.1 Order

| Step | Work | Files (planned) | Proof |
|---|---|---|---|
| 0 | **Gate:** the Product Owner's output of `install-migration-user.sh` and `check-migration-user.sh`, all `PASS`. Then B-3 is closed in the register and in AUTONOMOUS_PROGRESS with that output as evidence | — | The output |
| 1 | Part maintenance program `classguard-partition.jar`: its own source set `partition`, like retention | `server/src/partition/...`, `build.gradle.kts` (`partitionJar`, `installPartition`) | `PartitionProgramTest` |
| 2 | Database access for it | `database/postgres/pg_hba.conf` (one `hostssl` line for `classguard_partition_maintenance`), `setup.sh` (its SCRAM verifier, made by its system user) | Test of the rights list (AT-107) unchanged; connection test |
| 3 | Install script for both system users, and systemd units | `database/scripts/install-maintenance.sh` (root), `database/systemd/classguard-partition.{service,timer}`, `classguard-retention.{service,timer}`, `database/scripts/check-maintenance.sh`, `database/scripts/uninstall-maintenance.sh` | Run on the virtual machine (step 8). On this computer only by the Product Owner |
| 4 | Secret preparation | `database/scripts/prepare-secrets.sh` | Shell test in a temporary folder: modes 700/600, existing files kept, nothing printed |
| 5 | Local reset | `database/scripts/reset-local.sh` | Tests of refusals (§12.6) |
| 6 | Text | `docs/LOCAL_DEVELOPMENT.md` (setup, start, test, stop, reset, units, troubleshooting, security), README status and link | Followed on the virtual machine |
| 7 | `scripts/check.sh` green on this computer | — | Log |
| 8 | Proof on a clean Ubuntu 24.04 virtual machine (D-146) | `scripts/vm/` (start of the VM only; nothing inside it is prepared beyond the official cloud image and the repository) | Recorded outputs in the part 10 acceptance report |

### 12.2 Part maintenance program (D-143, DATABASE_ARCHITECTURE §3 row "Partition maintenance")

- **What it does:** one call, `SELECT audit.create_parts(2)` (function 1 of part 7: the present month and the next two). No other SQL.
- **Idempotent:** the function skips existing parts, and all parts of one run are made in one transaction. It never touches an existing part or record. Function 2 (removing a part) is **not** called; its rule waits for K-19 (B-6).
- **Account:** `classguard_partition_maintenance`.
  - Login, one connection, no table right; `EXECUTE` only on function 1 (part 7).
  - **No new right:** the program reads only the system catalog. It checks that function 1 exists and that its own account is not superuser and has no row-rule bypass.
  - It therefore does not read `app.structure_version` or the test mark; adding those rights would change the AT-107 list.
- **Settings and exit codes:** like retention — `--key=value` arguments, password only from a file. Exit 0 done, 2 settings refused, 3 database refused or failed.
- **Log:** a log line names the reason and the number of parts made, never a value or the password.
- **Audit record:** none, because the account has no table right. A failure is seen in the journal and, if the timer misses the deadline, in the storage state S of the server (FR-AUD-004/11).
- **Schedule:** daily, as the architecture says. A daily run satisfies "every month" and finds a failure early, long before the 7-day safety deadline.

### 12.3 systemd units (D-144)

| Item | Partition | Retention |
|---|---|---|
| System user | `classguard-partition`: system user, own group, no home, `nologin`, not in docker, sudo or adm | `classguard-retention`: same |
| Program | `/opt/classguard/partition`: root-owned, group read only (750/640) | `/opt/classguard/retention`: same |
| Secret | `/etc/classguard/partition/partition-db`: owned by the user, 700/600, made at random once at install, never shown | `/etc/classguard/retention/retention-db`: same |
| Service | `Type=oneshot`, `User=`/`Group=` the system user; `NoNewPrivileges=yes`, `ProtectSystem=strict`, `ProtectHome=yes`, `PrivateTmp=yes`, `PrivateDevices=yes`, `RestrictAddressFamilies=AF_INET AF_INET6 AF_UNIX`, `CapabilityBoundingSet=` (empty), `ReadOnlyPaths=/etc/classguard/<name>` | Same |
| Timer | `OnCalendar=daily`, `RandomizedDelaySec=30m`, `Persistent=true` | Same |
| Database CA | Copied at each local `start.sh`, like `migrate.sh` (root, group read) | Same |

Root is used only by `install-maintenance.sh` and `uninstall-maintenance.sh`. Both programs run as their own users.

**Check:**
- `check-maintenance.sh` checks, for both users, the same points as `check-migration-user.sh`: groups, no sudo, no docker socket, files not writable by the user, secret modes.
- `systemctl list-timers`.
- `systemctl start` once, then exit 0 in `journalctl -u`.

**Uninstall:** `uninstall-maintenance.sh` stops and removes the timers, services, programs, secrets and users after a confirmation. It touches nothing else.

### 12.4 Migration

No new change file is needed: function 1 exists (0003), and the roles exist (`roles.sql`, part 7 and part 8). Structure version stays 10. Changed are only `pg_hba.conf` and `setup.sh` (passwords).

### 12.5 Secrets (`prepare-secrets.sh`)

- Creates `CLASSGUARD_SECRETS_DIR` with mode 700, and `postgres-admin`, `app-db`, `sign-in-failure-key` with mode 600, from `/dev/urandom` under `umask 077`.
- Keeps existing files.
- Never prints or passes a value on a command line.
- Refuses a directory owned by another user or a symbolic link.

### 12.6 Reset (`reset-local.sh`, D-147)

- Works only on the Compose project `classguard-local` and its volume `classguard-local_classguard-pgdata`.
- Refuses anything else: any other project, an address other than the local container, or a container without the local label.
- Shows what will be lost.
- Asks the user to type the exact phrase `reset classguard-local`. There is no flag that skips the question, and it refuses when standard input is not a terminal.
- Never runs from another script.
- Then: `docker compose down`, remove that volume, and tell the next steps (`start.sh`, `setup.sh`, `migrate.sh`).

### 12.7 Testing

- **Unit and integration (Gradle, real PostgreSQL):**
  - `PartitionProgramTest`:
    - makes missing parts;
    - a second run makes none;
    - existing records are kept;
    - an existing part keeps its rows and rights;
    - wrong settings, a superuser and the application account are refused;
    - a failure gives exit 3 without a value in the message.
  - `MigrationArchitectureTest` and the AT-107 list stay green.
- **Shell:** refusal tests of the reset and of `prepare-secrets.sh` in temporary folders (run from `check.sh` only if they need no sudo and no Docker volume of the user).
- **Virtual machine (D-145, D-146):** the text from the beginning to the end. Recorded:
  - setup;
  - `start.sh`;
  - `setup.sh`;
  - install of the three system users (sudo inside the VM);
  - `migrate.sh`, structure version 10;
  - `run-local.sh`, `/health` 200;
  - `scripts/check.sh` PASS;
  - `systemctl list-timers` and one manual run of each service with exit 0;
  - the reset with its question;
  - uninstall.

### 12.8 Rollback

- **Units:** `uninstall-maintenance.sh`.
- **Database:** forward-only; no change file is added. A wrong local state is fixed by `reset-local.sh`.
- **Code:** every step is a separate commit after permission; nothing is pushed by the agent (B-2).

### 12.9 Choices made by the agent (please check with the part 10 report)

| ID | Choice | Reason |
|---|---|---|
| C10-1 | The part maintenance program does not check the structure version or the test mark | Least right: it would need new table rights, a change of the AT-107 list. The function is the same in every version |
| C10-2 | Daily timer, not monthly | The architecture says daily. A failure is seen early; the run is idempotent |
| C10-3 | No audit record of a part run | The account has no table right (part 7) |
| C10-4 | One install script for both maintenance users, separate from the migration installer | Same pattern as `install-migration-user.sh`; B-3 stays a separate step |
| C10-5 | The virtual machine starts from the official Ubuntu 24.04 cloud image under QEMU/KVM without sudo; its first-boot data comes from a local HTTP address (cloud-init NoCloud) | KVM is usable by this user. The tools for a seed disk image are not installed, and installing them would need sudo |
