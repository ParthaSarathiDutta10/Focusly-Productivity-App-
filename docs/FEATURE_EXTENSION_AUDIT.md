# Feature extension audit — 8 October 2026

## Existing implementation

This audit precedes extension code. The supplied 126-section implementation prompt and all eleven UI references were reviewed. Focusly 1.0.2 is one native Android module (Kotlin 2.1.20, Compose/Material 3, Hilt, Room 2.7.1, DataStore, Media3, AlarmManager, WorkManager), minimum API 29 and target API 36. There is no backend, runtime network permission, analytics SDK, or login.

Room `focusly.db` is schema version **1**, with eight tables: `task_lists`, `tasks`, `habits`, `habit_entries`, `focus_sessions`, `sound_mixes`, `sound_mix_tracks`, `favorite_sounds`. `FocuslyDao` and `AppRepository`/`LocalRepository` own these canonical records. Existing foreign keys, unique habit date entries, mix transactions, and alarm claim logic must survive migration. DataStore holds settings and active focus/audio snapshots.

Feature ViewModels and Navigation Compose currently expose Home, Tasks, Habits, Focus, Sounds, and Settings. `Theme.kt`/`Components.kt` define the dark visual identity: background #0E1118, cards #1B1E27/#292C37, lavender #CCB9FF, blue and peach accents. Keep the four core Home cards, Today's Pulse, Quick Actions, and five-item bottom navigation.

Task alarms use timestamped immutable PendingIntents, exact/inexact access branches, atomic duplicate protection, and one ringing service. Habit calculations distinguish missing records, failure, and numeric zero; preserve existing documented schedule/quota/score/streak rules. Focus uses persisted deadlines and a token-validated completion receiver, rather than decrementing a stored counter. The audio engine owns up to ten separate looping sleep players plus focus/preview/effect players and the 37 imported sound resources. None of these modules needs reconstruction.

## Required additions and affected areas

| Feature | Canonical data / implementation | Existing files affected |
| --- | --- | --- |
| Notes and journal | Notes, ordered checklist items, folders, normalized tags/cross references, dated mood journal; Markdown formatting, tint palette, pin/favorite/search/private routing | Database registry, Home, navigation, authentication |
| Finance | Long poisha transactions, categories, indexed budgets, deduplicated recurrences, savings goals/contributions; local SQL aggregates, charts, filters, CSV/PDF | Database registry, worker setup, Home/planner/reviews/export |
| Goals | Decimal string values for exact numeric/MONEY values, milestones, parent relationships with cycle validation, progress history | Database registry, Home/planner/calendar/reviews |
| Tasks and habits | Add task pin state, normalized ordered subtasks, habit categories and nullable assignment | Existing entities/DAO, task editor/list/ViewModel, habit forms/filter/ViewModel |
| Planner, calendar, today, reviews, focus statistics | Query canonical records by period; manual planner entries only for manual events; documented streaks/comparisons | Home, new aggregation repository/ViewModels, existing date/session queries |
| Bookmarks | URL-validated bookmarks, folders/categories, normalized tags and cross references, read/favorite/archive state | Database registry, Home/navigation |
| Digital detox | Android UsageStats provider abstraction; real permission-gated usage, advisory quotas, persisted commitment timer/reminder | Manifest, settings, new provider/UI, reviews |
| Security | AndroidX Biometric/device credential gate, lifecycle timeout, memory-only unlock sessions, protected routes/private records | FragmentActivity host, manifest, settings, navigation; no biometric data storage |
| Export and full backup | Shared UTF-8 CSV escaping, local PdfDocument, SAF destinations, FileProvider sharing; versioned validated ZIP/JSON backup with atomic transactional restore and ID remapping | Manifest, database, settings, alarm restoration |
| Widgets | Five native RemoteViews providers reading canonical records and opening real actions/routes | Manifest, widget resources, mutation refresh, activity deep links |
| Sleep auto-off | Existing engine/service plus persisted validated deadline, receiver fallback and service restoration, presets/custom/session duration, optional fade | AudioEngine, AudioPlaybackService, timer UI, restore receiver |

All new major routes are reachable directly from Home: notes, journal, finance, goals, calendar, planner, digitalDetox, bookmarks, reviews, focusStatistics, export, backup, widgets, security. Screenshot sample balances/statistics/documents are references, not seeded runtime data.

## Migration and data protection

Extend the existing Room database to version **2** with explicit `MIGRATION_1_2`. Add new tables and indices, nullable habit category assignment, and default-off task pin state. Preserve all eight existing tables and primary IDs; no destructive fallback. Register dedicated feature DAOs and repositories in the same database. Generate/export schema 2, compare migration SQL against it, and test migration with populated version-1 records before shipping. New foreign key cascades and unique recurrence/period keys must validate.

Money uses signed `Long` minor units (100 poisha per BDT); input parsing/rounding uses BigDecimal. No persisted floating-point currency. LocalDate ISO strings identify daily records; epoch milliseconds identify exact moments. Reviews/calendar use canonical source queries rather than duplicating source records. Defaults contain categories only, not fake user activity.

## Performance audit

Observed code paths, to be measured on the emulator before/after changes:

1. Home collects whole tables plus `focusNow` (500ms running/1500ms idle) and full audio timer state (500ms). Every tick repeats task/date/session filters and per-habit history searches in composition. Separate stable dashboard aggregates from live timer rendering, compute off main, and subscribe with lifecycle awareness.
2. Home and habit lists use eager scrolling Columns; habit cards calculate lifetime overviews in composition. Use lazy keyed items, group histories once, and cache derived calculations on Dispatchers.Default by canonical data/date.
3. Existing DAO histories are unbounded. Add indexed period/aggregate queries for Home, planner, statistics, reviews, and exports. New searchable modules use database filters and bounded/paged history rather than rendering all records.
4. Audio persistence writes multiple DataStore edits per interaction. Consolidate edits, avoid idle ticker emissions, and reuse unchanged mix players. Keep Media3 player calls on their required looper.
5. Validate cold start and scrolling with a populated local fixture; report actual timings/frame evidence rather than promising universal device performance. Inspect an optimized installable build while preserving existing debug upgrade signing.

## Permissions and system boundaries

Add `USE_BIOMETRIC` and special `PACKAGE_USAGE_STATS` declaration. Usage Access is explicitly granted in Android Settings; it is not a runtime permission. Existing notification/exact alarm/media service permissions remain. No broad storage, microphone, accessibility, Internet, or banking permission is introduced. SAF grants access only to selected export/backup documents.

Private screens provide device authentication access control. Do not claim AES-256 payload encryption, a fabricated master passcode, or stored fingerprint/face data. Detox quotas are advisory; no hard app blocking/global grayscale without supported ownership functionality. Savings plans record local contributions and never claim money was transferred at a bank. Android force-stop, denied access, OEM background policies, and hardware biometrics require honest acceptance notes.

## Implementation and verification sequence

Follow the supplied phases: (0) audit; (1) schema/migration/repositories; (2) expanded Home/routing; (3) notes/journal/private authentication; (4) finance/recurrences/savings; (5) habit categories/export; (6) task subtasks/pinning; (7) focus analytics/export; (8) sleep auto-off; (9) planner/calendar; (10) goals; (11) detox; (12) bookmarks; (13) weekly/monthly reviews; (14) full backup/export center; (15) module locks/security settings; (16) widgets; (17) regression, migration, performance, layout verification and delivery. Build and run relevant tests at phase boundaries; fix compilation failures before proceeding.

Use the uploaded geometry/colors/typography as reference, retaining dark custom cards and information hierarchy. Expand controls only when they have working persistence/actions. Required verification includes migrations retaining old records; notes/checklist/search/tints; money/budgets/recurrence dedupe/goals; Unicode CSV; focus/review calculations; round-trip and merge backup relationships; fake UsageStats provider unit tests; actual Android decoding/background audio; timer presets/restoration; widgets; and existing task/alarm/habit/focus/sound regression checks.

The required architecture, backup/export format, security, usage/widget, review and acceptance documents will be maintained as implementations land. Final delivery includes an updated APK, feature checklist, tests, measured performance evidence, database/permission changes, and specific Android limitations.
