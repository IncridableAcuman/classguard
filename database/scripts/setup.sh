#!/usr/bin/env bash
# One-time setup (can run again): roles and rights (setup/roles.sql), then the password of the application
# account from $CLASSGUARD_SECRETS_DIR/app-db as a SCRAM verifier (P3-6 P-A).
# Everything goes to psql through standard input of `docker compose exec`: no secret and no verifier is
# ever on a command line, in the environment of a process, or in Docker metadata; psql keeps no history.
set -euo pipefail
source "$(dirname "$0")/common.sh"
require_private_dir "$CLASSGUARD_SECRETS_DIR"
require_secret_file "$CLASSGUARD_SECRETS_DIR/app-db"

PSQL=("${COMPOSE[@]}" exec -T -u postgres postgres psql -X -q -v ON_ERROR_STOP=1 -d classguard)
"${PSQL[@]}" < "$HERE/../setup/roles.sql"

VERIFIER="$(python3 -I "$HERE/scram_verifier.py" < "$CLASSGUARD_SECRETS_DIR/app-db")"
printf "ALTER ROLE classguard_app PASSWORD '%s';\n" "$VERIFIER" | "${PSQL[@]}"
unset VERIFIER
echo "Setup done: roles classguard_app (LOGIN), classguard_migration (NOLOGIN until part 4)."
