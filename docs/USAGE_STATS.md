# Screen-time data

`UsageProvider` separates OS queries from pure aggregation. `AndroidUsageProvider` reads `UsageStatsManager` on `Dispatchers.IO`, checks the `GET_USAGE_STATS` AppOp, and redirects the user to Android's Usage Access settings. Usage Access is special access; it is not a runtime permission dialog. No usage information is sent to a server.

Detailed retained activity events form clipped foreground intervals. The aggregator unions simultaneous activities within one package and across packages, so multiple activities/windows do not inflate the total foreground duration. Screen-interactive events provide an optional separate screen-on duration. This can include lock-screen time and differs from foreground app time.

Activity identity uses the public package/class fields. Android's hidden activity-instance identifier is not used. Concurrent instances of an identical activity class cannot be distinguished through this public API, which is another source of estimation in multi-window reports.

Events preceding the requested interval are read to recover sessions spanning midnight. Boundaries use the current device time zone and `LocalDate`, including days affected by daylight-saving changes. Unclosed activity intervals end at the query boundary. Turning the screen off closes open foreground intervals.

Android retains detailed events only briefly. Older dates use Android daily aggregate estimates; reports mark these days as estimated. Foreground aggregates may overlap in multi-window use and may include OS bucket boundaries. Precision and historical availability depend on the manufacturer and OS. An unavailable or denied result must be displayed as unavailable, rather than a fabricated usage total. Android 11+ can return unavailable data while the user is locked.

Digital Detox is a commitment timer and reminder. Local app quotas provide advisory notifications; this app has no device-owner enforcement or AccessibilityService. It cannot forcibly block other apps, change global display grayscale, unlock bank accounts, or execute banking transactions.

Unit coverage exercises overnight clipping, overlapping activity/package intervals, and screen-off termination. Provider fakes can supply daily/weekly/monthly reports without depending on system usage history.

Reference: [UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager).
