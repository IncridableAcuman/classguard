# Policy management: end-to-end record (2026-12-25)

Real browser (Playwright, Chromium headless shell 1259) against the insecure-test server build over HTTPS, serving
the built console, on a test-marked scratch PostgreSQL 18.1 with every change file up to 0015. Accounts came through
the real API (one operator account inserted by SQL, B-7; organizations, owners and invitations through the API). No
device, enrollment token or device credential was created (D-110). The insecure-test build has no "V" check by
design, so publishing and assigning pass it; the 403 `verification_required` answer is covered by unit tests (B-8).

| # | Workflow | Result |
|---|---|---|
| 1 | Open Policy Management from the navigation; list with published version and groups | PASS |
| 2 | Create a draft; a name used in other capitals is refused (409) | PASS |
| 3 | Edit the draft; 61 minutes is refused before sending | PASS |
| 4 | Publish version 1 and 2; publishing an unchanged draft is not offered | PASS |
| 5 | Version history newest first, author and what changed | PASS |
| 6 | Restore version 1 as version 3 ("Restored from version 1") | PASS |
| 7 | Assign to a static group: preview (0 devices, none enrolled) then confirmation | PASS |
| 8 | Status keeps created/published/assigned apart; delivered and applied "not available" | PASS |
| 9 | Archive refused while assigned (console and server 409 `still_assigned`) | PASS |
| 10 | Group delete names the policy, needs confirmation, removes the assignment | PASS |
| 11 | Archive; policy leaves the list; its page stays readable and read-only | PASS |
| 12 | Server: unknown settings (`usbStorage`, `shell`), 0 minutes, firewall off → 422 with field | PASS |
| 13 | Server: second editor with an old revision → 409 `old_revision` | PASS |
| 14 | Server: assignment without a published version → 409; `/results` is not a route | PASS |
| 15 | Read-only Operator: reads, no change controls; create, publish, preview, archive → 403 | PASS |
| 16 | Other organization: policy not listed, page "not found", PATCH and DELETE 404, our group 404 in their assignment | PASS |
| 17 | Owner: audit records for created, changed, published, restored, assignment changed, archived, actor named | PASS |

Run: `CLASSGUARD_E2E_ACCOUNTS=<secrets dir> npx playwright test` in `console/`: 12 tests PASS (6 earlier, 6 policy).
