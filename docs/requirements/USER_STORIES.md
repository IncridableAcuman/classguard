# ClassGuard — User Stories (MVP)

| Field | Value |
|---|---|
| Version | 1.2-draft, 2026-12-24 |
| Status | US-005 and US-040: `APPROVED` with D-02 and D-21. VS-1 marks follow D-33, D-39, D-40, and D-44. The rest is `PROPOSED`. |

The acceptance criteria of a story are those of its requirements in `SRS.md` §3. They are not repeated here. **VS-1** marks stories with a part in the first vertical slice.

| ID | Story | Requirements | VS-1 |
|---|---|---|---|
| US-001 | As an Owner, I want to sign in with password and second factor, so that a stolen password is not enough. | FR-IAM-001, FR-IAM-002 | Yes |
| US-002 | As an Owner, I want to have guessing attempts slowed down, so that nobody can try many passwords. | FR-IAM-003 | Yes |
| US-003 | As an IT Administrator, I want to have my session end when I leave, so that nobody can use my open console. | FR-IAM-004 | Yes |
| US-004 | As an Owner, I want to be asked again before a sensitive action, so that a stolen session causes little damage. | FR-IAM-005 | — |
| US-005 | As an Owner, I want to regain access after losing my second factor or password, so that my organization is not locked out. | FR-IAM-006, FR-IAM-009 | — |
| US-040 | As an Owner, I want to start a password reset for a colleague, so that a forgotten password does not end their work. | FR-IAM-009 | — |
| US-006 | As an Owner, I want to know that the server checks every right, so that roles are more than hidden buttons. | FR-IAM-007 | Yes (part) |
| US-039 | As a Platform Operator, I want to create my own first account safely, so that no default password can be misused. | FR-IAM-008 | Yes |
| US-007 | As a Platform Operator, I want to create and suspend an organization, so that a customer can start or be stopped safely. | FR-ORG-001 | Yes (create) |
| US-008 | As an Owner, I want to invite a colleague with a role, so that each person has only the needed rights. | FR-ORG-002 | Yes (first owner) |
| US-009 | As an Owner, I want to change a role or disable a user, so that former staff lose access at once. | FR-ORG-003 | — |
| US-010 | As an Owner, I want to be sure that no other organization sees our data, so that we can trust a shared service. | FR-ORG-004 | Yes |
| US-011 | As an Owner, I want to have old data deleted automatically, so that we keep only what we need. | FR-ORG-005 | — |
| US-012 | As an IT Administrator, I want to create enrollment tokens, so that only approved computers can join. | FR-DEV-001 | Yes |
| US-013 | As an IT Administrator, I want to install the agent and enroll a computer in minutes, so that I can manage it without manual registration. | FR-DEV-002, FR-AGENT-001 | Yes |
| US-014 | As an IT Administrator, I want to be warned about copied or repeated devices, so that each computer is counted and trusted once. | FR-DEV-003 | — |
| US-015 | As an IT Administrator, I want to revoke a lost or suspicious device, so that it loses access at once. | FR-DEV-004 | Yes |
| US-016 | As an IT Administrator, I want to retire a sold computer, so that it leaves management cleanly and its history remains. | FR-DEV-005, FR-AGENT-010 | — |
| US-017 | As an Owner, I want to allow only organization-owned devices for now, so that private devices are not managed by mistake. | FR-DEV-006 | — |
| US-018 | As an IT Administrator, I want to group devices, so that I can manage many at once. | FR-DEV-007 | — |
| US-019 | As an Owner, I want to know that each device has its own protected and renewed credential, so that one stolen key does not endanger the others. | FR-AGENT-002, FR-AGENT-003, FR-AGENT-004 | Yes |
| US-020 | As an IT Administrator, I want to have devices reconnect by themselves, so that short network failures need no work. | FR-AGENT-005 | Yes |
| US-021 | As an Owner, I want to be sure that ClassGuard cannot run free commands, so that the platform cannot become an attack tool. | FR-AGENT-006 | — |
| US-022 | As an IT Administrator, I want to see agent version and local errors, so that I can solve problems. | FR-AGENT-007 | — |
| US-023 | As a Platform Operator, I want to update agents in stages and stop a bad version, so that one mistake does not disable all devices. | FR-AGENT-008, FR-AGENT-009 | — |
| US-024 | As a Device user, I want to see that my computer is managed and what is collected, so that I know what my employer can see. | FR-AGENT-011, FR-INV-003 | — |
| US-025 | As an IT Administrator, I want to see hardware, system, and software of each computer, so that I can plan and support. | FR-INV-001 | Yes |
| US-026 | As an IT Administrator, I want to see encryption, firewall, and screen lock, so that I know which computers are at risk. | FR-INV-002 | — |
| US-027 | As an IT Administrator, I want to see missing system updates, so that I can act before an attack. | FR-INV-004 | — |
| US-028 | As an IT Administrator, I want to see which devices are online and when others were last seen, so that I know if data is current. | FR-MON-001, FR-MON-002 | Yes |
| US-029 | As an IT Administrator, I want to create a policy and return to an earlier version, so that I can correct mistakes. | FR-POL-001 | — |
| US-030 | As an IT Administrator, I want to assign a policy to a group and see its reach first, so that I do not change the wrong devices. | FR-POL-002 | — |
| US-031 | As an IT Administrator, I want to have offline devices keep and later update their policy, so that protection does not depend on the network. | FR-POL-003 | — |
| US-032 | As an IT Administrator, I want to see the real result on each device, so that I know where a policy does not work. | FR-POL-004 | — |
| US-033 | As an IT Administrator, I want to have harmful settings reversed automatically, so that a mistake does not cut off devices. | FR-POL-005 | — |
| US-034 | As an Owner, I want to read a protected record of all administrative actions, so that I can investigate and prove what happened. | FR-AUD-001, FR-AUD-002, FR-AUD-003 | Yes |
| US-035 | As an IT Administrator, I want to search and filter the device list, so that I find a computer quickly. | FR-ADM-001 | Yes |
| US-036 | As an IT Administrator, I want to see everything about a device on one page, so that I do not need several tools. | FR-ADM-002 | — |
| US-037 | As an Owner, I want to export the device list, so that I can use it in my own reports. | FR-ADM-003 | — |
| US-038 | As a Platform Operator, I want to see the health of the service and restore it, so that failures are found and repaired. | FR-ADM-004 | — |
| US-041 | As a Platform Operator, I want the audit log to have limits and a reserve, so that an attack can neither fill the storage nor hide important events. | FR-AUD-004 | Yes |
