#!/usr/bin/env bash
# The one local command of M1 part 9 (readiness plan §5, D-138): all tests, the secret scan and the dependency scan.
# A second run at the same time is refused (lock file). Exit code 0 only when every step passed.
#
#   scripts/check.sh            everything
#   scripts/check.sh --scans    only the two scans and their self-test (no Gradle build)
#
# Needs Docker (test databases and the two scanners) and network for the dependency scan (osv.dev).
set -euo pipefail

GITLEAKS_IMAGE="ghcr.io/gitleaks/gitleaks:v8.30.1@sha256:c00b6bd0aeb3071cbcb79009cb16a60dd9e0a7c60e2be9ab65d25e6bc8abbb7f"
OSV_IMAGE="ghcr.io/google/osv-scanner:v2.8.1@sha256:d643fe87a1690564aad3675d994a2b602b03ac8284f54ee832b2222d0c0c2612"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOCK="${XDG_RUNTIME_DIR:-/tmp}/classguard-check.lock"
ONLY_SCANS=false
case "${1:-}" in
    "") ;;
    --scans) ONLY_SCANS=true ;;
    *) echo "usage: scripts/check.sh [--scans]" >&2; exit 2 ;;
esac

exec 9>"$LOCK"
if ! flock -n 9; then
    echo "check: another check or build is running (lock $LOCK); builds never run in parallel" >&2
    exit 3
fi

SCRATCH="$(mktemp -d)"
trap 'rm -rf "$SCRATCH"' EXIT
FAILED=()

step() { printf '\n== %s\n' "$1"; }

gitleaks_git() { # $1: repository
    docker run --rm --network none -v "$1:/repo:ro" "$GITLEAKS_IMAGE" git /repo --redact --no-banner \
        --log-level warn --exit-code 1
}
gitleaks_stdin() {
    docker run --rm -i --network none "$GITLEAKS_IMAGE" stdin --redact --no-banner --log-level warn --exit-code 1
}
osv() { # $1: folder with lock files; rest: --lockfile names
    local folder="$1"; shift
    local args=()
    for file in "$@"; do args+=(--lockfile "gradle.lockfile:/src/$file"); done
    docker run --rm -v "$folder:/src:ro" "$OSV_IMAGE" scan source "${args[@]}"
}

# AT-086: the scanners must really block. A secret made at run time (never stored in the repository) and a known
# weak library must both be found; otherwise the scan is broken and the check fails.
step "self-test of the scanners"
mkdir -p "$SCRATCH/leak" && git -C "$SCRATCH/leak" init -q
TOKEN="ghp_$(od -An -tx1 -N18 /dev/urandom | tr -d ' \n')"
printf 'token = "%s"\n' "$TOKEN" >"$SCRATCH/leak/settings.txt"
git -C "$SCRATCH/leak" add settings.txt
git -C "$SCRATCH/leak" -c user.name=check -c user.email=check@example.invalid commit -q -m "self-test"
if gitleaks_git "$SCRATCH/leak" >/dev/null 2>&1; then
    FAILED+=("self-test: the secret scan did not find a planted secret")
fi
printf 'com.google.guava:guava:32.1.3-android=testRuntimeClasspath\nempty=\n' >"$SCRATCH/gradle.lockfile"
if osv "$SCRATCH" gradle.lockfile >/dev/null 2>&1; then
    FAILED+=("self-test: the dependency scan did not find a known weak library")
fi
if [ ${#FAILED[@]} -eq 0 ]; then
    echo "both scanners block as expected"
fi

if [ "$ONLY_SCANS" = false ]; then
    step "Gradle: cleanTest build (all tests, one test process)"
    if ! (cd "$ROOT/server" && ./gradlew --no-daemon cleanTest build); then
        FAILED+=("Gradle build or tests failed")
    fi
fi

step "secret scan: git history"
if ! gitleaks_git "$ROOT"; then
    FAILED+=("secret scan: finding in the git history")
fi
step "secret scan: changes not yet committed"
if ! git -C "$ROOT" diff HEAD | gitleaks_stdin; then
    FAILED+=("secret scan: finding in changes not yet committed")
fi

step "dependency scan: Gradle lock files"
if ! osv "$ROOT/server" gradle.lockfile settings-gradle.lockfile; then
    FAILED+=("dependency scan: known vulnerability, or the scan failed")
fi

echo
if [ ${#FAILED[@]} -gt 0 ]; then
    printf 'check FAILED:\n'
    printf '  - %s\n' "${FAILED[@]}"
    exit 1
fi
echo "check PASSED"
