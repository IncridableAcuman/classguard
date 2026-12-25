#!/usr/bin/env bash
# Part 10 (D-144): checks that the users classguard-partition and classguard-retention can do nothing beyond running
# their programs, and that their timers are installed and active. Asks for your sudo password. Prints PASS or FAIL
# for each check; ends with an error on any FAIL. Read-only: it starts no service (see docs/LOCAL_DEVELOPMENT.md for
# a manual run).
set -uo pipefail
fail=0
check() { if eval "$2" >/dev/null 2>&1; then echo "PASS  $1"; else echo "FAIL  $1"; fail=1; fi; }
for name in partition retention; do
    U="classguard-$name"; P="/opt/classguard/$name"; S="/etc/classguard/$name"; UNIT="classguard-$name"
    echo "== $U"
    check "user exists, system uid"            "[ \$(id -u $U) -lt 1000 ]"
    check "no login shell"                     "[ \"\$(getent passwd $U | cut -d: -f7)\" = /usr/sbin/nologin ]"
    check "no home directory"                  "[ \"\$(getent passwd $U | cut -d: -f6)\" = /nonexistent ] && [ ! -e /nonexistent ]"
    check "not in docker, sudo, adm groups"    "! id -nG $U | tr ' ' '\n' | grep -qxE 'docker|sudo|adm'"
    check "docker is refused"                  "! sudo -u $U -- docker ps"
    check "docker socket is refused"           "! sudo -u $U -- test -w /var/run/docker.sock"
    check "sudo is refused"                    "! sudo -u $U -- sudo -n true"
    check "cannot read the developer home"     "! sudo -u $U -- ls \"$HOME\""
    # The folder is 750, so only root can read the metadata of the program inside it (hence sudo stat).
    check "program owned by root, 750/640"     "[ \"\$(sudo stat -c '%U:%G %a' $P)\" = 'root:$U 750' ] && [ \"\$(sudo stat -c '%U:%G %a' $P/$UNIT.jar)\" = 'root:$U 640' ]"
    check "program not writable by the user"   "! sudo -u $U -- test -w $P/$UNIT.jar"
    check "secret dir 700, secret 600, own"    "[ \"\$(sudo stat -c '%U %a' $S)\" = '$U 700' ] && [ \"\$(sudo stat -c '%U %a %h' $S/$name-db)\" = '$U 600 1' ]"
    check "secret not readable by you"         "! cat $S/$name-db"
    check "database authority present"         "sudo test -s $S/database-ca.crt"
    check "units owned by root, 644"           "[ \"\$(stat -c '%U %a' /etc/systemd/system/$UNIT.service)\" = 'root 644' ] && [ \"\$(stat -c '%U %a' /etc/systemd/system/$UNIT.timer)\" = 'root 644' ]"
    check "service runs as $U, no privileges"  "[ \"\$(systemctl show -P User $UNIT.service)\" = $U ] && [ \"\$(systemctl show -P NoNewPrivileges $UNIT.service)\" = yes ] && [ -z \"\$(systemctl show -P CapabilityBoundingSet $UNIT.service)\" ]"
    check "timer enabled and active"           "[ \"\$(systemctl is-enabled $UNIT.timer)\" = enabled ] && [ \"\$(systemctl is-active $UNIT.timer)\" = active ]"
    check "last run did not fail"              "[ \"\$(systemctl show -P Result $UNIT.service)\" = success ]"
done
exit $fail
