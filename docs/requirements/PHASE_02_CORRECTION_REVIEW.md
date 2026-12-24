# ClassGuard — Phase 02 Correction Review

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Status | `PROPOSED`; nothing here is approved, implemented, or entered in the requirements |

## 1. How to read this document

- The proposal contains **44 entries**; the number was counted by script. All 44 are listed here.
- "Independent assessment" is the result of a reviewer who wrote neither the requirements nor the proposal. The final recommendation comes from the audit, which checked the main claims against the documents.
- No correction was applied. Every correction needs Product Owner approval through D-02. "Separate decision" means that a real product choice is contained.
- All numbers in new wordings (for example 50 failures, 72 hours, 90 days) are proposed starting values. They were not measured.
- No version is in use, so no correction needs a data migration. CR-12 and CR-31 must be in the **first** released agent, because they cannot be added later.

## 2. Result

| Class | Independent reviewer | Final |
|---|---|---|
| ACCEPT | 13 | 11 |
| ACCEPT_WITH_MODIFICATION | 27 | 29 |
| NEEDS_PRODUCT_OWNER_DECISION | 4 | 4 |
| REJECT | 0 | 0 |
| NEEDS_MORE_EVIDENCE | 0 | 0 |
| **Total** | 44 | 44 |

**No direction was rejected, but 33 of 44 texts must not be entered as written.** The original location of CR-23 is wrong: the text is criterion 3 of FR-AUD-003; a criterion 4 does not exist.

## 3. Corrections that would create a security problem as written

| Danger | Corrections | Why |
|---|---|---|
| Account takeover, recovery bypass | CR-04, CR-05, CR-25 | The operator names the contact and receives the link. With password loss included, one link replaces both credentials. A pause of the waiting time can be used in pieces. |
| Privilege escalation between owners | CR-06 | One owner can reset password and second factor of another owner and act under that name. |
| Account enumeration | CR-01, CR-24 | An unknown organization is a new reason for refusal and must look like the others. |
| Cross-tenant confusion | CR-01 | Organization names may be duplicated today (FR-ORG-001), so a name selects no unique organization. |
| Unlimited guessing | CR-03 | The limit for the whole account disappears; many addresses mean many attempts, also for the second factor. |
| Device impersonation | CR-08, CR-10, CR-27, CR-28 | Rules for old keys contradict each other; data for copy detection would be deleted. |
| Insecure restoration | CR-29, CR-42 | "All keys" would include signing keys. Restoring to an earlier time brings back ended access. |
| Inconsistent revocation | CR-08, CR-10, CR-16 | A revoked device could be marked as a copy; suspected copies would still receive policies. |
| Faulty update continues | CR-14 | A version that breaks networking reports "server not reachable" and would not be counted. |

## 4. Corrections that must be decided together

| Group | Reason |
|---|---|
| CR-01, CR-07, CR-24 | One sign-in model; CR-07 alone is wrong |
| CR-04, CR-05, CR-06, CR-25, CR-32, CR-33, CR-34 | One recovery model |
| CR-08, CR-10, CR-27, CR-28 | One rule for old and new device keys |
| CR-12, CR-16, CR-17, CR-18, CR-26 | One policy model; otherwise a reversed policy is sent again without end |
| CR-11, CR-15, CR-37, CR-43 | Waiting times depend on each other |
| CR-22, CR-40 | Requirement and test promise the same limit |
| CR-29, CR-30, CR-42 | One restore model |

## 5. Overview

| ID | Source | Section | Independent assessment | Final recommendation | Security impact if used as written | Approval |
|---|---|---|---|---|---|---|
| CR-01 | AR-11 | FR-IAM-001 | NEEDS_PRODUCT_OWNER_DECISION | NEEDS_PRODUCT_OWNER_DECISION | account enumeration, cross-tenant ambiguity | Separate decision and D-02 |
| CR-02 | F-10 | FR-IAM-002 | ACCEPT | ACCEPT | — | D-02 |
| CR-03 | AR-26 | FR-IAM-003 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | distributed password guessing, second-factor guessing, lockout as a weapon | Separate decision and D-02 |
| CR-04 | AR-10 | FR-IAM-006 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | account takeover, recovery bypass | Separate decision and D-02 |
| CR-05 | AR-10 | FR-IAM-006 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | recovery bypass | Separate decision and D-02 |
| CR-06 | AR-10 | §3.1 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | account takeover, privilege escalation, audit attribution | Separate decision and D-02 |
| CR-07 | AR-11, F-01 | FR-ORG-002 | ACCEPT | ACCEPT | — | D-02 |
| CR-08 | AR-05 | FR-DEV-003 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | device impersonation, denial of service by a thief | D-02 |
| CR-09 | AR-21, F-09 | FR-DEV-004 | ACCEPT | ACCEPT | — | D-02 |
| CR-10 | AR-22, F-07 | FR-AGENT-004 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | device impersonation | D-02 |
| CR-11 | AR-12 | FR-AGENT-005 | ACCEPT | **ACCEPT_WITH_MODIFICATION** | — | D-02 |
| CR-12 | AR-07 | FR-AGENT-006 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | policy silently not applied, signed content ignored | D-02 |
| CR-13 | AR-14 | FR-AGENT-008 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | false copy signal, wrong reversal | D-02 |
| CR-14 | AR-19 | FR-AGENT-009 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | faulty update not stopped, denial of service by one device | Separate decision and D-02 |
| CR-15 | AR-12 | FR-MON-002 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | real outage hidden | Separate decision and D-02 |
| CR-16 | F-02, AR-04 | FR-POL-002 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | policy sent to a suspected copy | D-02 |
| CR-17 | AR-04 | FR-POL-003 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | endless re-application | D-02 |
| CR-18 | AR-09 | FR-POL-004 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | weaker protection after a failed change | D-02 |
| CR-19 | F-03 | FR-POL-004 | ACCEPT | ACCEPT | — | D-02 |
| CR-20 | AR-08, F-04, AR-20 | FR-POL-005 | NEEDS_PRODUCT_OWNER_DECISION | NEEDS_PRODUCT_OWNER_DECISION | lockout of administrators, normal user can prevent the firewall | Separate decision and D-02 |
| CR-21 | AR-24 | FR-INV-002 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | loss of information | D-02 |
| CR-22 | AR-15 | FR-AUD-002 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | false security, false alarm after restore | D-02 |
| CR-23 | AR-25 | FR-AUD-003 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | — | D-02 |
| CR-24 | AR-11 | §6.2 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | account enumeration | Separate decision and D-02 |
| CR-25 | AR-10 | §6.2 | NEEDS_PRODUCT_OWNER_DECISION | NEEDS_PRODUCT_OWNER_DECISION | account takeover by the operator, recovery bypass | Separate decision and D-02 |
| CR-26 | AR-04 | §6.5 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | — | D-02 |
| CR-27 | F-05 | §6.5 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | registration of a foreign key | D-02 |
| CR-28 | F-08 | §7.1 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | copy detection lost | D-02 |
| CR-29 | AR-01, AR-02, AR-03, F-06 | §8 | NEEDS_PRODUCT_OWNER_DECISION | NEEDS_PRODUCT_OWNER_DECISION | signing or backup keys in the backup, ended access returns after an older recovery point | Separate decision and D-02 |
| CR-30 | AR-22 | §8 | ACCEPT | ACCEPT | — | D-02 |
| CR-31 | AR-07 | §8 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | old weak protocol stays reachable | D-02 |
| CR-32 | AR-10 | § table | ACCEPT | ACCEPT | — | D-02 |
| CR-33 | AR-10 | § table | ACCEPT | ACCEPT | — | Separate decision and D-02 |
| CR-34 | AR-10 | AT-010 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | recovery bypass | D-02 |
| CR-35 | AR-21 | AT-028 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | — | D-02 |
| CR-36 | AR-24 | AT-054 | ACCEPT | ACCEPT | — | D-02 |
| CR-37 | AR-12 | AT-059 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | real outage hidden | D-02 |
| CR-38 | AR-20 | AT-068 | ACCEPT | **ACCEPT_WITH_MODIFICATION** | — | D-02 |
| CR-39 | AR-16 | AT-070 | ACCEPT | ACCEPT | — | D-02 |
| CR-40 | AR-15 | AT-073 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | false security | D-02 |
| CR-41 | AR-26 | AT-083 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | — | D-02 |
| CR-42 | AR-01, AR-02, F-06, F-07 | AT-088 | ACCEPT_WITH_MODIFICATION | ACCEPT_WITH_MODIFICATION | insecure restoration | D-02 |
| CR-43 | AR-12 | AT-093 | ACCEPT | ACCEPT | — | D-02 |
| CR-44 | AR-07 | AT-096 | ACCEPT | ACCEPT | — | D-02 |

## 6. All corrections

### CR-01: FR-IAM-001, Description

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-11 |
| Original text | sign in with e-mail address and password. |
| Proposed replacement | sign in with organization name, e-mail address, and password. Platform Operators use a separate sign-in. |
| Independent assessment | NEEDS_PRODUCT_OWNER_DECISION |
| **Final recommendation** | **NEEDS_PRODUCT_OWNER_DECISION** |
| Reason | The direction is right (it removes platform-wide address squatting), but a non-unique name cannot select an organization. Unknown organization is a fifth failure reason and must look the same. The separate operator sign-in has no route. Depends on D-05. |
| Conflicts | FR-ORG-001 alternative flow says duplicate organization names are allowed; no CR changes it. SRS 6.1 and FR-ORG-004 (Security) say the organization never comes from a caller-chosen value. FR-IAM-001 main flow 1 and criterion 2 are not updated. |
| Security impact if used as written | account enumeration, cross-tenant ambiguity |
| Recommended wording | FR-IAM-001 Description: 'sign in with the sign-in name of the organization, e-mail address, and password. Platform Operators use a separate sign-in without an organization.' Main flow 1: 'The user enters sign-in name, e-mail, and password.' Criterion 2: 'Unknown organization, wrong password, unknown address, disabled user, and suspended organization give the same message and status code and need equal work.' FR-ORG-001: 'The display name may be duplicated. The operator sets a sign-in name that is unique on the platform and cannot be changed in the MVP; a duplicate gives 409 to the operator only.' FR-ORG-004 and SRS 6.1: 'Before sign-in, the sign-in name only selects where the account is searched; afterwards the organization comes only from the session.' |
| MVP impact | No new capability; one more field at sign-in |
| Affected requirements | FR-IAM-001, FR-ORG-001, FR-ORG-004 |
| Affected tests | AT-001, AT-002, AT-013, AT-114 |
| Compatibility | None: nothing is deployed. Part of VS-1, so decide before the first schema. |
| Product Owner approval | Separate decision and D-02 |

### CR-02: FR-IAM-002, Description

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | F-10 |
| Original text | this may be switched off on the developer's own test system only. |
| Proposed replacement | a separate test build may omit this. A normal build has no such setting. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | A build-time difference is safer than a setting. No test proves that the normal build has no switch; add this check to AT-004. |
| Conflicts | API 'none only in VS-1' then means the test build only; AC-01.4 is kept. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | FR-IAM-002 |
| Affected tests | AT-004 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-03: FR-IAM-003, Main flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-26 |
| Original text | The system counts failures per account and per network address. |
| Proposed replacement | The system counts failures for each combination of account and address, with higher limits for the address alone. A known browser has an own count. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Counting only account+address removes every account-wide limit: an attacker with many addresses has unlimited guesses, also against the six-digit second factor when the password is known. 'Higher limits' and 'known browser' have no value or definition, so the text is not testable. |
| Conflicts | Main flow 2 and criterion 1 keep 5 failures/15 minutes without saying which count. ADR-014 keeps limits in memory, SECURITY_ARCHITECTURE section 2 in the database. No entity for a known browser in SRS 7.1. |
| Security impact if used as written | distributed password guessing, second-factor guessing, lockout as a weapon |
| Recommended wording | Main flow 1-2: 'The system counts failures (a) for each combination of account and address: 5 in 15 minutes; (b) for the address alone: 50 in 15 minutes; (c) for the account over all addresses: 50 password failures or 10 second-factor failures in 1 hour. An IPv6 address counts as its /64 network. After a limit, attempts are refused for 15 minutes. A known browser holds a random value set after a complete sign-in to this account and valid for 90 days; it has its own count (5 in 15 minutes) and is not affected by (a), (b), or (c). Unknown accounts and organizations are counted in the same way.' All numbers PROPOSED. |
| MVP impact | None |
| Affected requirements | FR-IAM-003, NFR-SEC-005 |
| Affected tests | AT-006, AT-083, AT-113 |
| Compatibility | None: nothing is deployed. New stored value 'known browser' (hash, account, expiry). |
| Product Owner approval | Separate decision and D-02 |

### CR-04: FR-IAM-006, Description

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-10 |
| Original text | A user who lost the second factor can regain access |
| Proposed replacement | A user who lost the second factor or the password can regain access |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Needed for an only owner, but recovery may replace only what was lost. |
| Conflicts | Precondition 'The user has no second factor and no recovery code left' excludes the new case. Main flow 4 and the API route recoveries/{id}/complete know only a new factor, not a new password. Combined with CR-25, one link replaces both credentials. |
| Security impact if used as written | account takeover, recovery bypass |
| Recommended wording | Description: 'A user who lost the second factor, or an owner who lost the password when no other owner can help, can regain access through a verified and visible process.' Precondition: 'The named credential is lost. The other one stays necessary.' Main flow 4: 'The user replaces only the lost credential and proves the other one. If an owner lost both, the waiting time is 72 hours.' API complete: 'link, currentPassword or factorCode, newPassword or newFactorCode'. |
| MVP impact | None |
| Affected requirements | FR-IAM-006 |
| Affected tests | AT-010, AT-112 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | Separate decision and D-02 |

### CR-05: FR-IAM-006, Criterion 1

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-10 |
| Original text | An operator-started recovery cannot be completed before 24 hours have passed. |
| Proposed replacement | An operator-started recovery cannot be completed before 24 hours without suspension have passed. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Pausing is not enough: the operator can reactivate only at night and collect 24 hours in pieces. A server that is switched off has the same effect. A recovery must also be impossible to complete during suspension. |
| Conflicts | AT-112 ('waiting time stops during suspension') reads this as pausing. The response earliestCompletion is a fixed time. |
| Security impact if used as written | recovery bypass |
| Recommended wording | 'An operator-started recovery cannot be completed before the organization has been active, and sign-in available, for 24 hours without interruption after the start. A suspension or an outage of more than 1 hour starts the time again. It cannot be completed during a suspension. earliestCompletion shows the present value.' |
| MVP impact | None |
| Affected requirements | FR-IAM-006, FR-ORG-001 |
| Affected tests | AT-010, AT-112 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | Separate decision and D-02 |

### CR-06: §3.1, after FR-IAM-008

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-10 |
| Original text | (none; new text) |
| Proposed replacement | New FR-IAM-009 "Reset a password" (MUST): an owner can start a reset for another user; the only owner uses FR-IAM-006. The link works once and for 1 hour, all sessions end, and the second factor stays necessary. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | New text; no original is expected. A forgotten password needs an answer, but the requirement is only a sentence without numbered criteria. The owner sees the link (no e-mail service). Password reset plus factor reset lets one owner, or one stolen owner session, sign in as another owner under that owner's name. MVP_DEFINITION section 12 requires approval for a new must-have. |
| Conflicts | No API route, entity, event in 7.4, or entry in FR-IAM-005/1 is proposed. Section 9 lists FR-IAM-001 to 006 and 008. With users/{id}/factor-reset, the same owner can now replace both credentials of a colleague or co-owner. |
| Security impact if used as written | account takeover, privilege escalation, audit attribution |
| Recommended wording | FR-IAM-009 Reset a password (MUST). Main flow: an owner, recently verified, starts a reset with a reason; the system shows a link once (single use, 1 hour, stored as hash); the user sets a password and confirms the existing second factor. Criteria: 1. The link is refused after use, after 1 hour, and after a newer reset. 2. All sessions of the user end when the new password is set. 3. The reset does not remove the second factor and does not activate a disabled user. 4. If password and second factor of one account are reset within 7 days, the second reset takes effect after 24 hours; the user and all owners see it and can stop it. 5. Every step is recorded without the link. 6. The own account and accounts of other organizations are refused. API: POST /api/v1/users/{id}/password-reset (Owner, Session+V, user.manage, reason -> link once, expiresAt; 409 own account); POST /api/v1/password-resets/complete (link; token, newPassword, factorCode). Add to FR-IAM-005/1, 7.1, 7.4, and 9. |
| MVP impact | New must-have FR-IAM-009; `MVP_DEFINITION.md` §12 requires approval and the name of what is delayed |
| Affected requirements | FR-IAM-009, FR-IAM-005, FR-IAM-006 |
| Affected tests | AT-008, AT-009, AT-011, AT-112 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | Separate decision and D-02 |

### CR-07: FR-ORG-002, Alternative flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-11, F-01 |
| Original text | Address already active in this organization: 409. |
| Proposed replacement | Address already active in this organization: 409. The same address in another organization is independent and causes no message. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | Removes occupation and disclosure of foreign accounts. Accounts share no password, factor, or session. |
| Conflicts | Valid only together with CR-01 (D-05); wrong if addresses stay unique on the platform. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | FR-ORG-002 |
| Affected tests | AT-114 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-08: FR-DEV-003, Main flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-05 |
| Original text | Contradicting values mark the device as "suspected copy." |
| Proposed replacement | Contradicting values, or use of a replaced key after its successor was used, mark the device as "suspected copy." |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Closes the AR-05 gap. Without limits, any very old key (old disk image, sold disk) can stop updates and tasks of a healthy device for ever. The system cannot know which computer is real; the text must say so. The holder of the valid key keeps access until revocation. |
| Conflicts | CR-10: a revoked device tries its earlier key, which is exactly 'use of a replaced key after its successor was used'. FR-AGENT-004/3 and AT-041 expect only a refusal. FR-DEV-003 stops tasks, but policy is no longer a task after CR-16. |
| Security impact if used as written | device impersonation, denial of service by a thief |
| Recommended wording | 'Contradicting values mark the device as "suspected copy." The same applies if a replaced key is used within 90 days after its successor was first used, while the device is pending or active. This request is still refused with 401. Older keys, and keys of revoked or retired devices, are only refused and recorded. The record says that the system cannot tell which computer is the real one.' Alternative flow: 'no tasks and no new policy are sent'. |
| MVP impact | Extends copy detection beyond AC-05.6 (see D-27) |
| Affected requirements | FR-DEV-003, FR-AGENT-004 |
| Affected tests | AT-027, AT-041, AT-106 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-09: FR-DEV-004, Criterion 1

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-21, F-09 |
| Original text | The next request of the device is refused with 401, at most 60 seconds after the revocation. |
| Proposed replacement | Every request that arrives after the revocation is refused with 401. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | The server can guarantee this; it cannot guarantee when a waiting agent calls. No cache may delay it. 'After the revocation' means after it was confirmed to the administrator. Withdraws F-09 correctly. |
| Conflicts | Matches AC-05.5 ('refused on its next contact'). SRS section 2 is unchanged and consistent. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | FR-DEV-004 |
| Affected tests | AT-028 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-10: FR-AGENT-004, Alternative flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-22, F-07 |
| Original text | Renewal is interrupted: the old credential still works. |
| Proposed replacement | Renewal is interrupted: the old credential still works. The agent keeps the earlier key for 7 days and tries both keys once per hour after a refusal. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Retention is safe only because the server normally refuses the earlier key. After a restore it becomes valid again for everyone who holds it. After falling back the agent must renew at once. |
| Conflicts | FR-AGENT-005 allows one question per hour after 401; 'both keys once per hour' means two. CR-08 marks a fallback attempt as a copy if the state is not checked. FR-AGENT-004 main flow 3. |
| Security impact if used as written | device impersonation |
| Recommended wording | 'Renewal is interrupted: the old credential still works. The agent keeps the earlier key for 7 days after the renewal and then deletes it. After a 401 it tries the earlier key once; then it asks at most once per hour, using the two keys in turn. If the server accepts the earlier key, the agent renews at once. The server never accepts any key of a revoked or retired device.' |
| MVP impact | None |
| Affected requirements | FR-AGENT-004, FR-AGENT-005 |
| Affected tests | AT-041, AT-103, AT-106 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-11: FR-AGENT-005, Main flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-12 |
| Original text | then doubles the time up to 5 minutes, with random variation. |
| Proposed replacement | then doubles the time up to 2 minutes, with random variation. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | At 1,000 waiting devices about 8 requests per second. The 2 minutes should include the variation; otherwise the 8 minutes of CR-15 have no reserve. The 5-minute spread by 503 exists only in the architecture. The auditor changed the class: without "including," the longest wait has no exact limit, and CR-15 depends on it. |
| Conflicts | FR-AGENT-005/1 (6 minutes) stays satisfied. |
| Security impact if used as written | No new risk found |
| Recommended wording | 'then doubles the time up to 2 minutes, including the random variation.' |
| MVP impact | None |
| Affected requirements | FR-AGENT-005, NFR-SCALE-002 |
| Affected tests | AT-042, AT-059, AT-093 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-12: FR-AGENT-006, Alternative flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-07 |
| Original text | Unknown type, invalid content, or expired task: the agent refuses it and reports the reason. |
| Proposed replacement | Unknown type, invalid content, or expired task: the agent refuses it and reports the reason. Unknown fields outside the tasks are ignored. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | 'Outside the tasks' includes the policy answer and the signed release description. An unknown setting must be visible, and an unknown field in a signed description must not be ignored. |
| Conflicts | CR-17: an agent that ignores an unknown setting calculates another checksum for ever and is sent the policy at every heartbeat. FR-POL-004 requires 'not supported'. |
| Security impact if used as written | policy silently not applied, signed content ignored |
| Recommended wording | 'Unknown type, invalid content, or expired task: the agent refuses it and reports the reason. Unknown fields in the frame of a server answer are ignored. An unknown setting in a policy is reported as "not supported," and the known settings are applied. A signed release description with an unknown field is refused unless the description marks the field as optional.' |
| MVP impact | None |
| Affected requirements | FR-AGENT-006, FR-POL-004, FR-AGENT-008 |
| Affected tests | AT-045, AT-109 |
| Compatibility | None: nothing is deployed. Must be in the first released agent; it cannot be added later to agents that already refuse. |
| Product Owner approval | D-02 |

### CR-13: FR-AGENT-008, Criterion 4

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-14 |
| Original text | The credential and the applied policy survive an update. |
| Proposed replacement | The credential and the applied policy survive an update and also a return to the earlier version. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | The criterion is right, but restoring a complete state copy is unsafe. The 'no renewal during a trial' rule exists only as an architecture note. |
| Conflicts | CR-18: if a policy starts during the trial, returning to the copied state loses the saved original value. Copying back identity, counter, and finished tasks can restore an old key or repeat a task. |
| Security impact if used as written | false copy signal, wrong reversal |
| Recommended wording | 'The credential and the applied policy survive an update and also a return to the earlier version. Until the new version is confirmed, the agent does not renew its credential and does not apply a changed policy. The heartbeat counter and the list of finished tasks never go back.' |
| MVP impact | None |
| Affected requirements | FR-AGENT-008 |
| Affected tests | AT-048, AT-116 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-14: FR-AGENT-009, Criterion 2

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-19 |
| Original text | The release stops automatically when 2 devices or 5% of the stage have failed, whichever is larger. |
| Proposed replacement | The release stops automatically at the first failure in stages below 40 devices, otherwise at 5%. "Server not reachable" is counted separately. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | The first-failure rule and the limit of 40 are calculated correctly. The second sentence opens a hole: a version that breaks networking reports exactly 'server not reachable' and would never stop the release. In addition, one device (or its local administrator) can stop the update for all customers without a way back. **Open disagreement** with the requirements reviewer; see audit report §8, no. 1. |
| Conflicts | FR-AGENT-008 alternative flow. FR-AGENT-009/3 and the API give no way to continue a stopped release. |
| Security impact if used as written | faulty update not stopped, denial of service by one device |
| Recommended wording | 'The release stops automatically at the first failure in stages below 40 devices, otherwise when 5% of the stage have failed. A return because the server was not reachable counts as a failure, unless the server itself recorded an interruption in this time. Devices without contact for 1 hour after the download are shown as "no answer"; a next stage needs a confirmation that names their number. After a stop, the operator can repeat the same stage once, with a recorded reason.' |
| MVP impact | None |
| Affected requirements | FR-AGENT-009, FR-AGENT-008 |
| Affected tests | AT-049, AT-120 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | Separate decision and D-02 |

### CR-15: FR-MON-002, Criterion 4

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-12 |
| Original text | A failure of the server itself does not create an offline event for every device. |
| Proposed replacement | A failure of the server itself creates no offline event for devices that return within 8 minutes. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | It is unclear from when 8 minutes count and what is shown meanwhile. Showing 'online' would be false (MF-06: show honestly). Repeated restarts would extend the period without end. |
| Conflicts | AC-06.2 and FR-MON-002/1 (offline after 180 to 200 seconds) stay without an exception. NFR-SCALE-002 allows 10 minutes for the return, so a permitted return after minute 8 still creates events. |
| Security impact if used as written | real outage hidden |
| Recommended wording | Criterion 4: 'After an interruption of the server or database of more than 60 seconds, a device without a new heartbeat is shown as "being checked" with its last contact, neither online nor offline. This lasts at most 8 minutes after the end of the interruption and is not extended by further restarts within 30 minutes. Devices that return in this time get no offline event; all others become offline with their real last contact.' Criterion 1: add 'except in the period of criterion 4'. AC-06.2 needs the same exception. |
| MVP impact | AC-06.2 needs an exception |
| Affected requirements | FR-MON-002, NFR-SCALE-002 |
| Affected tests | AT-058, AT-059, AT-093 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | Separate decision and D-02 |

### CR-16: FR-POL-002, Main flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | F-02, AR-04 |
| Original text | 4. The system creates tasks. |
| Proposed replacement | 4. The effective settings of the devices change; each device receives them with its next heartbeat. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Resolves F-02, but the policy leaves the protection of the task rules. The remaining texts must follow. |
| Conflicts | FR-AGENT-006 still names 'apply policy' as a task type; FR-DEV-003 forbids only tasks; AC-13.5 requires identity, expiry, and result for tasks. |
| Security impact if used as written | policy sent to a suspected copy |
| Recommended wording | '4. The effective settings of the devices change; each active device that is not a suspected copy receives them after its next heartbeat.' FR-AGENT-006 Description: 'collect inventory, update agent, retire. Policies are delivered by FR-POL-003.' |
| MVP impact | None |
| Affected requirements | FR-POL-002, FR-AGENT-006, FR-DEV-003 |
| Affected tests | AT-044, AT-064, AT-106 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-17: FR-POL-003, Main flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-04 |
| Original text | The heartbeat contains the policy version in effect. |
| Proposed replacement | The heartbeat contains a checksum of the settings in effect. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | A checksum solves AR-04 only if it covers the received policy, not the real state, and also contains policy and version. The server should calculate it; two implementations would differ. It is no proof that the device really applied anything. |
| Conflicts | FR-POL-005/2: after a reversal the settings really in effect differ from the policy, so the checksum never matches and the failed version is sent again. FR-POL-004/1 needs the version. FR-POL-005: 'an administrator can apply the policy again' has no effect if the content is equal. CR-12. |
| Security impact if used as written | endless re-application |
| Recommended wording | '1. The heartbeat contains the policy checksum that the server sent with the last policy received. The server calculates it from the complete effective policy: settings, values, and the source policy and version of each. 2. If it differs from the present value, the server sends the current policy.' |
| MVP impact | None |
| Affected requirements | FR-POL-003, FR-POL-004, FR-POL-005 |
| Affected tests | AT-064, AT-065, AT-068, AT-105 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-18: FR-POL-004, Main flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-09 |
| Original text | 1. Save the earlier value. |
| Proposed replacement | 1. Save the original value once, when management of the setting begins. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Correct for the end of management. But if version 1 (lock 10 minutes) works and version 2 (5 minutes) fails, only the original value (for example no lock) is available for the reversal. |
| Conflicts | FR-POL-005 main flow 2 and criterion 3 use 'earlier value' for two different values. CR-13. |
| Security impact if used as written | weaker protection after a failed change |
| Recommended wording | '1. Save the original value once, when management of the setting begins. Before each change, also save the last confirmed value.' FR-POL-005 main flow 2: 'restores the last confirmed value.' FR-POL-005/3: 'After the end of the last assignment, the original value is active again, and the saved value is deleted.' |
| MVP impact | None |
| Affected requirements | FR-POL-004, FR-POL-005, FR-DEV-005 |
| Affected tests | AT-063, AT-067, AT-111 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-19: FR-POL-004, Criterion 1

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | F-03 |
| Original text | Each device shows pending, applied, failed, or not supported, with version and time. |
| Proposed replacement | Each device shows pending, applied, failed, or not supported, with version, time, and reason, for example "restart needed." |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | Clear and testable with AT-066 once the test names the restart case on Windows. |
| Conflicts | Superset of AC-12.3; the API already has a reason. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | FR-POL-004 |
| Affected tests | AT-066 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-20: FR-POL-005, Acceptance criteria

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-08, F-04, AR-20 |
| Original text | If a firewall change cuts the agent's connection, it is reversed within 6 minutes without a visit. |
| Proposed replacement | If a firewall change prevents a new connection of the agent, it is reversed within 6 minutes without a visit. New criterion: the firewall is not turned on if an active remote access would be blocked; the reason names the port. |
| Independent assessment | NEEDS_PRODUCT_OWNER_DECISION |
| **Final recommendation** | **NEEDS_PRODUCT_OWNER_DECISION** |
| Reason | The new-connection rule is right. 'Active remote access' is undefined. If every listening port counts, a normal user can open one and so prevent the firewall. The ufw manual confirms that enabling may drop existing connections even with a permitting rule. Windows behavior is not tested. |
| Conflicts | D-07 is open. AC-12.1 and MF-12 expect the firewall to be turned on. |
| Security impact if used as written | lockout of administrators, normal user can prevent the firewall |
| Recommended wording | Criterion 1: 'If a firewall change prevents a new connection of the agent (new name lookup, new connection), it is reversed within 6 minutes without a visit.' New criterion 5: 'The firewall is not turned on if a known remote-access service (SSH, Windows Remote Desktop, xrdp, VNC, WinRM) that is run by a system service listens on a network address and the present rules would block it or permit it only for some addresses. The result is "failed: remote access would be blocked" with service and port. Ports of programs started by normal users do not count.' |
| MVP impact | Limits AC-12.1: the firewall is not turned on in some cases |
| Affected requirements | FR-POL-005, FR-POL-004 |
| Affected tests | AT-068, AT-110 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | Separate decision and D-02 |

### CR-21: FR-INV-002, Criterion 2

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-24 |
| Original text | An unreadable state is shown as unknown and never as on. |
| Proposed replacement | A state that is unreadable or can be changed unnoticed by the user is shown as unknown and never as on. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | 'Can be changed unnoticed by the user' covers almost everything if the user is a local administrator, so all states would be unknown. A state known to be off would also become unknown. |
| Conflicts | FR-INV-002/1 (on and off equal the real state); AC-07.3. If the screen-lock policy sets only a default, policy says 'applied' and health says 'unknown'. |
| Security impact if used as written | loss of information |
| Recommended wording | 'A state that is unreadable is shown as unknown. A screen lock that a user without administrator rights can switch off is shown as on only if the system setting is locked against changes; otherwise as unknown with the reason "can be changed by the user." A state that was read as off is shown as off.' FR-POL-004: 'Applying the screen lock also locks the setting for normal users.' |
| MVP impact | None |
| Affected requirements | FR-INV-002, FR-POL-004 |
| Affected tests | AT-054 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-22: FR-AUD-002, Main flow

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-15 |
| Original text | A daily check verifies the chain and saves the latest value outside the database. |
| Proposed replacement | A daily check verifies the chain, compares it with all values saved outside, and saves the latest value there. Owners can see the current value. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Comparison is needed; the text promises more than possible and does not cover retention and restore. |
| Conflicts | FR-AUD-002/2 promises discovery of every change by the next check; changes since the last external value cannot be found after a recalculation. FR-ORG-005/FR-AUD-002/3 (retention) and CR-29 (restore) make old external values disappear from the chain. No API field shows the value. |
| Security impact if used as written | false security, false alarm after restore |
| Recommended wording | '2. At least once per hour, the system saves the latest value outside the database. A daily check verifies the chain and compares it with every value saved outside whose record still exists. Retention and restore write a record with the last removed or lost position. Owners can see and copy the current value of their own chain.' Criterion 2: '... is found by the next check, if the record is older than the last value saved outside.' API GET /api/v1/audit-events: add chainValue. |
| MVP impact | None |
| Affected requirements | FR-AUD-002, FR-ORG-005 |
| Affected tests | AT-073, AT-117 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-23: FR-AUD-003, Criterion 4

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-25 |
| Original text | Owners see actions of the Platform Operator that concern their organization. |
| Proposed replacement | Owners see actions of the Platform Operator that concern their organization, including agent releases for their devices. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Useful and small. The location must be corrected, and the additional records must be permitted. |
| Conflicts | The quoted text is criterion 3; FR-AUD-003 has no criterion 4. FR-AUD-001/1 demands exactly one record per action. |
| Security impact if used as written | No new risk found |
| Recommended wording | FR-AUD-003 criterion 3: 'Owners see actions of the Platform Operator that concern their organization, including start and stop of an agent release stage that contains their devices, with the version.' FR-AUD-001/1: '... exactly one record in each affected log.' 7.4 Platform: 'release stage started or stopped: also in each affected organization'. |
| MVP impact | None |
| Affected requirements | FR-AUD-003, FR-AUD-001 |
| Affected tests | AT-070, AT-074, AT-122 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-24: §6.2, POST /api/v1/session

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-11 |
| Original text | \| `email`, `password` \| `nextStep` |
| Proposed replacement | \| `organization`, `email`, `password` \| `nextStep` |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Field name must match the unique sign-in name, and operators need a route. |
| Conflicts | Same as CR-01; operators have no route. |
| Security impact if used as written | account enumeration |
| Recommended wording | POST /api/v1/session: `signInName`, `email`, `password` -> `nextStep`. New: POST /api/v1/operator-session: `email`, `password` -> `nextStep`; same neutral answers and limits (FR-IAM-003). POST /api/v1/organizations: add `signInName`; 409 already used. |
| MVP impact | No new capability; one more route |
| Affected requirements | FR-IAM-001, FR-ORG-001, FR-IAM-003 |
| Affected tests | AT-002, AT-114 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | Separate decision and D-02 |

### CR-25: §6.2, recovery

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-10 |
| Original text | \| `ownerEmail`, `reason` \| `recoveryId`, `earliestCompletion` \| |
| Proposed replacement | \| `ownerEmail`, `reason`, `verifiedContact` \| `recoveryId`, `earliestCompletion`, `link` (once) \| |
| Independent assessment | NEEDS_PRODUCT_OWNER_DECISION |
| **Final recommendation** | **NEEDS_PRODUCT_OWNER_DECISION** |
| Reason | The operator names the contact and also receives the link, so nothing independent is checked. Today a new factor alone is not enough, because the password remains; with CR-04 as written the link would replace both. Residual trust in one operator is a product decision. |
| Conflicts | FR-IAM-006 Security (visibility replaces a second approver) fails for an only owner. CR-04 removes the password barrier. |
| Security impact if used as written | account takeover by the operator, recovery bypass |
| Recommended wording | Request: `ownerId` (existing active owner), `lost` (password, factor, both), `reason`. Response: `recoveryId`, `earliestCompletion`, `link` (once; useless before that time). FR-IAM-006: 'The contact for recovery is recorded when the organization is created or by an owner, never during a recovery; a change works after 7 days. The operator records how this contact was reached. The notice shows owner, reason, and contact to all users of the organization during the waiting time and for 30 days afterwards. For an only owner the waiting time is 72 hours.' |
| MVP impact | None |
| Affected requirements | FR-IAM-006, FR-ORG-001 |
| Affected tests | AT-010, AT-112 |
| Compatibility | None: nothing is deployed. New personal data: recovery contact (7.1, 7.2). |
| Product Owner approval | Separate decision and D-02 |

### CR-26: §6.5, heartbeat

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-04 |
| Original text | `counter`, `startId`, `agentVersion`, `policyVersion`, `keyProtection` |
| Proposed replacement | `counter`, `startId`, `agentVersion`, `policyChecksum`, `keyProtection` |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Incomplete: the agent must receive the value that it sends back. |
| Conflicts | GET /agent/v1/policy returns only policyVersion, and policy-results still uses it. |
| Security impact if used as written | No new risk found |
| Recommended wording | Heartbeat: `counter`, `startId`, `agentVersion`, `policyChecksum`, `keyProtection`. GET /agent/v1/policy response: `policyChecksum`, `settings` with source policy and version. POST policy-results: `policyChecksum`, `policyId`, `policyVersion`, `setting`, `result`, `reason`, `time`. |
| MVP impact | None |
| Affected requirements | FR-POL-003, FR-POL-004 |
| Affected tests | AT-064, AT-105 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-27: §6.5, credential

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | F-05 |
| Original text | \| `newPublicKey` \| credential, `expiresAt` \| |
| Proposed replacement | \| `newPublicKey`, `proof` \| credential, `expiresAt` \| |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Right, but `proof` is not defined. |
| Conflicts | FR-AGENT-004 does not mention the proof. The claim that AT-041 already covers it is wrong: AT-041 has no false proof. |
| Security impact if used as written | registration of a foreign key |
| Recommended wording | `newPublicKey`, `proof` (signature with the new key over device identity, fingerprint of the current key, and new public key); additional error 422 proof invalid. The same new key sent again gives the same answer. FR-AGENT-004 main flow 2: 'It requests a new credential using the old one and proves possession of the new key.' AT-041: add 'false or missing proof: refused, old credential works'. |
| MVP impact | None |
| Affected requirements | FR-AGENT-004 |
| Affected tests | AT-041 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-28: §7.1, DeviceHeartbeat

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | F-08 |
| Original text | Latest state stays; single entries 7 days |
| Proposed replacement | Only the latest state is stored |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Removing single heartbeats is right, but the data needed for copy detection must stay. |
| Conflicts | FR-DEV-003 and COMMUNICATION_ARCHITECTURE section 5: a copy is found when an earlier start identifier appears again. With only the latest state, an earlier identifier looks like a restart. |
| Security impact if used as written | copy detection lost |
| Recommended wording | 'Only the latest state, plus the last 50 start identifiers with their highest counter, for at most 7 days' |
| MVP impact | None |
| Affected requirements | FR-DEV-003, FR-MON-001 |
| Affected tests | AT-027 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-29: §8, NFR-REL-002

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-01, AR-02, AR-03, F-06 |
| Original text | One backup per day. At most 24 hours of data are lost, and restoring takes at most 4 hours. |
| Proposed replacement | Daily base backup and continuous log archiving outside the server, including all keys and settings. At most 5 minutes of data are lost, and restoring takes at most 4 hours. Ended access stays ended, except for this period. |
| Independent assessment | NEEDS_PRODUCT_OWNER_DECISION |
| **Final recommendation** | **NEEDS_PRODUCT_OWNER_DECISION** |
| Reason | Continuous archiving is technically suitable, and a physical backup avoids the AR-03 problem. PostgreSQL archives only completed segments, so archive_timeout is necessary; configuration files are not included; if archiving fails, the disk fills and the database stops (PostgreSQL manual). The 5 minutes apply only to loss of the server. After an error or attack, one must restore to an earlier time, and then all later revocations are gone, because the journal was removed. The experiment confirmed two points: a gap in the archive is not reported, and later revocations can be applied again (PA-51, PA-44). |
| Conflicts | NFR-SEC-004 (signing keys not on the server) and SECURITY_ARCHITECTURE section 6: 'all keys' literally includes signing keys and the private backup key. NFR-PRIV-002 (35 days). D-06 is open. |
| Security impact if used as written | signing or backup keys in the backup, ended access returns after an older recovery point |
| Recommended wording | 'Daily base backup and continuous log archiving outside the server, encrypted before transfer, together with the field encryption key, configuration, and TLS files of the server, but never a signing key or the private backup key. After loss of the server, at most 5 minutes of data are lost; restoring takes at most 4 hours. If the archive is more than 5 minutes behind, the operations view shows a warning. After every restore: sessions, links, open tokens, and recoveries end; releases stop; and all revocations and disabled users recorded in the archive after the chosen time are applied again before anyone is admitted. Owners are told the lost period.' Audit addition: 'The last confirmed archive position is stored outside the server. If the archive is not complete up to this position, the service stays closed.' |
| MVP impact | None |
| Affected requirements | NFR-REL-002, NFR-SEC-004, NFR-SEC-010, NFR-PRIV-002, FR-ADM-004 |
| Affected tests | AT-088, AT-102, AT-103, AT-108 |
| Compatibility | None: nothing is deployed. At 16 MB per segment and 5 minutes about 4.6 GB per day before compression. |
| Product Owner approval | Separate decision and D-02 |

### CR-30: §8, NFR-REL-002, Verified when

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-22 |
| Original text | devices reconnect without a new enrollment. |
| Proposed replacement | devices enrolled before the lost period reconnect without a new enrollment. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | Honest and testable. Devices enrolled in the lost period need a new token; used tokens must not become usable again (CR-29). |
| Conflicts | Consistent with AC-13.6. Needs CR-10 for keys renewed in the lost period. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | NFR-REL-002, FR-AGENT-004 |
| Affected tests | AT-088, AT-103 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-31: §8, NFR-MAINT-004

| Field | Content |
|---|---|
| File | `requirements/SRS.md` |
| Source | AR-07 |
| Original text | The server supports the current and the previous agent version. |
| Proposed replacement | The server supports the current and the previous agent version completely, and heartbeat and update for every agent with a valid credential. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | 'Heartbeat and update' leaves out renewal, download, and results, so an old agent cannot finish an update and may expire. Without an exception, a version with a known weakness must be served for ever. |
| Conflicts | NFR-DEPLOY-003. NFR-MAINT-002 effort for one developer. |
| Security impact if used as written | old weak protocol stays reachable |
| Recommended wording | 'The server supports the current and the previous agent version completely. For every older version with a valid credential it supports heartbeat, credential renewal, and the update task with download and result. A version with a known weakness can be limited to the update task.' |
| MVP impact | None |
| Affected requirements | NFR-MAINT-004 |
| Affected tests | AT-096, AT-109 |
| Compatibility | None: nothing is deployed. Fixes the agent protocol from the first release on. |
| Product Owner approval | D-02 |

### CR-32: § table, US-005

| Field | Content |
|---|---|
| File | `requirements/USER_STORIES.md` |
| Source | AR-10 |
| Original text | regain access after losing my second factor |
| Proposed replacement | regain access after losing my second factor or password |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | Follows CR-04. |
| Conflicts | None; add FR-IAM-009 to the requirement column. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | FR-IAM-006, FR-IAM-009 |
| Affected tests | AT-112 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-33: § table, new row

| Field | Content |
|---|---|
| File | `requirements/USER_STORIES.md` |
| Source | AR-10 |
| Original text | (none; new text) |
| Proposed replacement | New US-040: As an Owner, I want to start a password reset for a colleague, so that a forgotten password does not end their work. (FR-IAM-009) |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | New text; no original is expected. Correct story; the only owner is covered by US-005. |
| Conflicts | Depends on CR-06. The VS-1 column is missing; value: '—'. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | Belongs to the new must-have FR-IAM-009 |
| Affected requirements | FR-IAM-009 |
| Affected tests | AT-112 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | Separate decision and D-02 |

### CR-34: AT-010

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-10 |
| Original text | Operator starts recovery; try to finish after 1 hour; |
| Proposed replacement | Operator starts recovery; try to finish after 1 hour; suspend the organization for a time; |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | The action is added without an expected result, so the test proves nothing about suspension. |
| Conflicts | CR-05; AT-112 tests the same. |
| Security impact if used as written | recovery bypass |
| Recommended wording | Action: '...; try to finish after 1 hour; suspend the organization after 20 hours and reactivate it; try to finish 5 hours later; ...' Expected: 'Refused both times; the 24 hours start again at the reactivation; stopped; then completed; ...' |
| MVP impact | None |
| Affected requirements | FR-IAM-006 |
| Affected tests | AT-010 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-35: AT-028

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-21 |
| Original text | Revoke an online device. \| The next request, within 60 seconds, is refused. |
| Proposed replacement | Revoke an online device, a waiting device, and a device during a download. \| Every later request is refused. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | It is not said what happens to a running download. A request that began earlier may finish. |
| Conflicts | CR-09. |
| Security impact if used as written | No new risk found |
| Recommended wording | 'Revoke an online device, a waiting device, and a device during a download; then call every agent route. \| Every request that starts after the revocation was confirmed gets 401 on every route. A running download may end, but its result is refused.' |
| MVP impact | None |
| Affected requirements | FR-DEV-004 |
| Affected tests | AT-028 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-36: AT-054

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-24 |
| Original text | test a system without a readable state. |
| Proposed replacement | test a system without a readable state; change the lock as a normal user. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | Executable on a standard desktop. |
| Conflicts | Expected result follows CR-21 (unknown if the user can change it). |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | FR-INV-002 |
| Affected tests | AT-054 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-37: AT-059

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-12 |
| Original text | stop the server for 10 minutes. |
| Proposed replacement | stop the server for 10 minutes with agents that have reached the longest waiting time. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | The test must also show that a real outage is not hidden. |
| Conflicts | CR-15. |
| Security impact if used as written | real outage hidden |
| Recommended wording | '...; stop the server for 10 minutes with agents that have reached the longest waiting time; keep one device switched off. \| One event for each change; no offline event for returning devices; the switched-off device is never shown as online after the restart and is offline within 9 minutes.' |
| MVP impact | Follows CR-15 (AC-06.2) |
| Affected requirements | FR-MON-002 |
| Affected tests | AT-059 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-38: AT-068

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-20 |
| Original text | Apply a firewall setting that blocks the server. |
| Proposed replacement | Apply a firewall setting that blocks new connections to the server while one is open. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Tests AR-20 directly. The auditor changed the class: the requirements reviewer showed that no MVP setting can block the server by itself, so the preparation must be part of the test (PA-05). |
| Conflicts | The MVP setting is only 'firewall on', so the test computer needs a prepared rule that blocks outgoing traffic. |
| Security impact if used as written | No new risk found |
| Recommended wording | 'Prepare a local rule set that permits only the existing connection to the server, so that turning on the firewall blocks new ones. Apply the policy while a connection is open.' |
| MVP impact | None |
| Affected requirements | FR-POL-005 |
| Affected tests | AT-068 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-39: AT-070

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-16 |
| Original text | including refused ones. |
| Proposed replacement | including each kind of refusal. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | Closes the test gap of AR-16. 'Each kind' means: missing permission, missing verification, invalid value, conflict, foreign identifier. |
| Conflicts | None. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | FR-AUD-001 |
| Affected tests | AT-070 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-40: AT-073

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-15 |
| Original text | Change, remove, and insert records directly in the database; |
| Proposed replacement | Change, remove, and insert records directly in the database, also with a recalculated chain; |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Needs the limit of CR-22. |
| Conflicts | FR-AUD-002/2; expected result 'each manipulation is found' cannot be reached for records newer than the last external value. |
| Security impact if used as written | false security |
| Recommended wording | 'Change, remove, and insert records directly in the database, also with a recalculated chain, before and after the last value saved outside; run retention. \| Every manipulation before the last external value is found; the later part is documented as a known limit; retention causes no false alarm.' |
| MVP impact | None |
| Affected requirements | FR-AUD-002 |
| Affected tests | AT-073, AT-117 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-41: AT-083

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-26 |
| Original text | use the service from another account at the same time. |
| Proposed replacement | use the service from another account at the same time, also behind the same address. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | Only account and device limits can leave others behind the same address unaffected. |
| Conflicts | NFR-SEC-005 has limits per address (enrollment, CR-03). 'Exceed each limit' and 'other account behind the same address not affected' exclude each other for them. |
| Security impact if used as written | No new risk found |
| Recommended wording | 'Exceed each limit; use the service from another account at the same time, for limits per account or device also behind the same address. \| 429 with waiting time; the other account is not affected. For limits per address, only this address is affected, and known browsers can still sign in.' |
| MVP impact | None |
| Affected requirements | NFR-SEC-005, FR-IAM-003 |
| Affected tests | AT-083 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-42: AT-088

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-01, AR-02, F-06, F-07 |
| Original text | Works within 4 hours; devices reconnect; unreadable without the key. |
| Proposed replacement | Works within 4 hours; row numbers are equal; devices reconnect; ended access stays ended; unreadable without the key. |
| Independent assessment | ACCEPT_WITH_MODIFICATION |
| **Final recommendation** | **ACCEPT_WITH_MODIFICATION** |
| Reason | 'Row numbers are equal' needs a reference at the same point in time. |
| Conflicts | CR-29 permits an exception for the lost period, the test does not. AT-108 repeats part of it. |
| Security impact if used as written | insecure restoration |
| Recommended wording | '... \| Works within 4 hours; row numbers equal the values recorded at the restored point; devices reconnect; access ended before this point stays ended, and the lost period is shown; unreadable without the key.' |
| MVP impact | None |
| Affected requirements | NFR-REL-002, NFR-SEC-010 |
| Affected tests | AT-088 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-43: AT-093

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-12 |
| Original text | Restart the server with 1,000 simulated devices. |
| Proposed replacement | Stop the server for 10 minutes and start it again with 1,000 simulated devices that are waiting. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | The real worst case instead of a short restart; matches CR-11. |
| Conflicts | None. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | NFR-SCALE-002 |
| Affected tests | AT-093 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

### CR-44: AT-096

| Field | Content |
|---|---|
| File | `requirements/ACCEPTANCE_TESTS.md` |
| Source | AR-07 |
| Original text | with the current and previous agent version. |
| Proposed replacement | with the current and previous agent version; test the update of an older one. |
| Independent assessment | ACCEPT |
| **Final recommendation** | **ACCEPT** |
| Reason | Executable once a third version exists; until then with a simulated older protocol. |
| Conflicts | Overlaps AT-109. |
| Security impact if used as written | No new risk found |
| Recommended wording | As proposed |
| MVP impact | None |
| Affected requirements | NFR-MAINT-004 |
| Affected tests | AT-096 |
| Compatibility | None: nothing is deployed. |
| Product Owner approval | D-02 |

## 7. New tests AT-101 to AT-122 from the proposal

AT-115 is not used. The tests exist only as text; none was executed.

| Test | Assessment | Note |
|---|---|---|
| AT-101 | ACCEPT | Executable. Also from another name of the same domain, which SameSite does not stop. |
| AT-102 | ACCEPT | Finds AR-01. The person also needs access to the outside storage, which must not depend on the lost server. |
| AT-103 | MODIFY | Add: wait until the log was archived; a second run with a revocation in the lost period (shown to owners); a third run with an earlier recovery point. |
| AT-104 | MODIFY | NFR-DEPLOY-002 does not contain the expected property; the requirement must be extended first. |
| AT-105 | MODIFY | Add: failed and reversed setting is not sent again; equal content published again is delivered; unknown setting causes no repetition. |
| AT-106 | MODIFY | Add: revoked device that tries its earlier key is not marked; key replaced more than 90 days ago does not mark; restored server does not mark. |
| AT-107 | ACCEPT | Covers AR-06 and AR-27. The list must include TRUNCATE rights and views. |
| AT-108 | MODIFY | Not executable as written: the private key is offline. Check before encryption on every run; complete restore monthly. Take row numbers from the same snapshot, plus a checksum of selected tables. |
| AT-109 | MODIFY | Add credential renewal of the old agent, an unknown policy setting (not supported), and an unknown field in a signed description (refused). |
| AT-110 | MODIFY | Add a port opened by a normal user, which must not prevent the firewall. Windows part cannot be run at present. |
| AT-111 | MODIFY | Add: version 1 works, version 2 fails, value of version 1 is active again; original value 'off' returns at the end. |
| AT-112 | MODIFY | Waiting time must start again, not pause. Add repeated short suspensions, both credentials lost, and an owner who resets password and factor of a co-owner. |
| AT-113 | MODIFY | Only one foreign address is tested. Add many addresses, second-factor guessing with a known password, and an unknown account. |
| AT-114 | MODIFY | Add equal display names of two organizations, unknown organization, and operator sign-in; all refusals identical. |
| AT-116 | MODIFY | Add: counter and finished tasks do not go back; no copy signal; policy change during the trial. |
| AT-117 | MODIFY | 'Every manipulation is found' is impossible after the last external value; state the limit. |
| AT-118 | MODIFY | No requirement and no value for the permitted step. Add several small steps signed with the stolen key and an agent that was offline during the change. |
| AT-119 | ACCEPT | Simple check that no package source remains on the device. |
| AT-120 | MODIFY | Add a version that cannot connect while the server works: it must stop the release. |
| AT-121 | ACCEPT | Proves separation of accounts, not protection within the application role. |
| AT-122 | ACCEPT | Also check that an organization without affected devices sees no record. |
