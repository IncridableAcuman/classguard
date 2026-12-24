# ClassGuard — Agent Architecture

| Field | Value |
|---|---|
| Version | 1.1-draft, 2026-12-24 |
| Status | `PROPOSED`. Direction `APPROVED` (D-08, 2026-12-24); this corrected text needs a final approval. |

## 1. Structure

| Part | Task | Rights |
|---|---|---|
| **Launcher** (A-LAUNCH) | Starts the current worker, watches updates, returns to the earlier version | System service; no network, very small |
| **Worker** (A-CONN, A-SYNC, A-INV, A-POLICY, A-UPDATE, A-LOCAL) | All functions | Started by the launcher with the same account |
| **System adapter** (A-OS) | Defined functions for each system: facts, software, protection state, settings, key storage | Part of the worker |
| **Status command** | Shows organization, connection, and data types | Normal user, reads one public file |

The agent is written in Go (D-04). It shares no code with the Java server; message types come from the OpenAPI file.

The launcher is separate because a broken worker cannot repair itself (ADR-016). **It is not a security boundary,** because it uses the same account.

**No free execution.** The adapter calls system tools only with fixed program paths and fixed arguments. Values from the server are numbers, on/off values, or known names, and they never become part of a command line. No shell is started.

## 2. Systems

| Topic | Linux (Ubuntu 24.04) | Windows 11 | macOS (later) |
|---|---|---|---|
| Service | systemd, user root, restricted by service settings | Windows service, LocalSystem | Launch daemon |
| Package | Single signed `.deb` **without a permanent package source** on the device, so that a system update cannot install a stopped version (AR-18) | MSI with trusted signature | Notarized package |
| Program files | `/opt/classguard/versions/<version>` | `Program Files\ClassGuard\versions\<version>` | To be decided |
| State | `/var/lib/classguard`, root only (0700) | `ProgramData\ClassGuard`, SYSTEM and administrators only | To be decided |
| Device key | File 0600; TPM later | System key store, not exportable; TPM if available | Keychain or secure hardware |
| Disk encryption | Root file system on an encrypted device | BitLocker state | FileVault state |
| Firewall | `ufw`; "unknown" if another tool manages the rules | Built-in firewall, all profiles | Read-only |
| Screen lock | "On" only if the system setting is locked against changes; otherwise "unknown: can be changed by the user." Read as off: "off." Other desktops: "unknown" | Machine inactivity limit | Read-only |

Packages are described in ADR-020. Windows and macOS details are `ASSUMPTION` until tested, except the inactivity limit, which is documented by Microsoft [1].

**Rights on Linux (ADR-017).** Reading serial number and firewall state and changing settings need root. The service settings remove what is not needed: no access to home directories, no new rights, a read-only system except listed paths, and no listening network port. The list of rights and reasons is part of the package (NFR-SEC-007).

**Known paths that must stay writable (AR-13)**, to be checked on a real system before the function is built:

| Function | Needs |
|---|---|
| Own state and versions | `/var/lib/classguard`, `/opt/classguard/versions` |
| Firewall | Files of `ufw` in `/etc/ufw` and `/etc/default`; change of kernel rules |
| Screen lock | System-wide desktop settings in `/etc/dconf` |
| Removal | **Not done by the agent itself.** It starts a one-time system unit, because an agent that stops its own service also stops its removal. |

## 3. Local security boundary

| Attacker | Protected? |
|---|---|
| Normal user | Yes: cannot read the key, change files, or stop the service |
| Other program without administrator rights | Yes, same as above |
| Local administrator or root | **No.** Can stop, deceive, remove, or copy the agent. Copies are detected only within the limits of SRS §10 (FR-DEV-003); a stopped agent is visible as "offline." |
| Person with the disk of an unencrypted computer | **No** with a file-based key. Revoke the device. |

## 4. Lifecycle

```mermaid
stateDiagram-v2
    [*] --> Installed: package installed
    Installed --> Enrolled: token accepted
    Enrolled --> Working: first heartbeat accepted
    Working --> Offline: server not reachable
    Offline --> Working: connection restored
    Working --> Updating: update task
    Updating --> Working: new or earlier version confirmed
    Working --> Refused: 401 from server
    Refused --> Installed: local reset and new token
    Working --> Removed: retirement task or local removal
    Offline --> Removed: local removal
    Refused --> Removed: local removal
    Removed --> [*]
```

In the state "Refused," the agent runs no tasks, keeps the current settings, and asks at most once per hour, using the present and the earlier key in turn while the earlier one is kept (7 days).

## 5. Local state

Small files, each written completely and then renamed, so a power loss leaves the old or the new content (ADR-018).

| File | Content |
|---|---|
| `identity` | Device identity, server address, own certificate authority; current and previous key |
| `policy` | Last effective policy and the checksum sent by the server |
| `journal` | For each setting: **original value** (saved once), last confirmed value, new value, step; checksums of failed policies |
| `queue` | Unsent results, at most 10 MB; oldest dropped first, with a counter |
| `counter` | Heartbeat counter |
| `status` | Public information without secrets, in the public directory `/run/classguard`, readable by normal users (AR-28) |
| Log | At most 50 MB, rotated |

## 6. Applying a setting

1. When management of a setting begins, save the **original value** once. It is never overwritten.
2. Read the current value. If it is already correct, report "applied."
3. Save the last confirmed value and the step "changing."
4. Change the value through the adapter.
5. Read it again. If it is wrong, return to the last confirmed value and report "failed."
6. For the firewall: write "waiting for confirmation." Confirm only with a **new name lookup and a new connection**, because an open connection can continue to work. Without confirmation in 5 minutes, return to the last confirmed value and report.
7. Write "done."

After a crash or restart, the agent first completes or reverses unfinished steps. Every 60 minutes it compares the real state with the policy. A version that failed is not set again. After 3 corrections in 24 hours it stops and reports the conflict (FR-POL-004/4). When the last policy for a setting ends, the original value returns, and the saved values are deleted.

**Firewall and remote access (D-07).** Before turning on the firewall, the agent compares listening remote-access services with the present rules. Only services run by the system count: SSH (also started by `ssh.socket` or on another port), xrdp, VNC, Windows Remote Desktop, WinRM. If one would be blocked or limited, nothing changes. The result is "failed: remote access would be blocked" with service and port. Reason: turning on `ufw` blocks incoming connections by default and can end existing SSH connections [2]. **The Windows part was not tested.**

**Restart on Windows.** The inactivity limit needs a restart to take effect [1]. The agent reports "pending" with the reason "restart needed."

**Open point (PA-06).** A computer that sleeps or loses its network during the confirmation looks like a harmful change. The approved texts do not say that this time does not count. AT-127 is planned; the text needs approval before policies and updates are built.

## 7. Update

```mermaid
stateDiagram-v2
    [*] --> Registered: signed version registered
    Registered --> Stage5: operator starts 5 percent
    Stage5 --> Stage25: 24 hours passed, operator continues
    Stage25 --> Stage100: operator continues
    Stage100 --> Completed: all reachable devices reported
    Stage5 --> Stopped: first failure, limit, or operator
    Stage25 --> Stopped: failure limit or operator
    Stage100 --> Stopped: failure limit or operator
    Stopped --> Stage5: one repetition with a reason
    Stopped --> [*]
    Completed --> [*]
```

The diagram is simplified: each stage can be repeated once after a stop. Stages below 40 devices stop at the first failure. A next stage needs the confirmed number of devices without an answer (FR-AGENT-009).

On the device:

1. The worker downloads the signed description and the package to a new directory.
2. It checks the signature with the built-in public keys, then system, processor type, version, size, and checksum.
3. It copies the state files, writes "trial" with the new and the earlier version, and ends.
4. The launcher starts the new version.
5. During the trial, the agent does not renew its credential and does not apply a changed policy. After an accepted heartbeat, the new worker writes "confirmed."
6. Without confirmation in 10 minutes, or after 3 crashes, the launcher starts the earlier version with the copied state. **The heartbeat counter and the list of finished tasks are not copied back**; they never go down (AR-14). The earlier version reports the failure.
7. The last two versions are kept. The launcher itself changes only through the system package. Its update path is not decided (PA-47).

A power loss is safe at every step, because the pointer to the current version is changed last and in one step.

## 8. Removal

Retirement and local removal use the same order: restore the original values from the journal, inform the server, delete the credential, and remove service and files. If a value cannot be reversed, removal continues, and the result names the value.

## Sources

Accessed 2026-12-24:
[1] Microsoft, machine inactivity limit: https://learn.microsoft.com/en-us/previous-versions/windows/it-pro/windows-10/security/threat-protection/security-policy-settings/interactive-logon-machine-inactivity-limit
[2] Ubuntu manual, `ufw`: https://manpages.ubuntu.com/manpages/noble/en/man8/ufw.8.html
