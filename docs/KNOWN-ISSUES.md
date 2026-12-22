# Known issues register (0.3.1)

**Open, blocks production claim**
1. Never run on a device or emulator. All runtime behaviour (camera, GPS, PDF, print, restore) is unverified.
2. Room-level tests (`androidTest`) written but not run.
3. R8 release build not run; a missing keep rule would only show at runtime.
4. Location permission has no explanatory screen before the system prompt.
5. App ID `com.hardhatdiary.app` not yet confirmed; permanent after first Play upload.

**Open, not started (Phase 5 onward)**
6. Photo evidence: original photo not kept, no SHA-256 or timezone/accuracy recorded, bitmap handling not memory-hardened, interrupted capture can leave an unstamped orphan file for up to 24 h before cleanup.
7. PDF engine untested with 100 to 300 photos; text truncation for wide scripts; no text-wrapping in tables.
8. No storage-usage screen, no duplicate-photo detection.
9. Strings are hard-coded; no dark theme; accessibility labels missing.
10. Navigation still hand-rolled; one ViewModel; status/priority are raw strings.
11. "Raise issue" can be tapped repeatedly and creates duplicates.
12. Dictation uses the phone's speech service and may send audio to Google (disclose in privacy policy and Data safety).

**Deferred by owner:** audio recorder with offline transcription (branch `wip/recorder-paused`).
