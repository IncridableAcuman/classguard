# Windows agent C-5a: test on the Product Owner's computer (D-175)

| Field | Value |
|---|---|
| Date | 2026-12-26 |
| Status | Linux side prepared (scripts, step 1 done); steps 2 to 5 are the Product Owner's. **Not run on Windows yet.** Not accepted. |
| What is tested | `classguard-agent.exe` enrolls the computer, runs as the service `ClassGuardAgent`, the device becomes `active` within about 30 s, the console shows the account signed in now and warns when it is an administrator (D-157, D-169, D-171, D-173, D-174) |
| Checked already | On Linux against the insecure-test server: enroll → `pending`, first heartbeat → `active` with `device.activated`, a revoked device gets 401 and the agent waits 5 s, 10 s, …; no token in the server log or the agent files |

## 1. Before: the Linux side (scripts in `database/lan-test/`)

D-120 ends for this run (the agent name becomes reachable from the network). D-179: only the agent port 8444 on the
LAN address answers, and only agent routes; the console stays on `https://localhost:8443`. D-180: the database
`classguard_lan` in the existing PostgreSQL 18 cluster on 5432; the other databases there are not touched.

| Step | Who | Command |
|---|---|---|
| 1 | developer (done 2026-12-26) | `database/lan-test/prepare-certificates.sh agent.classguard.lan 192.168.88.241` — test authority, certificates for the database, the console and the agent name, secrets in `~/.config/classguard/lan-test` |
| 2 | **Product Owner, sudo** | `sudo database/lan-test/install.sh ~/.config/classguard/lan-test 192.168.88.0/24` (PO's choice 2026-12-26: the whole local network, because the Windows address was not at hand; a single address such as `192.168.88.37` is also accepted) — user `classguard-server` (not in docker, sudo, adm), program in `/opt/classguard/server`, secrets in `/etc/classguard/server`, the cluster's TLS certificate (valid for 127.0.0.1 and localhost) and two `hostssl` lines for the ClassGuard accounts only (a copy `pg_hba.conf.before-classguard` is kept), ufw rule for that network if ufw is active, the systemd unit enabled but not started |
| 3 | developer | `database/lan-test/prepare-database.sh` — database, roles, test mark, migration, the test school `sinov` with `owner@sinov.test` (password in `~/.config/classguard/lan-test/owner-password`) |
| 4 | **Product Owner, sudo** | `sudo systemctl start classguard-server`; check with `systemctl status classguard-server` |
| 5 | Product Owner | Console `https://localhost:8443` (trust `ca.crt` in the browser or accept the warning): organization `sinov`, then Devices → Enrollment tokens → one token, saved as `token.txt`; copy `ca.crt` and `classguard-agent.exe` (built with `GOOS=windows go build ./cmd/classguard-agent` in `agent/`) to the Windows computer |

Note for step 2: a client of another database in that cluster that checks the server certificate by the computer's
name (`sslmode=verify-full`) would now see the ClassGuard test certificate; clients with the default `prefer` or
`require` are not affected.

## 2. On the Windows computer (PowerShell as administrator)

Windows 10 22H2 or Windows 11, 64-bit (D-28). The program is not signed yet (D-177): Windows may warn once.

```powershell
New-Item -ItemType Directory "C:\Program Files\ClassGuard" | Out-Null
# copy classguard-agent.exe, ca.crt and token.txt into that folder, then:
cd "C:\Program Files\ClassGuard"
.\classguard-agent.exe enroll -server agent.classguard.lan:8444 -address 192.168.88.241:8444 -ca ca.crt -token-file token.txt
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

### 2a. Instead: the MSI with a room code (C-7, D-176, D-177)

On Linux: build the package for this server (needs Go and wixl from msitools), then make a code on the room page
(Console → Rooms → the room → Installation codes → New code).

```bash
go run ./agent/cmd/classguard-release keygen -out primary.key   # once, on the offline signing computer
agent/packaging/windows/build-msi.sh --server agent.classguard.lan:8444 --ca ca.crt --rules-key rules-key.pem \
    --update-key "$(go run ./agent/cmd/classguard-release public -key primary.key)" --version 0.2.0
```

Then upload `ClassGuardAgent-0.2.0.msi` as the operator on Console → Agent releases → Windows installer (map 6.4). A
new code on the room page then shows "Download ClassGuardAgent-0.2.0.msi" and the exact `msiexec` command.

On the Windows computer (administrator), silently, as for many computers:

```powershell
msiexec /i ClassGuardAgent-0.2.0.msi /qn ROOMCODE=XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX ADDRESS=192.168.88.241:8444 /l*v msi.log
```

Expected: the computer appears in that room as `pending`, then `active`; the code's "Computers enrolled" grows by one;
`Get-Service ClassGuardAgent` is running; `Select-String -Path msi.log -Pattern <the code without dashes>,<the code>`
finds nothing. Installing the same version again (`/fa`) or a newer one keeps the device (no new device in the
console). `msiexec /x ClassGuardAgent-0.2.0.msi /qn` removes the service and the browser policies; the data folder
with the device key stays. A wrong or used-up code: the installation is rolled back (exit code 1603). The package is
not signed yet (D-177): use a test signature and test computers only.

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

On Linux (sudo): stop the test server and give the cluster its earlier settings back.

```bash
sudo systemctl disable --now classguard-server
sudo rm /etc/systemd/system/classguard-server.service && sudo systemctl daemon-reload
sudo -u postgres psql -p 5432 -c "ALTER SYSTEM RESET ssl_cert_file" -c "ALTER SYSTEM RESET ssl_key_file"
sudo cp -p /etc/postgresql/18/main/pg_hba.conf.before-classguard /etc/postgresql/18/main/pg_hba.conf
sudo -u postgres psql -p 5432 -c "SELECT pg_reload_conf()"
sudo ufw delete allow from 192.168.88.0/24 to 192.168.88.241 port 8444 proto tcp   # only if ufw was active
```

The database `classguard_lan` and the user `classguard-server` may stay for the next test.
