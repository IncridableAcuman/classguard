#!/usr/bin/env bash
# Every map 21 check that needs the running product, in one command (used by the qa job of .github/workflows/ci.yml;
# runs the same on a developer computer with PostgreSQL 18 and Java 21):
#   1. Playwright E2E of the console (21.5) against the real server, with the Go agent built from agent/;
#   2. load test (21.11); 3. penetration test (21.12); 4. disaster recovery drill (21.13).
# The server is restarted between the steps, so the in-memory request limits of one step never touch the next.
# Every step runs even when an earlier one failed; exit 1 when any failed. Reports and logs: CLASSGUARD_QA_OUT
# (default $CLASSGUARD_QA_DIR/out).
#   QA_DEVICES (default 300), QA_LOAD_SECONDS (60), QA_DR_SECONDS (20) size the steps.
set -uo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DIR="${CLASSGUARD_QA_DIR:-$HOME/.local/share/classguard-qa}"
OUT="${CLASSGUARD_QA_OUT:-$DIR/out}"
export CLASSGUARD_QA_DIR="$DIR"
STACK="$ROOT/scripts/qa/stack.sh"
mkdir -p "$OUT"
FAILED=()
step() { printf '\n==== %s\n' "$1"; }

step "QA stack"
"$STACK" up || { echo "the QA stack did not start" >&2; tail -50 "$DIR/server.log" >&2; exit 1; }
eval "$("$STACK" env)"
export CLASSGUARD_E2E_URL CLASSGUARD_E2E_ACCOUNTS CLASSGUARD_E2E_AGENT_NAME CLASSGUARD_E2E_AGENT_CA \
    CLASSGUARD_E2E_RULES_PUBLIC_KEY CLASSGUARD_E2E_PSQL

step "1/4 Playwright E2E (21.5)"
(cd "$ROOT/agent" && CGO_ENABLED=0 go build -o "$OUT/classguard-agent" ./cmd/classguard-agent)
export CLASSGUARD_E2E_AGENT_BIN="$OUT/classguard-agent"
mkdir -p "$OUT/e2e-evidence"; export CLASSGUARD_E2E_EVIDENCE="$OUT/e2e-evidence"
# One spec file per server process: the request limits per user (D-159) live in memory, and the whole suite signs the
# same accounts in more often than a real user would. console.spec expects an organization without active devices,
# so it runs before the specs that enroll agents.
: > "$OUT/e2e.log"
for spec in e2e/console.spec.ts $(cd "$ROOT/console" && ls e2e/*.spec.ts | grep -v '^e2e/console.spec.ts$'); do
    name="$(basename "$spec" .spec.ts)"
    "$STACK" restart >/dev/null
    export PLAYWRIGHT_JUNIT_OUTPUT_NAME="$OUT/e2e-$name-junit.xml"
    (cd "$ROOT/console" && npx playwright test --reporter=list,junit "$spec" 2>&1 | tee -a "$OUT/e2e.log"
     exit "${PIPESTATUS[0]}") || FAILED+=("Playwright E2E ($name)")
done
# A spec skipped for a missing setting would look like a pass: every spec must have run.
if grep -qE '^\s+-\s' "$OUT/e2e.log"; then
    FAILED+=("Playwright E2E: skipped tests (a setting is missing)")
fi

step "2/4 load test (21.11)"
"$STACK" restart >/dev/null
(cd "$ROOT/qa" && go run ./load -url "$CLASSGUARD_E2E_URL" -ca "$CLASSGUARD_QA_CA" \
    -password-file "$CLASSGUARD_QA_PASSWORD_FILE" -devices "${QA_DEVICES:-300}" -enroll-parallel 8 -interval 30s \
    -duration "${QA_LOAD_SECONDS:-60}s" -out "$OUT/load.json") || FAILED+=("load test")

step "3/4 penetration test (21.12)"
"$STACK" restart >/dev/null
(cd "$ROOT/qa" && go run ./pentest -url "$CLASSGUARD_E2E_URL" -ca "$CLASSGUARD_QA_CA" \
    -accounts "$CLASSGUARD_QA_ACCOUNTS" -openapi "$ROOT/api/openapi.yaml" -out "$OUT/pentest.json") \
    || FAILED+=("penetration test")

step "4/4 disaster recovery drill (21.13)"
"$STACK" restart >/dev/null
"$ROOT/scripts/qa/dr-drill.sh" "${QA_DR_SECONDS:-20}" || FAILED+=("disaster recovery drill")
cp "$DIR/dr/report.json" "$OUT/dr.json" 2>/dev/null || true
cp "$DIR/server.log" "$OUT/server.log" 2>/dev/null || true

echo
if [ ${#FAILED[@]} -gt 0 ]; then
    printf 'QA FAILED:\n'; printf '  - %s\n' "${FAILED[@]}"
    exit 1
fi
echo "QA PASSED (reports in $OUT)"
