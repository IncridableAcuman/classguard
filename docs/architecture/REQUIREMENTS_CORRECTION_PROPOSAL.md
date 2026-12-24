# ClassGuard — Requirements Correction Proposal

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | `PROPOSED`; nothing here is approved |

**No Phase 01 or Phase 02 document was changed.** All changes need Product Owner approval. "Current text" was checked by script and exists in the named file.

## 1. The 11 findings from Phase 03

| Finding | SRS | User story | Acceptance test | Architecture | Result of the review |
|---|---|---|---|---|---|
| F-01 | Yes | — | Yes | Yes | **Replaced by AR-11.** The earlier proposal is withdrawn. |
| F-02 | Yes | — | — | Yes | Confirmed; extended by AR-04 |
| F-03 | Yes | — | AT-066 already covers it | — | Confirmed |
| F-04 | Yes | — | Yes, AT-110 | Yes | Confirmed; the proposal was not sufficient (AR-08) |
| F-05 | Yes, API | — | AT-041 already covers it | — | Confirmed |
| F-06 | Yes | — | Yes | Yes | Confirmed; larger than described (AR-01 to AR-03) |
| F-07 | Yes | — | Yes | Yes | Confirmed; extended by AR-22 |
| F-08 | Yes | — | — | — | Confirmed |
| F-09 | Yes, other text | — | AT-028 | Yes | **Replaced by AR-21.** Only the wording must change; FR-MON-001 and AT-057 stay. |
| F-10 | Yes | — | — | — | Confirmed |
| F-11 | — | — | Yes, AT-101 | — | Confirmed |

## 2. Changes to Phase 02 documents

Paths are below `docs/`.

| ID | File | Section | Source | Current text | Proposed text |
|---|---|---|---|---|---|
| CR-01 | `requirements/SRS.md` | FR-IAM-001, Description | AR-11 | sign in with e-mail address and password. | sign in with organization name, e-mail address, and password. Platform Operators use a separate sign-in. |
| CR-02 | `requirements/SRS.md` | FR-IAM-002, Description | F-10 | this may be switched off on the developer's own test system only. | a separate test build may omit this. A normal build has no such setting. |
| CR-03 | `requirements/SRS.md` | FR-IAM-003, Main flow | AR-26 | The system counts failures per account and per network address. | The system counts failures for each combination of account and address, with higher limits for the address alone. A known browser has an own count. |
| CR-04 | `requirements/SRS.md` | FR-IAM-006, Description | AR-10 | A user who lost the second factor can regain access | A user who lost the second factor or the password can regain access |
| CR-05 | `requirements/SRS.md` | FR-IAM-006, Criterion 1 | AR-10 | An operator-started recovery cannot be completed before 24 hours have passed. | An operator-started recovery cannot be completed before 24 hours without suspension have passed. |
| CR-06 | `requirements/SRS.md` | §3.1, after FR-IAM-008 | AR-10 | (new) | New FR-IAM-009 "Reset a password" (MUST): an owner can start a reset for another user; the only owner uses FR-IAM-006. The link works once and for 1 hour, all sessions end, and the second factor stays necessary. |
| CR-07 | `requirements/SRS.md` | FR-ORG-002, Alternative flow | AR-11, F-01 | Address already active in this organization: 409. | Address already active in this organization: 409. The same address in another organization is independent and causes no message. |
| CR-08 | `requirements/SRS.md` | FR-DEV-003, Main flow | AR-05 | Contradicting values mark the device as "suspected copy." | Contradicting values, or use of a replaced key after its successor was used, mark the device as "suspected copy." |
| CR-09 | `requirements/SRS.md` | FR-DEV-004, Criterion 1 | AR-21, F-09 | The next request of the device is refused with 401, at most 60 seconds after the revocation. | Every request that arrives after the revocation is refused with 401. |
| CR-10 | `requirements/SRS.md` | FR-AGENT-004, Alternative flow | AR-22, F-07 | Renewal is interrupted: the old credential still works. | Renewal is interrupted: the old credential still works. The agent keeps the earlier key for 7 days and tries both keys once per hour after a refusal. |
| CR-11 | `requirements/SRS.md` | FR-AGENT-005, Main flow | AR-12 | then doubles the time up to 5 minutes, with random variation. | then doubles the time up to 2 minutes, with random variation. |
| CR-12 | `requirements/SRS.md` | FR-AGENT-006, Alternative flow | AR-07 | Unknown type, invalid content, or expired task: the agent refuses it and reports the reason. | Unknown type, invalid content, or expired task: the agent refuses it and reports the reason. Unknown fields outside the tasks are ignored. |
| CR-13 | `requirements/SRS.md` | FR-AGENT-008, Criterion 4 | AR-14 | The credential and the applied policy survive an update. | The credential and the applied policy survive an update and also a return to the earlier version. |
| CR-14 | `requirements/SRS.md` | FR-AGENT-009, Criterion 2 | AR-19 | The release stops automatically when 2 devices or 5% of the stage have failed, whichever is larger. | The release stops automatically at the first failure in stages below 40 devices, otherwise at 5%. "Server not reachable" is counted separately. |
| CR-15 | `requirements/SRS.md` | FR-MON-002, Criterion 4 | AR-12 | A failure of the server itself does not create an offline event for every device. | A failure of the server itself creates no offline event for devices that return within 8 minutes. |
| CR-16 | `requirements/SRS.md` | FR-POL-002, Main flow | F-02, AR-04 | 4. The system creates tasks. | 4. The effective settings of the devices change; each device receives them with its next heartbeat. |
| CR-17 | `requirements/SRS.md` | FR-POL-003, Main flow | AR-04 | The heartbeat contains the policy version in effect. | The heartbeat contains a checksum of the settings in effect. |
| CR-18 | `requirements/SRS.md` | FR-POL-004, Main flow | AR-09 | 1. Save the earlier value. | 1. Save the original value once, when management of the setting begins. |
| CR-19 | `requirements/SRS.md` | FR-POL-004, Criterion 1 | F-03 | Each device shows pending, applied, failed, or not supported, with version and time. | Each device shows pending, applied, failed, or not supported, with version, time, and reason, for example "restart needed." |
| CR-20 | `requirements/SRS.md` | FR-POL-005, Acceptance criteria | AR-08, F-04, AR-20 | If a firewall change cuts the agent's connection, it is reversed within 6 minutes without a visit. | If a firewall change prevents a new connection of the agent, it is reversed within 6 minutes without a visit. New criterion: the firewall is not turned on if an active remote access would be blocked; the reason names the port. |
| CR-21 | `requirements/SRS.md` | FR-INV-002, Criterion 2 | AR-24 | An unreadable state is shown as unknown and never as on. | A state that is unreadable or can be changed unnoticed by the user is shown as unknown and never as on. |
| CR-22 | `requirements/SRS.md` | FR-AUD-002, Main flow | AR-15 | A daily check verifies the chain and saves the latest value outside the database. | A daily check verifies the chain, compares it with all values saved outside, and saves the latest value there. Owners can see the current value. |
| CR-23 | `requirements/SRS.md` | FR-AUD-003, Criterion 4 | AR-25 | Owners see actions of the Platform Operator that concern their organization. | Owners see actions of the Platform Operator that concern their organization, including agent releases for their devices. |
| CR-24 | `requirements/SRS.md` | §6.2, POST /api/v1/session | AR-11 | \| `email`, `password` \| `nextStep` | \| `organization`, `email`, `password` \| `nextStep` |
| CR-25 | `requirements/SRS.md` | §6.2, recovery | AR-10 | \| `ownerEmail`, `reason` \| `recoveryId`, `earliestCompletion` \| | \| `ownerEmail`, `reason`, `verifiedContact` \| `recoveryId`, `earliestCompletion`, `link` (once) \| |
| CR-26 | `requirements/SRS.md` | §6.5, heartbeat | AR-04 | `counter`, `startId`, `agentVersion`, `policyVersion`, `keyProtection` | `counter`, `startId`, `agentVersion`, `policyChecksum`, `keyProtection` |
| CR-27 | `requirements/SRS.md` | §6.5, credential | F-05 | \| `newPublicKey` \| credential, `expiresAt` \| | \| `newPublicKey`, `proof` \| credential, `expiresAt` \| |
| CR-28 | `requirements/SRS.md` | §7.1, DeviceHeartbeat | F-08 | Latest state stays; single entries 7 days | Only the latest state is stored |
| CR-29 | `requirements/SRS.md` | §8, NFR-REL-002 | AR-01, AR-02, AR-03, F-06 | One backup per day. At most 24 hours of data are lost, and restoring takes at most 4 hours. | Daily base backup and continuous log archiving outside the server, including all keys and settings. At most 5 minutes of data are lost, and restoring takes at most 4 hours. Ended access stays ended, except for this period. |
| CR-30 | `requirements/SRS.md` | §8, NFR-REL-002, Verified when | AR-22 | devices reconnect without a new enrollment. | devices enrolled before the lost period reconnect without a new enrollment. |
| CR-31 | `requirements/SRS.md` | §8, NFR-MAINT-004 | AR-07 | The server supports the current and the previous agent version. | The server supports the current and the previous agent version completely, and heartbeat and update for every agent with a valid credential. |
| CR-32 | `requirements/USER_STORIES.md` | § table, US-005 | AR-10 | regain access after losing my second factor | regain access after losing my second factor or password |
| CR-33 | `requirements/USER_STORIES.md` | § table, new row | AR-10 | (new) | New US-040: As an Owner, I want to start a password reset for a colleague, so that a forgotten password does not end their work. (FR-IAM-009) |
| CR-34 | `requirements/ACCEPTANCE_TESTS.md` | AT-010 | AR-10 | Operator starts recovery; try to finish after 1 hour; | Operator starts recovery; try to finish after 1 hour; suspend the organization for a time; |
| CR-35 | `requirements/ACCEPTANCE_TESTS.md` | AT-028 | AR-21 | Revoke an online device. \| The next request, within 60 seconds, is refused. | Revoke an online device, a waiting device, and a device during a download. \| Every later request is refused. |
| CR-36 | `requirements/ACCEPTANCE_TESTS.md` | AT-054 | AR-24 | test a system without a readable state. | test a system without a readable state; change the lock as a normal user. |
| CR-37 | `requirements/ACCEPTANCE_TESTS.md` | AT-059 | AR-12 | stop the server for 10 minutes. | stop the server for 10 minutes with agents that have reached the longest waiting time. |
| CR-38 | `requirements/ACCEPTANCE_TESTS.md` | AT-068 | AR-20 | Apply a firewall setting that blocks the server. | Apply a firewall setting that blocks new connections to the server while one is open. |
| CR-39 | `requirements/ACCEPTANCE_TESTS.md` | AT-070 | AR-16 | including refused ones. | including each kind of refusal. |
| CR-40 | `requirements/ACCEPTANCE_TESTS.md` | AT-073 | AR-15 | Change, remove, and insert records directly in the database; | Change, remove, and insert records directly in the database, also with a recalculated chain; |
| CR-41 | `requirements/ACCEPTANCE_TESTS.md` | AT-083 | AR-26 | use the service from another account at the same time. | use the service from another account at the same time, also behind the same address. |
| CR-42 | `requirements/ACCEPTANCE_TESTS.md` | AT-088 | AR-01, AR-02, F-06, F-07 | Works within 4 hours; devices reconnect; unreadable without the key. | Works within 4 hours; row numbers are equal; devices reconnect; ended access stays ended; unreadable without the key. |
| CR-43 | `requirements/ACCEPTANCE_TESTS.md` | AT-093 | AR-12 | Restart the server with 1,000 simulated devices. | Stop the server for 10 minutes and start it again with 1,000 simulated devices that are waiting. |
| CR-44 | `requirements/ACCEPTANCE_TESTS.md` | AT-096 | AR-07 | with the current and previous agent version. | with the current and previous agent version; test the update of an older one. |

## 3. New acceptance tests

File: `requirements/ACCEPTANCE_TESTS.md` §3. AT-115 is not used.

| ID | Type | Covers | Action | Expected result | Source |
|---|---|---|---|---|---|
| AT-101 | Security | NFR-SEC-006 | Send a changing request from another website. | Refused; nothing changed. | F-11 |
| AT-102 | Recovery | NFR-REL-002, FR-IAM-002 | Destroy the server. Restore with outside storage and the offline key only. | Sign-in with an existing second factor works; devices connect. | AR-01 |
| AT-103 | Recovery | NFR-REL-002, FR-DEV-004, FR-AGENT-004 | After the last base backup, revoke a device, use a token, renew a key, suspend an organization, stop a release. Restore. | Nothing ended is active again; the renewed device connects without a new enrollment. | AR-02, AR-22 |
| AT-104 | Recovery | NFR-DEPLOY-002 | Let an upgrade fail after the data change and return. | No confirmed change is lost. | AR-02 |
| AT-105 | Integration | FR-POL-003 | Change only the group of a device; restore and publish a different version with the same number. | The device receives the correct settings in both cases. | AR-04 |
| AT-106 | Enrollment | FR-DEV-003, FR-AGENT-004 | Copy a computer with a key older than 30 days; the copy renews first. | Suspected copy within 5 minutes after the real computer connects. | AR-05 |
| AT-107 | Isolation | FR-ORG-004 | Run all main paths with the real database accounts; compare functions, views, rights, and roles with the list. | All paths work; everything not listed fails the build. | AR-06, AR-27 |
| AT-108 | Recovery | NFR-REL-002, NFR-SEC-010 | Restore each backup automatically and compare row numbers per table; prepare an empty backup. | Equal; the empty backup causes an alarm. | AR-03 |
| AT-109 | Agent | NFR-MAINT-004, FR-AGENT-006 | Add an unknown field to the heartbeat answer; connect an agent that is three versions old. | The agent continues; the old agent can update; unknown task fields are refused. | AR-07 |
| AT-110 | Agent | FR-POL-005, FR-POL-004 | Turn on the firewall with SSH by socket, on port 2222, with a limited rule, with remote desktop on Linux and Windows. | No remote access is blocked; the reason names the port. | AR-08 |
| AT-111 | Agent | FR-POL-005, FR-DEV-005 | Firewall on, policy, user turns it off, correction, end of policy. Then wait 60 minutes after a reversal. | The firewall is on at the end; the failed version is not set again. | AR-09 |
| AT-112 | Security | FR-IAM-006, FR-IAM-009 | Recovery during suspension, for the only owner, and after a forgotten password. | Waiting time stops during suspension; every step is recorded; access returns. | AR-10 |
| AT-113 | Security | FR-IAM-003 | Attack one account continuously from a foreign address; make mistakes from a shared address. | The real owner can sign in; other accounts are not blocked. | AR-26 |
| AT-114 | Isolation | FR-ORG-002, FR-IAM-001 | Two organizations invite the same address; accept both. | Both work separately; nobody learns about the other account. | AR-11 |
| AT-116 | Agent | FR-AGENT-008 | Install a version that changes all state files and then crashes. | The earlier version works with identity and policy. | AR-14 |
| AT-117 | Security | FR-AUD-002 | Recalculate a complete chain; remove the last records; simulate false retention; restore. | Every manipulation is found; the restore is recorded. | AR-15 |
| AT-118 | Security | FR-AGENT-008 | Sign a very high version with the first key; then take over with the reserve key. | The jump is refused; the reserve key works. | AR-17 |
| AT-119 | Agent | FR-AGENT-009 | Run a system update during a stopped release. | The agent version does not change. | AR-18 |
| AT-120 | Integration | FR-AGENT-009 | Release to 20 devices with one failure; repeat with a server failure. | Stop after one failure; the server failure is not counted as a bad version. | AR-19 |
| AT-121 | Security | FR-ORG-004, FR-AUD-002 | Try to use each database role from the account of the server. | Only the application role works. | AR-23 |
| AT-122 | Authorization | FR-AUD-003 | Start a release stage. | The owner of each affected organization sees a record. | AR-25 |

## 4. Changes to architecture documents

| File | Section | Source | Current text | Needed change |
|---|---|---|---|---|
| `DATABASE_ARCHITECTURE.md` | §3 | AR-06, AR-11, AR-23 | Three controlled exceptions | Complete list of early lookups; own function owner; separate operator table; accounts for application, jobs, migration, backup |
| `DATABASE_ARCHITECTURE.md` | §3 | AR-23 | Three independent layers | Say that the layers protect against errors, not against a taken-over process |
| `DATABASE_ARCHITECTURE.md` | §4 | AR-11 | are unique in the whole platform | Unique within the organization |
| `DATABASE_ARCHITECTURE.md` | §7 | AR-01 to AR-03 | One complete export per day | Physical backup with continuous archiving; complete backup set; steps after a restore |
| `ARCHITECTURE_DECISION_RECORDS.md` | ADR-023 | AR-02 | Daily encrypted export plus security journal | New decision: continuous archiving instead of the journal |
| `ARCHITECTURE_DECISION_RECORDS.md` | ADR-002 | Comparison | If the developer is much stronger in Java | Refer to the weighted comparison and the condition |
| `BACKEND_ARCHITECTURE.md` | §4 | AR-04 | Delivers by version comparison only | Compare a checksum of the effective settings |
| `BACKEND_ARCHITECTURE.md` | §5 | AR-12 | the offline job waits 180 seconds | 8 minutes |
| `COMMUNICATION_ARCHITECTURE.md` | §1 | AR-21 | The variation is therefore applied only downwards | Remove; the requirement is corrected instead |
| `COMMUNICATION_ARCHITECTURE.md` | §5 | AR-05 | Copy detection. | Add use of a replaced key |
| `COMMUNICATION_ARCHITECTURE.md` | §7 | AR-12, AR-22 | spreads the return over up to 10 minutes | At most 5 minutes; try both keys once per hour |
| `AGENT_ARCHITECTURE.md` | §1, §2, §8 | AR-13 | **Rights on Linux (ADR-017).** | Exact list of paths and rights; separate removal unit; launcher is not a boundary |
| `AGENT_ARCHITECTURE.md` | §2 | AR-18 | `.deb` in a signed repository | Single signed package without a permanent repository |
| `AGENT_ARCHITECTURE.md` | §5 | AR-14, AR-28 | Public information for the status command | Public directory; copy of the state before an update |
| `AGENT_ARCHITECTURE.md` | §6 | AR-08, AR-09, AR-20 | Write the earlier value and the step "changing" to the journal. | Original value is saved once; check of listening ports; new connection for confirmation |
| `SECURITY_ARCHITECTURE.md` | §2 | AR-10 | the operator starts a recovery that waits 24 hours | Rules for suspension, only owner, link, and password |
| `SECURITY_ARCHITECTURE.md` | §4 | AR-07 | Strict decoding on both sides | Agent ignores unknown fields outside tasks |
| `SECURITY_ARCHITECTURE.md` | §5 | AR-17 | the reserve signs an agent with new keys | Statement that ends a key; limit for version jumps; separate storage |
| `SECURITY_ARCHITECTURE.md` | §9 | AR-15, AR-16, AR-25 | Every day the server checks all chains | Comparison with external values; refusals in an own transaction; release records |
| `DEPLOYMENT_ARCHITECTURE.md` | §5 | AR-02 | restore the backup and start the earlier program | Close access before the backup, so that a return loses nothing |
| `DEPLOYMENT_ARCHITECTURE.md` | §6 | AR-01, AR-22 | The program starts in a restore mode that refuses devices | Answer 503; order with keys and restore generation |
| `ARCHITECTURE_REQUIREMENTS_MAPPING.md` | §3 | Review | No test is impossible because of the design | Wrong: AT-051, AT-059, AT-073, AT-088, and AT-093 would fail with the present design |
| `PHASE_03_REPORT.md` | Result | Review | READY FOR PRODUCT OWNER REVIEW | Refer to this review |

## 5. Effect

| Item | Now | After approval |
|---|---|---|
| Functional requirements | 49 | 50 (new: FR-IAM-009) |
| Non-functional requirements | 30 | 30 |
| User stories | 39 | 40 |
| Acceptance tests | 100 | 121 |
| MVP scope | 33 capabilities | Unchanged; FR-IAM-009 belongs to IAM-01 |

AR-29 and AR-30 need no text change now; they are handled during construction.

`REQUIREMENTS_TRACEABILITY.md` and the mapping must be created again after the changes. The first slice needs only these parts: sign-in with organization (AR-11), database accounts (AR-06, AR-27), waiting times (AR-12), message rules (AR-07), sign-in limits (AR-26), and records of refusals (AR-16).
