# ClassGuard — Phase 02 Traceability Audit

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Baseline | Commit `e7ce375`, branch `main`, plus uncommitted documents |
| Status | `PROPOSED`; nothing here is approved, implemented, or entered in the requirements |

## 1. Result

**The structure is complete, but the content is not.** Every link exists. This proves neither that a requirement is right nor that a test really checks it.

| Item | Number |
|---|---|
| Functional requirements | 49 |
| Non-functional requirements | 30 |
| User stories | 39 |
| Acceptance tests | 100 |
| Acceptance criteria | 149 |
| MVP capabilities | 33 |

| Check | Result | Evidence |
|---|---|---|
| Duplicate requirement, story, or test IDs | 0 | VERIFIED |
| Broken or undefined references | 0 | VERIFIED |
| MVP capabilities without a requirement | 0 | VERIFIED |
| Requirements without a capability | 0 | VERIFIED |
| Functional requirements without a story | 0 | VERIFIED |
| Non-functional requirements without a story | 30; intended, because they apply to the whole system | VERIFIED |
| Requirements without a test | 0 | VERIFIED |
| Criteria without a test | 0 | VERIFIED |
| Tests without a requirement | 0 | VERIFIED |
| Differences between matrix, SRS, and test table | 0 | VERIFIED |
| Product criteria (AC) without a requirement | 0 | VERIFIED |

## 2. Method

A script read `MVP_DEFINITION.md`, `SRS.md`, `USER_STORIES.md`, `ACCEPTANCE_TESTS.md`, and `REQUIREMENTS_TRACEABILITY.md`. It compared all identifiers in both directions, checked that each named criterion number exists, and compared the matrix with the source tables. The script is not part of the repository.

**Limits:** the script cannot judge meaning. It does not find a test that names a criterion but checks something else. The two reviewers did this part (`DOCUMENT_REVIEWED`).

## 3. Machine-readable result

```json
{
 "functional_requirements": 49,
 "non_functional_requirements": 30,
 "stories": 39,
 "tests": 100,
 "criteria": 149,
 "mvp_capabilities": 33,
 "duplicate_requirements": [],
 "duplicate_stories": [],
 "duplicate_tests": [],
 "capabilities_without_requirement": [],
 "capabilities_unknown": [],
 "requirements_without_capability": [],
 "fr_without_story": [],
 "requirements_without_test": [],
 "criteria_without_test": [],
 "tests_without_requirement": [],
 "invalid_references": [],
 "undefined_ids": [],
 "missing_fields": [],
 "matrix_differences": [],
 "product_criteria_without_requirement": [],
 "product_criteria_unknown": [],
 "priorities": {
  "MUST": 46,
  "SHOULD": 3
 }
}
```

## 4. Coverage gaps in content

Links exist here, but the test does not prove the criterion or cannot be run as written.

| Test | Problem |
|---|---|
| AT-006 | Six wrong attempts then a correct one tests the seventh. The criterion says the sixth is refused even if correct. Counting per network address and second-factor guessing are untested. |
| AT-049 | 100 devices give a first stage of 5; hides that the stop cannot fire in a pilot-size fleet. |
| AT-054 | Expected value undefined for mixed firewall profiles, partly encrypted disks and per-user screen lock. |
| AT-063 | Ends a single first assignment; does not detect that the original value was overwritten by a second version or policy. "No other policy requires it" untested. |
| AT-068 | No setting in the MVP can block the server; the test cannot be run as written without extra local rules, which are not described. |
| AT-073 | Tests only simple changes. A person who recalculates the chain after the last external value is not detected. |
| AT-074 | After the organization is suspended, its owner cannot sign in to see the record. Needs reactivation or another action. |
| AT-079 | With the database stopped, the operator session cannot be checked, so the view cannot open. |
| AT-088 | No enrollment, renewal or revocation between backup and restore, so the real failure is not seen. Storage encryption not tested. |

Other gaps:

- Three requirements belong to stories of the first slice but have no test in it: FR-IAM-002 (intended simplification), FR-AGENT-004, and FR-AUD-003. The demonstration ends with reading events, which is FR-AUD-003.
- US-038 promises a restore but is not linked to NFR-REL-002.
- No story has the Read-only Operator as actor.
- The proposal marks none of its 21 new tests for the first slice, although parts are needed there.

## 5. Security findings

Finding → requirement → story → test → component → disposition. All 30 findings are listed.

**Progress of all 30 findings**

| Stage | State |
|---|---|
| Identified | Yes, all |
| Independently reviewed as text | Yes, all: 29 real, 1 partly |
| Correction proposed | Yes, all; 8 sufficient, 21 partly, 1 insufficient |
| Correction entered in requirements or architecture | **No, none** |
| Implemented | **No, none** |
| Correction tested | **No, none in the product**; parts of the restore method were tested in an experiment |

| Finding | Severity | Real | Requirements | Stories | Tests | Components | Corrections | Sufficient | Disposition |
|---|---|---|---|---|---|---|---|---|---|
| AR-01 | Critical | Yes | NFR-REL-002, FR-IAM-002, NFR-SEC-010 | US-038 | AT-088, AT-102 | P-HOST, B-IAM, B-CLI | CR-29, CR-42 | Partly | Correct before the pilot |
| AR-02 | High | Yes | NFR-REL-002, FR-DEV-004, FR-DEV-001, NFR-DEPLOY-002 | US-015, US-038 | AT-088, AT-103, AT-104 | B-CLI, B-STORE, P-HOST | CR-29, CR-30, CR-42 | Partly | Correct before the pilot |
| AR-03 | High | Yes | NFR-REL-002, NFR-SEC-010, FR-ADM-004 | US-038 | AT-088, AT-108 | P-HOST, B-STORE | CR-29, CR-42 | Partly | Correct before the pilot |
| AR-04 | High | Yes | FR-POL-002, FR-POL-003 | US-030, US-031 | AT-064, AT-065, AT-105 | B-POLICY, A-SYNC | CR-16, CR-17, CR-26 | Partly | Correct before the function is built |
| AR-05 | High | Yes | FR-DEV-003, FR-AGENT-004 | US-014, US-019 | AT-027, AT-041, AT-106 | B-MON, B-DEVICE, A-CONN | CR-08, CR-10 | Partly | Correct before the function is built |
| AR-06 | High | Yes | FR-ORG-004, FR-IAM-001, FR-ORG-005 | US-010 | AT-019, AT-020, AT-107 | B-STORE, B-JOBS, B-IAM | Architecture only | Yes | Correct before the first slice |
| AR-07 | High | Yes | NFR-MAINT-004, FR-AGENT-006 | US-021, US-023 | AT-045, AT-096, AT-109 | A-SYNC, B-HTTP, B-RELEASE | CR-12, CR-31, CR-44 | Partly | Correct before the first slice |
| AR-08 | High | Yes | FR-POL-004, FR-POL-005 | US-033 | AT-068, AT-110 | A-POLICY, A-OS | CR-20 | Partly | Correct before the function is built |
| AR-09 | High | Yes | FR-POL-004, FR-POL-005, FR-DEV-005 | US-032, US-033 | AT-063, AT-067, AT-111 | A-POLICY, A-LOCAL | CR-18 | Partly | Correct before the function is built |
| AR-10 | High | Yes | FR-IAM-006, FR-IAM-009 | US-005, US-040 | AT-010, AT-112 | B-IAM, B-ORG, W-CONSOLE | CR-04, CR-05, CR-06, CR-25, CR-32, CR-33, CR-34 | Partly | Correct before the pilot |
| AR-11 | High | Yes | FR-IAM-001, FR-ORG-001, FR-ORG-002 | US-001, US-008 | AT-002, AT-114 | B-IAM, B-ORG | CR-01, CR-07, CR-24 | Partly | Correct before the first slice |
| AR-12 | High | Yes | FR-MON-002, NFR-SCALE-002, FR-AGENT-005 | US-020, US-028 | AT-042, AT-059, AT-093 | B-MON, B-JOBS, A-SYNC | CR-11, CR-15, CR-37, CR-43 | Partly | Correct before the first slice |
| AR-13 | High | Yes | FR-DEV-005, FR-AGENT-010, NFR-SEC-007 | US-016 | AT-031, AT-066, AT-085 | A-OS, A-LOCAL, A-LAUNCH | Architecture only | Yes | Correct before the function is built |
| AR-14 | High | Yes | FR-AGENT-008 | US-023 | AT-048, AT-116 | A-UPDATE, A-LAUNCH, A-LOCAL | CR-13 | Partly | Correct before the function is built |
| AR-15 | Medium | Yes | FR-AUD-002 | US-034 | AT-073, AT-117 | B-AUDIT, P-HOST | CR-22, CR-40 | Partly | Correct before the pilot |
| AR-16 | Medium | Yes | FR-AUD-001 | US-034 | AT-070 | B-AUDIT, B-HTTP | CR-39 | Yes | Correct before the first slice |
| AR-17 | Medium | Yes | FR-AGENT-008, NFR-SEC-004 | US-023 | AT-082, AT-118 | P-SIGN, A-UPDATE | Architecture only | Partly | Correct before the pilot |
| AR-18 | Medium | Yes | FR-AGENT-009, FR-AGENT-001 | US-023 | AT-036, AT-119 | A-UPDATE, P-HOST | Architecture only | Partly | Correct before the function is built |
| AR-19 | Medium | Yes | FR-AGENT-009 | US-023 | AT-049, AT-120 | B-RELEASE | CR-14 | Partly | Correct before the function is built |
| AR-20 | Medium | Yes | FR-POL-005 | US-033 | AT-068 | A-POLICY, A-CONN | CR-20, CR-38 | Yes | Correct before the function is built |
| AR-21 | Medium | Yes | FR-DEV-004, FR-MON-001 | US-015 | AT-028, AT-057 | B-DEVICE, A-SYNC | CR-09, CR-35 | Yes | Correct before the first slice |
| AR-22 | Medium | Yes | NFR-REL-002, FR-AGENT-004 | US-019, US-038 | AT-088, AT-103 | A-CONN, B-CLI | CR-10, CR-30, CR-42 | Partly | Correct before the function is built |
| AR-23 | Medium | Yes | FR-ORG-004, FR-AUD-002 | US-010, US-034 | AT-121 | B-STORE, B-JOBS, P-HOST | Architecture only | Yes | Correct before the first slice |
| AR-24 | Medium | Yes | FR-INV-002 | US-026 | AT-054 | A-INV, A-OS | CR-21, CR-36 | Partly | Correct before the function is built |
| AR-25 | Medium | Yes | FR-AUD-003, FR-AGENT-009 | US-034 | AT-074, AT-122 | B-RELEASE, B-AUDIT | CR-23 | Partly | Correct before the function is built |
| AR-26 | Medium | Yes | FR-IAM-003, NFR-SEC-005 | US-002 | AT-006, AT-083, AT-113 | B-IAM, B-HTTP | CR-03, CR-41 | **No** | Correct before the first slice |
| AR-27 | Medium | Yes | FR-ORG-004 | US-010 | AT-020, AT-107 | B-STORE, P-CI | Architecture only | Yes | Correct before the first slice |
| AR-28 | Low | Yes | FR-AGENT-011 | US-024 | AT-051 | A-LOCAL | Architecture only | Yes | Correct before the function is built |
| AR-29 | Low | Partly | FR-ORG-004, FR-AUD-001 | US-010 | AT-020 | B-STORE | Architecture only | Partly | Correct before the pilot |
| AR-30 | Low | Yes | NFR-PRIV-002, FR-AUD-002 | US-011, US-034 | AT-094 | P-HOST | Architecture only | Partly | Correct before the pilot |

Totals: 8 "Correct before the pilot"; 13 "Correct before the function is built"; 9 "Correct before the first slice". **AR-29 and AR-30** can wait until the pilot, but AR-30 needs requirement text (MR-41). For AR-29 the proposed solution "write the record after the answer" is rejected, because the record could be lost; equal work for all unknown identifiers is better.

## 6. Proposed tests

AT-101 to AT-122 (without AT-115) are linked in the correction proposal, AT-123 to AT-140 in `PHASE_02_MISSING_REQUIREMENTS.md` §8. No identifier is used twice.
