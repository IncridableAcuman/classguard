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
| C-5 | **Windows agent** (Go, D-04): enroll (M4-1 endpoint), heartbeat, fetch and verify the signed rules, enforce them in Chrome and Edge through their managed policies, evaluate the timetable offline, report the signed-in account | C-4; D-157, D-28 |
| C-6 | **Live status** in the console: online, signed-in account, rules version applied, events | C-5 |
| C-7 | **Installer** with a room code, silent mode for many computers | C-5; signing certificate |

**C-1 built** (2026-12-26, not accepted): change file 0021 (`app.branch`, `app.room`, `app.room_device`, row rules),
`DeviceRooms` and `RoomController` (`/api/v1/branches`, `/api/v1/rooms/{id}`, `/devices?roomId=`, the room on the device
page), console pages Rooms and room details. Checks without Docker: server 742 tests, 0 failed, 3 skipped (container);
console Vitest 99/99; Playwright 37/37 (5 new in `e2e/rooms.spec.ts`). Known LOW points: a parallel add of one device
to two rooms or a parallel create of one name gives the generic 409; a move counts in the target room's revision and
record only; revoked and retired devices stay counted in their room.

C-1 to C-4 need no open decision and can be built now. C-5 to C-7 wait for the decisions below.

## 4. Open points (not decided by §1.26)

| ID | Question | Recommendation |
|---|---|---|
| CT-1 | Agent routes after enrollment: heartbeat, rules (D-157) | Device key in TLS on every agent route, as ADR-009 |
| CT-2 | Windows versions (D-28) | Windows 10 22H2 and 11, 64-bit, like the market |
| CT-3 | Delivery time of a rule change | Heartbeat 30 s while rules are open in the console, else 60 s; goal ≤ 60 s |
| CT-4 | Enforcement in browsers | Chrome and Edge managed policies (`URLBlocklist`, `URLAllowlist`) under HKLM; other browsers blocked from starting while rules are active |
| CT-5 | Room code reusable for many computers (Guardo) against single-use tokens (D-155) | A room token usable up to N times within 24 hours, each use recorded |
| CT-6 | Android app, billing | Later; not part of C-1 to C-7 |
