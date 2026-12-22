# Hardhat Diary (pilot)

Offline Android site diary for any construction project: projects, daily diary entries, date and GPS-stamped photos, an issue/punch list, and a one-tap PDF site report.

Stack: Kotlin, Jetpack Compose, Room. minSdk 26, targetSdk 35.

## Build
Open in Android Studio, or run `./gradlew assembleDebug` (needs JDK 17+ and the Android SDK).
APK: `app/build/outputs/apk/debug/app-debug.apk`. Enable "install unknown apps" on the phone to sideload.

Working app ID is `com.hardhatdiary.app` (app/build.gradle.kts); change it before any Play release.
