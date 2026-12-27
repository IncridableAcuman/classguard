# B-7 — Proposal: rights of the first-operator command (FR-IAM-008)

| Field | Value |
|---|---|
| Date | 2026-12-25 |
| State | **Decided by D-246 (2026-12-27) and built**, with a one-time password instead of the setup link: a separate role `classguard_operator_setup` with narrow table rights and restrictive row rules (not functions), an own command jar (not a start mode of the server jar), no network route. The text below is the original proposal. |
| Blocker | B-7 (`AUTONOMOUS_PROGRESS.md`) |
| Basis | FR-IAM-008/1–5, D-64, ADR-005 (core `PROPOSED`), ADR-005A rule 5A-30 ("approved by existing decision, text `PROPOSED`"), 5A-31 (`DEFERRED`, D-57) |

## 1. What blocks

1. The database rights of the server command (S3) exist only as rule 5A-30: the text is `PROPOSED` and no role carries them. `roles.sql` makes `classguard_app`, `classguard_migration`, the partition roles, `classguard_lookup_owner` and `classguard_retention`, but no role for S3.
2. Completion through the link needs the second factor (FR-IAM-008 main flow step 3). The kind of factor is open (B-8: ADR-011 `PROPOSED`, SRS §6.1 `OPEN`). So even with S3 rights, the normal build cannot complete an operator account.
3. `roles.sql`, `pg_hba.conf` and `setup.sh` are Part 10 files with uncommitted changes. A new role cannot be added without touching them.

## 2. Proposal (for decision; options are marked)

**P-1. A separate database role `classguard_operator_setup`** (LOGIN, NOSUPERUSER, NOBYPASSRLS, NOINHERIT, local socket only in `pg_hba.conf`, password from a file readable only by the server administrator).

**P-2. No table rights.** Only EXECUTE on three SECURITY DEFINER functions in a schema `setup`, owned by a NOLOGIN owner with column grants only (the same pattern as `lookup`):

| Function | Effect | Refuses |
|---|---|---|
| `setup.create_first_operator(address, link_hash, expires_at)` | Inserts one `not_completed` account and one open link; writes the platform record `operator.setup_started` | An operator account already exists (any state) |
| `setup.replace_link(address, link_hash, expires_at)` | Ends the open link, deletes temporary credentials and any stored password hash, can correct the address, opens a new link; record `operator.setup_link_replaced` | The account is completed (`active` or `disabled`) |
| `setup.record_refusal(reason)` | Writes the platform record of a refused use (FR-IAM-008/3) | — |

Each function locks the account row (`FOR UPDATE`) and checks the state in the database. A mistake in the command program can therefore not change a completed account (5A-30, the second half). The link value itself is created by the command, shown once and stored only as a hash. It never reaches a log.

**P-3. The command is a separate start mode of the same server JAR** (for example `--operator-setup <address>`). It connects with the role of P-1 and starts no web server. It has no network route (FR-IAM-008/2), so there is no HTTP endpoint.

**P-4. Completion through the link uses the existing `classguard_app` rights** (`operator_account` UPDATE of name, state, password_hash, completed_at, revision). Completion is built only after B-8 is decided. Until then, option (a) or (b):

- (a) Build P-1 to P-3 now, and keep completion refused in the normal build with `register_factor`, as for invitations today. *Recommended:* no new security model is needed.
- (b) Wait with all of B-7 until B-8 is decided.

## 3. Questions for the Product Owner

1. Approve P-1/P-2 as the text of rule 5A-30 (role name, functions, refusals)?
2. Approve P-3 (start mode of the same JAR, no network route)?
3. Option (a) or (b) of P-4?
4. May the role be added to the Part 10 files (`roles.sql`, `pg_hba.conf`, `setup.sh`, the secret preparation), or must Part 10 be accepted first?

## 4. Not proposed (refused by the mission and by FR-IAM-008/1–2)

A default account or password, public administrator registration, an HTTP bootstrap endpoint, recovery of a completed account (D-57 `DEFERRED`).
