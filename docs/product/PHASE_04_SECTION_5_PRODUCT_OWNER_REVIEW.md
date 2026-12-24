# ClassGuard — Phase 04: Review of the Ten Rules in §5

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| For | Product Owner |
| Subject | `docs/implementation/PHASE_04_FINAL_READINESS_AUDIT_V2.md` §5 |
| State of the ten rules | **Not confirmed.** This document approves nothing. |
| D-10 | `OPEN` |
| Newer document | `docs/implementation/PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md`. The Product Owner has answered: register §1.2. This document shows the state before the answers. |

## 1. Short answer

| Recommendation | Rules | Number |
|---|---|---|
| APPROVE | R5-02, R5-07, R5-10 | 3 |
| APPROVE WITH CONDITIONS | R5-01, R5-04, R5-05, R5-06, R5-09 | 5 |
| NEEDS CLARIFICATION | R5-03, R5-08 | 2 |
| REJECT | — | 0 |

**Nine rules need an answer of the Product Owner.** Two of them need a real choice (R5-03, R5-08), seven a confirmation. R5-09 is a technical starting value.

**Three points are most important:**

1. **R5-03: two approved decisions contradict each other.** At a limit, D-36 demands 401. At overload, D-48 demands 503 for everyone. Nobody decided what happens if both are true.
2. **R5-08: an open question was already answered in one text.** This was an error in the entry of the decisions. Question 15 is still `OPEN`.
3. **The ten rules already stand in the requirements and architecture,** although they are not confirmed. The sentence of R5-02 even stands in the `APPROVED` row of D-42. If a rule is rejected or changed, these texts must be corrected.

## 2. Decision table

"V2 §5" is the text that the Product Owner saw. The other quotations are the exact texts in the documents.

| ID | Short name | Complete rule | Recommendation | Reason | Affected documents | Decision of the Product Owner needed? | Stage |
|---|---|---|---|---|---|---|---|
| R5-01 | Own limit ends a known browser | ""Suspicious activity" means 5 failures in 15 minutes from the known browser itself" (V2 §5) — "Five typing errors end the protection of this browser. If somebody attacks the account at the same time, the user must wait." (V2 §5)<br>"If it ends at its own limit, a waiting time of kind (a) starts at that moment for the account and the present address." (SRS FR-IAM-003, flow 4) | **APPROVE WITH CONDITIONS** | D-42 demands a rule for suspicious activity. Without an end, a stolen value would allow 5 guesses in every 15 minutes for up to 90 days. | SRS FR-IAM-003; SECURITY §2.1; BACKEND §4; AT-113; ADR-010 | Yes, confirm | M1 (part 8) |
| R5-02 | 90 days without extension | "The 90 days are not extended by later sign-ins" (V2 §5) — "Every browser becomes unknown after 90 days" (V2 §5)<br>"The 90 days count from the sign-in that made the browser known; later sign-ins do not extend them." (SRS FR-IAM-003, flow 3) | **APPROVE** | This is the most direct reading of D-42 ("after 90 days"). The effect for users is very small. | SRS FR-IAM-003; SECURITY §2.1; register D-42; AT-113; ADR-010 | Yes, confirm | M1 (part 8) |
| R5-03 | 401 at a limit also during overload | "A blocked address gets 401 also during overload; everybody else gets 503" (V2 §5) — "A blocked attacker cannot cause overload. D-48 says "equal for everyone," so please confirm this exception." (V2 §5)<br>"**Order:** first the limits; if one is reached and no valid known browser is presented, 401 without a calculation;" (BACKEND §4)<br>"if none is free, everybody gets 503 (D-48)" (BACKEND §4) | **NEEDS CLARIFICATION** | Two approved decisions give different answers to the same case (§4, K-1). Only the Product Owner can say which one is stronger. Proposal: variant A. | SRS FR-IAM-001, FR-IAM-003, §6.1; SECURITY §2; BACKEND §4; ADR-012, ADR-014; AT-002 | **Yes, choose** | M1 (part 8) |
| R5-04 | Daily deletion after 24 hours | "Failed sign-ins are deleted once per day" (V2 §5) — "They can exist for almost 48 hours" (V2 §5)<br>"It is deleted after 24 hours by the daily run (D-41)." (DATABASE §4) | **APPROVE WITH CONDITIONS** | D-41 says 24 hours, but the physical deletion is later. The same method is already in FR-ORG-005/1 for all data. The text must say this openly. | SRS §7.1, FR-ORG-005; DATABASE §3 and §4; ADR-013; AT-021 | Yes, confirm | M1 (part 8) |
| R5-05 | No typed text of unknown accounts in the log | "An unknown organization or account is recorded without the typed text" (V2 §5) — "A password in the wrong field does not reach the log, but the log does not show what was typed" (V2 §5)<br>"For an unknown organization or account, or a wrong form, the record contains the reason, the network address, and a protected hash, **never the typed text,** because people sometimes type a password in the wrong field." (SRS FR-IAM-001/3) | **APPROVE WITH CONDITIONS** | FR-AUD-001/3 forbids passwords in the log, and records stay for 1 year. The stored hash needs clear limits. | SRS FR-IAM-001, §6.1; AT-003, AT-071; SECURITY §6 and §9; ADR-015 | Yes, confirm | M1 (part 8) |
| R5-06 | One session in one browser | "A new sign-in ends an earlier session in the same browser" (V2 §5) — "Operator and owner need two browsers for a demonstration" (V2 §5)<br>"A new sign-in ends an earlier session of either kind in this browser on the server. If both session cookies arrive, both sessions end, both cookies are removed, and the answer is 401 `session_ended`." (SECURITY §2) | **APPROVE WITH CONDITIONS** | Prevents forgotten open sessions and a mix of operator and user rights. But the rule has no acceptance criterion and is not completely tested. | SECURITY §2; ADR-010. Missing in SRS FR-IAM-004 | Yes, confirm | M1 (part 8) |
| R5-07 | Address of the owner only in the log of the organization | "The platform log contains identity and sign-in name of the organization, but not the address of the owner" (V2 §5) — "Less personal data in the platform log" (V2 §5)<br>Invitation: identity, address of the first owner, role, end: yes in the log of the organization; in the platform log: Only its identity (SRS §7.5) | **APPROVE** | D-47 demands defined fields. The platform log then contains only what is needed to identify the event. | SRS §7.5, FR-ORG-001/6; SECURITY §9; AT-013; ADR-015 | Yes, confirm | M1 (part 7) |
| R5-08 | Recovery of an operator needs the present password | "Recovery of an operator demands the present password" (V2 §5) — "Follows from question 15 being open" (V2 §5)<br>"`token`, `password` (new account: chosen now; recovery: the present one)" (SRS §6.2)<br>"Whether it also replaces a forgotten password is `OPEN` (PA-50, question 15)." (SRS FR-IAM-008) | **NEEDS CLARIFICATION** | Question 15 is open, but the API table already describes one answer (§4, K-2). An operator who forgot the password would stay locked out. | SRS FR-IAM-008, §6.2; SECURITY §2; AT-100 | **Yes, choose** | Slice (recommended); at the latest before the second factor |
| R5-09 | At most 2 seconds of waiting | "A sign-in waits at most 2 seconds for a free password calculation" (V2 §5) — "Starting value, not measured" (V2 §5)<br>"If all four stay busy for 2 seconds (starting value, not measured), the answer is 503, equal for known and unknown accounts (D-48)." (SECURITY §2) | **APPROVE WITH CONDITIONS** | A technical starting value for D-48. It is not measured, so it must not become a promise. | SECURITY §2; ADR-012. Missing in SRS and AT-002 | No, for information | M1 (part 8); value checked again before the pilot |
| R5-10 | AT-004 and AT-021 in part in the slice | "AT-004 and AT-021 in part were added to the slice" (V2 §5) — "They follow from D-44 and D-41; the list has 41 tests" (V2 §5)<br>"It is accepted when these 41 tests **and**, after approval of their texts, AT-124, AT-126, and AT-132 pass on Ubuntu 24.04" (Test plan §2) | **APPROVE** | Two approved decisions would otherwise have no test in the slice. The tests are already needed in M1. | Test plan §2 and §3; MVP definition §12; readiness plan §1 and §6 | Yes, confirm | M1 (part 8), then in every build of the slice |

## 3. Analysis of each rule

The complete text of each rule is in §2.

### R5-01: Own limit ends a known browser

| Point | Result |
|---|---|
| Problem it solves | A stolen known-browser value avoids the limits (a) to (c). The rule stops this after 5 failures. |
| Identifiers | FR-IAM-003/1, /4, /6; NFR-SEC-005; RA-06; T-15; AT-006, AT-113; ADR-010, ADR-014 |
| Fit with D-36 to D-49 | Fits D-42. Fits D-46: FR-IAM-003/4 protects a known browser, and the main flow already gives it an own count. |
| Conflicts with other rules | No contradiction, but two gaps. **(1)** The texts do not say whether failures of the second factor also count for the known browser. **(2)** V2 §5 is too mild: if an attack on the whole account continues, limit (c) can be reached again and again. The user then has no reliable way in until the attack stops, not only for 15 minutes. |
| Security, privacy, separation of organizations | Better protection against a stolen cookie; lower availability for a user who makes typing errors during an attack. No effect between organizations: the record belongs to one account. |
| API, data model, console | API: no new route or code; the same 401. Data: KnownBrowser is deleted; SignInFailure stores the start of the waiting time. Console: the sign-in page cannot name the reason. A general help text is possible. |
| Tests and criteria | AT-113 checks the end, the record, and the reason. Missing: a mix of password and second-factor failures; five failures during an attack on the whole account. |
| Stage | M1, part 8. The second-factor part only when that factor is built. |
| Recommendation and reason | **APPROVE WITH CONDITIONS.** (a) State whether password and second-factor failures count together; proposed: yes. (b) Name the longer lock-out during a continuing attack as an accepted risk in the threat model. |

### R5-02: 90 days without extension

| Point | Result |
|---|---|
| Problem it solves | With an extension, a browser that is used regularly would stay known without end. |
| Identifiers | FR-IAM-003/6; RA-06; AT-113; ADR-010 |
| Fit with D-36 to D-49 | Fits D-42. **But the sentence already stands inside the row of D-42, which is marked `APPROVED`,** although the Product Owner has not confirmed it (§4, K-3). |
| Conflicts with other rules | None. After day 90, the next complete sign-in makes the browser known again for 90 days. A disadvantage exists only if a limit is active on exactly that day. |
| Security, privacy, separation of organizations | Limits the life of a stolen value. No effect on privacy or on the separation of organizations. |
| API, data model, console | API: none. Data: the new value keeps the end of the earlier record. Console: none. |
| Tests and criteria | AT-113 already checks 90 days "also with regular sign-ins." No change. |
| Stage | M1, part 8. |
| Recommendation and reason | **APPROVE.** |

### R5-03: 401 at a limit also during overload

| Point | Result |
|---|---|
| Problem it solves | Only four password calculations run at once. If blocked attempts also used them, one attacker could stop the sign-in of everybody. |
| Identifiers | FR-IAM-001/2, /5; FR-IAM-003/1, /5; NFR-SEC-005; RA-01, RA-24; AT-002, AT-006, AT-083, AT-113; ADR-012, ADR-014 |
| Fit with D-36 to D-49 | **Conflict.** D-36: "Always the same neutral 401" at a limit. D-48: "503, equal for everyone" at overload. If both are true at once, the decisions contradict each other. RA-24 ("then 503 for everyone") is on the side of D-48. |
| Conflicts with other rules | **(1)** V2 §5 is not exact: it names only a blocked **address,** but the design gives 401 for all three limits (a), (b), and (c). **(2)** ADR-012 says "503 for everyone," ADR-014 says 401 at a limit. **(3)** AT-002 expects both. **(4)** A related risk is not solved: every blocked attempt still writes an audit record. A blocked attacker can therefore fill the log (§5). |
| Security, privacy, separation of organizations | During overload, the difference between 401 and 503 shows that a limit is reached. It does **not** show whether an account exists, because unknown accounts are counted equally. Also without overload, the 401 at a limit is faster than after a password check. Variant B hides only the first difference. |
| API, data model, console | API: 401 `sign_in_refused` or 503 `overloaded`. Data: none. Console: needs both messages in any case. |
| Tests and criteria | AT-002 expects variant A. Variant B would change AT-002 and the alternative flows of FR-IAM-001 and FR-IAM-003. In both cases a test with each of the three limits during overload is missing. |
| Stage | M1, part 8. **Blocks this part until it is answered.** |
| Recommendation and reason | **NEEDS CLARIFICATION.** Variants: §4, K-1. The proposal is A, because it keeps the register text of D-36 without exception and is the simplest order. Both variants protect the calculations. |

### R5-04: Daily deletion after 24 hours

| Point | Result |
|---|---|
| Problem it solves | Data for counting must disappear, but the server program itself has no right to delete it. A separate daily program does this. |
| Identifiers | FR-ORG-005/1, /2; NFR-PRIV-001, NFR-PRIV-002; RA-03, RA-28; AT-021, AT-094; ADR-013 |
| Fit with D-36 to D-49 | **Difference from the words of D-41:** 24 hours is the time after which a record may be deleted, not the longest time it can exist. FR-ORG-005/1 allows this: "gone after the next daily run." |
| Conflicts with other rules | **(1)** No text separates the two times. **(2)** No text forbids the use of a record that is older than 24 hours. In practice the counts look back at most 1 hour. **(3)** If a run fails, the data stays longer. **(4)** Backups keep a copy for up to 35 days. **(5)** The network address of a failed sign-in is also in the audit log, for 1 year. |
| Security, privacy, separation of organizations | The table contains a protected hash and a network address, which can be personal data. A legal review of the times is open (D-15). The table is platform data; users of organizations cannot read it. |
| API, data model, console | API: none. Data: the time of the failure already exists; no new field. Console: none; the operations view warns if a run fails. |
| Tests and criteria | AT-021 (part) checks the deletion. Missing: a record of 23 hours stays, one of 25 hours is not counted and is deleted by the next run. |
| Stage | M1, part 8. Backup time and law: pilot. |
| Recommendation and reason | **APPROVE WITH CONDITIONS.** Proposed text: "A failed sign-in is not used after 24 hours. The next daily run deletes it; in normal operation this is at most 48 hours after the failure. Backups can contain it for up to 35 days after the deletion." Alternative: an hourly run (at most about 25 hours), with more operating work and little benefit. |

### R5-05: No typed text of unknown accounts in the log

| Point | Result |
|---|---|
| Problem it solves | People sometimes type a password into the field for the name or address. The text would then stay readable for 1 year. |
| Identifiers | FR-IAM-001/3; FR-AUD-001/1, /3; NFR-PRIV-001; AT-003, AT-070, AT-071; ADR-015 |
| Fit with D-36 to D-49 | No decision D-36 to D-49 contains this rule. It follows from FR-AUD-001/3. It also fits the condition "no secrets" of D-47, which is about another event. SRS §6.1 uses the canonical form (D-43) only for known accounts; this fits. |
| Conflicts with other rules | **(1)** The hash can come from a password that was typed in the wrong field. Whoever has the key **and** the log could test guesses. The table of failed sign-ins keeps its hash for 24 hours, the log for 1 year. **(2)** The texts do not say whether both hashes use the same key, or whether an owner sees the hash. **(3)** If the key is replaced, old and new hashes cannot be compared. |
| Security, privacy, separation of organizations | Clear gain for privacy. Cost: support cannot see a typing error. An unknown address in a known organization goes to the log of this organization; an unknown organization goes only to the platform log. |
| API, data model, console | API: the audit list shows the reason. Data: the audit record needs a place for the hash or none at all. Console: shows "unknown account" without a name. |
| Tests and criteria | AT-003 covers a password as organization and as address. Missing: a wrong form, the operator sign-in, and a check that the hash is not shown. |
| Stage | M1, part 8. Display in the console: slice. |
| Recommendation and reason | **APPROVE WITH CONDITIONS.** (a) The hash is never shown in console or export. (b) It uses an own key, separate from the key for the counts. **Or simpler:** store no hash in the log, only reason, network address, and request number. The second way is safer; it loses the possibility to recognize repeated attacks on the same unknown name. |

### R5-06: One session in one browser

| Point | Result |
|---|---|
| Problem it solves | Without the rule, an old session would stay valid on the server although the browser no longer uses it. Operator and user rights could mix in one browser. |
| Identifiers | FR-IAM-004/1, /2; NFR-SEC-006; RA-05; AT-007, AT-008, AT-101; ADR-010 |
| Fit with D-36 to D-49 | No decision contains it. It does not contradict D-42: sign-out and the known browser stay separate. |
| Conflicts with other rules | **(1)** The rule stands only in the security architecture, not in the SRS. **(2)** The time is not exact enough for a two-step sign-in: the old session must end only after the **complete** sign-in, not after the password step. **(3)** Question 11 (invitation) proposes a similar rule and must fit. |
| Security, privacy, separation of organizations | Sessions in other browsers or on other computers stay open. The rule also holds between two organizations. Ending the old session needs an own transaction in the context of its organization, so no transaction sees two organizations. |
| API, data model, console | API: no new route; 401 `session_ended` for two session cookies. Data: none. Console: must explain that the earlier session has ended. A private window is also a separate browser for this rule. |
| Tests and criteria | AT-007 checks only the case of two cookies at once. Missing: sign in again as the same person, as another organization, and as operator; use the old session value afterwards; a failed sign-in must not end the old session. |
| Stage | M1, part 8. Messages in the console: M2. |
| Recommendation and reason | **APPROVE WITH CONDITIONS.** Add one criterion to FR-IAM-004: "A **complete** sign-in ends an earlier session of the same browser. Sessions in other browsers stay." Extend AT-007. |

### R5-07: Address of the owner only in the log of the organization

| Point | Result |
|---|---|
| Problem it solves | Two logs record one event. Without a rule, personal data would be stored twice. |
| Identifiers | FR-ORG-001/6; FR-AUD-001/1, /3; FR-AUD-003/3; NFR-PRIV-001; RA-13; AT-013, AT-070, AT-071; ADR-005, ADR-015 |
| Fit with D-36 to D-49 | Fulfills the condition of D-47. |
| Conflicts with other rules | None in the text. **Open connection:** PA-15 lets the operator issue the first invitation again. The answer must say where the operator then sees the address, for example in the list of open invitations, not in the log. |
| Security, privacy, separation of organizations | Better for privacy. The operator cannot read the log of an organization. Whether the operator may read the platform log is `OPEN` (PA-19). Both records have the same request number, so an investigation can connect them. The sign-in name stays in the platform log for up to 1 year, also if the organization is closed. |
| API, data model, console | API: none. Data: two records with different fields in one transaction. Console: none in M1. |
| Tests and criteria | AT-013 checks the fields of §7.5. No change. |
| Stage | M1, part 7. |
| Recommendation and reason | **APPROVE.** |

### R5-08: Recovery of an operator needs the present password

| Point | Result |
|---|---|
| Problem it solves | An operator who lost the second factor gets a new one through the server command. The present password proves the identity in addition. |
| Identifiers | FR-IAM-008/3, /4; FR-IAM-003; NFR-SEC-009; PA-50, RA-10, RA-25; AT-100; no own ADR (ADR-011 for the factor) |
| Fit with D-36 to D-49 | D-38 speaks only about the first account that the command creates. Recovery of an existing account is **not** part of D-38; the text of FR-IAM-008/4 goes further ("or set back in a recovery"). |
| Conflicts with other rules | **(1)** FR-IAM-008 calls the point `OPEN`, but SRS §6.2 decides it. **(2)** The test build has no second factor, so the password is the only credential there. The recovery then helps nobody: whoever knows the password does not need it. **(3)** The answer to a wrong present password and the limits on this route are not described. **(4)** The command sets the account back before the password is checked. If the only operator forgot it, nobody can sign in as operator. |
| Security, privacy, separation of organizations | With the password: the command alone is not enough to take over the account. Without it: whoever controls the server also gets the operator account. FR-IAM-008 already accepts this: "Whoever controls the server controls the platform." The operator cannot read devices or users of customers through the application (SECURITY §2). |
| API, data model, console | API: meaning of `password` in `operator-setup/complete`. Data: the setup link should know its kind (new account or recovery). Console: one setup page with two different texts. |
| Tests and criteria | AT-100 does **not** test the recovery at all. Missing: recovery with lost factor, with forgotten password, with a wrong password, and end of all sessions. |
| Stage | Not needed for M1. The setup route is built in the first step of the slice. |
| Recommendation and reason | **NEEDS CLARIFICATION.** Variants: §4, K-2. The proposal is variant B, as recommended earlier for PA-50. |

### R5-09: At most 2 seconds of waiting

| Point | Result |
|---|---|
| Problem it solves | Short peaks should not cause an error, but nobody should wait without an end. |
| Identifiers | FR-IAM-001/5; NFR-SEC-002; RA-24; AT-002; ADR-012. NFR-PERF-001 is about lists and details, not about sign-in. |
| Fit with D-36 to D-49 | Makes D-48 more exact. The answer after the waiting time depends on R5-03. |
| Conflicts with other rules | The number of waiting requests has no limit. Many waiting requests can use memory and connections, although only four calculate. The 2 seconds stand only in the security architecture. |
| Security, privacy, separation of organizations | Limits overload, but does not prevent it: sign-ins from very many addresses can still cause 503 for everybody (threat model). The waiting time is equal for known and unknown accounts. |
| API, data model, console | API: 503 `overloaded` with a waiting time. Data: none. Console: message "try again shortly," no automatic repetition without a pause. |
| Tests and criteria | AT-002 checks 503, but not the 2 seconds. Missing: answer after about 2 seconds; no failure counted; memory stays limited. |
| Stage | M1, part 8: build and measure on the developer computer. Pilot: measure on the real server. |
| Recommendation and reason | **APPROVE WITH CONDITIONS.** (a) The value is a setting with 2 seconds as the start. (b) The number of waiting requests gets an upper limit, chosen from the measurement. (c) The value is confirmed on the real server. |

### R5-10: AT-004 and AT-021 in part in the slice

| Point | Result |
|---|---|
| Problem it solves | D-44 (test build) and D-41 (24 hours) need a check as soon as they are built. |
| Identifiers | FR-IAM-002/1, /4; FR-ORG-005/1; AT-004, AT-021; RA-02, RA-03, RA-28; ADR-013 |
| Fit with D-36 to D-49 | D-39 and D-40 name only AT-011, AT-012, AT-013, and AT-016. The two additions follow from the content of D-41 and D-44, but **no decision names them.** Count: 35 + 2 (D-39) + 2 (D-40) + 2 = 41. |
| Conflicts with other rules | AT-021 depends on the exact text of R5-04. |
| Security, privacy, separation of organizations | AT-004 is the most important check that no normal program can omit the second factor. Without it, D-44 is only a promise. |
| API, data model, console | API, data, console: none. The normal program and the test program must both be built for the test. |
| Tests and criteria | Marks "Part" exist. AT-004: the read operations after the password step wait for the second factor. AT-021: other data comes later. |
| Stage | M1, part 8; repeated in every build. |
| Recommendation and reason | **APPROVE.** If it is rejected, the tests stay in M1, but the list returns to 39. |

## 4. Conflicts with D-36 to D-49

| No. | Conflict | Kind | Rule |
|---|---|---|---|
| K-1 | D-36 (401 at a limit) against D-48 and RA-24 (503 for everyone) | **Real contradiction** of two approved decisions | R5-03 |
| K-2 | D-38 covers only the first account; SRS §6.2 already answers the open question 15 | **Open question decided in a text** | R5-08 |
| K-3 | The sentence about the 90 days stands in the `APPROVED` row of D-42. The SRS header also calls "the texts of D-36 to D-49" approved. | **Wrong state** of texts that are not confirmed | R5-02 and all others |
| K-4 | D-41 says 24 hours, but the data can exist for almost 48 hours | Difference in meaning; FR-ORG-005/1 allows it | R5-04 |
| K-5 | D-39 and D-40 do not name AT-004 and AT-021 | Addition to the approved scope | R5-10 |

D-37, D-43, D-44, D-45, D-46, D-47, and D-49: no conflict found. For D-44, see also R5-08, point (2).

### K-1: Which decision is stronger?

| Case | Present design | D-36 | D-48 |
|---|---|---|---|
| Limit reached, no overload, no valid known browser | 401 | 401 | — |
| No limit, overload | 503 | — | 503 |
| **Limit reached and overload, no valid known browser** | **401** | **401** | **503** |
| Limit reached and overload, valid known browser | 503 | — (the limit does not hold for it) | 503 |

| Variant | Rule | Advantage | Disadvantage |
|---|---|---|---|
| **A (proposed)** | A reached limit always gives 401, also during overload. Everybody else gets 503. | The register text of D-36 stays without exception; simplest order; already in most texts | D-48 gets an exception, which ADR-012 must name. During overload, a caller can see that a limit is reached. |
| B | During overload, everybody gets 503, also at a limit. The server only looks whether a place is free and takes none for a blocked attempt. | D-48 stays without exception; no difference during overload | D-36 gets an exception; more complex; BACKEND §4, SECURITY §2, FR-IAM-001, FR-IAM-003, ADR-014, and AT-002 change |

In both variants, a blocked attacker cannot use the password calculations, and no answer shows whether an account exists.

**Two earlier texts point in different directions.** The prepared text of D-36 calls overload a "separate case"; this fits B (`PHASE_04_DECISION_UPDATE_REPORT.md` §2). The proposal behind D-48 said "equal for known and unknown accounts"; this fits A (same report, row RA-24). The register contains neither limit. Therefore only the Product Owner can decide.

### K-2: What may the recovery of an operator replace?

| Variant | Rule | Advantage | Disadvantage |
|---|---|---|---|
| A | Only the second factor; the present password is demanded | Access to the server alone does not give the operator account | A forgotten password locks out the only operator. Not useful in the slice. |
| **B (proposed)** | Second factor **and** password are set again through the link of the server command | Solves PA-50 and RA-25; the same page as for a new account | Access to the server gives the operator account. FR-IAM-008 already accepts this risk. |
| C | Decide later; until then, no recovery of an existing account is built | No new rule now | In the slice, a forgotten password means a new test installation |

Every use of the command stays recorded in all variants. If no variant is chosen, C holds in practice, and the text in SRS §6.2 must return to `OPEN`.

## 5. Security consequences

| Rule | Gain | Remaining risk |
|---|---|---|
| R5-01 | A stolen known-browser value is useless after 5 failures | During a continuing attack, a user with typing errors can be locked out longer than 15 minutes |
| R5-02 | A stolen value has a fixed end | None that is new |
| R5-03 | Blocked attempts cannot use the password calculations | Very many addresses can still cause 503 for everybody |
| R5-04 | Data for counting disappears | Copies in backups for up to 35 days |
| R5-05 | No password in the log | The hash can be tested by whoever has key and log |
| R5-06 | No forgotten sessions, no mix of rights | None that is new |
| R5-07 | Less personal data in the platform log | None that is new |
| R5-08 | Depends on the variant | Lock-out (A) or stronger power of the server administrator (B) |
| R5-09 | Limited waiting | Number of waiting requests is not limited |
| R5-10 | The check for the second factor runs in every build | None that is new |

**Separation of organizations:** no rule gives one organization access to data of another. R5-06 is the only one that touches two organizations in one request; it uses separate transactions.

**Points outside the ten rules that this review found:**

| No. | Point | Decided where |
|---|---|---|
| E-1 | **Blocked attempts can fill the audit log.** Each one creates a record that stays for 1 year. NFR-SEC-005 has no other limit for sign-in. | **No open question covers this.** RA-18 is only about revoked devices. A separate answer is needed before M1 part 8. If records are combined, FR-IAM-001/3 and AT-003 (one record for each attempt) change too. |
| E-2 | The record of a blocked attempt is written after the answer. If the server stops in this moment, the record is lost, although FR-IAM-001/3 demands one for every attempt. | Together with E-1 |
| E-3 | These rules are also new, but V2 §5 does not name them: two session cookies end both sessions; a request with 503 is not recorded as an attempt; a refused creation is recorded only in the platform log; the recovery command ends sessions and known browsers at once. | Please look at them together with the ten rules |

## 6. New or changed tests

Proposals only. No test plan was changed, and no test was run.

| Test | Proposed change | Rule | Needed if |
|---|---|---|---|
| AT-002 | Each of the three limits during overload; answer after about 2 seconds | R5-03, R5-09 | Always; the expected code depends on K-1 |
| AT-003 | Wrong form and operator sign-in; the hash is not shown | R5-05 | Confirmed |
| AT-007 | New sign-in as the same person, in another organization, and as operator: the old session value is refused. A failed sign-in ends nothing. Another browser stays signed in. | R5-06 | Confirmed |
| AT-021 (part) | Records of 23 and 25 hours; the older one is not counted | R5-04 | Confirmed |
| AT-100 | Recovery of an existing operator: lost factor, forgotten or wrong password, end of sessions, record | R5-08 | After the choice in K-2 |
| AT-113 | Mixed password and second-factor failures; own limit during an attack on the whole account; after the own limit, the correct password is refused for 15 minutes from the same address | R5-01 | Confirmed; the factor part comes with that factor |
| New criterion in FR-IAM-004 | "A complete sign-in ends an earlier session of the same browser." | R5-06 | Confirmed |

No change is needed for R5-02, R5-07, and R5-10. No new test number is needed.

## 7. Decision records needed for M1

All are `PROPOSED`. **None is approved.** D-08 approved only the direction.

| ADR | Subject | Affected by |
|---|---|---|
| 001 | One modular server | — |
| 002 | Java and Go | — |
| 004 | PostgreSQL 18 | — |
| 005 | Row rules | — |
| 006 | Written SQL, Liquibase | — |
| 010 | Sessions on the server | R5-01, R5-02, R5-06 |
| 012 | Argon2id | **R5-03,** R5-09 |
| 013 | Jobs | R5-04 |
| 014 | Limits | **R5-03,** R5-01 |
| 015 | Audit | R5-05, R5-07, E-1, E-2 |
| 024 | OpenAPI | — |
| 025 | Logs and measurements | — |
| 026 | Repository and CI | — |

**Order:** ADR-001, 002, 004, 005, 006, 024, 025, and 026 do not depend on the ten rules. ADR-010, 012, 013, 014, and 015 should be approved only after the answers.

**One point about the list:** M1 part 1 contains TLS that ends in the server (D-44). ADR-009 describes this, but the present list assigns it only to the slice. Recommended: look at ADR-009 for M1 too.

## 8. Open decisions for the first slice

| Point | Question | State |
|---|---|---|
| PA-15, RA-20 | May the operator issue the first invitation again? See also R5-07. | `REVIEW REQUIRED` |
| Question 9, rest | How long is a used setup link kept? | `OPEN` |
| Question 11 (RA-15) | What does an invitation show? See also R5-06. | `OPEN` |
| PA-11 | May a revoked device enroll again with the same request? | `REVIEW REQUIRED` |
| PA-14, RA-19 | Do automatic requests count as activity? | `REVIEW REQUIRED` |
| Question 14, rest | Do facts and history of a device belong to the slice? | `OPEN` |
| Question 13 (RA-16) | Which log records foreign access? | `OPEN` |
| PA-31, RA-18 | Which events are added, and may repeated refusals of a revoked device be combined? | `REVIEW REQUIRED` |
| Question 15 (PA-50) | Forgotten password of an operator: R5-08. Not a blocker, but recommended now. | `OPEN` |

## 9. Decisions that can wait

| Latest point | Decisions |
|---|---|
| Before the function is built | RA-08 (suspension and open sessions); D-36 for the second-factor step and RA-27; N-1; N-2 and D-24; N-4 and N-5 |
| Before the Windows milestone | D-28 |
| Before the pilot | N-3, D-11, D-13, D-29, D-31, D-35, PA-19; also D-14, D-15, D-17, and D-30 |
| Before the pilot, from this review | R5-09: measure the 2 seconds on the real server. R5-04: legal review of the times (D-15). |

## 10. Answer form

The proposal is ready to be copied. Each line can be changed.

> R5-01: approved; password and second-factor failures count together; the longer lock-out is accepted.
> R5-02: approved.
> R5-03: variant A.
> R5-04: approved with the proposed text.
> R5-05: approved; no hash in the audit log.
> R5-06: approved with the new criterion.
> R5-07: approved.
> R5-08: variant B.
> R5-09: noted, with the setting, the upper limit for waiting requests, and the check on the real server.
> R5-10: approved.
> E-1 to E-3: …

**D-10 and the decision records are separate decisions.** This form does not contain them.

## 11. Check record

| Check | Result |
|---|---|
| All ten rules are covered, each with all ten points | Yes (checked when the file was generated) |
| Quotations of the rules equal the sources | Yes; compared by script. For R5-07, a table row of the source was changed into a sentence. |
| Each recommendation names its source | Yes: row "Identifiers" and column "Affected documents" |
| Independent review (AI model, read-only) | 10 points: 1 high, 4 medium, 5 low. All corrected; no rejected recommendation. The corrections were checked by the author only. |
| Conflicts are visible | Yes: §4, K-1 to K-5 |
| Earlier documents | All 56 files in `docs/` have the same SHA-256 checksum as before the work |
| New files | Only this one |
| Acceptance tests | None was run; no product exists |

**Repository before the work (2026-12-24, 15:44):** branch `main`, last commit `e7ce375`; 12 changed files and 43 files that are not in Git yet, all in `docs/`; nothing staged, no stash. No other program had a file of the project open. After the work, 44 files are not in Git yet. No reset, clean, stash, checkout, commit, or push was used.
