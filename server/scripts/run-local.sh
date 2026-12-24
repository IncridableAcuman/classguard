#!/usr/bin/env bash
# Starts the server locally over HTTPS (M1 part 1; D-79, D-90, D-91).
# For each run, a new test authority and a server certificate valid for one day are made in a new private
# temporary directory outside the repository; the directory is removed when the run ends. The
# certificate is never added to a trust store.
# Database secrets are files in CLASSGUARD_SECRETS_DIR (mode 700, files 600): app-db, migration-db (D-105).
# Part 3: the database must run first (database/scripts/start.sh and setup.sh); the server trusts only the
# database authority in postgres-tls/ca.crt (P3-7 A). The server never needs Docker rights (P3-15): until a
# separate server user exists (needs the Product Owner and an administrator), it warns at the start.
set -euo pipefail

: "${CLASSGUARD_SECRETS_DIR:?set CLASSGUARD_SECRETS_DIR to the local secret directory}"
cd "$(dirname "$0")/.."

# A directory left by an earlier crash is removed first.
find "${TMPDIR:-/tmp}" -maxdepth 1 -type d -name 'classguard-tls-*' -user "$(id -u)" -mmin +1440 \
    -exec rm -rf {} + 2>/dev/null || true
umask 077
TLS_DIR="$(mktemp -d "${TMPDIR:-/tmp}/classguard-tls-XXXXXX")"
trap 'rm -rf "$TLS_DIR"' EXIT INT TERM

cd "$TLS_DIR"
printf 'basicConstraints=CA:FALSE\nkeyUsage=critical,digitalSignature\nextendedKeyUsage=serverAuth\nsubjectAltName=DNS:localhost,IP:127.0.0.1\n' > server.ext
openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -keyout ca.key -out ca.crt -days 1 \
    -subj "/CN=ClassGuard local test CA" -addext basicConstraints=critical,CA:TRUE \
    -addext keyUsage=critical,keyCertSign 2>/dev/null
openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -keyout server.key -out server.csr \
    -subj "/CN=localhost" 2>/dev/null
openssl x509 -req -in server.csr -CA ca.crt -CAkey ca.key -CAcreateserial -out server.crt -days 1 \
    -extfile server.ext 2>/dev/null
rm -f ca.key server.csr ca.srl
chmod 600 server.key
cd - >/dev/null
echo "Test authority of this run: $TLS_DIR/ca.crt (give it to a test client explicitly)"

./gradlew --no-daemon bootRun --args="\
--classguard.tls.certificate-file=$TLS_DIR/server.crt \
--classguard.tls.private-key-file=$TLS_DIR/server.key \
--classguard.database.application.url=jdbc:postgresql://127.0.0.1:5442/classguard \
--classguard.database.application.username=classguard_app \
--classguard.database.application.password-file=$CLASSGUARD_SECRETS_DIR/app-db \
--classguard.database.migration.url=jdbc:postgresql://127.0.0.1:5442/classguard \
--classguard.database.migration.username=classguard_migration \
--classguard.database.migration.password-file=$CLASSGUARD_SECRETS_DIR/migration-db \
--classguard.database.ca-certificate-file=$CLASSGUARD_SECRETS_DIR/postgres-tls/ca.crt"
