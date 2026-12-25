#!/usr/bin/env bash
# Part 10: tests of the local scripts that need neither sudo nor a Docker volume of the developer, run by
# scripts/check.sh. Secrets are made only in a temporary directory; no value is printed.
set -uo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
fail=0
ok() { echo "PASS  $1"; }
no() { echo "FAIL  $1"; fail=1; }
expect() { # $1: name, $2: expected exit code, rest: command
    local name="$1" want="$2"; shift 2
    "$@" >"$TMP/out" 2>&1 </dev/null; local got=$?
    if [ "$got" = "$want" ]; then ok "$name"; else no "$name (exit $got, expected $want)"; sed 's/^/      /' "$TMP/out"; fi
}

# prepare-secrets.sh
S="$TMP/secrets"
expect "prepare-secrets: makes the directory and three files" 0 env CLASSGUARD_SECRETS_DIR="$S" "$HERE/prepare-secrets.sh"
[ "$(stat -c %a "$S")" = 700 ] && ok "prepare-secrets: directory 700" || no "prepare-secrets: directory 700"
for f in postgres-admin app-db sign-in-failure-key; do
    [ "$(stat -c '%a %h' "$S/$f")" = "600 1" ] && grep -qxE '[0-9a-f]{64}' "$S/$f" \
        && ok "prepare-secrets: $f 600, 64 hex characters" || no "prepare-secrets: $f 600, 64 hex characters"
    grep -qF -- "$(cat "$S/$f")" "$TMP/out" && no "prepare-secrets: $f value printed" || ok "prepare-secrets: $f value not printed"
done
[ "$(cat "$S/app-db")" != "$(cat "$S/postgres-admin")" ] && ok "prepare-secrets: values differ" || no "prepare-secrets: values differ"
before="$(sha256sum "$S"/* | sha256sum)"
expect "prepare-secrets: a second run keeps the files" 0 env CLASSGUARD_SECRETS_DIR="$S" "$HERE/prepare-secrets.sh"
[ "$(sha256sum "$S"/* | sha256sum)" = "$before" ] && ok "prepare-secrets: existing values unchanged" || no "prepare-secrets: existing values unchanged"
chmod 644 "$S/app-db"
expect "prepare-secrets: a file with mode 644 is refused" 1 env CLASSGUARD_SECRETS_DIR="$S" "$HERE/prepare-secrets.sh"
[ "$(stat -c %a "$S/app-db")" = 644 ] && ok "prepare-secrets: the refused file is not changed" || no "prepare-secrets: the refused file is not changed"
chmod 600 "$S/app-db"
chmod 755 "$S"
expect "prepare-secrets: a directory with mode 755 is refused" 1 env CLASSGUARD_SECRETS_DIR="$S" "$HERE/prepare-secrets.sh"
chmod 700 "$S"
ln -s "$S" "$TMP/link"
expect "prepare-secrets: a symbolic link is refused" 1 env CLASSGUARD_SECRETS_DIR="$TMP/link" "$HERE/prepare-secrets.sh"
expect "prepare-secrets: a relative path is refused" 2 env CLASSGUARD_SECRETS_DIR="relative/dir" "$HERE/prepare-secrets.sh"
expect "prepare-secrets: options are refused" 2 env CLASSGUARD_SECRETS_DIR="$S" "$HERE/prepare-secrets.sh" --force

# reset-local.sh: every refusal comes before any Docker action
expect "reset: an option is refused" 2 "$HERE/reset-local.sh" --yes
expect "reset: a non-terminal input is refused" 2 "$HERE/reset-local.sh"
if command -v script >/dev/null; then
    expect "reset: another Docker host is refused" 2 env DOCKER_HOST=tcp://db.example.org:2376 \
        script -qec "$HERE/reset-local.sh" /dev/null
    expect "reset: another Docker context is refused" 2 env DOCKER_CONTEXT=production \
        script -qec "$HERE/reset-local.sh" /dev/null
else
    no "reset: the command script (util-linux) is needed for the terminal tests"
fi

# systemd units
if command -v systemd-analyze >/dev/null; then
    expect "systemd units verify" 0 systemd-analyze verify "$HERE"/../systemd/*.service "$HERE"/../systemd/*.timer
    for u in "$HERE"/../systemd/*.service; do
        n="$(basename "$u" .service)"
        grep -qx "User=$n" "$u" && grep -qx 'NoNewPrivileges=yes' "$u" && grep -qx 'CapabilityBoundingSet=' "$u" \
            && grep -qx 'ProtectSystem=strict' "$u" && grep -qx 'ProtectHome=yes' "$u" \
            && ok "$n: own user, no privileges, read-only system" || no "$n: own user, no privileges, read-only system"
    done
    grep -q 'audit.create_parts' "$HERE"/../systemd/*.service && no "units contain SQL" || ok "units contain no SQL"
fi

for f in "$HERE"/*.sh "$HERE"/../../scripts/*.sh; do
    bash -n "$f" || { no "syntax: $f"; continue; }
done
ok "syntax of all scripts"
exit $fail
