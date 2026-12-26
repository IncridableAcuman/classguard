#!/usr/bin/env bash
# Map section 16 (D-213 to D-217): installs classguard-backup, the system user classguard-backup and the systemd units
# of the backup. Run as root after building the program (cd backup && go build -o build/classguard-backup ./cmd/classguard-backup):
#   sudo database/scripts/install-backup.sh --repository /mnt/backup/classguard --recipient age1...
# --repository: an existing folder on another disk or a mounted NAS share (D-213); it is never created here, so a
#   share that is not mounted is noticed.
# --recipient:  the public key of the backup (D-214). Make the key pair on another computer and keep the private key
#   offline: classguard-backup keygen /media/usb/classguard-backup.key (prints the public key).
# It makes:
#   - user classguard-backup: system user, own group, no home, no login shell, not in docker, sudo or adm;
#   - /opt/classguard/backup: the program and the closing step after a restore (root:classguard-backup, 750/640);
#   - /etc/classguard/backup: backup.json (settings, no secret), backup-db (random password, made once, never shown),
#     pgpass (for the replication role), database-ca.crt (copied by start.sh); directory 700 of the user;
#   - /var/lib/classguard-backup: work folder (700) and status.json (644, read by the server for the Backup page);
#   - the units classguard-backup-stream.service (always on), classguard-backup-daily.timer (02:00) and
#     classguard-backup-config.timer (03:30), with drop-ins that allow writing the backup folder.
# Next (as yourself): database/scripts/setup.sh (password of classguard_backup), database/scripts/start.sh (database
# authority); set classguard.backup.state-file=/var/lib/classguard-backup/status.json for the server. Runbook:
# docs/operations/BACKUP_AND_RESTORE.md. Can run again: settings, password and data stay; program and units are renewed.
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "run as root (sudo)" >&2; exit 1; }
REPOSITORY=""; RECIPIENT=""
while [ $# -gt 0 ]; do
    case "$1" in
        --repository) REPOSITORY="${2:-}"; shift 2 ;;
        --recipient) RECIPIENT="${2:-}"; shift 2 ;;
        *) echo "usage: sudo database/scripts/install-backup.sh --repository DIR --recipient age1..." >&2; exit 2 ;;
    esac
done
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$HERE/../.."
BIN="$ROOT/backup/build/classguard-backup"
UNITS="$HERE/../systemd"
USER_NAME=classguard-backup
PROGRAM=/opt/classguard/backup
SECRETS=/etc/classguard/backup
DATA=/var/lib/classguard-backup
PGBIN=/usr/lib/postgresql/18/bin
command -v systemctl >/dev/null || { echo "systemd is needed" >&2; exit 1; }
[ -x "$BIN" ] || { echo "$BIN missing; build it: (cd backup && go build -o build/classguard-backup ./cmd/classguard-backup)" >&2; exit 1; }
for p in pg_basebackup pg_receivewal pg_verifybackup pg_ctl psql postgres; do
    [ -x "$PGBIN/$p" ] || { echo "$PGBIN/$p missing: install the PostgreSQL 18 client and server programs" >&2; exit 1; }
done
if [ ! -f "$SECRETS/backup.json" ]; then
    [ -n "$REPOSITORY" ] && [ -n "$RECIPIENT" ] || { echo "first installation needs --repository and --recipient" >&2; exit 2; }
    case "$REPOSITORY" in /*) ;; *) echo "--repository must be an absolute path" >&2; exit 2 ;; esac
    [ -d "$REPOSITORY" ] || { echo "$REPOSITORY does not exist (mount the disk or share first)" >&2; exit 1; }
    [[ "$RECIPIENT" =~ ^age1[0-9a-z]{58}$ ]] || { echo "--recipient is not an age public key" >&2; exit 2; }
    [ "$(stat -c %d "$REPOSITORY")" != "$(stat -c %d /var/lib)" ] \
        || echo "warning: $REPOSITORY is on the same disk as /var/lib; D-213 wants another disk or a NAS share" >&2
fi

if ! id "$USER_NAME" >/dev/null 2>&1; then
    useradd --system --user-group --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin \
        --comment "ClassGuard backup program" "$USER_NAME"
fi
for group in docker sudo adm; do
    if id -nG "$USER_NAME" | tr ' ' '\n' | grep -qx "$group"; then echo "$USER_NAME is in group $group; refused" >&2; exit 1; fi
done

install -d -o root -g root -m 755 /opt/classguard /etc/classguard
install -d -o root -g "$USER_NAME" -m 750 "$PROGRAM"
install -o root -g "$USER_NAME" -m 750 "$BIN" "$PROGRAM/classguard-backup"
install -o root -g "$USER_NAME" -m 640 "$HERE/../backup/after-restore.sql" "$PROGRAM/after-restore.sql"
install -o root -g "$USER_NAME" -m 640 "$HERE/scram_verifier.py" "$PROGRAM/scram_verifier.py"
install -d -o "$USER_NAME" -g "$USER_NAME" -m 700 "$SECRETS"
install -d -o "$USER_NAME" -g "$USER_NAME" -m 755 "$DATA"
install -d -o "$USER_NAME" -g "$USER_NAME" -m 700 "$DATA/work"

if [ ! -s "$SECRETS/backup-db" ]; then
    ( umask 077; head -c 32 /dev/urandom | base64 | tr -d '/+=\n' > "$SECRETS/backup-db.new" )
    chown "$USER_NAME:$USER_NAME" "$SECRETS/backup-db.new"; chmod 600 "$SECRETS/backup-db.new"
    mv "$SECRETS/backup-db.new" "$SECRETS/backup-db"
fi
( umask 077; printf '127.0.0.1:5442:replication:classguard_backup:%s\n' "$(cat "$SECRETS/backup-db")" > "$SECRETS/pgpass.new" )
chown "$USER_NAME:$USER_NAME" "$SECRETS/pgpass.new"; chmod 600 "$SECRETS/pgpass.new"; mv "$SECRETS/pgpass.new" "$SECRETS/pgpass"

if [ ! -f "$SECRETS/backup.json" ]; then
    chown "$USER_NAME:$USER_NAME" "$REPOSITORY"; chmod 750 "$REPOSITORY"
    cat > "$SECRETS/backup.json.new" <<JSON
{
  "repository": "$REPOSITORY",
  "recipient": "$RECIPIENT",
  "workDir": "$DATA/work",
  "stateFile": "$DATA/status.json",
  "pgBin": "$PGBIN",
  "connection": "host=127.0.0.1 port=5442 user=classguard_backup sslmode=verify-full sslrootcert=$SECRETS/database-ca.crt",
  "passFile": "$SECRETS/pgpass",
  "slot": "classguard_backup",
  "retentionDays": 30,
  "shipSeconds": 30,
  "segmentMB": 16,
  "configPaths": ["/etc/classguard"],
  "afterRestoreSql": "$PROGRAM/after-restore.sql"
}
JSON
    chown "$USER_NAME:$USER_NAME" "$SECRETS/backup.json.new"; chmod 640 "$SECRETS/backup.json.new"
    mv "$SECRETS/backup.json.new" "$SECRETS/backup.json"
fi
REPOSITORY="$(python3 -I -c 'import json,sys; print(json.load(open(sys.argv[1]))["repository"])' "$SECRETS/backup.json")"

for unit in classguard-backup-stream.service classguard-backup-daily.service classguard-backup-daily.timer \
            classguard-backup-config.service classguard-backup-config.timer; do
    install -o root -g root -m 644 "$UNITS/$unit" "/etc/systemd/system/$unit"
done
for unit in classguard-backup-stream classguard-backup-daily classguard-backup-config; do
    install -d -o root -g root -m 755 "/etc/systemd/system/$unit.service.d"
    printf '[Unit]\nRequiresMountsFor=%s\n\n[Service]\nReadWritePaths=%s\n' "$REPOSITORY" "$REPOSITORY" \
        > "/etc/systemd/system/$unit.service.d/repository.conf"
    chmod 644 "/etc/systemd/system/$unit.service.d/repository.conf"
done
systemctl daemon-reload
systemctl enable classguard-backup-stream.service classguard-backup-daily.timer classguard-backup-config.timer
systemctl start classguard-backup-daily.timer classguard-backup-config.timer
echo "Installed classguard-backup (folder $REPOSITORY)."
echo "Next, as yourself: database/scripts/setup.sh and database/scripts/start.sh, then:"
echo "  sudo systemctl start classguard-backup-stream.service && sudo systemctl start classguard-backup-daily.service"
echo "and set classguard.backup.state-file=$DATA/status.json for the server."
