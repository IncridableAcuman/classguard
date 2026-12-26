#!/usr/bin/env bash
# LAN test of the Windows agent (D-180), step 3, as the developer (a superuser of the cluster on 5432, no sudo),
# after install.sh:
#   database/lan-test/prepare-database.sh
# Makes the test database classguard_lan with the ClassGuard roles (setup/roles.sql) and the test mark, sets the
# passwords of classguard_app and classguard_migration as SCRAM verifiers (the passwords stay in files), applies
# every change file with the insecure-test migration program over TLS (verify-full), and creates the test school
# "Sinov maktabi" with the owner owner@sinov.test; its password is written to owner-password in the lan-test
# directory and never shown. No other database of the cluster is touched. Can run again.
set -euo pipefail
[ "$(id -u)" != 0 ] || { echo "run as the developer, not as root" >&2; exit 1; }
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$HERE/../.."
DIST="$ROOT/server/build/insecure-test-dist"
DIR="${CLASSGUARD_LAN_TEST_DIR:-$HOME/.config/classguard/lan-test}"
DB=classguard_lan
PSQL=(psql -X -q -v ON_ERROR_STOP=1 -h /var/run/postgresql -p 5432)
umask 077

if [ "$("${PSQL[@]}" -At -d postgres -c "SELECT count(*) FROM pg_database WHERE datname = '$DB'")" = 0 ]; then
    "${PSQL[@]}" -d postgres -c "CREATE DATABASE $DB TEMPLATE template0 ENCODING 'UTF8' LC_COLLATE 'C.UTF-8' LC_CTYPE 'C.UTF-8'"
fi
"${PSQL[@]}" -d "$DB" < "$ROOT/database/setup/roles.sql"
"${PSQL[@]}" -d "$DB" < "$ROOT/database/setup/test-mark.sql"
for role in app migration; do
    VERIFIER="$(python3 -I "$ROOT/database/scripts/scram_verifier.py" < "$DIR/$role-db")"
    printf "ALTER ROLE classguard_%s PASSWORD '%s';\n" "$role" "$VERIFIER" | "${PSQL[@]}" -d "$DB"
    unset VERIFIER
done

java -jar "$DIST/classguard-insecure-test-migrate.jar" \
    --classguard.migration.url=jdbc:postgresql://127.0.0.1:5432/$DB \
    --classguard.migration.username=classguard_migration \
    --classguard.migration.password-file="$DIR/migration-db" \
    --classguard.migration.ca-certificate-file="$DIR/ca.crt" 2>&1 | tail -1

if [ "$("${PSQL[@]}" -At -d "$DB" -c "SELECT count(*) FROM app.organization WHERE sign_in_name = 'sinov'")" = 0 ]; then
    [ -s "$DIR/owner-password" ] || head -c 18 /dev/urandom | base64 | tr -d '/+=\n' > "$DIR/owner-password"
    HASH="$(java -cp "$DIST/classguard-insecure-test.jar:$DIST/lib/*" "$HERE/HashPassword.java" < "$DIR/owner-password")"
    "${PSQL[@]}" -d "$DB" <<SQL
WITH o AS (INSERT INTO app.organization (id, sign_in_name, display_name, state, created_at, revision)
           VALUES (gen_random_uuid(), 'sinov', 'Sinov maktabi', 'active', now(), 1) RETURNING id),
     c AS (INSERT INTO app.organization_chain (organization_id, last_position, last_value)
           SELECT id, 0, repeat('0', 64) FROM o)
INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at, revision)
SELECT id, gen_random_uuid(), 'owner@sinov.test', 'Sinov egasi', 'owner', 'active', '$HASH', now(), 1 FROM o;
SQL
    unset HASH
fi
echo "database $DB ready (structure version $("${PSQL[@]}" -At -d "$DB" -c 'SELECT version FROM app.structure_version'));" \
    "console: organization sinov, owner@sinov.test, password in $DIR/owner-password"
