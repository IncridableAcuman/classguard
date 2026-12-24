# ClassGuard — M1 Parts 1 and 2: Final Decisions and Backup Gate

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Final status** | **`PARTIALLY READY`** |
| Entered | D-100 (choice made), D-104 to D-106 (register §1.9); CH-612 to CH-620 (changelog §16) |
| Not done | No code, installation, wrapper, dependency, Compose file, schema, role, secret, key, archive, commit, or push. **No authorization to build and no backup were given or made.** |

## 1. D-100 — Java

| Item | Value |
|---|---|
| Decision | **Ubuntu OpenJDK 21.0.13.1**, `APPROVED` (choice made; earlier `APPROVED WITH CONDITIONS` with the choice open) |
| Vendor | Ubuntu |
| Package | `openjdk-21-jre-headless` |
| Java, javac | 21.0.13.1 |
| `JAVA_HOME` | `/usr/lib/jvm/java-21-openjdk-amd64` |
| Difference kept on record | Build `21.0.13.1+2-1-24.04.1-Ubuntu`; vendor Ubuntu, not Eclipse Temurin (`jdk-21.0.13.1+2`); updates come from Ubuntu |
| History | The Temurin target of D-32 is unchanged in the register; ADR-002 names the choice (CH-616) |

Re-checked at the end of this step: unchanged.

## 2. D-104 — module dependencies

**Rule (`APPROVED WITH CONDITIONS`):**

- only approved **direct** dependencies;
- no use of an API through a transitive dependency;
- no access to the inner packages or repositories of another module;
- every permitted dependency is checked by architecture tests;
- a link that is not drawn needs the approval of the Product Owner.

The earlier sentence in `BACKEND_ARCHITECTURE.md` §2 ("use of a lower module through a higher one is also permitted") is kept and marked as restricted (CH-619, CH-620).

**Permitted direct dependencies** (graph of `BACKEND_ARCHITECTURE.md` §2, unchanged):

| From | To |
|---|---|
| identity | organization |
| device | organization, audit |
| organization | audit |
| audit | platform |
| enrollment | device, identity |
| policy | device |
| tasks and releases (later, not one of the seven modules) | device |

**Unclear links.** They were not resolved, and no link was added. They follow from the interface table of §2, from the SRS, and from rule 5 of D-104.

| No. | Unclear point | Why | Affects M1 |
|---|---|---|---|
| U-1 | **identity → audit** is not drawn | Sign-in events, sign-out, and session ends write audit records (FR-IAM-001, FR-AUD-001). Under D-104, identity may not reach audit through organization. | Yes (parts 7, 8) |
| U-2 | **identity → platform**, **device → platform**, **organization → platform** are not drawn | The interface table says that platform defines interfaces that "all modules" implement (jobs, totals), and that identity and device implement (request context, server commands). Implementing an interface of platform means a direct dependency on it. | Yes (identity, organization from parts 7, 8) |
| U-3 | Is **platform** a shared base that every module may use directly? | Only `audit → platform` is drawn, but platform is the technical basis (D-34) | Yes (part 1 onward) |
| U-4 | **enrollment → audit**, **policy → audit** are not drawn | Their events are audited | No (slice) |
| U-5 | "tasks and releases (later)" is drawn, but it is not one of the seven modules of D-34 | Name and place are open | No |
| U-6 | What is the **API** of a module, and what is "inner" (rule 5)? | For example a package convention; it is not defined, but the architecture test of part 1 needs it | Yes (part 1) |

**Product Owner decision needed:** an answer to U-1, U-2, U-3, and U-6 before the module check of part 1. One way: part 1 builds the check with the drawn arrows only and a written definition of U-6, and U-1 to U-3 are decided before parts 7 and 8. This would also need a decision; it is not taken here.

## 3. D-105 — secret files

`APPROVED WITH CONDITIONS` (`SECURITY_ARCHITECTURE.md` §6.2, CH-617):

- the server and Liquibase read their secret from a file;
- never an environment variable or a command argument;
- never in logs, error messages, `docker inspect`, or Compose metadata;
- files outside the repository; files 600, directory 700;
- one secret file per account.

**Limit of the evidence:** `postgres:18.7` and Docker 29.1.5 only (L-1 to L-3). Other images or runtimes may need their own check. The delivery to the server and to Liquibase stays **NOT VERIFIED** until it is built.

## 4. D-106 — administrator secret file

`APPROVED WITH CONDITIONS` (`SECURITY_ARCHITECTURE.md` §6.2, CH-618):

- not removed automatically after the first start;
- removed only under an approved lifecycle and recovery process;
- permission and owner are controlled;
- whether it belongs to a backup is a separate security decision;
- never backed up in plaintext.

No file was made. It matters from part 3.

## 5. D-103 — backup plan

### 5.1 Checks (read-only, 2026-12-24)

| Check | Result |
|---|---|
| Tool | `gpg (GnuPG) 2.4.4`, libgcrypt 1.10.3; AES256 is listed among the ciphers |
| Options | `--symmetric`, `--cipher-algo`, `--s2k-mode`, `--s2k-digest-algo`, `--s2k-count`, `--no-symkey-cache`, `--output` exist (`gpg --dump-options`). Their behavior was **not tried**. |
| Content | `docs/`: 86 files, all `.md`, 2.2 MB on disk. A search for key blocks, password assignments, and `.env` files found none. |
| Size of the archive | Estimate: below 2.2 MB, probably clearly less with compression. **Not measured.** |
| Destination | **No external disk or other medium is connected**: only the internal disk `nvme0n1`; `/media/<user>` does not exist; no removable mount |

### 5.2 Content

| In the archive | Not in the archive |
|---|---|
| All of `docs/`: register, records, SRS, acceptance tests, architecture, implementation, changelog, backup documents. All of them belong to ClassGuard. | `.env`, plaintext secrets, private keys, tokens, passwords, the folder of local database secrets (D-93), the administrator file (D-106), build artefacts (none exist), `.git`, temporary session folders, files of other projects |

### 5.3 Method (proposal; not final)

| Step | Proposal |
|---|---|
| 1. List | Write a checksum list of every file in `docs/` (`sha256sum`), and put it into the archive |
| 2. Pack and encrypt in one stream | `tar` of `docs/` piped straight into `gpg --symmetric --cipher-algo AES256 --s2k-mode 3 --s2k-digest-algo SHA512 --s2k-count 65011712 --no-symkey-cache --output <destination>/classguard-docs-<date>.tar.gpg`. **No plaintext archive is written to the disk**, which is better than a temporary plaintext archive. |
| 3. Passphrase | Made by the owner alone, stored in a password manager. Typed only into the GnuPG prompt (pinentry). **Never** given with `--passphrase`, a file, an environment variable, the repository, a `.env` file, next to the archive, or in a conversation. |
| 4. Check | Decrypt into a new temporary folder with mode 700. Compare every file with the checksum list and with the source. Remove the temporary folder. |
| 5. Restore test | Once, on another place or computer; the date is written down |
| 6. AEAD | `--force-aead` exists; it was not tried, and older readers may not open such files. Proposal: not used. Open. |

**Executor.** The passphrase must be typed by the owner into a GnuPG prompt. An AI agent cannot do this without seeing the passphrase. So steps 2 to 4 are practically done **by the owner**, or by an agent that only starts the command while the owner types the passphrase in a real terminal. This needs to be decided.

### 5.4 Destination requirements

- outside the repository and outside `~/Desktop`;
- on a medium independent of this computer (external disk, USB stick, or independent storage);
- at least 10 MB free;
- owned by the owner.

**None is available now.** The Product Owner must give the exact path.

### 5.5 Permission needed for the backup

One explicit permission that names:

1. the destination path;
2. the executor (owner, or agent with the owner typing the passphrase);
3. tool and options (§5.3), or changes to them;
4. AEAD yes or no;
5. that the check (step 4) is part of it;
6. when the restore test is done.

## 6. Part 1 readiness

| Condition | State |
|---|---|
| Scope (server start, module check, TLS, no plain port) | `APPROVED WITH CONDITIONS` (D-10, D-82, D-86, D-90, D-91) |
| ADR-001 dependency list | `APPROVED WITH CONDITIONS` (D-104); **U-1, U-2, U-3, U-6: `BLOCKED`** (decision needed) |
| ADR-002 Java | `APPROVED` (D-100) |
| ADR-009 TLS | `APPROVED WITH CONDITIONS` (D-86, D-90, D-91) |
| AT-080 | Specified; **`NOT VERIFIED`** (runs in part 1) |
| AT-086 (module check part) | Specified; `NOT VERIFIED` |
| "Starts and stops cleanly" | Criterion only, no own test text: `PROPOSED` |
| Local development foundation (wrapper 9.9.4, Spring Boot 4.2.1, ArchUnit 1.5.1) | Versions available; creation needs the authorization: `BLOCKED` until then |
| Backup prerequisite (D-103) | **`BLOCKED`**: no destination, no permission, no archive |
| **Part 1** | **`PARTIALLY READY`** |

## 7. Part 2 readiness

| Condition | State |
|---|---|
| Secret-file rule | `APPROVED WITH CONDITIONS` (D-105) |
| Delivery of a secret file to the server | `NOT VERIFIED` (tried when built) |
| ADR-001 dependency bounds | As part 1 (U-3 and U-6 also matter here) |
| Acceptance criterion ("a missing or wrong value prevents the start and names the key, never the value") | `APPROVED` as part of D-33 |
| Test specification | Criterion only, no AT number: `PROPOSED` |
| Depends on part 1 | Yes (program and build) |
| Backup prerequisite | `BLOCKED`, as part 1 |
| **Part 2** | **`PARTIALLY READY`** |

## 8. Remaining blockers

| Blocker | Parts |
|---|---|
| U-1, U-2, U-3, U-6 of the module graph | 1 (U-6, U-3), 2, and later parts |
| Backup destination, permission, and the archive itself (D-103) | Start of part 1 |
| Authorization to build parts 1 and 2 | 1, 2 |
| Parts 3 to 5: ADR-005 core (D-98); specification and trial of AT-193 (D-99); NV-1 to NV-10 | Unchanged; not in this step |

## 9. Permission needed for the backup

See §5.5.

## 10. Requirements for the authorization to build

An authorization of parts 1 and 2 should name:

1. the parts;
2. Java: Ubuntu OpenJDK 21.0.13.1 (D-100);
3. the module list with the answers to U-1, U-2, U-3, U-6;
4. the permitted dependencies only: Spring Boot 4.2.1, Gradle wrapper 9.9.4 with checksum, ArchUnit 1.5.1;
5. that the wrapper and the server directories of `BACKEND_ARCHITECTURE.md` §9 may be created;
6. that local builds and tests may run one at a time;
7. whether commits are permitted;
8. that the archive of D-103 was made and checked before the first change.

## 11. Git and environment at the end

| Check | Result |
|---|---|
| Branch, HEAD | `main`, `e7ce375` |
| `git status` entries | 28 (unchanged) |
| Staged | None |
| Outside `docs/` | No file |
| Secret files | None made; none found in `docs/` |
| Java | Unchanged (Ubuntu OpenJDK 21.0.13.1) |
| Docker, PostgreSQL | Containers, volumes, and images equal to the saved lists; host clusters unchanged; nothing started |
| Commit, push | None |

## 12. Changed files

| File | Change |
|---|---|
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | D-100 row (CH-612); status row (CH-613); §1.9 D-104 to D-106 (CH-614) |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-001 status (CH-615); ADR-002 status (CH-616) |
| `docs/architecture/SECURITY_ARCHITECTURE.md` | §6.2 rules (CH-617, CH-618) |
| `docs/architecture/BACKEND_ARCHITECTURE.md` | §2 (CH-619, CH-620) |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §16 |
| This report | New |
