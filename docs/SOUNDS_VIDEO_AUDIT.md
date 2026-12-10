# Sleep Sounds reference audit

Source: `/Users/parthasarathidutta/Downloads/sleepa.mp4`. Full decoded timeline sampled from start through last available frame with PyAV: 48 frames at 1-second intervals, 0–47 seconds. AVFoundation reports 48.295s container duration but sandbox decoding failed; PyAV reports 47.754s video duration and decoded successfully. Both complete contact sheets were visually inspected, with detailed original-size inspection at 26s, 37s, and 47s. This is full-timeline frame inspection, not uninterrupted real-time playback. Transient states/tap coordinates between samples and the source soundtrack cannot be established from these stills. Claims below distinguish visible states from required-but-not-demonstrated features. No source illustrations or sound recordings will be copied.

| Time | Screen / action inferred from transition | Visible result / UI state | Requirement |
|---|---|---|---|
| 0–2s | Sounds home, Rain & Water category | Campfire night illustration, horizontal categories, four-column sound grid; collapsed player has play, timer, heart and expand controls; Sounds/Journeys/Favorites/Alarm/Settings tabs | Dark visual redesign follows supplied screenshots, while preserving category grid and player controls |
| 3s | Activate Rain light | Rain light tile gains selected background; player becomes pause | Toggle sound playback, show active selection |
| 5s | Activate Rain on window | Window tile also selected, Rain light stays selected | Add independent sound, retain previous track |
| 6–7s | Activate Rain on leaves then expand player | Expanded mixer shows three track icon rows, each with individual slider and trash icon | Multi-track mixer, per-track volume, remove track |
| 8–11s | Main page scroll while mixer expanded | Header illustration scrolls partly away; mixer stays visible above module tabs | Persistent collapsed/expanded player; scrollable catalog |
| 12–14s | Switch to Nature & Forest | Rain mixer remains; forest grid shows forest, creek, leaves, birds, waterfall, wind, fire, grasshopper, frogs | Category switch cannot stop active tracks |
| 15–19s | Activate forest fire and remove a prior rain selection | Fire tile active; expanded mixer now shows leaves, rain light and fire | Individual activation/removal works across categories; trash removes only one sound |
| 20–22s | Horizontal category navigation to City & Household and Relax & Meditation | City car, traffic, rails, subway, airplane, restaurant, keyboard, fan, washing machine, F1 racing; existing mixer remains | Horizontally scrollable category chips, additional city catalog |
| 23–24s | Meditation category scroll | Piano, flute, stones, bowl, bell, wind chimes, white/pink/brown noise; alpha/beta/gamma premium locks | Meditation/noise catalog and local access tier lock state |
| 25–29s | Activate wind chimes | Chimes tile selected; four mixer rows (leaves, chimes, rain light, fire) | At least five concurrent tracks, prefer ten; independent track identity |
| 30–35s | Swipe back through City, Forest and Rain | Four active rows survive repeated category changes | Persist selections independently of filter/category |
| 36–37s | Activate dripping water | Five distinct mixer rows visible, each with slider and trash | Real simultaneous playback of at least five; maximum ten in composition editor |
| 38–39s | Remove two mixer rows | Three rows remain, preserving remaining track sliders | Remove individual track only |
| 40–41s | Collapse player | Compact controls replace rows; playing state remains pause | Preserve state during expand/collapse |
| 42–47s | Navigate Forest then City | Collapsed player continues displaying pause/timer/heart/expand; new categories visible | Background module audio state survives navigation |

## Visible but not opened in this recording

Timer, favorite current combination, Journeys, Favorites, Alarm, Settings, premium crown, saved composition shortcut and master pause are visible affordances. The sampled recording does not show their resulting dialogs/screens or a tap on master pause, timer or heart. Their specified behaviors come from build prompt sections 69–81 and final acceptance, not invented video observations.

## Required advanced behaviors from build prompt and supplied screenshot

- Timer presets 15/30/45/60/90/120 min plus custom; optional fade-out, immediate stop when disabled.
- Expanded mixer with labeled track rows, independent real volume control, remove control and ten-track limit.
- Master pause/resume preserves selection and individual volume.
- Individual favorites and saved named mixes in Room; play, compose, edit, rename, delete.
- Original local curated journeys Deep Sleep, Forest Walk, Rainy Night, Meditation, Reading and Deep Focus.
- Background media foreground service with media notification and pause/resume/stop controls.
- Restore persisted mix selections/volumes safely paused after process recreation; never unexpectedly auto-play.
- Supplied screenshot #4 provides visual source: deep purple hero with moon/mountains, Rain & Water chip, Active Mix card, 4-column catalog, horizontal journeys and rounded bottom mini-player. Supplied screenshot #5 shows focus sound catalog/volumes and informs shared audio support.
- Source audio assets unavailable; bundle original synthesized WAV placeholders and label/document them honestly.

## Audit acceptance status

Video inspection complete at 1s sampling resolution across full decoded timeline. This audit is ready for foundation implementation. Actual audio output, foreground-service continuation, notification controls, timer expiry, and persistence require implementation validation; video inspection does not validate the new application.
