# Windows agent C-5a: test on the Product Owner's computer (D-175)

| Field | Value |
|---|---|
| Date | 2026-12-26 |
| Status | Ready to prepare. **Not run on Windows yet.** Not accepted. |
| What is tested | `classguard-agent.exe` enrolls the computer, runs as the service `ClassGuardAgent`, the device becomes `active` within about 30 s, the console shows the account signed in now and warns when it is an administrator (D-157, D-169, D-171, D-173, D-174) |
| Checked already | On Linux against the insecure-test server: enroll → `pending`, first heartbeat → `active` with `device.activated`, a revoked device gets 401 and the agent waits 5 s, 10 s, …; no token in the server log or the agent files |

## 1. Before (Linux side, needs `sudo`; prepared with the developer)

D-120 ends for this run, because the agent name becomes reachable from the network:

1. The server runs as its own user `classguard-server` (DK-A: not in `docker`, no `sudo`), started by systemd with
   `User=classguard-server` and `NoNewPrivileges=true`; only test data.
2. A test certificate for the server's agent name on the local network (for example `agent.classguard.lan`), signed by
   the test authority `ca.crt`; the server listens on the computer's LAN address.
3. The firewall allows that port only from the local network.
4. An enrollment token from the console (Devices → Enrollment tokens), saved in a file `token.txt`.

## 2. On the Windows computer (PowerShell as administrator)

Windows 10 22H2 or Windows 11, 64-bit (D-28). The program is not signed yet (D-177): Windows may warn once.

```powershell
New-Item -ItemType Directory "C:\Program Files\ClassGuard" | Out-Null
# copy classguard-agent.exe, ca.crt and token.txt into that folder, then:
cd "C:\Program Files\ClassGuard"
.\classguard-agent.exe enroll -server agent.classguard.lan:8443 -address <LINUX-IP>:8443 -ca ca.crt -token-file token.txt
Remove-Item token.txt
.\classguard-agent.exe install
Start-Service ClassGuardAgent
```

`-address` is needed only while the name is not in the network's DNS; the certificate is still checked against the
name. The key and state are in `C:\ProgramData\ClassGuard`, readable only by SYSTEM. `enroll` and `install` open the
folder to the administrators while they run and close it to SYSTEM again at the end; the service closes it again at
every start. A folder that someone else made in advance (every user may make folders in `C:\ProgramData`), a link or
junction in its place, or a folder whose access list lets anyone other than SYSTEM or Administrators in is refused
("data directory is not private"): remove it and enroll again.

## 3. What to look at

| Check | Expected |
|---|---|
| Console → Devices | The computer appears `pending`, then `active` and online within about 30 s |
| Device page → Connection → Signed in now | `COMPUTER\name` of the account signed in; with an administrator account the warning "Administrator" |
| Sign out (sign-in screen) | After the next heartbeat: "Nobody reported" |
| `Stop-Service ClassGuardAgent` | The device is offline after 90 s |
| Revoke the device in the console | The agent is refused (401); nothing else changes on the computer |
| Before enrolling, as an ordinary (student) account: `New-Item -ItemType Directory C:\ProgramData\ClassGuard`; then `enroll` as administrator | Refused with "data directory is not private"; no `device.key` written; works after the folder is removed |
| `Get-Acl C:\ProgramData\ClassGuard \| Format-List` after `install` and after the service started | Only `NT AUTHORITY\SYSTEM` with full control, inheritance off |

## 4. Remove after the test

```powershell
Stop-Service ClassGuardAgent
& "C:\Program Files\ClassGuard\classguard-agent.exe" uninstall
takeown /f C:\ProgramData\ClassGuard /r /d y; icacls C:\ProgramData\ClassGuard /grant Administrators:F /t
Remove-Item -Recurse C:\ProgramData\ClassGuard, "C:\Program Files\ClassGuard"
```
