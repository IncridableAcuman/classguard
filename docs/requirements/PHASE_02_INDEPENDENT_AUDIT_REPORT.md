# ClassGuard — Phase 02 Independent Audit Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Status | `PROPOSED`; nothing here is approved, implemented, or entered in the requirements |

## 1. Result

**CONDITIONALLY READY.** The scope is sound, and nothing from Release 2 was found in the MVP. Several requirements would, however, lead to wrong software, or to tests that pass without proving anything.

| Findings | Critical | High | Medium | Low | Total |
|---|---|---|---|---|---|
| This audit (PA) | 0 | 18 | 24 | 9 | 51 |
| Phase 03 security review (AR), confirmed | 1 | 13 | 13 | 3 | 30 |

The two lists overlap; the column "Security finding" in §9 shows where. They must not be added together.

## 2. Scope and documents

Read: `MVP_DEFINITION.md`, all five Phase 02 documents, `SECURITY_REVIEW_FINDINGS.md`, `REQUIREMENTS_CORRECTION_PROPOSAL.md`, `PRODUCT_OWNER_DECISION_REGISTER.md`, and the relevant parts of the Phase 01 and Phase 03 documents.

- `MVP_DEFINITION.md` is in `docs/product/`, not in `docs/requirements/` as the audit order says. It was not moved.
- No other named document is missing.

## 3. Reviewers

| Role | Task | State | Independence |
|---|---|---|---|
| Requirements reviewer (AI) | 49 + 30 requirements, 39 stories, 100 tests | Completed; every identifier covered | Did not write the documents; did not read the architecture documents |
| Correction reviewer (AI) | 44 corrections, 30 findings, 21 tests | Completed; every identifier covered | Wrote none of the documents |
| Traceability validator (script) | All links | Completed | Mechanical |
| Restore experiments | Backup method | Completed | Isolated temporary databases, deleted afterwards |
| Consolidation (AI) | Checking of claims, final recommendations | Completed | **Not independent:** the same assistant wrote the requirements and the proposal |

**No reviewer was a human.** All reviewers are AI models and may share the same blind spots. The outside review by a person (NFR-SEC-009) is still necessary.

## 4. Method

1. Repository state and checksums of all documents were recorded.
2. Both reviewers worked separately and saw no result of the other.
3. A script found all 36 quotes of the requirements reviewer in the documents. The key claims of both reviewers were compared with the SRS text.
4. Two assessments of corrections were changed (CR-11, CR-38), with reasons.

| Label | Meaning here |
|---|---|
| VERIFIED | Checked by script or directly in the text |
| DOCUMENT_REVIEWED | Judged by a reviewer from the text |
| EXPERIMENTALLY_TESTED | Shown in an isolated PostgreSQL 18.1 database |
| NOT_TESTED | Behavior of Windows, Ubuntu desktop, agent, and the product itself |
| ASSUMED | Technical statements in SRS §4, performance values |
| PROPOSED | All corrections and decisions |

## 5. Product and MVP

| Question | Answer |
|---|---|
| Does every capability serve the vision? | Yes. All 33 capabilities have requirements. |
| Release 2 content in the MVP? | No capability. Three functions go deeper than the MVP definition: automatic copy detection, hourly correction of settings, load with 1,000 devices (PA-26, D-27). |
| Something essential missing? | Yes: password reset, definition of protection states, trust after a restore. |
| Linux sufficiently defined? | Yes for the first slice (Ubuntu 24.04). |
| Windows sufficiently defined? | **No.** No milestone of its own, no expected results, and no definition of "on" with three firewall profiles (PA-03, PA-07). |
| macOS | Correctly outside the MVP; after the pilot. |
| Servers, mobile devices, IoT | Correctly outside the first MVP. |

## 6. Quality of the requirements

| Part | Total | OK | Minor | Defect |
|---|---|---|---|---|
| Functional requirements | 49 | 8 | 23 | 18 |
| Non-functional requirements | 30 | 13 | 13 | 4 |
| User stories | 39 | 25 | 9 | 5 |
| Acceptance tests | 100 | 62 | 29 | 9 |

### 6.1 Functional requirements

Actor, preconditions, result, story, and criteria exist for all 49 (VERIFIED). Authorization was judged together with SRS §5 and §6.

| Requirement | Atomic | Clear | Testable | Feasible | Failure cases | Authorization | Result | Note |
|---|---|---|---|---|---|---|---|---|
| FR-IAM-001 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | Failed attempts with an unknown address have no organization, yet the audit record is stored per organization and no role can read platform-level records. |
| FR-IAM-002 | Yes | Yes | Yes | Yes | **No** | Yes | MINOR | No flow to replace a working factor (new phone) or renew recovery codes; POST /me/factor returns 409 once registered. |
| FR-IAM-003 | Yes | **No** | Yes | Yes | **No** | Yes | DEFECT | "Per account and per network address" gives no combined rule: 5 failures block an account for anyone, and block a whole office behind one address. Known-address lockout can be repeated forever. |
| FR-IAM-004 | Yes | **No** | Yes | Yes | Yes | Yes | DEFECT | "Without activity" is undefined; console auto-refresh (FR-ADM-001/3) would keep an abandoned session alive. |
| FR-IAM-005 | Yes | **No** | Yes | Yes | Yes | **No** | DEFECT | List of sensitive actions differs from the API "V" marks (invitation, own password, organization, release). Adding members to a group changes policy without verification. Actor omits Platform Operator. |
| FR-IAM-006 | **No** | **No** | Yes | Yes | **No** | **No** | DEFECT | Two processes in one requirement; owner reset has no criterion of its own. Recovery link is never issued by any route. Notice is empty when the organization has one owner. No forgotten-password path. |
| FR-IAM-007 | Yes | Yes | Yes | Yes | Yes | Yes | OK | — |
| FR-IAM-008 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | Page/route that consumes the operator link is missing from the API. In VS-1 this creates an operator who can do nothing in the slice. |
| FR-ORG-001 | **No** | Yes | Yes | Yes | **No** | Yes | DEFECT | No way to reissue the first owner invitation after 72 hours or loss. Reactivation after more than 60-90 days cannot restore devices whose credentials expired. Permission org.manage only in §6. |
| FR-ORG-002 | **No** | Yes | Yes | Yes | Yes | Yes | MINOR | Password rule is bundled into the invitation requirement and is not stated for password change. No list of open invitations, so cancelling later is impossible. |
| FR-ORG-003 | **No** | **No** | Yes | Yes | Yes | Yes | MINOR | Main flow ends sessions on any change; criterion 1 says a new role works on the next request. Re-enabling a user is possible in the API but not described. |
| FR-ORG-004 | Yes | Yes | Yes | Yes | Yes | Yes | OK | — |
| FR-ORG-005 | Yes | **No** | Yes | Yes | Yes | Yes | MINOR | Device deleted 90 days after retirement, while its events are kept 180 days; which time wins is undefined. |
| FR-DEV-001 | Yes | Yes | Yes | Yes | Yes | Yes | OK | — |
| FR-DEV-002 | Yes | Yes | Yes | Yes | **No** | Yes | DEFECT | Safe repetition within 24 hours is not excluded for a revoked device, so replay can return a credential again. No proof that the caller holds the private key. Path to enroll with an expired credential is undefined. |
| FR-DEV-003 | **No** | **No** | Yes | Yes | **No** | Yes | DEFECT | Two functions. "Similar hardware facts" undefined. Re-enrollment while the old record is active leaves two active devices. Suspected copy still may fetch policy, send inventory and renew the credential. |
| FR-DEV-004 | Yes | **No** | Yes | Yes | **No** | Yes | MINOR | 60 seconds is ambiguous (server delay or next heartbeat, which may come at 66 seconds). Fate of applied settings and agent on the device after revocation is undefined. |
| FR-DEV-005 | Yes | **No** | Yes | Yes | **No** | Yes | DEFECT | Criterion 2 is false for revoked and offline devices. Local uninstall has no state change; retirement cannot be cancelled; requested/unconfirmed retirement is not in the API response. |
| FR-DEV-006 | Yes | Yes | Yes | Yes | Yes | Yes | OK | — |
| FR-DEV-007 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | Membership and group deletion change effective policy but need no repeated verification. |
| FR-AGENT-001 | Yes | Yes | Yes | Yes | **No** | Yes | MINOR | Where the administrator obtains the package is undefined. No Windows-specific outcome and no unattended installation. |
| FR-AGENT-002 | Yes | Yes | Yes | Yes | Yes | Yes | OK | — |
| FR-AGENT-003 | Yes | Yes | Yes | Yes | **No** | Yes | MINOR | A badly wrong device clock makes certificate checks fail permanently; no reported or documented outcome. |
| FR-AGENT-004 | Yes | Yes | Yes | Yes | **No** | Yes | MINOR | Renewal combined with a restored backup (NFR-REL-002) locks devices out. Expired credential: agent and console behaviour undefined. |
| FR-AGENT-005 | Yes | **No** | Yes | Yes | Yes | Yes | MINOR | Agent must react to "401 because of revocation", but the API gives the same 401 for expired, unknown and revoked credentials. |
| FR-AGENT-006 | Yes | **No** | **No** | Yes | Yes | Yes | DEFECT | No expiry or time-limit value for any task type. "Apply policy" as a task competes with version synchronisation in FR-POL-003. |
| FR-AGENT-007 | **No** | Yes | Yes | Yes | Yes | Yes | OK | — |
| FR-AGENT-008 | Yes | Yes | Yes | Yes | **No** | Yes | DEFECT | "No heartbeat within 10 minutes" treats sleep, shutdown or lost Wi-Fi as a broken version and rolls back. |
| FR-AGENT-009 | Yes | **No** | Yes | Yes | **No** | Yes | DEFECT | Automatic stop needs 2 failures, but the first stage has 1 device up to a 20-device fleet: it cannot fire. Population of "5% of the devices" (per system, per organization, offline) undefined. |
| FR-AGENT-010 | **No** | Yes | Yes | Yes | **No** | Yes | MINOR | Local uninstall informs the server, but the resulting device state is not defined. |
| FR-AGENT-011 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | Only transparency to the device user, yet SHOULD: if cut, nothing informs the monitored person. |
| FR-INV-001 | Yes | **No** | Yes | Yes | Yes | Yes | MINOR | Software source undefined for per-user and Store programs (Windows) and Snap/Flatpak (Linux). Free disk space always changes, so "only if something changed" never applies. |
| FR-INV-002 | Yes | **No** | **No** | Yes | Yes | Yes | DEFECT | "On" is undefined: Windows has three firewall profiles; which volumes count for encryption; screen lock is per user and has a time. "Real state" cannot be judged. |
| FR-INV-003 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | §7.3 does not list counter, start identifier, key protection level, so criterion 1 fails literally. |
| FR-INV-004 | Yes | Yes | Yes | Yes | Yes | Yes | OK | — |
| FR-MON-001 | Yes | Yes | Yes | Yes | Yes | Yes | OK | — |
| FR-MON-002 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | "Never connected" and "stale" have no criterion or test. Connection state of revoked/retired devices undefined. |
| FR-POL-001 | Yes | **No** | Yes | Yes | Yes | Yes | MINOR | "At most three" settings but two are defined. Exact effect of "firewall on" per system is not defined. |
| FR-POL-002 | Yes | **No** | Yes | Yes | Yes | Yes | DEFECT | Version of a combination of several policies is undefined. "Reverses the setting" can switch the firewall off. |
| FR-POL-003 | Yes | **No** | Yes | Yes | Yes | Yes | DEFECT | One "policy version" is sent, but the effective policy can come from several policies with separate versions. |
| FR-POL-004 | Yes | **No** | Yes | Yes | Yes | Yes | DEFECT | "Save the earlier value" on every apply would overwrite the original value. Contradicts §4.2 (does not fight) by correcting three times. Behaviour after 24 hours undefined. |
| FR-POL-005 | Yes | **No** | **No** | Yes | **No** | Yes | DEFECT | No MVP setting can block outgoing agent traffic by itself, while real harm (blocked incoming services) is not detected. Going offline within 5 minutes disables protection with no retry; no route to apply again. |
| FR-AUD-001 | Yes | **No** | Yes | Yes | Yes | Yes | MINOR | §7.4 omits password change, invitation cancelled and use of the operator command, although other requirements demand records. Organization is mandatory but absent for platform and unknown-address events. |
| FR-AUD-002 | Yes | Yes | **No** | Yes | Yes | Yes | DEFECT | Criterion 2 promises detection of every manipulation; records newer than the last external value can be rewritten together with the chain. |
| FR-AUD-003 | Yes | Yes | Yes | Yes | Yes | **No** | MINOR | Nobody has permission to read platform-level records. |
| FR-ADM-001 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | 30-second refresh conflicts with the inactivity limit (FR-IAM-004). |
| FR-ADM-002 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | GET device response lacks state, last seen, retirement requested and removal not confirmed. |
| FR-ADM-003 | Yes | Yes | Yes | Yes | Yes | Yes | MINOR | Bulk export needs no repeated verification. |
| FR-ADM-004 | Yes | Yes | **No** | Yes | **No** | Yes | DEFECT | Must show a failed database, but needs a session that is stored in that database. Warnings are visible only if the operator looks. |

### 6.2 Non-functional requirements

| Requirement | Measurable | Result | Note |
|---|---|---|---|
| NFR-SEC-001 | Yes | MINOR | "No plain interface" is not in the expected result of AT-080. |
| NFR-SEC-002 | **No** | MINOR | Strength deferred to Phase 03; review only until then. |
| NFR-SEC-003 | Yes | OK | — |
| NFR-SEC-004 | Yes | OK | — |
| NFR-SEC-005 | Yes | DEFECT | Promises 429 for sign-in; FR-IAM-003 demands the same neutral message as a wrong password. |
| NFR-SEC-006 | Yes | OK | — |
| NFR-SEC-007 | Yes | MINOR | A list proves documentation, not that rights are minimal. |
| NFR-SEC-008 | Yes | OK | — |
| NFR-SEC-009 | Yes | OK | — |
| NFR-SEC-010 | Yes | MINOR | Test covers backups, not encryption of live database storage. |
| NFR-PERF-001 | Yes | MINOR | Reference system not defined yet; AT-089 spreads devices over 20 organizations, so a 1,000-device list is never loaded. |
| NFR-PERF-002 | Yes | MINOR | Reference system not defined yet. |
| NFR-PERF-003 | Yes | MINOR | 10 MB per day is about 7 KB per heartbeat including connection setup; tight if every heartbeat opens a new authenticated connection. Must drive the Phase 03 choice. |
| NFR-REL-001 | Yes | OK | — |
| NFR-REL-002 | Yes | DEFECT | "Devices reconnect without a new enrollment" is false for devices enrolled or renewed after the backup; revoked devices become trusted again. |
| NFR-REL-003 | Yes | MINOR | "Never prevents work" is tested by one 24-hour run on one computer. |
| NFR-SCALE-001 | Yes | MINOR | 20 organizations and 1,000 devices against a pilot of at most 3 and 50. Acceptable as a design target, expensive as an MVP exit condition. |
| NFR-SCALE-002 | Yes | MINOR | "A new failure" is not defined. |
| NFR-PRIV-001 | Yes | OK | — |
| NFR-PRIV-002 | Yes | OK | — |
| NFR-DEPLOY-001 | Yes | OK | — |
| NFR-DEPLOY-002 | Yes | MINOR | Return by backup loses everything written after the upgrade; AT-095 expects complete data. |
| NFR-DEPLOY-003 | Yes | DEFECT | Windows 10 22H2 omitted although scope document §10 proposes it; Windows build and processor type (x86 or ARM) not named. |
| NFR-MAINT-001 | Yes | OK | — |
| NFR-MAINT-002 | Yes | OK | — |
| NFR-MAINT-003 | Yes | OK | — |
| NFR-MAINT-004 | Yes | DEFECT | Only two agent versions supported, but devices may be offline 60 to 90 days; no rule that older agents can still update. |
| NFR-OBS-001 | Yes | OK | — |
| NFR-OBS-002 | Yes | MINOR | Detection exists, but nothing notifies anybody. |
| NFR-OBS-003 | Yes | MINOR | Measured values have no threshold, owner or reaction. |

No requirement consists only of a word such as "secure" or "fast." **An availability target is missing** (PA-22).

### 6.3 User stories

25 of 39 stories are in order. The others:

| Story | Result | Note |
|---|---|---|
| US-001 | MINOR | Applies to all roles, not only Owner. |
| US-003 | DEFECT | Value not delivered if page auto-refresh counts as activity. |
| US-005 | MINOR | Covers only the second factor; a forgotten password has no story or requirement. |
| US-006 | MINOR | Assurance statement; an Owner cannot observe it. Same type: US-010, US-019, US-021. Acceptable as security constraints, not as user value. |
| US-007 | MINOR | Reissuing the first invitation missing. |
| US-014 | DEFECT | "Counted once" is not achieved: re-enrollment leaves the old record active. |
| US-015 | MINOR | For a lost device, "loses access" means access to ClassGuard only; does not protect data on it. |
| US-019 | MINOR | Marked VS-1, but renewal (FR-AGENT-004) has no VS-1 test. |
| US-023 | DEFECT | Automatic stop does not work at pilot size. |
| US-024 | MINOR | Mixes a MUST (FR-INV-003) with a SHOULD that may be cut. |
| US-033 | DEFECT | Only loss of the agent connection is detected, not other harm. |
| US-034 | MINOR | Marked VS-1, but reading the log (FR-AUD-003) has no VS-1 test although the demonstration ends with it. |
| US-036 | MINOR | Not marked VS-1, but step 7 and 8 of the slice need a page to revoke and read history. |
| US-038 | DEFECT | "Restore it" is not covered by the linked FR-ADM-004; NFR-REL-002 is not linked. |

### 6.4 Acceptance tests

62 of 100 tests are in order. The others:

| Test | Result | Note |
|---|---|---|
| AT-002 | MINOR | Compares status and text; not response time, although FR-IAM-001 forbids differences that reveal accounts. |
| AT-006 | DEFECT | Six wrong attempts then a correct one tests the seventh. The criterion says the sixth is refused even if correct. Counting per network address and second-factor guessing are untested. |
| AT-007 | MINOR | Does not test an open page that refreshes itself. |
| AT-009 | MINOR | "Each sensitive operation" has two different lists (FR-IAM-005/1 and API "V"). No positive case. |
| AT-010 | MINOR | Covers operator recovery only; reset by another owner and the single-owner case are missing. |
| AT-017 | MINOR | Expected result accepts two contradictory behaviours. |
| AT-018 | MINOR | Covers role removal, not parallel disabling. |
| AT-021 | MINOR | Should cover every data type of §7.1, not generic "old data". |
| AT-026 | MINOR | Tests only enrollment after retirement; the usual case (system reinstalled while the record is active) is missing. |
| AT-027 | MINOR | No false-positive case (snapshot, crash, restart); no case where copies are not online together. |
| AT-028 | MINOR | Next heartbeat can come after 66 seconds by FR-MON-001, so the limit can fail correctly working software. |
| AT-029 | MINOR | VS-1: waiting tasks do not exist in the slice; that half is empty. |
| AT-032 | MINOR | Does not check that the credential ended or what the device does when it returns. |
| AT-044 | MINOR | Expiry is not named for any task type, so "expire" has no reference value. |
| AT-047 | MINOR | Exception (signed release that permits an older version) untested. |
| AT-048 | MINOR | Sleep or network loss during the 10-minute confirmation missing. |
| AT-049 | DEFECT | 100 devices give a first stage of 5; hides that the stop cannot fire in a pilot-size fleet. |
| AT-052 | MINOR | "All values are equal" cannot hold for free disk space; tolerance needed. |
| AT-053 | MINOR | No per-user, Store, Snap or Flatpak program. |
| AT-054 | DEFECT | Expected value undefined for mixed firewall profiles, partly encrypted disks and per-user screen lock. |
| AT-055 | MINOR | Fails literally: §7.3 does not list all heartbeat fields. |
| AT-059 | MINOR | States "never connected" and "stale" untested here or elsewhere. |
| AT-063 | DEFECT | Ends a single first assignment; does not detect that the original value was overwritten by a second version or policy. "No other policy requires it" untested. |
| AT-068 | DEFECT | No setting in the MVP can block the server; the test cannot be run as written without extra local rules, which are not described. |
| AT-070 | MINOR | Driven by §7.4, so events missing there are not tested. In VS-1 "that exists in the tested version" makes the scope open. |
| AT-073 | DEFECT | Tests only simple changes. A person who recalculates the chain after the last external value is not detected. |
| AT-074 | DEFECT | After the organization is suspended, its owner cannot sign in to see the record. Needs reactivation or another action. |
| AT-076 | MINOR | Sorting, part of FR-ADM-001/2, is not exercised. |
| AT-078 | MINOR | Tests only "="; also +, -, @ and control characters. |
| AT-079 | DEFECT | With the database stopped, the operator session cannot be checked, so the view cannot open. |
| AT-080 | MINOR | Expected result omits "no plain interface". |
| AT-083 | MINOR | Expects 429 for sign-in, against FR-IAM-003. |
| AT-087 | MINOR | Scope is "defined parts"; reviewer independence and depth not defined. |
| AT-088 | DEFECT | No enrollment, renewal or revocation between backup and restore, so the real failure is not seen. Storage encryption not tested. |
| AT-089 | MINOR | No organization has 1,000 devices, so list performance is not proven. |
| AT-095 | MINOR | "Data is complete" contradicts return by restoring the earlier backup. |
| AT-096 | MINOR | Which agent tests apply to Windows is not listed. |
| AT-100 | MINOR | Recovery of the only operator (second purpose of FR-IAM-008) untested. |

## 7. Security

| Topic | Assessment |
|---|---|
| Sign-in | The limit can lock out administrators; the proposed correction permits unlimited guessing (CR-03). |
| Account recovery | Incomplete today; the proposed correction permits takeover by the operator (CR-04, CR-05, CR-25). |
| Tenant isolation | The rule is good. Sign-in by organization name does not work while names may be duplicated. |
| Device identity | Repeated enrollment does not exclude a revoked device (PA-11). Old keys need one common rule. |
| Revocation | Immediate refusal is right. After a restore, revocations can be lost (PA-04, PA-44, PA-51). |
| Database rights and row rules | Architecture task; needed in the first slice (AR-06, AR-27). |
| Firewall | No protection against blocked remote access; the first correction could be misused by normal users (CR-20). |
| Agent updates | The automatic stop does not work in small groups; a stolen key cannot be ended. |
| Audit log | Useful, but promises more than possible. The newest records are not protected. |
| Platform Operator | Recovery, releases, and server access remain strong rights of one person (D-20). |

## 8. Disagreements

| No. | Topic | Positions | Evidence | Uncertain | Next action | Product Owner |
|---|---|---|---|---|---|---|
| 1 | Lost connection after an update | Requirements reviewer: count separately, because laptops sleep. Correction reviewer: count as failure, otherwise a version that breaks networking spreads. Author: separate. | Text; both dangers are real | How often laptops lose the connection | Proposal: count as failure only if the device was awake and the **earlier** version reaches the server again within a short time after the return. Test with AT-120 and AT-127. | Yes, D-25 |
| 2 | Loss of data after a server failure | Author: at most 5 minutes by continuous archiving. Experiment: true only if the archive is complete; the last changes are lost. | EXPERIMENTALLY_TESTED | Behavior with real outside storage | Completeness check is mandatory | Yes, D-06, D-22 |
| 3 | Journal of revocations | Author: not needed with archiving. Correction reviewer: needed for an earlier recovery point. | Experiment: later revocations can be taken from the complete archive and applied again | Effort of the procedure | No journal, but a fixed procedure (final review report §5) | With D-06 |
| 4 | Is the traceability complete? | Validator: no gap. Requirements reviewer: nine tests do not prove their criterion. | Both right: links versus meaning | — | Correct the tests in §6.4 | No |
| 5 | Scope | Author: copy detection, hourly correction, and 1,000 devices are part of the MVP. Requirements reviewer: more than the MVP definition demands. | AC-05.6 demands only a documented risk and a response | Effort | Decide openly | Yes, D-27 |
| 6 | Password reset | Requirements reviewer: missing. Author: simple link. Correction reviewer: a simple link permits takeover. | Text | How many organizations have only one owner | Only the lost credential is replaced; delay if both are lost | Yes, D-20, D-21 |
| 7 | AT-068 (blocked connection) | Author and correction reviewer: test is usable. Requirements reviewer: cannot be run, because no MVP setting blocks outgoing traffic. | Text; behavior of Windows not tested | Default rules on real systems | Describe the preparation (CR-38) | No |
| 8 | AT-041 (key renewal) | Author: already covers the proof of possession. Correction reviewer: contains no false proof. | VERIFIED: the reviewer is right | — | Extend AT-041 (CR-27) | No |
| 9 | Place of CR-23 | Author: criterion 4. Correction reviewer: criterion 3. | VERIFIED: the reviewer is right | — | Correct the place | No |
| 10 | AR-29 (answer times) | Author: write the record after the answer. Correction reviewer: the record could be lost. | Text (FR-AUD-001) | Size of the time difference | Equal work for all unknown identifiers | No |
| 11 | Server language | Phase 03 comparison: depends on experience; Go if equal. New Product Owner order: Java and Spring Boot, because experience exists. | No contradiction: the condition for Java is met | Java TLS behavior is not tested | Keep `PROPOSED`; test early | Yes, D-03 |

## 9. Findings of this audit

Correction "None" means that the 44 corrections do not cover the finding; a separate change is needed.

### High

| ID | Finding | Problem | Recommendation | References | Security finding | Correction | Source, evidence |
|---|---|---|---|---|---|---|---|
| PA-01 | No way back after a forgotten password | Only loss of the second factor is covered. Password change needs currentPassword; a new invitation returns 409 for an active address. An ordinary forgotten password permanently locks a user out, including a sole owner. | Extend FR-IAM-006 to "lost password or second factor", using the same owner reset and operator recovery; add routes, criterion and test. | FR-IAM-004, FR-IAM-006, FR-ORG-002 | AR-10 | CR-04, CR-06 | Requirements reviewer, text |
| PA-02 | Automatic stop of a bad agent update cannot work at pilot size | With up to 20 devices the 5% stage has one device, so two failures are impossible: a stage that failed completely does not stop. The pilot has 20 to 50 devices. AT-049 uses 100 devices and hides this. | Stop at the first failure for stages below a set size, and block the next stage until the current one has confirmed successes. Define the population (per system, across organizations, offline devices). Test with 1, 2 and 3 devices. | FR-AGENT-009, AT-049, US-023, NFR-DEPLOY-003 | AR-19 | CR-14 | Requirements reviewer, text |
| PA-03 | Protection states have no definition of "on", especially on Windows | Windows has three firewall profiles; encryption can cover some volumes, be suspended or in progress; screen lock is per user and depends on a time. The core value of the MVP (trustworthy state) cannot be implemented or tested consistently. | Add a short table per setting and system: what is read, which profiles/volumes/users count, value for mixed states (never "on"), and what policy writes. Verify in Phase 03 prototypes. | FR-INV-002, AT-054, FR-POL-001, FR-POL-004 | AR-24 | CR-21 (partly) | Requirements reviewer, text |
| PA-04 | Restoring a backup breaks device trust | Up to 24 hours are lost. Devices enrolled or renewed in that time hold credentials the restored server does not know. Devices, users and tokens revoked in that time become valid again. | Add a criterion for reconciliation after restore: replay or review revocations from a copy outside the database, keep the previous credential usable for a limited recovery case, list affected devices. AT-088 must enroll, renew and revoke between backup and restore. | NFR-REL-002, AT-088, FR-AGENT-004, FR-DEV-004 | AR-02, AR-22 | CR-29, CR-30, CR-42 | Requirements reviewer, inferred |
| PA-05 | Harmful firewall settings are neither producible in the test nor detected in reality | The only firewall setting is "on", which by default leaves outgoing agent traffic open; so AT-068 cannot be run as written. The likely harm is blocked incoming services (remote administration, shares, printing). The agent stays connected, so automatic reversal never starts, against US-033. | Define exactly what "firewall on" changes and that existing rules stay. Describe local rules needed for AT-068. State the limit honestly and require a trial on a small group first. | FR-POL-005, AT-068, US-033, FR-POL-001 | AR-08 | CR-20, CR-38 | Requirements reviewer, inferred |
| PA-06 | Ordinary disconnection is treated as failure and removes protection or updates | A laptop that sleeps or leaves Wi-Fi within 5 minutes after a firewall change turns protection off, and the version is not tried again. The same happens to updates after 10 minutes, and each case counts toward the release stop. A server outage after publishing reverses the firewall on all recent devices. No route exists to "apply the policy again". | Count only time awake with a working network; allow one automatic retry after contact returns; count connectivity reversals separately from failures; add a retry action. | FR-POL-005, FR-AGENT-008, FR-AGENT-009, AT-048, AT-068 | — | CR-14 (partly) | Requirements reviewer, text |
| PA-07 | Windows is the first pilot system but has no acceptance milestone | VS-1 is specified only for Ubuntu 24.04. The next step, the Windows port, has no defined result or test list; tests say "each system". Installer, service, removal, key store and software list differences are only assumptions in §4.2. Problems will be found late. | Add a Windows milestone after VS-1 with a named list of agent tests and Windows expected results (AT-024, 035 to 042, 050, 052 to 054, 066 to 068). No new function is needed. | NFR-DEPLOY-003, AT-096, US-013, FR-AGENT-001 | — | None | Requirements reviewer, text |
| PA-08 | One "policy version" cannot describe several combined policies | A device can receive several policies, each with its own versions. The heartbeat, GET policy, results and PolicyExecution carry one version. Synchronisation and result tracking are undefined. Also "apply policy" exists as an expiring task and as version comparison. | Define an effective-policy revision per device with the source policy and version for each setting. Use only comparison for policies; remove the apply-policy task or define it as a hint. | FR-POL-003, FR-POL-002, FR-AGENT-006, FR-POL-004 | AR-04 | CR-17, CR-26 | Requirements reviewer, text |
| PA-09 | Original setting value can be lost | Saved on every application, the second version overwrites the true original with ClassGuard's own value. Unassigning or retiring then "restores" the wrong value. AT-063 does not test a second version. It is also unclear whether a firewall that was off is switched off again, and what happens if the user changed the value meanwhile. | Save the original only when management of a setting starts, keep it through updates, and state the reverse rule. Test two versions and two policies before unassigning. | FR-POL-004, FR-POL-005, FR-POL-002, FR-DEV-005, AT-063 | AR-09 | CR-18 | Requirements reviewer, inferred |
| PA-10 | Access recovery cannot be completed through the API and may be invisible | Completion needs a "Recovery link", but no response returns one. If the organization has a single owner, nobody else sees the notice; without e-mail the person being controlled (operator) informs the customer. The owner-reset path has no criterion. | Return the link once after the waiting time or define delivery; require e-mail or a second contact before the pilot, or at least two owners; add a criterion and test for owner reset. | FR-IAM-006, AT-010 | AR-10 | CR-25 | Requirements reviewer, text |
| PA-11 | Revoked device may get its credential again by repeating enrollment | The rule says the repeat receives the same device. It does not exclude a device revoked in the meantime, against FR-DEV-004/2. | Allow repetition only while the device is pending; revoke closes it. Require proof of the private key. Add a negative test. | FR-DEV-002, FR-DEV-004, AT-025, AT-029 | — | None | Requirements reviewer, inferred |
| PA-37 | Organization names are not unique but are used for sign-in | FR-ORG-001 permits duplicate names; no CR changes this. | Unique sign-in name, visible only to operator and members. | CR-01, CR-24, FR-ORG-001, AR-11 | AR-11 | CR-01, CR-24 | Correction reviewer, text |
| PA-38 | Operator can replace both credentials of an only owner | Operator names the contact, receives the link, and nobody sees the notice. | Prove the remaining credential; contact recorded in advance; notice to all users; 72 hours for an only owner. | CR-04, CR-25, FR-IAM-006 | — | CR-04, CR-25 | Correction reviewer, text |
| PA-39 | Owner can take over a co-owner | Password reset plus existing factor reset replace both credentials; actions then appear under the wrong name. | Delay and notice if both are reset within 7 days. | CR-06, FR-IAM-006, FR-AUD-001 | — | CR-06 | Correction reviewer, text |
| PA-40 | Guessing from many addresses is not limited | The account-wide count is removed, also for the six-digit factor. | Keep a higher account-wide limit; exempt known browsers. | CR-03, FR-IAM-003 | — | CR-03 | Correction reviewer, text |
| PA-41 | Versions that break networking do not stop a release | They report 'server not reachable', which is counted separately. | Count as a failure unless the server recorded an interruption. | CR-14, AR-19, FR-AGENT-009 | AR-19 | CR-14 | Correction reviewer, text |
| PA-44 | Restore to an earlier time reactivates ended access | The journal is replaced, but after damage or attack the restore point lies before later revocations. | Apply revocations and disabled users from the later archive again, or keep the journal. | CR-29, AR-02, ADR-023 | AR-02 | CR-29 | Correction reviewer, inferred |
| PA-51 | A restore from an incomplete archive starts without a warning | If a log file is missing or damaged, PostgreSQL ends the recovery there and opens normally. In the experiment, revoked devices were active again, and ended sessions and a used token were open again. No requirement and no architecture document demands a completeness check. | Store the last confirmed archive position outside the server. Check the archive up to this position, and use the position as a mandatory recovery target. If either fails, the service stays closed. | NFR-REL-002, CR-29, AT-088 | AR-02, AR-03 | CR-29 (extended) | Audit experiment, experiment |

### Medium

| ID | Finding | Problem | Recommendation | References | Security finding | Correction | Source, evidence |
|---|---|---|---|---|---|---|---|
| PA-12 | Windows 10 silently dropped | PRODUCT_SCOPE_AND_RELEASE_STRATEGY §10 proposes Windows 10 22H2 as supported with an end date. The SRS leaves it out without saying so. Pilot organizations may still have it. Windows build and x86/ARM are also undefined. | Product Owner decides under OQ-005; check the real devices of pilot candidates first. State builds and processor type. | NFR-DEPLOY-003 | — | None | Requirements reviewer, text |
| PA-13 | Sign-in limit lets anyone lock out administrators | Anyone who knows an address can repeat 5 failures and keep that administrator out, the effect the requirement wants to avoid. Five mistakes from an office address may block all colleagues. NFR-SEC-005 requires 429, FR-IAM-003 a neutral message. AT-006 tests the seventh attempt, not the sixth. | Limit by account plus address, with a much higher limit for an address alone and growing delay for an account. Choose one response. Correct AT-006 and add second-factor and address cases. | FR-IAM-003, NFR-SEC-005, AT-006, AT-083 | AR-26 | CR-03 | Requirements reviewer, text |
| PA-14 | Open console may never time out | The device list must refresh at least every 30 seconds while open. If refresh requests count as activity, an unattended console stays open for 12 hours. | State that automatic requests are not activity; add this case to AT-007. | FR-IAM-004, FR-ADM-001, US-003, AT-007 | — | None | Requirements reviewer, inferred |
| PA-15 | First owner invitation cannot be reissued | The link expires after 72 hours and is shown once. Only an Owner can invite, and none exists yet. There is also no list of invitations, so an open one cannot be found and cancelled. | Add operator reissue while no owner exists, and GET invitations. | FR-ORG-001, FR-ORG-002 | — | None | Requirements reviewer, text |
| PA-16 | Repeated enrollment leaves two active records | After reinstallation or credential expiry, the old record stays active and offline without end. "Counted once" is not met. AT-026 tests only a retired device. | Offer "retire earlier record" as an explicit administrator action; test with an active earlier record. | FR-DEV-003, FR-DEV-005, US-014, AT-026 | — | None | Requirements reviewer, text |
| PA-17 | Retirement and removal are incomplete for offline, revoked and locally uninstalled devices | False for revoked devices and those offline 30 days; when they return they get 401, keep the settings and ask hourly forever. Local uninstall reports to the server, but no state follows. A requested retirement cannot be cancelled. 401 does not say revoked or expired. | Limit the criterion to confirmed retirement; define the end behaviour of the agent, a distinct reason for the refusal, the state after local uninstall, and cancellation. Add these fields to GET device. | FR-DEV-005, FR-AGENT-010, FR-DEV-004, AT-032, FR-AGENT-005 | — | None | Requirements reviewer, text |
| PA-18 | Group membership changes bypass repeated verification | Adding devices to a group with a policy, or deleting such a group, changes many devices like an assignment, but has no "V". The list also differs from the API for invitations, password, organizations and releases. | Require verification when affectedPolicies is not empty. Keep one authoritative list. | FR-DEV-007, FR-IAM-005, AT-009 | — | None | Requirements reviewer, text |
| PA-19 | Platform-level audit records have no reader | Release actions, audit check results, operator sign-ins and failures with unknown addresses belong to no organization, and Platform Operator has no audit.read. Security monitoring of the service is not possible. | Add read access to platform records only, for the Platform Operator, or define a documented server command. | FR-AUD-003, FR-AUD-001, FR-IAM-001 | — | None | Requirements reviewer, text |
| PA-20 | Audit protection promises more than its method gives | The external value is saved once per day. Records added since then can be changed and the chain recalculated, or the end removed. The place outside the database is undefined and may be controlled by the same person. | State the undetected window honestly or save the value more often in a place the server cannot overwrite. Test recalculation and removal of the last records. | FR-AUD-002, AT-073 | AR-15 | CR-22, CR-40 | Requirements reviewer, inferred |
| PA-21 | Operations view cannot show the failure of its own database | The view needs a session and sessions are stored data. When the database stops, the operator cannot open it. | Use /health for database failure; limit AT-079 to jobs, backup age and restored state. | FR-ADM-004, AT-079, NFR-OBS-002 | — | None | Requirements reviewer, inferred |
| PA-22 | Nobody is told when something fails; no availability target | Failed backups, audit gaps and outages are only visible if the single operator looks. No availability target or maintenance rule exists. | Before the pilot: an external check of /health and of backup age that notifies the operator; a modest target, for example 99% per month without support at night. Customer alerts stay in Release 2. | FR-ADM-004, NFR-OBS-002, NFR-OBS-003, FR-AUD-002, NFR-REL-002 | — | None | Requirements reviewer, text |
| PA-23 | Coexistence rule contradicts repeated correction | §4.2 says the agent reports and does not fight. FR-POL-004 corrects three times per 24 hours, and does not say if correction starts again the next day. | Check for a known managing tool first; otherwise at most three corrections, then stop until an administrator acts. | FR-POL-004, AT-067 | — | None | Requirements reviewer, text |
| PA-24 | Task expiry and time limits have no values | No value for any of the four types. Retirement needs 30 days, inventory minutes. Behaviour of late results is unclear. | Add a table with expiry and result time per type. | FR-AGENT-006, AT-044, FR-DEV-005 | — | None | Requirements reviewer, text |
| PA-25 | Agents more than one version old have no way forward | A device offline for 60 days can miss several versions. If the server no longer supports it, it cannot receive the update. | Heartbeat, credential renewal and update must work for every version whose credential can still be valid. | NFR-MAINT-004, FR-AGENT-004, FR-AGENT-008 | AR-07 | CR-31 | Requirements reviewer, inferred |
| PA-26 | SRS adds functions that the MVP definition does not contain | MVP AC-05.6 asks only for a documented risk and response. Automatic copy detection, and hourly drift correction, were added without a visible note in the MVP definition; load tests with 20 organizations and 1,000 devices are about 20 times the pilot. For one developer this is notable work. | Show these to the Product Owner as explicit choices. Possible: manual response to copies; scale tests as a design target, not an exit condition. | FR-DEV-003, FR-POL-004, NFR-SCALE-001, FR-ADM-001 | — | None | Requirements reviewer, text |
| PA-27 | No package download and no upload of releases | The operator registers a description only; no step places the package that agents download. No step tells an administrator where to get the installer and how to verify it on Windows and Linux. | Define where packages are stored and add a download and verification step to the enrollment page. | FR-AGENT-001, FR-AGENT-009, FR-AGENT-008 | AR-18 | None | Requirements reviewer, text |
| PA-28 | First slice is inconsistent about accounts and audit reading | VS-1 tests creation of a Platform Operator, who can do nothing in the slice, but not how its real administrator gets an account. The demonstration ends with reading events, but reading has no VS-1 test. Revoke and history need the device page (US-036), not marked. "Only the available part is checked" lets tests pass while empty. | List for each VS-1 test what is checked; define the start account; move AT-100 out or explain; add the reading part of AT-074 (filter only). | FR-IAM-008, FR-AUD-003, AT-100, AT-074, US-034, US-036, FR-AGENT-004 | — | None | Requirements reviewer, text |
| PA-29 | Several tests cannot be run or judged as written | AT-074: a suspended owner cannot sign in to see the record. AT-028: heartbeat may come after 66 seconds. AT-052: free disk space is never equal. AT-095: return by backup loses later data. AT-055: §7.3 lacks heartbeat fields. | Correct the expected results; add tolerances. | AT-028, AT-074, AT-052, AT-095, AT-055 | AR-21 | CR-35 (partly) | Requirements reviewer, text |
| PA-30 | Data collection starts without a duty to inform the device user | The only information for monitored employees is a SHOULD item that may be cut. OQ-015 is open. | Before the pilot: a notice text for the organization to give its staff, independent of FR-AGENT-011. | FR-AGENT-011, US-024, FR-INV-003 | — | None | Requirements reviewer, text |
| PA-42 | Keeping only the latest heartbeat removes data for copy detection | An earlier start identifier cannot be recognized without a history; only the counter rule remains. | Keep the last start identifiers. | CR-28, FR-DEV-003 | — | CR-28 | Correction reviewer, inferred |
| PA-43 | Automatic check of encrypted backups is impossible with an offline key | The server cannot decrypt its own backups. | Check before encryption; monthly restore with the offline key. | AR-03, AT-108, NFR-SEC-010, ADR-023 | AR-03 | None | Correction reviewer, text |
| PA-45 | Failure of log archiving can stop the service | PostgreSQL keeps unarchived segments; a full disk stops the database. No requirement monitors the delay. | Show archive delay and disk space; set archive_timeout below 5 minutes. | CR-29, D-06, FR-ADM-004 | — | CR-29 | Correction reviewer, verified |
| PA-46 | Attacker with an owner account can stop every recovery | Any owner can object without limit; the real owner has no way back. AR-10 does not mention this. | Written emergency procedure: suspension, proof by the recorded contact, decision recorded. Product Owner decision. | FR-IAM-006/3 | — | None | Correction reviewer, text |
| PA-47 | No update path for the launcher and unclear package check without a repository | The launcher changes only through the system package, but the repository is removed. | Define a signed launcher update and a documented signature check for the package. | AR-18, ADR-016, ADR-020, AC-10.2 | AR-18 | None | Correction reviewer, text |

### Low

| ID | Finding | Problem | Recommendation | References | Security finding | Correction | Source, evidence |
|---|---|---|---|---|---|---|---|
| PA-31 | Audit event list is incomplete | Password change, invitation cancelled and use of the operator command are missing, although FR-IAM-008/3 demands a record. AT-070 follows this list and will not notice. | Complete §7.4. | FR-AUD-001, AT-070, FR-IAM-008, FR-ORG-002 | — | None | Requirements reviewer, text |
| PA-32 | Long suspension breaks the reactivation promise | A suspended device receives 403 and cannot renew; its credential ends after at most 90 days. | Permit credential renewal during suspension or limit the promise to 60 days. | FR-ORG-001, FR-AGENT-004 | — | None | Requirements reviewer, inferred |
| PA-33 | Role change: two different effects | Criterion 1 says a new role works on the next request; the main flow signs the user out. AT-017 accepts both. | Choose one: end sessions only when disabling. | FR-ORG-003, AT-017 | — | None | Requirements reviewer, text |
| PA-34 | Device history ends before its own retention time | Device is deleted after 90 days, DeviceEvent after 180. MVP says that history remains. | Define that events end with the device, and show the date. | FR-ORG-005, FR-DEV-005 | — | None | Requirements reviewer, text |
| PA-35 | No story for the Read-only Operator | One of four roles appears in no story as actor; its need and use in the pilot are unproven. | Add one story or ask whether the pilot needs the role. | US-035, US-036, FR-IAM-007 | — | None | Requirements reviewer, text |
| PA-36 | Shared changes without revision | PUT assignments replaces the whole list without a revision, so two administrators can overwrite each other. POST members sends none either. | Add revision to both. | FR-POL-002, FR-DEV-007 | — | None | Requirements reviewer, text |
| PA-48 | New tests have no VS-1 mark | ACCEPTANCE_TESTS has a VS-1 column and a fixed list of 30 tests; the proposal says that parts are needed in the slice but changes neither. | Mark the VS-1 parts of AT-101, AT-107, AT-113, AT-114, and AT-121 and correct the list; extend AT-002 with an unknown organization. | AT-101, AT-107, AT-113, AT-114, AT-121 | — | None | Correction reviewer, text |
| PA-49 | A copied credential can report a removal | POST /agent/v1/uninstalled needs only the device credential, so a thief can end management of the real device. | Refuse it for suspected copies, and show an unrequested removal clearly. | FR-AGENT-010, FR-DEV-005, FR-DEV-003 | — | None | Correction reviewer, inferred |
| PA-50 | Forgotten password of a Platform Operator is not covered | The server command names only a lost second factor. | Extend FR-IAM-008 to password loss. | FR-IAM-008, AR-10 | AR-10 | None | Correction reviewer, text |

## 10. Limits

- No program exists. No product test was executed.
- Real behavior of Windows, Ubuntu desktop, and the firewall was not tested. No Windows test environment exists.
- Performance and recovery times are assumptions.
- Whether retention and the notice to employees are legally sufficient was not judged.
- "Inferred" findings follow from combining rules; the text does not state them directly.
