#!/usr/bin/env bash
# Disaster recovery drill of map 21.13, on the QA stack (scripts/qa/stack.sh), with the real backup program
# (backup/, map 16) and the runbook steps of docs/operations/BACKUP_AND_RESTORE.md:
#   1. continuous log streaming and a base backup of the QA database, encrypted into a backup folder;
#   2. product writes through the API (groups dr-<n>, each with its confirmation time) while a session is open;
#   3. the disaster: server and database stopped hard (no shutdown), the data folder moved away (lost);
#   4. restore from the folder with the offline key, recovery to the newest point, after-restore.sql,
#      restore_command removed, the server started on the restored database;
#   5. checks: RPO (newest confirmed write that came back, D-22: at most 5 minutes), RTO (disaster to a healthy
#      server), devices and groups back, the old session ended (D-217), sign-in works, structure version kept.
# Exit 0 only when every check passed. Report: $CLASSGUARD_QA_DIR/dr/report.json.
#   scripts/qa/dr-drill.sh [write-seconds]     (default 40)
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DIR="${CLASSGUARD_QA_DIR:-$HOME/.local/share/classguard-qa}"
PORT="${CLASSGUARD_QA_PORT:-8473}"
PGPORT="${CLASSGUARD_QA_PGPORT:-55470}"
PG="${CLASSGUARD_PG_BIN:-/usr/lib/postgresql/18/bin}"
WRITE_SECONDS="${1:-40}"
RPO_LIMIT_MS=$((5 * 60 * 1000))
URL="https://localhost:$PORT"
W="$DIR/dr"
PSQL=(psql -X -q -At -v ON_ERROR_STOP=1 -h "$DIR" -p "$PGPORT" -U postgres -d classguard)
now_ms() { date +%s%3N; }
say() { printf '\n== %s\n' "$*"; }

for tool in go curl python3 "$PG/pg_ctl"; do command -v "$tool" >/dev/null || { echo "missing: $tool" >&2; exit 2; }; done
"$ROOT/scripts/qa/stack.sh" up >/dev/null
if [ -d "$W" ]; then
    [ -f "$W/.dr-drill" ] || { echo "$W exists and is not a drill folder" >&2; exit 2; }
    rm -rf -- "$W"
fi
mkdir -p "$W"/{repo,work,state}; chmod 700 "$W"; chmod 750 "$W/repo"; touch "$W/.dr-drill"

api() { # method path [body] -> body; cookie jar $W/jar
    local m="$1" p="$2" b="${3:-}"
    curl -sk --resolve "localhost:$PORT:127.0.0.1" -b "$W/jar" -c "$W/jar" -X "$m" -H "Origin: $URL" \
        ${b:+-H 'Content-Type: application/json' --data "$b"} "$URL$p"
}
sign_in() {
    rm -f "$W/jar"
    local code
    code="$(curl -sk --resolve "localhost:$PORT:127.0.0.1" -c "$W/jar" -o /dev/null -w '%{http_code}' \
        -H "Origin: $URL" -H 'Content-Type: application/json' \
        --data "{\"signInName\":\"sinov\",\"email\":\"$(cat "$DIR/accounts/owner-email")\",\"password\":\"$(cat "$DIR/accounts/owner-password")\"}" \
        "$URL/api/v1/session")"
    [ "$code" = 200 ]
}
listing() { # path: every item of a paged list, one name per line, following the cursor
    python3 - "$URL" "$W/jar" "$PORT" "$1" <<'PY'
import json, subprocess, sys
url, jar, port, path = sys.argv[1:]
cursor = None
while True:
    q = path + "?limit=200" + (f"&cursor={cursor}" if cursor else "")
    out = subprocess.run(["curl", "-sk", "--resolve", f"localhost:{port}:127.0.0.1", "-b", jar, url + q],
                         capture_output=True, text=True).stdout
    page = json.loads(out)
    for item in page["items"]:
        print(item.get("name", ""))
    cursor = page.get("nextCursor")
    if not cursor:
        break
PY
}
devices() { listing /api/v1/devices | wc -l; }

say "1/5 backup: streaming and a base backup"
(cd "$ROOT/backup" && go build -o "$W/classguard-backup" ./cmd/classguard-backup)
RECIPIENT="$("$W/classguard-backup" keygen "$W/key.txt" | grep -o 'age1[0-9a-z]*' | head -1)"
[ -n "$RECIPIENT" ] || { echo "no public key from keygen" >&2; exit 1; }
grep -q '^local *replication *postgres' "$DIR/pg/pg_hba.conf" || echo 'local replication postgres trust' >> "$DIR/pg/pg_hba.conf"
"$PG/pg_ctl" -D "$DIR/pg" reload >/dev/null
cat > "$W/backup.json" <<JSON
{"repository": "$W/repo", "recipient": "$RECIPIENT", "workDir": "$W/work", "stateFile": "$W/state/status.json",
 "pgBin": "$PG", "connection": "host=$DIR port=$PGPORT user=postgres", "slot": "classguard_dr_drill",
 "retentionDays": 30, "shipSeconds": 5, "segmentMB": 16, "configPaths": [],
 "testUser": "postgres", "testDatabase": "classguard", "afterRestoreSql": "$ROOT/database/backup/after-restore.sql"}
JSON
B=("$W/classguard-backup")
"${B[@]}" stream --config "$W/backup.json" > "$W/stream.log" 2>&1 &
STREAM=$!
trap 'kill $STREAM 2>/dev/null || true' EXIT
sleep 3
"${B[@]}" base --config "$W/backup.json" > "$W/base.log" 2>&1 || { cat "$W/base.log" >&2; exit 1; }

say "2/5 product writes for ${WRITE_SECONDS}s"
sign_in || { echo "sign-in failed before the drill" >&2; exit 1; }
cp "$W/jar" "$W/old-session"
DEVICES_BEFORE="$(devices)"
VERSION_BEFORE="$("${PSQL[@]}" -c 'SELECT max(version) FROM app.structure_version' 2>/dev/null || echo '?')"
# Each confirmed (201) write is a promise of the product; its confirmation time is kept.
: > "$W/written.txt"
END=$(( $(date +%s) + WRITE_SECONDS )); n=0
while [ "$(date +%s)" -lt "$END" ]; do
    n=$((n + 1))
    code="$(curl -sk --resolve "localhost:$PORT:127.0.0.1" -b "$W/jar" -o /dev/null -w '%{http_code}' \
        -H "Origin: $URL" -H 'Content-Type: application/json' --data "{\"name\":\"drc-$n\"}" "$URL/api/v1/groups")"
    [ "$code" = 201 ] && echo "$n $(now_ms)" >> "$W/written.txt"
    sleep 0.25
done
GROUPS_BEFORE="$(listing /api/v1/groups | wc -l)"
LAST_WRITTEN="$(tail -1 "$W/written.txt")"

say "3/5 disaster: hard stop, data folder lost"
T0="$(now_ms)"
kill -9 "$(cat "$DIR/server.pid")" 2>/dev/null || true
"$PG/pg_ctl" -D "$DIR/pg" -m immediate stop >/dev/null
mv "$DIR/pg" "$W/lost-pg"
sleep 2
kill "$STREAM" 2>/dev/null || true; wait "$STREAM" 2>/dev/null || true
trap - EXIT

say "4/5 restore"
"${B[@]}" restore --config "$W/backup.json" --identity "$W/key.txt" --target "$DIR/pg" | tee "$W/restore.log"
chmod 700 "$DIR/pg"
"$PG/pg_ctl" -D "$DIR/pg" -l "$DIR/pg.log" -w -t 600 start >/dev/null
for _ in $(seq 1 600); do
    [ "$(psql -X -At -h "$DIR" -p "$PGPORT" -U postgres -d postgres -c 'SELECT pg_is_in_recovery()' 2>/dev/null)" = f ] && break
    sleep 1
done
psql -X -q -v ON_ERROR_STOP=1 -1 -h "$DIR" -p "$PGPORT" -U postgres -d classguard -f "$ROOT/database/backup/after-restore.sql" >/dev/null
psql -X -q -h "$DIR" -p "$PGPORT" -U postgres -d postgres -c 'ALTER SYSTEM RESET restore_command' -c 'SELECT pg_reload_conf()' >/dev/null
rm -f "$DIR/server.pid"
"$ROOT/scripts/qa/stack.sh" up >/dev/null
T1="$(now_ms)"

say "5/5 checks"
RESULTS=()
check() { # name passed detail
    RESULTS+=("$(printf '%s|%s|%s' "$1" "$2" "$3")")
    printf '%s  %-34s %s\n' "$([ "$2" = true ] && echo PASS || echo FAIL)" "$1" "$3"
}
OLD="$(curl -sk --resolve "localhost:$PORT:127.0.0.1" -b "$W/old-session" -o /dev/null -w '%{http_code}' "$URL/api/v1/me")"
check "old session ended (D-217)" "$([ "$OLD" = 401 ] && echo true || echo false)" "GET /api/v1/me with the old cookie: $OLD"
if sign_in; then check "sign-in after the restore" true "200"; else check "sign-in after the restore" false "refused"; fi
DEVICES_AFTER="$(devices)"
check "devices back" "$([ "$DEVICES_AFTER" = "$DEVICES_BEFORE" ] && echo true || echo false)" "$DEVICES_AFTER of $DEVICES_BEFORE"
NAMES="$(listing /api/v1/groups)"
WRITTEN="$(wc -l < "$W/written.txt")"
BACK=0; NEWEST_BACK_MS=0; LOST_FROM=""
while read -r i t; do
    if grep -qx "drc-$i" <<< "$NAMES"; then BACK=$((BACK + 1)); NEWEST_BACK_MS="$t"
    elif [ -z "$LOST_FROM" ]; then LOST_FROM="$i"; fi
done < "$W/written.txt"
LAST_MS="${LAST_WRITTEN#* }"
RPO_MS=$(( LAST_MS - NEWEST_BACK_MS ))
[ "$BACK" = "$WRITTEN" ] && RPO_MS=0
check "RPO within 5 minutes (D-22)" "$([ "$RPO_MS" -le "$RPO_LIMIT_MS" ] && [ "$BACK" -gt 0 ] && echo true || echo false)" \
    "$BACK of $WRITTEN confirmed writes back; loss window ${RPO_MS} ms${LOST_FROM:+ (lost from drc-$LOST_FROM)}"
GROUPS_AFTER="$(listing /api/v1/groups | wc -l)"
check "no confirmed write lost in the middle" "$(python3 - "$W/written.txt" "$NAMES" <<'PY'
import sys
written = [int(l.split()[0]) for l in open(sys.argv[1]) if l.strip()]
back = {int(n[4:]) for n in sys.argv[2].split() if n.startswith("drc-")}
got = [i in back for i in written]
# Lost writes may only be the newest ones: once one is missing, every later one must be missing too.
print("true" if all(not later for i, g in enumerate(got) if not g for later in got[i + 1:]) else "false")
PY
)" "groups $GROUPS_AFTER (before $GROUPS_BEFORE)"
VERSION_AFTER="$("${PSQL[@]}" -c 'SELECT max(version) FROM app.structure_version' 2>/dev/null || echo '?')"
check "structure version kept" "$([ "$VERSION_AFTER" = "$VERSION_BEFORE" ] && echo true || echo false)" "$VERSION_AFTER"
RTO_MS=$(( T1 - T0 ))
check "RTO measured" true "$((RTO_MS / 1000)) s from the disaster to a healthy server (restore of $(du -sh "$W/repo" | cut -f1) folder)"

python3 - "$W/report.json" "$RPO_MS" "$RTO_MS" "${RESULTS[@]}" <<'PY'
import json, sys, datetime
out, rpo, rto, *rows = sys.argv[1:]
checks = [dict(zip(("check", "passed", "detail"), r.split("|", 2))) for r in rows]
for c in checks:
    c["passed"] = c["passed"] == "true"
json.dump({"rpoMs": int(rpo), "rtoMs": int(rto), "checks": checks, "passed": all(c["passed"] for c in checks),
           "finishedAt": datetime.datetime.now(datetime.timezone.utc).isoformat()}, open(out, "w"), indent=2)
PY
echo "report: $W/report.json (the lost data folder stays in $W/lost-pg)"
for r in "${RESULTS[@]}"; do [ "$(cut -d'|' -f2 <<< "$r")" = true ] || exit 1; done
