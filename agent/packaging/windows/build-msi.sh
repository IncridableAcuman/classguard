#!/usr/bin/env bash
# Builds the ClassGuard Agent MSI (C-7b, D-177) for one ClassGuard server.
#
#   agent/packaging/windows/build-msi.sh --server agent.school.uz --ca server-ca.pem --rules-key rules-key.pem \
#       [--version 0.2.0] [--out ClassGuardAgent-0.2.0.msi]
#
# --server     the agent TLS name of the server (optionally :port), built in as SERVER; msiexec may override it
# --ca         the certificate authority that signed the server's agent certificate (PEM)
# --rules-key  the public key that signs the rules (PEM, openssl pkey -pubout of the server's signing key)
#
# Needs Go and wixl (package msitools/wixl; WIXL may name the program). The package is NOT signed: until the
# code-signing certificate of D-177 is bought, sign it with a test certificate and use it on test computers only.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
agent="$(cd "$here/../.." && pwd)"
server="" ca="" rules_key="" version="" out=""
while [ $# -gt 0 ]; do
    case "$1" in
        --server) server="$2"; shift 2 ;;
        --ca) ca="$2"; shift 2 ;;
        --rules-key) rules_key="$2"; shift 2 ;;
        --version) version="$2"; shift 2 ;;
        --out) out="$2"; shift 2 ;;
        *) echo "unknown option $1" >&2; exit 2 ;;
    esac
done
if [ -z "$server" ] || [ -z "$ca" ] || [ -z "$rules_key" ]; then
    echo "needs --server, --ca and --rules-key" >&2
    exit 2
fi
if ! [[ "$server" =~ ^[a-z0-9]([a-z0-9.-]*[a-z0-9])?(:[0-9]{1,5})?$ ]]; then
    echo "--server must be a lower-case host name, optionally with :port" >&2
    exit 2
fi
version="${version:-$(sed -n 's/^var Version = "\(.*\)"$/\1/p' "$agent/cmd/classguard-agent/main.go")}"
if ! [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "--version must be MAJOR.MINOR.PATCH (Windows Installer versions)" >&2
    exit 2
fi
grep -q "BEGIN CERTIFICATE" "$ca" || { echo "--ca is not a PEM certificate" >&2; exit 2; }
grep -q "BEGIN PUBLIC KEY" "$rules_key" || { echo "--rules-key is not a PEM public key" >&2; exit 2; }
out="${out:-$PWD/ClassGuardAgent-$version.msi}"
wixl="${WIXL:-wixl}"
command -v "$wixl" >/dev/null || { echo "wixl not found (install msitools/wixl or set WIXL)" >&2; exit 1; }

stage="$(mktemp -d)"
trap 'rm -rf "$stage"' EXIT
(cd "$agent" && CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -trimpath \
    -ldflags "-s -w -X main.Version=$version" -o "$stage/classguard-agent.exe" ./cmd/classguard-agent)
cp "$ca" "$stage/server-ca.pem"
cp "$rules_key" "$stage/rules-key.pem"
"$wixl" --arch x64 -D Version="$version" -D Server="$server" -D Stage="$stage" -o "$out" "$here/classguard-agent.wxs"
# wixl ignores HideTarget: set msidbCustomActionTypeHideTarget (8192) on SetupAgent, whose command line carries the
# room code, so that it never reaches an installer log (3090 = exe in a file, deferred, as LocalSystem).
msibuild="${MSIBUILD:-$(dirname "$(command -v "$wixl")")/msibuild}"
msiinfo="${MSIINFO:-$(dirname "$(command -v "$wixl")")/msiinfo}"
"$msibuild" "$out" -q "UPDATE CustomAction SET Type = 11282 WHERE Action = 'SetupAgent' AND Type = 3090"
"$msiinfo" export "$out" CustomAction | grep -q $'^SetupAgent\t11282\t' \
    || { echo "SetupAgent is not hidden from the installer log" >&2; rm -f "$out"; exit 1; }
echo "built $out (version $version, server $server; not signed)"
