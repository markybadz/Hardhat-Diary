# Hardhat Diary (pilot)

Offline Android site diary for any construction project: daily diary with date and GPS-stamped photos, checklist inspections (safety, quality, IAQ, waste, handover), issues/punch list with due dates, RFIs, risk register (probability x impact), change log, milestone progress, a live overview, weekly and full PDF reports, and CSV+photos ZIP backup. Works fully offline.

Stack: Kotlin, Jetpack Compose, Room. minSdk 26, targetSdk 35.

## Build
Open in Android Studio, or run `./gradlew assembleDebug` (needs JDK 17+ and the Android SDK).
APK: `app/build/outputs/apk/debug/app-debug.apk`. Enable "install unknown apps" on the phone to sideload.

Working app ID is `com.hardhatdiary.app` (app/build.gradle.kts); change it before any Play release.

## Notes
- Database is Room v2. `MIGRATION_1_2` keeps data from the 0.1 pilot. Schemas are exported to `app/schemas/`.
- Run unit tests: `./gradlew testDebugUnitTest`.
- Debug-signed builds only install over each other if built with the same debug key; otherwise uninstall first (this deletes local data, so export the ZIP backup first).
- Checklist packs in `Packs.kt` are original generic items, not text from LEED or any other standard.
- Not built yet: cloud sync, accounts, billing, scheduling/cost/earned value.
