# Repository size audit (2026-12-28)

Milestone 0, read-only. Measured with `du`, `git ls-files`, `git count-objects -vH`, `git status --ignored`, `md5sum`.

## Answer: why the folder is ~900 MB

The working folder measured **930 MB**. Only **12.5 MB** of it is the project itself (1,457 tracked files). The rest is
ignored, generated material on the developer's machine; none of it is in Git or in any clone.

| Category | Size | Tracked? | Necessary? | Recommendation |
|---|---:|---|---|---|
| Source code, docs, contracts (all tracked files) | 12.5 MB | yes | yes | keep |
| Git object database (`.git`) | 49 MB (3.8 MB packed + 43 MB in 6,549 loose objects) | – | yes | `git gc` would pack the loose objects (≈ –35 MB); history unchanged. Needs approval |
| `console/node_modules` without the cache | 275 MB | no (ignored) | yes: tests and build | keep; reproduced by `npm ci` |
| `console/node_modules/.vitest-cache` | **393 MB**, 16,481 entries | no | no | **cause of the growth**: Vitest 5's file-system module cache (`fsModuleCache`, on by default) stores every transformed module per content hash and never evicts; 15,054 entries were written on 2026-12-27 alone. Safe to clear (`npx vitest --clearCache`), it rebuilds on the next run |
| `server/build` | 177 MB | no | no (reproducible) | Gradle output: `libs` 34 MB and four distribution folders (`insecure-test-dist` 45, `retention-dist` 34, `partition-dist` 33, `migration-dist` 7.7 MB) that each copy the same library jars. Rebuilt by `./gradlew build`; kept, because local QA runs may use it |
| `server/.gradle` | 16 MB | no | no (reproducible) | keep (Gradle's project cache) |
| Go artifacts | 0 | – | – | none in the folder (builds go to the Go cache outside the project) |
| Test artifacts (`console/test-results`, `console/dist`, `console/src/node_modules/.vite`) | 1.8 MB | no | no | negligible |
| Documentation (tracked) | 3.0 MB | yes | yes | see "Documentation" below |
| `vaqtinchalik/` (owner's images) | 3.0 MB | no (ignored) | owner's | **never touch**: user data |
| Logs, backups, `*.orig`, `*.bak`, swap files | 0 | – | – | none found |
| Docker files and volumes | 0 in the folder | – | – | Docker data lives outside the project; not inspected or changed |

So "880–930 MB" counts `.git`, ignored dependencies, build outputs and the cache. A fresh clone is ~16 MB (files plus
packed history).

## Tracked content

| Part | Size | Files |
|---|---:|---:|
| docs | 3.0 MB | 120 |
| server/src/main | 2.8 MB | 408 |
| console/src | 2.3 MB | 270 |
| server/src/test | 2.0 MB | 247 |
| agent | 0.7 MB | 183 |
| api/openapi.yaml | 0.5 MB | 1 |
| server/src/migration | 0.3 MB | 89 |
| landing | 0.2 MB | 12 |
| console/e2e, database, backup, scripts, qa | 0.4 MB | 92 |

Binary files tracked: 3 (two landing photos, `gradle-wrapper.jar`), all needed.

**Duplicate files:** none. An md5 check of all 1,457 tracked files found no two with the same content.

**Generated file tracked by mistake:** `console/tsconfig.tsbuildinfo` (19 KB). The TypeScript compiler rewrites it, so
it changes in unrelated commits (e.g. 88174bb, 6695198). Recommendation: untrack it and add it to `console/.gitignore`
(category G, needs approval).

**`.gitignore` gaps:** the root `.gitignore` has only `vaqtinchalik` (no final newline); `console/.gitignore` lacks
`*.tsbuildinfo` and `playwright/.cache`. Harmless today.

**History:** deleted binaries live in history (8 screenshots `console/shots/*.png`, `Gemini_Generated_Image.jpeg`,
`image.png`), but the whole pack is only 3.8 MB. Rewriting history is forbidden and would not pay off.

### Largest 30 tracked directories

| Directory | Size |
|---|---:|
| server | 5.03 MB |
| server/src | 4.92 MB |
| docs | 2.87 MB |
| server/src/main | 2.67 MB |
| server/src/main/java/uz | 2.67 MB |
| server/src/main/java | 2.67 MB |
| console | 2.40 MB |
| console/src | 2.16 MB |
| server/src/test | 1.91 MB |
| server/src/test/java | 1.90 MB |
| server/src/test/java/uz | 1.90 MB |
| docs/implementation | 1.34 MB |
| console/src/pages | 1.28 MB |
| docs/product | 0.68 MB |
| agent | 0.65 MB |
| console/src/i18n | 0.60 MB |
| agent/internal | 0.59 MB |
| console/src/i18n/dict | 0.58 MB |
| api | 0.48 MB |
| docs/architecture | 0.45 MB |
| docs/requirements | 0.39 MB |
| server/src/migration | 0.30 MB |
| server/src/migration/resources/db | 0.28 MB |
| server/src/migration/resources | 0.28 MB |
| landing | 0.18 MB |
| console/src/api | 0.12 MB |
| console/src/components | 0.11 MB |
| console/e2e | 0.09 MB |
| agent/internal/sysinfo | 0.09 MB |
| database | 0.08 MB |

### Largest 50 tracked files

| File | Size |
|---|---:|
| api/openapi.yaml | 492.6 KB |
| docs/implementation/PHASE_04_DECISION_ENTRY_CHANGELOG.md | 443.5 KB |
| docs/architecture/PRODUCT_OWNER_DECISION_REGISTER.md | 197.1 KB |
| docs/implementation/PHASE_04_M1_PART_3_DECISION_PACKAGE.md | 160.7 KB |
| docs/requirements/SRS.md | 135.7 KB |
| docs/implementation/AUTONOMOUS_PROGRESS.md | 132.3 KB |
| console/package-lock.json | 102.1 KB |
| console/src/i18n/dict/administration.ts | 75.9 KB |
| docs/requirements/ACCEPTANCE_TESTS.md | 74.7 KB |
| docs/requirements/PHASE_02_CORRECTION_REVIEW.md | 69.2 KB |
| console/src/i18n/dict/structure.ts | 64.3 KB |
| docs/product/PRODUCT_OWNER_DECISION_PACKET.md | 59.3 KB |
| docs/product/FEATURE_MAP.md | 57.3 KB |
| console/src/i18n/dict/devices.ts | 54.7 KB |
| server/src/test/java/uz/classguard/database/At107RightsListTest.java | 52.7 KB |
| server/src/main/java/uz/classguard/device/internal/DeviceTasks.java | 51.4 KB |
| server/src/test/java/uz/classguard/database/TenantIsolationTest.java | 50.7 KB |
| console/src/i18n/dict/protection.ts | 50.1 KB |
| docs/product/COMPETITOR_ANALYSIS.md | 49.6 KB |
| server/gradle/wrapper/gradle-wrapper.jar | 48.0 KB |
| docs/requirements/PHASE_02_INDEPENDENT_AUDIT_REPORT.md | 47.5 KB |
| server/src/main/java/uz/classguard/device/internal/AgentReleases.java | 46.5 KB |
| server/src/main/java/uz/classguard/organization/internal/SubscriptionService.java | 46.2 KB |
| landing/content.js | 45.4 KB |
| docs/product/PHASE_01_AUDIT_REPORT.md | 45.0 KB |
| console/src/i18n/dict/admin.ts | 44.2 KB |
| server/src/test/java/uz/classguard/platform/internal/web/RouteRulesTest.java | 42.6 KB |
| server/src/main/java/uz/classguard/identity/internal/users/UserAdministration.java | 42.5 KB |
| server/src/main/java/uz/classguard/device/internal/DeviceMetrics.java | 42.0 KB |
| console/src/pages/UsersPage.tsx | 40.0 KB |
| server/src/main/java/uz/classguard/device/internal/DeviceInventory.java | 38.4 KB |
| docs/architecture/ARCHITECTURE_DECISION_RECORDS.md | 37.3 KB |
| docs/product/PRODUCT_CAPABILITY_MAP.md | 36.9 KB |
| docs/implementation/M4_1_IMPLEMENTATION_PLAN.md | 36.3 KB |
| docs/implementation/PHASE_04_D60_CHANGE_SPECIFICATION.md | 35.9 KB |
| server/src/main/java/uz/classguard/policy/internal/SiteRules.java | 35.2 KB |
| server/src/main/java/uz/classguard/audit/internal/Reports.java | 35.1 KB |
| server/src/test/java/uz/classguard/database/At019CustomerRecordsTest.java | 35.0 KB |
| docs/product/PHASE_04_SECTION_5_PRODUCT_OWNER_REVIEW.md | 34.9 KB |
| docs/implementation/PHASE_04_FINAL_READINESS_AUDIT.md | 34.8 KB |
| server/src/main/java/uz/classguard/platform/api/ServerText.java | 34.6 KB |
| server/src/main/java/uz/classguard/device/internal/RoomSensors.java | 33.9 KB |
| server/src/main/java/uz/classguard/device/internal/DeviceAlerts.java | 32.9 KB |
| server/src/test/java/uz/classguard/device/internal/DeviceTasksDatabaseTest.java | 32.7 KB |
| server/src/main/java/uz/classguard/device/internal/InsightRules.java | 32.5 KB |
| server/src/main/java/uz/classguard/organization/internal/OnlinePayments.java | 32.4 KB |
| docs/implementation/M4_1_DECISION_REQUESTS.md | 32.2 KB |
| agent/cmd/classguard-agent/main.go | 31.4 KB |
| server/src/main/java/uz/classguard/policy/internal/Dashboard.java | 31.2 KB |
| server/gradle.lockfile | 30.7 KB |

## Documentation

The largest documents are decision and progress logs: `PHASE_04_DECISION_ENTRY_CHANGELOG.md` (443 KB),
`PRODUCT_OWNER_DECISION_REGISTER.md` (197 KB), `PHASE_04_M1_PART_3_DECISION_PACKAGE.md` (160 KB),
`AUTONOMOUS_PROGRESS.md` (132 KB), plus phase-1/2 audit reports. They are a record, not duplicates. Old phase reports
(`PHASE_01_*`, `PHASE_02_*`) could move to an `docs/archive/` folder, but that is the owner's call (category D) and it
saves nothing in size.

## Cleanup candidates

| Class | Item | Size | Action |
|---|---|---:|---|
| A generated | `console/node_modules/.vitest-cache` | 393 MB | clear with `npx vitest --clearCache` (done in Milestone 1, see REFACTORING_PROGRESS.md) |
| B reproducible | `server/build` | 177 MB | keep; delete only when space is needed (`./gradlew clean`) |
| B reproducible | `console/dist`, `console/test-results` | 1.8 MB | keep |
| G git | loose objects | ≈ 35 MB | `git gc` after approval |
| G tracked | `console/tsconfig.tsbuildinfo` | 19 KB | untrack after approval |
| F user data | `vaqtinchalik/` | 3 MB | never |

**Never remove:** anything tracked (source, migrations, `api/openapi.yaml`, deployment scripts, `gradle-wrapper.jar`,
landing assets, docs), `vaqtinchalik/`, `server/.gradle` while a Gradle daemon runs, Docker volumes and images,
`~/.gradle` and `~/.npm` caches.

**Recoverable:** ≈ 393 MB at once (the cache), ≈ 35 MB more with `git gc`, 177 MB more on demand (`server/build`). The
cache will grow again: see the refactoring plan for keeping it bounded.
