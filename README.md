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
| 1–2 | HTTPS server, configuration and secret-file rules | accepted (D-115, D-116) |
| 3 | PostgreSQL storage, roles, RLS, connection security | accepted (D-125) |
| 4 | Liquibase migration program, structure version | accepted (D-126); migration system user installed (B-3 closed) |
| 5–6 | Health endpoint, structured logging | accepted (D-128, D-129) |
| 7 | Data model with organizations, audit log | accepted (D-130) |
| 8 | Sign-in foundation | accepted (D-136) |
| 9 | Automated tests, one local check with scans | accepted (D-139) |
| 10 | Local instructions, maintenance timers, reset | implemented; waiting for Product Owner acceptance |

## Repository layout

```
server/     Spring Boot server, the migration, retention and part maintenance programs (own source sets)
database/   local PostgreSQL (Docker Compose), setup SQL, scripts, systemd units for the local timers
scripts/    check.sh (all tests and scans), vm/ (acceptance run on a clean Ubuntu 24.04 virtual machine)
docs/       product, requirements (SRS, acceptance tests), architecture (ADRs) and implementation reports
```

## Local development (M1)

Follow **`docs/LOCAL_DEVELOPMENT.md`**. It covers:
- packages;
- secrets (`prepare-secrets.sh`);
- the build;
- system users and daily timers (sudo);
- start, setup and migration of the database;
- start of the server and `/health`;
- `scripts/check.sh`;
- stop, reset and uninstall;
- troubleshooting.

There is no first account and no sign-in in the local setup yet (D-145).

Secrets are only ever read from files. Never commit secrets, `.env` files or private keys.

## Documentation

- Product decisions: `docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md`
- Requirements: `docs/requirements/SRS.md`, `docs/requirements/ACCEPTANCE_TESTS.md`
- Architecture decisions: `docs/architecture/ARCHITECTURE_DECISION_RECORDS.md`
- Implementation plan: `docs/implementation/PHASE_04_IMPLEMENTATION_READINESS.md`
- Local development: `docs/LOCAL_DEVELOPMENT.md`
