# ClassGuard — Decision Package: Open Questions OQ-1 to OQ-9

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Source of the questions | `PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md` §1. OQ-1 to OQ-4 are also in `PHASE_04_PRODUCT_OWNER_DECISIONS_UPDATE.md` §3. The register has no OQ IDs. |
| State | All nine stay **`OPEN`**. **A recommendation is not a decision.** |
| IDs for answers | Following the register (D-78 to D-81 were given to Q-1 to Q-4), the answers would get the next free IDs, **D-82 onward**. OQ-5 and OQ-8 need **no new ID** (§6, §9). No ID is assigned now. |
| Facts | **Documented:** read in the documents of this repository, or in the official PostgreSQL 18 documentation as listed in `DATABASE_ARCHITECTURE.md` §3.2. **Assumption:** technical knowledge not checked in this step. **NOT VERIFIED:** needs a trial. Nothing was tried. |

## 1. Overview

| OQ | Question (verbatim) | Part | Recommendation | Needs a trial |
|---|---|---|---|---|
| OQ-1 | "where the key of the test authority is kept outside the repository" | 1 | Test authority made new for each run, outside the repository; never in a system trust store | No |
| OQ-2 | "plain-HTTP redirect in M1 or no plain port (NFR-SEC-001 allows the redirect)" | 1 | No plain port in M1 | No |
| OQ-3 | "the two partition functions create parts of the audit tables, but the audit tables are built only in part 7. What does part 3 build before that: only the roles and rights, or also the functions?" | 3, 7 | Variant D: roles, schema, rights, and AT-193 trials in part 3; functions with the tables in part 7 | Yes (AT-193) |
| OQ-4 | "how the administrator credential of the local database is provided without any secret in the repository (D-81, rule of this step)" | 3 | Variant B: generated secret files outside the repository, one for each account | Yes (L-1 to L-3) |
| OQ-5 | "ADR-005 finding A-5a, the owner of the audit tables" | 3 | Already answered by D-72; correct the text only | No |
| OQ-6 | "packaging of the separate step (finding A-6)" | 4 | Own small program in the same build | No |
| OQ-7 | "the test 'earlier database' needs at least two published change files; which ones in part 4?" | 4 | The two real change files of parts 3 and 4 | No |
| OQ-8 | "is `/health` part of the OpenAPI file (ADR-024)?" | 5 | Decided with ADR-024; recommended: no (option A) | No |
| OQ-9 | "'readiness' is named in the title of the part but has no own criterion; is there one route or two?" | 5 | One route, `/health`, as in the SRS | No |

## 2. OQ-1 — Key of the test authority

| Item | Content |
|---|---|
| Why open | D-79 says the key is never in the repository, but not where it is |
| Affects | Readiness plan part 1; local instructions (part 10) |
| Record | ADR-009 (console and local test TLS) |
| Requirements, tests | NFR-SEC-001, NFR-SEC-003; AT-080 |
| M1 fact | No console and no browser in M1 (D-78). The clients are tests and command-line tools, so no system or browser trust store is needed. |

| Variant | Advantage | Disadvantage | Risk |
|---|---|---|---|
| **A** Long-lived test authority in a directory of the developer outside the repository (owner only, mode 700/600) | One certificate for all runs; simple manual tests | A long-lived key can be copied, backed up, or trusted somewhere by mistake | Medium: the key lives for months; it must stay out of backups and the repository |
| **B** New test authority for each test run or local start, created by the local command in a temporary directory of the user outside the repository, removed afterwards | No long-lived key; nothing to protect or back up; the tests get the certificate from the same run | Each start makes new certificates; clients must take the certificate of this run | Low |
| **C** Key in a hardware token or in the credential store of the system | Strong protection | Too much for invented data; needs tools not in M1 | Low risk, high effort |

**Recommendation: B.** The certificate is never added to the trust store of the system or a browser. The key tools of the Java runtime (`keytool`) need no new dependency; this is an assumption to be checked in part 1.

**PO decision needed:** B, A, or C.

## 3. OQ-2 — Plain HTTP in M1

| Item | Content |
|---|---|
| Why open | NFR-SEC-001 allows a plain-HTTP redirect for the console; it does not demand one |
| Affects | Part 1; AT-080 |
| Record | ADR-009 |
| Requirements, tests | NFR-SEC-001; AT-080 |

| Variant | Advantage | Disadvantage | Risk |
|---|---|---|---|
| **A** No plain port in M1 | Smallest surface; AT-080 is simpler (no plain answer at all); no console exists to redirect | The redirect is built later, with the console (M2) | None for M1 |
| **B** Redirect port in M1 | Matches the production behavior earlier | A second port; a redirect for a console that does not exist; more to test | A plain port that answers |

**Recommendation: A.** The redirect is decided with the console (M2) and D-35.

**PO decision needed:** A or B.

## 4. OQ-3 — Partition functions and audit tables

### 4.1 Problem

The readiness plan §1.1 adds to **part 3** "the two partition functions" (D-72), and D-80 permits the partition account in part 3. The audit tables, which the functions create parts for, are built only in **part 7** ("Audit tables divided by month"). D-10 says that the order and the bounds of the parts stay unchanged.

### 4.2 Facts, assumptions, trials

| Statement | Kind |
|---|---|
| A table created with `CREATE TABLE` is owned by the user issuing it | Documented (PG 18) |
| `ATTACH PARTITION` needs `SHARE UPDATE EXCLUSIVE` on the parent; `CREATE TABLE ... PARTITION OF` needs `ACCESS EXCLUSIVE` | Documented (PG 18) |
| New functions are executable by `PUBLIC` | Documented (PG 18) |
| Owners bypass row rules unless they are forced | Documented (PG 18) |
| A PL/pgSQL function can be created before the tables it uses exist; the names are resolved when it runs. A function in plain SQL is checked when it is created. | **Assumption** (general knowledge, not read in this step) |
| Attaching needs ownership of the parent and of the new part (NV-1) | **NOT VERIFIED** |
| Owner of a part created inside a definer function (NV-3) | **NOT VERIFIED** |
| Row rules and rights on direct access to a part (NV-4) | **NOT VERIFIED** |
| Liquibase with `SET ROLE` (NV-6) | **NOT VERIFIED** |
| Roles belong to the whole database cluster, not to one database: a dump of one database does not contain them, a physical backup does (NV-10) | **Assumption** |

### 4.3 Variants

| Topic | **A** Functions later | **B** Parent tables earlier | **C** Bootstrap schema with functions | **D** (proposed) Foundation and trials in part 3, functions with the tables in part 7 |
|---|---|---|---|---|
| Part 3 builds | Roles and rights | Roles, rights, audit schema, audit parent tables, the two functions | Roles, rights, audit schema, functions written against tables that do not exist yet | Roles with their attributes, the audit schema owned by the partition owner, schema rights, removal of `PUBLIC` rights, default rights; **AT-193 trials in a separate test database** |
| Part 7 builds | Tables, parts, functions | Columns, chain, lifecycle | Tables; functions start to work | Parent tables, first parts, the two functions, the rights on them; AT-180 complete |
| Order of dependencies | Correct | Tables before their model (chain, keys) | Functions before their objects | Correct |
| Liquibase order | Function files after table files | Table files in part 3 changed again in part 7 (forward-only: new files) | Function files depend on later files | Schema in the one-time setup; tables and functions in part 7 files |
| Table owner | Partition owner (part 7) | Partition owner (part 3) | Partition owner (part 7) | Partition owner (part 7) |
| Function owner | Partition owner | Partition owner | Partition owner | Partition owner |
| `SECURITY DEFINER` | Part 7 | Part 3; tested without real use | Part 3; cannot be tested | Part 7; its behavior is tried in part 3 (NV-3) |
| Row rules | Part 7 | Part 3 on the parents | Part 7 | Part 7; behavior on parts tried in part 3 (NV-4) |
| `PUBLIC EXECUTE` | Part 7 | Part 3 | Part 3 | Default rights in part 3, function rights in part 7 |
| `search_path` | Part 7 | Part 3 | Part 3 | Part 7 (rule written in part 3) |
| Rollback | Forward-only; local reset (part 10) | Changes of part 3 files need new files in part 7 | Broken functions until part 7 | Forward-only; nothing of the audit structure to undo before part 7 |
| Backup and restore | Neutral (not in M1) | Neutral | Neutral | Neutral; the restore must recreate the roles (NV-10) |
| M1 scope (D-10: bounds unchanged) | Moves the functions from part 3 to part 7; needs a decision | Moves table content from part 7 to part 3; changes the bounds | Keeps the text, but builds code that cannot run | Moves only the functions to part 7; needs a decision |
| AT-193 | Trials need own test tables | Possible in part 3 | Not possible on real tables | **In part 3**, with test tables in a separate test database |
| AT-180 | All in part 7 | In part 3 | Partly impossible | Role part in part 3, function part in part 7 |

### 4.4 Recommendation

**Variant D.** It keeps the order of dependencies, it does not move audit tables into part 3, and it lets the NOT VERIFIED points be tried early, **before** the design of part 7 depends on them. Variant C is rejected: it builds functions that cannot run and cannot be tested. Variant B changes the bounds of parts 3 and 7.

**PO decision needed:**

1. Choose A, B, C, or D.
2. For A or D: permit the move of "the two partition functions" from part 3 to part 7 in the readiness plan §1.1. D-10 demands unchanged bounds, so this needs a decision.
3. For D: permit a separate local test database for the AT-193 trials in part 3.

## 5. OQ-4 — Credential of the local database administrator

### 5.1 Problem and fixed rules

The one-time setup (`DATABASE_ARCHITECTURE.md` §3) needs an administrator. Rules of the Product Owner:

- no secret in git;
- `.env` is not safe by itself;
- no secret in logs;
- no default password;
- a clear source of each password;
- separate credentials for the administrator, Liquibase, and the application.

Only local development is covered; production stays with D-35.

### 5.2 Facts and assumptions

| Statement | Kind |
|---|---|
| Docker Compose runs PostgreSQL; the server runs in a local JVM and connects over TCP (D-81) | Documented |
| One secret for each account, readable only by its system user; a local sign-in without a password needs an additional library in Java | Documented (`SECURITY_ARCHITECTURE.md` §6) |
| Secrets come only from files or the environment (part 2) | Documented (readiness plan) |
| The official PostgreSQL image needs an administrator password at the first start, can read it from a file (`POSTGRES_PASSWORD_FILE`), and uses it only when the data directory is empty | **Assumption** from the image documentation; not read in this step → **L-1 NOT VERIFIED** |
| Docker Compose `secrets` with a file source make a file visible in the container | **Assumption** → **L-2 NOT VERIFIED**; whether the container user can read a host file with mode 600 is unknown |
| Inside the container, a local connection of the database user may need no password | **Assumption** → **L-3 NOT VERIFIED** |
| Environment variables of a container are shown by `docker inspect`; values in command arguments are shown by `ps` | **Assumption** (general knowledge) |
| A member of the `docker` group has rights equal to `root` on the computer | **Assumption** (general knowledge) |

### 5.3 Variants

| Topic | **A** Environment variable | **B** Secret files of the user outside the repository | **C** Credential store of the system | **D** Peer sign-in | **E** No usable administrator password |
|---|---|---|---|---|---|
| Description | Password in a variable of the shell or a `.env` file | One generated random file per account in a private directory of the user (mode 700/600); the container reads the administrator file; JVM and Liquibase read their own file | Password in the keyring (for example GNOME Keyring through `secret-tool`) | The operating system user is the proof | A random administrator password is generated at the first start and never stored; the setup uses only the local connection inside the container |
| Ubuntu 24.04 | Yes | Yes | Only with a desktop session | Yes | Yes |
| Docker Compose | Yes, but visible in `docker inspect` | Yes, through a file (L-1, L-2) | Not directly: a wrapper must export it, which is variant A again | Only inside the container; the JVM connects over TCP | Only if L-1 and L-3 hold |
| Local JVM | Yes | Yes (file path in the configuration; part 2) | Only through a wrapper | Needs a Unix socket and an additional library (`SECURITY_ARCHITECTURE.md` §6), so a new dependency | Not for the administrator; the JVM uses its own file |
| Liquibase | Yes | Yes | Through a wrapper | As the JVM | Own file |
| Process list | Not in `ps`, but readable in `/proc` by the same user and `root` | Only the path is visible | Wrapper can leak | None | None |
| Shell history | High, if typed | None, if generated by a command without the value | Low | None | None |
| File rights | `.env` often readable and easily added to git | Mode 600, outside the repository | Managed by the keyring | — | — |
| Backup | `.env` goes into backups of the folder | The directory must be left out of document backups | In the keyring backup | — | — |
| Ergonomics | Easiest | One setup command, then easy | Desktop only | Complex with containers | Simple, but no administrator access later without resetting the local database |
| Difference to production | Large | Similar to the rule "one secret per account in a file of its system user" | Different | Different | Different |

### 5.4 Recommendation

**Variant B**, with these rules:

1. The local setup command creates one random secret file for each account: administrator, migration, application, partition maintenance, and later retention and operator command. The files go into a private directory of the user outside the repository (proposal: `~/.config/classguard/local-secrets/`, mode 700 for the directory, 600 for the files).
2. The administrator file is only used for the container's first start and the one-time setup. The JVM and Liquibase never see it.
3. Docker Compose gets only the **path**, never the value. The database port is bound to `127.0.0.1`.
4. There is no default password, and no value in `.env`, in arguments, or in logs. Configuration errors name the key, never the value (part 2).
5. If a file is lost, the local database is reset and the files are made again; the data are invented.

Other variants:

- **A is rejected:** values in `.env` or the environment are easily committed, appear in `docker inspect`, and are not safe by themselves (rule of the Product Owner).
- **C is rejected:** Compose cannot read a keyring, so it falls back to A.
- **D is rejected for M1:** it needs a new dependency and does not work over the TCP connection of D-81.
- **E** is a possible addition to B for the administrator, if L-3 holds. It is not recommended alone, because L-1 and L-3 are not verified.

**Trials needed before the setup is built:** L-1, L-2 (including the reading right of the container user), L-3.

**PO decision needed:** choose B, or another variant; and permit the directory outside the repository.

## 6. OQ-5 — Owner of the audit tables

| Item | Content |
|---|---|
| Why open | `DATABASE_ARCHITECTURE.md` §3: "Migration owns the tables"; §3.1: the partition owner owns the audit tables (A-5a) |
| **Already answered** | **D-72** (conditions) and the addition to ADR-005: "a role without sign-in that owns the audit tables". D-80 repeats the separation. **No new decision and no new ID.** |
| Affects | `DATABASE_ARCHITECTURE.md` §3; ADR-005; `ADR_005_REVISION_PROPOSAL.md` §2.2 |
| Tests | AT-107, AT-180, AT-193 |

| Variant | Advantage | Disadvantage |
|---|---|---|
| **A** Partition owner owns the audit tables and parts (D-72) | The definer functions have only the power over audit tables | The migration needs `SET ROLE` (NV-6) |
| **B** Migration owns everything | One owner | The partition functions would have to run with the full power of the migration owner; contradicts D-72 |
| **C** Migration owns the parents, partition owner owns the parts | — | Attaching may need ownership of the parent (NV-1) |

**Recommendation:** A, which is D-72. Only the text of §3 is corrected, as in the revision proposal of ADR-005.

**PO decision needed:** permission to correct the text, together with the decision on the revision of ADR-005.

## 7. OQ-6 — Packaging of the Liquibase step

| Item | Content |
|---|---|
| Why open | ADR-006 and the readiness plan demand a separate step with its own account, never at server start, but do not say how it is built |
| Affects | Part 4; local instructions |
| Record | ADR-006, ADR-001 |
| Requirements, tests | Part 4 criterion; AT-107 |

| Variant | Advantage | Disadvantage | Risk |
|---|---|---|---|
| **A** The server program with a separate start mode ("migrate and stop") | One output file | Liquibase is inside the server program; a wrong start setting could run it at server start | Mistakes in the setting |
| **B** Own small program in the same build (a separate subproject: Liquibase plus the SQL files) | The server program contains no Liquibase; clear separation of accounts and system users; matches the separate programs of retention and failed sign-ins | One more output | Low |
| **C** The Liquibase command-line program | No own code | Its version is managed outside the build; one more tool to install | Version drift |

**Recommendation: B.** It is still one build (ADR-001), and the running server has no means to change the structure.

**PO decision needed:** A, B, or C.

## 8. OQ-7 — Change files for the part 4 test

| Item | Content |
|---|---|
| Why open | "An empty and an earlier database reach the same state" needs an earlier state, which needs at least two published files |
| Affects | Part 4 criterion |
| Record | ADR-006 |

| Variant | Advantage | Disadvantage |
|---|---|---|
| **A** The real files of parts 3 and 4 (for example: structure version; the check table of part 3). Test: all files on an empty database, compared with the first file applied earlier and the second later; comparison of the catalog. | Tests real published files | The first published files must be well chosen, because they can never be changed |
| **B** Invented files only in the test resources | No pressure on the real files | Does not test the real files |
| **C** Move the criterion to part 7 | More files exist then | Part 4 would be finished without its criterion; changes the bounds |

**Recommendation: A.**

**PO decision needed:** A, B, or C.

## 9. OQ-8 — `/health` in the OpenAPI file

Decided together with ADR-024: `docs/architecture/ADR_024_OPTIONS_ANALYSIS.md`. **No separate decision and no new ID.** Recommendation: option A (no OpenAPI file before part 8), so `/health` is not described in it in M1 parts 1 to 5.

## 10. OQ-9 — One route or two

| Item | Content |
|---|---|
| Why open | The part is called "Health and readiness", but its criterion and the SRS name only `GET /health` (SRS §6.4, NFR-OBS-002, AT-099) |
| Affects | Part 5; SRS §6.4 if a route is added |
| Records | ADR-024, ADR-025 |

| Variant | Advantage | Disadvantage |
|---|---|---|
| **A** One route `/health`, as in the SRS. The server refuses to start with the wrong structure version (`DATABASE_ARCHITECTURE.md` §6), so "ready" is covered at the start and by the database check of `/health`. | No new requirement; matches AT-099 | Monitoring cannot tell "alive" from "ready" |
| **B** Two routes `/health` and `/readiness` | Common pattern for automatic restarts | A new requirement and a new route; a method for operation that would use it is `OPEN` (D-35) |

**Recommendation: A.** "Readiness" in the name of the part is read as "ready to serve", which `/health` already reports.

**PO decision needed:** A or B. With B, the SRS gets a new route through a separate decision.
