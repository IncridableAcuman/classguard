#!/usr/bin/env bash
# Map 21.9 (D-265): known vulnerabilities in the Go programs (agent, backup, qa) and in the Go standard library they
# are built with. govulncheck reports only vulnerable code the program can reach; any such finding fails.
# The agent is also checked as built for Windows, where it runs before the pilot.
#
#   scripts/govulncheck.sh                 self-test, then every module
#   scripts/govulncheck.sh agent backup    self-test, then the named modules
#
# Needs Go and network (proxy.golang.org, vuln.go.dev). The toolchain comes from each go.mod's toolchain line.
set -euo pipefail

GOVULNCHECK="golang.org/x/vuln/cmd/govulncheck@v1.1.4"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODULES=("$@")
[ ${#MODULES[@]} -gt 0 ] || MODULES=(agent backup qa)

command -v go >/dev/null 2>&1 || { echo "govulncheck: 'go' is needed but not found" >&2; exit 2; }

SCRATCH="$(mktemp -d)"
trap 'rm -rf "$SCRATCH"' EXIT
export GOBIN="$SCRATCH/bin"
(cd "$ROOT/agent" && go install "$GOVULNCHECK")
SCAN="$GOBIN/govulncheck"
FAILED=()

# The scanner must really block: a program that calls a known vulnerable function (golang.org/x/text v0.3.5,
# language.Parse, GO-2021-0113) must be found, otherwise the scan is broken.
echo "== self-test of govulncheck"
mkdir -p "$SCRATCH/weak"
cat >"$SCRATCH/weak/go.mod" <<'EOF'
module selftest

go 1.26

require golang.org/x/text v0.3.5
EOF
cat >"$SCRATCH/weak/main.go" <<'EOF'
package main

import "golang.org/x/text/language"

func main() { _, _ = language.Parse("uz") }
EOF
(cd "$SCRATCH/weak" && go mod download golang.org/x/text && go mod tidy >/dev/null 2>&1) || true
SELFTEST="$(cd "$SCRATCH/weak" && "$SCAN" ./... 2>&1 || true)"
if grep -q "GO-2021-0113" <<<"$SELFTEST"; then
    echo "govulncheck blocks as expected"
else
    FAILED+=("self-test: govulncheck did not find a known vulnerable call")
fi

for module in "${MODULES[@]}"; do
    echo "== $module"
    if ! (cd "$ROOT/$module" && "$SCAN" ./...); then
        FAILED+=("$module: reachable known vulnerability, or the scan failed")
    fi
    if [ "$module" = agent ]; then
        echo "== agent (Windows)"
        if ! (cd "$ROOT/agent" && GOOS=windows GOARCH=amd64 "$SCAN" ./...); then
            FAILED+=("agent (Windows): reachable known vulnerability, or the scan failed")
        fi
    fi
done

if [ ${#FAILED[@]} -gt 0 ]; then
    printf 'govulncheck FAILED:\n'
    printf '  - %s\n' "${FAILED[@]}"
    exit 1
fi
echo "govulncheck PASSED"
