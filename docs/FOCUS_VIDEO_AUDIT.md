# Focus reference audit

Source: `/Users/parthasarathidutta/Downloads/promodoro.mp4`.

PyAV reports 101.871 seconds of decoded video; AVFoundation container metadata reports 102.491 seconds. The AVFoundation extractor failed to decode every requested frame (`-11821` / `-12911`), so `tools/inspect-video.py` decoded the video with PyAV instead. All 102 frames sampled at one-second intervals (0–101 seconds) were inspected in `docs/reference/focus/sheet-00.jpg` through `sheet-04.jpg`. Frames 32, 43, 55, 67, 81, and 88 seconds were also opened individually to read state details.

This is a complete one-second visual timeline audit, not a claim that every subsecond touch, animation frame, or audio waveform was reviewed. A visible state change establishes the result; a tap is inferred where the recording does not show a touch marker. The source does not demonstrate a full 25-minute countdown, natural deadline completion, background notification delivery, the timer settings form, or long-break progression. Those are explicit build-prompt requirements and need implementation/tests independent of this recording.

| Time | Screen/state | Action and observed result |
|---|---|---|
| 0–2s | Focus idle | Profile button left, `#1` session pill center, menu right; `25:00`; large orange coffee cup; music left, physical coffee switch center, customization right. |
| 3–9s | Focus running | Start switch changes to the filled coffee control. Menu becomes circular reset/restart. Countdown advances `25:00` → `24:54`; right control becomes next/skip. Cup remains central. |
| 10–18s | Focus running, landscape | Device rotates; timer continues `24:53` → `24:45` through layout changes. The video is letterboxed during this orientation change. |
| 19–21s | Focus running, portrait | Portrait returns with `24:44` → `24:42`; elapsed time was preserved. |
| 22–25s | MUSIC overlay, page 1 | Music control opens centered dark modal. Two columns show None and Countdown (Free), LoFi Rain (Free), Bonfire (Premium). None initially has gold outline, checkmark, Selected label. Each art card has small sound-preview icon. Gear at top; page indicators, sound slider, Apply at bottom. |
| 26–27s | MUSIC selection | LoFi Rain becomes Selected; None returns to Free. |
| 28–29s | Focus running | Apply dismisses modal. Countdown continued while selecting (`24:35` → `24:34`). |
| 30–31s | MUSIC reopened | LoFi Rain remains Selected, proving selector state survives closure. |
| 32–33s | REWARDS overlay, second page | Horizontal page changes to Rewards. Beach and Shire cards are locked with progress `11/25` and `11/75`; preview buttons are visible. Same slider and Apply. |
| 34–47s | MUSIC library scrolling | Returns to music page, then vertical scroll reveals Rain, Heavy Rain, Waves, Winter Storm, Night Forest, Calm Forest, Old Throne, Stay A While, School, Library, Piano, LoFi Fire. All are shown as Premium. Lower partially visible cards cannot be named reliably from these frames. Scrolling returns to the top; LoFi Rain stays Selected. |
| 48–49s | MUSIC selector | Top cards still visible with LoFi Rain Selected. |
| 50s | MUSIC selection | None becomes Selected, clearing LoFi Rain. |
| 51–54s | Focus running | Apply closes selector; `24:12` → `24:09`; timer did not pause under overlays. |
| 55–56s | Task Management overlay | Left edge task button opens modal titled Task Management. Empty state reads “No tasks yet” and “Tap + to add your first task”; plus and Close controls. No task is created in the recording. |
| 57s | Focus running | Close returns to timer at `24:06`. |
| 58–59s | CUPS overlay | Customization opens two-column CUPS selector. Classic is Selected; Bowl, Glass, Frappe carry Premium label. Preview eye buttons; page indicators and Apply. |
| 60–61s | CUPS selection | Frappe becomes Selected in the selector. |
| 62–67s | CUPS scrolling | Scroll shows Love, Hourglass, Lemonade, Hydration, Aqua Barista, Juice; all Premium. Selector returns through earlier rows before reaching the lower rows again. |
| 68–69s | Premium screen | Applying a premium cup opens subscription screen (Monthly / Annual / Lifetime, restore purchases, Continue). This project explicitly replaces billing with a local Free/Premium access tier; no remote billing/account is needed. |
| 70–80s | Focus running | Back returns to original Classic cup; countdown continues `23:53` → `23:43`. Premium cup did not apply. |
| 81–83s | Short break idle | Skip/next results in `05:00`, teal background, empty cup, session still `#1`; idle menu/customization controls return. Natural work completion was not observed. |
| 84–87s | Short break running | Start control animates beans; countdown `05:00` → `04:57`; skip control appears. |
| 88–90s | Next focus idle + review prompt | Skip/next results in `25:00`, session `#2`, coffee filled again. A review-request overlay appears. Review advertising/artwork is not part of this project's functional requirements. |
| 91s | Focus #2 idle | Review prompt dismissed; `25:00` with idle start control. |
| 92s | CUPS reopened | Opens at prior lower scroll position (Lemonade/Hydration/Aqua Barista/Juice), establishing modal browsing continuity. |
| 93–94s | Focus #2 idle | Modal dismissed; Classic cup remains. |
| 95–101s | Focus #2 running | Start changes control and countdown advances `25:00` → `24:54`; session pill remains `#2`. |

## Screenshot design mapping

The screenshots replace the video's slate gradient and original artwork with the supplied Focusly dark design. Image 14 provides the final main-screen cup: rounded red liquid vessel, session/streak pills, four shortcut cards, current objective, red pause control, and ambient audio card. Image 4 additionally supplies a lavender circular timer appearance and Pomodoro/Short Break/Long Break segments. Image 5 supplies Timer Settings and Focus Sounds panels: editable 25/5/15 durations, every-four-sessions interval, daily goal, automation switches, separate ambient/chime sliders, selected music border/check, Apply action. All visuals will use original local Canvas/vector art rather than copyrighted reference illustrations.

## Required persistent data

* `FocusSessionEntity`: id, type (work/short break/long break), plannedDurationMillis, actualDurationMillis, startedAt, completedAt, status (completed/interrupted).
* Timer snapshot: phase, status (idle/running/paused), sessionNumber, completedWorkSessions, startedAt, targetEndTime, pausedRemainingMillis, plannedDurationMillis, accumulatedActiveMillis. Remaining time derives from the timestamp, not decremented storage.
* Settings: work/short/long minutes, longBreakEvery, autoStartBreak, autoStartFocus, keepScreenOn, strictFlipToFocus, dailyGoalMinutes, selectedSoundId, ambientVolume, effectVolume, themeId, accessTier, objectiveTaskId.

## Validation targets

Timestamp restoration, pause/resume without drift, work 1–3 → short break, work 4 → long break, next focus numbering, interrupted/completed session records, service notification actions, actual looping audio/one preview at a time, premium lock behavior, settings and selection persistence. The recording verifies selector browsing and short-break skip progression; acceptance cannot be inferred for OS-level background delivery from this video alone.
