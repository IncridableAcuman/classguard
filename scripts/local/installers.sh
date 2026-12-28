#!/usr/bin/env bash
# Builds the agent installers of the local try-out server (scripts/local/start.sh) and uploads them as the test
# Platform Operator, so that the download links of the landing page work (map 6.4, D-282):
#   https://localhost:8443/api/v1/public/agent-installer/file?system=linux     (Debian package)
#   https://localhost:8443/api/v1/public/agent-installer/file?system=windows   (MSI)
#
#   scripts/local/installers.sh          for this computer only (the agents connect to 127.0.0.1)
#   scripts/local/installers.sh --lan    for other computers of the local network: the agents connect to the
#                                        agent port (PORT+1) of start.sh --lan on this computer's network address
#
# Run it while the server runs. The packages hold only public things: the server's agent name, its test certificate
# authority, the rules key and the release key of this try-out; a computer still joins only with a room code. They are
# kept in ~/.local/share/classguard-local/installers. Needs Go and dpkg-deb; the MSI tool wixl is used from the
# system, or downloaded once (apt-get download, no sudo) into ~/.local/share/classguard-local/tools.
set -euo pipefail
[ "$(id -u)" != 0 ] || { echo "run as your own user, not as root" >&2; exit 1; }
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DIR="${CLASSGUARD_LOCAL_DIR:-$HOME/.local/share/classguard-local}"
PORT="${CLASSGUARD_LOCAL_PORT:-8443}"
AGENT_NAME=agent.classguard.local
S="$DIR/secrets"
OUT="$DIR/installers"
BASE="https://localhost:$PORT"
LAN=no
for a in "$@"; do
    case "$a" in
        --lan) LAN=yes ;;
        *) echo "unknown option $a (use --lan)" >&2; exit 2 ;;
    esac
done
for tool in go dpkg-deb curl python3; do
    command -v "$tool" >/dev/null || { echo "missing: $tool" >&2; exit 1; }
done
for f in "$S/ca.crt" "$S/rules-public.pem" "$DIR/operator-password"; do
    [ -s "$f" ] || { echo "missing $f: run scripts/local/start.sh first" >&2; exit 1; }
done
umask 077
mkdir -p "$OUT"

if [ "$LAN" = yes ]; then
    IP="$(ip -4 route get 1.1.1.1 2>/dev/null | sed -n 's/.* src \([0-9.]*\).*/\1/p')"
    [ -n "$IP" ] || { echo "no local network address found" >&2; exit 1; }
    ADDRESS="$IP:$((PORT + 1))"
else
    ADDRESS="127.0.0.1:$PORT"
fi

echo "== 1/4 release key of this try-out (signs agent updates)"
if [ ! -s "$S/release-primary.key" ]; then
    (cd "$ROOT/agent" && go run ./cmd/classguard-release keygen -out "$S/release-primary.key" >/dev/null)
fi
UPDATE_KEY="$(cd "$ROOT/agent" && go run ./cmd/classguard-release public -key "$S/release-primary.key")"

echo "== 2/4 MSI tool"
WIXL_BIN="$(command -v wixl || true)"
if [ -z "$WIXL_BIN" ]; then
    T="$DIR/tools"
    if [ ! -x "$T/root/usr/bin/wixl" ]; then
        mkdir -p "$T/debs"
        (cd "$T/debs" && apt-get download wixl wixl-data msitools libmsi-1.0-0 libgcab-1.0-0 >/dev/null)
        for d in "$T"/debs/*.deb; do dpkg-deb -x "$d" "$T/root"; done
    fi
    WIXL_BIN="$T/root/usr/bin/wixl"
    export LD_LIBRARY_PATH="$T/root/usr/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
fi

echo "== 3/4 build for $AGENT_NAME:$PORT at $ADDRESS"
DEB="$OUT/classguard-agent_amd64.deb"
MSI="$OUT/ClassGuardAgent.msi"
rm -f "$DEB" "$MSI"
"$ROOT/agent/packaging/linux/build-deb.sh" --server "$AGENT_NAME:$PORT" --address "$ADDRESS" --ca "$S/ca.crt" \
    --rules-key "$S/rules-public.pem" --update-key "$UPDATE_KEY" --out "$DEB"
WIXL="$WIXL_BIN" "$ROOT/agent/packaging/windows/build-msi.sh" --server "$AGENT_NAME:$PORT" --address "$ADDRESS" \
    --ca "$S/ca.crt" --rules-key "$S/rules-public.pem" --update-key "$UPDATE_KEY" --out "$MSI"
VERSION="$(sed -n 's/^var Version = "\(.*\)"$/\1/p' "$ROOT/agent/cmd/classguard-agent/main.go")"

echo "== 4/4 upload as the test Platform Operator"
curl -sk --max-time 5 -o /dev/null "$BASE/api/v1/public/agent-installer" \
    || { echo "the server does not answer on $BASE: start it with scripts/local/start.sh" >&2; exit 1; }
JAR="$(mktemp)"
trap 'rm -f "$JAR"' EXIT
api() { # method path [json body]: prints the answer, fails on a status of 400 or more
    local answer status
    answer="$(curl -sk --max-time 60 -b "$JAR" -c "$JAR" -H "Origin: $BASE" -H "Content-Type: application/json" \
        -X "$1" ${3:+--data-binary @-} -w '\n%{http_code}' "$BASE$2" <<<"${3:-}")"
    status="${answer##*$'\n'}"
    answer="${answer%$'\n'*}"
    if [ "$status" -ge 400 ]; then
        echo "$1 $2: $status $answer" >&2
        return 1
    fi
    printf '%s' "$answer"
}
python3 -c 'import json,sys; print(json.dumps({"email": "operator@classguard.test", "password": sys.argv[1]}))' \
    "$(cat "$DIR/operator-password")" | api POST /api/v1/operator-session "$(cat)" >/dev/null
upload() { # system file
    local size id
    size="$(stat -c %s "$2")"
    id="$(api POST /api/v1/agent-installers "{\"system\":\"$1\",\"version\":\"$VERSION\",\"size\":$size,\"notes\":\"local try-out, $ADDRESS\"}" \
        | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')"
    python3 - "$2" <<'PY' | while IFS=' ' read -r part data; do api PUT "/api/v1/agent-installers/$id/parts/$part" "{\"data\":\"$data\"}" >/dev/null; done
import base64, sys
with open(sys.argv[1], 'rb') as f:
    part = 0
    while chunk := f.read(512 * 1024):
        print(part, base64.b64encode(chunk).decode())
        part += 1
PY
    api POST "/api/v1/agent-installers/$id/completion" >/dev/null
    echo "uploaded $1: $(basename "$2"), $size bytes"
}
upload linux "$DEB"
upload windows "$MSI"
api DELETE /api/v1/session >/dev/null || true

cat <<INFO

  Downloads (also on $BASE/welcome/):
    $BASE/api/v1/public/agent-installer/file?system=linux
    $BASE/api/v1/public/agent-installer/file?system=windows
  The agents connect to $ADDRESS and check the server as $AGENT_NAME.
  The links open on this computer only (the console listens on 127.0.0.1, D-81): download the files here and
  copy them to the classroom computers (USB stick or a shared folder).
  Linux:   sudo apt install ./classguard-agent_amd64.deb, then sudo classguard-enroll <room code>
           (or in one step: sudo CLASSGUARD_ROOM_CODE=<room code> apt install ./classguard-agent_amd64.deb)
  Windows: open ClassGuardAgent.msi; after the installation a window asks for the room code (D-282).
           The MSI is not signed: Windows SmartScreen warns ("More info", "Run anyway").
  Room codes: console, Rooms → a room → Room code.
INFO
