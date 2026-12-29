# Free-first deployment (test and pilot at 0 USD)

Status: **PROPOSED, waiting for Product Owner approval** (2026-12-29). Nothing here is deployed. The Render
configuration and the Neon production data stay unchanged until the PO approves.

Goal: a test and pilot setup that costs nothing and keeps the security architecture as it is: D-81 (console on
127.0.0.1 only), D-91 (HTTPS only), D-179 (agent-only port), mTLS with device keys (D-156, D-158, D-161), signed rules
and tasks (C-4, D-256), TLS `verify-full` with SCRAM to the database (D-287).

**Update 2026-12-29 (D-289, PROPOSED):** the PO asked for the agents to work on the Render production at 0 USD.
Agents now sign each request with their device key, so §2.1 "Agent mTLS: No" no longer stops them: Render carries
the agents too (`deploy/render/README.md`, "Agent installers"). The Neon Free hours of §2.2 still apply.

Decisions this plan needs from the PO are marked **FF-1 … FF-6** (§10). They get D numbers once approved.

---

## 1. Summary

| Part | Where (0 USD) | Why |
|---|---|---|
| Landing page, demo console, contact form | **Render Free + Neon Free** (as now) | Public HTTPS address for free; good enough for demos |
| Agents, rules, tasks, real devices | **Ubuntu computer of the operator** (full stack, local PostgreSQL 18) | Render cannot carry agent mTLS (§2.1); Neon Free cannot stay awake 24/7 (§2.2) |
| Devices on the same network | LAN, agent port of D-179 | No tunnel, no third party |
| Devices outside the network (optional) | Router port forward, IPv6, or a TCP relay (§6) | Only with FF-3; TLS stays end to end |
| Installers | Built on Ubuntu (Go, wixl, dpkg-deb), uploaded on Agent releases | All tools are free |

The recommended pilot setup is **§4 variant B (everything on Ubuntu)**. Render stays for the landing page and the
demo.

---

## 2. Render Free and Neon Free against the architecture

### 2.1 Render Free

Limits (render.com/docs/free; third-party summaries agree): 750 instance hours a month per workspace, 0.1 CPU,
512 MB RAM, sleep after 15 minutes without inbound HTTP, about 1 minute to wake, restarts at any time, local files lost
at a restart. One HTTP(S) port, with TLS ended at Render's proxy.

| Need | Fits? | Note |
|---|---|---|
| Console over HTTPS (D-91) | Yes | nginx in the image speaks HTTPS to the server on 127.0.0.1:8443 (D-81 kept inside the container) |
| Landing page and public endpoints | Yes | |
| **Agent mTLS** | **No** | Render ends TLS at its proxy, so the device certificate never reaches the server; there is no second port and no raw TCP. `deploy/render/README.md` "Limits" already says this |
| Live screen view (D-270) | Weak | Pictures live in the server's memory (`ScreenSessions`); 512 MB and 0.1 CPU are tight |
| Daily part maintenance and retention | Yes | Run in the container at the start and every day |
| 24/7 uptime | Only with keep-awake | `GUARDIX_KEEP_AWAKE=yes` uses about 744 of the 750 hours: **one** awake service per workspace |

### 2.2 Neon Free

Limits (neon.com FAQ "Free plan limits", December 2026): **100 CU-hours per project a month**, 1 GB storage per
project (writes fail above it), 5 GB egress a month, compute suspends after 5 minutes idle, no card.

| Need | Fits? | Note |
|---|---|---|
| TLS verify-full, SCRAM, channel binding (D-287) | Yes | Tested on 2026-12-28 and in production |
| Roles without superuser | Yes | `neon-roles.sh` |
| Storage | Yes for a pilot | 88 change sets, small tables; installers are about 3.7 MB (MSI) and 2.6 MB (DEB) |
| **24/7 server** | **No** | The server keeps its pool open, so the compute does not suspend. At the smallest size (0.25 CU), 744 h × 0.25 = **186 CU-hours, above the 100 included**. With keep-awake on, the quota runs out around day 16, and then the compute stops until next month |
| Two servers on one Neon database | No | Doubles the use and adds the problems of §4 variant C |

**Finding (to act on after approval, FF-1):** the current Render Blueprint runs with `GUARDIX_KEEP_AWAKE=yes`. On
Neon Free that combination cannot last a whole month. Choose one:
- `GUARDIX_KEEP_AWAKE=no`: the demo sleeps after 15 minutes, takes about a minute to wake, and Neon is used only
  while someone is on the site (recommended for a demo), or
- keep it awake and accept a stop near the middle of each month.

Measure the real use on the Neon dashboard for a week before deciding. The 0.25 CU figure is the minimum, and
autoscaling can only raise it.

---

## 3. Agent mTLS on the operator's Ubuntu computer

This is what the code already supports. No security change is needed.

- The agent (`agent/internal/client/client.go`) opens TLS 1.2+ to the **agent TLS name** with the CA built into its
  installer. It presents its device certificate, which `DeviceKeyTrustManager` checks. `strictSni` refuses a Host that
  differs from the TLS name (D-158).
- The agent port (D-179) is a separate HTTPS connector on **one non-loopback IPv4** (`classguard.agent.network-address`,
  `…network-port`). It answers only agent routes. The console and `/health` stay on 127.0.0.1 (D-81).
- `ADDRESS=host:port` (MSI) or `CLASSGUARD_ADDRESS` / `classguard-enroll --address` (DEB) gives the place to connect.
  **The certificate is still checked against the server name.** So any route that carries raw TCP (LAN, port forward,
  TCP relay) keeps mTLS end to end, and the name can be a private one such as `agent.classguard.local`.
- `scripts/local/start.sh --lan` already runs this on port 8444. `database/lan-test/install.sh` installs it as a
  systemd service with a ufw rule.

**Important: `start.sh` and `lan-test` run the *insecure-test* build.** It has the test mark and `PasswordOnlyCompletion`
(sign-in without the second factor). It is for test data only (D-175). A pilot with real school data needs the
production build (`classguard-server.jar`, the same one as on Render) installed as a service. That is implementation
step 3 in §11.

---

## 4. Options for Render + Ubuntu

### Variant A: Render only (as now)
Landing page and demo console. **No agents.** 0 USD. Limited by §2.

### Variant B: everything on Ubuntu, Render for the landing page (recommended for the pilot)
- Ubuntu: production server, console on 127.0.0.1:8443 (D-81), agent port on the LAN address (D-179), PostgreSQL 18 on
  the same computer (no CU limit, no egress limit), backups (§8), part maintenance and retention timers
  (`database/systemd`).
- Console for other admins without changing D-81: an SSH tunnel to the Ubuntu computer
  (`ssh -L 8443:127.0.0.1:8443 user@ubuntu`), over the LAN or a private overlay (§6.4). The console is then opened at
  `https://localhost:8443` on the admin's own computer.
- Render keeps the landing page. Integration is **one way and only public files**: the operator uploads the same
  installers (built for the Ubuntu server) on Render's Agent releases page too, so the landing page's download buttons
  work. They hold no secret: server name, CA, rules public key, release public keys. A computer still joins only with
  a room code made in the Ubuntu console. There is **no API and no credential** between Render and Ubuntu.
- The landing page's contact form keeps writing to Render's database (Neon).

### Variant C: Render console + Ubuntu agent server on one Neon database (not recommended)
Both servers run the same build against one database. Jobs take a lock in `app.job`, so the jobs themselves would work,
but:
- live screen view breaks: pictures are in the memory of the server the agent talks to (`ScreenSessions`), and the
  viewer is on the other server;
- two open pools keep Neon awake, so the quota of §2.2 runs out twice as fast;
- the rules signing key and the agent settings must be the same on both: more secrets in more places;
- running more than one server has never been tested.

### Variant D: Ubuntu only, no Render
Same as B without a public landing page. Use it when Render or Neon quotas run out.

---

## 5. Installers at 0 USD

| Step | Tool | Cost |
|---|---|---|
| Windows MSI | `agent/packaging/windows/build-msi.sh` (Go, `wixl` from msitools, used from Ubuntu) | 0 |
| Linux DEB (amd64, arm64) | `agent/packaging/linux/build-deb.sh` (Go, dpkg-deb) | 0 |
| Server name, CA, rules key, release keys | made on Ubuntu (`prepare-certificates.sh`, `openssl genpkey -algorithm ed25519`, `classguard-release`) | 0 |
| Upload | console → Agent releases (map 6.4, D-264): size and SHA-256 checked, MSI and DEB magic bytes checked | 0 |
| Distribution | the Ubuntu console next to each room code; the Render landing page (variant B) | 0 |
| Local helper | `scripts/local/installers.sh [--lan]` builds both and uploads them for the try-out | 0 |

**Code signing (FF-4).** D-177 requires a bought code-signing certificate before the pilot (about 200 to 500 USD a
year). At 0 USD the options are:
- a self-made test signature (`osslsigncode`), with its certificate added as trusted on each test computer. D-177
  allows this **on test computers only**;
- an unsigned MSI: SmartScreen and the "Unknown publisher" warning appear;
- a free signing program for open-source projects (such as SignPath Foundation) applies only if the agent becomes
  open source: a PO decision, not assumed here.

The DEB is not signed (D-264). The console and the landing page show its SHA-256.

**Download buttons stay honest (requirement 6).** This is already true, and no change is needed:
- the console shows the MSI and DEB commands only when `GET /api/v1/agent-installer` returns a ready installer, and
  otherwise says "No Windows installer has been uploaded for this server yet" (`RoomEnrollmentCodesSection.tsx`);
- the landing page marks a missing installer `aria-disabled` and stops the click (`landing/main.js`).

One small gap: when that request fails for network reasons, the landing page clears the text but leaves the button
active. Implementation step 6 makes it disabled in that case too.

---

## 6. Devices outside the local network (optional, FF-3)

The rule for every option: it must carry **raw TCP without ending TLS**, so that mTLS stays end to end. A relay then
sees only encrypted bytes and cannot pose as the server: the agent checks the server certificate against the CA built
into its installer, and the server checks the device key. D-81 and D-91 do not change: the console is never exposed,
and the agent port speaks only HTTPS.

What does change is the condition of D-179 "the firewall lets only the test computer in". On the internet, the agent
port is open to everyone. Protections that stay: only agent routes answer, a room code is needed to enroll, unknown
devices are refused, there are rate limits (`AgentLimitFilter`), and the names are checked strictly. **FF-3 asks the PO
to allow this.**

| Option | Raw TCP / mTLS | Cost and conditions | Limits | Verdict |
|---|---|---|---|---|
| 6.1 Router port forward (public IPv4) | Yes, direct | 0. Needs a public IPv4 that is not behind CGNAT. Check: router WAN address = public address | The IP changes; the home router is exposed | **Best if available** |
| 6.2 IPv6 direct | Yes | 0 if the ISP gives IPv6 to the server **and** the devices | Many networks lack IPv6; the D-179 connector takes IPv4 only, so this needs a code change (FF-5) | Later |
| 6.3 Free dynamic DNS (DuckDNS and similar) | Only a name | 0 | Use it as `ADDRESS=name.duckdns.org:port` so a changed IP does not break agents; the TLS name stays `agent.…` | With 6.1 |
| 6.4 Tailscale (Personal) | Yes (WireGuard, any TCP) | 0. **Non-commercial use only**; 6 users, devices unlimited (2026). Every device needs the Tailscale client | A real school pilot is likely commercial use, so it is **not allowed on Personal**. Fine for the operator's own test devices and for console access over SSH | Tests only |
| 6.5 playit.gg | Yes (TCP relay) | Free tier: sources disagree on whether custom TCP is free; check playit.gg/pricing | Third-party relay, no SLA; the server sees the relay's address, not the device's | Check first |
| 6.6 bore (bore.pub) | Yes (TCP relay) | 0, open source, no account | Public relay without guarantees; the port is random unless one is asked for | Short tests only |
| ngrok Free TCP | Yes | **Needs card verification** | | **Excluded** (rule 10) |
| Cloudflare Tunnel (TCP) | Only with `cloudflared access` on each device | Needs a domain on Cloudflare (a domain costs money) | | **Excluded** |
| Oracle / Google "always free" VMs | Yes | **Need a card**; risk of charges | | **Excluded** |
| HTTP tunnels (Cloudflare Quick Tunnel, localhost.run, Pinggy HTTP) | **No**: they end TLS | | They break mTLS | **Excluded** |

With a relay (6.5, 6.6), the device's real IP does not reach the server. Audit records and per-address limits see the
relay or the local tunnel client instead. Record this in the pilot's known limits.

---

## 7. LAN test plan: several Windows and Linux devices

Uses the existing helpers: `start.sh --lan`, `installers.sh --lan`, the Windows PC of the PO, Ubuntu VMs with
qemu and cloud-init.

**Setup**
1. On Ubuntu: `scripts/local/start.sh --lan` (or the production service of step 3). Note `LAN_IP:8444`.
2. `ufw allow from <LAN>/24 to any port 8444 proto tcp`. Port 8443 must stay closed to the LAN (D-81).
3. `scripts/local/installers.sh --lan`. Both installers appear as ready on Agent releases.
4. Console: make a room and a room code (D-176, for example 10 uses).

**Enrollment**
5. Windows (2 or more PCs): `msiexec /i ClassGuardAgent-x.y.z.msi /qn ROOMCODE=<code>`. ADDRESS is built in.
6. Linux (2 or more: real PCs or VMs): `sudo CLASSGUARD_ROOM_CODE=<code> apt install ./classguard-agent_x.y.z_amd64.deb`.
7. Expected: each device appears in the room, its heartbeat arrives every 30 s, and its inventory is filled.

**Function**
8. Change the room's rules, then check that every device applies the signed rules (C-4).
9. Send a signed task (D-256) to one device. Expect it to run there only.
10. Screen session with consent (D-270) on one Windows and one Linux device.
11. Restart the server, then check that agents come back without action. Unplug the network for 5 minutes and check
    that the last rules stay in force and the device returns.

**Security (negative tests)**
12. `openssl s_client -connect LAN_IP:8444 -servername agent.classguard.local`: the server asks for a client
    certificate, and offers only TLS 1.2 and 1.3.
13. From another LAN computer: `curl -k https://LAN_IP:8444/api/v1/...` with a console route, and with a wrong
    Host. Expect a refusal (D-179, `strictSni`).
14. `curl http://LAN_IP:8444/`: no plain HTTP answer (D-91). Port 8443 is not reachable from the LAN (D-81).
15. Revoke one device in the console, then check that its next connection is refused.
16. Install with a wrong `ROOMCODE` (refused), and with a used-up or expired code (refused).
17. An installer built with another CA cannot connect: the name or the CA does not match.

Record the evidence (screens, command output) next to the test date, as with the earlier LAN tests.

---

## 8. Limits to accept

| Area | Limit | What to do |
|---|---|---|
| Uptime | A home computer: power cuts, reboots, updates. No SLA | A UPS is not free. Agents keep their last rules and retry, so a short outage only delays reports and tasks |
| Home internet | Upload is often 5 to 20 Mbit/s and can be shared | Heartbeats and rules are small. Screen view and installer downloads are the heavy parts: limit screen sessions to a few at a time |
| NAT / CGNAT | No inbound connections without a public IPv4 | LAN only, or a relay (6.5, 6.6), with FF-3 |
| IP change | The public IP and the LAN IP can change | DuckDNS name in `ADDRESS`. Fix the LAN IP with a DHCP reservation on the router. Rebuild the installers if the address changes |
| Certificates | Own CA (`prepare-certificates.sh`). D-35 (production certificates) is still open | The CA key stays on Ubuntu (600) with an offline copy. Losing it means rebuilding the installers and enrolling every device again. Track the expiry dates |
| Rules and release keys | Ed25519 keys on Ubuntu | Keep offline copies. Change the rules key with D-249 (next key first) |
| Backups | Variant B: `classguard-backup` (stream + daily, age-encrypted, D-213 to D-217) to a second disk or USB. An encrypted copy can also go to a free cloud drive, because the provider cannot read it. Variant A: Neon Free keeps only a short restore window | Run the restore test every 35 days (runbook `docs/operations/BACKUP_AND_RESTORE.md`). Keep the age private key offline |
| Render | 750 h, sleep, 512 MB, restarts | §2.1. One awake service per workspace |
| Neon | 100 CU-h, 1 GB, 5 GB egress | §2.2, FF-1 |
| Tailscale Personal | Non-commercial | Tests and admin access only |
| Code signing | No bought certificate | FF-4: test signature on test computers |
| Real data | Only the production build, never insecure-test | Step 3 |

---

## 9. What works at 0 USD

| Feature | Render (A) | Ubuntu LAN (B) | Ubuntu + internet (B + FF-3) |
|---|---|---|---|
| Landing page, contact form, public HTTPS | ✅ | — (Render keeps it) | — |
| Console: organizations, users, roles, 2FA, audit, reports, subscriptions | ✅ (demo; sleeps without keep-awake) | ✅ (via SSH tunnel for others) | ✅ |
| Installer download buttons (only when an installer is ready) | ✅ (the files of the Ubuntu server, uploaded by hand) | ✅ | ✅ |
| Agent enrollment with a room code | ❌ | ✅ | ✅ |
| Heartbeat, inventory, device list, alerts | ❌ | ✅ | ✅ |
| Signed rules: sites, apps, DNS filter, screen lock | ❌ | ✅ | ✅ |
| Signed remote tasks, software deploy, files to PCs (D-256) | ❌ | ✅ | ✅ |
| Screen view with consent | ❌ | ✅ | ⚠️ limited by upload speed |
| Agent self-update (signed releases) | ❌ | ✅ | ✅ |
| Backups with restore test | ⚠️ Neon short window only | ✅ (second disk) | ✅ |
| 24/7 service | ⚠️ quota (§2) | ⚠️ home computer | ⚠️ home computer + relay |
| Signed MSI without warnings | ❌ (needs a bought certificate) | ❌ | ❌ |
| Commercial pilot over Tailscale | — | — | ❌ (Personal is non-commercial) |

In short: **at 0 USD every product feature works on the LAN with the Ubuntu server.** Internet devices work when the
network has a public IPv4 (port forward), or through a free TCP relay once its terms are confirmed, both with FF-3. The
two things that need money are a signed MSI without warnings, and an uptime guarantee.

---

## 10. Decisions for the Product Owner

| Id | Question | Proposal |
|---|---|---|
| FF-1 | Render keep-awake on Neon Free | Set `GUARDIX_KEEP_AWAKE=no` for the demo (the quota of §2.2) |
| FF-2 | Where does the pilot run? | Variant B: everything on Ubuntu, Render for the landing page |
| FF-3 | May the agent port be reachable from the internet (changes the D-179 firewall condition; D-81 and D-91 unchanged)? | Yes, through a router port forward or a TCP relay that does not end TLS, only after the LAN test of §7 passes |
| FF-4 | Code signing until a certificate is bought | Test signature on test computers (as D-177 allows); no unsigned MSI at a school |
| FF-5 | IPv6 for the agent port | Not now |
| FF-6 | May real school data be on a home computer? | Only with the production build, disk encryption on the Ubuntu computer, backups, and the school's consent |

---

## 11. Implementation plan (after approval)

1. FF-1: change `GUARDIX_KEEP_AWAKE` in `render.yaml` (one line), then watch Neon use for a week.
2. Ubuntu: PostgreSQL 18 service, own CA and certificates (`prepare-certificates.sh` with the final agent name), rules
   and release keys, offline copies.
3. A production install script, in the manner of `database/lan-test/install.sh` but with `classguard-server.jar`
   (production build: second factor required, no test mark) and the systemd timers of `database/systemd`.
4. Installers built for that server, uploaded on the Ubuntu console and on Render (variant B).
5. LAN test of §7 with at least 2 Windows and 2 Linux devices, with evidence.
6. Landing page: keep the download button disabled when the installer request fails (§5).
7. FF-3 only after step 5: port forward or relay, DuckDNS in `ADDRESS`, then repeat tests 12 to 17 over the internet.
8. Backups: `classguard-backup` to a second disk, and the first restore test.

## Sources (checked 2026-12-29)

- Neon Free limits: https://neon.com/faqs/free-plan-limits-and-quotas
- Render Free: https://render.com/docs/free (summaries: https://fastero.com/blog/render-free-tier)
- Tailscale Personal: https://dev.to/ricco020/is-tailscale-free-in-2026-the-personal-plan-limits-and-how-to-count-where-your-tailnet-stands-8
- Tunnels (ngrok card check, Cloudflare TCP, playit.gg): https://pinggy.io/blog/best_ngrok_alternatives/,
  https://space-node.net/blog/ngrok-cloudflare-tunnel-minecraft-server-2026
- Third-party figures can change. Check the providers' own pages again before acting.
