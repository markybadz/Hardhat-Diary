# Hardhat Diary (pilot)

Offline Android site diary for any construction project: daily diary with date and GPS-stamped photos, checklist inspections (safety, quality, IAQ, waste, handover), issues/punch list with due dates, RFIs, risk register (probability x impact), change log, milestone progress, a live overview, weekly and full PDF reports, and CSV+photos ZIP backup. New in 0.5.0: minutes of meeting with PDF export and a tracker of all open items. Also project management guidelines, a RACI matrix, 5 Whys, fishbone and gallery photos. Works fully offline.

Stack: Kotlin, Jetpack Compose, Room. minSdk 26, targetSdk 36.

## Download the test APK (Android)
**[Download HardhatDiary-0.5.0-test.apk](https://github.com/markybadz/Hardhat-Diary/raw/main/release/HardhatDiary-0.5.0-test.apk)**
Open the link on your phone, tap the downloaded file and allow "install unknown apps" when asked. It is an optimised test build (not the Play Store build) signed with the same key as the earlier test APKs, so it installs over them and keeps your entries. Not yet tested on a real phone: camera, GPS, print dialog and file pickers. Please report anything that breaks.

## Publishing to Google Play
See `docs/PLAY-UPLOAD-GUIDE.md` (steps), `docs/PLAY-LISTING.md` (store text and form answers), `docs/play-assets/` (icon, feature graphic) and `docs/privacy.html` (privacy policy, served by GitHub Pages from `/docs`). The signed bundle is `release/HardhatDiary-0.5.0.aab`. The upload key is never committed.

Weather uses MET Norway's free forecast service (CC BY 4.0, no API key) and is only called when the user taps the weather button.

## Build
Open in Android Studio, or run `./gradlew assembleDebug` (needs JDK 17+ and the Android SDK).
APK: `app/build/outputs/apk/debug/app-debug.apk`. Enable "install unknown apps" on the phone to sideload.

Working app ID is `com.hardhatdiary.app` (app/build.gradle.kts); change it before any Play release.

## Notes
- Database is Room v4. Migrations 1 to 4 keep data from the 0.1 pilot. Schemas are exported to `app/schemas/`.
- Run unit tests: `./gradlew testDebugUnitTest`.
- Debug-signed builds only install over each other if built with the same debug key; otherwise uninstall first (this deletes local data, so export the ZIP backup first).
- Checklist packs in `Packs.kt` are original generic items, not text from LEED or any other standard.
- Not built yet: cloud sync, accounts, billing, scheduling/cost/earned value.
