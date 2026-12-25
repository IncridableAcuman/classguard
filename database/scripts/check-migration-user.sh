#!/usr/bin/env bash
# Part 4 (P3-11): checks that the system user classguard-migrate can do nothing beyond running the migration
# program. Asks for your sudo password. Prints PASS or FAIL for each check; ends with an error on any FAIL.
set -uo pipefail
U=classguard-migrate
fail=0
check() { if eval "$2" >/dev/null 2>&1; then echo "PASS  $1"; else echo "FAIL  $1"; fail=1; fi; }
check "user exists, system uid"            "[ \$(id -u $U) -lt 1000 ]"
check "no login shell"                     "[ \"\$(getent passwd $U | cut -d: -f7)\" = /usr/sbin/nologin ]"
check "not in docker, sudo, adm groups"    "! id -nG $U | tr ' ' '\n' | grep -qxE 'docker|sudo|adm'"
check "docker is refused"                  "! sudo -u $U -- docker ps"
check "docker socket is refused"           "! sudo -u $U -- test -w /var/run/docker.sock"
check "sudo is refused"                    "! sudo -u $U -- sudo -n true"
check "cannot read the developer home"     "! sudo -u $U -- ls \"$HOME\""
# The folder is 750, so only root can read the metadata of the program inside it (hence sudo stat).
check "program owned by root, 750/640"     "[ \"\$(sudo stat -c '%U:%G %a' /opt/classguard/migrate)\" = 'root:$U 750' ] && [ \"\$(sudo stat -c '%U:%G %a' /opt/classguard/migrate/classguard-migrate.jar)\" = 'root:$U 640' ]"
check "program not writable by the user"   "! sudo -u $U -- test -w /opt/classguard/migrate/classguard-migrate.jar"
check "secret dir 700, secret 600, own"    "[ \"\$(sudo stat -c '%U %a' /etc/classguard/migrate)\" = '$U 700' ] && [ \"\$(sudo stat -c '%U %a %h' /etc/classguard/migrate/migration-db)\" = '$U 600 1' ]"
check "secret not readable by you"         "! cat /etc/classguard/migrate/migration-db"
exit $fail
