#!/usr/bin/env bash
# Part 10 (D-145, D-146): runs docs/LOCAL_DEVELOPMENT.md on a new, clean Ubuntu 24.04 virtual machine and writes the
# outputs to a log. The machine starts from the official cloud image (checked against Ubuntu's SHA256SUMS), with a
# new disk overlay, a new SSH key and a new user; nothing else is prepared. The repository (tracked and not ignored
# files of this working tree) is copied in; secrets, database and system users are made inside by the text itself.
# Needs QEMU with KVM access (no sudo on this computer). The machine is removed at the end.
#   scripts/vm/run-acceptance.sh [log file]
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CACHE="${XDG_CACHE_HOME:-$HOME/.cache}/classguard-vm"
IMAGE="$CACHE/noble.img"
IMAGE_NAME="ubuntu-24.04-server-cloudimg-amd64.img"
LOG="${1:-${TMPDIR:-/tmp}/classguard-vm-acceptance.log}"
SSH_PORT=2222
HTTP_PORT=8765
MEMORY="${CLASSGUARD_VM_MEMORY:-3584}"

mkdir -p "$CACHE"
if [ ! -f "$IMAGE" ]; then
    curl -fsSL -o "$CACHE/SHA256SUMS" https://cloud-images.ubuntu.com/releases/noble/release/SHA256SUMS
    curl -fsSL -o "$IMAGE" "https://cloud-images.ubuntu.com/releases/noble/release/$IMAGE_NAME"
fi
want="$(grep " \*$IMAGE_NAME\$" "$CACHE/SHA256SUMS" | cut -d' ' -f1)"
[ -n "$want" ] && [ "$(sha256sum "$IMAGE" | cut -d' ' -f1)" = "$want" ] \
    || { echo "cloud image does not match Ubuntu's SHA256SUMS; refused" >&2; exit 1; }

WORK="$(mktemp -d)"
QEMU_PID=""; HTTP_PID=""
cleanup() {
    [ -n "$QEMU_PID" ] && kill "$QEMU_PID" 2>/dev/null || true
    [ -n "$HTTP_PID" ] && kill "$HTTP_PID" 2>/dev/null || true
    rm -rf "$WORK"
}
trap cleanup EXIT
ssh-keygen -q -t ed25519 -N '' -f "$WORK/key"
mkdir "$WORK/seed"
printf 'instance-id: classguard-acceptance-%s\nlocal-hostname: classguard-vm\n' "$(date +%s)" > "$WORK/seed/meta-data"
cat > "$WORK/seed/user-data" <<USERDATA
#cloud-config
users:
  - name: dev
    groups: [sudo]
    sudo: "ALL=(ALL) NOPASSWD:ALL"
    shell: /bin/bash
    lock_passwd: true
    ssh_authorized_keys: ["$(cat "$WORK/key.pub")"]
ssh_pwauth: false
swap: {filename: /swapfile, size: 2G}
USERDATA
(cd "$WORK/seed" && exec python3 -m http.server "$HTTP_PORT" --bind 127.0.0.1 >/dev/null 2>&1) &
HTTP_PID=$!
qemu-img create -q -f qcow2 -F qcow2 -b "$IMAGE" "$WORK/disk.qcow2" 30G
qemu-system-x86_64 -enable-kvm -cpu host -smp 4 -m "$MEMORY" -display none -serial "file:$WORK/console.log" \
    -drive "file=$WORK/disk.qcow2,if=virtio" \
    -nic "user,model=virtio-net-pci,hostfwd=tcp:127.0.0.1:$SSH_PORT-:22" \
    -smbios "type=1,serial=ds=nocloud;s=http://10.0.2.2:$HTTP_PORT/" &
QEMU_PID=$!

SSH=(ssh -q -i "$WORK/key" -p "$SSH_PORT" -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null
     -o ConnectTimeout=5 -o ServerAliveInterval=30 dev@127.0.0.1)
for _ in $(seq 1 90); do
    "${SSH[@]}" true 2>/dev/null && break
    sleep 5
done
"${SSH[@]}" 'cloud-init status --wait >/dev/null; lsb_release -ds' || { echo "VM did not come up" >&2; exit 1; }

# The repository as "git clone" gives it (a bundle of the whole history, cloned inside), then the not yet committed
# changes of this working tree on top of it (tracked changes and new, not ignored files; never build output or the
# secrets directory, which is outside the repository).
git -C "$ROOT" bundle create "$WORK/repo.bundle" HEAD 2>/dev/null
"${SSH[@]}" 'cat > /tmp/repo.bundle' < "$WORK/repo.bundle"
"${SSH[@]}" 'git clone -q /tmp/repo.bundle ~/classguard && rm /tmp/repo.bundle && git -C ~/classguard log --oneline -1'
(cd "$ROOT" && { git diff --name-only -z HEAD --diff-filter=ACMRT; git ls-files -z --others --exclude-standard; } \
    | tar --null -T - -czf -) | "${SSH[@]}" 'tar -xzf - -C ~/classguard && git -C ~/classguard status --short'
deleted="$(cd "$ROOT" && git diff --name-only HEAD --diff-filter=D)"
[ -z "$deleted" ] || { echo "files deleted in the working tree are not carried over: $deleted" >&2; exit 1; }
{ "${SSH[@]}" 'bash ~/classguard/scripts/vm/acceptance-in-vm.sh packages' \
    && "${SSH[@]}" 'bash ~/classguard/scripts/vm/acceptance-in-vm.sh main'; } 2>&1 | tee "$LOG"
status=${PIPESTATUS[0]}
echo "VM acceptance exit code: $status (log: $LOG)"
exit "$status"
