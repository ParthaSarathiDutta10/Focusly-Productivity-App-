# Focusly 1.1.0 implementation and verification

Status: feature implementation is present; final device validation and optimized APK delivery are in progress. This report does not mark the full project complete until the evidence below is finalized.

## Feature checklist

| Area | Implemented behavior |
| --- | --- |
| Home | Four core cards, daily task/habit/focus summaries, today spending/bills/milestones/journal/usage/bedtime/sleep status, eight quick actions, today's plans and direct links to every life tool |
| Notes & Journal | Notes/checklists, Markdown headings/bold/lists/preview, ordered checklist items, folders, normalized tags, search, pin/favorite/archive, persisted tint palette, private access gates; dated journal, seven moods, timeline/calendar and mood counts |
| Finance & Savings | Exact integer poisha, income/expense CRUD, categories, dated search/filters, period totals, budget limits, category donut, income/expense trends, deduplicated recurrence, local savings vaults/contributions/history/pacing/milestones, CSV/PDF |
| Tasks | Existing alarms/quick entry preserved; independent ordered subtasks, completion progress, pinning, duplication and validation errors that retain drafts |
| Habits | Existing tracking/history/calculations preserved; default/custom categories, category/status/type filtering and per-habit/all-habit CSV |
| Focus | Existing controller/fullscreen preserved; today/week/month totals, Pomodoros, best day, average, streaks, trend, heatmap, paged history and CSV |
| Sounds | All 37 supplied MP3s, five named groups, matching icons, professional UI names, unchanged source files, shared Focus picker, saved mixes/favorites and legacy ID compatibility |
| Sleep | 30/60/120-minute and custom timers, finite session-end option, optional fade, persisted deadlines, background playback and stale deadline rejection |
| Planner & Calendar | Canonical tasks/habits/focus/bills/goals/journal/sleep/manual plans, month/week/day views, module-grouped calendar day detail, recurring bill projections, source navigation, task scheduling and deterministic dismissible suggestions |
| Goals | Percentage/numeric/money/count/milestone types, exact values, deadlines, milestones/order, sub-goals with cycle guard, notes, history and charts |
| Reviews | Weekly/monthly canonical metrics, documented productive-day score, tasks/habits/focus/streaks, finance/budgets/savings, goal deltas, journal/UsageStats and zero-safe comparisons |
| Digital Detox | Optional Usage Access onboarding, actual daily/weekly/monthly activity, top apps, highest day, comparisons, advisory quotas, local commitment timer/reminder and denied-notification handling |
| Bookmarks | URL/title/description CRUD, HTTP(S) validation, folders/categories, shared tags, read-later/favorite/archive, search/filter and external browser opening |
| Export Center | SAF UTF-8 CSV, locally generated PDF reports, per-note/journal Markdown, Open/Share/Done and direct full-backup/restore links |
| Full Backup | All 32 canonical tables and portable settings, ZIP/JSON manifest/version/checksums, structural/domain/FK validation, preview, Replace/Merge with ID remapping, safety copy, transactional rollback and reminder rebuilding |
| Security | Android biometrics/device credentials, app/Finance/Journal/private-note/Backup locks, memory-only grants, lifecycle timeout and screenshot privacy |
| Widgets | Tasks, Habits, Pomodoro, Quick Add and Sleep Mix providers with canonical state, real actions, protected-state redaction and stale-action guards |
| Performance | Scoped/indexed aggregates, lazy stable-key lists, background cached habit calculations, no idle Focus polling, independent live cards, bounded search/history, background exports/backup and optimized release build |

These are implementation capabilities. Their executed verification status is listed separately below; a screenshot or checkbox alone does not establish reliability.

## Migration and data preservation

Room schema 1 → 2 uses 61 additive SQL statements, creates 24 new tables, adds task pin state and nullable habit category assignment, and adds query indexes. The eight original tables and IDs are preserved, with no destructive fallback. Exported schema JSON and Android migration tests are included.

The actual APK upgrade of the large QA fixture preserved all **38,854 original rows** across all eight tables, comparing every original column and checking foreign keys. See [upgrade evidence](qa/extension-upgrade-preservation.json) and [schema](DATABASE_SCHEMA.md).

## Permissions, privacy and platform behavior

New permissions are `USE_BIOMETRIC` and the special `PACKAGE_USAGE_STATS` declaration. Usage Access requires an explicit Android Settings grant. Existing notification, exact-alarm, fullscreen alarm, media foreground service, boot, wake-lock and vibration declarations remain. Files use user-selected SAF URIs; there is no Internet or broad storage permission.

Security is application access control backed by Android authentication and sandbox/device storage protection. The app does not claim custom per-record encryption. Exported files contain readable content. Biometrics and credentials are never stored or backed up. See [security](SECURITY.md) and [capability/permission matrix](PLATFORM_CAPABILITIES.md).

Detox quotas are advisory. Android does not allow this ordinary app to force-close other applications, enforce device-wide blocking or change global grayscale. Savings are local records, not bank transfers. Force-stop, denied permissions and manufacturer battery policies affect background execution. Hardware biometrics, audible output and physical-device behavior require device-specific acceptance.

## Backup and export formats

`.focuslybackup` is a versioned ZIP containing a JSON manifest and structured JSON data, with checksums and validated relationships. Replace restores IDs; Merge maps IDs and retains existing records. A pre-restore safety copy is available. Restores end live timers/playback and rebuild valid reminders. Android permissions, authentication grants and running sessions are not falsely restored. Room and DataStore do not provide a single cross-store process-kill transaction; caught failures use the documented rollback path.

CSV reports escape commas/quotes/newlines and use UTF-8, including Bangla. CSV is not a full backup. Markdown retains note/journal source; PDF reports are generated locally. See [backup format](BACKUP_FORMAT.md) and [export scopes](EXPORT_FORMATS.md).

## Verification and deliverables

- Debug app and Android test APK compilation: passed before final device run.
- Pure unit tests: 113 passed, zero failures/errors/skips. See [unit results](qa/extension-unit-results.json).
- Large-fixture actual upgrade: passed, all 38,854 records preserved.
- Android migration/persistence/backup/widgets/sleep tests: 24 of 25 passed initially. Background timer test failed because its 1-second timer elapsed during activity backgrounding; the timing setup was corrected, with targeted rerun pending.
- Native feature UI, original alarms/habits/focus/sounds regressions and enlarged text: pending final run.
- Optimized release build and lint: running.
- APK signature, checksum and final artifact paths: pending.
- Startup/scroll results: [performance report](PERFORMANCE.md); software-emulator results do not guarantee physical-phone smoothness.

Architecture and calculations: [audit](FEATURE_EXTENSION_AUDIT.md), [notes](NOTES_ARCHITECTURE.md), [finance](FINANCE_ARCHITECTURE.md), [planner](PLANNER.md), [reviews](REVIEW_CALCULATIONS.md), [audio](AUDIO_ARCHITECTURE.md), [usage](USAGE_STATS.md), [widgets](WIDGETS.md).
