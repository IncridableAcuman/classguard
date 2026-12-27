#!/usr/bin/env bash
# One-time setup (can run again): roles, rights and the schema app (setup/roles.sql), then the password of the
# application account from $CLASSGUARD_SECRETS_DIR/app-db as a SCRAM verifier (P3-6 P-A), and from part 4 the
# verifier of the migration account, made by the system user classguard-migrate; from part 10 (D-143, D-144) the
# verifiers of the part maintenance and retention accounts, made by their system users (install-maintenance.sh).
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

# Part 10: the same for the part maintenance and retention accounts, when their system users are installed.
for pair in partition:classguard_partition_maintenance retention:classguard_retention backup:classguard_backup \
        operator-setup:classguard_operator_setup; do
    name="${pair%%:*}"; role="${pair#*:}"
    if id "classguard-$name" >/dev/null 2>&1; then
        VERIFIER="$(sudo -u "classguard-$name" -- /bin/sh -c \
            "exec /usr/bin/python3 -I /opt/classguard/$name/scram_verifier.py < /etc/classguard/$name/$name-db")"
        printf "ALTER ROLE %s PASSWORD '%s';\n" "$role" "$VERIFIER" | "${PSQL[@]}"
        unset VERIFIER
        echo "Password of $role set (from the system user classguard-$name)."
    else
        echo "$role has no password: its system user is not installed (sudo database/scripts/install-maintenance.sh)."
    fi
done
