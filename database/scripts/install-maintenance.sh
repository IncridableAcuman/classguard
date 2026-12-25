#!/usr/bin/env bash
# Part 10 (D-143, D-144): makes the system users classguard-partition and classguard-retention, installs their
# programs and the daily systemd timers. LOCAL M1 ONLY; not a production installation.
# Run as root, after the build (cd server && ./gradlew --no-daemon installPartition installRetention):
#   sudo database/scripts/install-maintenance.sh
# For each of partition and retention:
#   - user classguard-<name>: system user, own group, no home, no login shell, not in docker, sudo or adm;
#   - /opt/classguard/<name>: the program (root:classguard-<name>, directories 750, files 640);
#   - /etc/classguard/<name>: its secrets (classguard-<name>, directory 700, password file 600). The password is made
#     here at random once and never shown; nobody else can read it;
#   - /etc/systemd/system/classguard-<name>.service and .timer (root, 644); the timer is enabled and started.
# Root is used only here (and in uninstall-maintenance.sh); the programs run as their own users.
# Next, as yourself: database/scripts/setup.sh (sets the two database passwords from their verifiers) and
# database/scripts/start.sh (copies the database authority to both users). Check: check-maintenance.sh.
# Can run again: it installs the programs and units again and keeps existing passwords.
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "run as root (sudo)" >&2; exit 1; }
[ $# -eq 0 ] || { echo "usage: sudo database/scripts/install-maintenance.sh" >&2; exit 2; }
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD="$HERE/../../server/build"
UNITS="$HERE/../systemd"
command -v systemctl >/dev/null || { echo "systemd is needed" >&2; exit 1; }
[ -x /usr/bin/java ] || { echo "/usr/bin/java (Java 21) is needed" >&2; exit 1; }

for name in partition retention; do
    dist="$BUILD/$name-dist"
    [ -f "$dist/classguard-$name.jar" ] && [ -d "$dist/lib" ] || {
        echo "$dist: no $name program; build it first:" \
            "(cd server && ./gradlew --no-daemon installPartition installRetention)" >&2
        exit 1
    }
done

install -d -o root -g root -m 755 /opt/classguard /etc/classguard
for name in partition retention; do
    user="classguard-$name"
    program="/opt/classguard/$name"
    secrets="/etc/classguard/$name"
    dist="$BUILD/$name-dist"
    if ! id "$user" >/dev/null 2>&1; then
        useradd --system --user-group --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin \
            --comment "ClassGuard $name program (local M1)" "$user"
    fi
    for group in docker sudo adm; do
        if id -nG "$user" | tr ' ' '\n' | grep -qx "$group"; then
            echo "$user is in group $group; refused" >&2; exit 1
        fi
    done
    [ "$(getent passwd "$user" | cut -d: -f7)" = /usr/sbin/nologin ] \
        || { echo "$user has a login shell; refused" >&2; exit 1; }

    install -d -o root -g "$user" -m 750 "$program" "$program/lib"
    rm -f "$program"/lib/*.jar
    install -o root -g "$user" -m 640 "$dist/classguard-$name.jar" "$program/classguard-$name.jar"
    install -o root -g "$user" -m 640 "$dist"/lib/*.jar "$program/lib/"
    install -o root -g "$user" -m 640 "$HERE/scram_verifier.py" "$program/scram_verifier.py"

    install -d -o "$user" -g "$user" -m 700 "$secrets"
    if [ ! -s "$secrets/$name-db" ]; then
        ( umask 077; head -c 32 /dev/urandom | base64 | tr -d '/+=\n' > "$secrets/$name-db.new" )
        chown "$user:$user" "$secrets/$name-db.new"
        chmod 600 "$secrets/$name-db.new"
        mv "$secrets/$name-db.new" "$secrets/$name-db"
    fi

    install -o root -g root -m 644 "$UNITS/classguard-$name.service" "/etc/systemd/system/classguard-$name.service"
    install -o root -g root -m 644 "$UNITS/classguard-$name.timer" "/etc/systemd/system/classguard-$name.timer"
done
systemctl daemon-reload
systemctl enable --now classguard-partition.timer classguard-retention.timer
echo "Installed: users classguard-partition and classguard-retention, programs in /opt/classguard, secrets in"
echo "/etc/classguard (not shown), daily timers classguard-partition.timer and classguard-retention.timer."
echo "Next (as yourself): database/scripts/setup.sh, database/scripts/start.sh, database/scripts/check-maintenance.sh"
