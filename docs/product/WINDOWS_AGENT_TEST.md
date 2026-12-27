# Windows agent C-5a: test on the Product Owner's computer (D-175)

| Field | Value |
|---|---|
| Date | 2026-12-26, updated 2026-12-27 |
| Status | Linux side prepared again on 2026-12-27 for the new network (step 1 done for `10.100.14.37`, with the rules signing key); steps 2 and 4 need the Product Owner's sudo, the Windows steps the Product Owner's computer (PO's choice 2026-12-27: their own computer, no VM). **Not run on Windows yet.** Not accepted. |
| What is tested | `classguard-agent.exe` enrolls the computer, runs as the service `ClassGuardAgent`, the device becomes `active` within about 30 s, the console shows the account signed in now and warns when it is an administrator (D-157, D-169, D-171, D-173, D-174) |
| Checked already | On Linux against the insecure-test server: enroll → `pending`, first heartbeat → `active` with `device.activated`, a revoked device gets 401 and the agent waits 5 s, 10 s, …; no token in the server log or the agent files |

## 1. Before: the Linux side (scripts in `database/lan-test/`)

D-120 ends for this run (the agent name becomes reachable from the network). D-179: only the agent port 8444 on the
LAN address answers, and only agent routes; the console stays on `https://localhost:8443`. D-180: the database
`classguard_lan` in the existing PostgreSQL 18 cluster on 5432; the other databases there are not touched.

| Step | Who | Command |
|---|---|---|
| 1 | developer (done 2026-12-27) | `database/lan-test/prepare-certificates.sh agent.classguard.lan 10.100.14.37` — test authority, certificates for the database, the console and the agent name, the rules signing key (`rules.key`, its public half `rules-public.pem` goes into the MSI), secrets in `~/.config/classguard/lan-test`. After a change of network: move `agent.crt` and `agent.key` away and run it again with the new address |
| 2 | **Product Owner, sudo** | `sudo database/lan-test/install.sh ~/.config/classguard/lan-test <Windows address>` — the address of the Windows computer (`ipconfig` there), for example `10.100.14.52`; the whole network `10.100.14.0/24` is also accepted but opens the agent port to every computer of it — user `classguard-server` (not in docker, sudo, adm), program in `/opt/classguard/server`, secrets in `/etc/classguard/server`, the cluster's TLS certificate (valid for 127.0.0.1 and localhost) and two `hostssl` lines for the ClassGuard accounts only (a copy `pg_hba.conf.before-classguard` is kept), ufw rule for that network if ufw is active, the systemd unit enabled but not started |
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
.\classguard-agent.exe enroll -server agent.classguard.lan:8444 -address 10.100.14.37:8444 -ca ca.crt -token-file token.txt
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

On Linux: build the package for this server (needs Go and wixl: `sudo apt install wixl`, or unpacked without sudo
with `apt-get download wixl wixl-data libmsi-1.0-0 libgcab-1.0-0` and `dpkg-deb -x`, then `LD_LIBRARY_PATH` to its
`usr/lib/x86_64-linux-gnu`), then make a code on the room page (Console → Rooms → the room → Installation codes →
New code). The MSI can be copied to the Windows computer directly; uploading it (below) is needed only for the
download link on the room page.

```bash
L=~/.config/classguard/lan-test
go run ./agent/cmd/classguard-release keygen -out $L/primary.key   # once; a real one stays on an offline computer
agent/packaging/windows/build-msi.sh --server agent.classguard.lan:8444 --ca $L/ca.crt \
    --rules-key $L/rules-public.pem \
    --update-key "$(go run ./agent/cmd/classguard-release public -key $L/primary.key)" --version 0.2.0
```

Then upload `ClassGuardAgent-0.2.0.msi` as the operator on Console → Agent releases → Windows installer (map 6.4). A
new code on the room page then shows "Download ClassGuardAgent-0.2.0.msi" and the exact `msiexec` command.

On the Windows computer (administrator), silently, as for many computers:

```powershell
msiexec /i ClassGuardAgent-0.2.0.msi /qn ROOMCODE=XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX ADDRESS=10.100.14.37:8444 /l*v msi.log
```

Expected: the computer appears in that room as `pending`, then `active`; the code's "Computers enrolled" grows by one;
`Get-Service ClassGuardAgent` is running; `Select-String -Path msi.log -Pattern <the code without dashes>,<the code>`
finds nothing. Installing the same version again (`/fa`) or a newer one keeps the device (no new device in the
console). A wrong or used-up code: the installation is rolled back (exit code 1603).

Removal needs the one-time removal code (map 6.15, D-267). Windows settings show no Uninstall button for ClassGuard.

| Step | Expected |
|---|---|
| `msiexec /x ClassGuardAgent-0.2.0.msi /qn /l*v x.log` without a code | Refused, exit code 1603 (`x.log`: RemoveAgent failed, then the rollback; Windows Installer does not log what the program printed); the service keeps running. The message itself: `& "C:\Program Files\ClassGuard\classguard-agent.exe" uninstall` prints "removal needs the removal code" |
| Device page → Agent removal → Create removal code (asks for the authenticator code), wait 30 s | The code `XXXX-XXXX-XXXX` and both commands are shown once; `C:\ProgramData\ClassGuard\removal.json` appears |
| The same with a wrong code `REMOVALCODE=AAAA-AAAA-AAAA` | Refused (1603); nothing removed; `classguard-agent.exe uninstall -code AAAA-AAAA-AAAA` prints "removal refused: the removal code is wrong" |
| Network cable or Wi-Fi off, then `msiexec /x ClassGuardAgent-0.2.0.msi /qn REMOVALCODE=<code> /l*v x.log` | Removed offline too: the service and the browser policies are gone; the data folder with the device key stays; `Select-String x.log -Pattern <code>` finds nothing |
| Cancel code in the console before removing (other computer) | After the next heartbeat `removal.json` is gone and the code is refused (1603) | The package is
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
# an enrolled computer needs the removal code from the device page (map 6.15, D-267)
& "C:\Program Files\ClassGuard\classguard-agent.exe" uninstall -code XXXX-XXXX-XXXX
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
# only if ufw was active: both rules install.sh added (the deny rule too, or port 8444 stays refused later)
sudo ufw delete allow from <Windows address or network> to 10.100.14.37 port 8444 proto tcp
sudo ufw delete deny to 10.100.14.37 port 8444 proto tcp
```

The database `classguard_lan` and the user `classguard-server` may stay for the next test.
To remove them too: `sudo -u postgres psql -p 5432 -c "DROP DATABASE classguard_lan"`, `sudo userdel classguard-server`,
`sudo rm -r /opt/classguard/server /etc/classguard/server /etc/postgresql/18/main/classguard-tls`.
