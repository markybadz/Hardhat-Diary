# Upload Hardhat Diary to Google Play: step by step

Do the steps in this order. Everything marked **YOU** needs your Google account or a decision from you.

## What is ready in this repo
| Item | Where |
|---|---|
| Signed app bundle (AAB), version 0.5.0 (code 9) | `release/HardhatDiary-0.5.0.aab` |
| Store text, data safety and content rating answers | `docs/PLAY-LISTING.md` |
| Icon (512 px) and feature graphic | `docs/play-assets/` |
| Privacy policy page | `docs/privacy.html` |
| **Upload key** (needed to sign every update) | **not in GitHub.** It is in the project files: `private/hardhat-diary-upload.jks` and `private/KEEP-PRIVATE-upload-key-info.txt`. **Copy both to a safe place now (for example a password manager or a USB drive) and delete other copies.** If you lose the key, ask Play to reset the upload key (slow) |

## Step 0. Turn on the privacy policy page (GitHub, 1 minute)
1. Open the repo on GitHub, **Settings > Pages**.
2. Under **Build and deployment**, Source = **Deploy from a branch**. Branch = **main**, folder = **/docs**. Press **Save**.
3. Wait one to two minutes, then open `https://markybadz.github.io/Hardhat-Diary/privacy.html` and check it loads.
4. The contact email in `docs/privacy.html` is already set to `mark.badiola.photos@gmail.com`.

## Step 1. Developer account (YOU, one time)
- Sign up at play.google.com/console (one-time fee of USD 25) and verify your identity.
- **New personal accounts must run a closed test with at least 12 testers for 14 days in a row before applying for production** (Google's current rule). Organization accounts are not affected by this rule. So plan on internal testing first, then closed testing.

## Step 2. Create the app
Play Console > **Create app**: name `Hardhat Diary: Site Log`, language English, **App**, **Free**, accept the declarations.
**Package name:** the app ID is `com.hardhatdiary.app`. **It can never be changed once you upload.** Confirm you are happy with it before Step 5.

## Step 3. Set up the app (Dashboard > "Set up your app")
Answer each form using the tables in `docs/PLAY-LISTING.md`: privacy policy, app access, ads, content rating, target audience (18+), data safety, government, financial, health.

## Step 4. Store listing (Grow users > Store presence > Main store listing)
Paste the name and descriptions, upload `icon-512.png` and `feature-graphic-1024x500.png`, add at least 2 phone screenshots from your phone, set category Business and your contact email.

## Step 5. First upload: Internal testing
1. **Testing > Internal testing > Create new release**.
2. When asked, **turn on Play App Signing** (recommended). Google keeps the final app signing key. The key in `private/` is only your upload key.
3. Upload `release/HardhatDiary-0.5.0.aab` (download it from GitHub). Release name `0.5.0`, release notes: `First test release.`
4. **Testers** tab: create an email list and add yourself and others (up to 100). Save, then **Review release > Start rollout**.
5. Copy the **opt-in link**, open it on your phone while signed in with a tester account, and install from Play.

## Step 6. Closed test, then production
1. **Testing > Closed testing > Create track**, add 12 or more testers (they must stay opted in for 14 days in a row), upload the same or a newer AAB.
2. After 14 days: Dashboard > **Apply for production**. Google reviews it, usually within about 7 days.
3. Production > **Create release**, choose the tested build, roll out.

## Every later update
- Raise `versionCode` (now 9) and `versionName` in `app/build.gradle.kts`. Play rejects a repeated versionCode.
- Build a signed AAB with `./gradlew bundleRelease` (needs `keystore.properties` next to the project, never committed).
- Google requires new apps and updates to target Android 16 (API 36) from 31 Aug 2026. The app already does.

## Before you call it production-ready (Deng's own plan)
Automated tests run on Android 12 to 16 emulators (database upgrades, backup and restore, PDF creation, main screens), and the optimised build is checked to launch. Still to check on a real phone: camera and GPS stamp, weather button, dictation, gallery pictures, print, backup and restore through the file picker, both themes. That is why the first upload is **internal testing**, not production.
