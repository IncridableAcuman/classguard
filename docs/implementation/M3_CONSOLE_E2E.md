# M3 console: end-to-end verification

Date: 2026-12-25. Commit of the console: see `AUTONOMOUS_PROGRESS.md`.

## 1. Setup used (no Docker, no VM)

| Part | How |
|---|---|
| Database | Native PostgreSQL 18.1 scratch cluster on 127.0.0.1:55432, TLS with a test authority made for the run; `roles.sql`, change files 0001 to 0014, `test-mark.sql` (test database) |
| Server | Insecure-test build (`installInsecureTest`): password-only sign-in and no "V" check, by design only on a test-marked database (SECURITY_ARCHITECTURE §2.2). Started with `--classguard.console.directory=<console/dist>` |
| Browser | Headless Chromium through Playwright 1.66.1 (`console/e2e/console.spec.ts`) |
| Accounts | One Platform Operator inserted into the scratch test database with an Argon2id hash (no operator setup command exists, B-7). Everything else through the real API: the operator created the organization `e2e-school` (`POST /api/v1/organizations`), the owner accepted the invitation, the owner invited an IT Administrator and a Read-only Operator, both accepted. Passwords random, files mode 600 outside the repository |
| Devices | **None.** Devices are created only by enrollment, which waits for D-110; the application account has no INSERT right on `app.device`. No device was inserted |

## 2. Results (6 of 6 browser tests PASS, plus API checks)

| # | Workflow | Result | Evidence |
|---|---|---|---|
| 1 | Sign in | PASS | Browser test: IT Administrator, Read-only Operator, Owner; wrong password gives the neutral refusal |
| 2 | Open Device Management | PASS | `/devices` after sign-in; the console page and assets served by the server with CSP, HSTS, `X-Frame-Options: DENY` |
| 3 | Load device list | PASS (empty) | Real empty state "No devices yet" with the D-110 note; no enrollment button |
| 4 | Apply filters | PASS | `state=active` and search sent to the server; filtered empty state; "Clear filters" |
| 5 | Change sorting | PASS | `sort=lastSeen` sent to the server |
| 6 | Pagination | BLOCKED (D-110) | No second page can exist without devices; "Next" is disabled. Cursor paging verified in unit tests |
| 7 | Open device details | PARTIAL | Unknown device: the server's 404, page "Device not found". A real device: BLOCKED (D-110) |
| 8 | Device history | BLOCKED (D-110) | Needs a device; unit tests cover it |
| 9 | View ownership | BLOCKED (D-110) | Needs a device |
| 10 | Ownership change | BLOCKED (D-110) | Needs a device. Unit tests: confirmation, revision, 409 |
| 11 | Revoke confirmation | BLOCKED (D-110) | Needs a device. API: revoke of an unknown device gives 404 `not_found`; for a Read-only Operator 403 `permission_missing` |
| 12 | Revoke 403 verification_required | BLOCKED (B-8) | The normal build cannot complete a sign-in (B-8), and the insecure build has no "V" check by design. Unit tests cover the console's answer to 403 `verification_required` |
| 13 | Retire confirmation | BLOCKED (D-110) | API: empty reason gives 422 `invalid_value` with `field: reason` |
| 14 | Retire 403 verification_required | BLOCKED (B-8) | As 12 |
| 15 | Open static groups | PASS | |
| 16 | Create a group | PASS | 201, shown with 0 devices; a duplicate name in other capitals gives 409 `already_exists` |
| 17 | Rename a group | PASS | With the revision |
| 18 | Add/remove membership | BLOCKED (D-110) | "Add devices" shows that no pending or active device exists |
| 19 | Delete a group | PASS | Returns to the list; the group is gone |
| 20 | Sign out | PASS | 204; then `GET /api/v1/me` gives 401 and protected pages lead to sign-in |
| + | Permission-aware UI | PASS | Read-only Operator sees no create form; a forged `POST /api/v1/groups` gives 403 `permission_missing` |
| + | Audit | PASS | `group.created` recorded with the owner as actor |
| + | Forged request | PASS | `POST /api/v1/groups` without `Origin` gives 403 `origin_refused` |

The server log of the run has no `ERROR` line and no 5xx answer.

## 3. How to repeat

1. Scratch PostgreSQL with TLS, apply `database/setup/roles.sql`, the change files and `database/setup/test-mark.sql`;
   set the password of `classguard_app`.
2. `(cd server && ./gradlew installInsecureTest)`; `(cd console && npm ci && npm run build)`.
3. Start `uz.classguard.insecure.InsecureTestApplication` from `server/build/insecure-test-dist` with the usual
   settings and `--classguard.console.directory`.
4. Create the accounts through the API as in §1 (an operator account is needed first; B-7).
5. `CLASSGUARD_E2E_ACCOUNTS=<dir> npm run e2e` in `console/`.
