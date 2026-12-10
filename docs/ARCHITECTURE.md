# Architecture

Single Android application module with package com.focusly.app and separated feature/core/data/domain folders. Hilt constructs a Room database, local repository, DataStore settings, alarm scheduler and singleton audio mixer. Feature ViewModels observe Room and expose Compose state. Navigation Compose supplies Home/Tasks/Habits/Focus/Sounds plus settings routes. No database work in composable render functions.

Room stores task lists/tasks, habit definitions/date entries, focus history, saved compositions/tracks and favorites. Unique (habitId,localDate) index prevents duplicate daily entries. Saved mixes replace their tracks inside a transaction. Cascade foreign keys preserve integrity. Settings and active focus/audio configuration use Preferences DataStore. Native services own foreground playback; receivers restore alarms on reboot/timezone changes. No network permission.

Task alarms use distinct PendingIntent identities, persisted data, AlarmManager exact scheduling when granted and explicit inexact fallback warning. Habit reminders are scheduled locally. Alarm UI/notification actions dismiss, snooze and complete. Focus uses deadline timestamps and a system completion alarm, never decrements a counter as its source of truth. Background audio is separate from the UI and supports independent sources.

Pure calculations for dates, repetition, habit targets/schedules/score/streaks and focus progression are unit tested. Compose instrumented tests cover actionable routes. Device-only behavior is recorded separately in TEST_PLAN.md.
