#!/usr/bin/env bash
# Starts the local database (D-81) with new TLS material and waits until it is healthy.
# The container is made again so that it uses the new certificate; the data volume stays.
set -euo pipefail
source "$(dirname "$0")/common.sh"
require_private_dir "$CLASSGUARD_SECRETS_DIR"
require_secret_file "$CLASSGUARD_SECRETS_DIR/postgres-admin"
"$HERE/prepare-tls.sh"
"${COMPOSE[@]}" up -d --force-recreate --wait --wait-timeout 120
"${COMPOSE[@]}" ps
