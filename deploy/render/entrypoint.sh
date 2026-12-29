#!/usr/bin/env bash
# Start of the Guardix image on Render (render.yaml, deploy/render/README.md). Each start:
#   1. secrets from Render's environment into files of this user (0600): the server reads secrets only from files;
#   2. a TLS certificate for localhost, made for this start: the server keeps HTTPS on 127.0.0.1 only (D-81, D-91);
#   3. on Neon (D-287) as the database owner: the database, the roles (neon-roles.sh) and their passwords, sent
#      in plain over TLS verify-full (Neon refuses SCRAM verifiers); then the normal migration program, part maintenance and retention;
#   4. the server, nginx on $PORT, and part maintenance and retention again every day while the service runs.
# Environment: DATABASE_URL (the Neon owner's postgresql://… address, direct or pooled), GUARDIX_*_DB_PASSWORD and
# GUARDIX_FAILURE_KEY (render.yaml generates them), optional GUARDIX_DB_NAME (guardix), GUARDIX_RULES_SIGNING_KEY
# (an Ed25519 PEM key), GUARDIX_PUBLIC_ORIGINS (more https:// addresses, such as an own domain), GUARDIX_DATABASE_CA,
# GUARDIX_KEEP_AWAKE (yes: ask the own public address every GUARDIX_KEEP_AWAKE_SECONDS, 600, so the free plan never
# puts the service to sleep after 15 idle minutes; no: let it sleep), GUARDIX_DB_CONNECT_TIMEOUT (seconds, 30, for the
# server, part maintenance and retention to open a connection).
set -euo pipefail
umask 077
G=/opt/guardix
HOME_DIR=/var/lib/guardix
S="$HOME_DIR/secrets"
DB_NAME="${GUARDIX_DB_NAME:-guardix}"
DB_CA="${GUARDIX_DATABASE_CA:-/etc/ssl/certs/ca-certificates.crt}"
SERVER_JAVA="${GUARDIX_JAVA_OPTS:--Xmx256m -Xss512k -XX:MaxMetaspaceSize=160m -XX:+UseSerialGC}"
TOOL_JAVA=(-Xmx96m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:-UsePerfData)

log() { printf 'guardix: %s\n' "$*"; }
fail() { printf 'guardix: %s\n' "$*" >&2; exit 1; }

[[ "$DB_NAME" =~ ^[a-z_][a-z0-9_]{0,62}$ ]] || fail "GUARDIX_DB_NAME: not a valid database name"
[ -n "${DATABASE_URL:-}" ] || fail "DATABASE_URL is missing: the Neon owner's address (postgresql://…)"

# 1. Secret files. Each value leaves the environment of every later process.
rm -rf "$S"; mkdir -m 700 "$S"
secret() { # secret <file> <variable>
    local value="${!2:-}"
    [ -n "$value" ] || fail "$2 is missing"
    printf '%s' "$value" > "$S/$1"
    unset "$2"
}
secret app-db GUARDIX_APP_DB_PASSWORD
secret migration-db GUARDIX_MIGRATION_DB_PASSWORD
secret partition-db GUARDIX_PARTITION_DB_PASSWORD
secret retention-db GUARDIX_RETENTION_DB_PASSWORD
secret operator-setup-db GUARDIX_OPERATOR_SETUP_DB_PASSWORD
secret failure-key GUARDIX_FAILURE_KEY
RULES=()
if [ -n "${GUARDIX_RULES_SIGNING_KEY:-}" ]; then
    secret rules.key GUARDIX_RULES_SIGNING_KEY
    RULES=(--classguard.rules.signing-key-file="$S/rules.key")
fi

# The owner's address: the direct endpoint (the server keeps its own pool and session settings), certificate checked.
OWNER_URL="$(printf '%s' "$DATABASE_URL" | sed 's/-pooler\././')"
unset DATABASE_URL
URL_RE='^postgres(ql)?://([^:@/]+):([^@/]*)@([^/:?]+)(:([0-9]+))?/([^?]+)'
[[ "$OWNER_URL" =~ $URL_RE ]] || fail "DATABASE_URL: expected postgresql://user:password@host/database"
OWNER_USER="${BASH_REMATCH[2]}" DB_HOST="${BASH_REMATCH[4]}" DB_PORT="${BASH_REMATCH[6]:-5432}"
OWNER_DB="${BASH_REMATCH[7]}"
# The owner's password goes to psql only through a password file (never a command line); %xx is decoded.
pass="${BASH_REMATCH[3]}"; pass="$(printf '%b' "${pass//%/\\x}")"; pass="${pass//\\/\\\\}"
printf '%s:%s:*:%s:%s\n' "$DB_HOST" "$DB_PORT" "$OWNER_USER" "${pass//:/\\:}" > "$S/owner-pgpass"
unset OWNER_URL pass BASH_REMATCH
JDBC="jdbc:postgresql://$DB_HOST:$DB_PORT/$DB_NAME"

# psql_db <database> [psql options…]: as the owner, TLS verify-full against the system's authorities.
psql_db() {
    local db="$1"; shift
    PGSSLMODE=verify-full PGSSLROOTCERT="$DB_CA" PGCONNECT_TIMEOUT=20 PGPASSFILE="$S/owner-pgpass" \
        psql -X -q -v ON_ERROR_STOP=1 -h "$DB_HOST" -p "$DB_PORT" -U "$OWNER_USER" -d "$db" "$@"
}
# A sleeping Neon compute can refuse the first connection (08001): try again a few times.
retry() {
    local n
    for n in 1 2 3 4 5; do
        "$@" && return 0
        log "attempt $n failed: $1, trying again in $((n * 3)) s"; sleep $((n * 3))
    done
    return 1
}

# 2. TLS between nginx and the server, inside this container only.
T="$HOME_DIR/tls"
rm -rf "$T"; mkdir -m 700 "$T"
openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -days 30 -subj "/CN=Guardix start CA" \
    -addext basicConstraints=critical,CA:TRUE -addext keyUsage=critical,keyCertSign \
    -keyout "$T/ca.key" -out "$T/ca.crt" 2>/dev/null
openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -subj "/CN=localhost" \
    -keyout "$T/server.key" -out "$T/server.csr" 2>/dev/null
printf 'subjectAltName=DNS:localhost,IP:127.0.0.1\nextendedKeyUsage=serverAuth\n' > "$T/ext"
openssl x509 -req -in "$T/server.csr" -CA "$T/ca.crt" -CAkey "$T/ca.key" -CAcreateserial -days 30 \
    -extfile "$T/ext" -out "$T/server.crt" 2>/dev/null
# The agent TLS name (D-158) behind nginx: agents reach it through Render and sign each request (D-289).
AGENT_NAME=agent.guardix.internal
openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -subj "/CN=$AGENT_NAME" \
    -keyout "$T/agent.key" -out "$T/agent.csr" 2>/dev/null
printf 'subjectAltName=DNS:%s\nextendedKeyUsage=serverAuth\n' "$AGENT_NAME" > "$T/ext"
openssl x509 -req -in "$T/agent.csr" -CA "$T/ca.crt" -CAkey "$T/ca.key" -CAcreateserial -days 30 \
    -extfile "$T/ext" -out "$T/agent.crt" 2>/dev/null
rm -f "$T/ca.key" "$T/server.csr" "$T/agent.csr" "$T/ext"
chmod 600 "$T"/*

# 3. Database on Neon.
log "database $DB_NAME on $DB_HOST"
retry psql_db "$OWNER_DB" -c "SELECT 1" >/dev/null || fail "cannot reach the database (check DATABASE_URL)"
if [ "$(psql_db "$OWNER_DB" -At -c "SELECT count(*) FROM pg_database WHERE datname = '$DB_NAME'")" = 0 ]; then
    psql_db "$OWNER_DB" -c "CREATE DATABASE $DB_NAME TEMPLATE template0 ENCODING 'UTF8'"
fi
"$G/database/neon-roles.sh" "$G/database/roles.sql" | psql_db "$DB_NAME" >/dev/null
for pair in app-db:classguard_app migration-db:classguard_migration partition-db:classguard_partition_maintenance \
        retention-db:classguard_retention operator-setup-db:classguard_operator_setup; do
    file="${pair%%:*}"; role="${pair#*:}"
    # Neon takes only a plain password (it refuses a SCRAM verifier) and hashes it itself. psql reads it from the file
    # into a variable and quotes it: never a command line, never a log; the connection is TLS verify-full.
    printf "\\set pw \`cat '%s'\`\nALTER ROLE %s PASSWORD :'pw';\n" "$S/$file" "$role" | psql_db "$DB_NAME"
done
rm -f "$S/owner-pgpass"

DB_CONNECT_TIMEOUT="${GUARDIX_DB_CONNECT_TIMEOUT:-30}" # seconds for TLS and sign-in; 5 s is too short on a small plan
tool() { # tool <name> <dist> <jar> <secret file> <role> [more settings…]
    local name="$1" dist="$2" jar="$3" file="$4" role="$5"; shift 5
    java "${TOOL_JAVA[@]}" -jar "$G/$dist/$jar" \
        --classguard.$name.url="$JDBC" --classguard.$name.username="$role" \
        --classguard.$name.password-file="$S/$file" --classguard.$name.ca-certificate-file="$DB_CA" "$@"
}
log "migration"
retry tool migration migration-dist classguard-migrate.jar migration-db classguard_migration \
    || fail "the migration failed"
maintenance() {
    retry tool partition partition-dist classguard-partition.jar partition-db classguard_partition_maintenance \
        --classguard.partition.connect-timeout="$DB_CONNECT_TIMEOUT" \
        || log "part maintenance failed; it runs again in a day or at the next start"
    retry tool retention retention-dist classguard-retention.jar retention-db classguard_retention \
        --classguard.retention.connect-timeout="$DB_CONNECT_TIMEOUT" \
        || log "retention failed; it runs again in a day or at the next start"
}
maintenance

# 4. nginx in front of the server: Render's own address and any other public address of this service.
ORIGINS=""
AUDIENCES="" # D-289: the public host names agents may sign their requests for
for origin in ${RENDER_EXTERNAL_URL:-} ${GUARDIX_PUBLIC_ORIGINS:-}; do
    origin="${origin%/}"
    [[ "$origin" =~ ^https://[a-z0-9.-]+(:[0-9]{1,5})?$ ]] || fail "public origin '$origin': expected https://host"
    [[ "$ORIGINS" == *"\"$origin\""* ]] && continue # nginx refuses a map that names one address twice
    ORIGINS+="        \"$origin\" https://localhost:8443;"$'\n'
    host="${origin#https://}"; host="${host%%:*}"
    AUDIENCES="${AUDIENCES:+$AUDIENCES,}$host"
done
[ -n "$ORIGINS" ] || log "no public address known (RENDER_EXTERNAL_URL, GUARDIX_PUBLIC_ORIGINS): sign-in will be refused"
[[ "$PORT" =~ ^[0-9]{2,5}$ ]] || fail "PORT: not a port number"
awk -v port="$PORT" -v ca="$T/ca.crt" -v origins="$ORIGINS" -v agent="$AGENT_NAME" \
    '{gsub("@PORT@", port); gsub("@CA@", ca); gsub("@AGENT_NAME@", agent); if ($0 == "@ORIGINS@") {printf "%s", origins; next} print}' \
    "$G/nginx.conf.template" > "$HOME_DIR/nginx.conf"

AGENTS=()
if [ -n "$AUDIENCES" ]; then
    AGENTS=(--classguard.agent.server-name="$AGENT_NAME" --classguard.agent.certificate-file="$T/agent.crt"
        --classguard.agent.private-key-file="$T/agent.key" --classguard.agent.signed-audiences="$AUDIENCES")
    log "agents: signed requests for $AUDIENCES"
else
    log "no public address known: agents cannot connect"
fi

log "server"
# shellcheck disable=SC2086 # SERVER_JAVA holds several options
java $SERVER_JAVA -jar "$G/classguard-server.jar" \
    --classguard.server.address=127.0.0.1 --classguard.server.port=8443 \
    --server.forward-headers-strategy=native \
    --classguard.tls.certificate-file="$T/server.crt" --classguard.tls.private-key-file="$T/server.key" \
    --classguard.database.application.url="$JDBC" \
    --classguard.database.application.username=classguard_app \
    --classguard.database.application.password-file="$S/app-db" \
    --classguard.database.ca-certificate-file="$DB_CA" \
    --classguard.database.connect-timeout="$DB_CONNECT_TIMEOUT" \
    --classguard.sign-in.failure-key-file="$S/failure-key" \
    "${RULES[@]}" "${AGENTS[@]}" \
    --classguard.console.directory="$G/app" \
    --classguard.landing.directory="$G/site" &
SERVER=$!
nginx -e stderr -c "$HOME_DIR/nginx.conf" -g 'daemon off;' &
NGINX=$!
( while sleep 86400; do maintenance; done ) &
DAILY=$!
# Keep awake: Render counts only requests that come in through its proxy, so the service asks its own public address.
KEEP=""
AWAKE_EVERY="${GUARDIX_KEEP_AWAKE_SECONDS:-600}"
[[ "$AWAKE_EVERY" =~ ^[0-9]{2,5}$ ]] || fail "GUARDIX_KEEP_AWAKE_SECONDS: not a number of seconds"
if [ "${GUARDIX_KEEP_AWAKE:-yes}" = yes ] && [ -n "${RENDER_EXTERNAL_URL:-}" ]; then
    AWAKE_URL="${RENDER_EXTERNAL_URL%/}/welcome/"
    log "keep awake: $AWAKE_URL every $AWAKE_EVERY s"
    ( while sleep "$AWAKE_EVERY"; do
        python3 -I -c 'import sys, urllib.request; urllib.request.urlopen(sys.argv[1], timeout=30).read(1)' \
            "$AWAKE_URL" 2>/dev/null || log "keep awake: $AWAKE_URL did not answer"
    done ) &
    KEEP=$!
fi
trap 'kill "$SERVER" "$NGINX" "$DAILY" $KEEP 2>/dev/null' TERM INT
set +e
wait -n "$SERVER" "$NGINX"
code=$?
kill "$SERVER" "$NGINX" "$DAILY" $KEEP 2>/dev/null
wait
exit "$code"
