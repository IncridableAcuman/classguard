# Shared checks of the database scripts (sourced, not run).
: "${CLASSGUARD_SECRETS_DIR:?set CLASSGUARD_SECRETS_DIR to the local secret directory}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE=(docker compose -f "$HERE/../compose.yaml")

require_private_dir() {
    local mode; mode="$(stat -c %a "$1")"
    [ -d "$1" ] && [ ! -L "$1" ] && [ "$mode" = 700 ] && [ "$(stat -c %u "$1")" = "$(id -u)" ] \
        || { echo "$1: must be a directory of this user with mode 700" >&2; exit 1; }
}
require_secret_file() {
    local mode; mode="$(stat -c %a "$1" 2>/dev/null || true)"
    [ -f "$1" ] && [ ! -L "$1" ] && [ "$mode" = 600 ] && [ "$(stat -c %u "$1")" = "$(id -u)" ] \
        && [ "$(stat -c %h "$1")" = 1 ] \
        || { echo "$1: must be a regular file of this user with mode 600 and one link" >&2; exit 1; }
}
