# Daily planner and unified calendar

The planner combines canonical scheduled/completed tasks, eligible habit dates and reminders, actual focus sessions, manual planner entries, recurring bill due dates, goal deadlines and milestones, journal dates, bedtime and active sleep auto-off. Only manual entries have their own planner record. Month, Monday-based week and day views query their selected date bounds; selecting a calendar date opens its detail list. Module filters lead to the original source screen for editing.

Unscheduled active tasks can be scheduled directly. Scheduling updates the original task and passes it to the existing AlarmScheduler. Completing/reopening tasks also updates the original record and alarm; existing alarm settings and repeat rules are preserved. Habit reminder times appear only on their configured reminder weekdays. Untimed habits remain visible without reserving a time slot.

The free-slot rule searches 08:00–22:30, uses five-minute boundaries, respects the current local time and avoids incomplete timed items and their durations, including blocks crossing midnight. Suggestions use a 25-minute block. Past dates and days without a remaining opening cannot silently receive a past or overlapping focus block. A suggested block is editable before saving, and starting it uses the existing FocusController.

Suggestions are deterministic and local: at least three remaining tasks without recent/planned focus, incomplete evening habits, monthly budget usage at or above 90%, near goal deadlines, and bedtime with a saved or active sound mix. Dismissals persist in DataStore by selected local date and suggestion ID, retaining the latest 200 keys. Bedtime is an editable persisted local-minute preference.

Finance amounts, bill descriptions and money-goal details become generic private placeholders whenever Finance is inaccessible. Budget suggestions are suppressed while locked. Locked journal titles remain private; planner queries journal metadata, never bodies. Source actions route through existing module security gates.

Planner timelines and suggestions aggregate on Dispatchers.Default, selected-period task/focus queries are bounded, and records use lazy UI. Manual planner data is included in the full local backup; derived timeline items and suggestions can be recomputed.

Calendar day details group records by module; Daily Planner remains chronological. Recurring finance rules project each future occurrence in the selected range using their original cadence, interval and month-end/leap-year anchor. Already-generated occurrences come from canonical transactions and suppress the same projected occurrence, including when the recorded transaction date was edited. These projections do not insert financial transactions.
