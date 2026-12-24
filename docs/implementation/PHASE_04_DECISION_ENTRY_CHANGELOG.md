# ClassGuard — Phase 04 Decision Entry Changelog

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Basis | Approval of D-36 to D-49 by the Product Owner; corrections "RA" of the final readiness audit that need no decision |
| Changes | 133, created automatically from the same script that changed the documents |

This list shows the old and the new text of every change. "Affected" names the requirements, tests, and decision records. `REQUIREMENTS_TRACEABILITY.md`, `ARCHITECTURE_REQUIREMENTS_MAPPING.md`, and the rows "Verification" and "Test" in `SRS.md` were created again by script from the column "Covers" of the tests; they have no single entries.

## 1. Changes for each decision

| Source | Changes |
|---|---|
| D-36 | CH-008, CH-015, CH-031, CH-032, CH-044, CH-047, CH-059, CH-067, CH-082, CH-086, CH-097, CH-098, CH-110, CH-119 |
| D-37 | CH-013, CH-014, CH-018, CH-021, CH-055, CH-079 |
| D-38 | CH-010, CH-011, CH-019, CH-028, CH-033, CH-060, CH-061, CH-062, CH-075, CH-122 |
| D-39 | CH-038, CH-039, CH-040, CH-054, CH-055, CH-071, CH-072, CH-074, CH-114, CH-118, CH-119, CH-122 |
| D-40 | CH-038, CH-039, CH-040, CH-053, CH-056, CH-071, CH-072, CH-074, CH-114, CH-122, CH-123, CH-124 |
| D-41 | CH-028, CH-057, CH-058, CH-076, CH-077, CH-080, CH-091, CH-109, CH-118 |
| D-42 | CH-007, CH-009, CH-028, CH-029, CH-048, CH-049, CH-050, CH-051, CH-052, CH-063, CH-064, CH-065, CH-066, CH-067, CH-077, CH-080, CH-083, CH-087, CH-089, CH-098, CH-106, CH-118, CH-119 |
| D-43 | CH-004, CH-013, CH-014, CH-018, CH-042, CH-055, CH-068, CH-069, CH-070, CH-079, CH-082, CH-086, CH-119 |
| D-44 | CH-005, CH-006, CH-017, CH-034, CH-038, CH-039, CH-040, CH-041, CH-045, CH-046, CH-071, CH-073, CH-074, CH-088, CH-089, CH-100, CH-107, CH-114, CH-115, CH-119, CH-124 |
| D-45 | CH-112, CH-114, CH-120 |
| D-47 | CH-012, CH-014, CH-030, CH-055, CH-077, CH-084, CH-090, CH-111, CH-118 |
| D-48 | CH-003, CH-004, CH-044, CH-082, CH-085, CH-099, CH-108, CH-129 |
| D-49 | CH-040, CH-055, CH-084, CH-114, CH-118 |
| RA-03 | CH-118 |
| RA-04 | CH-077, CH-078, CH-103, CH-116 |
| RA-05 | CH-049, CH-087, CH-102, CH-106 |
| RA-08 | CH-015, CH-018 |
| RA-10 | CH-019, CH-075 |
| RA-11 | CH-020 |
| RA-12 | CH-115, CH-116, CH-117, CH-118, CH-119, CH-120, CH-121 |
| RA-13 | CH-077, CH-081, CH-103 |
| RA-14 | CH-087 |
| RA-17 | CH-026, CH-027, CH-035, CH-093, CH-094, CH-095, CH-104, CH-105 |
| RA-18 | CH-025 |
| RA-21 | CH-016, CH-023, CH-024 |
| RA-22 | CH-022 |
| RA-24 | CH-085, CH-092 |
| RA-26 | CH-075 |
| RA-28 | CH-057, CH-076, CH-109 |
| RA-29 | CH-096, CH-127 |
| RA-30 | CH-075 |
| RA-31 | CH-101, CH-128, CH-130 |
| D-46 | No change of text: the four criteria were confirmed as they are |

## 2. Overview

| No. | Document | Section | Source | Affected |
|---|---|---|---|---|
| CH-001 | `SRS.md` | Header | D-36 to D-49 | Document |
| CH-002 | `SRS.md` | Header | D-36 to D-49 | Document |
| CH-003 | `SRS.md` | FR-IAM-001 — Sign in | D-48 | FR-IAM-001; AT-002; ADR-012 |
| CH-004 | `SRS.md` | FR-IAM-001 — Sign in | D-43, D-48 | FR-IAM-001/4 and /5; AT-002, AT-114; ADR-012 |
| CH-005 | `SRS.md` | FR-IAM-002 — Second factor | D-44 | FR-IAM-002; AT-004; ADR-011 |
| CH-006 | `SRS.md` | FR-IAM-002 — Second factor | D-44 | FR-IAM-002/4; AT-004 |
| CH-007 | `SRS.md` | FR-IAM-003 — Slowing of repeated failures | D-42 | FR-IAM-003; AT-113; ADR-010 |
| CH-008 | `SRS.md` | FR-IAM-003 — Slowing of repeated failures | D-36 | FR-IAM-003, FR-IAM-001/2; AT-002, AT-006, AT-113; ADR-014 |
| CH-009 | `SRS.md` | FR-IAM-003 — Slowing of repeated failures | D-42 | FR-IAM-003/6 to /8; AT-007, AT-008, AT-071, AT-112, AT-113; ADR-010 |
| CH-010 | `SRS.md` | FR-IAM-008 — Create the first Platform Operator | D-38 | FR-IAM-008; AT-100; ADR-005 |
| CH-011 | `SRS.md` | FR-IAM-008 — Create the first Platform Operator | D-38 | FR-IAM-008/4; AT-100 |
| CH-012 | `SRS.md` | FR-ORG-001 — Create and suspend an organization | D-47 | FR-ORG-001; AT-013; ADR-015 |
| CH-013 | `SRS.md` | FR-ORG-001 — Create and suspend an organization | D-37, D-43 | FR-ORG-001/4 and /5; AT-013 |
| CH-014 | `SRS.md` | FR-ORG-001 — Create and suspend an organization | D-37, D-43, D-47 | FR-ORG-001/5 and /6; AT-013; ADR-015 |
| CH-015 | `SRS.md` | 6.1 Common rules | D-36, RA-08 | NFR-SEC-005; AT-083; ADR-024 |
| CH-016 | `SRS.md` | 6.1 Common rules | RA-21 | FR-ADM-001; AT-075 |
| CH-017 | `SRS.md` | 6.1 Common rules | D-44 | FR-IAM-005; AT-004 |
| CH-018 | `SRS.md` | 6.1 Common rules | D-37, D-43, RA-08 | FR-IAM-001, FR-IAM-003, FR-ORG-001, FR-ORG-002; AT-002, AT-013, AT-114; ADR-024 |
| CH-019 | `SRS.md` | 6.2 Console: access and organization | D-38, RA-10 | FR-IAM-008/2 to /4; AT-011, AT-100 |
| CH-020 | `SRS.md` | 6.2 Console: access and organization | RA-11 | FR-IAM-007; AT-001, AT-011 |
| CH-021 | `SRS.md` | 6.2 Console: access and organization | D-37 | FR-ORG-001/5; AT-013 |
| CH-022 | `SRS.md` | 6.3 Console: devices, groups, policies, audit | RA-22 | FR-AGENT-001, FR-DEV-001; AT-035 |
| CH-023 | `SRS.md` | 6.3 Console: devices, groups, policies, audit | RA-21 | FR-MON-002; AT-058, AT-075 |
| CH-024 | `SRS.md` | 6.3 Console: devices, groups, policies, audit | RA-21 | FR-ADM-002/2; AT-052, AT-077 |
| CH-025 | `SRS.md` | 6.3 Console: devices, groups, policies, audit | RA-18 (part) | FR-AUD-003; AT-074 |
| CH-026 | `SRS.md` | 6.5 Agent | RA-17 | FR-DEV-002/1; AT-024 |
| CH-027 | `SRS.md` | 6.5 Agent | RA-17 | FR-AGENT-004 |
| CH-028 | `SRS.md` | 7.1 Logical entities | D-38, D-41, D-42 | FR-IAM-003, FR-IAM-008, FR-ORG-005; AT-021, AT-094, AT-100 |
| CH-029 | `SRS.md` | 7.4 Events to record | D-42 | FR-AUD-001; AT-070 |
| CH-030 | `SRS.md` | 7.5 Records for the creation of an organization | D-47 | FR-ORG-001/6, FR-AUD-001; AT-013, AT-070, AT-071; ADR-015 |
| CH-031 | `SRS.md` | 8. Non-functional requirements | D-36 | NFR-SEC-005; AT-083; ADR-014 |
| CH-032 | `SRS.md` | 8. Non-functional requirements | D-36 | NFR-SEC-005; AT-083 |
| CH-033 | `SRS.md` | FR-IAM-008 — Create the first Platform Operator | D-38 | FR-IAM-008; AT-100 |
| CH-034 | `SRS.md` | 6.2 Console: access and organization | D-44 | FR-IAM-002; AT-004 |
| CH-035 | `SRS.md` | FR-DEV-002 — Enroll a device | RA-17 | FR-DEV-002; AT-024 |
| CH-036 | `ACCEPTANCE_TESTS.md` | Header | D-36 to D-49 | Document |
| CH-037 | `ACCEPTANCE_TESTS.md` | Header | D-36 to D-49 | Document |
| CH-038 | `ACCEPTANCE_TESTS.md` | 2. First vertical slice | D-39, D-40, D-44 | Slice |
| CH-039 | `ACCEPTANCE_TESTS.md` | 2. First vertical slice | D-39, D-40, D-44 | FR-IAM-002/4, FR-IAM-007, FR-ORG-001, FR-ORG-002 |
| CH-040 | `ACCEPTANCE_TESTS.md` | 2. First vertical slice | D-39, D-40, D-44, D-49 | AT-004, AT-011, AT-012, AT-013, AT-016 |
| CH-041 | `ACCEPTANCE_TESTS.md` | 2. First vertical slice | D-44 | AT-004 |
| CH-042 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-43 | FR-IAM-001/4 |
| CH-043 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | Review (FR-AUD-001/3) | FR-IAM-001/3; AT-003 |
| CH-044 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-36, D-48 | FR-IAM-001/2 and /5 |
| CH-045 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-44 | FR-IAM-002/4 |
| CH-046 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-44 | FR-IAM-002/4 |
| CH-047 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-36 | FR-IAM-003/1 to /3 |
| CH-048 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42 | FR-IAM-003/7 |
| CH-049 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42, RA-05 | FR-IAM-003/7 |
| CH-050 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42 | FR-IAM-003/7 |
| CH-051 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42 | FR-IAM-003/6 |
| CH-052 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42 | FR-IAM-003/6 |
| CH-053 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-40 | FR-IAM-007/1 and /3 |
| CH-054 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-39 | FR-IAM-007/2 |
| CH-055 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-37, D-39, D-43, D-47, D-49 | FR-ORG-001/1 and /4 to /6 |
| CH-056 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-40 | FR-ORG-002/2 and /3 |
| CH-057 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-41, RA-28 | FR-ORG-005/1; SRS §7.1 |
| CH-058 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-41 | FR-ORG-005/1 |
| CH-059 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-36 | NFR-SEC-005 |
| CH-060 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-38 | FR-IAM-008/4 |
| CH-061 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-38 | FR-IAM-008/4 |
| CH-062 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-38 | FR-IAM-008/4 |
| CH-063 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42 | FR-IAM-003/6 |
| CH-064 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42 | FR-IAM-003/6 |
| CH-065 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42 | FR-IAM-003/6 to /8 |
| CH-066 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-42 | FR-IAM-003/6 to /8 |
| CH-067 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-36, D-42 | FR-IAM-003/5 to /8 |
| CH-068 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-43 | FR-IAM-001/4 |
| CH-069 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-43 | FR-IAM-001/4 |
| CH-070 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-43 | FR-IAM-001/4 |
| CH-071 | `USER_STORIES.md` | Header | D-39, D-40, D-44 | Document |
| CH-072 | `USER_STORIES.md` | Header | D-39, D-40 | US-006; AT-011, AT-012 |
| CH-073 | `MVP_DEFINITION.md` | 6. First vertical slice (VS-1) | D-44 | FR-IAM-002; AT-004 |
| CH-074 | `MVP_DEFINITION.md` | 12. Change control | D-39, D-40, D-44 | Slice |
| CH-075 | `DATABASE_ARCHITECTURE.md` | 3. Tenant isolation | D-38, RA-10, RA-26, RA-30 | ADR-005, ADR-023; AT-100, AT-107 |
| CH-076 | `DATABASE_ARCHITECTURE.md` | 3. Tenant isolation | D-41, RA-28 | FR-ORG-005; ADR-013; AT-021 |
| CH-077 | `DATABASE_ARCHITECTURE.md` | 3. Tenant isolation | D-41, D-42, D-47, RA-04, RA-13 | FR-ORG-004, FR-ORG-001/6; ADR-005, ADR-015; AT-013, AT-019, AT-107 |
| CH-078 | `DATABASE_ARCHITECTURE.md` | 3. Tenant isolation | RA-04 | ADR-005; AT-107 |
| CH-079 | `DATABASE_ARCHITECTURE.md` | 4. Rules for data | D-37, D-43 | FR-ORG-001/4 and /5; AT-013, AT-114 |
| CH-080 | `DATABASE_ARCHITECTURE.md` | 4. Rules for data | D-41, D-42 | FR-IAM-003; AT-021, AT-113 |
| CH-081 | `BACKEND_ARCHITECTURE.md` | 3. Request path | RA-13 | ADR-005; AT-107 |
| CH-082 | `BACKEND_ARCHITECTURE.md` | 4. Important rules by module | D-36, D-43, D-48 | FR-IAM-001, FR-IAM-003; AT-002, AT-006, AT-114 |
| CH-083 | `BACKEND_ARCHITECTURE.md` | 4. Important rules by module | D-42 | FR-IAM-003/6; AT-113 |
| CH-084 | `BACKEND_ARCHITECTURE.md` | 4. Important rules by module | D-47, D-49 | FR-ORG-001/6; AT-013 |
| CH-085 | `SECURITY_ARCHITECTURE.md` | 2. Users | D-48, RA-24 | FR-IAM-001/5, FR-ORG-002/3; ADR-012; AT-002, AT-016 |
| CH-086 | `SECURITY_ARCHITECTURE.md` | 2. Users | D-36, D-43 | FR-IAM-001/2 and /4, FR-IAM-003; AT-002, AT-006, AT-114 |
| CH-087 | `SECURITY_ARCHITECTURE.md` | 2. Users | RA-05, RA-14, D-42 | FR-IAM-004, NFR-SEC-006, FR-AUD-001/3; ADR-003, ADR-010; AT-071, AT-084, AT-101 |
| CH-088 | `SECURITY_ARCHITECTURE.md` | 2. Users | D-44 | FR-IAM-002/4; AT-004 |
| CH-089 | `SECURITY_ARCHITECTURE.md` | 2.1 Known browser | D-42, D-44 | FR-IAM-002/4, FR-IAM-003/6 to /8; ADR-010, ADR-011; AT-004, AT-008, AT-112, AT-113 |
| CH-090 | `SECURITY_ARCHITECTURE.md` | 9. Audit | D-47 | FR-ORG-001/6; ADR-015; AT-013 |
| CH-091 | `SECURITY_ARCHITECTURE.md` | 6. Keys and secrets | D-41 | NFR-SEC-003; AT-081 |
| CH-092 | `SECURITY_ARCHITECTURE.md` | 2. Users | RA-24 | FR-ORG-002/3; AT-016 |
| CH-093 | `COMMUNICATION_ARCHITECTURE.md` | 3. Connection | RA-17 | FR-DEV-002, FR-AGENT-003; ADR-008, ADR-009; AT-024, AT-025 |
| CH-094 | `COMMUNICATION_ARCHITECTURE.md` | 4. Enrollment | RA-17 | FR-DEV-002; AT-024 |
| CH-095 | `COMMUNICATION_ARCHITECTURE.md` | 3. Connection | RA-17 | D-32; ADR-008 |
| CH-096 | `SYSTEM_ARCHITECTURE.md` | 5. Components | RA-29 | FR-INV-001/4, FR-DEV-005; ADR-001 |
| CH-097 | `SYSTEM_ARCHITECTURE.md` | 6. Authentication and authorization | D-36 | FR-IAM-003; AT-006 |
| CH-098 | `THREAT_MODEL.md` | 3. Threats | D-36, D-42 | T-15 |
| CH-099 | `OBSERVABILITY_AND_OPERATIONS.md` | 2. Signals | D-48 | NFR-OBS-003; AT-098 |
| CH-100 | `DEPLOYMENT_ARCHITECTURE.md` | 4. Environments | D-44 | FR-IAM-002/4; AT-004 |
| CH-101 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-001: Modular monolith | RA-31 | ADR-001 |
| CH-102 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-003: React and TypeScript console, delivered by the server | RA-05 | NFR-SEC-006; AT-084 |
| CH-103 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-005: Shared tables with program checks and row-level security | RA-04, RA-13 | FR-ORG-004; AT-107 |
| CH-104 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-008: Device key in the TLS connection, stored as fingerprint | RA-17 | FR-DEV-002; AT-024 |
| CH-105 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-009: Separate names for console and agent, TLS ends in the server | RA-17 | FR-DEV-002; AT-025 |
| CH-106 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-010: Sessions stored on the server | D-42, RA-05 | FR-IAM-003/6 to /8; AT-007, AT-008, AT-113 |
| CH-107 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-011: Time-based codes first, passkeys next | D-44 | FR-IAM-002/4; AT-004 |
| CH-108 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-012: Argon2id for passwords | D-48 | FR-IAM-001/5; AT-002 |
| CH-109 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-013: Jobs inside the server with a database table | D-41, RA-28 | FR-ORG-005; AT-021 |
| CH-110 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-014: No separate cache; limits in memory | D-36 | FR-IAM-003, NFR-SEC-005; AT-006, AT-083, AT-113 |
| CH-111 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-015: Linked audit records per organization with an external anchor | D-47 | FR-ORG-001/6; AT-013 |
| CH-112 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-026: One repository with CI on GitHub | D-45 | NFR-MAINT-001; AT-086 |
| CH-113 | `ARCHITECTURE_DECISION_RECORDS.md` | Header | D-36 to D-49 | Document |
| CH-114 | `PHASE_04_IMPLEMENTATION_READINESS.md` | Header | D-39, D-40, D-44, D-45, D-49 | Document |
| CH-115 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | D-44, RA-12 | NFR-SEC-001; AT-080 |
| CH-116 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | RA-04, RA-12 | ADR-005; AT-107 |
| CH-117 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | RA-12 | AT-071 |
| CH-118 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | D-39, D-41, D-42, D-47, D-49, RA-03, RA-12 | FR-ORG-001, FR-IAM-003; AT-013, AT-019, AT-020, AT-107 |
| CH-119 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | D-36, D-39, D-42, D-43, D-44, RA-12 | FR-IAM-001 to FR-IAM-004, FR-IAM-007; AT-004, AT-012, AT-081, AT-084 |
| CH-120 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | D-45, RA-12 | NFR-MAINT-001, NFR-SEC-003, NFR-SEC-008; AT-086 |
| CH-121 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 3. Development environment | RA-12 | NFR-SEC-003, NFR-SEC-008; AT-086 |
| CH-122 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 6. First vertical slice | D-38, D-39, D-40 | AT-011, AT-013 |
| CH-123 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 6. First vertical slice | D-40 | AT-016 |
| CH-124 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 6. First vertical slice | D-40, D-44 | AT-004, AT-011 |
| CH-125 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 8. What prevents the start | D-36 to D-49 | Conditions |
| CH-126 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 8. What prevents the start | Task of 2026-12-24 | Conditions |
| CH-127 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 2. Server modules | RA-29 | ADR-001 |
| CH-128 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 2. Server modules | RA-31 | ADR-001 |
| CH-129 | `THREAT_MODEL.md` | 3. Threats | D-48 | T-22; ADR-012 |
| CH-130 | `BACKUP_RESTORE_SECURITY_REVIEW.md` | Header | RA-31 | ADR-023 |
| CH-131 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 1.1 Decisions for the start of the implementation | D-36 to D-49 | Register |
| CH-132 | `PRODUCT_OWNER_DECISION_REGISTER.md` | Header | D-36 to D-49 | Register |
| CH-133 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 4. History | D-36 to D-49 | Register |

## 3. Old and new texts

### `requirements/SRS.md`

**CH-001** — Header

Source: D-36 to D-49. Affected: Document.

Old:

```text
| Version | 1.1-draft |
```

New:

```text
| Version | 1.2-draft |
```

**CH-002** — Header

Source: D-36 to D-49. Affected: Document.

Old:

```text
corrections CR-01 to CR-44 (D-02): `APPROVED` by
```

New:

```text
corrections CR-01 to CR-44 (D-02), and the texts of D-36 to D-49: `APPROVED` by
```

**CH-003** — FR-IAM-001 — Sign in

Source: D-48. Affected: FR-IAM-001; AT-002; ADR-012.

Old:

```text
4. The system opens a session and records the event. |
| Alternative flow | Unknown organization,
```

New:

```text
4. The system opens a session and records the event. |
| Alternative flow | All password calculations are busy: 503 before the account is searched, but after the limits of FR-IAM-003. No password is checked, and no failure is counted. Unknown organization,
```

**CH-004** — FR-IAM-001 — Sign in

Source: D-43, D-48. Affected: FR-IAM-001/4 and /5; AT-002, AT-114; ADR-012.

Old:

```text
with an unknown organization, in the platform log. |
| Dependencies | NFR-SEC-001
```

New:

```text
with an unknown organization, in the platform log. For an unknown organization or account, or a wrong form, the record contains the reason, the network address, and a protected hash, **never the typed text,** because people sometimes type a password in the wrong field.<br>4. Capital and small letters in sign-in name and address make no difference (canonical form, §6.1).<br>5. If the server is overloaded, known and unknown accounts get the same 503. Such a request is not an attempt. |
| Dependencies | NFR-SEC-001
```

**CH-005** — FR-IAM-002 — Second factor

Source: D-44. Affected: FR-IAM-002; AT-004; ADR-011.

Old:

```text
In VS-1, a separate test build may omit this. A normal build has no such setting. |
```

New:

```text
Only a separate test build may omit this, for the foundation and VS-1. **It runs only in an isolated test environment.** The normal program, and therefore every production system, contains no way to omit the second factor. |
```

**CH-006** — FR-IAM-002 — Second factor

Source: D-44. Affected: FR-IAM-002/4; AT-004.

Old:

```text
3. A recovery code works once, and its use is recorded. |
| Dependencies | FR-IAM-001 |
```

New:

```text
3. A recovery code works once, and its use is recorded.<br>4. The normal program contains no code, setting, or command that opens a session without the second factor. The test build starts only with a database that is marked for tests and only on the own computer or a configured private address. The normal program refuses such a database. |
| Dependencies | FR-IAM-001 |
```

**CH-007** — FR-IAM-003 — Slowing of repeated failures

Source: D-42. Affected: FR-IAM-003; AT-113; ADR-010.

Old:

```text
It has its own count (5 in 15 minutes) and is not affected by (a), (b), or (c).<br>4. Unknown accounts
```

New:

```text
It has its own count (5 in 15 minutes) and is not affected by (a), (b), or (c). The 90 days count from the sign-in that made the browser known; later sign-ins do not extend them.<br>4. Its failures do not count for (a) to (c) while it is known. If it ends at its own limit, a waiting time of kind (a) starts at that moment for the account and the present address.<br>5. Attempts during a waiting time are refused without checking the password, are not counted, and do not extend it. After its end, counting starts again.<br>6. The server ends a known browser at the events in criterion 6. The browser is then unknown until the next complete sign-in with password and second factor.<br>7. Unknown accounts
```

**CH-008** — FR-IAM-003 — Slowing of repeated failures

Source: D-36. Affected: FR-IAM-003, FR-IAM-001/2; AT-002, AT-006, AT-113; ADR-014.

Old:

```text
| Alternative flow | A correct password during the waiting time is also refused, with the same neutral message, except
```

New:

```text
| Alternative flow | Every password step that is refused because of its credentials, the state of the account, or a reached limit gets 401 with the same body. The answer of the second-factor step is `OPEN` (§6.1). The answer does not name a waiting time. A correct password during the waiting time is also refused in this way, except
```

**CH-009** — FR-IAM-003 — Slowing of repeated failures

Source: D-42. Affected: FR-IAM-003/6 to /8; AT-007, AT-008, AT-071, AT-112, AT-113; ADR-010.

Old:

```text
and unknown accounts behave the same. |
| Dependencies | FR-IAM-001, NFR-SEC-005 |
```

New:

```text
and unknown accounts behave the same.<br>6. A known browser ends on the server after 90 days; when the password is changed or reset; when the second factor is replaced or reset; when a recovery is completed (for operators: already when the server command starts it); and when its own limit is reached (suspicious activity). Every end before the 90 days is recorded with its reason. An ended value is treated like no value, and no answer shows the difference.<br>7. Sign-out ends the session on the server but keeps the known browser. The value alone opens no session and replaces neither password nor second factor.<br>8. The value cannot be read by page scripts, is stored on the server only as a hash, and never appears in addresses, logs, or audit records. |
| Dependencies | FR-IAM-001, NFR-SEC-005 |
```

**CH-010** — FR-IAM-008 — Create the first Platform Operator

Source: D-38. Affected: FR-IAM-008; AT-100; ADR-005.

Old:

```text
2. The system creates a single-use link, valid for 1 hour.<br>3. The person sets password and second factor. |
```

New:

```text
2. The system creates the operator account in the state "not completed" and a single-use link, valid for 1 hour.<br>3. The person opens the link and sets password and second factor. This completes the account. |
```

**CH-011** — FR-IAM-008 — Create the first Platform Operator

Source: D-38. Affected: FR-IAM-008/4; AT-100.

Old:

```text
and each use of the command is recorded. |
```

New:

```text
and each use of the command is recorded.<br>4. The link completes only the account that the server command created, or set back in a recovery. It never creates an account. |
```

**CH-012** — FR-ORG-001 — Create and suspend an organization

Source: D-47. Affected: FR-ORG-001; AT-013; ADR-015.

Old:

```text
and the contact for recovery.<br>2. The system creates the organization and an owner invitation. |
```

New:

```text
and the contact for recovery.<br>2. The system creates the organization, an owner invitation, and the audit records (§7.5) in one step. |
```

**CH-013** — FR-ORG-001 — Create and suspend an organization

Source: D-37, D-43. Affected: FR-ORG-001/4 and /5; AT-013.

Old:

```text
The sign-in name is unique on the platform and cannot be changed in the MVP; a duplicate gives 409 to the operator only.
```

New:

```text
The sign-in name follows the canonical form in §6.1, is unique on the platform, and can never be changed. A duplicate gives 409 to the operator only; a wrong form gives 422.
```

**CH-014** — FR-ORG-001 — Create and suspend an organization

Source: D-37, D-43, D-47. Affected: FR-ORG-001/5 and /6; AT-013; ADR-015.

Old:

```text
4. Two organizations can have the same display name but never the same sign-in name. |
```

New:

```text
4. Two organizations can have the same display name but never the same sign-in name.<br>5. A sign-in name outside the canonical form is refused, and no operation changes an existing one.<br>6. The creation is recorded once in the log of the organization and once in the platform log, with the fields of §7.5 and without secrets. If one record cannot be stored, nothing is created. |
```

**CH-015** — 6.1 Common rules

Source: D-36, RA-08. Affected: NFR-SEC-005; AT-083; ADR-024.

Old:

```text
404 unknown or foreign, 422 invalid value with field name, 429 limit reached with waiting time, 503 overloaded with waiting time.
```

New:

```text
404 unknown or foreign, 413 too large, 422 invalid value with field name, 429 limit reached with waiting time, 500 unexpected error, 503 overloaded with waiting time. **Exception:** a reached sign-in limit gives 401, not 429 (FR-IAM-003).
```

**CH-016** — 6.1 Common rules

Source: RA-21. Affected: FR-ADM-001; AT-075.

Old:

```text
- **Lists** return `items` and `nextCursor`,
```

New:

```text
- **Lists** return `items`, `nextCursor`, and `serverTime`,
```

**CH-017** — 6.1 Common rules

Source: D-44. Affected: FR-IAM-005; AT-004.

Old:

```text
otherwise 403 with code `verification_required`.
```

New:

```text
otherwise 403 with code `verification_required`. Only the separate test build does not check this (FR-IAM-002/4).
```

**CH-018** — 6.1 Common rules

Source: D-37, D-43, RA-08. Affected: FR-IAM-001, FR-IAM-003, FR-ORG-001, FR-ORG-002; AT-002, AT-013, AT-114; ADR-024.

Old:

```text
(no text; added)
```

New:

```text
**Canonical form of sign-in name and e-mail address.** This is the only rule; every other place refers to it.

| Rule | Sign-in name of the organization | E-mail address |
|---|---|---|
| Conversion | `A` to `Z` become `a` to `z` | `A` to `Z` become `a` to `z` |
| No other conversion | Other characters, also similar letters of other alphabets and spaces, are refused and never replaced | Other characters stay as they are |
| Permitted form after conversion | 3 to 40 characters from `a` to `z`, `0` to `9`, and `-`; `-` not at the beginning or end | Valid e-mail address |
| Unique | On the platform | Within one organization; among operators |
| Change | Never | — |

The conversion does not depend on the language settings of server or browser. The canonical form is used for storing, uniqueness, search at sign-in, counting of failures, invitations, and audit records about known organizations and accounts. A wrong form gives 422 when an organization is created, and the neutral 401 at sign-in. The **display name** of an organization is a free text, is never converted, and is never used for sign-in.

**Error codes**

| Status | Code | Meaning |
|---|---|---|
| 400 | `malformed` | Message cannot be read or has an unknown field |
| 401 | `sign_in_refused` | Every refused password step; second-factor step `OPEN` |
| 401 | `session_ended` | No valid session |
| 401 | `credential_refused` | Device credential or enrollment token refused |
| 401 | `link_refused` | Setup, invitation, reset, or recovery link refused |
| 403 | `permission_missing`, `verification_required`, `origin_refused`, `organization_suspended` (agent only) | Not permitted |
| 404 | `not_found` | Unknown or foreign |
| 409 | `old_revision`, `already_exists`, `state_conflict` | The additional errors in the tables below |
| 413 | `too_large` | Request too large |
| 415 | `unsupported_type` | Not JSON |
| 422 | `invalid_value` | With `field` |
| 429 | `limit_reached` | With waiting time |
| 500 | `unexpected` | With `requestId` |
| 503 | `overloaded` | With waiting time |

**`OPEN`:** the effect of a suspension on open console sessions (RA-08), and whether D-36 also applies to the second-factor step.
```

**CH-019** — 6.2 Console: access and organization

Source: D-38, RA-10. Affected: FR-IAM-008/2 to /4; AT-011, AT-100.

Old:

```text
| `nextStep`; same neutral answers and limits | — | FR-IAM-001, FR-IAM-003 |
```

New:

```text
| `nextStep`; same neutral answers and limits | — | FR-IAM-001, FR-IAM-003 |
| POST `/api/v1/operator-setup/complete` | Platform Operator with an account that is not completed | Setup link | — | `token`, `password` (new account: chosen now; recovery: the present one) | `nextStep` | 401 `link_refused` | FR-IAM-008 |
```

**CH-020** — 6.2 Console: access and organization

Source: RA-11. Affected: FR-IAM-007; AT-001, AT-011.

Old:

```text
| — | — | `user`, `role`, `permissions`, `notices` | — | FR-IAM-007 |
```

New:

```text
| — | — | `user`, `organization` (`id`, `name`, `signInName`; empty for operators), `role` (`platform_operator`, `owner`, `it_administrator`, `read_only_operator`), `permissions`, `sessionEndsAt`, `notices` | — | FR-IAM-007 |
```

**CH-021** — 6.2 Console: access and organization

Source: D-37. Affected: FR-ORG-001/5; AT-013.

Old:

```text
| `id`, `invitationLink` (once) | 409 sign-in name already used |
```

New:

```text
| `id`, `invitationLink` (once) | 409 sign-in name already used; 422 wrong form |
```

**CH-022** — 6.3 Console: devices, groups, policies, audit

Source: RA-22. Affected: FR-AGENT-001, FR-DEV-001; AT-035.

Old:

```text
| `id`, `token` (once), `expiresAt` for each |
```

New:

```text
| `id`, `token` (once), `expiresAt` for each; `agentAddress` |
```

**CH-023** — 6.3 Console: devices, groups, policies, audit

Source: RA-21. Affected: FR-MON-002; AT-058, AT-075.

Old:

```text
| `id`, `name`, `os`, `connection`, `lastSeen`, `state`, `agentVersion` | — | FR-ADM-001, FR-MON-002 |
```

New:

```text
| `id`, `name`, `os`, `connection` (`online`, `offline`, `never_connected`, `checking`), `stale`, `lastSeen`, `state`, `agentVersion` | — | FR-ADM-001, FR-MON-002 |
```

**CH-024** — 6.3 Console: devices, groups, policies, audit

Source: RA-21. Affected: FR-ADM-002/2; AT-052, AT-077.

Old:

```text
| — | facts, health, `ownership`, groups,
```

New:

```text
| — | all fields of the list; facts and health with collection time, `ownership`, groups,
```

**CH-025** — 6.3 Console: devices, groups, policies, audit

Source: RA-18 (part). Affected: FR-AUD-003; AT-074.

Old:

```text
| `time`, `actor`, `action`, `target`, `result`, `address`, `chainValue` |
```

New:

```text
| `id`, `time`, `actor`, `action` (one fixed code for each event in §7.4), `target`, `result`, `address`, `chainValue` |
```

**CH-026** — 6.5 Agent

Source: RA-17. Affected: FR-DEV-002/1; AT-024.

Old:

```text
| `deviceId`, credential, `expiresAt` | 401 for every bad token |
```

New:

```text
| `deviceId`, `fingerprint` of the accepted key, `expiresAt`. The credential itself is the key of the device and is never sent. | 401 for every bad token |
```

**CH-027** — 6.5 Agent

Source: RA-17. Affected: FR-AGENT-004.

Old:

```text
| credential, `expiresAt`; the same new key
```

New:

```text
| `fingerprint`, `expiresAt`; the same new key
```

**CH-028** — 7.1 Logical entities

Source: D-38, D-41, D-42. Affected: FR-IAM-003, FR-IAM-008, FR-ORG-005; AT-021, AT-094, AT-100.

Old:

```text
| KnownBrowser | Own failure count at sign-in | hash, account, expiry | belongs to a user | Organization | S | 90 days |
```

New:

```text
| KnownBrowser | Own failure count at sign-in | hash, account, start, expiry | belongs to a user or operator | Organization; platform for operators | S | 90 days; deleted earlier when it ends (FR-IAM-003/6) |
| SignInFailure | Counting of failed sign-ins | protected hash of sign-in name and address, network address, time, kind (password, second factor, start of a waiting time with the limit that caused it), known browser if any | refers to no account, also counts unknown ones | Platform | P | 24 hours |
| OperatorSetupLink | Completion of an operator account | hash, account, expiry, state | belongs to an operator | Platform | S | Valid for 1 hour; time until deletion is `OPEN` (`PHASE_04_FINAL_READINESS_AUDIT.md` §10.2, question 9) |
```

**CH-029** — 7.4 Events to record

Source: D-42. Affected: FR-AUD-001; AT-070.

Old:

```text
second-factor registration, password reset
```

New:

```text
second-factor registration, end of a known browser before its time (with reason), password reset
```

**CH-030** — 7.5 Records for the creation of an organization

Source: D-47. Affected: FR-ORG-001/6, FR-AUD-001; AT-013, AT-070, AT-071; ADR-015.

Old:

```text
(no text; added)
```

New:

```text
### 7.5 Records for the creation of an organization

One creation gives exactly one record in **both** logs, in the same step as the organization itself (D-47).

| Field | Log of the organization | Platform log |
|---|---|---|
| Identity of the record, server time, request number | Yes | Yes, with the same request number |
| Actor (operator by identity and name), network address | Yes | Yes |
| Action `organization.created`, result | Yes | Yes |
| Target: identity and sign-in name of the organization | Yes | Yes |
| Display name | Yes | — |
| Invitation: identity, address of the first owner, role, end | Yes | Only its identity |
| Recovery contact recorded (yes or no) | Yes | — |
| Chain value | Own chain | Own chain |

**Never in either record:** the invitation link, its token or hash, the content of the recovery contact (only "recorded: yes"), passwords, session values, known-browser values, and the text of the request.

The first invitation is part of this record and gets no separate "user invited" record. A refused creation, for example because of a used sign-in name, is recorded only in the platform log, because no organization exists.
```

**CH-031** — 8. Non-functional requirements

Source: D-36. Affected: NFR-SEC-005; AT-083; ADR-014.

Old:

```text
Sign-in: FR-IAM-003. Enrollment:
```

New:

```text
Sign-in: FR-IAM-003, with 401 instead of 429. Enrollment:
```

**CH-032** — 8. Non-functional requirements

Source: D-36. Affected: NFR-SEC-005; AT-083.

Old:

```text
| Requests above a limit receive 429 with a waiting time. Limits
```

New:

```text
| Requests above a limit, except at sign-in, receive 429 with a waiting time. Limits
```

**CH-033** — FR-IAM-008 — Create the first Platform Operator

Source: D-38. Affected: FR-IAM-008; AT-100.

Old:

```text
the command needs an explicit recovery option, and the event is recorded. |
```

New:

```text
the command needs an explicit recovery option, and the event is recorded. The option sets the existing account back to "not completed," ends its sessions and known browsers, and creates a new link for a new second factor. Whether it also replaces a forgotten password is `OPEN` (PA-50, question 15). |
```

**CH-034** — 6.2 Console: access and organization

Source: D-44. Affected: FR-IAM-002; AT-004.

Old:

```text
`none` only in the separate test build of VS-1)
```

New:

```text
`none` only in the separate test build of the foundation and VS-1)
```

**CH-035** — FR-DEV-002 — Enroll a device

Source: RA-17. Affected: FR-DEV-002; AT-024.

Old:

```text
and returns a credential.<br>
```

New:

```text
and accepts the key as the credential of this device.<br>
```

### `requirements/ACCEPTANCE_TESTS.md`

**CH-036** — Header

Source: D-36 to D-49. Affected: Document.

Old:

```text
| Version | 1.1-draft, 2026-12-24 |
```

New:

```text
| Version | 1.2-draft, 2026-12-24 |
```

**CH-037** — Header

Source: D-36 to D-49. Affected: Document.

Old:

```text
`APPROVED` (D-02). The tests in §4
```

New:

```text
`APPROVED` (D-02). Changes from D-36 to D-49 are entered. The tests in §4
```

**CH-038** — 2. First vertical slice

Source: D-39, D-40, D-44. Affected: Slice.

Old:

```text
when these 35 tests **and**
```

New:

```text
when these 41 tests **and**
```

**CH-039** — 2. First vertical slice

Source: D-39, D-40, D-44. Affected: FR-IAM-002/4, FR-IAM-007, FR-ORG-001, FR-ORG-002.

Old:

```text
AT-001, AT-002, AT-003, AT-006, AT-007, AT-019, AT-020,
```

New:

```text
AT-001, AT-002, AT-003, AT-004 (part), AT-006, AT-007, AT-011 (part), AT-012, AT-013, AT-016 (part), AT-019, AT-020, AT-021 (part),
```

**CH-040** — 2. First vertical slice

Source: D-39, D-40, D-44, D-49. Affected: AT-004, AT-011, AT-012, AT-013, AT-016.

Old:

```text
**Gap in the approved list:** the slice builds invitations, but AT-013 and AT-016 are not in the list of D-33. Proposal: add AT-013 and the part of AT-016 about links and passwords. `PROPOSED`
```

New:

```text
**Stages of the added tests (D-39, D-40, D-41, D-44, D-49)**

| Test | M1 (foundation) | Slice | Later |
|---|---|---|---|
| AT-004 | The normal program contains no way around the second factor; the test build starts only with a test database and a private address | Runs in every build | The rest, with the second factor |
| AT-011 | — | All existing routes with Platform Operator, Owner, and without a session; the operator reads no device or user data. Grows from M2 to M5. | IT Administrator, Read-only Operator, later routes |
| AT-012 | Complete | Runs in every build | Runs in every build |
| AT-013 | Inside the server, without a route | M2: complete through the route, with 409 and 422 | — |
| AT-021 | Deletion of failed sign-ins after 24 hours | Runs in every build | All other data |
| AT-016 | — | M2: link used twice; link after 72 hours; short and common password | Link after cancellation |
```

**CH-041** — 2. First vertical slice

Source: D-44. Affected: AT-004.

Old:

```text
The second factor is missing only in a separate test build.
```

New:

```text
The second factor is missing only in a separate test build that runs in an isolated test environment.
```

**CH-042** — 3. Acceptance tests

Source: D-43. Affected: FR-IAM-001/4.

Old:

```text
| AT-001 | Yes | E2E | FR-IAM-001/1 | Sign in with a valid account. |
```

New:

```text
| AT-001 | Yes | E2E | FR-IAM-001/1, FR-IAM-001/4 | Sign in with a valid account; repeat with capital letters in name and address. |
```

**CH-043** — 3. Acceptance tests

Source: Review (FR-AUD-001/3). Affected: FR-IAM-001/3; AT-003.

Old:

```text
| Read the audit log after 001 and 002. | One record for each attempt; no password in it. |
```

New:

```text
| Read the audit log after 001 and 002. Type a password as organization and as address. | One record for each attempt; no password and no typed text of an unknown organization or account in it. |
```

**CH-044** — 3. Acceptance tests

Source: D-36, D-48. Affected: FR-IAM-001/2 and /5.

Old:

```text
| AT-002 | Yes | API | FR-IAM-001/2 | Sign in with unknown organization, wrong password, unknown address, disabled user, and user of a suspended organization. | Five identical answers: same status code, same text; equal work. |
```

New:

```text
| AT-002 | Yes | API | FR-IAM-001/2, FR-IAM-001/5 | Sign in with unknown organization, wrong password, unknown address, disabled user, and user of a suspended organization. Repeat while all password calculations are busy. | Five identical answers: 401 with the same body; equal work. When busy: five identical 503; no failure is counted. A blocked address gets 401 and keeps no calculation busy. |
```

**CH-045** — 3. Acceptance tests

Source: D-44. Affected: FR-IAM-002/4.

Old:

```text
| AT-004 | — | Security | FR-IAM-002/1 |
```

New:

```text
| AT-004 | Part | Security | FR-IAM-002/1, FR-IAM-002/4 |
```

**CH-046** — 3. Acceptance tests

Source: D-44. Affected: FR-IAM-002/4.

Old:

```text
Search a normal build for a setting that omits the factor. | All are refused. No such setting exists. |
```

New:

```text
Search the normal program for code, settings, and commands that omit the factor. Start the test build with a public address and with a normal database; start the normal program with a test database. | All are refused. Nothing of this kind exists. All three starts are refused. |
```

**CH-047** — 3. Acceptance tests

Source: D-36. Affected: FR-IAM-003/1 to /3.

Old:

```text
| Refused, then accepted; the waiting time is recorded. |
```

New:

```text
| The refusal is the same 401 as for a wrong password and names no waiting time; then accepted. The waiting time is recorded. |
```

**CH-048** — 3. Acceptance tests

Source: D-42. Affected: FR-IAM-003/7.

Old:

```text
| AT-007 | Yes | API | FR-IAM-004/1, FR-IAM-004/2 |
```

New:

```text
| AT-007 | Yes | API | FR-IAM-004/1, FR-IAM-004/2, FR-IAM-003/7 |
```

**CH-049** — 3. Acceptance tests

Source: D-42, RA-05. Affected: FR-IAM-003/7.

Old:

```text
and after 12 hours (controlled clock). |
```

New:

```text
and after 12 hours (controlled clock). Call a route with only the known-browser cookie, and with the session cookies of a user and an operator together. |
```

**CH-050** — 3. Acceptance tests

Source: D-42. Affected: FR-IAM-003/7.

Old:

```text
| 401 in all three cases. |
```

New:

```text
| 401 in all cases. The known browser alone opens no session; with both session cookies, both sessions end. |
```

**CH-051** — 3. Acceptance tests

Source: D-42. Affected: FR-IAM-003/6.

Old:

```text
| AT-008 | — | Integration | FR-IAM-004/3, FR-IAM-009/2 |
```

New:

```text
| AT-008 | — | Integration | FR-IAM-004/3, FR-IAM-009/2, FR-IAM-003/6 |
```

**CH-052** — 3. Acceptance tests

Source: D-42. Affected: FR-IAM-003/6.

Old:

```text
| All sessions end. |
```

New:

```text
| All sessions end. In all three cases, every known browser of the account has ended on the server, with a record. |
```

**CH-053** — 3. Acceptance tests

Source: D-40. Affected: FR-IAM-007/1 and /3.

Old:

```text
| AT-011 | — | Authorization |
```

New:

```text
| AT-011 | Part | Authorization |
```

**CH-054** — 3. Acceptance tests

Source: D-39. Affected: FR-IAM-007/2.

Old:

```text
| AT-012 | — |
```

New:

```text
| AT-012 | Yes |
```

**CH-055** — 3. Acceptance tests

Source: D-37, D-39, D-43, D-47, D-49. Affected: FR-ORG-001/1 and /4 to /6.

Old:

```text
| AT-013 | — | Integration | FR-ORG-001/1, FR-ORG-001/4 | Create an organization; create a second one with the same display name, then one with the same sign-in name. | Exactly one open owner invitation exists for each; the equal display name is accepted; the equal sign-in name gives 409. |
```

New:

```text
| AT-013 | Yes | Integration | FR-ORG-001/1, FR-ORG-001/4, FR-ORG-001/5, FR-ORG-001/6 | Create an organization; create a second one with the same display name, then one with the same sign-in name, also in capital letters. Try names with 2 and 41 characters, a wrong character, and `-` at the beginning or end. Try to change a name. Force a failure of each audit record. M1: inside the server; M2: also through the route. | Exactly one open owner invitation exists for each; the equal display name is accepted; the equal sign-in name and every wrong form are refused; no operation changes a name. Each creation has one record in each log with the fields of SRS §7.5 and no secret; each refused one has one record in the platform log. After a forced failure, nothing exists. M2: 409 for the equal name, 422 for a wrong form. |
```

**CH-056** — 3. Acceptance tests

Source: D-40. Affected: FR-ORG-002/2 and /3.

Old:

```text
| AT-016 | — | Security |
```

New:

```text
| AT-016 | Part | Security |
```

**CH-057** — 3. Acceptance tests

Source: D-41, RA-28. Affected: FR-ORG-005/1; SRS §7.1.

Old:

```text
| Create old data, run the daily job twice (controlled clock). |
```

New:

```text
| Create old data, also failed sign-ins older than 24 hours and other platform data; run the daily job twice (controlled clock). |
```

**CH-058** — 3. Acceptance tests

Source: D-41. Affected: FR-ORG-005/1.

Old:

```text
| AT-021 | — | Integration |
```

New:

```text
| AT-021 | Part | Integration |
```

**CH-059** — 3. Acceptance tests

Source: D-36. Affected: NFR-SEC-005.

Old:

```text
| AT-083 | — | Security | NFR-SEC-005 | Exceed each limit;
```

New:

```text
| AT-083 | — | Security | NFR-SEC-005 | Exceed each limit except sign-in (AT-006, AT-113);
```

**CH-060** — 3. Acceptance tests

Source: D-38. Affected: FR-IAM-008/4.

Old:

```text
| AT-100 | Yes | Security | FR-IAM-008/1, FR-IAM-008/2, FR-IAM-008/3 |
```

New:

```text
| AT-100 | Yes | Security | FR-IAM-008/1, FR-IAM-008/2, FR-IAM-008/3, FR-IAM-008/4 |
```

**CH-061** — 3. Acceptance tests

Source: D-38. Affected: FR-IAM-008/4.

Old:

```text
call all interfaces to create an operator; use a link twice and after 1 hour.
```

New:

```text
call all interfaces to create an operator; complete the account of the command; send an additional field with another account; use an invented token; use a link twice and after 1 hour.
```

**CH-062** — 3. Acceptance tests

Source: D-38. Affected: FR-IAM-008/4.

Old:

```text
No default account; no interface;
```

New:

```text
No default account; no interface; only the account of the command is completed, and no account is created;
```

**CH-063** — 3. Acceptance tests

Source: D-42. Affected: FR-IAM-003/6.

Old:

```text
| AT-112 | — | Security | FR-IAM-006/1,
```

New:

```text
| AT-112 | — | Security | FR-IAM-003/6, FR-IAM-006/1,
```

**CH-064** — 3. Acceptance tests

Source: D-42. Affected: FR-IAM-003/6.

Old:

```text
the outage starts the waiting time again. Completing
```

New:

```text
the outage starts the waiting time again. After a completed recovery, earlier known browsers of the account have ended. Completing
```

**CH-065** — 3. Acceptance tests

Source: D-42. Affected: FR-IAM-003/6 to /8.

Old:

```text
| AT-113 | Yes | Security | FR-IAM-003/4, FR-IAM-003/5 |
```

New:

```text
| AT-113 | Yes | Security | FR-IAM-003/4, FR-IAM-003/5, FR-IAM-003/6, FR-IAM-003/7, FR-IAM-003/8 |
```

**CH-066** — 3. Acceptance tests

Source: D-42. Affected: FR-IAM-003/6 to /8.

Old:

```text
make mistakes from a shared address. |
```

New:

```text
make mistakes from a shared address. Sign out and sign in again from the known browser during a limit; reach the limit of the known browser; use it after 90 days (controlled clock); search cookies, database, and logs for its value. |
```

**CH-067** — 3. Acceptance tests

Source: D-36, D-42. Affected: FR-IAM-003/5 to /8.

Old:

```text
the unknown account behaves the same. |
```

New:

```text
the unknown account behaves the same. All refusals of the password step are the same 401. The known browser works after sign-out; it has ended after its own limit, with a record and its reason, and 90 days after it became known, also with regular sign-ins; an ended value never works again; its value is found only in the protected cookie. |
```

**CH-068** — 3. Acceptance tests

Source: D-43. Affected: FR-IAM-001/4.

Old:

```text
| AT-114 | Yes | Isolation | FR-ORG-001/4, FR-ORG-002/4, FR-IAM-001/2 |
```

New:

```text
| AT-114 | Yes | Isolation | FR-ORG-001/4, FR-ORG-002/4, FR-IAM-001/2, FR-IAM-001/4 |
```

**CH-069** — 3. Acceptance tests

Source: D-43. Affected: FR-IAM-001/4.

Old:

```text
Sign in with an unknown organization, and as operator. |
```

New:

```text
Sign in with an unknown organization, with capital letters in name and address, and as operator. |
```

**CH-070** — 3. Acceptance tests

Source: D-43. Affected: FR-IAM-001/4.

Old:

```text
| Both work separately; nobody learns
```

New:

```text
| Both work separately, also with capital letters; nobody learns
```

### `requirements/USER_STORIES.md`

**CH-071** — Header

Source: D-39, D-40, D-44. Affected: Document.

Old:

```text
VS-1 marks follow D-33.
```

New:

```text
VS-1 marks follow D-33, D-39, D-40, and D-44.
```

**CH-072** — Header

Source: D-39, D-40. Affected: US-006; AT-011, AT-012.

Old:

```text
so that roles are more than hidden buttons. | FR-IAM-007 | — |
```

New:

```text
so that roles are more than hidden buttons. | FR-IAM-007 | Yes (part) |
```

### `product/MVP_DEFINITION.md`

**CH-073** — 6. First vertical slice (VS-1)

Source: D-44. Affected: FR-IAM-002; AT-004.

Old:

```text
no second factor (separate test build only),
```

New:

```text
no second factor (only in a separate test build in an isolated test environment, D-44),
```

**CH-074** — 12. Change control

Source: D-39, D-40, D-44. Affected: Slice.

Old:

```text
| Copy detection and automatic correction of settings
```

New:

```text
| AT-012 and AT-013 belong to the foundation; parts of AT-004, AT-011, AT-016, and AT-021 to the slice; TLS belongs to the foundation | D-39, D-40, D-41, D-44, 2026-12-24 | The foundation and the slice become slightly larger |
| Copy detection and automatic correction of settings
```

### `architecture/DATABASE_ARCHITECTURE.md`

**CH-075** — 3. Tenant isolation

Source: D-38, RA-10, RA-26, RA-30. Affected: ADR-005, ADR-023; AT-100, AT-107.

Old:

```text
only the needed column rights |
```

New:

```text
only the needed column rights, and the right to create in the separate schema of the lookups |
| Operator command | Server command for the first operator and its recovery | Only operator accounts, setup links, end of operator sessions and known browsers, platform audit |
| Restore check | Checks and reconciliation after a restore, while the service is closed | Read all data; apply ended access again; add audit records. Exact list before the pilot. |
```

**CH-076** — 3. Tenant isolation

Source: D-41, RA-28. Affected: FR-ORG-005; ADR-013; AT-021.

Old:

```text
| Deletes expired data, one organization at a time; adds the audit record about it |
```

New:

```text
| Deletes expired data, one organization at a time, and in one more run the platform data (failed sign-ins, operator sessions, setup links, platform audit records); adds the audit record about it |
```

**CH-077** — 3. Tenant isolation

Source: D-41, D-42, D-47, RA-04, RA-13. Affected: FR-ORG-004, FR-ORG-001/6; ADR-005, ADR-015; AT-013, AT-019, AT-107.

Old:

```text
It opens only these tables, **never customer rows**. Every table is listed with its context and exact rights.
```

New:

```text
It opens only these tables, **never customer rows**.

**The only ways to open an organization context:**

1. a valid session,
2. the lookup at sign-in,
3. a valid invitation, reset, or recovery link,
4. an accepted device key,
5. a valid enrollment token,
6. a job or the retention run, for one organization after the other,
7. an operator route with `org.manage`, only for the organization that is named in the route.

**Creating an organization** uses way 7: the server generates the identity, opens the context of this new organization, and writes organization, owner invitation, state of the audit chain, and audit record. In the same transaction it changes to the platform context and writes the platform record (SRS §7.5). **Lock order for every transaction:** data rows first, then chains of organizations by ascending identity, the platform chain last.

**Rights for the tables of the foundation (M1).** R = read, A = add, C = change, D = delete. Everything not listed is refused. Nobody has `TRUNCATE`.

| Data | Context | Application | Retention | Operator command |
|---|---|---|---|---|
| Organization | Organization | R A C, but the sign-in name can only be added | R | — |
| User | Organization | R A C | R D | — |
| Session, known browser of a user | Organization | R A C D | R D | — |
| Invitation | Organization | R A C | R D | — |
| Audit records of an organization | Organization | R A | R A D | — |
| State of the organization's chain | Organization | R A C | R C | — |
| Failed sign-in | Platform | R A | R D | — |
| Operator account | Platform | R C | R | R A C |
| Operator session, known browser of an operator | Platform | R A C D | R D | R D |
| Operator setup link | Platform | R C | R D | R A C |
| Platform audit records | Platform | R A | R A D | R A |
| State of the platform chain | Platform | R C | R C | R C |
| Jobs | Platform | R C | R C | — |
| Structure version, test mark | Both | R | R | R |

The tables of the slice are added to this list when they are built.
```

**CH-078** — 3. Tenant isolation

Source: RA-04. Affected: ADR-005; AT-107.

Old:

```text
| Lookup by | Used for |
|---|---|
| Sign-in name of the organization and address | Sign-in |
| Identifiers of all organizations | Jobs, retention, release stages; no names |
| Hash of a session | Each console request |
| Fingerprint of a device key, also a replaced one | Each agent request; copy detection |
| Hash of an enrollment token | Enrollment |
| Hash of an invitation, reset link, or recovery link | Use of the link |
| Hash of a known browser | Failure count |
| Unknown identifier | Only to record a foreign-access attempt (FR-ORG-004/3); runs for every unknown identifier, and the record is written after the answer |
| Identifier, display name, sign-in name, state, device count | List of organizations, only with `org.manage` |
| Totals per organization | Operations view; no names of devices or users |
```

New:

```text
| Lookup by | Used for | Returns |
|---|---|---|
| Sign-in name of the organization and address | Sign-in | Identity and state of the organization; identity, state, and password hash of the account |
| Identifiers of all organizations | Jobs, retention, release stages; no names | Identities |
| Hash of a session | Each console request | Organization, account, times |
| Fingerprint of a device key, also a replaced one | Each agent request; copy detection | Organization, device, state, end, "replaced" yes or no |
| Hash of an enrollment token | Enrollment | Organization, token, state, end |
| Hash of an invitation, reset link, or recovery link | Use of the link | Organization, link, state, end |
| Hash of a known browser | Failure count | Account, end |
| Unknown identifier | Only to record a foreign-access attempt (FR-ORG-004/3); runs for every unknown identifier, and the record is written after the answer | "Exists elsewhere" yes or no. **Open** (`PHASE_04_FINAL_READINESS_AUDIT.md` §10.2, question 13): which log records it |
| Identifier, display name, sign-in name, state, device count | List of organizations, only with `org.manage` | These five values |
| Totals per organization | Operations view; no names of devices or users | Numbers only |
```

**CH-079** — 4. Rules for data

Source: D-37, D-43. Affected: FR-ORG-001/4 and /5; AT-013, AT-114.

Old:

```text
E-mail addresses are unique only within an organization (D-05). Display names may be duplicated.
```

New:

```text
E-mail addresses are unique only within an organization (D-05). Both are stored and compared only in the canonical form of SRS §6.1 (D-37, D-43). The sign-in name never changes. Display names may be duplicated.
```

**CH-080** — 4. Rules for data

Source: D-41, D-42. Affected: FR-IAM-003; AT-021, AT-113.

Old:

```text
- Parallel changes use `revision`.
```

New:

```text
- A failed sign-in stores a hash of sign-in name and address that is made with a key outside the database, so that addresses cannot be guessed from it. It is deleted after 24 hours by the daily run (D-41).
- Every account has its own value for a known browser. The hash also contains the canonical sign-in name and address (for operators a fixed mark and the address). It can therefore be checked before the account is searched, and a value has no effect for another account.
- Parallel changes use `revision`.
```

### `architecture/BACKEND_ARCHITECTURE.md`

**CH-081** — 3. Request path

Source: RA-13. Affected: ADR-005; AT-107.

Old:

```text
4. **Transaction:** B-STORE opens a transaction limited to one organization (`DATABASE_ARCHITECTURE.md` §3).
```

New:

```text
4. **Transaction:** B-STORE opens a transaction limited to one organization or to the platform. The seven permitted ways and the creation of an organization are in `DATABASE_ARCHITECTURE.md` §3.
```

**CH-082** — 4. Important rules by module

Source: D-36, D-43, D-48. Affected: FR-IAM-001, FR-IAM-003; AT-002, AT-006, AT-114.

Old:

```text
Neutral refusal with equal work for unknown organizations and accounts. Failures
```

New:

```text
Sign-in name and address are first brought into the canonical form of SRS §6.1, by one common function. Every refused password step gets the same 401 (D-36); the answer of the second-factor step is `OPEN`. **Order:** first the limits; if one is reached and no valid known browser is presented, 401 without a calculation; its audit record is written after the answer, and only then is the organization searched to choose the log. Then a free place for the password calculation is taken, **before** the account is searched; if none is free, everybody gets 503 (D-48). Then account and password are checked with equal work. Failures
```

**CH-083** — 4. Important rules by module

Source: D-42. Affected: FR-IAM-003/6; AT-113.

Old:

```text
a known browser has its own count; the
```

New:

```text
a known browser has its own count and ends at the events in `SECURITY_ARCHITECTURE.md` §2.1; the
```

**CH-084** — 4. Important rules by module

Source: D-47, D-49. Affected: FR-ORG-001/6; AT-013.

Old:

```text
| B-ORG | Suspension is checked
```

New:

```text
| B-ORG | Creates organization, owner invitation, and both audit records in one transaction (D-47). The function works without a route, so that AT-013 can run in M1 (D-49). In M1, suspension is checked only at sign-in; its effect on open sessions is `OPEN` (RA-08). The present plan depends on this answer: suspension is checked
```

### `architecture/SECURITY_ARCHITECTURE.md`

**CH-085** — 2. Users

Source: D-48, RA-24. Affected: FR-IAM-001/5, FR-ORG-002/3; ADR-012; AT-002, AT-016.

Old:

```text
so sign-in cannot exhaust memory. In Spring
```

New:

```text
so sign-in cannot exhaust memory. If all four stay busy for 2 seconds (starting value, not measured), the answer is 503, equal for known and unknown accounts (D-48). The list of common passwords is a file with a fixed version that is delivered with the server. In Spring
```

**CH-086** — 2. Users

Source: D-36, D-43. Affected: FR-IAM-001/2 and /4, FR-IAM-003; AT-002, AT-006, AT-114.

Old:

```text
Operators use a separate route. All refusals are equal and need equal work. |
```

New:

```text
Operators use a separate route. All refusals of the password step are the same 401 (D-36); the second-factor step is `OPEN`. Refusals because of credentials or the state of the account need equal work. At a reached limit, the 401 is given before any password calculation, equally for known and unknown accounts, so that a blocked attacker cannot keep the calculations busy. Canonical form: SRS §6.1 (D-43). |
```

**CH-087** — 2. Users

Source: RA-05, RA-14, D-42. Affected: FR-IAM-004, NFR-SEC-006, FR-AUD-001/3; ADR-003, ADR-010; AT-071, AT-084, AT-101.

Old:

```text
| Forged requests | SameSite cookie, and changes are accepted only from the own origin |
```

New:

```text
| Cookies | `__Host-cg_user` for users, `__Host-cg_operator` for operators, `__Host-cg_browser` for the known browser. All: Secure, HttpOnly, SameSite=Strict, path `/`, no domain. A new sign-in ends an earlier session of either kind in this browser on the server. If both session cookies arrive, both sessions end, both cookies are removed, and the answer is 401 `session_ended`. Sign-in routes never use a session cookie as proof, and the rule for two cookies does not apply to them. Each earlier session is ended in a transaction of its own organization or of the platform. |
| Forged requests | SameSite cookie. Every changing request of the console, also sign-in, needs an `Origin` that is exactly the console address; a missing or different one is refused with 403. Only JSON is accepted; other types get 415. |
| Secrets in links | The secret of an invitation, setup, reset, or recovery link stands only after `#`. The page removes it from the address before any request, keeps it only in memory, and sends it only in a message body. |
| Response headers | Only HTTPS (HSTS), no guessing of content types, no embedding in other pages, referrer only to the own address, no storing of API answers, and a content policy that permits only own scripts and styles |
```

**CH-088** — 2. Users

Source: D-44. Affected: FR-IAM-002/4; AT-004.

Old:

```text
| VS-1 without second factor | Only in a separate test build. A normal build has no setting that switches it off (finding F-10). |
```

New:

```text
| Without second factor | Only in the separate test build (§2.2). Production has no way around the second factor. |
```

**CH-089** — 2.1 Known browser

Source: D-42, D-44. Affected: FR-IAM-002/4, FR-IAM-003/6 to /8; ADR-010, ADR-011; AT-004, AT-008, AT-112, AT-113.

Old:

```text
## 3. Devices
```

New:

```text
### 2.1 Known browser

A known browser only gets an own failure count, so that an attacker cannot lock out the real user (D-23, D-42). **It is not a sign-in and not a replacement for the second factor.**

| Topic | Rule |
|---|---|
| Creation | After a complete sign-in with password and second factor |
| Value | At least 128 random bits in the cookie `__Host-cg_browser`; valid for 90 days |
| Server | Stores only a hash, bound to the account. Several accounts in one browser have independent values in the same cookie. An ended value is never registered again. |
| Decision | Only the record on the server counts. Without a valid record, the cookie has no effect. |
| Later complete sign-in | Creates a new value for this account and deletes its earlier record in this browser. **The end does not change:** 90 days after the browser became known. |
| Sign-out | The session ends on the server; the known browser stays |
| Password changed or reset | All known browsers of the account end when the new password is set |
| Second factor replaced or reset | All end when the change takes effect |
| Recovery completed | All end; for operators already when the server command starts the recovery |
| Suspicious activity: the own limit of 5 failures in 15 minutes is reached | This known browser ends. At that moment a waiting time of 15 minutes starts for the account and the present address. |
| Effect of an end | The record is deleted on the server at once, and the end is recorded with its reason. The browser is treated like every unknown one. |
| New check | Only the next complete sign-in, with password and second factor, makes the browser known again |
| Never | In an address, a log, an audit record, or readable by page scripts |

In the separate test build, a complete sign-in is the password step alone.

### 2.2 Separate test build

The foundation and the slice have no second factor yet. Therefore a separate program exists only for tests (D-44).

| Rule | Check |
|---|---|
| The normal program contains no code, setting, or command that omits the second factor | AT-004 in every build |
| The bypass is an own build part, and its file name contains `insecure-test` | The local test command, from M2 also CI, refuses it in a release |
| It starts only with a database that has the test mark. The administrator sets the mark once at the setup; all accounts can only read it. A database without a mark is a normal one. | AT-004 |
| The normal program and its commands refuse a database with this mark. The test build contains its own versions of the commands for migration, retention, and operator, which accept only a database with the mark. | AT-004 |
| It listens only on the own computer or on one configured private address, never on all addresses or a public one | AT-004 |
| The test network has no path from the internet, also no forwarding. The program cannot detect this, so it is a rule for the person who runs it. | Review |
| Only invented data and own test devices; it shows a permanent warning | Review |

Until the second factor is built, no normal program can open a session. Production is therefore impossible before that point.

## 3. Devices
```

**CH-090** — 9. Audit

Source: D-47. Affected: FR-ORG-001/6; ADR-015; AT-013.

Old:

```text
- Retention and restore write a record
```

New:

```text
- The creation of an organization is recorded in its own chain and in the platform chain, in one transaction. Fields and excluded secrets: SRS §7.5 (D-47).
- Retention and restore write a record
```

**CH-091** — 6. Keys and secrets

Source: D-41. Affected: NFR-SEC-003; AT-081.

Old:

```text
| Database access | One secret
```

New:

```text
| Key for the hashes of failed sign-ins | File on the server, readable only by the service | New key; the counts start again |
| Database access | One secret
```

**CH-092** — 2. Users

Source: RA-24. Affected: FR-ORG-002/3; AT-016.

Old:

```text
| Second factor | Time-based code
```

New:

```text
| Password rules | FR-ORG-002/3 holds wherever a password is set: invitation, operator setup, change, reset, recovery. |
| Second factor | Time-based code
```

### `architecture/COMMUNICATION_ARCHITECTURE.md`

**CH-093** — 3. Connection

Source: RA-17. Affected: FR-DEV-002, FR-AGENT-003; ADR-008, ADR-009; AT-024, AT-025.

Old:

```text
(no text; added)
```

New:

```text
 **TLS accepts any self-made P-256 certificate, and this alone gives no permission.** The fingerprint is the SHA-256 value of the public key. There are three kinds of sign-in: a session (console), a known device key (agent), and enrollment (unknown key together with a valid token). Only the enrollment route accepts an unknown key.
```

**CH-094** — 4. Enrollment

Source: RA-17. Affected: FR-DEV-002; AT-024.

Old:

```text
S-->>A: device identity, expiry
```

New:

```text
S-->>A: device identity, fingerprint, expiry
```

**CH-095** — 3. Connection

Source: RA-17. Affected: D-32; ADR-008.

Old:

```text
The trial must be repeated with 4.2.1.
```

New:

```text
The trial must be repeated with 4.2.1, including enrollment with an unknown key.
```

### `architecture/SYSTEM_ARCHITECTURE.md`

**CH-096** — 5. Components

Source: RA-29. Affected: FR-INV-001/4, FR-DEV-005; ADR-001.

Old:

```text
B-TASK and B-RELEASE become own modules when updates are built.
```

New:

```text
B-TASK becomes an own module with the first task type, and B-RELEASE when updates are built.
```

**CH-097** — 6. Authentication and authorization

Source: D-36. Affected: FR-IAM-003; AT-006.

Old:

```text
S-->>C: same neutral refusal
```

New:

```text
S-->>C: always the same 401
```

### `architecture/THREAT_MODEL.md`

**CH-098** — 3. Threats

Source: D-36, D-42. Affected: T-15.

Old:

```text
| AT-004, AT-006, AT-016, AT-113 |
```

New:

```text
| AT-002, AT-004, AT-006, AT-008, AT-016, AT-113 |
```

### `architecture/OBSERVABILITY_AND_OPERATIONS.md`

**CH-099** — 2. Signals

Source: D-48. Affected: NFR-OBS-003; AT-098.

Old:

```text
| Online devices, failed sign-ins,
```

New:

```text
| Online devices, failed sign-ins, sign-ins refused because of overload,
```

### `architecture/DEPLOYMENT_ARCHITECTURE.md`

**CH-100** — 4. Environments

Source: D-44. Affected: FR-IAM-002/4; AT-004.

Old:

```text
| CI | Automatic tests with a temporary database | Invented |
```

New:

```text
| Separate test build without second factor | Only the own computer or a closed test network; own database with a test mark; never reachable from the internet (D-44) | Invented |
| CI | Automatic tests with a temporary database | Invented |
```

### `architecture/ARCHITECTURE_DECISION_RECORDS.md`

**CH-101** — ADR-001: Modular monolith

Source: RA-31. Affected: ADR-001.

Old:

```text
The MVP has seven modules (D-34) and a design target
```

New:

```text
The MVP starts with seven modules (D-34); tasks and releases are added when they are built. It has a design target
```

**CH-102** — ADR-003: React and TypeScript console, delivered by the server

Source: RA-05. Affected: NFR-SEC-006; AT-084.

Old:

```text
| Security | Package supply chain; strict content policy needed; the server delivers the files with fixed security headers
```

New:

```text
| Security | Package supply chain; strict content policy needed; the server delivers the files with fixed security headers. The headers are listed in `SECURITY_ARCHITECTURE.md` §2.
```

**CH-103** — ADR-005: Shared tables with program checks and row-level security

Source: RA-04, RA-13. Affected: FR-ORG-004; AT-107.

Old:

```text
| Rationale | Separate databases multiply migrations and backups. Program checks alone have no second line. Work without an organization has its own platform context. A database administrator creates the accounts once. The context is set only inside a transaction, and CI compares accounts, functions, views, and rights with a list (AR-06, AR-27).
```

New:

```text
| Rationale | Separate databases multiply migrations and backups. Program checks alone have no second line. Work without an organization has its own platform context. A database administrator creates the accounts once. The context is set only inside a transaction, and CI compares accounts, functions, views, and rights with a list (AR-06, AR-27). The permitted ways to open an organization context and the rights for each table are listed in `DATABASE_ARCHITECTURE.md` §3.
```

**CH-104** — ADR-008: Device key in the TLS connection, stored as fingerprint

Source: RA-17. Affected: FR-DEV-002; AT-024.

Old:

```text
| Security | Strong proof on each connection; check on every request
```

New:

```text
| Security | Strong proof on each connection; check on every request. TLS accepts unknown keys without giving any permission; only enrollment with a token uses them.
```

**CH-105** — ADR-009: Separate names for console and agent, TLS ends in the server

Source: RA-17. Affected: FR-DEV-002; AT-025.

Old:

```text
| Security | Connection name and request name must match (strict check in Tomcat). In addition, each route checks the kind of sign-in, because a resumed connection can avoid the name check.
```

New:

```text
| Security | Connection name and request name must match (strict check in Tomcat). In addition, each route checks the kind of sign-in, because a resumed connection can avoid the name check. Three kinds of sign-in exist: session, known device key, enrollment.
```

**CH-106** — ADR-010: Sessions stored on the server

Source: D-42, RA-05. Affected: FR-IAM-003/6 to /8; AT-007, AT-008, AT-113.

Old:

```text
| Security | No long-lived token to steal
```

New:

```text
| Security | No long-lived token to steal. Separate cookies for users, operators, and known browsers. A known browser is a record on the server, can be ended there at any time, and gives no access (D-42).
```

**CH-107** — ADR-011: Time-based codes first, passkeys next

Source: D-44. Affected: FR-IAM-002/4; AT-004.

Old:

```text
| Security | Weaker than passkeys; repeated use is blocked
```

New:

```text
| Security | Weaker than passkeys; repeated use is blocked. Only a separate test build in an isolated environment works without the second factor (D-44).
```

**CH-108** — ADR-012: Argon2id for passwords

Source: D-48. Affected: FR-IAM-001/5; AT-002.

Old:

```text
| Security | Limit on parallel calculations needed
```

New:

```text
| Security | Limit on parallel calculations needed. If all places are busy, the answer is 503 for everyone, before the account is searched (D-48).
```

**CH-109** — ADR-013: Jobs inside the server with a database table

Source: D-41, RA-28. Affected: FR-ORG-005; AT-021.

Old:

```text
| Rationale | The load is very small. Spring starts the jobs, and a lock in the database prevents double runs. Jobs run per organization. Retention is a separate program with its own account (AR-23).
```

New:

```text
| Rationale | The load is very small. Spring starts the jobs, and a lock in the database prevents double runs. Jobs run per organization. Retention is a separate program with its own account (AR-23). One more retention run deletes platform data, among them failed sign-ins after 24 hours (D-41).
```

**CH-110** — ADR-014: No separate cache; limits in memory

Source: D-36. Affected: FR-IAM-003, NFR-SEC-005; AT-006, AT-083, AT-113.

Old:

```text
| Security | Sign-in failures are in the database and survive a restart
```

New:

```text
| Security | Sign-in failures are in the database and survive a restart. A reached sign-in limit gives the same 401 as every refused sign-in; other limits give 429 (D-36).
```

**CH-111** — ADR-015: Linked audit records per organization with an external anchor

Source: D-47. Affected: FR-ORG-001/6; AT-013.

Old:

```text
| Rationale | Good protection without a paid service. The daily check compares with all outside values. Refusals are written in an own transaction after the refused one has ended (AR-15, AR-16).
```

New:

```text
| Rationale | Good protection without a paid service. The daily check compares with all outside values. Refusals are written in an own transaction after the refused one has ended (AR-15, AR-16). The creation of an organization is written in both chains in one transaction, always locked in the same order (D-47).
```

**CH-112** — ADR-026: One repository with CI on GitHub

Source: D-45. Affected: NFR-MAINT-001; AT-086.

Old:

```text
| Rationale | Protocol, server, and agent change together.
```

New:

```text
| Rationale | Protocol, server, and agent change together. Until M2, one local command runs all tests and scans. CI on GitHub starts with M2, after separate permission to push (D-45).
```

**CH-113** — Header

Source: D-36 to D-49. Affected: Document.

Old:

```text
| Version | 1.1-draft, 2026-12-24 |
```

New:

```text
| Version | 1.2-draft, 2026-12-24 |
```

### `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`

**CH-114** — Header

Source: D-39, D-40, D-44, D-45, D-49. Affected: Document.

Old:

```text
Content of M1 and of the slice (§1, §6): `APPROVED` (D-33).
```

New:

```text
Content of M1 and of the slice (§1, §6): `APPROVED` (D-33, extended by D-39, D-40, D-44, D-45, and D-49).
```

**CH-115** — 1. First milestone (M1): foundation

Source: D-44, RA-12. Affected: NFR-SEC-001; AT-080.

Old:

```text
| 1 | Server start | One program, one build, module check | Starts and stops cleanly; AT-086 (part) |
```

New:

```text
| 1 | Server start | One program, one build, module check; TLS with a local test authority | Starts and stops cleanly; AT-080, AT-086 (part) |
```

**CH-116** — 1. First milestone (M1): foundation

Source: RA-04, RA-12. Affected: ADR-005; AT-107.

Old:

```text
(application, migration, retention, function owner); organization and platform context | The application account cannot change tables or bypass row rules (AT-107, part) |
```

New:

```text
(application, migration, retention, operator command, function owner); organization and platform context | Checked with one test table; AT-107 (part) is finished after part 7. The setup can set the test mark. |
```

**CH-117** — 1. First milestone (M1): foundation

Source: RA-12. Affected: AT-071.

Old:

```text
| Structured, with request number; no secrets | AT-071 (part) |
```

New:

```text
| Structured, with request number; no secrets | AT-071 (part), finished after part 8 |
```

**CH-118** — 1. First milestone (M1): foundation

Source: D-39, D-41, D-42, D-47, D-49, RA-03, RA-12. Affected: FR-ORG-001, FR-IAM-003; AT-013, AT-019, AT-020, AT-107.

Old:

```text
| Organization, user, session, audit; forced row rules; relations contain the organization | AT-019, AT-020 (part) |
```

New:

```text
| Organization, user, session, known browser, invitation, operator account, session, and setup link, failed sign-in, both audit chains, jobs, structure version; forced row rules; relations contain the organization; creation of an organization inside the server | AT-013 (without a route), AT-019, AT-020 (database part), AT-107 (part) |
```

**CH-119** — 1. First milestone (M1): foundation

Source: D-36, D-39, D-42, D-43, D-44, RA-12. Affected: FR-IAM-001 to FR-IAM-004, FR-IAM-007; AT-004, AT-012, AT-081, AT-084.

Old:

```text
limits; sign-out; protection against forged requests | AT-001 to AT-003 (API only), AT-006, AT-007, AT-101, AT-113 |
```

New:

```text
operator sign-in (account created directly in the test data); limits; known browser; canonical form; sign-out; protection against forged requests; permission check for every route; separate test build; daily deletion of failed sign-ins (own program and account) | AT-001 to AT-003 (API only; AT-001 ends with `GET /api/v1/me`), AT-004 (build part), AT-006, AT-007, AT-012, AT-021 (part), AT-081 (part), AT-084 (API part), AT-101, AT-113 |
```

**CH-120** — 1. First milestone (M1): foundation

Source: D-45, RA-12. Affected: NFR-MAINT-001, NFR-SEC-003, NFR-SEC-008; AT-086.

Old:

```text
| 9 | Automated tests | §5 | One command runs everything |
```

New:

```text
| 9 | Automated tests | §5, with scans for secrets and weak dependencies. **CI on GitHub starts only with M2, after separate permission to push (D-45).** | One local command runs everything; AT-086 (local) |
```

**CH-121** — 3. Development environment

Source: RA-12. Affected: NFR-SEC-003, NFR-SEC-008; AT-086.

Old:

```text
| Module check | ArchUnit 1.5.1 | — | Independent of Spring |
```

New:

```text
| Module check | ArchUnit 1.5.1 | — | Independent of Spring |
| Scans for secrets and weak dependencies | Not chosen yet | — | Chosen in part 9 with a written reason (§7) |
```

**CH-122** — 6. First vertical slice

Source: D-38, D-39, D-40. Affected: AT-011, AT-013.

Old:

```text
| 1. Operator creates an organization | FR-IAM-008, FR-ORG-001 | AT-100, AT-132 | CR-01, PA-15 |
```

New:

```text
| 1. Operator creates an organization | FR-IAM-008, FR-ORG-001, FR-IAM-007 | AT-011 (part), AT-013, AT-100, AT-132 | CR-01, PA-15 |
```

**CH-123** — 6. First vertical slice

Source: D-40. Affected: AT-016.

Old:

```text
| AT-001 to AT-003, AT-006, AT-007, AT-113, AT-114 | CR-01, CR-03, CR-07, CR-24 |
```

New:

```text
| AT-001 to AT-003, AT-006, AT-007, AT-016 (part), AT-113, AT-114 | CR-01, CR-03, CR-07, CR-24 |
```

**CH-124** — 6. First vertical slice

Source: D-40, D-44. Affected: AT-004, AT-011.

Old:

```text
so it runs **only on the developer's own devices**.
```

New:

```text
so it runs **only on the developer's own devices in an isolated test environment** (`SECURITY_ARCHITECTURE.md` §2.2). AT-011 (part) grows with every step that adds a route.
```

**CH-125** — 8. What prevents the start

Source: D-36 to D-49. Affected: Conditions.

Old:

```text
| 1 | Decisions on MVP, technology, and direction | **Done:** 18 decisions `APPROVED` |
```

New:

```text
| 1 | Decisions on MVP, technology, direction, and foundation | **Done:** 32 decisions `APPROVED` |
```

**CH-126** — 8. What prevents the start

Source: Task of 2026-12-24. Affected: Conditions.

Old:

```text
| **Done once;** the corrections after it were checked only by the author and by script (report §5) |
```

New:

```text
| See `PHASE_04_FINAL_READINESS_AUDIT_V2.md` |
```

**CH-127** — 2. Server modules

Source: RA-29. Affected: ADR-001.

Old:

```text
**Missing in the suggestion:** tasks and agent releases (B-TASK, B-RELEASE). They are added when updates are built.
```

New:

```text
**Missing in the suggestion:** tasks and agent releases (B-TASK, B-RELEASE). Tasks are added with the first task type, releases when updates are built.
```

**CH-128** — 2. Server modules

Source: RA-31. Affected: ADR-001.

Old:

```text
| B-STORE, B-JOBS, B-OPS, B-HTTP (basis) | M1 |
```

New:

```text
| B-STORE, B-JOBS, B-OPS, B-CLI, B-HTTP (basis) | M1 |
```

### `architecture/THREAT_MODEL.md`

**CH-129** — 3. Threats

Source: D-48. Affected: T-22; ADR-012.

Old:

```text
| Large network attacks; more than 100 devices were not tested |
```

New:

```text
| Large network attacks; sign-ins from very many addresses can still cause 503 for everyone; more than 100 devices were not tested |
```

### `architecture/BACKUP_RESTORE_SECURITY_REVIEW.md`

**CH-130** — Header

Source: RA-31. Affected: ADR-023.

Old:

```text
| Status | `PROPOSED`; the method is not approved (D-06, D-22, D-31) and not implemented |
```

New:

```text
| Status | Method (D-06) and target (D-22): `APPROVED` on 2026-12-24, after this review. D-31 and the detailed procedure: `PROPOSED`. Not implemented. The text below is unchanged. |
```

### `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

**CH-131** — 1.1 Decisions for the start of the implementation

Source: D-36 to D-49. Affected: Register.

Old:

```text
### 1.1 Initial decisions for the start of the implementation

Given by the Product Owner on 2026-12-24 after the final readiness audit. **`INITIAL DECISION`** means: the direction is decided, but the exact text is **not yet entered** in requirements, tests, or architecture. Exact texts and effects: `docs/implementation/PHASE_04_DECISION_UPDATE_REPORT.md`.

| ID | Question | Decision | Status |
|---|---|---|---|
| D-36 | What does a refused sign-in answer when a limit is reached? | Always the same neutral 401. The internal limits stay. | `INITIAL DECISION` |
| D-37 | Which form does the sign-in name of an organization have? | `a` to `z`, `0` to `9`, `-`; 3 to 40 characters; it can never be changed | `INITIAL DECISION` |
| D-38 | How is the first operator account completed? | Only an account that the server command created can be completed, with a token for one use and a limited time | `INITIAL DECISION` |
| D-39 | Which tests are added to the foundation? | AT-012 and AT-013 | `INITIAL DECISION` |
| D-40 | Which tests are added to the first slice? | The needed parts of AT-011 and AT-016 | `INITIAL DECISION` |

The numbers D-36 to D-40 are new; they only name the decisions. The texts for PA-11, PA-14, PA-15, and PA-31 are **`REVIEW REQUIRED`** and not approved.
```

New:

```text
### 1.1 Decisions for the start of the implementation

D-36 to D-40 were initial decisions first. The Product Owner approved them with their conditions on 2026-12-24, together with nine recommendations (D-41 to D-49). The old and new texts are in `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md`.

| ID | Question | Decision | Status | Entered in |
|---|---|---|---|---|
| D-36 | What does a refused sign-in answer when a limit is reached? | Always the same neutral 401. The internal limits stay. | `APPROVED` | FR-IAM-001, FR-IAM-003, NFR-SEC-005, ADR-014 |
| D-37 | Which form does the sign-in name of an organization have? | `a` to `z`, `0` to `9`, `-`; 3 to 40 characters; it can never be changed | `APPROVED` | FR-ORG-001, SRS §6.1 |
| D-38 | How is the first operator account completed? | Only an account that the server command created can be completed, with a token for one use and a limited time | `APPROVED` | FR-IAM-008, SRS §6.2 |
| D-39 | Which tests are added to the foundation? | AT-012 and AT-013 | `APPROVED` | Test plan §2, readiness plan §1 |
| D-40 | Which tests are added to the first slice? | The needed parts of AT-011 and AT-016 | `APPROVED` | Test plan §2, readiness plan §6 |
| D-41 | How long are failed sign-ins kept? | 24 hours | `APPROVED` | SRS §7.1, ADR-013 |
| D-42 | When does a known browser end? | After 90 days or a password change; not at sign-out. **Conditions:** it can be ended on the server; safe cookie and storage; sign-out ends the session; rules for suspicious activity, reset of the second factor, and recovery. The 90 days are not extended by later sign-ins. | `APPROVED` | FR-IAM-003, `SECURITY_ARCHITECTURE.md` §2.1 |
| D-43 | How are capital letters and `-` treated? | No difference between capital and small letters in address and sign-in name; `-` not at the beginning or end. **Condition:** one canonical rule | `APPROVED` | SRS §6.1 |
| D-44 | Is there a separate test build without the second factor, and does TLS belong to the foundation? | Yes to both. **Condition:** only in an isolated test environment; no way around the second factor in production | `APPROVED` | FR-IAM-002, `SECURITY_ARCHITECTURE.md` §2.2 |
| D-45 | When does CI on GitHub start? | With M2, after separate permission to push | `APPROVED` | Readiness plan §1, ADR-026 |
| D-46 | Are FR-IAM-003/4 and /5, FR-ORG-001/4, and FR-ORG-002/4 confirmed? | Yes | `APPROVED` | SRS (no change of text) |
| D-47 | Which log records the creation of an organization? | The log of the organization and the platform log. **Condition:** defined fields, no secrets | `APPROVED` | SRS §7.5, ADR-015 |
| D-48 | What does sign-in answer when the server is overloaded? | 503, equal for everyone | `APPROVED` | FR-IAM-001, ADR-012 |
| D-49 | How does AT-013 run in the foundation? | Inside the server without a route; the answer 409 is checked in M2 | `APPROVED` | AT-013, readiness plan §1 |

**`REVIEW REQUIRED`, not approved:** the texts for PA-11, PA-14, PA-15, and PA-31. **`OPEN`:** RA-08 (effect of a suspension on open sessions) and the points in `docs/implementation/PHASE_04_FINAL_READINESS_AUDIT_V2.md` §3.
```

**CH-132** — Header

Source: D-36 to D-49. Affected: Register.

Old:

```text
18 `APPROVED` on 2026-12-24; 5 more are initial decisions (§1.1); the others are not decided. |
```

New:

```text
32 `APPROVED` on 2026-12-24 (18 in §1, 14 in §1.1); the others are not decided. |
```

**CH-133** — 4. History

Source: D-36 to D-49. Affected: Register.

Old:

```text
D-35 to D-40 were added on 2026-12-24.
```

New:

```text
D-35 to D-49 were added on 2026-12-24.
```

## 4. Part 2: decisions D-50 to D-60

Added on 2026-12-24 after the answers to the ten rules. 86 changes, CH-134 to CH-219, created by the script that changed the documents. Sections 1 to 3 are unchanged.

| No. | Document | Section | Source | Affected |
|---|---|---|---|---|
| CH-134 | `SRS.md` | Header | Review K-3 | Header |
| CH-135 | `SRS.md` | FR-IAM-001 — Sign in | D-52 | FR-IAM-001/5; AT-002; ADR-012, ADR-014 |
| CH-136 | `SRS.md` | FR-IAM-001 — Sign in | D-54, D-60 | FR-IAM-001/3; AT-003; ADR-015 |
| CH-137 | `SRS.md` | FR-IAM-001 — Sign in | D-52, D-58 | FR-IAM-001/5, /6; AT-002; ADR-012 |
| CH-138 | `SRS.md` | FR-IAM-003 — Slowing of repeated failures | D-50 | FR-IAM-003/4, /6; AT-113 |
| CH-139 | `SRS.md` | FR-IAM-003 — Slowing of repeated failures | D-57 | FR-IAM-003/6; AT-113 |
| CH-140 | `SRS.md` | FR-IAM-003 — Slowing of repeated failures | D-52 | FR-IAM-003/4; AT-113 |
| CH-141 | `SRS.md` | FR-IAM-004 — Sign-out and session expiry | D-55 | FR-IAM-004/4; AT-007; ADR-010 |
| CH-142 | `SRS.md` | FR-IAM-008 — Create the first Platform Operator | D-57 | FR-IAM-008; AT-100 |
| CH-143 | `SRS.md` | FR-IAM-008 — Create the first Platform Operator | D-57 | FR-IAM-008; AT-100; PA-50 |
| CH-144 | `SRS.md` | FR-IAM-008 — Create the first Platform Operator | D-38, D-57 | FR-IAM-008/4; AT-100 |
| CH-145 | `SRS.md` | 6.2 Console: access and organization | D-57 | FR-IAM-008; ADR-024 |
| CH-146 | `SRS.md` | 6.1 Common rules | D-52 | FR-IAM-001/5, /6; ADR-024 |
| CH-147 | `SRS.md` | 6.1 Common rules | D-52 | FR-IAM-001/5, /6; AT-002 |
| CH-148 | `SRS.md` | 6.1 Common rules | D-60 | FR-IAM-001/3 |
| CH-149 | `SRS.md` | 7.1 Logical entities | D-53 | FR-ORG-005/1; AT-021; ADR-013 |
| CH-150 | `SRS.md` | 8. Non-functional requirements | D-52 | NFR-SEC-005; AT-002 |
| CH-151 | `SRS.md` | 11.1 Findings without an approved text | D-57 | FR-IAM-008 |
| CH-152 | `SRS.md` | 7.5 Records for the creation of an organization | Review E-3 | FR-ORG-001/6; AT-013 |
| CH-153 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-52 | FR-IAM-001/6 |
| CH-154 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-52, D-58 | FR-IAM-001/2, /5, /6 |
| CH-155 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-54, D-60 | FR-IAM-001/3 |
| CH-156 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-55 | FR-IAM-004/4 |
| CH-157 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-55 | FR-IAM-004/4 |
| CH-158 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-55 | FR-IAM-004/4 |
| CH-159 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-53 | FR-ORG-005/1 |
| CH-160 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-57 | FR-IAM-008 |
| CH-161 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-57 | FR-IAM-008 |
| CH-162 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-50 | FR-IAM-003/4, /6 |
| CH-163 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | D-50, D-51 | FR-IAM-003/6 |
| CH-164 | `ACCEPTANCE_TESTS.md` | 2. First vertical slice | D-59 | Slice list |
| CH-165 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | Audit A-1 | FR-IAM-003/1 |
| CH-166 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | Audit A-1 | FR-IAM-003/1 |
| CH-167 | `ACCEPTANCE_TESTS.md` | 3. Acceptance tests | NFR-SEC-001 | ADR-009 |
| CH-168 | `ACCEPTANCE_TESTS.md` | 2. First vertical slice | D-53 | AT-021 |
| CH-169 | `ACCEPTANCE_TESTS.md` | Header | Section E | Header |
| CH-170 | `SECURITY_ARCHITECTURE.md` | 2. Users | D-52, D-58 | FR-IAM-001/5; ADR-012; AT-002 |
| CH-171 | `SECURITY_ARCHITECTURE.md` | 2. Users | D-52 | FR-IAM-001/6; AT-002; ADR-014 |
| CH-172 | `SECURITY_ARCHITECTURE.md` | 2. Users | D-55 | FR-IAM-004/4; AT-007 |
| CH-173 | `SECURITY_ARCHITECTURE.md` | 2.1 Known browser | D-57 | FR-IAM-003/6 |
| CH-174 | `SECURITY_ARCHITECTURE.md` | 2.1 Known browser | D-50 | FR-IAM-003; AT-113 |
| CH-175 | `SECURITY_ARCHITECTURE.md` | 2.1 Known browser | D-51 | FR-IAM-003; AT-113 |
| CH-176 | `SECURITY_ARCHITECTURE.md` | 2. Users | D-57 | FR-IAM-008 |
| CH-177 | `SECURITY_ARCHITECTURE.md` | 9. Audit | D-54, D-60 | FR-IAM-001/3; ADR-015 |
| CH-178 | `BACKEND_ARCHITECTURE.md` | 4. Important rules by module | D-52, D-58, D-60 | FR-IAM-001/5, /6, FR-IAM-003; AT-002 |
| CH-179 | `BACKEND_ARCHITECTURE.md` | 2. Module boundaries | D-57 | FR-IAM-008 |
| CH-180 | `SYSTEM_ARCHITECTURE.md` | 5. Components | D-57 | FR-IAM-008 |
| CH-181 | `DATABASE_ARCHITECTURE.md` | 4. Rules for data | D-53 | FR-ORG-005/1; AT-021 |
| CH-182 | `DATABASE_ARCHITECTURE.md` | 3. Tenant isolation | D-57 | FR-IAM-008; AT-107 |
| CH-183 | `DATABASE_ARCHITECTURE.md` | 3. Tenant isolation | D-57 | FR-IAM-008; AT-107 |
| CH-184 | `DATABASE_ARCHITECTURE.md` | 3. Tenant isolation | D-57 | FR-IAM-008; AT-107 |
| CH-185 | `DATABASE_ARCHITECTURE.md` | 3. Tenant isolation | D-57 | FR-IAM-008; AT-107 |
| CH-186 | `DATABASE_ARCHITECTURE.md` | 5. Volume | D-60 | ADR-015 |
| CH-187 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-010: Sessions stored on the server | D-50, D-51, D-55 | ADR-010 |
| CH-188 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-012: Argon2id for passwords | D-52, D-58 | ADR-012 |
| CH-189 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-013: Jobs inside the server with a database table | D-53 | ADR-013 |
| CH-190 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-014: No separate cache; limits in memory | D-52, D-60 | ADR-014 |
| CH-191 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-015: Linked audit records per organization with an external anchor | D-54, D-56, D-60 | ADR-015 |
| CH-192 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-009: Separate names for console and agent, TLS ends in the server | NFR-SEC-001 | ADR-009; AT-080 |
| CH-193 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-009: Separate names for console and agent, TLS ends in the server | D-44 | ADR-009; AT-080 |
| CH-194 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-006: Written SQL through Spring, Liquibase as a separate forward-only step | D-32, packet §4.3 | ADR-006 |
| CH-195 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-024: API described in one OpenAPI file, version in the path | Readiness plan §3 | ADR-024 |
| CH-196 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-025: Structured logs, local measurements, outside availability check | D-29 | ADR-025 |
| CH-197 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-010: Sessions stored on the server | RA-08 | ADR-010 |
| CH-198 | `ARCHITECTURE_DECISION_RECORDS.md` | ADR-012: Argon2id for passwords | NFR-SEC-002 | ADR-012 |
| CH-199 | `THREAT_MODEL.md` | 3. Threats | D-50 | T-15; FR-IAM-003 |
| CH-200 | `THREAT_MODEL.md` | 3. Threats | D-52, D-60 | T-22 |
| CH-201 | `THREAT_MODEL.md` | 3. Threats | D-57 | T-18 |
| CH-202 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 8. What prevents the start | D-60 | Readiness |
| CH-203 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 8. What prevents the start | Task G | Readiness |
| CH-204 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 8. What prevents the start | D-57, D-58 | Readiness |
| CH-205 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | D-52, D-58 | M1 part 8 |
| CH-206 | `MVP_DEFINITION.md` | 12. Change control | D-59 | Slice |
| CH-207 | `MVP_DEFINITION.md` | 12. Change control | D-57 | FR-IAM-008 |
| CH-208 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | D-52, NFR-OBS-003 | ADR-025 |
| CH-209 | `PHASE_04_IMPLEMENTATION_READINESS.md` | 1. First milestone (M1): foundation | D-53, ADR-024 | M1 part 8 |
| CH-210 | `PRODUCT_OWNER_DECISION_REGISTER.md` | Header | Section A | Register |
| CH-211 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 1.1 Decisions for the start of the implementation | D-52 | Register |
| CH-212 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 1.1 Decisions for the start of the implementation | D-52 | Register |
| CH-213 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 1.1 Decisions for the start of the implementation | D-53 | Register |
| CH-214 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 1.1 Decisions for the start of the implementation | Review K-3 | Register |
| CH-215 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 1.2 Decisions about the ten rules | Section A | Register |
| CH-216 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 2. Not decided | Sections C and D | Register |
| CH-217 | `PRODUCT_OWNER_DECISION_REGISTER.md` | 4. History | Review K-3 | Register |
| CH-218 | `PHASE_04_FINAL_READINESS_AUDIT_V2.md` | Header | Pointer | V2 |
| CH-219 | `PHASE_04_SECTION_5_PRODUCT_OWNER_REVIEW.md` | Header | Pointer | Review |

### Old and new texts of part 2

**CH-134** — `requirements/SRS.md`

Old:

```text
the texts of D-36 to D-49: `APPROVED` by the Product Owner on 2026-12-24.
```

New:

```text
the texts of the approved decisions in the register §1.1 and §1.2: `APPROVED` by the Product Owner on 2026-12-24.
```

**CH-135** — `requirements/SRS.md`

Old:

```text
All password calculations are busy: 503 before the account is searched, but after the limits of FR-IAM-003. No password is checked, and no failure is counted.
```

New:

```text
The server is overloaded: every sign-in request gets the same 503, before limits, account, and password are checked. This also holds at a reached limit and for a known browser. No failure is counted.
```

**CH-136** — `requirements/SRS.md`

Old:

```text
the record contains the reason, the network address, and a protected hash, **never the typed text,** because people sometimes type a password in the wrong field.
```

New:

```text
the record contains only the reason, the network address, and the request number, **never the typed text and no hash of it,** because people sometimes type a password in the wrong field. How repeated blocked attempts are recorded is `OPEN` (D-60).
```

**CH-137** — `requirements/SRS.md`

Old:

```text
5. If the server is overloaded, known and unknown accounts get the same 503. Such a request is not an attempt.
```

New:

```text
5. If the server is overloaded, every sign-in request gets the same 503, whatever the account, the limits, or the browser. The 503 comes before every 401. Such a request is not an attempt (`PROPOSED`, not confirmed by the Product Owner; D-60, question 6). The server is overloaded if a sign-in has waited its full time for a free password calculation (starting value: 2 seconds) or if the fixed upper number of waiting sign-ins is reached. The state ends as soon as a place is free and no sign-in is waiting. Requests that are refused before the sign-in begins (400, 403 `origin_refused`, 413, 415) keep their answer; it does not depend on account or limits.<br>6. All 401 answers of the password step have the same code, message, and headers, and the response time does not clearly show the reason. The 503 is the same for everyone. Only `requestId` differs. Neither answer contains `Retry-After`, a waiting time, a number of attempts, or another internal detail. **Exception, to be confirmed by the Product Owner:** if the maximum number of delayed answers is reached, the time can show a reached limit, but never whether an account exists.
```

**CH-138** — `requirements/SRS.md`

Old:

```text
It has its own count (5 in 15 minutes) and is not affected by (a), (b), or (c).
```

New:

```text
It has its own count: 5 failures in 15 minutes, with password and second-factor failures counted together. It is not affected by (a), (b), or (c).
```

**CH-139** — `requirements/SRS.md`

Old:

```text
when a recovery is completed (for operators: already when the server command starts it); and when
```

New:

```text
when a recovery is completed; and when
```

**CH-140** — `requirements/SRS.md`

Old:

```text
4. While a limit is reached, a known browser of the account can still sign in.
```

New:

```text
4. While a limit is reached, a known browser of the account can still sign in, unless the server is overloaded (FR-IAM-001/5).
```

**CH-141** — `requirements/SRS.md`

Old:

```text
3. A password change or loss of the second factor ends all sessions of the user. |
```

New:

```text
3. A password change or loss of the second factor ends all sessions of the user.<br>4. A **complete** sign-in ends an earlier session of the same browser on the server, also of another account or organization. A refused or incomplete sign-in ends nothing. Sessions in other browsers stay. |
```

**CH-142** — `requirements/SRS.md`

Old:

```text
gets its first operator account through a command on the server. The same way restores access if the only operator loses the second factor. |
```

New:

```text
gets its first operator account through a command on the server. **Not included:** access for an existing operator who lost password or second factor (`DEFERRED`, D-57). |
```

**CH-143** — `requirements/SRS.md`

Old:

```text
An operator already exists: the command needs an explicit recovery option, and the event is recorded. The option sets the existing account back to "not completed," ends its sessions and known browsers, and creates a new link for a new second factor. Whether it also replaces a forgotten password is `OPEN` (PA-50, question 15). |
```

New:

```text
An operator account already exists: the command is refused and changes nothing, because recovery is not built (D-57). A link that expired before its first use is part of the same open question. |
```

**CH-144** — `requirements/SRS.md`

Old:

```text
that the server command created, or set back in a recovery. It never
```

New:

```text
that the server command created. It never
```

**CH-145** — `requirements/SRS.md`

Old:

```text
`token`, `password` (new account: chosen now; recovery: the present one)
```

New:

```text
`token`, `password` (chosen now)
```

**CH-146** — `requirements/SRS.md`

Old:

```text
**Exception:** a reached sign-in limit gives 401, not 429 (FR-IAM-003).
```

New:

```text
**Exceptions at sign-in:** a reached limit gives 401, not 429 (FR-IAM-003), and the 503 at overload contains no waiting time and no `Retry-After` (FR-IAM-001/6).
```

**CH-147** — `requirements/SRS.md`

Old:

```text
| 503 | `overloaded` | With waiting time |
```

New:

```text
| 503 | `overloaded` | With waiting time; **at sign-in without it.** At sign-in it comes before every 401. |
```

**CH-148** — `requirements/SRS.md`

Old:

```text
whether D-36 also applies to the second-factor step.
```

New:

```text
whether D-36 also applies to the second-factor step, and how repeated blocked sign-ins are recorded (D-60).
```

**CH-149** — `requirements/SRS.md`

Old:

```text
| Platform | P | 24 hours |
```

New:

```text
| Platform | P | 24 hours. After that it is not used. The next daily run deletes it, in normal operation at most 48 hours after the failure. Backups can contain it for up to 35 days after the deletion. |
```

**CH-150** — `requirements/SRS.md`

Old:

```text
Sign-in: FR-IAM-003, with 401 instead of 429.
```

New:

```text
Sign-in: FR-IAM-003, with 401 instead of 429; at overload 503 for everyone (FR-IAM-001/5).
```

**CH-151** — `requirements/SRS.md`

Old:

```text
| PA-50: Forgotten password of a Platform Operator is not covered | FR-IAM-008 | Before the second factor | Server command also for a forgotten password | AT-100, extended | Open |
```

New:

```text
| PA-50: Forgotten password of a Platform Operator is not covered | FR-IAM-008 | Before the second factor | Decision D-57; variants in `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md` | AT-100, extended after the decision | Deferred |
```

**CH-152** — `requirements/SRS.md`

Old:

```text
is recorded only in the platform log, because no organization exists.
```

New:

```text
is recorded only in the platform log, because no organization exists (`PROPOSED`, not confirmed by the Product Owner).
```

**CH-153** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
| AT-002 | Yes | API | FR-IAM-001/2, FR-IAM-001/5 |
```

New:

```text
| AT-002 | Yes | API | FR-IAM-001/2, FR-IAM-001/5, FR-IAM-001/6 |
```

**CH-154** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
Repeat while all password calculations are busy. | Five identical answers: 401 with the same body; equal work. When busy: five identical 503; no failure is counted. A blocked address gets 401 and keeps no calculation busy. |
```

New:

```text
Repeat at each of the three limits (a), (b), and (c). Repeat everything during overload, also with a known browser. Fill the queue of waiting sign-ins. Repeat at the operator sign-in with a wrong password and an unknown address; overload one route and use the other. Compare code, body, headers, and response times. | Without overload: identical 401, also at the limits. Below the maximum number of delayed answers, the median times of all cases differ by less than a value that is fixed before the test; above it, known and unknown accounts still behave the same. A blocked attempt uses no password calculation. During overload: identical 503 in every case, after at most about 2 seconds or at once when the queue is full; no failure is counted; memory stays limited. No answer contains `Retry-After` or another internal detail. |
```

**CH-155** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
Type a password as organization and as address. | One record for each attempt; no password and no typed text of an unknown organization or account in it. |
```

New:

```text
Type a password as organization and as address; use a wrong form; repeat at the operator sign-in. | One record for each attempt (repeated blocked attempts: `OPEN`, D-60). For unknown names and wrong forms only reason, network address, and request number; no password, no typed text, and no hash of it. |
```

**CH-156** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
| AT-007 | Yes | API | FR-IAM-004/1, FR-IAM-004/2, FR-IAM-003/7 |
```

New:

```text
| AT-007 | Yes | API | FR-IAM-004/1, FR-IAM-004/2, FR-IAM-004/4, FR-IAM-003/7 |
```

**CH-157** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
and with the session cookies of a user and an operator together. |
```

New:

```text
and with the session cookies of a user and an operator together. In one browser, sign in again as the same user, as a user of another organization, and as operator; then try the old session value. Repeat with a refused sign-in and with a second browser. |
```

**CH-158** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
with both session cookies, both sessions end. |
```

New:

```text
with both session cookies, both sessions end. After each complete sign-in, the old session is refused. A refused sign-in ends nothing, and the second browser stays signed in. |
```

**CH-159** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
Create old data, also failed sign-ins older than 24 hours and other platform data; run the daily job twice (controlled clock). | Expired data is gone,
```

New:

```text
Create old data, also failed sign-ins of 23 and 25 hours and other platform data; run the daily job twice (controlled clock). | The failed sign-in of 25 hours is not used for any count and is gone after the run; the one of 23 hours stays. Expired data is gone,
```

**CH-160** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
use a link twice and after 1 hour. |
```

New:

```text
use a link twice and after 1 hour; run the command again. |
```

**CH-161** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
second and late use refused; all recorded. |
```

New:

```text
second and late use refused; the second command changes nothing; all recorded. |
```

**CH-162** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
reach the limit of the known browser; use it
```

New:

```text
reach the limit of the known browser with wrong passwords and, when the second factor exists, with a mix of both kinds, also during an attack on the whole account; then use the correct password from the same address; use the browser
```

**CH-163** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
it has ended after its own limit, with a record and its reason, and 90 days
```

New:

```text
it has ended after its own limit, with a record and its reason, and the correct password is then refused for 15 minutes from this address; it has also ended 90 days
```

**CH-164** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
**Stages of the added tests (D-39, D-40, D-41, D-44, D-49)**
```

New:

```text
**Stages of the added tests (D-39, D-40, D-49, D-59)**
```

**CH-165** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
Six wrong attempts from one address, then the correct password; repeat after 15 minutes (controlled clock). |
```

New:

```text
Six wrong attempts from one address, then the correct password; repeat after 15 minutes (controlled clock). Send 50 wrong attempts for one account in parallel. |
```

**CH-166** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
then accepted. The waiting time is recorded. |
```

New:

```text
then accepted. The waiting time is recorded. Of the parallel attempts, at most 5 are calculated. |
```

**CH-167** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
| Scan the server for protocols. | Only TLS 1.2 or later. |
```

New:

```text
| Scan the server for protocols and for interfaces without encryption. | Only TLS 1.2 or later; no plain HTTP, except the redirect of the console. |
```

**CH-168** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
| Deletion of failed sign-ins after 24 hours |
```

New:

```text
| Failed sign-ins are not used after 24 hours and are deleted by the next daily run |
```

**CH-169** — `requirements/ACCEPTANCE_TESTS.md`

Old:

```text
Changes from D-36 to D-49 are entered.
```

New:

```text
Changes from D-36 to D-59 are entered, except D-57, which is deferred.
```

**CH-170** — `architecture/SECURITY_ARCHITECTURE.md`

Old:

```text
If all four stay busy for 2 seconds (starting value, not measured), the answer is 503, equal for known and unknown accounts (D-48).
```

New:

```text
A sign-in waits at most 2 seconds for a free place. This is a setting with a starting value; it is measured in the foundation and confirmed on the real server before the pilot. The number of waiting sign-ins has an upper limit, which is chosen from the measurement (D-58). If the time or the limit is exceeded, the server is overloaded, and **every** sign-in gets the same 503 (D-52).
```

**CH-171** — `architecture/SECURITY_ARCHITECTURE.md`

Old:

```text
At a reached limit, the 401 is given before any password calculation, equally for known and unknown accounts, so that a blocked attacker cannot keep the calculations busy.
```

New:

```text
**Overload comes first:** then everybody gets 503, also at a reached limit (D-52). Without overload, a reached limit gives the 401 without a password calculation, equally for known and unknown accounts, so that a blocked attacker cannot keep the calculations busy. This answer is delayed to a similar time as after a calculation. The number of delayed answers is limited; above it, the 401 is given at once. The time can then show that a limit is reached, but not whether an account exists. No answer at sign-in contains `Retry-After`; a change needs a security analysis first.
```

**CH-172** — `architecture/SECURITY_ARCHITECTURE.md`

Old:

```text
A new sign-in ends an earlier session of either kind in this browser on the server.
```

New:

```text
A **complete** sign-in ends an earlier session of either kind in this browser on the server; a refused or incomplete one ends nothing, and other browsers are not affected (D-55).
```

**CH-173** — `architecture/SECURITY_ARCHITECTURE.md`

Old:

```text
| Recovery completed | All end; for operators already when the server command starts the recovery |
```

New:

```text
| Recovery completed (FR-IAM-006) | All end. For operators, recovery is `DEFERRED` (D-57). |
```

**CH-174** — `architecture/SECURITY_ARCHITECTURE.md`

Old:

```text
| Suspicious activity: the own limit of 5 failures in 15 minutes is reached |
```

New:

```text
| Suspicious activity: the own limit of 5 failures in 15 minutes is reached, password and second factor together (D-50) |
```

**CH-175** — `architecture/SECURITY_ARCHITECTURE.md`

Old:

```text
**The end does not change:** 90 days after the browser became known. |
```

New:

```text
**The end does not change:** 90 days after the browser became known (D-51). |
```

**CH-176** — `architecture/SECURITY_ARCHITECTURE.md`

Old:

```text
The first operator is created on the server command line (FR-IAM-008).
```

New:

```text
The first operator is created on the server command line (FR-IAM-008). An existing operator who lost password or second factor has no way back yet: `DEFERRED` (D-57), variants in `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md`.
```

**CH-177** — `architecture/SECURITY_ARCHITECTURE.md`

Old:

```text
- Retention and restore write a record with the last removed or lost position.
```

New:

```text
- For an unknown organization or account, or a wrong form, a sign-in record contains only reason, network address, and request number (D-54).
- **`OPEN` (D-60):** how repeated blocked sign-ins are recorded. Without an answer, one address could fill the log: `docs/product/PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md`.
- Retention and restore write a record with the last removed or lost position.
```

**CH-178** — `architecture/BACKEND_ARCHITECTURE.md`

Old:

```text
**Order:** first the limits; if one is reached and no valid known browser is presented, 401 without a calculation; its audit record is written after the answer, and only then is the organization searched to choose the log. Then a free place for the password calculation is taken, **before** the account is searched; if none is free, everybody gets 503 (D-48). Then account and password are checked with equal work.
```

New:

```text
**Order (D-52): (1)** Is the server overloaded? Then everybody gets 503, and nothing else is checked. The state begins when a sign-in has waited its full time or the queue is full (D-58). It ends as soon as a place is free and no sign-in is waiting. **(2)** Is a limit reached and no valid known browser presented? Then 401 without a calculation, delayed as described in `SECURITY_ARCHITECTURE.md` §2; if the server becomes overloaded during the delay, 503. **(3)** Wait for a free place, **before** the account is searched; if none becomes free in time, 503. **(4)** When a place is free, check the limits again. Attempts of the same account, address, or known browser that are being calculated count as failures until they finish. If a limit is reached, answer as in (2); otherwise check account and password with equal work. When and how a blocked attempt is recorded is `OPEN` (D-60).
```

**CH-179** — `architecture/BACKEND_ARCHITECTURE.md`

Old:

```text
| platform | Server commands: first operator, recovery, checks | identity and others |
```

New:

```text
| platform | Server commands: first operator, restore checks. Recovery of an operator is `DEFERRED` (D-57). | identity and others |
```

**CH-180** — `architecture/SYSTEM_ARCHITECTURE.md`

Old:

```text
| B-CLI | Server command line | First operator, recovery, backup, restore checks |
```

New:

```text
| B-CLI | Server command line | First operator, backup, restore checks; recovery of an operator is `DEFERRED` (D-57) |
```

**CH-181** — `architecture/DATABASE_ARCHITECTURE.md`

Old:

```text
It is deleted after 24 hours by the daily run (D-41).
```

New:

```text
After 24 hours it is no longer used, and the next daily run deletes it, in normal operation at most 48 hours after the failure (D-41, D-53).
```

**CH-182** — `architecture/DATABASE_ARCHITECTURE.md`

Old:

```text
| Operator account | Platform | R C | R | R A C |
```

New:

```text
| Operator account | Platform | R C | R | R A |
```

**CH-183** — `architecture/DATABASE_ARCHITECTURE.md`

Old:

```text
| Operator session, known browser of an operator | Platform | R A C D | R D | R D |
```

New:

```text
| Operator session, known browser of an operator | Platform | R A C D | R D | — |
```

**CH-184** — `architecture/DATABASE_ARCHITECTURE.md`

Old:

```text
| Operator setup link | Platform | R C | R D | R A C |
```

New:

```text
| Operator setup link | Platform | R C | R D | R A |
```

**CH-185** — `architecture/DATABASE_ARCHITECTURE.md`

Old:

```text
| Operator command | Server command for the first operator and its recovery | Only operator accounts, setup links, end of operator sessions and known browsers, platform audit |
```

New:

```text
| Operator command | Server command for the first operator; recovery is `DEFERRED` (D-57) | Only: add an operator account and its setup link, platform audit |
```

**CH-186** — `architecture/DATABASE_ARCHITECTURE.md`

Old:

```text
| Audit | Low | Index by organization and time; retention 1 year |
```

New:

```text
| Audit | Low in normal use. **Without a limit during an attack on sign-in: `OPEN` (D-60)** | Index by organization and time; retention 1 year |
```

**CH-187** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
can be ended there at any time, and gives no access (D-42). |
```

New:

```text
can be ended there at any time, and gives no access (D-42). It ends after its own 5 failures (D-50) and after 90 days without extension (D-51). A complete sign-in ends an earlier session of the same browser (D-55). |
```

**CH-188** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
If all places are busy, the answer is 503 for everyone, before the account is searched (D-48). |
```

New:

```text
At overload, every sign-in gets the same 503, before limits and account are checked (D-48, D-52). Waiting time (starting value 2 seconds) and number of waiting sign-ins are limited (D-58). |
```

**CH-189** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
among them failed sign-ins after 24 hours (D-41). |
```

New:

```text
among them failed sign-ins: unused after 24 hours, deleted by the next daily run (D-41, D-53). In M1, the retention program is started by command and in tests; its daily start depends on D-35. |
```

**CH-190** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
A reached sign-in limit gives the same 401 as every refused sign-in; other limits give 429 (D-36). |
```

New:

```text
A reached sign-in limit gives the same 401 as every refused sign-in; other limits give 429 (D-36). At overload, 503 comes first (D-52). Whether an additional limit protects the audit log is `OPEN` (D-60). |
```

**CH-191** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
always locked in the same order (D-47). |
```

New:

```text
always locked in the same order (D-47); the address of the owner stands only in the log of the organization (D-56). Unknown names are recorded without typed text and without a hash (D-54). **`OPEN` (D-60):** records of repeated blocked sign-ins, their number, and the behavior when storage is full. |
```

**CH-192** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
Three kinds of sign-in exist: session, known device key, enrollment. |
```

New:

```text
Three kinds of sign-in exist: session, known device key, enrollment. TLS 1.2 is the minimum (NFR-SEC-001); early data is not used. |
```

**CH-193** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
This limits every method for operation (D-35). |
```

New:

```text
This limits every method for operation (D-35). In M1 only the console address exists, with certificates of a local test authority (D-44). The trial with device keys must be repeated with Spring Boot 4.2.1 in M3. The source of public certificates depends on D-35. |
```

**CH-194** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
A generator would be an additional dependency. |
```

New:

```text
A generator would be an additional dependency. The license of Liquibase (FSL 1.1) forbids only competing products, as we read it; this is not legal advice. |
```

**CH-195** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
The generators were not tested with our file. |
```

New:

```text
The generators were not tested with our file; the trial comes before their first use (console: M2, agent: M3). |
```

**CH-196** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
Can be connected to a monitoring platform later without changes. |
```

New:

```text
Can be connected to a monitoring platform later without changes. M1 needs only logs and `/health`; the outside check and its target depend on D-29. |
```

**CH-197** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
Access must end at once after sign-out, disabling, or suspension. |
```

New:

```text
Access must end at once after sign-out or disabling. The effect of a suspension on open sessions is `OPEN` (RA-08). |
```

**CH-198** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`

Old:

```text
NFR-SEC-002 requires a slow, memory-hard method. |
```

New:

```text
NFR-SEC-002 requires a slow, memory-hard method. Parameters: `SECURITY_ARCHITECTURE.md` §2. |
```

**CH-199** — `architecture/THREAT_MODEL.md`

Old:

```text
An owner without a known browser can be locked out for a time by many attempts |
```

New:

```text
An owner without a known browser can be locked out by many attempts, for as long as the attack continues. The same holds after 5 own typing errors in a known browser; accepted with D-50. |
```

**CH-200** — `architecture/THREAT_MODEL.md`

Old:

```text
sign-ins from very many addresses can still cause 503 for everyone;
```

New:

```text
sign-ins from very many addresses can still cause 503 for everyone, also for known browsers (D-52); repeated blocked sign-ins can fill the audit log until D-60 is decided;
```

**CH-201** — `architecture/THREAT_MODEL.md`

Old:

```text
an attacker with an owner account can stop every recovery (D-24) |
```

New:

```text
an attacker with an owner account can stop every recovery (D-24). An operator without password or second factor stays locked out until D-57 is decided. |
```

**CH-202** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`

Old:

```text
| 1 | Decisions on MVP, technology, direction, and foundation | **Done:** 32 decisions `APPROVED` |
```

New:

```text
| 1 | Decisions on MVP, technology, direction, and foundation | 41 decisions `APPROVED`. **Open for M1 parts 7 to 9:** D-60 (volume of the audit log; ADR-015 waits for it) |
```

**CH-203** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`

Old:

```text
| 5 | Independent check of the changed documents | See `PHASE_04_FINAL_READINESS_AUDIT_V2.md` |
```

New:

```text
| 5 | Independent check of the changed documents | See `PHASE_04_FINAL_READINESS_AUDIT_V2.md` and `PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md` |
```

**CH-204** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`

Old:

```text
| Method for operation (D-35) | Preparation of the pilot |
```

New:

```text
| Method for operation (D-35) | Preparation of the pilot |
| Recovery of an operator (D-57, `DEFERRED`); not part of M1 or the slice | Before the second factor |
| Waiting time and queue of sign-in confirmed on the real server (D-58) | Pilot |
```

**CH-205** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`

Old:

```text
limits; known browser; canonical form; sign-out;
```

New:

```text
limits; overload with a limited queue, measured on the developer computer (D-58); known browser; canonical form; sign-out;
```

**CH-206** — `product/MVP_DEFINITION.md`

Old:

```text
| D-39, D-40, D-41, D-44, 2026-12-24 |
```

New:

```text
| D-39, D-40, D-41, D-44, D-59, 2026-12-24 |
```

**CH-207** — `product/MVP_DEFINITION.md`

Old:

```text
| Copy detection and automatic correction
```

New:

```text
| Recovery of an existing Platform Operator is not built for now | D-57 (`DEFERRED`), 2026-12-24 | Decision before the second factor |
| Copy detection and automatic correction
```

**CH-208** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`

Old:

```text
| Structured, with request number; no secrets |
```

New:

```text
| Structured, with request number; no secrets; measurement of failed and overloaded sign-ins |
```

**CH-209** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`

Old:

```text
separate test build; daily deletion of failed sign-ins (own program and account) |
```

New:

```text
separate test build; deletion of failed sign-ins (own program and account; started by command and in tests); OpenAPI file for these routes with a contract test of the server |
```

**CH-210** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

Old:

```text
32 `APPROVED` on 2026-12-24 (18 in §1, 14 in §1.1); the others are not decided. |
```

New:

```text
41 `APPROVED` on 2026-12-24 (18 in §1, 14 in §1.1, 9 in §1.2); the others are not decided. |
```

**CH-211** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

Old:

```text
Always the same neutral 401. The internal limits stay. | `APPROVED` |
```

New:

```text
Always the same neutral 401. The internal limits stay. **At overload, D-52 comes first.** | `APPROVED` |
```

**CH-212** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

Old:

```text
503, equal for everyone | `APPROVED` |
```

New:

```text
503, equal for everyone. **Made exact by D-52.** | `APPROVED` |
```

**CH-213** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

Old:

```text
| 24 hours | `APPROVED` |
```

New:

```text
| 24 hours. **Made exact by D-53.** | `APPROVED` |
```

**CH-214** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

Old:

```text
The 90 days are not extended by later sign-ins. | `APPROVED` |
```

New:

```text
**Added separately:** D-50, D-51. | `APPROVED` |
```

**CH-215** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

Old:

```text
## 2. Not decided
```

New:

```text
### 1.2 Decisions about the ten rules

The Product Owner answered `docs/product/PHASE_04_SECTION_5_PRODUCT_OWNER_REVIEW.md` on 2026-12-24. R5-01 to R5-10 are the numbers of the rules there.

| ID | Rule | Decision with its conditions | Status | Entered in |
|---|---|---|---|---|
| D-50 | R5-01 | A known browser ends after 5 own failures in 15 minutes. **Conditions:** password and second-factor failures count together; the longer lock-out during a continuing attack is named as an accepted risk | `APPROVED` | FR-IAM-003, T-15, AT-113 |
| D-51 | R5-02 | The 90 days of a known browser are not extended by later sign-ins | `APPROVED` | FR-IAM-003, AT-113 |
| D-52 | R5-03 | Variant B. Refusal because of credentials, state of the account, or a limit: the same neutral 401. Overload: 503 for all sign-in requests; it comes before the 401. **Conditions:** no answer shows whether a user exists or an internal security state; no `Retry-After` or other addition without a security analysis | `APPROVED` | FR-IAM-001/5 and /6, SRS §6.1, AT-002 |
| D-53 | R5-04 | Failed sign-ins are not used after 24 hours; the next daily run deletes them. **Conditions:** the text names 48 hours in normal operation and 35 days in backups | `APPROVED` | SRS §7.1, AT-021 |
| D-54 | R5-05 | Unknown organizations and accounts are recorded without the typed text. **Conditions:** see the note below | `APPROVED` | FR-IAM-001/3, AT-003 |
| D-55 | R5-06 | A sign-in ends an earlier session in the same browser. **Conditions:** only a complete sign-in; own criterion and test; other browsers stay | `APPROVED` | FR-IAM-004/4, AT-007 |
| D-56 | R5-07 | The address of the first owner stands only in the log of the organization | `APPROVED` | SRS §7.5, AT-013 |
| D-58 | R5-09 | A sign-in waits at most 2 seconds for a password calculation. **Conditions:** a setting, not a promise; upper limit for waiting sign-ins; confirmed on the real server | `APPROVED` | FR-IAM-001/5, AT-002 |
| D-59 | R5-10 | AT-004 and AT-021 belong to the slice in part | `APPROVED` | Test plan §2 |

**Note on D-54.** The review offered two ways to fulfill the condition: a hash with an own key that is never shown, or no hash. The answer did not name one. **No hash** was entered, because it fulfills both and was the proposal of the review. The Product Owner can still change this.

R5-08 is D-57 (`DEFERRED`), see §2. D-52 also replaces the words "for everyone" of RA-24 in the first readiness audit; that report stays unchanged as history.

## 2. Not decided
```

**CH-216** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

Old:

```text
| D-35 | Which method is used for production
```

New:

```text
| D-57 | How does an existing Platform Operator get access again after losing password or second factor (R5-08, PA-50, question 15)? | Variant C: decided later. Not built until then. Variants: `docs/product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md` | Before the second factor | `DEFERRED` |
| D-60 | How are repeated blocked sign-ins recorded without filling the audit log? | **Blocker for M1 parts 7 to 9.** Variants: `docs/product/PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md` | Before M1 part 7 | `OPEN` |
| D-35 | Which method is used for production
```

**CH-217** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`

Old:

```text
D-35 to D-49 were added on 2026-12-24.
```

New:

```text
D-35 to D-60 were added on 2026-12-24. The sentence about the 90 days stood in the row of D-42 before the Product Owner had confirmed it; it was moved to D-51.
```

**CH-218** — `implementation/PHASE_04_FINAL_READINESS_AUDIT_V2.md`

Old:

```text
| Phase 04 | Not started. **D-10 is not approved.** |
```

New:

```text
| Phase 04 | Not started. **D-10 is not approved.** |
| Newer document | `docs/implementation/PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md` contains the answers to §5 and the valid statuses. This report shows the state before. |
```

**CH-219** — `product/PHASE_04_SECTION_5_PRODUCT_OWNER_REVIEW.md`

Old:

```text
| D-10 | `OPEN` |

## 1.
```

New:

```text
| D-10 | `OPEN` |
| Newer document | `docs/implementation/PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md`. The Product Owner has answered: register §1.2. This document shows the state before the answers. |

## 1.
```

## 5. Part 3: decisions D-60 to D-66

Added on 2026-12-24. 14 changes, CH-220 to CH-233. Only the register, the readiness plan, and pointers were changed; the proposed texts for requirements, tests, and decision records are in `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`.

**CH-220** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-60 to D-66

Old:

```text
9 in §1.2); the others are not decided. |
```

New:

```text
9 in §1.2). 7 more are `APPROVED WITH CONDITIONS` (§1.3); they are **not final** before an independent check. The others are not decided. |
```

**CH-221** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-62, D-66

Old:

```text
or other addition without a security analysis | `APPROVED` |
```

New:

```text
or other addition without a security analysis. **This is version 1; version 2 adds D-62 and D-66.** | `APPROVED` |
```

**CH-222** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-61

Old:

```text
**Conditions:** see the note below | `APPROVED` |
```

New:

```text
**Conditions:** see the note below; made exact by D-61 | `APPROVED` |
```

**CH-223** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-63

Old:

```text
confirmed on the real server | `APPROVED` |
```

New:

```text
confirmed on the real server. Criteria for overload: D-63 | `APPROVED` |
```

**CH-224** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-60 to D-66

Old:

```text
## 2. Not decided
```

New:

```text
### 1.3 Decisions about the audit log and related points

The Product Owner answered `docs/product/PHASE_04_D60_PRODUCT_OWNER_REVIEW.md` on 2026-12-24. **None of these decisions is final:** the exact texts for requirements, tests, and decision records are only proposed in `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`, and an independent check is missing.

**D-60: volume of the audit log**

| Part | Decision | Conditions of the Product Owner | Status |
|---|---|---|---|
| D-60/1 | Variant C: single records up to the limit, then counting and a summary | — | `APPROVED WITH CONDITIONS` |
| D-60/2 | Summary at the end of each waiting time of 15 minutes | If the server stops or the count is not complete, the state `INCOMPLETE` is kept | `APPROVED WITH CONDITIONS` |
| D-60/3 | 200 single records per hour and 2,000 per day for each log | In addition a common limit for the whole server; its value is `OPEN` | `APPROVED WITH CONDITIONS` |
| D-60/4 | Retention of 1 year | Temporary technical rule until D-15 is answered; then checked again | `APPROVED WITH CONDITIONS` |
| D-60/5 | Variant F3: reserve for important events | F1 is permitted temporarily in local tests of M1. **F3 is mandatory before the pilot.** | `APPROVED WITH CONDITIONS` |
| D-60/6 | No audit record for a 503; one combined record for each hour with overload | The combined record is operational and security telemetry, not audit | `APPROVED WITH CONDITIONS` |
| D-60/7 | Starts of waiting times may be combined; the first one per account and day stays single | The account is stored as a protected hash. Normal audit and server logs contain nothing that shows whether an account exists. | `APPROVED WITH CONDITIONS` |
| D-60/8 | Normal attempts may be recorded after the answer | Important security and lifecycle events are stored reliably before a successful answer is given | `APPROVED WITH CONDITIONS` |

**Related decisions**

| ID | Question | Decision with its conditions | Status |
|---|---|---|---|
| D-60 | How are repeated blocked sign-ins recorded without filling the audit log? | D-60/1 to D-60/8 above | `APPROVED WITH CONDITIONS` |
| D-61 | Is a hash of an unknown account kept (I-1)? | Not in audit and server logs. **Condition:** the table for counting failures must keep a protected hash | `APPROVED WITH CONDITIONS` |
| D-62 | May the response time show a reached limit during a large attack (I-2)? | Yes, as a documented exception to D-52. **Condition:** exhaustion of resources and denial of service are tested separately | `APPROVED WITH CONDITIONS` |
| D-63 | When is the server overloaded (I-3)? | Measurable criteria: length of the queue, longest waiting time, number of parallel requests, and limits for start and end. Values that are not measured are `OPEN` | `APPROVED WITH CONDITIONS` |
| D-64 | What happens if the setup link of the first operator expires (I-4)? | Variant S3: while the account is not completed, the server command creates a new single-use link, the old one ends at once, and a wrong address can be corrected. **Conditions:** an existing operator account cannot be replaced or taken over; its password and other sign-in data are not changed; each use is recorded in the platform log | `APPROVED WITH CONDITIONS` |
| D-65 | Where are a refused creation and a 503 recorded (I-5)? | Refused creation: platform log. 503: operational telemetry | `APPROVED WITH CONDITIONS` |
| D-66 | What does sign-in answer when the storage for the audit log is nearly used up? | **Addition to D-52, version 2.** If the risk is detected that the reserve will be used up, every sign-in gets the same 503 before any check of account or password. **Conditions:** the answer shows neither account nor password; the state is visible in telemetry; it needs no new audit record when the storage is used up; after the reserve is restored, the service returns safely | `APPROVED WITH CONDITIONS` |

D-64 was taken out of D-57. Recovery of a completed operator account stays `DEFERRED`.

## 2. Not decided
```

**CH-225** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-60

Old:

```text
| D-60 | How are repeated blocked sign-ins recorded without filling the audit log? | **Blocker for M1 parts 7 to 9.** Variants: `docs/product/PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md` | Before M1 part 7 | `OPEN` |
```

New:

```text
(removed here; moved to §1.3)
```

**CH-226** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-64

Old:

```text
Variant C: decided later. Not built until then. Variants:
```

New:

```text
Variant C: decided later. Not built until then. An account that was never completed is no longer part of this question: D-64. Variants:
```

**CH-227** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-60, D-66

Old:

```text
it was moved to D-51.
```

New:

```text
it was moved to D-51. D-60 was `OPEN` in §2 until the Product Owner answered it; D-61 to D-66 were added with the same answer. Version 1 of D-52 stays unchanged in §1.2.
```

**CH-228** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-60 to D-66

Old:

```text
41 decisions `APPROVED`. **Open for M1 parts 7 to 9:** D-60 (volume of the audit log; ADR-015 waits for it) |
```

New:

```text
41 decisions `APPROVED`; D-60 to D-66 `APPROVED WITH CONDITIONS`, not final. **Open for M1 parts 7 to 9:** the texts and open points in `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` |
```

**CH-229** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-60/5, D-66

Old:

```text
confirmed on the real server (D-58) | Pilot |
```

New:

```text
confirmed on the real server (D-58) | Pilot |
| Reserve for important events (F3), full storage, and return to normal: built and tested (D-60/5, D-66) | **Mandatory before the pilot** |
```

**CH-230** — `product/PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md`. Source: Pointer

Old:

```text
because ADR-015 waits for the answer |

## 1.
```

New:

```text
because ADR-015 waits for the answer |
| Newer document | **The Product Owner has answered:** register §1.3 and `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. This document shows the state before. |

## 1.
```

**CH-231** — `product/PHASE_04_D60_PRODUCT_OWNER_REVIEW.md`. Source: Pointer

Old:

```text
and no other document was changed.** |
```

New:

```text
and no other document was changed.** |
| Newer document | **The Product Owner has answered:** register §1.3 and `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. This package shows the state before. |
```

**CH-232** — `product/PHASE_04_OPERATOR_RECOVERY_OPTIONS.md`. Source: Pointer

Old:

```text
before a real customer uses the service |

## 1.
```

New:

```text
before a real customer uses the service |
| Newer document | An account that was never completed: D-64 (register §1.3) and `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. The rest of this document stays valid for D-57. |

## 1.
```

**CH-233** — `implementation/PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md`. Source: Pointer

Old:

```text
| D-10 | `OPEN`. M1 was not started. |

## 1.
```

New:

```text
| D-10 | `OPEN`. M1 was not started. |
| Newer document | D-60 and the interpretations in §7 were answered: register §1.3 and `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. This report shows the state before. |

## 1.
```

## 6. Part 4: answers to K-1 to K-5

Added on 2026-12-24. 39 changes, CH-234 to CH-272.

**CH-234** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: K-1 to K-5

Old:

```text
D-64 was taken out of D-57. Recovery
```

New:

```text
**Answers to K-1 to K-5 of the change specification**

These are additions to D-60 and D-64. They were given on 2026-12-24 and are **not final.**

| Part | Question | Decision with its conditions | Status |
|---|---|---|---|
| D-60/K-1 | Which accounts keep their first start of the day? | Only accounts that really exist, and only in the log of their own organization. **Conditions:** no such record for unknown accounts; the record also counts for the limit of the organization; no organization sees records of another one; many accounts cannot fill the log without end | `APPROVED WITH CONDITIONS` |
| D-60/K-2 | May the log of an organization name a real account? | Yes, with its sign-in address. **Conditions:** only an account that exists; unknown typed text never enters audit or server logs; visible only for this organization; the right to read is limited, and reading is recorded too; the protected hash stays separate in the table for counting | `APPROVED WITH CONDITIONS` |
| D-60/K-3 | What works while the reserve is used up? | Sign-out, ending a session, revoking a device, and removing a user. **Conditions:** no successful answer before the security result is stored reliably; F3, the return to normal, and a controlled way to free the reserve on the server are written down and tested before the pilot | `APPROVED WITH CONDITIONS` |
| D-60/K-4 | How large is the server limit? | No number now. After the measurement in M1 these are set: guaranteed size for each organization, size for platform log, size for telemetry, reserve, server limit, warnings, and steps when a limit is reached | `APPROVED WITH CONDITIONS`; values `OPEN` |
| D-60/K-5 | What is an "existing account" in D-64? | Only a completed and activated operator account; S3 cannot touch it. For an unfinished setup: the old link ends, a new single-use link is created, the address can be corrected, temporary credentials end, and a stored password hash is deleted. No password is ever stored as plain text. **Preferred:** the final credentials are created only when the setup is completed | `APPROVED WITH CONDITIONS` |

D-64 was taken out of D-57. Recovery
```

**CH-235** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: F1, size limits

Old:

```text
| D-35 | Which method is used for production
```

New:

```text
| D-67 | May F1 (stop when no record can be stored) also be used in the first slice? | F1 is permitted only in local tests of M1 (D-60/5). The slice needs an own decision. | Before the slice | `OPEN` |
| D-68 | Which size limits do the server log and the table for counting failures get? | After the measurement in M1; retention, indexes, parallel writing, and a full disk are tested | Before the pilot | `OPEN` |
| D-35 | Which method is used for production
```

**CH-236** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: History

Old:

```text
D-61 to D-66 were added with the same answer.
```

New:

```text
D-61 to D-66 were added with the same answer. The answers to K-1 to K-5 and the open questions D-67 and D-68 followed later on the same day.
```

**CH-237** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-60/K-3, D-67, D-68

Old:

```text
**Mandatory before the pilot** |
```

New:

```text
**Mandatory before the pilot,** with a tried way to free the reserve on the server (D-60/K-3) |
| Size limits of the server log and of the table for counting failures (D-68) | Pilot; measured in M1 |
| F1 in the first slice (D-67, `OPEN`); in M1 it is permitted only for local tests | Before the slice |
```

**CH-238** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: K-1 to K-5

Old:

```text
**Open for M1 parts 7 to 9:** the texts and open points in
```

New:

```text
K-1 to K-5 are answered. **Open for M1 parts 7 to 9:** the texts and the points K-12 to K-17 in
```

**CH-239** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-60/K-4, D-68

Old:

```text
| One local command runs everything; AT-086 (local) |
```

New:

```text
| One local command runs everything; AT-086 (local). The sizes named in D-60/K-4 and D-68 are measured and reported. |
```

**CH-240** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Version

Old:

```text
| Basis | Answers of the Product Owner to `docs/product/PHASE_04_D60_PRODUCT_OWNER_REVIEW.md` |
```

New:

```text
| Version | 2. Version 1 had K-1 to K-5 open. All replaced texts are in `PHASE_04_DECISION_ENTRY_CHANGELOG.md` §6. |
| Basis | Answers of the Product Owner to `docs/product/PHASE_04_D60_PRODUCT_OWNER_REVIEW.md`, and to K-1 to K-5 of version 1 |
```

**CH-241** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-1 to K-5

Old:

```text
**These points were found while entering the decisions. They were not decided here.** K-1 to K-5 are needed before the texts can be entered; the others before the named point.
```

New:

```text
### 2.1 Answered: K-1 to K-5

The Product Owner answered on 2026-12-24. All five are `APPROVED WITH CONDITIONS`, not final. The complete texts are in the register §1.3. The table below stays as the history of the questions.
```

**CH-242** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-12 to K-17

Old:

```text
| K-6 | **One organization uses up
```

New:

```text
### 2.2 New points from these answers

**Found while comparing the answers with the present requirements. Not decided here.** They are needed before the texts can be entered.

| No. | Point | Why it matters | Proposal |
|---|---|---|---|
| **K-12** | **Does "no separate audit record for unknown accounts" hold for every failure, or only for the first start of the day?** | D-54 and D-60/1 demand single records for failures below the limit, also for unknown accounts, without typed text | Only for the start of the waiting time (K-1). Single failures of unknown accounts stay, inside the limits. |
| **K-13** | **How is reading the audit log recorded?** This demand is new; FR-AUD-003 and §7.4 do not contain it. | One record for each page and filter would itself fill the log | One record per person and hour with the number of requests. While D-66 holds, reading is only counted and recorded afterwards. |
| **K-14** | **"Removing a user."** ClassGuard has no function to delete a user. An owner can only **disable** one (FR-ORG-003); the data is deleted 90 days later. | A new delete function would extend the MVP | "Remove" means "disable." No new function. |
| **K-15** | **Second factor again before revoking or disabling** (FR-IAM-005). This check is close to a sign-in, but D-66 stops only sign-in. | If D-66 also stopped the check, K-3 could not work | The check stays possible for people who are already signed in. **Limit:** if nobody is signed in, nobody can revoke a device until space is free. |
| **K-16** | **What happens when the last protected part is also used up?** K-3 demands that these actions work, and also that nothing is confirmed before it is stored. | Both are not possible on a completely full disk | Then these actions are refused with 503, and nothing is confirmed. The browser removes its cookie at sign-out, but the page says that the session on the server may still be open. |
| **K-17** | **The first start of the day counts for the limit of the organization** (K-1). If an attacker uses up this limit first, the record about a real account is missing. | The most useful warning could be suppressed | The limit of each organization contains an own part that only these records may use |

### 2.3 Still open from version 1

| No. | Point | Why it matters | Proposal |
|---|---|---|---|
| K-6 | **One organization uses up
```

**CH-243** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-1

Old:

```text
the first start of each day for each account of an organization stays a single record (K-1).
```

New:

```text
the first start of each day for each **existing** account stays a single record in the log of its organization, inside the limit of this log. For unknown accounts, no such record is created (D-60/K-1; order inside the limit: K-17).
```

**CH-244** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-5

Old:

```text
The old link and all unfinished data of the setup end in the same step (K-5).
```

New:

```text
In the same step, the old link ends, temporary credentials end, and a stored password hash is deleted (D-60/K-5).
```

**CH-245** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-2, K-3, K-5

Old:

```text
The command never changes a completed account (D-64)." |
```

New:

```text
The command never changes a completed and activated account (D-64, D-60/K-5). Data of an unfinished setup never opens a session, contains no password as plain text, and becomes valid only when the setup is completed." |
| R-21 | FR-AUD-001, main flow | "The system stores actor, action, target, result …" | Add: "A failed sign-in to an **existing** account names its sign-in address, only in the log of its organization. For everything else that was typed, R-1 holds (D-60/K-2)." |
| R-22 | FR-AUD-003, new criterion 4 | — | "Reading the audit log is recorded (form: K-13)." In §7.4, add to "Administration": "audit log read." |
| R-23 | FR-IAM-004, FR-DEV-004, FR-ORG-003, alternative flows | — | Add to each: "While the storage state of D-66 holds, this action still works. It is confirmed only after the change and its record are stored (D-60/K-3; K-14 to K-16)." |
```

**CH-246** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-3

Old:

```text
5. A reserve is kept for the events of criterion 4. Failed sign-ins and summaries cannot use it.
```

New:

```text
5. A reserve is kept for the events of criterion 4. Failed sign-ins and summaries cannot use it. Its last part is kept for sign-out, ending a session, revoking a device, and disabling a user (D-60/K-3).
```

**CH-247** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-4

Old:

```text
A common limit holds for the whole server; every log keeps its guaranteed part (K-4).
```

New:

```text
A common limit holds for the whole server. Each organization, the platform log, the telemetry, and the reserve have an own guaranteed size (D-60/K-4). **All sizes are `OPEN` until the measurement in M1.**
```

**CH-248** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-1, K-3, K-4

Old:

```text
7. All limits also hold for parallel requests.
```

New:

```text
7. All limits also hold for parallel requests and for attacks with many accounts.
8. The steps when a limit is reached, and a controlled way to free the reserve on the server, are written down. Freeing removes no record before its retention ends, and it is recorded itself.
```

**CH-249** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Test demands

Old:

```text
**Existing tests to change**
```

New:

```text
| AT-153 | Security | FR-IAM-003/3, FR-AUD-004/1 | Cause starts of waiting times for an existing account twice on one day and once on the next, and for unknown accounts in a real and in an unknown organization | One single record per day for the existing account, only in its organization; **none** for unknown accounts; every record counts for the limit | M1 | Yes |
| AT-154 | Isolation | FR-AUD-001, FR-AUD-003 | Attack an existing account; read the logs as Owner and IT Administrator of this organization, as Read-only Operator, as a user of another organization, and as Platform Operator | The sign-in address is visible only for the first two; all others are refused or see nothing; reading is recorded | Log: M1. Reading: slice | Yes |
| AT-155 | Security | FR-IAM-001/3, FR-AUD-001/3 | Type marked texts and a password as organization and as address, below and above the limits and at overload; search audit logs, server log, telemetry, and error messages | No typed text of an unknown account and no hash of it anywhere, except the protected hash in the table for counting | M1 | Yes |
| AT-156 | Load | FR-AUD-004/1, /7 | Attack 5,000 existing and invented accounts of one organization in parallel | The log stays below its hourly and daily limit; other organizations are recorded normally | M1 | Yes |
| AT-157 | Recovery | FR-IAM-004, FR-AUD-004/5 | While the storage state holds, sign out and let a session reach its time limit; use the old session | The session has ended on the server; success is answered only after storing; a new sign-in gets 503 | F1: M1. F3: **before the pilot** | Yes |
| AT-158 | Recovery | FR-DEV-004, FR-ORG-003, FR-IAM-005 | While the storage state holds, a signed-in owner confirms the second factor, revokes a device, and disables a user; the last owner is tried too | Both work and are recorded; the device gets 401; the sessions of the user end; the last-owner rule holds | **Before the pilot** | Yes |
| AT-159 | Security | FR-IAM-008/3, /5 | Use the new link of S3 twice, twice at the same moment, and after 1 hour | Exactly one use works | Slice, step 1 | Yes |
| AT-160 | Security | FR-IAM-008/5 | Stop a setup after the password; try to sign in with it; create a new link; search database, logs, and memory files on the disk for the old password and its hash | No sign-in; after the new link, the hash is gone; no plain text anywhere. Backups can still contain the hash for up to 35 days. | Slice, step 1; complete with the second factor | Yes |
| AT-161 | Load | §7.1, NFR-OBS-004 | Fill the server log and the table for counting: with and without indexes in the calculation of size, with parallel writing, during the retention run, and with a full disk | Sizes are measured and reported; the service behaves as decided; no row that a sign-in limit needs is lost | M1: measurement. Limits (D-68): before the pilot | Yes |
| AT-162 | Recovery | FR-AUD-004/6, /8 | Free the reserve with the written steps, by a person who did not write them | Normal sign-in returns; no record is missing; the chain is valid; the action is recorded | **Before the pilot** | Yes |

**The eleven cases that the Product Owner demanded with K-1 to K-5**

| Case | Test |
|---|---|
| No first record of the day for an unknown account | AT-153 |
| Name of an existing account only for permitted readers of its own organization | AT-154 |
| Unknown typed text in no log | AT-155 |
| Many accounts cannot pass the limit of an organization | AT-156 |
| Sign-out and end of a session with a used-up reserve | AT-157 |
| Revoking a device and removing a user with a used-up reserve | AT-158 (disable, K-14) |
| No successful answer if an important action was not stored | AT-152 |
| Old link of an unfinished setup is invalid | AT-147 |
| New link works only once | AT-159 |
| S3 does not touch a completed operator account | AT-148 |
| Temporary credentials end | AT-160 |

**Existing tests to change**
```

**CH-250** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-2

Old:

```text
| AT-073 | Changing a summary is found |
```

New:

```text
| AT-073 | Changing a summary is found |
| AT-074 | Reading the log creates its own record (K-13) |
```

**CH-251** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-2

Old:

```text
| FR-IAM-001/3 | D-60/1, D-61 | AT-003, AT-145 |
```

New:

```text
| FR-IAM-001/3 | D-60/1, D-61, D-60/K-2 | AT-003, AT-145, AT-155 |
```

**CH-252** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-1, K-3

Old:

```text
| FR-IAM-003/3 | D-60/2, D-60/7 | AT-006, AT-113, AT-143 |
```

New:

```text
| FR-IAM-003/3 | D-60/2, D-60/7, D-60/K-1 | AT-006, AT-113, AT-143, AT-153 |
| FR-IAM-004, FR-DEV-004, FR-ORG-003 (alternative flows) | D-60/K-3 | AT-157, AT-158 |
```

**CH-253** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-5

Old:

```text
| FR-IAM-008/3 to /5 | D-64 | AT-100, AT-147, AT-148 |
```

New:

```text
| FR-IAM-008/3 to /5 | D-64, D-60/K-5 | AT-100, AT-147, AT-148, AT-159, AT-160 |
```

**CH-254** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-1, K-2, K-4

Old:

```text
| FR-AUD-004/1, /7 (new) | D-60/3 | AT-141, AT-142 |
```

New:

```text
| FR-AUD-001, FR-AUD-003/4 (new) | D-60/K-2 | AT-154 |
| FR-AUD-004/1, /7 (new) | D-60/3, D-60/K-1, D-60/K-4 | AT-141, AT-142, AT-156 |
```

**CH-255** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-3

Old:

```text
| FR-AUD-004/5 (new) | D-60/5 | AT-146 |
```

New:

```text
| FR-AUD-004/5 (new) | D-60/5, D-60/K-3 | AT-146, AT-157, AT-158 |
```

**CH-256** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-3

Old:

```text
| FR-AUD-004/6 (new) | D-66 | AT-144 |
```

New:

```text
| FR-AUD-004/6, /8 (new) | D-66, D-60/K-3 | AT-144, AT-162 |
```

**CH-257** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-68

Old:

```text
| NFR-OBS-004 (new) | D-60/6 | AT-098, AT-145, AT-149 |
```

New:

```text
| NFR-OBS-004 (new) | D-60/6; D-68 `OPEN` | AT-098, AT-145, AT-149, AT-161 |
```

**CH-258** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-5

Old:

```text
because AT-147 and AT-148 belong to step 1
```

New:

```text
because AT-147, AT-148, AT-159, and AT-160 belong to step 1
```

**CH-259** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-4

Old:

```text
Overload has measurable criteria (D-63)." | K-4, K-10 |
```

New:

```text
Overload has measurable criteria (D-63). Sizes for each organization and for the server are set after the measurement in M1 (D-60/K-4)." | K-8, K-10, D-68 |
```

**CH-260** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-1 to K-3

Old:

```text
Retention of 1 year is temporary (D-60/4)." | K-1, K-2, K-3, K-6, K-7 |
```

New:

```text
Retention of 1 year is temporary (D-60/4). A failed sign-in names an existing account only in the log of its organization (D-60/K-2). The last part of the reserve is kept for sign-out, ending sessions, revoking devices, and disabling users (D-60/K-3). Reading the log is recorded." | K-6, K-7, K-12 to K-17 |
```

**CH-261** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-4

Old:

```text
A warning comes before each limit." | K-11, D-29 |
```

New:

```text
A warning comes before each limit. Telemetry has an own size (D-60/K-4)." | K-11, D-29, D-68 |
```

**CH-262** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-5

Old:

```text
so that a mistake in the command cannot take it over (D-64)." | K-5 |
```

New:

```text
so that a mistake in the command cannot take it over (D-64). With a new link, the command deletes the unfinished credentials of the setup, and nothing else (D-60/K-5)." | — |
```

**CH-263** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-5

Old:

```text
and for the account only in the state "not completed."
```

New:

```text
for the account only in the state "not completed," and "delete" for the unfinished credentials of this account.
```

**CH-264** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-4, D-68

Old:

```text
| Growth of audit log, server log, and table for counting during an attack | Attack for a simulated day | Server limit (K-4), K-8, K-10, size of the reserve |
```

New:

```text
| Growth of audit log, server log, and table for counting during an attack, with indexes | Attack for a simulated day (AT-156, AT-161) | All sizes of D-60/K-4; K-8, K-10; D-68 |
| Parallel writing, retention run, and full disk | AT-161 | Behavior at the limits |
```

**CH-265** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-67

Old:

```text
**The answer names only M1; this needs a confirmation.**
```

New:

```text
**Not permitted without an own decision (D-67, `OPEN`).**
```

**CH-266** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-67

Old:

```text
| F1 only on own devices in the isolated test environment.
```

New:

```text
| Only own devices in the isolated test environment. F1:
```

**CH-267** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-3, D-68

Old:

```text
F3; AT-144 and AT-146 completely; limits of server log and table;
```

New:

```text
F3; AT-144, AT-146, AT-157, AT-158, and AT-162 completely; limits of server log and table (D-68);
```

**CH-268** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Open points

Old:

```text
| K-1 to K-11 | Need an answer or a measurement |
```

New:

```text
| K-6 to K-17, D-67, D-68 | Need an answer or a measurement |
| Nobody is signed in while D-66 holds | No device can be revoked until space is free (K-15) |
```

**CH-269** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Check

Old:

```text
1. Are all 8 answers, 5 interpretations, D-66, and S3 completely
```

New:

```text
1. Are all 8 answers, 5 interpretations, D-66, S3, and the answers to K-1 to K-5 completely
```

**CH-270** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Check

Old:

```text
and are all nine demanded cases covered?
```

New:

```text
and are all nine cases of the first and all eleven cases of the second answer covered?
```

**CH-271** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Files

Old:

```text
## 10. Changed files and repository

| File | Change |
|---|---|
| `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` | New |
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | §1.3 added; notes at D-52, D-54, D-57, D-58; row D-60 moved from §2 |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Condition 1; F3 as a condition of the pilot |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §5 added with old and new texts |
| `PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md`, `PHASE_04_D60_PRODUCT_OWNER_REVIEW.md`, `PHASE_04_OPERATOR_RECOVERY_OPTIONS.md` (all in `docs/product/`), `docs/implementation/PHASE_04_SECTION_5_DECISION_FINALIZATION_REPORT.md` | One line that points to the newer document |

**Not changed:** `SRS.md`, `ACCEPTANCE_TESTS.md`, traceability, decision records, and all other documents. No code, schema, migration, dependency, Docker, CI, or configuration was touched.

**Repository:** branch `main`, commit `e7ce375`; 12 changed files and 49 files that are not in Git yet, all in `docs/`; nothing staged. No reset, clean, stash, commit, or push was used.
```

New:

```text
## 10. Changed files and repository

| File | Change in version 2 |
|---|---|
| `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` | Answers K-1 to K-5; new points K-12 to K-17; requirements R-21 to R-23; tests AT-153 to AT-162 |
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | D-60/K-1 to D-60/K-5; D-67 and D-68 as `OPEN` |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Conditions for M1, slice, and pilot |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §6 with old and new texts |

The files changed with version 1 are listed in the changelog §5.

**Looked at and not changed:** `SRS.md`, `ACCEPTANCE_TESTS.md`, traceability, and ADR-005, 014, 015, and 025. Their changes are listed in §3 to §6, because K-12 to K-17 would change the texts again. No code, schema, migration, dependency, Docker, CI, or configuration was touched.

**Repository:** branch `main`, commit `e7ce375`; 12 changed files and 49 files that are not in Git yet, all in `docs/`; nothing staged. No reset, clean, stash, commit, or push was used.
```

**CH-272** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Next step

Old:

```text
1. The Product Owner answers K-1 to K-5 and, if possible, K-6 to K-11.
```

New:

```text
1. The Product Owner answers K-12 to K-17 and, if possible, K-6 to K-11 and D-67.
```

## 7. Part 5: answers to K-12 to K-17 and entry in requirements, tests, and decision records

Added on 2026-12-24. 93 changes, CH-273 to CH-365. Lists of tests in the rows "Verification," in the traceability §1 to §4, and in the mapping were created again by script and are not listed singly.

**CH-273** — `requirements/SRS.md`. Source: Version

Old:

```text
| Version | 1.2-draft |
```

New:

```text
| Version | 1.3-draft |
```

**CH-274** — `requirements/SRS.md`. Source: Status

Old:

```text
The complete document stays `PROPOSED`, because
```

New:

```text
The texts from D-60 to D-66 (volume of the audit log, storage, overload, operator setup) follow decisions that are `APPROVED WITH CONDITIONS`; **these texts are `PROPOSED` and not final** before an independent check. Open points: §11.3. The complete document stays `PROPOSED`, because
```

**CH-275** — `requirements/SRS.md`. Source: R-1, K-12

Old:

```text
3. Every attempt creates an audit record without the password; with an unknown organization, in the platform log. For an unknown organization or account, or a wrong form, the record contains only the reason, the network address, and the request number, **never the typed text and no hash of it,** because people sometimes type a password in the wrong field. How repeated blocked attempts are recorded is `OPEN` (D-60).
```

New:

```text
3. Every successful sign-in, and every failure up to the limits of FR-AUD-004/1, creates one audit record without the password; with an unknown organization, in the platform log. Further failures and blocked attempts are only counted (FR-AUD-004/2). For an unknown organization or account, or a wrong form, the record contains only the reason, the network address, and the request number, **never the typed text and no hash of it,** because people sometimes type a password in the wrong field. This holds for audit log, server log, and telemetry. Only the table for counting failures keeps a protected hash (D-61, D-60/K-12).
```

**CH-276** — `requirements/SRS.md`. Source: R-2

Old:

```text
Such a request is not an attempt (`PROPOSED`, not confirmed by the Product Owner; D-60, question 6).
```

New:

```text
Such a request is not an attempt and creates no audit record; it is counted in the telemetry (NFR-OBS-004).
```

**CH-277** — `requirements/SRS.md`. Source: R-3

Old:

```text
The state ends as soon as a place is free and no sign-in is waiting.
```

New:

```text
The state ends as soon as a place is free and no sign-in is waiting. The number of parallel calculations, the longest waiting time, the length of the queue, and the number of delayed answers are settings with documented values (D-63).
```

**CH-278** — `requirements/SRS.md`. Source: R-5

Old:

```text
**Exception, to be confirmed by the Product Owner:** if
```

New:

```text
**Exception (D-62):** if
```

**CH-279** — `requirements/SRS.md`. Source: R-4

Old:

```text
but never whether an account exists. |
```

New:

```text
but never whether an account exists.<br>7. In the storage state (FR-AUD-004/6), every sign-in request gets the same 503 as at overload, before limits, account, and password are checked. No answer shows which of the two states holds. The storage state needs no new audit record (D-66). |
```

**CH-280** — `requirements/SRS.md`. Source: R-6, K-1, K-12, K-17

Old:

```text
3. The start of a waiting time is recorded. [AC-01.2]
```

New:

```text
3. The start of a waiting time is recorded. Above the limits of FR-AUD-004, starts are combined in the summary. For each **existing** account, the first start of each day is a single record in the log of its organization (FR-AUD-004/10). For an unknown account, no such single record is created. The record is written after the answer, so that the time does not show whether the account exists. [AC-01.2]
```

**CH-281** — `requirements/SRS.md`. Source: R-23, K-3, K-16

Old:

```text
A request with an ended session is refused with 401. |
```

New:

```text
A request with an ended session is refused with 401. The sign-out cannot be stored: 503, and it is not confirmed. The browser removes its cookie, and the page says that the session can stay open on the server until its time limit. |
```

**CH-282** — `requirements/SRS.md`. Source: R-23, K-3

Old:

```text
Sessions in other browsers stay. |
```

New:

```text
Sessions in other browsers stay.<br>5. Sign-out also works in the storage state (FR-AUD-004/6). The time limits of criterion 2 need no storage and hold in every state. |
```

**CH-283** — `requirements/SRS.md`. Source: K-15

Old:

```text
The check fails or is cancelled: nothing changes. |
```

New:

```text
The check fails or is cancelled: nothing changes. The check succeeds, but the action cannot be stored: the action is refused with 503 and is not performed. |
```

**CH-284** — `requirements/SRS.md`. Source: K-15

Old:

```text
2. The refusal comes from the server, not only from the console. |
```

New:

```text
2. The refusal comes from the server, not only from the console.<br>3. In the storage state (FR-AUD-004/6), a signed-in user can still make this check. It holds only for the own session and gives no additional right. **A successful check is not a result of the action:** revoking a device or disabling a user is confirmed only after its own change and record are stored. |
```

**CH-285** — `requirements/SRS.md`. Source: R-7, D-64, K-5

Old:

```text
An operator account already exists: the command is refused and changes nothing, because recovery is not built (D-57). A link that expired before its first use is part of the same open question. |
```

New:

```text
**The account is not completed** (for example, the link expired): the command creates a new link and can correct the address. In the same step, the old link ends, temporary credentials end, and a stored password hash is deleted. **The account is completed:** the command is refused and changes nothing, because recovery is not built (D-57). |
```

**CH-286** — `requirements/SRS.md`. Source: R-8

Old:

```text
and each use of the command is recorded.
```

New:

```text
and each use of the command is recorded in the platform log, also a refused one. The link never appears in a log.
```

**CH-287** — `requirements/SRS.md`. Source: R-9

Old:

```text
It never creates an account. |
```

New:

```text
It never creates an account.<br>5. A new link makes the old one useless at once. At most one operator account and one valid link of this kind exist. The command never changes a completed account. Data of an unfinished setup never opens a session and contains no password as plain text; the credentials become valid only when the setup is completed (D-64, D-60/K-5). |
```

**CH-288** — `requirements/SRS.md`. Source: R-13

Old:

```text
If one record cannot be stored, nothing is created. |
```

New:

```text
If one record cannot be stored, nothing is created. A refused creation is recorded only in the platform log; a wrong form without the typed text (D-65). |
```

**CH-289** — `requirements/SRS.md`. Source: K-16

Old:

```text
The change would remove the last active owner: 409, and nothing changes. |
```

New:

```text
The change would remove the last active owner: 409, and nothing changes. The change cannot be stored: 503, and nothing changes. |
```

**CH-290** — `requirements/SRS.md`. Source: K-14, K-3

Old:

```text
even with two requests at the same time. [AC-02.3] |
```

New:

```text
even with two requests at the same time. [AC-02.3]<br>4. "Removing a user" means **disabling** with this function. There is no operation that deletes a user and no additional state; data is deleted only by retention (§7.1). Disabling is recorded, and it also works in the storage state (FR-AUD-004/6). |
```

**CH-291** — `requirements/SRS.md`. Source: K-19

Old:

```text
and the operations view shows a warning. |
```

New:

```text
and the operations view shows a warning. If the record about a deletion cannot be stored, nothing is deleted; how the run works with used-up storage is `OPEN` (K-19, §11.3). |
```

**CH-292** — `requirements/SRS.md`. Source: K-16

Old:

```text
The device is already revoked or retired: 409. |
```

New:

```text
The device is already revoked or retired: 409. The revocation cannot be stored: 503, and the device is **not** shown as revoked. |
```

**CH-293** — `requirements/SRS.md`. Source: R-23, K-3, K-15

Old:

```text
3. Waiting tasks are cancelled. |
```

New:

```text
3. Waiting tasks are cancelled.<br>4. Revoking also works in the storage state (FR-AUD-004/6). It is confirmed only after the change and its record are stored. |
```

**CH-294** — `requirements/SRS.md`. Source: R-21

Old:

```text
and network address in the same step. |
```

New:

```text
and network address in the same step. A failed sign-in to an **existing** account names its sign-in address, only in the log of its organization (D-60/K-2). |
```

**CH-295** — `requirements/SRS.md`. Source: R-11

Old:

```text
The record cannot be stored: the administrative action is not performed. |
```

New:

```text
The record cannot be stored: the action is not performed. The same holds for a sign-in and for every event in FR-AUD-004/4. Such a refusal is counted in the telemetry, because it cannot be recorded here. |
```

**CH-296** — `requirements/SRS.md`. Source: R-10, K-13

Old:

```text
in each affected log. [AC-04.1]
```

New:

```text
in each affected log. [AC-04.1] **Exceptions:** failed and blocked sign-ins above the limits of FR-AUD-004 stand in a summary; reading the audit log follows FR-AUD-003/4.
```

**CH-297** — `requirements/SRS.md`. Source: K-13

Old:

```text
No results: an empty list, not an error. |
```

New:

```text
No results: an empty list, not an error. The record of criterion 4 cannot be stored: 503, and no content is shown. |
```

**CH-298** — `requirements/SRS.md`. Source: R-22, K-13

Old:

```text
with the version. |
```

New:

```text
with the version.<br>4. Reading is recorded at most once per user and clock hour. The record is stored **before** the first content of this hour is shown, so that a stop of the server cannot lose the fact. It contains user, organization, start and end of this hour, and the kind of action. Further pages, filters, and parallel requests in the same hour create no record. |
```

**CH-299** — `requirements/SRS.md`. Source: R-12, K-3, K-4, K-16, K-17

Old:

```text
(no text; the requirement is new)
```

New:

```text
#### FR-AUD-004 — Volume and storage of the audit log

| Field | Content |
|---|---|
| Priority | MUST |
| Actor | System |
| Description | The number of records about failed sign-ins is limited, and important events keep their place in the storage. |
| Preconditions | None. |
| Main flow | 1. Failures are recorded singly up to a limit.<br>2. Above it, they are counted and stand in a summary.<br>3. When storage runs low, important events use a reserve.<br>4. When enough storage is free again, normal work returns. |
| Alternative flow | **Storage state:** sign-in gets 503 for everybody. Sign-out, ending a session, the repeated check of the second factor, revoking a device, and disabling a user still work; other changes are refused with 503. **The last part of the reserve is used up too:** criterion 9. |
| Acceptance criteria | 1. Each log creates at most 200 single records for failed sign-ins per hour and 2,000 per day. In addition, a limit for the whole server holds. Each organization, the platform log, the telemetry, and the reserve have an own guaranteed size. **These sizes are `OPEN`** until the measurement in M1 (D-60/K-4).<br>2. Failures above a limit and blocked attempts are counted. At the end of each waiting time of 15 minutes, one summary contains number, first and last time, and kind of limit. `OPEN`: attacks that start no waiting time (K-7) and the limit for combined starts and summaries (K-8).<br>3. If the server stopped or a count is not complete, the summary has the state `INCOMPLETE`. After a start, every ended waiting time without a summary gets exactly one.<br>4. These events are always single records, stored before a successful answer: successful sign-in, sign-out, early end of a known browser, change of second factor or password, every administrative change, enrollment, revocation, creation of an organization, operator setup, retention, audit check, and restore. Failed attempts may be recorded after the answer.<br>5. A reserve is kept for the events of criterion 4. Failed sign-ins, starts of waiting times, and summaries cannot use it. Its last part is kept for sign-out, ending a session, revoking a device, and disabling a user. **The reserve (F3) is mandatory before the pilot.** Only in local tests of M1 may the service stop recording and refuse instead (F1). F1 in the first slice is `OPEN` (D-67).<br>6. The storage state begins before the reserve is used up, and ends only when clearly more storage is free than at its beginning.<br>7. All limits also hold for parallel requests, for many accounts, for many organizations, and for all kinds of records together.<br>8. The steps for each limit and a controlled way to free storage on the server are written down. Freeing removes no record before its retention ends, keeps the chain verifiable, and is recorded.<br>9. If the last part of the reserve is used up too, every action of criterion 4 is refused with 503 and is not performed. Change and record are stored together or not at all, also when the server stops in between. After an unclear result, the present state can be read. Repeating an action that was already stored has no second effect and creates no second record of success.<br>10. In the log of an organization, records about the first start of a waiting time per day and existing account have an own share with an own upper limit; other records cannot use it. Its size is `OPEN` until the measurement in M1. If the share is used up, further starts are combined in the summary with the number of affected existing accounts. The limits for sign-in still hold, and neither the reserve nor another share is used. |
| Dependencies | FR-AUD-001, FR-AUD-002, FR-IAM-003 |
| Security | An attacker must not be able to fill the storage, hide an attack, or suppress important records. **Not solved:** if nobody is signed in while the storage state holds, nobody can revoke a device until storage is free on the server (D-69, blocker before the pilot). |
| Verification | — |
```

**CH-300** — `requirements/SRS.md`. Source: R-14, K-16

Old:

```text
| With waiting time; **at sign-in without it.** At sign-in it comes before every 401. |
```

New:

```text
| With waiting time; **at sign-in without it.** At sign-in it comes before every 401. Also used when storage runs low (FR-AUD-004); then the action was **not** performed. |
```

**CH-301** — `requirements/SRS.md`. Source: R-14

Old:

```text
, and how repeated blocked sign-ins are recorded (D-60).
```

New:

```text
. Open points about the audit log: §11.3.
```

**CH-302** — `requirements/SRS.md`. Source: R-15

Old:

```text
Backups can contain it for up to 35 days after the deletion. |
```

New:

```text
Backups can contain it for up to 35 days after the deletion. Maximum size `OPEN` (K-10, D-68). |
```

**CH-303** — `requirements/SRS.md`. Source: R-16, R-17

Old:

```text
| Organization or platform | P, C | 1 year |
```

New:

```text
| Organization or platform | P, C | 1 year; temporary technical rule until D-15 is answered (D-60/4) |
| OperationalRecord | Hourly record about overload and storage; **not** audit evidence and not part of a chain | hour, kind, start, end, number | refers to no account and no typed text | Platform | — | `OPEN` (K-11) |
```

**CH-304** — `requirements/SRS.md`. Source: R-18

Old:

```text
| Access | sign-in success and failure, waiting time,
```

New:

```text
| Access | sign-in success and failure, waiting time, summary of blocked sign-ins,
```

**CH-305** — `requirements/SRS.md`. Source: R-18

Old:

```text
policy archived |
| Platform | release registered;
```

New:

```text
policy archived |
| Platform | operator setup link created, created again, or refused; storage state begins and ends, if a record can be stored; storage freed; release registered;
```

**CH-306** — `requirements/SRS.md`. Source: R-22, K-13

Old:

```text
group created, changed, deleted; export |
```

New:

```text
group created, changed, deleted; export; audit log read (FR-AUD-003/4) |
```

**CH-307** — `requirements/SRS.md`. Source: R-13

Old:

```text
because no organization exists (`PROPOSED`, not confirmed by the Product Owner).
```

New:

```text
because no organization exists (D-65).
```

**CH-308** — `requirements/SRS.md`. Source: R-19

Old:

```text
at overload 503 for everyone (FR-IAM-001/5).
```

New:

```text
at overload 503 for everyone (FR-IAM-001/5). The number of records is limited by FR-AUD-004.
```

**CH-309** — `requirements/SRS.md`. Source: R-20

Old:

```text
(no text; the requirement is new)
```

New:

```text
| NFR-OBS-004 | Operational records and sizes | Requests refused because of overload or storage are counted and recorded once per hour, apart from audit log and server log. Sizes of audit log, server log, table for counting, and telemetry are measured, with a warning before each limit. The server log has a maximum size; its oldest lines are removed first. Limits: `OPEN` (D-68, K-10, K-11). | One record per hour with start, end, and number; no account, no typed text, no hash. A flood of requests does not remove it. Each warning comes before its limit. | — |
```

**CH-310** — `requirements/SRS.md`. Source: Open points

Old:

```text
(no text; the section is new)
```

New:

```text
### 11.3 Open points from D-60 to D-69

The decisions are in the register §1.3. **None of these points is answered.** K-6 to K-11 are explained in `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` §2.3.

| Point | Affected | Question | Latest point |
|---|---|---|---|
| K-6 | FR-AUD-004 | One organization uses up its part of the reserve | Before F3 is built |
| K-7 | FR-AUD-004/2 | Attack that starts no waiting time | M1 |
| K-8 | FR-AUD-004/2 | Limit for combined starts and summaries | M1 |
| K-9 | FR-AUD-001 | A signed-in user fills the log with refusals | Before the slice |
| K-10, D-68 | §7.1, NFR-OBS-004 | Size limits of server log and table for counting | Measured in M1; before the pilot |
| K-11 | NFR-OBS-004 | Storage and retention of the hourly records | M1 |
| K-18 | FR-AUD-003/4 | In the storage state, may an owner start to read the audit log? The present text says no if the record cannot be stored. Then the log cannot be read at the moment when it is needed most. | Before F3 is built |
| K-19 | FR-ORG-005, FR-AUD-004/8 | Retention and freeing storage must write a record themselves. Without an own place, they could be blocked by the same full storage. | Before F3 is built |
| K-20 | FR-AUD-003/4 | "Time range" of a reading record: the clock hour of reading (entered), or the range of the filter? | Before reading is built |
| D-67 | FR-AUD-004/5 | F1 in the first slice | Before the slice |
| D-69 | FR-AUD-004, FR-DEV-004 | Revoking a device when nobody can sign in and storage is used up. Proposal: `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` | **Blocker before the pilot** |
```

**CH-311** — `requirements/USER_STORIES.md`. Source: Version

Old:

```text
| Version | 1.1-draft, 2026-12-24 |
```

New:

```text
| Version | 1.2-draft, 2026-12-24 |
```

**CH-312** — `requirements/USER_STORIES.md`. Source: FR-AUD-004

Old:

```text
(new story)
```

New:

```text
US-041
```

**CH-313** — `requirements/ACCEPTANCE_TESTS.md`. Source: Version

Old:

```text
| Version | 1.2-draft, 2026-12-24 |
```

New:

```text
| Version | 1.3-draft, 2026-12-24 |
```

**CH-314** — `requirements/ACCEPTANCE_TESTS.md`. Source: Status

Old:

```text
except D-57, which is deferred.
```

New:

```text
except D-57, which is deferred. The tests of §3.1 and the changes for D-60 to D-66 are `PROPOSED`, not final before an independent check.
```

**CH-315** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-1

Old:

```text
AT-003: One record for each attempt (repeated blocked attempts: `OPEN`, D-60).
```

New:

```text
AT-003: One record for each success and for each failure below the limits of FR-AUD-004/1; blocked attempts: AT-142, AT-143.
```

**CH-316** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-6

Old:

```text
AT-006: The waiting time is recorded.
```

New:

```text
AT-006: The start of the waiting time is recorded; at its end, one summary contains the number of blocked attempts.
```

**CH-317** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-13

Old:

```text
AT-013: each refused one has one record in the platform log.
```

New:

```text
AT-013: each refused one has one record in the platform log, at a wrong form without the typed text.
```

**CH-318** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-15

Old:

```text
AT-021: the one of 23 hours stays.
```

New:

```text
AT-021: the one of 23 hours stays, also when the table for counting has reached its limit (value `OPEN`, D-68).
```

**CH-319** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-10

Old:

```text
AT-070: Exactly one complete record for each in each affected log.
```

New:

```text
AT-070: Exactly one complete record for each in each affected log; exceptions only as in FR-AUD-001/1 (summary, reading).
```

**CH-320** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-12

Old:

```text
AT-073: Change, remove, and insert records directly in the database,
```

New:

```text
AT-073: Change, remove, and insert records directly in the database, also a summary,
```

**CH-321** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-20

Old:

```text
AT-098: numbers are correct.
```

New:

```text
AT-098: numbers are correct. Hourly records: AT-145, AT-149.
```

**CH-322** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-7

Old:

```text
AT-100: run the command again. |
```

New:

```text
AT-100: run the command again after the completion. Account not completed: AT-147. |
```

**CH-323** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-6

Old:

```text
AT-113: All refusals of the password step are the same 401.
```

New:

```text
AT-113: All refusals of the password step are the same 401. The first start of the day is a single record only for the existing account (AT-153).
```

**CH-324** — `requirements/ACCEPTANCE_TESTS.md`. Source: R-1 to R-23, K-12 to K-17

Old:

```text
(no text; the section is new)
```

New:

```text
§3.1 with AT-141 to AT-171
```

**CH-325** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-69

Old:

```text
(new planned test)
```

New:

```text
| AT-172 | FR-AUD-004, FR-DEV-004, FR-IAM-004 | Storage is used up, no session exists, and no operator can sign in. A stolen device is still active. Follow only the written steps. Then compare revocations, sessions, and the chain. | Agent access can be closed at once; storage is freed without loss of evidence; sign-in returns; the device is revoked before agent access opens again; every step is recorded. | D-69 | Before the pilot |
```

**CH-326** — `requirements/ACCEPTANCE_TESTS.md`. Source: Slice

Old:

```text
(PA-11), and AT-132 (PA-15). See §4.
```

New:

```text
(PA-11), and AT-132 (PA-15). See §4.

**Tests of §3.1** with the stage "M1" or "Slice" are added to the 41 tests when their texts are final. The number 41 is not changed before that.
```

**CH-327** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: Version

Old:

```text
| Version | 1.2-draft, 2026-12-24 |
```

New:

```text
| Version | 1.3-draft, 2026-12-24 |
```

**CH-328** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: Status

Old:

```text
**No text below is finally approved:**
```

New:

```text
ADR-005, 014, 015, and 025 contain proposals from D-60 to D-68; a decision of the Product Owner there is **not** an approval of the record. **No text below is finally approved:**
```

**CH-329** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-64, K-2, K-5, K-13

Old:

```text
ADR-005: (no text; rows are new)
```

New:

```text
ADR-005: 
| Proposal from D-64 and D-60/K-5 | **S3 (operator setup) and recovery are separate.** S3 works only while the operator account is not completed: the server command may add the account, replace its link, correct the address, and delete the unfinished credentials. **The database itself refuses every change of a completed account by this command,** so that a mistake in the command cannot take it over. Recovery of a completed account needs own rights and is not built (D-57, `DEFERRED`). The new rights "change" and "delete" are exceptions for the list that AT-107 compares. |
| Proposal from D-60/K-2 and K-13 | The name of an attacked existing account and the records about reading stand only in the log of the organization and follow its row rules. The table for counting belongs to the platform and contains only a protected hash. |
| History | Before D-64, the command could only read and add; an expired link was part of D-57. |
```

**CH-330** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-60 to D-63, D-66, K-4, K-17

Old:

```text
ADR-014: Whether an additional limit protects the audit log is `OPEN` (D-60).
```

New:

```text
ADR-014: Records of failed sign-ins have their own limits (D-60).
| Proposal from D-60 to D-63 | Blocked sign-ins are counted in memory; the start of a waiting time stays in the database. A stop of the server loses counts, and the summary is then `INCOMPLETE`. Limits hold for each log and for the server; existing accounts have an own share with an own upper limit (D-60/K-17). A limit is checked and used in one step, so that parallel requests cannot pass it. Overload has measurable criteria (D-63). Sizes are `OPEN` until the measurement in M1 (D-60/K-4, D-68). |
| D-52, both versions | **Version 1** (`APPROVED`): at overload, every sign-in gets the same 503 before limits and account. **Version 2** (`APPROVED WITH CONDITIONS`): version 1, and in addition the same 503 when the audit storage is nearly used up (D-66), and the exception for the time of delayed answers (D-62). If version 2 is not made final, version 1 stays valid. |
| History | Before D-60, this record said that an additional limit for the audit log is `OPEN`. |
```

**CH-331** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-60, D-66, K-2, K-3, K-12 to K-16

Old:

```text
ADR-015: **`OPEN` (D-60):** records of repeated blocked sign-ins, their number, and the behavior when storage is full.
```

New:

```text
ADR-015: Records of repeated blocked sign-ins and the behavior with full storage: see the proposals below.
| Proposal from D-60: volume | Failed sign-ins above a limit stand in a summary, which is a normal record of the chain; the form of the chain does not change. Unknown accounts are never named (D-61, K-12); existing ones only in the log of their organization (K-2). Reading is one record per user and hour, stored before the content is shown, because records can never be changed later (K-13). Retention of 1 year is temporary until D-15. |
| Proposal from D-60/5, D-66, K-3, K-15, K-16: storage | Order: normal part, reserve, storage state, last part, refusal. **F1** (no reserve; refuse when nothing can be stored) is permitted only in local tests of M1; for the first slice it is `OPEN` (D-67). **F3** (reserve) is mandatory before the pilot. In the storage state, sign-in gets 503 (D-66); sign-out, ending a session, the repeated check of the second factor, revoking a device, and disabling a user use the last part. If that is used up too, they get 503. Change and record are one transaction, so that no partly performed action exists. The reserve must also cover the log files of the database, not only the tables. |
| Not solved | Nobody signed in while storage is used up (D-69, blocker before the pilot); K-6 to K-9, K-18, K-19 |
| History | Before D-60, number of records and behavior with full storage were `OPEN`. |
```

**CH-332** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-60/6, D-65, D-68

Old:

```text
ADR-025: (no text; rows are new)
```

New:

```text
ADR-025: 
| Proposal from D-60/6, D-65, and D-68 | Overload and storage are recorded once per hour, apart from the request lines, so that a flood does not remove them. These records are **not** audit evidence and contain no account, no typed text, and no hash. Refusals that cannot be stored in the audit log are counted here. The server log has a maximum size, and a warning comes before each limit. Sizes and retention are `OPEN` (D-68, K-10, K-11). |
| History | Before D-60, this record had no size limits and no separate operational records. |
```

**CH-333** — `architecture/SECURITY_ARCHITECTURE.md`. Source: D-60

Old:

```text
- **`OPEN` (D-60):** how repeated blocked sign-ins are recorded. Without an answer, one address could fill the log: `docs/product/PHASE_04_AUDIT_LOG_VOLUME_OPTIONS.md`.
```

New:

```text
- **Repeated blocked sign-ins** stand in a summary; number of records, reserve, and behavior with full storage: FR-AUD-004 and ADR-015 (`PROPOSED`, D-60).
- **Reading the log** is recorded once per user and hour, before the first content is shown (FR-AUD-003/4).
```

**CH-334** — `architecture/BACKEND_ARCHITECTURE.md`. Source: D-60, D-66

Old:

```text
When and how a blocked attempt is recorded is `OPEN` (D-60).
```

New:

```text
A blocked attempt is only counted (FR-AUD-004). The storage state (D-66) is checked together with step (1) and gives the same 503.
```

**CH-335** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-60

Old:

```text
**Without a limit during an attack on sign-in: `OPEN` (D-60)**
```

New:

```text
During an attack limited by FR-AUD-004; sizes `OPEN` until the measurement in M1
```

**CH-336** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-64

Old:

```text
The tables of the slice are added to this list when they are built.
```

New:

```text
The tables of the slice are added to this list when they are built. **Not in this table yet:** the operator command needs additional rights for an account that is not completed (D-64). They are a proposal in ADR-005.
```

**CH-337** — `architecture/OBSERVABILITY_AND_OPERATIONS.md`. Source: R-20

Old:

```text
| Health check | Public `/health`
```

New:

```text
| Operational records (`PROPOSED`, NFR-OBS-004) | Own storage, apart from audit log and server log | Once per hour: requests refused because of overload or storage; no account, no typed text; not audit evidence |
| Health check | Public `/health`
```

**CH-338** — `architecture/OBSERVABILITY_AND_OPERATIONS.md`. Source: D-69

Old:

```text
| Disk above 80% | Check database and logs |
```

New:

```text
| Disk above 80% | Check database and logs |
| Reserve of the audit log in use, or storage state (FR-AUD-004) | Follow the written steps for freeing storage. They do not exist yet: `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` (blocker before the pilot, D-69) |
```

**CH-339** — `architecture/THREAT_MODEL.md`. Source: D-60

Old:

```text
NFR-SEC-005, NFR-SCALE-002 | AT-083, AT-093 |
```

New:

```text
NFR-SEC-005, NFR-SCALE-002, FR-AUD-004, NFR-OBS-004 | AT-083, AT-093, AT-141, AT-142, AT-144, AT-146, AT-149, AT-156, AT-168, AT-171 |
```

**CH-340** — `architecture/THREAT_MODEL.md`. Source: D-60, D-69

Old:

```text
repeated blocked sign-ins can fill the audit log until D-60 is decided;
```

New:

```text
full audit storage stops sign-in for everyone (D-66); **if nobody is signed in then, no device can be revoked until storage is free (D-69, not solved, blocker before the pilot);**
```

**CH-341** — `architecture/THREAT_MODEL.md`. Source: D-64

Old:

```text
stays locked out until D-57 is decided. |
```

New:

```text
stays locked out until D-57 is decided. The command for an unfinished setup (D-64) must never change a completed account (AT-147, AT-148). |
```

**CH-342** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: FR-AUD-004

Old:

```text
| FR-AUD-003 | Read the audit log | B-AUDIT, W-CONSOLE | T-19 | AT-074, AT-122 |
```

New:

```text
| FR-AUD-003 | Read the audit log | B-AUDIT, W-CONSOLE | T-19 | AT-074, AT-122 |
| FR-AUD-004 | Volume and storage of the audit log | B-AUDIT, B-IAM, B-OPS | — | — |
```

**CH-343** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: NFR-OBS-004

Old:

```text
| NFR-OBS-003 | Measurements | B-OPS | — | AT-098 |
```

New:

```text
| NFR-OBS-003 | Measurements | B-OPS | — | AT-098 |
| NFR-OBS-004 | Operational records and sizes | B-OPS | — | — |
```

**CH-344** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: FR-AUD-004

Old:

```text
| B-AUDIT | Audit | FR-AUD-001, FR-AUD-002, FR-AUD-003 |
```

New:

```text
| B-AUDIT | Audit | FR-AUD-001, FR-AUD-002, FR-AUD-003, FR-AUD-004 |
```

**CH-345** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: NFR-OBS-004

Old:

```text
NFR-OBS-001, NFR-OBS-002, NFR-OBS-003 |
```

New:

```text
NFR-OBS-001, NFR-OBS-002, NFR-OBS-003, NFR-OBS-004 |
```

**CH-346** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: AT-172

Old:

```text
The 19 planned tests
```

New:

```text
The 20 planned tests
```

**CH-347** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: Version

Old:

```text
created again after D-02 and D-36 to D-59 |
```

New:

```text
created again after D-02 and D-36 to D-66 (K-1 to K-5, K-12 to K-17) |
```

**CH-348** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: AT-172

Old:

```text
The 19 planned tests
```

New:

```text
The 20 planned tests
```

**CH-349** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: Traceability

Old:

```text
(new section)
```

New:

```text
## 5. Decisions, requirements, tests, records, and risks (D-60 to D-69)

Written by hand; sections 1 to 4 come from the script. All decisions here are `APPROVED WITH CONDITIONS` and not final, except where another state is named. Threats: `THREAT_MODEL.md`.

| Decision | Criteria | Tests | ADR | Threat or risk | Mitigation |
|---|---|---|---|---|---|
| D-60/1, D-60/3, K-4 | FR-AUD-004/1, /2, /7 | AT-141, AT-142, AT-156, AT-171 | 014, 015 | T-22: log is filled | Limits for each log and for the server; sizes `OPEN` |
| D-60/2 | FR-AUD-004/2, /3 | AT-006, AT-143 | 014, 015 | Counts are lost at a stop | `INCOMPLETE` |
| D-60/4 | §7.1 AuditEvent | AT-021 | 015 | Legal retention unknown | Temporary rule; D-15 `OPEN` |
| D-60/5 | FR-AUD-004/5 | AT-144, AT-146 | 015 | T-22: storage is used up | F3 before the pilot; D-67 `OPEN` |
| D-60/6, D-65 | NFR-OBS-004, FR-IAM-001/5, FR-ORG-001/6 | AT-013, AT-145, AT-149 | 025 | Overload leaves no trace | Hourly record apart from the server log |
| D-60/7, K-1, K-17 | FR-IAM-003/3, FR-AUD-004/10 | AT-153, AT-156, AT-170 | 014 | T-15: attack hides its target | Own share with an own limit |
| D-60/8, K-16 | FR-AUD-004/4, /9, FR-AUD-001 | AT-152, AT-168, AT-169 | 015 | Wrong confirmation, partly performed action | One transaction; 503; no second effect |
| D-61, K-2, K-12 | FR-IAM-001/3, FR-AUD-001 | AT-003, AT-154, AT-155, AT-163 | 005, 015 | Typed password or account in a log | No typed text; hash only for counting |
| K-13 | FR-AUD-003/4 | AT-154, AT-164, AT-165 | 005, 015 | T-19: reading without a trace | Record before the content; K-18, K-20 `OPEN` |
| K-14 | FR-ORG-003/4 | AT-158, AT-166 | 015 | Scope grows; two meanings | "Remove" is "disable" |
| K-3, K-15 | FR-IAM-004/5, FR-IAM-005/3, FR-DEV-004/4 | AT-157, AT-158, AT-167 | 015 | Stolen device stays active | Last part of the reserve |
| D-62, D-63 | FR-IAM-001/5, /6 | AT-002, AT-150, AT-151 | 014 | T-15, T-22 | Limited delay; measured criteria |
| D-64, K-5 | FR-IAM-008/3 to /5 | AT-100, AT-147, AT-148, AT-159, AT-160 | 005 | T-18: takeover of the operator | Only accounts that are not completed; D-57 stays `DEFERRED` |
| D-66 | FR-IAM-001/7, FR-AUD-004/6, /8 | AT-144, AT-162 | 014, 015 | T-22: sign-in stops for everybody | Reserve, warnings, tried steps |
| D-68 (`OPEN`) | NFR-OBS-004 | AT-149, AT-161 | 025 | Other logs fill the disk | Measurement in M1 |
| **D-69 (`OPEN`)** | FR-AUD-004/8, FR-DEV-004 | AT-162, AT-172 (planned) | 015 | **Nobody can revoke a device** | **None yet; blocker before the pilot** |
```

**CH-350** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: K-12 to K-17

Old:

```text
D-64 was taken out of D-57. Recovery
```

New:

```text
**Answers to K-12 to K-17 of the change specification**

Given on 2026-12-24, after K-1 to K-5. **Not final.** The texts are entered as `PROPOSED` in SRS, tests, and decision records.

| Part | Question | Decision with its conditions | Status |
|---|---|---|---|
| D-60/K-12 | How are failures of unknown accounts recorded? | No single first record of the day. Normal failures may be recorded up to the limit, without the typed text. Unknown typed text never enters audit or server logs. Only the table for counting contains the protected hash. Checked against D-54 and D-61: no contradiction | `APPROVED WITH CONDITIONS` |
| D-60/K-13 | How is reading the audit log recorded? | At most one record per user and hour. Pages create no own record. Combining must not lose the fact of reading. The record contains user, organization, time range, and kind of action. Permission and separation of organizations stay | `APPROVED WITH CONDITIONS` |
| D-60/K-14 | What does "removing a user" mean? | The existing function for disabling. No delete function and no new state. The same word is used in requirements, tests, and decision records. Disabling is recorded | `APPROVED WITH CONDITIONS` |
| D-60/K-15 | Does the repeated check of the second factor work while the reserve is used up? | Yes, for signed-in users, within their session and permission. A successful check does not make the revocation successful; its result must be stored reliably | `APPROVED WITH CONDITIONS` |
| D-60/K-16 | What happens when the last reserve is used up too? | A new important action is refused with 503 and never confirmed. Rules for repetition and return after a partly finished or unclear result. Every change of a security state is stored before success is answered | `APPROVED WITH CONDITIONS` |
| D-60/K-17 | How are records about existing accounts protected? | Own share inside the limit of the organization. Other records cannot use it. It has its own upper limit. Size after the measurement in M1. The behavior at the limit is documented (FR-AUD-004/10) | `APPROVED WITH CONDITIONS`; size `OPEN` |

D-64 was taken out of D-57. Recovery
```

**CH-351** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-69

Old:

```text
| Before the pilot | `OPEN` |
| D-35 | Which method
```

New:

```text
| Before the pilot | `OPEN` |
| D-69 | How is a device revoked if storage is used up and nobody can sign in? | **Known risk, not solved.** Proposal: `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` | **Blocker before the pilot** | `OPEN` |
| D-35 | Which method
```

**CH-352** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: History

Old:

```text
followed later on the same day.
```

New:

```text
followed later on the same day, then the answers to K-12 to K-17 and the open question D-69.
```

**CH-353** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: K-12 to K-17

Old:

```text
K-1 to K-5 are answered. **Open for M1 parts 7 to 9:** the texts and the points K-12 to K-17 in `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` |
```

New:

```text
K-1 to K-5 and K-12 to K-17 are answered, and their texts are entered as `PROPOSED`. **Open for M1 parts 7 to 9:** the independent check (`docs/implementation/PHASE_04_D60_INDEPENDENT_REVIEW_PACKAGE.md`) and K-7, K-8, K-10, K-11 (SRS §11.3) |
```

**CH-354** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-69

Old:

```text
| F1 in the first slice (D-67, `OPEN`)
```

New:

```text
| **Revoking a device when storage is used up and nobody can sign in (D-69, `OPEN`)**; written steps and AT-172 | **Blocker before the pilot** |
| K-6, K-18, and K-19 (SRS §11.3) | Before F3 is built |
| K-9 (SRS §11.3) | Before the slice |
| F1 in the first slice (D-67, `OPEN`)
```

**CH-355** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Version

Old:

```text
| Version | 2. Version 1 had K-1 to K-5 open. All replaced texts are in `PHASE_04_DECISION_ENTRY_CHANGELOG.md` §6. |
```

New:

```text
| Version | 3. Version 1 had K-1 to K-5 open, version 2 K-12 to K-17. All replaced texts are in `PHASE_04_DECISION_ENTRY_CHANGELOG.md` §6 and §7. |
```

**CH-356** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Version

Old:

```text
and to K-1 to K-5 of version 1 |
```

New:

```text
to K-1 to K-5 of version 1, and to K-12 to K-17 of version 2 |
```

**CH-357** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: State

Old:

```text
| State of the texts below | `PROPOSED`. They are **not** entered in `SRS.md`, `ACCEPTANCE_TESTS.md`, the traceability, or the decision records. |
```

New:

```text
| State of the texts below | **Entered** on 2026-12-24 in `SRS.md`, `ACCEPTANCE_TESTS.md`, the traceability, and ADR-005, 014, 015, and 025, all as `PROPOSED`. **Valid is the text there;** §3 to §6 show the preparation, §3.1 the differences. |
```

**CH-358** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-12 to K-17

Old:

```text
**Found while comparing the answers with the present requirements. Not decided here.** They are needed before the texts can be entered.
```

New:

```text
**The Product Owner answered K-12 to K-17** on 2026-12-24: `APPROVED WITH CONDITIONS`, not final. The complete texts are in the register §1.3. The table stays as the history of the questions. Two answers differ from the proposal: K-13 demands that the fact of reading is never lost, so the record is stored before the content and contains no number of requests; K-17 adds an own upper limit.
```

**CH-359** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: R comparison

Old:

```text
### FR-AUD-004, proposed criteria
```

New:

```text
### 3.1 Comparison of the 23 changes with K-12 to K-17

| Change | Effect of K-12 to K-17 | Entered |
|---|---|---|
| R-1 | K-12: also server log and telemetry; hash only for counting | FR-IAM-001/3 |
| R-2 to R-5 | None | FR-IAM-001/5, /6, /7 |
| R-6 | K-12, K-17: none for unknown accounts; own share; record after the answer | FR-IAM-003/3 |
| R-7 to R-9 | None | FR-IAM-008 |
| R-10 | K-13: second exception (reading) | FR-AUD-001/1 |
| R-11 | K-16: refusal is counted in telemetry | FR-AUD-001 |
| R-12 | K-16, K-17: new criteria 9 and 10 | FR-AUD-004/1 to /10 |
| R-13 to R-17, R-19, R-20 | None | FR-ORG-001/6, §6.1, §7.1, §7.5, NFR-SEC-005, NFR-OBS-004 |
| R-18 | K-13: "audit log read" | §7.4 |
| R-21 | K-12: only existing accounts | FR-AUD-001 |
| R-22 | K-13: form decided | FR-AUD-003/4 |
| R-23 | K-14, K-15, K-16 | FR-IAM-004/5, FR-DEV-004/4, FR-ORG-003/4 |
| **R-24, new** | K-15: repeated check of the second factor | FR-IAM-005/3 |

**Checked for contradictions by the author:** D-54, D-60/1, D-61, and K-12 agree: a failure of an unknown account is recorded without text and without hash. K-2 names only existing accounts. K-14 uses the present function FR-ORG-003.

**New points found during the entry (not decided):**

| No. | Point | Entered for now | Proposal |
|---|---|---|---|
| **K-18** | May an owner start to read the audit log in the storage state? | No record, no content: 503. A user who already has a record for this hour can go on. | Let the reading record use the last part: at most one per user and hour, so it cannot be used up by an attack |
| **K-19** | Retention and freeing storage must write a record themselves | Nothing is deleted if the record cannot be stored | A small own place for these two records |
| **K-20** | "Time range" in K-13 | The clock hour of reading | Confirm. The range of the filter would need one record for each filter. |

### 3.2 FR-AUD-004, proposed criteria (state of version 2)
```

**CH-360** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Tests

Old:

```text
## 4. Test requirements
```

New:

```text
## 4. Test requirements

**Entered** in `ACCEPTANCE_TESTS.md` §3.1, each with precondition, action, expected result, and a security rule. New for K-12 to K-17: AT-163 (unknown accounts), AT-164 and AT-165 (reading, pages), AT-166 (disabling), AT-167 (second factor and revocation), AT-168 (last reserve), AT-169 (interruption, repetition), AT-170 (own share), AT-171 (all kinds together). Planned for D-69: AT-172.
```

**CH-361** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Open points

Old:

```text
| K-6 to K-17, D-67, D-68 | Need an answer or a measurement |
```

New:

```text
| K-6 to K-11, K-18 to K-20, D-67, D-68 | Need an answer or a measurement |
```

**CH-362** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-69

Old:

```text
| Nobody is signed in while D-66 holds | No device can be revoked until space is free (K-15) |
```

New:

```text
| **Nobody is signed in while D-66 holds** | **Not solved (D-69), blocker before the pilot.** No device can be revoked until space is free. Every session ends after 12 hours at the latest, so this becomes certain in a longer state. |
```

**CH-363** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: Check, files, next steps

Old:

```text
## 9. Preparation of the independent check

**The check has not taken place.** Until then, no decision here is final. The reviewer needs these questions:

1. Are all 8 answers, 5 interpretations, D-66, S3, and the answers to K-1 to K-5 completely in the register §1.3, with every condition?
2. Is a contradiction between the answers missing in §2?
3. Do the proposed texts in §3 follow the decisions, and is each new rule marked as open or proposed?
4. Can each test in §4 fail, and are all nine cases of the first and all eleven cases of the second answer covered?
5. Can an attacker still fill the storage, hide an attack, or learn whether an account or password is correct?
6. Is the history complete: version 1 of D-52, the earlier state of D-60, D-57?
7. Did any other document change except those in §10?

## 10. Changed files and repository

| File | Change in version 2 |
|---|---|
| `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md` | Answers K-1 to K-5; new points K-12 to K-17; requirements R-21 to R-23; tests AT-153 to AT-162 |
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | D-60/K-1 to D-60/K-5; D-67 and D-68 as `OPEN` |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Conditions for M1, slice, and pilot |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §6 with old and new texts |

The files changed with version 1 are listed in the changelog §5.

**Looked at and not changed:** `SRS.md`, `ACCEPTANCE_TESTS.md`, traceability, and ADR-005, 014, 015, and 025. Their changes are listed in §3 to §6, because K-12 to K-17 would change the texts again. No code, schema, migration, dependency, Docker, CI, or configuration was touched.

**Repository:** branch `main`, commit `e7ce375`; 12 changed files and 49 files that are not in Git yet, all in `docs/`; nothing staged. No reset, clean, stash, commit, or push was used.

## 11. Next steps

1. The Product Owner answers K-12 to K-17 and, if possible, K-6 to K-11 and D-67.
2. The texts of §3 to §6 are entered.
3. An independent check follows (§9). After that, the Product Owner can make the decisions final.
4. ADR-005, 014, 015, and 025 are judged again.
5. D-10 stays a separate decision.
```

New:

```text
## 9. Preparation of the independent check

**The check has not taken place.** Package for the reviewer: `docs/implementation/PHASE_04_D60_INDEPENDENT_REVIEW_PACKAGE.md`. The checks of the author are not an independent check.

## 10. Changed files and repository

| File | Change in version 3 |
|---|---|
| `docs/requirements/SRS.md` | R-1 to R-24; new FR-AUD-004, NFR-OBS-004, and §11.3 |
| `docs/requirements/ACCEPTANCE_TESTS.md` | New §3.1 (AT-141 to AT-171), AT-172 in §4; nine present tests changed |
| `docs/requirements/USER_STORIES.md` | US-041 |
| `docs/requirements/REQUIREMENTS_TRACEABILITY.md` | §1 to §4 created again by script; new §5 |
| `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md` | ADR-005, 014, 015, 025: proposals and history; all `PROPOSED` |
| `docs/architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md` | Two new requirements, numbers |
| `SECURITY_ARCHITECTURE.md`, `BACKEND_ARCHITECTURE.md`, `DATABASE_ARCHITECTURE.md`, `OBSERVABILITY_AND_OPERATIONS.md`, `THREAT_MODEL.md` (all in `docs/architecture/`) | Only sentences that still said "`OPEN` (D-60)" or would contradict the new text |
| `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md` | K-12 to K-17; D-69 as `OPEN` |
| `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md` | Conditions; D-69 as blocker before the pilot |
| `docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md` | §7 with old and new texts |
| `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` | New: proposal for D-69 |
| `docs/implementation/PHASE_04_D60_INDEPENDENT_REVIEW_PACKAGE.md` | New: package for the reviewer |

No code, schema, migration, dependency, Docker, CI, or configuration was touched.

**Repository:** branch `main`, commit `e7ce375`; 12 changed files and 51 files that are not in Git yet, all in `docs/`; nothing staged. No reset, clean, stash, commit, or push was used.

## 11. Next steps

1. Independent check with the package of §9.
2. The Product Owner answers K-18 to K-20, and K-7, K-8, K-10, and K-11 before M1 parts 7 to 9.
3. After that, the Product Owner can make D-60 to D-66 final and judge ADR-005, 014, 015, and 025.
4. D-67 before the slice; D-68 and D-69 before the pilot.
5. D-10 stays a separate decision.
```

**CH-364** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: Recovery tests

Old:

```text
| Empty system and backup | Only after D-35 and outside storage exist |
```

New:

```text
| Empty system and backup; storage and interruption tests with a small test disk | Restore tests only after D-35 and outside storage exist. AT-143 and AT-169: from M1. |
```

**CH-365** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: AT-172

Old:

```text
The 19 planned tests
```

New:

```text
The 20 planned tests
```

## 8. Part 6: answers to F-1 to F-7 and corrections E-1 to E-7

Added on 2026-12-24. 75 changes, CH-366 to CH-440. Each entry names the file, the decisions or findings it follows ("Source"), the reason, and the old and new text. Report: `PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md`. No decision here is final; D-75 is `REVISE`.

**CH-366** — `requirements/SRS.md`. Source: D-70 to D-76. Reason: Status must name the new texts and that F-6 has no entered text

Old:

```text
Open points: §11.3. The complete document
```

New:

```text
The texts from D-70, D-72 to D-74, and D-76 (F-1, F-3 to F-5, F-7) are `PROPOSED` as well; D-71 (F-2) changes only the plan of M1; D-75 (F-6) is `REVISE` and has no text here. Open points: §11.3. The complete document
```

**CH-367** — `requirements/SRS.md`. Source: D-76 (F-7). Reason: F-7: full table for counting gives 503 for all sign-ins without weakening limits

Old:

```text
7. In the storage state (FR-AUD-004/6), every sign-in request gets the same 503 as at overload, before limits, account, and password are checked. No answer shows which of the two states holds. The storage state needs no new audit record (D-66).
```

New:

```text
7. In the storage state (FR-AUD-004/6), every sign-in request gets the same 503 as at overload, before limits, account, and password are checked. The storage state needs no new audit record (D-66). **The same holds while the table for counting failures is at its limit** (§7.1 SignInFailure, D-76): every sign-in request, also with a known browser and as operator, gets the same 503 before any check; no row that a limit needs is removed, and no limit is skipped or made weaker. This state ends only when the table is clearly below its limit. No answer shows which of the three states (overload, storage, full table) holds.
```

**CH-368** — `requirements/SRS.md`. Source: D-72, D-76. Reason: New tests cover FR-IAM-001/7

Old:

```text
| Verification | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163 |
```

New:

```text
| Verification | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178 |
```

**CH-369** — `requirements/SRS.md`. Source: D-74 (F-5). Reason: F-5: summaries per fixed UTC window

Old:

```text
| Main flow | 1. Failures are recorded singly up to a limit.<br>2. Above it, they are counted and stand in a summary.
```

New:

```text
| Main flow | 1. Failures are recorded singly up to a limit.<br>2. Above it, they are counted and stand in one summary for each fixed window of 15 minutes (UTC).
```

**CH-370** — `requirements/SRS.md`. Source: D-73 (F-4), K-17. Reason: F-4: the share is inside the limit

Old:

```text
1. Each log creates at most 200 single records for failed sign-ins per hour and 2,000 per day. In addition,
```

New:

```text
1. Each log creates at most 200 single records for failed sign-ins per hour and 2,000 per day. **These numbers include the share of criterion 10** (D-73): single failure records and first-start records of existing accounts together never exceed 200 per hour and 2,000 per day. In addition,
```

**CH-371** — `requirements/SRS.md`. Source: D-74 (F-5), K-7, K-8. Reason: F-5: 15-minute UTC windows, 96 per day and log, overflow

Old:

```text
2. Failures above a limit and blocked attempts are counted. At the end of each waiting time of 15 minutes, one summary contains number, first and last time, and kind of limit. `OPEN`: attacks that start no waiting time (K-7) and the limit for combined starts and summaries (K-8).
```

New:

```text
2. Failures above a limit, blocked attempts, combined starts, and failures that start no waiting time (K-7) are counted. Counting uses fixed windows of 15 minutes in UTC that begin at :00, :15, :30, and :45, independent of the local time zone and of waiting times. At the end of a window in which something was counted, the log gets exactly one summary with the number for each kind, first and last time, and the number of affected existing accounts. A log therefore has at most 96 summaries per UTC day (K-8); combined starts are part of the summary and need no own limit. Summaries cannot use the reserve. A counter that reaches its highest value stays there, and the summary gets `INCOMPLETE` with the reason `overflow` (D-74).
```

**CH-372** — `requirements/SRS.md`. Source: D-74 (F-5), D-60/2. Reason: F-5: summary repetition and summary not written

Old:

```text
3. If the server stopped or a count is not complete, the summary has the state `INCOMPLETE`. After a start, every ended waiting time without a summary gets exactly one.
```

New:

```text
3. If the server stopped or a count is not complete, the summary has the state `INCOMPLETE`. The first counted event of a window stores a mark for this log and window; after a start, every ended window with a mark and without a summary gets exactly one, with `INCOMPLETE`. A second summary for the same log and window is refused by the database. **A summary that cannot be stored** (storage, missing part of criterion 11, database not reachable) is not dropped: its mark stays, it is tried again at the end of each following window, and it keeps its own window; windows are never merged. Until it is stored, the telemetry counts it as missing, without account (D-74).
```

**CH-373** — `requirements/SRS.md`. Source: D-73 (F-4), K-17. Reason: F-4: share inside the limit

Old:

```text
In the log of an organization, records about the first start of a waiting time per day and existing account have an own share with an own upper limit; other records cannot use it.
```

New:

```text
In the log of an organization, records about the first start of a waiting time per day and existing account have an own share **inside** the limits of criterion 1 (D-73), with an own upper limit; other records cannot use it, also while it is not used up. Single failure records therefore reach at most the limit minus the share.
```

**CH-374** — `requirements/SRS.md`. Source: D-72 (F-3). Reason: F-3: partition requirement and missing partition

Old:

```text
The limits for sign-in still hold, and neither the reserve nor another share is used. |
```

New:

```text
The limits for sign-in still hold, and neither the reserve nor another share is used.<br>11. Audit records are stored in parts by calendar month (UTC), so that whole months can be removed after their retention (D-72; design: `DATABASE_ARCHITECTURE.md` §5.1). If the part for the present time is missing or cannot be created, this counts as used-up storage: the storage state of criterion 6 begins at once, every event of criterion 4 is refused with 503 and not performed, and a warning is given. No record is put into another part. |
```

**CH-375** — `requirements/SRS.md`. Source: D-72, D-74. Reason: New tests for FR-AUD-004

Old:

```text
| Verification | AT-141, AT-142, AT-143, AT-144, AT-146, AT-152, AT-153, AT-156, AT-157, AT-162, AT-163, AT-167, AT-168, AT-169, AT-170, AT-171 |
```

New:

```text
| Verification | AT-141, AT-142, AT-143, AT-144, AT-146, AT-152, AT-153, AT-156, AT-157, AT-162, AT-163, AT-167, AT-168, AT-169, AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 |
```

**CH-376** — `requirements/SRS.md`. Source: D-72. Reason: Retention of audit parts is tested

Old:

```text
| Security | Audit records are deleted only by this job (FR-AUD-002). |
| Verification | AT-021, AT-161 |
```

New:

```text
| Security | Audit records are deleted only by this job (FR-AUD-002). |
| Verification | AT-021, AT-161, AT-177 |
```

**CH-377** — `requirements/SRS.md`. Source: D-76 (F-7). Reason: Third cause of the same 503

Old:

```text
Also used when storage runs low (FR-AUD-004); then the action was **not** performed. |
```

New:

```text
Also used when storage runs low (FR-AUD-004) and while the table for counting failures is full (FR-IAM-001/7); then the action was **not** performed. |
```

**CH-378** — `requirements/SRS.md`. Source: D-76 (F-7), K-10. Reason: Behavior at the limit decided, value still open

Old:

```text
Maximum size `OPEN` (K-10, D-68). |
```

New:

```text
Maximum size: value `OPEN` (D-68); at the limit, FR-IAM-001/7 holds (D-76). |
```

**CH-379** — `requirements/SRS.md`. Source: D-70 (F-1), K-11. Reason: F-1: place and retention of hourly records

Old:

```text
| refers to no account and no typed text | Platform | — | `OPEN` (K-11) |
```

New:

```text
| refers to no account and no typed text | Platform | — | 90 days, in an own store with a fixed maximum size, apart from audit log and server log; if the store is full, the oldest record is removed first (D-70); size from the measurement in M1 |
```

**CH-380** — `requirements/SRS.md`. Source: D-70 (F-1), D-76 (F-7). Reason: F-1 place and retention; F-7 separate limited resource for 503 telemetry

Old:

```text
The server log has a maximum size; its oldest lines are removed first. Limits: `OPEN` (D-68, K-10, K-11). | One record per hour with start, end, and number; no account, no typed text, no hash. A flood of requests does not remove it. Each warning comes before its limit. | AT-145, AT-149, AT-161 |
```

New:

```text
The server log has a maximum size; its oldest lines are removed first. The hourly records are kept 90 days in an own store with a fixed maximum size (D-70). Counting of refused requests uses only memory and this store, never one row per request, so that it cannot fill another store (D-76). Limits: `OPEN` (D-68). | One record per hour with start, end, and number; no account, no typed text, no hash. A flood of requests does not remove it. Each warning comes before its limit. | AT-145, AT-149, AT-161, AT-178, AT-179 |
```

**CH-381** — `requirements/SRS.md`. Source: D-76. Reason: AT-178 checks that limits are not weakened

Old:

```text
| Requests above a limit, except at sign-in, receive 429 with a waiting time. Limits per account or device affect no other caller; limits per address affect only this address, and known browsers can still sign in. [AC-13.4] | AT-083, AT-149, AT-171 |
```

New:

```text
| Requests above a limit, except at sign-in, receive 429 with a waiting time. Limits per account or device affect no other caller; limits per address affect only this address, and known browsers can still sign in. [AC-13.4] | AT-083, AT-149, AT-171, AT-178 |
```

**CH-382** — `requirements/SRS.md`. Source: D-70, D-74, D-76. Reason: §11.3 must show which points are answered

Old:

```text
The decisions are in the register §1.3. **None of these points is answered.**
```

New:

```text
The decisions are in the register §1.3 and §1.4. **K-7, K-8, K-10 (behavior at the limit), and K-11 are answered with conditions by D-74, D-76, and D-70 (not final); the other points are not answered.**
```

**CH-383** — `requirements/SRS.md`. Source: D-74 (F-5). Reason: K-7 answered

Old:

```text
| K-7 | FR-AUD-004/2 | Attack that starts no waiting time | M1 |
```

New:

```text
| K-7 | FR-AUD-004/2 | Attack that starts no waiting time. **Answered with conditions (D-74):** counted in the summary of the 15-minute window | M1 |
```

**CH-384** — `requirements/SRS.md`. Source: D-74 (F-5). Reason: K-8 answered

Old:

```text
| K-8 | FR-AUD-004/2 | Limit for combined starts and summaries | M1 |
```

New:

```text
| K-8 | FR-AUD-004/2 | Limit for combined starts and summaries. **Answered with conditions (D-74):** at most 96 summaries per log and UTC day; combined starts are inside them | M1 |
```

**CH-385** — `requirements/SRS.md`. Source: D-76 (F-7). Reason: K-10 behavior answered, values open

Old:

```text
| K-10, D-68 | §7.1, NFR-OBS-004 | Size limits of server log and table for counting | Measured in M1; before the pilot |
```

New:

```text
| K-10, D-68 | §7.1, NFR-OBS-004 | Size limits of server log and table for counting. **Behavior at the limit of the table answered with conditions (D-76):** 503 for all sign-ins (FR-IAM-001/7). The values stay `OPEN` (D-68). | Measured in M1; before the pilot |
```

**CH-386** — `requirements/SRS.md`. Source: D-70 (F-1). Reason: K-11 answered

Old:

```text
| K-11 | NFR-OBS-004 | Storage and retention of the hourly records | M1 |
```

New:

```text
| K-11 | NFR-OBS-004 | Storage and retention of the hourly records. **Answered with conditions (D-70):** own store with a fixed maximum size, 90 days | M1 |
```

**CH-387** — `requirements/SRS.md`. Source: D-75 (F-6), K-21, D-69. Reason: F-6 revision and the conflict found during it are recorded as open

Old:

```text
Proposal: `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md` | **Blocker before the pilot** |
```

New:

```text
Proposal: `docs/implementation/PHASE_04_STORAGE_RECOVERY_PROPOSAL.md`. D-76 adds a third cause (full table for counting) with the same effect. | **Blocker before the pilot** |
| D-75 | FR-AUD-004/5 | Exact behavior of F1 in M1 (F-6). The first proposal was not approved (`REVISE`). Version 2: `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 | Before M1 part 8 |
| K-21 | FR-IAM-001/6, FR-AUD-004/4 | If storing the record of a **successful** sign-in fails unexpectedly after the password check, the answer is 503, while a wrong password gets 401. The difference shows that the password was correct. D-52 and D-66 forbid such a sign; FR-AUD-004/4 and D-60/8 forbid success without a stored record. The storage state (criteria 6 and 11) closes the case only when the failure was foreseen. | Before M1 part 8 |
```

**CH-388** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-70 to D-76; E-2, E-3, E-7. Reason: Status names the new changes

Old:

```text
The tests of §3.1 and the changes for D-60 to D-66 are `PROPOSED`, not final before an independent check.
```

New:

```text
The tests of §3.1 and the changes for D-60 to D-66 and D-70 to D-76 are `PROPOSED`, not final before an independent check. E-2, E-3, and E-7 of the final gate report are corrected in AT-142, AT-144, AT-156, AT-157, AT-170, and AT-171.
```

**CH-389** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-74 (F-5). Reason: Summary per UTC window instead of per waiting time

Old:

```text
The start of the waiting time is recorded; at its end, one summary contains the number of blocked attempts.
```

New:

```text
The start of the waiting time is recorded; at the end of each 15-minute UTC window with blocked attempts, one summary of the window contains their number (D-74).
```

**CH-390** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-73 (F-4), K-17; E-3, E-7. Reason: E-3: the share is inside the limit; E-7: test settings so that parallel requests are not answered with 503

Old:

```text
| AT-142 | M1 | Security | FR-AUD-004/1, FR-AUD-004/2, FR-AUD-004/7, FR-IAM-003/1 | 199 single records exist in this hour; repeat with 1,999 on this day | Send 1,000 failures in parallel when 199 records of the hour exist; repeat at the daily limit | Exactly 200 and 2,000 single records; the count in the summary is correct; sign-in limits hold | A limit holds at every moment, not only when it is checked |
```

New:

```text
| AT-142 | M1 | Security | FR-AUD-004/1, FR-AUD-004/2, FR-AUD-004/7, FR-AUD-004/10, FR-IAM-003/1 | Test values: limit 200 per hour and 2,000 per day; share of criterion 10: 10 per hour and 100 per day (K-17 size is `OPEN`). 189 single failure records exist in this hour; repeat with 1,899 failure records on this day. **Test settings:** the overload settings (D-63) are raised for this test so that no request waits its full time or finds the queue full (queue at least 1,000, longest waiting time 60 seconds); the controlled clock does not move during the burst. | Send 1,000 failures for unknown and existing accounts in parallel; then cause first starts of existing accounts beyond the share; repeat at the daily limit | Exactly 190 failure records in the hour and 1,900 on the day (limit minus share); first starts of existing accounts still get single records, up to the share; failures and first starts together at most 200 and 2,000, and exactly that when the share is filled; the count in the summary of the window is correct; sign-in limits hold. **The run is valid only if no request got 503**; otherwise it counts neither as passed nor as failed and is repeated with other settings. | A limit holds at every moment, not only when it is checked |
```

**CH-391** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-74 (F-5), D-60/2. Reason: Summary belongs to a UTC window

Old:

```text
| AT-143 | M1 | Recovery | FR-AUD-004/2, FR-AUD-004/3 | A waiting time runs and has blocked attempts | Stop the server hard during a waiting time, before the summary | After the start, exactly one summary with `INCOMPLETE` exists; no single record is missing; the chain is valid | A missing count is never shown as complete |
```

New:

```text
| AT-143 | M1 | Recovery | FR-AUD-004/2, FR-AUD-004/3 | A 15-minute UTC window has counted blocked attempts | Stop the server hard inside the window, before its summary; repeat directly at the end of a window | After the start, exactly one summary with `INCOMPLETE` exists for this window; no single record is missing; the chain is valid | A missing count is never shown as complete |
```

**CH-392** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-60/5, D-66; E-2. Reason: E-2: F1 has no reserve, so the M1 part cannot use one; measurable time difference instead of 'similar times'

Old:

```text
| AT-144 | M1 with F1; **pilot** with F3 | Recovery | FR-IAM-001/7, FR-AUD-004/6 | Small test disk; organization, users, and operator exist | Use up the normal part, then the reserve, then free storage slowly. In each state, sign in with correct, wrong, and unknown data and as operator. | While the state holds, every sign-in gets the same 503 with the same headers and similar times; nothing demands a new audit record; no change between the states at every small difference; then normal sign-in, with a valid chain | The storage state shows neither account nor password |
```

New:

```text
| AT-144 | M1 with F1 (no reserve); **pilot** with F3 | Recovery | FR-IAM-001/7, FR-AUD-004/6 | Small test disk or test limit; organization, users, and operator exist. **M1 (F1):** no reserve exists; the storage state begins at a start mark (test value) below the point where nothing can be stored. **Pilot (F3):** normal part, reserve, and last part exist. The largest permitted difference of response times is fixed before the run. | **M1 (F1):** fill the audit storage up to the start mark, then until no record can be stored, then free storage slowly. **Pilot (F3):** use up the normal part, then the reserve, then free storage slowly. In each state, sign in with correct, wrong, and unknown data and as operator. | While the state holds, every sign-in gets the same 503 with the same headers; the response times differ by no more than the fixed value; nothing demands a new audit record; the state does not change back and forth with small changes of free storage and ends only above its end mark; then normal sign-in, with a valid chain. In M1 no reserve is checked, because F1 has none. | The storage state shows neither account nor password |
```

**CH-393** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-76 (F-7). Reason: Behavior at the limit is decided

Old:

```text
| Attack with many addresses and invented accounts until the limit of the table is reached | The size stays below the limit; a warning is given; sign-in limits still work; no answer shows whether an account exists |
```

New:

```text
| Attack with many addresses and invented accounts until the limit of the table is reached | The size stays below the limit; a warning is given; sign-in limits still work; at the limit, every sign-in gets 503 as in AT-178 (D-76); no answer shows whether an account exists |
```

**CH-394** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-73, D-74; E-7, K-8. Reason: E-7: test settings and validity; K-8 answered by D-74

Old:

```text
| AT-156 | M1 | Load | FR-AUD-004/1, FR-AUD-004/7, FR-AUD-004/10 | One organization with many accounts; two others without an attack | Attack 5,000 existing and invented accounts of one organization in parallel | The log stays below its hourly and daily limit; other organizations are recorded normally | Many accounts never give more records than the limit. The limit for summaries is `OPEN` (K-8). |
```

New:

```text
| AT-156 | M1 | Load | FR-AUD-004/1, FR-AUD-004/7, FR-AUD-004/10 | One organization with many accounts; two others without an attack. **Test settings:** as in AT-142; in addition, the number of parallel requests is chosen so that the 4 parallel calculations and the waiting time of 2 seconds are not exceeded, or these settings are raised for this test. | Attack 5,000 existing and invented accounts of one organization in parallel | The log stays below its hourly and daily limit, the share included (D-73); other organizations are recorded normally; at most one summary per window. The number of 503 answers is reported; the run is valid only if it is 0 or if every 503 is shown in the telemetry and no 503 is counted as a failure. | Many accounts never give more records than the limit. |
```

**CH-395** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-60/5, D-60/K-16, D-75; E-2. Reason: E-2: F1 has no last part of the reserve, so sign-out cannot be promised in M1 when nothing can be stored

Old:

```text
| AT-157 | M1 with F1; **pilot** with F3 | Recovery | FR-IAM-004/1, FR-IAM-004/2, FR-IAM-004/5, FR-AUD-004/5 | Two open sessions; then the storage state begins | While the storage state holds, sign out and let a session reach its time limit; use the old session | The session has ended on the server; success is answered only after storing; a new sign-in gets 503 | An ended session never works again |
```

New:

```text
| AT-157 | M1 with F1; **pilot** with F3 | Recovery | FR-IAM-004/1, FR-IAM-004/2, FR-IAM-004/5, FR-AUD-004/5 | Two open sessions. **M1 (F1):** no reserve; a test function makes storing every record fail. **Pilot (F3):** the storage state holds, the last part is free. | **M1 (F1):** while no record can be stored, sign out in the first session and let the second reach its time limit; use both; sign in again. **Pilot (F3):** in the storage state, sign out and let a session reach its time limit; use the old session. | **M1 (F1):** sign-out gets 503 and is not confirmed; the browser removes its cookie, and the page says that the session on the server may still be open; that session ends at the latest at its time limit; the session that reached its time limit is refused (FR-IAM-004/5); no change exists without its record; a new sign-in gets 503. Sign-out in the storage state **before** storage is used up depends on D-75 (`REVISE`) and is not tested before that decision. **Pilot (F3):** the session has ended on the server; success is answered only after storing; a new sign-in gets 503. | An ended session never works again; no sign-out is confirmed without its record |
```

**CH-396** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-73 (F-4), K-17; E-3. Reason: E-3: the share is inside the limit, not added to it

Old:

```text
| Use up the normal limit first with unknown accounts; then cause first starts for existing accounts until the share is used up, and go on | Existing accounts still get single records after the normal limit is used up; at most as many as the share; further ones only in the summary, with their number; sign-in limits still hold; reserve unchanged |
```

New:

```text
| Use up the part of the limit outside the share first with unknown accounts; then cause first starts for existing accounts until the share is used up, and go on | Unknown accounts get at most the limit minus the share; existing accounts still get single first-start records from the share; at most as many as the share; further ones only in the summary, with their number; the log never exceeds its limit, the share included (D-73); sign-in limits still hold; reserve unchanged |
```

**CH-397** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-73 (F-4), D-74 (F-5); E-3. Reason: E-3: total limit includes the share; K-8 answered

Old:

```text
| Single records of failures and starts never exceed the sum of limit and share, also not after a restart; the server limit holds. Number of summaries: `OPEN` (K-8). | No combination passes a limit that holds alone |
```

New:

```text
| Single records of failures and first starts together never exceed the limit of the log (200 per hour, 2,000 per day, the share included, D-73), also not after a restart; failures alone never exceed the limit minus the share; the server limit holds; at most one summary per log and window and 96 per log and UTC day (D-74). | No combination passes a limit that holds alone |
```

**CH-398** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-70, D-72, D-74, D-76. Reason: New tests for the conditions of F-1, F-3, F-5, and F-7

Old:

```text
| No combination passes a limit that holds alone |

## 4. Planned tests
```

New:

```text
| No combination passes a limit that holds alone |
| AT-173 | M1 | Integration | FR-AUD-004/2, FR-AUD-004/7 | Controlled clock in UTC; the local time zone of the server has an offset and a change of summer time | Cause counted events at 10:14:59.999 and 10:15:00.000 UTC, over midnight UTC, over a change of summer time, and in every window of one UTC day; also in two logs in parallel | Windows begin at :00, :15, :30, and :45 UTC, independent of the local zone; each event is in exactly one window; one summary per log and window with counted events; no log has more than 96 summaries per UTC day; a window without counted events has no summary | The count of a window is never moved into another window |
| AT-174 | M1 | Recovery | FR-AUD-004/3 | Counted events in a window; two parallel writers for the end of the window | End the window with two parallel writers; stop the server before and directly after storing the summary; start twice; run the catch-up after the start twice in parallel | Exactly one summary per log and window; after a stop before storing: one with `INCOMPLETE`; after a stop after storing: no second one; the chain is valid | A window is never summarized twice |
| AT-175 | M1 | Recovery | FR-AUD-004/2, FR-AUD-004/3, NFR-OBS-004 | A counter is set near its highest test value; a test function makes storing a summary fail | Let the counter pass its highest value; make storing of summaries fail for three windows, then let it work again; stop the server while summaries are missing | The overflowed summary shows the highest value and `INCOMPLETE` with the reason `overflow`; missing summaries are stored later, each for its own window, never merged; the telemetry shows the number of missing summaries, without account; after the stop, every marked window has exactly one summary with `INCOMPLETE` | A summary that could not be written is never silently lost |
| AT-176 | M1 | Recovery | FR-AUD-004/11, FR-IAM-001/7, FR-AUD-004/4 | Audit tables divided by month; in the test database the part for the present month is missing, and its creation is made to fail | Sign in with correct, wrong, and unknown data and as operator; sign out; create an organization inside the server; move the clock over a month boundary while the next part is missing | The storage state begins; every sign-in gets the same 503 before any check; no event of FR-AUD-004/4 is confirmed or performed; no record goes into another part, and no default part exists; a warning is given and counted in the telemetry; after the part is created, normal work returns with a valid chain | A missing part never shows whether a password was correct |
| AT-177 | M1: creation, closing, retention (controlled clock); **pilot**: restore | Integration | FR-AUD-004/11, FR-ORG-005/1, FR-ORG-005/2 | Controlled clock; audit records over 14 months; maintenance with its own database account | Run the maintenance daily over 14 months; let it fail on some days; run the retention; compare the parts with the list; restore a backup made before and after a part was created and removed (pilot) | The present month and the next two always exist, with a warning when fewer exist; a closed month gets no new record; records older than the retention are gone after the next daily run, also inside the oldest part; a part is removed only when it is empty and after the retention record is stored; the chain stays verifiable over all parts; the application account cannot create or remove a part; after a restore, the check finds missing or extra parts before anyone is admitted | Removing a part never removes a record before its retention ends |
| AT-178 | M1 | Security | FR-IAM-001/7, NFR-SEC-005, NFR-OBS-004 | Table for counting with a small test limit; a known browser; existing and unknown accounts | Fill the table with failures from many addresses; then sign in with correct data, with a known browser, as operator, and with wrong and unknown data; keep the attack running; run the deletion of failed sign-ins; let rows reach 24 hours | At the limit, every sign-in gets the same 503 before any check, also with a known browser; no row younger than 24 hours is removed; no limit is skipped or weakened; the 503 answers are counted only in memory and in one hourly record of the telemetry store, which stays within its size; sign-in returns only below the end mark; every step is visible in the telemetry | A full table never makes a limit weaker |
| AT-179 | M1 | Integration | NFR-OBS-004 | Telemetry store with a small test size; controlled clock | Cause overload, storage state, full table, and missing summaries every hour for 100 days; flood the server log; fill the telemetry store to its size | One record per hour and kind; records older than 90 days are gone after the next daily run; the store never exceeds its size, a warning comes before it, and when it is full the oldest record is removed first; a flood of the server log removes no hourly record; no record contains an account, a typed text, or a hash | Telemetry never becomes audit evidence and never names an account |

## 4. Planned tests
```

**CH-399** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: E-1, D-70 to D-76. Reason: Version

Old:

```text
| Version | 1.1-draft, 2026-12-24; created again after D-02 and D-36 to D-66 (K-1 to K-5, K-12 to K-17) |
```

New:

```text
| Version | 1.2-draft, 2026-12-24; created again after D-02 and D-36 to D-66 (K-1 to K-5, K-12 to K-17); corrected by hand for E-1 and D-70 to D-76 |
```

**CH-400** — `requirements/REQUIREMENTS_TRACEABILITY.md` (2 places). Source: D-72, D-76. Reason: New tests (two rows, one per capability)

Old:

```text
| FR-IAM-001 | MUST | US-001 | FR-IAM-001/1–7 | AC-01.1 | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163 |
```

New:

```text
| FR-IAM-001 | MUST | US-001 | FR-IAM-001/1–7 | AC-01.1 | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178 |
```

**CH-401** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-72, D-74. Reason: Criterion 11 and new tests

Old:

```text
| FR-AUD-004 | MUST | US-041 | FR-AUD-004/1–10 | — | AT-141, AT-142, AT-143, AT-144, AT-146, AT-152, AT-153, AT-156, AT-157, AT-162, AT-163, AT-167, AT-168, AT-169, AT-170, AT-171 |
```

New:

```text
| FR-AUD-004 | MUST | US-041 | FR-AUD-004/1–11 | — | AT-141, AT-142, AT-143, AT-144, AT-146, AT-152, AT-153, AT-156, AT-157, AT-162, AT-163, AT-167, AT-168, AT-169, AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 |
```

**CH-402** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-72. Reason: AT-177

Old:

```text
| FR-ORG-005 | MUST | US-011 | FR-ORG-005/1–2 | AC-03.4 | AT-021, AT-161 |
```

New:

```text
| FR-ORG-005 | MUST | US-011 | FR-ORG-005/1–2 | AC-03.4 | AT-021, AT-161, AT-177 |
```

**CH-403** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-76. Reason: AT-178

Old:

```text
| NFR-SEC-005 Request limits | CORE-07, IAM-01 | AC-13.4 | AT-083, AT-149, AT-171 |
```

New:

```text
| NFR-SEC-005 Request limits | CORE-07, IAM-01 | AC-13.4 | AT-083, AT-149, AT-171, AT-178 |
```

**CH-404** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: E-1; D-60/6, D-70, D-76. Reason: E-1: NFR-OBS-004 was missing in the matrix

Old:

```text
| NFR-OBS-003 Measurements | CORE-07, MON-01 | — | AT-098 |
```

New:

```text
| NFR-OBS-003 Measurements | CORE-07, MON-01 | — | AT-098 |
| NFR-OBS-004 Operational records and sizes | CORE-07, AUD-01 | — | AT-145, AT-149, AT-161, AT-178, AT-179 |
```

**CH-405** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-72. Reason: FR-AUD-004/11 is new

Old:

```text
| Acceptance criteria | 194 |
```

New:

```text
| Acceptance criteria | 195 |
```

**CH-406** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-70, D-72, D-74, D-76. Reason: AT-173 to AT-179

Old:

```text
| Tests in `ACCEPTANCE_TESTS.md` §3 | 151 |
```

New:

```text
| Tests in `ACCEPTANCE_TESTS.md` §3 | 158 |
```

**CH-407** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: E-1. Reason: The wrong statement must stay visible

Old:

```text
The 20 planned tests in `ACCEPTANCE_TESTS.md` §4 are not counted here.
```

New:

```text
The 20 planned tests in `ACCEPTANCE_TESTS.md` §4 are not counted here.

**Correction E-1 (2026-12-24):** NFR-OBS-004 was missing in §2, although this table counted it and reported no gap. The row was added by hand. The earlier result "Non-functional requirements without a test: None" was therefore true for the link in `SRS.md`, but not for this matrix. The script was not run again; §1 to §4 were corrected by hand.
```

**CH-408** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-70 to D-76, K-21. Reason: New decisions traced

Old:

```text
| **D-69 (`OPEN`)** | FR-AUD-004/8, FR-DEV-004 | AT-162, AT-172 (planned) | 015 | **Nobody can revoke a device** | **None yet; blocker before the pilot** |
```

New:

```text
| **D-69 (`OPEN`)** | FR-AUD-004/8, FR-DEV-004 | AT-162, AT-172 (planned) | 015 | **Nobody can revoke a device** | **None yet; blocker before the pilot** |
| D-70 (F-1), K-11 | NFR-OBS-004, §7.1 OperationalRecord | AT-179 | 025 | Overload leaves no trace | Own store, fixed size, 90 days |
| D-71 (F-2, `APPROVED`) | Plan of M1 (readiness §1.1) | All tests with the stage M1 in §3.1 | — | M1 without the work of D-60 | Work and tests added to parts 6 to 9 |
| D-72 (F-3) | FR-AUD-004/11, FR-ORG-005 | AT-176, AT-177 | 015 | T-22; first year frees nothing (H-1) | Monthly parts; missing part = storage state |
| D-73 (F-4), K-17 | FR-AUD-004/1, /10 | AT-142, AT-170, AT-171 | 014 | T-15 | Share inside the limit |
| D-74 (F-5), K-7, K-8 | FR-AUD-004/2, /3 | AT-006, AT-143, AT-173, AT-174, AT-175 | 014, 015 | Attack below the limits; too many summaries | 15-minute UTC windows, 96 per day and log |
| **D-75 (F-6, `REVISE`)** | FR-AUD-004/5 | AT-144, AT-157 (M1 parts) | 015 | F1 not exact | **Version 2 proposed; not entered** |
| D-76 (F-7), K-10 | FR-IAM-001/7, §7.1 SignInFailure, NFR-OBS-004 | AT-149, AT-178 | 014, 025 | T-22: sign-in stops for everybody | 503 for all; limits never weaker |
| K-21 (`OPEN`) | FR-IAM-001/6, FR-AUD-004/4 | — | 014, 015 | Correct password visible through 503 | **None yet** |
```

**CH-409** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-72, D-76. Reason: New tests

Old:

```text
| FR-IAM-001 | Sign in | B-IAM | — | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163 |
```

New:

```text
| FR-IAM-001 | Sign in | B-IAM | — | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178 |
```

**CH-410** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-72. Reason: New test

Old:

```text
| FR-ORG-005 | Retention | B-JOBS | — | AT-021, AT-161 |
```

New:

```text
| FR-ORG-005 | Retention | B-JOBS | — | AT-021, AT-161, AT-177 |
```

**CH-411** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-72, D-74. Reason: New tests

Old:

```text
AT-167, AT-168, AT-169, AT-170, AT-171 |
```

New:

```text
AT-167, AT-168, AT-169, AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 |
```

**CH-412** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-76. Reason: New test

Old:

```text
| NFR-SEC-005 | Request limits | B-HTTP | T-22 | AT-083, AT-149, AT-171 |
```

New:

```text
| NFR-SEC-005 | Request limits | B-HTTP | T-22 | AT-083, AT-149, AT-171, AT-178 |
```

**CH-413** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-70, D-76. Reason: New tests

Old:

```text
| NFR-OBS-004 | Operational records and sizes | B-OPS | T-22 | AT-145, AT-149, AT-161 |
```

New:

```text
| NFR-OBS-004 | Operational records and sizes | B-OPS | T-22 | AT-145, AT-149, AT-161, AT-178, AT-179 |
```

**CH-414** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-70, D-72, D-74. Reason: AT-173, AT-177, AT-179

Old:

```text
| Integration | 27 |
```

New:

```text
| Integration | 30 |
```

**CH-415** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-72, D-74. Reason: AT-174, AT-175, AT-176

Old:

```text
| Recovery | 14 |
```

New:

```text
| Recovery | 17 |
```

**CH-416** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-76. Reason: AT-178

Old:

```text
| Security | 37 |
```

New:

```text
| Security | 38 |
```

**CH-417** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-70 to D-76. Reason: Seven new tests

Old:

```text
| **Total** | 151 |
```

New:

```text
| **Total** | 158 |
```

**CH-418** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-73, D-74, D-76. Reason: ADR-014 must follow F-4, F-5, F-7

Old:

```text
| D-52, both versions | **Version 1** (`APPROVED`)
```

New:

```text
| Proposal from D-73, D-74, D-76 | The share of existing accounts is **inside** the limit of the log (D-73). Counting uses fixed windows of 15 minutes in UTC; one summary per log and window, at most 96 per day; a mark in the database per log and window makes the summary after a stop exact and prevents a second one (D-74). The table for counting failures has a limit; at the limit every sign-in gets the same 503 before any check, and no row is removed early (D-76). All `APPROVED WITH CONDITIONS`, not final. |
| D-52, both versions | **Version 1** (`APPROVED`)
```

**CH-419** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-72 (F-3), D-74, D-75, K-21. Reason: ADR-015 must follow F-3; open list corrected

Old:

```text
| Not solved | Nobody signed in while storage is used up (D-69, blocker before the pilot); K-6 to K-9, K-18, K-19 |
```

New:

```text
| Proposal from D-72: storage by month | Audit tables of organizations and of the platform are divided by calendar month (UTC), with no default part. Parts are created in advance by an own account; the application cannot change the structure. A missing part counts as used-up storage (FR-AUD-004/11). Retention deletes inside the oldest part and removes a part only when it is empty. The chain goes over all parts. Design: `DATABASE_ARCHITECTURE.md` §5.1. **In the first year, this frees no storage (H-1); it makes later removal cheap and keeps the structure stable.** |
| Not solved | Nobody signed in while storage is used up (D-69, blocker before the pilot); K-6, K-9, K-18, K-19, K-21. F1 in M1 is `REVISE` (D-75). K-7 and K-8 are answered with conditions (D-74). |
```

**CH-420** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-70 (F-1), D-76 (F-7). Reason: ADR-025 must follow F-1 and F-7

Old:

```text
Sizes and retention are `OPEN` (D-68, K-10, K-11). |
| History | Before D-60, this record had no size limits and no separate operational records. |
```

New:

```text
Sizes and retention are `OPEN` (D-68, K-10, K-11). |
| Proposal from D-70 and D-76 | The hourly records are kept in an own table with a fixed maximum size, apart from audit log and server log, for 90 days; the oldest is removed first (D-70). Refused requests (503) are counted in memory and written once per hour; they never create one row per request and use no other store (D-76). Sizes: after the measurement in M1. |
| History | Before D-60, this record had no size limits and no separate operational records. |
```

**CH-421** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-70 to D-76. Reason: Status

Old:

```text
7 more are `APPROVED WITH CONDITIONS` (§1.3); they are **not final** before an independent check. The others are not decided. |
```

New:

```text
7 more are `APPROVED WITH CONDITIONS` (§1.3); they are **not final** before an independent check. D-70 to D-76 (§1.4): D-71 `APPROVED`, five `APPROVED WITH CONDITIONS`, D-75 `REVISE`. **None of them is final.** The others are not decided. |
```

**CH-422** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: E-4. Reason: E-4: the sentence 'only proposed in the change specification' was out of date

Old:

```text
**None of these decisions is final:** the exact texts for requirements, tests, and decision records are only proposed in `docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`, and an independent check is missing.
```

New:

```text
**None of these decisions is final.** Their texts are entered as `PROPOSED` in `SRS.md`, `ACCEPTANCE_TESTS.md`, the traceability, and ADR-005, 014, 015, and 025 (`docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`, version 3). A separate AI reviewer read them for `PHASE_04_FINAL_IMPLEMENTATION_GATE_REPORT.md`; that is not the independent check that would make them final, and no person outside the project has checked them (D-16).
```

**CH-423** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-70 to D-76. Reason: New register section with the answers of the Product Owner

Old:

```text
D-64 was taken out of D-57. Recovery of a completed operator account stays `DEFERRED`.

```

New:

```text
D-64 was taken out of D-57. Recovery of a completed operator account stays `DEFERRED`.

### 1.4 Answers to F-1 to F-7 of the final gate report

The Product Owner answered `docs/implementation/PHASE_04_FINAL_IMPLEMENTATION_GATE_REPORT.md` §8.2 on 2026-12-24. **None of these decisions is final.** Texts: `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md`; entered as `PROPOSED`.

| ID | Point | Decision with its conditions | Status |
|---|---|---|---|
| D-70 | F-1: place of the hourly records (K-11) | Own store with a fixed maximum size, apart from audit log and server log; retention 90 days; not audit evidence (D-60/6). Size after the measurement in M1. The Product Owner named no further condition in writing. | `APPROVED WITH CONDITIONS` |
| D-71 | F-2: work of D-60 in M1 | The plan of M1 is extended (readiness plan §1.1). The ten parts and their order of D-33 stay. | `APPROVED` (not final; the added texts are checked independently) |
| D-72 | F-3: audit tables divided by time (H-1) | Yes. **Conditions:** design requirements for partition strategy, creation and closing, retention, indexes, backup and restore, and a missing or failed part (`DATABASE_ARCHITECTURE.md` §5.1). Decided before M1 part 7. | `APPROVED WITH CONDITIONS` |
| D-73 | F-4: share of K-17 | **Inside** the limit: total = failures + share ≤ limit. AT-142, AT-170, AT-171 corrected. Size of the share `OPEN` (K-17). | `APPROVED WITH CONDITIONS` |
| D-74 | F-5: K-7, K-8 | One summary per log and fixed 15-minute window in UTC; at most 96 per day and log; changes D-60/2. **Conditions:** UTC window; 96 per day per log; no repeated summary; overflow; summary not written (FR-AUD-004/2, /3). `INCOMPLETE` of D-60/2 stays. | `APPROVED WITH CONDITIONS` |
| D-75 | F-6: exact F1 (H-8) | **The first proposal is not approved.** It refused sign-out and the other actions of K-3 as soon as no record could be stored. Version 2 (in line with K-3, K-15, K-16, D-66) is proposed in the report §3; conflict K-21 is `OPEN`. | `REVISE` |
| D-76 | F-7: full table for counting (K-10) | Every sign-in gets 503, so that limits never become weaker. **Conditions:** 503 for all sign-in requests; no way around the limits; 503 telemetry in an own limited resource; written recovery steps (`OBSERVABILITY_AND_OPERATIONS.md` §3.1). Values `OPEN` (D-68). | `APPROVED WITH CONDITIONS` |

```

**CH-424** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: E-5; D-74, D-76, D-70; K-21. Reason: E-5: K-6 to K-11 and K-18 to K-20 were not in the valid list

Old:

```text
| D-35 | Which method is used for production and for installation at a customer? | No recommendation yet; candidates in ADR-022 | Before the pilot is prepared; with D-11 and D-13 | `OPEN` |
```

New:

```text
| D-35 | Which method is used for production and for installation at a customer? | No recommendation yet; candidates in ADR-022 | Before the pilot is prepared; with D-11 and D-13 | `OPEN` |
| D-75 | F-6: exact behavior of F1 in M1 | First proposal not approved; version 2 in `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 | Before M1 part 8 | `REVISE` |

**Open points of the change specification (E-5).** They were in `SRS.md` §11.3 only; this list is valid for all decisions, so they are here too. Answered points keep their row.

| ID | Question | Answer or proposal | Latest point | Status |
|---|---|---|---|---|
| K-6 | One organization uses up its part of the reserve | Proposal: common part of the platform for its sign-ins; changes refused | Before F3 is built | `OPEN` |
| K-7 | Attack that starts no waiting time | D-74: counted in the summary of the window | M1 | Answered with conditions (D-74) |
| K-8 | Limit for combined starts and summaries | D-74: at most 96 summaries per log and day | M1 | Answered with conditions (D-74) |
| K-9 | A signed-in user fills the log with refusals | Proposal: combine equal refusals | Before the slice | `OPEN` |
| K-10 | Limit of the table for counting and behavior at the limit | Behavior: D-76. Value: D-68 | Behavior M1; value before the pilot | Behavior answered with conditions (D-76); value `OPEN` |
| K-11 | Storage and retention of the hourly records | D-70 | M1 | Answered with conditions (D-70) |
| K-18 | May an owner start to read the audit log in the storage state? | Proposal: reading record uses the last part | Before F3 is built | `OPEN` |
| K-19 | Retention and freeing storage need a place for their own record | Proposal: small own place | Before F3 is built | `OPEN` |
| K-20 | "Time range" of a reading record | Entered: clock hour; confirm | Before reading is built | `OPEN` |
| K-21 | Unexpected storage failure after a correct password gives 503, a wrong password 401 | Not solved; conflict between D-52/D-66 and FR-AUD-004/4, D-60/8 | Before M1 part 8 | `OPEN` |
```

**CH-425** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-70 to D-76; E-5. Reason: History

Old:

```text
then the answers to K-12 to K-17 and the open question D-69. Version 1 of D-52 stays unchanged in §1.2.
```

New:

```text
then the answers to K-12 to K-17 and the open question D-69. Version 1 of D-52 stays unchanged in §1.2. Still on 2026-12-24, the answers to F-1 to F-7 of the final gate report followed as D-70 to D-76 (§1.4), and the open points K-6 to K-11 and K-18 to K-21 were added to §2 (E-5).
```

**CH-426** — `architecture/DATABASE_ARCHITECTURE.md`. Source: E-6; D-70, D-74. Reason: E-6: the rights table had no line for the operational records

Old:

```text
| Platform audit records | Platform | R A | R A D | R A |
```

New:

```text
| Platform audit records | Platform | R A | R A D | R A |
| Operational records (hourly telemetry, D-70) | Platform | R A | R D | — |
| Marks of summary windows (D-74) | Organization; platform for the platform log | R A C | R D | — |
```

**CH-427** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72. Reason: Rights for partitions

Old:

```text
The tables of the slice are added to this list when they are built. **Not in this table yet:** the operator command needs additional rights for an account that is not completed (D-64). They are a proposal in ADR-005.
```

New:

```text
The tables of the slice are added to this list when they are built. **Not in this table yet:** the operator command needs additional rights for an account that is not completed (D-64). They are a proposal in ADR-005. The audit tables are divided by month (§5.1); the rights hold for all their parts, and only the partition account below creates or removes a part.
```

**CH-428** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72 (F-3). Reason: Who creates partitions

Old:

```text
| Function owner | Nobody can sign in |
```

New:

```text
| Partition maintenance (`PROPOSED`, D-72) | Separate program, daily, and by command; never the running server | Creates the monthly parts of the audit tables in advance and removes a part that is empty after retention; nothing else. Needs a written exception in the list that AT-107 compares. |
| Function owner | Nobody can sign in |
```

**CH-429** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72 (F-3), H-1. Reason: F-3: design requirements for partitions

Old:

```text
| Audit | Low in normal use. During an attack limited by FR-AUD-004; sizes `OPEN` until the measurement in M1 | Index by organization and time; retention 1 year |
```

New:

```text
| Audit | Low in normal use. During an attack limited by FR-AUD-004; sizes `OPEN` until the measurement in M1 | Divided by month (§5.1); index by organization and time; retention 1 year |

### 5.1 Audit tables divided by time (D-72)

`APPROVED WITH CONDITIONS` (F-3), not final; these are **design requirements**, not a schema. No table, migration, or schema exists.

| Topic | Requirement |
|---|---|
| Strategy | PostgreSQL declarative range partitioning of the audit records of organizations and of the platform by the server time of storing (UTC), one part per calendar month. Summaries are normal records of the chain and are in the same parts. **No default part:** a row outside every part is refused, never stored somewhere else. The time is set by the server, so no record arrives late in a closed month. |
| Keys | Every unique key contains the partition key, as PostgreSQL demands. The order of a chain (organization, position) is therefore unique only inside a part; the lock on the state of the chain (§3) keeps it unique overall, and the daily check proves that positions go on without gap or repetition over the boundary of two parts. |
| Creation | The partition account creates parts in advance: the present month and at least the next two must always exist. The run is daily and idempotent, and can be started by command. A warning comes when fewer than two future months exist. The running server never changes the structure. |
| Closing | A month is closed after its end, when the outside value of the chain after its last record is stored and the daily check of the month has passed. A closed part gets no new record (its range is in the past) and no change. Its result is stored as the start value for the check of the next month. |
| Retention | 1 year (D-60/4, temporary until D-15). The daily run deletes expired records also inside the oldest part (FR-ORG-005/1) and stores the last removed position (FR-AUD-002). A part is removed only when it is empty and after the retention record is stored (K-19 `OPEN`: place of this record with used-up storage). **In the first year nothing is freed (H-1).** |
| Indexes | Defined on the parent table, so that every new part has them: (organization, time) for reading, (organization, position) for the chain, time for the platform log. Indexes count for the sizes of FR-AUD-004/1 and are part of the measurement in M1 (K-4). |
| Backup and restore | Base backup and archive of the database log contain all parts (§7). The restore check compares the list of parts with the expected months and checks the chain over all parts before anyone is admitted. After a restore to an earlier time, missing future parts are created before the service opens; parts that were removed later come back and are removed again by retention. Nothing of this is tested (AT-177, restore part: before the pilot). |
| Missing part or failed creation | Counts as used-up storage (FR-AUD-004/11): the storage state begins at once, sign-in gets the same 503 **before** the password check, so that no answer shows whether a password was correct; every event of FR-AUD-004/4 is refused with 503 and not performed; failures that would be recorded after the answer are counted in the telemetry. The partition run is repeated, and the operations view shows the condition (`OBSERVABILITY_AND_OPERATIONS.md` §3). Tested by AT-176. |
| Not decided here | Division of the telemetry and of the table for counting (not part of D-72); exact values of the sizes (K-4, D-68). |
```

**CH-430** — `architecture/OBSERVABILITY_AND_OPERATIONS.md`. Source: D-72, D-74, D-76 (F-7). Reason: F-7: recovery steps; F-3 and F-5 conditions for operation

Old:

```text
(blocker before the pilot, D-69) |

The external check sends the first message
```

New:

```text
(blocker before the pilot, D-69) |
| Table for counting failures at its limit; every sign-in gets 503 (D-76) | Follow §3.1 |
| Fewer than two future months of the audit tables exist, or a part could not be created (D-72) | Start the partition run by command and find the cause; until the part exists, the storage state holds (FR-AUD-004/11) |
| Summaries of windows missing (D-74) | Find out why storing fails; the summaries are written later, each for its own window |

### 3.1 Recovery when the table for counting is full (D-76)

`APPROVED WITH CONDITIONS` (F-7), not final; **not tried**. In M1 these steps are tried only on the developer computer (AT-178). Before the pilot they are tried on the real server together with the steps of D-69.

1. Confirm the state in the telemetry: kind "table for counting full", start, number of refused requests per hour. It names no account.
2. Never remove rows that a limit still needs (younger than 24 hours, D-53). Nobody has `TRUNCATE`. Do not lower or switch off a sign-in limit.
3. Start the deletion of failed sign-ins by command (own program and account). It removes only rows that are no longer used.
4. If the table stays at its limit, the attack goes on. Either wait, because every row expires after at most 24 hours, or raise the limit of the table as a setting, only after checking free storage against the sizes of K-4; the server checks settings at its start, so this needs a restart. Blocking source addresses outside ClassGuard is possible, but not part of the product.
5. Sign-in returns by itself when the table is below the end mark. Check in the telemetry that the state has ended, and compare the counts.
6. While the state holds, nobody can sign in, also no operator. A device can then not be revoked through the console: same effect as D-69 (`OPEN`, blocker before the pilot).

The external check sends the first message
```

**CH-431** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-71 (F-2). Reason: Status of M1 content

Old:

```text
Target versions (§3): `APPROVED` as targets (D-32). The rest is `PROPOSED`.
```

New:

```text
Target versions (§3): `APPROVED` as targets (D-32). Additions to M1 (§1.1): `APPROVED` by F-2 (D-71); their content follows D-70, D-72 to D-74, and D-76 (`APPROVED WITH CONDITIONS`); nothing depends on D-75 (`REVISE`) before it is decided. **The extended content is not final.** The rest is `PROPOSED`.
```

**CH-432** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-71 (F-2); D-70, D-72 to D-74, D-76. Reason: F-2: work of D-60 in M1

Old:

```text
**Order matters:** 7 comes before 8, because sign-in is the first function that needs the rules between organizations.

```

New:

```text
**Order matters:** 7 comes before 8, because sign-in is the first function that needs the rules between organizations.

### 1.1 Additions from D-60 (F-2, D-71)

The ten parts, their order, and "Not in M1" of D-33 stay unchanged. The additions make parts 3, 6, 7, 8, and 9 larger; no part is added, and nothing of the slice or the pilot moves into M1. **The extended content is not final.** Stages of the tests: `ACCEPTANCE_TESTS.md` §3.1; only the M1 part of a test belongs here.

| Part | Additional content | Decision | Additional tests (M1 part only) |
|---|---|---|---|
| 3 | Setup of the partition account with its rights (`DATABASE_ARCHITECTURE.md` §3) | D-72 | AT-107 (part) |
| 6 | Telemetry: hourly records in an own store with a fixed maximum size and 90 days; counting of 503 answers in memory, one record per hour and kind; missing summaries; measurement of sizes with warnings | D-60/6, D-65, D-70, D-76 | AT-145, AT-179 |
| 7 | Audit tables divided by month (§5.1 of the database architecture): parts, keys, indexes, creation, closing, retention inside the oldest part. Limits of D-60/1 and /3 for each log and the server; share of existing accounts **inside** the limit; marks and summaries of 15-minute UTC windows; important events stored with the change in one transaction | D-60/1 to /3, /7, /8, D-72, D-73, D-74, K-12, K-17 | AT-141, AT-142, AT-143, AT-152 (existing events), AT-153, AT-156, AT-163, AT-169 (existing events), AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 (without restore) |
| 8 | Storage state of D-66 in its F1 form: 503 for every sign-in before any check, also with a missing part; the same 503 while the table for counting is full; no record of an unknown account (K-12); sign-out with storing before success | D-60/5 (F1), D-66, D-72, D-76, K-12, K-16 | AT-144 (F1), AT-145, AT-149 (measurement), AT-150, AT-151, AT-155, AT-157 (F1), AT-178 |
| 9 | Local tests of storage exhaustion with a small test disk or test limits; measurement of record size, growth, and the sizes of K-4, K-17, D-68; report with proposed values. **Measured values are proposals, not decisions.** | D-60/K-4, D-68, D-73 | AT-144 (F1), AT-161, AT-176 |

**K-12 to K-17 in M1:** K-12 (AT-155, AT-163), K-16 (AT-169 for existing events), K-17 (AT-142, AT-170, AT-171). K-13 and K-14 have no M1 part (slice and later); K-15 needs the second factor (pilot).
**K-18 to K-20:** no requirement is approved; nothing of them is added to M1. They stay `OPEN` and need their own check.
**Waiting for D-75 (`REVISE`):** the behavior of sign-out in the storage state before storage is used up (F1). Until the decision, M1 tests only what F1 can really do (AT-144, AT-157, M1 parts).
**Effect on D-33:** larger parts 6 to 9, one more database account in part 3, 25 more tests (M1 parts) in the local command. This is an extension of the content, not a change of the ten parts. The Product Owner approved it with F-2; the texts it relies on are not final.

```

**CH-433** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-70, D-74 to D-76, K-21. Reason: Condition 1 updated

Old:

```text
and K-7, K-8, K-10, K-11 (SRS §11.3) |
```

New:

```text
and D-75 (F1 in M1, `REVISE`) and K-21 (SRS §11.3). K-7, K-8, K-10 (behavior), and K-11 are answered with conditions by D-74, D-76, and D-70 (§1.1). |
```

**CH-434** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-75. Reason: F1 state

Old:

```text
| F1 in the first slice (D-67, `OPEN`); in M1 it is permitted only for local tests | Before the slice |
```

New:

```text
| F1 in the first slice (D-67, `OPEN`); in M1 it is permitted only for local tests; its exact behavior in M1 is D-75 (`REVISE`, before part 8) | Before the slice |
```

**CH-435** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-70 to D-76. Reason: D-60 specification must show the answers

Old:

```text
### 2.3 Still open from version 1
```

New:

```text
### 2.4 Answered by F-1 to F-7 (D-70 to D-76)

Added on 2026-12-24. Complete texts: register §1.4 and `PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md`. The tables below in §2.3 stay as history.

| Point | Answer | Entered in |
|---|---|---|
| K-7, K-8 | D-74: summary per fixed 15-minute UTC window, at most 96 per day and log; replaces "at the end of each waiting time" of D-60/2 | FR-AUD-004/2, /3; AT-006, AT-143, AT-173 to AT-175 |
| K-10 | D-76: at the limit, 503 for every sign-in; value `OPEN` (D-68) | FR-IAM-001/7; §7.1; AT-149, AT-178 |
| K-11 | D-70: own store, fixed size, 90 days | §7.1; NFR-OBS-004; AT-179 |
| K-17 (inside or in addition) | D-73: inside | FR-AUD-004/1, /10; AT-142, AT-170, AT-171 |
| H-1 | D-72: division by month | FR-AUD-004/11; `DATABASE_ARCHITECTURE.md` §5.1; AT-176, AT-177 |
| F1 exact (H-8) | D-75: `REVISE`; version 2 proposed | Not entered; AT-144 and AT-157 test only what F1 can do |

### 2.3 Still open from version 1
```

**CH-436** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-75. Reason: F1 not exact yet

Old:

```text
| M1, local, only invented data | F1: sign-in and changes stop when no record can be stored |
```

New:

```text
| M1, local, only invented data | F1: sign-in and changes stop when no record can be stored. Exact behavior: D-75 (`REVISE`) |
```

**CH-437** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-70, D-74 to D-76. Reason: Risk list updated

Old:

```text
| K-6 to K-11, K-18 to K-20, D-67, D-68 | Need an answer or a measurement |
```

New:

```text
| K-6, K-9, K-18 to K-21, D-67, D-68, D-75 | Need an answer or a measurement. K-7, K-8, K-10 (behavior), K-11: answered with conditions (D-70, D-74, D-76) |
```

**CH-438** — `requirements/SRS.md`. Source: D-74; consistency check. Reason: AT-175 covers NFR-OBS-004 (missing summaries in the telemetry), but the requirement did not list it

Old:

```text
| AT-145, AT-149, AT-161, AT-178, AT-179 |
```

New:

```text
| AT-145, AT-149, AT-161, AT-175, AT-178, AT-179 |
```

**CH-439** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-74; consistency check. Reason: AT-175 covers NFR-OBS-004 (missing summaries in the telemetry), but the requirement did not list it

Old:

```text
| CORE-07, AUD-01 | — | AT-145, AT-149, AT-161, AT-178, AT-179 |
```

New:

```text
| CORE-07, AUD-01 | — | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179 |
```

**CH-440** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-74; consistency check. Reason: AT-175 covers NFR-OBS-004 (missing summaries in the telemetry), but the requirement did not list it

Old:

```text
| T-22 | AT-145, AT-149, AT-161, AT-178, AT-179 |
```

New:

```text
| T-22 | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179 |
```

## 9. Part 7: D-75, D-77 (K-21), and conditions of D-70, D-72, D-73, D-76

Added on 2026-12-24. 74 changes, CH-441 to CH-514. Report: `PHASE_04_D75_K21_DECISIONS_REPORT.md`. No decision is final.

**CH-441** — `requirements/SRS.md`. Source: D-75, D-77. Reason: D-75 is no longer REVISE; its text is entered

Old:

```text
D-71 (F-2) changes only the plan of M1; D-75 (F-6) is `REVISE` and has no text here.
```

New:

```text
D-71 (F-2) changes only the plan of M1. The texts from D-75 (F-6, version 2) and D-77 (K-21) are `PROPOSED` too.
```

**CH-442** — `requirements/SRS.md`. Source: D-77 (K-21); D-52, D-66, D-36, D-76. Reason: K-21: same 503 for correct and wrong passwords when a needed record cannot be stored

Old:

```text
No answer shows which of the three states (overload, storage, full table) holds.
```

New:

```text
No answer shows which of the three states (overload, storage, full table) holds. In F1 (M1 only), the storage state means the levels S and Z of FR-AUD-004/12.<br>8. **The answer of the password step is given only after every record that this attempt needs is stored** (D-77, K-21): for a success, the session and its audit record in one transaction; for a failure below the limits of FR-AUD-004, its audit record and its row in the table for counting; above these limits, its row in the table for counting. If one of them cannot be stored, a correct and a wrong password, an unknown account, and an unknown organization get the same 503 as in criteria 5 and 7. Such an attempt is **not** a successful sign-in: no session, no token, no cookie, no known browser, no end of an earlier session (FR-IAM-004/4), no reset of a count, no record of success. A row for counting that was stored still counts, so that no limit becomes weaker. The failure starts the storage state at once (FR-AUD-004/6), so that following requests get the 503 before any check. Before the password step, the server also reads the latest result of its storage check; a failed check starts the storage state as well. `OPEN`: K-22 (§11.3).
```

**CH-443** — `requirements/SRS.md`. Source: D-75, D-77. Reason: New tests

Old:

```text
| Verification | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178 |
```

New:

```text
| Verification | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178, AT-181, AT-182 |
```

**CH-444** — `requirements/SRS.md`. Source: D-75. Reason: AT-182 covers FR-IAM-004/5

Old:

```text
| Verification | AT-007, AT-008, AT-157, AT-168 |
```

New:

```text
| Verification | AT-007, AT-008, AT-157, AT-168, AT-182 |
```

**CH-445** — `requirements/SRS.md`. Source: D-77 (K-21), D-60/8. Reason: K-21 narrows the permission of D-60/8 for the password step

Old:

```text
Failed attempts may be recorded after the answer.<br>5.
```

New:

```text
Failed attempts may be recorded after the answer, **except in the password step**: there, FR-IAM-001/8 holds (D-77). The record of the first start of a waiting time stays after the answer (FR-IAM-003/3).<br>5.
```

**CH-446** — `requirements/SRS.md`. Source: D-75 (F-6). Reason: F1 is defined exactly in criterion 12

Old:

```text
Only in local tests of M1 may the service stop recording and refuse instead (F1). F1 in the first slice is `OPEN` (D-67).
```

New:

```text
Only in local tests of M1 may F1 of criterion 12 be used instead. F1 in the first slice is `OPEN` (D-67).
```

**CH-447** — `requirements/SRS.md`. Source: D-73 (F-4), K-17. Reason: Conditions of F-4

Old:

```text
In the log of an organization, records about the first start of a waiting time per day and existing account have an own share **inside** the limits of criterion 1 (D-73), with an own upper limit; other records cannot use it, also while it is not used up.
```

New:

```text
In the log of an organization, records about the first start of a waiting time per day and existing account have an own share **inside** the limits of criterion 1 (D-73), with an own upper limit; other records cannot use it, also while it is not used up. Each organization has its own share in its own log; the share never makes the log exceed its limit and never uses the limit, share, or guaranteed size of another organization, of the platform log, or of the reserve.
```

**CH-448** — `requirements/SRS.md`. Source: D-72 (F-3), D-75 (F-6), D-60/K-3, D-60/K-16, D-66. Reason: Failed partition creation gives a safe S; F1 levels N, S, Z

Old:

```text
If the part for the present time is missing or cannot be created, this counts as used-up storage: the storage state of criterion 6 begins at once, every event of criterion 4 is refused with 503 and not performed, and a warning is given. No record is put into another part. |
```

New:

```text
**A failed creation** of the part of the next month, when the end of the month is nearer than a set time (value `OPEN`), starts the storage state at once (in F1: level S), while records can still be stored. Before that time, it gives a warning. **If the part for the present time is missing**, no record can be stored (in F1: level Z): every event of criterion 4 is refused with 503 and not performed, and a warning is given. No record is put into another part.<br>12. **F1 (D-75), only in local tests of M1 with invented data.** F1 has no reserve. **N:** normal. **S:** the storage state has begun (start mark reached, or criterion 11), and records can still be stored; it ends only above the end mark (criterion 6). **Z:** no audit record can be stored. Sign-in: N normal; S and Z the same 503 before any check (FR-IAM-001/7, /8), never a session or token. Sign-out, ending a session, revoking a device, and disabling a user: N normal; S performed under the conditions of D-60/K-3, with change and record in one transaction and success only after it is stored; Z refused with 503 and not performed (D-60/K-16); after a refused sign-out, the browser removes its cookie and says that the session on the server may still be open. Revoking and disabling exist only after M1. Other changes: S and Z 503, not performed. A session always ends at its time limit (FR-IAM-004/2), in every level. The space between the start mark and Z is only counted, not guaranteed; a real full disk leads at once to Z. |
```

**CH-449** — `requirements/SRS.md`. Source: D-72, D-75, D-70. Reason: New tests for FR-AUD-004

Old:

```text
AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 |
```

New:

```text
AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177, AT-180, AT-182, AT-183 |
```

**CH-450** — `requirements/SRS.md`. Source: D-70 (F-1). Reason: Conditions of F-1

Old:

```text
| refers to no account and no typed text | Platform | — | 90 days, in an own store with a fixed maximum size, apart from audit log and server log; if the store is full, the oldest record is removed first (D-70); size from the measurement in M1 |
```

New:

```text
| refers to no account and no typed text; never contains a password, token, key, session identifier, or hash of typed text | Platform | — | 90 days, in an own store with an own bounded quota, apart from audit log and server log; it never uses the reserve of the audit log or its last part; if the store is full, the oldest record is removed first (D-70); quota `OPEN` until the measurement in M1 |
```

**CH-451** — `requirements/SRS.md`. Source: D-70 (F-1). Reason: Conditions of F-1

Old:

```text
The hourly records are kept 90 days in an own store with a fixed maximum size (D-70).
```

New:

```text
The hourly records are kept 90 days in an own store with an own bounded quota (value `OPEN`, measured in M1); they never use the reserve of the audit log and never contain a secret or credential (D-70). A full or failed telemetry store never blocks, delays, or changes a security action or an audit record, and never starts the storage state; the lost counts are counted in memory.
```

**CH-452** — `requirements/SRS.md`. Source: D-70. Reason: AT-183

Old:

```text
| AT-145, AT-149, AT-161, AT-175, AT-178, AT-179 |
```

New:

```text
| AT-145, AT-149, AT-161, AT-175, AT-178, AT-179, AT-183 |
```

**CH-453** — `requirements/SRS.md`. Source: D-75. Reason: D-75 answered

Old:

```text
| D-75 | FR-AUD-004/5 | Exact behavior of F1 in M1 (F-6). The first proposal was not approved (`REVISE`). Version 2: `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 | Before M1 part 8 |
```

New:

```text
| D-75 | FR-AUD-004/5, /12 | Exact behavior of F1 in M1 (F-6). The first proposal was not approved (`REVISE`). **Version 2 is answered with conditions (D-75) and entered as FR-AUD-004/12.** | Before M1 part 8 |
```

**CH-454** — `requirements/SRS.md`. Source: D-77, D-36, D-52. Reason: K-21 answered; two findings of the check against D-36, D-52, D-66 recorded as open

Old:

```text
The storage state (criteria 6 and 11) closes the case only when the failure was foreseen. | Before M1 part 8 |
```

New:

```text
The storage state (criteria 6 and 11) closes the case only when the failure was foreseen. **Answered with conditions (D-77):** FR-IAM-001/8. | Before M1 part 8 |
| K-22 | FR-IAM-001/8 | **Remaining gap of D-77.** Above the limits of FR-AUD-004, a wrong password needs only its row for counting, no audit record. If only the audit storage fails and no check has found it yet, a wrong password still gets 401, but the first correct one gets 503. One request can therefore show a correct password, until the storage state begins. The storage check before the password step makes the time short, but does not close it. Possible ways (not chosen): every failure in the password step also writes to the audit storage; or the check runs before every password step. | Before M1 part 8 |
| K-23 | FR-IAM-001/7, /8 | D-77 adds a cause of the same 503 to D-52 version 2, which is `APPROVED WITH CONDITIONS`. Version 1 (`APPROVED`) and D-36 name only overload as a reason for 503 instead of 401. If version 2 is not made final, D-77 has no base. | Before D-52 version 2 is made final |
```

**CH-455** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-75, D-77, D-72, D-73. Reason: Status

Old:

```text
E-2, E-3, and E-7 of the final gate report are corrected in AT-142, AT-144, AT-156, AT-157, AT-170, and AT-171.
```

New:

```text
E-2, E-3, and E-7 of the final gate report are corrected in AT-142, AT-144, AT-156, AT-157, AT-170, and AT-171. D-75 and D-77 add AT-180 to AT-183 and change AT-157, AT-170, AT-176.
```

**CH-456** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-75 (F-6). Reason: Level S can now be tested

Old:

```text
| **M1 (F1):** while no record can be stored, sign out in the first session and let the second reach its time limit; use both; sign in again.
```

New:

```text
| **M1 (F1):** in level S (start mark reached, records can still be stored), sign out in the first session; then, in level Z (a test function makes storing every record fail), sign out in the second session and let a third reach its time limit; use all; sign in again.
```

**CH-457** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-75 (F-6), D-60/K-3, D-60/K-16. Reason: Expected result for S and Z

Old:

```text
| **M1 (F1):** sign-out gets 503 and is not confirmed; the browser removes its cookie, and the page says that the session on the server may still be open; that session ends at the latest at its time limit; the session that reached its time limit is refused (FR-IAM-004/5); no change exists without its record; a new sign-in gets 503. Sign-out in the storage state **before** storage is used up depends on D-75 (`REVISE`) and is not tested before that decision.
```

New:

```text
| **M1 (F1):** in S, sign-out ends the session on the server and is confirmed only after change and record are stored; in Z, sign-out gets 503 and is not confirmed; the browser removes its cookie, and the page says that the session on the server may still be open; that session ends at the latest at its time limit; the session that reached its time limit is refused (FR-IAM-004/5); no change exists without its record; a new sign-in gets 503 in S and in Z.
```

**CH-458** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-73 (F-4). Reason: Conditions of F-4

Old:

```text
the log never exceeds its limit, the share included (D-73); sign-in limits still hold; reserve unchanged |
```

New:

```text
the log never exceeds its limit, the share included (D-73); normal records cannot be stored in a free share; the limit, share, and records of a second organization and of the platform log are unchanged; sign-in limits still hold; reserve unchanged |
```

**CH-459** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-72 (F-3), D-75. Reason: Failed creation gives S, missing present part gives Z

Old:

```text
| AT-176 | M1 | Recovery | FR-AUD-004/11, FR-IAM-001/7, FR-AUD-004/4 | Audit tables divided by month; in the test database the part for the present month is missing, and its creation is made to fail | Sign in with correct, wrong, and unknown data and as operator; sign out; create an organization inside the server; move the clock over a month boundary while the next part is missing | The storage state begins; every sign-in gets the same 503 before any check; no event of FR-AUD-004/4 is confirmed or performed; no record goes into another part, and no default part exists; a warning is given and counted in the telemetry; after the part is created, normal work returns with a valid chain |
```

New:

```text
| AT-176 | M1 | Recovery | FR-AUD-004/11, FR-AUD-004/12, FR-IAM-001/7, FR-AUD-004/4 | Audit tables divided by month; creation of the next part is made to fail; then the part for the present month is missing | (a) Make creation of the next part fail before and inside the set time before the month end; (b) remove the present part in the test database. In each case sign in with correct, wrong, and unknown data and as operator; sign out; create an organization inside the server | (a) Before the set time: only a warning. Inside it: level S at once; every sign-in gets the same 503 before any check; sign-out works and is confirmed only after storing. (b) Level Z: every sign-in gets the same 503; no event of FR-AUD-004/4 is confirmed or performed; sign-out gets 503. In both: no record goes into another part, and no default part exists; a warning is given and counted in the telemetry; after the part is created, normal work returns with a valid chain |
```

**CH-460** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-72, D-75, D-77, D-70. Reason: Tests for the partition account, K-21, F1 levels, telemetry

Old:

```text
| Telemetry never becomes audit evidence and never names an account |

## 4. Planned tests
```

New:

```text
| Telemetry never becomes audit evidence and never names an account |
| AT-180 | M1 | Security | FR-AUD-004/11 | Database with all accounts of part 3; the partition account and its two functions exist | As partition account: read, add, change, and delete audit rows; create another table; call the functions with a past month, a month too far ahead, a text that contains SQL, and a part that is not empty or not expired. As application, Liquibase, and retention account: call the functions. Read the attributes of all accounts | The partition account can only call its two functions and changes only the expected parts; every other action is refused; a non-empty or not expired part is never removed; names come never from the input; the other accounts cannot call the functions; no account of the list is superuser or may create roles or bypass row rules; the result equals the list of AT-107 | A mistake in the maintenance can never remove evidence |
| AT-181 | M1 | Security | FR-IAM-001/8, FR-AUD-004/4, NFR-SEC-005 | Known and unknown accounts and organizations, operator; a known browser with an open session; a test function makes storing fail for (a) the record of success, (b) the record of a failure below the limit, (c) the row for counting; largest permitted time difference fixed before the run | In each case sign in with the correct and with a wrong password, with an unknown account, an unknown organization, and as operator; then use the earlier session and repeat the requests; compare status, body, headers, cookies, and times | Every request gets the same 503 with the same headers; no session, token, cookie, or known browser is created; the earlier session of the browser still works; no count is reset; a row for counting that was stored counts; no record of success exists; the next requests get the 503 before any check; times differ by no more than the fixed value. The case of K-22 is shown and reported, not passed | A 503 never shows whether a password was correct, and is never a success |
| AT-182 | M1 | Recovery | FR-AUD-004/12, FR-IAM-001/7, FR-IAM-004/5, FR-AUD-004/9 | Test values for start and end mark; open sessions; controlled clock | In N, S, and Z: sign in, sign out, end another own session, make an ordinary change; let a session reach its time limit; stop the server during sign-out in S; repeat the sign-out; move from Z back to S and N by freeing storage | N normal. S: sign-in 503; sign-out and ending a session work and are confirmed only after storing; ordinary changes 503 and not performed. Z: everything of FR-AUD-004/4 gets 503 and is not performed. Time limits work in every level. After the stop: change and record together or not at all; the repetition has no second effect. Levels change only at the marks | No success without its record, and no security action is blocked in S |
| AT-183 | M1 | Recovery | NFR-OBS-004, FR-AUD-004/5 | Telemetry store with a small test quota; audit storage normal | Fill the telemetry store to its quota and make writing to it fail; then sign in, sign out, cause failures and overload; search the telemetry for marked passwords, tokens, and typed texts | Sign-in, sign-out, and audit records work as without the failure; the storage state does not begin; the telemetry never uses the reserve or the audit storage; lost counts are counted in memory; no secret or typed text is in the telemetry | Telemetry can never stop a security action |

## 4. Planned tests
```

**CH-461** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-75, D-77. Reason: Version

Old:

```text
corrected by hand for E-1 and D-70 to D-76 |
```

New:

```text
corrected by hand for E-1, D-70 to D-77 |
```

**CH-462** — `requirements/REQUIREMENTS_TRACEABILITY.md` (2 places). Source: D-75, D-77. Reason: Criterion 8 and new tests (two rows)

Old:

```text
| FR-IAM-001 | MUST | US-001 | FR-IAM-001/1–7 | AC-01.1 | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178 |
```

New:

```text
| FR-IAM-001 | MUST | US-001 | FR-IAM-001/1–8 | AC-01.1 | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178, AT-181, AT-182 |
```

**CH-463** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-75. Reason: AT-182

Old:

```text
| FR-IAM-004 | MUST | US-003 | FR-IAM-004/1–5 | AC-01.3 | AT-007, AT-008, AT-157, AT-168 |
```

New:

```text
| FR-IAM-004 | MUST | US-003 | FR-IAM-004/1–5 | AC-01.3 | AT-007, AT-008, AT-157, AT-168, AT-182 |
```

**CH-464** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-75. Reason: Criterion 12

Old:

```text
| FR-AUD-004 | MUST | US-041 | FR-AUD-004/1–11 |
```

New:

```text
| FR-AUD-004 | MUST | US-041 | FR-AUD-004/1–12 |
```

**CH-465** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-70, D-72, D-75. Reason: New tests

Old:

```text
AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 |
```

New:

```text
AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177, AT-180, AT-182, AT-183 |
```

**CH-466** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-77. Reason: AT-181

Old:

```text
| NFR-SEC-005 Request limits | CORE-07, IAM-01 | AC-13.4 | AT-083, AT-149, AT-171, AT-178 |
```

New:

```text
| NFR-SEC-005 Request limits | CORE-07, IAM-01 | AC-13.4 | AT-083, AT-149, AT-171, AT-178, AT-181 |
```

**CH-467** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-70. Reason: AT-183

Old:

```text
| CORE-07, AUD-01 | — | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179 |
```

New:

```text
| CORE-07, AUD-01 | — | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179, AT-183 |
```

**CH-468** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-75, D-77. Reason: FR-IAM-001/8, FR-AUD-004/12

Old:

```text
| Acceptance criteria | 195 |
```

New:

```text
| Acceptance criteria | 197 |
```

**CH-469** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-72, D-75, D-77, D-70. Reason: AT-180 to AT-183

Old:

```text
| Tests in `ACCEPTANCE_TESTS.md` §3 | 158 |
```

New:

```text
| Tests in `ACCEPTANCE_TESTS.md` §3 | 162 |
```

**CH-470** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-70. Reason: Conditions of F-1

Old:

```text
| D-70 (F-1), K-11 | NFR-OBS-004, §7.1 OperationalRecord | AT-179 | 025 | Overload leaves no trace | Own store, fixed size, 90 days |
```

New:

```text
| D-70 (F-1), K-11 | NFR-OBS-004, §7.1 OperationalRecord | AT-179, AT-183 | 025 | Overload leaves no trace; telemetry stops security actions | Own bounded quota, 90 days, no reserve, no secrets |
```

**CH-471** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-72. Reason: Partition account

Old:

```text
| D-72 (F-3) | FR-AUD-004/11, FR-ORG-005 | AT-176, AT-177 | 015 |
```

New:

```text
| D-72 (F-3) | FR-AUD-004/11, FR-ORG-005 | AT-176, AT-177, AT-180 | 005, 015 |
```

**CH-472** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-75. Reason: D-75 answered

Old:

```text
| **D-75 (F-6, `REVISE`)** | FR-AUD-004/5 | AT-144, AT-157 (M1 parts) | 015 | F1 not exact | **Version 2 proposed; not entered** |
```

New:

```text
| D-75 (F-6, version 2) | FR-AUD-004/5, /12 | AT-144, AT-157, AT-176, AT-182 | 015 | F1 not exact | Levels N, S, Z |
```

**CH-473** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-77, K-22, K-23. Reason: K-21 answered; findings

Old:

```text
| K-21 (`OPEN`) | FR-IAM-001/6, FR-AUD-004/4 | — | 014, 015 | Correct password visible through 503 | **None yet** |
```

New:

```text
| D-77 (K-21) | FR-IAM-001/8, FR-AUD-004/4 | AT-181 | 014, 015 | Correct password visible through 503 | Same 503 for all; records before the answer |
| **K-22, K-23 (`OPEN`)** | FR-IAM-001/7, /8 | AT-181 (K-22 reported) | 014 | One request can still show a correct password; base of D-77 | **None yet** |
```

**CH-474** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-75, D-77. Reason: New tests

Old:

```text
AT-163, AT-176, AT-178 |
```

New:

```text
AT-163, AT-176, AT-178, AT-181, AT-182 |
```

**CH-475** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-75. Reason: AT-182

Old:

```text
| FR-IAM-004 | Sign-out and session expiry | B-IAM | T-17 | AT-007, AT-008, AT-157, AT-168 |
```

New:

```text
| FR-IAM-004 | Sign-out and session expiry | B-IAM | T-17 | AT-007, AT-008, AT-157, AT-168, AT-182 |
```

**CH-476** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-70, D-72, D-75. Reason: New tests

Old:

```text
AT-173, AT-174, AT-175, AT-176, AT-177 |
```

New:

```text
AT-173, AT-174, AT-175, AT-176, AT-177, AT-180, AT-182, AT-183 |
```

**CH-477** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-77. Reason: AT-181

Old:

```text
| T-22 | AT-083, AT-149, AT-171, AT-178 |
```

New:

```text
| T-22 | AT-083, AT-149, AT-171, AT-178, AT-181 |
```

**CH-478** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-70. Reason: AT-183

Old:

```text
| T-22 | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179 |
```

New:

```text
| T-22 | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179, AT-183 |
```

**CH-479** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-75, D-70. Reason: AT-182, AT-183

Old:

```text
| Recovery | 17 |
```

New:

```text
| Recovery | 19 |
```

**CH-480** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-72, D-77. Reason: AT-180, AT-181

Old:

```text
| Security | 38 |
```

New:

```text
| Security | 40 |
```

**CH-481** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-70 to D-77. Reason: Four new tests

Old:

```text
| **Total** | 158 |
```

New:

```text
| **Total** | 162 |
```

**CH-482** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-77 (K-21). Reason: ADR-014 must follow K-21

Old:

```text
| Proposal from D-73, D-74, D-76 |
```

New:

```text
| Proposal from D-77 (K-21) | The password step answers only after the records it needs are stored (success: session and audit record; failure: record below the limit and row for counting). Otherwise a correct and a wrong password get the same 503, and nothing counts as a success. A failure starts the storage state at once. Remaining gap K-22; base K-23 (D-52 version 2). `APPROVED WITH CONDITIONS`, not final. |
| Proposal from D-73, D-74, D-76 |
```

**CH-483** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-75 (F-6), D-77, D-72. Reason: ADR-015 must follow D-75

Old:

```text
K-6, K-9, K-18, K-19, K-21. F1 in M1 is `REVISE` (D-75). K-7 and K-8 are answered with conditions (D-74). |
```

New:

```text
K-6, K-9, K-18, K-19, K-22, K-23. K-7, K-8 (D-74), F1 in M1 (D-75), and K-21 (D-77) are answered with conditions. |
| Proposal from D-75: F1 | Only in local tests of M1. Levels N, S (storage state, records still possible), Z (no record possible). Sign-in: 503 in S and Z. Sign-out, ending a session, revoking, disabling: in S with change and record in one transaction (K-3); in Z 503 (K-16). A failed creation of the next part starts S; a missing present part means Z (FR-AUD-004/11, /12). |
```

**CH-484** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-70 (F-1). Reason: Conditions of F-1

Old:

```text
| Proposal from D-70 and D-76 | The hourly records are kept in an own table with a fixed maximum size, apart from audit log and server log, for 90 days; the oldest is removed first (D-70).
```

New:

```text
| Proposal from D-70 and D-76 | The hourly records are kept in an own table with an own bounded quota (value `OPEN`), apart from audit log and server log, for 90 days; the oldest is removed first; they never use the reserve of the audit log and contain no secret; a full or failed telemetry store never blocks a security action or starts the storage state (D-70).
```

**CH-485** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-72 (F-3). Reason: ADR-005 lists the accounts; the new one must be named

Old:

```text
## ADR-006: Written SQL through Spring
```

New:

```text
**Addition from D-72 (2026-12-24), `PROPOSED`:** a partition account and a role without sign-in that owns the audit tables; the account may only call two functions of this role. Privilege model: `DATABASE_ARCHITECTURE.md` §3.1.

## ADR-006: Written SQL through Spring
```

**CH-486** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-75, D-77. Reason: Status

Old:

```text
D-70 to D-76 (§1.4): D-71 `APPROVED`, five `APPROVED WITH CONDITIONS`, D-75 `REVISE`. **None of them is final.**
```

New:

```text
D-70 to D-76 (§1.4): D-71 `APPROVED`, five `APPROVED WITH CONDITIONS`, D-75 `REVISE` at first; in the second answer (§1.5), D-75 and D-77 (K-21) `APPROVED WITH CONDITIONS`, and the conditions of D-70, D-72, D-73, and D-76 were named. **None of them is final.**
```

**CH-487** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-75. Reason: The first answer stays as history; a pointer to the second answer is added

Old:

```text
| D-75 | F-6: exact F1 (H-8) | **The first proposal is not approved.** It refused sign-out and the other actions of K-3 as soon as no record could be stored. Version 2 (in line with K-3, K-15, K-16, D-66) is proposed in the report §3; conflict K-21 is `OPEN`. | `REVISE` |

```

New:

```text
| D-75 | F-6: exact F1 (H-8) | **The first proposal is not approved.** It refused sign-out and the other actions of K-3 as soon as no record could be stored. Version 2 (in line with K-3, K-15, K-16, D-66) is proposed in the report §3; conflict K-21 is `OPEN`. | `REVISE` (first answer; see §1.5) |

```

**CH-488** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-70 to D-77. Reason: New register section with the second answer

Old:

```text

## 2. Not decided
```

New:

```text

### 1.5 Second answer: D-75, K-21, and conditions of F-1, F-3, F-4, F-7

The Product Owner answered `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 and §9 on 2026-12-24. **None of these decisions is final.** Texts: `docs/implementation/PHASE_04_D75_K21_DECISIONS_REPORT.md`; entered as `PROPOSED`. §1.4 stays unchanged as the first answer.

| ID | Point | Decision with its conditions | Status |
|---|---|---|---|
| D-75 | F-6, version 2: F1 in M1 | Levels **N** (normal), **S** (storage problem has begun, records can still be stored), **Z** (no audit record can be stored). Sign-in: N normal; S and Z 503; a sign-in without a stored audit record gives no session and no token. Sign-out, ending a session, revoking a device, disabling a user: in S with the conditions of K-3; in Z 503 if the security state cannot be stored reliably. Success only after the change and its audit record are stored reliably. | `APPROVED WITH CONDITIONS` |
| D-77 | K-21: sign-in when the audit record cannot be stored | The same 503 for a correct and a wrong password. **Conditions:** the result of the credentials is never visible from outside; a 503 is never a successful authentication; consistency with D-52, D-66, and D-36 is checked. Findings of that check: K-22, K-23 (§2). | `APPROVED WITH CONDITIONS` |
| D-70 | F-1: telemetry | **Conditions:** storage apart from the audit log; 90 days; own bounded quota (value `OPEN`); never the critical reserve of the audit log; no secret credentials; a full telemetry store never breaks a security action; volume and limits measured in M1 | `APPROVED WITH CONDITIONS` |
| D-73 | F-4: share of K-17 | **Conditions:** inside the own audit log of each organization; never beyond the limit of the log; never the quota of another organization; normal records cannot take the share; the share is bounded; size `OPEN` until the measurement in M1 | `APPROVED WITH CONDITIONS` |
| D-72 | F-3: partition strategy | Confirmed. **Additional conditions:** a new database account in M1 part 3, only for the lifecycle of parts; not superuser; separate from the application and Liquibase accounts; own protected credential; permission tests in M1; a failed creation leads to a safe state S. Privilege model: `DATABASE_ARCHITECTURE.md` §3.1 | `APPROVED WITH CONDITIONS` |
| D-71 | F-2: work of D-60 in M1 | Confirmed | `APPROVED` (not final) |
| D-76 | F-7: full table for counting | Confirmed: 503 for every sign-in | `APPROVED WITH CONDITIONS` |

## 2. Not decided
```

**CH-489** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-75. Reason: State of the row

Old:

```text
| D-75 | F-6: exact behavior of F1 in M1 | First proposal not approved; version 2 in `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 | Before M1 part 8 | `REVISE` |
```

New:

```text
| D-75 | F-6: exact behavior of F1 in M1 | First proposal not approved; version 2 in `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 | Before M1 part 8 | Was `REVISE`; version 2 answered with conditions (§1.5) |
```

**CH-490** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-77, K-22, K-23. Reason: K-21 answered; findings

Old:

```text
| K-21 | Unexpected storage failure after a correct password gives 503, a wrong password 401 | Not solved; conflict between D-52/D-66 and FR-AUD-004/4, D-60/8 | Before M1 part 8 | `OPEN` |
```

New:

```text
| K-21 | Unexpected storage failure after a correct password gives 503, a wrong password 401 | D-77: same 503 for both (FR-IAM-001/8) | Before M1 part 8 | Answered with conditions (D-77) |
| K-22 | Remaining gap of D-77: above the limits, a wrong password writes no audit record, so one request can still show a correct password before the storage state begins | Not solved; ways in `SRS.md` §11.3 | Before M1 part 8 | `OPEN` |
| K-23 | D-77 extends D-52 version 2, which is not final; D-36 and version 1 name only overload | Decide together with D-52 version 2 | Before D-52 version 2 is final | `OPEN` |
```

**CH-491** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-75, D-77. Reason: History (appended, nothing removed)

Old:

```text
and the open points K-6 to K-11 and K-18 to K-21 were added to §2 (E-5).
```

New:

```text
and the open points K-6 to K-11 and K-18 to K-21 were added to §2 (E-5). Then the second answer followed (§1.5): D-75 version 2, D-77 for K-21, and the conditions of D-70, D-72, D-73, D-76; K-22 and K-23 were added to §2.
```

**CH-492** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72 (F-3). Reason: Privilege model of the partition account

Old:

```text
| Partition maintenance (`PROPOSED`, D-72) | Separate program, daily, and by command; never the running server | Creates the monthly parts of the audit tables in advance and removes a part that is empty after retention; nothing else. Needs a written exception in the list that AT-107 compares. |
```

New:

```text
| Partition maintenance (`PROPOSED`, D-72) | Separate program, daily, and by command; never the running server; own system user | Only: call the two partition functions of §3.1. No right on any table. Needs a written exception in the list that AT-107 compares. |
| Partition owner (`PROPOSED`, D-72) | Nobody can sign in | Owns the audit tables and their parts and the two partition functions; nothing else |
```

**CH-493** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72 (F-3). Reason: Conditions of D-72: privilege model

Old:

```text

**Setup of the accounts.**
```

New:

```text

### 3.1 Partition account (D-72)

`APPROVED WITH CONDITIONS`, not final; a design, **not tested**. Basis: PostgreSQL allows creating, attaching, detaching, and removing a part only for the owner of the tables (to be confirmed with PostgreSQL 18.7 in M1 part 3). A login account that owns the audit tables could change every audit record. Therefore the owner cannot sign in, and the login account gets only two narrow functions.

| Element | Rule |
|---|---|
| Partition owner | Role without sign-in. Owns the audit tables of organizations and of the platform, their parts, and the two functions. Not superuser; may not create roles or databases, bypass row rules, or replicate. The migration account may change the structure of these tables through this role; this is a written exception on the list of AT-107, like the function owner. |
| Partition account | Login account for the maintenance program only. Not superuser; no creation of roles or databases; may not bypass row rules or replicate; does not inherit rights of other roles; a low limit of connections. Rights: connect, use the schema of the two functions, run them. **No right on any table, also not read.** |
| Function 1 | Creates the missing parts from the present month up to the number of months set (at most 3 ahead). Names and ranges are calculated inside the function from the date; no name comes from the input. Fixed search path; every name with its schema. |
| Function 2 | Removes the part of one named month only if the month has ended more than the retention ago, the part is empty, and the record of the retention run exists. Otherwise it refuses and changes nothing. |
| Separation | Application, Liquibase, retention, backup, and operator command cannot run the two functions. The partition account cannot use any other function, table, or right. |
| Credential | Own secret, only in a file of the own system user of the program, never in the configuration of the server or of Liquibase; changed separately from the other accounts. |
| Errors | Every failure is repeated in the next run and counted in the telemetry. A failed creation of the next part inside the set time before the month end starts the safe level S (FR-AUD-004/11); a missing present part is Z. The functions never change a record. |
| Tests in M1 | AT-180 (rights), AT-107 (list of accounts and rights), AT-176 (failure), AT-177 (lifecycle) |

**Setup of the accounts.**
```

**CH-494** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72. Reason: Refer to the privilege model

Old:

```text
| Creation | The partition account creates parts in advance:
```

New:

```text
| Creation | The partition account creates parts in advance through function 1 of §3.1:
```

**CH-495** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72, D-75. Reason: Failed creation gives a safe S

Old:

```text
| Missing part or failed creation | Counts as used-up storage (FR-AUD-004/11): the storage state begins at once,
```

New:

```text
| Missing part or failed creation | A failed creation of the next part inside the set time before the month end starts level S at once (records still possible); before that time, a warning. A missing present part counts as used-up storage (level Z, FR-AUD-004/11, /12): the storage state begins at once,
```

**CH-496** — `architecture/OBSERVABILITY_AND_OPERATIONS.md`. Source: D-72, D-75. Reason: S and Z for operation

Old:

```text
| Fewer than two future months of the audit tables exist, or a part could not be created (D-72) | Start the partition run by command and find the cause; until the part exists, the storage state holds (FR-AUD-004/11) |
```

New:

```text
| Fewer than two future months of the audit tables exist, or a part could not be created (D-72) | Start the partition run by command and find the cause. Inside the set time before the month end, level S holds (sign-in 503, sign-out still works); a missing present part is level Z (FR-AUD-004/11, /12) |
```

**CH-497** — `architecture/OBSERVABILITY_AND_OPERATIONS.md`. Source: D-70 (F-1). Reason: Telemetry failure never stops security actions

Old:

```text
| Summaries of windows missing (D-74) |
```

New:

```text
| Telemetry store full or not writable (D-70) | Security actions continue; find the cause; counts are kept in memory until the store works |
| Summaries of windows missing (D-74) |
```

**CH-498** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-75, D-77. Reason: Status of M1 content

Old:

```text
nothing depends on D-75 (`REVISE`) before it is decided.
```

New:

```text
the second answer adds D-75 (F1 levels N, S, Z) and D-77 (K-21), both `APPROVED WITH CONDITIONS`.
```

**CH-499** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-72 (F-3). Reason: Partition account and its tests in part 3

Old:

```text
| 3 | Setup of the partition account with its rights (`DATABASE_ARCHITECTURE.md` §3) | D-72 | AT-107 (part) |
```

New:

```text
| 3 | Setup of the partition owner (no sign-in) and the partition account with least rights, own system user and own credential, separate from the application and Liquibase accounts (`DATABASE_ARCHITECTURE.md` §3.1); the two partition functions | D-72 | AT-107 (part), AT-180 |
```

**CH-500** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-70 (F-1), D-76. Reason: Conditions of F-1

Old:

```text
| 6 | Telemetry: hourly records in an own store with a fixed maximum size and 90 days; counting of 503 answers in memory, one record per hour and kind; missing summaries; measurement of sizes with warnings | D-60/6, D-65, D-70, D-76 | AT-145, AT-179 |
```

New:

```text
| 6 | Telemetry: hourly records in an own store with an own bounded quota and 90 days, apart from the audit log, never in the reserve, without secrets; a full telemetry store never stops a security action; counting of 503 answers in memory, one record per hour and kind (F-7); missing summaries; failures of the partition run; measurement of sizes with warnings | D-60/6, D-65, D-70, D-76 | AT-145, AT-179, AT-183 |
```

**CH-501** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-73 (F-4), D-72, D-75. Reason: Conditions of F-4 and D-72

Old:

```text
marks and summaries of 15-minute UTC windows; important events stored with the change in one transaction | D-60/1 to /3, /7, /8, D-72, D-73, D-74, K-12, K-17 | AT-141, AT-142, AT-143, AT-152 (existing events), AT-153, AT-156, AT-163, AT-169 (existing events), AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 (without restore) |
```

New:

```text
share of existing accounts **inside** the limit of each organization's own log, bounded, never from another organization, never taken by normal records (F-4); marks and summaries of 15-minute UTC windows; important events stored with the change in one transaction; lifecycle of parts with a safe S after a failed creation | D-60/1 to /3, /7, /8, D-72, D-73, D-74, D-75, K-12, K-17 | AT-141, AT-142, AT-143, AT-152 (existing events), AT-153, AT-156, AT-163, AT-169 (existing events), AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177 (without restore) |
```

**CH-502** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-75 (F-6), D-77 (K-21), D-76. Reason: F-6, K-21, F-7 in part 8

Old:

```text
| 8 | Storage state of D-66 in its F1 form: 503 for every sign-in before any check, also with a missing part; the same 503 while the table for counting is full; no record of an unknown account (K-12); sign-out with storing before success | D-60/5 (F1), D-66, D-72, D-76, K-12, K-16 | AT-144 (F1), AT-145, AT-149 (measurement), AT-150, AT-151, AT-155, AT-157 (F1), AT-178 |
```

New:

```text
| 8 | F1 with levels N, S, Z (FR-AUD-004/12): sign-in 503 in S and Z, never a session or token; sign-out and ending sessions in S with storing before success, 503 in Z; the same 503 while the table for counting is full (F-7); password step answers only after its records are stored, the same 503 for correct and wrong passwords (K-21); no record of an unknown account (K-12) | D-60/5 (F1), D-66, D-72, D-75, D-76, D-77, K-12, K-16 | AT-144 (F1), AT-145, AT-149 (measurement), AT-150, AT-151, AT-155, AT-157 (F1), AT-178, AT-181, AT-182 |
```

**CH-503** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-70, D-75, D-73. Reason: Storage exhaustion and measurement

Old:

```text
| 9 | Local tests of storage exhaustion with a small test disk or test limits; measurement of record size, growth, and the sizes of K-4, K-17, D-68; report with proposed values. **Measured values are proposals, not decisions.** | D-60/K-4, D-68, D-73 | AT-144 (F1), AT-161, AT-176 |
```

New:

```text
| 9 | Local tests of storage exhaustion with a small test disk or test limits, for audit storage, parts, table for counting, and telemetry; measurement of record size, growth, the sizes of K-4, K-17, D-68, the telemetry quota, and start and end marks of F1; report with proposed values. **Measured values are proposals, not decisions.** | D-60/K-4, D-68, D-70, D-73, D-75 | AT-144 (F1), AT-161, AT-176, AT-182, AT-183 |
```

**CH-504** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-75, D-77, K-22, K-23. Reason: No longer waiting

Old:

```text
**Waiting for D-75 (`REVISE`):** the behavior of sign-out in the storage state before storage is used up (F1). Until the decision, M1 tests only what F1 can really do (AT-144, AT-157, M1 parts).
```

New:

```text
**D-75 (F1) and D-77 (K-21):** answered with conditions; entered as FR-AUD-004/12 and FR-IAM-001/8. Open findings for part 8: K-22 and K-23.
```

**CH-505** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-72, D-75, D-77, D-70. Reason: Scope effect

Old:

```text
one more database account in part 3, 25 more tests (M1 parts) in the local command.
```

New:

```text
one more database account and one role without sign-in in part 3, 29 more tests (M1 parts) in the local command.
```

**CH-506** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-75, D-77. Reason: Condition 1

Old:

```text
and D-75 (F1 in M1, `REVISE`) and K-21 (SRS §11.3). K-7, K-8, K-10 (behavior), and K-11 are answered with conditions by D-74, D-76, and D-70 (§1.1).
```

New:

```text
and K-22, K-23 (SRS §11.3). K-7, K-8, K-10 (behavior), K-11, F1 in M1, and K-21 are answered with conditions by D-74, D-76, D-70, D-75, and D-77 (§1.1).
```

**CH-507** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-75. Reason: F1 state

Old:

```text
its exact behavior in M1 is D-75 (`REVISE`, before part 8) |
```

New:

```text
its behavior in M1 is FR-AUD-004/12 (D-75, with conditions) |
```

**CH-508** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-75, D-77. Reason: Answers

Old:

```text
| F1 exact (H-8) | D-75: `REVISE`; version 2 proposed | Not entered; AT-144 and AT-157 test only what F1 can do |
```

New:

```text
| F1 exact (H-8) | D-75: first `REVISE`; version 2 answered with conditions (levels N, S, Z) | FR-AUD-004/12; AT-144, AT-157, AT-176, AT-182 |
| K-21 | D-77: same 503 for correct and wrong passwords | FR-IAM-001/8; AT-181. Open: K-22, K-23 |
```

**CH-509** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-75. Reason: F1 exact

Old:

```text
F1: sign-in and changes stop when no record can be stored. Exact behavior: D-75 (`REVISE`) |
```

New:

```text
F1 with levels N, S, Z (FR-AUD-004/12, D-75) |
```

**CH-510** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: D-75, D-77. Reason: Risk list

Old:

```text
| K-6, K-9, K-18 to K-21, D-67, D-68, D-75 | Need an answer or a measurement. K-7, K-8, K-10 (behavior), K-11: answered with conditions (D-70, D-74, D-76) |
```

New:

```text
| K-6, K-9, K-18 to K-20, K-22, K-23, D-67, D-68 | Need an answer or a measurement. K-7, K-8, K-10 (behavior), K-11, K-21, F1: answered with conditions (D-70, D-74 to D-77) |
```

**CH-511** — `requirements/SRS.md`. Source: D-77; consistency check. Reason: AT-181 covers FR-AUD-004/4 and NFR-SEC-005, but the lists did not name it

Old:

```text
AT-176, AT-177, AT-180, AT-182, AT-183 |
```

New:

```text
AT-176, AT-177, AT-180, AT-181, AT-182, AT-183 |
```

**CH-512** — `requirements/SRS.md`. Source: D-77; consistency check. Reason: AT-181 covers FR-AUD-004/4 and NFR-SEC-005, but the lists did not name it

Old:

```text
| AT-083, AT-149, AT-171, AT-178 |
```

New:

```text
| AT-083, AT-149, AT-171, AT-178, AT-181 |
```

**CH-513** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: D-77; consistency check. Reason: AT-181 covers FR-AUD-004/4 and NFR-SEC-005, but the lists did not name it

Old:

```text
AT-176, AT-177, AT-180, AT-182, AT-183 |
```

New:

```text
AT-176, AT-177, AT-180, AT-181, AT-182, AT-183 |
```

**CH-514** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: D-77; consistency check. Reason: AT-181 covers FR-AUD-004/4 and NFR-SEC-005, but the lists did not name it

Old:

```text
AT-176, AT-177, AT-180, AT-182, AT-183 |
```

New:

```text
AT-176, AT-177, AT-180, AT-181, AT-182, AT-183 |
```

## 10. Part 8: analysis of K-22 and K-23, partition deadline, PostgreSQL facts

Added on 2026-12-24. 20 changes, CH-515 to CH-534. Report: `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md`. K-22, K-23, K-24 stay `OPEN`; nothing is approved or final.

**CH-515** — `requirements/SRS.md`. Source: D-72, D-75; Product Owner rule of this step. Reason: Partition failure → S with a measurable deadline and a checked return

Old:

```text
**A failed creation** of the part of the next month, when the end of the month is nearer than a set time (value `OPEN`), starts the storage state at once (in F1: level S), while records can still be stored. Before that time, it gives a warning. **If the part for the present time is missing**, no record can be stored (in F1: level Z): every event of criterion 4 is refused with 503 and not performed, and a warning is given. No record is put into another part.
```

New:

```text
**Safety deadline of the next part** (D-72; value proposed in `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §4): the part of the next month must be *ready* by 7 days before the start of the next month, 00:00 UTC. Ready means: it exists with the exact bounds of the month, its indexes, forced row rules, owner, and only the rights of the list, and a test write inside it succeeded. The server checks this at its start and at least every 5 minutes, also while the present part works. A failed creation gives an alert at once and starts the recovery steps (`OBSERVABILITY_AND_OPERATIONS.md` §3.2); 14 days before the start of the next month it becomes an urgent alert. If the next part is not ready at the deadline, the storage state begins (S). **If the present part cannot accept a record**, the storage state begins at once; while no record can be stored, the level is Z of criterion 12 (`OPEN`: K-24). Every event of criterion 4 that cannot be stored is refused with 503 and not performed. No record is put into another part. **Return to N** only when the present and the next part are ready (checked again after the last failure, never from a stored result), storage is above the end mark, and the platform record "storage state ends" is stored in the present part.
```

**CH-516** — `requirements/SRS.md`. Source: K-22. Reason: Analysis exists; K-22 stays OPEN

Old:

```text
Possible ways (not chosen): every failure in the password step also writes to the audit storage; or the check runs before every password step. | Before M1 part 8 |
```

New:

```text
Possible ways (not chosen): every failure in the password step also writes to the audit storage; or the check runs before every password step. **Variants analyzed; variant 3 recommended, not approved:** `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §2. | Before M1 part 8 |
```

**CH-517** — `requirements/SRS.md`. Source: K-23, K-24. Reason: Classification; wording difference between S and Z recorded as open

Old:

```text
If version 2 is not made final, D-77 has no base. | Before D-52 version 2 is made final |
```

New:

```text
If version 2 is not made final, D-77 has no base. **Classification of the four causes of 503 and proposals:** `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §3. | Before D-52 version 2 is made final |
| K-24 | FR-AUD-004/11, /12 | The rule of D-72 says "the present part cannot accept a record → S at once." FR-AUD-004/12 calls this state Z, because no record can be stored, and then refuses sign-out (K-16). Entered: the storage state begins at once, and its level is Z while nothing can be stored. To be confirmed. | Before M1 part 7 |
```

**CH-518** — `requirements/ACCEPTANCE_TESTS.md`. Source: K-22, K-23, K-24, D-72. Reason: Planned tests; their requirement text (K-22) is not approved

Old:

```text
| D-69 | Before the pilot |

AT-128, AT-129
```

New:

```text
| D-69 | Before the pilot |
| AT-184 | FR-IAM-001/7, FR-IAM-001/8 | Make the audit storage fail before any request: take the write right of the present part away, fill the counted quota, remove the part. Sign in with correct, wrong, and unknown data. | All get the same 503 **before** the password calculation (the measurement shows no calculation); no session; the telemetry names the cause. | K-22 | Before M1 part 8 |
| AT-185 | FR-IAM-001/8 | Make storing fail after the storage check and after the attempt row, before the closing transaction; for a correct password, wrong passwords below and above the limits, an unknown account, and an unknown organization. | The same 503 for all; no session, cookie, or token; the attempt row counts as a failure; the next requests get 503 before any check. | K-22 (variant 3) | Before M1 part 8 |
| AT-186 | FR-IAM-001/6, FR-IAM-001/8 | For each of the four causes of 503 (overload, reserve or start mark, audit storage, table for counting) and each of correct, wrong, unknown: compare status, body without `requestId`, all headers, `Set-Cookie`, closing of the connection, and response time. | Equal byte for byte apart from `requestId`; no `Set-Cookie`; no `Retry-After`; times within the value fixed before the run. | K-22, K-23 | Before M1 part 8 |
| AT-187 | FR-IAM-001/8, FR-AUD-004/9 | Stop server or database before the attempt row, after it, during the password calculation, before and after the closing transaction, and before the answer. | No session works without its audit record; an attempt row without closing counts as a failure; a stored success without an answer leaves a session the browser never received, which ends by time; the state can be read; a repetition has no second effect. | K-22 | Before M1 part 8 |
| AT-188 | FR-IAM-001/7, FR-IAM-001/8, NFR-SEC-005 | Make writing to the table for counting fail while it is not full: right taken away, lock timeout, full disk of the table. | Every sign-in gets the same 503 before the password calculation; no guess is checked without being counted; limits unchanged after the return. | K-22, D-76 | Before M1 part 8 |
| AT-189 | FR-AUD-004/5, FR-AUD-004/6, FR-AUD-004/12 | M1: reach the start mark of F1. Pilot: use up the reserve of F3. Sign in with correct, wrong, and unknown data; sign out. | The same 503 for all sign-ins; sign-out in S stored before success; in Z 503. | K-23 | M1 (F1); pilot (F3) |
| AT-190 | FR-AUD-004/11 | Controlled clock; the next part is missing. Move the clock to 14 days, 7 days and 1 second before the start of the next month, then to the deadline, then over the month boundary. | Alert, urgent alert; at the deadline the storage state (S) begins although the present part works; nothing before the deadline stops sign-in. | K-24, D-72 | Before M1 part 7 |
| AT-191 | FR-AUD-004/11 | Make the creation fail: no right, lock timeout, full disk, wrong bounds, a part without indexes or row rules, a part with a wrong owner or extra rights. | Each failure is an alert in telemetry and operations view; the run is repeated; a part that is wrong in any point is not ready; no record is lost. | D-72 | Before M1 part 7 |
| AT-192 | FR-AUD-004/6, FR-AUD-004/11, FR-AUD-004/12 | From S and Z: create the part, free storage slowly; make the test write and the record "storage state ends" fail once. | Return to N only when both parts are ready, storage is above the end mark, and the end record is stored; no change back and forth; a failed end record keeps the state. | D-72, D-75 | Before M1 part 8 |
| AT-193 | FR-AUD-004/11 | On PostgreSQL 18.7, run every NOT VERIFIED point of `DATABASE_ARCHITECTURE.md` §3.2 as an experiment. | Each point has a recorded result; the design is changed where a point fails. | D-72 | M1 part 3 |

AT-128, AT-129
```

**CH-519** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-72. Reason: Deadline is now defined

Old:

```text
(a) Make creation of the next part fail before and inside the set time before the month end;
```

New:

```text
(a) Make creation of the next part fail before and at the safety deadline (FR-AUD-004/11);
```

**CH-520** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-72. Reason: Deadline is now defined

Old:

```text
(a) Before the set time: only a warning. Inside it: level S at once;
```

New:

```text
(a) Before the deadline: only an alert. At the deadline: level S;
```

**CH-521** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: K-22, D-72. Reason: AT-184 to AT-193 are planned

Old:

```text
The 20 planned tests
```

New:

```text
The 30 planned tests
```

**CH-522** — `architecture/ARCHITECTURE_REQUIREMENTS_MAPPING.md`. Source: K-22, D-72. Reason: AT-184 to AT-193 are planned

Old:

```text
The 20 planned tests
```

New:

```text
The 30 planned tests
```

**CH-523** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: K-22. Reason: Proposal named in ADR-014

Old:

```text
Remaining gap K-22; base K-23 (D-52 version 2). `APPROVED WITH CONDITIONS`, not final. |
```

New:

```text
Remaining gap K-22; base K-23 (D-52 version 2). `APPROVED WITH CONDITIONS`, not final. **Proposal for K-22 (variant 3, not approved):** a committed attempt row in the table for counting before the password check, and one closing transaction that writes into the audit storage for every result, also above the limits (a counted row per log and window); resolution report §2. |
```

**CH-524** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: K-22. Reason: Analysis exists

Old:

```text
| Not solved; ways in `SRS.md` §11.3 | Before M1 part 8 | `OPEN` |
```

New:

```text
| Not solved. Variants and recommendation (variant 3, **not approved**): `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §2 | Before M1 part 8 | `OPEN` |
```

**CH-525** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: K-23, K-24. Reason: Classification; new open point

Old:

```text
| Decide together with D-52 version 2 | Before D-52 version 2 is final | `OPEN` |
```

New:

```text
| Decide together with D-52 version 2. Classification and proposals: `docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md` §3 | Before D-52 version 2 is final | `OPEN` |
| K-24 | "Present part cannot accept a record → S" (D-72) and Z of FR-AUD-004/12 name the same state differently | Entered: storage state at once, level Z while nothing can be stored | Before M1 part 7 | `OPEN` |
```

**CH-526** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72. Reason: Facts from the documentation instead of an assumption

Old:

```text
Basis: PostgreSQL allows creating, attaching, detaching, and removing a part only for the owner of the tables (to be confirmed with PostgreSQL 18.7 in M1 part 3).
```

New:

```text
Basis: the PostgreSQL 18 documentation says that only the owner, the owner of the schema, or a superuser can drop a table, and that `ALTER TABLE` needs the owner; the rule that attaching needs the owner of the parent and of the new part is read from a summary of the page and is **NOT VERIFIED** (§3.2).
```

**CH-527** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72. Reason: Lock levels from the documentation

Old:

```text
| Function 1 | Creates the missing parts from the present month up to the number of months set (at most 3 ahead). Names and ranges are calculated inside the function from the date; no name comes from the input. Fixed search path; every name with its schema. |
```

New:

```text
| Function 1 | Creates the missing parts from the present month up to the number of months set (at most 3 ahead). Names and ranges are calculated inside the function from the date; no name comes from the input. Fixed search path; every name with its schema. **Method:** create the new table, add a `CHECK` constraint equal to the bounds, enable and force row rules, then `ATTACH PARTITION`. The documentation says that `ATTACH PARTITION` needs only `SHARE UPDATE EXCLUSIVE` on the parent, while `CREATE TABLE ... PARTITION OF` needs `ACCESS EXCLUSIVE`, which would stop audit writes. Short lock waiting time; on timeout, retry. |
```

**CH-528** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72. Reason: Lock of removal

Old:

```text
Otherwise it refuses and changes nothing. |
```

New:

```text
Otherwise it refuses and changes nothing. **Lock:** dropping a part needs `ACCESS EXCLUSIVE` on the parent (documentation). `DETACH ... CONCURRENTLY` cannot run in a transaction block, so not in a function (read from a summary, NOT VERIFIED). Therefore function 2 runs with a short lock waiting time at a quiet hour; a waiting audit write that times out is a storage failure and gives the same 503 (K-22). |
```

**CH-529** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72. Reason: Privilege model made exact; facts separated from NOT VERIFIED points

Old:

```text
| Errors | Every failure is repeated in the next run and counted in the telemetry. A failed creation of the next part inside the set time before the month end starts the safe level S (FR-AUD-004/11); a missing present part is Z. The functions never change a record. |
```

New:

```text
| Errors | Every failure is an alert at once, is repeated in the next run (at least hourly after a failure), and is counted in the telemetry. If the next part is not ready at the safety deadline, the safe level S begins (FR-AUD-004/11); if the present part cannot accept a record, the storage state begins at once, at level Z while nothing can be stored (K-24). The functions never change a record. |
| Rights by default | Remove `EXECUTE` of both functions from `PUBLIC` (the documentation says that new functions are executable by `PUBLIC`), then give it only to the partition account. The schema of the functions and of the audit tables gets no `CREATE` for anybody else; its owner is the partition owner, because the owner of a schema can drop its tables. |
| Search path | Fixed in each function: `pg_catalog`, the own schema, `pg_temp` last, as the documentation recommends for `SECURITY DEFINER`. |
| Migration | Member of the partition owner with `INHERIT FALSE` and `SET TRUE` (options documented for `GRANT`): it does not use the rights automatically, but can switch to the role for a migration. The same power exists today, because migration owns the tables; an owner can also switch off forced row rules. The audit chain detects changes of records. |
| Never | The partition account is never a member of the partition owner: as owner it could change every audit record. |

### 3.2 PostgreSQL 18 facts and NOT VERIFIED points

Read on 2026-12-24 from the official documentation for version 18 (`postgresql.org/docs/18`: `sql-createtable`, `sql-altertable`, `sql-createfunction`, `ddl-partitioning`, `ddl-rowsecurity`, `ddl-schemas`, `sql-grant`, `sql-droptable`, `ddl-priv`). Version 18.7 itself was not checked; nothing was tried.

| Point | State |
|---|---|
| A table created with `CREATE TABLE` is owned by the user issuing the command | Documented |
| `CREATE TABLE ... PARTITION OF` takes `ACCESS EXCLUSIVE` on the parent | Documented |
| `ATTACH PARTITION` needs only `SHARE UPDATE EXCLUSIVE` on the parent and `ACCESS EXCLUSIVE` on the new part; a matching `CHECK` constraint avoids the scan | Documented |
| `DETACH PARTITION` without `CONCURRENTLY` and `DROP TABLE` of a part take `ACCESS EXCLUSIVE` on the parent | Documented |
| Only owner, schema owner, or superuser can drop a table | Documented |
| Without a default part, a row that fits no part gives an error | Documented |
| New functions are executable by `PUBLIC`; it must be revoked | Documented |
| `SECURITY DEFINER`: search path without schemas writable by others, `pg_temp` last | Documented |
| `GRANT role ... WITH INHERIT FALSE, SET TRUE` | Documented |
| Owners bypass row rules unless they are forced; superusers and `BYPASSRLS` always bypass | Documented |
| New databases since version 15 give `PUBLIC` no `CREATE` on schema `public` | Documented in other words ("in PostgreSQL 15 and later, the default configuration supports this") |
| Attaching needs ownership of the parent and of the new part | **NOT VERIFIED** (read from a summary, not the text) |
| `DETACH ... CONCURRENTLY` not in a transaction block | **NOT VERIFIED** (read from a summary) |
| A part created inside a `SECURITY DEFINER` function is owned by the function owner | **NOT VERIFIED** (the documentation says only "normally the role that executed the creation statement") |
| Whose rights and row rules apply when a part is read directly, not through the parent; whether row rules of the parent are applied to a part | **NOT VERIFIED** (not stated). Design: nobody except the owner has a right on a part, and every part has its own forced row rules |
| Whether a test write inside a function, undone with an exception block, proves that a part can accept records (it does not prove free disk space) | **NOT VERIFIED** |
| Behavior of Liquibase with `SET ROLE` to the partition owner | **NOT VERIFIED** |

All NOT VERIFIED points are experiments for M1 part 3 (planned test AT-193).
```

**CH-530** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72. Reason: Deadline

Old:

```text
| Missing part or failed creation | A failed creation of the next part inside the set time before the month end starts level S at once (records still possible); before that time, a warning.
```

New:

```text
| Missing part or failed creation | A failed creation gives an alert at once; if the next part is not ready at the safety deadline (7 days before the start of the next month, FR-AUD-004/11), level S begins (records still possible).
```

**CH-531** — `architecture/OBSERVABILITY_AND_OPERATIONS.md`. Source: D-72. Reason: Steps moved to §3.2

Old:

```text
Start the partition run by command and find the cause. Inside the set time before the month end, level S holds (sign-in 503, sign-out still works); a missing present part is level Z (FR-AUD-004/11, /12) |
```

New:

```text
Follow §3.2 |
```

**CH-532** — `architecture/OBSERVABILITY_AND_OPERATIONS.md`. Source: D-72. Reason: Alert and recovery steps

Old:

```text

The external check sends the first message
```

New:

```text

### 3.2 Recovery when a part of the audit tables is missing or not ready (D-72)

`APPROVED WITH CONDITIONS` rule, proposed steps; **not tried**.

1. Alert at once on every failed run; urgent alert 14 days before the start of the next month if the next part is not ready; storage state (S) at the safety deadline, 7 days before the start of the next month (FR-AUD-004/11).
2. Read the cause in the telemetry: right, lock timeout, disk, wrong bounds, missing index or row rule, wrong owner or right.
3. Correct the cause; never give the partition account more rights and never create a part by hand as another account.
4. Start the partition run by command. The part counts as ready only after the full check of FR-AUD-004/11, including the test write.
5. Return to N happens by itself only when both parts are ready, storage is above the end mark, and the record "storage state ends" is stored. If the present part cannot accept a record, sign-in and sign-out get 503 until then (level Z).

The external check sends the first message
```

**CH-533** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: K-22, K-24. Reason: Possible effect on scope shown, not entered

Old:

```text
Open findings for part 8: K-22 and K-23.
```

New:

```text
Open findings for part 8: K-22 and K-23; for part 7: K-24. **If variant 3 for K-22 is approved** (`docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md`), part 8 gets two transactions per sign-in and part 7 a counted row per log and window in the audit storage, and the planned tests AT-184 to AT-193 move into M1. This is not entered before the decision.
```

**CH-534** — `implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md`. Source: K-22, K-23, K-24. Reason: Pointer

Old:

```text
| K-21 | D-77: same 503 for correct and wrong passwords | FR-IAM-001/8; AT-181. Open: K-22, K-23 |
```

New:

```text
| K-21 | D-77: same 503 for correct and wrong passwords | FR-IAM-001/8; AT-181. Open: K-22, K-23 |
| K-22, K-23, K-24 | Analysis and proposals, **not approved** (`docs/implementation/PHASE_04_K22_K23_RESOLUTION_REPORT.md`) | Planned tests AT-184 to AT-193 |
```

## 11. Part 9: second answer to D-10, D-78 to D-81, ADR assessment

Added on 2026-12-24. 13 changes, CH-535 to CH-547. Report: `docs/implementation/PHASE_04_PRODUCT_OWNER_DECISIONS_UPDATE.md`. No decision record changed its status; nothing is final.

**CH-535** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-10, D-78 to D-81. Reason: Count of the status row

Old:

```text
**None of them is final.** The others are not decided. |
```

New:

```text
**None of them is final.** D-10 (second answer) and D-78 to D-81 (answers to Q-1 to Q-4): §1.6, not final. The others are not decided. |
```

**CH-536** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-10. Reason: Second answer of the Product Owner; first answer kept

Old:

```text
| Phase 04 | **Not permitted (D-10)** |
```

New:

```text
| Phase 04 | **M1 parts 1 to 5 permitted with conditions (D-10, second answer, §1.6). No code before the ADR approval gate is closed.** First answer: not permitted. |
```

**CH-537** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-10, D-78 to D-81. Reason: New section for the third answer

Old:

```text
## 2. Not decided
```

New:

```text
### 1.6 Third answer: D-10 and the questions Q-1 to Q-4

The Product Owner answered `docs/implementation/PHASE_04_FOUNDATION_IMPLEMENTATION_REPORT.md` §11 and §12 on 2026-12-24. Details: `docs/implementation/PHASE_04_PRODUCT_OWNER_DECISIONS_UPDATE.md`. **None of these decisions is final. No code is written before the ADR approval gate is closed** (`docs/implementation/PHASE_04_ADR_APPROVAL_GATE_REPORT.md`). The first answer to D-10 ("not permitted for now", `OPEN`) stays in §2 and in the changelog.

| ID | Point | Decision with its conditions | Status |
|---|---|---|---|
| D-10 | May Phase 04 start? (second answer) | **Only M1 parts 1 to 5.** Conditions: order and bounds of the parts (D-33) unchanged; no move to parts 6 to 10; nothing that depends on a decision record is built before that record has its final judgment; no security decision without approval is built on an assumption; the frontend is not in M1; decisions about production stay open; no permission to commit or push | `APPROVED WITH CONDITIONS` |
| D-78 | Q-1: frontend foundation in M1 | **Rejected.** No React foundation and no web console in M1; Node.js and frontend dependencies are not installed for M1; the frontend starts only after a separate decision of the Product Owner. D-33 unchanged; nothing of the frontend is added to parts 1 to 5 | `REJECTED` (the request) |
| D-79 | Q-2: local TLS in M1 part 1 | TLS with a local test authority. Conditions: only an isolated development and test environment; the private key of the test authority is never added to the repository; no production certificates; no production TLS configuration; TLS tests must later really run; the TLS rules of console and agent are not mixed. Valid only for M1 | `APPROVED WITH CONDITIONS` |
| D-80 | Q-3: partition account in M1 part 3 | May be built within its bounds: own partition owner role; own partition login account; least rights; `EXECUTE` removed from `PUBLIC`; safe `search_path`; separate from the Liquibase and application accounts; the partition login account is never a member of the owner role; no superuser. NV-1 to NV-6 (`DATABASE_ARCHITECTURE.md` §3.2) stay **NOT VERIFIED** until AT-193 and its tests have really run | `APPROVED WITH CONDITIONS` |
| D-81 | Q-4: local development model | PostgreSQL in Docker Compose; server in a local JVM; no frontend and no agent in M1; no server or frontend service in Docker Compose. Production: D-35 (`OPEN`) | `APPROVED` |

## 2. Not decided
```

**CH-538** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-10. Reason: Row kept as history; second answer added

Old:

```text
| D-10 | May Phase 04 start? | **Not permitted for now.** | After the conditions in the readiness plan §8 | `OPEN` |
```

New:

```text
| D-10 | May Phase 04 start? | **First answer: not permitted for now** (`OPEN`). Second answer (2026-12-24, §1.6): M1 parts 1 to 5 only, with conditions; no code before the ADR approval gate is closed | After the conditions in the readiness plan §8 | Answered with conditions (§1.6) |
```

**CH-539** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-10. Reason: Effect of the second answer; earlier text kept

Old:

```text
- **Nothing** permits code, dependencies, a database schema, or the start of Phase 04.
```

New:

```text
- **Nothing** permits code, dependencies, a database schema, or a migration yet. D-10 (second answer, §1.6) permits M1 parts 1 to 5 only after the ADR approval gate is closed; no decision record is finally approved. Earlier text: "Nothing permits code, dependencies, a database schema, or the start of Phase 04."
```

**CH-540** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-10. Reason: Second answer

Old:

```text
| 7 | Permission to start | **Open:** D-10 was answered with "not permitted for now" |
```

New:

```text
| 7 | Permission to start | **Answered with conditions for M1 parts 1 to 5 only** (D-10, second answer, register §1.6); parts 6 to 10 not permitted; no code before the ADR approval gate is closed. First answer: "not permitted for now" |
```

**CH-541** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-10. Reason: Pointer to the assessment

Old:

```text
| 6 | Final approval of the decision records needed for M1 and the slice | **Open:** Product Owner (D-08 approved only the direction) |
```

New:

```text
| 6 | Final approval of the decision records needed for M1 and the slice | **Open:** Product Owner (D-08 approved only the direction). Assessment of the eight records for parts 1 to 5, recommendations only: `docs/architecture/ADR_M1_APPROVAL_ASSESSMENT.md` |
```

**CH-542** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-79. Reason: Conditions of the local TLS

Old:

```text
| 1 | Server start | One program, one build, module check; TLS with a local test authority |
```

New:

```text
| 1 | Server start | One program, one build, module check; TLS with a local test authority (D-79: isolated environment only, its private key never in the repository, no production certificate or configuration) |
```

**CH-543** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-81. Reason: Local model confirmed

Old:

```text
| Docker Compose | Only for local development (approved) | 5.0.1 | Runs the local database; the server runs directly. The method for operation is open (D-35). |
```

New:

```text
| Docker Compose | Only for local development (approved) | 5.0.1 | Runs only the local database; no server, console, or agent service (D-81). The server runs in a local JVM. The method for operation is open (D-35). |
```

**CH-544** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-78, D-81. Reason: Confirmation

Old:

```text
- React, Go, and their tools are not installed for M1.
```

New:

```text
- React, Go, and their tools are not installed for M1. Confirmed by D-78 (frontend not in M1) and D-81.
```

**CH-545** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-80. Reason: Condition of the partition account in part 3

Old:

```text
| D-72 | AT-107 (part), AT-180 |
```

New:

```text
| D-72, D-80 (NV-1 to NV-6 stay NOT VERIFIED until the planned experiment AT-193) | AT-107 (part), AT-180 |
```

**CH-546** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-80. Reason: Permission within bounds

Old:

```text
`APPROVED WITH CONDITIONS`, not final; a design, **not tested**. Basis:
```

New:

```text
`APPROVED WITH CONDITIONS`, not final; a design, **not tested**. D-80: may be built in M1 part 3 within these bounds; the points of §3.2 stay NOT VERIFIED until AT-193 has run. Basis:
```

**CH-547** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-10. Reason: Pointer; no status changed

Old:

```text
The method for operation in ADR-022 is `OPEN` (D-35).
```

New:

```text
The method for operation in ADR-022 is `OPEN` (D-35). Assessment of ADR-001, 002, 004, 005, 006, 009, 024, and 026 for M1 parts 1 to 5 (recommendations only, **no approval**): `ADR_M1_APPROVAL_ASSESSMENT.md`.
```

## 12. Part 10: decision packages for six records, ADR-005, ADR-024, OQ-1 to OQ-9, backup

Added on 2026-12-24. 3 changes, CH-548 to CH-550. Report: `docs/implementation/PHASE_04_NEXT_GATE_REPORT.md`. Pointers only; no status changed; nothing is final.

**CH-548** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: B-2. Reason: Pointers; no status changed

Old:

```text
(recommendations only, **no approval**): `ADR_M1_APPROVAL_ASSESSMENT.md`.
```

New:

```text
(recommendations only, **no approval**): `ADR_M1_APPROVAL_ASSESSMENT.md`. Revision proposal of ADR-005: `ADR_005_REVISION_PROPOSAL.md`; options for ADR-024: `ADR_024_OPTIONS_ANALYSIS.md`. Both are proposals; the records below are unchanged.
```

**CH-549** — `architecture/ADR_M1_APPROVAL_ASSESSMENT.md`. Source: B-2. Reason: Pointer to the later packages

Old:

```text
## 4. Findings to be corrected (not corrected in this step)
```

New:

```text
## 4. Findings to be corrected (not corrected in this step)

Later work (2026-12-24): decision package `docs/implementation/PHASE_04_ADR_FINALIZATION_DECISION_PACKAGE.md`, revision proposal `ADR_005_REVISION_PROPOSAL.md`, options `ADR_024_OPTIONS_ANALYSIS.md`. This assessment is kept unchanged as the earlier result.
```

**CH-550** — `implementation/PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md`. Source: OQ-1 to OQ-9. Reason: Pointer

Old:

```text
## 3. Open decisions that do not affect parts 1 to 5
```

New:

```text
Analysis of OQ-1 to OQ-9 with variants and recommendations: `PHASE_04_OPEN_QUESTIONS_DECISION_PACKAGE.md` (all still `OPEN`).

## 3. Open decisions that do not affect parts 1 to 5
```

## 13. Part 11: D-82 to D-97, status of the records, alignment of the texts

Added on 2026-12-24. 45 changes, CH-551 to CH-595. Report: `docs/implementation/PHASE_04_PRODUCT_OWNER_DECISIONS_FINALIZATION_REPORT.md`. Nothing is final; no NOT VERIFIED point was verified.

**CH-551** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-82 to D-97. Reason: Count of the status row

Old:

```text
§1.6, not final. The others are not decided. |
```

New:

```text
§1.6, not final. D-82 to D-97 (fourth answer, §1.7): decision records and OQ-1 to OQ-9, not final. The others are not decided. |
```

**CH-552** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-82 to D-97. Reason: New section for the fourth answer

Old:

```text
## 2. Not decided
```

New:

```text
### 1.7 Fourth answer: decision records and open questions OQ-1 to OQ-9

The Product Owner answered `docs/implementation/PHASE_04_NEXT_GATE_REPORT.md` §2 on 2026-12-24. All rows were added on that day; earlier states and full texts: `docs/implementation/PHASE_04_PRODUCT_OWNER_DECISIONS_FINALIZATION_REPORT.md`. **None of these decisions is final. `APPROVED WITH CONDITIONS` never means final.** A decision does not prove a technical behavior: every NOT VERIFIED point stays NOT VERIFIED until its trial has run. OQ-5 has no own ID (answered by D-72); OQ-8 has no own ID (answered by D-89).

| ID | Title | Context | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-82 | ADR-001 modular monolith | B-2 | Approved with conditions | The permitted links between modules are written in M1 part 1, before the module check; no link is permitted by default | M1 part 1 onward | ADR-001; NFR-MAINT-003; AT-086 | `APPROVED WITH CONDITIONS` |
| D-83 | ADR-002 server technology | B-2 | Approved with conditions | Covers only the server choice; the agent technology is judged again before M3; Java version and distribution are checked again at the start of M1 and the distribution is named in the documents; no version is changed without a check | M1 | ADR-002; D-03, D-04, D-32; NFR-SEC-008 | `APPROVED WITH CONDITIONS` |
| D-84 | ADR-004 PostgreSQL 18 | B-2; finding A-4 | Approved with conditions | A-4 corrected: "18.1" is the installed `psql` client, not the server in the container; client and server versions are not mixed | M1 parts 3 to 5 | ADR-004; D-32, D-81; AT-099, AT-107 | `APPROVED WITH CONDITIONS` |
| D-85 | ADR-006 written SQL, Liquibase | B-2 | Approved with conditions | OQ-6 and OQ-7 are decided first (D-94, D-95); NV-6 is tried before part 7 starts; until its result exists the behavior stays NOT VERIFIED | M1 parts 3, 4, 7 | ADR-006; OQ-6, OQ-7; AT-107, AT-193 | `APPROVED WITH CONDITIONS` |
| D-86 | ADR-009 TLS | B-2 | Approved with conditions | In M1 only console TLS and local test TLS. Agent TLS: M3. Production TLS: separate decision (D-35). M1 scope not extended | M1 parts 1, 5 | ADR-009; D-79, D-90, D-91; NFR-SEC-001; AT-080 | `APPROVED WITH CONDITIONS` |
| D-87 | ADR-026 repository | B-2 | Approved with conditions | One repository; local build and test commands; CI from M2 (D-45); no CI workflow in M1 | M1 | ADR-026; D-45; NFR-MAINT-001; AT-086 | `APPROVED WITH CONDITIONS` |
| D-88 | ADR-005 revision | Finding `REVISE`; `docs/architecture/ADR_005_REVISION_PROPOSAL.md` | Revision proposal accepted: ADR-005 (core ownership and privilege model) and ADR-005A (additional privilege rules) | No rule of ADR-005A becomes final by this; each rule is marked approved by an existing decision, proposed, NOT VERIFIED, or deferred (`docs/architecture/ADR_005A_PRIVILEGE_EXTENSIONS.md`); D-64 and D-72 keep their real states; ownership in `DATABASE_ARCHITECTURE.md` is aligned in the text only; rules that need a PostgreSQL trial are not written as approved | M1 part 3 onward | ADR-005, ADR-005A; D-64, D-72, D-80; OQ-5; AT-107, AT-121, AT-180, AT-193 | `APPROVED WITH CONDITIONS` (the revision) |
| D-89 | ADR-024 OpenAPI | `docs/architecture/ADR_024_OPTIONS_ANALYSIS.md` | Option A: deferred | Judged again before part 8; parts 1 to 5 have only `/health`, checked by AT-099; no OpenAPI file for M1 parts 1 to 5. Also answers OQ-8 | M1 parts 1 to 5 | ADR-024; OQ-8; NFR-OBS-002; AT-099 | `APPROVED` (decision to defer); ADR-024 `DEFERRED` |
| D-90 | OQ-1 test authority | D-79 | Variant B | New test authority for each relevant run; material outside the repository; never in a system or browser trust store; never a production authority; private key never in the repository | M1 part 1 | ADR-009; D-79; NFR-SEC-001, NFR-SEC-003; AT-080 | `APPROVED WITH CONDITIONS` |
| D-91 | OQ-2 plain HTTP | NFR-SEC-001 | Variant A | No plain HTTP port in M1, no redirect port; HTTPS is the only transport, also for `/health`; no fallback to HTTP when TLS fails | M1 | ADR-009; NFR-SEC-001, NFR-OBS-002; AT-080, AT-099 | `APPROVED` |
| D-92 | OQ-3 partition functions | D-72, D-80; D-10 | Variant D | Part 3: roles, the minimal structure of the audit schema, rights, AT-193 trials in a separate test database. No partition function in part 3; the two functions are built with the audit tables in part 7. The bounds of parts 3 and 7 are not redrawn otherwise. AT-193 has not run; every untested behavior stays NOT VERIFIED | M1 parts 3, 7 | ADR-005, ADR-005A; D-72, D-80; FR-AUD-004/11; AT-180, AT-193 | `APPROVED WITH CONDITIONS` |
| D-93 | OQ-4 local database secrets | D-81 | Variant B | One random secret file per account outside the repository; no default password; never in logs or git history; least file rights; administrator, Liquibase, application, and partition credentials separate; backup of the files handled separately. **L-1, L-2, L-3 NOT VERIFIED** | Local development only | ADR-005; D-81; NFR-SEC-003 | `APPROVED WITH CONDITIONS` |
| D-94 | OQ-6 Liquibase step | ADR-006 | Variant B | Own small program in the same build, own entry point; the server never migrates at start; own database account; the application account has no migration right; the result is checked; the server does not start before the migration has ended | M1 part 4 | ADR-006; D-85; AT-107 | `APPROVED WITH CONDITIONS` |
| D-95 | OQ-7 change files | ADR-006 | Variant A | The real change files of parts 3 and 4 are the main artefact; responsibility, part, order, recovery, ownership and rights, and tests are written for each (`DATABASE_ARCHITECTURE.md` §6) | M1 parts 3, 4 | ADR-006; D-85; AT-107 | `APPROVED WITH CONDITIONS` |
| D-96 | OQ-9 health route | SRS §6.4 | Variant A | One route `/health`, as in the SRS; no `/readiness`, no `/live`; meaning as in SRS and AT-099; served over TLS | M1 part 5 | NFR-OBS-002; AT-099 | `APPROVED` |
| D-97 | A-26 backup of the documents | `docs/implementation/PHASE_04_DOCUMENT_BACKUP_OPTIONS.md` | Encrypted archive now; local commit later; push only after the privacy of the repository is checked | Commit and push each need a separate permission; a commit is not an independent backup. No archive, commit, or push was made | Documents | ADR-026; D-45 | `APPROVED` (direction) |

## 2. Not decided
```

**CH-553** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-82 to D-89. Reason: Effect of the fourth answer; earlier sentence in CH-539

Old:

```text
D-10 (second answer, §1.6) permits M1 parts 1 to 5 only after the ADR approval gate is closed; no decision record is finally approved.
```

New:

```text
D-10 (second answer, §1.6) permits M1 parts 1 to 5 only after the ADR approval gate is closed. Six records are `APPROVED WITH CONDITIONS` (D-82 to D-87) and none is final; whether D-88 is the final judgment of the ADR-005 core is open (`docs/implementation/PHASE_04_IMPLEMENTATION_AUTHORIZATION_REPORT.md`). Building needs a separate authorization.
```

**CH-554** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Header

Old:

```text
**No text below is finally approved:**
```

New:

```text
**No text below is finally approved:** ADR-001, 002, 004, 006, 009, and 026 are `APPROVED WITH CONDITIONS` (D-82 to D-87), which is not final; ADR-005 has an accepted revision (D-88) with the additions in ADR-005A; ADR-024 is `DEFERRED` (D-89). Otherwise:
```

**CH-555** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Overview

Old:

```text
| ADR-001 | Modular monolith | `PROPOSED` |
```

New:

```text
| ADR-001 | Modular monolith | `APPROVED WITH CONDITIONS` (D-82), not final |
```

**CH-556** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Overview

Old:

```text
| ADR-002 | Java 21 with Spring Boot for the server, Go for the agent | `PROPOSED` |
```

New:

```text
| ADR-002 | Java 21 with Spring Boot for the server, Go for the agent | `APPROVED WITH CONDITIONS` (D-83) for the server, not final |
```

**CH-557** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Overview

Old:

```text
| ADR-004 | PostgreSQL 18 as the only database | `PROPOSED` |
```

New:

```text
| ADR-004 | PostgreSQL 18 as the only database | `APPROVED WITH CONDITIONS` (D-84), not final |
```

**CH-558** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Overview

Old:

```text
| ADR-005 | Shared tables with program checks and row-level security | `PROPOSED` |
```

New:

```text
| ADR-005 | Shared tables with program checks and row-level security | `PROPOSED`; revision accepted (D-88); additions in ADR-005A |
```

**CH-559** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Overview

Old:

```text
| ADR-006 | Written SQL through Spring, Liquibase as a separate forward-only step | `PROPOSED` |
```

New:

```text
| ADR-006 | Written SQL through Spring, Liquibase as a separate forward-only step | `APPROVED WITH CONDITIONS` (D-85), not final |
```

**CH-560** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Overview

Old:

```text
| ADR-009 | Separate names for console and agent, TLS ends in the server | `PROPOSED` |
```

New:

```text
| ADR-009 | Separate names for console and agent, TLS ends in the server | `APPROVED WITH CONDITIONS` (D-86) for console and local test TLS, not final |
```

**CH-561** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Overview

Old:

```text
| ADR-024 | API described in one OpenAPI file, version in the path | `PROPOSED` |
```

New:

```text
| ADR-024 | API described in one OpenAPI file, version in the path | `DEFERRED` (D-89): judged again before M1 part 8 |
```

**CH-562** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Overview

Old:

```text
| ADR-026 | One repository with CI on GitHub | `PROPOSED` |
```

New:

```text
| ADR-026 | One repository with CI on GitHub | `APPROVED WITH CONDITIONS` (D-87), not final |
```

**CH-563** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Status of the record

Old:

```text
## ADR-001: Modular monolith

| Field | Content |
|---|---|
| Status | `PROPOSED` |
```

New:

```text
## ADR-001: Modular monolith

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-82, 2026-12-24), not final. Open condition: the permitted links between modules are written in M1 part 1 before the module check; no link is permitted by default. Review when a module is added or D-34 changes. Earlier: `PROPOSED` |
```

**CH-564** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Status of the record

Old:

```text
## ADR-002: Java 21 with Spring Boot for the server, Go for the agent

| Field | Content |
|---|---|
| Status | `PROPOSED` |
```

New:

```text
## ADR-002: Java 21 with Spring Boot for the server, Go for the agent

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-83, 2026-12-24) for the **server** only, not final. Open conditions: Java version and distribution checked again at the start of M1 and the distribution named; no version changed without a check. The agent part is judged again before M3. Earlier: `PROPOSED` |
```

**CH-565** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Status of the record

Old:

```text
## ADR-004: PostgreSQL 18 as the only database

| Field | Content |
|---|---|
| Status | `PROPOSED` |
```

New:

```text
## ADR-004: PostgreSQL 18 as the only database

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-84, 2026-12-24), not final. Condition A-4 entered below (client and server version). Review when 18.7 is not available as an image or a new major version is considered. Earlier: `PROPOSED` |
```

**CH-566** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Status of the record

Old:

```text
## ADR-005: Shared tables with program checks and row-level security

| Field | Content |
|---|---|
| Status | `PROPOSED` |
```

New:

```text
## ADR-005: Shared tables with program checks and row-level security

| Field | Content |
|---|---|
| Status | `PROPOSED`. **Revision accepted (D-88, 2026-12-24):** this record is the core (ownership and privilege model, `ADR_005_REVISION_PROPOSAL.md` §2); the additions are ADR-005A (`ADR_005A_PRIVILEGE_EXTENSIONS.md`), each rule with its own state. The rows "Proposal from …" and the addition from D-72 below belong to ADR-005A and are kept here as history. Whether D-88 is also the final judgment of the core is open. |
```

**CH-567** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Status of the record

Old:

```text
## ADR-006: Written SQL through Spring, Liquibase as a separate forward-only step

| Field | Content |
|---|---|
| Status | `PROPOSED` |
```

New:

```text
## ADR-006: Written SQL through Spring, Liquibase as a separate forward-only step

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-85, 2026-12-24), not final. Conditions: OQ-6 and OQ-7 decided (D-94, D-95); NV-6 tried before M1 part 7, NOT VERIFIED until then. Review when NV-6 fails or the tool changes. Earlier: `PROPOSED` |
```

**CH-568** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Status of the record

Old:

```text
## ADR-009: Separate names for console and agent, TLS ends in the server

| Field | Content |
|---|---|
| Status | `PROPOSED` |
```

New:

```text
## ADR-009: Separate names for console and agent, TLS ends in the server

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-86, 2026-12-24) for **console TLS and local test TLS in M1** only, not final. Agent TLS: judged before M3. Production TLS: D-35. Review at M3 and with D-35. Earlier: `PROPOSED` |
```

**CH-569** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Status of the record

Old:

```text
## ADR-024: API described in one OpenAPI file, version in the path

| Field | Content |
|---|---|
| Status | `PROPOSED` |
```

New:

```text
## ADR-024: API described in one OpenAPI file, version in the path

| Field | Content |
|---|---|
| Status | `DEFERRED` (D-89, 2026-12-24): judged again before M1 part 8. M1 parts 1 to 5 have only `/health` (AT-099) and no OpenAPI file. Earlier: `PROPOSED` |
```

**CH-570** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-82 to D-89. Reason: Status of the record

Old:

```text
## ADR-026: One repository with CI on GitHub

| Field | Content |
|---|---|
| Status | `PROPOSED` |
```

New:

```text
## ADR-026: One repository with CI on GitHub

| Field | Content |
|---|---|
| Status | `APPROVED WITH CONDITIONS` (D-87, 2026-12-24), not final. Conditions: one repository; local build and test commands; CI from M2 (D-45); no CI workflow in M1. Review at M2 and with the permission to push. Earlier: `PROPOSED` |
```

**CH-571** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-84. Reason: Correction A-4

Old:

```text
Target version 18.7 (D-32); the installed 18.1 is too old.
```

New:

```text
Target version 18.7 (D-32). The installed 18.1 is the `psql` **client** on the developer computer; the server runs in the container (D-81), and its version is the version of the image. Client and server versions are checked separately (A-4, D-84).
```

**CH-572** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-86, D-90, D-91. Reason: M1 scope of TLS

Old:

```text
In M1 only the console address exists, with certificates of a local test authority (D-44).
```

New:

```text
In M1 only the console address exists, with certificates of a local test authority (D-44), made new for each run (D-90); no plain port (D-91); only console TLS and local test TLS (D-86).
```

**CH-573** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-88. Reason: Finding A-5b

Old:

```text
Work without an organization has its own platform context. A database administrator creates the accounts once. The context is set only inside a transaction, and CI compares
```

New:

```text
Work without an organization has its own platform context. A database administrator creates the accounts once. The context is set only inside a transaction, and CI (in M1 the local command, D-45) compares
```

**CH-574** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-72, D-88 (OQ-5). Reason: Ownership aligned with D-72 (A-5a)

Old:

```text
| Migration | Liquibase step only | Owns the tables; changes the structure |
```

New:

```text
| Migration | Liquibase step only, an own small program (D-94) | Owns schema `app` (name proposed) and its tables, **not** the audit tables, which the partition owner owns (D-72, §3.1); changes the structure; changes audit tables only after `SET ROLE` to the partition owner (NV-6, NOT VERIFIED). Earlier text: "Owns the tables; changes the structure" |
```

**CH-575** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-88. Reason: Finding A-5b

Old:

```text
**CI compares the real database with a list**
```

New:

```text
**CI (in M1 the local command, D-45) compares the real database with a list**
```

**CH-576** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-92. Reason: Place of the functions

Old:

```text
D-80: may be built in M1 part 3 within these bounds; the points of §3.2 stay NOT VERIFIED until AT-193 has run.
```

New:

```text
D-80: may be built in M1 part 3 within these bounds; the points of §3.2 stay NOT VERIFIED until AT-193 has run. D-92: the two functions are built with the audit tables in part 7; part 3 builds only roles, the audit schema, and rights (§3.3).
```

**CH-577** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-92; repair. Reason: New §3.3; the row "Tests in M1" of §3.1 had been cut off from its table by the insertion of §3.2 (CH-523 era); it is kept and labeled

Old:

```text
All NOT VERIFIED points are experiments for M1 part 3 (planned test AT-193).
| Tests in M1 | AT-180 (rights), AT-107 (list of accounts and rights), AT-176 (failure), AT-177 (lifecycle) |
```

New:

```text
All NOT VERIFIED points are experiments for M1 part 3 (planned test AT-193).

### 3.3 Build order of the partition model (D-92)

`APPROVED WITH CONDITIONS`, not final. Nothing is built. Schema names are proposals.

| Step | Where | Content |
|---|---|---|
| One-time setup (part 3) | By the database administrator, before the first migration; not a Liquibase file | Roles: application, migration, retention, operator command, function owner, partition owner (no sign-in), partition maintenance, with the attributes of §3 and §3.1. Schemas `app` (owner: migration) and `audit` (owner: partition owner). No `CREATE` for others; `EXECUTE` and `CREATE` of `PUBLIC` removed; default rights. Memberships: migration in the partition owner with `INHERIT FALSE, SET TRUE`; partition maintenance in no role |
| Change files of part 3 | Liquibase program, migration account | Files of §6 (structure version, check table). **No audit parent table and no partition function in part 3** |
| Trials (part 3) | **Separate test database** | AT-193 |
| Change files of part 7 | Liquibase program; audit objects after `SET ROLE` to the partition owner (NV-6) | Audit parent tables; first parts; forced row rules on each; function 1 (create parts) and function 2 (remove a part); `EXECUTE` removed from `PUBLIC`, given to partition maintenance; rights of application and retention on the parents |

**AT-193 in the separate test database** tries, on its own test objects (a test owner without sign-in, a test login account, a test parent table with parts, a test definer function): NV-1 to NV-6 of §3.2 and NV-8, NV-9 of `ADR_005A_PRIVILEGE_EXTENSIONS.md`; NV-10 is checked as far as possible. Roles belong to the whole PostgreSQL instance, not to one database (assumption, NV-10). So the test roles get names that the product never uses, and are removed after the trials. Results are written down; where a point fails, the design is changed before part 7.

**Tests:** the role and rights part of AT-180 in part 3, the function part in part 7.

| Tests in M1 (§3.1) | AT-180 (rights), AT-107 (list of accounts and rights), AT-176 (failure), AT-177 (lifecycle) |
```

**CH-578** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-94, D-95. Reason: Liquibase program and change files

Old:

```text
- The usage data that Liquibase sends by default are switched off.
```

New:

```text
- The usage data that Liquibase sends by default are switched off.
- **Own program (D-94, `APPROVED WITH CONDITIONS`).** Liquibase runs as an own small program of the same build, with its own entry point, its own system user, and the migration account. The server program has no migration step. The program ends with an error unless every file was applied and the structure version is the expected one. The server refuses to start while the structure version is not the expected one, so it never runs before the migration has ended. The application account has no right to change the structure.
- **Change files of parts 3 and 4 (D-95, `APPROVED WITH CONDITIONS`).** They are real files of the product and, once published, never changed. Nothing is written yet.

| File | Part | Responsibility | Owner and rights | Checked by |
|---|---|---|---|---|
| 1 | 3 | Structure version: one row with the expected version | Owner: migration. Application, retention, operator command: read | Part 4 criterion; start check of the server |
| 2 | 3 | Check table for the organization and platform context, with forced row rules | Owner: migration. Application: the rights needed by the check of part 3 | Part 3 criterion; AT-107 (part) |

Order: file 1 before file 2; later parts only add files after them. Recovery: forward-only. In M1 a wrong file is corrected by a new file, and the local database can be reset (part 10); from the pilot, the backup made directly before is restored (NFR-DEPLOY-002). The part 4 test applies both files to an empty database, and file 1 first and file 2 later to another; tables, owners, rights, and row rules must then be equal. If the check table is not needed later, a new file removes it.
```

**CH-579** — `architecture/SECURITY_ARCHITECTURE.md`. Source: D-90, D-91, D-93. Reason: Local test TLS and local secrets made precise

Old:

```text
**Never** in source code, logs, tickets, or AI prompts.
```

New:

```text
**Never** in source code, logs, tickets, or AI prompts.

### 6.1 Local test TLS (D-86, D-90, D-91)

`APPROVED WITH CONDITIONS`; nothing is built. Only for the isolated development and test environment.

| Point | Rule |
|---|---|
| Lifecycle | For each local start or test run, the local command creates a new test authority (key and certificate) and a server key and certificate signed by it. They go into a new private temporary directory of the user outside the repository (mode 700). Short validity; proposal: at most one day. |
| End | The directory is removed when the run ends. A directory left by a crash is removed at the next start. Nothing is kept or backed up. |
| Trust | The certificate is never added to the trust store of the system, of the Java runtime, or of a browser. |
| Test client | Trusts only the certificate of this run, given to it explicitly; checks the name; there is no switch that disables checks. |
| Transport | HTTPS is the only transport, also for `/health`. No plain port, no redirect, no fallback to HTTP when TLS fails. |
| Limits | Never a production authority; the key never in the repository (D-79). The tool (`keytool` of the Java runtime) is an assumption. |

### 6.2 Local database secrets (D-93)

`APPROVED WITH CONDITIONS`; nothing is built; only local development.

| Point | Rule |
|---|---|
| Accounts | One random secret per account: administrator, migration, application, partition maintenance; retention and operator command when they are built |
| Place | Private directory of the user outside the repository; proposal: `~/.config/classguard/local-secrets/`, directory 700, files 600 |
| Creation | By a local command, without the value in a command argument or the shell history; no default value |
| Use | Administrator: only the first start of the container and the one-time setup. Server: application file only. Liquibase program: migration file only. Partition program: its own file |
| Docker Compose | Gets the path, never the value; database port only on `127.0.0.1` |
| Logs and git | Never; errors name the key, not the value; the directory is outside the repository |
| Backup | Left out of the document archive (D-97); if lost, the local database is reset and new secrets are made |
| **NOT VERIFIED** | **L-1** the image reads the administrator password from a file; **L-2** the container can read the file (user and group mapping, mode 600 owned by the developer; Compose secret or bind mount); **L-3** local sign-in inside the container; the delivery to the server and to Liquibase (part 2) is not tried |
```

**CH-580** — `architecture/SECURITY_ARCHITECTURE.md`. Source: D-93. Reason: Pointer

Old:

```text
| Database access | One secret for each account, readable only by its system user. A local sign-in without a password needs an additional library in Java. |
```

New:

```text
| Database access | One secret for each account, readable only by its system user. A local sign-in without a password needs an additional library in Java. Local development: §6.2 (D-93). |
```

**CH-581** — `architecture/DEPLOYMENT_ARCHITECTURE.md`. Source: D-81, D-90, D-91, D-93. Reason: Local model

Old:

```text
Developer's computer; PostgreSQL in **Docker Compose**; server started directly; test authority
```

New:

```text
Developer's computer; PostgreSQL in **Docker Compose**; server in a local JVM (D-81); test authority made new for each run, never in a trust store (D-90); HTTPS only, no plain port (D-91); secrets in files outside the repository (D-93)
```

**CH-582** — `requirements/SRS.md`. Source: D-91. Reason: OQ-2

Old:

```text
Plain HTTP is not served, except for a redirect in the console.
```

New:

```text
Plain HTTP is not served, except for a redirect in the console. In M1 no plain port exists at all, and there is no fallback to HTTP (D-91).
```

**CH-583** — `requirements/SRS.md`. Source: D-91, D-96. Reason: OQ-9

Old:

```text
| `status` only | 503 not healthy | NFR-OBS-002 |
```

New:

```text
| `status` only | 503 not healthy. Only over TLS; the only health route, no `/readiness` or `/live` (D-91, D-96) | NFR-OBS-002 |
```

**CH-584** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-92. Reason: Place of the trials

Old:

```text
| D-72 | M1 part 3 |
```

New:

```text
| D-72, D-92 (in a separate test database) | M1 part 3 |
```

**CH-585** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-92. Reason: OQ-3

Old:

```text
; the two partition functions |
```

New:

```text
; the audit schema and its rights; AT-193 trials in a separate test database. **No partition function in part 3:** the two functions are built in part 7 (D-92) |
```

**CH-586** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-92. Reason: OQ-3

Old:

```text
Audit tables divided by month (§5.1 of the database architecture):
```

New:

```text
Audit tables divided by month (§5.1 of the database architecture), with the two partition functions (D-92, from part 3):
```

**CH-587** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-92. Reason: AT-180 split

Old:

```text
| D-72, D-80 (NV-1 to NV-6 stay NOT VERIFIED until the planned experiment AT-193) | AT-107 (part), AT-180 |
```

New:

```text
| D-72, D-80, D-92 (NV-1 to NV-6 stay NOT VERIFIED until the planned experiment AT-193) | AT-107 (part), AT-180 (roles and rights; the function part in part 7) |
```

**CH-588** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-82, D-90, D-91. Reason: Part 1

Old:

```text
(D-79: isolated environment only, its private key never in the repository, no production certificate or configuration) |
```

New:

```text
(D-79: isolated environment only, its private key never in the repository, no production certificate or configuration; D-90: new for each run; D-91: no plain port); list of permitted module links (D-82) |
```

**CH-589** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-94, D-95. Reason: Part 4

Old:

```text
| 4 | Migrations | Liquibase as a separate command with its own database user, never at server start |
```

New:

```text
| 4 | Migrations | Liquibase as a separate command with its own database user, never at server start; an own small program of the same build (D-94); the real change files of parts 3 and 4 (D-95) |
```

**CH-590** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-96. Reason: Part 5

Old:

```text
| 5 | Health and readiness | `/health` without internal details |
```

New:

```text
| 5 | Health and readiness | `/health` without internal details; the only health route, over TLS (D-91, D-96); "readiness" means the answer of `/health` |
```

**CH-591** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-82 to D-89. Reason: §8 row 6

Old:

```text
**Open:** Product Owner (D-08 approved only the direction).
```

New:

```text
**Partly answered:** ADR-001, 002, 004, 006, 009, 026 `APPROVED WITH CONDITIONS` (D-82 to D-87), not final; ADR-005 revision accepted (D-88); ADR-024 deferred (D-89). Open: final judgment of the ADR-005 core; ADR-010, 012, 013, 014, 015, 025 for later parts. Earlier: open (D-08 approved only the direction).
```

**CH-592** — `architecture/ADR_005_REVISION_PROPOSAL.md`. Source: D-88. Reason: Revision accepted

Old:

```text
| Status | **`PROPOSED`**. Not approved, not final. The present text of ADR-005 in `ARCHITECTURE_DECISION_RECORDS.md` is **not changed**; it stays valid until the Product Owner decides. |
```

New:

```text
| Status | **Revision accepted (D-88, 2026-12-24)**, not final. The core (§2) is the basis of ADR-005; the additions are in `ADR_005A_PRIVILEGE_EXTENSIONS.md`, where each rule has its own state. Earlier status: `PROPOSED`, and the text of ADR-005 was not changed. |
```

**CH-593** — `implementation/PHASE_04_DOCUMENT_BACKUP_OPTIONS.md`. Source: D-97. Reason: Process of A-26

Old:

```text
- a separate permission for each of: commit, push, archive outside the repository.
```

New:

```text
- a separate permission for each of: commit, push, archive outside the repository.

## 5. Process after D-97

`APPROVED` as direction (D-97). **Nothing of this was done.** A commit is still not an independent backup.

| Step | Content |
|---|---|
| 1. Encrypted archive | Pack `docs/` into one archive and encrypt it (for example with `age` or `gpg`) on a medium outside the computer. The folder of the local database secrets (D-93) is never put into it. |
| 2. Key | The password or private key is kept outside the repository and apart from the archive, for example in a password manager or on paper in another place. Never in `docs/`, git, a ticket, or an AI prompt. |
| 3. Check | After writing, decrypt into a temporary folder and compare a checksum of every file with the source; then remove the temporary folder. |
| 4. Restore test | Once, decrypt on another place or computer and open some files; write down the date. |
| 5. Local commit | Later, with a separate permission: only `docs/`, after `git status` has been read and no secret exists. |
| 6. Before a push | Check on GitHub that the repository is private; scan the whole history for secrets and key files; read the list of files to be pushed. |
| 7. Push | Only with a separate, explicit permission of the Product Owner (outward-facing; D-45). |
```

**CH-594** — `architecture/DATABASE_ARCHITECTURE.md`. Source: repair. Reason: The row "Tests in M1" belongs to the table of §3.1; CH-577 had left it after §3.3. It is moved back into the table after the row "Never"; its content is unchanged.

Old:

```text
| Tests in M1 (§3.1) | AT-180 (rights), AT-107 (list of accounts and rights), AT-176 (failure), AT-177 (lifecycle) |
```

New:

```text
(row placed in the table of §3.1, after the row "Never", with the label "Tests in M1")
```

**CH-595** — `architecture/DATABASE_ARCHITECTURE.md`. Source: repair. Reason: "Setup of the accounts" and "Early lookups" belong to §3, but after the insertion of §3.2 (round of K-22/K-23) and §3.3 they stood under those headings. A heading is added; the text is unchanged.

Old:

```text
**Setup of the accounts.** The migration account cannot create
```

New:

```text
### 3.4 Setup of the accounts and early lookups

The text of this section is unchanged; it stood after §3.1 before §3.2 and §3.3 were added.

**Setup of the accounts.** The migration account cannot create
```

## 14. Part 12: D-98 to D-103 (AQ-1 to AQ-6), evidence of L-1 to L-3

Added on 2026-12-24. 13 changes, CH-596 to CH-608. Report: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md`. Nothing is final; states changed only where a trial gave evidence.

**CH-596** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-98 to D-103. Reason: Count of the status row

Old:

```text
D-82 to D-97 (fourth answer, §1.7): decision records and OQ-1 to OQ-9, not final.
```

New:

```text
D-82 to D-97 (fourth answer, §1.7): decision records and OQ-1 to OQ-9, not final. D-98 to D-103 (fifth answer, §1.8): AQ-1 to AQ-6, not final.
```

**CH-597** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-98 to D-103. Reason: New section for the fifth answer

Old:

```text
## 2. Not decided
```

New:

```text
### 1.8 Fifth answer: AQ-1 to AQ-6

The Product Owner answered `docs/implementation/PHASE_04_IMPLEMENTATION_AUTHORIZATION_REPORT.md` §6 on 2026-12-24. Evidence of the permitted checks: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md`. **None of these decisions is final, and none authorizes building.** D-72, D-88, and D-97 keep their meaning.

| ID | Title | Context | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-98 | AQ-1 ADR-005 core | D-88; D-10 | D-88 accepted the revision proposal; **it is not the final approval of the ADR-005 core** | ADR-005 stays `PROPOSED`; the rules of ADR-005A keep their own states; the core needs its own approval of the Product Owner; until then it blocks M1 part 3 | M1 part 3 | ADR-005, ADR-005A; D-88 | `APPROVED` (clarification) |
| D-99 | AQ-2 instance for AT-193 | D-92; assumption NV-10 | AT-193 runs in a **separate temporary PostgreSQL instance**, not in a separate database of the development instance | Not the existing development instance; a temporary container; test role names differ from product names; container and test roles are removed afterwards; no product schema, database, or role is touched; results shown with evidence | AT-193 | D-92; AT-193 | `APPROVED WITH CONDITIONS` |
| D-100 | AQ-3 Java distribution | D-32, D-83 | Eclipse Temurin 21 LTS is recommended; the final choice follows the check of the installed distribution | Installed versions are not changed; no wrapper created; actual and target values shown separately; a difference is not resolved without a decision | M1 | ADR-002; D-83 | `APPROVED WITH CONDITIONS` (choice still open) |
| D-101 | AQ-4 parts 1 and 2 | D-10 | After the ADR gate conditions are checked, parts 1 and 2 may move to the request for implementation authorization | Building does not start now | M1 parts 1, 2 | ADR-001, 002, 004, 009, 026 | `APPROVED WITH CONDITIONS` |
| D-102 | AQ-5 checks with Docker and PostgreSQL | D-93, D-99 | Permitted: reading versions; trials L-1 to L-3; AT-193 in a separate instance | Only fake random test secrets; files outside the repository and removed; no real credential; no secret value in a report; temporary resources removed | Checks only | D-93, D-99; AT-193 | `APPROVED WITH CONDITIONS` |
| D-103 | AQ-6 encrypted archive | D-97 | The archive is made before the first building starts; responsible: the owner and developer; it is carried out by an AI agent only with a separate permission; stored outside the repository; the key never in the repository | No archive, key, or destination in this step | Documents | D-97 | `APPROVED WITH CONDITIONS` |

## 2. Not decided
```

**CH-598** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-98. Reason: AQ-1 answered

Old:

```text
whether D-88 is the final judgment of the ADR-005 core is open (`docs/implementation/PHASE_04_IMPLEMENTATION_AUTHORIZATION_REPORT.md`)
```

New:

```text
D-88 is **not** the final approval of the ADR-005 core (D-98); the core needs its own approval before M1 part 3
```

**CH-599** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-98. Reason: AQ-1 answered

Old:

```text
Whether D-88 is also the final judgment of the core is open.
```

New:

```text
D-88 is **not** the final approval of the core (D-98, 2026-12-24); the core stays `PROPOSED` and needs its own approval of the Product Owner before M1 part 3.
```

**CH-600** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-99. Reason: AQ-2

Old:

```text
| Trials (part 3) | **Separate test database** | AT-193 |
```

New:

```text
| Trials (part 3) | **Separate temporary PostgreSQL instance** (D-99; earlier text: separate test database) | AT-193 |
```

**CH-601** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-99. Reason: AQ-2

Old:

```text
**AT-193 in the separate test database** tries,
```

New:

```text
**AT-193 in a separate temporary PostgreSQL instance** (D-99; earlier: "in the separate test database") tries,
```

**CH-602** — `architecture/DATABASE_ARCHITECTURE.md`. Source: D-99. Reason: AQ-2; missing specification

Old:

```text
So the test roles get names that the product never uses, and are removed after the trials.
```

New:

```text
So a separate database in the same instance is not enough isolation (D-99): the trials use a temporary container of their own; the test roles also get names that the product never uses; container and roles are removed after the trials. **The SQL steps and expected results of each point are not specified yet; AT-193 cannot run before they are** (`docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md` §6).
```

**CH-603** — `requirements/ACCEPTANCE_TESTS.md`. Source: D-99. Reason: AQ-2

Old:

```text
| D-72, D-92 (in a separate test database) | M1 part 3 |
```

New:

```text
| D-72, D-92, D-99 (in a separate temporary PostgreSQL instance) | M1 part 3 |
```

**CH-604** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: D-99. Reason: AQ-2

Old:

```text
AT-193 trials in a separate test database. **No partition
```

New:

```text
AT-193 trials in a separate temporary PostgreSQL instance (D-99). **No partition
```

**CH-605** — `architecture/ADR_005A_PRIVILEGE_EXTENSIONS.md`. Source: D-99. Reason: AQ-2

Old:

```text
| 5A-17 | Trials in a separate test database with own role names, removed afterwards | Approved by existing decision (separate test database); role names are a proposal, because roles belong to the whole instance (assumption, NV-10) | D-92; `DATABASE_ARCHITECTURE.md` §3.3 |
```

New:

```text
| 5A-17 | Trials in a separate temporary PostgreSQL instance with own role names; container and roles removed afterwards | Approved by existing decision (D-99, refining D-92); the reason, that roles belong to the whole instance, is an assumption (NV-10) | D-92, D-99; `DATABASE_ARCHITECTURE.md` §3.3 |
```

**CH-606** — `architecture/SECURITY_ARCHITECTURE.md`. Source: D-102. Reason: Evidence of L-1 to L-3

Old:

```text
| **NOT VERIFIED** | **L-1** the image reads the administrator password from a file; **L-2** the container can read the file (user and group mapping, mode 600 owned by the developer; Compose secret or bind mount); **L-3** local sign-in inside the container; the delivery to the server and to Liquibase (part 2) is not tried |
```

New:

```text
| Trials L-1 to L-3 | Run on 2026-12-24 (D-102) with fake random secrets; evidence: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md` §5. Valid only for image `postgres:18.7` (digest `sha256:5bf055c7e002…`), Docker Engine 29.1.5, Compose 5.0.1, without user namespace remapping. Earlier state: NOT VERIFIED. |
| L-1 | **Behaved as expected:** the image set the administrator password from `POSTGRES_PASSWORD_FILE`; sign-in with it worked; a wrong password was refused |
| L-2 | **Behavior recorded:** the file keeps host owner 1000:1000 and mode 600 inside the container (bind mount; a Compose file secret is also a bind mount). The container user `postgres` (uid 999) **cannot** read it; root can. The first start still worked with the default container user and with the container run as the host user. |
| L-3 | **Behaved as expected:** inside the container, local and loopback connections need no password (`trust`); connections from the host need the password (`scram-sha-256`) |
| Consequences (proposed, not decided) | Anyone who can run Docker commands can sign in as administrator inside the container; this is the same power as `docker` group membership, which is root-like (assumption). The server and Liquibase read their secret from their file, not from an environment variable, because the environment of a process is readable by the same user (seen in the trial). |
| **NOT VERIFIED** | Delivery of the secret files to the server and to Liquibase (part 2); other image versions; rootless Docker or user namespace remapping |
```

**CH-607** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Source: D-98 to D-103. Reason: Readiness update

Old:

```text
## 7. State of the points checked
```

New:

```text
## 7a. Update after D-98 to D-103 (2026-12-24)

Details and evidence: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md`. The table of §6 is the earlier result.

| Part | New status | Reason |
|---|---|---|
| 1 | `PARTIALLY READY` | Versions available (checked); Java distribution not chosen (D-100); module link list is the first step of the part (D-82) |
| 2 | `PARTIALLY READY` | As part 1 |
| 3 | `BLOCKED BY ADR` (D-98) and `BLOCKED BY EVIDENCE` (AT-193 has no specification) | L-1 to L-3 were tried; the delivery to server and Liquibase is NOT VERIFIED |
| 4, 5 | `BLOCKED BY EVIDENCE` through part 3 | Unchanged |

## 7. State of the points checked
```

**CH-608** — `implementation/PHASE_04_IMPLEMENTATION_AUTHORIZATION_REPORT.md`. Source: D-98 to D-103. Reason: Pointer

Old:

```text
## 7. Validation of this step
```

New:

```text
## 6a. Answers D-98 to D-103 (2026-12-24)

AQ-1 to AQ-6 were answered (register §1.8). Evidence and the new state: `docs/implementation/PHASE_04_AQ_DECISIONS_AND_EVIDENCE_REPORT.md`. **Still no authorization to build.**

## 7. Validation of this step
```

## 15. Part 13: preparation of the authorization of M1 parts 1 and 2

Added on 2026-12-24. 3 changes, CH-609 to CH-611. Report: `docs/implementation/PHASE_04_M1_PART_1_2_FINAL_AUTHORIZATION_PREPARATION.md`. Nothing is final.

**CH-609** — `architecture/SECURITY_ARCHITECTURE.md`. Source: D-93, D-102. Reason: L-1 to L-3 turned into a proposed rule; lifecycle of the administrator file

Old:

```text
| Consequences (proposed, not decided) | Anyone who can run Docker commands can sign in as administrator inside the container; this is the same power as `docker` group membership, which is root-like (assumption). The server and Liquibase read their secret from their file, not from an environment variable, because the environment of a process is readable by the same user (seen in the trial). |
```

New:

```text
| Consequences (proposed, not decided) | Anyone who can run Docker commands can sign in as administrator inside the container; this is the same power as `docker` group membership, which is root-like (assumption). The server and Liquibase read their secret from their file, not from an environment variable, because the environment of a process is readable by the same user (seen in the trial). |
| Secret-file rule (`PROPOSED`, from L-1 to L-3) | The server and Liquibase read their secret from their own file. A secret is never given as an environment variable or a command argument, and never appears in a log, an error message, or Docker metadata. Secret files are outside the repository, owned by the system user of their program, mode 600 in a directory with mode 700. The evidence covers only `postgres:18.7` and Docker 29.1.5; for another image or runtime it is tried again. |
| Administrator file lifecycle (`PROPOSED`) | The administrator file is **not** removed automatically after the first start, because restart, recovery, backup and restore, and new setups are not defined yet. Nothing is built. |
```

**CH-610** — `architecture/BACKEND_ARCHITECTURE.md`. Source: D-82. Reason: Status of the module list

Old:

```text
An arrow in the other direction is an error, and a test in the build refuses it (NFR-MAINT-003).
```

New:

```text
An arrow in the other direction is an error, and a test in the build refuses it (NFR-MAINT-003). **For D-82:** this graph is the proposed list of permitted links (`PROPOSED`); it must be confirmed before the module check of part 1. Open: whether "use of a lower module through a higher one" also permits a direct use of every lower module (`docs/implementation/PHASE_04_M1_PART_1_2_FINAL_AUTHORIZATION_PREPARATION.md` §3).
```

**CH-611** — `architecture/BACKEND_ARCHITECTURE.md`. Source: D-94. Reason: Contradiction with D-94 corrected

Old:

```text
| `server` (separate start commands) | Migration, retention, first operator, restore checks; each with its own system account |
```

New:

```text
| `server` (separate start commands) | Retention, first operator, restore checks; each with its own system account. **Migration** is an own small program of the same build, not a start command of the server (D-94); the earlier text named it here |
```

## 16. Part 14: D-100 chosen, D-104 to D-106, backup gate

Added on 2026-12-24. 9 changes, CH-612 to CH-620. Report: `docs/implementation/PHASE_04_M1_FINAL_DECISIONS_AND_BACKUP_GATE.md`. Nothing is final.

**CH-612** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-100. Reason: Choice of the Product Owner; earlier text kept in the row and in CH-597

Old:

```text
| D-100 | AQ-3 Java distribution | D-32, D-83 | Eclipse Temurin 21 LTS is recommended; the final choice follows the check of the installed distribution | Installed versions are not changed; no wrapper created; actual and target values shown separately; a difference is not resolved without a decision | M1 | ADR-002; D-83 | `APPROVED WITH CONDITIONS` (choice still open) |
```

New:

```text
| D-100 | AQ-3 Java distribution | D-32, D-83 | **Chosen (2026-12-24): Ubuntu OpenJDK 21.0.13.1** (vendor Ubuntu; package `openjdk-21-jre-headless`; `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`). Earlier answer: Eclipse Temurin 21 LTS recommended, final choice after the check | The difference in build and vendor to Temurin is kept on record; the Temurin target of D-32 stays in the history; the installation and the system configuration are not changed | M1 | ADR-002; D-32, D-83 | `APPROVED` (choice made; earlier `APPROVED WITH CONDITIONS` with the choice open) |
```

**CH-613** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-104 to D-106. Reason: Count of the status row

Old:

```text
D-98 to D-103 (fifth answer, §1.8): AQ-1 to AQ-6, not final.
```

New:

```text
D-98 to D-103 (fifth answer, §1.8): AQ-1 to AQ-6, not final. D-104 to D-106 (sixth answer, §1.9): module rule, secret files, administrator file, not final.
```

**CH-614** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: D-104 to D-106. Reason: New section

Old:

```text
## 2. Not decided
```

New:

```text
### 1.9 Sixth answer: rules for M1 parts 1 and 2

The Product Owner decided on 2026-12-24. Report: `docs/implementation/PHASE_04_M1_FINAL_DECISIONS_AND_BACKUP_GATE.md`. **None of these decisions is final; none authorizes building or a backup.**

| ID | Title | Context | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-104 | Module dependencies (condition of D-82) | `BACKEND_ARCHITECTURE.md` §2 | Basis: the graph of §2. (1) A module talks to another only through an approved **direct** dependency. (2) Using the API of another module through a transitive dependency is forbidden. (3) `identity → organization → audit` does not give identity the use of the audit API. (4) A needed direct link, for example `identity → audit`, must be in the graph and approved by the Product Owner. (5) No module reaches the inner packages or repositories of another. (6) Every permitted dependency is checked by architecture tests. | No new link is added by assumption; unclear links are listed and decided by the Product Owner (report §2) | M1 part 1 onward | ADR-001; D-82; NFR-MAINT-003; AT-086 | `APPROVED WITH CONDITIONS` |
| D-105 | Secret files | L-1 to L-3 (D-102) | Server and Liquibase read their secret from a file; never an environment variable or a command argument; never in logs, error messages, `docker inspect`, or Compose metadata; files outside the repository; files 600, directory 700; one secret file per account | Evidence only for `postgres:18.7` and Docker 29.1.5; other images and runtimes may need their own check | M1 parts 2 onward; local development | D-93, D-102; NFR-SEC-003 | `APPROVED WITH CONDITIONS` |
| D-106 | Administrator secret file | D-93 | Not removed automatically after the first start; removed only under an approved lifecycle and recovery process; permission and owner are controlled; whether it belongs to a backup is a separate security decision; a secret is never backed up in plaintext | No file is made now | M1 part 3 onward | D-93, D-103 | `APPROVED WITH CONDITIONS` |

## 2. Not decided
```

**CH-615** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-104. Reason: Module rule

Old:

```text
Open condition: the permitted links between modules are written in M1 part 1 before the module check; no link is permitted by default.
```

New:

```text
Open condition: the permitted links between modules are written in M1 part 1 before the module check; no link is permitted by default. Rule of D-104: only approved **direct** dependencies; no use through a transitive one; no access to inner packages; each link checked by architecture tests. Unclear links of the graph wait for the Product Owner (`docs/implementation/PHASE_04_M1_FINAL_DECISIONS_AND_BACKUP_GATE.md` §2).
```

**CH-616** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: D-100. Reason: Java chosen

Old:

```text
Open conditions: Java version and distribution checked again at the start of M1 and the distribution named;
```

New:

```text
Java distribution chosen: Ubuntu OpenJDK 21.0.13.1 (D-100); the difference to the Temurin target of D-32 is on record. Open conditions: Java version checked again at the start of M1;
```

**CH-617** — `architecture/SECURITY_ARCHITECTURE.md`. Source: D-105. Reason: Rule decided

Old:

```text
| Secret-file rule (`PROPOSED`, from L-1 to L-3) |
```

New:

```text
| Secret-file rule (`APPROVED WITH CONDITIONS`, D-105; earlier `PROPOSED`) |
```

**CH-618** — `architecture/SECURITY_ARCHITECTURE.md`. Source: D-106. Reason: Rule decided

Old:

```text
| Administrator file lifecycle (`PROPOSED`) | The administrator file is **not** removed automatically after the first start, because restart, recovery, backup and restore, and new setups are not defined yet. Nothing is built. |
```

New:

```text
| Administrator file lifecycle (`APPROVED WITH CONDITIONS`, D-106; earlier `PROPOSED`) | The administrator file is **not** removed automatically after the first start. It is removed only under an approved lifecycle and recovery process. Its permission and owner are controlled. Whether it belongs to a backup is a separate security decision; a secret is never backed up in plaintext. Nothing is built. |
```

**CH-619** — `architecture/BACKEND_ARCHITECTURE.md`. Source: D-104. Reason: Transitivity decided

Old:

```text
Open: whether "use of a lower module through a higher one" also permits a direct use of every lower module (`docs/implementation/PHASE_04_M1_PART_1_2_FINAL_AUTHORIZATION_PREPARATION.md` §3).
```

New:

```text
**D-104:** only the arrows drawn are permitted, as direct dependencies; the sentence above does **not** permit use through a transitive dependency. Links that seem to be needed but are not drawn wait for the Product Owner (`docs/implementation/PHASE_04_M1_FINAL_DECISIONS_AND_BACKUP_GATE.md` §2).
```

**CH-620** — `architecture/BACKEND_ARCHITECTURE.md`. Source: D-104. Reason: Earlier sentence kept, marked

Old:

```text
Use of a lower module through a higher one is also permitted.
```

New:

```text
Use of a lower module through a higher one is also permitted (earlier sentence; **restricted by D-104**: no use of a module's API through a transitive dependency).
```

## 17. Part 15: decision packet U-1 to U-6

Added on 2026-12-24. 1 change, CH-621. Nothing is decided; no ADR, SRS, register entry, or graph was changed.

**CH-621** — `docs/implementation/PHASE_04_U1_U6_PRODUCT_OWNER_DECISION_PACKET.md` (new). Source: instruction "M1 Architecture Decisions: U-1 to U-6". Reason: variants and recommendations for U-1 to U-6, the gap of the part 2 tests (proposed range AT-194 to AT-199, not taken), and the findings N-1 to N-3. N-1 (readiness plan §2 against D-104) and N-2 (readiness plan part 2 against D-105) are recorded, **not corrected**, until the Product Owner decides.

Old:

```text
(file did not exist)
```

New:

```text
Decision packet, status READY FOR PRODUCT OWNER DECISION
```

## 18. Part 16: D-107 to D-114, N-1, N-2, N-2b

Added on 2026-12-24. 12 changes, CH-622 to CH-633. Nothing is final. D-103 stays open. The IDs D-113 and D-114 differ from the checklist proposal (D-114 was proposed there for the backup; the backup keeps D-103).

**CH-622** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: Count of the status row

Old:

```text
D-104 to D-106 (sixth answer, §1.9): module rule, secret files, administrator file, not final.
```

New:

```text
D-104 to D-106 (sixth answer, §1.9): module rule, secret files, administrator file, not final. D-107 to D-114 (seventh answer, §1.10): U-1 to U-6, permissions of secret files, tests of part 2, not final.
```

**CH-623** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: New section

Old:

```text
## 2. Not decided
```

New:

```text
### 1.10 Seventh answer: U-1 to U-6, D-113, D-114

The Product Owner decided on 2026-12-24 (source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24); analysis: `docs/implementation/PHASE_04_U1_U6_PRODUCT_OWNER_DECISION_PACKET.md`, `docs/implementation/PHASE_04_U1_U6_DECISION_CLOSURE_CHECKLIST.md`). **None is final; none authorizes building.** D-103 stays open.

| ID | Title | Basis | Decision | Remaining conditions | M1 part | Documents | Status |
|---|---|---|---|---|---|---|---|
| D-107 | U-1: identity → audit | D-104; FR-IAM-001/3; D-66, D-77 | Variant A: identity has a direct dependency on the audit API; the audit record is written synchronously in the same transaction; if it is not stored, the sign-in is not successful; D-66 and D-77 hold; writing later through events is not chosen | — | 7, 8 | ADR-001; readiness plan §2 | `APPROVED` |
| D-108 | U-2: dependencies on platform | D-104 | Every module uses `platform.api` only through an explicitly approved direct dependency; no transitive use; no module uses `platform.internal`; platform depends on no business module; checked by ArchUnit | Which modules get an arrow to `platform.api` is approved per module; `audit → platform` exists; the others are decided before the module first needs it (part 7 at the latest) | 1 onward | ADR-001; readiness plan §2 | `APPROVED` |
| D-109 | U-3: bounds of platform | Readiness plan §2 ("only technical basis") | Platform holds only technical basis and common contracts; no business rules; imports no business module; never a general service in place of a business module | — | 1 onward | ADR-001; readiness plan §2 | `APPROVED` |
| D-110 | U-4: enrollment → audit, policy → audit | D-104 | Deferred: enrollment → audit before M3; policy → audit before the implementation of policy; no new dependency now | Decision before M3, and before policy | Not M1 | — | `APPROVED` (the items themselves are `DEFERRED`) |
| D-111 | U-5: tasks and releases | D-34 | D-34 unchanged; tasks and releases are not part of M1; decided before the first task type or agent update | Decision at that time | Not M1 | — | `APPROVED` (the items themselves are `DEFERRED`) |
| D-112 | U-6: Gradle and packages | D-104; ADR-001; readiness plan §3 | One Gradle project; no subprojects; per module `<base>.<module>.api` and `<base>.<module>.internal`; ArchUnit checks the bounds; no access from outside to `internal` | **The Java namespace `<base>` is `OPEN`** and must be approved before code needing a package name is written in part 1 | 1 onward | ADR-001; readiness plan §2 | `APPROVED WITH CONDITIONS` (namespace) |
| D-113 | Permissions of secret files | D-105; L-1 to L-3 | The start is refused if (1) the file, or (2) its directory, gives any right to group or others; (3) the owner of the file must be the user that runs the program; (4) a secret file or directory reached through a symlink is refused; (5) no exception for root | Applies only to the secret files of the server and Liquibase; delivery into the PostgreSQL container is outside and is decided with part 3 | 2 onward | `SECURITY_ARCHITECTURE.md` §6.2 (pointer pending, §2 of this register); ACCEPTANCE_TESTS §4 | `APPROVED` |
| D-114 | Tests of part 2 | Part 2 criterion; D-105; D-113; NFR-SEC-003 | Mandatory for part 2: AT-194 (missing required value refused; only the key named), AT-195 (invalid value refused; no secret value shown), AT-196 (secret read from a file), AT-197 (no secret accepted from an environment variable or a command argument), AT-198 (no secret in logs or error messages). AT-199 (replacing a secret without a new build) is recommended, not mandatory; its coverage is compared with AT-081 later | The IDs are **not reserved** and no test text is written; steps and expected results are written with part 2 | 2 | ACCEPTANCE_TESTS §4; readiness plan §1 | `APPROVED` |

**Open in this answer:** the Java namespace (D-112); the arrows to `platform.api` per module (D-108); D-103 (backup) unchanged: storage, executor, encryption and key custody, content, permission to create.

## 2. Not decided
```

**CH-624** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: U-1 to U-6 entered

Old:

```text
Unclear links of the graph wait for the Product Owner (`docs/implementation/PHASE_04_M1_FINAL_DECISIONS_AND_BACKUP_GATE.md` §2).
```

New:

```text
Unclear links of the graph were decided on 2026-12-24: identity → audit approved (D-107); arrows to `platform.api` only per approved module, platform imports no business module (D-108, D-109); enrollment and policy → audit deferred (D-110); tasks and releases not in M1, D-34 unchanged (D-111); one Gradle project with `<base>.<module>.api` and `.internal`, checked by ArchUnit (D-112, Java namespace `OPEN`). The status of the record is unchanged.
```

**CH-625** — `requirements/SRS.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: Reference to D-105, D-113

Old:

```text
| NFR-SEC-003 | Secrets | Secrets are outside the source code and can be replaced without a new version. |
```

New:

```text
| NFR-SEC-003 | Secrets | Secrets are outside the source code and can be replaced without a new version. Locally, the server and Liquibase read them only from files with checked permissions (D-105, D-113). |
```

**CH-626** — `requirements/SRS.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: Reference to D-104, D-107 to D-112

Old:

```text
| NFR-MAINT-003 | Clear modules | Modules match the requirement groups and use each other only through defined interfaces. |
```

New:

```text
| NFR-MAINT-003 | Clear modules | Modules match the requirement groups and use each other only through defined interfaces: approved direct dependencies only, no access to `internal` packages (D-104, D-107 to D-112). |
```

**CH-627** — `requirements/REQUIREMENTS_TRACEABILITY.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: Trace of D-114

Old:

```text
| NFR-SEC-003 Secrets | CORE-10 | AC-13.2 | AT-081 |
```

New:

```text
| NFR-SEC-003 Secrets | CORE-10 | AC-13.2 | AT-081; part 2: AT-194 to AT-198 accepted, IDs not reserved (D-114) |
```

**CH-628** — `requirements/ACCEPTANCE_TESTS.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: State of the part 2 tests

Old:

```text
AT-128, AT-129, AT-131, AT-139, and AT-140 check NFR-REL-002, whose text is approved. The tests themselves were not part of D-02.
```

New:

```text
AT-128, AT-129, AT-131, AT-139, and AT-140 check NFR-REL-002, whose text is approved. The tests themselves were not part of D-02.

**Tests of M1 part 2 (D-114, 2026-12-24).** Accepted as mandatory: AT-194 (missing required value: start refused, only the key named), AT-195 (invalid value: refused, no secret value shown), AT-196 (secret read from a file), AT-197 (no secret accepted from an environment variable or a command argument), AT-198 (no secret in logs or error messages). Recommended, not mandatory: AT-199 (secret replaced without a new build; coverage compared with AT-081 later). The permission rule of D-113 belongs to AT-196. **The IDs are not reserved, and no steps or expected results are written yet;** the rows are written with part 2. No test has run.
```

**CH-629** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24); N-2. Reason: Contradiction with D-105 corrected

Old:

```text
| 2 | Configuration | All values are checked at the start; secrets only from files or environment | A missing or wrong value prevents the start and names the key, never the value |
```

New:

```text
| 2 | Configuration | All values are checked at the start. The server and Liquibase read secrets only from files; no secret is accepted from an environment variable; no secret in a command argument, a log, or Docker metadata; secret files outside the repository, files 600, directory 700, with the start checks of D-113 (D-105, D-113). Earlier text: "secrets only from files or environment" | A missing or wrong value prevents the start and names the key, never the value; AT-194 to AT-198 mandatory, AT-199 recommended (D-114) |
```

**CH-630** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24); N-1. Reason: Contradiction with D-104 corrected

Old:

```text
Use of a lower module through a higher one is also permitted. Each module owns its tables. A test in the build refuses forbidden use (NFR-MAINT-003). Status: `APPROVED` (D-34).
```

New:

```text
Only approved direct dependencies are permitted; using the API of a module through a transitive dependency is forbidden; no module reaches the `internal` package of another; each dependency is checked by ArchUnit (D-104, D-108, D-112). Approved after the graph above: identity → audit (D-107); arrows to `platform.api` only per approved module (D-108). Each module owns its tables. Status: modules `APPROVED` (D-34); rules `APPROVED` or `APPROVED WITH CONDITIONS` (register §1.9, §1.10). Earlier sentence, replaced: "Use of a lower module through a higher one is also permitted."
```

**CH-631** — `implementation/PHASE_04_M1_PARTS_1_5_READINESS_REPORT.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24); N-2b. Reason: Historic report marked, not rewritten

Old:

```text
| Scope | All values checked at the start; secrets only from files or environment; a missing or wrong value prevents the start and names the key, never the value |
```

New:

```text
| Scope | All values checked at the start; secrets only from files or environment; a missing or wrong value prevents the start and names the key, never the value. **Note (2026-12-24):** "or environment" is superseded by D-105 and D-113 (files only); the text is kept as history. |
```

**CH-632** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: Unclear wording of CH-623 corrected

Old:

```text
`SECURITY_ARCHITECTURE.md` §6.2 (pointer pending, §2 of this register); ACCEPTANCE_TESTS §4
```

New:

```text
`SECURITY_ARCHITECTURE.md` §6.2 is **not** updated in this step (not among the documents the instruction permitted); ACCEPTANCE_TESTS §4; readiness plan §1
```

**CH-633** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Source: Instruction "Final M1 Decisions & Part 1 Readiness Closure" (2026-12-24). Reason: Readiness after D-107 to D-114

Old:

```text
## 7. State of the points checked
```

New:

```text
## 7b. Update after D-107 to D-114 (2026-12-24)

| Part | Status | Remaining before building |
|---|---|---|
| 1 | `CONDITIONALLY READY` | Java namespace `<base>` (D-112, `OPEN`); archive of D-103 made and checked on independent storage; explicit authorization to build. D-10 covers parts 1 to 5 with conditions, but it is **not** a present authorization. |
| 2 | `CONDITIONALLY READY` after part 1 | As part 1; part 1 built; steps of AT-194 to AT-198 written (D-114) |
| 3 to 5 | Unchanged (§7a) | ADR-005 core (D-98); AT-193 specification |

U-1 to U-6 decided (D-107 to D-112); N-1, N-2, N-2b corrected (CH-629 to CH-631); D-113 permissions decided. No test has run.

## 7. State of the points checked
```

## 19. Part 17: eighth answer — namespace, M1 links, D-113 in the security text, N-1 and N-2 cleaned

Added on 2026-12-24. 12 changes, CH-634 to CH-645. Source: Instruction "Final Decision Closure" (2026-12-24). Nothing is final. D-103 stays open.

**CH-634** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: D-108: arrows of M1 approved

Old:

```text
Which modules get an arrow to `platform.api` is approved per module; `audit → platform` exists; the others are decided before the module first needs it (part 7 at the latest) |
```

New:

```text
**Eighth answer (2026-12-24):** every module has a direct dependency on `platform.api`, only as far as it needs it; approved for M1: identity, organization, audit → `platform.api`; device, enrollment, policy → `platform.api` when they are built. Earlier condition: arrows approved per module before first use |
```

**CH-635** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: D-112: namespace given

Old:

```text
| 1 onward | ADR-001; readiness plan §2 | `APPROVED WITH CONDITIONS` (namespace) |
```

New:

```text
| 1 onward | ADR-001; readiness plan §2; `BACKEND_ARCHITECTURE.md` §9 | `APPROVED` (eighth answer, 2026-12-24: Java namespace **`uz.classguard`**, e.g. `uz.classguard.identity.api`, `uz.classguard.identity.internal`; earlier `APPROVED WITH CONDITIONS` with the namespace open) |
```

**CH-636** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: D-113 pointer

Old:

```text
`SECURITY_ARCHITECTURE.md` §6.2 is **not** updated in this step (not among the documents the instruction permitted)
```

New:

```text
`SECURITY_ARCHITECTURE.md` §6.2 (entered in the eighth answer)
```

**CH-637** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: Open points updated

Old:

```text
**Open in this answer:** the Java namespace (D-112); the arrows to `platform.api` per module (D-108); D-103 (backup) unchanged: storage, executor, encryption and key custody, content, permission to create.
```

New:

```text
**Open in this answer:** the Java namespace (D-112); the arrows to `platform.api` per module (D-108); D-103 (backup) unchanged: storage, executor, encryption and key custody, content, permission to create. **Eighth answer (2026-12-24):** namespace `uz.classguard` and the M1 arrows to `platform.api` decided; D-103 stays open and remains the condition "archive before the first building".
```

**CH-638** — `architecture/ARCHITECTURE_DECISION_RECORDS.md`. Reason: ADR-001: namespace and M1 links

Old:

```text
Java namespace `OPEN`). The status of the record is unchanged.
```

New:

```text
Java namespace `uz.classguard`, eighth answer). M1 links: identity → organization, identity → audit, organization → audit, and identity, organization, audit → `platform.api`. The status of the record is unchanged.
```

**CH-639** — `architecture/BACKEND_ARCHITECTURE.md`. Reason: Graph and rules after D-107 to D-112; old contradicting sentence removed (N-1)

Old:

```text
    device --> audit
    audit --> platform
```

Use of a lower module through a higher one is also permitted (earlier sentence; **restricted by D-104**: no use of a module's API through a transitive dependency). An arrow in the other direction is an error, and a test in the build refuses it (NFR-MAINT-003). **For D-82:** this graph is the proposed list of permitted links (`PROPOSED`); it must be confirmed before the module check of part 1. **D-104:** only the arrows drawn are permitted, as direct dependencies; the sentence above does **not** permit use through a transitive dependency. Links that seem to be needed but are not drawn wait for the Product Owner (`docs/implementation/PHASE_04_M1_FINAL_DECISIONS_AND_BACKUP_GATE.md` §2).
```

New:

```text
    device --> audit
    identity --> audit
    identity --> platform
    organization --> platform
    audit --> platform
```

**Rules (D-104, D-107 to D-112):**

- Only the arrows drawn are permitted, as direct dependencies. Using the API of a module through a transitive dependency is forbidden.
- No module reaches the `internal` package of another; an arrow always points to the `api` package (`platform` means `platform.api`).
- Platform holds only technical basis and common technical contracts, and imports no business module (D-109).
- Every arrow, and every forbidden link, is checked by ArchUnit (NFR-MAINT-003).
- An arrow in the other direction is an error.
- device, enrollment, policy → `platform.api` are added when these modules are built (D-108). enrollment → audit and policy → audit are `DEFERRED` (D-110). The node "tasks and releases (later)" is outside M1 and outside D-34 (D-111).
```

**CH-640** — `architecture/BACKEND_ARCHITECTURE.md`. Reason: Package layout (D-112)

Old:

```text
| `server` | Java program: one Gradle build; one package for each module of §2 |
```

New:

```text
| `server` | Java program: one Gradle project without subprojects; one package for each module of §2, with `uz.classguard.<module>.api` and `uz.classguard.<module>.internal` (D-112), for example `uz.classguard.platform.api`, `uz.classguard.identity.internal`; start class in `uz.classguard` |
```

**CH-641** — `architecture/SECURITY_ARCHITECTURE.md`. Reason: D-113 entered

Old:

```text
for another image or runtime it is tried again. |
```

New:

```text
for another image or runtime it is tried again. |
| Start checks of secret files (`APPROVED`, D-113) | For the server and Liquibase: the start is refused if the file, or its directory, gives any right to group or others; if the owner of the file is not the user that runs the program; or if the file or directory is reached through a symlink. No exception for root. Delivery into the PostgreSQL container is outside this rule and is decided with part 3. Not built; no test has run (AT-196). |
```

**CH-642** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Reason: Graph: identity → audit (D-107), arrows to platform.api (D-108)

Old:

```text
    device --> audit
    audit --> platform
```
```

New:

```text
    device --> audit
    identity --> audit
    identity --> platform
    organization --> platform
    audit --> platform
```
```

**CH-643** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Reason: N-1: old contradicting text removed (kept in CH-630 and here)

Old:

```text
 Earlier sentence, replaced: "Use of a lower module through a higher one is also permitted."
```

New:

```text
(removed)
```

**CH-644** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Reason: N-2: old text removed (kept in CH-629 and here)

Old:

```text
. Earlier text: "secrets only from files or environment"
```

New:

```text
(removed)
```

**CH-645** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Reason: Part 1 readiness

Old:

```text
| 1 | `CONDITIONALLY READY` | Java namespace `<base>` (D-112, `OPEN`); archive of D-103 made and checked on independent storage; explicit authorization to build. D-10 covers parts 1 to 5 with conditions, but it is **not** a present authorization. |
```

New:

```text
| 1 | `CONDITIONALLY READY` | Archive of D-103 made and checked on independent storage. **Update (eighth answer):** namespace `uz.classguard` decided (D-112); M1 links decided (D-108); the Product Owner authorized part 1 under the condition that all gates are met; D-103 is not met, so no code was started. |
```

## 20. Part 18: D-103 changed before M1 part 1

Added on 2026-12-24. 1 change, CH-646.

**CH-646** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Source: instruction "M1 Backend Implementation, Part 1: Backend Foundation" §3. Reason: the Product Owner removed the external-medium requirement as a blocker of the start of M1.

Old:

```text
| D-103 | AQ-6 encrypted archive | D-97 | The archive is made before the first building starts; responsible: the owner and developer; it is carried out by an AI agent only with a separate permission; stored outside the repository; the key never in the repository | No archive, key, or destination in this step | Documents | D-97 | `APPROVED WITH CONDITIONS` |
```

New:

```text
| D-103 | AQ-6 encrypted archive | D-97 | The archive is made before the first building starts; responsible: the owner and developer; it is carried out by an AI agent only with a separate permission; stored outside the repository; the key never in the repository. **Changed by the Product Owner on 2026-12-24 (instruction "M1 Backend Implementation, Part 1"):** connecting an external HDD, SSD, or USB device is **not** required to start M1; the archive is no longer a blocker of the start of building. GitHub is not declared a disaster recovery system; the backup and restore requirements of PostgreSQL (NFR-REL-002) are unchanged | No archive, key, or destination in this step. Remote `origin` (GitHub) exists; nothing is pushed; the work exists only on this computer (risk recorded) | Documents | D-97 | `APPROVED WITH CONDITIONS` (blocker of the start removed by the Product Owner) |
```

## 21. Part 19: M1 part 1 built

Added on 2026-12-24. 2 changes, CH-647 to CH-648. Source: Instruction "M1 Backend Implementation, Part 1: Backend Foundation" (2026-12-24).

**CH-647** — `architecture/SECURITY_ARCHITECTURE.md`. Reason: Tool actually used in part 1

Old:

```text
| Limits | Never a production authority; the key never in the repository (D-79). The tool (`keytool` of the Java runtime) is an assumption. |
```

New:

```text
| Limits | Never a production authority; the key never in the repository (D-79). The tool (`keytool` of the Java runtime) was an assumption; **part 1 uses `openssl`** (`server/scripts/run-local.sh`, test helper `TestMaterial`), because Spring reads PEM files without a keystore password. The key of the test authority is deleted right after signing. |
```

**CH-648** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Reason: Result of part 1

Old:

```text
## 7. State of the points checked
```

New:

```text
## 7c. M1 part 1 built (2026-12-24)

Built after the Product Owner removed the external-medium condition of D-103 (CH-646). **Not reviewed by the Product Owner yet.**

| Item | Result |
|---|---|
| Code | `server/`: one Gradle project (wrapper 9.9.4 with checksum), Spring Boot 4.2.1, packages `uz.classguard.<module>.api` and `.internal` for platform, identity, organization, audit (D-112). No business logic. |
| Configuration and secret files | Checked before the web server exists (D-105, D-113); secrets as values refused (AT-197). This is part 2 content, built together with part 1. |
| Local database | `database/compose.yaml` (PostgreSQL 18.7 only, D-81); **not started**; no role, schema, or migration (part 3 stays blocked by D-98). Liquibase not added (D-94: never at server start; part 4). |
| Tests | 69 run on 2026-12-24 with `./gradlew test`, 69 passed, 0 skipped. AT-080 only in part (TLS 1.2 and 1.3, no plain answer, test authority per run; TLS 1.0 and 1.1 not tried). AT-086 only the module part. AT-194 to AT-198 have tests in code; their rows in ACCEPTANCE_TESTS are still not written (D-114). |
| Not added | Spring Security, Testcontainers, JDBC driver, Liquibase: no part 1 or 2 code needs them yet. |

## 7. State of the points checked
```

## 22. Part 20: review of M1 part 1

Added on 2026-12-24. 1 change, CH-649. Source: Instruction "M1 Part 1 review and acceptance" (2026-12-24).

**CH-649** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Reason: results of the review of part 1.

Old:

```text
## 7. State of the points checked
```

New:

```text
## 7d. Review of M1 part 1 (2026-12-24)

| Item | Result |
|---|---|
| Tests | 83 run with `./gradlew cleanTest build` in one process: 83 passed, 0 skipped (69 earlier, 14 added; the 8 earlier fixture tests were replaced by 10 rule-specific ones) |
| AT-080 | TLS 1.0 and 1.1 refused, TLS 1.2 and 1.3 work, checked with openssl as an outside client; a control proves that this openssl can still offer TLS 1.0 and 1.1. **Open for the Product Owner:** a plain HTTP request on the HTTPS port gets the fixed plaintext answer `HTTP/1.1 400` of Tomcat ("requires TLS"); nothing is served and nothing is redirected. Whether this meets "no plain interface" (NFR-SEC-001) is not decided here. |
| Corrected | (1) The owner check used `user.name`, which `-Duser.name` can change; it now compares the numeric owner with the user id of the process (`/proc/self`) and refuses if that cannot be read. (2) The secret guard refused the path variable `CLASSGUARD_SECRETS_DIR` (found in a real run); names ending in `-dir`, `-directory`, `-path` are now treated as paths. |
| Local runner | Run for real with fake random secrets (removed afterwards): Ubuntu OpenJDK 21, port only on 127.0.0.1:8443, certificate checked against the test authority of the run, no secret in process arguments, environment, or log; stop with Ctrl+C (exit 130) and with SIGTERM removes the TLS directory and leaves no process; unsafe file or directory modes and a missing secret directory refuse the start with exit 1. |

## 7. State of the points checked
```

## 23. Part 21: D-115 and acceptance of M1 part 1

Added on 2026-12-24. 4 changes, CH-650 to CH-653. Source: Product Owner decision on AT-080 (2026-12-24).

**CH-650** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: Status row

Old:

```text
D-107 to D-114 (seventh answer, §1.10): U-1 to U-6, permissions of secret files, tests of part 2, not final.
```

New:

```text
D-107 to D-114 (seventh answer, §1.10): U-1 to U-6, permissions of secret files, tests of part 2, not final. D-115 (eighth answer, §1.11): answer to plain HTTP on the HTTPS port, not final.
```

**CH-651** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: D-115 entered

Old:

```text
## 2. Not decided
```

New:

```text
### 1.11 Ninth answer: AT-080 and plain HTTP

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-115 | Plain HTTP request on the HTTPS port | AT-080 result of M1 part 1 (`PHASE_04_M1_FINAL_READINESS_REPORT.md` §7d) | The fixed answer `HTTP/1.1 400` of Tomcat ("requires TLS") to a plain HTTP request on the HTTPS port is **accepted**. Reasons: no separate plain HTTP listener is opened; the server works only over HTTPS on 127.0.0.1 or ::1; TLS 1.0 and 1.1 are refused, TLS 1.2 and 1.3 work; the plain request is not performed; no redirect and no unprotected API answer is given; the answer states that HTTPS is required | Valid for the local M1 server; a change of the server, the address rules, or the hosting (D-35) needs a new check | M1 | NFR-SEC-001; D-91; AT-080 | `APPROVED` |

## 2. Not decided
```

**CH-652** — `requirements/ACCEPTANCE_TESTS.md`. Reason: AT-080 result; AT-086 scope

Old:

```text
The permission rule of D-113 belongs to AT-196. **The IDs are not reserved, and no steps or expected results are written yet;** the rows are written with part 2. No test has run.
```

New:

```text
The permission rule of D-113 belongs to AT-196. **The IDs are not reserved, and no steps or expected results are written yet;** the rows are written with part 2. No test has run.

**Results of M1 part 1 (2026-12-24).** **AT-080: `ACCEPTED`** for the local M1 server. Run with openssl as an outside client (`TlsProtocolTest`): TLS 1.0 and 1.1 refused (a control proved the client can offer them), TLS 1.2 and 1.3 work; no plain listener; a plain HTTP request on the HTTPS port is not performed and gets the fixed answer `HTTP/1.1 400` of Tomcat, accepted by D-115. **AT-086: module part only**: every kind of forbidden module link is refused (`ArchitectureTest`, `ModuleRulesFixtureTest`); the rest (failing test, secret, weak dependency blocked) is planned for part 9 ("AT-086 (local)") and CI for M2 (D-45, D-87).
```

**CH-653** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Reason: Final status of part 1

Old:

```text
## 7. State of the points checked
```

New:

```text
## 7e. M1 part 1: final status (2026-12-24)

**M1 part 1: `ACCEPTED`** (Product Owner decision D-115 resolved the last condition). Part 2 and later parts are **not** started; each needs a separate permission.

| Criterion (readiness plan §1, part 1) | Result |
|---|---|
| Starts and stops cleanly | Met: `ServerStartupTest`; real run of `server/scripts/run-local.sh`, stop with Ctrl+C and SIGTERM (§7d) |
| AT-080 | `ACCEPTED` (D-115) |
| AT-086 (part) | Module part met. The rest belongs to part 9 ("AT-086 (local)") and to CI in M2 (D-45, D-87); it does not block part 1 |
| List of permitted module links (D-82) | Written (D-104, D-107 to D-112) and checked by ArchUnit |
| TLS with a local test authority (D-79, D-90, D-91) | Met: new authority per run, outside the repository, key deleted after signing, no plain port |

**NFR-SEC-001 ("All traffic uses TLS 1.2 or later. Plain HTTP is not served … In M1 no plain port exists at all, and there is no fallback to HTTP"):** met. Only one listener exists, and it is TLS; TLS 1.0 and 1.1 are refused; the plain request on the TLS port is not served, only refused with the fixed 400 (D-115); no redirect, no fallback. The text of NFR-SEC-001 is unchanged.

**Remaining, not blockers of part 1:** rest of AT-086 (part 9, M2); identity, organization, audit are still empty, so their module rules have nothing to check yet; parts 3 to 5 still need the ADR-005 core (D-98) and the AT-193 specification; nothing is committed or pushed, so the work exists only on this computer.

## 7. State of the points checked
```

## 24. Part 22: acceptance audit of M1 part 2

Added on 2026-12-24. 3 changes, CH-654 to CH-656. Source: Instruction "M1 Part 2 Acceptance Audit" (2026-12-24). Part 2 is not marked `ACCEPTED`; that is the decision of the Product Owner.

**CH-654** — `requirements/ACCEPTANCE_TESTS.md`. Reason: Rows of AT-194 to AT-199 written with part 2 (D-114), with real results

Old:

```text
| AT-193 | FR-AUD-004/11 | On PostgreSQL 18.7, run every NOT VERIFIED point of `DATABASE_ARCHITECTURE.md` §3.2 as an experiment. | Each point has a recorded result; the design is changed where a point fails. | D-72, D-92, D-99 (in a separate temporary PostgreSQL instance) | M1 part 3 |
```

New:

```text
| AT-193 | FR-AUD-004/11 | On PostgreSQL 18.7, run every NOT VERIFIED point of `DATABASE_ARCHITECTURE.md` §3.2 as an experiment. | Each point has a recorded result; the design is changed where a point fails. | D-72, D-92, D-99 (in a separate temporary PostgreSQL instance) | M1 part 3 |
| AT-194 | M1 part 2 (D-33, D-114) | Start without each required value, and with a blank value. | Start refused; the message names only the key (`<key>: missing`); no default replaces a missing value. **PASS** 2026-12-24 (`ConfigurationValidatorTest`, `ServerStartupTest`). |
| AT-195 | M1 part 2 (D-114) | Start with wrong address, port, JDBC address (also with a password inside), account name; both accounts with the same name. | Each refused with key and reason; no value and no secret in the message; the server does not start. **PASS** 2026-12-24 (`ConfigurationValidatorTest`). |
| AT-196 | D-105, D-113, D-114 | Read secrets from files; try a missing, empty, too large, unreadable, non-UTF-8 file; rights for group or others on file or directory; a symbolic link on the file, the directory, or higher up; a path with `..`; another owner; unknown process user; one file for both accounts (also through a hard link). | Only a safe file of the process user is read; every other case is refused with key and reason. **PASS** 2026-12-24 (`SecretFilePolicyTest`, `ConfigurationValidatorTest`). |
| AT-197 | D-105, D-114 | Offer a secret as an environment variable, a command argument, a JVM system property, `spring.application.json`, and an additional configuration file. | Start refused; the key is named, the value is not; path names such as `CLASSGUARD_SECRETS_DIR` are accepted. **PASS** 2026-12-24 (`SecretPropertyGuardTest`, `Part2StartupTest`, `ServerStartupTest`). |
| AT-198 | D-105, D-114 | Search logs, start exceptions, validation errors, `--debug` and TRACE output, test reports, and (local run) process arguments and environment for the fake random secrets. | No match. **PASS** 2026-12-24 (`Part2StartupTest`, `ServerStartupTest`; local run of part 1 review). |
| AT-199 | NFR-SEC-003 (D-114: recommended, not mandatory) | Replace a secret file and read it again. | The new value is read without a new build. **OPTIONAL.** Reading after replacement **PASS** (`SecretFilePolicyTest`); its effect on a database connection is **NOT VERIFIED** (no connection before part 3); coverage compared with AT-081 later.
```

**CH-655** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Reason: Result of part 2 audit

Old:

```text
| A missing or wrong value prevents the start and names the key, never the value; AT-194 to AT-198 mandatory, AT-199 recommended (D-114) |
```

New:

```text
| A missing or wrong value prevents the start and names the key, never the value; AT-194 to AT-198 mandatory, AT-199 recommended (D-114). **Audit 2026-12-24:** AT-194 to AT-198 PASS, AT-199 OPTIONAL; acceptance by the Product Owner pending (`PHASE_04_M1_FINAL_READINESS_REPORT.md` §7f) |
```

**CH-656** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Reason: Audit of part 2

Old:

```text
## 7. State of the points checked
```

New:

```text
## 7f. Acceptance audit of M1 part 2 (2026-12-24)

**Audit result: all mandatory tests PASS. Status of part 2: acceptance by the Product Owner pending** (this audit does not set `ACCEPTED`). Part 3 is not started.

| Test | Result |
|---|---|
| AT-194 | PASS |
| AT-195 | PASS |
| AT-196 | PASS |
| AT-197 | PASS |
| AT-198 | PASS |
| AT-199 | OPTIONAL; reading after replacement PASS; effect on a connection NOT VERIFIED |

Evidence: `./gradlew cleanTest build` once, in one process: **95 tests, 95 passed, 0 failed, 0 skipped**; build successful.

**Finding and correction:** one secret file could serve both database accounts through a hard link: the files were compared by path. Now they are compared with `Files.isSameFile`, which uses device and inode, and the start is refused (regression test `applicationAndMigrationMayNotShareOneFileThroughAHardLink`). Severity: low (local only; against D-105 "one secret file per account").

**Not blockers of part 2, recorded:**

- Delivery of the secrets to the database connection (part 3) and to Liquibase (part 4) stays NOT VERIFIED until they exist.
- `spring.datasource.url` is not checked yet, because no data source exists; part 3 must check it as the own keys are checked (no credentials inside).
- Two files with the same content cannot be told apart.
- Only two non-secret defaults exist: `127.0.0.1` and `8443`.

## 7. State of the points checked
```

## 25. Part 23: decision package of M1 part 3

Added on 2026-12-24. 4 changes, CH-657 to CH-660. Source: Instruction "M1 Part 3 — Comprehensive Readiness, ADR-005 and AT-193 Decision Package" (2026-12-24). No decision was taken; no status was changed to `APPROVED`, `FINAL`, or `ACCEPTED`.

**CH-657** — `implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md` created. Reason: decision package for D-98, AT-193 and part 3 (deliverables 1 to 13), checked by an independent reviewer and corrected (26 points).

**CH-658** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: Pointer to the open decisions of part 3; no decision taken

Old:

```text
| D-75 | F-6: exact behavior of F1 in M1 | First proposal not approved; version 2 in `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 | Before M1 part 8 | Was `REVISE`; version 2 answered with conditions (§1.5) |
```

New:

```text
| D-75 | F-6: exact behavior of F1 in M1 | First proposal not approved; version 2 in `docs/implementation/PHASE_04_F_DECISIONS_AND_CORRECTIONS_REPORT.md` §3 | Before M1 part 8 | Was `REVISE`; version 2 answered with conditions (§1.5) |
| P3-0 to P3-13 | M1 part 3: ADR-005 core variant (D-98), AT-193 specification, connection tests, server account only, dependencies, test instances, passwords into PostgreSQL, TLS of the database connection, system users, B-STORE contract | `docs/implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md` §14.4; recommendation for D-98: variant B | Before M1 part 3 | `READY FOR PRODUCT OWNER DECISION` |
```

**CH-659** — `requirements/ACCEPTANCE_TESTS.md`. Reason: AT-193 specification proposed; row text unchanged

Old:

```text
| AT-199 | NFR-SEC-003 (D-114: recommended, not mandatory) | Replace a secret file and read it again. | The new value is read without a new build. **OPTIONAL.** Reading after replacement **PASS** (`SecretFilePolicyTest`); its effect on a database connection is **NOT VERIFIED** (no connection before part 3); coverage compared with AT-081 later.
```

New:

```text
| AT-199 | NFR-SEC-003 (D-114: recommended, not mandatory) | Replace a secret file and read it again. | The new value is read without a new build. **OPTIONAL.** Reading after replacement **PASS** (`SecretFilePolicyTest`); its effect on a database connection is **NOT VERIFIED** (no connection before part 3); coverage compared with AT-081 later.

**AT-193 specification (2026-12-24): `PROPOSED`, not final** (`docs/implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md` §11). Results per point: `CONFIRMED`, `REFUTED`, or `NOT RUN`; AT-193 PASS only when every mandatory point has a result with evidence and the clean-up passed. Proposal: the row also names NV-8 to NV-10 (now only in `DATABASE_ARCHITECTURE.md` §3.3). Connection tests of part 3, AT-200 to AT-205, are proposed in §12 of the package; **the IDs are not reserved**. No test has run.
```

**CH-660** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Reason: Readiness of part 3

Old:

```text
## 7. State of the points checked
```

New:

```text
## 7g. Decision package for M1 part 3 (2026-12-24)

**Status: `READY FOR PRODUCT OWNER DECISION`.** Package: `docs/implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`. Nothing was built, started or tried; part 3 is not started.

| Topic | Result |
|---|---|
| Part 2 | The instruction states `ACCEPTED`; §7f records "pending"; no decision ID yet (P3-0) |
| ADR-005 core (D-98) | Still `PROPOSED`. Recommendation: variant B, approval with corrections A5-1 to A5-3 and A5-7. A5-4 (the server reads the migration secret) is decided separately (P3-3, P3-11) |
| AT-193 | Full specification written (§11), `PROPOSED`. In the repository AT-193 is the NV experiment, not a connection test (C-2) |
| Connection tests | AT-200 to AT-205 proposed (§12), IDs not reserved |
| Facts | PostgreSQL 18.7 is current, supported until 2030-11-14; image `postgres:18.7` **not present** on this computer; HikariCP 7.1.0 in the BOM, not named in readiness §3 |
| Contradictions | C-1 to C-12 (§13.2), none hidden |
| Independent review | Separate reviewer: 26 points (4 high, 17 medium, 5 low), all corrected in the package (§14.6); no status set without authority |
| Backup (D-103) | No blocker of part 3; NFR-REL-002 unchanged; effects listed (§13.3) |
| Blocked | Part 3 code until D-98, P3-0 to P3-13 and the separate permission to start; part 7 until the AT-193 results |

## 7. State of the points checked
```

## 26. Part 24: final decision resolution of M1 part 3

Added on 2026-12-24. 9 changes, CH-661 to CH-669. Source: Instruction "M1 Part 3 — Final Decision Resolution, Contradiction Audit and Implementation Authorization Preparation" (2026-12-24). Only D-116 (explicit decision of the Product Owner) is entered as a decision; nothing else is `APPROVED`.

**CH-661** — `implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`: Part B added (§B1 to §B20). Reason: second round: contradiction audit, decisions, specifications, second independent review.

**CH-662** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: C-13: the status row named the wrong answer (error of CH-650); D-116 added

Old:

```text
D-115 (eighth answer, §1.11): answer to plain HTTP on the HTTPS port, not final.
```

New:

```text
D-115 (ninth answer, §1.11): answer to plain HTTP on the HTTPS port, not final. D-116 (tenth answer, §1.12): acceptance of M1 part 2.
```

**CH-663** — `architecture/PRODUCT_OWNER_DECISION_REGISTER.md`. Reason: D-116 entered: explicit decision of the Product Owner

Old:

```text
## 2. Not decided
```

New:

```text
### 1.12 Tenth answer: acceptance of M1 part 2

| ID | Title | Basis | Decision | Conditions | Scope | Related | Status |
|---|---|---|---|---|---|---|---|
| D-116 | Acceptance of M1 part 2 (P3-0) | Product Owner, instructions of 2026-12-24: "M1 Part 3 — Comprehensive Readiness …" §1 ("M1 Part 2: ACCEPTED") and "M1 Part 3 — Final Decision Resolution …" §2 ("Men Part 2 ni ACCEPTED deb aniq e'lon qilganman"). Evidence: `./gradlew cleanTest build` 95 tests, 95 PASS, 0 skipped; AT-194 to AT-198 PASS; AT-199 OPTIONAL; hard-link weakness corrected with a regression test (`docs/implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md` §7f) | M1 part 2 (configuration and secret checks) is **accepted** | A later change of part 2 code (for example P3-3) is a new decision with its own regression tests and does not reopen this one | M1 part 2 | D-105, D-113, D-114; `ACCEPTANCE_TESTS.md` §4 | `APPROVED` |

## 2. Not decided
```

**CH-664** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md`. Reason: Part 2 accepted (D-116)

Old:

```text
acceptance by the Product Owner pending (`PHASE_04_M1_FINAL_READINESS_REPORT.md` §7f)
```

New:

```text
**accepted by the Product Owner (D-116, 2026-12-24)**; earlier text: "acceptance by the Product Owner pending" (`PHASE_04_M1_FINAL_READINESS_REPORT.md` §7f, §7h)
```

**CH-665** — `implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`. Reason: Pointer to the valid version

Old:

```text
### 14.4 Decisions for the Product Owner
```

New:

```text
### 14.4 Decisions for the Product Owner

**Superseded by §B19 (Part B).** Kept as history.
```

**CH-666** — `implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`. Reason: Pointer to the valid version

Old:

```text
### 14.2 Acceptance criteria of part 3 (proposal)
```

New:

```text
### 14.2 Acceptance criteria of part 3 (proposal)

**Superseded by §B16 (Part B).** Kept as history.
```

**CH-667** — `implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`. Reason: Pointer to the valid version

Old:

```text
## 12. Connection tests of part 3 (proposal; IDs not reserved)
```

New:

```text
## 12. Connection tests of part 3 (proposal; IDs not reserved)

**Superseded by §B17.3 (Part B): AT-204 is now mandatory at storage level.** Kept as history.
```

**CH-668** — `implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`. Reason: Result of the second review

Old:

```text
## B20. Second independent review

See `PHASE_04_M1_FINAL_READINESS_REPORT.md` §7h.
```

New:

```text
## B20. Second independent review

A second independent reviewer (separate agent, read only, told not to take over the recommendations of round 1) checked Part B against the sources and the code.

It found 18 points: 4 high, 9 medium, 5 low.

**High**

- D-116, C-13 and §7h were described before they were written. They were written in the same round.
- NV-6 lacked the membership of `cgt_migr` and a password, and tested only the mitigated pattern.
- Docker rights are root-equivalent, so a taken-over developer process can become superuser (C-19).
- The basis of the TLS exception was wrong: a fake server can ask for the plain password.

**Medium**

- What PM-A needs in part 3.
- Read rights of retention and operator command (C-17).
- The migration membership is given early, and ADR-005 core §2.4 conflicts with it (C-18).
- B-STORE enforcement and the context of the connection.
- Error mapping.
- Relaxed binding in the guard.
- How P-A runs.
- Part A sections without pointers.
- Proof that a part is empty under forced rules (NV-11).

**Low**

- Test hazards.
- Start time.
- Detail of the tests.
- Paths of C-9.
- Wording.

All points are corrected in §B21 and in the sections named there. Open points stay open for the Product Owner (C-17, C-18, C-19, P3-14 to P3-17).

The reviewer confirmed:

- the SQL of NV-1, NV-2, NV-3, NV-4, NV-5, NV-8, NV-9 and NV-10;
- the `PUBLIC` model with both levels of `REVOKE`;
- that the Spring guard does not break the auto-configuration;
- that Liquibase stays out of the server class path in part 3;
- that D-103 is respected;
- the part bounds;
- the timing relations;
- that no status was set without authority, except D-116.

Result: `PHASE_04_M1_FINAL_READINESS_REPORT.md` §7h.
```

**CH-669** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md`. Reason: Final resolution of part 3

Old:

```text
## 7. State of the points checked
```

New:

```text
## 7h. M1 part 3: final decision resolution (2026-12-24)

**Part 2: `ACCEPTED`** (D-116, explicit decision of the Product Owner).

**Part 3: `READY FOR PRODUCT OWNER DECISION`; implementation `BLOCKED`** until D-98, P3-1 to P3-14 and the separate permission to start. Package: `docs/implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`, Part B (valid where it differs from Part A).

| Topic | Result |
|---|---|
| Contradictions | C-1 to C-16. Closed with evidence:<br>• C-1 (D-116);<br>• C-12 (package corrected);<br>• C-13 (register corrected).<br>The others are open for a decision, a later part, or a correction (§B3) |
| ADR-005 core (D-98) | `PROPOSED`; recommendation B, confirmed by the second check (§B4) |
| AT-193 | Specification with SQL (§B17.2), `PROPOSED`; every point `NOT RUN` |
| Connection tests | AT-200 to AT-204 mandatory; AT-205 optional; IDs not reserved |
| Second independent review | §B20 |
| Nothing run | No image, container, database, role, migration, dependency, or code |

## 7. State of the points checked
```

**CH-670** — `implementation/PHASE_04_M1_FINAL_READINESS_REPORT.md` §7h. Reason: P3-15 to P3-17 added by the second review (§B21).

Old:

```text
until D-98, P3-1 to P3-14 and the separate permission to start. Package:
```

New:

```text
until D-98, P3-1 to P3-17 (P3-15 to P3-17 from §B21) and the separate permission to start. Package:
```

## 27. Part 25: security closure of M1 part 3 (Part C of the package)

Added on 2026-12-24. 3 changes, CH-671 to CH-673. Source: instruction "M1 Part 3 — Security Closure, Final Architecture Validation and Implementation Gate" (2026-12-24). No decision taken. The planned third independent review was not run: the next instruction (implementation of part 3) replaced the round.

**CH-671** — `implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md`: Part C added (§C1 to §C12). Reason: Docker boundary (C-19), fake database and TLS (P3-7 recommendation changed from C to A), OS user matrix, D-98 consistency (C-20, C-21 new), AT-193 readiness with NV-11, decision matrix and gate.

**CH-672** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md` §3. Reason: C-7 (HikariCP version from the BOM)

Old:

```text
| Libraries | Versions set by Spring Boot 4.2.1: Spring Security 7.2.1, Tomcat 11.0.30, Liquibase 5.0.5, PostgreSQL driver 42.7.15, JUnit 6.1.3, Testcontainers 2.0.5 |
```

New:

```text
| Libraries | Versions set by Spring Boot 4.2.1: Spring Security 7.2.1, Tomcat 11.0.30, Liquibase 5.0.5, PostgreSQL driver 42.7.15, HikariCP 7.1.0 (connection pool of `spring-boot-starter-jdbc`; read in the BOM on 2026-12-24; its use needs P3-4), JUnit 6.1.3, Testcontainers 2.0.5 |
```

**CH-673** — `implementation/PHASE_04_IMPLEMENTATION_READINESS.md` §3. Reason: C-16 (state of ADR-006 per D-85)

Old:

```text
- Database access uses plain SQL through Spring instead of an object mapper. Row rules and relations with the organization stay visible. `PROPOSED`
```

New:

```text
- Database access uses plain SQL through Spring instead of an object mapper. Row rules and relations with the organization stay visible. ADR-006 `APPROVED WITH CONDITIONS` (D-85), not final; earlier text: `PROPOSED`
```
