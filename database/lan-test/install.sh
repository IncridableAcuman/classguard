#!/usr/bin/env bash
# LAN test of the Windows agent (D-175, D-179, D-180), step 2, as root:
#   sudo database/lan-test/install.sh /home/DEVELOPER/.config/classguard/lan-test WINDOWS_IP_OR_NETWORK
# WINDOWS_IP_OR_NETWORK is the Windows test computer (192.168.88.37) or, when its address is not known, the local
# network (192.168.88.0/24, prefix 16 to 32): the agent port is then open to every computer of that network.
# - system user classguard-server: own group, no home, no login shell, not in docker, sudo or adm (DK-A);
# - /opt/classguard/server: the insecure-test server and the console (root:classguard-server, 750/640);
# - /etc/classguard/server: its certificates and secrets (classguard-server, 700/600);
# - PostgreSQL 18 cluster on 5432 (D-180): the database certificate for 127.0.0.1 and localhost, hostssl lines only
#   for the ClassGuard accounts and the database classguard_lan (a copy of pg_hba.conf is kept), then a reload;
# - firewall: if ufw is active, the agent port 8444 only from WINDOWS_IP_OR_NETWORK;
# - the systemd unit classguard-server.service, enabled but NOT started (run step 3 first).
# Can run again. Shows no secret.
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "run as root (sudo)" >&2; exit 1; }
SRC="${1:?directory made by prepare-certificates.sh}"
WINDOWS_IP="${2:?IPv4 address of the Windows test computer, or the local network as 192.168.88.0/24}"
[[ "$WINDOWS_IP" =~ ^[0-9]{1,3}(\.[0-9]{1,3}){3}(/(1[6-9]|2[0-9]|3[0-2]))?$ ]] \
    || { echo "bad Windows address or network (IPv4, optionally /16 to /32)" >&2; exit 1; }
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$HERE/../.."
DIST="$ROOT/server/build/insecure-test-dist"
CONSOLE="$ROOT/console/dist"
for f in ca.crt database.crt database.key console.crt console.key agent.crt agent.key app-db failure-key rules.key agent-address; do
    [ -s "$SRC/$f" ] || { echo "$SRC/$f missing: run prepare-certificates.sh first" >&2; exit 1; }
done
[ -f "$DIST/classguard-insecure-test.jar" ] || { echo "build first: (cd server && ./gradlew installInsecureTest)" >&2; exit 1; }
[ -f "$CONSOLE/index.html" ] || { echo "build first: (cd console && npm run build)" >&2; exit 1; }
AGENT_NAME="$(sed -n 1p "$SRC/agent-address")"
AGENT_IP="$(sed -n 2p "$SRC/agent-address")"
USER_NAME=classguard-server

if ! id "$USER_NAME" >/dev/null 2>&1; then
    useradd --system --user-group --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin \
        --comment "ClassGuard server (LAN test)" "$USER_NAME"
fi
for group in docker sudo adm; do
    if id -nG "$USER_NAME" | tr ' ' '\n' | grep -qx "$group"; then echo "$USER_NAME is in $group; refused" >&2; exit 1; fi
done

install -d -o root -g root -m 755 /opt/classguard /etc/classguard
install -d -o root -g "$USER_NAME" -m 750 /opt/classguard/server /opt/classguard/server/lib
rm -rf /opt/classguard/server/lib/* /opt/classguard/server/console
install -o root -g "$USER_NAME" -m 640 "$DIST/classguard-insecure-test.jar" /opt/classguard/server/
install -o root -g "$USER_NAME" -m 640 "$DIST"/lib/*.jar /opt/classguard/server/lib/
cp -r "$CONSOLE" /opt/classguard/server/console
chown -R root:"$USER_NAME" /opt/classguard/server/console
find /opt/classguard/server/console -type d -exec chmod 750 {} + -o -type f -exec chmod 640 {} +

install -d -o "$USER_NAME" -g "$USER_NAME" -m 700 /etc/classguard/server
for f in ca.crt console.crt console.key agent.crt agent.key app-db failure-key rules.key; do
    install -o "$USER_NAME" -g "$USER_NAME" -m 600 "$SRC/$f" "/etc/classguard/server/$f"
done

# D-180: the existing cluster on 5432.
PGCONF=/etc/postgresql/18/main
install -d -o postgres -g postgres -m 700 "$PGCONF/classguard-tls"
install -o postgres -g postgres -m 600 "$SRC/database.crt" "$PGCONF/classguard-tls/server.crt"
install -o postgres -g postgres -m 600 "$SRC/database.key" "$PGCONF/classguard-tls/server.key"
if ! grep -q "classguard-lan-test (D-180)" "$PGCONF/pg_hba.conf"; then
    cp -p "$PGCONF/pg_hba.conf" "$PGCONF/pg_hba.conf.before-classguard"
    { echo "# classguard-lan-test (D-180): only the ClassGuard accounts, only their database, TLS and SCRAM"
      echo "hostssl classguard_lan classguard_app,classguard_migration 127.0.0.1/32 scram-sha-256"
      cat "$PGCONF/pg_hba.conf.before-classguard"; } > "$PGCONF/pg_hba.conf"
    chown postgres:postgres "$PGCONF/pg_hba.conf"; chmod 640 "$PGCONF/pg_hba.conf"
fi
sudo -u postgres psql -X -q -v ON_ERROR_STOP=1 -p 5432 -d postgres <<SQL
ALTER SYSTEM SET ssl_cert_file = '$PGCONF/classguard-tls/server.crt';
ALTER SYSTEM SET ssl_key_file = '$PGCONF/classguard-tls/server.key';
SELECT pg_reload_conf();
SQL
sleep 2
[ "$(sudo -u postgres psql -X -At -p 5432 -d postgres -c 'SHOW ssl_cert_file')" = "$PGCONF/classguard-tls/server.crt" ] \
    || { echo "PostgreSQL did not take the certificate; see /var/log/postgresql" >&2; exit 1; }

if ufw status 2>/dev/null | grep -q "Status: active"; then
    ufw allow from "$WINDOWS_IP" to "$AGENT_IP" port 8444 proto tcp comment "ClassGuard agent (LAN test)"
    ufw deny to "$AGENT_IP" port 8444 proto tcp comment "ClassGuard agent (LAN test)"
else
    echo "NOTE: ufw is not active, so port 8444 on $AGENT_IP is open to the whole local network (agent routes only)."
fi

sed -e "s/@AGENT_NAME@/$AGENT_NAME/" -e "s/@AGENT_IP@/$AGENT_IP/" "$HERE/classguard-server.service" \
    > /etc/systemd/system/classguard-server.service
chmod 644 /etc/systemd/system/classguard-server.service
systemctl daemon-reload
systemctl enable classguard-server.service >/dev/null
echo "installed; next as the developer: database/lan-test/prepare-database.sh, then: sudo systemctl start classguard-server"
