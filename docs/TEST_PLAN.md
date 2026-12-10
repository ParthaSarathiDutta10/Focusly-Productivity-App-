# Validation plan and evidence

## Version 1.1.1 CSV backup validation · 20 November 2026

All 107 unit tests and all 8 `FullBackupIntegrationTest` cases passed. The CSV restore test matched the records in all 32 tables and the saved preferences after restoring into a separate empty database and settings store. It covered Bangla, quoted multiline text, linked records, and sound and focus settings. Changed and truncated CSVs were rejected. The ZIP backup cases also passed.

On the Android 16 emulator, the signed release exported a sample task to Downloads through the system file picker. After uninstalling and reinstalling the APK, the task list was empty and the CSV was still in Downloads. Importing it with **Replace Existing** returned the task to the list. The release certificate matches the 1.1.0 APK certificate. [Release APK](../release/Focusly.apk) · [Checksums](../deliverables/SHA256SUMS.txt)

## Version 1.0.2 sound-library validation — 7 October 2026

The final app and instrumentation APKs compiled with `./tools/build-local.sh assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug --offline`. All **45 unit tests** passed, including five catalog integrity/compatibility checks and three focus-selection compatibility checks. Lint completed with **0 errors, 44 warnings, and 3 hints**. The debug APK signature was verified. Final source-file hashes confirm all 37 imported resources are byte-identical copies and the original filenames are preserved.

Android 16/API 36 emulator validation passed **13 unique checks** across the targeted runs: AppFlowsTest (7), SystemIntegrationTest (3), and ImportedSoundsTest (3). Every imported MP3 produced nonempty PCM through Android MediaExtractor/MediaCodec, with valid sample rate and channel count. The UI checks covered all five grouped sections, professional-name search, saved favorites, the retained legacy White Noise favorite, actual AudioManager playback activity, and pause/resume. The grouped-search check passed on its final rerun after waiting for the filtered list and dismissing the keyboard before interacting with its controls. Three sound/focus UI checks also passed at **150% text size**. Category screenshots were inspected at both scales; the sound grid switches from three to two columns for enlarged text.

Evidence: [final build](qa/sound-library-build.txt), [unit/lint totals](qa/sound-library-checks.json), [unit XML results](qa/sound-library-unit-tests/), [MP3 decoder results](qa/sound-library-decode.txt), [normal device run](qa/sound-library-device-tests.txt), [final search/playback rerun](qa/sound-library-ui-recheck.txt), [150% text checks](qa/sound-library-large-text.txt), [source/import hashes](qa/sound-library-files.json), [APK signature](qa/sound-library-apk-signature.txt), and [screenshots](screenshots/sound-library/README.md).

The test emulator ran with `-no-audio`; decoding, playback state, and AudioManager activity were verified. Audible recording quality remains a physical-device check. The following version 1.0.1 records are historical evidence for the earlier build.

## Executed build and pure tests

Version 1.0.1 validation on 7 October 2026 used `./tools/build-local.sh assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug --offline`. Both APKs compiled successfully. All 37 unit tests passed: FocusMath (7), TaskDates (6), HabitCalculations (17), HabitReminderDates (3), SoundMath (4). Lint completed with 0 errors, 36 warnings and 3 hints; warnings are dependency-update notices, resource/backup guidance, deprecation and style recommendations. The system-broadcast restoration receiver accepts only its four declared actions.

Evidence: [build log](qa/build.txt), [unit results](qa/unit-results.json), [individual JUnit XML files](qa/unit-tests/), [lint summary](qa/lint-summary.json), [full lint report](qa/lint.txt). No screenshot-derived statistic is used as test data for the runtime app.

## Device tests

The existing suite plus the three new regression classes passed **20/20** tests in 116.108 seconds on Android 16/API 36, arm64 emulator, 720 × 1600 pixels at density 280, font scale 1.0, Asia/Dhaka timezone. The helper installs both APKs and grants notification/exact-alarm access for this suite. Denial and fullscreen-policy branches therefore require separate acceptance checks.

- AppFlowsTest (7): task creation/completion/search; expandable quick add with Tomorrow and no alarm, collapsed only after persistence; clock/calendar scheduling and snooze selection; yes/no habit creation/success/detail; numeric habit creation/value/note; focus start/pause/settings/selected sound; sound layering/independent sliders/removal/saved mix.
- SystemIntegrationTest (3): a real background AlarmManager alert and notification completion action; five decoded sound layers continuing in the background with media notification and sleep timer expiry; an actual one-minute background focus interval, persisted completion and transition to a five-minute break.
- RoomPersistenceTest (1): closes/reopens a separate file database; normalized mix updates and unique daily-entry upserts persist.
- FocusReliabilityTest (2): idle duration extension survives sound/theme/objective changes; duration edits reset appropriately; early/stale completion cannot finish an extended active interval.
- DesignCaptureTest (1): five real screens rendered with explicit QA fixture data.
- FullscreenTimerTest (1): landscape entry without resetting the interval, start/pause/extension, activity recreation, explicit exit and Back restoring portrait/navigation while retaining the paused session.
- AlarmReliabilityTest (3): eight concurrent deliveries claim only once, later snooze can ring again, stale/disabled/completed tasks are rejected, and the soundless ringing channel is separate from audible fallback.
- SchedulePickerLayoutTest (2): a 320dp wrapper at 100% and 150% font displays all seven weekday/date columns without clipping, preserves clock input, and saves the selected date and time.

At font scale **1.5**, AppFlowsTest, DesignCaptureTest and FullscreenTimerTest passed **9/9** tests in 29.194 seconds. The fullscreen digits size to the available middle area after header/controls are measured. Home card heights and the app header grow with text size; the task quick-entry bar expands on demand. The calendar dialog keeps actions outside its scrollable body and uses weighted columns instead of Material DatePicker's fixed width.

Evidence: [full device results](qa/device-tests.txt), [150% text results](qa/large-text-tests.txt), [device configuration](qa/device-environment.json), [normal and large-text screenshots](screenshots/README.md). The emulator used `-no-audio`: playback state, decoding and AudioManager activity were assessed, but audible output quality was not. No physical phone was connected.

The [delivered debug APK](../deliverables/Focusly-debug.apk) is the final tested build. Its [SHA-256 checksum](../deliverables/SHA256SUMS.txt), [verified debug signature](qa/apk-signature.txt) and [packaged permissions](qa/apk-permissions.txt) are retained. The merged APK contains no INTERNET permission. Debug signing is suitable for local installation; production release signing is not configured.

After the suite, emulator-only fixture data was cleared. A cold launch completed successfully without a permission prompt; [fresh-start UI evidence](qa/fresh-start-ui.xml) and [empty Home capture](screenshots/00-empty-home.png) show zero tasks, habits, focus minutes and saved mixes. The app includes default task lists, but no fabricated user activity.

## Manual physical-device acceptance still required

Android 10 and a current physical device: notification denial/grant; exact alarm denial/grant; fullscreen denied fallback and permitted lockscreen flow; ringtone picker; recognizer with offline language pack; device reboot and timezone change; app process kill without force-stop; OEM battery rules; fonts above 150%, RTL, TalkBack and accessibility hit targets; ten layers audible together, headphone removal/audio focus ducking and interruptions; audible chimes and timer fade. Additional habit frequency/reminder/historical-edit/archive flows remain manual acceptance items in the reference checklist. Force-stop is an OS suspension, not normal process death. Reinstall/uninstall removes local application storage.
