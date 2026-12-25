# ClassGuard

ClassGuard is planned as a **Universal Endpoint Management (UEM)** platform for organizations of
different sizes and types: SMB, enterprise, education and the public sector. Despite the working name
(temporary), it is not only a classroom-management product.

Device scope starts with **Linux** endpoints. Windows follows before the pilot and macOS after it. Servers,
Android/iOS and IoT come in later phases.

## Architecture

- **Server:** modular monolith, Java 21 + Spring Boot (`server/`). Modules talk only through their
  `.api` packages; ArchUnit tests enforce the boundaries.
- **Database:** PostgreSQL 18 (pinned image digest). TLS verify-full, SCRAM-SHA-256 and row-level
  security for tenant isolation (`database/`).
- **Schema changes:** a separate Liquibase migration program with its own account and system user. The
  server never migrates; it refuses to start unless the structure version matches its build.
- **Endpoint agent:** Go (later phase). **Web console:** React + TypeScript (later phase).

## Status

Milestone M1 (platform foundation) is being built part by part. Each part ends only with a Product Owner
acceptance.

| Part | Content | State |
|---|---|---|
| 1–2 | HTTPS server, configuration and secret-file rules | done |
| 3 | PostgreSQL storage, roles, RLS, connection security | accepted (D-125) |
| 4 | Liquibase migration program, structure version | in progress |
| 5–8 | Health endpoint, organizations, audit, identity/sign-in | planned |

## Repository layout

```
server/     Spring Boot server and the migration program (source set "migration")
database/   local PostgreSQL (Docker Compose), setup SQL and scripts
docs/       product, requirements (SRS, acceptance tests), architecture (ADRs) and implementation reports
```

## Local development (M1)

You need Java 21, Docker, and a private secret directory (mode 700, files mode 600) holding
`postgres-admin` and `app-db`:

```bash
export CLASSGUARD_SECRETS_DIR=~/.config/classguard/local-secrets
database/scripts/start.sh            # new TLS material, start PostgreSQL, wait until healthy
database/scripts/setup.sh            # roles, rights, schema, passwords (SCRAM verifiers)
database/scripts/migrate.sh          # apply the change files (migration system user, see the script)
server/scripts/run-local.sh          # start the server over HTTPS
```

Build and all tests (Testcontainers needs Docker):

```bash
cd server && ./gradlew --no-daemon build
```

Secrets are only ever read from files. Never commit secrets, `.env` files or private keys.

## Documentation

- Product decisions: `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`
- Requirements: `docs/requirements/SRS.md`, `docs/requirements/ACCEPTANCE_TESTS.md`
- Architecture decisions: `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md`
- Implementation plan: `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md`
