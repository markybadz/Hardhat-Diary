# Baseline report (Phase 1)

**Inspected:** branch with 0.3 on top of merged 0.2 (PR #1, e03545f). 0.3 adds print-ready PDF, dictation, target API 36 and release signing; it was not yet in `main`, so remediation builds on it. About 1,640 lines of Kotlin in `app/src/main`.

## Architecture
Single `MainActivity` hosting `SiteApp()` (Compose, Material 3). One `AndroidViewModel` (`SiteViewModel`) owns the Room database and exposes the DAO to composables. Hand-rolled navigation with a sealed `Screen`. PDF via `PdfDocument`/`Canvas` (`pdf/ReportBuilder.kt`), CSV via `pdf/DataExport.kt`. No DI, no network code.

## Database (before remediation, version 2)
Eight entities: `projects`, `diary`, `issues`, `photos`, `pm_items` (RFI/RISK/CHANGE in one table), `milestones`, `inspections`, `inspection_items`. **No foreign keys**; `photos` points to its owner by `(ownerType, ownerId)`. Migration 1 to 2 hand-written. Schemas exported to `app/schemas/`.

## Build configuration (before)
AGP 8.11.1, Kotlin 2.0.21, compile/target SDK 36, min SDK 26. Release: unsigned unless `keystore.properties` exists, **R8 off**, `allowBackup="true"`.

## Tests (before)
6 unit tests (KPI math, CSV escaping). No database, migration, backup or UI tests. No emulator or device available in the build environment (no KVM), so nothing in this project has been run on Android.

## Audit findings verified against the code
| # | Finding | Verdict |
|---|---|---|
| 1 | Editor text in `remember`, saved only in `onDispose` | Confirmed (also: activity recreated on rotation) |
| 2 | CSV guard corrupts negative numbers | Confirmed |
| 3 | Backup cannot be restored | Confirmed |
| 4 | Release config not release-ready | Confirmed |
| 6 | Project delete non-atomic, photo rows orphaned | Confirmed |
| 9 | Reports/ZIPs never cleaned; non-ASCII names become `___` | Confirmed |
| 10 | Date picker seeded with UTC now | Confirmed by reading code; not run |
| 7, 8 | Photo pipeline / PDF memory | Plausible from code; **not yet investigated** (Phase 5) |
| 12 to 16 | Architecture, accessibility, string typing, duplicate "raise issue" | Confirmed by reading; not yet addressed |
