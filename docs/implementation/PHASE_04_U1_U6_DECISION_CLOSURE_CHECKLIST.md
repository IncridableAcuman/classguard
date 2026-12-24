# ClassGuard — U-1 to U-6: Decision Closure Checklist

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| **Status** | **`READY FOR PRODUCT OWNER DECISION`**. This is not an authorization to build. |
| Basis | `PHASE_04_U1_U6_PRODUCT_OWNER_DECISION_PACKET.md` (unchanged) |
| Nature | Everything here is `PROPOSED`. No ADR, SRS, register entry, graph, test, code, secret, or backup was changed or made. |
| Proposed IDs | **D-107 to D-114**, from the next free number after D-106; **not reserved** |
| Changelog | Not changed in this round. The CH entries are written when the decisions are entered. |

## 1. Decisions

| U | Recommendation (`PROPOSED`) | Alternative | If accepted | If rejected | Effect on parts 1 and 2 | Documents and IDs to change after a decision | Question |
|---|---|---|---|---|---|---|---|
| U-1 | identity → audit API, direct, synchronous write, one transaction | B: identity port, audit implements it (inverts the graph). C: orchestration layer (with events, it breaks D-77) | Sign-in records keep every 503 rule (D-66, D-77); one ArchUnit rule | Part 8 cannot write sign-in records without B or C | None directly; it is part of the approved list of the module check | Register (D-107, refers to D-104); `BACKEND_ARCHITECTURE.md` §2 graph; ADR-001 status row | Approve identity → audit (API only, synchronous, same transaction)? |
| U-2 | One direct arrow to `platform.api` for every module that needs it (in M1: identity, organization, audit) | 1: implicit base for all (weakens D-104 rule 4). 3: one approval per interface | Interfaces of §2 become legal; one rule per arrow | The module check of part 1 fails as soon as a module reads its configuration | **Blocker** for parts 1 and 2 | Register (D-108); graph; ADR-001 | Approve one arrow per module to `platform.api`, never to `platform.internal`? |
| U-3 | Platform is a limited module: technical basis and contracts, no business rules, imports no business module | A: common base (high coupling). C: start only (configuration and database lose their home) | Clear home for configuration (part 2) and database access (part 3) | Parts 2 and 3 have no agreed home | **Blocker** for parts 1 and 2 | Register (D-109); `BACKEND_ARCHITECTURE.md` §2; readiness plan §2 (platform row already says "only technical basis") | Is platform the limited module of variant B? |
| U-4 | Decide enrollment → audit before M3, and policy → audit before its milestone | Decide now (no effect on M1) | Module check forbids both until approved | Two arrows earlier | None | Register (D-110, `DEFERRED`) | Defer both until before their implementation? |
| U-5 | D-34 unchanged (seven modules); tasks and releases decided with the first task type or agent update; the graph node is outside the M1 check | Decide the module now | Part 1 checks the seven modules only | A module decision without an M1 need | None | Register (D-111, `DEFERRED`); `BACKEND_ARCHITECTURE.md` §2 note | Defer tasks and releases, D-34 unchanged? |
| U-6 | One Gradle project; per module `<base>.<module>.api` and `<base>.<module>.internal`; ArchUnit rules | B: API as own Gradle subproject (conflicts with "one Gradle build") | Part 1 can write the module check (AT-086, module part) | No testable meaning of "inner part" | **Blocker** for part 1, and for part 2 through it | Register (D-112); `BACKEND_ARCHITECTURE.md` §9; ADR-001 | Approve variant C, and name the base package? |

## 2. Replacement texts for N-1 and N-2 (not applied)

### N-1

File: `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md`, line 78 (§2).

Old:

```text
Use of a lower module through a higher one is also permitted. Each module owns its tables. A test in the build refuses forbidden use (NFR-MAINT-003). Status: `APPROVED` (D-34).
```

New:

```text
Only approved direct dependencies are permitted (D-104). Using the API of a module through a transitive dependency is forbidden. No module reaches the internal packages of another. Each direct dependency is checked by an ArchUnit test (NFR-MAINT-003). Each module owns its tables. Status: modules `APPROVED` (D-34); rule `APPROVED WITH CONDITIONS` (D-104). Earlier sentence "Use of a lower module through a higher one is also permitted" replaced (CH-…).
```

### N-2

File: `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md`, line 16 (§1, part 2), the "Content" column.

Old:

```text
All values are checked at the start; secrets only from files or environment
```

New:

```text
All values are checked at the start. The server and Liquibase read secrets only from files, never from an environment variable (D-105). A secret never appears in a command argument, a log, an error message, or Docker metadata. Secret files are outside the repository; permissions as in D-105 (files 600, directory 700)
```

**Second place found (N-2b):** `PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md` line 34 has the same words ("secrets only from files or environment"). It is a dated report. Proposal: do not rewrite it; add one line "superseded by D-105". Decision needed.

## 3. AT-194 to AT-199

IDs proposed, **not reserved, not written** into `ACCEPTANCE_TESTS.md`.

| Test | Requirement | Acceptance criterion | Type | Security value | Mandatory for part 2 | Depends on part 1 |
|---|---|---|---|---|---|---|
| AT-194 | Part 2 criterion (D-33) | A missing required value: the start is refused; the message names the key | Integration (start) | Low | **Yes** | Yes (program starts) |
| AT-195 | Part 2 criterion | A wrong value: refused; the key is named, the value is not | Integration | Medium (a value may be a secret) | **Yes** | Yes |
| AT-196 | D-105; NFR-SEC-003 | A secret is read from its file; a missing or unreadable file: refused, no value shown | Integration | High | **Yes** | Yes |
| AT-197 | D-105 | A secret offered as an environment variable or a command argument is not accepted | Integration | High (L-S2: environments are readable via `/proc`) | **Yes** | Yes |
| AT-198 | D-105; NFR-SEC-003 | After each refused start: no secret value in the log, the error output, or the process arguments | Security | High | **Yes** | Yes |
| AT-199 | NFR-SEC-003 ("replaced without a new version") | A replaced secret file works after a restart, without a new build | Integration | Medium | Recommended. It can also be covered later by AT-081 (replacing each secret). | Yes |

**Recommendation:** AT-194 to AT-198 mandatory for part 2; AT-199 recommended. The part of the permission rule of §4 that is chosen joins AT-196.

## 4. File permissions: separate decision (proposed D-113)

D-105 sets the modes (600, 700). It does **not** say how the server reacts. These are options, not rules.

| Question | Option 1 | Option 2 | Option 3 | Security effect |
|---|---|---|---|---|
| File wider than 600? | Only warn | Refuse the start if group or others have any right | Refuse unless exactly 600 (400 also allowed?) | A warning is easily ignored. Option 2 blocks a file readable by others. |
| Directory wider than 700? | Only warn | Refuse if group or others have any right | — | As above |
| Owner checked? | No | The owner must be the user that runs the server | — | Without it, another local user's file could be accepted |
| Symlinks? | Allowed | Refused (the file itself, not a link) | Allowed only inside the secret directory | A link can point to a file of another program. Refusing is the safest for M1 and can be revisited for hosting. |
| Exception for root or the service user? | None | The server refuses to run as root | Exception for root | An exception weakens every check above |

**Recommendation for M1:** option 2 for file and directory; the owner checked; symlinks refused; no exception, and whether the server may run as root is a separate question.

**Limit:** this concerns the server and Liquibase, which run as local programs (D-81). L-2 showed that a 600 file of uid 1000, mounted into the PostgreSQL container, cannot be read by its `postgres` user. That case is part 3 and is not covered here.

## 5. D-103 backup

State, unchanged:

- GPG 2.4.4 is present; AES256 is listed.
- `gpg --version` lists no AEAD modes, but the options `--force-aead` and `--aead-algo` exist. GCM is not named. **Nothing was tried.**
- No real archive was made.
- No external disk or independent storage is connected; the internal NVMe disk is **not** an independent backup.
- Only the Product Owner types the passphrase into the GnuPG prompt.
- Creating the backup needs a separate explicit permission.

**Questions (proposed D-114):**

1. Which independent storage is used? An exact path on an external medium.
2. Who creates the backup: the owner, or an AI agent that starts the command while the owner types the passphrase?
3. Is GPG symmetric AES256 enough (with built-in integrity check), or is AEAD required? AEAD in GnuPG 2.4 is not the same as AES-256-GCM, and older readers may not open AEAD files.
4. Is there an explicit permission to create the archive?
5. Content: all of `docs/` (86 files) as proposed, or a subset? Excluded in every case: secrets, keys, `.env`, the D-93 folder, the administrator file (D-106), `.git`, temporary folders.

## 6. Blockers of parts 1 and 2

Both parts stay **`PARTIALLY READY`**.

| ID | Reason | Decision needed | Documents | Evidence to resolve | Part 1 | Part 2 |
|---|---|---|---|---|---|---|
| B-1 | Role of platform open | U-3 | Register, `BACKEND_ARCHITECTURE.md` §2 | Product Owner decision | Yes | Yes |
| B-2 | Arrows to `platform.api` missing | U-2 | Register, graph, ADR-001 | Decision | Yes | Yes |
| B-3 | API and inner part not defined | U-6 | Register, `BACKEND_ARCHITECTURE.md` §9, ADR-001 | Decision and base package name | Yes | Yes |
| B-4 | Readiness plan contradicts D-104 | N-1 | Readiness plan §2 | Approved replacement, applied, CH entry | Yes | — |
| B-5 | Readiness plan contradicts D-105 | N-2 (and N-2b) | Readiness plan §1; parts 1–5 report | As B-4 | — | Yes |
| B-6 | Part 2 has no tests | AT-194 to AT-199 | `ACCEPTANCE_TESTS.md` | Accepted IDs entered | — | Yes |
| B-7 | Reaction to wrong permissions open | D-113 | `SECURITY_ARCHITECTURE.md` §6.2 | Decision | — | Yes |
| B-8 | No backup | D-114 | Backup options §5 | Archive made and checked on independent storage | Yes | Yes |
| B-9 | No authorization to build | D-10, D-101 | Authorization report | Explicit authorization | Yes | Yes |

U-1, U-4, and U-5 do not block parts 1 and 2.

## 7. Git

| | Start | End |
|---|---|---|
| Branch, HEAD | `main`, `e7ce375` | `main`, `e7ce375` |
| `git status` entries | 28 | 28 |
| Staged | None | None |
| Outside `docs/` | None | None |
| Commit, push | — | None |
