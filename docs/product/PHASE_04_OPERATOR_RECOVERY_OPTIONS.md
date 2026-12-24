# ClassGuard — Recovery of a Platform Operator: Variants for D-57

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| For | Product Owner |
| Status | D-57: `DEFERRED` (variant C of rule R5-08). **This document decides nothing.** |
| Latest point | Before the second factor is built, and in any case before a real customer uses the service |
| Newer document | An account that was never completed: D-64 (register §1.3) and `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. The rest of this document stays valid for D-57. |

## 1. What is valid now

- **Recovery of an existing operator is not built.** It is not part of M1 or of the slice.
- The server command creates only the first operator account. If one exists, the command is refused and changes nothing (FR-IAM-008).
- The rule "the present password is needed" was removed from the API. It had never been approved.
- **Not affected:** recovery of an **owner** by the operator (FR-IAM-006, D-20) and the change of the own password by a signed-in user. Their rules about the present password are approved or were not part of this question.

## 2. Consequences until the decision

| Situation | Consequence |
|---|---|
| Operator forgets the password in M1 or the slice | A new test installation or test database. Only invented data exists there. |
| The setup link expires after 1 hour before its first use | The same: no text permits a second link yet |
| Operator loses the second factor after it is built | A recovery code helps (FR-IAM-002/3). Without codes, the operator stays locked out. |
| The same with a real customer | Nobody could create, suspend, or recover organizations or stop a release. **Therefore the pilot must not start before this decision.** |

## 3. Variants

| Variant | How it works | Security | Availability | Work |
|---|---|---|---|---|
| **A. Command and present password** | Replaces only the second factor | Best against misuse of the server command alone: server access and password are both needed | A forgotten password cannot be solved | Small |
| **B. Command replaces both** | New link sets password and second factor again | Whoever controls the server gets the operator account. FR-IAM-008 already says: "Whoever controls the server controls the platform." | Solves every loss | Small; same page as the setup |
| **B2. As B, with a waiting time and notice** | The link works only after a waiting time, for example 24 hours; all operators and the operations view show it | A stolen server access is noticed before it is used. A person with full server access could still change the database directly. | Up to one day without an operator | Medium |
| **E. Second operator account** | Two operators exist; one resets the other, as with owners | No server access needed; a stolen operator account could take over the other one | Good, if two persons exist. **One person runs the platform at present.** | Medium; new rights and tests |
| **F. Sealed recovery key** | A secret is created at the setup, printed, and stored offline | Independent of server access; useless if stored badly | Good, if the paper is found | Medium; new secret with its own rules |

## 4. Comparison of the threats

| Threat | A | B | B2 | E | F |
|---|---|---|---|---|---|
| Attacker has access to the server command, but no password | Stopped | **Not stopped** | Delayed and visible | Not possible through the command | Not possible through the command |
| Attacker knows the password, but not the second factor | Stopped | Stopped | Stopped | Stopped | Stopped |
| Operator lost the password | **Locked out** | Solved | Solved | Solved | Solved |
| Operator lost everything and is the only one | **Locked out** | Solved | Solved | **Locked out** | Solved with the key |

"Stopped" is valid only if the server itself is not taken over. Full server access defeats every variant.

## 5. Rules that every variant needs

Proposals, not approved:

1. The command shows clearly which account it changes and asks for confirmation.
2. Every use is recorded in the platform log, also a refused one.
3. The old credentials stay valid until the new ones are complete. Otherwise an interrupted recovery locks the operator out.
4. At completion, all sessions and known browsers of the account end.
5. Single-use link, valid for 1 hour, with the same neutral refusal as other links.
6. Failures on this route are limited; the limit is decided together with the variant.

## 6. Recommendation

**Proposal for the later decision:** variant B when the second factor is built, B2 before the pilot. B solves both losses with little work, but access to the server command alone is then enough to take over the operator account. B2 makes a misuse visible.

## 7. Questions for the Product Owner

1. Which variant: A, B, B2, E, or F?
2. May the command create a new link for an account that was never completed? Proposed: yes; the earlier link ends.
3. Are the rules in §5 accepted?

**After the answer** these texts change: FR-IAM-008, FR-IAM-003/6, SRS §6.2 and PA-50; AT-100; `SECURITY_ARCHITECTURE.md` §2 and §2.1; rights of the operator command in `DATABASE_ARCHITECTURE.md` §3; T-18.
