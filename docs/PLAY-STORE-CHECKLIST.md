# Play Console upload checklist (Hardhat Diary 0.3)

The signed bundle is `release/HardhatDiary-0.3.1.aab` (applicationId `com.hardhatdiary.app`, versionCode 4, targetSdk 36, R8 on). **Test the release build on a real phone before uploading** (install via bundletool or use the debug APK of the same code, then smoke-test camera, report, backup and restore).

**Before the first upload**
1. The applicationId is permanent once uploaded. Confirm it (change `applicationId` in `app/build.gradle.kts` and rebuild if not).
2. Create the app in Play Console, enrol in Play App Signing, upload the AAB as the first release (Internal testing track first).
3. The AAB is signed with an *upload key*. Keep `hardhat-diary-upload.jks` and its passwords private and backed up. They are not in this repo.
4. Builds signed with another key (the earlier debug APKs) cannot be updated by a Play install. Uninstalling the APK deletes its data, so export the ZIP backup first. Use "Save backup to a file" first, then restore it from the Projects screen after the Play install.

**Store listing and declarations to prepare**
- Privacy policy URL (see `PRIVACY-DRAFT.md`, host it on a public page).
- Data safety form: photos, precise location (stamped on photos), microphone audio (dictation is processed by the phone's speech service). Data stays on the device; the app has no server or analytics.
- Permissions: camera is used through the system camera app, `ACCESS_FINE/COARSE_LOCATION` for photo stamps, `RECORD_AUDIO` for dictation.
- Content rating questionnaire, target audience (adults), app category (Business or Productivity).
- Screenshots (phone), feature graphic 1024x500, 512x512 icon, short and full description.
- New personal developer accounts must run a closed test with testers before production access: check the current Play rules for your account type.
