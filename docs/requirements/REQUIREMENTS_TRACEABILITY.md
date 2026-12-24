# ClassGuard — Requirements Traceability (MVP)

| Field | Value |
|---|---|
| Version | 1.2-draft, 2026-12-24; created again after D-02 and D-36 to D-66 (K-1 to K-5, K-12 to K-17); corrected by hand for E-1, D-70 to D-77 |
| Direction | Capability → requirement → user story → acceptance criteria → test |

A criterion like `FR-IAM-001/1–3` is defined in `SRS.md` §3. Product criteria (AC) are in `MVP_DEFINITION.md` §3.

## 1. Functional requirements

| Capability | Requirement | Priority | User story | Criteria | Product criteria | Tests |
|---|---|---|---|---|---|---|
| CORE-01 Administration console | FR-IAM-001 | MUST | US-001 | FR-IAM-001/1–8 | AC-01.1 | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178, AT-181, AT-182 |
| CORE-01 Administration console | FR-ADM-001 | MUST | US-035 | FR-ADM-001/1–4 | — | AT-075, AT-076 |
| CORE-02 Device task delivery | FR-AGENT-006 | MUST | US-021 | FR-AGENT-006/1–5 | AC-12.6, AC-13.5 | AT-044, AT-045, AT-109 |
| CORE-07 Platform operations view | FR-AGENT-007 | MUST | US-022 | FR-AGENT-007/1–3 | AC-07.1 | AT-046 |
| CORE-07 Platform operations view | FR-ADM-004 | MUST | US-038 | FR-ADM-004/1–2 | AC-13.7 | AT-079 |
| CORE-10 Key and secret management | FR-AGENT-004 | MUST | US-019 | FR-AGENT-004/1–4 | — | AT-041, AT-103, AT-106 |
| CORE-10 Key and secret management | FR-AGENT-008 | MUST | US-023 | FR-AGENT-008/1–4 | AC-11.1, AC-11.2 | AT-047, AT-048, AT-109, AT-116 |
| IAM-01 Administrator accounts with MFA | FR-IAM-001 | MUST | US-001 | FR-IAM-001/1–8 | AC-01.1 | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178, AT-181, AT-182 |
| IAM-01 Administrator accounts with MFA | FR-IAM-002 | MUST | US-001 | FR-IAM-002/1–4 | AC-01.4 | AT-004, AT-005, AT-102 |
| IAM-01 Administrator accounts with MFA | FR-IAM-003 | MUST | US-002 | FR-IAM-003/1–8 | AC-01.2 | AT-006, AT-007, AT-008, AT-112, AT-113, AT-142, AT-149, AT-153 |
| IAM-01 Administrator accounts with MFA | FR-IAM-004 | MUST | US-003 | FR-IAM-004/1–5 | AC-01.3 | AT-007, AT-008, AT-157, AT-168, AT-182 |
| IAM-01 Administrator accounts with MFA | FR-IAM-008 | MUST | US-039 | FR-IAM-008/1–5 | — | AT-100, AT-147, AT-148, AT-159, AT-160 |
| IAM-01 Administrator accounts with MFA | FR-IAM-009 | MUST | US-005, US-040 | FR-IAM-009/1–6 | AC-01.7 | AT-008, AT-112 |
| IAM-02 Predefined roles with scope | FR-IAM-007 | MUST | US-006 | FR-IAM-007/1–3 | AC-02.2 | AT-011, AT-012 |
| IAM-02 Predefined roles with scope | FR-ORG-002 | MUST | US-008 | FR-ORG-002/1–4 | AC-02.1 | AT-015, AT-016, AT-114 |
| IAM-02 Predefined roles with scope | FR-ORG-003 | MUST | US-009 | FR-ORG-003/1–4 | AC-02.1, AC-02.3, AC-02.4 | AT-017, AT-018, AT-158, AT-166 |
| IAM-04 Step-up verification | FR-IAM-005 | MUST | US-004 | FR-IAM-005/1–3 | AC-01.5 | AT-009, AT-158, AT-167 |
| IAM-10 Administrator recovery and emergency access | FR-IAM-006 | MUST | US-005 | FR-IAM-006/1–5 | AC-01.6 | AT-010, AT-112 |
| IAM-10 Administrator recovery and emergency access | FR-IAM-008 | MUST | US-039 | FR-IAM-008/1–5 | — | AT-100, AT-147, AT-148, AT-159, AT-160 |
| IAM-10 Administrator recovery and emergency access | FR-IAM-009 | MUST | US-005, US-040 | FR-IAM-009/1–6 | AC-01.7 | AT-008, AT-112 |
| TEN-01 Tenant lifecycle and isolation | FR-ORG-001 | MUST | US-007 | FR-ORG-001/1–6 | AC-03.3 | AT-013, AT-014, AT-114, AT-145 |
| TEN-01 Tenant lifecycle and isolation | FR-ORG-004 | MUST | US-010 | FR-ORG-004/1–4 | AC-03.1, AC-03.2 | AT-019, AT-020, AT-107, AT-121 |
| TEN-02 Organization structure | FR-ORG-004 | MUST | US-010 | FR-ORG-004/1–4 | AC-03.1, AC-03.2 | AT-019, AT-020, AT-107, AT-121 |
| TEN-03 Device groups | FR-DEV-007 | MUST | US-018 | FR-DEV-007/1–3 | AC-09.1, AC-09.2 | AT-034 |
| TEN-04 Retention and privacy settings | FR-ORG-005 | MUST | US-011 | FR-ORG-005/1–2 | AC-03.4 | AT-021, AT-161, AT-177 |
| TEN-04 Retention and privacy settings | FR-INV-003 | MUST | US-024 | FR-INV-003/1–2 | AC-07.6 | AT-055 |
| DEV-01 Enrollment | FR-DEV-001 | MUST | US-012 | FR-DEV-001/1–3 | AC-05.1 | AT-022, AT-023 |
| DEV-01 Enrollment | FR-DEV-002 | MUST | US-013 | FR-DEV-002/1–5 | AC-05.2, AC-05.3, AC-05.4 | AT-023, AT-024, AT-025 |
| DEV-01 Enrollment | FR-DEV-003 | MUST | US-014 | FR-DEV-003/1–4 | AC-05.6 | AT-026, AT-027, AT-106 |
| DEV-02 Hardware and software inventory | FR-INV-001 | MUST | US-025 | FR-INV-001/1–4 | AC-07.1, AC-07.2, AC-07.4 | AT-052, AT-053 |
| DEV-03 Ownership classification | FR-DEV-006 | MUST | US-017 | FR-DEV-006/1–2 | AC-08.3 | AT-033 |
| DEV-03 Ownership classification | FR-INV-003 | MUST | US-024 | FR-INV-003/1–2 | AC-07.6 | AT-055 |
| DEV-04 Device record and timeline | FR-ADM-001 | MUST | US-035 | FR-ADM-001/1–4 | — | AT-075, AT-076 |
| DEV-04 Device record and timeline | FR-ADM-002 | MUST | US-036 | FR-ADM-002/1–3 | AC-07.4, AC-07.5 | AT-077 |
| DEV-05 Retirement and release | FR-DEV-004 | MUST | US-015 | FR-DEV-004/1–4 | AC-05.5 | AT-028, AT-029, AT-103, AT-158, AT-167 |
| DEV-05 Retirement and release | FR-DEV-005 | MUST | US-016 | FR-DEV-005/1–4 | AC-08.1, AC-08.2 | AT-030, AT-031, AT-032, AT-111 |
| DEV-05 Retirement and release | FR-AGENT-010 | MUST | US-016 | FR-AGENT-010/1–2 | AC-10.3 | AT-031, AT-050 |
| AGT-01 Signed agent packages | FR-AGENT-001 | MUST | US-013 | FR-AGENT-001/1–3 | AC-10.1, AC-10.2, AC-10.4 | AT-035, AT-036 |
| AGT-01 Signed agent packages | FR-AGENT-010 | MUST | US-016 | FR-AGENT-010/1–2 | AC-10.3 | AT-031, AT-050 |
| AGT-02 Device identity and protected communication | FR-DEV-002 | MUST | US-013 | FR-DEV-002/1–5 | AC-05.2, AC-05.3, AC-05.4 | AT-023, AT-024, AT-025 |
| AGT-02 Device identity and protected communication | FR-DEV-003 | MUST | US-014 | FR-DEV-003/1–4 | AC-05.6 | AT-026, AT-027, AT-106 |
| AGT-02 Device identity and protected communication | FR-DEV-004 | MUST | US-015 | FR-DEV-004/1–4 | AC-05.5 | AT-028, AT-029, AT-103, AT-158, AT-167 |
| AGT-02 Device identity and protected communication | FR-AGENT-002 | MUST | US-019 | FR-AGENT-002/1–3 | AC-05.2 | AT-037, AT-038 |
| AGT-02 Device identity and protected communication | FR-AGENT-003 | MUST | US-019 | FR-AGENT-003/1–3 | AC-13.1 | AT-039, AT-040 |
| AGT-02 Device identity and protected communication | FR-AGENT-004 | MUST | US-019 | FR-AGENT-004/1–4 | — | AT-041, AT-103, AT-106 |
| AGT-02 Device identity and protected communication | FR-AGENT-007 | MUST | US-022 | FR-AGENT-007/1–3 | AC-07.1 | AT-046 |
| AGT-03 Controlled agent updates | FR-AGENT-008 | MUST | US-023 | FR-AGENT-008/1–4 | AC-11.1, AC-11.2 | AT-047, AT-048, AT-109, AT-116 |
| AGT-03 Controlled agent updates | FR-AGENT-009 | MUST | US-023 | FR-AGENT-009/1–5 | AC-11.3 | AT-049, AT-119, AT-120 |
| AGT-04 Offline operation | FR-AGENT-005 | MUST | US-020 | FR-AGENT-005/1–3 | AC-06.4 | AT-042, AT-043 |
| AGT-04 Offline operation | FR-POL-003 | MUST | US-031 | FR-POL-003/1–3 | AC-12.4 | AT-064, AT-065, AT-105 |
| POL-01 Policy authoring and templates | FR-POL-001 | MUST | US-029 | FR-POL-001/1–4 | AC-12.1, AC-12.2 | AT-060, AT-061 |
| POL-02 Targeting | FR-POL-002 | MUST | US-030 | FR-POL-002/1–3 | AC-12.5 | AT-062, AT-063 |
| POL-03 Delivery and enforcement evidence | FR-POL-003 | MUST | US-031 | FR-POL-003/1–3 | AC-12.4 | AT-064, AT-065, AT-105 |
| POL-03 Delivery and enforcement evidence | FR-POL-004 | MUST | US-032 | FR-POL-004/1–4 | AC-12.3, AC-12.7 | AT-066, AT-067, AT-109, AT-111 |
| POL-05 Versioning and rollback | FR-POL-001 | MUST | US-029 | FR-POL-001/1–4 | AC-12.1, AC-12.2 | AT-060, AT-061 |
| POL-05 Versioning and rollback | FR-POL-005 | MUST | US-033 | FR-POL-005/1–5 | AC-12.1 | AT-063, AT-068, AT-069, AT-105, AT-110, AT-111 |
| SEC-01 Security posture visibility | FR-INV-002 | MUST | US-026 | FR-INV-002/1–2 | AC-07.3 | AT-054 |
| SEC-02 Baseline enforcement (Windows and Linux) | FR-POL-004 | MUST | US-032 | FR-POL-004/1–4 | AC-12.3, AC-12.7 | AT-066, AT-067, AT-109, AT-111 |
| SEC-02 Baseline enforcement (Windows and Linux) | FR-POL-005 | MUST | US-033 | FR-POL-005/1–5 | AC-12.1 | AT-063, AT-068, AT-069, AT-105, AT-110, AT-111 |
| MON-01 Connection state and staleness | FR-AGENT-005 | MUST | US-020 | FR-AGENT-005/1–3 | AC-06.4 | AT-042, AT-043 |
| MON-01 Connection state and staleness | FR-MON-001 | MUST | US-028 | FR-MON-001/1–2 | AC-06.1, AC-06.3 | AT-057 |
| MON-01 Connection state and staleness | FR-MON-002 | MUST | US-028 | FR-MON-002/1–4 | AC-06.2, AC-06.3 | AT-058, AT-059 |
| AUD-01 Protected audit log | FR-AUD-001 | MUST | US-034 | FR-AUD-001/1–3 | AC-04.1, AC-04.4 | AT-070, AT-071, AT-122, AT-145, AT-152, AT-154, AT-155, AT-169 |
| AUD-01 Protected audit log | FR-AUD-002 | MUST | US-034 | FR-AUD-002/1–3 | AC-04.2, AC-04.3 | AT-072, AT-073, AT-117, AT-121 |
| AUD-01 Protected audit log | FR-AUD-003 | MUST | US-034 | FR-AUD-003/1–4 | — | AT-074, AT-122, AT-154, AT-164, AT-165 |
| AUD-01 Protected audit log | FR-AUD-004 | MUST | US-041 | FR-AUD-004/1–12 | — | AT-141, AT-142, AT-143, AT-144, AT-146, AT-152, AT-153, AT-156, AT-157, AT-162, AT-163, AT-167, AT-168, AT-169, AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177, AT-180, AT-181, AT-182, AT-183 |
| CORE-06 Customer data export | FR-ADM-003 | SHOULD | US-037 | FR-ADM-003/1–2 | AC-14.3 | AT-078 |
| AGT-06 Agent transparency view | FR-AGENT-011 | SHOULD | US-024 | FR-AGENT-011/1–2 | AC-14.1 | AT-051 |
| SEC-03 Missing-update visibility | FR-INV-004 | SHOULD | US-027 | FR-INV-004/1–2 | AC-14.2 | AT-056 |

## 2. Non-functional requirements

These support capabilities and need no own user story. The criterion is the "Verified when" column in `SRS.md` §8.

| Requirement | Capabilities | Product criteria | Tests |
|---|---|---|---|
| NFR-SEC-001 Encrypted transport | CORE-10, AGT-02 | AC-13.1 | AT-080 |
| NFR-SEC-002 Password storage | IAM-01 | — | AT-081 |
| NFR-SEC-003 Secrets | CORE-10 | AC-13.2 | AT-081; part 2: AT-194 to AT-198 accepted, IDs not reserved (D-114) |
| NFR-SEC-004 Signing keys | CORE-10, AGT-01 | AC-13.3 | AT-082 |
| NFR-SEC-005 Request limits | CORE-07, IAM-01 | AC-13.4 | AT-083, AT-149, AT-171, AT-178, AT-181 |
| NFR-SEC-006 Input validation | CORE-01, CORE-02 | — | AT-084, AT-101 |
| NFR-SEC-007 Least rights of the agent | AGT-01 | — | AT-085 |
| NFR-SEC-008 Known weaknesses | CORE-07 | — | AT-086 |
| NFR-SEC-009 Outside review | TEN-01, AGT-02, AGT-03 | — | AT-087 |
| NFR-SEC-010 Protection of stored data | CORE-11 | — | AT-088, AT-108 |
| NFR-PERF-001 Console response | CORE-01, DEV-04 | — | AT-089 |
| NFR-PERF-002 Heartbeat response | MON-01 | — | AT-089 |
| NFR-PERF-003 Agent resources | AGT-01 | — | AT-090 |
| NFR-REL-001 Restart safety | CORE-02 | — | AT-091 |
| NFR-REL-002 Backup and restore | CORE-11 | AC-13.6 | AT-088, AT-102, AT-103, AT-108 |
| NFR-REL-003 Independence of devices | AGT-04 | — | AT-092 |
| NFR-SCALE-001 Size of the MVP | TEN-01, MON-01 | — | AT-089 |
| NFR-SCALE-002 Return of all devices | MON-01 | — | AT-093 |
| NFR-PRIV-001 Known data | TEN-04, DEV-03 | — | AT-094 |
| NFR-PRIV-002 Deletion | TEN-04 | — | AT-094 |
| NFR-DEPLOY-001 Neutral deployment | CORE-01 | — | AT-095 |
| NFR-DEPLOY-002 Safe upgrade | CORE-07 | — | AT-095, AT-104 |
| NFR-DEPLOY-003 Supported systems | AGT-01 | — | AT-096 |
| NFR-MAINT-001 Automatic checks | CORE-07 | — | AT-086 |
| NFR-MAINT-002 Test coverage of critical parts | IAM-02, TEN-01, AGT-02 | — | AT-097 |
| NFR-MAINT-003 Clear modules | CORE-01 | — | AT-086 |
| NFR-MAINT-004 Version compatibility | AGT-03 | — | AT-096, AT-109 |
| NFR-OBS-001 Useful logs | CORE-07 | — | AT-098, AT-155 |
| NFR-OBS-002 Health check | CORE-07 | — | AT-099 |
| NFR-OBS-003 Measurements | CORE-07, MON-01 | — | AT-098 |
| NFR-OBS-004 Operational records and sizes | CORE-07, AUD-01 | — | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179, AT-183 |

## 3. Product criteria to requirements

| Product criterion | Requirements |
|---|---|
| AC-01.1 | FR-IAM-001 |
| AC-01.2 | FR-IAM-003 |
| AC-01.3 | FR-IAM-004 |
| AC-01.4 | FR-IAM-002 |
| AC-01.5 | FR-IAM-005 |
| AC-01.6 | FR-IAM-006 |
| AC-01.7 | FR-IAM-009 |
| AC-02.1 | FR-ORG-002, FR-ORG-003 |
| AC-02.2 | FR-IAM-007 |
| AC-02.3 | FR-ORG-003 |
| AC-02.4 | FR-ORG-003 |
| AC-03.1 | FR-ORG-004 |
| AC-03.2 | FR-ORG-004 |
| AC-03.3 | FR-ORG-001 |
| AC-03.4 | FR-ORG-005 |
| AC-04.1 | FR-AUD-001 |
| AC-04.2 | FR-AUD-002 |
| AC-04.3 | FR-AUD-002 |
| AC-04.4 | FR-AUD-001 |
| AC-05.1 | FR-DEV-001 |
| AC-05.2 | FR-AGENT-002, FR-DEV-002 |
| AC-05.3 | FR-DEV-002 |
| AC-05.4 | FR-DEV-002 |
| AC-05.5 | FR-DEV-004 |
| AC-05.6 | FR-DEV-003 |
| AC-06.1 | FR-MON-001 |
| AC-06.2 | FR-MON-002 |
| AC-06.3 | FR-MON-001, FR-MON-002 |
| AC-06.4 | FR-AGENT-005 |
| AC-07.1 | FR-AGENT-007, FR-INV-001 |
| AC-07.2 | FR-INV-001 |
| AC-07.3 | FR-INV-002 |
| AC-07.4 | FR-ADM-002, FR-INV-001 |
| AC-07.5 | FR-ADM-002 |
| AC-07.6 | FR-INV-003 |
| AC-08.1 | FR-DEV-005 |
| AC-08.2 | FR-DEV-005 |
| AC-08.3 | FR-DEV-006 |
| AC-09.1 | FR-DEV-007 |
| AC-09.2 | FR-DEV-007 |
| AC-10.1 | FR-AGENT-001 |
| AC-10.2 | FR-AGENT-001 |
| AC-10.3 | FR-AGENT-010 |
| AC-10.4 | FR-AGENT-001 |
| AC-11.1 | FR-AGENT-008 |
| AC-11.2 | FR-AGENT-008 |
| AC-11.3 | FR-AGENT-009 |
| AC-12.1 | FR-POL-001, FR-POL-005 |
| AC-12.2 | FR-POL-001 |
| AC-12.3 | FR-POL-004 |
| AC-12.4 | FR-POL-003 |
| AC-12.5 | FR-POL-002 |
| AC-12.6 | FR-AGENT-006 |
| AC-12.7 | FR-POL-004 |
| AC-13.1 | FR-AGENT-003, NFR-SEC-001 |
| AC-13.2 | NFR-SEC-003 |
| AC-13.3 | NFR-SEC-004 |
| AC-13.4 | NFR-SEC-005 |
| AC-13.5 | FR-AGENT-006 |
| AC-13.6 | NFR-REL-002 |
| AC-13.7 | FR-ADM-004 |
| AC-14.1 | FR-AGENT-011 |
| AC-14.2 | FR-INV-004 |
| AC-14.3 | FR-ADM-003 |

## 4. Gap analysis

| Check | Result |
|---|---|
| Functional requirements | 51 |
| Non-functional requirements | 31 |
| Acceptance criteria | 197 |
| Tests in `ACCEPTANCE_TESTS.md` §3 | 162 |
| Requirements without a capability | None |
| Functional requirements without a user story | None |
| Criteria without a test | None |
| Non-functional requirements without a test | None |
| Product criteria without a requirement | None |
| Circular dependencies between functional requirements | None |

These results come from a script that compares the IDs. It proves that links exist, not that each requirement is correct or complete. **Known content gaps:** the 29 findings and 5 defects in `SRS.md` §11. "None" says only that a link exists. The 30 planned tests in `ACCEPTANCE_TESTS.md` §4 are not counted here.

**Correction E-1 (2026-12-24):** NFR-OBS-004 was missing in §2, although this table counted it and reported no gap. The row was added by hand. The earlier result "Non-functional requirements without a test: None" was therefore true for the link in `SRS.md`, but not for this matrix. The script was not run again; §1 to §4 were corrected by hand.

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
| D-70 (F-1), K-11 | NFR-OBS-004, §7.1 OperationalRecord | AT-179, AT-183 | 025 | Overload leaves no trace; telemetry stops security actions | Own bounded quota, 90 days, no reserve, no secrets |
| D-71 (F-2, `APPROVED`) | Plan of M1 (readiness §1.1) | All tests with the stage M1 in §3.1 | — | M1 without the work of D-60 | Work and tests added to parts 6 to 9 |
| D-72 (F-3) | FR-AUD-004/11, FR-ORG-005 | AT-176, AT-177, AT-180 | 005, 015 | T-22; first year frees nothing (H-1) | Monthly parts; missing part = storage state |
| D-73 (F-4), K-17 | FR-AUD-004/1, /10 | AT-142, AT-170, AT-171 | 014 | T-15 | Share inside the limit |
| D-74 (F-5), K-7, K-8 | FR-AUD-004/2, /3 | AT-006, AT-143, AT-173, AT-174, AT-175 | 014, 015 | Attack below the limits; too many summaries | 15-minute UTC windows, 96 per day and log |
| D-75 (F-6, version 2) | FR-AUD-004/5, /12 | AT-144, AT-157, AT-176, AT-182 | 015 | F1 not exact | Levels N, S, Z |
| D-76 (F-7), K-10 | FR-IAM-001/7, §7.1 SignInFailure, NFR-OBS-004 | AT-149, AT-178 | 014, 025 | T-22: sign-in stops for everybody | 503 for all; limits never weaker |
| D-77 (K-21) | FR-IAM-001/8, FR-AUD-004/4 | AT-181 | 014, 015 | Correct password visible through 503 | Same 503 for all; records before the answer |
| **K-22, K-23 (`OPEN`)** | FR-IAM-001/7, /8 | AT-181 (K-22 reported) | 014 | One request can still show a correct password; base of D-77 | **None yet** |
