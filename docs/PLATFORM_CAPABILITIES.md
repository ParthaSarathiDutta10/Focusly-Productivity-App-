# Platform capabilities and local data

Focusly is an offline Android application. Its manifest has no Internet, broad storage, AccessibilityService, device-administration, or contacts permission. Android cloud backup is disabled; the Backup & Restore screen creates the user-selected full local package described in BACKUP_FORMAT.md.

| Capability | User/OS requirement | Behavior when unavailable |
| --- | --- | --- |
| App/area/private-note access lock | Android screen lock or supported biometrics; USE_BIOMETRIC | The security screen offers Android Security Settings. Credentials and templates stay with Android. |
| Notifications | POST_NOTIFICATIONS on Android 13+ and enabled notification channels | Core records/timers remain local; notifications may be hidden. The app can direct users to its permission settings. |
| Precise scheduled alerts and sleep/detox expiry | SCHEDULE_EXACT_ALARM special access where required | AlarmManager uses its inexact fallback. WorkManager detox checks and widget refreshes can be delayed by battery policies. |
| Full-screen ringing | USE_FULL_SCREEN_INTENT plus OS eligibility/user setting | The regular notification/ringing path remains available; full-screen presentation depends on Android. |
| Screen-time reports and advisory app quotas | PACKAGE_USAGE_STATS declaration and Usage Access AppOp | Report says unavailable/permission required; quotas do not invent usage totals. |
| Background sound playback | mediaPlayback foreground service permissions | An active media notification and foreground service accompany playback. User Stop/Pause and audio-focus changes remain respected. |
| Home-screen widgets | A launcher with widget support; pinning is optional | The gallery offers direct pinning only when supported, with normal launcher picker instructions otherwise. |
| Export/restore files | User-selected Storage Access Framework content URI | File operation errors are shown locally. No broad storage grant is needed. |
| Boot/time-zone recovery | RECEIVE_BOOT_COMPLETED; OS allows the app to run | Canonical reminder schedules are rebuilt. Force-stop suspends background execution until the user opens the app. |

The manifest also declares WAKE_LOCK and VIBRATE for running media/alerts. FileProvider exposes only the restricted export cache path with a granted URI; receivers and services handling app mutations are not exported. Widget providers are exported for Android's launcher widget protocol.

Security is an application access lock backed by Android's application sandbox and normal device storage protection. It does not add per-record encryption. CSV/PDF/full-backup outputs contain readable personal content. Authentication grants, credentials, permission grants, Usage Access, active playback, sleep expiry and running Focus state are excluded from restore.

Digital Detox offers a timed commitment and advisory app-quota notifications. It cannot force other applications to close, enforce device-wide app blocking, change global display grayscale, or conduct banking operations. Screen-time estimates, reminder delivery, audible output, and launcher refresh behavior vary with the Android version/manufacturer; physical-device acceptance covers these capabilities after the emulator tests.

CSV exports are filtered reports with the scope documented in EXPORT_FORMATS.md. They cannot reconstruct the database. Full backup preserves all 32 tables, relationships and allowlisted preferences using a versioned checksum-validated package; schema migrations are separate from the backup format.
