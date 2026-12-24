# ClassGuard — Security Review Findings

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | `PROPOSED`; nothing here is approved |

## 1. Method

- An independent AI reviewer read the documents without knowing the author's opinion. It is **not** a replacement for the outside review by a person (NFR-SEC-009).
- The author checked the reviewer's key claims against the texts and changed some proposals.
- Database and TLS behavior was tested with PostgreSQL 18.1 and Go 1.26.0 in a temporary place outside the project.

**Evidence:** "Tested" was shown in an experiment. "Text" follows from the documents. "Inferred" needs a test on a real system.

| Severity | Number |
|---|---|
| Critical | 1 |
| High | 13 |
| Medium | 13 |
| Low | 3 |
| **Total** | 30 |

**Conclusion:** the basic structure is sound. Several protections do not work as described. All corrections are possible without a new structure.

## 2. The twelve questions

| No. | Question | Answer | Findings |
|---|---|---|---|
| 1 | Revocation and time limits | Immediate refusal at the server works. The formulated limit and the waiting times are wrong. | AR-07, AR-12, AR-21, AR-26 |
| 2 | Backup and restore | **Does not work as designed.** | AR-01, AR-02, AR-03, AR-04, AR-22, AR-30 |
| 3 | Firewall and settings | **Not safe as designed.** | AR-08, AR-09, AR-20, AR-24 |
| 4 | E-mail addresses and organizations | **The earlier proposal (F-01) is wrong.** Use an organization name at sign-in. | AR-11, AR-29 |
| 5 | Device key renewal | Interrupted renewal is safe. A stolen, older key is a gap. | AR-05, AR-22 |
| 6 | Row-level security | Good second protection, but the accounts must be redesigned. | AR-03, AR-06, AR-23, AR-27, AR-29 |
| 7 | Connection pooling | Safe if the organization is set only inside a transaction. This was tested. | AR-06, AR-27 |
| 8 | Agent rights | High rights are stated openly, but the restriction is not worked out. | AR-13, AR-23, AR-28 |
| 9 | Update, return, and signing keys | Return to the earlier version is sound; state files, key loss, and small groups are not. | AR-14, AR-17, AR-18, AR-19 |
| 10 | Audit chain | Finds simple changes only. | AR-15, AR-16, AR-30 |
| 11 | Recovery of access | **Can be abused by the operator.** | AR-10, AR-26 |
| 12 | Platform operator | Cannot read customer data through the application. Recovery, releases, and server access remain. | AR-10, AR-25 |

## 3. Findings

### AR-01: Restored server cannot authenticate users

| Field | Content |
|---|---|
| Severity | **Critical** |
| Evidence | Text |
| Requirements | NFR-REL-002, FR-IAM-002 |
| Components | P-HOST, B-IAM, B-CLI |
| Scenario | The key that encrypts second-factor secrets exists only on the server and is in no backup plan. After loss of the server, nobody can sign in with an existing factor. Configuration, own TLS files, and agent packages are missing as well. |
| Correction | Define a complete backup set. The field key is encrypted for the offline backup key. |
| Test | AT-102 |

### AR-02: Restore brings back ended access

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text |
| Requirements | NFR-REL-002, FR-DEV-004, FR-DEV-001 |
| Components | B-CLI, B-STORE, P-HOST |
| Scenario | The security journal lists only revocations, user changes, and cancelled tokens. Used tokens, renewed keys, suspensions, stopped releases, recovery objections, and sessions return to the earlier state. An entry that waits locally is lost with the server. |
| Correction | Replace the self-made journal by continuous archiving of the database log outside the server, with at most 5 minutes of possible loss. After every restore: end sessions, links, tokens, and recoveries; stop releases; start a new restore generation. |
| Test | AT-103, AT-104 |

### AR-03: Backup fails or is empty

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Tested |
| Requirements | NFR-REL-002, NFR-SEC-010 |
| Components | P-HOST, B-STORE |
| Scenario | With forced row rules, `pg_dump` of the table owner stops with an error. With the option `--enable-row-security` it ends normally, but the table contains **no rows**. No backup account is defined. |
| Correction | Physical backup with a separate backup account. Every backup is checked by restoring it and comparing row numbers. |
| Test | AT-108 |

### AR-04: Policy version is not unique

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text and inferred |
| Requirements | FR-POL-003 |
| Components | B-POLICY, A-SYNC |
| Scenario | After a restore, a new version 6 can differ from the version 6 that devices already have. They report "6" and receive nothing. A change of group membership has no own version either. |
| Correction | Compare a checksum of the effective settings instead of a version number. |
| Test | AT-105 |

### AR-05: Copied key avoids copy detection by renewal

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Inferred |
| Requirements | FR-DEV-003, FR-AGENT-004 |
| Components | B-MON, B-DEVICE, A-CONN |
| Scenario | A thief copies a key older than 30 days and renews it first. The real computer then gets 401 and looks revoked, while the thief is shown as the real device. No alarm occurs. |
| Correction | Use of a replaced key after its successor was used means "suspected copy": stop tasks for both and show an alert. |
| Test | AT-106 |

### AR-06: Database accounts do not work as described

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Tested |
| Requirements | FR-ORG-004, FR-IAM-001, FR-ORG-005, FR-MON-002 |
| Components | B-STORE, B-JOBS, B-IAM |
| Scenario | Sessions, tokens, invitations, and recoveries are also read before the organization is known, but only three exceptions exist. A function owned by the table owner returns nothing under forced rules (tested). Operators have no organization and are invisible. The platform account cannot do the listed jobs. |
| Correction | List all early lookups. A separate role without login owns these functions and may bypass row rules. Operators get an own table. Jobs run per organization. CI fails for every function, view, or role that is not listed. |
| Test | AT-107 |

### AR-07: New server fields can cut off all agents

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text |
| Requirements | NFR-MAINT-004, FR-AGENT-006 |
| Components | A-SYNC, B-HTTP, B-RELEASE |
| Scenario | The server may add fields, but the agent refuses unknown fields. After such a change, agents receive no tasks and no updates. A device that was offline for two versions may never return. |
| Correction | The agent ignores unknown fields in the message frame but refuses unknown task types and task fields. Heartbeat and update stay supported for every agent whose credential is still valid. |
| Test | AT-109 |

### AR-08: Firewall can still lock out administrators

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text; partly verified |
| Requirements | FR-POL-004, FR-POL-005 |
| Components | A-POLICY, A-OS |
| Scenario | Ubuntu 24.04 can start SSH through `ssh.socket`; a check of the SSH service alone can miss it. SSH may use another port, or a rule may allow another address only. Remote desktop and file sharing are ignored. Turning on `ufw` can end sessions even with a permitting rule. Windows is not covered. |
| Correction | Check real listening ports against the rules. If remote access would be blocked, change nothing and report the port. Windows gets the same check, including remote desktop. |
| Test | AT-110 |

### AR-09: Reversal restores the wrong value

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text |
| Requirements | FR-POL-004, FR-POL-005, FR-DEV-005 |
| Components | A-POLICY, A-LOCAL |
| Scenario | The firewall is already on, so nothing is saved. A user turns it off, and the correction saves "off" as the earlier value. The end of the policy then switches the firewall **off**. The hourly check can also set a reversed value again. |
| Correction | Save the original value once, when management of a setting begins, and never overwrite it. Keep failed versions in the state. |
| Test | AT-111 |

### AR-10: Recovery can be abused and is incomplete

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text and inferred |
| Requirements | FR-IAM-006, FR-IAM-003 |
| Components | B-IAM, B-ORG, W-CONSOLE |
| Scenario | The operator can suspend an organization, so that no owner sees the notice, wait 24 hours, and complete a recovery. The only owner of an organization cannot see the notice at all. No interface delivers the recovery link. A forgotten password has no solution. |
| Correction | The waiting time stops during suspension. The operator names a contact outside the system, and the reason is recorded. The link is shown once to the operator. Add password reset with the same protection. |
| Test | AT-010, AT-112 |

### AR-11: An organization can occupy foreign e-mail addresses

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text |
| Requirements | FR-ORG-002, FR-IAM-001 |
| Components | B-IAM, B-ORG |
| Scenario | The owner receives the invitation link. An owner can invite a foreign address, open the link, and block this address on the whole platform. A conflict also shows that the address exists. |
| Correction | Withdraw the F-01 proposal. Addresses are unique **within** an organization. Sign-in asks for organization name, address, and password. Operators use a separate sign-in. |
| Test | AT-114 |

### AR-12: Devices are shown offline after a server failure

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text (calculated) |
| Requirements | FR-MON-002, NFR-SCALE-002, FR-AGENT-005 |
| Components | B-MON, B-JOBS, A-SYNC |
| Scenario | Agents wait up to 5 minutes, but the server judges after 3. After a 10-minute failure many devices are wrongly shown as offline. Waiting time plus a spread of 10 minutes can reach 15 minutes; 10 are allowed. |
| Correction | Longest waiting time 2 minutes, spread at most 5 minutes, and no judgment in the first 8 minutes after a start. |
| Test | AT-059, AT-093 |

### AR-13: Service restrictions conflict with agent tasks

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Inferred |
| Requirements | FR-DEV-005, FR-AGENT-010, NFR-SEC-007 |
| Components | A-OS, A-LOCAL, A-LAUNCH |
| Scenario | `ufw`, desktop settings, and removal need write access to system areas. An agent that stops its own service also stops its removal. The launcher is not a security boundary, because it uses the same account. |
| Correction | Write the exact list of paths and rights. Removal runs as a separate one-time system unit. Correct the description of the launcher. |
| Test | AT-031, AT-066, AT-085 |

### AR-14: Failed update can damage identity and policy

| Field | Content |
|---|---|
| Severity | **High** |
| Evidence | Text |
| Requirements | FR-AGENT-008 |
| Components | A-UPDATE, A-LAUNCH, A-LOCAL |
| Scenario | A new version changes the format of its files and then fails. The earlier version cannot read them. |
| Correction | Copy the state before the trial and restore it on return. No key renewal during a trial. |
| Test | AT-116 |

### AR-15: Audit protection is overstated

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Text |
| Requirements | FR-AUD-002 |
| Components | B-AUDIT, P-HOST |
| Scenario | The daily check writes a value but does not compare it with earlier external values. A completely recalculated chain, or a removed end, is not found. The operator controls check and storage. |
| Correction | Compare with all external values every day. Owners can see and save the current value. Retention limits and restores become records in the chain. |
| Test | AT-073, AT-117 |

### AR-16: Refused actions may leave no record

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Inferred |
| Requirements | FR-AUD-001 |
| Components | B-AUDIT, B-HTTP |
| Scenario | A refused change is rolled back together with its record. Permission refusals happen before a transaction begins. |
| Correction | Write refusals in an own transaction. |
| Test | AT-070 |

### AR-17: Reserve key does not stop a thief

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Text |
| Requirements | FR-AGENT-008, NFR-SEC-004 |
| Components | P-SIGN, A-UPDATE |
| Scenario | With a stolen key, an attacker can sign a very high version with own keys. Real repairs are then "older." The Linux repository key is stored with the update keys. |
| Correction | A statement signed by the reserve key ends the first key. Limit jumps in version numbers. Store the keys separately and practice the change. |
| Test | AT-118 |

### AR-18: Linux repository is a second update path

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Inferred |
| Requirements | FR-AGENT-009 |
| Components | A-UPDATE, P-HOST |
| Scenario | A normal system update can install an agent version that was stopped in the release stages. |
| Correction | No permanent repository on devices. The package contains the launcher and a first version only. |
| Test | AT-119 |

### AR-19: Automatic stop does not work for small groups

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Text (calculated) |
| Requirements | FR-AGENT-009 |
| Components | B-RELEASE |
| Scenario | With 20 devices the first stage has one device, but two failures are needed. A server failure can be counted as a bad version. |
| Correction | Stop at the first failure if a stage has fewer than 40 devices. Count "server not reachable" separately. |
| Test | AT-120 |

### AR-20: Connection check can confirm too early

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Inferred |
| Requirements | FR-POL-005 |
| Components | A-POLICY, A-CONN |
| Scenario | A heartbeat over an open connection succeeds although new connections are blocked. |
| Correction | Use a new name lookup and a new connection for confirmation. |
| Test | AT-068 |

### AR-21: Revocation limit is formulated wrongly

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Text |
| Requirements | FR-DEV-004 |
| Components | B-DEVICE, A-SYNC |
| Scenario | The server refuses at once, but a waiting agent may ask later than 60 seconds. |
| Correction | Requirement: every request after the revocation is refused. The change of the heartbeat interval (F-09) is not needed. |
| Test | AT-028 |

### AR-22: Restore can lock out renewed devices

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Text |
| Requirements | NFR-REL-002, FR-AGENT-004 |
| Components | A-CONN, B-CLI |
| Scenario | If the server answers 401 during the restore, agents use their only attempt with the earlier key. |
| Correction | Answer 503 during a restore. After a refusal, agents try both keys once per hour for 7 days. |
| Test | AT-103 |

### AR-23: One server process holds all database rights

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Inferred |
| Requirements | FR-ORG-004, FR-AUD-002 |
| Components | B-STORE, B-JOBS, P-HOST |
| Scenario | After a break-in into the process, the attacker can choose every organization and use the account for deletion. The "three independent layers" protect against errors, not against a taken-over process. |
| Correction | Migration, backup, and retention use other system accounts and separate programs. Correct the claim. |
| Test | AT-121 |

### AR-24: Screen lock can be shown wrongly as "on"

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Inferred |
| Requirements | FR-INV-002 |
| Components | A-INV, A-OS |
| Scenario | A user can switch off the own lock while the system default stays on. |
| Correction | Report "on" only if the system setting is locked against changes; otherwise "unknown." |
| Test | AT-054 |

### AR-25: Owners do not see agent releases

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Inferred |
| Requirements | FR-AUD-003, FR-AGENT-009 |
| Components | B-RELEASE, B-AUDIT |
| Scenario | The operator changes software on customer devices, but the record is only in the platform log. |
| Correction | One record in each affected organization. |
| Test | AT-122 |

### AR-26: Sign-in limits can lock out administrators

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Text |
| Requirements | FR-IAM-003, NFR-SEC-005 |
| Components | B-IAM, B-HTTP |
| Scenario | Anyone can lock a known account with five wrong attempts per 15 minutes. Five mistakes in one school block all administrators behind the same address. |
| Correction | Limit account and address together. Higher limits for the address alone. A known browser gets an own count. |
| Test | AT-083, AT-113 |

### AR-27: Row rules have gaps

| Field | Content |
|---|---|
| Severity | **Medium** |
| Evidence | Tested |
| Requirements | FR-ORG-004 |
| Components | B-STORE, P-CI |
| Scenario | A setting for the whole connection stays active for the next request. `TRUNCATE` ignores the rules. A normal view shows all rows if the owner is not subject to the rules. A simple foreign key accepts a foreign device. |
| Correction | Set the organization only inside a transaction. No `TRUNCATE` right. Views use the rights of the caller. Relations always contain the organization. CI checks all four. |
| Test | AT-020, AT-107 |

### AR-28: Normal users cannot read the status file

| Field | Content |
|---|---|
| Severity | **Low** |
| Evidence | Text |
| Requirements | FR-AGENT-011 |
| Components | A-LOCAL |
| Scenario | The file is in a directory for root only. |
| Correction | Place it in a public directory. |
| Test | AT-051 |

### AR-29: Answer times may reveal foreign identifiers

| Field | Content |
|---|---|
| Severity | **Low** |
| Evidence | Inferred |
| Requirements | FR-ORG-004 |
| Components | B-STORE |
| Scenario | Only a really foreign identifier causes an additional record. |
| Correction | Measure the difference, and write the record after the answer. |
| Test | AT-020 |

### AR-30: Storage rules contradict each other

| Field | Content |
|---|---|
| Severity | **Low** |
| Evidence | Text |
| Requirements | NFR-PRIV-002, FR-AUD-002 |
| Components | P-HOST |
| Scenario | Storage shall not permit deletion, but backups end after 35 days. The lifetime of audit values is not defined. |
| Correction | Automatic expiry by the storage itself. Audit values are kept longer than audit records. |
| Test | AT-094 |

## 4. What withstood the review

| Point | Evidence |
|---|---|
| A revoked device is refused at once, also on a resumed TLS connection | Tested |
| Console and agent can use one port with different certificate rules | Tested |
| Organization set inside a transaction does not reach the next request | Tested |
| Without an organization, no row is visible | Tested |
| Foreign keys with organization refuse foreign devices | Tested |
| A break-in into the server alone does not permit an own agent version | Text |
| A lost answer during enrollment creates no second device | Text |
| Interrupted key renewal keeps a working key | Text |
| The operator cannot add users to an existing organization | Text |
| Two owners cannot remove each other at the same time | Text |

## 5. Limits

The proposed corrections were not tested. AR-05, 13, 16, 18, 20, 23, 24, 25, and 29 are based on inference.
