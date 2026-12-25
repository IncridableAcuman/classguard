#!/usr/bin/env bash
# Part 10 (D-144): removes what install-maintenance.sh installed, and nothing else: the two timers and services, the
# programs in /opt/classguard/{partition,retention}, their secrets in /etc/classguard/{partition,retention}, and the
# system users classguard-partition and classguard-retention with their groups. The migration user (B-3), the
# database and its data stay. Asks for the typed confirmation "uninstall classguard-maintenance".
#   sudo database/scripts/uninstall-maintenance.sh
# The database accounts keep their last password, which nobody holds any more once the secret files are removed.
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "run as root (sudo)" >&2; exit 1; }
[ $# -eq 0 ] || { echo "usage: sudo database/scripts/uninstall-maintenance.sh (no options)" >&2; exit 2; }
PHRASE="uninstall classguard-maintenance"
echo "This removes the ClassGuard maintenance timers, services, programs, secrets and the users"
echo "classguard-partition and classguard-retention. The database and the migration user stay."
printf 'Type "%s" to continue: ' "$PHRASE"
IFS= read -r answer || answer=""
[ "$answer" = "$PHRASE" ] || { echo "not confirmed; nothing removed" >&2; exit 1; }

for name in partition retention; do
    unit="classguard-$name"
    systemctl disable --now "$unit.timer" 2>/dev/null || true
    systemctl stop "$unit.service" 2>/dev/null || true
    rm -f "/etc/systemd/system/$unit.service" "/etc/systemd/system/$unit.timer"
done
systemctl daemon-reload
systemctl reset-failed classguard-partition.service classguard-retention.service 2>/dev/null || true
for name in partition retention; do
    rm -rf --one-file-system "/opt/classguard/$name" "/etc/classguard/$name"
    if id "classguard-$name" >/dev/null 2>&1; then
        userdel "classguard-$name"
    fi
    if getent group "classguard-$name" >/dev/null; then
        groupdel "classguard-$name"
    fi
done
rmdir /opt/classguard /etc/classguard 2>/dev/null || true
echo "Removed: timers, services, programs, secrets and users of partition and retention."
