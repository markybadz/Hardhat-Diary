# Known issues register (0.6.0)

**Open, blocks production claim**
1. Camera, GPS stamp, weather, dictation, gallery picking, printing and the backup file picker are not covered by automated tests; check them on a real phone.
2. Automated tests run on emulators only (Android 12 to 16), not on physical devices.
3. The optimised (R8) build is only checked to launch; its screens are not tapped through.
4. (Fixed in 0.5.1) The app now explains why it wants location before Android asks.
5. App ID `com.hardhatdiary.app` not yet confirmed; permanent after first Play upload.

**Open, not started (Phase 5 onward)**
6. Photo evidence is recorded for reference only (hash, zone, GPS accuracy); it is not tamper-proof and mock GPS is not detected. Originals are stored on the phone but are not included in backups (size). Capture flow untested.
7. PDF output not reviewed on a device; file size with 100 to 300 photos unmeasured; CJK/Thai glyph widths in tables unverified.
8. Duplicate photos are counted but not prevented.
9. Strings are hard-coded (no translations); accessibility only partly addressed.
10. Navigation still hand-rolled; one ViewModel; status/priority are raw strings.
11. Equipment is free text; there is no equipment register.
12. Dictation uses the phone's speech service and may send audio to Google (disclose in privacy policy and Data safety).

**Recorder (0.6.0):** records only while the Audio tab is open (no background recording). The transcriber is the small "tiny" Whisper model: expect mistakes, especially with site noise, names and mixed languages such as Taglish. Only English is covered by an automated test.
