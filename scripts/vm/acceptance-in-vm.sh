#!/usr/bin/env bash
# Part 10 (D-145): the steps of docs/LOCAL_DEVELOPMENT.md, in order, inside the clean virtual machine started by
# run-acceptance.sh. Phase "packages" is §1; phase "main" (a new login, so that the group docker applies) is §2-§10.
# Each step prints its command and output; the run stops at the first failed step. The typed confirmations of the
# reset and the uninstall are given through a pseudo terminal (script), as a person would type them.
set -euo pipefail
cd ~/classguard
step() { printf '\n===== %s\n' "$1"; }
show() { printf '$ %s\n' "$*"; "$@"; }

if [ "${1:-}" = packages ]; then
    step "system"
    lsb_release -ds; uname -r; free -m | head -2; nproc
    id; ls -ld "$HOME"
    step "§1 packages (sudo)"
    sudo DEBIAN_FRONTEND=noninteractive apt-get update -qq
    show sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq openjdk-21-jdk-headless docker.io \
        docker-compose-v2 git python3 openssl util-linux curl >/dev/null
    show sudo usermod -aG docker "$USER"
    java -version 2>&1 | head -1; docker --version; docker compose version
    step "clean state before the text"
    show test ! -e "$HOME/.config/classguard"
    show test ! -e /opt/classguard
    show test ! -e /etc/classguard
    getent passwd classguard-migrate classguard-partition classguard-retention && exit 1 || echo "no classguard users"
    exit 0
fi

export CLASSGUARD_SECRETS_DIR="$HOME/.config/classguard/local-secrets"
id -nG | tr ' ' '\n' | grep -qx docker || { echo "not in group docker"; exit 1; }

step "§2 secrets"
show database/scripts/prepare-secrets.sh
show ls -la "$CLASSGUARD_SECRETS_DIR"
show database/scripts/prepare-secrets.sh   # second run keeps the files

step "§3 build"
show bash -c "cd server && ./gradlew --no-daemon -q installMigration installPartition installRetention"
ls server/build/migration-dist server/build/partition-dist server/build/retention-dist | grep jar

step "§4 system users (sudo)"
show sudo database/scripts/install-migration-user.sh
show sudo database/scripts/install-maintenance.sh

step "§5 database"
show database/scripts/start.sh
show database/scripts/setup.sh
show database/scripts/migrate.sh
show docker compose -f database/compose.yaml exec -T -u postgres postgres psql -X -A -t -d classguard \
    -c "SELECT 'structure version ' || version FROM app.structure_version"
show database/scripts/check-migration-user.sh
show sudo systemctl start classguard-partition.service
show sudo systemctl start classguard-retention.service
show sudo journalctl -u classguard-partition -u classguard-retention -n 30 --no-pager -o cat
sudo journalctl -u classguard-partition -o cat | grep -q 'partition: done; 0 audit part(s) created'
sudo journalctl -u classguard-retention -o cat | grep -q 'retention: done; 0 failed sign-in(s) deleted'
show systemctl list-timers 'classguard-*' --no-pager
show database/scripts/check-maintenance.sh
show systemd-analyze security classguard-partition.service --no-pager | tail -1
show systemd-analyze security classguard-retention.service --no-pager | tail -1

step "§5 idempotence and a missing part: drop the latest empty part, run the timer service"
latest="$(date -u -d "$(date -u +%Y-%m-01) +2 month" +%Y_%m)"
docker compose -f database/compose.yaml exec -T -u postgres postgres psql -X -q -d classguard \
    -c "DROP TABLE audit.organization_record_$latest; DROP TABLE audit.platform_record_$latest;"
show sudo systemctl start classguard-partition.service
show sudo journalctl -u classguard-partition -n 3 --no-pager -o cat
sudo journalctl -u classguard-partition -n 3 -o cat | grep -q 'partition: done; 2 audit part(s) created'
show docker compose -f database/compose.yaml exec -T -u postgres postgres psql -X -A -t -d classguard \
    -c "SELECT count(*) || ' audit parts' FROM pg_inherits WHERE inhparent IN ('audit.organization_record'::regclass, 'audit.platform_record'::regclass)"

step "§6 server and /health"
server/scripts/run-local.sh > /tmp/server.log 2>&1 &
SERVER=$!
for _ in $(seq 1 120); do
    grep -q "Started ClassGuardApplication\|Tomcat started" /tmp/server.log && break
    kill -0 "$SERVER" 2>/dev/null || { cat /tmp/server.log; exit 1; }
    sleep 2
done
CA="$(sed -n 's/^Test authority of this run: \([^ ]*\).*/\1/p' /tmp/server.log | head -1)"
show curl -sS --fail -w '\nHTTP %{http_code}\n' --cacert "$CA" https://localhost:8443/health
echo "server log (last lines):"; tail -5 /tmp/server.log
pkill -f 'ClassGuardApplication|bootRun' || true; kill "$SERVER" 2>/dev/null || true; wait "$SERVER" 2>/dev/null || true
sleep 3

step "§7 scripts/check.sh"
show scripts/check.sh

step "§8 stop and start again"
show docker compose -f database/compose.yaml stop
show database/scripts/start.sh
show sudo systemctl start classguard-partition.service classguard-retention.service
show systemctl show -P Result classguard-partition.service

step "§9 reset: wrong phrase keeps everything, right phrase deletes"
printf 'yes\n' | script -qec database/scripts/reset-local.sh /dev/null && exit 1 || echo "(refused as expected)"
show docker volume inspect --format '{{.Name}} still exists' classguard-local_classguard-pgdata
printf 'yes\n' | database/scripts/reset-local.sh && exit 1 || echo "(non-terminal refused as expected)"
printf 'reset classguard-local\n' | script -qec database/scripts/reset-local.sh /dev/null
docker volume inspect classguard-local_classguard-pgdata >/dev/null 2>&1 && exit 1 || echo "volume deleted"
show database/scripts/start.sh
show database/scripts/setup.sh
show database/scripts/migrate.sh
show sudo systemctl start classguard-partition.service

step "§10 uninstall"
printf 'no\n' | sudo database/scripts/uninstall-maintenance.sh && exit 1 || echo "(not confirmed, as expected)"
show systemctl is-active classguard-partition.timer
printf 'uninstall classguard-maintenance\n' | sudo database/scripts/uninstall-maintenance.sh
getent passwd classguard-partition classguard-retention && exit 1 || echo "users removed"
show test ! -e /etc/systemd/system/classguard-partition.timer
show test ! -e /opt/classguard/partition
show test ! -e /etc/classguard/retention
show test -e /opt/classguard/migrate
systemctl list-timers 'classguard-*' --no-pager

step "ACCEPTANCE IN VM: ALL STEPS PASSED"
