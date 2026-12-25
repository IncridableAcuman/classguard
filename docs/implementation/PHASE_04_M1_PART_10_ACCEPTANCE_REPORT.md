# Phase 4 — M1 Part 10 (local instructions): Acceptance Report

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Basis | D-139 (part 9 accepted), D-143 to D-147 (answers to Q-1 to Q-4 and scope), B-3 closed on the Product Owner's output, `PHASE_04_M1_PART_10_READINESS_REPORT.md` §12, readiness plan §1 row 10, DATABASE_ARCHITECTURE §3, §5.1, §7 |
| Technical status | See §8 |
| Product Owner acceptance | **Not given.** The agent does not accept its own part. |
| Commits | None. Instruction: no commit, no push (§9) |

## 1. What was built

| Item | Implementation |
|---|---|
| Part maintenance program (D-143) | `server/src/partition/.../PartitionProgram.java`, jar `classguard-partition.jar` (Gradle `installPartition`). It makes exactly one call, `SELECT audit.create_parts(2)`, in one transaction. The function of part 7 skips existing parts, so the run is idempotent; it never touches an existing part or record, and it never calls a removal function (none exists; K-19 stays open). Account `classguard_partition_maintenance` with **no new right**: it reads only the system catalog, checking that the account is not the application account, not superuser, without bypass, and that function 1 exists. Settings as `--key=value` arguments, password only from a file. Exit 0, 2 (settings) or 3 (database); messages name the reason, never a value |
| Database access | `pg_hba.conf`: one `hostssl … scram-sha-256` line for `classguard_partition_maintenance` (the role, its connection limit 1 and its `EXECUTE` right exist since part 7). `setup.sh` sets the verifiers of the part maintenance and retention accounts, made by their system users, the same way as for migration. No change file; structure version stays 10 |
| System users and units (D-144) | `install-maintenance.sh` (root) makes `classguard-partition` and `classguard-retention`: system users, own groups, no home, `nologin`, not in docker, sudo or adm. Programs in `/opt/classguard/<name>` (root:<user> 750/640). Random passwords in `/etc/classguard/<name>/<name>-db` (<user> 700/600, never shown). It installs `database/systemd/classguard-{partition,retention}.{service,timer}` and starts the timers |
| Hardened services | `Type=oneshot`, own `User=`/`Group=`, `NoNewPrivileges`, empty capability set, `ProtectSystem=strict`, `ProtectHome`, `PrivateTmp`, `PrivateDevices`, kernel, cgroup and clock protection, `RestrictAddressFamilies` (IP and Unix), namespaces and SUID restricted, Docker socket inaccessible, `UMask=0077`. `systemd-analyze security`: exposure **2.9 "OK"** for both. Timers: `OnCalendar=daily`, `RandomizedDelaySec=30m`, `Persistent=true` |
| Database authority for the services | `start.sh` copies the new authority of each start to the installed users (root:<user> 640, sudo), like `migrate.sh` |
| Checks and uninstall | `check-maintenance.sh` checks both users, with 17 checks each: the points of `check-migration-user.sh`, plus no home, authority present, units root 644, service user and no privileges, timer enabled and active, last run not failed. `uninstall-maintenance.sh` (root, typed `uninstall classguard-maintenance`) removes the timers, services, programs, secrets, users and groups only |
| Secrets (D-147) | `prepare-secrets.sh`, no sudo. It makes the directory (700) and `postgres-admin`, `app-db`, `sign-in-failure-key` (600, 64 hex characters = 256 random bits). Existing files are kept and only checked. It refuses a wrong owner, mode or type, symbolic links, relative paths and options. No value is printed |
| Reset (D-147) | `reset-local.sh`. It acts only on the project `classguard-local` (labels, volume `classguard-local_classguard-pgdata`) of the local Docker and never connects to a database. It refuses options, input that is not a terminal, `DOCKER_HOST`/`DOCKER_CONTEXT` of another Docker, a non-local context, and a compose file that is not the local one. It shows what is lost and asks for the typed `reset classguard-local`. There is no option that skips the question |
| Text | `docs/LOCAL_DEVELOPMENT.md`: packages, secrets, build, system users, database, server and `/health`, `check.sh`, stop and start, reset, uninstall, troubleshooting table, security rules. README status and layout updated |
| One local check | `scripts/check.sh` runs `database/scripts/test-local-scripts.sh` (26 checks) and **refuses a folder that is not a git working tree**; see P10-3 |
| Virtual machine | `scripts/vm/run-acceptance.sh` and `acceptance-in-vm.sh` (§4) |

**Not built, by decision:** no first account, no bootstrap route or command, no default password (D-145; R-5 stays a later task).

## 2. Defects found and corrected during part 10

| # | Defect | Correction |
|---|---|---|
| P10-1 | `check-migration-user.sh` reported FAIL for a correct installation: the developer cannot `stat` a file inside the folder of mode 750 | `sudo stat`, conditions unchanged (Product Owner then got 11/11 PASS) |
| P10-2 | `prepare-secrets.sh` (first version) removed `/+=` from base64, so the length varied (39 characters were seen in the VM). Its test was therefore flaky | Values are now 64 hex characters; the test checks exactly that |
| P10-3 | In a folder without git, gitleaks failed with an error but the history step **passed** (seen in the first VM run) | `check.sh` stops at once with exit 2 outside a git working tree |
| P10-4 | System unit logs are not readable by a normal user, so `journalctl` showed nothing | The text and the VM run use `sudo journalctl` |
| P10-5 | The new `partition` configurations were missing from `gradle.lockfile` | `resolveAndLockAll --write-locks`. Only `partition*` configuration names were added; no coordinate or version changed (checked) |

## 3. Tests on this computer (real runs)

| Run | Result |
|---|---|
| `PartitionProgramTest` (real PostgreSQL 18.7) | 4/4. It makes 2 missing parts with owner `classguard_partition_owner` and forced row rules; a second run makes 0; existing parts keep owner, rules and rights; records are unchanged; wrong settings, the application account and a remote address are refused without showing a value; a wrong password and a database without function 1 give exit 3; the compiled class holds no `DROP`/`DELETE`/`INSERT`/`UPDATE`/`ALTER`/`DETACH`/`SET ROLE`/`set_config` |
| `test-local-scripts.sh` | 26/26 PASS (3 repeated runs) |
| Full `scripts/check.sh` (after P10-1 to P10-4) | **exit 0, `check PASSED`**: 26/26 script checks, `BUILD SUCCESSFUL` in 3 min 59 s, **470 tests, 0 failed, 0 skipped**, no secret in history or uncommitted files, no known vulnerability |

## 4. Ubuntu 24.04 virtual machine (D-146)

**How the machine is made:**
- the official cloud image `ubuntu-24.04-server-cloudimg-amd64.img`, checked against Ubuntu's `SHA256SUMS`;
- a new disk overlay, a new SSH key and a new user `dev`, under QEMU/KVM without sudo on this computer;
- the repository goes in as a clone of a git bundle of `HEAD`, plus the uncommitted changes of this working tree.

Nothing else is prepared: secrets, database volume, system users and units are made inside by the text itself. The machine is removed after the run.

(Results: §4.1.)

## 5. Security checks

- System users: no login, no home, not in docker, sudo or adm. Docker, the Docker socket and sudo are refused, and the developer home is unreadable. Programs are root-owned and not writable by the user. Secrets are 700/600 of the user and unreadable by the developer. (`check-migration-user.sh` 11/11 on this computer by the Product Owner; `check-maintenance.sh` in the VM.)
- Services: no privileges, empty capability set, read-only system, no home; exposure 2.9.
- Least database rights: the part maintenance account keeps exactly the rights of part 7. AT-107 rights list test, `ApplicationRoleSecurityTest` and `AuditSchemaTest` all pass unchanged.
- No secret is printed by any script (tested for `prepare-secrets.sh`). Secret scan: no finding.
- The reset cannot run without a person typing the phrase, and never on another Docker.

## 6. Rollback

| What | How | Verified |
|---|---|---|
| Timers, services, users of part 10 | `sudo database/scripts/uninstall-maintenance.sh` | VM (§4.1): a wrong answer removes nothing; the right answer removes users, units, programs and secrets; the migration user stays |
| Local database | `database/scripts/reset-local.sh`, then `start.sh`, `setup.sh`, `migrate.sh` | VM (§4.1) |
| Database structure | No change file in part 10; forward-only stays | — |
| Code | Not committed; the Product Owner decides | — |

## 7. Open items and limitations

| ID | Item |
|---|---|
| R-5 | Safe first-account (Super Admin) bootstrap: a later functional task (D-145) |
| B-2 | The agent cannot push |
| B-5 | D-68, D-70, K-4 `OPEN` (part 9 small-disk tests wait, D-142) |
| B-6 | K-19 `OPEN`: removal of audit parts; the part program never removes |
| L-1 | The part program writes no audit record (its account has no table right, C10-3). A failure is seen in the journal, and if parts are missing at the safety deadline, in the storage state S of the server |
| L-2 | The services need the authority copied by `start.sh`. After a database start without `start.sh` (for example `docker compose start`), they use the last copied authority, which stays valid for 30 days. The text says this |
| L-3 | The VM proof depends on network access to Ubuntu, Docker Hub, Maven Central, Gradle and osv.dev. One attempt failed on a Gradle download timeout; that is not a defect of the text |
| C10-1 to C10-5 | Choices of readiness report §12.9, to be confirmed with this report |

## 8. Final technical status

(Filled in after the final VM run, §4.1.)

## 9. Git status

No commit, no push. Changed and new files: see the completion message of this part.
