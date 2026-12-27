#!/usr/bin/env bash
# D-246: installs the operator setup command, the only way to make a Platform Operator account (no network route).
# Run as root, after the build (cd server && ./gradlew --no-daemon installOperatorSetup):
#   sudo database/scripts/install-operator-setup.sh
# It makes:
#   - user classguard-operator-setup: system user, own group, no home, no login shell, not in docker, sudo or adm;
#   - /opt/classguard/operator-setup: the command (root:classguard-operator-setup, directories 750, files 640);
#   - /etc/classguard/operator-setup: its secrets (directory 700 of the user, password file 600). The database password
#     is made here at random once and never shown;
#   - /usr/local/sbin/classguard-operator-setup (root, 755): runs the command as that user, for root only.
# Next, as yourself: database/scripts/setup.sh (sets the database password from its verifier) and
# database/scripts/start.sh (copies the database authority to the user). Then, as root:
#   classguard-operator-setup --action=create --email=ops@example.org --name="Platform Operator"
#   classguard-operator-setup --action=reissue --email=ops@example.org   # lost one-time password, before first use
# The one-time password is printed once; at the first sign-in (/sign-in?operator) the operator registers the
# authenticator and sets an own password. Can run again: installs the command again and keeps the password.
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "run as root (sudo)" >&2; exit 1; }
[ $# -eq 0 ] || { echo "usage: sudo database/scripts/install-operator-setup.sh" >&2; exit 2; }
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST="$HERE/../../server/build/operator-setup-dist"
PORT="${CLASSGUARD_DATABASE_PORT:-5442}"
[[ "$PORT" =~ ^[0-9]{1,5}$ ]] || { echo "CLASSGUARD_DATABASE_PORT: a port number" >&2; exit 2; }
[ -x /usr/bin/java ] || { echo "/usr/bin/java (Java 21) is needed" >&2; exit 1; }
[ -f "$DIST/classguard-operator-setup.jar" ] && [ -d "$DIST/lib" ] || {
    echo "$DIST: no operator setup command; build it first: (cd server && ./gradlew --no-daemon installOperatorSetup)" >&2
    exit 1
}

user=classguard-operator-setup
program=/opt/classguard/operator-setup
secrets=/etc/classguard/operator-setup
install -d -o root -g root -m 755 /opt/classguard /etc/classguard
if ! id "$user" >/dev/null 2>&1; then
    useradd --system --user-group --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin \
        --comment "ClassGuard operator setup command" "$user"
fi
for group in docker sudo adm; do
    if id -nG "$user" | tr ' ' '\n' | grep -qx "$group"; then
        echo "$user is in group $group; refused" >&2; exit 1
    fi
done
[ "$(getent passwd "$user" | cut -d: -f7)" = /usr/sbin/nologin ] || { echo "$user has a login shell; refused" >&2; exit 1; }

install -d -o root -g "$user" -m 750 "$program" "$program/lib"
rm -f "$program"/lib/*.jar
install -o root -g "$user" -m 640 "$DIST/classguard-operator-setup.jar" "$program/classguard-operator-setup.jar"
install -o root -g "$user" -m 640 "$DIST"/lib/*.jar "$program/lib/"
install -o root -g "$user" -m 640 "$HERE/scram_verifier.py" "$program/scram_verifier.py"

install -d -o "$user" -g "$user" -m 700 "$secrets"
if [ ! -s "$secrets/operator-setup-db" ]; then
    ( umask 077; head -c 32 /dev/urandom | base64 | tr -d '/+=\n' > "$secrets/operator-setup-db.new" )
    chown "$user:$user" "$secrets/operator-setup-db.new"
    chmod 600 "$secrets/operator-setup-db.new"
    mv "$secrets/operator-setup-db.new" "$secrets/operator-setup-db"
fi

cat > /usr/local/sbin/classguard-operator-setup.new <<WRAPPER
#!/bin/sh
# D-246: the operator setup command of ClassGuard, for root only (installed by install-operator-setup.sh).
# Usage: classguard-operator-setup --action=create --email=<address> --name=<name>
#        classguard-operator-setup --action=reissue --email=<address>
[ "\$(id -u)" = 0 ] || { echo "run as root (sudo)" >&2; exit 1; }
cd /
exec setpriv --reuid=$user --regid=$user --init-groups --no-new-privs -- \\
    /usr/bin/java -XX:-UsePerfData -jar $program/classguard-operator-setup.jar \\
    --classguard.operator-setup.url=jdbc:postgresql://127.0.0.1:$PORT/classguard \\
    --classguard.operator-setup.username=classguard_operator_setup \\
    --classguard.operator-setup.password-file=$secrets/operator-setup-db \\
    --classguard.operator-setup.ca-certificate-file=$secrets/database-ca.crt \\
    "\$@"
WRAPPER
chown root:root /usr/local/sbin/classguard-operator-setup.new
chmod 755 /usr/local/sbin/classguard-operator-setup.new
mv /usr/local/sbin/classguard-operator-setup.new /usr/local/sbin/classguard-operator-setup
echo "Installed: user $user, command in $program, secret in $secrets (not shown),"
echo "/usr/local/sbin/classguard-operator-setup (root only)."
echo "Next (as yourself): database/scripts/setup.sh, database/scripts/start.sh; then as root:"
echo "  classguard-operator-setup --action=create --email=<address> --name=<name>"
