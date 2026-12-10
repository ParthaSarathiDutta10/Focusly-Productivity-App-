# Focusly

A native, dark-only Android app combining a task manager with alarms, a historical habit tracker, a persistent Pomodoro timer and an offline sound mixer. Built from the supplied screenshot designs and complete sampled video audits. There is no backend, login or runtime Internet permission.

## Open and build

Open this directory in Android Studio Narwhal 2025.1.1 (Patch 1) or a newer version compatible with AGP 8.11.1. See Google's [Studio/AGP compatibility table](https://developer.android.com/build/releases/about-agp). Use JDK 17, Android SDK 36, and the Gradle wrapper (8.13). Minimum device version is Android 10/API 29. The project uses Kotlin 2.1.20, Compose, Hilt, Room, DataStore, Navigation Compose and Media3. Android Studio resolves build dependencies with internet access once; the resulting application runs offline.

```sh
./gradlew assembleDebug
./gradlew test
./gradlew connectedDebugAndroidTest
```

This workspace also has an ignored, project-local toolchain. `./tools/build-local.sh assembleDebug testDebugUnitTest` uses it without installing global Java or Android Studio. Standard projects only need the wrapper and a local.properties pointing to their SDK. APKs are created in app/build/outputs/apk/debug; the delivery copy is deliverables/Focusly-debug.apk.

```sh
adb install -r deliverables/Focusly-debug.apk
```

## Features

- Home module cards, live daily summaries, quick actions and shared navigation.
- Tasks: list creation/editing/colors/deletion, date groups/search, expandable quick entry with No Time/Today/Tomorrow shortcuts, optional external voice entry, notes, clock/calendar scheduling, advance alarms, fullscreen preference, snooze, system tones, weekday repeats and completion history.
- Habits: boolean/numeric tracking, twenty colors, six frequency modes, three target rules, reminders, date notes, retroactive editing, archive, and actual-data score/history/calendar/streak/frequency/target charts.
- Focus: accurate deadline-based 25/5/15 timer, landscape fullscreen display, cycle/session progression, pause/resume/skip/reset, settings, goal/history/objective, local appearance themes and paged music selection.
- Sounds: 37 supplied recordings with matching icons in Rain & Storm (12), Nature & Forest (8), Water & Waves (3), Meditation & Relaxation (7), and Focus & Places (7). Up to ten concurrent sleep tracks, separate focus audio and previews, individual/master volume, background media notification, sleep timer/fade, favorites, saved editable compositions and local journeys.

## Local data and lifecycle

Room `focusly.db` persists tasks, lists, habits, daily entries, focus sessions, compositions/tracks and favorites. DataStore persists settings, active focus snapshot and sound choices/volumes. Important updates use upserts/transactions. Changing a habit keeps its history; permanent deletion requires confirmation. Mix choices restore paused. No cloud sync or account exists. Android automatic backup is disabled. To move all local records and portable settings, open **Backup & Restore** and tap **Export Full Backup CSV**. Save the original file in Downloads or another location you can reach after uninstalling. On the new installation, tap **Import Backup File**, select the CSV, and choose **Replace Existing**.

Schema versions 1 and 2 are exported under app/schemas. Version 1 upgrades through the additive `MIGRATION_1_2`, preserving original records; destructive migration is disabled. Feature ViewModels use repository Flows/StateFlow; services/receivers own playback and alarms. See [architecture](docs/ARCHITECTURE.md) and [schema](docs/DATABASE_SCHEMA.md).

## Permissions and alarms

Notifications are requested only when an alert/playback feature is used or the user opens permission settings. Exact alarm special access is explained in the task editor; denial falls back to an explicitly disclosed inexact alarm. Fullscreen alarms are conditional on Android access and system policy, with high-priority notification fallback. Alarm volume/disabled-notification warnings link to Android settings. Task/habit alarms restore after reboot/timezone/package changes; expired one-time alarms are not replayed.

Voice entry launches an installed Android recognizer with an offline preference. The recognizer owns its microphone permission and may require a downloaded language pack; this app does not request RECORD_AUDIO. There is no requirement to grant all permissions at launch. Playback uses a mediaPlayback foreground service. Android Settings force-stop suspends background work until reopening; OEM battery controls may affect alarms. See [alarm architecture](docs/ALARM_ARCHITECTURE.md).

## Audio assets

The visible sound library uses all 37 MP3 recordings supplied in `Sounds/Sounds`, with one unique audio resource per sound. Source filenames remain unchanged; the app shows professional display names such as Deep Meditation and Bonfire. Both the sleep mixer and focus picker share this library and matching vector icons. Older synthesized WAVs remain available only for restoring previous sound selections and the original session alarm chime. See [audio architecture](docs/AUDIO_ARCHITECTURE.md) for source mappings. All supplied sounds work offline and are available without premium access.

## Reference and validation records

[Video audit](docs/VIDEO_FEATURE_AUDIT.md), [product spec](docs/PRODUCT_SPEC.md), [feature checklist](docs/REFERENCE_CHECKLIST.md), [habit calculations](docs/HABIT_CALCULATIONS.md) and [validation plan](docs/TEST_PLAN.md) record implementation and evidence. Build success, executed emulator results and still-required physical-device checks are reported separately. Initial runtime storage is empty; any QA screenshots use explicitly seeded test fixtures.

Version 1.0.2 adds the supplied sound library, grouped category sections, matching sound icons, and the same recordings in the focus picker. Version 1.0.1 added a landscape fullscreen timer, fixed the clipped task calendar, separated the marked habit controls, made Sounds selector labels white, and replaced the framed launcher image with an adaptive icon. Task alarms use one audio owner and reject concurrent duplicate deliveries.

The version 1.0.2 debug APK passed 45 unit tests, actual Android decoder checks for all 37 MP3s, and 13 unique normal-size emulator checks covering the app flows, background playback, focus completion, grouped sounds, search, and legacy favorites. Three sound/focus UI checks also passed at 150% text size. Lint reports 0 errors, 44 warnings, and 3 hints. [Sound-library screenshots](docs/screenshots/sound-library/README.md) and [test logs](docs/TEST_PLAN.md) are included. Earlier version 1.0.1 validation covered 20 emulator checks and nine enlarged-text checks. Physical-device lockscreen, permission denial, audible output and lifecycle acceptance remain open.

For this workspace, start the ignored project emulator with `./tools/emulator-local.sh` and run `./tools/test-device.sh` after building both APKs. The helper grants notification/exact-alarm permissions and exits unsuccessfully if instrumentation reports a failure. To repeat enlarged-text UI checks, set `adb shell settings put system font_scale 1.5`, run `./tools/test-device.sh com.focusly.app.AppFlowsTest,com.focusly.app.DesignCaptureTest`, then restore font scale to 1.0.

## Life tools extension · 1.1.0

The existing five navigation tabs and all original sound recordings remain. Home links directly to Notes & Journal, Finance & Savings, Goals, Planner/Calendar, Digital Detox, Bookmarks, Reviews, Focus Statistics, Export Center, Backup & Restore, Security and five Android home-screen widgets.

Notes support Markdown, checklists, folders/tags, persisted color tints, pin/favorite/archive and device authentication. Journal adds moods, a monthly calendar, timeline and private entries. Finance uses exact integer poisha for BDT, local transactions/categories/budgets/recurring rules and savings contributions. Goals support exact percentage/numeric/money/count/milestone progress with history and sub-goals. Tasks gain independent ordered subtasks and pinning; habits gain default/custom categories and combined filters.

The planner/calendar uses canonical records, deterministic suggestions and manually created plans. UsageStats reports require optional Android Usage Access; quotas and detox commitments provide reminders. Savings records and plans are local: no bank connection or transfer occurs. Security uses Android biometrics/device credentials with memory-only unlock grants and screen privacy.

Exports use Android's document picker for UTF-8 CSV, Markdown notes/journal and locally generated PDF reports. Both full backup formats, CSV and `.focuslybackup`, include all 32 canonical tables and portable settings with checksums, preview, Replace/Merge, ID remapping and a private safety copy. Restore attempts end live focus/sleep sessions and rebuild valid reminders. Existing schema-v1 data upgrades through the additive Room v1→v2 migration.

See [schema](docs/DATABASE_SCHEMA.md), [backup format](docs/BACKUP_FORMAT.md), [exports](docs/EXPORT_FORMATS.md), [finance](docs/FINANCE_ARCHITECTURE.md), [notes](docs/NOTES_ARCHITECTURE.md), [usage data](docs/USAGE_STATS.md), [widgets](docs/WIDGETS.md), [security](docs/SECURITY.md), [review calculations](docs/REVIEW_CALCULATIONS.md) and [performance](docs/PERFORMANCE.md). Final verification and APK paths are recorded in the extension delivery report.

The local release build enables R8/resource shrinking and uses the same development signing certificate as previous local APKs to permit an in-place upgrade. Production distribution should configure the app owner's signing key. User-selected export/backup files contain readable content; authentication protects app access, rather than claiming per-record encryption.
