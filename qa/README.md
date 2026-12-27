# QA tools (map 21)

All of them run against the QA stack: the whole product on this computer with test data, on its own ports
(`scripts/qa/stack.sh up`, values with `scripts/qa/stack.sh env`). Never point them at a real server.

| Tool | Map | What it proves |
|---|---|---|
| `go run ./load` | 21.11 | A fleet of simulated agents (own P-256 key each, real enrollment tokens) sends heartbeats while a console user reads; p95, p99 and error share per operation against thresholds |
| `go run ./pentest` | 21.12 | 60 black-box attacks: every route of `api/openapi.yaml` without a session, session and cookies, CSRF and CORS, injection, tenant isolation, roles, the sign-in limit, the agent endpoint, static files, TLS |
| `go run ./roomsim` | 22 | Simulates the devices of one room (people, entries and exits, temperature, humidity, CO2, light) through the room-device API with a key from the Room devices page (D-277) |
| `scripts/qa/dr-drill.sh` | 21.13 | Backup streaming, product writes, a hard crash with the data folder lost, restore with the offline key, server on the restored database; RPO (D-22: 5 min) and RTO |

```sh
scripts/qa/stack.sh up
eval "$(scripts/qa/stack.sh env)"
cd qa
go run ./load -url https://localhost:8473 -ca "$CLASSGUARD_QA_CA" -password-file "$CLASSGUARD_QA_PASSWORD_FILE" \
    -devices 2000 -interval 30s -duration 3m
go run ./pentest -url https://localhost:8473 -ca "$CLASSGUARD_QA_CA" -accounts "$CLASSGUARD_QA_ACCOUNTS" \
    -openapi ../api/openapi.yaml
cd .. && scripts/qa/dr-drill.sh 40
scripts/qa/stack.sh down
```

The URL must be `https://localhost:8473` (the console accepts only its own Origin). Each tool exits 1 when a
threshold or a check fails and can write a JSON report (`-out`).

`scripts/qa/ci.sh` runs everything that needs the running product in one go (the `qa` job of
`.github/workflows/ci.yml`): the Playwright E2E of `console/e2e` (one spec file per server process, the Go agent built
from `agent/`), the load test, the penetration test and the disaster recovery drill. `stack.sh env` also prints the
`CLASSGUARD_E2E_*` values and `stack.sh restart` starts a new server process on the same database.
