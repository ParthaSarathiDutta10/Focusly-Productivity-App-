# Reference implementation checklist

Checked means implemented in source, not necessarily exercised on a physical device. Validation evidence is separate in TEST_PLAN.md. Observed video states are described in module audits; additional prompt features remain requirements.

## TODO
- [x] List drawer, counts, select, create/rename/color/delete list and move/delete contained tasks (`TodoScreen`, `ListEditor`, repository transaction; Default list is protected)
- [x] Task title, collapsed notes, list assignment, edit/duplicate/delete (`TaskEditor`, `TodoViewModel`; permanent task deletion is confirmed)
- [x] Expandable quick add, No time/Today/Tomorrow, Android voice intent (`TodoScreen`; quick day shortcuts use 23:59 with alarm off, speech recognition requires an installed recognizer/offline language pack)
- [x] Search title/notes and list filter (`TodoScreen` local case-insensitive filtering)
- [x] Today/Tomorrow/Upcoming/No time/Completed grouping (`TaskDates.group`; Overdue is also shown)
- [x] Complete/uncomplete and persistent timestamps (`TodoViewModel.toggle`, Room task fields)
- [x] Clock + keyboard time picker, AM/PM/system 24-hour, date calendar and remove time (`SchedulePicker`, `DateFormat.is24HourFormat`, No time/Remove schedule actions)
- [x] Schedule summary, past schedule warning (`TaskEditor`; overdue tasks can be saved with alarm off, past alarm/advance times are rejected with a message)
- [x] Advance/custom, fullscreen, snooze/custom, tone chooser, repeat weekdays (`MinuteChoiceDialog`, `RingtoneManager.ACTION_RINGTONE_PICKER`, persisted alarm fields; custom intervals are clamped to 0–1440 minutes)
- [x] AlarmManager exact scheduling, permission fallback, notification channels/actions (`AlarmScheduler` exact-or-inexact branch, contextual task permission/settings controls, `Notifications`, `AlarmReceiver`)
- [x] Fullscreen alarm dismiss/snooze/complete and heads-up notification fallback (`AlarmActivity`, `AlarmRingingService`; full-screen use is gated by Android permission, fallback notification requests high priority)
- [x] Volume/notification warnings and settings intents (`AlarmWarnings`, notification/sound settings; exact/full-screen settings links in editor)
- [x] Reboot/time/timezone restoration and next repeating occurrence (`RestoreReceiver` manifest filters, `AlarmScheduler.restoreAll`, `TaskDates.nextOccurrence`, `AlarmReceiver`)

Executed emulator evidence includes task creation/completion/search, quick add/Tomorrow persistence, clock/calendar scheduling, snooze selection, a real background alarm and notification completion. Recognizer/tone-picker availability, permission denial/fallback, lockscreen full-screen behavior, repeating alarms, reboot and timezone restoration remain physical/manual checks. See `TEST_PLAN.md` for logs and scope.

## HABITS
- [x] Type chooser, yes/no form and measurable form (`HabitsScreen.kt`, `HabitForms.kt`)
- [x] Name/question/notes, unit/nonnegative target, all three target types (`HabitForms.kt`, `HabitsViewModel.kt`, `HabitCalculations.successful`)
- [x] Twenty colors with selection check (`habitPalette`, `HabitColorDialog`)
- [x] All six frequency modes and numeric parameters (`HabitFrequencyDialog`, `HabitCalculations`; monthly quota validated to 1–28 occurrences)
- [x] Reminder analog clock/clear and reminder weekdays (`HabitFormScreen`, `HabitReminderDaysDialog`)
- [x] Recent day strip with date entry grid (`HabitListScreen`, `HabitListCard`)
- [x] Success/failure/clear, numeric entries, optional date notes (`HabitEntryDialog`, ViewModel entry upsert/clear)
- [x] Past entry editing and future disable (ViewModel date guard, historical calendar; retroactive logs retain entries and expand local start date)
- [x] Short confetti and disable preference (`HabitCelebration`, DataStore `habit_celebration`)
- [x] Detail metadata, edit retaining history, archive/unarchive/delete confirmation (`HabitDetailScreen`, `HabitsViewModel`; quick list archive is reversible, permanent history deletion is confirmed)
- [x] Actual-data overview score/month/year/total, period selectors (`HabitCalculations.overview`, `ChartHeader`)
- [x] Score line chart and numeric/yes-no history bars (`HabitLineChart`, `HabitHistoryBars`; local entries supply all values)
- [x] Multiple-month calendar with historical editing (`HabitHistoricalCalendar`, five-month paging and tappable elapsed dates)
- [x] Current/best streak and weekday/month frequency visualization (`HabitCalculations.streaks/currentStreak`, `HabitFrequencyChart`)
- [x] Measurable Today/Week/Month/Quarter/Year target bars (`HabitCalculations.targetSummaries`, `HabitTargetBars`)
- [x] System reminder scheduling and reboot/time/timezone restoration implemented (`AlarmScheduler`, `HabitReminderDates`, `AlarmReceiver`, `RestoreReceiver`; execution on a device remains separate)

Habit source review evidence: all 259 one-second reference samples were inspected before implementation; observed versus prompt-derived behavior is separated in `HABIT_VIDEO_AUDIT.md`. Current unit-test XML reports 17 HabitCalculations cases and 3 HabitReminderDates cases with zero failures/errors. This establishes pure calculation evidence only.

Executed emulator evidence includes both create flows, a yes/no success with detail navigation, numeric value plus date note persistence, and main-screen captures at normal/150% text size.

Remaining habit verification:
- [ ] Color selection, each frequency mode, analog reminder/clear, reminder weekdays, failure/clear, detail period changes, historical editing and archive/restore/delete.
- [ ] Additional visual acceptance for both detail types, 20-color picker, narrow screens and every tappable historical heatmap date; accessibility above 150% text.
- [ ] Observe an actual habit notification while the app is backgrounded, Done/Skip/Open actions, reminder suppression after completed dates/quotas, contextual notification/exact-alarm permission handling and denial fallback.
- [ ] Observe reminder restoration after physical-device reboot and timezone/date changes, plus local habit/entry persistence across process restart. Check that Android force-stop behavior is documented separately.
- [ ] Verify talkback labels and minimum touch targets for date cells, color circles and the compact historical heatmap on a physical device.

## FOCUS
- [x] 25/5/15 defaults, session numbering, every-four long break
- [x] Idle/running/paused and complete/next-phase progression
- [x] Deadline persistence and background notification actions/completion
- [x] Work/break/long settings, daily target and automation
- [x] Original liquid cup, circular timer and theme selector
- [x] Music overlay, pages/indicators/scroll, selected border/check and Apply
- [x] One preview at a time and Free/Premium local access
- [x] Ambient and effect volume, selected looping sound and pause behavior
- [x] Objective from tasks, duration extension/reset/skip
- [x] Persistent completed/interrupted session history

Focus checks above record implemented source paths in `feature/focus`, shared `core/audio`, Room, and DataStore. They do not establish device execution; test results and remaining OS/device checks are recorded separately in `TEST_PLAN.md`. Focus completion restores expired persisted sessions without starting ambient audio or playing a chime during silent background/reboot recovery; configured next-phase auto-start still schedules the timer. Idle duration extensions survive unrelated sound/theme/objective settings changes.

## SOUNDS
- [x] Purple night illustration, categories and horizontal scrolling — `SoundsScreen` original Canvas hero and `CategorySelector` LazyRow
- [x] Local sound catalog including rain/water/nature/meditation/noise — `SoundCatalog`, 27 original synthesized bundled WAV assets; some catalog aliases share a texture
- [x] Premium visual states with local tier — locked tile icon and `premium_access` setting, no billing/account
- [x] At least ten independent simultaneous sources — `AudioEngine` owns one looping Media3 player per selected sound with ten-layer limit
- [x] Category changes preserve tracks — category/query state is independent from singleton audio track state
- [x] Expanded/collapsed mixer, per-track sliders/mute/remove — slider zero mutes; remove releases only that player
- [x] Master pause/resume/stop and volume — preserve selection on pause; clear selection on explicit stop; master gain multiplies independent levels
- [x] Foreground media service, media notification actions/background audio — registered mediaPlayback service, native MediaSession, Play/Pause/Stop intents and local wake lock
- [x] Sleep timer presets/custom and fade out — persisted epoch deadline, 15/30/45/60/90/120/custom, optional 30-second fade after expiration
- [x] Favorite sounds and saved mix with normalized tracks — Room favorite entity and transactional mix/track persistence
- [x] My sounds, composition create/edit/play/rename/delete — `SoundsViewModel` and functional saved-mix options/composer screen
- [x] Local curated journeys — six local `SoundJourneys` with independent configured levels
- [x] Restore chosen tracks/volumes on restart — DataStore codec, valid-catalog filtering and paused restoration

Source checks above do not certify physical audio output. Outstanding device checks: ten layers audible together, headphone-noisy and audio-focus interruptions/ducking, notification controls, screen-lock/OEM background endurance, expiry/fade audibility, and Room/DataStore persistence after process death. Root-run emulator evidence is recorded separately in `TEST_PLAN.md`; synthesized placeholders require licensed production replacements before release.

## GLOBAL
- [x] Native Kotlin/Compose project, Hilt/Room/DataStore/Navigation/Media3/WorkManager dependencies (`app/build.gradle.kts`; actual timers/alerts/playback use AlarmManager and foreground services, no WorkManager job is currently enqueued)
- [x] Dark theme, four home cards, actual-data daily pulse and quick actions (`FocuslyTheme`, `HomeScreen`, `HomeViewModel`; sleep duration is not measured, the fourth pulse shows saved mixes)
- [x] Bottom navigation, settings, local access tier and no account (`FocuslyApp`, `SettingsScreen`; full sounds/themes access is a local preference)
- [x] Local persistent data and no INTERNET manifest permission (Room entities/repository, DataStore, packaged audio; manifest contains no INTERNET permission)
- [x] Permission requests initiated by relevant actions or explicit settings controls (task scheduling, habit reminder enablement, focus/audio start; no launch-time bulk permission request)
- [ ] Empty states, validation, icon descriptions and touch targets — empty-state/validation branches and many action icon descriptions are implemented; comprehensive TalkBack semantics and minimum touch-target verification remain open, particularly compact date/color/weekday controls.
- [x] Domain unit-test source, Compose UI/integration-test source and generated debug APK (`app/src/test`, `app/src/androidTest`, `app/build/outputs/apk/debug/app-debug.apk`); execution results are tracked separately in `TEST_PLAN.md`, not asserted by this checkbox.
- [x] Documentation and final APK deliverable — README plus architecture/database/audio/alarm/reference/testing documents, normal/150% captures, build/test evidence and tested `deliverables/Focusly-debug.apk` with SHA-256/signature records.

Final evidence: 37 unit tests, 14 full Android 16 emulator tests and 8 normal UI/capture cases repeated at 150% font scale all passed; see `TEST_PLAN.md`. Remaining global acceptance includes physical notification/exact/full-screen permission behavior, process restart/reboot, audible audio/interruptions, fonts above 150%/RTL, TalkBack and compact touch targets.
