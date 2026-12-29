#!/usr/bin/env bash
# Builds the agent installers (Windows MSI and Linux .deb) for the Guardix service on Render (D-289, map 6.4), at no
# cost: Go, dpkg-deb and wixl only.
#
#   scripts/deploy/render-installers.sh [--host guardix.onrender.com] [--rules-key rules-public.pem]
#
# Render ends TLS at its own proxy, so these agents trust the public authorities of the computer, check the name
# --host, and sign each request with their device key (D-289). Keys are made once and kept in
# ~/.local/share/guardix-production/secrets (mode 700); they never leave this computer except as said below:
#   release-primary.key  signs agent updates (map 6.10); keep it safe, it is not needed on Render
#   rules.key            signs the rules (C-4): paste it into Render as GUARDIX_RULES_SIGNING_KEY (skip when
#                        --rules-key gives the public half of a key Render already has)
# Then upload both files on the console page Agent releases (operator sign-in); the download buttons of the landing
# page and of the room codes then work.
set -euo pipefail
[ "$(id -u)" != 0 ] || { echo "run as your own user, not as root" >&2; exit 1; }
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DIR="${GUARDIX_PRODUCTION_DIR:-$HOME/.local/share/guardix-production}"
HOST=guardix.onrender.com
RULES_PUBLIC=""
while [ $# -gt 0 ]; do
    case "$1" in
        --host) HOST="$2"; shift 2 ;;
        --rules-key) RULES_PUBLIC="$2"; shift 2 ;;
        *) echo "unknown option $1 (use --host, --rules-key)" >&2; exit 2 ;;
    esac
done
[[ "$HOST" =~ ^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$ ]] \
    || { echo "--host must be a lower-case DNS name such as guardix.onrender.com" >&2; exit 2; }
for tool in go dpkg-deb openssl; do
    command -v "$tool" >/dev/null || { echo "missing: $tool" >&2; exit 1; }
done
umask 077
S="$DIR/secrets"
OUT="$DIR/installers"
mkdir -p "$S" "$OUT"
chmod 700 "$DIR" "$S"

echo "== 1/3 keys"
if [ ! -s "$S/release-primary.key" ]; then
    (cd "$ROOT/agent" && go run ./cmd/classguard-release keygen -out "$S/release-primary.key" >/dev/null)
    echo "   new release key: $S/release-primary.key"
fi
UPDATE_KEY="$(cd "$ROOT/agent" && go run ./cmd/classguard-release public -key "$S/release-primary.key")"
if [ -n "$RULES_PUBLIC" ]; then
    grep -q "BEGIN PUBLIC KEY" "$RULES_PUBLIC" || { echo "--rules-key is not a PEM public key" >&2; exit 2; }
    cp "$RULES_PUBLIC" "$S/rules-public.pem"
else
    if [ ! -s "$S/rules.key" ]; then
        openssl genpkey -algorithm ed25519 -out "$S/rules.key"
        echo "   new rules key: $S/rules.key (put it into Render as GUARDIX_RULES_SIGNING_KEY)"
    fi
    openssl pkey -in "$S/rules.key" -pubout -out "$S/rules-public.pem"
fi

echo "== 2/3 MSI tool"
WIXL_BIN="$(command -v wixl || true)"
if [ -z "$WIXL_BIN" ]; then
    T="$HOME/.local/share/classguard-local/tools"
    if [ ! -x "$T/root/usr/bin/wixl" ]; then
        mkdir -p "$T/debs"
        (cd "$T/debs" && apt-get download wixl wixl-data msitools libmsi-1.0-0 libgcab-1.0-0 >/dev/null)
        for d in "$T"/debs/*.deb; do dpkg-deb -x "$d" "$T/root"; done
    fi
    WIXL_BIN="$T/root/usr/bin/wixl"
    export LD_LIBRARY_PATH="$T/root/usr/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
fi

echo "== 3/3 build for https://$HOST (signed requests, D-289)"
VERSION="$(sed -n 's/^var Version = "\(.*\)"$/\1/p' "$ROOT/agent/cmd/classguard-agent/main.go")"
DEB="$OUT/classguard-agent_${VERSION}_amd64.deb"
MSI="$OUT/ClassGuardAgent-$VERSION.msi"
rm -f "$DEB" "$MSI"
umask 022
"$ROOT/agent/packaging/linux/build-deb.sh" --server "$HOST" --public --rules-key "$S/rules-public.pem" \
    --update-key "$UPDATE_KEY" --out "$DEB"
WIXL="$WIXL_BIN" "$ROOT/agent/packaging/windows/build-msi.sh" --server "$HOST" --public \
    --rules-key "$S/rules-public.pem" --update-key "$UPDATE_KEY" --out "$MSI"

cat <<INFO

  Built for https://$HOST, version $VERSION:
    $MSI
    $DEB
  SHA-256:
$(cd "$OUT" && sha256sum "$(basename "$MSI")" "$(basename "$DEB")" | sed 's/^/    /')

  Next steps:
  1. Render → guardix → Environment: GUARDIX_RULES_SIGNING_KEY = the text of $S/rules.key
     (only if it is not set yet; otherwise run again with --rules-key <its public key>). Save: Render redeploys.
  2. https://$HOST/sign-in?operator → Agent releases → Installers: upload the MSI (Windows) and the .deb (Linux).
  3. The landing page https://$HOST/welcome/ and every room code now offer the downloads.
INFO
