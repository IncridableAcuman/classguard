# Guardix on Render

One web service, `guardix` → **https://guardix.onrender.com** (Render adds a suffix if the name is taken):

| Address | What |
|---|---|
| `/` → `/welcome/` | the public site |
| `/sign-in`, `/dashboard`, … | the web app |
| `/api/v1/…`, `/health` | the API |

The database is **Neon** (D-287). Files: `render.yaml` (Blueprint), `Dockerfile`, `.dockerignore`, `deploy/render/`.

## How it runs

- The image holds the **normal** server, never the insecure-test build, together with the migration, part
  maintenance, retention and operator setup programs, the built web app and the site.
- The server keeps its rules (D-81, D-91): it uses HTTPS on `127.0.0.1:8443` only. nginx is the only process that
  listens on Render's `$PORT`. It passes each request to the server over TLS and checks the server's certificate
  against a CA made at each start. The browser's `Origin` is mapped to the server's own origin only when it is
  exactly this service's public address (`RENDER_EXTERNAL_URL`, `GUARDIX_PUBLIC_ORIGINS`). Every other `Origin` is
  passed on unchanged, so the server refuses it.
- On every start, connected as the Neon owner, the image does these steps:
  1. creates the database (`guardix`) when it is missing;
  2. applies `roles.sql` through `neon-roles.sh`;
  3. sets the role passwords over TLS (Neon takes only plain passwords and hashes them itself);
  4. runs the normal migration program;
  5. runs part maintenance and retention. While the service is up it runs them again every day.
- Secrets reach the programs only as files with mode 0600 in `/var/lib/guardix/secrets`.

## Deploy

1. In Neon, create a **new project only for this service** (free plan). Do not reuse the project of
   `scripts/local/start.sh --neon`: the roles are shared within a project, so each side would reset the other's
   passwords, and that database carries the test mark that the normal server refuses. Copy the owner's connection
   string (`postgresql://neondb_owner:…@ep-….neon.tech/neondb?sslmode=require`).
2. In Render, choose **New → Blueprint**, select this repository, then paste the Neon string into `DATABASE_URL`.
   `GUARDIX_PUBLIC_ORIGINS` can stay empty. Render generates the other secrets once.
3. Wait for `/health`. The first start also applies every change file.

## First Platform Operator

The free plan has no shell, and a one-time password must never go to the logs. Create the first operator from your
own computer:

```bash
cd server && ./gradlew -q installOperatorSetup
read -rsp 'GUARDIX_OPERATOR_SETUP_DB_PASSWORD from Render: ' P; printf '%s' "$P" > ~/guardix-op-db; unset P; chmod 600 ~/guardix-op-db
java -jar build/operator-setup-dist/classguard-operator-setup.jar --action=create --email=<e-mail> --name='<name>' \
  --classguard.operator-setup.url=jdbc:postgresql://<ep-….neon.tech>:5432/guardix \
  --classguard.operator-setup.username=classguard_operator_setup \
  --classguard.operator-setup.password-file=$HOME/guardix-op-db \
  --classguard.operator-setup.ca-certificate-file=/etc/ssl/certs/ca-certificates.crt
rm ~/guardix-op-db
```

The command prints a one-time password. Sign in at `https://guardix.onrender.com/sign-in?operator`.

## Agent installers (0 USD)

The download buttons of the landing page and of the room codes work once an operator has uploaded the installers:

```bash
scripts/deploy/render-installers.sh            # --host <name> for another address, --rules-key <pem> for a known key
```

It builds the Windows MSI and the Linux .deb for `guardix.onrender.com` in signed mode, and makes once a release key
and a rules key in `~/.local/share/guardix-production/secrets`. Then:
1. put the text of `rules.key` into Render as `GUARDIX_RULES_SIGNING_KEY` (without it the rules route answers 503);
2. sign in at `/sign-in?operator` → Agent releases → Installers, upload both files.

## Limits

- **Agents connect with signed requests (D-289).** Render ends TLS at its own proxy, so the device key cannot be shown
  in the TLS handshake; the agent signs each request with it instead, and nginx passes `/agent/` to the server's agent
  TLS name (`agent.guardix.internal`, made at each start). The public host names of `RENDER_EXTERNAL_URL` and
  `GUARDIX_PUBLIC_ORIGINS` are the accepted audiences. Installers for this service: see "Agent installers" below.
- On the free plan, Render puts a service to sleep after 15 minutes without requests. `GUARDIX_KEEP_AWAKE=yes`
  (render.yaml) makes the service ask its own address (`/welcome/`) every 10 minutes, so it stays awake; set it to
  `no` to let it sleep. One awake service uses about 744 of the 750 free instance hours a month. The server keeps
  its database connections open, so the Neon compute stays awake too: watch the Neon project's compute hours.
  It has 512 MB of memory. If the server runs out of memory, choose the `starter` plan, which costs money and needs
  the Product Owner's approval, or tune `GUARDIX_JAVA_OPTS`.
- The optional `GUARDIX_RULES_SIGNING_KEY` takes an Ed25519 PEM key (`openssl genpkey -algorithm ed25519`). Without
  it, the agent rules route answers 503.
