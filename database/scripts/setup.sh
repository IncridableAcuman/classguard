#!/usr/bin/env bash
# One-time setup (can run again): roles, rights and the schema app (setup/roles.sql), then the password of the
# application account from $CLASSGUARD_SECRETS_DIR/app-db as a SCRAM verifier (P3-6 P-A), and from part 4 the
# verifier of the migration account, made by the system user classguard-migrate.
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

# Part 4 (P3-11): the password of the migration account is the file of the system user classguard-migrate. Only
# its SCRAM verifier leaves that user (made by that user, read through a pipe); the password itself never does.
if id classguard-migrate >/dev/null 2>&1; then
    VERIFIER="$(sudo -u classguard-migrate -- /bin/sh -c \
        'exec /usr/bin/python3 -I /opt/classguard/migrate/scram_verifier.py < /etc/classguard/migrate/migration-db')"
    printf "ALTER ROLE classguard_migration PASSWORD '%s';\n" "$VERIFIER" | "${PSQL[@]}"
    unset VERIFIER
    echo "Setup done: roles classguard_app and classguard_migration (both LOGIN, passwords set), schema app."
else
    echo "Setup done: role classguard_app (password set); classguard_migration has no password yet:" \
        "run sudo database/scripts/install-migration-user.sh, then this script again (part 4)."
fi
