# ClassGuard — local development (M1)

This text leads from a clean **Ubuntu 24.04** computer to:
- a migrated local database;
- a server that answers on `/health`;
- a green `scripts/check.sh`.

It covers M1 part 10 (readiness plan §1 row 10; D-143 to D-147).

**Local M1 only.** Nothing here is a production setup:
- the database is a development container (D-81);
- the systemd units are for a developer computer (D-144);
- the server runs as you, a time-limited exception (P3-15 DK-D).

There is **no first account and no sign-in** in this setup (D-145): no default password, no public registration and no bootstrap command exist. A safe first-account mechanism is a later task.

## 1. What you need

- Ubuntu 24.04 with `sudo` rights for the steps marked **(sudo)**.
- About 4 GB of memory and 15 GB of free disk.
- Network access for packages, Docker images, Gradle libraries, and the dependency scan (osv.dev).

```bash
sudo apt-get update
sudo apt-get install -y openjdk-21-jdk-headless docker.io docker-compose-v2 git python3 openssl util-linux curl
sudo usermod -aG docker "$USER"      # (sudo) then log out and in again
```

Membership in the group `docker` equals root rights (C-19). Only you, the developer, use Docker. The server and the system users below never do.

## 2. Repository and secrets

```bash
git clone <repository address> classguard && cd classguard
export CLASSGUARD_SECRETS_DIR="$HOME/.config/classguard/local-secrets"   # put this line into ~/.profile
database/scripts/prepare-secrets.sh
```

`prepare-secrets.sh` makes the directory (mode 700) and three files with random values (mode 600):
- `postgres-admin`;
- `app-db`;
- `sign-in-failure-key`.

It never shows a value and keeps files that exist. It refuses a directory or file with the wrong owner, mode or type, and names the reason.

## 3. Build the three programs

```bash
(cd server && ./gradlew --no-daemon installMigration installPartition installRetention)
```

## 4. System users (sudo)

Each program that changes the database has its own system user. That user has no login, no home, no sudo and no Docker. Its password file is readable by nobody else.

```bash
sudo database/scripts/install-migration-user.sh     # classguard-migrate (part 4, B-3)
sudo database/scripts/install-maintenance.sh        # classguard-partition, classguard-retention + daily timers
```

`install-maintenance.sh` installs `classguard-partition.service`/`.timer` and `classguard-retention.service`/`.timer` into `/etc/systemd/system` and starts both timers.

| Program | What it does | When |
|---|---|---|
| Part maintenance | `SELECT audit.create_parts(2)`: makes missing audit parts for the present month and the next two. It is idempotent, never touches an existing part or record, and never removes a part (K-19 is open) | daily, about 00:00 to 00:30 |
| Retention | Deletes failed sign-ins older than 24 hours and writes one platform record | daily, about 00:00 to 00:30 |

## 5. Database: start, setup, migrate

```bash
database/scripts/start.sh     # new TLS material, start, wait until healthy; copies the authority to the system users (sudo)
database/scripts/setup.sh     # roles, rights, passwords (as SCRAM verifiers; migration, partition, retention via sudo)
database/scripts/migrate.sh   # change files, as classguard-migrate (sudo); ends with structure version 10
```

Then check the system users and timers:

```bash
database/scripts/check-migration-user.sh    # every line PASS
database/scripts/check-maintenance.sh       # every line PASS
sudo systemctl start classguard-partition.service classguard-retention.service   # one run now
sudo journalctl -u classguard-partition -u classguard-retention -n 20 --no-pager   # system unit logs need sudo (or group adm)
systemctl list-timers 'classguard-*'
```

**Expected:**
- `partition: done; 0 audit part(s) created` (the migration made the first parts);
- `retention: done; 0 failed sign-in(s) deleted; 0 enrollment token(s) deleted in 0 of 0 organization(s)`;
- two timers with their next start.

## 6. Start the server

```bash
server/scripts/run-local.sh
```

It prints `Test authority of this run: /tmp/classguard-tls-…/ca.crt` and serves HTTPS on port 8443. In a second terminal:

```bash
curl --cacert /tmp/classguard-tls-XXXXXX/ca.crt https://localhost:8443/health     # {"status":"ok"} with 200
```

Log lines are structured, one per line, on standard output, with a request number. They contain no secret.

## 7. Tests

```bash
scripts/check.sh
```

The script runs:
- the tests of the local scripts;
- all server tests with real PostgreSQL containers;
- the secret scan;
- the dependency scan.

It refuses a second run at the same time (exit 3). It ends with `check PASSED` (exit 0) or the list of failed steps (exit 1).

## 8. Stop and start again

| Step | Command |
|---|---|
| Stop the server | Ctrl+C in its terminal |
| Stop the database (data stays) | `docker compose -f database/compose.yaml stop` |
| Start again | `database/scripts/start.sh`, then `server/scripts/run-local.sh` |

`start.sh` makes a new database authority each time and copies it to the system users. A running server trusts only the old one, so start the server after `start.sh`.

## 9. Reset of the local database

```bash
database/scripts/reset-local.sh
```

The script deletes the container and the volume `classguard-local_classguard-pgdata` with all data. First it shows what will be lost and asks you to type `reset classguard-local`.

It refuses:
- any option;
- input that is not a terminal;
- a Docker that is not local (`DOCKER_HOST`, `DOCKER_CONTEXT`);
- a compose file that is not the local one;
- objects without the label of the project.

Secrets and system users stay. Afterwards run `start.sh`, `setup.sh` and `migrate.sh` again.

## 10. Uninstall the timers and system users

```bash
sudo database/scripts/uninstall-maintenance.sh   # asks for "uninstall classguard-maintenance"
```

It removes the two timers and services, their programs, secrets, users and groups, and nothing else.

To remove the migration user as well, do it by hand:
1. `sudo rm -rf /opt/classguard/migrate /etc/classguard/migrate`
2. `sudo userdel classguard-migrate`

## 11. Troubleshooting

| Symptom | Cause | Remedy |
|---|---|---|
| `must be a directory of this user with mode 700` | Wrong mode of the secret directory | `chmod 700 "$CLASSGUARD_SECRETS_DIR"` (files: `chmod 600`) |
| `docker: permission denied` | Not yet in group `docker` | Log out and in after `usermod -aG docker` |
| `start.sh` hangs or port 5442 is in use | Another service uses the port | `ss -ltnp \| grep 5442`; stop it (the port is fixed in M1) |
| Server stops with `structure version` | Database not migrated, or migrated by another build | `database/scripts/migrate.sh`; on a broken local database, `reset-local.sh` |
| Server or program: SSL / certificate error | `start.sh` made a new authority (or the old one expired after 30 days) | Run `start.sh` again (it copies the authority to the system users), then restart the server |
| `classguard-partition.service` failed | Database down, expired authority, or password not set | `sudo journalctl -u classguard-partition`. The message names the reason (SQLSTATE), never a value. Then `start.sh`, then `setup.sh` |
| `classguard-partition.service`: `function audit.create_parts is missing` | Database not migrated | `migrate.sh` |
| Sign-in or other routes answer 503 with storage state | The audit part of next month is missing at the safety deadline (FR-AUD-004/11) | Check the partition timer; `sudo systemctl start classguard-partition.service` |
| `check.sh` exit 3 | Another check or build runs | Wait for it; builds never run in parallel |
| `check.sh` dependency scan fails | No network, or a new known vulnerability | Read the osv-scanner output; never skip the scan |

## 12. Security rules of this setup

- **Secrets only in files.** The local directory is mode 700 with files mode 600; each system user's secret is under `/etc/classguard/<name>`, mode 700/600. A secret is never on a command line, in the environment or in Docker metadata, and never shown.
- **TLS only:** to the server and to the database (SCRAM-SHA-256, `verify-full`). Local authorities live a short time and are never added to a trust store.
- **Own accounts for each program** (application, migration, part maintenance, retention), each with only its listed rights (AT-107). No program uses the application account.
- **Root only for installing and uninstalling.** The services run as `classguard-partition` and `classguard-retention`, with no privileges, a read-only system and no home access.
- **No default account, no default password, no public registration.**
