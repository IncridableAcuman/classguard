# Guardix feature map

The Product Owner's feature map: each section lists functions with their state. A change that builds or completes a
function updates its line here in the same commit. Decisions are in
[`../architecture/PRODUCT_OWNER_DECISION_REGISTER.md`](../architecture/PRODUCT_OWNER_DECISION_REGISTER.md); what was
built and checked is in [`../implementation/AUTONOMOUS_PROGRESS.md`](../implementation/AUTONOMOUS_PROGRESS.md).

States:

| Mark | Meaning |
|---|---|
| 🟢 | Built: server, console and tests |
| 🟡 | Partly built: the note says what is missing |
| 🔵 | In progress |
| 🔴 | Not built |

"Not accepted" in a note: built, but not yet accepted by the Product Owner.

Only the sections the Product Owner has given in this repository's sessions are listed so far: 1, 2, 3, 4, 5, 6, 7, 8,
9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20 and 21 (added 2026-12-27). The other sections are added as they are given.

## 1. Identity & Authentication

Foydalanuvchilarni identifikatsiya qilish va tizimga kirishni boshqarish.

Maqsad: foydalanuvchi hisoblarini to‘liq va xavfsiz boshqarish.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 1.1 | User registration / provisioning | 🟢 | No sign-up: the administrator creates the account and the server gives a one-time password (D-232); the first operator by the setup command (D-246) |
| 1.2 | Login / Logout | 🟢 | Organization sign-in name, e-mail, password, then the second factor (FR-IAM-001) |
| 1.3 | Server-side session management | 🟢 | Sessions stored on the server, a session cookie only (FR-IAM-004) |
| 1.4 | Session expiration | 🟢 | Ends after 30 minutes without activity or 12 hours (FR-IAM-004) |
| 1.5 | Password hashing | 🟢 | Argon2id (`PasswordHashing`); recovery codes also stored as Argon2id hashes (D-181) |
| 1.6 | Change password | 🟢 | Profile page; forced at the first sign-in with a one-time password (D-232) |
| 1.7 | Forgot password | 🟢 | The administrator's password reset gives a new one-time password (D-232) |
| 1.8 | Password reset | 🟢 | Ends the user's sessions; a second reset within 7 days waits 24 hours and can be stopped (FR-IAM-009/4) |
| 1.9 | Account activation / deactivation | 🟢 | Disable and enable on the Users page; access ends at once; the last owner cannot be disabled (FR-ORG-003) |
| 1.10 | Account lockout | 🟢 | Growing waiting times after wrong passwords and codes, no permanent lock (FR-IAM-003) |
| 1.11 | MFA / 2FA | 🟢 | TOTP for every user, 10 recovery codes, owner resets another user's factor (D-181); when no owner can help, the Platform Operator's access recovery with a one-time code, 24 or 72 hours of waiting that any owner can stop, and the recovery contact on the Organization page (D-247, not accepted). Operator recovery stays deferred (D-57) |
| 1.12 | Login history | 🟢 | Own sign-in history of the last 90 days on the Profile page (D-184) |
| 1.13 | Active sessions management | 🟢 | A user sees and ends own sessions on the Profile page (D-184) |
| 1.14 | Force logout | 🟢 | An owner ends all sessions of another user without disabling the account (D-184) |
| 1.15 | Suspicious login detection | 🟢 | New browser and new network: recorded, the user and every active owner are told (D-183) |
| 1.16 | Email verification | 🟢 | A 6-digit code at the first sign-in when the organization's e-mail is on; shown on the Users page (D-243) |
| 1.17 | Security notifications | 🟢 | Notices in the console (D-182), also e-mailed through the organization's e-mail (D-244) |

## 2. Authorization & Access Control

Kim nimani ko‘rishi va bajarishini belgilash.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 2.1 | Role-Based Access Control | 🟢 | Every route names its permission; the console hides what the role lacks (SRS §5, FR-IAM-007) |
| 2.2 | Permission management | 🟢 | Roles page: a matrix of the permissions of every role, built-in and custom (D-185) |
| 2.3 | Role assignment | 🟢 | Users page: role at creation and later, last owner kept (FR-ORG-003) |
| 2.4 | Granular permissions | 🟢 | Nine organization permissions (`user.manage` … `data.export`) combined freely in custom roles (D-185) |
| 2.5 | Organization-level permissions | 🟢 | Scope "whole organization"; organization-wide routes answer `scope_insufficient` to limited users (D-186) |
| 2.6 | Branch-level permissions | 🟢 | Scope of up to 12 branches per user (D-186); AccessScopeDatabaseTest |
| 2.7 | Room-level permissions | 🟢 | Scope of up to 12 rooms per user (D-186) |
| 2.8 | Device-level permissions | 🟢 | A computer is reached through its room; computers in no room are hidden from limited users (D-186) |
| 2.9 | Admin / Operator / Viewer roles | 🟢 | Built-in roles owner, IT administrator, read-only (D-185) |
| 2.10 | Custom roles | 🟢 | Roles page: create, change, delete; at most 50; a role in use cannot be deleted (D-185) |
| 2.11 | Permission inheritance | 🟢 | A branch brings its rooms, also later ones; a managing permission brings its reading one (D-188) |
| 2.12 | Delegated administration | 🟢 | A limited `user.manage` holder manages only users within its permissions and scope (D-187) |

## 3. Organization Management

Tashkilotlar va ularning ichki tuzilmasini boshqarish.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 3.1 | Organization management | 🟢 | Operator page Organizations: list, create, change (D-192) |
| 3.2 | Multi-tenant architecture | 🟢 | Every customer table carries its organization (FR-ORG-004) |
| 3.3 | Tenant isolation | 🟢 | Forced row rules on every table; TenantIsolationTest, At019CustomerRecordsTest |
| 3.4 | Organization activation / suspension | 🟢 | Suspend with a reason, reactivate (D-192); message at sign-in; enrollment refused (D-162) |
| 3.5 | Organization settings | 🟢 | Owner's organization settings page; the organization's language (D-236); the kind of organization (school, college, company, government, other) chosen at creation and changed by the Owner, which picks the console's words: lessons and classrooms or sessions and rooms (D-288, 0087) |
| 3.6 | Branch management | 🟢 | Rooms page: create, rename, delete branches (0021) |
| 3.7 | Building management | 🟢 | Buildings panel on the Rooms page (0029) |
| 3.8 | Floor management | 🟢 | Floors of a building; a room's place is building and floor (0029) |
| 3.9 | Room / Classroom management | 🟢 | Rooms and room page: computers, enrollment codes, live state, timetable, website rules |
| 3.10 | Department management | 🟢 | Departments page and department page: members and rooms (D-189, D-190) |
| 3.11 | Group management | 🟢 | Groups page and group page; adding a computer shows the effect first |
| 3.12 | Organization hierarchy | 🟢 | Structure page: branch → building → floor → room with computers, filter by department |
| 3.13 | Organization audit | 🟢 | Audit log, narrowed by person and target; every change above is recorded |

## 4. User & Employee Management

Tashkilot ichidagi xodimlar, o‘qituvchilar va operatorlarni boshqarish.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 4.1 | User management | 🟢 | Users page: list with role, scope, state and confirmed e-mail (D-243), search, counts; UserControllerTest, users.test |
| 4.2 | Create user | 🟢 | "Add user": role, scope and a one-time password to hand over, changed at first sign-in (D-187) |
| 4.3 | Edit user | 🟢 | Manage dialog: role, scope, job title and work phone (D-194); every change carries the last revision |
| 4.4 | Delete / deactivate user | 🟢 | Disable with a reason (the user is signed out) and re-activate; the last active owner is kept. No deletion: the account stays for the audit log |
| 4.5 | Assign roles | 🟢 | Built-in roles and custom roles (Roles page); nobody grants more than they hold (D-187) |
| 4.6 | Assign organization | 🟢 | A user belongs to the organization it was created in; operators create an organization's first owner. No moving between organizations |
| 4.7 | Assign branch | 🟢 | Scope: the whole organization or up to 12 branches (D-186); a limited administrator sees only users in its branches (AccessScopeDatabaseTest) |
| 4.8 | Assign room | 🟢 | Scope: up to 12 rooms (D-186), chosen under their branch |
| 4.9 | Bulk user import | 🟢 | "Import" on the Users page: a file or pasted lines, at most 100, each account created and checked like a single one, one-time passwords to copy. No bulk route on the server |
| 4.10 | User activity history | 🟢 | "Activity" tab of the Manage dialog: the user's audit records (needs the audit permission) |
| 4.11 | User profile | 🟢 | Profile page: own account and scope, e-mail confirmation, job title and work phone, password, second factor and recovery codes, sessions |
| 4.12 | Employee directory | 🟢 | Directory page: the organization's active people with role, department, scope and work details; search, department and branch filters (D-193 to D-195). Not accepted |

## 5. Device Management

Guardix'ning asosiy modullaridan biri.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 5.1 | Device enrollment | 🟢 | Agent enrolls with a token or a room code; real runs with the Linux agent (2026-12-26) and the Windows agent |
| 5.2 | Enrollment token generation | 🟢 | Enrollment tokens page; 256 bits, only the hash stored (D-155) |
| 5.3 | Token expiration | 🟢 | Lifetime 24 hours (D-155) |
| 5.4 | Single-use enrollment | 🟢 | A token is consumed at most once (D-155) |
| 5.5 | Device credential issuance | 🟢 | Own P-256 device key, credential for 90 days; renewal after 30 days (D-156, FR-AGENT-004) |
| 5.6 | Device identity | 🟢 | Identity from the key fingerprint, checked against the server records on every request (D-156) |
| 5.7 | Device certificate validation | 🟢 | Device key in mutual TLS; expired, revoked or unknown keys answer 401 (D-156) |
| 5.8 | Device revocation | 🟢 | Device page: revoke with a reason and "V"; the agent gets 401 at once; then retirement |
| 5.9 | Device activation | 🟢 | Pending → active at the first heartbeat (`device.activated`); pending list on the Devices page |
| 5.10 | Device heartbeat | 🟢 | Every 30 s ±10 %, backoff 5 s to 2 min (D-157) |
| 5.11 | Online / Offline status | 🟢 | Offline after 3 missed heartbeats; shown in the list and on the device page (D-157) |
| 5.12 | Device inventory | 🟢 | Inventory report of the agent; installed software with search; inventory now on request (D-239) |
| 5.13 | Hardware information | 🟢 | Manufacturer, model, serial number, processor, memory, system disk; unknown values with their reason (FR-INV-001) |
| 5.14 | Operating system information | 🟢 | System and architecture; protection state and missing system updates (D-239) |
| 5.15 | Device groups | 🟢 | Groups page and group page; adding a computer shows the affected policies first (FR-DEV-007) |
| 5.16 | Device tags | 🟢 | Up to 10 tags per computer, set with `device.manage` on the device page; tag filter and tags on the Devices page, in its CSV export and in the Devices report (D-248, change file 0064, not accepted) |
| 5.17 | Device search and filtering | 🟢 | Devices page: search by name, signed-in account or the start of an IP address; room with branch, signed-in account and IPv4 addresses in the list; online count; filters and sort on the server, kept in the address; CSV export. Several computers selected at once get lock, sign out, restart or shut down (D-273, not accepted). The agent reports its network adapters (name, MAC, IPv4) with the inventory, shown on the device page |
| 5.18 | Device history | 🟢 | Device page: history newest first, type filter; who acted from the audit log with `audit.read` |
| 5.19 | Device replacement | 🟢 | Re-enrollment gets a new identity and a link to the earlier record (hint); a key replaced by a renewal and used again within 90 days marks a suspected copy (FR-DEV-003/4, change file 0063, not accepted) |
| 5.20 | Device quarantine | 🟢 | A suspected copy gets no new rules and no tasks until revoked (FR-DEV-003/3); alert says what to do |
| 5.21 | Device remote actions | 🟢 | Lock, restart, shut down, sign out, fixed checks; one computer or a whole room (D-200) |

## 6. Agent Management

Server bilan qurilmalar o‘rtasidagi asosiy aloqa qatlami.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 6.1 | Linux agent | 🟡 | The Go agent runs on Linux: enrollment, heartbeat, inventory, metrics, tasks. Website rules applied (D-253, not accepted): Chrome, Chromium and Edge through their managed policy files, Firefox through its keys in `/etc/firefox/policies/policies.json`, other browsers stopped. Device settings (D-253): firewall on through ufw or firewalld, GNOME screen lock as a locked dconf setting; refused while SSH, xrdp, VNC or a remote tool runs. Debian package with a systemd service (6.4, D-254). Checked on 2026-12-27 in an Ubuntu 24.04 VM against the QA server: install with the room code, device online in its room, rules files written, screen lock applied, firewall refused while ssh ran and applied after, upgrade kept the device, removal took the files away. Not yet seen in a running Chrome or Firefox; self-update not tried on Linux |
| 6.2 | Windows agent | 🟡 | Service ClassGuardAgent under LocalSystem; website rules in Chrome, Edge, Firefox; firewall and screen lock (D-240). Built and vetted for Windows, not yet run on a real Windows computer |
| 6.3 | macOS agent | 🔴 | Deferred until after the pilot (D-09) |
| 6.4 | Agent installation | 🟡 | Windows MSI (`agent/packaging/windows`): `setup` enrolls with a room code, installs and starts the service; update keys built in; the operator uploads the MSI (Agent releases page) and a new room code shows the download and the exact `msiexec … ROOMCODE=…` command. Not signed yet (D-177), not run on real Windows. Linux: `agent/packaging/linux/build-deb.sh` builds a .deb per server (systemd unit `classguard-agent`, `sudo CLASSGUARD_ROOM_CODE=… apt install ./classguard-agent_….deb` or `sudo classguard-enroll <code>`; removal takes the browser policies and the service away, purge the device key) (D-254, not accepted); the operator uploads the .deb on the Agent releases page beside the MSI and a new room code shows its download and the `sudo CLASSGUARD_ROOM_CODE=… apt install` command (D-264, not accepted). Landing page "Download" section: both installers without signing in; the MSI opened by a double click installs the service, which asks for the room code in a window at the computer (D-282, not accepted, not run on real Windows). Local try-out: `scripts/local/installers.sh [--lan]` builds both installers for the local server with its address built in (`--address` of build-deb.sh and build-msi.sh) and uploads them, so the landing page links download working installers; the .deb was downloaded from the link, installed and enrolled in an Ubuntu 24.04 VM (2026-12-28, not accepted). Production on Render: agents sign each request with the device key instead of mTLS (D-289, not accepted); `scripts/deploy/render-installers.sh` builds both installers for `guardix.onrender.com`, the operator uploads them; inventory (5 MB) and screen pictures (2 MiB) got their own body limits |
| 6.5 | Agent enrollment client | 🟢 | `classguard-agent enroll` with an enrollment token or a room code; `POST /agent/v1/enroll` |
| 6.6 | Device authentication | 🟢 | Device key and certificate on every request (mutual TLS); the key protected with DPAPI on Windows (D-171); key renewal and the earlier-key fallback (FR-AGENT-004, D-217); copied devices quarantined (FR-DEV-003) |
| 6.7 | Heartbeat | 🟢 | Every 30 s with system version, agent version and the signed-in account (D-157, D-173, D-174); online and offline in the console |
| 6.8 | Agent configuration | 🟢 | Signed rules document: website rules, timetable, device settings (D-240); kept on disk and used offline |
| 6.9 | Agent health monitoring | 🟢 | 5-minute metrics and health rules (D-207): restarts, rules not applied, no metrics, offline; Monitoring page and device alerts |
| 6.10 | Agent self-update | 🔵 | FR-AGENT-008, ADR-016/019: launcher + worker, offline Ed25519 release signature (primary and reserve key), 10-minute trial confirmed by a heartbeat, return to the earlier version after a crash or no heartbeat; credential, policy, counter and finished tasks survive. Open: AR-17/AT-118, PA-47, PA-06; not run on real Windows |
| 6.11 | Agent version management | 🔵 | FR-AGENT-009: operator page Agent releases: update keys, signed releases per system, stages 5% → 25% (after 24 h) → 100%, auto-stop, stop and one repeat with a reason, counts only, no-answer confirmation, versions in use; no forced minimum version |
| 6.12 | Agent recovery | 🟢 | The Windows service restarts after a failure; rules from disk after a restart; the earlier key brings back a device after a database restore (D-217) |
| 6.13 | Secure communication | 🟢 | TLS 1.2+ with the server's CA only, client certificate, rules signed with Ed25519 and checked by the agent (D-178) |
| 6.14 | Agent logs | 🟢 | `agent.log` in the data directory (1 MB, one older file kept); "Agent log (last lines)" among the read-only commands of the device page returns its last 15 000 characters (D-251, not accepted) |
| 6.15 | Agent uninstall protection | 🟢 | One-time removal code from the device page (D-267, not accepted): 12 characters, 24 hours, stored as a hash; the computer gets a permit signed with the rules key in the heartbeat and keeps it, so the code works offline too. Windows: `msiexec /x … REMOVALCODE=…` (the Uninstall button of Windows settings is hidden); Linux: `sudo CLASSGUARD_REMOVAL_CODE=… apt remove classguard-agent`. A Windows or Linux administrator can still stop the service by force; the MSI is not built with wixl here yet |

## 7. Policy Management

Markaziy boshqaruv va qoidalarni qurilmalarga tarqatish.

Levels, priority and compliance (7.5 to 7.12, 7.19) are built for website rule sets; generic policies (firewall,
screen lock) stay assigned to groups (D-199).

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 7.1 | Policy creation | 🟢 | Policies and Website rules pages: new policy or rule set as a draft; rule sets can start from a ready-made list |
| 7.2 | Policy editing | 🟢 | The draft is edited and published as a new version; every change is recorded |
| 7.3 | Policy deletion | 🟢 | Archive; refused while any level still uses the rule set |
| 7.4 | Policy assignment | 🟢 | Policies to groups; rule sets to the organization, a branch, a room, a group or one computer |
| 7.5 | Organization policies | 🟢 | Rule levels page: the organization's rule set (D-196). Not accepted |
| 7.6 | Branch policies | 🟢 | Rule levels page: a rule set per branch (D-196). Not accepted |
| 7.7 | Room policies | 🟢 | Room page and rule set page: rooms of a rule set (C-2) |
| 7.8 | Group policies | 🟢 | A rule set per static group with a priority 1 to 100 (D-197). Not accepted |
| 7.9 | Device-specific policies | 🟢 | Computer exception on the device page; it also wins during lessons (D-198). Not accepted |
| 7.10 | Policy inheritance | 🟢 | Nearest level wins: computer, group, room, branch, organization; "Rules come from" on the device page explains why (D-196). Not accepted |
| 7.11 | Policy priority | 🟢 | Group priorities are unique in the organization: a priority in use is refused (D-197). Not accepted |
| 7.12 | Policy conflict resolution | 🟢 | A level replaces farther ones completely; lessons win over levels except a computer exception (D-196, D-198); for settings the stricter value wins (D-240). Not accepted |
| 7.13 | Policy versioning | 🟢 | Numbered versions with who published them and what changed |
| 7.14 | Policy rollback | 🟢 | Restore an earlier version as a new version |
| 7.15 | Policy delivery | 🟢 | `GET /agent/v1/rules`: one signed document with rules and settings, ETag (C-4, D-240) |
| 7.16 | Policy acknowledgment | 🟢 | The agent reports the checksum of the applied rules in its heartbeat (C-6) and a result per setting; "Results on computers" on the policy page (D-240 `PROPOSED`, Windows only) |
| 7.17 | Policy digital signatures | 🟢 | Ed25519 signature checked by the agent before applying; key change: the next key is announced in signed rules, agents keep it and report the keys they trust, the Operations page shows who is ready before the switch (D-249, not accepted) |
| 7.18 | Offline policy cache | 🟢 | The agent keeps the last good signed document and goes on applying it without the server |
| 7.19 | Policy compliance | 🟢 | Compliance page: computers per state, filter by branch or room. Not accepted |

## 8. Web Filtering

Guardo'dagi asosiy imkoniyatlardan biri.

Rules are applied through the managed policies of Chrome, Edge and Firefox; other browsers are stopped while a rule set
is active (D-172). An optional DNS filter in the agent adds blocking at DNS level (D-261). No visited or blocked site
is collected: only the number of blocked lookups per rule set and day (D-166, D-210, D-262).

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 8.1 | Website blocking | 🟢 | Website rules page: rule sets in "block" mode, sent to the computers as signed rules (C-2, C-4) |
| 8.2 | Website allowlist | 🟢 | "Allow only" mode: every other site is blocked (D-172) |
| 8.3 | Website blocklist | 🟢 | "Block" mode with a list of domains and pages |
| 8.4 | Domain filtering | 🟢 | A domain covers itself and its subdomains; internationalized names accepted |
| 8.5 | URL filtering | 🟢 | Single pages: host and path, with the query if given |
| 8.6 | Category-based filtering | 🟡 | 17 site categories from the open UT1 lists (D-263, not accepted): the Platform Operator uploads each list (Platform → Site categories), a "block" rule set ticks categories, the agents download the lists checked by SHA-256 and block them in the DNS filter (8.13). Only domain fingerprints are kept. Missing: lists are not loaded on any server yet; no automatic list update; needs the DNS filter on; not run on a real Windows computer (D-175) |
| 8.7 | Social media restrictions | 🟡 | Categories "social networks" and "chat and messengers" (8.6) and the ready-made lists to start a rule set from. Missing: as 8.6 |
| 8.8 | Gaming websites restrictions | 🟡 | Category "games" (8.6) and the ready-made list. Missing: as 8.6 |
| 8.9 | Adult content restrictions | 🟡 | Category "adult content" (8.6) and the ready-made list. Missing: as 8.6 |
| 8.10 | Gambling website restrictions | 🟡 | Category "gambling" (8.6) and the ready-made list. Missing: as 8.6 |
| 8.11 | Schedule-based filtering | 🟢 | Room timetables: a rule set per lesson, applied on the computer's clock (C-3, D-198) |
| 8.12 | Group-based filtering | 🟢 | Rule sets on the organization, a branch, a room, a group or one computer (D-196, D-197). Not accepted |
| 8.13 | DNS filtering | 🟡 | Switch "Also block at DNS level" on the Website rules page (D-261, not accepted): the agent answers on 127.0.0.1 and becomes the computer's first DNS server, "no such site" for the domains of the active "block" rule set, everything else passed to the computer's own servers; original settings put back when off, on stop and after a crash. Windows (netsh) and Linux (resolv.conf). Missing: a run on a real Windows computer (D-175); pages and "allow only" stay with the browsers |
| 8.14 | Filtering event logs | 🟡 | Counts instead of a log (D-262, not accepted): the DNS filter counts blocked lookups per rule set and day, the agent sends the totals (`PUT /agent/v1/web-blocks`), kept 180 days. No site, time or account is collected (D-166). Events that are logged: browsers stopped, rules refused. Missing: counts of blocks made by the browsers themselves (they report none) |
| 8.15 | Filtering reports | 🟢 | "Blocked sites" on the Website rules page: totals per day, rule set and room for 7, 30 or 90 days, limited readers see their rooms (D-262, not accepted); dashboard figures from the settings (D-210) with blocked lookups of 7 and 30 days, also in the dashboard CSV; the "Web filtering" report file has blocked lookups of 30 days by rule set, room and day |
| 8.16 | Policy synchronization | 🟢 | Signed rules with ETag; the heartbeat says when rules changed and the agent reports the applied checksum (C-4 to C-6) |

## 9. Application Management

Qurilmalardagi dasturlarni nazorat qilish.

The agent collects installed software on Windows (compiled and checked, not yet run on a real Windows computer) and on
Linux. Program blocking is built (D-257, 2026-12-27, PO answer: block list and allow-only mode), not accepted and not
run on a real Windows computer. Software deployment was chosen by the PO on 2026-12-27 and is not built yet.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 9.1 | Installed application inventory | 🟢 | "Installed software" on the device page with a search; sent with the inventory (FR-INV-001) |
| 9.2 | Application blocking | 🟢 | Rule sets have program rules: the agent closes forbidden programs in the student's session within 2 seconds; they follow rooms, branches and lesson timetables like website rules (D-257, not accepted) |
| 9.3 | Application allowlist | 🟢 | Program mode "allow only": only listed programs and Windows itself run; Linux supports blocking only (D-257, not accepted) |
| 9.4 | Application blocklist | 🟢 | Program mode "block": program file names (steam.exe) or folders (C:\Games\); the "Unwanted software" page still finds computers that have them installed (D-257, not accepted) |
| 9.5 | Application version tracking | 🟢 | Each program's version; the device history names version changes |
| 9.6 | Unauthorized software detection | 🟢 | Computers with unwanted software listed on the Unwanted software page (APP-01). Detection only |
| 9.7 | Software installation | 🟢 | Software page: an admin uploads an .msi or .exe installer (at most 128 MiB, in parts; the server checks the file type and records its SHA-256) and installs it silently on a computer, room, branch or the whole organization (D-258). Each computer gets a signed install task naming the package and its SHA-256; the agent downloads it, refuses another file, and runs msiexec /qn or the fixed switches of the installer kind (NSIS, Inno Setup, /quiet). No free arguments. Computers that are off get it within 7 days. Not run on a real Windows computer yet |
| 9.8 | Software update | 🟢 | A newer version is uploaded as another package and installed over the old one (9.7). Automatic update (D-286, not accepted): "Update the computers that have an earlier version" at upload, or "Where: computers with an earlier version", sends the new version to every computer whose last Guardix install of that program was older and still there; never a downgrade. Only programs installed through Guardix are known; not run on a real Windows computer yet |
| 9.9 | Software removal | 🟢 | "Remove a program" or "Remove" of a package: a signed uninstall task names the program as Windows lists it; the agent uses msiexec /x for Windows Installer programs or the program's own silent removal command, and refuses programs without one (D-258). Windows only |
| 9.10 | Package repository management | 🟢 | Packages of the organization with name, version, file, silent switches, SHA-256 and uploader; archive keeps history and stops new deployments; a name and version are unique (D-258) |
| 9.11 | Deployment status | 🟢 | Deployments list the computers per state (waiting, running, done, failed, expired) and, per computer, the agent's result such as the installer's exit code (D-258) |
| 9.12 | Installation history | 🟢 | The device history names installs, version changes and removals seen in the inventory; the latest 50 deployments with who started them, and every task in the device's task list and the audit log (D-258) |

## 10. Monitoring & Telemetry

Qurilmalar va agentlarning texnik holatini kuzatish.

Built on 2026-12-26 (D-205 to D-208), not accepted. The charts were not looked at in a browser, and the agent's
collection was not run on a real Windows computer.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 10.1 | Live device status | 🟢 | Monitoring page: online and offline counts, computers with problems first, branch and room filter (D-208); room live state |
| 10.2 | CPU monitoring | 🟢 | Average and highest processor use per 5 minutes (D-205); chart on the device page |
| 10.3 | RAM monitoring | 🟢 | Memory used and total (D-205); chart on the device page |
| 10.4 | Disk monitoring | 🟢 | System disk used and total (D-205); chart on the device page |
| 10.5 | Network monitoring | 🟢 | Bytes sent and received per period (D-205); chart on the device page |
| 10.6 | Agent health | 🟢 | Problems: agent started 3 or more times in 24 hours, rules cannot be applied, online without metrics for 15 minutes (D-207) |
| 10.7 | Heartbeat monitoring | 🟢 | Heartbeat every 30 s; online or offline, problem when offline more than 24 hours (D-207) |
| 10.8 | Device uptime | 🟢 | System and agent uptime sent with the metrics (D-205) |
| 10.9 | Hardware health | 🟡 | Problems: disk free below 10 % or 5 %, memory or processor above 90 % for 15 minutes (D-207). Disks and battery (D-271, not accepted): each disk's own verdict (SMART), temperature, wear and hours, battery charge, capacity and cycles on the device page, read hourly; alerts "a disk reports a problem" and "battery below half of its design capacity". Missing: not run on a real computer (D-175); the Linux package recommends smartmontools for the disks (installed by apt by default) |
| 10.10 | Telemetry collection | 🟢 | `PUT /agent/v1/metrics` every 5 minutes; general values only, no process names, sites or files (D-205) |
| 10.11 | Telemetry retention | 🟢 | 5-minute samples 7 days, hourly averages and highs 90 days, older removed automatically (D-206) |
| 10.12 | Historical metrics | 🟢 | Device page charts for 24 hours, 7 days or 90 days, with a table view (D-208) |
| 10.13 | Monitoring dashboard | 🟢 | Monitoring page; problems also become alerts on the Alerts page (map 12) |

## 11. Remote Device Management

Masofadan qurilmalarni boshqarish.

Muhim xavfsizlik talabi: masofaviy buyruqlar ixtiyoriy shell bajarish shaklida qurilmasligi kerak. Har bir amal
oldindan belgilangan, ruxsat bilan himoyalangan va audit qilinadigan bo‘lishi lozim.

How the requirement is met (D-200, D-201): only typed tasks from a fixed list; each runs a fixed program with fixed
arguments, never through a shell, with no free text from the console. Each task needs `device.manage` and a fresh
verification, stays in the user's scope (D-186), expires after 15 minutes, runs once, is delivered only to the agent
with the device key, and is recorded in the audit log. Built on 2026-12-26, not accepted; not run on a real Windows
computer. Since 2026-12-27 every task is also signed (D-256, not accepted): the server signs each delivered task
with the rules signing key (Ed25519, key change of D-249 included), and the agent runs only the signed kind and
command, only for its own device and task id, and refuses unsigned, changed or foreign tasks; the device page says
whether tasks are signed.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 11.1 | Remote lock | 🟢 | "Remote actions" on the device page, or for the whole room (D-200) |
| 11.2 | Remote restart | 🟢 | One computer or the whole room; the person at the computer gets a 60-second warning (D-200) |
| 11.3 | Remote shutdown | 🟢 | One computer or the whole room; 60-second warning (D-200) |
| 11.4 | Remote logout | 🟢 | Signs out the user at the computer; one computer or the whole room (D-200) |
| 11.5 | Remote configuration | 🔴 | No separate task: policies and rule sets already reach the computers (D-204) |
| 11.6 | Remote command execution | 🟢 | Fixed list of read-only commands: network configuration, route table, connection to the server, disk space, running services, flushing the DNS cache; no free command or script (D-201) |
| 11.7 | Remote screen viewing | 🟢 | "Ask to see the screen" on the device page (device.manage, fresh verification): the person at the computer gets a question with the viewer's name and must accept; while it runs a banner with a stop button stays on top (D-270). About one picture a second; the server keeps only the latest picture in memory, nothing is recorded; only the viewer who asked sees it. Ends after 60 minutes, when the viewer leaves, or when the person stops it; every request, answer and end is audited. Windows only; not run on a real Windows computer yet |
| 11.8 | Remote assistance | 🟢 | Screen viewing (11.7) or control (11.9) with consent while the IT person guides the person at the computer (D-270, D-272) |
| 11.9 | Remote desktop | 🟢 | "Also control the mouse and keyboard" in the screen request (D-272): the question and the banner on the computer name the control. Clicks, double clicks, right clicks, scrolling, typed text and a fixed list of keys (Enter, Tab, arrows, Ctrl+C/V/X/Z/Y/A/S/F, Alt+Tab, Alt+F4 and a few more); no Windows key, no Ctrl+Alt+Del, and Windows keeps the inputs away from administrator windows. Typed text is never stored; the session records only how many inputs were sent. Windows only; not run on a real Windows computer yet |
| 11.10 | Remote file transfer | 🟢 | Files page: an admin uploads a file (at most 128 MiB) and sends it to a computer, room, branch or the whole organization (D-269). Only server → computer. Each computer gets a signed task with the file's name, size and SHA-256; the agent refuses another file and saves it in the fixed Guardix folder (Public Documents\Guardix on Windows, /srv/classguard/files on Linux), replacing a file of the same name, and never runs it. Per computer status and audit as for software deployment. Not run on a real Windows computer yet |
| 11.11 | Remote troubleshooting | 🟢 | Read-only checks: network interfaces, DNS and connection to the server, disks; output shown on the device page (D-200) |
| 11.12 | Wake-on-LAN | 🟢 | "Turn on" for a computer that is off, on the device page, for the room or for several computers of the Devices page (D-280, not accepted). The packet cannot cross the internet, so the server gives the task to another computer that is online on the same network (same /24 in its last inventory), else in the same room; that computer sends the magic packet for the hardware addresses the agent reported (5.17) as broadcasts. Needs Wake-on-LAN switched on in the computer's BIOS and network card; not run on real computers yet |
| 11.13 | Screen lock for attention | 🟢 | "Lock the screen" with a time (1 to 240 minutes, 45 by default) and an optional notice, and "Unlock", for a computer, the room or several selected computers (D-280, not accepted). A full-screen notice covers every screen and the keyboard is taken (Ctrl+Alt+Del stays with Windows); it is not the Windows lock, no password opens it, and it ends by itself when the time is over. Kept across restarts and a new sign-in. Windows only; not run on a real Windows computer yet |

## 12. Notifications & Alerts

Alerts come from the server's fixed problem rules of D-207 (thresholds not adjustable yet) and from suspected device
copies; the server checks every minute. Built on 2026-12-26, not accepted; e-mail was not sent through a real mail
provider.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 12.1 | In-app notifications | 🟢 | Alerts page and a count in the header; the Notifications bell with security notices and escalations (D-182, D-226) |
| 12.2 | Device offline alerts | 🟢 | Offline more than 24 hours, or online without metrics for 15 minutes (D-207) |
| 12.3 | Agent failure alerts | 🟢 | Agent started 3 or more times in 24 hours (D-207) |
| 12.4 | Security alerts | 🟢 | Suspected device copy as an alert; sign-in security events as security notices to the user (D-182) |
| 12.5 | Policy failure alerts | 🟢 | Website rules cannot be applied on the computer (D-207) |
| 12.6 | Storage alerts | 🟢 | System disk free below 10 % (warning) or 5 % (critical) (D-207) |
| 12.7 | Email notifications | 🟢 | Through the organization's own mail server: settings, test e-mail, recent e-mails; each user turns e-mail on for themselves (D-225). Not tried with a real mail provider |
| 12.8 | Notification preferences | 🟢 | Kinds the organization does not raise; kinds a user does not count as new; own e-mail choice |
| 12.9 | Notification history | 🟢 | Alerts page: open and closed alerts (closed kept 90 days); acknowledging is recorded in the audit log |
| 12.10 | Alert escalation | 🟢 | An alert nobody acknowledged within the organization's delay (30 minutes by default) is marked escalated once; every owner gets a notice and, with e-mail on, an e-mail (D-226). One level only |

## 13. Audit & Security

The audit log is a hash chain per organization, anchored hourly outside the database and checked daily (FR-AUD-002).
Built by 2026-12-26, not accepted.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 13.1 | Authentication audit | 🟢 | Sign-ins, refusals, second factor, password changes and resets, sessions recorded |
| 13.2 | User action audit | 🟢 | Every change in the console is recorded; refused access is recorded too (`access.refused`, once per user, route and reason each hour) |
| 13.3 | Device enrollment audit | 🟢 | Enrollment codes and enrollments recorded |
| 13.4 | Device revocation audit | 🟢 | Revoke, retirement and ownership changes recorded |
| 13.5 | Policy change audit | 🟢 | Policy and rule set drafts, versions, restores, assignments and archives recorded |
| 13.6 | Admin activity audit | 🟢 | Owner and Platform Operator actions recorded, the operator's in the platform log |
| 13.7 | Security event detection | 🟢 | Security events page: counts of 15 security actions over 1 to 90 days and the newest 25 |
| 13.8 | Audit search | 🟢 | Audit page filters: person, target, action, period |
| 13.9 | Audit export | 🟢 | CSV export, at most 100,000 records; the export itself is recorded first |
| 13.10 | Audit retention policy | 🟢 | Records older than one year are removed by the retention program; the chain stays verifiable |
| 13.11 | Encryption at rest | 🟢 | Second-factor secrets and mail passwords encrypted; tokens and sessions stored only as hashes; backups encrypted (D-214). The database disk is encrypted by the host (SECURITY_ARCHITECTURE §10) |
| 13.12 | Secure transport | 🟢 | TLS 1.3 and 1.2 only, HSTS; computers use mutual TLS with their device key |
| 13.13 | Secret management | 🟢 | Secrets only in files with a checked owner and mode, never in settings or logs |
| 13.14 | Certificate rotation | 🟢 | Device credentials are renewed after 30 days, the earlier key kept 7 days (FR-AGENT-004); the server's own TLS certificates (console and agent name) are checked every minute and a new valid pair is loaded without a restart, shown on the Operations page (D-255, not accepted); rules signing key change as in 7.17 (D-249) |
| 13.15 | Security incident management | 🟢 | Security incidents page: title, severity, state, notes; opened from a security event; every change recorded (minimal version chosen by the Product Owner) |

## 14. Dashboard & Analytics

Dashboard page, the console's start page (D-209 to D-212). Built 2026-12-26; checked 2026-12-27: DashboardDatabaseTest
4/4, console dashboard tests 7/7. Not accepted.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 14.1 | Admin dashboard | 🟢 | Dashboard is the start page; each section shown only with its permission; a limited reader counts only what it reaches (D-209, D-186) |
| 14.2 | Device statistics | 🟢 | Devices widget: computers by state, system and ownership; agent versions in use |
| 14.3 | Organization statistics | 🟢 | Organization widget: branches, rooms, departments, groups, computers in no room |
| 14.4 | Online/offline statistics | 🟢 | Online and offline widget: online, offline, never connected, seen in 24 hours and 7 days (server time) |
| 14.5 | Security statistics | 🟢 | Security widget: suspected copies, key protection, open alerts by kind and severity, revoked in 30 days |
| 14.6 | Policy compliance statistics | 🟢 | Rules compliance widget (`policy.read`) |
| 14.7 | Application statistics | 🟢 | Applications widget: most installed programs, unwanted software found and on how many computers |
| 14.8 | Web filtering statistics | 🟢 | From the settings only: rule sets, lists, where assigned, computers that follow them; no visited sites collected (D-210) |
| 14.9 | Historical charts | 🟢 | One line per organization and day, kept a year; charts for 30, 90 and 365 days (D-211) |
| 14.10 | Custom dashboard widgets | 🟢 | Each user switches the eight widgets on or off and orders them; saved per user (D-209) |
| 14.11 | CSV / PDF export | 🟢 | CSV per widget from the server, recorded as `dashboard.exported`; PDF is the printed page (D-212) |

## 15. Reports

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 15.1 | Device reports | 🟢 | Reports page (2026-12-26) |
| 15.2 | Organization reports | 🟢 | Reports page (2026-12-26) |
| 15.3 | User activity reports | 🟢 | Reports page (2026-12-26) |
| 15.4 | Security reports | 🟢 | Reports page (2026-12-26) |
| 15.5 | Policy compliance reports | 🟢 | Reports page (2026-12-26) |
| 15.6 | Application reports | 🟢 | Reports page (2026-12-26) |
| 15.7 | Web filtering reports | 🟢 | Reports page (2026-12-26) |
| 15.8 | Scheduled reports | 🟢 | Daily or weekly, runs kept 90 days; e-mailed as CSV to chosen users (D-237, not accepted) |
| 15.9 | Export reports | 🟢 | CSV with `data.export`, printed page as PDF; no Excel (Product Owner, 2026-12-27) |

## 16. Backup & Recovery

A separate program `classguard-backup` on the host, under its own system user and a replication role; runbook
`docs/operations/BACKUP_AND_RESTORE.md`. Built on 2026-12-26 (D-213 to D-217), not accepted. Tested end to end on a
real PostgreSQL 18 cluster; the install script and systemd units (need root), a NAS and a restore with real data were
not run.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 16.1 | Database backup | 🟢 | Daily base backup checked with `pg_verifybackup`, and the database log streamed continuously (new data written every 30 s) to a folder outside the server's disk (D-213) |
| 16.2 | Automated backup | 🟢 | systemd timers: base backup at 02:00, configuration at 03:30; log streaming as a service |
| 16.3 | Encrypted backup | 🟢 | Every file encrypted with an age public key before it is written, with a checksum beside it; the private key stays offline (D-214) |
| 16.4 | Backup retention | 🟢 | 30 days: any point of the last 30 days can be restored; older files removed automatically (D-215) |
| 16.5 | Restore procedure | 🟢 | `classguard-backup restore`: only a complete chain, to its newest point; refuses a missing or damaged file. Afterwards every session, open invitation, token, room code and password reset ends (D-217) |
| 16.6 | Restore testing | 🟢 | `restore-test` by hand at least every 35 days (needs the offline key); the Backup page warns when it is missing or failed |
| 16.7 | Disaster recovery | 🟢 | Runbook; Backup page for the Platform Operator with 12 kinds of warning (D-216). Drill (map 21.13): data folder lost, restored with nothing lost in 12 s |
| 16.8 | Configuration backup | 🟢 | Encrypted copy of `/etc/classguard` every day |

## 17. Subscription & Licensing

Kelajakda Guardix tijoriy mahsulot sifatida sotilishi uchun.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 17.1 | Subscription plans | 🟢 | 5,000 UZS per computer per month (D-285, not accepted); the operator's plans stay for special offers (D-218) |
| 17.2 | Organization licensing | 🟢 | A plan applied to an organization; read-only after the grace period (not accepted) |
| 17.3 | Device limits | 🟢 | Enrollment refused when the plan's computers are full (not accepted) |
| 17.4 | License activation | 🟢 | One-time activation codes entered by the Owner (not accepted) |
| 17.5 | License expiration | 🟢 | Banner 14 days before the end, 3 days of grace, then the console closes except the Subscription page until it is paid; computers keep their last rules (D-285, not accepted) |
| 17.6 | Billing management | 🟢 | The owner orders N computers for 1 to 12 months and gets the invoice at once (price shown before, D-285); the operator still issues and cancels plan invoices (not accepted) |
| 17.7 | Payment integration | 🟢 | Payme and Click pay issued invoices online; the operator still records bank transfers and cash. D-245 approved 2026-12-27; the Click formats are not yet checked in Click's test environment (not accepted) |
| 17.8 | Subscription history | 🟢 | History on the Owner's and the operator's pages (not accepted) |
| 17.9 | Usage statistics | 🟢 | Totals on the operator's Subscriptions page (not accepted) |

## 18. System Administration

The Platform Operator's Operations page (D-222 to D-224, D-233, D-234), built by 2026-12-27, not accepted. The pages
were not tried in a browser against a running server.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 18.1 | Global system settings | 🟢 | Server settings page (from Operations): support contact shown on the sign-in and profile pages, an announcement banner for every signed-in user with an optional end, the language of new organizations, revision-checked and audited (`service.settings_changed`); the startup settings file shown read only, secret files only as set (D-268) |
| 18.2 | Organization settings | 🟢 | Owner's organization settings page (D-236); suspension and features per organization by the operator |
| 18.3 | System health | 🟢 | Operations page: service state, backup, log archive, totals per organization, warnings |
| 18.4 | Database health | 🟢 | Operations page: database reachable or failed, and its structure version; a failure is a warning |
| 18.5 | Background job monitoring | 🟢 | Every background job: OK, running, late (15 minutes after due), last run failed, paused |
| 18.6 | Scheduler management | 🟢 | Run now, pause and resume per job; recorded in the platform audit log (D-222) |
| 18.7 | API rate limiting | 🟢 | 100 agent requests per device key in 10 minutes, then 429 with `Retry-After`; console, enrollment and contact form limits; "Request limits" card (D-233). Limits are fixed, not operator settings |
| 18.8 | API documentation | 🟢 | Integrations page: getting started, each route's access, parameters, fields and answers, JSON download (D-234). Example answers on 3 of 184 routes only |
| 18.9 | System logs | 🟢 | One JSON object per line with permitted fields only, request number on every line, no secrets (NFR-OBS-001); log archive state on the Operations page. Server log page (Operations → Server log): the newest 5 000 lines of this server in memory, same fields as the host log; level, text and request-number filters, older pages, follow every 5 s, download as JSON lines (D-266, not accepted). Older lines and lines from before a restart stay in the host log; with several servers each shows its own |
| 18.10 | Maintenance mode | 🟢 | Users may sign in and read, every change answers 503 with the operator's message; operator and agents unaffected (D-223) |
| 18.11 | Feature flags | 🟢 | Five areas per organization: live view, unwanted software, reports, remote actions, e-mail alerts (D-224) |
| 18.12 | Configuration management | 🟢 | One settings file per server; a secret written as a setting value is refused; secrets only in files with a checked owner and mode; configuration backed up daily, encrypted (16.8) |

## 19. Integration & API

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 19.1 | REST API | 🟢 | Read-only API tokens `cg_…` for other programs (D-227, not accepted) |
| 19.2 | OpenAPI documentation | 🟢 | `GET /api/v1/api-description`; API reference page in the console (D-234, not accepted) |
| 19.3 | API versioning | 🟢 | `/api/v1` paths and the `API-Version: 1` header (D-227, not accepted) |
| 19.4 | Webhooks | 🟢 | Signed HTTPS calls for alerts and audit records, retries, delivery log (D-228, not accepted) |
| 19.5 | External identity provider | 🔴 | Deferred by the Product Owner (D-231) |
| 19.6 | LDAP / Active Directory | 🔴 | Deferred by the Product Owner (D-231) |
| 19.7 | SIEM integration | 🟢 | Syslog RFC 5424 over TLS (D-229, not accepted) |
| 19.8 | Monitoring integrations | 🟢 | `GET /metrics` for Prometheus with a monitoring token (D-230, not accepted) |
| 19.9 | External reporting integration | 🟢 | Reports and data read with API tokens (D-227, not accepted) |

## 20. Frontend & User Experience

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 20.1 | Authentication UI | 🟢 | Sign-in with second factor; one-time administrator passwords, forced change (D-232) |
| 20.2 | Main dashboard | 🟢 | Widgets, customizing, history with CSV per period (D-235); branch or room filter in the address, numbers link to the device list, alerts, unwanted software and compliance with the same place; device list filters by branch (D-250, not accepted) |
| 20.3 | User management UI | 🟢 | Users, roles, scopes; owner resets a second factor; own factor and recovery codes (D-235, not accepted) |
| 20.4 | Device management UI | 🟢 | List and page refresh every 30 s, CSV export, protection state, inventory on request, policy settings (D-235, D-238 to D-240, not accepted) |
| 20.5 | Enrollment management UI | 🟢 | Enrollment tokens and room codes |
| 20.6 | Organization management UI | 🟢 | Organizations with real computer counts, first owner (D-232, D-238, not accepted) |
| 20.7 | Policy management UI | 🟢 | Policies, versions, groups; results on computers (D-240, not accepted; applied on Windows only) |
| 20.8 | Web filtering UI | 🟢 | Website rules, levels, timetable, compliance |
| 20.9 | Application management UI | 🟢 | Installed software and unwanted software (detection only, nothing blocked) |
| 20.10 | Monitoring UI | 🟢 | Monitoring page, live room view, device metrics |
| 20.11 | Notifications UI | 🟢 | Alerts with escalation from 5 minutes (D-235, not accepted) |
| 20.12 | Reports UI | 🟢 | Reports, schedules, e-mail recipients (D-237, not accepted) |
| 20.13 | Audit log UI | 🟢 | Audit log narrowed by person and target, security events, incidents (D-235, not accepted) |
| 20.14 | Responsive design | 🟢 | Layout test at 360/768/1280 px in uz/ru/en, 23 pages (not accepted) |
| 20.15 | Accessibility | 🟢 | Check after every console test; contrast and focus test; screen reader check in Chromium's accessibility tree, 23 pages in uz/ru/en: a title per page, landmarks, focus on the new page's heading, closed phone menu out of reach, refusals read out (D-274, not accepted); no run with a real screen reader yet (NVDA steps in `docs/product/CONSOLE_REVIEW.md`) |
| 20.16 | Uzbek / Russian / English localization | 🟢 | Every page in uz/ru/en; server texts in the organization's language (D-236); wording test: one Uzbek apostrophe, a glossary of key terms, no developer words in user texts; a review sheet for native reviewers (D-274, not accepted); no native review yet |

## 21. QA, Testing & Release Engineering

Bu alohida modul emasdek ko‘rinsa-da, Enterprise mahsulot uchun majburiy platforma qatlami.

Tools: `scripts/qa/stack.sh` (the whole product with invented data), `qa/load`, `qa/pentest`, `scripts/qa/dr-drill.sh`;
CI `.github/workflows/ci.yml`, releases `release.yml`. Not accepted. The GitHub Actions runs have not been looked at
from the development sessions (no `gh`), so no CI run is known to have passed.

| № | Funksiya | Holati | Izoh |
|---|---|---|---|
| 21.1 | Backend unit tests | 🟢 | Full server suite on 2026-12-27: 1,043 tests, 0 failures, 3 skipped |
| 21.2 | Backend integration tests | 🟢 | Database tests against a real PostgreSQL 18 (native locally, Docker in CI); route, contract and architecture tests |
| 21.3 | Frontend unit tests | 🟢 | Vitest: 45 files, 303 tests on 2026-12-27 |
| 21.4 | Frontend type checking | 🟢 | `tsc --noEmit` in the build and in CI |
| 21.5 | Playwright E2E | 🟢 | Against the QA stack with the Go agent, locally and in the CI QA stack job |
| 21.6 | Native PostgreSQL testing | 🟢 | `-Pclassguard.test.native-postgres`: tests start their own PostgreSQL 18 cluster without Docker |
| 21.7 | Docker-based tests | 🟡 | Testcontainers tests run in CI on GitHub's Docker. Missing: no CI run seen; locally they are skipped without Docker |
| 21.8 | Security scanning | 🟢 | Secret scan of the whole history (gitleaks) in CI; automated attacks (21.12); static code analysis: staticcheck on the Go programs (agent for Linux and Windows together, backup, qa) with a self-test, in CI (`scripts/staticcheck.sh`); the server compiles with `-Xlint:all -Werror`, the console with TypeScript strict mode |
| 21.9 | Dependency vulnerability scanning | 🟢 | osv-scanner on the Gradle lock files, `npm audit` for the console, `govulncheck` for the Go modules (agent, also as built for Windows, backup, qa) with the standard library in CI; Go pinned to 1.26.12 (`toolchain` in go.mod), which removed 30 reachable standard-library findings of 1.26.0; each scanner has a self-test (D-265, not accepted; no CI run seen) |
| 21.10 | Container security | 🟢 | Database container pinned by digest, read-only, capabilities dropped, no new privileges, port on localhost only; Trivy scans the product's images (HIGH and CRITICAL with a fix fail) with a self-test. The postgres image's own packages: 0 findings; 30 in its `gosu` helper's Go library, checked unreachable and listed one by one in `.trivyignore.yaml` (D-265, not accepted; no CI run seen) |
| 21.11 | Load testing | 🟢 | 2,000 simulated agents: 12,005 heartbeats, 0 errors, p95 13.9 ms; 2,000 enrollments; three defects found and fixed |
| 21.12 | Penetration testing | 🟡 | `qa/pentest`: 60 automated attacks, none got through. Missing: a penetration test by an outside person |
| 21.13 | Disaster recovery testing | 🟢 | `dr-drill.sh`: data folder lost, restored with the offline key, nothing lost (106 of 106 writes), 12 s |
| 21.14 | CI/CD automation | 🟡 | CI on every push to main and every pull request: server, console, Go, Windows agent build, scans, QA stack job. Missing: no run seen passing; no automatic deployment |
| 21.15 | Release management | 🟡 | `release.yml` on `vX.Y.Z` tags: all checks, draft release with SHA-256 sums; agent self-update with staged rollout (6.10, 6.11). Missing: no version tag yet, so it has never run |

## 22. AI Smart Classroom

Rooms, never people: devices analyse on site and send only results; no video, faces or names reach the server, and
emotion detection is not built (D-276). Cameras and sensors connect through the room-device API (D-277).

| # | Capability | Status | Notes |
|---|---|---|---|
| 22.1 | Classroom occupancy | 🟡 | "Rooms now" page: people now and the share of the room's capacity, from a counter or a camera's own counting through the room-device API (D-277, not accepted). Missing: no real device tested (simulator `qa/roomsim`) |
| 22.2 | Classroom activity analytics | 🔴 | Later: anonymous room-level activity only, never per pupil; no emotion detection (D-276) |
| 22.3 | Classroom safety detection | 🟡 | A camera may report a fall or an unusual event as a kind and a time; shown 24 hours as a critical warning of the room (D-277, not accepted); a critical room alert, e-mailed and sent to webhooks, listed on "Rooms now" (D-283, not accepted). Missing: no real camera tested |
| 22.4 | Entry and exit analytics | 🟡 | Entries and exits per room and day, today on the "Rooms now" page; kept 400 days (D-277, not accepted); a chart of 7, 30 or 90 days for all rooms or one, totals per room, and the periodic report "Entries and exits" (CSV) per room and day. Missing: no real device tested |
| 22.5 | Classroom environment | 🟡 | Temperature, humidity, CO2 and light per room with warnings (D-277, not accepted); limits per organization on "Rooms now", warnings become room alerts, e-mailed and sent to webhooks (D-283, not accepted). Missing: no real sensor tested |
| 22.6 | Smart Bell | 🟡 | Ring at lesson start, end and a warning before the end from the room timetables; chosen computers play one of three sounds (D-275, not accepted). Missing: not run on real speakers; no bell hardware or relay |
| 22.7 | Smart Energy | 🔴 | Later: lights, air conditioning and devices off in empty rooms, from occupancy and a relay (D-277) |

## 23. AI-powered IT Operations

Our own engine on the Guardix server: statistics and rules on the computers' own measurements, nothing sent to an
outside service; every finding names its numbers; a fix runs only after an administrator confirms it (D-278). An
outside LLM for free-form questions may be switched on later by the Platform Operator.

| # | Capability | Status | Notes |
|---|---|---|---|
| 23.1 | AI Device Health | 🟢 | "AI insights" page: a score of 100 for every computer, minus the weight of each finding (disks, free space, battery, memory and processor over 30 days, unusual hours, agent problems), worst first (D-278, not accepted) |
| 23.2 | Predictive Maintenance | 🟢 | Disks that report failing or early signs, wear of 90 % or more, 60 °C or more, 35,000 hours; days until the disk is full from 14 days of growth; worn batteries (D-278, not accepted). SMART history: the last reading of each disk per day, kept a year, drawn on the device page (30, 90, 365 days); a disk whose wear reaches 90 % within 180 days at its pace of the last 90 days is predicted ("disks wearing fast") |
| 23.3 | AI Anomaly Detection | 🟢 | Processor, memory and network of the last 6 hours against the computer's own week (3 standard deviations and a high value) (D-278); since D-281 also the connection time to the server against its usual time, error bursts against a usual day, and the program behind a load (top programs by name), not accepted |
| 23.4 | Auto Remediation | 🟢 | Each cause offers fixes of a safe list (restart, clear the DNS cache, remove temporary files older than 7 days, check disk space, run the checks, report the inventory); they run as device tasks only after an administrator with device.manage confirms, with a fresh verification, audited (D-278, not accepted). New agent operations `clean_temp` and `restart_print_spooler` (D-284, not accepted); not run on a real Windows computer |
| 23.5 | AI IT Assistant | 🟡 | Questions in Uzbek, Russian or English ("Why are the computers in room 203 slow?") answered from the same numbers: causes, health, possible failures, unusual activity, room resources (D-278, not accepted). Missing: free-form questions through an optional outside LLM |
| 23.6 | Root Cause Analysis | 🟢 | Causes of a room or computer, the most serious and most common first, with the computers, advice and fixes; a busy shared network or too little memory across a room are named (D-278). Since D-281 the agent sends network quality (server and gateway), the busiest programs, updates of 30 days and error counts: the room's own network, one program or one update on many computers, program and system crashes and disk errors are named (not accepted) |
| 23.7 | Capacity Planning | 🟢 | Every room: processor and memory over 30 days, what it needs (memory, processor, disk) and when the processor load reaches 80 % at its 90-day trend (D-278, not accepted); with the room capacity set on "Rooms now", "too few computers": seats against active computers and how many are missing |
