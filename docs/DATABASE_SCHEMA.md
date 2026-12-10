# Local database

Room database `focusly.db`, schema version 2. Exported schema is in `app/schemas/com.focusly.app.core.database.FocuslyDatabase/2.json`. All timestamps are epoch milliseconds; habitual dates and schedule anchors are ISO LocalDate strings. Weekday values follow ISO Monday=1 … Sunday=7.

| Table | Key and relationship | Stored state |
| --- | --- | --- |
| task_lists | id | name, ARGB color, ordering position; Default id 1 is protected |
| tasks | id; listId → task_lists (cascade) | title, notes, completion and dates, alarm/advance/fullscreen/snooze/tone/repeat configuration, last delivered alarm |
| habits | id | boolean/numeric definition, target rule, color, schedule parameters, reminder time/days, notes, archive and local start date |
| habit_entries | id; unique habitId + localDate; habitId → habits (cascade) | nullable Boolean/numeric values, date note, created/updated timestamps |
| focus_sessions | id (session-start token) | phase, planned/actual active duration, start/completion, completed/interrupted status |
| sound_mixes | id | editable name, created/updated |
| sound_mix_tracks | id; unique mixId + soundId; mixId → sound_mixes (cascade) | independent volume |
| favorite_sounds | soundId | individual favorites |

Schedule and alarm configuration is co-located with its task/habit; entries and composition tracks are normalized separate tables. Saving a composition atomically replaces its child tracks inside a Room transaction. Daily entry upserts retain the existing unique date record and its creation timestamp. Deleting a populated task list explicitly moves tasks to Default or deletes them, and corresponding alarms are cancelled. Habits support archiving without deleting history; permanent deletion requires an in-app confirmation.

Preferences DataStore `focusly_settings` stores atomic focus-settings/snapshot strings, chosen audio tracks/volumes/timer, local premium access, celebration preference and display name. Selected sound layers restore paused. Existing databases are never destructively migrated: increment schema version and provide an explicit Migration in DatabaseModule before changing schema. Add a migration instrumentation test against exported schemas; do not use fallbackToDestructiveMigration.

## Version 2 additive migration

Version 1 retains all eight original tables, IDs and records. Tasks add `isPinned` (default false); habits add a nullable category foreign key. Twenty-four new tables support the life tools. The explicit `DatabaseMigrations.MIGRATION_1_2` applies 61 SQL statements; destructive fallback is never enabled. New indexes support date ranges, ordered checklists and paged feature lists. `ExtensionMigrationTest` constructs the exported v1 schema, retains all original feature records, opens it with Room v2 validation and verifies new FK behavior.

| Table | Primary key | Foreign keys |
| --- | --- | --- |
| notes | id | folderId → note_folders (SET NULL) |
| note_checklist_items | id | noteId → notes (CASCADE) |
| note_folders | id | — |
| tags | id | — |
| note_tags | noteId, tagId | noteId → notes (CASCADE); tagId → tags (CASCADE) |
| journal_entries | id | — |
| journal_tags | journalId, tagId | journalId → journal_entries (CASCADE); tagId → tags (CASCADE) |
| finance_categories | id | — |
| finance_transactions | id | categoryId → finance_categories (RESTRICT); recurringSourceId → recurring_transactions (SET NULL) |
| finance_budgets | id | — |
| recurring_transactions | id | categoryId → finance_categories (RESTRICT) |
| savings_goals | id | — |
| savings_contributions | id | goalId → savings_goals (CASCADE) |
| goals | id | parentGoalId → goals (SET NULL) |
| goal_milestones | id | goalId → goals (CASCADE) |
| goal_progress_entries | id | goalId → goals (CASCADE) |
| habit_categories | id | — |
| task_subtasks | id | taskId → tasks (CASCADE) |
| bookmark_categories | id | — |
| bookmarks | id | categoryId → bookmark_categories (SET NULL) |
| bookmark_tags | bookmarkId, tagId | bookmarkId → bookmarks (CASCADE); tagId → tags (CASCADE) |
| planner_entries | id | — |
| detox_sessions | id | — |
| app_quotas | packageName | — |

Money amounts use Long poisha; generic goal values use exact decimal strings. Shared tags use a unique normalized name. Link/folder/category deletions detach optional relationships; parent record deletions cascade child checklists, subtasks and cross references. Recurring finance periods have a database unique key to prevent duplicate generation. Views and widgets read canonical data rather than creating duplicate record types.
