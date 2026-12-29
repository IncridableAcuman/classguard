#!/usr/bin/env bash
# Builds the Guardix Agent Debian package (map 6.4, D-254) for one Guardix server: Ubuntu, Debian, Mint and
# other distributions with dpkg and systemd.
#
#   agent/packaging/linux/build-deb.sh --server agent.school.uz --ca server-ca.pem --rules-key rules-key.pem \
#       --update-key <base64> [--reserve-key <base64>] [--address host:port] [--version 0.2.0] \
#       [--arch amd64|arm64] [--out FILE.deb]
#
# The options are those of packaging/windows/build-msi.sh (--public: a server behind Render, D-289). Install on a computer, with the room code of the console:
#
#   sudo CLASSGUARD_ROOM_CODE=XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX apt install ./classguard-agent_0.2.0_amd64.deb
#
# or install it first and enroll afterwards with "sudo classguard-enroll <room code>". CLASSGUARD_ADDRESS gives
# host:port when the server name is not in DNS; --address builds such an address in as the default (a test server
# on a LAN without DNS), and CLASSGUARD_ADDRESS or "classguard-enroll --address" still override it. Removing the package removes the browser policies and the service;
# purging it also removes the device key.
#
# Needs Go and dpkg-deb. The package is not signed; the SHA-256 shown in the console identifies it.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
agent="$(cd "$here/../.." && pwd)"
server="" ca="" public="" rules_key="" version="" out="" update_key="" reserve_key="" no_update="" arch="amd64" address=""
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
        --arch) arch="$2"; shift 2 ;;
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
case "$arch" in amd64|arm64) ;; *) echo "--arch must be amd64 or arm64" >&2; exit 2 ;; esac
if [ -n "$address" ] && ! [[ "$address" =~ ^[A-Za-z0-9.-]+:[0-9]{1,5}$ ]]; then
    echo "--address must be host:port" >&2
    exit 2
fi
version="${version:-$(sed -n 's/^var Version = "\(.*\)"$/\1/p' "$agent/cmd/classguard-agent/main.go")}"
if ! [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "--version must be MAJOR.MINOR.PATCH" >&2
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
out="${out:-$PWD/classguard-agent_${version}_${arch}.deb}"
command -v dpkg-deb >/dev/null || { echo "dpkg-deb not found" >&2; exit 1; }

stage="$(mktemp -d)"
trap 'rm -rf "$stage"' EXIT
root="$stage/root"
install -d -m 755 "$root/DEBIAN" "$root/opt/classguard" "$root/lib/systemd/system" "$root/usr/sbin"
(cd "$agent" && CGO_ENABLED=0 GOOS=linux GOARCH="$arch" go build -trimpath \
    -ldflags "-s -w -X main.Version=$version -X uz.classguard/agent/internal/update.PrimaryKey=$update_key -X uz.classguard/agent/internal/update.ReserveKey=$reserve_key" \
    -o "$root/opt/classguard/classguard-agent" ./cmd/classguard-agent)
chmod 755 "$root/opt/classguard/classguard-agent"
if [ -n "$public" ]; then
    # D-289: the server is behind a proxy that ends TLS (Render): the agent trusts the system's public authorities
    # (plus --ca, if given), still checks the server name, and signs each request with its device key.
    { echo "# classguard-agent: signed-requests"; [ -z "$ca" ] || cat "$ca"; } > "$stage/server-ca.pem"
    install -m 644 "$stage/server-ca.pem" "$root/opt/classguard/server-ca.pem"
else
    install -m 644 "$ca" "$root/opt/classguard/server-ca.pem"
fi
install -m 644 "$rules_key" "$root/opt/classguard/rules-key.pem"
printf '%s\n' "$server" > "$root/opt/classguard/server"
chmod 644 "$root/opt/classguard/server"
if [ -n "$address" ]; then
    printf '%s\n' "$address" > "$root/opt/classguard/address"
    chmod 644 "$root/opt/classguard/address"
fi
install -m 644 "$here/classguard-agent.service" "$root/lib/systemd/system/classguard-agent.service"
install -m 755 "$here/classguard-enroll" "$root/usr/sbin/classguard-enroll"
for s in postinst prerm postrm; do install -m 755 "$here/$s" "$root/DEBIAN/$s"; done
size_kb="$(du -sk "$root/opt" "$root/lib" "$root/usr" | awk '{s += $1} END {print s}')"
cat > "$root/DEBIAN/control" <<CONTROL
Package: classguard-agent
Version: $version
Architecture: $arch
Maintainer: Guardix <support@classguard.invalid>
Section: admin
Priority: optional
Depends: systemd
Recommends: smartmontools
Installed-Size: $size_kb
Description: Guardix Agent for the server $server
 Applies the website rules, the timetable and the device settings of the
 organization's Guardix server on this computer and reports its state.
CONTROL
dpkg-deb --root-owner-group -Zxz --build "$root" "$out" >/dev/null
echo "built $out (version $version, $arch, server $server${address:+ at $address}, update keys: ${update_key:+primary}${reserve_key:+ reserve}${no_update:+none}; not signed)"
