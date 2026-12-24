# ClassGuard — AQ-1 to AQ-6: Decisions and Evidence

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Final status** | **`PARTIALLY READY`** |
| Source | Instruction of the Product Owner "AQ-1–AQ-6 Decision Registration & Evidence Verification" |
| Entered in | Register §1.8 (D-98 to D-103); changelog §14 (CH-596 to CH-608) |
| Not done | No code, product schema, migration, product role, wrapper, dependency, Compose file of the project, `.env`, or real credential. No commit or push. The existing PostgreSQL instances were not used. No implementation starts. |

## 1. Executive summary

- AQ-1 to AQ-6 are entered as D-98 to D-103. None is final.
- Checks performed:
  - versions read on this computer and in public registries;
  - trials L-1 to L-3 in temporary containers with fake random secrets.
- **L-1 to L-3:** the behavior is recorded (§5). The file-based model of D-93 works on the tested versions. Two consequences follow:
  - inside the container, sign-in needs no password;
  - the environment of a process is readable by the same user, so programs must read their secret from a file.
- **AT-193:** `BLOCKED`, not run. No SQL steps and no expected result exist for its points, and the instruction forbids writing an approximate test.
- **Java:** the installed runtime is **Ubuntu OpenJDK 21.0.13.1**, not Temurin. The choice is still open (D-100).
- **Parts 1 and 2:** `PARTIALLY READY`. They wait for the choice of the Java distribution.
- **Part 3:** blocked by the ADR-005 core (D-98) and by the missing AT-193 specification.
- **Parts 4 and 5:** wait for part 3.

## 2. AQ-1 to AQ-6

| AQ | ID | Decision | Status | Entered in |
|---|---|---|---|---|
| AQ-1 | D-98 | D-88 is not the final approval of the ADR-005 core; ADR-005 `PROPOSED`; own approval needed; blocks part 3 | `APPROVED` (clarification) | Register §1.8, §3; ADR-005 status (CH-599) |
| AQ-2 | D-99 | AT-193 in a separate temporary PostgreSQL instance; own role names; cleanup; no product object touched | `APPROVED WITH CONDITIONS` | `DATABASE_ARCHITECTURE.md` §3.3; AT-193; readiness plan; ADR-005A 5A-17 |
| AQ-3 | D-100 | Temurin 21 LTS recommended; final choice after the check | `APPROVED WITH CONDITIONS`; choice open | §4 |
| AQ-4 | D-101 | Parts 1 and 2 may go to the authorization request after the ADR gate conditions are checked | `APPROVED WITH CONDITIONS` | §7 |
| AQ-5 | D-102 | Reading versions, L-1 to L-3, AT-193 in a separate instance permitted | `APPROVED WITH CONDITIONS` | §4 to §6 |
| AQ-6 | D-103 | Archive before the first building; responsible: owner and developer; done by an AI agent only with a separate permission; outside the repository; key not in it | `APPROVED WITH CONDITIONS` | §9 |

The instruction names `docs/product/PRODUCT_OWNER_DECISION_REGISTER.md`. The real file is `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`.

## 3. ADR-005 and ADR-005A

| Record | State |
|---|---|
| ADR-005 (core) | `PROPOSED`. D-88 accepted the revision; D-98: this is not the final approval. **Blocker of part 3.** |
| ADR-005A | `PROPOSED` as a record; every rule keeps its state. Only 5A-17 changed: D-99 now covers the separate instance. |

## 4. Java distribution and target versions

Read on 2026-12-24. Nothing was installed or changed.

**Local values** (`java -version`, `java -XshowSettings:properties -version`, `javac -version`, `readlink -f`, `dpkg -S`):

| Item | Actual value |
|---|---|
| `java -version` | openjdk version "21.0.13.1" 2026-11-17; build `21.0.13.1+2-1-24.04.1-Ubuntu` |
| `java.vendor`, `java.vm.vendor` | Ubuntu |
| `java.runtime.name` | OpenJDK Runtime Environment |
| `JAVA_HOME` | `/usr/lib/jvm/java-21-openjdk-amd64` |
| Real path of `java` | `/usr/lib/jvm/java-21-openjdk-amd64/bin/java` (package `openjdk-21-jre-headless`) |
| `javac -version` | javac 21.0.13.1 |
| Other runtimes | `java-17-openjdk-amd64` is also installed |
| **Distribution** | **Ubuntu OpenJDK 21** (not Eclipse Temurin) |

**Targets against actual values:**

| Tool | Target (readiness plan §3) | Actual on this computer | Available in public source (read-only request) |
|---|---|---|---|
| Java | 21, Temurin (D-32; D-100) | Ubuntu OpenJDK 21.0.13.1 | Temurin GA releases list `jdk-21.0.13.1+2` as newest (Adoptium API) |
| Spring Boot | 4.2.1 | — | Maven Central: `latest` and `release` = 4.2.1 |
| Gradle wrapper | 9.9.4 with checksum | System Gradle 4.4.1; no wrapper | services.gradle.org: 9.9.4, current, not a snapshot, checksum listed |
| Liquibase | 5.0.5 | — | Maven Central: artifact exists |
| ArchUnit | 1.5.1 | — | Maven Central: artifact exists |
| PostgreSQL | 18.7 | Client `psql` 18.1. The host also runs a PostgreSQL 18 cluster on 127.0.0.1:5432, which was **not used**; its server version was not read. | Docker Hub tag `18.7` exists. The pulled image reported `PG_VERSION=18.7-1.pgdg13+5`; it was removed after the trials. |
| Docker Engine | No target in the documents | 29.1.5 (client and server) | — |
| Docker Compose | No version target; "local development only" | v5.0.1 | — |

**Result:** every target version exists. The only difference is the Java distribution. D-100 forbids resolving it without a decision.

## 5. L-1 to L-3

**Specification.** `SECURITY_ARCHITECTURE.md` §6.2 gives one line per point. The instruction §8.1 lists what the trials must cover. No other specification exists.

**Environment:**

- image `postgres:18.7`, digest `sha256:5bf055c7e002…`;
- Docker 29.1.5 and Compose v5.0.1, without user namespace remapping;
- host user uid 1000, member of the `docker` group;
- temporary directory in the session scratchpad outside the repository (mode 700);
- two fake random secrets made by `openssl rand -hex 24` straight into files with mode 600;
- containers with the prefix `cgl-`, data only on `tmpfs`, host port only on `127.0.0.1` with a random port;
- the existing containers of other projects and the host PostgreSQL were not touched.

| Test | Goal | Steps | Expected | Actual | Result | Evidence |
|---|---|---|---|---|---|---|
| L-1 | The image sets the administrator password from a file | Container with `POSTGRES_PASSWORD_FILE` and a bind mount. (a) Default container user. (b) Container run as host uid:gid 1000:1000. (c) Compose file secret. Sign in from the host over TCP with the file password and with a wrong one. | Server starts; correct password works; wrong is refused | All three started. Sign-in with the file password worked in (a), (b), (c). The wrong password was refused: `FATAL: password authentication failed for user "postgres"`. | **PASS** (tested versions) | Trial output; §5.1 |
| L-2 | The container can read the file; owner mapping; Compose behavior | `ls -ln` and a read attempt as `root` and as `postgres` inside the container; mount type of the Compose secret | Behavior is known | Inside the container the file keeps uid 1000, gid 1000, mode 600. `postgres` (uid 999) **cannot** read it; `root` can. The Compose file secret is a **bind mount** with the same owner and mode. The first start still read the file, with the default user and as host uid. | **PASS** (behavior recorded) | §5.1 |
| L-3 | Local sign-in inside the container | `pg_hba.conf` read without comments; `psql` inside the container without a password | Behavior is known | `local all all trust`; `host … 127.0.0.1/32 trust` and `::1/128 trust`; `host all all all scram-sha-256`. Sign-in inside without a password worked. | **PASS** (behavior recorded) | §5.1 |
| L-S1 | No secret in `docker inspect`, Compose config, logs, error text | Count matches of both secrets, reading the patterns from a file | 0 everywhere | 0 in `docker inspect` (only `POSTGRES_PASSWORD_FILE=<path>`), in `docker compose config`, in all container logs, and in the error text of the refused sign-in | **PASS** | §5.1 |
| L-S2 | No secret in the process list | `ps -eo args` while `psql` runs with the password in its environment | 0 | 0 in arguments. The environment of `psql` was readable by the same user through `/proc` (1 match). | **PASS** for arguments; **finding** for environments | §5.1 |
| L-S3 | No secret in the repository | `git status`; search for new files | Unchanged | 28 entries, unchanged; no file outside `docs/` | **PASS** | §11 |
| L-S4 | Cleanup | Lists of containers, volumes, networks, images before and after; temporary folder | Same as before | All four lists equal to the state before; folders removed; secrets removed with `shred` | **PASS** | §11 |

### 5.1 Notes on the evidence

- The raw output is shown in the session and kept in a temporary file of the session. It contains no secret value. It is not part of the repository.
- **Defect in the first test run:** the first leak check passed both fake secrets as `grep -e` arguments. For a moment they were visible in the process list of this computer, and that produced the false match "ps: 1". The second run read the patterns from a file and gave 0. The secrets were fake and were destroyed; no real credential was used.
- Why `root` reads the file at the first start is **not verified**. Probably the entry script of the image reads it before it changes to `postgres`. Only the result was observed.
- The result does not hold for other image versions, rootless Docker, or user namespace remapping.
- **Not tried:** delivery of the secret file to the server and to Liquibase (part 2), because no program exists.

### 5.2 Consequences

These are proposals, not decided.

1. Anyone who can run `docker` can sign in as administrator inside the container without a password (L-3). This is no new power, because `docker` group membership is root-like (assumption). It must still be written in the local instructions.
2. The server and Liquibase must read their secret **from their own file**, not from an environment variable (L-S2). D-93 already demands files.
3. The administrator file is needed only at the first start; afterwards it could be removed. This is an open choice.

## 6. AT-193

| Field | Content |
|---|---|
| Test ID | AT-193 |
| Goal | Try NV-1 to NV-6 (`DATABASE_ARCHITECTURE.md` §3.2), and NV-8, NV-9 (ADR-005A); NV-10 as far as possible |
| Conditions read | ACCEPTANCE_TESTS §4 ("run every NOT VERIFIED point … as an experiment; each point has a recorded result"); `DATABASE_ARCHITECTURE.md` §3.3; ADR-005A §5; D-99 |
| Environment | Would be a temporary separate container (D-99); **not started** |
| Steps | **None.** For no point do SQL steps, test objects, or an expected result exist. |
| Result | **`BLOCKED` — NOT RUN** |
| Reason | The instruction forbids writing an approximate test when the SQL or test specification is missing |
| Missing specification | For each of NV-1 to NV-6, NV-8, NV-9, NV-10: (1) test objects and roles with their names; (2) SQL steps and the role that runs each; (3) expected result and what counts as pass or fail; (4) the consequence for the design if it fails; (5) cleanup and the evidence to keep |
| Remaining risk | The partition design of part 7 rests on eight unverified points |

All NV points stay **NOT VERIFIED**.

## 7. M1 parts 1 to 5

| Part | Status | Evidence and reason | Blocker |
|---|---|---|---|
| 1 | **`PARTIALLY READY`** | ADR-001, 002, 009, 026 `APPROVED WITH CONDITIONS`; versions available (§4); OQ-1, OQ-2 decided | Java distribution not chosen (D-100). The module link list (D-82) is the first step of the part, not a precondition. |
| 2 | **`PARTIALLY READY`** | ADR-001, 002 | As part 1. Delivery of secret files to the server NOT VERIFIED (tried when part 2 exists). |
| 3 | **`BLOCKED`** | L-1 to L-3 done (§5) | ADR-005 core not approved (D-98); AT-193 without specification (§6) |
| 4 | **`BLOCKED`** through part 3 | Own decisions complete (D-85, D-94, D-95) | Part 3 |
| 5 | **`BLOCKED`** through part 3 for the database check | D-89, D-91, D-96 | Part 3 |

ADR gate conditions for parts 1 and 2 (D-101):

| Record | State | Open condition |
|---|---|---|
| ADR-001 | `APPROVED WITH CONDITIONS` | Module link list, written first in part 1 |
| ADR-002 | `APPROVED WITH CONDITIONS` | Java distribution (§4) |
| ADR-004 | `APPROVED WITH CONDITIONS` | A-4 done; version 18.7 available. Matters from part 3. |
| ADR-009 | `APPROVED WITH CONDITIONS` | Console and local test TLS; TLS tests not run |
| ADR-026 | `APPROVED WITH CONDITIONS` | No CI in M1 |

## 8. Remaining blockers

| Blocker | Affects |
|---|---|
| Choice of the Java distribution (D-100) | Parts 1, 2 |
| ADR-005 core approval (D-98) | Part 3 |
| Specification of AT-193 (§6) | Part 3; partition design of part 7 |
| Delivery of secret files to server and Liquibase (NOT VERIFIED) | Parts 2 to 4, when built |
| Encrypted archive not made (D-103: before the first building) | Start of any building |
| Authorization to build (D-10, D-101) | Parts 1 to 5 |
| Parts 6 to 10 and their open points (K-22, K-23, K-24, D-52 v2, D-77, K-6 to K-11, ADR-010, 012 to 015, 025) | Not permitted |

## 9. Backup readiness (D-97, D-103)

**Not ready.** Nothing was made.

| Item | State |
|---|---|
| Tools present | `gpg` 2.4.4, `tar` 1.35, `sha256sum`, `shred`. `age` is not installed. |
| Destination | Not chosen (outside the repository; a medium outside the computer is recommended) |
| Key | Not chosen: a passphrase or a public key, and who keeps it; never in the repository |
| Content | `docs/` only; never the local secrets folder (D-93) or the temporary session folder |
| Check and restore test | Process in `PHASE_04_DOCUMENT_BACKUP_OPTIONS.md` §5 |

The separate permission must name:

1. the executor (the owner, or an AI agent);
2. the destination path;
3. the tool (`gpg`);
4. the kind of key, and who creates and keeps it, outside the conversation;
5. the content;
6. whether the restore test is part of it.

## 10. Files

| File | Change |
|---|---|
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | Status row; §1.8 new; §3 |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-005 status sentence (D-98) |
| `docs/architecture/DATABASE_ARCHITECTURE.md` | §3.3: separate instance; missing specification |
| `docs/architecture/SECURITY_ARCHITECTURE.md` | §6.2: results of L-1 to L-3 |
| `docs/architecture/ADR_005A_PRIVILEGE_EXTENSIONS.md` | 5A-17 |
| `docs/requirements/ACCEPTANCE_TESTS.md` | AT-193 related decisions |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | §1.1 part 3 |
| `docs/implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md` | §7a new |
| `docs/implementation/PHASE_04_IMPLEMENTATION_AUTHORIZATION_REPORT.md` | §6a new |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §14: CH-596 to CH-608 |
| `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md` | New: this report |

## 11. Git and resources

| Check | Start | End |
|---|---|---|
| Branch | `main` | `main` |
| HEAD | `e7ce375747aa75413cced69f024b25fe2587eddc` | Same |
| Entries in `git status` | 28 | 28 |
| Staged | None | None |
| Files outside `docs/` | None | None |
| Secret files in the repository | None | None |
| Containers, volumes, networks, images | Lists saved before the trials | Equal to the lists before; image `postgres:18.7` was pulled for the trials and removed |
| Commit, push | — | None |

## 12. Decisions needed from the Product Owner

1. **Java distribution (D-100):**
   - (a) install Temurin 21.0.13.1+2 (a change of the computer, which needs a permission); or
   - (b) accept Ubuntu OpenJDK 21.0.13.1 and record the difference to D-32.
2. **ADR-005 core:** final judgment (D-98).
3. **AT-193:** who writes its specification (§6, five items per point), and an approval of it before it is run.
4. **Archive (D-103):** the parameters of §9 and the permission.
5. **Consequences of L-1 to L-3 (§5.2):** confirm that the server and Liquibase read only files, and decide whether the administrator file is removed after the first start.
6. Then the authorization request for parts 1 and 2 (D-101).
