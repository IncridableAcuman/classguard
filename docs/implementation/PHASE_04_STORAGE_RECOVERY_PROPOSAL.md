# ClassGuard — Used-up Storage Without a Signed-in Person (D-69)

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | `PROPOSED`. **The risk is not solved.** D-69 is `OPEN` and a **blocker before the pilot**. |
| Related | D-57, D-60/5, D-60/K-3, K-15, K-16, D-66; FR-AUD-004; ADR-015 |

This document contains requirements for written steps. The steps themselves need the method for operation (D-35) and are not written yet. Nothing was built or tested.

## 1. The risk

1. The storage for the audit log is nearly used up. Every sign-in gets 503, also for operators (D-66).
2. Owners who are still signed in can revoke devices. Every session ends after 30 minutes without activity and after 12 hours in any case.
3. After that, **nobody can revoke a stolen device** until storage is free. The device keeps its access.
4. An attacker who floods the sign-in can try to cause this state on purpose. Limits and reserve make it harder. They do not exclude it, because other data, the server log, or the log archive can fill the same disk.

## 2. Proposed requirements

| No. | Requirement | Reason |
|---|---|---|
| RB-1 | A person with access to the server can follow the steps without the console, without a ClassGuard account, and without a network service of ClassGuard. | No operator can sign in |
| RB-2 | **First step: agent access can be closed at once,** for all devices, without changing data. Devices keep their settings and appear offline. | A stolen device loses access before storage is free |
| RB-3 | A fixed amount of storage outside the database can be freed in one step (for example, a placeholder file). It is created again at the end. | A full database cannot always clean itself |
| RB-4 | Permitted ways to free storage, in this order: RB-3; old server logs; more disk space; retention run for data whose time has ended. **Never:** deleting audit records before their time, database log files, or the only backup. | Evidence and database stay intact |
| RB-5 | Before anything is freed, the last chain values are saved outside, and size and time are written down. | Later proof |
| RB-6 | Every step is written in a list outside the server, with person, time, and reason. When storage is free, one record about it enters the platform log. | The audit log cannot record this moment itself |
| RB-7 | After that, the chain check runs against all outside values. A gap stops the return and keeps the evidence. | Integrity |
| RB-8 | Sign-in opens first, agent access **last**. In between, owners are informed and revoke devices. | No time window for the stolen device |
| RB-9 | Before agent access opens, a list shows all revocations and all actions that were refused with 503 in this time. An owner confirms that each wanted revocation is effective. | A refused revocation could be believed to be done |
| RB-10 | If an operator lost password or second factor too, the steps still end with working sign-in for owners. The operator account is **not** changed; that is D-57. | S3 must not become a recovery |
| RB-11 | A second person who did not write the steps carries them out before the pilot; the needed time is measured. | AT-162, AT-172 |

## 3. Variants for revoking without sign-in

| Variant | Advantage | Disadvantage |
|---|---|---|
| **V1: only the written steps, with closed agent access (RB-2)** | No new function; no new power over customers | All devices are without connection until the end |
| V2: server command that revokes one device | Other devices stay connected | New power of the operator over customer devices; needs own database rights, notice to owners, and storage for its record |
| V3: separate disk or fixed size for the audit log | Other data cannot fill it | Does not help if the audit log itself is full; depends on D-35 |

**Recommendation:** V1 for the pilot, together with V3 if the method for operation permits it. V2 only if the measured time of V1 is too long.

## 4. Tests

| Test | Covers |
|---|---|
| AT-162 | RB-3 to RB-7, RB-11 |
| AT-172 (planned) | RB-1, RB-2, RB-8 to RB-11 |

## 5. Questions for the Product Owner before the pilot

1. V1, V2, or V3?
2. How long may all devices be without connection?
3. Who, besides the operator, has access to the server and to the steps?
4. How are owners informed when sign-in does not work?

These questions depend on D-35 and are not needed for M1.
