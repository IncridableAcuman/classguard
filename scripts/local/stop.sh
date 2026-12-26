#!/usr/bin/env bash
# Stops the database cluster of scripts/local/start.sh (the server stops with Ctrl+C). Data stays for the next start.
set -euo pipefail
DIR="${CLASSGUARD_LOCAL_DIR:-$HOME/.local/share/classguard-local}"
PG="${CLASSGUARD_PG_BIN:-/usr/lib/postgresql/18/bin}"
if [ -s "$DIR/pg/PG_VERSION" ] && "$PG/pg_ctl" -D "$DIR/pg" status >/dev/null 2>&1; then
    "$PG/pg_ctl" -D "$DIR/pg" -m fast stop
else
    echo "database not running"
fi
