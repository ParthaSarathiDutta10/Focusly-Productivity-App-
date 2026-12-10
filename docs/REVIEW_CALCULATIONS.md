# Reviews and focus calculations

All values derive from canonical Room records. Weekly reviews use Monday–Sunday; monthly reviews use the calendar month. Current periods exclude future dates and show an in-progress label. Comparisons use the previous full week or calendar month. Epoch timestamps use the device's current local timezone. No sample records or duplicate review tables are used.

## Focus

Actual WORK duration includes completed and interrupted sessions, credited to the session's local completion date. Completed Pomodoros count only completed WORK sessions. Completion rate is completed / (completed + interrupted), or zero when there are no records. Average duration uses completed WORK sessions. Best focus day has the greatest actual WORK duration in the selected period.

A successful focus streak date contains at least one completed WORK session. The current streak may end today or yesterday; longest streak includes all recorded successful consecutive local dates. Review streaks stop at the selected period end or today, whichever comes first, and show the change from the day before the period. Focus Statistics also shows independent today, week-to-date and month-to-date totals, a selected-period chart, all-time streaks and an independently queried 84-day heatmap. History loads pages of 100 records.

## Tasks and habits

Tasks created count `createdAt` in the period. Completed tasks count currently completed records whose `completedAt` is in the period; reopening removes that current completion. Habit outcomes reuse `HabitCalculations.successful`, scheduled due days, start dates and flexible quota rules. Archived habits are excluded. Absence, explicit failure and measurable zero retain their original meanings.

Expected opportunities are due days for fixed schedules, or the original elapsed-day proration for flexible quotas. Successful dates are distinct, eligible dates; flexible successes are capped at the quota in each original week, month or anchored interval. Habit success is successful / expected, clamped to 0–100%; missed opportunities are max(expected − successful, 0). Flexible schedules can show fractional missed opportunities. Per-habit streaks reuse the original due-day and quota calculations.

## Most productive day

The visible, documented daily score is:

`floor(40 × min(completedTasks / 3, 1) + 35 × scheduledHabitSuccessRate + 25 × min(actualWorkFocusMinutes / 90, 1))`

Inputs are clamped to nonnegative values and habit success to 0–1. Tasks contribute 40 points, habits 35 and focus 25. Days without any completed task, habit success or actual WORK minute are excluded. Equal scores prefer more completed tasks, then more focus minutes, then the later date. Both the screen and PDF expose this method.

## Finance and goals

Income, expenses and savings contributions use actual period records and exact Long poisha. Top expense category comes from actual expense aggregates. Every calendar month touched by a selected week has a separately labelled full-month budget card. Each card compares the overall monthly limit with **all** expenses in that month, including transactions outside the selected week; it does not imply a prorated weekly allowance. Category budgets remain available in Finance.

Goal history stores exact absolute values. Each review reads the latest value before the period and the latest value through its end; a goal created during the period uses its first recorded starting value as the baseline. The screen shows each goal's ending value, target, exact delta and percentage-point progress change. Different units are never summed. Goal percentages use the goal's current target because historical target versions are not persisted. The progress-record count is separate from actual progress.

## Comparisons, privacy and execution

Every numeric metric shows an absolute change where available. Rates show percentage-point change. Money deltas retain integer precision; percentage comparisons are display calculations. Relative change is `(current − previous) / previous × 100`; a zero baseline shows “New this period” or “No change”, never infinity or an invented percentage.

Reviews follow Finance authentication. Journal metrics contain counts only; note and journal bodies and titles are never queried for reviews. Screen time and most-used apps come from Android UsageStats and show unavailable state when access or retained system data are missing. Android estimates and granularity limitations apply.

Aggregates and analytics run off the main thread, with SQL period filters and daily projections. Only habit history needed for original historical streak rules is loaded through the review end. UI uses lazy lists; export writes on Dispatchers.IO through SAF. CSV and local PDF preserve current/previous values, comparisons and actual per-goal progress.
