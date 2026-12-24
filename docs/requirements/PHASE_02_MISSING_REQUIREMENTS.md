# ClassGuard — Phase 02 Missing Requirements

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Status | `PROPOSED`; nothing here is approved, implemented, or entered in the requirements |

## 1. Result

**41 missing items:** 26 for the MVP, 14 before the pilot, 1 for Release 2.

- Nearly all items complete a function that already exists. They do not extend the product.
- **One item is a new must-have:** password reset (MR-01, FR-IAM-009). `MVP_DEFINITION.md` §12 therefore needs a Product Owner decision (D-21).
- MR-01 to MR-26 come from the requirements reviewer, MR-27 to MR-41 from the correction reviewer and the restore experiment.
- "Covered by" names a proposed correction or test. **Covered does not mean solved**; nothing was entered.

## 2. Functional requirements

| ID | Missing item | Reason | Priority | Scope | Requirements | Covered by |
|---|---|---|---|---|---|---|
| MR-01 | Recovery from a forgotten password | No path exists; normal event in any pilot | High | MVP | FR-IAM-006 | CR-04, CR-06 |
| MR-02 | Replace own second factor and renew recovery codes | New phone is a normal event; now needs another owner or operator | Medium | MVP | FR-IAM-002 | None |
| MR-03 | Definition of protection states per system | Basis for trustworthy visibility | High | MVP | FR-INV-002, FR-POL-001 | None |
| MR-04 | Effective-policy revision per device | Several policies per device cannot be tracked | High | MVP | FR-POL-003 | CR-17, CR-26 |
| MR-05 | Reissue first owner invitation; list open invitations | An organization can be unusable from the start | Medium | MVP | FR-ORG-001, FR-ORG-002 | None |
| MR-06 | Final behaviour of a revoked or expired agent | Settings and hourly contact remain without end | Medium | MVP | FR-DEV-004, FR-AGENT-005 | None |
| MR-07 | Update path for every agent with a valid credential | Old agents can be stranded | Medium | MVP | NFR-MAINT-004 | CR-31 |
| MR-26 | Unattended installation for many computers | Useful for larger fleets; 20 to 50 can be done by hand | Low | Release 2 | FR-AGENT-001 | None |
| MR-38 | Forgotten password of the Platform Operator | The server command covers only the second factor. | Medium | MVP | FR-IAM-008 | None |
| MR-39 | Expiry and time limit for each task type | No value exists, so FR-AGENT-006 cannot be tested. | Medium | MVP | FR-AGENT-006 | None |

## 3. Security controls

| ID | Missing item | Reason | Priority | Scope | Requirements | Covered by |
|---|---|---|---|---|---|---|
| MR-08 | Proof of private key at enrollment | Otherwise a public key can be registered by somebody who does not hold the key | Medium | MVP | FR-DEV-002 | None |
| MR-09 | No enrollment repetition after revocation | Closes a way around revocation | High | MVP | FR-DEV-002, FR-DEV-004 | None |
| MR-10 | Reader for platform-level security records | Attacks on the service itself are recorded but unseen | Medium | MVP | FR-AUD-003 | None |
| MR-32 | End of a stolen signing key and limit for version steps | AT-118 tests behavior that no requirement demands. The key format must be in the first agent. | High | Before pilot | NFR-SEC-004, FR-AGENT-008 | AT-118 |
| MR-33 | Update path of the launcher and check of a single package | Without a repository, the launcher cannot be updated, and the origin check needs an own method (AC-10.2). | Medium | MVP | FR-AGENT-001, FR-AGENT-009 | AT-119 |
| MR-34 | Unique sign-in name of the organization | Names may be duplicated today. | High | MVP | FR-ORG-001, FR-IAM-001 | CR-01 |
| MR-35 | Removal reported by a suspected copy | A copied credential could end the management of the real device. | Low | MVP | FR-AGENT-010, FR-DEV-003 | None |
| MR-36 | Repeated verification for group changes | A group change can change policy on many devices without verification. | Medium | MVP | FR-DEV-007, FR-IAM-005 | None |

## 4. Failure scenarios

| ID | Missing item | Reason | Priority | Scope | Requirements | Covered by |
|---|---|---|---|---|---|---|
| MR-11 | Trust data after restoring a backup | Revoked devices return and new ones are refused | High | MVP | NFR-REL-002 | CR-29 |
| MR-12 | Sleep, shutdown or lost Wi-Fi during update or policy confirmation | Daily case on laptops | High | MVP | FR-POL-005, FR-AGENT-008 | None |
| MR-13 | Very wrong device clock | Certificate check fails and device stays offline without explanation | Low | MVP | FR-AGENT-003 | None |
| MR-14 | Copied device renews the credential first | Original computer loses access; response undefined | Medium | MVP | FR-DEV-003, FR-AGENT-004 | CR-08 |
| MR-37 | Owner account taken over by an attacker | The attacker can stop every recovery, and the real owner has no way back. | Medium | Before pilot | FR-IAM-006 | None |

## 5. Recovery requirements

| ID | Missing item | Reason | Priority | Scope | Requirements | Covered by |
|---|---|---|---|---|---|---|
| MR-27 | Steps after every restore | The steps exist only in the architecture. Sessions, links, tokens, and recoveries must end; releases must stop. | High | Before pilot | NFR-REL-002 | CR-29 |
| MR-28 | Completeness of the log archive | A gap is not reported, and ended access returns (experiment). | High | Before pilot | NFR-REL-002 | CR-29 (extended) |
| MR-29 | Automatic check of each backup | No text demands it. The private key is offline, so the check must happen before encryption; a complete restore is done monthly. | High | Before pilot | NFR-REL-002, NFR-SEC-010 | AT-108 |
| MR-30 | Return after a failed upgrade loses nothing | NFR-DEPLOY-002 does not say this, but AT-104 expects it. | Medium | Before pilot | NFR-DEPLOY-002 | AT-104 |
| MR-31 | Restore to an earlier time | Later revocations must be applied again. | High | Before pilot | NFR-REL-002, FR-DEV-004 | CR-29 |

## 6. Operational requirements

| ID | Missing item | Reason | Priority | Scope | Requirements | Covered by |
|---|---|---|---|---|---|---|
| MR-21 | Notification of the operator about outage, failed backup and audit gap | One person cannot watch a page | High | Before pilot | FR-ADM-004, NFR-OBS-002 | None |
| MR-22 | Availability target and maintenance notice | Pilot expectations are undefined | Medium | Before pilot | NFR-OBS-002 | None |
| MR-23 | Written incident plan, including compromised signing key or agent | Agent has high rights on customer computers; replacing the update key has no procedure | High | Before pilot | NFR-SEC-004, FR-AGENT-008 | None |
| MR-24 | Manual procedure for organization closure, export and deletion | SRS §10 requires it, but it has no ID, owner or test | Medium | Before pilot | FR-ORG-005 | None |
| MR-25 | Notice for monitored device users | Legal and trust precondition; FR-AGENT-011 can be cut | High | Before pilot | FR-AGENT-011 | None |
| MR-40 | Alert for archive delay and disk space | If archiving fails, the disk can fill and the database stops. | High | Before pilot | FR-ADM-004, NFR-REL-002 | CR-29 |
| MR-41 | Retention of external audit values | Not defined; they must outlive the audit records. | Low | Before pilot | NFR-PRIV-002, FR-AUD-002 | None |

## 7. Acceptance tests

| ID | Missing item | Reason | Priority | Scope | Requirements | Covered by |
|---|---|---|---|---|---|---|
| MR-15 | Windows acceptance set after VS-1 | First pilot system has no milestone | High | MVP | NFR-DEPLOY-003, AT-096 | None |
| MR-16 | Release stop with stages of 1, 2 and 3 devices | Real pilot size | High | MVP | FR-AGENT-009, AT-049 | AT-120 |
| MR-17 | Original value restored after two versions and two policies | Finds overwritten originals | High | MVP | FR-POL-005, AT-063 | AT-111 |
| MR-18 | Session ends although the page refreshes itself | Finds endless sessions | Medium | MVP | FR-IAM-004, AT-007 | None |
| MR-19 | Second-factor guessing and address-based limits | Described but untested | Medium | MVP | FR-IAM-003, AT-006 | AT-113 |
| MR-20 | Re-enrollment while the earlier record is active | Usual case after reinstallation | Medium | MVP | FR-DEV-003, AT-026 | None |

## 8. Additional proposed tests

These tests supplement AT-101 to AT-122 from the correction proposal. Status: `PROPOSED`, `NOT_TESTED`.

| ID | Requirements | Stories | Action | Expected result | Missing item | Finding |
|---|---|---|---|---|---|---|
| AT-123 | NFR-DEPLOY-003, FR-AGENT-001 | US-013 | Run a named list on Windows 11: AT-024, AT-035 to AT-042, AT-050, AT-052 to AT-054, AT-066 to AT-068. | Each test has a Windows result. | MR-15 | PA-07 |
| AT-124 | FR-IAM-004, FR-ADM-001 | US-003 | Leave the device list open for 31 minutes without input. | The session has ended although the page refreshed itself. | MR-18 | PA-14 |
| AT-125 | FR-DEV-003 | US-014 | Reinstall a computer while its earlier record is active; enroll again; retire the earlier record. | The link is shown; after the action one active record remains. | MR-20 | PA-16 |
| AT-126 | FR-DEV-002, FR-DEV-004 | US-015 | Enroll, revoke, repeat the same request within 24 hours; enroll with a public key without its private key. | Both refused and recorded. | MR-08, MR-09 | PA-11 |
| AT-127 | FR-POL-005, FR-AGENT-008 | US-033, US-023 | Let a laptop sleep and turn off Wi-Fi during the confirmation of a firewall change and of an update. | No reversal while sleeping; one retry after the return; not counted as a faulty version. | MR-12 | PA-06 |
| AT-128 | NFR-REL-002 | US-038 | Restore with a missing, a damaged, and a missing last log file. | The service stays closed each time and names the position. | MR-28 | PA-51 |
| AT-129 | NFR-REL-002, FR-DEV-004 | US-015 | Revoke devices, then restore to a time before. | All later revocations are active before anyone is admitted. | MR-31 | PA-44 |
| AT-130 | FR-DEV-007, FR-IAM-005 | US-004 | Without recent verification, add a device to a group with a policy. | Refused with a request for verification. | MR-36 | PA-18 |
| AT-131 | NFR-REL-002, FR-ADM-004 | US-038 | Make the archive storage unreachable for 15 minutes. | Warning after 5 minutes; the service continues; nothing is missing after the return. | MR-40 | PA-45 |
| AT-132 | FR-ORG-001, FR-ORG-002 | US-007 | Let the first owner invitation expire; issue it again. | The old link is refused; exactly one is open. | MR-05 | PA-15 |
| AT-133 | FR-AGENT-006 | US-021 | Keep a device offline beyond the time limit of each task type. | Each type expires at its defined time. | MR-39 | PA-24 |
| AT-134 | FR-AUD-003, FR-AUD-001 | US-034 | Read platform records as operator, owner, and administrator. | Only the operator sees them, without customer device data. | MR-10 | PA-19 |
| AT-135 | FR-IAM-006 | US-005 | An attacker with an owner session objects to every recovery. | The emergency procedure returns access and is recorded. | MR-37 | PA-46 |
| AT-136 | FR-INV-002 | US-026 | Turn off one of three Windows firewall profiles; encrypt only one of two disks. | Never shown as "on"; the reason names the part. | MR-03 | PA-03 |
| AT-137 | FR-IAM-002 | US-001 | Replace a working second factor and renew the recovery codes. | The old factor and old codes are refused; recorded. | MR-02 | — |
| AT-138 | FR-AGENT-010, FR-DEV-003 | US-016 | Report a removal with a copied credential. | Refused for a suspected copy; an unrequested removal is shown clearly. | MR-35 | PA-49 |
| AT-139 | NFR-REL-002 | US-038 | Restore with a stored position that is too old, too new, or from another database. | The service stays closed each time and names the reason. | MR-28 | PA-51 |
| AT-140 | NFR-REL-002, FR-DEV-004, FR-IAM-004 | US-015 | Restore to an earlier time; then use an old session, a used token, an old link, a replaced device key, and the key of a device that was revoked later. | All are refused. | MR-27 | PA-44 |

## 9. Order

1. **Before the first slice (Ubuntu):** MR-08, MR-09, MR-13, MR-34, and the sign-in limits (AT-113).
2. **Before the function is built:** MR-02 to MR-07, MR-10, MR-12, MR-14 to MR-20, MR-33, MR-35, MR-36, MR-38, MR-39.
3. **Before the pilot:** all items with this scope, and MR-01 and MR-11.
4. **Release 2:** MR-26.
