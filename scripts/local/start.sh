#!/usr/bin/env bash
# Runs ClassGuard on this computer to try it (test data only, no sudo, no Docker):
#   scripts/local/start.sh            start (builds the first time)
#   scripts/local/start.sh --build    build the server and the console again, then start
#   scripts/local/start.sh --reset    empty the database (a new test school), then start
#   scripts/local/start.sh --neon     the database on Neon (hosted PostgreSQL, D-287) instead of the own cluster: the
#                                     owner's address in secrets/neon-url (postgresql://neondb_owner:…@ep-….neon.tech/
#                                     neondb?sslmode=require); the database classguard is made there
#   scripts/local/start.sh --lan      agents of other computers too: an agent-only port (PORT+1, 8444) on this
#                                     computer's local network address (D-179); the console stays on 127.0.0.1 (D-81)
#   scripts/local/installers.sh       build and upload the agent installers (the landing page's download links)
#   scripts/local/stop.sh             stop the database (Ctrl+C stops the server)
# A test Platform Operator (operator@classguard.test, password in operator-password) creates organizations.
# Everything lives in ~/.local/share/classguard-local (700): certificates and secrets (database/lan-test/
# prepare-certificates.sh), the rules signing key, an own PostgreSQL 18 cluster on 127.0.0.1:55450, the database
# classguard with the test mark, and the test school "Sinov maktabi". The server is the insecure-test build on
# https://localhost:8443 (HTTPS only: the session cookies need it); agents reach it on the same port with the name
# agent.classguard.local. Sign in: organization sinov, the owner's e-mail (owner@sinov.test, or your own: put it in
# owner-email of that directory, or start once with CLASSGUARD_OWNER_EMAIL=you@example.org), password in
# owner-password (both shown here).
set -euo pipefail
[ "$(id -u)" != 0 ] || { echo "run as your own user, not as root" >&2; exit 1; }
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DIR="${CLASSGUARD_LOCAL_DIR:-$HOME/.local/share/classguard-local}"
PG="${CLASSGUARD_PG_BIN:-/usr/lib/postgresql/18/bin}"
PGPORT="${CLASSGUARD_LOCAL_PGPORT:-55450}"
PORT="${CLASSGUARD_LOCAL_PORT:-8443}"
AGENT_NAME=agent.classguard.local
DIST="$ROOT/server/build/insecure-test-dist"
CONSOLE="$ROOT/console/dist"
BUILD=no RESET=no LAN=no NEON=no
for a in "$@"; do
    case "$a" in
        --build) BUILD=yes ;;
        --reset) RESET=yes ;;
        --lan) LAN=yes ;;
        --neon) NEON=yes ;;
        *) echo "unknown option $a (use --build, --reset, --lan or --neon)" >&2; exit 2 ;;
    esac
done
AGENT_NET=()
if [ "$LAN" = yes ]; then
    LAN_IP="$(ip -4 route get 1.1.1.1 2>/dev/null | sed -n 's/.* src \([0-9.]*\).*/\1/p')"
    [ -n "$LAN_IP" ] || { echo "--lan: no local network address found" >&2; exit 1; }
    AGENT_NET=(--classguard.agent.network-address="$LAN_IP" --classguard.agent.network-port=$((PORT + 1)))
fi
TOOLS=(java openssl npm python3 psql)
[ "$NEON" = yes ] || TOOLS+=("$PG/initdb" "$PG/pg_ctl")
for tool in "${TOOLS[@]}"; do
    command -v "$tool" >/dev/null || { echo "missing: $tool" >&2; exit 1; }
done
umask 077
mkdir -p "$DIR"; chmod 700 "$DIR"
if [ -n "${CLASSGUARD_OWNER_EMAIL:-}" ]; then
    printf '%s\n' "$CLASSGUARD_OWNER_EMAIL" | tr 'A-Z' 'a-z' > "$DIR/owner-email"
fi
OWNER_EMAIL="$(cat "$DIR/owner-email" 2>/dev/null || echo owner@sinov.test)"
[[ "$OWNER_EMAIL" =~ ^[a-z0-9._%+-]+@[a-z0-9.-]+$ ]] || { echo "bad owner e-mail in $DIR/owner-email" >&2; exit 1; }

echo "== 1/5 build"
if [ "$BUILD" = yes ] || [ ! -f "$DIST/classguard-insecure-test.jar" ]; then
    (cd "$ROOT/server" && ./gradlew -q installInsecureTest)
fi
# The console is rebuilt when its sources changed after the last build, so the browser never gets an old bundle.
if [ "$BUILD" = yes ] || [ ! -f "$CONSOLE/index.html" ] \
    || [ -n "$(find "$ROOT/console/src" "$ROOT/console/index.html" "$ROOT/console/package.json" -newer "$CONSOLE/index.html" -print -quit)" ]; then
    (cd "$ROOT/console" && { [ -d node_modules ] || npm ci; } && npm run -s build >/dev/null)
fi

echo "== 2/5 certificates and secrets"
CLASSGUARD_LAN_TEST_DIR="$DIR/secrets" "$ROOT/database/lan-test/prepare-certificates.sh" "$AGENT_NAME" 127.0.0.1 >/dev/null
S="$DIR/secrets"
if [ ! -s "$S/rules.key" ]; then
    openssl genpkey -algorithm ed25519 -out "$S/rules.key" 2>/dev/null
    openssl pkey -in "$S/rules.key" -pubout -out "$S/rules-public.pem"
fi
chmod 700 "$S"; chmod 600 "$S"/*

if [ "$NEON" = yes ]; then
    # D-287: Neon (hosted PostgreSQL 18). The direct address (not the pooler: the server keeps its own pool and
    # session settings); the certificate is checked against the system's authorities (verify-full).
    [ -s "$S/neon-url" ] || { echo "--neon: put the Neon address (postgresql://…) into $S/neon-url" >&2; exit 1; }
    NEON_URL="$(sed 's/-pooler\././' "$S/neon-url")"
    DB_HOST="$(printf '%s' "$NEON_URL" | sed -n 's|^postgres[a-z]*://[^@]*@\([^/:?]*\).*|\1|p')"
    [ -n "$DB_HOST" ] || { echo "--neon: no host in $S/neon-url" >&2; exit 1; }
    DB_PORT=5432
    DB_CA=/etc/ssl/certs/ca-certificates.crt
    ADMIN_DB="$(printf '%s' "$NEON_URL" | sed -n 's|^[^@]*@[^/]*/\([^?]*\).*|\1|p')"
    echo "== 3/5 database on Neon ($DB_HOST)"
    # psql_db <database> [psql options…]: as the Neon owner; "postgres" means the owner's own database.
    psql_db() {
        local db="$1"; shift
        [ "$db" = postgres ] && db="$ADMIN_DB"
        psql -X -q -v ON_ERROR_STOP=1 "$(printf '%s' "$NEON_URL" | sed "s|/$ADMIN_DB?|/$db?|")" "$@"
    }
    # The Neon owner is no superuser: it may not name SUPERUSER attributes or give the database to postgres, and it
    # needs SET and INHERIT on the roles that own schemas (it made them, so it holds their ADMIN option).
    roles_sql() {
        sed -e "s/OWNER TO postgres/OWNER TO CURRENT_USER/" -e "s/ NOSUPERUSER//" "$ROOT/database/setup/roles.sql" |
            awk '{print} /^\$\$;$/ && !done {print "GRANT classguard_migration, classguard_partition_owner," \
                " classguard_lookup_owner TO CURRENT_USER WITH INHERIT TRUE, SET TRUE;"; done=1}'
    }
else
    echo "== 3/5 database cluster on 127.0.0.1:$PGPORT"
    if [ ! -s "$DIR/pg/PG_VERSION" ]; then
        "$PG/initdb" -D "$DIR/pg" -U postgres --auth-local=trust --auth-host=reject -E UTF8 --locale=C.UTF-8 >/dev/null
        cp "$S/database.crt" "$DIR/pg/server.crt"; cp "$S/database.key" "$DIR/pg/server.key"
        cat >> "$DIR/pg/postgresql.conf" <<CONF
listen_addresses = '127.0.0.1'
port = $PGPORT
unix_socket_directories = '$DIR'
ssl = on
ssl_cert_file = 'server.crt'
ssl_key_file = 'server.key'
password_encryption = scram-sha-256
CONF
        cat > "$DIR/pg/pg_hba.conf" <<HBA
local   all        postgres                                         trust
hostssl classguard classguard_app,classguard_migration,classguard_operator_setup 127.0.0.1/32 scram-sha-256
HBA
    fi
    # D-246: clusters made before the operator setup command get its sign-in line.
    if ! grep -q classguard_operator_setup "$DIR/pg/pg_hba.conf"; then
        sed -i 's/classguard_app,classguard_migration /classguard_app,classguard_migration,classguard_operator_setup /' \
            "$DIR/pg/pg_hba.conf"
        "$PG/pg_ctl" -D "$DIR/pg" reload >/dev/null 2>&1 || true
    fi
    "$PG/pg_ctl" -D "$DIR/pg" status >/dev/null 2>&1 || "$PG/pg_ctl" -D "$DIR/pg" -l "$DIR/pg.log" -w start >/dev/null
    PSQL=(psql -X -q -v ON_ERROR_STOP=1 -h "$DIR" -p "$PGPORT" -U postgres)
    DB_HOST=127.0.0.1 DB_PORT=$PGPORT DB_CA="$S/ca.crt"
    psql_db() { local db="$1"; shift; "${PSQL[@]}" -d "$db" "$@"; }
    roles_sql() { cat "$ROOT/database/setup/roles.sql"; }
fi

echo "== 4/5 database and test school"
if [ "$RESET" = yes ]; then
    psql_db postgres -c "DROP DATABASE IF EXISTS classguard WITH (FORCE)"
fi
if [ "$(psql_db postgres -At -c "SELECT count(*) FROM pg_database WHERE datname = 'classguard'")" = 0 ]; then
    psql_db postgres -c "CREATE DATABASE classguard TEMPLATE template0 ENCODING 'UTF8'"
    roles_sql | psql_db classguard >/dev/null
    psql_db classguard < "$ROOT/database/setup/test-mark.sql" >/dev/null
else
    # Roles added later (such as classguard_operator_setup, D-246) before the change files that need them.
    roles_sql | psql_db classguard >/dev/null
fi
[ -s "$S/operator-setup-db" ] || head -c 24 /dev/urandom | base64 | tr -d '/+=\n' > "$S/operator-setup-db"
for role in app migration operator-setup; do
    printf "ALTER ROLE classguard_%s PASSWORD '%s';\n" "${role//-/_}" "$(cat "$S/$role-db")" | psql_db classguard
done
java -jar "$DIST/classguard-insecure-test-migrate.jar" \
    --classguard.migration.url=jdbc:postgresql://$DB_HOST:$DB_PORT/classguard \
    --classguard.migration.username=classguard_migration \
    --classguard.migration.password-file="$S/migration-db" \
    --classguard.migration.ca-certificate-file="$DB_CA" 2>&1 | tail -1
if [ "$(psql_db classguard -At -c "SELECT count(*) FROM app.organization WHERE sign_in_name = 'sinov'")" = 0 ]; then
    [ -s "$DIR/owner-password" ] || head -c 18 /dev/urandom | base64 | tr -d '/+=\n' > "$DIR/owner-password"
    HASH="$(java -cp "$DIST/classguard-insecure-test.jar:$DIST/lib/*" "$ROOT/database/lan-test/HashPassword.java" < "$DIR/owner-password")"
    psql_db classguard <<SQL
WITH o AS (INSERT INTO app.organization (id, sign_in_name, display_name, state, created_at, revision)
           VALUES (gen_random_uuid(), 'sinov', 'Sinov maktabi', 'active', now(), 1) RETURNING id),
     c AS (INSERT INTO app.organization_chain (organization_id, last_position, last_value)
           SELECT id, 0, repeat('0', 64) FROM o)
INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at, revision)
SELECT id, gen_random_uuid(), '$OWNER_EMAIL', 'Sinov egasi', 'owner', 'active', '$HASH', now(), 1 FROM o;
SQL
    unset HASH
fi
# A test Platform Operator: creates organizations and their first owner's login with a one-time password (D-232).
# The product has no operator command yet (D-64), so the local try-out puts one in, like the test owner above.
OPERATOR_EMAIL=operator@classguard.test
if [ "$(psql_db classguard -At -c "SELECT count(*) FROM app.operator_account WHERE email = '$OPERATOR_EMAIL'")" = 0 ]; then
    [ -s "$DIR/operator-password" ] || head -c 18 /dev/urandom | base64 | tr -d '/+=\n' > "$DIR/operator-password"
    HASH="$(java -cp "$DIST/classguard-insecure-test.jar:$DIST/lib/*" "$ROOT/database/lan-test/HashPassword.java" < "$DIR/operator-password")"
    psql_db classguard -c "INSERT INTO app.operator_account (id, email, name, state, password_hash, created_at,
        completed_at, revision) VALUES (gen_random_uuid(), '$OPERATOR_EMAIL', 'Sinov operatori', 'active', '$HASH', now(), now(), 1)" >/dev/null
    unset HASH
fi
# The owner signs in with the e-mail of owner-email (changed there, it moves to the existing owner).
psql_db classguard -c "UPDATE app.user_account u SET email = '$OWNER_EMAIL' FROM app.organization o
    WHERE o.id = u.organization_id AND o.sign_in_name = 'sinov' AND u.email <> '$OWNER_EMAIL'
    AND u.id = (SELECT f.id FROM app.user_account f WHERE f.organization_id = o.id AND f.role = 'owner'
                ORDER BY f.created_at, f.id LIMIT 1)
    AND NOT EXISTS (SELECT 1 FROM app.user_account x WHERE x.organization_id = o.id AND x.email = '$OWNER_EMAIL')" >/dev/null

echo "== 5/5 server"
cat <<INFO

  Open   https://localhost:$PORT   (accept the test certificate warning once)
  Site   https://localhost:$PORT/welcome/   (the landing page; its contact form lands under Inquiries)
  Sign in: organization  sinov
           e-mail        $OWNER_EMAIL
           password      $(cat "$DIR/owner-password")
  Operator (organizations, their logins and one-time passwords):
           https://localhost:$PORT/sign-in?operator
           e-mail        $OPERATOR_EMAIL
           password      $(cat "$DIR/operator-password")
  New operator (D-246, prints a one-time password):
           java -jar $DIST/classguard-insecure-test-operator-setup.jar --action=create --email=<e-mail> --name=<name> \\
             --classguard.operator-setup.url=jdbc:postgresql://$DB_HOST:$DB_PORT/classguard \\
             --classguard.operator-setup.username=classguard_operator_setup \\
             --classguard.operator-setup.password-file=$S/operator-setup-db \\
             --classguard.operator-setup.ca-certificate-file=$DB_CA
  Stop: Ctrl+C here$([ "$NEON" = yes ] || echo ", then scripts/local/stop.sh for the database").
  Agent: server $AGENT_NAME:$PORT, CA $S/ca.crt, rules key $S/rules-public.pem
  Agent installers (download links of the landing page): scripts/local/installers.sh$([ "$LAN" = yes ] && echo " --lan")$([ "$LAN" = yes ] && printf '\n  Agents of other computers: %s:%s (agent routes only; open this port in a firewall if one is on)' "$LAN_IP" $((PORT + 1)))

INFO
cd "$DIST"
exec java -Xmx512m -cp "classguard-insecure-test.jar:lib/*" uz.classguard.insecure.InsecureTestApplication \
    --classguard.server.address=127.0.0.1 --classguard.server.port=$PORT "${AGENT_NET[@]}" \
    --classguard.tls.certificate-file="$S/console.crt" --classguard.tls.private-key-file="$S/console.key" \
    --classguard.agent.server-name=$AGENT_NAME \
    --classguard.agent.certificate-file="$S/agent.crt" --classguard.agent.private-key-file="$S/agent.key" \
    --classguard.database.application.url=jdbc:postgresql://$DB_HOST:$DB_PORT/classguard \
    --classguard.database.application.username=classguard_app \
    --classguard.database.application.password-file="$S/app-db" \
    --classguard.database.ca-certificate-file="$DB_CA" \
    --classguard.sign-in.failure-key-file="$S/failure-key" \
    --classguard.rules.signing-key-file="$S/rules.key" \
    --classguard.console.directory="$CONSOLE" \
    --classguard.landing.directory="$ROOT/landing"
