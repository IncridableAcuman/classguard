#!/usr/bin/env bash
# Map 21.8: static analysis of the Go programs (agent, backup, qa) with staticcheck: bugs, dead code, suspicious
# constructs and style rules; any finding fails. The agent is checked as built for Linux and Windows together, so
# code used on one system only is not reported as unused. (The server is compiled with -Xlint:all -Werror and the
# console with TypeScript's strict mode.)
#
#   scripts/staticcheck.sh                 self-test, then every module
#   scripts/staticcheck.sh agent           self-test, then the named modules
#
# Needs Go and network (proxy.golang.org) for the first run.
set -euo pipefail

STATICCHECK="honnef.co/go/tools/cmd/staticcheck@2025.1.1"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODULES=("$@")
[ ${#MODULES[@]} -gt 0 ] || MODULES=(agent backup qa)

command -v go >/dev/null 2>&1 || { echo "staticcheck: 'go' is needed but not found" >&2; exit 2; }

SCRATCH="$(mktemp -d)"
trap 'rm -rf "$SCRATCH"' EXIT
export GOBIN="$SCRATCH/bin"
(cd "$ROOT/agent" && go install "$STATICCHECK")
CHECK="$GOBIN/staticcheck"
FAILED=()

# The checker must really block: a pure function whose result is thrown away (SA4017) must be found.
echo "== self-test of staticcheck"
mkdir -p "$SCRATCH/weak"
cat >"$SCRATCH/weak/go.mod" <<'EOF'
module selftest

go 1.26
EOF
cat >"$SCRATCH/weak/main.go" <<'EOF'
package main

import "strings"

func main() {
	strings.ToUpper("a")
}
EOF
SELFTEST="$(cd "$SCRATCH/weak" && "$CHECK" ./... 2>&1 || true)"
if grep -q "SA4017" <<<"$SELFTEST"; then
    echo "staticcheck blocks as expected"
else
    FAILED+=("self-test: staticcheck did not find a thrown-away result")
fi

for module in "${MODULES[@]}"; do
    echo "== $module"
    if [ "$module" = agent ]; then
        if ! (cd "$ROOT/agent" && printf 'linux: GOOS=linux GOARCH=amd64\nwindows: GOOS=windows GOARCH=amd64\n' \
            | "$CHECK" -matrix ./...); then
            FAILED+=("agent: staticcheck findings (Linux and Windows)")
        fi
    elif ! (cd "$ROOT/$module" && "$CHECK" ./...); then
        FAILED+=("$module: staticcheck findings")
    fi
done

if [ ${#FAILED[@]} -gt 0 ]; then
    printf 'staticcheck FAILED:\n'
    printf '  - %s\n' "${FAILED[@]}"
    exit 1
fi
echo "staticcheck PASSED"
