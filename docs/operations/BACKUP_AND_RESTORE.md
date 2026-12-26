# Backup and restore runbook

Map section 16; decisions D-06, D-22, D-31, D-213 to D-217. For the Platform Operator and the person who runs the
server. The program is `classguard-backup` (source `backup/`, installed to `/opt/classguard/backup`).

## 1. What runs

| Part | When | What it does |
|---|---|---|
| `classguard-backup-stream.service` | always | Receives the database log through the replication slot `classguard_backup` and writes it encrypted to the backup folder: every complete segment, and the unfinished one every 30 seconds. At most 5 minutes of data are lost (D-22); normally under a minute. |
| `classguard-backup-daily.timer` | 02:00 | Base backup checked with `pg_verifybackup`, removal of what lies outside the 30-day window (D-215), verification of every checksum and of the log chain. |
| `classguard-backup-config.timer` | 03:30 | Configuration backup (16.8): `/etc/classguard` with the server settings, TLS material, secret files and rules key. It runs as root and only reads those folders. |
| Restore test | at least every 35 days, by hand | Needs the offline private key (§4). |

Every file in the backup folder is encrypted with the public key (age, D-214). Each one has a `.sha256` checksum beside
it. The server holds only the public key. The private key is offline, for example on two USB sticks in two places.
Without it no backup can be read. Losing it means losing every backup.

The Platform Operator sees the state on the **Backup** page of the console (`service.view`, D-216). The page reads
`/var/lib/classguard-backup/status.json`. The server must have
`classguard.backup.state-file=/var/lib/classguard-backup/status.json`.

## 2. Installation

1. Make the key pair on another computer and print the public key. Keep the key file offline:
   `classguard-backup keygen /media/usb/classguard-backup.key`
2. Mount the backup folder: another disk or a NAS share (D-213), for example `/mnt/backup/classguard`.
3. `cd backup && go build -o build/classguard-backup ./cmd/classguard-backup`
4. `sudo database/scripts/install-backup.sh --repository /mnt/backup/classguard --recipient age1…`
5. As yourself: `database/scripts/setup.sh` (password of `classguard_backup`) and `database/scripts/start.sh`
   (database authority).
6. `sudo systemctl start classguard-backup-stream.service`, then `sudo systemctl start classguard-backup-daily.service`
   for the first base backup.
7. Run a restore test (§4). The Backup page must show no warning.

The database keeps at most 20 GB of log for a stopped stream (`max_slot_wal_keep_size`). Beyond that the slot is
invalidated and the page shows `wal_error`. Fix the cause, then recreate the slot as the administrator
(`SELECT pg_drop_replication_slot('classguard_backup');`), start the stream again and take a base backup at once.

## 3. Warnings and what to do

| Warning | Do |
|---|---|
| `wal_stale`, `wal_error` | `systemctl status classguard-backup-stream`, `journalctl -u classguard-backup-stream`. Is the folder mounted? Is the database reachable? |
| `base_missing`, `base_failed` | `journalctl -u classguard-backup-daily`; start the daily service again by hand. |
| `verify_failed` | A file is missing or damaged. A restore would be refused (D-31). Take a new base backup at once: the chain starts again from it. |
| `config_missing` | `journalctl -u classguard-backup-config`. |
| `restore_test_missing`, `restore_test_failed` | Run §4; on failure keep the server log the test names and find the reason. |
| `space_low` | Make room on the folder's disk. The window stays 30 days. |

## 4. Restore test (16.6)

On the server, with the private key brought there for the test only:

```
sudo -u classguard-backup /opt/classguard/backup/classguard-backup restore-test \
    --config /etc/classguard/backup/backup.json --identity /media/usb/classguard-backup.key
```

It restores the newest point into a private temporary folder and starts PostgreSQL there on a socket only this account
can reach. Then it checks that recovery ended and that the data can be read, runs the closing step, and stops and
deletes the copy. The result goes to the Backup page and to `tests/` in the backup folder. Take the key away again
afterwards.

## 5. Restore (16.5) and disaster recovery (16.7)

Use this when the database is lost or damaged, or the server must be rebuilt.

1. **Only one server.** Stop the ClassGuard server and keep the old database from being reached: stop its container,
   take away its address.
2. On the new or repaired server: install PostgreSQL 18 programs and `classguard-backup`, and mount the backup folder.
   On a new server, restore the configuration first (step 7).
3. Prepare the data directory. The restore refuses when a file the chain needs is missing or damaged (D-31). It always
   recovers to the newest point the folder holds (D-217):
   ```
   classguard-backup restore --config backup.json --identity /media/usb/classguard-backup.key --target /srv/restore/data
   ```
   For the local container, restore into an empty directory and use it as the data directory of the database volume.
4. Start PostgreSQL on that directory and wait until `SELECT pg_is_in_recovery()` gives `f`.
5. As the administrator: `psql -v ON_ERROR_STOP=1 -1 -f database/backup/after-restore.sql`. This ends every
   session, open invitation, enrollment token, room enrollment code, password reset, setup link and known browser.
   Users sign in again; open codes are made again.
6. Remove the `restore_command` lines from `postgresql.auto.conf`, take the key away, and start the ClassGuard server.
   It checks the structure version at start.
7. Configuration: decrypt the newest configuration backup with the private key. Put back only what is needed, with
   the same owners and modes:
   `classguard-backup decrypt --identity KEY /mnt/backup/classguard/config/<time>.tar.age | tar -tz` lists it; extract
   with `tar -xz -C /tmp/restore-config` and copy the needed files from there.
8. Check the audit log from the newest restored time to the failure time. A device revocation, suspension or key
   change made in that time is lost and must be done again. The same goes for an ended user. After a restore the
   server writes a new log on a new timeline: take a base backup at once
   (`systemctl start classguard-backup-daily`).

## 6. Limits

- Data written after the last archived log is lost: under a minute normally, at most 5 minutes (D-22). Zero loss is
  not claimed.
- Only one backup folder; S3-compatible storage is a later addition (D-213).
- Extra tablespaces are not supported (ClassGuard uses none).
- Not tested on a production server or a NAS yet. The full cycle was tested on PostgreSQL 18 on a developer computer
  (`backup/internal/ops/e2e_test.go`).
