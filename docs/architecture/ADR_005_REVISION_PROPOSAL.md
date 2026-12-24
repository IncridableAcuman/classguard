# ClassGuard — ADR-005, Revision Proposal

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | **Revision accepted (D-88, 2026-12-24)**, not final. The core (§2) is the basis of ADR-005; the additions are in `ADR_005A_PRIVILEGE_EXTENSIONS.md`, where each rule has its own state. Earlier status: `PROPOSED`, and the text of ADR-005 was not changed. |
| Reason | Recommendation `REVISE` (`ADR_M1_APPROVAL_ASSESSMENT.md` §3.4): findings A-5a, A-5b, A-5c; the core is mixed with unfinished proposals (D-64, D-72) |
| Facts | PostgreSQL facts are marked **Documented** (read in the documentation of version 18, see `DATABASE_ARCHITECTURE.md` §3.2), **Assumption**, or **NOT VERIFIED**. Nothing was tried. |

## 1. Problems of the present text

| No. | Problem | Where |
|---|---|---|
| P-1 | The core (shared tables, forced row rules, context, accounts) and the unfinished proposals (D-64 operator command; K-2, K-13; D-72 partition account) are in one record. Approving the core would seem to approve the proposals. | ADR-005, rows "Proposal from …", addition D-72 |
| P-2 | "Migration owns the tables" (`DATABASE_ARCHITECTURE.md` §3) differs from "the partition owner owns the audit tables" (§3.1) (A-5a) | Database architecture |
| P-3 | "CI compares accounts …" while CI starts only with M2 (A-5b) | ADR-005, Rationale |
| P-4 | Owners of objects, membership between roles, and rights to create are not stated in one place | ADR-005; database architecture §3, §3.1 |
| P-5 | The partition functions are in part 3, the audit tables in part 7 (A-5c) | Readiness plan §1, §1.1; see OQ-3 |

## 2. Proposed text

The record is split into **ADR-005 (core)** and **ADR-005A (additions)**, so that the core can be judged alone. The ID ADR-005A is a proposal.

### 2.1 ADR-005 (core): shared tables with program checks and forced row-level security

| Field | Content |
|---|---|
| Status | `PROPOSED` |
| Context | Isolation is the most damaging possible error (RSK-15, T-13) |
| Decision | Shared tables. Three layers: (1) the program needs an explicit organization or platform context; (2) row-level security is enabled **and forced** on every organization table and on every audit table and part; (3) relations contain the organization. The context is set only inside a transaction. The running server uses one account that owns nothing, is not a superuser, and has no `BYPASSRLS`. |
| Limits | Protects against errors in the program, **not** against a taken-over server process (AR-23) |
| Check | The real roles, memberships, owners, rights, functions, and views are compared with a written list. In M1 by the local command; from M2 in CI (D-45) (AT-107, AT-121). |
| Alternatives | Database per customer; schema per customer; program checks only |
| Rationale | As in the present text; the list of permitted contexts stays in `DATABASE_ARCHITECTURE.md` §3 |

### 2.2 Roles: owners, sign-in, membership, creation

**Role** means a PostgreSQL role. "Login" means it may sign in.

| Role | Login | Owns | May create | Member of | Used by |
|---|---|---|---|---|---|
| Database administrator | Yes, only for the one-time setup | The database itself | Roles, schemas | — | A person, once, before the first migration; **never** the server, Liquibase, or another program |
| Migration | Yes | Schema `app` and every table in it (all tables except the audit tables) | Tables, indexes, constraints in `app` | Partition owner with `INHERIT FALSE, SET TRUE`; function owner as in the present text (needed to give functions to it) | Liquibase step only |
| Application | Yes | Nothing | Nothing | Nobody | The running server |
| Retention | Yes | Nothing | Nothing | Nobody | Retention program |
| Operator command | Yes | Nothing | Nothing | Nobody | Operator command |
| Function owner | **No** | The early lookups in schema `lookup` | Functions in `lookup` | Nobody | Nobody; holds rights only |
| Partition owner | **No** | Schema `audit`, the audit parent tables, their parts, the two partition functions | Tables in `audit` (only through its functions or through the migration with `SET ROLE`) | Nobody | Nobody; holds rights only |
| Partition maintenance | Yes | Nothing | Nothing | **Nobody**, and never the partition owner | Partition program |
| Backup, restore check | Defined before the pilot | — | — | — | Not in M1 |

Rules:

- No login role of a program is a superuser, has `CREATEROLE`, `CREATEDB`, `REPLICATION`, or `BYPASSRLS`.
- Only the function owner may bypass row rules. This is the present design of the early lookups. It is listed as an exception in the list of AT-107.
- Each login role belongs to its own system user and has its own secret (`SECURITY_ARCHITECTURE.md` §6).
- The names `app`, `lookup`, `audit` are proposals.

### 2.3 Actions

R = read, A = add, C = change, D = delete. Rows of the tables stay as in `DATABASE_ARCHITECTURE.md` §3.

| Action | Who | Who never |
|---|---|---|
| Change the structure in `app` | Migration | Application, retention, operator command, partition maintenance |
| Change the structure of the audit tables | Migration, only after `SET ROLE` to the partition owner (NV-6) | Everybody else |
| Create and remove parts | Partition maintenance, only through the two functions | Application, Liquibase in normal runs, retention |
| R, A, C, D on rows | As in the rights table | Function owner and partition owner have no direct use; nobody has `TRUNCATE` |
| Run early lookups | Only the accounts that need each one | `PUBLIC` |
| Run the partition functions | Partition maintenance | `PUBLIC`, every other role |

### 2.4 Functions with `SECURITY DEFINER`

| Rule | Basis |
|---|---|
| Only two groups exist: the early lookups (owner: function owner) and the two partition functions (owner: partition owner) | Present design |
| Each has a fixed `search_path`: `pg_catalog`, its own schema, `pg_temp` last; every name with its schema | Documented recommendation |
| No name comes from the input; names and ranges are calculated inside | Present design (§3.1) |
| `EXECUTE` is removed from `PUBLIC` right after creation, then given to the named roles only | Documented: new functions are executable by `PUBLIC` |
| No other role may create objects in `lookup` or `audit` | Documented recommendation (writable schemas are a risk) |
| The owner of a part created inside a partition function is the partition owner | **NOT VERIFIED** (NV-3) |

### 2.5 `PUBLIC` and the schemas

| Rule | Basis |
|---|---|
| `PUBLIC` has no `CREATE` on any schema; schema `public` is not used | Documented for new databases since version 15; it is removed explicitly anyway |
| `PUBLIC` has no `EXECUTE` on own functions | Documented default must be revoked |
| Default rights (`ALTER DEFAULT PRIVILEGES`) of migration and partition owner give `PUBLIC` nothing | Assumption: the exact form is part of the setup; checked by AT-107 |

### 2.6 Where row-level security is forced

| Layer | Rule | Basis |
|---|---|---|
| Organization tables in `app` | Enabled and forced; the owner (migration) is bound too | Documented: owners bypass unless forced |
| Audit parent tables and every part | Enabled and forced on each part | NV-4 (do the rules of the parent apply to a part?) — **NOT VERIFIED**; design does not rely on it |
| Platform tables | Platform context or a written exception | Present design |
| Function owner | Bypasses, as an exception on the list | Present design |
| Superuser | Always bypasses; never used by a program | Documented |

## 3. ADR-005A (additions): `PROPOSED`, not part of the core

| Addition | Source | State |
|---|---|---|
| S3 operator setup: the database refuses every change of a completed operator account by the command | D-64 | `PROPOSED`, not final |
| Attacked account name and reading records only in the log of the organization; table for counting with a protected hash only | D-60/K-2, K-13 | `PROPOSED` |
| Partition owner and partition maintenance (§2.2 rows) | D-72, D-80 | `APPROVED WITH CONDITIONS`; NV-1 to NV-6 **NOT VERIFIED** until AT-193 |

## 4. Old and new

| Point | Present text | Proposal |
|---|---|---|
| Structure | One record with core and additions | Core (ADR-005) and additions (ADR-005A) |
| Owner of the tables | "Migration owns the tables" (database architecture §3) | Migration owns `app`; partition owner owns `audit` |
| Comparison of rights | "CI compares …" | Local command in M1, CI from M2 |
| Roles | Spread over ADR-005, §3, §3.1 | One table with login, owner, creation, membership |
| `SECURITY DEFINER`, `PUBLIC`, `search_path` | Only in §3.1 for the partition functions | For all definer functions |
| Forced row rules | "Every organization table" | Also every audit table and part |

When the Product Owner accepts the proposal, the present text of ADR-005 is kept as history in the changelog, and `DATABASE_ARCHITECTURE.md` §3 is changed to match. **Nothing of this is done now.**

## 5. To be tried (AT-193)

NV-1 to NV-6 of `DATABASE_ARCHITECTURE.md` §3.2. In addition:

| No. | Point | State |
|---|---|---|
| NV-8 | The migration role can give a function to the function owner only if it can switch to that role | **NOT VERIFIED** |
| NV-9 | `ALTER DEFAULT PRIVILEGES` covers objects created through the definer functions | **NOT VERIFIED** |
| NV-10 | Roles are not contained in a dump of one database; a physical backup contains them | Assumption from general PostgreSQL behavior; matters for restore (ADR-023) |
