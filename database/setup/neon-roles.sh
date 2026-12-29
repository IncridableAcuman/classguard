#!/usr/bin/env bash
# Prints database/setup/roles.sql changed for a hosted PostgreSQL whose owner is no superuser (Neon, D-287): it may
# not name SUPERUSER attributes or give objects to postgres, and it needs SET and INHERIT on the roles that own
# schemas (it made them, so it holds their ADMIN option). Used by scripts/local/start.sh --neon and the Render image.
set -euo pipefail
ROLES="${1:-$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/roles.sql}"
sed -e "s/OWNER TO postgres/OWNER TO CURRENT_USER/" -e "s/ NOSUPERUSER//" "$ROLES" |
    awk '{print} /^\$\$;$/ && !done {print "GRANT classguard_migration, classguard_partition_owner," \
        " classguard_lookup_owner TO CURRENT_USER WITH INHERIT TRUE, SET TRUE;"; done=1}'
