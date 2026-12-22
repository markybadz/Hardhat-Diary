# Known issues register (0.4.0)

**Open, blocks production claim**
1. Never run on a device or emulator. All runtime behaviour (camera, GPS, PDF, print, restore) is unverified.
2. Room-level tests (`androidTest`) written but not run.
3. R8 release build not run; a missing keep rule would only show at runtime.
4. Location permission has no explanatory screen before the system prompt.
5. App ID `com.hardhatdiary.app` not yet confirmed; permanent after first Play upload.

**Open, not started (Phase 5 onward)**
6. Photo evidence is recorded for reference only (hash, zone, GPS accuracy); it is not tamper-proof and mock GPS is not detected. Originals are stored on the phone but are not included in backups (size). Capture flow untested.
7. PDF output never viewed; file size with 100 to 300 photos unmeasured; CJK/Thai glyph widths in tables unverified.
8. Duplicate photos are counted but not prevented.
9. Strings are hard-coded (no translations); accessibility only partly addressed.
10. Navigation still hand-rolled; one ViewModel; status/priority are raw strings.
11. Equipment is free text; there is no equipment register.
12. Dictation uses the phone's speech service and may send audio to Google (disclose in privacy policy and Data safety).

**Deferred by owner:** audio recorder with offline transcription (branch `wip/recorder-paused`).
