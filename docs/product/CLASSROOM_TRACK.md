# Classroom track (education first)

Decisions: register §1.26 (D-165 to D-168), 2026-12-26. The classroom capabilities come before the other UEM work;
the first agent is for Windows; only the name of the account signed in now is shown (no history, no screen); lesson
schedules are the capability beyond Guardo PC. Status of every row below: `PLANNED` unless a later commit says more.

## 1. Guardo PC, as read on 2026-12-26

Source: `guardo.uz` (UZ, EN), `guardo.uz/download/`; `app.guardo.uz` serves only a script shell (no readable
content). Earlier reading: `COMPETITOR_ANALYSIS.md` §3.

| Guardo capability | Public statement |
|---|---|
| Website rules | Block a domain or one page, or allow only listed sites |
| Rooms and branches | Each room has its own rules; rooms belong to branches |
| Live status | Online, who sits at the computer, whether the rules arrived; event list |
| Signed rules | Rules are digitally signed; a student account cannot change them; forged rules are refused |
| Delivery | A change reaches every computer within 30 seconds |
| Offline | The last rules keep working without internet |
| Installation | Agent with a room code; silent install for many computers (`/VERYSILENT /CODE=…`) |
| Users | Administrators and observers; administrators are not restricted on the computers |
| Backup | Daily, encrypted, kept apart |
| Platforms | Windows 10/11 64-bit; Chrome and Edge (Firefox, Yandex in testing); Android app |
| Not yet | Blocking of programs and games ("coming soon") |
| Price | 5,000 UZS per computer per month, at least 10, 7 days free |

## 2. Where ClassGuard is better by design

- Tenant isolation in the database (row-level security), an audit chain, recent verification for risky actions.
- Device identity by a key in TLS (D-156), not a reusable code alone; enrollment refusals recorded and limited.
- Versioned rules with restore, a preview of the reach before assignment (FR-POL-001/2).
- Lesson schedules (D-168): rules by timetable, evaluated on the computer, so they also work offline.
- Privacy: only the current account name (D-166); no browsing history, no screen content.

## 3. Milestones

| ID | Slice (server, console, tests together) | Needs |
|---|---|---|
| C-1 | **Branches and rooms**: create, rename, delete; a device belongs to at most one room; devices list filtered by room; audit | — |
| C-2 | **Website rules**: rule sets with mode `block` or `allow_only`, entries as domain or exact page, drafts and published versions, assignment to rooms | C-1 |
| C-3 | **Lesson schedules**: weekly timetable per room (day, start, end, rule set), the organization's time zone, the rule set outside lessons | C-2 |
| C-4 | **Effective rules of a device**, computed and signed by the server (Ed25519), with a checksum | C-3; signing key storage (D-35 kind) |
| C-5a | **Windows agent, first step** (Go, D-170): service, device key in a DPAPI file (D-171), enroll (M4-1 endpoint), heartbeat every 30 s (D-157) so the device becomes `active`, signed-in account (D-166), status | C-1; decided (D-157, D-161, D-169 to D-175); end-to-end on the Product Owner's Windows computer after DK-A (D-175) |
| C-5b | **Windows agent, rules**: fetch and verify the signed rules, apply them in Chrome, Edge and Firefox, stop other browsers (D-172), evaluate the timetable offline | C-4, C-5a; W13 |
| C-6 | **Live status** in the console: online, signed-in account, rules version applied, events | C-5 |
| C-7 | **Installer** with a room code, silent mode for many computers | C-5; signing certificate |

**C-1 built** (2026-12-26, not accepted): change file 0021 (`app.branch`, `app.room`, `app.room_device`, row rules),
`DeviceRooms` and `RoomController` (`/api/v1/branches`, `/api/v1/rooms/{id}`, `/devices?roomId=`, the room on the device
page), console pages Rooms and room details. Checks without Docker: server 742 tests, 0 failed, 3 skipped (container);
console Vitest 99/99; Playwright 37/37 (5 new in `e2e/rooms.spec.ts`). The three LOW points of the audit are fixed
(2026-12-26): a parallel create or rename to one name gives 409 `already_exists`, parallel device changes wait for each
other (devices, then rooms locked in one order; no deadlock, no retry); a room that a device leaves gets a new revision
and its own `room.changed` record; revoked and retired devices stay in their room but are not in `deviceCount`.

**C-2 built** (2026-12-26, not accepted): change files 0022, 0024, 0025 (`app.site_rule_set`, `app.site_rule_version`,
`app.room_site_rules`, per-entry bounds), `SiteRules`, `SiteEntries`, `/api/v1/site-rules`, console Website rules pages;
the review LOW points of two peer sessions are fixed. Checks without Docker: server 771 tests, Playwright 41/41.

**C-3 built** (2026-12-26, not accepted): change file 0026 (`app.timetable_setting`, `app.room_timetable`,
`app.room_lesson`). A room's weekly lessons (ISO weekday, start and end in minutes, a published rule set) replace each
other as a whole with the revision; lessons of a day may touch, not overlap; the room's rule set (C-2) applies outside
lessons; one time zone per organization, `Asia/Tashkent` until set. `GET/PUT /api/v1/rooms/{id}/timetable` (with what
applies now and until when), `GET/PUT /api/v1/timetable-settings`; a rule set used by lessons cannot be archived; audit
`timetable.changed`, `timetable.zone_changed`. Console: timetable on the room page (edit, add, copy Monday to the
weekdays), time zone on the Website rules page. Checks without Docker: server 779 tests (3 skipped), Vitest 116/116,
Playwright 45/45 (4 new in `e2e/timetables.spec.ts`). The computers evaluate the timetable themselves only with C-4 and
C-5b. Not decided here (defaults chosen): lessons crossing midnight are not offered; at most 200 lessons per room.

**C-4 built** (2026-12-26, not accepted; no change file): `GET /agent/v1/rules` on the agent name with the device key in
TLS (the same checks as the heartbeat, through the new `device.api.AgentIdentity`) answers the device's room, time
zone, rule set outside lessons, lessons and the published versions they use, as canonical JSON (keys sorted) signed
with Ed25519; `checksum` (SHA-256 of the content) is the ETag, 304 while unchanged; 503 `rules_unavailable` while no
key is set (`classguard.rules.signing-key-file`, PEM PKCS#8 Ed25519, optional). `GET /api/v1/devices/{id}/effective-rules`
(`policy.read`) and the section "Website rules on this computer" on the device page show the same content. Checks
without Docker: the new server tests pass on a clean copy (EffectiveRulesDatabaseTest 4 with real device keys and
signature check, Ed25519RulesKeyTest 2, CanonicalJsonTest 2, RouteRulesTest, EnrollmentBoundaryTest); Vitest 119/119
(3 new). Not run yet: the full server suite and Playwright, because main does not compile at af86d21 (RouteRule D-186
work of another session) and the LAN install blocks `installInsecureTest`. Open for the Product Owner: where the
signing key is kept in production (D-35 kind), how the public key reaches the agent (installer, C-7), whether the
heartbeat's `policyChanged` should say when the checksum differs.

**C-5b built** (2026-12-26, not accepted, not yet run on Windows): the agent installs the rules public key
(`enroll -rules-key FILE` or `rules-key -key FILE`; PEM from `openssl pkey -pubout`), fetches `GET /agent/v1/rules`
every 2 minutes (304 while unchanged), verifies the Ed25519 signature, refuses rules for another device or older than
the applied ones, keeps the last verified rules in `rules.json` for offline use, evaluates the timetable every 5 s in the
organization's time zone and writes the managed policies of Chrome, Edge and Firefox under `HKLM\SOFTWARE\Policies`
(D-172: block → URLBlocklist; allow_only → URLBlocklist `*` plus URLAllowlist; Firefox WebsiteFilter; private and guest
windows off while a rule set is active). While a rule set is active other browsers (Opera, Brave, Vivaldi, Yandex and
others) are stopped; Firefox is closed when its policies change (it reads them only at start). The heartbeat reports
the applied checksum (`policyChecksum`); uninstall removes the policies. Checks: Go tests (rules, enforce, apply, client;
race detector on), Windows build and vet; Playwright `e2e/agent-rules.spec.ts` 3/3 against the real server: the
signature verifies with the public key in Node, 304, 401 without a credential, the device page shows the rules, and the
Linux build of the agent enrolls, fetches, verifies and keeps the rules. The registry writes and stopping browsers run
only on Windows and are not yet checked there (D-175, the Product Owner's computer). The server refuses the signing key
in a folder other accounts can write (keep it in a 0700 folder). Defaults chosen, open for the Product Owner: the
agent's policy values replace other policies of the same names (a school GPO with its own URLBlocklist is overwritten);
the stopped browsers are only logged on the computer (D-172 "reported as an event" needs an agent event route); a
revoked device keeps its last rules; how the public key reaches the computer (installer, C-7).

**C-6 built** (2026-12-26, not accepted, not yet run on Windows): change file 0030 (`app.device.applied_rules_checksum`,
`applied_rules_at`). The heartbeat stores the checksum of the rules the agent applies, answers `policyChanged` when the
device would get other rules now (never without a signing key), and takes up to 10 agent events (other browsers stopped,
rules refused with a reason, browser policies not written) as device history written by the server, at most 120 per
device and hour. The agent fetches the rules at once on `policyChanged` (at most every 20 s), so a change arrives within
about one heartbeat (CT-3, D-157) instead of the 2-minute poll. `GET /api/v1/rooms/{id}/live` (`device.read`, limited
readers only for their rooms, D-186): online, account signed in, rules current / outdated / waiting / unsigned. Console:
the room's computer table has "Signed in" and "Website rules" and refreshes every 15 s while visible; the device page
says whether the computer applies the current rules. Checks: server tests (heartbeat 6, effective rules 6, routes,
OpenAPI contract, migration), Go tests with the race detector, Vitest; Playwright 48/49 on a fresh database, the only
failure `console.spec` device filters (not C-6); in `agent-rules.spec.ts` the real agent got a new rule version within
60 s. Defaults chosen: a computer is online up to 90 s after its last heartbeat (as the device list); the live view is
polled, not pushed.

**C-5a built** (2026-12-26, not accepted, not yet run on Windows): server `POST /agent/v1/heartbeat` (change file
0023, `lookup.device_credential`, activation with `device.activated`, account signed in now as latest value, console
"Signed in now" with an administrator warning); Go module `agent/` (DPAPI key file, enroll, heartbeat 30 s ±10 %,
backoff, Windows service, `-address` when the name is not in DNS). Run on Linux against the insecure-test server:
enroll → pending, first heartbeat → active, revoked → 401; no token in logs. Windows test steps:
`WINDOWS_AGENT_TEST.md` (needs DK-A first, D-175).

**C-7a built** (2026-12-26, not accepted, not yet run on Windows): room enrollment codes (D-176). Change file 0032
(`app.room_enrollment_code`, `app.room_enrollment_code_use`, `lookup.room_enrollment_code`; codes and uses go with
their room). `RoomEnrollmentCodes` and `/api/v1/rooms/{id}/enrollment-codes` (GET, POST), `DELETE
/api/v1/room-enrollment-codes/{id}`, all `device.enroll` and limited to the rooms of the user's scope (D-186): one code
per room, 1 to 500 uses (default 50), 7 days, 160 random bits shown once as `XXXX-XXXX-…` (Base32), SHA-256 stored,
at most 200 open codes per organization; audit `enrollment.room_code_created`, `_cancelled`, `_used`. `POST
/agent/v1/enroll` takes `roomCode` instead of `token`: the device is created pending **in the code's room**
(`room.changed`); refusals `cancelled`, `expired`, `used_up` as `enrollment.refused`; the same code and key within 24
hours give the same device without a use. Agent: `enroll -room-code CODE` or `-room-code-file FILE|-` (form checked
before sending). Console: "Installation codes" on the room page (create, shown once with the enroll command, uses, cancel).
Checks: RoomEnrollmentCodesDatabaseTest 5 and RoomCodeSecretsTest 3 on PostgreSQL, the enrollment tests, Go tests
(Linux and Windows vet), Vitest `roomCodes.test.tsx` 5. Open: retention of old codes (kept with their room for now);
the MSI with `ROOMCODE=` and `SERVER=` is C-7b.

**C-7b built** (2026-12-26, not accepted, **not yet run on Windows**): the MSI (D-177). `agent/packaging/windows/
classguard-agent.wxs` and `build-msi.sh --server NAME --ca FILE --rules-key FILE [--version V]` (Go and wixl; checked
here with wixl 0.103: x64 package, program, server CA and rules key in `Program Files\ClassGuard\Agent`).
`msiexec /i … /qn ROOMCODE=… [SERVER=…] [ADDRESS=…]` runs `classguard-agent.exe setup` as LocalSystem: enroll with the
room code once (skipped on an enrolled computer, so a reinstall or a newer version keeps the device, D-178), install or
update the service and start it. Upgrades stop the old service first (`classguard-agent stop`); removal runs
`uninstall` (service and browser policies; the data folder with the key stays). The room code is hidden from installer
logs (MsiHiddenProperties, HideTarget set after wixl). Test steps: `WINDOWS_AGENT_TEST.md` §2a. Open: the
code-signing certificate (D-177, before the pilot; until then a test signature on test computers); whether removal
should also delete the data folder.

C-1 to C-4 need no open decision and can be built now. Windows agent answers: register §1.27 and §1.28; C-5a is decided and can be built; its end-to-end check runs on the Product Owner's own Windows computer after DK-A (D-175); C-7 is decided (room code D-176, MSI and signing D-177); no agent self-update in C-5 (D-178).

## 4. Open points (not decided by §1.26)

| ID | Question | Recommendation |
|---|---|---|
| CT-1 | Agent routes after enrollment: heartbeat, rules (D-157) | **Decided** (D-157): device key in TLS on every agent route, heartbeat every 30 s |
| CT-2 | Windows versions (D-28) | **Decided** (D-28): Windows 10 22H2 and Windows 11, 64-bit |
| CT-3 | Delivery time of a rule change | **Decided** (D-157): polling every 30 s, a change arrives within about 30 s |
| CT-4 | Enforcement in browsers | **Decided** (D-172): Chrome, Edge and Firefox managed policies; other browsers stopped |
| CT-5 | Room code reusable for many computers (Guardo) against single-use tokens (D-155) | **Decided** (D-176): room enrollment code, up to N uses (default 50, at most 500) within 7 days, each use recorded |
| CT-6 | Android app, billing | Later; not part of C-1 to C-7 |
