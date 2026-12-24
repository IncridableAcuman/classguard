#!/usr/bin/env bash
# Makes a new test authority and a new server certificate for the database (P3-7 A, like D-90).
# Written to $CLASSGUARD_SECRETS_DIR/postgres-tls/: ca.crt (public; the server trusts it), server.crt,
# server.key (mode 600, for the container only). The key of the authority is deleted after signing, so
# nobody can sign another certificate that the server would trust.
set -euo pipefail
source "$(dirname "$0")/common.sh"
require_private_dir "$CLASSGUARD_SECRETS_DIR"

umask 077
DIR="$CLASSGUARD_SECRETS_DIR/postgres-tls"
WORK="$(mktemp -d "$CLASSGUARD_SECRETS_DIR/.tls-XXXXXX")"
trap 'rm -rf "$WORK"' EXIT
cd "$WORK"
printf 'basicConstraints=CA:FALSE\nkeyUsage=critical,digitalSignature\nextendedKeyUsage=serverAuth\nsubjectAltName=IP:127.0.0.1,DNS:localhost\n' > server.ext
openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -keyout ca.key -out ca.crt -days 30 \
    -subj "/CN=ClassGuard local database CA" -addext basicConstraints=critical,CA:TRUE \
    -addext keyUsage=critical,keyCertSign 2>/dev/null
openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -keyout server.key -out server.csr \
    -subj "/CN=localhost" 2>/dev/null
openssl x509 -req -in server.csr -CA ca.crt -CAkey ca.key -CAcreateserial -out server.crt -days 30 \
    -extfile server.ext 2>/dev/null
rm -f ca.key server.csr ca.srl server.ext
chmod 600 server.key ca.crt server.crt
mkdir -p "$DIR" && chmod 700 "$DIR"
mv -f ca.crt server.crt server.key "$DIR/"
echo "Database TLS material: $DIR (authority valid 30 days; key of the authority deleted)"
