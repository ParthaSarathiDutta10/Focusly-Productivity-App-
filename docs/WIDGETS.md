# Android widgets

Five native RemoteViews providers are registered: Today Tasks, Habit Tracker, Pomodoro, Quick Add, and Sleep Mix. The in-app widget gallery requests launcher pinning; launchers without this capability can add them through their normal widget picker.

Widgets read canonical Room records and DataStore settings. Task rendering uses today's bounded scheduled-task query, habit status uses only today's entries, and the Pomodoro uses the persisted snapshot deadline. Its native countdown Chronometer avoids second-by-second background redraws. Quick Add routes are `task_add`, `expense_add`, `note_add`, and `habit_add`; `focus_start` opens the app before resuming the timer so optional focus audio obtains foreground audio focus. Task completion cancels that task's alarm; Focus pause calls the existing controller. Sleep play/pause controls the existing foreground media service, including starting from the latest saved mix when there is no active selection.

When the whole app is protected, sensitive widget content is masked and visible widget actions open the app. The task-action receiver rechecks protection before mutations. External Play controls, including native MediaSession Play and an old sleep-widget PendingIntent, recheck the current lock preference in AudioPlaybackService and cannot resume playback after protection is enabled. Pause/Stop remain usable and already-running background audio continues; resuming protected audio uses the app's gated Sounds screen. Authentication grants are not stored in widgets. A widget remains masked while the lock preference is enabled, even during an in-app unlocked session.

Widget observation and periodic work start only when at least one widget is installed. The observer uses task aggregates, today's habit entries and canonical settings/timer transitions. Android's provider interval is 30 minutes; WorkManager requests a 15-minute refresh, which may be delayed by battery policies. No foreground service or recurring exact alarm is used merely to redraw widgets. Removing the last widget stops observation and periodic refresh work.

Device fixtures apply actual RemoteViews and verify canonical task text, completion persistence, lock masking, rejection of a previously created completion action after locking, and rejection of a saved media Play intent while preserving ongoing playback. Final execution results belong in TEST_PLAN.md.

Reference: [Android widget update guidance](https://developer.android.com/develop/ui/compose/glance/glance-app-widget).
