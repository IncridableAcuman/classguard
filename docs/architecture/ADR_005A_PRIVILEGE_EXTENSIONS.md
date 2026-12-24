# ClassGuard — ADR-005A: Additional Privilege Rules

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | **`PROPOSED`** as a record. Created by D-88 (the revision of ADR-005 was accepted). **No rule here is final.** Each rule has its own state below. |
| Core | ADR-005 (`ARCHITECTURE_DECISION_RECORDS.md`; rules in `ADR_005_REVISION_PROPOSAL.md` §2) |
| Evidence | Documents only. No PostgreSQL behavior was tried. A decision of the Product Owner does not prove a behavior. |

States used:

| State | Meaning |
|---|---|
| **Approved by existing decision** | A decision of the register covers the rule, with its conditions; still not final |
| **Proposed** | Design text without a decision |
| **NOT VERIFIED** | Depends on a PostgreSQL behavior that has not been tried |
| **Deferred** | Not needed before a later point |

## 1. Partition model (D-72, D-80, D-92)

| No. | Rule | State | Basis |
|---|---|---|---|
| 5A-01 | A partition owner role without sign-in owns the audit tables, their parts, schema `audit`, and the two partition functions | Approved by existing decision | D-72, D-80 (with conditions) |
| 5A-02 | A partition maintenance login account, used only by the partition program; not superuser; least rights; own system user and own credential | Approved by existing decision | D-72, D-80 |
| 5A-03 | The partition maintenance account is never a member of the partition owner | Approved by existing decision | D-80 |
| 5A-04 | It may only connect, use the schema of the functions, and run the two functions; no right on any table | Approved by existing decision | D-72, D-80 |
| 5A-05 | `EXECUTE` of the two functions is removed from `PUBLIC` and given only to the partition maintenance account | Approved by existing decision (rule); the default of `PUBLIC` is documented | D-80; `DATABASE_ARCHITECTURE.md` §3.2 |
| 5A-06 | Fixed `search_path` in each function: `pg_catalog`, own schema, `pg_temp` last; every name with its schema | Approved by existing decision (rule); documented recommendation | D-80 |
| 5A-07 | Separate from the Liquibase and application accounts | Approved by existing decision | D-72, D-80 |
| 5A-08 | In part 3 only roles, schema `audit`, and rights; the two functions with the audit tables in part 7 | Approved by existing decision | D-92 |
| 5A-09 | The migration role is a member of the partition owner with `INHERIT FALSE, SET TRUE` and changes audit tables only after `SET ROLE` | Proposed; behavior with Liquibase **NOT VERIFIED** (NV-6) | `DATABASE_ARCHITECTURE.md` §3.1 |
| 5A-10 | Function 1: create a table, add a `CHECK` equal to the bounds, enable and force row rules, then `ATTACH PARTITION`; short lock waiting time | Proposed; ownership needed to attach **NOT VERIFIED** (NV-1) | §3.1 |
| 5A-11 | Function 2: remove a part only when it has ended past the retention, is empty, and the retention record exists; short lock waiting time at a quiet hour | Proposed; `DETACH ... CONCURRENTLY` in a function **NOT VERIFIED** (NV-2) | §3.1 |
| 5A-12 | A part created by function 1 is owned by the partition owner | **NOT VERIFIED** (NV-3) | §3.2 |
| 5A-13 | Row rules are enabled and forced on each part; nobody but the owner has a right on a part | Proposed; behavior on direct access **NOT VERIFIED** (NV-4) | §3.2 |
| 5A-14 | "Ready" includes a test write inside the part that is undone | Proposed (FR-AUD-004/11 is `PROPOSED`); proof value **NOT VERIFIED** (NV-5) | §3.2 |
| 5A-15 | Default rights of migration and partition owner give `PUBLIC` nothing | Proposed; coverage of objects created by definer functions **NOT VERIFIED** (NV-9) | `ADR_005_REVISION_PROPOSAL.md` §5 |
| 5A-16 | Safety deadline of 7 days, readiness check every 5 minutes | Proposed (value of the resolution report; not decided) | FR-AUD-004/11 |
| 5A-17 | Trials in a separate temporary PostgreSQL instance with own role names; container and roles removed afterwards | Approved by existing decision (D-99, refining D-92); the reason, that roles belong to the whole instance, is an assumption (NV-10) | D-92, D-99; `DATABASE_ARCHITECTURE.md` §3.3 |

## 2. Early lookups

| No. | Rule | State | Basis |
|---|---|---|---|
| 5A-20 | The function owner (no sign-in) owns the early lookups in schema `lookup` and may bypass row rules; listed exception of AT-107 | Proposed (present design); built from part 8 | `DATABASE_ARCHITECTURE.md` §3.4 |
| 5A-21 | The migration role can give a function to the function owner | Proposed; needs membership, which gives it the same power (stated in §3.4); exact requirement **NOT VERIFIED** (NV-8) | §3.4 |
| 5A-22 | Each lookup is run only by the accounts that need it | Proposed | §3.4 |

## 3. Operator command and logs (D-64, D-60/K-2, K-13)

| No. | Rule | State | Basis |
|---|---|---|---|
| 5A-30 | S3: the operator command may add the account, replace its link, correct the address, and delete unfinished credentials while the account is not completed; the database refuses every change of a completed account by this command | Approved by existing decision (D-64, with conditions); text `PROPOSED`; built from part 8 | D-64 |
| 5A-31 | Recovery of a completed operator account | Deferred | D-57 (`DEFERRED`) |
| 5A-32 | The name of an attacked account and reading records only in the log of the organization, under its row rules | Answered (K-2, K-13); text `PROPOSED` | Register §1.3 |
| 5A-33 | The table for counting belongs to the platform and holds only a protected hash | Answered (K-13); text `PROPOSED` | Register §1.3 |

## 4. Backup and restore

| No. | Rule | State | Basis |
|---|---|---|---|
| 5A-40 | Backup account and restore check account with their own rights | Deferred (before the pilot) | `DATABASE_ARCHITECTURE.md` §3 |
| 5A-41 | A restore must create the roles again, because they are not part of one database | Deferred; assumption NV-10 | ADR-023 |

## 5. NOT VERIFIED points

| ID | Point | Trial |
|---|---|---|
| NV-1 | Ownership needed to attach a part | AT-193 |
| NV-2 | `DETACH ... CONCURRENTLY` not in a transaction block | AT-193 |
| NV-3 | Owner of a part created in a definer function | AT-193 |
| NV-4 | Row rules and rights on direct access to a part | AT-193 |
| NV-5 | Proof value of an undone test write | AT-193 |
| NV-6 | Liquibase with `SET ROLE` | AT-193, before part 7 (D-85) |
| NV-8 | Requirement to give a function to the function owner | AT-193 |
| NV-9 | Default rights and objects created by definer functions | AT-193 |
| NV-10 | Roles belong to the instance, not to one database (assumption) | AT-193, as far as possible |

NV-7 is a different point: the performance of variant 3 of K-22, from the K-22/K-23 review package. It is not part of this record.
