#!/usr/bin/env bash
# LAN test of the Windows agent (D-175, D-179, D-180), step 1, as the developer (no sudo).
#   database/lan-test/prepare-certificates.sh AGENT_NAME AGENT_IP
# Makes in ~/.config/classguard/lan-test (700, files 600) a test authority valid for 90 days and three certificates
# signed by it: the database (127.0.0.1, localhost; the server checks verify-full), the console (localhost,
# 127.0.0.1) and the agent name (AGENT_NAME and AGENT_IP), plus random secrets: the passwords of classguard_app and
# classguard_migration and the sign-in failure key. Nothing is shown. Can run again: existing files are kept.
set -euo pipefail
[ "$(id -u)" != 0 ] || { echo "run as the developer, not as root" >&2; exit 1; }
AGENT_NAME="${1:?agent name, for example agent.classguard.lan}"
AGENT_IP="${2:?IPv4 address of this computer on the local network}"
[[ "$AGENT_NAME" =~ ^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$ ]] || { echo "bad agent name" >&2; exit 1; }
[[ "$AGENT_IP" =~ ^[0-9]{1,3}(\.[0-9]{1,3}){3}$ ]] || { echo "bad IPv4 address" >&2; exit 1; }
DIR="${CLASSGUARD_LAN_TEST_DIR:-$HOME/.config/classguard/lan-test}"
umask 077
mkdir -p "$DIR"; chmod 700 "$DIR"; cd "$DIR"

if [ ! -s ca.key ]; then
    openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -keyout ca.key -out ca.crt -days 90 \
        -subj "/CN=ClassGuard LAN test authority" -addext "basicConstraints=critical,CA:TRUE" \
        -addext "keyUsage=critical,keyCertSign,cRLSign" 2>/dev/null
fi
issue() { # name, subjectAltName
    [ -s "$1.crt" ] && return 0
    openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -keyout "$1.key" -out "$1.csr" -subj "/CN=$1" 2>/dev/null
    printf 'basicConstraints=CA:FALSE\nkeyUsage=critical,digitalSignature\nextendedKeyUsage=serverAuth\nsubjectAltName=%s\n' "$2" > "$1.ext"
    openssl x509 -req -in "$1.csr" -CA ca.crt -CAkey ca.key -CAcreateserial -out "$1.crt" -days 90 -extfile "$1.ext" 2>/dev/null
    rm -f "$1.csr" "$1.ext"
}
issue database "IP:127.0.0.1,DNS:localhost"
issue console "DNS:localhost,IP:127.0.0.1"
issue agent "DNS:$AGENT_NAME,IP:$AGENT_IP"
secret() { [ -s "$1" ] || head -c 32 /dev/urandom | base64 | tr -d '/+=\n' > "$1"; }
secret app-db
secret migration-db
secret failure-key
# The rules signing key (map 7.x, D-256, D-267): without it the server signs no rules, tasks or removal permits.
if [ ! -s rules.key ]; then
    openssl genpkey -algorithm ed25519 -out rules.key 2>/dev/null
    openssl pkey -in rules.key -pubout -out rules-public.pem
fi
printf '%s\n%s\n' "$AGENT_NAME" "$AGENT_IP" > agent-address
chmod 600 ./*
echo "prepared in $DIR: ca.crt (copy it to the Windows computer), database, console and agent certificates, secrets"
