# ClassGuard — Software Requirements Specification (MVP)

| Field | Value |
|---|---|
| Version | 1.3-draft |
| Date | 2026-12-24 |
| Status | MVP scope (D-01) and corrections CR-01 to CR-44 (D-02), and the texts of the approved decisions in the register §1.1 and §1.2: `APPROVED` by the Product Owner on 2026-12-24. The texts from D-60 to D-66 (volume of the audit log, storage, overload, operator setup) follow decisions that are `APPROVED WITH CONDITIONS`; **these texts are `PROPOSED` and not final** before an independent check. The texts from D-70, D-72 to D-74, and D-76 (F-1, F-3 to F-5, F-7) are `PROPOSED` as well; D-71 (F-2) changes only the plan of M1. The texts from D-75 (F-6, version 2) and D-77 (K-21) are `PROPOSED` too. Open points: §11.3. The complete document stays `PROPOSED`, because 29 findings have no approved text yet (§11). |
| Scope source | `docs/product/MVP_DEFINITION.md` (30 must-have and 3 should-have capabilities) |
| Decisions | `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` |

This document does not name a technology and contains no physical database design. Product context is in `docs/product/`.

## 1. Conventions

- **IDs:** `FR-` functional and `NFR-` non-functional requirement, `US-` user story, `AT-` acceptance test.
- **Criteria** are numbered per requirement. `FR-IAM-001/2` means the second criterion of FR-IAM-001. "[AC-01.1]" shows the related criterion in the MVP definition.
- **Priority:** MUST is needed for the MVP; SHOULD can be cut. No COULD items are included.
- **VS-1** is the first vertical slice.
- **Numbers** such as times and limits are starting values. None was measured. The architecture must make them easy to change.
- **Actors:** Platform Operator, Owner, IT Administrator, Read-only Operator, Device user, Endpoint agent, System.
- **Controlled clock** means that a test can move time forward without waiting.

## 2. Core workflows

| Workflow | Success | Failure | Requirements |
|---|---|---|---|
| A. Sign in | Sign-in name of the organization, address, password, and second factor open a session | Neutral refusal; waiting time after repeated failures | FR-IAM-001 to FR-IAM-003 |
| A. End a session | Server ends it after sign-out, 30 minutes without activity, or 12 hours | Old session gets 401 | FR-IAM-004 |
| A. Help after a loss | Password reset by an owner; recovery with waiting time by the operator | A second reset within 7 days waits 24 hours; owners can stop it | FR-IAM-006, FR-IAM-009 |
| A. Restrict an account | Disabled user loses access at once | Last owner cannot be disabled | FR-ORG-003 |
| B. Create the first operator | Command on the server gives a short-lived link | No default account exists | FR-IAM-008 |
| B. Create an organization | Organization and owner invitation exist | Invalid input changes nothing | FR-ORG-001 |
| B. Invite and assign a role | Person signs in with the chosen role | Old, used, or cancelled link is refused | FR-ORG-002, FR-ORG-003 |
| B. Isolate organizations | Only own data is visible | Foreign identifiers give 404 and are recorded | FR-ORG-004 |
| C. Enroll | Device gets its own identity and becomes active | Bad token is refused; lost answer can be repeated safely | FR-DEV-001, FR-DEV-002 |
| C. Enroll again or copy | New identity with a link to the old record | Copied credential is marked and receives no tasks | FR-DEV-003 |
| C. Revoke | Every later request is refused | Already revoked: 409 | FR-DEV-004 |
| D. Communicate | Heartbeat every 30 seconds (D-157); tasks and results exchanged | Growing waiting times; last policy stays | FR-AGENT-003, FR-AGENT-005, FR-AGENT-006, FR-MON-001 |
| D. Renew a credential | New one replaces the old one | Interrupted renewal keeps the old one; expired means new enrollment | FR-AGENT-004 |
| E. See inventory and state | Values with collection time; correct online state | Unreadable values are "unknown" | FR-INV-001, FR-INV-002, FR-MON-002, FR-ADM-001, FR-ADM-002 |
| F. Publish and assign | New version; reach is shown first | Invalid values or parallel edits are refused | FR-POL-001, FR-POL-002 |
| F. Synchronize and apply | Real result per device | Failed setting returns to the last confirmed value and is reported | FR-POL-003 to FR-POL-005 |
| G. Audit | One protected record per event | Action is not performed if it cannot be recorded | FR-AUD-001 to FR-AUD-003 |

## 3. Functional requirements

"Verification" lists the tests in `ACCEPTANCE_TESTS.md`.

### 3.1 FR-IAM: Identity and access

#### FR-IAM-001 — Sign in

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | All users |
| Description | The system lets a registered, active user sign in with the sign-in name of the organization (FR-ORG-001), e-mail address, and password. Platform Operators use a separate sign-in without an organization. |
| Preconditions | The user account is active and its organization is not suspended. |
| Main flow | 1. The user enters sign-in name, e-mail, and password.<br>2. The system checks them.<br>3. The system asks for the second factor (FR-IAM-002).<br>4. The system opens a session and records the event. |
| Alternative flow | The server is overloaded: every sign-in request gets the same 503, before limits, account, and password are checked. This also holds at a reached limit and for a known browser. No failure is counted. Unknown organization, wrong password, unknown address, disabled user, or suspended organization: the same neutral message is shown, and the real reason is recorded only on the server. |
| Acceptance criteria | 1. Valid credentials open a session. [AC-01.1]<br>2. Unknown organization, wrong password, unknown address, disabled user, and suspended organization give the same message and status code and need equal work. [AC-01.1]<br>3. Every successful sign-in, and every failure up to the limits of FR-AUD-004/1, creates one audit record without the password; with an unknown organization, in the platform log. Further failures and blocked attempts are only counted (FR-AUD-004/2). For an unknown organization or account, or a wrong form, the record contains only the reason, the network address, and the request number, **never the typed text and no hash of it,** because people sometimes type a password in the wrong field. This holds for audit log, server log, and telemetry. Only the table for counting failures keeps a protected hash (D-61, D-60/K-12).<br>4. Capital and small letters in sign-in name and address make no difference (canonical form, §6.1).<br>5. If the server is overloaded, every sign-in request gets the same 503, whatever the account, the limits, or the browser. The 503 comes before every 401. Such a request is not an attempt and creates no audit record; it is counted in the telemetry (NFR-OBS-004). The server is overloaded if a sign-in has waited its full time for a free password calculation (starting value: 2 seconds) or if the fixed upper number of waiting sign-ins is reached. The state ends as soon as a place is free and no sign-in is waiting. The number of parallel calculations, the longest waiting time, the length of the queue, and the number of delayed answers are settings with documented values (D-63). Requests that are refused before the sign-in begins (400, 403 `origin_refused`, 413, 415) keep their answer; it does not depend on account or limits.<br>6. All 401 answers of the password step have the same code, message, and headers, and the response time does not clearly show the reason. The 503 is the same for everyone. Only `requestId` differs. Neither answer contains `Retry-After`, a waiting time, a number of attempts, or another internal detail. **Exception (D-62):** if the maximum number of delayed answers is reached, the time can show a reached limit, but never whether an account exists.<br>7. In the storage state (FR-AUD-004/6), every sign-in request gets the same 503 as at overload, before limits, account, and password are checked. The storage state needs no new audit record (D-66). **The same holds while the table for counting failures is at its limit** (§7.1 SignInFailure, D-76): every sign-in request, also with a known browser and as operator, gets the same 503 before any check; no row that a limit needs is removed, and no limit is skipped or made weaker. This state ends only when the table is clearly below its limit. No answer shows which of the three states (overload, storage, full table) holds. In F1 (M1 only), the storage state means the levels S and Z of FR-AUD-004/12.<br>8. **The answer of the password step is given only after every record that this attempt needs is stored** (D-77, K-21): for a success, the session and its audit record in one transaction; for a failure below the limits of FR-AUD-004, its audit record and its row in the table for counting; above these limits, its row in the table for counting. If one of them cannot be stored, a correct and a wrong password, an unknown account, and an unknown organization get the same 503 as in criteria 5 and 7. Such an attempt is **not** a successful sign-in: no session, no token, no cookie, no known browser, no end of an earlier session (FR-IAM-004/4), no reset of a count, no record of success. A row for counting that was stored still counts, so that no limit becomes weaker. The failure starts the storage state at once (FR-AUD-004/6), so that following requests get the 503 before any check. Before the password step, the server also reads the latest result of its storage check; a failed check starts the storage state as well. `OPEN`: K-22 (§11.3). |
| Dependencies | NFR-SEC-001, NFR-SEC-002 |
| Security | Response differences must not reveal which accounts exist. |
| Verification | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178, AT-181, AT-182 |

#### FR-IAM-002 — Second factor

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | All users |
| Description | The system requires a second factor for every console user. Only a separate test build may omit this, for the foundation and VS-1. **It runs only in an isolated test environment.** The normal program, and therefore every production system, contains no way to omit the second factor. |
| Preconditions | The password step was successful. |
| Main flow | 1. On first sign-in, the user registers a second factor and receives 10 single-use recovery codes.<br>2. At each later sign-in, the user confirms the second factor. |
| Alternative flow | Wrong or reused code: sign-in is refused and counted as a failure. No second factor registered: only the registration page is reachable. |
| Acceptance criteria | 1. Without a completed second factor, no organization or device data can be read. [AC-01.4]<br>2. A code cannot be used twice.<br>3. A recovery code works once, and its use is recorded.<br>4. The normal program contains no code, setting, or command that opens a session without the second factor. The test build starts only with a database that is marked for tests and only on the own computer or a configured private address. The normal program refuses such a database. |
| Dependencies | FR-IAM-001 |
| Security | The kind of factor is chosen in Phase 03. Codes and seeds are secrets. |
| Verification | AT-004, AT-005, AT-102 |

#### FR-IAM-003 — Slowing of repeated failures

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The system limits password and second-factor guessing without permanent locking. |
| Preconditions | None. |
| Main flow | 1. The system counts failures (a) for each combination of account and address: 5 in 15 minutes; (b) for the address alone: 50 in 15 minutes; (c) for the account over all addresses: 50 password failures or 10 second-factor failures in 1 hour. An IPv6 address counts as its /64 network.<br>2. After a limit, attempts are refused for 15 minutes.<br>3. A known browser holds a random value set after a complete sign-in to this account and valid for 90 days. It has its own count: 5 failures in 15 minutes, with password and second-factor failures counted together. It is not affected by (a), (b), or (c). The 90 days count from the sign-in that made the browser known; later sign-ins do not extend them.<br>4. Its failures do not count for (a) to (c) while it is known. If it ends at its own limit, a waiting time of kind (a) starts at that moment for the account and the present address.<br>5. Attempts during a waiting time are refused without checking the password, are not counted, and do not extend it. After its end, counting starts again.<br>6. The server ends a known browser at the events in criterion 6. The browser is then unknown until the next complete sign-in with password and second factor.<br>7. Unknown accounts and organizations are counted in the same way. |
| Alternative flow | Every password step that is refused because of its credentials, the state of the account, or a reached limit gets 401 with the same body. The answer of the second-factor step is `OPEN` (§6.1). The answer does not name a waiting time. A correct password during the waiting time is also refused in this way, except from a known browser that has not reached its own limit. |
| Acceptance criteria | 1. The sixth attempt within 15 minutes for one account from one address is refused, even with the correct password. [AC-01.2]<br>2. After the waiting time, a correct sign-in works.<br>3. The start of a waiting time is recorded. Above the limits of FR-AUD-004, starts are combined in the summary. For each **existing** account, the first start of each day is a single record in the log of its organization (FR-AUD-004/10). For an unknown account, no such single record is created. The record is written after the answer, so that the time does not show whether the account exists. [AC-01.2]<br>4. While a limit is reached, a known browser of the account can still sign in, unless the server is overloaded (FR-IAM-001/5).<br>5. The limits (b) and (c) also stop attempts from many accounts or many addresses, and unknown accounts behave the same.<br>6. A known browser ends on the server after 90 days; when the password is changed or reset; when the second factor is replaced or reset; when a recovery is completed; and when its own limit is reached (suspicious activity). Every end before the 90 days is recorded with its reason. An ended value is treated like no value, and no answer shows the difference.<br>7. Sign-out ends the session on the server but keeps the known browser. The value alone opens no session and replaces neither password nor second factor.<br>8. The value cannot be read by page scripts, is stored on the server only as a hash, and never appears in addresses, logs, or audit records. |
| Dependencies | FR-IAM-001, NFR-SEC-005 |
| Security | Permanent locking would let an attacker block all administrators. |
| Verification | AT-006, AT-007, AT-008, AT-112, AT-113, AT-142, AT-149, AT-153 |

#### FR-IAM-004 — Sign-out and session expiry

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | All users |
| Description | Sessions end on the server when the user signs out, when the user is inactive, or after a fixed time. |
| Preconditions | A session exists. |
| Main flow | 1. The user signs out, or a time limit is reached.<br>2. The server ends the session.<br>3. The next request leads to sign-in. |
| Alternative flow | A request with an ended session is refused with 401. The sign-out cannot be stored: 503, and it is not confirmed. The browser removes its cookie, and the page says that the session can stay open on the server until its time limit. |
| Acceptance criteria | 1. After sign-out, the old session is refused by the server. [AC-01.3]<br>2. A session ends after 30 minutes without activity and after 12 hours in any case. [AC-01.3]<br>3. A password change or loss of the second factor ends all sessions of the user.<br>4. A **complete** sign-in ends an earlier session of the same browser on the server, also of another account or organization. A refused or incomplete sign-in ends nothing. Sessions in other browsers stay.<br>5. Sign-out also works in the storage state (FR-AUD-004/6). The time limits of criterion 2 need no storage and hold in every state. |
| Dependencies | FR-IAM-001 |
| Security | Session identifiers must not appear in addresses or logs, and must not be readable by page scripts. |
| Verification | AT-007, AT-008, AT-157, AT-168, AT-182 |

#### FR-IAM-005 — Repeated verification for sensitive actions

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | The system asks for the second factor again before a sensitive action. |
| Preconditions | The user is signed in and has the permission. |
| Main flow | 1. The user starts a sensitive action.<br>2. The system asks for the second factor if the last check is older than 5 minutes.<br>3. The action runs. |
| Alternative flow | The check fails or is cancelled: nothing changes. The check succeeds, but the action cannot be stored: the action is refused with 503 and is not performed. |
| Acceptance criteria | 1. Revoking or retiring a device, changing a user or role, resetting a password or second factor, and publishing, assigning, or restoring a policy are refused without a check in the last 5 minutes. [AC-01.5]<br>2. The refusal comes from the server, not only from the console.<br>3. In the storage state (FR-AUD-004/6), a signed-in user can still make this check. It holds only for the own session and gives no additional right. **A successful check is not a result of the action:** revoking a device or disabling a user is confirmed only after its own change and record are stored. |
| Dependencies | FR-IAM-002 |
| Security | Limits the damage of a stolen session. |
| Verification | AT-009, AT-158, AT-167 |

#### FR-IAM-006 — Recovery of access

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, Platform Operator |
| Description | A user who lost the second factor, or an owner who lost the password when no other owner can help, can regain access through a verified and visible process. |
| Preconditions | The named credential is lost; for the second factor, no recovery code is left. The other credential stays necessary. The contact for recovery was recorded when the organization was created or later by an owner, never during a recovery. |
| Main flow | 1. An owner resets the factor of another user. The user registers a new factor at the next sign-in (limit: FR-IAM-009, criterion 4).<br>2. If no owner can help, the Platform Operator checks the identity through the recorded contact, records how the contact was reached, and starts a recovery for an existing active owner: lost password, lost factor, or both.<br>3. The system shows the operator a one-time code once (D-247: a code, not a link); it is useless before the waiting time ends. For a lost password, or both, it becomes the owner's one-time password; for a lost factor it is accepted once at the second step after the correct password, for 7 days.<br>4. A notice with owner, reason, and contact is shown to all users of the organization during the waiting time and for 30 days afterwards, and is sent by e-mail if available.<br>5. **Waiting time:** 24 hours; 72 hours for an only owner or if both credentials are lost.<br>6. The user replaces only the lost credential and proves the other one. |
| Alternative flow | Any owner objects during the waiting time: recovery stops. If no e-mail service exists, the operator informs the owners by a documented manual step. |
| Acceptance criteria | 1. An operator-started recovery cannot be completed before the organization has been active, and sign-in available, for the whole waiting time without interruption after the start. A suspension or an outage of more than 1 hour starts the time again. It cannot be completed during a suspension. `earliestCompletion` shows the present value. [AC-01.6]<br>2. Every step is recorded, and all users of the organization see the notice. [AC-01.6]<br>3. An owner can stop the recovery during the waiting time.<br>4. With only one lost credential, the code alone is not enough; the other credential is demanded.<br>5. A changed contact works only after 7 days. |
| Dependencies | FR-IAM-002, FR-AUD-001 |
| Security | One person operates the platform (AD-10), so visibility to the customer replaces a second approver. Some trust in this person remains. An attacker who controls an owner account can stop every recovery; the procedure for this case is open (D-24, PA-46). |
| Verification | AT-010, AT-112 |

#### FR-IAM-007 — Permission check on every operation

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The server checks role and organization for every operation, using the permission table in §5. |
| Preconditions | A session or device credential is present. |
| Main flow | 1. The server identifies the caller.<br>2. It checks organization and permission.<br>3. It runs the operation. |
| Alternative flow | No session: 401. Missing permission: 403. Record in another organization: 404. An operation without a defined permission is refused. |
| Acceptance criteria | 1. Every role is tested against every console operation, and the result equals §5. [AC-02.2]<br>2. A new operation without a permission entry fails the build. [AC-02.2]<br>3. The Platform Operator role cannot read device, user, or policy data of an organization. |
| Dependencies | FR-IAM-001, FR-ORG-004 |
| Security | Hiding a button is not protection. |
| Verification | AT-011, AT-012 |

#### FR-IAM-008 — Create the first Platform Operator

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Platform Operator |
| Description | A new installation gets its first operator account through a command on the server. **Not included:** access for an existing operator who lost password or second factor (`DEFERRED`, D-57). |
| Preconditions | The person has administrator access to the server. |
| Main flow | 1. The person runs the command and enters an address.<br>2. The system creates the operator account in the state "not completed" and a single-use link, valid for 1 hour.<br>3. The person opens the link and sets password and second factor. This completes the account. |
| Alternative flow | **The account is not completed** (for example, the link expired): the command creates a new link and can correct the address. In the same step, the old link ends, temporary credentials end, and a stored password hash is deleted. **The account is completed:** the command is refused and changes nothing, because recovery is not built (D-57). |
| Acceptance criteria | 1. A new installation has no default account and no default password.<br>2. No network interface can create an operator account.<br>3. The link is refused after use and after 1 hour, and each use of the command is recorded in the platform log, also a refused one. The link never appears in a log.<br>4. The link completes only the account that the server command created. It never creates an account.<br>5. A new link makes the old one useless at once. At most one operator account and one valid link of this kind exist. The command never changes a completed account. Data of an unfinished setup never opens a session and contains no password as plain text; the credentials become valid only when the setup is completed (D-64, D-60/K-5). |
| Dependencies | FR-IAM-002, NFR-SEC-003 |
| Security | Whoever controls the server controls the platform. NFR-SEC-009 includes this point. |
| Verification | AT-100, AT-147, AT-148, AT-159, AT-160 |

#### FR-IAM-009 — Reset a password

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner |
| Description | An owner starts a password reset for another user of the organization. |
| Preconditions | The owner is signed in and recently verified (FR-IAM-005). |
| Main flow | 1. The owner starts the reset with a reason.<br>2. The system shows a link once. It is valid for one use and 1 hour and is stored only as a hash.<br>3. The user sets a password and confirms the existing second factor. |
| Alternative flow | Own account: 409. Account of another organization: 404. A second reset for the same account waits (criterion 4). |
| Acceptance criteria | 1. The link is refused after use, after 1 hour, and after a newer reset. [AC-01.7]<br>2. All sessions of the user end when the new password is set.<br>3. The reset does not remove the second factor and does not activate a disabled user. [AC-01.7]<br>4. If password and second factor of one account are reset within 7 days, the second reset takes effect after 24 hours; the user and all owners see it and can stop it.<br>5. Every step is recorded without the link.<br>6. The own account and accounts of other organizations are refused. |
| Dependencies | FR-IAM-002, FR-IAM-005, FR-AUD-001 |
| Security | Without criterion 4, one owner could take over the account of another owner. |
| Verification | AT-008, AT-112 |

### 3.2 FR-ORG: Organization

#### FR-ORG-001 — Create and suspend an organization

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Platform Operator |
| Description | The Platform Operator creates an organization with its first owner, and can suspend or reactivate it. |
| Preconditions | The operator is signed in. |
| Main flow | 1. The operator enters display name, sign-in name, the address of the owner, and the contact for recovery.<br>2. The system creates the organization, an owner invitation, and the audit records (§7.5) in one step. |
| Alternative flow | The display name may be duplicated. The sign-in name follows the canonical form in §6.1, is unique on the platform, and can never be changed. A duplicate gives 409 to the operator only; a wrong form gives 422. Suspension: users cannot sign in; devices keep their settings and receive 403 with a waiting time. |
| Acceptance criteria | 1. A new organization has exactly one open owner invitation. [AC-03.3]<br>2. Users of a suspended organization cannot sign in, and its devices receive no tasks. [AC-03.3]<br>3. Reactivation restores access without enrolling devices again.<br>4. Two organizations can have the same display name but never the same sign-in name.<br>5. A sign-in name outside the canonical form is refused, and no operation changes an existing one.<br>6. The creation is recorded once in the log of the organization and once in the platform log, with the fields of §7.5 and without secrets. If one record cannot be stored, nothing is created. A refused creation is recorded only in the platform log; a wrong form without the typed text (D-65). |
| Dependencies | FR-IAM-007 |
| Security | Suspension must not delete data or change device settings. |
| Verification | AT-013, AT-014, AT-114, AT-145 |

#### FR-ORG-002 — Invite a user

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner |
| Description | An owner invites a person with one role. |
| Preconditions | The owner is signed in and recently verified (FR-IAM-005). |
| Main flow | 1. The owner enters address and role.<br>2. The system creates a single-use link, valid for 72 hours.<br>3. The person sets a password and a second factor. |
| Alternative flow | Expired, used, or cancelled link: neutral refusal. Address already active in this organization: 409. The same address in another organization is independent and causes no message. Without an e-mail service, the owner passes the link on personally. |
| Acceptance criteria | 1. An invited person can sign in with exactly the chosen role. [AC-02.1]<br>2. A link is refused after use, after cancellation, and after 72 hours.<br>3. Passwords have at least 12 characters and are not in a list of common passwords.<br>4. The same address works separately in two organizations, and nobody learns about the other account. |
| Dependencies | FR-ORG-001 |
| Security | The link gives access; it is shown once and stored only as a hash. |
| Verification | AT-015, AT-016, AT-114 |

#### FR-ORG-003 — Change a role and disable a user

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner |
| Description | An owner changes the role of a user or disables the user. |
| Preconditions | The target user belongs to the same organization. |
| Main flow | 1. The owner selects a user and the change.<br>2. The system applies it and ends the user's sessions. |
| Alternative flow | The change would remove the last active owner: 409, and nothing changes. The change cannot be stored: 503, and nothing changes. |
| Acceptance criteria | 1. A changed role is effective on the next request. [AC-02.1]<br>2. Disabling a user ends all of the user's sessions. [AC-02.4]<br>3. The last active owner cannot be disabled or lose the role, even with two requests at the same time. [AC-02.3]<br>4. "Removing a user" means **disabling** with this function. There is no operation that deletes a user and no additional state; data is deleted only by retention (§7.1). Disabling is recorded, and it also works in the storage state (FR-AUD-004/6). |
| Dependencies | FR-ORG-002, FR-IAM-005 |
| Security | Two parallel requests must not bypass the last-owner rule. |
| Verification | AT-017, AT-018, AT-158, AT-166 |

#### FR-ORG-004 — Organization isolation

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | Data of one organization is never visible to or changeable by another. The MVP has one level: the organization itself. |
| Preconditions | At least two organizations exist. |
| Main flow | 1. Every request is bound to one organization, taken from the session or device credential.<br>2. Every read and write is limited to it. |
| Alternative flow | A foreign identifier in a route, body, filter, or list is treated as unknown. |
| Acceptance criteria | 1. Every customer record belongs to exactly one organization; storing one without it is impossible. [AC-03.1]<br>2. For every operation, a foreign identifier gives 404 and the same body as an unknown identifier. [AC-03.2]<br>3. Foreign-access attempts are recorded as security events. [AC-03.2]<br>4. Lists, counts, filters, and exports contain only records of the caller's organization. |
| Dependencies | NFR-SEC-006 |
| Security | Before sign-in, the sign-in name only selects where the account is searched. Afterwards the organization comes only from the session or device credential, never from a value that the caller can choose. |
| Verification | AT-019, AT-020, AT-107, AT-121 |

#### FR-ORG-005 — Retention

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The system deletes data automatically after the times in §7.2. |
| Preconditions | None. |
| Main flow | 1. A daily job selects expired data.<br>2. It deletes the data and records the number of deleted items. For audit records, it also records the last removed position (FR-AUD-002). |
| Alternative flow | The job fails: it is repeated, and the operations view shows a warning. If the record about a deletion cannot be stored, nothing is deleted; how the run works with used-up storage is `OPEN` (K-19, §11.3). |
| Acceptance criteria | 1. Data older than its limit is gone after the next daily run. [AC-03.4]<br>2. Running the job twice has no additional effect. |
| Dependencies | FR-ORG-004 |
| Security | Audit records are deleted only by this job (FR-AUD-002). |
| Verification | AT-021, AT-161, AT-177 |

### 3.3 FR-DEV: Devices

#### FR-DEV-001 — Create and cancel enrollment tokens

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | An administrator creates one or more enrollment tokens. |
| Preconditions | The user has the permission `device.enroll`. |
| Main flow | 1. The administrator chooses a number from 1 to 50 and an optional label.<br>2. The system shows each token once. |
| Alternative flow | An unused token can be cancelled. More than 200 open tokens: 409. **Room enrollment code (D-176):** instead of single-use tokens, the administrator creates a code for one room; it can be used up to N times (default 50, at most 500) within 7 days, each use is recorded, it can be cancelled, and each enrolled device is placed in that room. |
| Acceptance criteria | 1. A token is shown once and is stored only as a hash. [AC-05.1]<br>2. A token is refused after one successful use, after 24 hours, and after cancellation. [AC-05.1]<br>3. A token has at least 128 bits of randomness.<br>4. A room enrollment code is refused after N uses, after 7 days, and after cancellation; it is shown once, stored only as a hash, and has at least 128 bits of randomness (D-176). |
| Dependencies | FR-IAM-007 |
| Security | A stolen token allows one unwanted device. Short validity and the audit record limit this. A stolen room code allows up to its remaining uses within its 7 days; N, the records and cancellation limit this (D-176). |
| Verification | AT-022, AT-023 |

#### FR-DEV-002 — Enroll a device

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent exchanges a valid token for its own device credential. |
| Preconditions | The agent is installed and has no credential. The token is valid. The token's organization is active (D-162). |
| Main flow | 1. The agent creates a key pair.<br>2. It sends token, public key, and basic facts.<br>3. The server creates the device as "pending" in the token's organization and accepts the key as the credential of this device.<br>4. The first accepted heartbeat makes the device "active." |
| Alternative flow | False, used, expired, or cancelled token, or a suspended organization (D-162): one neutral refusal, recorded. Lost response: the agent repeats the request with the same token and key within 24 hours of the token's use and receives the same device, not a second one, while the device is pending or active and its credential has not ended (PA-11). A revoked device, or one whose credential has ended, is refused; it needs a new token and a new key. |
| Acceptance criteria | 1. The private key is created on the device and never sent. [AC-05.2]<br>2. Two devices never have the same credential. [AC-05.3]<br>3. False, used, expired, and cancelled tokens get the same refusal, and each is recorded. [AC-05.4]<br>4. Repeating a request with the same token and key within 24 hours creates no second device.<br>5. The same token with a different key is refused.<br>6. A repeat for a revoked device or an ended credential is refused and recorded; the old token and key never make it usable again (PA-11). [AT-126]<br>7. A token of a suspended organization is refused with the same answer and recorded (D-162).<br>8. A repeat creates no own audit record; it is visible in the operational log without token, hash or key, and the address limit applies to it (D-163). |
| Dependencies | FR-DEV-001, FR-AGENT-002, FR-AGENT-003 |
| Security | The token is not written to logs or the command history where the system allows this. |
| Verification | AT-023, AT-024, AT-025, AT-126 |

#### FR-DEV-003 — Repeated enrollment and copied devices

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The system recognizes repeated enrollment and signs that one credential is used on two computers. |
| Preconditions | A device with similar hardware facts or the same credential exists. |
| Main flow | 1. After enrollment, the system compares hardware facts and shows a possible earlier record.<br>2. Each heartbeat contains a rising counter and a start identifier.<br>3. Contradicting values mark the device as "suspected copy." The same applies if a replaced key is used within 90 days after its successor was first used, while the device is pending or active. This request is still refused with 401. Older keys, and keys of revoked or retired devices, are only refused and recorded.<br>4. The record says that the system cannot tell which computer is the real one. |
| Alternative flow | Suspected copy: no tasks and no new policy are sent, and an administrator must revoke and enroll again. A restored snapshot can cause the same signal; the text explains this. |
| Acceptance criteria | 1. Enrolling the same computer again creates a new identity and shows a link to the earlier record.<br>2. The new record inherits no group, policy, or permission automatically.<br>3. Two computers with a copied credential are marked within 5 minutes when both are online, and receive no tasks and no new policy. [AC-05.6]<br>4. Use of a replaced key marks the device within the limits of main flow 3; the key of a revoked or retired device does not. |
| Dependencies | FR-DEV-002, FR-MON-001 |
| Security | Hardware facts can be faked. They are a hint and never proof of identity. Limits of this function: §10. |
| Verification | AT-026, AT-027, AT-106 |

#### FR-DEV-004 — Revoke a device

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | An administrator ends the trust in a device at once. |
| Preconditions | The device is pending or active. |
| Main flow | 1. The administrator selects a device and gives a reason.<br>2. The system ends its credential. |
| Alternative flow | The device is already revoked or retired: 409. The revocation cannot be stored: 503, and the device is **not** shown as revoked. |
| Acceptance criteria | 1. Every request that arrives after the revocation is refused with 401. [AC-05.5]<br>2. A revoked device cannot become active again; it must enroll again.<br>3. Waiting tasks are cancelled.<br>4. Revoking also works in the storage state (FR-AUD-004/6). It is confirmed only after the change and its record are stored. |
| Dependencies | FR-IAM-005, FR-DEV-002 |
| Security | Revocation does not delete data on the device; the console says so clearly. |
| Verification | AT-028, AT-029, AT-103, AT-158, AT-167 |

#### FR-DEV-005 — Device states and retirement

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | A device has one of four states: pending, active, revoked, retired. Retirement removes management in an orderly way. |
| Preconditions | The device is active or revoked. |
| Main flow | 1. The administrator requests retirement.<br>2. The agent reverses settings, reports the result, and removes itself.<br>3. The system ends the credential and sets "retired." |
| Alternative flow | The device is offline: retirement stays requested for 30 days; then the state becomes "retired," the credential ends, and the record shows "removal not confirmed." A revoked device becomes retired without contact. |
| Acceptance criteria | 1. Only these changes are possible: pending to active, pending to revoked, active to revoked, active to retired, revoked to retired. [AC-08.1]<br>2. After retirement, settings that ClassGuard changed have their original value, and agent and credential are gone. [AC-08.2]<br>3. An unconfirmed removal is shown as unconfirmed.<br>4. The history stays readable until the retention time ends. |
| Dependencies | FR-DEV-004, FR-AGENT-006, FR-AGENT-010, FR-POL-005 |
| Security | A retired device has no access. |
| Verification | AT-030, AT-031, AT-032, AT-111 |

#### FR-DEV-006 — Ownership type

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | Each device has an ownership type. The data model has four values: corporate, BYOD, shared, kiosk. Only corporate can be selected in the MVP. |
| Preconditions | None. |
| Main flow | 1. Each new device receives "corporate." |
| Alternative flow | Another value in a request: 422. |
| Acceptance criteria | 1. Every device has an ownership type, and the server refuses all values except corporate. [AC-08.3]<br>2. The enrollment page states that only organization-owned devices are supported. |
| Dependencies | FR-DEV-002 |
| Security | Prevents management of private devices without the needed privacy rules (OQ-032 is open). |
| Verification | AT-033 |

#### FR-DEV-007 — Static groups

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | Administrators organize devices in groups. A device can be in several groups. |
| Preconditions | The user has the permission `group.manage`. |
| Main flow | 1. Create, rename, or delete a group.<br>2. Add or remove devices. |
| Alternative flow | Name already used in the organization: 409. Group with an assigned policy: deletion needs confirmation and removes the assignment. |
| Acceptance criteria | 1. Groups can be created, renamed, and deleted, and members can be changed. [AC-09.1]<br>2. Before saving, the console shows the affected policies and the number of devices. [AC-09.2]<br>3. A device from another organization cannot be added. |
| Dependencies | FR-ORG-004 |
| Security | A change of members can change the settings of many devices, so it is recorded. |
| Verification | AT-034 |

### 3.4 FR-AGENT: Endpoint agent

#### FR-AGENT-001 — Install and run the agent

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | IT Administrator |
| Description | The agent is installed from one package and runs as a system service. |
| Preconditions | The person has administrator rights on the computer. |
| Main flow | 1. Verify and install the package.<br>2. Enter server address and token.<br>3. The service starts and enrolls. |
| Alternative flow | Unsupported system or missing rights: installation stops with a clear message and leaves nothing behind. |
| Acceptance criteria | 1. The service starts after a restart without a signed-in user. [AC-10.1]<br>2. The origin of the package can be verified, and a changed package fails the check. [AC-10.2]<br>3. The agent opens no listening network port. [AC-10.4] |
| Dependencies | NFR-SEC-004, NFR-DEPLOY-003 |
| Security | The agent has high rights. Rights that a function does not need are not requested (NFR-SEC-007). |
| Verification | AT-035, AT-036 |

#### FR-AGENT-002 — Protect the device credential

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent creates and stores its private key so that normal users cannot read it. |
| Preconditions | The agent is installed. |
| Main flow | 1. Create the key with the system's cryptographic functions.<br>2. Store it with the best protection in §4.2. |
| Alternative flow | No protected storage is available: use a file that only the service account can read, and report this protection level. |
| Acceptance criteria | 1. A normal user cannot read the key on any supported system. [AC-05.2]<br>2. The key does not appear in logs, error reports, or inventory.<br>3. The device record shows the protection level of the key. |
| Dependencies | NFR-SEC-007 |
| Security | A local administrator can still copy a file-based key. FR-DEV-003 covers this case. |
| Verification | AT-037, AT-038 |

#### FR-AGENT-003 — Authenticated communication

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | Agent and server verify each other on every connection. The agent always starts the connection. |
| Preconditions | The agent has a server address. |
| Main flow | 1. The agent checks the server certificate.<br>2. The server checks the device credential.<br>3. Data is exchanged. |
| Alternative flow | Invalid certificate: the agent sends nothing and tries again later. Invalid credential: 401. |
| Acceptance criteria | 1. With an expired, wrong-name, or untrusted certificate, the agent sends no token, credential, or data. [AC-13.1]<br>2. No production setting can switch the certificate check off.<br>3. An organization's own certificate authority can be added at installation. |
| Dependencies | FR-AGENT-002, NFR-SEC-001 |
| Security | The device identity comes only from the credential, never from a field in the message. |
| Verification | AT-039, AT-040 |

#### FR-AGENT-004 — Renew the device credential

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent renews its credential automatically. |
| Preconditions | The credential is valid and older than 30 days. |
| Main flow | 1. The agent creates a new key.<br>2. It requests a new credential using the old one and proves possession of the new key.<br>3. After the first use of the new credential, the old one ends. |
| Alternative flow | Renewal is interrupted: the old credential still works. The agent keeps the earlier key for 7 days after the renewal and then deletes it. After a 401 it tries the earlier key once; then it asks at most once per hour, using the two keys in turn. If the server accepts the earlier key, the agent renews at once. The server never accepts any key of a revoked or retired device. The credential expired after 90 days: the device must enroll again. |
| Acceptance criteria | 1. Renewal happens without a gap in management.<br>2. An interrupted renewal leaves the device with a working credential.<br>3. After first use of the new credential, the old one is refused.<br>4. A renewal with a false or missing proof is refused, and the old credential still works. |
| Dependencies | FR-AGENT-003 |
| Security | A device can be offline for at least 60 days without losing its credential. |
| Verification | AT-041, AT-103, AT-106 |

#### FR-AGENT-005 — Offline behavior and retry

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent continues to work without a connection and reconnects by itself. |
| Preconditions | The device is enrolled. |
| Main flow | 1. A request fails.<br>2. The agent waits 5 seconds, then doubles the time up to 2 minutes, including the random variation.<br>3. After reconnecting, it sends the current state. |
| Alternative flow | The server asks for a waiting time (403, 429, or 503): the agent follows it. 401: the agent stops tasks and follows FR-AGENT-004; it asks at most once per hour. |
| Acceptance criteria | 1. After a network failure of 1 hour, the device is online again within 6 minutes after the network returns. [AC-06.4]<br>2. Waiting times grow and vary between devices. [AC-06.4]<br>3. Local storage for unsent results stays below 10 MB; the oldest entries are dropped first, and the loss is reported. |
| Dependencies | FR-AGENT-003 |
| Security | Uncontrolled retries can overload the service. |
| Verification | AT-042, AT-043 |

#### FR-AGENT-006 — Typed device tasks

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The server gives instructions only as defined task types: collect inventory, update agent, retire. Policies are delivered by FR-POL-003. |
| Preconditions | The device is active. |
| Main flow | 1. The agent fetches waiting tasks with its heartbeat.<br>2. It checks type, content, and expiry.<br>3. It runs the task and reports the result. |
| Alternative flow | Unknown type, invalid content, or expired task: the agent refuses it and reports the reason. Unknown fields in the frame of a server answer are ignored. No result within the time limit: the server marks the task as failed. |
| Acceptance criteria | 1. Each task has an identifier, an expiry time, and one final result. [AC-13.5]<br>2. Delivering the same task twice has the same effect as once. [AC-13.5]<br>3. There is no task type, field, or setting that runs a free command or script. [AC-12.6]<br>4. A task for another device is refused.<br>5. Unknown fields in the frame of a server answer do not stop the agent; unknown fields inside a task are refused. |
| Dependencies | FR-AGENT-003 |
| Security | This is the main protection against misuse of the platform for remote execution. |
| Verification | AT-044, AT-045, AT-109 |

#### FR-AGENT-007 — Agent log and version

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent keeps a local log and reports its version. |
| Preconditions | None. |
| Main flow | 1. The agent writes events to a local log.<br>2. Each heartbeat contains the agent version. |
| Alternative flow | Storage is full: logging stops, but the agent continues. |
| Acceptance criteria | 1. The console shows the agent version of each device. [AC-07.1]<br>2. The log uses at most 50 MB and contains no token, key, or credential.<br>3. Connection, enrollment, task, and update errors are in the log with time and reason. |
| Dependencies | FR-MON-001 |
| Security | Normal users cannot change the log. |
| Verification | AT-046 |

#### FR-AGENT-008 — Verified agent update

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent updates itself with signed versions only and returns to the earlier version if the update fails. |
| Preconditions | An update task exists. |
| Main flow | 1. Download the package.<br>2. Check signature, system, and version.<br>3. Install.<br>4. The new version confirms a successful heartbeat within 10 minutes. |
| Alternative flow | Check fails: refuse and report. A signed release description with an unknown field is refused unless the description marks the field as optional. No successful heartbeat within 10 minutes: return to the earlier version and report. If only the server is unreachable, one return is made, and no further attempt follows without a new task. |
| Acceptance criteria | 1. A false signature, a changed file, or a package for another system is refused. [AC-11.1]<br>2. An older version is refused unless the signed release explicitly permits it. [AC-11.1]<br>3. After a broken version or a power loss during installation, the device returns to a working version without a visit. [AC-11.2]<br>4. The credential and the applied policy survive an update and also a return to the earlier version. Until the new version is confirmed, the agent does not renew its credential and does not apply a changed policy. The heartbeat counter and the list of finished tasks never go back. |
| Dependencies | FR-AGENT-006, NFR-SEC-004 |
| Security | The update path can control every device. The signing key is separate from the server (NFR-SEC-004). |
| Verification | AT-047, AT-048, AT-109, AT-116 |

#### FR-AGENT-009 — Staged release of updates

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Platform Operator |
| Description | The operator releases an agent version in stages. |
| Preconditions | A signed version is registered. |
| Main flow | 1. The operator starts with a stage of 5% of the devices, at least one.<br>2. After at least 24 hours, the operator starts 25%, then 100%. |
| Alternative flow | Failures exceed the limit: the release stops automatically. The operator can stop it at any time. After a stop, the operator can repeat the same stage once, with a recorded reason. |
| Acceptance criteria | 1. Only devices of the current stage receive the update. [AC-11.3]<br>2. The release stops automatically at the first failure in stages below 40 devices, otherwise when 5% of the stage have failed. A return because the server was not reachable counts as a failure if the earlier version connects again, unless the server itself recorded an interruption in this time. [AC-11.3]<br>3. After a stop, no further device receives the version, except in the one repeated stage.<br>4. The operator sees counts per stage, but no names or data of customer devices.<br>5. Devices without contact for 1 hour after the download are shown as "no answer"; a next stage needs a confirmation that names their number. |
| Dependencies | FR-AGENT-008 |
| Security | Limits the damage of a faulty version. |
| Verification | AT-049, AT-119, AT-120 |

#### FR-AGENT-010 — Uninstall the agent

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | IT Administrator, Endpoint agent |
| Description | The agent can be removed by a retirement task or by a local administrator. |
| Preconditions | Administrator rights on the computer, or a valid retirement task. |
| Main flow | 1. Reverse settings.<br>2. Tell the server, if reachable.<br>3. Remove service, files, and credential. |
| Alternative flow | Server is not reachable: removal continues, and the console later shows the device as offline. |
| Acceptance criteria | 1. After removal, no service, program file, or credential remains. [AC-10.3]<br>2. A normal user cannot remove or stop the agent. |
| Dependencies | FR-POL-005 |
| Security | Protection against local administrators is not part of the MVP and is not promised. |
| Verification | AT-031, AT-050 |

#### FR-AGENT-011 — Local status view

| Field | Content |
|---|---|
| Priority | SHOULD |
| Actor | Device user |
| Description | A user of the computer can see that it is managed and what is collected. |
| Preconditions | The agent is installed. |
| Main flow | 1. The user opens a local command or page.<br>2. It shows organization, connection state, and collected data types. |
| Alternative flow | No connection: the last known state is shown with its time. |
| Acceptance criteria | 1. A normal user can see organization, connection, and the list of collected data types. [AC-14.1]<br>2. The view shows no credential or token. |
| Dependencies | FR-AGENT-001 |
| Security | Transparency for the affected person. |
| Verification | AT-051 |

### 3.5 FR-INV: Inventory

#### FR-INV-001 — Collect inventory

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent reports hardware, system, and installed software. |
| Preconditions | The device is active. |
| Main flow | 1. The agent collects data after enrollment, every 24 hours, and on request.<br>2. It sends the data only if something changed, or otherwise a short confirmation. |
| Alternative flow | A value cannot be read: it is reported as "unknown" with a reason. Data is too large or invalid: the server refuses it and keeps the last valid state. |
| Acceptance criteria | 1. Name, model, serial number, processor, memory, disk, OS version, and agent version are shown. [AC-07.1]<br>2. Installed software from the system's package or program list is shown with version. [AC-07.2]<br>3. Each part shows the collection time. [AC-07.4]<br>4. A change on the device is visible within 25 hours, or within 5 minutes after a request while online. |
| Dependencies | FR-AGENT-003 |
| Security | All values come from a device and may be false; the console must display them as plain text only. |
| Verification | AT-052, AT-053 |

#### FR-INV-002 — Basic health

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent reports disk encryption, firewall, and screen lock. |
| Preconditions | The device is active. |
| Main flow | 1. The agent reads each state.<br>2. It reports on, off, or unknown. |
| Alternative flow | The system has no readable state, or several contradicting tools: "unknown" with a reason. |
| Acceptance criteria | 1. The result equals the real state on every supported system for on and off. [AC-07.3]<br>2. A state that is unreadable is shown as unknown. A screen lock that a user without administrator rights can switch off is shown as on only if the system setting is locked against changes; otherwise as unknown with the reason "can be changed by the user." A state that was read as off is shown as off. [AC-07.3] |
| Dependencies | FR-INV-001 |
| Security | A false "on" is worse than "unknown." |
| Verification | AT-054 |

#### FR-INV-003 — Limits of data collection

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The agent collects only the data types listed in §7.3. |
| Preconditions | None. |
| Main flow | 1. The agent sends only defined fields.<br>2. The server refuses fields that are not defined. |
| Alternative flow | An additional field: the message is refused and recorded. |
| Acceptance criteria | 1. A captured complete message contains only fields from §7.3. [AC-07.6]<br>2. The server refuses undefined fields. |
| Dependencies | FR-INV-001 |
| Security | Implements the "Never" boundaries of `DEVICE_LIFECYCLE.md` §4.3. |
| Verification | AT-055 |

#### FR-INV-004 — Missing OS updates

| Field | Content |
|---|---|
| Priority | SHOULD |
| Actor | Endpoint agent |
| Description | The agent reports the number of missing system updates. |
| Preconditions | The device is active. |
| Main flow | 1. The agent reads the state from the system's update tool every 24 hours. |
| Alternative flow | The tool gives no answer: "unknown." |
| Acceptance criteria | 1. Number and time of the check are shown, or "unknown." [AC-14.2]<br>2. The check installs nothing and changes no update setting. |
| Dependencies | FR-INV-001 |
| Security | The list shows weak devices to attackers; it needs `device.read`. |
| Verification | AT-056 |

### 3.6 FR-MON: Monitoring

#### FR-MON-001 — Heartbeat

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | Each active agent sends a small, regular message. |
| Preconditions | The device is pending or active. |
| Main flow | 1. The agent sends a message every 30 seconds, with a variation of up to 10% (D-157).<br>2. The server stores the time and returns waiting tasks. |
| Alternative flow | Repeated or old counter: see FR-DEV-003. Server is overloaded: 503 with a waiting time. |
| Acceptance criteria | 1. Over 10 minutes, an online agent sends between 18 and 22 heartbeats. [AC-06.1]<br>2. The server saves its own time of receipt and ignores the device clock for the state. [AC-06.3] |
| Dependencies | FR-AGENT-003 |
| Security | The message contains no personal data except the account name signed in now and whether it is an administrator (D-173, D-174; SRS §7.3); the server keeps only the latest value. |
| Verification | AT-057 |

#### FR-MON-002 — Connection state

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The console shows whether a device is online and when it was last seen. |
| Preconditions | The device was enrolled. |
| Main flow | 1. The system compares the last heartbeat with the server time.<br>2. Up to 90 seconds (3 heartbeats, D-157): online. Later: offline. After an interruption of the server: criterion 4. |
| Alternative flow | No heartbeat yet: "never connected." No contact for 30 days: additionally "stale." |
| Acceptance criteria | 1. A device is shown as offline no earlier than 90 and no later than 110 seconds after its last heartbeat, except in the period of criterion 4. [AC-06.2]<br>2. A wrong clock on the device does not change the result. [AC-06.3]<br>3. Changes between online and offline appear in the device history once each.<br>4. After an interruption of the server or database of more than 60 seconds, a device without a new heartbeat is shown as "being checked" with its last contact, neither online nor offline. This lasts at most 8 minutes after the end of the interruption and is not extended by further restarts within 30 minutes. Devices that return in this time get no offline event; all others become offline with their real last contact. [AC-06.2] |
| Dependencies | FR-MON-001 |
| Security | "Offline" is not proof that a device was stolen or switched off. |
| Verification | AT-058, AT-059 |

### 3.7 FR-POL: Policies

#### FR-POL-001 — Create policies and versions

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | An administrator creates a policy from defined settings. Every published change is a new, unchangeable version. |
| Preconditions | The user has the permission `policy.manage`. |
| Main flow | 1. Create a draft.<br>2. Choose settings: firewall on, screen-lock time from 1 to 60 minutes.<br>3. Publish as a version. |
| Alternative flow | Invalid value: 422 with the field name. Two people edit the same draft: the second gets 409. Policy with assignments: it must be unassigned before it is archived. |
| Acceptance criteria | 1. Only defined settings with allowed values can be published; the MVP has at most three. [AC-12.1]<br>2. A published version cannot be changed. [AC-12.2]<br>3. Restoring an earlier version creates a new version with the earlier content. [AC-12.2]<br>4. The history shows who published which version, when, and what changed. |
| Dependencies | FR-IAM-005, FR-ORG-004 |
| Security | A wrong policy affects many devices, so publishing needs verification. |
| Verification | AT-060, AT-061 |

#### FR-POL-002 — Assign policies

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | An administrator assigns a policy to one or more groups. |
| Preconditions | The policy has a published version. |
| Main flow | 1. Choose groups.<br>2. The console shows number of devices and systems.<br>3. Confirm.<br>4. The effective settings of the devices change; each active device that is not a suspected copy receives them after its next heartbeat. |
| Alternative flow | Group without devices: allowed; later members receive the policy. |
| Acceptance criteria | 1. The console shows the number of affected devices before confirmation.<br>2. With several policies, the stricter value applies: firewall on, or the shorter lock time. The device record names the policy. [AC-12.5]<br>3. Ending an assignment reverses the setting if no other policy requires it. |
| Dependencies | FR-POL-001, FR-DEV-007 |
| Security | The preview reduces mistakes with large groups. |
| Verification | AT-062, AT-063 |

#### FR-POL-003 — Synchronize policies

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | Each device receives its current effective policy. |
| Preconditions | The device is active. |
| Main flow | 1. The heartbeat contains the policy checksum that the server sent with the last policy received. The server calculates it from the complete effective policy: settings, values, and the source policy and version of each.<br>2. If it differs from the present value, and the device is not a suspected copy, the server sends the current policy.<br>3. The agent stores it. |
| Alternative flow | Offline: the last policy stays in force without a time limit. After reconnecting, the agent receives only the newest state. |
| Acceptance criteria | 1. An online device receives a change within 3 minutes.<br>2. An offline device keeps its settings, also after a restart. [AC-12.4]<br>3. After reconnecting, only the newest version is applied; versions in between are skipped. [AC-12.4] |
| Dependencies | FR-POL-002, FR-MON-001 |
| Security | The validity time offline is open (OQ-011); this rule follows its recommendation. |
| Verification | AT-064, AT-065, AT-105 |

#### FR-POL-004 — Apply policies and report results

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | The agent applies each setting and reports its real result. |
| Preconditions | A policy was received. |
| Main flow | 1. Save the original value once, when management of the setting begins. Before each change, also save the last confirmed value.<br>2. Apply the setting. Applying the screen lock also locks the setting for normal users.<br>3. Read the state again.<br>4. Report the result for each setting. |
| Alternative flow | The system does not support the setting, or the agent does not know it: "not supported," and other settings continue. Another tool changes the value again and again: after 3 corrections in 24 hours the agent stops and reports "failed: managed by another tool." |
| Acceptance criteria | 1. Each device shows pending, applied, failed, or not supported, with version, time, and reason, for example "restart needed." [AC-12.3]<br>2. "Applied" is reported only after the state was read again.<br>3. If someone changes the setting locally, the agent finds this within 60 minutes, applies it again, and records it. [AC-12.7]<br>4. After 3 corrections in 24 hours, the agent stops correcting and reports the conflict. [AC-12.7] |
| Dependencies | FR-POL-003 |
| Security | The agent changes only the defined settings. |
| Verification | AT-066, AT-067, AT-109, AT-111 |

#### FR-POL-005 — Policy failure and reversal

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Endpoint agent |
| Description | A failed or harmful setting is reversed, and the original value returns when management of the setting ends. |
| Preconditions | The original value and the last confirmed value were saved (FR-POL-004). |
| Main flow | 1. Applying fails, or the agent cannot reach the server for 5 minutes after a network-related change, although it could before.<br>2. The agent restores the last confirmed value.<br>3. It reports the failure after reconnecting. |
| Alternative flow | Turning on the firewall would block remote access: criterion 5. Restoring also fails: the state is "failed, needs attention," with the reason. The server itself was down: the agent cannot tell the difference and also reverses; the result says "reversed: server not reachable," and an administrator can apply the policy again. |
| Acceptance criteria | 1. If a firewall change prevents a new connection of the agent (new name lookup, new connection), it is reversed within 6 minutes without a visit.<br>2. The same failed version is not tried again automatically.<br>3. After the end of the last assignment, the original value is active again, and the saved value is deleted.<br>4. A failure of one setting does not stop the others.<br>5. The firewall is not turned on if a known remote-access service (SSH, Windows Remote Desktop, xrdp, VNC, WinRM) that is run by a system service listens on a network address and the present rules would block it or permit it only for some addresses. The result is "failed: remote access would be blocked" with service and port. Ports of programs started by normal users do not count. [AC-12.1] |
| Dependencies | FR-POL-004 |
| Security | Prevents a wrong setting from cutting off a whole organization. Criterion 5 leaves some computers without a firewall until an administrator acts. Nothing was tested with a real agent. |
| Verification | AT-063, AT-068, AT-069, AT-105, AT-110, AT-111 |

### 3.8 FR-AUD: Audit

#### FR-AUD-001 — Record events

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The system records administrative, access, enrollment, device, and policy events. |
| Preconditions | None. |
| Main flow | 1. An action happens.<br>2. The system stores actor, action, target, result, server time, organization, and network address in the same step. A failed sign-in to an **existing** account names its sign-in address, only in the log of its organization (D-60/K-2). |
| Alternative flow | The record cannot be stored: the action is not performed. The same holds for a sign-in and for every event in FR-AUD-004/4. Such a refusal is counted in the telemetry, because it cannot be recorded here. |
| Acceptance criteria | 1. Each action in the event list in §7.4 creates exactly one record with all fields in each affected log. [AC-04.1] **Exceptions:** failed and blocked sign-ins above the limits of FR-AUD-004 stand in a summary; reading the audit log follows FR-AUD-003/4.<br>2. Refused sensitive actions are recorded too.<br>3. No record contains a password, token, key, or session identifier. [AC-04.4] |
| Dependencies | FR-ORG-004 |
| Security | Values from devices or users are stored as data and displayed as plain text only. |
| Verification | AT-070, AT-071, AT-122, AT-145, AT-152, AT-154, AT-155, AT-169 |

#### FR-AUD-002 — Protect the audit log

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | Audit records cannot be changed through the application, and later alteration can be detected. |
| Preconditions | None. |
| Main flow | 1. Each record is linked to the one before by a checksum.<br>2. At least once per hour, the system saves the latest value outside the database.<br>3. A daily check verifies the chain and compares it with every value saved outside whose record still exists.<br>4. Retention and restore write a record with the last removed or lost position.<br>5. Owners can see and copy the current value of their own chain. |
| Alternative flow | The check finds a gap: the operations view shows a warning. |
| Acceptance criteria | 1. No role and no interface can change or delete a record. [AC-04.2]<br>2. Changing, removing, or inserting a record directly in the database is found by the next check, if the record is older than the last value saved outside. [AC-04.3]<br>3. Deletion by retention keeps the remaining chain verifiable. |
| Dependencies | FR-AUD-001 |
| Security | One person runs the platform and could change the database. The external value makes this detectable, but not impossible. Records newer than the last external value are not protected. |
| Verification | AT-072, AT-073, AT-117, AT-121 |

#### FR-AUD-003 — Read the audit log

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator |
| Description | Permitted users read and filter the audit log of their organization. |
| Preconditions | The user has the permission `audit.read`. |
| Main flow | 1. Open the log.<br>2. Filter by time, actor, action, or target. |
| Alternative flow | No results: an empty list, not an error. The record of criterion 4 cannot be stored: 503, and no content is shown. |
| Acceptance criteria | 1. Filters return exactly the matching records of the own organization, newest first.<br>2. A Read-only Operator gets 403.<br>3. Owners see actions of the Platform Operator that concern their organization, including start and stop of an agent release stage that contains their devices, with the version.<br>4. Reading is recorded at most once per user and clock hour. The record is stored **before** the first content of this hour is shown, so that a stop of the server cannot lose the fact. It contains user, organization, start and end of this hour, and the kind of action. Further pages, filters, and parallel requests in the same hour create no record. |
| Dependencies | FR-AUD-001 |
| Security | The log contains names and network addresses, which are personal data. |
| Verification | AT-074, AT-122, AT-154, AT-164, AT-165 |

#### FR-AUD-004 — Volume and storage of the audit log

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The number of records about failed sign-ins is limited, and important events keep their place in the storage. |
| Preconditions | None. |
| Main flow | 1. Failures are recorded singly up to a limit.<br>2. Above it, they are counted and stand in one summary for each fixed window of 15 minutes (UTC).<br>3. When storage runs low, important events use a reserve.<br>4. When enough storage is free again, normal work returns. |
| Alternative flow | **Storage state:** sign-in gets 503 for everybody. Sign-out, ending a session, the repeated check of the second factor, revoking a device, and disabling a user still work; other changes are refused with 503. **The last part of the reserve is used up too:** criterion 9. |
| Acceptance criteria | 1. Each log creates at most 200 single records for failed sign-ins per hour and 2,000 per day. **These numbers include the share of criterion 10** (D-73): single failure records and first-start records of existing accounts together never exceed 200 per hour and 2,000 per day. In addition, a limit for the whole server holds. Each organization, the platform log, the telemetry, and the reserve have an own guaranteed size. **These sizes are `OPEN`** until the measurement in M1 (D-60/K-4).<br>2. Failures above a limit, blocked attempts, combined starts, and failures that start no waiting time (K-7) are counted. Counting uses fixed windows of 15 minutes in UTC that begin at :00, :15, :30, and :45, independent of the local time zone and of waiting times. At the end of a window in which something was counted, the log gets exactly one summary with the number for each kind, first and last time, and the number of affected existing accounts. A log therefore has at most 96 summaries per UTC day (K-8); combined starts are part of the summary and need no own limit. Summaries cannot use the reserve. A counter that reaches its highest value stays there, and the summary gets `INCOMPLETE` with the reason `overflow` (D-74).<br>3. If the server stopped or a count is not complete, the summary has the state `INCOMPLETE`. The first counted event of a window stores a mark for this log and window; after a start, every ended window with a mark and without a summary gets exactly one, with `INCOMPLETE`. A second summary for the same log and window is refused by the database. **A summary that cannot be stored** (storage, missing part of criterion 11, database not reachable) is not dropped: its mark stays, it is tried again at the end of each following window, and it keeps its own window; windows are never merged. Until it is stored, the telemetry counts it as missing, without account (D-74).<br>4. These events are always single records, stored before a successful answer: successful sign-in, sign-out, early end of a known browser, change of second factor or password, every administrative change, enrollment, revocation, creation of an organization, operator setup, retention, audit check, and restore. Failed attempts may be recorded after the answer, **except in the password step**: there, FR-IAM-001/8 holds (D-77). The record of the first start of a waiting time stays after the answer (FR-IAM-003/3).<br>5. A reserve is kept for the events of criterion 4. Failed sign-ins, starts of waiting times, and summaries cannot use it. Its last part is kept for sign-out, ending a session, revoking a device, and disabling a user. **The reserve (F3) is mandatory before the pilot.** Only in local tests of M1 may F1 of criterion 12 be used instead. F1 in the first slice is `OPEN` (D-67).<br>6. The storage state begins before the reserve is used up, and ends only when clearly more storage is free than at its beginning.<br>7. All limits also hold for parallel requests, for many accounts, for many organizations, and for all kinds of records together.<br>8. The steps for each limit and a controlled way to free storage on the server are written down. Freeing removes no record before its retention ends, keeps the chain verifiable, and is recorded.<br>9. If the last part of the reserve is used up too, every action of criterion 4 is refused with 503 and is not performed. Change and record are stored together or not at all, also when the server stops in between. After an unclear result, the present state can be read. Repeating an action that was already stored has no second effect and creates no second record of success.<br>10. In the log of an organization, records about the first start of a waiting time per day and existing account have an own share **inside** the limits of criterion 1 (D-73), with an own upper limit; other records cannot use it, also while it is not used up. Each organization has its own share in its own log; the share never makes the log exceed its limit and never uses the limit, share, or guaranteed size of another organization, of the platform log, or of the reserve. Single failure records therefore reach at most the limit minus the share. Its size is `OPEN` until the measurement in M1. If the share is used up, further starts are combined in the summary with the number of affected existing accounts. The limits for sign-in still hold, and neither the reserve nor another share is used.<br>11. Audit records are stored in parts by calendar month (UTC), so that whole months can be removed after their retention (D-72; design: `DATABASE_ARCHITECTURE.md` §5.1). **Safety deadline of the next part** (D-72; value proposed in `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §4): the part of the next month must be *ready* by 7 days before the start of the next month, 00:00 UTC. Ready means: it exists with the exact bounds of the month, its indexes, forced row rules, owner, and only the rights of the list, and a test write inside it succeeded. The server checks this at its start and at least every 5 minutes, also while the present part works. A failed creation gives an alert at once and starts the recovery steps (`OBSERVABILITY_AND_OPERATIONS.md` §3.2); 14 days before the start of the next month it becomes an urgent alert. If the next part is not ready at the deadline, the storage state begins (S). **If the present part cannot accept a record**, the storage state begins at once; while no record can be stored, the level is Z of criterion 12 (`OPEN`: K-24). Every event of criterion 4 that cannot be stored is refused with 503 and not performed. No record is put into another part. **Return to N** only when the present and the next part are ready (checked again after the last failure, never from a stored result), storage is above the end mark, and the platform record "storage state ends" is stored in the present part.<br>12. **F1 (D-75), only in local tests of M1 with invented data.** F1 has no reserve. **N:** normal. **S:** the storage state has begun (start mark reached, or criterion 11), and records can still be stored; it ends only above the end mark (criterion 6). **Z:** no audit record can be stored. Sign-in: N normal; S and Z the same 503 before any check (FR-IAM-001/7, /8), never a session or token. Sign-out, ending a session, revoking a device, and disabling a user: N normal; S performed under the conditions of D-60/K-3, with change and record in one transaction and success only after it is stored; Z refused with 503 and not performed (D-60/K-16); after a refused sign-out, the browser removes its cookie and says that the session on the server may still be open. Revoking and disabling exist only after M1. Other changes: S and Z 503, not performed. A session always ends at its time limit (FR-IAM-004/2), in every level. The space between the start mark and Z is only counted, not guaranteed; a real full disk leads at once to Z. |
| Dependencies | FR-AUD-001, FR-AUD-002, FR-IAM-003 |
| Security | An attacker must not be able to fill the storage, hide an attack, or suppress important records. **Not solved:** if nobody is signed in while the storage state holds, nobody can revoke a device until storage is free on the server (D-69, blocker before the pilot). |
| Verification | AT-141, AT-142, AT-143, AT-144, AT-146, AT-152, AT-153, AT-156, AT-157, AT-162, AT-163, AT-167, AT-168, AT-169, AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177, AT-180, AT-181, AT-182, AT-183 |

### 3.9 FR-ADM: Administration console

#### FR-ADM-001 — Device list

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator, Read-only Operator |
| Description | The console lists all devices of the organization. |
| Preconditions | The user is signed in. |
| Main flow | 1. Open the list.<br>2. Search by name; filter by state, connection, system, or group.<br>3. Open a device. |
| Alternative flow | No devices: the page explains how to enroll the first one. Loading fails: an error message, never an empty list. |
| Acceptance criteria | 1. The list shows name, system, connection, last seen, state, and agent version.<br>2. Search, filters, sorting, and pages of 50 work with 1,000 devices.<br>3. The displayed connection state is at most 30 seconds old while the page is open.<br>4. All functions can be used with the keyboard, and no information is given by color alone. |
| Dependencies | FR-MON-002 |
| Security | Names from devices are displayed as plain text only. |
| Verification | AT-075, AT-076 |

#### FR-ADM-002 — Device details and history

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Owner, IT Administrator, Read-only Operator |
| Description | One page shows everything known about a device. |
| Preconditions | The device belongs to the organization. |
| Main flow | 1. Open the device.<br>2. See facts, health, groups, policy results, and history. |
| Alternative flow | Unknown or foreign device: 404. Old data: the time of collection is shown clearly. |
| Acceptance criteria | 1. The history lists enrollment, state, connection, inventory, and policy events with time, newest first. [AC-07.5]<br>2. Every value shows its collection time. [AC-07.4]<br>3. Buttons without permission are not shown, and the server refuses them as well. |
| Dependencies | FR-ADM-001, FR-INV-001, FR-POL-004 |
| Security | See FR-IAM-007. |
| Verification | AT-077 |

#### FR-ADM-003 — Export the device list

| Field | Content |
|---|---|
| Priority | SHOULD |
| Actor | Owner |
| Description | An owner exports the filtered device list as a CSV file. |
| Preconditions | The user has the permission `data.export`. |
| Main flow | 1. Filter.<br>2. Export. |
| Alternative flow | No devices: a file with headings only. |
| Acceptance criteria | 1. The file contains exactly the filtered devices of the own organization, and the export is recorded. [AC-14.3]<br>2. Values that start like a formula are written as plain text. [AC-14.3] |
| Dependencies | FR-ADM-001, FR-AUD-001 |
| Security | Bulk export is a possible data leak. |
| Verification | AT-078 |

#### FR-ADM-004 — Operations view

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | Platform Operator |
| Description | The operator sees whether the service works. |
| Preconditions | The operator is signed in. |
| Main flow | 1. Open the view.<br>2. See the state of service, database, daily jobs, last backup, log archive, and agent releases. |
| Alternative flow | A part does not answer: it is shown as failed, not as unknown or healthy. |
| Acceptance criteria | 1. Service, database, daily jobs, and age of the last backup are shown. If the log archive is more than 5 minutes behind, a warning is shown. [AC-13.7]<br>2. The view contains only totals per organization, and no device names or users. [AC-13.7] |
| Dependencies | NFR-OBS-002 |
| Security | Follows least privilege for the operator. |
| Verification | AT-079 |

## 4. Endpoint agent by operating system

The agent is a security-critical component. No requirement needs kernel-level functions. Platform details in this section are `ASSUMPTION` until tested in Phase 03 or 04.

### 4.1 Scope

| System | When | Depth |
|---|---|---|
| Linux (Ubuntu 24.04) | VS-1, then MVP | Full MVP scope; screen lock only on the standard desktop |
| Windows. Working basis: Windows 11 Pro, Enterprise, Education | MVP, own milestone after VS-1; versions and start `OPEN` (D-28) | Full MVP scope; first pilot system |
| macOS | After the pilot | Read-only first. Settings need Apple's management channel (OQ-006). **No MVP requirement applies to macOS.** |

### 4.2 Differences

| Topic | Linux | Windows | macOS (information for Phase 03) |
|---|---|---|---|
| Installation | System package, signed with own key | Installer, signed with a trusted certificate | Signed and notarized package |
| Service | System service manager | Windows service | Launch daemon |
| Key storage | File for the service account only; hardware chip if available | System key store; hardware chip if available | System keychain or secure hardware |
| Facts and software | System files and package list | System management interface and program list | System report tools |
| Disk encryption | Readable for common setups; otherwise "unknown" | Readable with administrator rights; varies by edition | Readable |
| Firewall | Several tools exist; support the Ubuntu standard tool, otherwise "unknown" | Built-in firewall with profiles | Built-in firewall |
| Screen lock | Depends on the desktop; per user | System or user policy | Managed channel needed to enforce |
| Set policy values | Yes, for the standard tools | Yes, unless another management tool controls them | Not in the MVP |
| Update | Package replacement with a kept earlier version | Same; running files are locked | Same; new notarization needed |
| Removal | Package manager | Installed-programs list | Script or task; no standard uninstaller |

**Coexistence.** If another management tool already controls a setting, the agent reports "failed: managed by another tool" and does not fight over the value (FC-2).

### 4.3 Remote execution

Free scripts and commands are **not in the MVP**. FR-AGENT-006 permits only three defined task types; policies contain only defined settings. Before scripts are added in Release 2, these are required: a decision on OQ-024, a separate permission, approval by a second person for large groups, a device limit, a time limit, recorded results, a stop function, and a new outside review. **Recommendation: keep it deferred.**

## 5. Roles and permissions

| Permission | Platform Operator | Owner | IT Administrator | Read-only Operator |
|---|---|---|---|---|
| `org.manage` | Yes | — | — | — |
| `service.view` | Yes | — | — | — |
| `release.manage` | Yes | — | — | — |
| `organization.manage` | — | Yes | — | — |
| `user.manage` | — | Yes | — | — |
| `audit.read` | — | Yes | Yes | — |
| `device.read` | — | Yes | Yes | Yes |
| `device.enroll` | — | Yes | Yes | — |
| `device.manage` | — | Yes | Yes | — |
| `group.manage` | — | Yes | Yes | — |
| `policy.read` | — | Yes | Yes | Yes |
| `policy.manage` | — | Yes | Yes | — |
| `data.export` | — | Yes | — | — |

A user belongs to one organization and has one role. Platform Operators belong to no organization.

**Custom roles and scopes (D-185 to D-188, replaces "roles are fixed in the MVP").** Besides the three built-in roles (Owner = administrator, IT Administrator = operator, Read-only Operator = viewer) an organization may define custom roles: a name and a set of the organization permissions of this table (never `org.manage`, `service.view`, `release.manage`); a managing permission brings its reading one (`device.enroll`, `device.manage`, `group.manage` → `device.read`; `policy.manage` → `policy.read`). Every user has a scope: the whole organization (always for an Owner) or up to 12 branches and 12 rooms; a branch brings all its rooms, also later ones. A limited user reaches only devices in its rooms (devices in no room need the whole organization) and is refused (403 `scope_insufficient`) on routes for the whole organization: audit, groups, generic policies, enrollment tokens, creating or deleting a branch, departments, rule set content, the organization time zone. A holder of `user.manage` manages only users whose permissions it holds and whose scope lies within its own, and gives nothing beyond its own (only an Owner gives or changes the Owner role).

## 6. Logical API

### 6.1 Common rules

- **Console routes** start with `/api/v1` and need a session. **Agent routes** start with `/agent/v1` and need the device credential. Exceptions are marked "None."
- **Organization** always comes from the session or credential, never from the request. Only at sign-in, `signInName` selects where the account is searched.
- **Common errors:** 400 malformed, 401 not signed in or credential refused, 403 no permission, 404 unknown or foreign, 413 too large, 422 invalid value with field name, 429 limit reached with waiting time, 500 unexpected error, 503 overloaded with waiting time. **Exceptions at sign-in:** a reached limit gives 401, not 429 (FR-IAM-003), and the 503 at overload contains no waiting time and no `Retry-After` (FR-IAM-001/6). Only additional errors are listed below.
- **Error body:** `code`, `message`, `field` (optional), `requestId`.
- **Lists** return `items`, `nextCursor`, and `serverTime`, with at most 50 items by default and 200 at most.
- **"V"** means that a verification in the last 5 minutes is needed (FR-IAM-005); otherwise 403 with code `verification_required`. Only the separate test build does not check this (FR-IAM-002/4).
- **Changes** to a draft, group, or user send the last known `revision`; a difference gives 409.

**Canonical form of sign-in name and e-mail address.** This is the only rule; every other place refers to it.

| Rule | Sign-in name of the organization | E-mail address |
|---|---|---|
| Conversion | `A` to `Z` become `a` to `z` | `A` to `Z` become `a` to `z` |
| No other conversion | Other characters, also similar letters of other alphabets and spaces, are refused and never replaced | Other characters stay as they are |
| Permitted form after conversion | 3 to 40 characters from `a` to `z`, `0` to `9`, and `-`; `-` not at the beginning or end | Valid e-mail address |
| Unique | On the platform | Within one organization; among operators |
| Change | Never | — |

The conversion does not depend on the language settings of server or browser. The canonical form is used for storing, uniqueness, search at sign-in, counting of failures, invitations, and audit records about known organizations and accounts. A wrong form gives 422 when an organization is created, and the neutral 401 at sign-in. The **display name** of an organization is a free text, is never converted, and is never used for sign-in.

**Error codes**

| Status | Code | Meaning |
|---|---|---|
| 400 | `malformed` | Message cannot be read or has an unknown field |
| 401 | `sign_in_refused` | Every refused password step; second-factor step `OPEN` |
| 401 | `session_ended` | No valid session |
| 401 | `credential_refused` | Device credential or enrollment token refused |
| 401 | `link_refused` | Setup, invitation, reset, or recovery link refused |
| 403 | `permission_missing`, `verification_required`, `origin_refused`, `organization_suspended` (agent only) | Not permitted |
| 404 | `not_found` | Unknown or foreign |
| 409 | `old_revision`, `already_exists`, `state_conflict` | The additional errors in the tables below |
| 413 | `too_large` | Request too large |
| 415 | `unsupported_type` | Not JSON |
| 422 | `invalid_value` | With `field` |
| 429 | `limit_reached` | With waiting time |
| 500 | `unexpected` | With `requestId` |
| 503 | `overloaded` | With waiting time; **at sign-in without it.** At sign-in it comes before every 401. Also used when storage runs low (FR-AUD-004) and while the table for counting failures is full (FR-IAM-001/7); then the action was **not** performed. |

**`OPEN`:** the effect of a suspension on open console sessions (RA-08), and whether D-36 also applies to the second-factor step. Open points about the audit log: §11.3.

### 6.2 Console: access and organization

| Method and route | Actor | Auth | Permission | Request | Response | Additional errors | Requirement |
|---|---|---|---|---|---|---|---|
| POST `/api/v1/session` | All users of an organization | None | — | `signInName`, `email`, `password` | `nextStep` (`register_factor`, `verify_factor`; `none` only in the separate test build of the foundation and VS-1) | — | FR-IAM-001, FR-IAM-003 |
| POST `/api/v1/operator-session` | Platform Operator | None | — | `email`, `password` | `nextStep`; same neutral answers and limits | — | FR-IAM-001, FR-IAM-003 |
| POST `/api/v1/operator-setup/complete` | Platform Operator with an account that is not completed | Setup link | — | `token`, `password` (chosen now) | `nextStep` | 401 `link_refused` | FR-IAM-008 |
| POST `/api/v1/session/factor` | All users | Password step | — | `code` | `user`, `role`, `permissions` | — | FR-IAM-002 |
| POST `/api/v1/me/factor` | All users | Password step | — | `code` to confirm the registration | `recoveryCodes` (once) | 409 already registered | FR-IAM-002 |
| POST `/api/v1/session/verify` | All users | Session | — | `code` | `validUntil` | — | FR-IAM-005 |
| GET `/api/v1/me` | All users | Session | — | — | `user`, `organization` (`id`, `name`, `signInName`; empty for operators), `role` (`platform_operator`, `owner`, `it_administrator`, `read_only_operator`), `permissions`, `sessionEndsAt`, `notices` | — | FR-IAM-007 |
| PUT `/api/v1/me/password` | All users | Session, V | — | `currentPassword`, `newPassword` | — | — | FR-IAM-004 |
| DELETE `/api/v1/session` | All users | Session | — | — | — | — | FR-IAM-004 |
| POST `/api/v1/organizations` | Platform Operator | Session, V | `org.manage` | `name`, `signInName`, `ownerEmail`, `recoveryContact` | `id`, `invitationLink` (once) | 409 sign-in name already used; 422 wrong form | FR-ORG-001 |
| GET `/api/v1/organizations` | Platform Operator | Session | `org.manage` | `cursor` | `id`, `name`, `signInName`, `state`, `deviceCount` | — | FR-ORG-001 |
| PATCH `/api/v1/organizations/{id}` | Platform Operator | Session, V | `org.manage` | `state` (`active`, `suspended`), `reason` | `id`, `state` | 409 already in this state | FR-ORG-001 |
| GET `/api/v1/organizations/{id}/access-recovery` | Platform Operator | Session | `org.manage` | — | `contact`, `contactUsableFrom`, `items` | — | FR-IAM-006 |
| POST `/api/v1/organizations/{id}/access-recovery` | Platform Operator | Session, V | `org.manage` | `ownerEmail` (existing active owner), `lost` (`password`, `factor`, `both`), `contactNote` (how the contact was reached) | `id`, `earliestCompletion`, `waitHours`, `code` (once; useless before that time, D-247) | 409 recovery already open, contact missing or changed less than 7 days ago; 422 not an active owner | FR-IAM-006 |
| GET `/api/v1/access-recoveries` | Owner | Session | `organization.manage` | — | `items` | — | FR-IAM-006 |
| DELETE `/api/v1/access-recoveries/{id}` | Owner | Session | `organization.manage` | — | — | 409 no longer open | FR-IAM-006 |
| GET `/api/v1/platform/rules-key` | Platform Operator | Session | `service.view` | — | `signing`, `keyId`, `nextKeyId`, `computers`, `trustCurrent`, `trustNext`, `notReporting` | — | Map 7.17 (D-249) |
| GET `/api/v1/users` | Owner | Session | `user.manage` | `cursor` | `id`, `name`, `email`, `role`, `state`, `revision` | — | FR-ORG-003 |
| PATCH `/api/v1/users/{id}` | Owner | Session, V | `user.manage` | `role` or `state`, `revision` | user | 409 last owner or old revision | FR-ORG-003 |
| POST `/api/v1/users/{id}/factor-reset` | Owner | Session, V | `user.manage` | `reason` | `effectiveAt` | 409 own account | FR-IAM-006 |
| POST `/api/v1/users/{id}/password-reset` | Owner | Session, V | `user.manage` | `reason` | `link` (once), `expiresAt` | 409 own account | FR-IAM-009 |
| POST `/api/v1/password-resets/complete` | User with a reset | Reset link | — | `token`, `newPassword`, `factorCode` | — | — | FR-IAM-009 |
| DELETE `/api/v1/users/{id}/pending-reset` | Owner, or the user concerned | Session | Own account or `user.manage` | — | — | 409 already effective | FR-IAM-009 |
| GET `/api/v1/organization/recovery-contact` | Owner | Session | `organization.manage` | — | `contact`, `changedAt`, `usableFrom` | — | FR-IAM-006 |
| PUT `/api/v1/organization/recovery-contact` | Owner | Session, V | `organization.manage` | `contact` | `contact`, `changedAt`, `usableFrom` | — | FR-IAM-006 |
| POST `/api/v1/invitations` | Owner | Session, V | `user.manage` | `email`, `role` | `id`, `link` (once), `expiresAt` | 409 already active | FR-ORG-002 |
| DELETE `/api/v1/invitations/{id}` | Owner | Session | `user.manage` | — | — | 409 already used | FR-ORG-002 |
| POST `/api/v1/invitations/accept` | Invited person | Invitation link | — | `token`, `name`, `password` | `nextStep` | — | FR-ORG-002 |

### 6.3 Console: devices, groups, policies, audit

| Method and route | Actor | Auth | Permission | Request | Response | Additional errors | Requirement |
|---|---|---|---|---|---|---|---|
| POST `/api/v1/enrollment-tokens` | Owner, IT Administrator | Session | `device.enroll` | `count` (1–50), `label` | `id`, `token` (once), `expiresAt` for each; `agentAddress` (the server's agent TLS name, D-161) | 409 more than 200 open | FR-DEV-001 |
| GET `/api/v1/enrollment-tokens` | Owner, IT Administrator | Session | `device.enroll` | `state`, `cursor` | `id`, `label`, `state`, `expiresAt`; never the token | — | FR-DEV-001 |
| DELETE `/api/v1/enrollment-tokens/{id}` | Owner, IT Administrator | Session | `device.enroll` | — | — | 409 already used | FR-DEV-001 |
| GET `/api/v1/devices` | Owner, IT Administrator, Read-only Operator | Session | `device.read` | `search`, `state`, `connection`, `os`, `groupId`, `roomId`, `branchId` (D-250), `tag` (D-248), `sort`, `cursor` | `id`, `name`, `os`, `connection` (`online`, `offline`, `never_connected`, `checking`), `stale`, `lastSeen`, `state`, `agentVersion`, `tags` (D-248) | — | FR-ADM-001, FR-MON-002 |
| GET `/api/v1/device-tags` | Same | Session | `device.read` | — | `items`: `tag`, `devices` (tags of reached devices that are not retired, at most 500) | — | Map 5.16, D-248 |
| GET `/api/v1/devices/{id}` | Same | Session | `device.read` | — | all fields of the list; facts and health with collection time, `ownership`, groups, `policyResults`, `keyProtection`, `suspectedCopy`, `possibleEarlierDevice`, `revision` | — | FR-ADM-002, FR-INV-001, FR-INV-002, FR-DEV-003, FR-AGENT-002 |
| GET `/api/v1/devices/{id}/software` | Same | Session | `device.read` | `search`, `cursor` | `name`, `version`, `collectedAt` | — | FR-INV-001 |
| GET `/api/v1/devices/{id}/events` | Same | Session | `device.read` | `type`, `from`, `to`, `cursor` | `time`, `type`, `summary` | — | FR-ADM-002 |
| PATCH `/api/v1/devices/{id}` | Owner, IT Administrator | Session | `device.manage` | `ownership` (only `corporate`) or `tags` (at most 10, D-248), `revision` | device | 409 old revision; 409 retired (tags) | FR-DEV-006, map 5.16 |
| POST `/api/v1/devices/{id}/inventory-request` | Owner, IT Administrator | Session | `device.manage` | — | `taskId` | 409 not active | FR-INV-001, FR-AGENT-006 |
| POST `/api/v1/devices/{id}/revoke` | Owner, IT Administrator | Session, V | `device.manage` | `reason` | `state` | 409 already revoked or retired | FR-DEV-004 |
| POST `/api/v1/devices/{id}/retire` | Owner, IT Administrator | Session, V | `device.manage` | `reason` | `state`, `retirementRequestedAt` | 409 pending or retired | FR-DEV-005 |
| GET `/api/v1/device-export` | Owner | Session | `data.export` | same filters as the device list | CSV file | — | FR-ADM-003 |
| GET `/api/v1/groups` | Owner, IT Administrator, Read-only Operator | Session | `device.read` | `cursor` | `id`, `name`, `deviceCount`, `policies`, `revision` | — | FR-DEV-007 |
| POST `/api/v1/groups` | Owner, IT Administrator | Session | `group.manage` | `name` | group | 409 name used | FR-DEV-007 |
| PATCH `/api/v1/groups/{id}` | Owner, IT Administrator | Session | `group.manage` | `name`, `revision` | group | 409 name used or old revision | FR-DEV-007 |
| DELETE `/api/v1/groups/{id}` | Owner, IT Administrator | Session | `group.manage` | `confirm` if a policy is assigned | — | 409 confirmation missing | FR-DEV-007 |
| POST `/api/v1/groups/{id}/members` | Owner, IT Administrator | Session | `group.manage` | `add`, `remove` (device IDs), `previewOnly` | `affectedPolicies`, `affectedDevices` | 409 device retired or revoked | FR-DEV-007 |
| GET `/api/v1/policies` | Owner, IT Administrator, Read-only Operator | Session | `policy.read` | `cursor` | `id`, `name`, `currentVersion`, `groups` | — | FR-POL-001 |
| GET `/api/v1/policies/{id}` | Same | Session | `policy.read` | — | draft, versions with author and time, `revision` | — | FR-POL-001 |
| POST `/api/v1/policies` | Owner, IT Administrator | Session | `policy.manage` | `name`, `settings` | policy | 409 name used | FR-POL-001 |
| PATCH `/api/v1/policies/{id}` | Owner, IT Administrator | Session | `policy.manage` | `name`, `settings`, `revision` | policy | 409 old revision | FR-POL-001 |
| DELETE `/api/v1/policies/{id}` | Owner, IT Administrator | Session | `policy.manage` | — | — (archived, history remains) | 409 still assigned | FR-POL-001 |
| POST `/api/v1/policies/{id}/versions` | Owner, IT Administrator | Session, V | `policy.manage` | `revision` or `restoreVersion` | `version` | 409 old revision | FR-POL-001 |
| PUT `/api/v1/policies/{id}/assignments` | Owner, IT Administrator | Session, V (not for preview) | `policy.manage` | `groupIds`, `previewOnly` | `affectedDevices` by system | 409 no published version | FR-POL-002 |
| GET `/api/v1/policies/{id}/results` | Owner, IT Administrator, Read-only Operator | Session | `policy.read` | `result`, `cursor` | `deviceId`, `version`, `setting`, `result`, `reason`, `time` | — | FR-POL-004 |
| GET `/api/v1/audit-events` | Owner, IT Administrator | Session | `audit.read` | `from`, `to`, `actor`, `action`, `target`, `cursor` | `id`, `time`, `actor`, `action` (one fixed code for each event in §7.4), `target`, `result`, `address`, `chainValue` | — | FR-AUD-003, FR-AUD-002 |

### 6.4 Console: platform operation

| Method and route | Actor | Auth | Permission | Request | Response | Additional errors | Requirement |
|---|---|---|---|---|---|---|---|
| GET `/api/v1/operations` | Platform Operator | Session | `service.view` | — | service, database, jobs, last backup, log archive, audit check, totals | — | FR-ADM-004 |
| GET `/api/v1/operations/settings` | Platform Operator | Session | `service.view` | — | `support`, `announcement`, `defaultLanguage`, `revision`, `changedAt`, `changedByName`, `startup` (key, value, set, secret; secret files only as set) | — | Map 18.1 (D-268) |
| PUT `/api/v1/operations/settings` | Platform Operator | Session | `org.manage` | `support` (name, email, phone, https link), `announcement` (message ≤ 500, level info/warning, until), `defaultLanguage`, `revision` | 204 | 409 `revision_conflict`, 422 `invalid_value` | Map 18.1 (D-268) |
| GET `/api/v1/public-settings` | Anyone (sign-in page) | None | — | — | `support`, `defaultLanguage` | — | Map 18.1 (D-268) |
| GET `/api/v1/operations/log` | Platform Operator | Session | `service.view` | — | `lines` (number, time, level, logger, message, request, organization, failure, json), `more`, `kept`, `capacity`, `keptSince`, `startedAt`; filters `level`, `text`, `request`, `before`, `limit` | — | Map 18.9 (D-266) |
| POST `/api/v1/agent-releases` | Platform Operator | Session, V | `release.manage` | signed release description | `id`, `version`, `os` | 422 signature invalid; 409 version exists | FR-AGENT-009 |
| GET `/api/v1/agent-releases` | Platform Operator | Session | `release.manage` | `cursor` | `version`, `stage`, `state`, counts | — | FR-AGENT-009 |
| POST `/api/v1/agent-releases/{id}/stage` | Platform Operator | Session, V | `release.manage` | `stage` (5, 25, 100), `stop`, or `repeat` with `reason`; `confirmedNoAnswer` (number) | `stage`, `state` | 409 waiting time not over, stopped, already repeated, or number not confirmed | FR-AGENT-009 |
| GET `/health` | Monitoring system | None | — | — | `status` only | 503 not healthy. Only over TLS; the only health route, no `/readiness` or `/live` (D-91, D-96) | NFR-OBS-002 |

### 6.5 Agent

| Method and route | Actor | Auth | Permission | Request | Response | Additional errors | Requirement |
|---|---|---|---|---|---|---|---|
| POST `/agent/v1/enroll` | Endpoint agent | Enrollment token | Valid token | `token`, `publicKey`, basic facts, `agentVersion` | `deviceId`, `fingerprint` of the accepted key, `expiresAt`. The credential itself is the key of the device and is never sent. | 401 for every refusal, including a suspended organization (D-162); 429 limit reached (D-159) | FR-DEV-002 |
| POST `/agent/v1/heartbeat` | Endpoint agent | Device credential | Own device | `counter`, `startId`, `agentVersion`, `policyChecksum`, `keyProtection` | `serverTime`, `tasks`, `policyChanged` | 403 organization suspended | FR-MON-001, FR-AGENT-006, FR-AGENT-007 |
| PUT `/agent/v1/inventory` | Endpoint agent | Device credential | Own device | fields in §7.3 or `unchanged`, `collectedAt` | — | — | FR-INV-001 to FR-INV-004 |
| GET `/agent/v1/policy` | Endpoint agent | Device credential | Own device; active; not a suspected copy | — | `policyChecksum`, `settings` with source policy and version | 409 suspected copy | FR-POL-003 |
| POST `/agent/v1/policy-results` | Endpoint agent | Device credential | Own device | `policyChecksum`, `policyId`, `policyVersion`, `setting`, `result`, `reason`, `time` | — | — | FR-POL-004, FR-POL-005 |
| POST `/agent/v1/tasks/{id}/result` | Endpoint agent | Device credential | Own task | `result`, `reason` | — | 409 other final result exists | FR-AGENT-006 |
| POST `/agent/v1/credential` | Endpoint agent | Device credential | Own device | `newPublicKey`, `proof` (signature with the new key over device identity, fingerprint of the current key, and new public key) | `fingerprint`, `expiresAt`; the same new key sent again gives the same answer | 409 too early; 422 proof invalid | FR-AGENT-004 |
| GET `/agent/v1/releases/{id}` | Endpoint agent | Device credential | Update task for this release | — | signed package | — | FR-AGENT-008 |
| POST `/agent/v1/uninstalled` | Endpoint agent | Device credential | Own device | `settingsReversed` | — | — | FR-AGENT-010, FR-DEV-005 |

## 7. Data requirements

### 7.1 Logical entities

Every entity marked "Organization" carries the organization identity (FR-ORG-004). Sensitivity: **S** secret, **P** personal, **C** confidential, **I** internal.

| Entity | Purpose | Important attributes | Relationships | Ownership | Sensitivity | Retention |
|---|---|---|---|---|---|---|
| Organization | Customer | display name, sign-in name (unique), state, created, contact for recovery | has users, devices, groups, policies | Platform | C, P | Until closure |
| User | Console account | name, e-mail, state, password hash, revision | belongs to one organization (operators: none); has one role | Organization | P, S | 90 days after disabling; name stays in audit records |
| SecondFactor | Second factor and recovery codes | kind, protected value, used codes | belongs to a user | Organization | S | Until replaced |
| Role | Fixed set of permissions | name | has permissions | Platform | I | Part of the product |
| Permission | Right for one kind of operation | name | belongs to roles | Platform | I | Part of the product |
| Session | Signed-in state | hash, start, last activity, last verification | belongs to a user | Organization | S, P | Ended sessions: 1 day |
| Invitation | Access for a new user | e-mail, role, hash, expiry, state | creates a user | Organization | P, S | 30 days after end |
| KnownBrowser | Own failure count at sign-in | hash, account, start, expiry | belongs to a user or operator | Organization; platform for operators | S | 90 days; deleted earlier when it ends (FR-IAM-003/6) |
| SignInFailure | Counting of failed sign-ins | protected hash of sign-in name and address, network address, time, kind (password, second factor, start of a waiting time with the limit that caused it), known browser if any | refers to no account, also counts unknown ones | Platform | P | 24 hours. After that it is not used. The next daily run deletes it, in normal operation at most 48 hours after the failure. Backups can contain it for up to 35 days after the deletion. Maximum size: value `OPEN` (D-68); at the limit, FR-IAM-001/7 holds (D-76). |
| OperatorSetupLink | Completion of an operator account | hash, account, expiry, state | belongs to an operator | Platform | S | Valid for 1 hour; time until deletion is `OPEN` (`PHASE_04_FINAL_READINESS_AUDIT.md` §10.2, question 9) |
| PasswordReset | Reset started by an owner | hash, reason, start, expiry, state | belongs to a user | Organization | S, P | 30 days after end |
| RecoveryRequest | Controlled recovery | owner, lost credential, reason, contact and how it was reached, earliest completion, hash of the link, state | belongs to a user | Organization | S, P | 1 year |
| EnrollmentToken | Permission to enroll one device | hash, label, expiry, state, creator | creates one device | Organization | S | 30 days after end |
| Device | Managed computer | name, state, ownership, facts, agent version, last seen, revision | has credentials, groups, results; may refer to an earlier device | Organization | C, P | 90 days after retirement or revocation |
| DeviceCredential | Identity of a device | public key, start, first use, end, state, protection level | belongs to a device | Organization | C | Same end as the device |
| DeviceHeartbeat | Sign of life | server time, counter, start identifier | belongs to a device | Organization | I | Only the latest state, plus the last 50 start identifiers with their highest counter, for at most 7 days |
| DeviceInventory | Current facts, health, software | values, collection time | belongs to a device | Organization | C, P | Current state only; same end as the device |
| DeviceEvent | Device history | time, type, summary | belongs to a device | Organization | C | 180 days |
| DeviceGroup | Static group | name, revision | contains devices; has policies | Organization | I | Until deletion |
| DeviceTask | Typed instruction | type, content, expiry, result | belongs to a device | Organization | C | 90 days |
| Policy | Named set of settings | name, draft, state, revision | has versions | Organization | C | Until organization closure |
| PolicyVersion | Unchangeable content | number, settings, author, time | belongs to a policy | Organization | C | As policy |
| PolicyAssignment | Connection of policy and group | start, end, author | links policy and group | Organization | C | 1 year after end |
| PolicyExecution | Result on a device | version, setting, result, reason, time | links device and policy version | Organization | C | Latest result stays; earlier ones 180 days |
| AgentRelease | Published agent version | version, system, signature, stage, state | creates update tasks | Platform | I | Permanent |
| AuditEvent | Proof of an action | time, actor, action, target, result, address, chain value | refers to actor and target by identity and name | Organization or platform | P, C | 1 year; temporary technical rule until D-15 is answered (D-60/4) |
| OperationalRecord | Hourly record about overload and storage; **not** audit evidence and not part of a chain | hour, kind, start, end, number | refers to no account and no typed text; never contains a password, token, key, session identifier, or hash of typed text | Platform | — | 90 days, in an own store with an own bounded quota, apart from audit log and server log; it never uses the reserve of the audit log or its last part; if the store is full, the oldest record is removed first (D-70); quota `OPEN` until the measurement in M1 |

### 7.2 Retention

The last column of §7.1 is the rule for FR-ORG-005. Backups and the log archive are kept for 35 days. All times are `PROPOSED` (OQ-027) and need legal review before the pilot (OQ-015).

### 7.3 Data collected from a device

| Data | Purpose | Personal? |
|---|---|---|
| Device name, manufacturer, model, serial number, hardware identifiers | Identify the device | Possibly |
| Processor, memory, disk size and free space | Support and planning | No |
| System name, version, build; agent version | Support and security | No |
| Installed software: name, version, publisher | Overview and security | Possibly |
| Disk encryption, firewall, screen lock | Protection state | No |
| Number of missing updates and time of check (SHOULD) | Protection state | No |
| Network address of the connection | Security and audit | Yes |
| Heartbeat, task, and policy results | Operation | No |
| Account name of the interactive session now (for example `PC12\student`), only the latest value, and whether it is an administrator (D-166, D-173, D-174) | Who uses the computer now; administrator accounts can stop the agent | Yes |

**Everything else is not collected**, including display names, a history of sign-ins, other user names on the device, files, browsing, location, keystrokes, and screen content.

### 7.4 Events to record

| Group | Events |
|---|---|
| Access | sign-in success and failure, waiting time, summary of blocked sign-ins, sign-out, second-factor registration, end of a known browser before its time (with reason), password reset (started, stopped, completed), factor reset and recovery (each step), verification failure, permission refusal, foreign-access attempt |
| Administration | organization created, suspended, reactivated; user invited, accepted, changed, disabled; group created, changed, deleted; export; audit log read (FR-AUD-003/4) |
| Enrollment | token created, cancelled, used, refused; device enrolled; possible earlier device; suspected copy |
| Device | activated, revoked, retirement requested and completed; credential renewed; task refused; agent update result |
| Policy | draft created, version published or restored, assignment changed, policy archived |
| Platform | operator setup link created, created again, or refused; storage state begins and ends, if a record can be stored; storage freed; release registered; release stage started or stopped: also in each affected organization; retention run; audit check result; restore with the lost period |

Policy results, connection changes, and inventory changes go into the device history, not into the audit log. This keeps the audit log readable.

### 7.5 Records for the creation of an organization

One creation gives exactly one record in **both** logs, in the same step as the organization itself (D-47).

| Field | Log of the organization | Platform log |
|---|---|---|
| Identity of the record, server time, request number | Yes | Yes, with the same request number |
| Actor (operator by identity and name), network address | Yes | Yes |
| Action `organization.created`, result | Yes | Yes |
| Target: identity and sign-in name of the organization | Yes | Yes |
| Display name | Yes | — |
| Invitation: identity, address of the first owner, role, end | Yes | Only its identity |
| Recovery contact recorded (yes or no) | Yes | — |
| Chain value | Own chain | Own chain |

**Never in either record:** the invitation link, its token or hash, the content of the recovery contact (only "recorded: yes"), passwords, session values, known-browser values, and the text of the request.

The first invitation is part of this record and gets no separate "user invited" record. A refused creation, for example because of a used sign-in name, is recorded only in the platform log, because no organization exists (D-65).

## 8. Non-functional requirements

All are MUST for the MVP.

| ID | Name | Requirement | Verified when | Test |
|---|---|---|---|---|
| NFR-SEC-001 | Encrypted transport | All traffic uses TLS 1.2 or later. Plain HTTP is not served, except for a redirect in the console. In M1 no plain port exists at all, and there is no fallback to HTTP (D-91). | A scan finds no older protocol and no plain interface. [AC-13.1] | AT-080 |
| NFR-SEC-002 | Password storage | Passwords are stored only with a slow, memory-hard, salted hash. Method and strength are chosen in Phase 03. | Review of the stored data; no reversible password exists. | AT-081 |
| NFR-SEC-003 | Secrets | Secrets are outside the source code and can be replaced without a new version. Locally, the server and Liquibase read them only from files with checked permissions (D-105, D-113). | The secret scan in CI finds nothing, and replacing each secret was rehearsed once. [AC-13.2] | AT-081 |
| NFR-SEC-004 | Signing keys | Keys for agent packages are not stored on the server or in normal CI variables. | A person with full access to the server cannot create a valid package. [AC-13.3] | AT-082 |
| NFR-SEC-005 | Request limits | Sign-in: FR-IAM-003, with 401 instead of 429; at overload 503 for everyone (FR-IAM-001/5). The number of records is limited by FR-AUD-004. Enrollment: 10 failures per address in 15 minutes. Agent: 10 requests per device per minute on average. Console: 300 requests per user per minute. | Requests above a limit, except at sign-in, receive 429 with a waiting time. Limits per account or device affect no other caller; limits per address affect only this address, and known browsers can still sign in. [AC-13.4] | AT-083, AT-149, AT-171, AT-178, AT-181 |
| NFR-SEC-006 | Input validation | The server checks type, length, range, and allowed fields of every request. Largest request: 1 MB; inventory: 5 MB. | Invalid, oversized, and hostile input gives 4xx, never 5xx, and is never executed as code. | AT-084, AT-101 |
| NFR-SEC-007 | Least rights of the agent | Each right of the agent is listed with the function that needs it. | The list exists for each system and matches the real installation. | AT-085 |
| NFR-SEC-008 | Known weaknesses | Dependencies are checked on every build. | No version is released with a known critical or high weakness without a written exception. | AT-086 |
| NFR-SEC-009 | Outside review | A person outside the project reviews agent trust, update, and isolation before the first outside device. | A written result without open critical or high findings. | AT-087 |
| NFR-SEC-010 | Protection of stored data | Database storage and backups are encrypted. Backup keys are kept apart from the backups. | A copied backup cannot be read without the key. | AT-088, AT-108 |
| NFR-PERF-001 | Console response | With 100 devices, list and detail requests take at most 1 second for 95% of requests. | Load test with 100 simulated devices before the pilot (D-27). | AT-089 |
| NFR-PERF-002 | Heartbeat response | With 100 devices, a heartbeat is answered within 300 milliseconds for 95% of requests. | Load test for 30 minutes. | AT-089 |
| NFR-PERF-003 | Agent resources | Over 24 hours, the agent uses on average at most 1% of the processor, 100 MB of memory, and 10 MB of traffic per day without updates. | Measurement on each supported system. | AT-090 |
| NFR-REL-001 | Restart safety | A restart of the server loses no confirmed change and no waiting task. | Forced stop during activity. | AT-091 |
| NFR-REL-002 | Backup and restore | Daily base backup and continuous log archiving outside the server, encrypted before transfer, together with the field encryption key, configuration, and TLS files of the server, but never a signing key or the private backup key. After loss of the server, at most 5 minutes of data are lost; restoring takes at most 4 hours. If the archive is more than 5 minutes behind, the operations view shows a warning. **After every restore:** sessions, links, open tokens, and recoveries end; releases stop; and all revocations and disabled users recorded in the archive after the chosen time are applied again before anyone is admitted. Owners are told the lost period. **Completeness:** the last confirmed archive position is stored outside the server. If the archive is not complete up to this position, the service stays closed. | Restore on an empty system before the pilot; devices enrolled before the lost period reconnect without a new enrollment. [AC-13.6] | AT-088, AT-102, AT-103, AT-108 |
| NFR-REL-003 | Independence of devices | Failure of the ClassGuard server never prevents work on a managed computer. | Server is off for 24 hours; the test computer works normally. | AT-092 |
| NFR-SCALE-001 | Size of the MVP | **Mandatory:** 100 simulated devices on one server before the pilot. The Product Owner sets the approved limit from the result. More real devices than this limit are not admitted. **Design target without a mandatory test:** 20 organizations and 1,000 devices (D-27, OQ-026). | Load test with 100 simulated devices; recorded limit. Before the limit is raised, the test is repeated with the larger number. | AT-089 |
| NFR-SCALE-002 | Return of all devices | After an outage, 100 devices reconnect within 10 minutes without a new failure. | Load test with a restart. | AT-093 |
| NFR-PRIV-001 | Known data | Every collected data type is listed with purpose and retention in §7. | The automatic check of FR-INV-003 passes. | AT-094 |
| NFR-PRIV-002 | Deletion | Expired data is also gone from backups after at most 35 days. | Check of backup retention. | AT-094 |
| NFR-DEPLOY-001 | Neutral deployment | The server runs on a normal Linux server without a service that only one cloud provider offers (OQ-003 is open). | Installation on a clean local system from the written guide. | AT-095 |
| NFR-DEPLOY-002 | Safe upgrade | A server upgrade includes data changes and can be reversed by restoring the backup made directly before it. Access is closed before this backup, so that the return loses no confirmed change. | Upgrade and restore rehearsal. | AT-095, AT-104 |
| NFR-DEPLOY-003 | Supported systems | VS-1: Ubuntu 24.04 (64-bit). MVP: additionally Windows. Windows: Windows 10 22H2 and Windows 11 23H2 and 24H2, 64-bit x86 (D-28, 2026-12-26); the Windows agent comes first (D-167); ARM later. Others are unsupported until tested. | Agent tests on each published version. | AT-096 |
| NFR-MAINT-001 | Automatic checks | Every change runs build, tests, style, secret, and dependency checks. | A failing check prevents the merge. | AT-086 |
| NFR-MAINT-002 | Test coverage of critical parts | Permission, isolation, enrollment, credential, update, and policy logic have at least 90% branch coverage. | Coverage report in CI. | AT-097 |
| NFR-MAINT-003 | Clear modules | Modules match the requirement groups and use each other only through defined interfaces: approved direct dependencies only, no access to `internal` packages (D-104, D-107 to D-112). | Automatic check of forbidden dependencies. | AT-086 |
| NFR-MAINT-004 | Version compatibility | The server supports the current and the previous agent version completely. For every older version with a valid credential it supports heartbeat, credential renewal, and the update task with download and result. A version with a known weakness can be limited to the update task. | Enrollment, heartbeat, and policy tests with both versions; update of an older one. | AT-096, AT-109 |
| NFR-OBS-001 | Useful logs | Server logs are structured and connect all entries of one request. They follow the same rules on secrets as FR-AUD-001. | A failed request can be followed from the console to the cause. | AT-098, AT-155 |
| NFR-OBS-002 | Health check | The service reports its own health and that of the database without sign-in and without details. | A stopped database is reported within 30 seconds. | AT-099 |
| NFR-OBS-003 | Measurements | Number of online devices, failed sign-ins, failed enrollments, failed tasks, and error rate are measured. | Values match a controlled test. | AT-098 |
| NFR-OBS-004 | Operational records and sizes | Requests refused because of overload or storage are counted and recorded once per hour, apart from audit log and server log. Sizes of audit log, server log, table for counting, and telemetry are measured, with a warning before each limit. The server log has a maximum size; its oldest lines are removed first. The hourly records are kept 90 days in an own store with an own bounded quota (value `OPEN`, measured in M1); they never use the reserve of the audit log and never contain a secret or credential (D-70). A full or failed telemetry store never blocks, delays, or changes a security action or an audit record, and never starts the storage state; the lost counts are counted in memory. Counting of refused requests uses only memory and this store, never one row per request, so that it cannot fill another store (D-76). Limits: `OPEN` (D-68). | One record per hour with start, end, and number; no account, no typed text, no hash. A flood of requests does not remove it. Each warning comes before its limit. | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179, AT-183 |

## 9. Security requirements by topic

| Topic | Requirements |
|---|---|
| Authentication | FR-IAM-001 to FR-IAM-006, FR-IAM-008, FR-IAM-009, NFR-SEC-002 |
| Authorization and roles | FR-IAM-007, §5 |
| Tenant isolation | FR-ORG-004 |
| Device identity | FR-DEV-002, FR-DEV-003, FR-AGENT-002 |
| Enrollment security | FR-DEV-001, FR-DEV-002 |
| Credential lifecycle | FR-AGENT-004, FR-DEV-004, FR-DEV-005 |
| TLS | FR-AGENT-003, NFR-SEC-001 |
| Secret storage | FR-AGENT-002, NFR-SEC-003, NFR-SEC-004 |
| Audit integrity | FR-AUD-001, FR-AUD-002 |
| Rate limiting and API abuse | FR-IAM-003, NFR-SEC-005 |
| Input validation | NFR-SEC-006, FR-INV-003, FR-AGENT-006 |
| Secure updates | FR-AGENT-008, FR-AGENT-009, NFR-SEC-004 |
| Least privilege | FR-ADM-004, NFR-SEC-007 |
| Privacy boundaries | FR-INV-003, FR-DEV-006, NFR-PRIV-001, NFR-PRIV-002 |
| Remote execution | FR-AGENT-006, §4.3 |
| Independent check | NFR-SEC-009 |

## 10. Known limits

1. A local administrator can stop, remove, or copy the agent. The MVP detects some cases but does not prevent them.
2. One person operates the platform. The external checksum (FR-AUD-002) and visible recovery (FR-IAM-006) reduce this risk but do not remove it.
3. Disk encryption, firewall, and screen lock cannot be read on every Linux system. "Unknown" is a correct result.
4. Without an e-mail service, invitations and recovery notices need a manual step.
5. Complete closure and deletion of an organization is a Release 2 function (TEN-05). Before the pilot, a written manual procedure must exist, because a pilot customer can ask for deletion.
6. A failure of the server directly after a firewall change can cause an unnecessary reversal (FR-POL-005). The safe direction was chosen.
7. After loss of the server, changes of up to 5 minutes can be lost, including revocations. Owners must check this period. Real outside storage was not tested.
8. **Copy detection** does not find a copy that never connects and cannot say which computer is the real one. A restored snapshot can cause a false alarm. The holder of a valid key keeps access until somebody revokes the device.
9. **Automatic correction of settings** can leave a device up to 60 minutes without protection. After 3 corrections in 24 hours it stops and reports; when it starts again is open (PA-23). A local administrator can stop or deceive the agent.
10. **Performance with 1,000 devices is not proven.** Only the approved limit after the test with 100 simulated devices may be promised (NFR-SCALE-001).
11. Changes of audit records after the last external value cannot be found.

## 11. Open points in this document

### 11.1 Findings without an approved text

29 findings of the Phase 02 audit had no approved correction. Deadlines and tests are kept without change. **None is resolved**, because no test was run. The text of PA-11 was approved on 2026-12-26 and entered in FR-DEV-002; its test AT-126 runs fully with the agent (after M4-2). "Open" means that the text needs approval by the Product Owner.

| Finding | Requirement | Latest point | Needed change | Test | Text |
|---|---|---|---|---|---|
| PA-07: Windows is the first pilot system but has no acceptance milestone | NFR-DEPLOY-003 | Windows port | Own Windows milestone with results per test | AT-123 | Open |
| PA-11: Revoked device may get its credential again by repeating enrollment | FR-DEV-002, FR-DEV-004 | First slice | Repetition only with the same token and key within 24 hours, while the device is pending or active and its credential has not ended; proof of the private key; a new enrollment needs a new token and key | AT-126 | **Approved** 2026-12-26 (register §1.25); entered in FR-DEV-002 |
| PA-12: Windows 10 silently dropped | NFR-DEPLOY-003 | Before the Windows port (D-28) | Name Windows versions, builds, and processor type | AT-096, AT-123 | Answered by D-28 (2026-12-26): Windows 10 22H2 and Windows 11, 64-bit x86 |
| PA-14: Open console may never time out | FR-IAM-004, FR-ADM-001 | First slice | Automatic requests are not activity | AT-124 | Open |
| PA-15: First owner invitation cannot be reissued | FR-ORG-001, FR-ORG-002 | First slice | Operator can issue the first invitation again; list of open invitations | AT-132 | Open |
| PA-16: Repeated enrollment leaves two active records | FR-DEV-003 | Before policies | Action "retire the earlier record" | AT-125 | Open |
| PA-17: Retirement and removal are incomplete for offline, revoked and locally uninstalled devices | FR-DEV-004, FR-DEV-005, FR-AGENT-010 | Before retirement is built | End behavior of a revoked agent; state after local removal; cancellation of a retirement | AT-032, extended | Open |
| PA-18: Group membership changes bypass repeated verification | FR-DEV-007, FR-IAM-005 | Before policies | Repeated verification if a policy is affected; one list of sensitive actions | AT-130 | Open |
| PA-19: Platform-level audit records have no reader | FR-AUD-003, FR-AUD-001 | Before the pilot | Operator may read platform records only | AT-134 | Open |
| PA-21: Operations view cannot show the failure of its own database | FR-ADM-004 | Before the operations view | Database failure is shown by `/health`, not by the view | AT-079, corrected; AT-099 | Open |
| PA-22: Nobody is told when something fails; no availability target | NFR-OBS-002, NFR-REL-002 | Before the pilot | Availability target and alert for the operator (D-29) | AT-131; check of the alert in AT-099, extended | Open |
| PA-23: Coexistence rule contradicts repeated correction | FR-POL-004 | Before policies | At most three corrections, then stop until an administrator acts | AT-067, extended | Open |
| PA-24: Task expiry and time limits have no values | FR-AGENT-006 | Before tasks | Table with expiry for each task type | AT-133 | Open |
| PA-26: SRS adds functions that the MVP definition does not contain | FR-DEV-003, FR-POL-004, NFR-SCALE-001 | With approval of the MVP | Record the answer to D-27 | AT-089, adapted | Text entered with D-01 and D-27 |
| PA-27: No package download and no upload of releases | FR-AGENT-001, FR-AGENT-009 | Before the pilot | Where packages are stored, downloaded, and checked | AT-036, extended | Open |
| PA-28: First slice is inconsistent about accounts and audit reading | FR-IAM-008, FR-AUD-003 | First slice | Exact content of each test in the slice (D-33) | AT-100, AT-074 (part) | Text entered with D-33 |
| PA-30: Data collection starts without a duty to inform the device user | FR-INV-003, NFR-PRIV-001 | Before the pilot | Notice text for employees | Review; no program test | Open |
| PA-31: Audit event list is incomplete | FR-AUD-001 | First slice | Add password change, cancelled invitation, operator command | AT-070 | Open |
| PA-32: Long suspension breaks the reactivation promise | FR-ORG-001, FR-AGENT-004 | Before the pilot | Limit of the promise after a long suspension | AT-014, extended | Open |
| PA-33: Role change: two different effects | FR-ORG-003 | Before several users | One effect of a role change | AT-017, corrected | Open |
| PA-34: Device history ends before its own retention time | FR-ORG-005, FR-DEV-005 | Before the pilot | History ends with the device; show the date | AT-021, extended | Open |
| PA-35: No story for the Read-only Operator | FR-IAM-007 | After D-30 | Story for the Read-only Operator, or remove the role | AT-011 | Open |
| PA-36: Shared changes without revision | FR-POL-002, FR-DEV-007 | Before policies | Add `revision` to assignments and group members | AT-034, AT-062, extended | Open |
| PA-43: Automatic check of encrypted backups is impossible with an offline key | NFR-REL-002, NFR-SEC-010 | Before the pilot | Check before encryption; monthly restore with the offline key | AT-108, corrected | Open |
| PA-46: Attacker with an owner account can stop every recovery | FR-IAM-006 | Before the pilot | Emergency procedure (D-24) | AT-135 | Open |
| PA-47: No update path for the launcher and unclear package check without a repository | FR-AGENT-001, FR-AGENT-009 | Before updates | Update of the launcher; check of a single package | AT-036, AT-119 | Open |
| PA-48: New tests have no VS-1 mark | NFR-MAINT-001 | First slice | Mark the new tests that belong to the slice | Script check of the table | Marks entered with D-33 |
| PA-49: A copied credential can report a removal | FR-AGENT-010, FR-DEV-003 | Before retirement is built | Refuse a removal reported by a suspected copy | AT-138 | Open |
| PA-50: Forgotten password of a Platform Operator is not covered | FR-IAM-008 | Before the second factor | Decision D-57; variants in `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md` | AT-100, extended after the decision | Deferred |

### 11.2 Defects found while entering the approved texts

These defects are in the approved wording itself, or no approved text exists. The texts above were **not** changed for them. Every proposal needs approval by the Product Owner.

| ID | Affected | Defect | Proposal (`PROPOSED`) | Latest point |
|---|---|---|---|---|
| N-1 | FR-IAM-009/1 and /4 | The link ends after 1 hour, but a second reset takes effect only after 24 hours. It can never be completed. A user who lost both credentials cannot confirm the old factor. | The link ends 1 hour after it takes effect. If both were reset, the user sets password and new factor in one step after the 24 hours. The answer shows `effectiveAt`. | Before password reset is built |
| N-2 | FR-IAM-006, FR-IAM-007/3 | The operator needs the owner and the recorded contact, but no route shows them, and the operator may read no user data. | One route shows only active owners and the recovery contact. It needs verification, is recorded, and is visible to the owners. It is the only exception in FR-IAM-007/3. | Before recovery is built |
| N-3 | NFR-REL-002 | After a restore to an earlier time, only revocations and disabled users are applied again. Suspensions, retirements, role changes, replaced device keys, and changed passwords or factors would return to the old state. AT-103 expects more. | Name all of them in the requirement. The architecture already plans most of them. | Before the pilot |
| N-4 | FR-POL-005, FR-AGENT-008, FR-AGENT-009 (PA-06) | A computer that sleeps or loses its network during a confirmation looks like a failure. This can remove protection and stop a release. | Only time awake with a working network counts; one automatic retry after the return; not counted as a faulty version. Test: AT-127. | Before policies and updates |
| N-5 | FR-INV-002 (PA-03) | "On" is defined only for the screen lock, not for several firewall profiles or partly encrypted computers. | A table for each setting and system; a mixed state is never "on." Test: AT-136. | Before health data are built |

### 11.3 Open points from D-60 to D-69

The decisions are in the register §1.3 and §1.4. **K-7, K-8, K-10 (behavior at the limit), and K-11 are answered with conditions by D-74, D-76, and D-70 (not final); the other points are not answered.** K-6 to K-11 are explained in `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` §2.3.

| Point | Affected | Question | Latest point |
|---|---|---|---|
| K-6 | FR-AUD-004 | One organization uses up its part of the reserve | Before F3 is built |
| K-7 | FR-AUD-004/2 | Attack that starts no waiting time. **Answered with conditions (D-74):** counted in the summary of the 15-minute window | M1 |
| K-8 | FR-AUD-004/2 | Limit for combined starts and summaries. **Answered with conditions (D-74):** at most 96 summaries per log and UTC day; combined starts are inside them | M1 |
| K-9 | FR-AUD-001 | A signed-in user fills the log with refusals | Before the slice |
| K-10, D-68 | §7.1, NFR-OBS-004 | Size limits of server log and table for counting. **Behavior at the limit of the table answered with conditions (D-76):** 503 for all sign-ins (FR-IAM-001/7). The values stay `OPEN` (D-68). | Measured in M1; before the pilot |
| K-11 | NFR-OBS-004 | Storage and retention of the hourly records. **Answered with conditions (D-70):** own store with a fixed maximum size, 90 days | M1 |
| K-18 | FR-AUD-003/4 | In the storage state, may an owner start to read the audit log? The present text says no if the record cannot be stored. Then the log cannot be read at the moment when it is needed most. | Before F3 is built |
| K-19 | FR-ORG-005, FR-AUD-004/8 | Retention and freeing storage must write a record themselves. Without an own place, they could be blocked by the same full storage. | Before F3 is built |
| K-20 | FR-AUD-003/4 | "Time range" of a reading record: the clock hour of reading (entered), or the range of the filter? | Before reading is built |
| D-67 | FR-AUD-004/5 | F1 in the first slice | Before the slice |
| D-69 | FR-AUD-004, FR-DEV-004 | Revoking a device when nobody can sign in and storage is used up. Proposal: `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md`. D-76 adds a third cause (full table for counting) with the same effect. | **Blocker before the pilot** |
| D-75 | FR-AUD-004/5, /12 | Exact behavior of F1 in M1 (F-6). The first proposal was not approved (`REVISE`). **Version 2 is answered with conditions (D-75) and entered as FR-AUD-004/12.** | Before M1 part 8 |
| K-21 | FR-IAM-001/6, FR-AUD-004/4 | If storing the record of a **successful** sign-in fails unexpectedly after the password check, the answer is 503, while a wrong password gets 401. The difference shows that the password was correct. D-52 and D-66 forbid such a sign; FR-AUD-004/4 and D-60/8 forbid success without a stored record. The storage state (criteria 6 and 11) closes the case only when the failure was foreseen. **Answered with conditions (D-77):** FR-IAM-001/8. | Before M1 part 8 |
| K-22 | FR-IAM-001/8 | **Remaining gap of D-77.** Above the limits of FR-AUD-004, a wrong password needs only its row for counting, no audit record. If only the audit storage fails and no check has found it yet, a wrong password still gets 401, but the first correct one gets 503. One request can therefore show a correct password, until the storage state begins. The storage check before the password step makes the time short, but does not close it. Possible ways (not chosen): every failure in the password step also writes to the audit storage; or the check runs before every password step. **Variants analyzed; variant 3 recommended, not approved:** `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §2. | Before M1 part 8 |
| K-23 | FR-IAM-001/7, /8 | D-77 adds a cause of the same 503 to D-52 version 2, which is `APPROVED WITH CONDITIONS`. Version 1 (`APPROVED`) and D-36 name only overload as a reason for 503 instead of 401. If version 2 is not made final, D-77 has no base. **Classification of the four causes of 503 and proposals:** `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §3. | Before D-52 version 2 is made final |
| K-24 | FR-AUD-004/11, /12 | The rule of D-72 says "the present part cannot accept a record → S at once." FR-AUD-004/12 calls this state Z, because no record can be stored, and then refuses sign-out (K-16). Entered: the storage state begins at once, and its level is Z while nothing can be stored. To be confirmed. | Before M1 part 7 |
