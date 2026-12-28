#!/usr/bin/env bash
# The one local command of M1 part 9 (readiness plan §5, D-138): all tests, the secret scan and the dependency scan.
# A second run at the same time is refused (lock file). Exit code 0 only when every step passed.
#
#   scripts/check.sh            everything
#   scripts/check.sh --scans    only the scans and their self-test (no Gradle build)
#
# Needs Docker (test databases and the scanners) and network for the dependency and image scans (osv.dev, the
# registries and Trivy's vulnerability database). The Go programs are scanned by scripts/govulncheck.sh
# and analysed by scripts/staticcheck.sh.
set -euo pipefail

GITLEAKS_IMAGE="ghcr.io/gitleaks/gitleaks:v8.30.1@sha256:c00b6bd0aeb3071cbcb79009cb16a60dd9e0a7c60e2be9ab65d25e6bc8abbb7f"
OSV_IMAGE="ghcr.io/google/osv-scanner:v2.8.1@sha256:d643fe87a1690564aad3675d994a2b602b03ac8284f54ee832b2222d0c0c2612"
# Map 21.10 (D-265): image scanner, and an old image with known fixed vulnerabilities for its self-test.
TRIVY_IMAGE="ghcr.io/aquasecurity/trivy:0.76.2@sha256:8f6bb947dbc528902e11f2f5be52f7b519f6a39d5d148f41166f2040499768fb"
WEAK_IMAGE="docker.io/library/alpine:3.12.0@sha256:185518070891758909c9f839cf4ca393ee977ac378609f700f60a771a2dfe321"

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

# Preconditions: fail at once with a clear reason instead of deep inside a step.
for tool in docker git flock od; do
    command -v "$tool" >/dev/null 2>&1 || { echo "check: '$tool' is needed but not found" >&2; exit 2; }
done
if ! git -C "$ROOT" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    # The secret scan reads the git history; outside a git clone it would find nothing and seem to pass.
    echo "check: $ROOT is not a git working tree (clone the repository; the secret scan reads its history)" >&2
    exit 2
fi
if ! docker info >/dev/null 2>&1; then
    echo "check: Docker is not reachable (it runs the test databases and both scanners)" >&2
    exit 2
fi
if [ "$ONLY_SCANS" = false ] && ! command -v java >/dev/null 2>&1 && [ -z "${JAVA_HOME:-}" ]; then
    echo "check: Java 21 is needed for the build (no java on PATH, no JAVA_HOME)" >&2
    exit 2
fi

SCRATCH="$(mktemp -d)"
trap 'rm -rf "$SCRATCH"' EXIT
FAILED=()

step() { printf '\n== %s\n' "$1"; }

gitleaks_git() { # $1: repository. Its .gitleaksignore lists checked test values, one finding per line.
    local ignore=()
    [ -f "$1/.gitleaksignore" ] && ignore=(--gitleaks-ignore-path /repo/.gitleaksignore)
    docker run --rm --network none -v "$1:/repo:ro" "$GITLEAKS_IMAGE" git /repo --redact --no-banner \
        --log-level warn --exit-code 1 "${ignore[@]}"
}
gitleaks_stdin() {
    docker run --rm -i --network none "$GITLEAKS_IMAGE" stdin --redact --no-banner --log-level warn --exit-code 1
}
uncommitted() { # $1: repository. Changed tracked files, and new files git does not ignore (git diff omits those).
    git -C "$1" diff HEAD
    git -C "$1" ls-files -z --others --exclude-standard | (cd "$1" && xargs -0 -r cat --)
}
osv() { # $1: folder with lock files; rest: --lockfile names
    local folder="$1"; shift
    local args=()
    for file in "$@"; do args+=(--lockfile "gradle.lockfile:/src/$file"); done
    docker run --rm -v "$folder:/src:ro" "$OSV_IMAGE" scan source "${args[@]}"
}

images() { # the container images the product runs, as pinned in its compose files
    grep -hE '^[[:space:]]*image:' "$ROOT"/database/compose.yaml | awk '{print $2}'
}
trivy_image() { # $1: image. Fails on a HIGH or CRITICAL vulnerability that has a fixed version and is not
    # listed as checked in .trivyignore.yaml.
    mkdir -p "$SCRATCH/trivy-cache"
    docker run --rm --user "$(id -u):$(id -g)" -v "$SCRATCH/trivy-cache:/cache" \
        -v "$ROOT/.trivyignore.yaml:/ignore.yaml:ro" "$TRIVY_IMAGE" image --ignorefile /ignore.yaml \
        --cache-dir /cache --quiet --no-progress --image-src remote --scanners vuln --severity HIGH,CRITICAL \
        --ignore-unfixed --exit-code 1 "$1"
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
printf 'key = "%s"\n' "ghp_$(od -An -tx1 -N18 /dev/urandom | tr -d ' \n')" >"$SCRATCH/leak/new-file.txt"
if uncommitted "$SCRATCH/leak" | gitleaks_stdin >/dev/null 2>&1; then
    FAILED+=("self-test: the secret scan did not find a secret in a new, not yet committed file")
fi
printf 'com.google.guava:guava:32.1.3-android=testRuntimeClasspath\nempty=\n' >"$SCRATCH/gradle.lockfile"
if osv "$SCRATCH" gradle.lockfile >/dev/null 2>&1; then
    FAILED+=("self-test: the dependency scan did not find a known weak library")
fi
if trivy_image "$WEAK_IMAGE" >/dev/null 2>&1; then
    FAILED+=("self-test: the image scan did not find the known fixed vulnerabilities of an old image")
fi
if [ ${#FAILED[@]} -eq 0 ]; then
    echo "the scanners block as expected"
fi

if [ "$ONLY_SCANS" = false ]; then
    step "local scripts (part 10): secrets, reset refusals, systemd units"
    if ! "$ROOT/database/scripts/test-local-scripts.sh"; then
        FAILED+=("tests of the local scripts failed")
    fi

    step "Gradle: cleanTest build (all tests, one test process)"
    if ! (cd "$ROOT/server" && ./gradlew --no-daemon cleanTest build); then
        FAILED+=("Gradle build or tests failed")
    fi
    # Totals from the test reports of this run (cleanTest removed older ones).
    TOTALS="$(cat "$ROOT"/server/build/test-results/*/*.xml 2>/dev/null | grep -o '<testsuite [^>]*>' \
        | sed -E 's/.* tests="([0-9]+)" skipped="([0-9]+)" failures="([0-9]+)" errors="([0-9]+)".*/\1 \2 \3 \4/' \
        | awk '{t+=$1; s+=$2; f+=$3+$4} END {printf "%d tests, %d failed, %d skipped", t, f, s}')"
    echo "test reports: $TOTALS"
fi

step "secret scan: git history"
if ! gitleaks_git "$ROOT"; then
    FAILED+=("secret scan: finding in the git history")
fi
step "secret scan: changes not yet committed"
if ! uncommitted "$ROOT" | gitleaks_stdin; then
    FAILED+=("secret scan: finding in changes not yet committed")
fi

step "dependency scan: Gradle lock files"
if ! osv "$ROOT/server" gradle.lockfile settings-gradle.lockfile; then
    FAILED+=("dependency scan: known vulnerability, or the scan failed")
fi

step "image scan: container images of the product"
IMAGES="$(images)"
if [ -z "$IMAGES" ]; then
    FAILED+=("image scan: no image found in the compose files")
fi
for image in $IMAGES; do
    echo "-- $image"
    if ! trivy_image "$image"; then
        FAILED+=("image scan: $image has a HIGH or CRITICAL vulnerability with a fix, or the scan failed")
    fi
done

echo
if [ ${#FAILED[@]} -gt 0 ]; then
    printf 'check FAILED:\n'
    printf '  - %s\n' "${FAILED[@]}"
    exit 1
fi
echo "check PASSED"
