# ClassGuard — Phase 04 Decision Update Report

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Basis | `PHASE_04_FINAL_READINESS_AUDIT.md` §10.1 and §10.2 |
| Overall status | **BLOCKED** |
| Newer document | `PHASE_04_FINAL_READINESS_AUDIT_V2.md`. This report shows the state before the approval of D-36 to D-49. |
| Phase 04 | Not started. D-10 is not approved. |

## 1. Summary

- Five initial decisions of the Product Owner are recorded as D-36 to D-40.
- Of the 15 questions, **2 are decided, 3 are partly decided, 1 is under review, and 9 are open.**
- PA-11, PA-14, PA-15, and PA-31 are `REVIEW REQUIRED`. Their texts were not changed.
- **Requirements, tests, and architecture were not changed.** This report contains the prepared texts. They are entered together after the remaining answers.
- One effect of the decisions needs attention: AT-013 in the foundation brings two open points forward (§2.1).

## 2. Initial decisions

| ID | Decision of the Product Owner | Prepared text |
|---|---|---|
| D-36 | Same neutral 401; internal limits stay | "Every sign-in that is refused because of its credentials, the state of the account, or a reached limit gets 401 with the same body. Malformed requests, a refused origin, and overload are separate cases. The answer does not name a waiting time. The limits of FR-IAM-003 work unchanged on the server, and the start of a waiting time is recorded." |
| D-37 | `a` to `z`, `0` to `9`, `-`; 3 to 40; never changed | "The sign-in name has 3 to 40 characters from `a` to `z`, `0` to `9`, and `-`. It is unique on the platform and can never be changed." |
| D-38 | Only an account of the server command; one use; limited time | "The setup token completes only the account that the server command created. It never creates an account. It is valid for one use and 1 hour." |
| D-39 | AT-012 and AT-013 are foundation tests | Test plan: both are marked for M1 |
| D-40 | Needed parts of AT-011 and AT-016 belong to the slice | See §2.2 |

The time of 1 hour in D-38 comes from FR-IAM-008, which already contains it.

### 2.1 Effect of AT-013 in the foundation

AT-013 creates organizations and checks that each has exactly one open owner invitation. The foundation has no operator route and no console. Therefore:

- `PROPOSED`: in M1, the test calls the function inside the server with the real database and checks that an equal sign-in name is refused. The answer 409 is checked in M2 through the route.
- The data model of M1 also needs the **invitation**, stored only with the hash of its link. AT-019, AT-020 (database part), and AT-107 then include it.
- The test data need an operator account and a contact for recovery (FR-ORG-001).
- To change later: readiness plan §1 and §6, the list of 35 tests and the marks in `ACCEPTANCE_TESTS.md`, and US-006. This extends D-33.
- The way to create an organization in the database (RA-13) and **question 12** must be solved before M1, not only before the slice.
- The part of question 8 about FR-ORG-001/4 is needed for this test.

### 2.2 Proposed parts of AT-011 and AT-016

The decision says "the needed parts." This is the proposed meaning (`PROPOSED`):

| Test | In the slice | Later |
|---|---|---|
| AT-011 | All existing routes with Platform Operator, Owner, and without a session; the operator cannot read device or user data | IT Administrator and Read-only Operator; routes that are built later |
| AT-016 | Link used twice; link after 72 hours; short password; common password | Link after cancellation, because the slice has no function to cancel an invitation |

## 3. The 15 questions

"Blocks" names the step that cannot begin without the answer **and** the entered text.

### 3.1 Before the foundation (M1)

#### Question 1: Answer at a reached sign-in limit — `INITIAL DECISION` (D-36)

| Field | Content |
|---|---|
| Decision text | See §2 |
| Requirements | FR-IAM-001/2, FR-IAM-003; NFR-SEC-005 (429 no longer applies to sign-in) |
| API | `POST /api/v1/session` and `/api/v1/operator-session`: only 401 for the named cases. SRS §6.1: exception for 429. **Open:** does the same hold for `POST /api/v1/session/factor`? Proposed: yes; latest point: before the second factor. |
| Data model | None; the counts stay |
| Tests and traceability | AT-002, AT-006, AT-113: expected result 401 with the same body. AT-083: sign-in is excluded from "429." No link changes. |
| ADR | ADR-014: limits stay, only the answer is fixed |
| Blocker | **M1 part 8,** until the text is entered |

#### Question 2: Retention of failed sign-ins — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: "Failed sign-ins are kept for 24 hours for counting: protected hash of the account, network address, time." |
| Requirements | FR-IAM-003, FR-ORG-005, NFR-PRIV-001 |
| API | None |
| Data model | New entity for sign-in failures in SRS §7.1, with purpose and retention |
| Tests and traceability | AT-021 and AT-094 also cover this entity |
| ADR | ADR-013: needs deletion for platform data (RA-28) |
| Blocker | **M1 part 7** |

#### Question 3: End of a known browser — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: "A known browser ends after 90 days or when the password changes. It stays after sign-out and gives no access." The 90 days are already in FR-IAM-003. |
| Requirements | FR-IAM-003/4, FR-IAM-004/3 |
| API | A separate cookie at the end of a complete sign-in |
| Data model | KnownBrowser exists; operators need the same record |
| Tests and traceability | AT-113: sign out, then sign in during a limit. AT-008, extended: after a password change, the browser is no longer known; only when password change is built. |
| ADR | ADR-010: second cookie |
| Blocker | **M1 part 8** |

#### Question 4: Form of the sign-in name — `PARTLY DECIDED` (D-37)

| Field | Content |
|---|---|
| Decision text | See §2. **Open:** (a) capital letters in e-mail addresses; proposed: no difference. (b) Capital letters typed in the sign-in name at sign-in; proposed: treated as small letters. (c) `-` at the beginning or end; proposed: not permitted. |
| Requirements | FR-ORG-001 (now: "cannot be changed in the MVP"; new: never), FR-ORG-001/4, FR-ORG-002/4, FR-IAM-001 |
| API | `POST /api/v1/organizations`: 422 for a wrong form. No route changes the name; none exists today. `PROPOSED`: a wrong form at sign-in gets the neutral 401. |
| Data model | Rule for characters and length; uniqueness; no change after creation |
| Tests and traceability | AT-013: add wrong characters, 2 and 41 characters, and an attempt to change the name. AT-114: address with capital letters, after the open answer. |
| ADR | None |
| Blocker | **M1 part 7;** the open part also |

#### Question 5: Test build and TLS in the foundation — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: "A separate test build without the second factor is used from M1. The normal program contains no such code. TLS with a local test authority belongs to M1." |
| Requirements | FR-IAM-002, FR-IAM-005, NFR-SEC-001; D-33 (content of M1) |
| API | `nextStep` = `none` and routes without "V" exist only in the test build |
| Data model | None |
| Tests and traceability | AT-004 (normal build), AT-007, AT-080 (now in M1) |
| ADR | ADR-009, ADR-010, ADR-011: no change of direction |
| Blocker | **M1 parts 1 and 8** |

#### Question 6: AT-012 and AT-011 — `INITIAL DECISION` (D-39, D-40)

| Field | Content |
|---|---|
| Decision text | AT-012 completely in M1; AT-011 in part in the slice (§2.2) |
| Requirements | FR-IAM-007/1 to /3 |
| API | Every route needs a declared permission or an explicit "none" |
| Data model | None |
| Tests and traceability | Marks for AT-011 and AT-012; US-006 "part"; FR-IAM-007 in the plan of the slice |
| ADR | None |
| Blocker | **M1 part 8** (AT-012), slice (AT-011), until the text is entered |

#### Question 7: Start of CI on GitHub — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: "Until M2, one local command runs all tests and scans. CI on GitHub starts with M2, after separate permission to push." |
| Requirements | NFR-MAINT-001, NFR-SEC-003, NFR-SEC-008 |
| API | None |
| Data model | None |
| Tests and traceability | AT-086 runs locally in M1 and completely from M2; AT-081 secret scan |
| ADR | ADR-026: name the start |
| Blocker | **M1 part 9** (how AT-086 is accepted) |

#### Question 8: Confirmation of new criteria — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: confirm FR-IAM-003/4 and /5, FR-ORG-001/4, and FR-ORG-002/4 in their present text |
| Requirements | The four criteria. They were derived from D-05 and D-23. |
| API | None |
| Data model | Address unique within an organization; sign-in name unique on the platform |
| Tests and traceability | AT-013, AT-113, AT-114. If a criterion is rejected, its test link must be removed. |
| ADR | ADR-014 |
| Blocker | **M1 parts 7 and 8** |

#### Question 12: Log for the creation of an organization — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: "The creation of an organization is recorded in its own log and in the platform log." |
| Requirements | FR-AUD-001/1, FR-AUD-003/3, FR-ORG-001 |
| API | None |
| Data model | Creation writes organization, invitation, state of the audit chain, and records in one transaction (RA-13) |
| Tests and traceability | AT-013, AT-070: number of records in each log |
| ADR | ADR-005, ADR-015: the only ways to open an organization context |
| Blocker | **M1 part 7.** Moved forward by D-39. |

### 3.2 Before the first slice (VS-1)

#### Question 9: Route for the operator setup — `PARTLY DECIDED` (D-38)

| Field | Content |
|---|---|
| Decision text | See §2. **Open:** how long a used or expired link is kept. Proposed: 30 days, as for invitations. |
| Requirements | FR-IAM-008, main flow 1 to 3 (the command also creates the account), criteria 2 and 3 |
| API | New route for this step, proposed as `POST /api/v1/operator-setup/complete` with `token` and `password`. `PROPOSED`: used, expired, and unknown tokens get the same refusal. |
| Data model | Operator account with the state "not completed." The setup link is new in SRS §7.1; `DATABASE_ARCHITECTURE.md` §2 already names it. Own database account for the command. |
| Tests and traceability | AT-100: complete the account; use the token twice and after 1 hour; try to create a second account. New route in AT-011. |
| ADR | ADR-005: account and rights of the command |
| Blocker | **Slice, step 1** |

#### Question 10: Texts for PA-11, PA-14, PA-15, and PA-31 — `REVIEW REQUIRED`

| Field | Content |
|---|---|
| Decision text | Unchanged in `docs/product/PHASE_04_PREPARATION_REPORT.md` §6.2. **Not approved.** |
| Requirements | PA-11: FR-DEV-002, FR-DEV-004. PA-14: FR-IAM-004, FR-ADM-001. PA-15: FR-ORG-001, FR-ORG-002. PA-31: FR-AUD-001. |
| API | PA-11: refusal at enrollment. PA-14: mark for automatic requests (RA-19). PA-15: route to issue the invitation again and list of open invitations (RA-20). PA-31: none; RA-18 adds fields to the audit list. |
| Data model | PA-15: only one open owner invitation. PA-31: more event types. |
| Tests and traceability | AT-126, AT-124, AT-132 stay `PROPOSED`; AT-070 is extended after approval |
| ADR | PA-11: ADR-008. PA-14: ADR-010. PA-31: ADR-015. |
| Blocker | **Slice:** PA-15 step 1, PA-11 steps 4 and 8, PA-14 step 6, PA-31 step 9 |

RA-18, RA-19, and RA-20 are additions of the audit. They need an own answer and are not part of the four texts.

#### Question 11: What an invitation shows — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: "The holder of a valid invitation sees organization, sign-in name, address, and end of the link. Accepting opens no session; an open session in this browser ends first." |
| Requirements | FR-ORG-002/1 and main flow 3, FR-IAM-001 |
| API | New route that reads an invitation with its token; neutral refusal for a bad token. `POST /api/v1/invitations/accept` no longer returns `nextStep`. |
| Data model | None |
| Tests and traceability | AT-015, AT-016, AT-114: accept, then sign in with the shown name; AT-011: new route |
| ADR | None |
| Blocker | **Slice, step 2** |

#### Question 13: Log for foreign access — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: "Attempts to use an identifier of another organization are recorded only in the platform log. A failed record causes a warning." |
| Requirements | FR-ORG-004/2 and /3, FR-AUD-001 |
| API | None; the answer stays 404 |
| Data model | Record in the platform audit chain |
| Tests and traceability | AT-020: record exists in the platform log and in neither organization's log. Readers of this log: PA-19, before the pilot. |
| ADR | ADR-015 |
| Blocker | **Slice.** In M1 only the database part of AT-020 runs. |

#### Question 14: Additional tests and FR-ADM-002 — `PARTLY DECIDED` (D-39, D-40)

| Field | Content |
|---|---|
| Decision text | AT-013 in M1; AT-016 in part in the slice (§2.2). **Open:** "FR-ADM-002 belongs to the slice, with facts and history only." |
| Requirements | FR-ORG-001/1 and /4, FR-ORG-002/2 and /3; open: FR-ADM-002/1, FR-MON-002/3 |
| API | Open part: `GET /api/v1/devices/{id}/events` in the slice |
| Data model | Open part: DeviceEvent in the slice |
| Tests and traceability | Marks for AT-013 and AT-016. Open part: AT-077 is the only test and has no mark. Proposed: AT-077 in part, with enrollment, state, connection, and inventory events, Owner only. |
| ADR | None |
| Blocker | AT-013: **M1.** AT-016: **slice, step 2.** Open part: **slice, steps 5 and 9.** |

#### Question 15: Forgotten password of an operator — `OPEN`

| Field | Content |
|---|---|
| Decision text | Proposed: "The recovery option of the server command also replaces a forgotten password." This is the change that PA-50 already names. |
| Requirements | FR-IAM-008 |
| API | Would extend the route of question 9 to an existing operator. **D-38 does not contain this.** All sessions of the operator end (FR-IAM-004/3). |
| Data model | Setup link for an existing operator |
| Tests and traceability | AT-100, extended |
| ADR | None |
| Blocker | **No.** Recommended for the slice; the present deadline is "Before the second factor." |

## 4. Corrections that need no decision

They make existing rules exact or remove a contradiction. **They are prepared, not entered.** Details: audit report §4.

| ID | Document | Correction | Needed for |
|---|---|---|---|
| RA-04 | `DATABASE_ARCHITECTURE.md` §3 | Table of rights for each table and account | M1 |
| RA-05, part | `SECURITY_ARCHITECTURE.md` §2 and §8 | Names of cookies, exact origin check, list of security headers | M1 |
| RA-08, part | SRS §6.1 | Codes for the errors that already exist | M1 |
| RA-12, part | Readiness plan §1 and §5 | Place and order of the existing tests | M1 |
| RA-26 | `DATABASE_ARCHITECTURE.md` §3 | Own schema for the lookups | M1 |
| RA-11 | SRS §6.2 | Organization and role values in `GET /api/v1/me` | Slice |
| RA-13, part | `DATABASE_ARCHITECTURE.md` §3, `BACKEND_ARCHITECTURE.md` §3 | List of the ways to open an organization context | M1 |
| RA-14 | `SECURITY_ARCHITECTURE.md` §2 | Secret in a link only after `#` | Slice |
| RA-17 | `COMMUNICATION_ARCHITECTURE.md` §3, SRS §6.5 | Rule for unknown device keys; same answer in both texts | Slice |
| RA-21, part | SRS §6.3 | Missing fields and fixed values of the connection state | Slice |
| RA-22 | SRS §6.3 | Agent address in the answer for a new token. It is newly shown to the user, but FR-AGENT-001 already demands its entry. | Slice |
| RA-23 | New frontend architecture document | Screens, folders, tests. A new library needs a written reason. Only after the answers to questions 9, 10, 11, and 14. | M2 |
| RA-24, part | `SECURITY_ARCHITECTURE.md` §2 | Place of the list of common passwords | Slice |
| RA-03, part | Readiness plan §1, SRS §7.1 | Name the missing data of M1: operator account, known browser, platform audit chain, structure version. The invitation follows from D-39. | M1 |
| RA-28, RA-29, RA-30, RA-31 | Architecture documents | As in the audit report §4.4 and §4.5. The deletion of failed sign-ins (part of RA-28) is needed together with question 2. | Later |

**Points taken out of this list,** because they would create a new rule. They go to the Product Owner:

| Point | Question | Latest point |
|---|---|---|
| RA-08, part | Does a suspension end all open sessions, or are they only refused until the organization is active again? The audit report wrongly listed this as "no decision needed." | Before suspension is built |
| RA-18, part | May repeated refusals of one revoked device be combined in one record? FR-AUD-001/1 demands one record for each action. | With PA-31 |
| RA-24, part | What does a sign-in answer when the server is overloaded? Proposed: 503, equal for known and unknown accounts. The audit report wrongly listed this as "no decision needed." | Before M1 part 8 |
| RA-27 | Which code types are permitted at sign-in? | Before the second factor |

## 5. Independent check

An independent AI reviewer compared this report, the register, and the audit report with the statement of the Product Owner and with the versions before the change.

| Check | Result |
|---|---|
| Decisions recorded as stated | Yes. One interpretation about AT-013 was not marked as a proposal; corrected. |
| All 15 questions with six fields | Yes |
| Lost requirements, tests, stories, decisions, findings, or ADR numbers | None |
| Other documents | 51 files are identical to the version before |
| PA texts, D-10, decision records | Not changed, not approved |

**Findings:** 2 high, 10 medium, 3 low; all were corrected. The most important: a new behavior at overload was listed as "no decision needed" (RA-24), and effects on tests, routes, and data were missing in questions 1, 3, 4, 9, 11, 14, and 15.

**Limit:** the corrections after this check were checked only by the author and by script.

## 6. What stays open

| Before | Open points |
|---|---|
| M1 | Questions 2, 3, 5, 7, 8, 12; rest of question 4; RA-24 (overload); way to run AT-013 (§2.1) |
| First slice | Questions 10, 11, 13; rest of questions 9 and 14; RA-18, RA-19, RA-20; parts of AT-011 and AT-016 (§2.2); question 15 is recommended |
| Later | RA-08 (suspension), RA-27, second-factor limit (question 1), N-1 to N-5, D-24, D-28, D-31, D-35, and the other points of the audit report §10.3 |

**Next steps**

1. The Product Owner answers the open points and reviews the four PA texts.
2. The prepared texts are entered in requirements, tests, and architecture in one step.
3. The changed parts are checked again independently.
4. The needed decision records come to the Product Owner for final approval (D-08).
5. The Product Owner decides about D-10 separately.

## 7. Repository

| Check | Result |
|---|---|
| Changed | `PRODUCT_OWNER_DECISION_REGISTER.md` (§1.1 added), `PHASE_04_FINAL_READINESS_AUDIT.md` (header, §9, §10) |
| New | This report |
| Requirements, tests, stories, ADRs, other documents | Unchanged, checked by checksum |
| Code, dependencies, schema, Docker, CI | Not touched |
| Commit, push, reset, stash, clean | Not used |
