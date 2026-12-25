#!/usr/bin/env bash
# Part 4 (P3-11 variant A): makes the system user classguard-migrate and installs the migration program for it.
# Run as root:  sudo database/scripts/install-migration-user.sh [server/build/migration-dist]
#   - user classguard-migrate: system user, own group, no home, no login shell, no docker or sudo group;
#   - /opt/classguard/migrate: the program (root:classguard-migrate, directories 750, files 640);
#   - /etc/classguard/migrate: its secrets (classguard-migrate, directory 700, files 600); the migration password
#     is made here at random once and is never shown; nobody else can read it.
# Can run again: it installs the program again and keeps an existing password.
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "run as root (sudo)" >&2; exit 1; }
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST="${1:-$HERE/../../server/build/migration-dist}"
USER_NAME=classguard-migrate
PROGRAM=/opt/classguard/migrate
SECRETS=/etc/classguard/migrate
[ -f "$DIST/classguard-migrate.jar" ] && [ -d "$DIST/lib" ] \
    || { echo "$DIST: no migration program; build it first: (cd server && ./gradlew installMigration)" >&2; exit 1; }

if ! id "$USER_NAME" >/dev/null 2>&1; then
    useradd --system --user-group --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin \
        --comment "ClassGuard migration program" "$USER_NAME"
fi
for group in docker sudo adm; do
    if id -nG "$USER_NAME" | tr ' ' '\n' | grep -qx "$group"; then
        echo "$USER_NAME is in group $group; refused" >&2; exit 1
    fi
done
[ "$(getent passwd "$USER_NAME" | cut -d: -f7)" = /usr/sbin/nologin ] \
    || { echo "$USER_NAME has a login shell; refused" >&2; exit 1; }

install -d -o root -g root -m 755 /opt/classguard /etc/classguard
install -d -o root -g "$USER_NAME" -m 750 "$PROGRAM" "$PROGRAM/lib"
rm -f "$PROGRAM"/lib/*.jar
install -o root -g "$USER_NAME" -m 640 "$DIST/classguard-migrate.jar" "$PROGRAM/classguard-migrate.jar"
install -o root -g "$USER_NAME" -m 640 "$DIST"/lib/*.jar "$PROGRAM/lib/"
install -o root -g "$USER_NAME" -m 640 "$HERE/scram_verifier.py" "$PROGRAM/scram_verifier.py"

install -d -o "$USER_NAME" -g "$USER_NAME" -m 700 "$SECRETS"
if [ ! -s "$SECRETS/migration-db" ]; then
    ( umask 077; head -c 32 /dev/urandom | base64 | tr -d '/+=\n' > "$SECRETS/migration-db.new" )
    chown "$USER_NAME:$USER_NAME" "$SECRETS/migration-db.new"
    chmod 600 "$SECRETS/migration-db.new"
    mv "$SECRETS/migration-db.new" "$SECRETS/migration-db"
fi
echo "Installed: user $USER_NAME, program $PROGRAM, secret $SECRETS/migration-db (not shown)."
echo "Next (as yourself): database/scripts/setup.sh, then database/scripts/migrate.sh"
