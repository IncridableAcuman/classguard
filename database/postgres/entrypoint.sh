#!/bin/sh
# Start of the PostgreSQL container of ClassGuard (M1 part 3). Runs as root inside the container, before
# PostgreSQL. It copies the secret files to a private memory directory owned by the PostgreSQL user, because
# Compose gives file secrets with the owner and mode of the host (the server cannot read a 600 file of the
# developer), and then starts the official entry point with TLS only (P3-7 A).
# The same file is used by the tests (src/test/.../support/TestDatabase.java).
set -eu

SRC=/run/secrets
DST=/run/classguard

install -d -o postgres -g postgres -m 700 "$DST"
install -o postgres -g postgres -m 600 "$SRC/postgres_admin" "$DST/postgres-admin"
install -o postgres -g postgres -m 600 "$SRC/postgres_tls_key" "$DST/server.key"
install -o postgres -g postgres -m 644 "$SRC/postgres_tls_cert" "$DST/server.crt"
install -o postgres -g postgres -m 600 /etc/classguard/pg_hba.conf "$DST/pg_hba.conf"

export POSTGRES_PASSWORD_FILE="$DST/postgres-admin"
export POSTGRES_DB="${POSTGRES_DB:-classguard}"
unset POSTGRES_PASSWORD

exec docker-entrypoint.sh postgres \
    -c listen_addresses='*' \
    -c hba_file="$DST/pg_hba.conf" \
    -c ssl=on \
    -c ssl_cert_file="$DST/server.crt" \
    -c ssl_key_file="$DST/server.key" \
    -c ssl_min_protocol_version=TLSv1.3 \
    -c password_encryption=scram-sha-256 \
    -c log_min_error_statement=panic \
    -c max_slot_wal_keep_size=20GB
