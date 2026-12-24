# ClassGuard — M1 Parts 1 and 2: Final Authorization Preparation

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Final status** | **`PARTIALLY READY`** (parts 1 and 2) |
| Nature | Documents only. No code, build file, dependency, Java change, Compose file, schema, role, secret, archive, commit, or push. No container or PostgreSQL instance was used. **This report authorizes nothing.** |
| Changes | CH-609 to CH-611 (changelog §15) and this report |

## 1. Executive summary

Parts 1 and 2 are fully decided in scope, records, versions, TLS, and secrets. **Four points remain, all for the Product Owner:**

1. the choice of the Java distribution (D-100);
2. confirmation of the module link list for D-82;
3. permission and parameters of the encrypted archive (D-103);
4. the authorization to build.

None of them needs a new trial.

## 2. D-100

| Item | Content |
|---|---|
| State | `APPROVED WITH CONDITIONS` (register §1.8): Temurin 21 recommended; **the choice is open** until the installed distribution is checked |
| Check | Done on 2026-12-24 (`PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md` §4): Ubuntu OpenJDK 21.0.13.1; `java.vendor = Ubuntu`; package `openjdk-21-jre-headless`; `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`; javac 21.0.13.1 |
| Against D-32 | D-32 names Temurin as the target. Same major line (21) and the same update level as the newest Temurin GA (`jdk-21.0.13.1+2`); a different vendor and build (`+2-1-24.04.1-Ubuntu`), with updates from Ubuntu |
| **Recommendation (not a decision)** | Accept Ubuntu OpenJDK 21.0.13.1 for M1 and record the difference to D-32. Nothing is installed. |
| Blocker | **Yes**, until the Product Owner chooses |

## 3. Decision records for parts 1 and 2

| Record | Status, ID | Fulfilled | Not fulfilled | Review trigger | Effect on parts 1 and 2 |
|---|---|---|---|---|---|
| ADR-001 | `APPROVED WITH CONDITIONS`, D-82 | — | Confirmed list of permitted module links | New module; change of D-34 | Part 1: the module check needs the list |
| ADR-002 | `APPROVED WITH CONDITIONS` (server), D-83 | Versions checked: Spring Boot 4.2.1 and Gradle 9.9.4 with checksum available | Java distribution named (D-100) | New Java or Spring Boot line; M3 for the agent | Parts 1, 2 |
| ADR-004 | `APPROVED WITH CONDITIONS`, D-84 | A-4 corrected (client 18.1 vs server image); tag 18.7 exists and was tried (image `18.7-1.pgdg13+5`) | — | 18.7 unavailable; new major version | None before part 3 |
| ADR-009 | `APPROVED WITH CONDITIONS` (console and local test TLS), D-86 | Rules written (`SECURITY_ARCHITECTURE.md` §6.1); D-90, D-91 | TLS tests run in part 1 (AT-080) | M3 (agent TLS); D-35 (production TLS) | Part 1 |
| ADR-026 | `APPROVED WITH CONDITIONS`, D-87 | One repository; CI only with M2 | — | M2; permission to push | Parts 1, 2 |

**ADR-001 and the module list.** `BACKEND_ARCHITECTURE.md` §2 contains a graph of permitted links, which is testable as arrows:

- identity → organization
- device → organization
- organization → audit
- device → audit
- audit → platform
- enrollment → device, identity
- policy → device

The graph also lists the interfaces for the reverse direction. It is `PROPOSED`.

**One rule is unclear:** "use of a lower module through a higher one is also permitted". It can mean that identity may use audit directly, or only through organization. The list was not completed by assumption (CH-610). **Blocker:** the Product Owner confirms the graph as the D-82 list and decides this rule.

**Corrected contradiction:** `BACKEND_ARCHITECTURE.md` §9 named the migration as a start command of the server. D-94 chose an own small program. The text now follows D-94 (CH-611).

## 4. Java and target versions

| Tool | Target | Actual | State |
|---|---|---|---|
| Java | 21, Temurin (D-32) | Ubuntu OpenJDK 21.0.13.1 | Choice open (D-100) |
| Spring Boot | 4.2.1 | — | Available (Maven Central) |
| Gradle wrapper | 9.9.4 with checksum | No wrapper; system Gradle 4.4.1 unusable | Available, current |
| ArchUnit | 1.5.1 | — | Available |
| PostgreSQL | 18.7 | Client 18.1 | Image available; needed from part 3 |
| Docker, Compose | No target | 29.1.5, v5.0.1 | Needed from part 3 |

Nothing was changed.

## 5. Secret files (from L-1 to L-3)

**Evidence:** L-1, L-2, and L-3 passed, recorded only for `postgres:18.7` (digest `sha256:5bf055c7e002…`), Docker 29.1.5, Compose v5.0.1, and no user namespace remapping. The finding: the environment of a process is readable by the same user through `/proc`.

**Rule**, entered in `SECURITY_ARCHITECTURE.md` §6.2 as `PROPOSED` (CH-609):

- the server and Liquibase read their secret from their own file;
- a secret is never an environment variable or a command argument;
- a secret is never in a log, an error message, or Docker metadata;
- secret files are outside the repository, owned by the system user of their program, mode 600 in a directory with mode 700;
- for another image or runtime, the trials are repeated.

**Part 2** builds the reading of configuration. The rule applies to it, but the delivery to the server is **NOT VERIFIED** until part 2 exists. Its approval is a condition of the authorization of part 2.

## 6. Administrator file

**Recommendation, `PROPOSED`:** the administrator file is not removed automatically after the first start. Restart, recovery, backup and restore, and new setups are not defined yet. Nothing is built, and no file is made. The administrator file matters from part 3; it does not block parts 1 and 2.

## 7. Backup (D-103)

The archive must exist **before the first code change**, so it is a precondition of the start of part 1.

| Item | Plan (proposal) |
|---|---|
| Responsible | Owner and developer |
| Executor | The owner, or an AI agent with a separate explicit permission |
| Content | All of `docs/` as it is at that moment |
| Never included | The folder of local database secrets (D-93); any `.env`, key, or credential; temporary session folders; `.git` (git is not the backup) |
| Tool | `gpg` 2.4.4 (installed); `age` is not installed. **Not chosen finally.** |
| Algorithm, key | Proposal: symmetric `gpg` with AES-256 and a long passphrase made by the owner, or a public key of the owner. To be chosen. |
| Key place | Password manager or paper of the owner. Never in the repository, a `.env` file, next to the archive, or in a conversation. |
| Archive place | Outside the repository, on a medium outside the computer; path chosen by the owner |
| Check | Decrypt into a temporary folder, compare a checksum of every file with the source, remove the temporary folder |
| Restore test | Once, on another place or computer; date written down |

**State: not ready.** Destination, key kind, tool, and executor wait for the Product Owner.

## 8. Part 1 — Server start

| Check | Result |
|---|---|
| Scope | Clear: one program, one build, module check, TLS with a test authority made new for each run, no plain port (readiness plan §1; D-82, D-86, D-90, D-91) |
| ADR gate | ADR-001, 002, 009, 026 with conditions; open: module list, Java |
| Java distribution | Open (D-100) |
| Target versions | Available |
| Dependency bounds | Graph in `BACKEND_ARCHITECTURE.md` §2, `PROPOSED`; transitivity open |
| Security | Test authority outside the repository, never in a trust store; HTTPS only; no secret in the repository |
| Acceptance | "Starts and stops cleanly"; AT-080; AT-086 (module check part) |
| Test specification | AT-080 and AT-086 have steps and expected results; "starts and stops cleanly" has no own test text |
| Backup prerequisite | Archive not made (D-103) |
| Remaining blockers | D-100; module list; archive; authorization |
| **Status** | **`PARTIALLY READY`** |

## 9. Part 2 — Configuration

| Check | Result |
|---|---|
| Scope | Clear: values checked at the start; secrets only from files (rule of §5); errors name the key, never the value |
| ADR gate | ADR-001, 002 with conditions; open: Java |
| Java distribution | Open (D-100) |
| Target versions | Available |
| Dependency bounds | As part 1 |
| Security | Rule of §5 (`PROPOSED`); delivery NOT VERIFIED until built |
| Acceptance | "A missing or wrong value prevents the start and names the key, never the value" |
| Test specification | Only this criterion; no AT number |
| Backup prerequisite | As part 1 |
| Remaining blockers | D-100; approval of the secret-file rule; archive; authorization |
| **Status** | **`PARTIALLY READY`** |

## 10. Backlog for parts 3 to 5 (unchanged)

| Item | For |
|---|---|
| Final approval of the ADR-005 core (D-98) | Part 3 |
| Specification of AT-193 (five items per NV point), then the trial in a separate instance (D-99) | Part 3; design of part 7 |
| NV-1 to NV-10 | Unchanged, NOT VERIFIED (NV-10 an assumption) |
| Lifecycle of the administrator file | Part 3 |
| Delivery of the secret files to Liquibase | Part 4 |
| Parts 4 and 5 follow part 3 | — |

## 11. Remaining decisions of the Product Owner

See §15.

## 12. Requirements for an authorization

An authorization of parts 1 and 2 should name:

1. the parts;
2. the Java distribution;
3. the module list;
4. that dependencies may be added only as named in readiness plan §3: Spring Boot 4.2.1, Gradle wrapper 9.9.4 with checksum, ArchUnit 1.5.1;
5. that the wrapper may be created;
6. that the directories of `BACKEND_ARCHITECTURE.md` §9 for the server may be created;
7. that local builds and tests may run, one at a time;
8. whether commits are permitted (D-10: not yet);
9. that the archive was made and checked before the first change.

## 13. Git

| | Start | End |
|---|---|---|
| Branch, HEAD | `main`, `e7ce375` | `main`, `e7ce375` |
| Entries in `git status` | 28 | 28 |
| Staged | None | None |
| Outside `docs/` | None | None |
| Secret files, Java, Docker, PostgreSQL | — | Not created or changed; checked at the end (§14) |

## 14. Files

| File | Change |
|---|---|
| `docs/architecture/SECURITY_ARCHITECTURE.md` | §6.2: secret-file rule and administrator file lifecycle, `PROPOSED` (CH-609) |
| `docs/architecture/BACKEND_ARCHITECTURE.md` | §2: status of the module list (CH-610); §9: migration as own program (CH-611) |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §15 |
| This report | New |

## 15. Final gate

**Which decisions and permissions are still needed to start parts 1 and 2?**

1. **D-100:** Ubuntu OpenJDK 21.0.13.1 (recommended) or Temurin.
2. **D-82:** confirm `BACKEND_ARCHITECTURE.md` §2 as the module list, and decide whether lower modules may be used directly.
3. **Secret-file rule** (§5): approve it (needed by part 2).
4. **D-103:** executor, destination, tool, and key of the archive, and the permission to make it; then the archive made and checked.
5. **Authorization to build** parts 1 and 2, with the content of §12.
