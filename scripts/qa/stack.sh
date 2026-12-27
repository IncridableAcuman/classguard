#!/usr/bin/env bash
# The QA stack of map 21 (load test, penetration test, E2E): the whole product on this computer with test data, on
# own ports so it runs beside scripts/local/start.sh. It is scripts/local/start.sh with another folder and ports.
#   scripts/qa/stack.sh up      build if needed, start database and server in the background, wait until ready
#   scripts/qa/stack.sh down    stop the server and the database (data stays)
#   scripts/qa/stack.sh restart a new server process on the same database (in-memory request limits start empty)
#   scripts/qa/stack.sh reset   down, remove the folder (a new empty test school at the next up)
#   scripts/qa/stack.sh env     print the values the QA tools need (as shell assignments)
# Folder: CLASSGUARD_QA_DIR (default ~/.local/share/classguard-qa). Ports: CLASSGUARD_QA_PORT (8473) and
# CLASSGUARD_QA_PGPORT (55470). Never point it at a real database: the server is the insecure-test build.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DIR="${CLASSGUARD_QA_DIR:-$HOME/.local/share/classguard-qa}"
PORT="${CLASSGUARD_QA_PORT:-8473}"
PGPORT="${CLASSGUARD_QA_PGPORT:-55470}"
export CLASSGUARD_LOCAL_DIR="$DIR" CLASSGUARD_LOCAL_PORT="$PORT" CLASSGUARD_LOCAL_PGPORT="$PGPORT"

server_pid() {
    local pid
    pid="$(cat "$DIR/server.pid" 2>/dev/null || true)"
    # Only our own server: the process must still be the insecure-test java with our port.
    if [ -n "$pid" ] && tr '\0' ' ' < "/proc/$pid/cmdline" 2>/dev/null | grep -q "InsecureTestApplication.*port=$PORT"; then
        echo "$pid"
    fi
}

# Accounts, idempotent. QA tools ($DIR/accounts, <name>-email and <name>-password): owner of sinov (from start.sh),
# reader (read_only) and lockout (read_only; the penetration test locks it) in sinov, other-owner of a second
# organization boshqa. Playwright E2E ($DIR/e2e-accounts, <name>-password, as console/e2e expects): owner, admin
# (it_administrator) and reader (read_only) @e2e.test in e2e-school, other@e2e.test (owner) in e2e-other.
seed() {
    local A="$DIR/accounts" E="$DIR/e2e-accounts"
    mkdir -p "$A" "$E"; chmod 700 "$A" "$E"
    cp "$DIR/owner-password" "$A/owner-password"
    cat "$DIR/owner-email" 2>/dev/null > "$A/owner-email" || true
    [ -s "$A/owner-email" ] || echo owner@sinov.test > "$A/owner-email"
    local org
    for org in "boshqa Boshqa maktab" "e2e-school E2E school" "e2e-other E2E other"; do
        organization ${org}
    done
    account "$A" reader sinov reader@sinov.test read_only "Reader"
    account "$A" lockout sinov lockout@sinov.test read_only "Lockout"
    account "$A" other-owner boshqa owner@boshqa.test owner "Boshqa Owner"
    # The display names are what console/e2e expects in audit records and version lists.
    account "$E" owner e2e-school owner@e2e.test owner "Olim Owner"
    account "$E" admin e2e-school admin@e2e.test it_administrator "Ilhom IT"
    account "$E" reader e2e-school reader@e2e.test read_only "Rano Reader"
    account "$E" other e2e-other other@e2e.test owner "Other Owner"
    chmod 600 "$A"/* "$E"/*
}

psql_admin() { psql -X -q -v ON_ERROR_STOP=1 -h "$DIR" -p "$PGPORT" -U postgres -d classguard "$@"; }

organization() { # sign-in-name display name...
    local name="$1"; shift
    psql_admin -v name="$name" -v display="$*" <<'SQL'
INSERT INTO app.organization (id, sign_in_name, display_name, state, created_at, revision)
SELECT gen_random_uuid(), :'name', :'display', 'active', now(), 1
WHERE NOT EXISTS (SELECT 1 FROM app.organization WHERE sign_in_name = :'name');
INSERT INTO app.organization_chain (organization_id, last_position, last_value)
SELECT id, 0, repeat('0', 64) FROM app.organization o WHERE sign_in_name = :'name'
AND NOT EXISTS (SELECT 1 FROM app.organization_chain c WHERE c.organization_id = o.id);
SQL
}

account() { # folder name organization e-mail role display-name
    local folder="$1" name="$2" org="$3" mail="$4" role="$5" display="$6" hash
    local DIST="$ROOT/server/build/insecure-test-dist"
    echo "$mail" > "$folder/$name-email"
    [ -s "$folder/$name-password" ] || head -c 18 /dev/urandom | base64 | tr -d '/+=\n' > "$folder/$name-password"
    hash="$(java -cp "$DIST/classguard-insecure-test.jar:$DIST/lib/*" "$ROOT/database/lan-test/HashPassword.java" < "$folder/$name-password")"
    psql_admin -v org="$org" -v mail="$mail" -v role="$role" -v hash="$hash" -v display="$display" <<'SQL'
INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at, revision)
SELECT o.id, gen_random_uuid(), :'mail', :'display', :'role', 'active', :'hash', now(), 1
FROM app.organization o WHERE o.sign_in_name = :'org'
ON CONFLICT (organization_id, email) DO UPDATE SET password_hash = EXCLUDED.password_hash, name = EXCLUDED.name;
SQL
}

ready() { curl -ks -o /dev/null -w '%{http_code}' "https://127.0.0.1:$PORT/health" 2>/dev/null | grep -q '^200$'; }

case "${1:-}" in
    up)
        if [ -n "$(server_pid)" ] && ready; then seed; echo "already running on https://127.0.0.1:$PORT"; exit 0; fi
        mkdir -p "$DIR"; chmod 700 "$DIR"
        setsid nohup "$ROOT/scripts/local/start.sh" > "$DIR/server.log" 2>&1 < /dev/null &
        pid=$!
        disown
        # setsid, nohup and the exec java at the end of start.sh keep this one process id.
        echo "$pid" > "$DIR/server.pid"
        for _ in $(seq 1 600); do
            if ! kill -0 "$pid" 2>/dev/null; then
                echo "start failed; last lines of $DIR/server.log:" >&2; tail -20 "$DIR/server.log" >&2; exit 1
            fi
            if ready; then seed; echo "QA stack ready: https://127.0.0.1:$PORT (log $DIR/server.log)"; exit 0; fi
            sleep 1
        done
        echo "not ready after 10 minutes; see $DIR/server.log" >&2; exit 1
        ;;
    down)
        pid="$(server_pid)"
        if [ -n "$pid" ]; then kill "$pid"; for _ in $(seq 1 30); do kill -0 "$pid" 2>/dev/null || break; sleep 1; done; fi
        rm -f "$DIR/server.pid"
        "$ROOT/scripts/local/stop.sh"
        ;;
    restart)
        pid="$(server_pid)"
        if [ -n "$pid" ]; then kill "$pid"; for _ in $(seq 1 30); do kill -0 "$pid" 2>/dev/null || break; sleep 1; done; fi
        rm -f "$DIR/server.pid"
        exec "$0" up
        ;;
    reset)
        "$0" down || true
        [ -d "$DIR" ] && [ -f "$DIR/secrets/ca.crt" ] && rm -rf -- "$DIR"
        echo "removed $DIR"
        ;;
    env)
        cat <<ENV
CLASSGUARD_QA_URL=https://127.0.0.1:$PORT
CLASSGUARD_QA_AGENT_NAME=agent.classguard.local
CLASSGUARD_QA_CA=$DIR/secrets/ca.crt
CLASSGUARD_QA_ORG=sinov
CLASSGUARD_QA_EMAIL=$(cat "$DIR/owner-email" 2>/dev/null || echo owner@sinov.test)
CLASSGUARD_QA_PASSWORD_FILE=$DIR/owner-password
CLASSGUARD_QA_PGHOST=$DIR
CLASSGUARD_QA_PGPORT=$PGPORT
CLASSGUARD_QA_ACCOUNTS=$DIR/accounts
CLASSGUARD_E2E_URL=https://localhost:$PORT
CLASSGUARD_E2E_ACCOUNTS=$DIR/e2e-accounts
CLASSGUARD_E2E_AGENT_NAME=agent.classguard.local
CLASSGUARD_E2E_AGENT_CA=$DIR/secrets/ca.crt
CLASSGUARD_E2E_RULES_PUBLIC_KEY=$DIR/secrets/rules-public.pem
CLASSGUARD_E2E_PSQL="-h $DIR -p $PGPORT -U postgres -d classguard"
ENV
        ;;
    *) echo "usage: scripts/qa/stack.sh up|down|restart|reset|env" >&2; exit 2 ;;
esac
