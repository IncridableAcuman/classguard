#!/usr/bin/env bash
# Part 10 (D-147): prepares the private secret directory of the local setup, without sudo.
#   export CLASSGUARD_SECRETS_DIR=~/.config/classguard/local-secrets
#   database/scripts/prepare-secrets.sh
# Makes the directory (mode 700, owned by you) and the missing files postgres-admin, app-db and sign-in-failure-key
# (mode 600, one link), each with 32 random bytes as 64 hexadecimal characters. Existing files are kept and only checked; nothing is
# changed in a directory or file that has the wrong owner, mode or type: the script refuses it and names the reason.
# No value is ever printed, put on a command line or into the environment.
set -euo pipefail
: "${CLASSGUARD_SECRETS_DIR:?set CLASSGUARD_SECRETS_DIR to the local secret directory}"
[ $# -eq 0 ] || { echo "usage: database/scripts/prepare-secrets.sh (no options)" >&2; exit 2; }
DIR="$CLASSGUARD_SECRETS_DIR"
case "$DIR" in
    /*) ;;
    *) echo "CLASSGUARD_SECRETS_DIR must be an absolute path" >&2; exit 2 ;;
esac
umask 077

if [ -L "$DIR" ]; then
    echo "$DIR: is a symbolic link; refused" >&2; exit 1
elif [ -e "$DIR" ]; then
    [ -d "$DIR" ] || { echo "$DIR: exists and is not a directory; refused" >&2; exit 1; }
    [ "$(stat -c %u "$DIR")" = "$(id -u)" ] || { echo "$DIR: not owned by you; refused" >&2; exit 1; }
    [ "$(stat -c %a "$DIR")" = 700 ] || { echo "$DIR: mode must be 700 (it is not changed here); refused" >&2; exit 1; }
else
    mkdir -p -m 700 "$DIR"
    echo "made $DIR (mode 700)"
fi

for name in postgres-admin app-db sign-in-failure-key; do
    file="$DIR/$name"
    if [ -L "$file" ]; then
        echo "$file: is a symbolic link; refused" >&2; exit 1
    elif [ -e "$file" ]; then
        [ -f "$file" ] && [ "$(stat -c '%u %a %h' "$file")" = "$(id -u) 600 1" ] && [ -s "$file" ] \
            || { echo "$file: must be a non-empty regular file of yours with mode 600 and one link; refused" >&2; exit 1; }
        echo "kept $name (existing file, not shown)"
    else
        tmp="$(mktemp "$DIR/.$name.XXXXXX")"
        head -c 32 /dev/urandom | od -An -v -tx1 | tr -d ' \n' > "$tmp"   # 64 hex characters, 256 bits
        chmod 600 "$tmp"
        mv -n "$tmp" "$file"
        [ ! -e "$tmp" ] || { rm -f "$tmp"; echo "$file: appeared meanwhile; refused" >&2; exit 1; }
        echo "made $name (mode 600, not shown)"
    fi
done
