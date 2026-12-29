#!/usr/bin/env bash
# Builds the Guardix Agent MSI (C-7b, D-177) for one Guardix server.
#
#   agent/packaging/windows/build-msi.sh --server agent.school.uz --ca server-ca.pem --rules-key rules-key.pem \
#       --update-key <base64> [--reserve-key <base64>] [--address host:port] [--version 0.2.0] \
#       [--out ClassGuardAgent-0.2.0.msi]
#
# --server     the agent TLS name of the server (optionally :port), built in as SERVER; msiexec may override it
# --address    host:port to connect to when that name is not in DNS (a test server on a LAN), built in as the
#              default of ADDRESS; msiexec ... ADDRESS=host:port overrides it
# --ca         the certificate authority that signed the server's agent certificate (PEM)
# --public     the server is behind a proxy that ends TLS, such as Render (D-289): --server is its public name
#              (guardix.onrender.com), the agent trusts the system's public authorities and signs each request;
#              --ca is then optional
# --rules-key  the public key that signs the rules (PEM, openssl pkey -pubout of the server's signing key)
# --update-key the public key that signs agent releases (map 6.10, ADR-019), as printed by
#              "classguard-release public -key primary.key"; --reserve-key the same of the reserve key. They are built
#              into the program; without --update-key the agent can never update itself (--no-update to allow that)
#
# Then upload the package on the console page Agent releases (map 6.4): schools download it next to their room code.
#
# Needs Go and wixl (package msitools/wixl; WIXL may name the program). The package is NOT signed: until the
# code-signing certificate of D-177 is bought, sign it with a test certificate and use it on test computers only.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
agent="$(cd "$here/../.." && pwd)"
server="" ca="" public="" rules_key="" version="" out="" update_key="" reserve_key="" no_update="" address=""
while [ $# -gt 0 ]; do
    case "$1" in
        --server) server="$2"; shift 2 ;;
        --ca) ca="$2"; shift 2 ;;
        --public) public=1; shift ;;
        --rules-key) rules_key="$2"; shift 2 ;;
        --update-key) update_key="$2"; shift 2 ;;
        --reserve-key) reserve_key="$2"; shift 2 ;;
        --no-update) no_update=1; shift ;;
        --version) version="$2"; shift 2 ;;
        --address) address="$2"; shift 2 ;;
        --out) out="$2"; shift 2 ;;
        *) echo "unknown option $1" >&2; exit 2 ;;
    esac
done
if [ -z "$server" ] || { [ -z "$ca" ] && [ -z "$public" ]; } || [ -z "$rules_key" ]; then
    echo "needs --server, --ca (or --public) and --rules-key" >&2
    exit 2
fi
if ! [[ "$server" =~ ^[a-z0-9]([a-z0-9.-]*[a-z0-9])?(:[0-9]{1,5})?$ ]]; then
    echo "--server must be a lower-case host name, optionally with :port" >&2
    exit 2
fi
if [ -n "$address" ] && ! [[ "$address" =~ ^[A-Za-z0-9.-]+:[0-9]{1,5}$ ]]; then
    echo "--address must be host:port" >&2
    exit 2
fi
version="${version:-$(sed -n 's/^var Version = "\(.*\)"$/\1/p' "$agent/cmd/classguard-agent/main.go")}"
if ! [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "--version must be MAJOR.MINOR.PATCH (Windows Installer versions)" >&2
    exit 2
fi
key_ok() { [ "$(printf '%s' "$1" | base64 -d 2>/dev/null | wc -c)" = 32 ] && [[ "$1" =~ ^[A-Za-z0-9+/]{43}=$ ]]; }
if [ -z "$update_key" ] && [ -z "$no_update" ]; then
    echo "needs --update-key (or --no-update: the agent then never updates itself)" >&2
    exit 2
fi
if [ -n "$update_key" ] && ! key_ok "$update_key"; then
    echo "--update-key must be a 32-byte public key in base64 (classguard-release public)" >&2
    exit 2
fi
if [ -n "$reserve_key" ] && ! key_ok "$reserve_key"; then
    echo "--reserve-key must be a 32-byte public key in base64 (classguard-release public)" >&2
    exit 2
fi
if [ -n "$reserve_key" ] && [ "$reserve_key" = "$update_key" ]; then
    echo "--reserve-key must differ from --update-key" >&2
    exit 2
fi
[ -z "$ca" ] || grep -q "BEGIN CERTIFICATE" "$ca" || { echo "--ca is not a PEM certificate" >&2; exit 2; }
grep -q "BEGIN PUBLIC KEY" "$rules_key" || { echo "--rules-key is not a PEM public key" >&2; exit 2; }
out="${out:-$PWD/ClassGuardAgent-$version.msi}"
wixl="${WIXL:-wixl}"
command -v "$wixl" >/dev/null || { echo "wixl not found (install msitools/wixl or set WIXL)" >&2; exit 1; }

stage="$(mktemp -d)"
trap 'rm -rf "$stage"' EXIT
(cd "$agent" && CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -trimpath \
    -ldflags "-s -w -X main.Version=$version -X uz.classguard/agent/internal/update.PrimaryKey=$update_key -X uz.classguard/agent/internal/update.ReserveKey=$reserve_key" -o "$stage/classguard-agent.exe" ./cmd/classguard-agent)
if [ -n "$public" ]; then
    # D-289: the server is behind a proxy that ends TLS (Render): the agent trusts the system's public authorities
    # (plus --ca, if given), still checks the server name, and signs each request with its device key.
    { echo "# classguard-agent: signed-requests"; [ -z "$ca" ] || cat "$ca"; } > "$stage/server-ca.pem"
else
    cp "$ca" "$stage/server-ca.pem"
fi
cp "$rules_key" "$stage/rules-key.pem"
"$wixl" --arch x64 -D Version="$version" -D Server="$server" -D Stage="$stage" -o "$out" "$here/classguard-agent.wxs"
# wixl ignores HideTarget: set msidbCustomActionTypeHideTarget (8192) on SetupAgent, whose command line carries the
# room code (and on RemoveAgent below), so that it never reaches an installer log (3090 = exe in a file, deferred, as LocalSystem).
msibuild="${MSIBUILD:-$(dirname "$(command -v "$wixl")")/msibuild}"
msiinfo="${MSIINFO:-$(dirname "$(command -v "$wixl")")/msiinfo}"
# RemoveAgent carries the removal code (map 6.15, D-267) the same way.
for action in SetupAgent RemoveAgent; do
    "$msibuild" "$out" -q "UPDATE CustomAction SET Type = 11282 WHERE Action = '$action' AND Type = 3090"
    "$msiinfo" export "$out" CustomAction | grep -q "^$action"$'\t11282\t' \
        || { echo "$action is not hidden from the installer log" >&2; rm -f "$out"; exit 1; }
done
if [ -n "$address" ]; then
    "$msibuild" "$out" -q "INSERT INTO Property (Property, Value) VALUES ('ADDRESS', '$address')"
    "$msiinfo" export "$out" Property | tr -d '\r' | grep -qxF "ADDRESS"$'\t'"$address" \
        || { echo "ADDRESS is not built in" >&2; rm -f "$out"; exit 1; }
fi
echo "built $out (version $version, server $server${address:+ at $address}, update keys: ${update_key:+primary}${reserve_key:+ reserve}${no_update:+none}; not signed)"
