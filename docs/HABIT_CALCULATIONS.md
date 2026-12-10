# Habit calculations

No entry, explicit failure and a recorded numeric zero are distinct. Boolean success requires true. Numeric At least succeeds at actual >= target; At most at actual <= target; Exactly compares using a tiny numeric tolerance. An absent At most record is never automatically successful. Logged values must be finite and nonnegative.

Dates use LocalDate. Daily, every-N-days and specific weekdays define exact eligible dates, anchored at the habit start. Flexible N/week, N/month and N/N-days define period quotas; elapsed opportunities are prorated through the current day, and success contributions are capped at the quota in each period. Future entries/opportunities do not count. Historical logs earlier than creation move the local schedule anchor earlier without deleting any data.

Score = successful scheduled occurrences / elapsed opportunities × 100, bounded 0–100. Overview includes month/year change, actual successes, current and best streak. Exact schedules skip non-scheduled days. Missing today may leave yesterday's streak alive; an explicit failure breaks it. Flexible streaks count successful completed quota windows and do not penalize an unfinished open window.

Line charts calculate the score through each historical bucket. History bars represent actual numeric aggregates or successful boolean entries. Calendars represent each stored day directly, with future cells disabled. Frequency dots group actual successes by weekday and month. Measurable target bars derive eligible opportunities from real calendar lengths and the configured target, for Today/Week/Month/Quarter/Year. No statistic is copied from screenshots.

Pure JUnit tests cover all target rules, future exclusion, interval and weekday schedules, daily/flexible streaks, quotas, leap-year/calendar summaries, aggregation and reminder quota intersection.
