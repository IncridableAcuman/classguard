#!/usr/bin/env bash
# Part 10 (D-147): deletes the LOCAL development database and all its data, after an explicit confirmation.
#   database/scripts/reset-local.sh
# Works only on the Docker Compose project classguard-local of database/compose.yaml (container label and volume
# classguard-local_classguard-pgdata) on the local Docker; it never connects to a database and refuses:
#   - any option or argument (there is no option that skips the question);
#   - a standard input that is not a terminal (no automatic or hidden reset, never from another script);
#   - a Docker that is not the local one (DOCKER_HOST or a Docker context with a network address);
#   - a compose file whose database is not published only on 127.0.0.1:5442;
#   - a volume or container that does not carry the label of the project classguard-local.
# Secrets in CLASSGUARD_SECRETS_DIR and the installed system users stay. Afterwards: start.sh, setup.sh, migrate.sh.
set -euo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT=classguard-local
VOLUME="${PROJECT}_classguard-pgdata"
PHRASE="reset $PROJECT"
COMPOSE_FILE="$HERE/../compose.yaml"

[ $# -eq 0 ] || { echo "reset-local.sh takes no options or arguments; refused" >&2; exit 2; }
[ -t 0 ] || { echo "standard input is not a terminal; the reset is only done by a person; refused" >&2; exit 2; }
if [ -n "${DOCKER_HOST:-}" ] && [[ "$DOCKER_HOST" != unix://* ]]; then
    echo "DOCKER_HOST points to another Docker; only the local Docker is reset; refused" >&2; exit 2
fi
if [ -n "${DOCKER_CONTEXT:-}" ] && [ "$DOCKER_CONTEXT" != default ]; then
    echo "DOCKER_CONTEXT is set to another context; refused" >&2; exit 2
fi
endpoint="$(docker context inspect --format '{{.Endpoints.docker.Host}}' 2>/dev/null || true)"
[[ "$endpoint" == unix://* ]] || { echo "the Docker context is not a local socket; refused" >&2; exit 2; }
grep -qx 'name: classguard-local' "$COMPOSE_FILE" && grep -q '"127.0.0.1:5442:5432"' "$COMPOSE_FILE" \
    || { echo "$COMPOSE_FILE is not the local development database; refused" >&2; exit 2; }

container_project() { # $1: container name
    docker container inspect --format '{{index .Config.Labels "com.docker.compose.project"}}' "$1" 2>/dev/null
}
containers="$(docker ps -a --filter "label=com.docker.compose.project=$PROJECT" --format '{{.Names}}')"
has_volume=false
if docker volume inspect "$VOLUME" >/dev/null 2>&1; then
    [ "$(docker volume inspect --format '{{index .Labels "com.docker.compose.project"}}' "$VOLUME")" = "$PROJECT" ] \
        || { echo "volume $VOLUME does not belong to the project $PROJECT; refused" >&2; exit 2; }
    has_volume=true
fi
if [ "$has_volume" = false ] && [ -z "$containers" ]; then
    echo "nothing to reset: no container and no volume of $PROJECT"
    exit 0
fi

echo "WARNING: this deletes the local ClassGuard development database and ALL its data:"
[ -n "$containers" ] && echo "  containers: $(echo "$containers" | tr '\n' ' ')"
[ "$has_volume" = true ] && echo "  volume:     $VOLUME (organizations, accounts, sessions, audit records)"
echo "It cannot be undone. Secrets and system users stay."
printf 'Type "%s" to delete it: ' "$PHRASE"
IFS= read -r answer || answer=""
[ "$answer" = "$PHRASE" ] || { echo "not confirmed; nothing deleted" >&2; exit 1; }

: "${CLASSGUARD_SECRETS_DIR:=/nonexistent}" # compose.yaml needs the variable to be set; no file is read by "down".
export CLASSGUARD_SECRETS_DIR
for name in $containers; do
    [ "$(container_project "$name")" = "$PROJECT" ] || { echo "container $name: wrong label; refused" >&2; exit 2; }
done
docker compose -f "$COMPOSE_FILE" -p "$PROJECT" down --remove-orphans
if [ "$has_volume" = true ]; then
    docker volume rm "$VOLUME" >/dev/null
fi
echo "Local database deleted. Next: database/scripts/start.sh, setup.sh, migrate.sh (see docs/LOCAL_DEVELOPMENT.md)."
