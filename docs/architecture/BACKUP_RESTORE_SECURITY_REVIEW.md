# ClassGuard — Backup and Restore Security Review

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | Method (D-06) and target (D-22): `APPROVED` on 2026-12-24, after this review. D-31 and the detailed procedure: `PROPOSED`. Not implemented. The text below is unchanged. |
| Readiness | **NOT READY for a pilot.** Not needed for the first milestone on the developer's computer. |

## 1. Result

- PostgreSQL does **not** protect against a wrong restore by itself. With a gap in the archive, or a target that is too old, it opens normally and revoked access is valid again.
- A mandatory target from outside storage closes the gap. It works only if the target is also proven to be the newest one.
- Zero loss of data is **not** claimed. Changes that were not archived before the failure are lost.

## 2. Tested cases

Tested with PostgreSQL 18.1 in temporary databases without real data; all were deleted. Commands and data were artificial: devices, sessions, and tokens were simple tables. **No ClassGuard program was tested.**

| No. | Case | Without mandatory target | With mandatory target |
|---|---|---|---|
| 1 | Complete archive | Everything archived is there | Everything up to the target is there |
| 2 | File missing in the middle | **Opens**; later revocations gone | Refuses |
| 3 | File damaged | **Opens**; later revocations gone | Refuses |
| 4 | Last file missing | **Opens**; last revocations gone | Refuses |
| 5 | Last file damaged | Not tested | Refuses |
| 6 | Target too new (not yet archived) | — | Refuses, although the archive is in order |
| 7 | Target far beyond this archive, as from another database | — | Refuses |
| 8 | **Target too old** | — | **Opens; the database gives no warning** |
| 9 | Revocation directly before the failure | Lost | Lost; the target cannot name it |
| 10 | Revocation with a synchronous outside copy | Stayed | Not tested |

**State after case 8**

| Item | After the restore alone | After the closing step (§3, step 6) |
|---|---|---|
| Ended session | Usable again | Refused |
| Used one-time token | Usable again | Refused |
| Revoked device | **Can sign in again** | **Can still sign in** |
| Replaced device key | **Valid again** | **Still valid** |

Therefore, ending sessions and tokens is not enough. Devices need their own reconciliation. In a separate experiment, revocations read from the complete archive were applied again successfully. The same step was not tested for replaced keys.

## 3. Needed protections

| Part | Rule |
|---|---|
| **Trusted recovery point outside the server** | Written only after a file is confirmed in outside storage. Contains: identity of the database, timeline, position, file name, checksums of all files since the base backup, time, restore generation, and the last value of the audit chain. The server may add entries but not change or delete them. |
| **Completeness** | `pg_verifybackup` for the base backup; `pg_waldump` from its start to the position; comparison of the checksums. In the experiment, `pg_waldump` found missing and damaged files. |
| **Newest point** | The position must belong to the last file in the archive. If later files exist, the service stays closed until the reason is known. This closes case 8. |
| **Restore generation** | A number stored in the database and outside. Sessions, tokens, and links carry it; a smaller number is refused. In the experiment, a comparison found the old session. |
| **Sessions and tokens** | All sessions, invitations, enrollment tokens, recovery links, and reset links end. |
| **Devices** | The generation does not help, because a device proves itself with its key. Later revocations, suspensions, and replaced keys must be applied from the newest archived state. |
| **Only one server** | The old server loses its address and its access to storage before the new one starts. |

**Order of a restore:** `docs/requirements/PHASE_02_FINAL_REVIEW_REPORT.md` §5.3.

## 4. When the service must stay closed

| Condition | Reaction |
|---|---|
| No trusted recovery point can be read | Closed |
| Missing or damaged file, wrong checksum | Closed |
| Position is not the newest, or belongs to another database | Closed |
| Database refuses the target | Closed |
| Audit chain does not match the outside value | Closed |
| Newest state cannot be read, but an earlier time is wanted | All device credentials end; all devices enroll again (D-31) |

Closed means: users and devices get 503. There is no command "open anyway."

## 5. Acceptance tests

| Test | Covers | State |
|---|---|---|
| AT-088, AT-102 | Complete restore on a new server | NOT_TESTED |
| AT-103, AT-140 | Sessions, tokens, links, device keys after a restore | NOT_TESTED |
| AT-104 | Return after a failed upgrade | NOT_TESTED |
| AT-108 | Automatic check of each backup | NOT_TESTED |
| AT-128 | Missing, damaged, and missing last file | NOT_TESTED |
| AT-129 | Later revocations after an earlier recovery point | NOT_TESTED |
| AT-131 | Archive storage unreachable | NOT_TESTED |
| AT-139 | Wrong recovery point | NOT_TESTED |

All tests are proposals; no product exists. The experiments show how the database behaves, not that ClassGuard is safe.

## 6. Limits

- An attacker who controls the server can write false data and a matching recovery point. Older points stay, but the time of the attack must be known.
- Encryption before transfer, real outside storage, large databases, and the 4-hour limit were not tested.
- Case 7 used an impossible position; a real second database was not used.
- The behavior was tested with version 18.1 only; the test must be repeated with the version that is used.
