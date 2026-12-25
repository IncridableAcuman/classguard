# Phase 4 — M1 Part 7 (data model with organization): Acceptance Report

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| Basis | D-129 (part 6 accepted, part 7 may start), readiness plan §1 row 7, D-47, D-65, D-72, D-80, D-92, D-121, `DATABASE_ARCHITECTURE.md` §2–§5.1, SRS FR-ORG-001, FR-ORG-004, FR-AUD-001, FR-AUD-002, §6.1, §7.1, §7.4, §7.5 |
| Status | **ACCEPTED by the Product Owner on 2026-12-25 (D-130); choices A-1 to A-5 confirmed (D-131).** |
| Commits | `48a2456` (audit), `31b8e45` (organization), `83ed3ad` (identity tables), `37e6035` (AT-020) |

## 1. What was built

| Item | Implementation |
|---|---|
| Roles (D-72, D-121, §3.1) | `database/setup/roles.sql`: `classguard_partition_owner` (no sign-in) and `classguard_partition_maintenance` (sign-in, 1 connection, no right on any table). Schema `audit` belongs to the partition owner. Migration is a member of the partition owner with `INHERIT FALSE, SET TRUE`. Partition maintenance is never a member. |
| Audit tables (change file `0003`) | `audit.organization_record` and `audit.platform_record`, divided by calendar month (UTC), **no default part**, forced row rules on the parent and on every part. Every unique key contains the time. The application may only read and add. **Function 1** `audit.create_parts(months_ahead ≤ 3)`: `SECURITY DEFINER`, fixed search path, 2 s lock wait. It runs create table, `CHECK` bounds, forced row rules, then `ATTACH PARTITION`, and only partition maintenance may run it. The migration creates the present month and the next two. |
| Chain state | `app.organization_chain` and `app.platform_chain` (one row). Each append locks the row (`FOR UPDATE`), so positions have no gap and no repetition. The application may change only position and value (narrowed in `0005`). |
| Audit module | `audit.api.AuditLog` with `startOrganizationChain`, `recordInOrganization` and `recordInPlatform`; it always works inside the caller's transaction. A record that cannot be stored stops the action. `AuditRecord` checks the form of the action (`area.event`), length limits, literal network addresses only, and detail keys. Chain value **version 1** is `SHA-256(previous + "\n" + canonical)`. The canonical text has fixed fields, each prefixed by its length, so text cannot move between fields unnoticed. A test fixes the value so the form cannot change silently. |
| Storage | `StorageSession.changeToPlatform()`: one change, from an organization context to the platform context, in the same transaction. There is no way back, so the lock order of §3 holds. |
| Organizations (change file `0004`) | `app.organization`: sign-in name in canonical form, unique, and only added (no `UPDATE` right on it or on `id`). `app.invitation`: stores only the SHA-256 hash of the link. A partial unique index allows one open first-owner invitation per organization. |
| Creation (FR-ORG-001, way 7) | `organization.api.OrganizationCreation`, with no route in M1. One transaction writes the organization, the invitation (72 h, FR-ORG-002), the chain start and the organization record, then changes to the platform context and writes the platform record with the same request number (§7.5). A used sign-in name is detected by the unique index (23505). That refusal, and any wrong form, is recorded only in the platform log, never with the typed text (D-65). The link secret is returned once and is never stored or written to a log. |
| Canonical form (§6.1) | `SignInName` and `EmailAddress` lower-case only `A`–`Z`, whatever the locale. Every other character is refused (sign-in name) or kept (address). |
| Identity tables (change file `0005`) | User data: `user_account`, `user_session`, `user_known_browser` (organization tables; references contain the organization). Operator data (platform only): `operator_account`, `operator_setup_link` (≤ 1 h, one open per operator), `operator_session`, `operator_known_browser` (≤ 90 days). Also `sign_in_failure` (refers to no account) and `job` (lock, next start, last result). Hashes only (SHA-256 hex); passwords only with the `$argon2id$` prefix. `UPDATE` rights are on named columns only. |
| Structure version | 5 (`StructureVersion.EXPECTED`). The server refuses any other version (part 4). |

## 2. Not built in part 7, and why

| Item | Reason |
|---|---|
| **Function 2** (removing a part) | §3.1 lets it run only when the record of the retention run exists. The place of that record is `OPEN` (**K-19**), so it was stopped as dependent on an open decision (new blocker B-6). Nothing is removed in the first year in any case (H-1). |
| Operator command account and its rights | D-64 and §3 describe them as a proposal ("not in this table yet"). The application cannot add an operator account or a setup link; the command comes with part 8 or later. |
| Size limit of `sign_in_failure`; telemetry table | D-68 and D-70 are `OPEN` (B-5). |
| Marks of summary windows (D-74) and other D-60 extensions | The readiness plan calls them "not final". |
| Early lookups (function owner) | Part 8 (sign-in, links, sessions). |
| `pg_hba.conf` line and credential for partition maintenance | They come with the maintenance program. Without a sign-in line the account cannot connect. |

## 3. Tests

`./gradlew --no-daemon cleanTest build`, 2026-12-25: **BUILD SUCCESSFUL, 343 tests, 0 failures, 0 errors, 0 skipped** (part 6: 301). No test container left behind. All database tests use real PostgreSQL 18.7 (pinned digest) with the real application account over TLS.

| Class | Tests | What it shows |
|---|---|---|
| `AuditSchemaTest` | 6 | Parts for the present and next two months exist, owned by the partition owner, with forced row rules; no default part. Rights follow §3. Function 1 is definer, has a fixed search path, and only partition maintenance may run it. A part made by partition maintenance belongs to the partition owner (NV point of §3.2: **confirmed** on 18.7). The function is idempotent and refuses more than 3 months. Partition maintenance has no table right. Migration is the only member of the partition owner (without inheritance). |
| `AuditLogTest` | 7 | Chain without a gap, and every value can be computed again from the stored columns. Records are visible only in their own context. The application cannot change or remove records or forge a chain. Both chains are stored in one transaction or neither is. Wrong contexts are refused. 20 parallel writers get consecutive positions. A record in a month without a part is refused and changes nothing. |
| `ChainValueTest`, `AuditRecordTest` | 4, 3 | Fixed value; every field changes the value; text cannot move between fields; the canonical details JSON; the input checks. |
| `OrganizationCreationTest` (**AT-013**, M1 part) | 5 | One open owner invitation (hash only), and the fields of §7.5 in both logs with the same request number and no secret. An equal display name is accepted; an equal sign-in name, also in capitals, is refused (one platform record). Every wrong form (2 and 41 characters, wrong character, leading or trailing `-`, address, name, recovery contact) is refused and recorded without the typed text. The sign-in name cannot be changed. A forced failure of each of the 3 audit steps leaves nothing. |
| `CanonicalFormTest` | 5 | §6.1: Cyrillic and full-width letters and the Turkish locale are handled; addresses are checked; `toString` hides secrets and input. |
| `At019CustomerRecordsTest` (**AT-019**) | 4 | No customer table accepts a row in the platform context or for a foreign organization, nor a row without an organization. Operator and platform tables are closed in an organization context. Every table has forced row rules. |
| `At020ForeignIdentifiersTest` (**AT-020**, database part) | 3 | Identifiers of B find, change and remove nothing in A. Counts show only A. A reference from A to a user of B is refused (23503). |
| `At107RightsListTest` (**AT-107**, part) | 5 | The real database equals the written list: tables, owners, row rules, table rights including `TRUNCATE`, column rights, functions, views, schemas, roles and memberships. Anything else fails the build. This list found a too-wide `UPDATE` right on the chain tables, which is now fixed. |
| `MigrationProgramTest`, `ApplicationRoleSecurityTest` | changed | Six change sets and the new owner and membership rules. |

## 4. Choices made by the agent (please check)

| # | Choice | Basis |
|---|---|---|
| A-1 | Format of chain value version 1 (length-prefixed fields, SHA-256 hex, start value 64 × `0`) | FR-AUD-002 requires a chain, not a format. The daily check (later part) must use the same form. |
| A-2 | Limits: display name 1–200, recovery contact up to 500 characters, detail values up to 500 characters | The SRS gives no number. |
| A-3 | E-mail "valid": at most 254 characters, one `@`, local part up to 64 characters, a domain with a dot, no space or control character | §6.1 says only "valid e-mail address". |
| A-4 | A refused creation for a used name records the canonical sign-in name; a wrong form records only the field and the reason | §7.5 and D-65 forbid the typed text only for a wrong form. |
| A-5 | `sign_in_failure.network` holds the address, or the /64 network for IPv6 | FR-IAM-003 main flow 1. |

## 5. Open items

| # | Item |
|---|---|
| O-1 | B-6: function 2 waits for K-19. |
| O-2 | Lock level of `ATTACH PARTITION` while audit records are written is not measured (AT-176 and AT-177, lifecycle part). |
| O-3 | Sizes of the audit tables, including indexes (K-4), are not measured. |

## 6. Acceptance request

The Product Owner is asked to decide whether **M1 Part 7 is ACCEPTED**, and to confirm or change choices A-1 to A-5. Part 8 (sign-in, without public registration and without a default administrator password) starts only after this decision.
