# ClassGuard — Security Architecture

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

Threats and remaining risks are in `THREAT_MODEL.md`. This document describes the protection.

## 1. Principles

1. The server does not trust a device, and a device does not trust the network. Each side proves its identity.
2. A stolen server must not be enough to install software on devices.
3. A protection that is not tested does not count.
4. If a security check cannot run, the answer is "no."

## 2. Users

| Topic | Design |
|---|---|
| Password | Argon2id with at least 19 MiB memory, 2 rounds, 1 lane, which is the OWASP minimum [1] (ADR-012); tuned on the real server. At most 4 calculations at once, so sign-in cannot exhaust memory. A sign-in waits at most 2 seconds for a free place. This is a setting with a starting value; it is measured in the foundation and confirmed on the real server before the pilot. The number of waiting sign-ins has an upper limit, which is chosen from the measurement (D-58). If the time or the limit is exceeded, the server is overloaded, and **every** sign-in gets the same 503 (D-52). The list of common passwords is a file with a fixed version that is delivered with the server. In Spring Security this method needs an additional library; it is checked in the foundation. |
| Sign-in | Sign-in name of the organization, address, password (D-05). Operators use a separate route. All refusals of the password step are the same 401 (D-36); the second-factor step is `OPEN`. Refusals because of credentials or the state of the account need equal work. **Overload comes first:** then everybody gets 503, also at a reached limit (D-52). Without overload, a reached limit gives the 401 without a password calculation, equally for known and unknown accounts, so that a blocked attacker cannot keep the calculations busy. This answer is delayed to a similar time as after a calculation. The number of delayed answers is limited; above it, the 401 is given at once. The time can then show that a limit is reached, but not whether an account exists. No answer at sign-in contains `Retry-After`; a change needs a security analysis first. Canonical form: SRS §6.1 (D-43). |
| Password rules | FR-ORG-002/3 holds wherever a password is set: invitation, operator setup, change, reset, recovery. |
| Second factor | Time-based code (TOTP) and 10 recovery codes. A used time step is stored and cannot be used again. The documentation of Spring Security does not name such codes, so own code is expected. Passkeys are planned next, because codes can be stolen by false websites (ADR-011). |
| Session | Checked by Spring Security, stored in an own table. Random value in a cookie with Secure, HttpOnly, and SameSite=Strict; only its hash is stored. Ends after 30 minutes without activity or 12 hours (ADR-010). |
| Cookies | `__Host-cg_user` for users, `__Host-cg_operator` for operators, `__Host-cg_browser` for the known browser. All: Secure, HttpOnly, SameSite=Strict, path `/`, no domain. A **complete** sign-in ends an earlier session of either kind in this browser on the server; a refused or incomplete one ends nothing, and other browsers are not affected (D-55). If both session cookies arrive, both sessions end, both cookies are removed, and the answer is 401 `session_ended`. Sign-in routes never use a session cookie as proof, and the rule for two cookies does not apply to them. Each earlier session is ended in a transaction of its own organization or of the platform. |
| Forged requests | SameSite cookie. Every changing request of the console, also sign-in, needs an `Origin` that is exactly the console address; a missing or different one is refused with 403. Only JSON is accepted; other types get 415. |
| Secrets in links | The secret of an invitation, setup, reset, or recovery link stands only after `#`. The page removes it from the address before any request, keeps it only in memory, and sends it only in a message body. |
| Response headers | Only HTTPS (HSTS), no guessing of content types, no embedding in other pages, referrer only to the own address, no storing of API answers, and a content policy that permits only own scripts and styles |
| Repeated verification | Time of the last code is stored in the session; valid for 5 minutes |
| Guessing | Three counts in the database: account with address, address alone, account over all addresses. A known browser has its own count (FR-IAM-003). All other request limits are in memory (ADR-014). |
| Without second factor | Only in the separate test build (§2.2). Production has no way around the second factor. |

**Operator access.** The first operator is created on the server command line (FR-IAM-008). An existing operator who lost password or second factor has no way back yet: `DEFERRED` (D-57), variants in `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md`. Operators cannot read devices or users of customers through the application. A person with full server access could still read the database. This cannot be prevented, only limited and made visible.

**Password reset (D-21).** An owner starts it for a colleague. The link alone does not replace the second factor. If password and second factor of one account are reset within 7 days, the second reset waits 24 hours and can be stopped.

**Recovery by the operator (D-20).** Only the lost credential is replaced; the other one stays necessary. The contact is recorded in advance. The waiting time is 24 hours, or 72 hours for an only owner or if both credentials are lost. A suspension or an outage of more than 1 hour starts it again. All users of the organization see the notice.

**Remaining risk:** some trust in the operator stays necessary. An attacker with an owner account can stop every recovery (D-24 is `OPEN`).

### 2.1 Known browser

A known browser only gets an own failure count, so that an attacker cannot lock out the real user (D-23, D-42). **It is not a sign-in and not a replacement for the second factor.**

| Topic | Rule |
|---|---|
| Creation | After a complete sign-in with password and second factor |
| Value | At least 128 random bits in the cookie `__Host-cg_browser`; valid for 90 days |
| Server | Stores only a hash, bound to the account. Several accounts in one browser have independent values in the same cookie. An ended value is never registered again. |
| Decision | Only the record on the server counts. Without a valid record, the cookie has no effect. |
| Later complete sign-in | Creates a new value for this account and deletes its earlier record in this browser. **The end does not change:** 90 days after the browser became known (D-51). |
| Sign-out | The session ends on the server; the known browser stays |
| Password changed or reset | All known browsers of the account end when the new password is set |
| Second factor replaced or reset | All end when the change takes effect |
| Recovery completed (FR-IAM-006) | All end. For operators, recovery is `DEFERRED` (D-57). |
| Suspicious activity: the own limit of 5 failures in 15 minutes is reached, password and second factor together (D-50) | This known browser ends. At that moment a waiting time of 15 minutes starts for the account and the present address. |
| Effect of an end | The record is deleted on the server at once, and the end is recorded with its reason. The browser is treated like every unknown one. |
| New check | Only the next complete sign-in, with password and second factor, makes the browser known again |
| Never | In an address, a log, an audit record, or readable by page scripts |

In the separate test build, a complete sign-in is the password step alone.

### 2.2 Separate test build

The foundation and the slice have no second factor yet. Therefore a separate program exists only for tests (D-44).

| Rule | Check |
|---|---|
| The normal program contains no code, setting, or command that omits the second factor | AT-004 in every build |
| The bypass is an own build part, and its file name contains `insecure-test` | The local test command, from M2 also CI, refuses it in a release |
| It starts only with a database that has the test mark. The administrator sets the mark once at the setup; all accounts can only read it. A database without a mark is a normal one. | AT-004 |
| The normal program and its commands refuse a database with this mark. The test build contains its own versions of the commands for migration, retention, and operator, which accept only a database with the mark. | AT-004 |
| It listens only on the own computer or on one configured private address, never on all addresses or a public one | AT-004 |
| The test network has no path from the internet, also no forwarding. The program cannot detect this, so it is a rule for the person who runs it. | Review |
| Only invented data and own test devices; it shows a permanent warning | Review |

Until the second factor is built, no normal program can open a session. Production is therefore impossible before that point.

## 3. Devices

| Topic | Design |
|---|---|
| Identity | One ECDSA P-256 key per device, created on the device |
| Proof | TLS connection with this key; fingerprint check on every request |
| Validity | 90 days; renewal after 30 days |
| Renewal | The old key authenticates the request, and the new key signs it as well, to prove possession (FR-AGENT-004/4) |
| Revocation | State in the database; effective on the next request. No revocation list is needed. |
| Copies | Counter, start identifier, and use of a replaced key. Limits: SRS §10. |

## 4. Tasks

| Rule | Enforced by |
|---|---|
| Only three types: collect inventory, update agent, retire. Policies contain only defined settings. | Fixed list in the OpenAPI file, checked by server **and** agent |
| Only known fields with limited values | The server refuses every unknown field. The agent refuses them inside tasks and signed descriptions (except fields that the description marks as optional), but ignores them in the frame of an answer, so that a new server does not cut off old agents (AR-07). |
| Only for this device and only once | Device and task identity, stored results |
| Only for a limited time | Remaining lifetime |
| Updates only with offline signature | Agent checks the signature itself |

**If the server is taken over,** an attacker could change policies within the permitted settings, request inventory, retire devices, and read stored data. The attacker could **not** run programs through a task and could not install own software. This is the most important property of the design.

## 5. Update signing

- A signed description contains version, system, processor type, size, checksum, and earliest permitted version. The signature method is Ed25519 (ADR-019).
- The signing key is created and used only on a separate computer that is not on the network. The server has only public keys.
- Agents contain two public keys: one in use and one reserve, stored in another place. If the first is **lost**, the reserve signs an agent with new keys. If it is **stolen**, this is not enough: a statement signed by the reserve key must end the first key, and jumps in version numbers must be limited (AR-17). The requirement and the permitted step are not decided (AT-118, before the pilot), but the format must be in the first released agent.
- CI creates packages but cannot sign them for release. The developer compares the checksum of a second, independent build before signing.
- Windows files also need a trusted certificate signature, which has another purpose: Windows accepts the installer.

## 6. Keys and secrets

| Secret | Place | Replacement |
|---|---|---|
| Update signing keys (2) | Offline, two separate places | New agent version signed with the other key |
| Windows signing key | Hardware token or signing service | According to the provider |
| Linux package key | Offline, **separate** from the update keys | New key distributed by an update |
| Field encryption key (second factors) | File on the server, readable only by the service | Stored values are encrypted again |
| Key for the hashes of failed sign-ins | File on the server, readable only by the service | New key; the counts start again |
| Database access | One secret for each account, readable only by its system user. A local sign-in without a password needs an additional library in Java. Local development: §6.2 (D-93). | Depends on D-35 |
| TLS keys of the server | Server | Automatic |
| Archive access of the server | Server; may add, and may read the audit values; may not change or delete | New access data |
| Backup private key | Offline | New key for new backups |
| Device keys | Device | Automatic every 30 days |

**Never** in source code, logs, tickets, or AI prompts.

### 6.1 Local test TLS (D-86, D-90, D-91)

`APPROVED WITH CONDITIONS`; nothing is built. Only for the isolated development and test environment.

| Point | Rule |
|---|---|
| Lifecycle | For each local start or test run, the local command creates a new test authority (key and certificate) and a server key and certificate signed by it. They go into a new private temporary directory of the user outside the repository (mode 700). Short validity; proposal: at most one day. |
| End | The directory is removed when the run ends. A directory left by a crash is removed at the next start. Nothing is kept or backed up. |
| Trust | The certificate is never added to the trust store of the system, of the Java runtime, or of a browser. |
| Test client | Trusts only the certificate of this run, given to it explicitly; checks the name; there is no switch that disables checks. |
| Transport | HTTPS is the only transport, also for `/health`. No plain port, no redirect, no fallback to HTTP when TLS fails. |
| Limits | Never a production authority; the key never in the repository (D-79). The tool (`keytool` of the Java runtime) was an assumption; **part 1 uses `openssl`** (`server/scripts/run-local.sh`, test helper `TestMaterial`), because Spring reads PEM files without a keystore password. The key of the test authority is deleted right after signing. |

### 6.2 Local database secrets (D-93)

`APPROVED WITH CONDITIONS`; nothing is built; only local development.

| Point | Rule |
|---|---|
| Accounts | One random secret per account: administrator, migration, application, partition maintenance; retention and operator command when they are built |
| Place | Private directory of the user outside the repository; proposal: `~/.config/classguard/local-secrets/`, directory 700, files 600 |
| Creation | By a local command, without the value in a command argument or the shell history; no default value |
| Use | Administrator: only the first start of the container and the one-time setup. Server: application file only. Liquibase program: migration file only. Partition program: its own file |
| Docker Compose | Gets the path, never the value; database port only on `127.0.0.1` |
| Logs and git | Never; errors name the key, not the value; the directory is outside the repository |
| Backup | Left out of the document archive (D-97); if lost, the local database is reset and new secrets are made |
| Trials L-1 to L-3 | Run on 2026-12-24 (D-102) with fake random secrets; evidence: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md` §5. Valid only for image `postgres:18.7` (digest `sha256:5bf055c7e002…`), Docker Engine 29.1.5, Compose 5.0.1, without user namespace remapping. Earlier state: NOT VERIFIED. |
| L-1 | **Behaved as expected:** the image set the administrator password from `POSTGRES_PASSWORD_FILE`; sign-in with it worked; a wrong password was refused |
| L-2 | **Behavior recorded:** the file keeps host owner 1000:1000 and mode 600 inside the container (bind mount; a Compose file secret is also a bind mount). The container user `postgres` (uid 999) **cannot** read it; root can. The first start still worked with the default container user and with the container run as the host user. |
| L-3 | **Behaved as expected:** inside the container, local and loopback connections need no password (`trust`); connections from the host need the password (`scram-sha-256`) |
| Consequences (proposed, not decided) | Anyone who can run Docker commands can sign in as administrator inside the container; this is the same power as `docker` group membership, which is root-like (assumption). The server and Liquibase read their secret from their file, not from an environment variable, because the environment of a process is readable by the same user (seen in the trial). |
| Secret-file rule (`APPROVED WITH CONDITIONS`, D-105; earlier `PROPOSED`) | The server and Liquibase read their secret from their own file. A secret is never given as an environment variable or a command argument, and never appears in a log, an error message, or Docker metadata. Secret files are outside the repository, owned by the system user of their program, mode 600 in a directory with mode 700. The evidence covers only `postgres:18.7` and Docker 29.1.5; for another image or runtime it is tried again. |
| Start checks of secret files (`APPROVED`, D-113) | For the server and Liquibase: the start is refused if the file, or its directory, gives any right to group or others; if the owner of the file is not the user that runs the program; or if the file or directory is reached through a symlink. No exception for root. Delivery into the PostgreSQL container is outside this rule and is decided with part 3. Not built; no test has run (AT-196). |
| Administrator file lifecycle (`APPROVED WITH CONDITIONS`, D-106; earlier `PROPOSED`) | The administrator file is **not** removed automatically after the first start. It is removed only under an approved lifecycle and recovery process. Its permission and owner are controlled. Whether it belongs to a backup is a separate security decision; a secret is never backed up in plaintext. Nothing is built. |
| **NOT VERIFIED** | Delivery of the secret files to the server and to Liquibase (part 2); other image versions; rootless Docker or user namespace remapping |

## 7. Tenant isolation

Program, database rules, and relations (`DATABASE_ARCHITECTURE.md` §3). These layers protect against errors, not against a taken-over server process. The isolation test is generated from the list of routes, so a new route without a test fails the build.

## 8. Input and abuse

- Size limits come before decoding, and unknown fields are refused.
- SQL uses parameters only. The console inserts device values only as text.
- CSV values that start with `=`, `+`, `-`, `@`, tab, or line break receive a leading apostrophe.
- Sign-in failures are counted in the database. Request limits per user and device are kept in memory (ADR-014). The address comes from the direct connection, never from a request header, because no proxy is placed in front.
- Protection against forged requests: same-site cookie and check of the origin, also against other names of the same domain (AT-101).

## 9. Audit

Decision: ADR-015.

- The record is written in the same transaction as the action. If it fails, the action fails.
- **A refusal is written in its own transaction,** because the refused action is rolled back (AR-16).
- Each organization has its own chain, and platform events have another. Each record contains the SHA-256 value of its content and of the record before it.
- At least once per hour the server saves the last values outside. Every day it checks all chains **and compares them with every value saved outside** whose record still exists.
- Owners can see and copy the present value of their own chain.
- The creation of an organization is recorded in its own chain and in the platform chain, in one transaction. Fields and excluded secrets: SRS §7.5 (D-47).
- For an unknown organization or account, or a wrong form, a sign-in record contains only reason, network address, and request number (D-54).
- **Repeated blocked sign-ins** stand in a summary; number of records, reserve, and behavior with full storage: FR-AUD-004 and ADR-015 (`PROPOSED`, D-60).
- **Reading the log** is recorded once per user and hour, before the first content is shown (FR-AUD-003/4).
- Retention and restore write a record with the last removed or lost position.
- Start and stop of an agent release are also recorded in each affected organization.

**Limit:** records after the last outside value can be changed without detection. The operator controls check and storage; only a value copied by an owner is independent of the operator.

## 10. Encryption at rest

The server disk is encrypted, by the hosting provider or with manual unlocking after a restart. Second-factor secrets are additionally encrypted in the database. Backups and the log archive are encrypted for an offline key before transfer. Tokens and sessions exist only as hashes.

## 11. Requirements for the outside review

The review (NFR-SEC-009) covers the agent protocol, enrollment and credentials, update and launcher, isolation layers, recovery, and the server command line.

## Source

[1] OWASP Password Storage Cheat Sheet: https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html (accessed 2026-12-24)
