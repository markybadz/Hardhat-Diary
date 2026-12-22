# QA report: version 0.4.0 (Phases 1 to 6)

## Update for 0.5.0: automated runs on GitHub
The workflow `.github/workflows/android.yml` builds the app, runs unit tests and lint, and runs 20 device tests on Android 12, 13, 14, 15 and 16 emulators (database upgrades, database, backup and restore, report and minutes PDF, screen tap-through including rotation). It also launches the optimised build. All passed on 22 December 2026. The table below is the older 0.4.0 record; where it says an item never ran on a device or emulator, this update supersedes it for the areas listed here. Camera, GPS, weather, dictation, printing and file pickers are still NOT TESTED.

---

PASS = implemented and tested. PARTIAL = implemented, only partly verified. NOT TESTED = no verification run.
**Nothing here has run on an Android device or emulator.** The build environment has no virtualisation, and Robolectric's runtime could not be downloaded (its host is blocked). JVM tests use a plain SQLite engine, not Android's.

| Item | Status | Evidence / limit |
|---|---|---|
| Editor persistence: `rememberSaveable` state, debounced autosave (600 ms), serialised writes, Saved/Saving/Unsaved indicator, no activity recreation on rotation | PARTIAL | Compiles; logic reviewed. No UI test run. Explicit save is "Save and close". Edits are held in saved UI state, not a ViewModel draft |
| Foreign keys + cascading deletes (7 child tables) | PARTIAL | Migration SQL and cascade behaviour PASS on JVM SQLite (4 tests). Room-level DAO tests (`androidTest/DbTest.kt`) **PASS, 9 tests, Android 11 emulator** |
| Migration 1 to 2 to 3 keeps data, drops only orphans, rolls back on failure | PARTIAL | `MigrationSqlTest` PASS (runs the real SQL from `Migrations.kt`, compares to Room's exported schema). Room `MigrationTestHelper` tests **PASS, 2 tests, Android 11 emulator** |
| Transactional project/entry/issue/inspection delete, inspection creation, PM numbering | PARTIAL | Code uses `withTransaction`; `androidTest/DbTest.kt` PASS on the emulator |
| Orphan photo rows and files cleanup (files only if unreferenced and older than 24 h) | PARTIAL | Covered by `DbTest`: PASS on the emulator |
| Backup: manifest, SHA-256 per file, format and schema version, safe names, count checks | PASS | 14 JVM tests: tampered photo/data, missing file, missing manifest, extra file, not-a-zip, truncated, wrong format, newer version, path traversal, bad photo reference, count mismatch |
| Restore as new project, SAF pickers, confirmation dialog, rollback on failure | PARTIAL | Code complete; `androidTest/BackupRestoreTest.kt` **PASS, 2 tests, emulator** (round trip, and a corrupt ZIP leaves existing data untouched). Picker UI and confirmation dialog NOT TESTED |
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
| Stress (hundreds of photos, low memory, interrupted operations) | PARTIAL | Hundreds of photos: see above. Low memory and interrupted operations NOT TESTED |

## Phase 5 (photo evidence, PDF, storage, dates)
| Item | Status | Evidence / limit |
|---|---|---|
| Original camera file kept untouched; stamped 2000 px copy for reports; EXIF date/GPS/make/model copied | PARTIAL | Code only; camera flow NOT TESTED |
| Time zone, GPS accuracy, SHA-256 of original stored (schema v4, migration 3 to 4) | PARTIAL | Migration SQL PASS on JVM SQLite (chain 1 to 4 too); values written by the camera flow NOT TESTED |
| Memory-efficient decoding (reduced-size decode, recycle, temp file then rename) | PARTIAL | Sample-size logic PASS (unit); real-device memory NOT TESTED |
| Orphan photo files and rows (both folders), interrupted-capture fallback (original kept if stamping fails) | PARTIAL | `DbTest` cleanup PASS on the emulator; interrupted-capture path NOT TESTED |
| Report: photo caption with zone, GPS accuracy, SHA-256; evidence disclaimer; equipment on site; wrapped table cells; PDF always closed | PARTIAL | Code only. **PDF output never opened in a viewer** |
| 100 to 300 photos: image size drops with photo count (520, 380, 300 px) | PARTIAL | Real `ReportBuilder` run on an Android 11 emulator, synthetic demo photos (`androidTest/ReportStressTest.kt`): 12 photos 2.3 MB, 100 photos 6.6 MB (47 s), 300 photos 12.4 MB (112 s); peak Java heap 6 to 9 MB. Times are software emulation, not a phone. Synthetic photos, so real sizes will differ. Pages of the 12-photo report viewed. The 100 and 300 photo pages were not viewed |
| Date helpers and picker seed (Manila, UTC, Los Angeles, Auckland, midnight edge) | PASS (unit) | `DateAndFilesTest` |
| Report retention setting (3/7/30 days), backups kept at least 30 days, storage usage and duplicate-photo count, "delete generated reports" | PARTIAL | Prune logic PASS (unit); UI NOT TESTED |
| Duplicate photo detection | PARTIAL | Count only (by SHA-256); no merge or warning at capture |

## Phase 6 (usability and structure)
| Item | Status |
|---|---|
| Dark theme (system setting) | PARTIAL: code only |
| Empty states for diary, inspections, issues | PARTIAL: code only |
| Accessibility: photo thumbnails described; everything else not audited | PARTIAL |
| Resilient navigation state restore (corrupt state falls back to Projects) | PARTIAL |
| "Raise issue" no longer creates duplicates | PARTIAL: code only |
| Repository layer: `SiteStore` holds transactional operations; screens still read the DAO | PARTIAL |
| Typed enums, string resources, per-feature ViewModels | NOT DONE (see known issues) |

## Commands
```
./gradlew testDebugUnitTest              # 32 JVM tests (works anywhere)
./gradlew connectedDebugAndroidTest      # Room, migration, backup tests; needs emulator or phone
./gradlew lintRelease bundleRelease      # needs keystore.properties for a signed AAB
```

## Emulator run (Android 11, API 30, software emulation)
- Found and fixed: a corrupt ZIP entry threw a raw `ZipException` from backup validation instead of the clear "corrupted" message (data was never touched).
- Found and fixed: the first diary entry's text could be separated from its photos, and the section heading left alone at the foot of a page.
- Still NOT TESTED: camera, GPS, rotation, print dialog, file pickers, R8 release build, Android 12 to 16, physical device.

## 0.4.2 (Play package) status
- PASS: debug build, 35 JVM unit tests (adds parsing of the weather response), `lintRelease` 0 errors, release AAB signed with the upload key, no debuggable flag, R8 mapping file included.
- NOT TESTED: the weather button on any device (needs GPS and internet), the new launcher icon on a device, light and dark themes on all screens, Android 12 to 16, physical phone.

## 0.4.3 (guidelines, RACI, 5 Whys, fishbone, gallery photos)

| Item | Status | Evidence / limit |
|---|---|---|
| Database upgrade 4 to 5 (and 1 to 5) keeps data | PARTIAL | `MigrationSqlTest` PASS on JVM SQLite against Room's exported schema. The Room device test is written, NOT RUN |
| RACI checks, 5 Whys and fishbone storage, honest imported-photo dates, old backups still validate | PASS (unit) | `ToolsTest`; 45 JVM tests pass in total |
| Backup, restore, CSV and PDF include the new data | NOT TESTED on device | Compiles; the extended `BackupRestoreTest` and `ReportStressTest` were not run |
| New screens, photo picker, fishbone drawing, PDF layout | NOT TESTED | The Android 11 software emulator booted but its system process crashed before any test could run |
| Optimised test APK (R8, debug key) | NOT TESTED | Builds and carries the same signing key as earlier test APKs |
| Target API 36 | PASS (build) | Play Console Help checked 2026-12-22: API 36 required from 2026-08-31. Newer stable API levels exist and are not required |

## 0.5.0 (minutes of meeting, tracker)

| Item | Status | Evidence / limit |
|---|---|---|
| Database upgrade 5 to 6 (and 1 to 6) | PARTIAL | `MigrationSqlTest` PASS on JVM SQLite; no device run |
| Carry-over of actions, attendee parsing, tracker ordering | PASS (unit) | `MinutesTest` |
| Minutes PDF layout: pagination, repeating header, footer, nothing off the page | PARTIAL | `MinutesTest` runs the app's `MinutesLayout` with Arial-compatible measuring; pages previewed on desktop with made-up data. Not rendered on a phone |
| Minutes and tracker screens, photos in minutes, backup/restore of minutes, Share and Print | NOT TESTED | Compiles only |
