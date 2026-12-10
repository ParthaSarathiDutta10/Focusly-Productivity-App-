# Video feature audit

Audit completed before application source implementation. All four supplied videos were decoded across their complete visual timelines and inspected in chronological one-second contact sheets, with critical states enlarged. This full-duration sampled visual inspection may miss subsecond gestures and does not establish sound quality or Android OS behavior. Observed actions are distinguished from inferred taps and prompt requirements. Screenshot references set the final appearance; videos set demonstrated interactions.

| Video | Timeline reviewed | Detailed audit |
| --- | --- | --- |
| todo.mp4 | 0–103 seconds | [Todo audit](TODO_VIDEO_AUDIT.md) |
| habit tracker.mp4 | 0–258 seconds | [Habit audit](HABIT_VIDEO_AUDIT.md) |
| promodoro.mp4 | 0–101 seconds | [Focus audit](FOCUS_VIDEO_AUDIT.md) |
| sleepa.mp4 | 0–47 seconds | [Sounds audit](SOUNDS_VIDEO_AUDIT.md) |

Reference media files stay outside the build and are not shipped. tools/inspect-video.py and contact-sheets.py reproduce the sampled audits with PyAV/Pillow. Native AVFoundation decoding was tried first; failed sandbox decoder calls were replaced by successful PyAV decoding.

Screenshots: Home module cards + daily pulse + quick actions; task queue/editor/clock/calendar/list drawer/fullscreen alarm; habit grid/type chooser/both creation forms/boolean and measurable analytics; focus circular and cup timers/settings/sound browser; deep-violet sleep mixer/catalog/presets. Original Compose Canvas/icon graphics replace the broken-logo placeholders and source artwork.

No cloud login, remote syncing, subscription checkout or ads from the reference applications will be reproduced; the explicit product requirement is one offline local app, with optional local debug premium access.
