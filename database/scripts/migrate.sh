#!/usr/bin/env bash
# Part 4 (D-94, P3-11): runs the installed migration program as the system user classguard-migrate against the
# local database. Asks for your sudo password. The migration password stays in /etc/classguard/migrate; only the
# database certificate authority of this run is copied there (it is new after every start.sh).
set -euo pipefail
source "$(dirname "$0")/common.sh"
require_private_dir "$CLASSGUARD_SECRETS_DIR"
CA="$CLASSGUARD_SECRETS_DIR/postgres-tls/ca.crt"
[ -f "$CA" ] || { echo "$CA: missing; run database/scripts/start.sh first" >&2; exit 1; }
sudo install -o root -g classguard-migrate -m 640 "$CA" /etc/classguard/migrate/database-ca.crt
sudo -u classguard-migrate -- /usr/bin/java -jar /opt/classguard/migrate/classguard-migrate.jar \
    --classguard.migration.url=jdbc:postgresql://127.0.0.1:5442/classguard \
    --classguard.migration.username=classguard_migration \
    --classguard.migration.password-file=/etc/classguard/migrate/migration-db \
    --classguard.migration.ca-certificate-file=/etc/classguard/migrate/database-ca.crt
