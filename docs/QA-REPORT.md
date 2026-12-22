# QA report: version 0.3.1 (Phases 1 to 4)

PASS = implemented and tested. PARTIAL = implemented, only partly verified. NOT TESTED = no verification run.
**Nothing here has run on an Android device or emulator.** The build environment has no virtualisation, and Robolectric's runtime could not be downloaded (its host is blocked). JVM tests use a plain SQLite engine, not Android's.

| Item | Status | Evidence / limit |
|---|---|---|
| Editor persistence: `rememberSaveable` state, debounced autosave (600 ms), serialised writes, Saved/Saving/Unsaved indicator, no activity recreation on rotation | PARTIAL | Compiles; logic reviewed. No UI test run. Explicit save is "Save and close". Edits are held in saved UI state, not a ViewModel draft |
| Foreign keys + cascading deletes (7 child tables) | PARTIAL | Migration SQL and cascade behaviour PASS on JVM SQLite (4 tests). Room-level DAO tests written, **NOT TESTED** (`androidTest/DbTest.kt`) |
| Migration 1 to 2 to 3 keeps data, drops only orphans, rolls back on failure | PARTIAL | `MigrationSqlTest` PASS (runs the real SQL from `Migrations.kt`, compares to Room's exported schema). Room `MigrationTestHelper` test written, **NOT TESTED** |
| Transactional project/entry/issue/inspection delete, inspection creation, PM numbering | PARTIAL | Code uses `withTransaction`; tests in `androidTest/DbTest.kt` NOT TESTED |
| Orphan photo rows and files cleanup (files only if unreferenced and older than 24 h) | PARTIAL | Written and covered by `DbTest` (NOT TESTED) |
| Backup: manifest, SHA-256 per file, format and schema version, safe names, count checks | PASS | 14 JVM tests: tampered photo/data, missing file, missing manifest, extra file, not-a-zip, truncated, wrong format, newer version, path traversal, bad photo reference, count mismatch |
| Restore as new project, SAF pickers, confirmation dialog, rollback on failure | PARTIAL | Code complete; `androidTest/BackupRestoreTest.kt` written, **NOT TESTED** |
| CSV: numbers stay numeric, text guarded, Unicode file names | PASS (unit) | `KpiCalcTest` |
| Reports/ZIP retention (3 days, never photos or DB) | PARTIAL | Code only |
| Date picker seeded with local today | PARTIAL | Code only; not tested in UTC+8 |
| Release signing | PASS | AAB verified signed with the upload key; key not in Git |
| R8 minify + resource shrinking + rules | PARTIAL | Release builds; lint 0 errors. **Release build never run on a device**; test it before upload |
| Backup/data-extraction rules (no cloud backup of photos) | PARTIAL | Files added and referenced; not tested on Android 12+ |
| Target API 36 (Play requirement for Aug 31, 2026) | PASS (build) | Compiles and packages at 36. Android 16 behaviour NOT TESTED |
| 16 KB page size | PASS | No native libraries in this build |
| Lint | PASS | 0 errors, 17 warnings (dependency versions, icon) |
| Android 12 to 16 devices | NOT TESTED | |
| Stress (hundreds of photos, low memory, interrupted operations) | NOT TESTED | |

## Commands
```
./gradlew testDebugUnitTest              # 24 JVM tests (works anywhere)
./gradlew connectedDebugAndroidTest      # Room, migration, backup tests; needs emulator or phone
./gradlew lintRelease bundleRelease      # needs keystore.properties for a signed AAB
```
