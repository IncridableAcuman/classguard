# ClassGuard — Architecture and Requirements Mapping

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

Requirement texts are in `SRS.md`, components in `SYSTEM_ARCHITECTURE.md` §5.

## 1. Requirements to components

| Requirement | Name | Components | Threats | Tests |
|---|---|---|---|---|
| FR-IAM-001 | Sign in | B-IAM | — | AT-001, AT-002, AT-003, AT-114, AT-144, AT-145, AT-150, AT-151, AT-155, AT-163, AT-176, AT-178, AT-181, AT-182 |
| FR-IAM-002 | Second factor | B-IAM | T-15 | AT-004, AT-005, AT-102 |
| FR-IAM-003 | Slowing of repeated failures | B-IAM | T-15 | AT-006, AT-007, AT-008, AT-112, AT-113, AT-142, AT-149, AT-153 |
| FR-IAM-004 | Sign-out and session expiry | B-IAM | T-17 | AT-007, AT-008, AT-157, AT-168, AT-182 |
| FR-IAM-005 | Repeated verification for sensitive actions | B-IAM | T-16, T-28 | AT-009, AT-158, AT-167 |
| FR-IAM-006 | Recovery of access | B-IAM | T-18 | AT-010, AT-112 |
| FR-IAM-007 | Permission check on every operation | B-HTTP, B-IAM | T-14, T-19 | AT-011, AT-012 |
| FR-IAM-008 | Create the first Platform Operator | B-IAM, B-CLI | T-18 | AT-100, AT-147, AT-148, AT-159, AT-160 |
| FR-IAM-009 | Reset a password | B-IAM | T-18 | AT-008, AT-112 |
| FR-ORG-001 | Create and suspend an organization | B-ORG | — | AT-013, AT-014, AT-114, AT-145 |
| FR-ORG-002 | Invite a user | B-ORG | T-15 | AT-015, AT-016, AT-114 |
| FR-ORG-003 | Change a role and disable a user | B-IAM | — | AT-017, AT-018, AT-158, AT-166 |
| FR-ORG-004 | Organization isolation | B-STORE | T-13, T-14 | AT-019, AT-020, AT-107, AT-121 |
| FR-ORG-005 | Retention | B-JOBS | — | AT-021, AT-161, AT-177 |
| FR-DEV-001 | Create and cancel enrollment tokens | B-ENROLL | T-07 | AT-022, AT-023 |
| FR-DEV-002 | Enroll a device | B-ENROLL, A-CONN | — | AT-023, AT-024, AT-025 |
| FR-DEV-003 | Repeated enrollment and copied devices | B-DEVICE, B-ENROLL, B-MON | T-07, T-08, T-12 | AT-026, AT-027, AT-106 |
| FR-DEV-004 | Revoke a device | B-DEVICE | T-10, T-24 | AT-028, AT-029, AT-103, AT-158, AT-167 |
| FR-DEV-005 | Device states and retirement | B-DEVICE, A-LOCAL | — | AT-030, AT-031, AT-032, AT-111 |
| FR-DEV-006 | Ownership type | B-DEVICE | — | AT-033 |
| FR-DEV-007 | Static groups | B-DEVICE, W-CONSOLE | — | AT-034 |
| FR-AGENT-001 | Install and run the agent | A-LAUNCH, A-OS, P-SIGN | T-29 | AT-035, AT-036 |
| FR-AGENT-002 | Protect the device credential | A-CONN, A-OS | T-08 | AT-037, AT-038 |
| FR-AGENT-003 | Authenticated communication | A-CONN | T-11 | AT-039, AT-040 |
| FR-AGENT-004 | Renew the device credential | B-DEVICE, A-CONN | T-08 | AT-041, AT-103, AT-106 |
| FR-AGENT-005 | Offline behavior and retry | A-SYNC | — | AT-042, AT-043 |
| FR-AGENT-006 | Typed device tasks | B-TASK, A-SYNC | T-05, T-12, T-29 | AT-044, AT-045, AT-109 |
| FR-AGENT-007 | Agent log and version | A-LOCAL | T-27 | AT-046 |
| FR-AGENT-008 | Verified agent update | B-RELEASE, A-LAUNCH, A-UPDATE | T-01, T-03, T-04 | AT-047, AT-048, AT-109, AT-116 |
| FR-AGENT-009 | Staged release of updates | B-RELEASE | T-03 | AT-049, AT-119, AT-120 |
| FR-AGENT-010 | Uninstall the agent | A-LOCAL | T-27 | AT-031, AT-050 |
| FR-AGENT-011 | Local status view | A-LOCAL | — | AT-051 |
| FR-INV-001 | Collect inventory | B-INV, A-INV | — | AT-052, AT-053 |
| FR-INV-002 | Basic health | B-INV, A-INV, A-OS | — | AT-054 |
| FR-INV-003 | Limits of data collection | B-INV, A-INV | T-09, T-26 | AT-055 |
| FR-INV-004 | Missing OS updates | B-INV, A-INV | — | AT-056 |
| FR-MON-001 | Heartbeat | B-MON, A-SYNC | — | AT-057 |
| FR-MON-002 | Connection state | B-MON, B-JOBS | — | AT-058, AT-059 |
| FR-POL-001 | Create policies and versions | B-POLICY | — | AT-060, AT-061 |
| FR-POL-002 | Assign policies | B-POLICY, W-CONSOLE | T-06 | AT-062, AT-063 |
| FR-POL-003 | Synchronize policies | B-POLICY, A-SYNC, A-POLICY | — | AT-064, AT-065, AT-105 |
| FR-POL-004 | Apply policies and report results | B-POLICY, A-POLICY, A-OS | — | AT-066, AT-067, AT-109, AT-111 |
| FR-POL-005 | Policy failure and reversal | A-POLICY | T-06 | AT-063, AT-068, AT-069, AT-105, AT-110, AT-111 |
| FR-AUD-001 | Record events | B-AUDIT | — | AT-070, AT-071, AT-122, AT-145, AT-152, AT-154, AT-155, AT-169 |
| FR-AUD-002 | Protect the audit log | B-AUDIT | T-20 | AT-072, AT-073, AT-117, AT-121 |
| FR-AUD-003 | Read the audit log | B-AUDIT, W-CONSOLE | T-19 | AT-074, AT-122, AT-154, AT-164, AT-165 |
| FR-AUD-004 | Volume and storage of the audit log | B-AUDIT, B-IAM, B-OPS | T-22 | AT-141, AT-142, AT-143, AT-144, AT-146, AT-152, AT-153, AT-156, AT-157, AT-162, AT-163, AT-167, AT-168, AT-169, AT-170, AT-171, AT-173, AT-174, AT-175, AT-176, AT-177, AT-180, AT-181, AT-182, AT-183 |
| FR-ADM-001 | Device list | B-DEVICE, W-CONSOLE | — | AT-075, AT-076 |
| FR-ADM-002 | Device details and history | B-DEVICE, W-CONSOLE | — | AT-077 |
| FR-ADM-003 | Export the device list | B-DEVICE, W-CONSOLE | — | AT-078 |
| FR-ADM-004 | Operations view | B-OPS | T-19 | AT-079 |
| NFR-SEC-001 | Encrypted transport | B-HTTP, A-CONN | T-11 | AT-080 |
| NFR-SEC-002 | Password storage | B-IAM | T-15 | AT-081 |
| NFR-SEC-003 | Secrets | P-CI, P-HOST | T-21 | AT-081 |
| NFR-SEC-004 | Signing keys | A-UPDATE, P-SIGN | T-01, T-02 | AT-082 |
| NFR-SEC-005 | Request limits | B-HTTP | T-22 | AT-083, AT-149, AT-171, AT-178, AT-181 |
| NFR-SEC-006 | Input validation | B-HTTP | T-09, T-17, T-21, T-28 | AT-084, AT-101 |
| NFR-SEC-007 | Least rights of the agent | A-OS | T-29 | AT-085 |
| NFR-SEC-008 | Known weaknesses | P-CI | T-21, T-25 | AT-086 |
| NFR-SEC-009 | Outside review | P-SIM | T-02 | AT-087 |
| NFR-SEC-010 | Protection of stored data | P-HOST | T-23 | AT-088, AT-108 |
| NFR-PERF-001 | Console response | B-HTTP, W-CONSOLE, P-SIM | — | AT-089 |
| NFR-PERF-002 | Heartbeat response | B-HTTP, B-MON | — | AT-089 |
| NFR-PERF-003 | Agent resources | A-LOCAL | — | AT-090 |
| NFR-REL-001 | Restart safety | B-TASK, B-STORE | — | AT-091 |
| NFR-REL-002 | Backup and restore | B-CLI, P-HOST | T-24 | AT-088, AT-102, AT-103, AT-108 |
| NFR-REL-003 | Independence of devices | A-SYNC, A-POLICY | — | AT-092 |
| NFR-SCALE-001 | Size of the MVP | B-STORE, P-SIM | — | AT-089 |
| NFR-SCALE-002 | Return of all devices | B-MON, A-SYNC, P-SIM | T-22 | AT-093 |
| NFR-PRIV-001 | Known data | A-INV | T-26 | AT-094 |
| NFR-PRIV-002 | Deletion | B-JOBS, P-HOST | — | AT-094 |
| NFR-DEPLOY-001 | Neutral deployment | P-HOST | — | AT-095 |
| NFR-DEPLOY-002 | Safe upgrade | B-CLI, P-HOST | — | AT-095, AT-104 |
| NFR-DEPLOY-003 | Supported systems | A-OS | — | AT-096 |
| NFR-MAINT-001 | Automatic checks | P-CI | T-25 | AT-086 |
| NFR-MAINT-002 | Test coverage of critical parts | P-CI | — | AT-097 |
| NFR-MAINT-003 | Clear modules | B-STORE, P-CI | — | AT-086 |
| NFR-MAINT-004 | Version compatibility | A-UPDATE | — | AT-096, AT-109 |
| NFR-OBS-001 | Useful logs | B-OPS | — | AT-098, AT-155 |
| NFR-OBS-002 | Health check | B-OPS | — | AT-099 |
| NFR-OBS-003 | Measurements | B-OPS | — | AT-098 |
| NFR-OBS-004 | Operational records and sizes | B-OPS | T-22 | AT-145, AT-149, AT-161, AT-175, AT-178, AT-179, AT-183 |

## 2. Components to requirements

| Component | Name | Requirements |
|---|---|---|
| B-HTTP | Web entry | NFR-SEC-001, NFR-SEC-005, NFR-SEC-006, NFR-PERF-001, NFR-PERF-002, FR-IAM-007 |
| B-IAM | Access | FR-IAM-001, FR-IAM-002, FR-IAM-003, FR-IAM-004, FR-IAM-005, FR-IAM-006, FR-IAM-007, FR-IAM-008, FR-IAM-009, FR-ORG-003, NFR-SEC-002 |
| B-ORG | Organizations | FR-ORG-001, FR-ORG-002 |
| B-DEVICE | Devices | FR-DEV-003, FR-DEV-004, FR-DEV-005, FR-DEV-006, FR-DEV-007, FR-AGENT-004, FR-ADM-001, FR-ADM-002, FR-ADM-003 |
| B-ENROLL | Enrollment | FR-DEV-001, FR-DEV-002, FR-DEV-003 |
| B-MON | Monitoring | FR-MON-001, FR-MON-002, FR-DEV-003, NFR-PERF-002, NFR-SCALE-002 |
| B-INV | Inventory | FR-INV-001, FR-INV-002, FR-INV-003, FR-INV-004 |
| B-POLICY | Policies | FR-POL-001, FR-POL-002, FR-POL-003, FR-POL-004 |
| B-TASK | Tasks | FR-AGENT-006, NFR-REL-001 |
| B-RELEASE | Agent releases | FR-AGENT-009, FR-AGENT-008 |
| B-AUDIT | Audit | FR-AUD-001, FR-AUD-002, FR-AUD-003, FR-AUD-004 |
| B-OPS | Operations | FR-ADM-004, NFR-OBS-001, NFR-OBS-002, NFR-OBS-003, NFR-OBS-004 |
| B-JOBS | Job runner | FR-ORG-005, FR-MON-002, NFR-PRIV-002 |
| B-STORE | Data access | FR-ORG-004, NFR-REL-001, NFR-SCALE-001, NFR-MAINT-003 |
| B-CLI | Server command line | FR-IAM-008, NFR-DEPLOY-002, NFR-REL-002 |
| W-CONSOLE | Web console | FR-ADM-001, FR-ADM-002, FR-ADM-003, FR-DEV-007, FR-POL-002, FR-AUD-003, NFR-PERF-001 |
| A-LAUNCH | Launcher | FR-AGENT-001, FR-AGENT-008 |
| A-CONN | Connection | FR-AGENT-002, FR-AGENT-003, FR-AGENT-004, FR-DEV-002, NFR-SEC-001 |
| A-SYNC | Synchronization | FR-AGENT-005, FR-AGENT-006, FR-MON-001, FR-POL-003, NFR-SCALE-002, NFR-REL-003 |
| A-INV | Collection | FR-INV-001, FR-INV-002, FR-INV-003, FR-INV-004, NFR-PRIV-001 |
| A-POLICY | Settings | FR-POL-003, FR-POL-004, FR-POL-005, NFR-REL-003 |
| A-UPDATE | Update | FR-AGENT-008, NFR-SEC-004, NFR-MAINT-004 |
| A-LOCAL | Local state and view | FR-AGENT-007, FR-AGENT-010, FR-AGENT-011, FR-DEV-005, NFR-PERF-003 |
| A-OS | System adapter | FR-AGENT-001, FR-AGENT-002, FR-INV-002, FR-POL-004, NFR-SEC-007, NFR-DEPLOY-003 |
| P-CI | Build and checks | NFR-MAINT-001, NFR-MAINT-002, NFR-MAINT-003, NFR-SEC-003, NFR-SEC-008 |
| P-SIGN | Offline signing | NFR-SEC-004, FR-AGENT-001 |
| P-HOST | Server host | NFR-DEPLOY-001, NFR-DEPLOY-002, NFR-REL-002, NFR-SEC-010, NFR-SEC-003, NFR-PRIV-002 |
| P-SIM | Test tools | NFR-PERF-001, NFR-SCALE-001, NFR-SCALE-002, NFR-SEC-009 |

## 3. Can the acceptance tests be carried out?

| Type | Number | Method | Possible with this architecture? |
|---|---|---|---|
| E2E | 10 | Browser automation, server, and agent in a virtual machine | Yes |
| API | 6 | Server with temporary database | Yes |
| Integration | 30 | Server with temporary database and controlled clock | Yes |
| Unit | 1 | JUnit (server), Go test tools (agent) | Yes |
| Authorization | 5 | Generated from routes and permission table | Yes |
| Isolation | 5 | Generated from routes, two organizations | Yes |
| Enrollment | 4 | Server and agent; copies need virtual machines | Yes |
| Agent | 25 | Clean virtual machines for each system | Linux: yes. Windows: needs more memory or another computer. |
| Offline | 4 | Virtual machine with controlled network | Yes |
| Security | 40 | Negative tests, scanners, test certificates | Yes |
| CI | 2 | Prepared faulty changes | Yes |
| Load | 7 | Simulator with real protocol | Yes, with 100 simulated devices (D-27); reference server needed for valid results |
| Recovery | 19 | Empty system and backup; storage and interruption tests with a small test disk | Restore tests only after D-35 and outside storage exist. AT-143 and AT-169: from M1. |
| Review | 3 | Person with checklist | AT-087 needs an outside person and probably money |
| Privacy | 1 | Recorded message compared with the data list | Yes |
| **Total** | 162 | | |

Special needs: AT-048 cuts the power of a virtual machine; AT-027 and AT-106 copy one; AT-087 needs an outside person. The Windows part of the tests waits for D-28. The 30 planned tests in `ACCEPTANCE_TESTS.md` §4 are not counted.

## 4. Findings in the requirements

The architecture work found eleven points. The corrections were approved with D-02 and entered in the requirements on 2026-12-24. **No test was run.**

| ID | Affected | Finding | Entered as |
|---|---|---|---|
| F-01 | FR-ORG-002, FR-IAM-001 | Sign-in uses only an e-mail address, but the SRS speaks of addresses "in this organization." The same address in two organizations would be ambiguous. | **Replaced:** addresses are unique within an organization; unique sign-in name (CR-01, D-05) |
| F-02 | FR-POL-002, FR-POL-003 | Two ways to deliver a policy are described: created tasks and version comparison. | CR-16, CR-17 |
| F-03 | FR-POL-004 | Windows needs a restart before the inactivity limit takes effect. | CR-19 |
| F-04 | FR-POL-005 | Enabling the Ubuntu firewall can block SSH. The connection check does not notice it. | CR-20, D-07 |
| F-05 | SRS §6.5, `POST /agent/v1/credential` | The request contains only the new public key. The device does not prove that it holds the new private key. | CR-27 |
| F-06 | NFR-REL-002, FR-DEV-004 | Restoring a backup makes revocations of the last hours ineffective. | CR-29: log archive instead of a journal (D-06) |
| F-07 | NFR-REL-002, FR-AGENT-004 | After a restore, devices with a renewed key would have to enroll again. | CR-10, CR-30 |
| F-08 | SRS §7.1 | Single heartbeats may be kept for 7 days, but no requirement uses them. | CR-28, with start identifiers for copy detection |
| F-09 | FR-DEV-004, FR-MON-001 | A heartbeat variation of 10% upwards allows 66 seconds, but revocation must work within 60. | **Not needed:** the requirement was corrected instead (CR-09); the interval stays 60 seconds ± 10% |
| F-10 | FR-IAM-002 | The second factor may be switched off for the first slice. A setting for this would be dangerous later. | CR-02 |
| F-11 | ACCEPTANCE_TESTS | No test covers forged requests from another website. | AT-101 |

## 5. Result

| Question | Answer |
|---|---|
| Requirements without a component | None |
| Components without a requirement | None |
| Security requirements without a mechanism | None on paper. Open: end of a stolen signing key (AR-17), the open points in SRS §11 |
| Tests that cannot be carried out | None because of the design; AT-087, restore tests, and Windows tests need outside resources |

Links were checked by script. The script does not prove that a component fulfills its requirement. Only the tests can show this.
