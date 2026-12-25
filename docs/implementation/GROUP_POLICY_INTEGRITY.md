# Groups and policy assignments: integrity record (2026-12-25)

## 1. Finding that decided the work

SRS §6.3 already fixes the group side of the relationship:
- `GET /api/v1/groups` returns `policies`.
- `DELETE /api/v1/groups/{id}` needs `confirm` if a policy is assigned, and answers "409 confirmation missing".
- `POST /api/v1/groups/{id}/members` returns `affectedPolicies`.

FR-DEV-007 also requires this: "Group with an assigned policy: deletion needs confirmation and removes the assignment"; AC-09.2 "the console shows the affected policies". The group code still said "policies do not exist before the policy module, so no confirmation can be missing yet". That gap against an approved requirement was fixed in `a95a38b` and `b547d55`.

The module link uses the approved pattern of BACKEND_ARCHITECTURE §2: device defines `device.api.GroupPolicies`, and policy implements it. No new arrow was added, so there is no cycle. D-151 is **not** approved. Its row in the register now lists only the points the SRS leaves open (§3).

## 2. Lifecycle audit

| # | Operation | Transaction and locks | Isolation | Audit | Finding |
|---|---|---|---|---|---|
| 1 | Create group | one transaction; unique name index | row rules | `group.created` | OK |
| 2 | Rename group | group FOR UPDATE, revision | row rules | `group.changed` | OK; answer now names policies |
| 3–4 | Add or remove members | group FOR UPDATE, devices FOR SHARE | foreign device 404 | `group.changed` | Was: `affectedPolicies` always empty. **Fixed.** No revision on members (PA-36). Not run with real devices: BLOCKED by D-110 |
| 5–6 | Create or edit policy | policy FOR UPDATE, revision | row rules | `policy.draft_created`, `policy.draft_changed` | OK |
| 7 | Publish or restore | policy FOR UPDATE, revision; versions INSERT only | row rules | `policy.version_published` or `_restored` | OK |
| 8 | Preview assignment | read only, no lock | foreign group 404 | none (no change) | The count can change before the confirmation; accepted for a preview |
| 9–10 | Assign or remove | policy FOR UPDATE, groups FOR SHARE, replace the set | foreign group 404; FK to the group of the same organization | `policy.assignment_changed` | No revision (PA-36): two administrators can overwrite each other. A client guard was added; the server gap remains (§4) |
| 11 | Archive policy | policy FOR UPDATE; needs no assignment | row rules | `policy.archived` | OK: assignment takes the same lock, so both run one after the other |
| 12 | Delete group | group FOR UPDATE, then its policies | row rules; another organization's DELETE gives 404 | `group.deleted` + one `policy.assignment_changed` per policy, same request and transaction | Was: no confirmation, and the assignments disappeared by FK cascade without a policy record. **Fixed** |

Races checked on PostgreSQL 18.1 with two real sessions:
- **Delete first:** the assignment waits for the group, then finds no row, so the answer is 404.
- **Assignment first:** the delete waits, then sees the new policy, so the answer is 409 `confirm`.

The delete does not lock policy rows, so the two operations cannot deadlock. The database cascade remains only as a safety net.

## 3. D-151: decision-ready recommendation (status stays `PROPOSED`)

| Question | Recommendation, and what is built |
|---|---|
| 1. Device depends on Policy? | No. That would be an unapproved arrow and a cycle (policy → device exists) |
| 2. Policy exposes a contract? | The lower module defines it (device `GroupPolicies`) and policy implements it. **Built**, following the existing rule |
| 3. Group API returns policies? | Yes: the SRS already requires it (names, `string[]`). **Built.** Only policies that are not archived can be assigned, so the names are unique |
| 4. 409 when assignments exist? | Yes, without `confirm` (SRS). **Built** as `state_conflict` with field `confirm`, because the error list has no own code. **PO to confirm the code** |
| 5. Confirm deletes and ends assignments? | Yes (FR-DEV-007). **Built** |
| 6. Audit representation | `group.deleted` (`policy_assignments_ended` = count) plus one `policy.assignment_changed` per policy (`reason=group_deleted`, group name), same request. **PO to confirm** |
| 7. Concurrent delete and assignment | Group FOR UPDATE against FOR SHARE (§2). **Built and checked** |
| 8. Database cascade acceptable? | Acceptable as a safety net only; the application ends the assignments explicitly so that they are recorded. **PO to confirm** that the cascade stays |

## 4. PA-36: assignment revision (Open in SRS §11.3)

- **Requirement.** "Add `revision` to assignments and group members", status Open. No route in §6.3 carries such a revision.
- **Current behavior.** `PUT /policies/{id}/assignments` replaces the whole set under the policy row lock. The lock serializes two writers, but the second still overwrites the first unseen: a lost update. Member changes are additive and subtractive by ID, so they cannot overwrite each other in the same way.
- **Client guard (built).** The dialog re-reads the policy before saving and stops if its groups changed. This narrows the window but does not close it.

| Option | Description |
|---|---|
| A (recommended) | Optional `revision` (the policy revision) in the PUT body. A wrong value gives 409 `old_revision`; no value keeps today's behavior during the change. It reuses the existing policy revision, so no migration is needed |
| B | `If-Match` header with an ETag. A new convention for this API, which uses body revisions everywhere |
| C | Additive changes (`add`, `remove`) instead of a replacement. Avoids conflicts, but changes the SRS contract |

PA-36 does not block other work.

## 5. Other open decisions (unchanged, not approved)

| ID | What exists | What is missing | Blocks |
|---|---|---|---|
| D-152 | Rule in FR-POL-002/2: the stricter value applies, and the source is named | Where and through which route; needs devices and the agent | Effective settings display; no device exists (D-110) |
| D-153 | The console shows created, published and assigned; delivered and applied as "not available" | The SRS defines no "eligible for delivery" state | Only that label; nothing else |
| D-154 | §6.3 lists only `cursor` for the policy list | Search and filter are not specified | Only search and filter |

## 6. Verification

- **Backend:** 408 non-Docker tests pass.
- **Frontend:** 71 unit tests pass.
- **Playwright:** 16 tests pass, 4 of them new: group and policy linked both ways, 409 without confirm and then the confirmed delete, audit, the reader's 403, and another organization's 404 on delete, rename, assignment and the group page.
- **Audit SQL:** the group delete and the ended assignment carry the same request ID and the expected details.
- **DEFERRED:** Docker tests and the VM.
- **BLOCKED by D-110:** membership with real devices, and `affectedPolicies` on a real member change.
