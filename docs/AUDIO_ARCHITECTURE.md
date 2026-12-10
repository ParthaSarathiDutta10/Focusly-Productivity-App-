# Offline audio

Singleton AudioEngine owns Media3 ExoPlayers outside Compose. Up to ten sleep layers have independent identity, looping playback and volume. A distinct focus source, one preview source and a one-shot effect source avoid disrupting the sleep mix. Category filters only change catalog display. Track removal releases that player; stop releases all corresponding sources; pause preserves selected tracks and volume. Audio focus loss, noisy-headphone broadcast and user media controls pause playback. Master volume multiplies per-track volume; timer fade affects sleep layers only.

AudioPlaybackService uses the mediaPlayback foreground type, a native Android MediaSession and a media notification with Play/Pause/Stop. An active service and player wake mode keep playback available with a locked screen. Sleep timer is a persisted target timestamp checked by the in-process timer and an AlarmManager receiver. The receiver compares the deadline with the current selection, so stale alarms cannot stop a newer timer. Exact scheduling is used when allowed; Android's inexact idle alarm is the fallback. Force-stop and manufacturer battery restrictions can delay or suspend alarms.

On expiry, sleep layers stop immediately or fade for 30 seconds while retained as the chosen mix. Presets include 30/60/120 minutes and custom durations; cancellation removes the deadline and alarm. Process recreation restores selections paused rather than unexpectedly restarting audio. External Play intents and MediaSession Play recheck the whole-app protection preference; protected playback resumes from the gated app, while existing playback continues and Pause/Stop remain available.

SoundCatalog displays the 37 supplied recordings from `Sounds/Sounds`, organized in this order: Rain & Storm (12), Nature & Forest (8), Water & Waves (3), Meditation & Relaxation (7), and Focus & Places (7). Every visible entry has its own MP3 resource and semantic icon. All supplied recordings are available without local Premium access. Sounds and the focus music picker share this catalog, and journey presets use only these visible sounds.

Source files remain unchanged. Byte-identical copies live in `app/src/main/res/raw` with the `sound_` prefix and Android-compatible lowercase resource names. Display names are separate from filenames, including the misspelled meditation and bonfire filenames in the source collection. The complete import is 78,701,807 bytes (about 75 MiB).

| Source filename in `Sounds/Sounds` | Display name | Raw resource name |
| --- | --- | --- |
| `gentle-rain.mp3` | Gentle Rain | `sound_gentle_rain` |
| `normal rain.mp3` | Normal Rain | `sound_normal_rain` |
| `medium  rain.mp3` (two spaces) | Medium Rain | `sound_medium_rain` |
| `heavy rain.mp3` | Heavy Rain | `sound_heavy_rain` |
| `heavy rain 2.mp3` | Intense Rain | `sound_intense_rain` |
| `rain under umbrella.mp3` | Rain Under Umbrella | `sound_rain_under_umbrella` |
| `distant-thunder.mp3` | Distant Thunder | `sound_distant_thunder` |
| `thunder-sound.mp3` | Thunder | `sound_thunder` |
| `thunder-and-rain.mp3` | Thunder & Rain | `sound_thunder_and_rain` |
| `rain-and-thunder-nature-sounds.mp3` | Rainstorm | `sound_rainstorm` |
| `harsh-wind.mp3` | Strong Wind | `sound_strong_wind` |
| `wind-Blowing.mp3` | Blowing Wind | `sound_blowing_wind` |
| `calm-nature-sounds.mp3` | Calm Nature | `sound_calm_nature` |
| `Night Forest.mp3` | Night Forest | `sound_night_forest` |
| `rain-in-forest-birds-nature-.mp3` | Rainy Forest | `sound_rainy_forest` |
| `birds-chirping.mp3` | Birds Chirping | `sound_birds_chirping` |
| `cricket-sound.mp3` | Night Crickets | `sound_night_crickets` |
| `owl sound.mp3` | Owl | `sound_owl` |
| `frog sound.mp3` | Frogs | `sound_frogs` |
| `bonefire.mp3` | Bonfire | `sound_bonfire` |
| `ocean-waves.mp3` | Ocean Waves | `sound_ocean_waves` |
| `river-flow.mp3` | River Flow | `sound_river_flow` |
| `fast river flow.mp3` | Fast River | `sound_fast_river` |
| `for mediatation.mp3` | Meditation Ambient | `sound_meditation_ambient` |
| `for mediatation2.mp3` | Deep Meditation | `sound_deep_meditation` |
| `for meditation 3.mp3` | Peaceful Meditation | `sound_peaceful_meditation` |
| `singing-bowl-hit.mp3` | Singing Bowl | `sound_singing_bowl` |
| `bell.mp3` | Meditation Bell | `sound_meditation_bell` |
| `piano.mp3` | Soft Piano | `sound_soft_piano` |
| `meditation piano.mp3` | Meditation Piano | `sound_meditation_piano` |
| `coffee shop.mp3` | Coffee Shop | `sound_coffee_shop` |
| `classroom.mp3` | Classroom | `sound_classroom` |
| `classroom-2.mp3` | Quiet Classroom | `sound_quiet_classroom` |
| `keyboard type.mp3` | Keyboard Typing | `sound_keyboard_typing` |
| `traffic-ambience.mp3` | City Ambience | `sound_city_ambience` |
| `countdown.mp3` | Countdown | `sound_countdown` |
| `ticking-clock-.mp3` | Ticking Clock | `sound_ticking_clock` |

Equivalent sounds retain their earlier stable IDs so favorites and saved mixes resolve to the supplied recordings. IDs removed from the displayed catalog remain available through `SoundCatalog.find` using their original synthetic WAV assets, preserving existing saved selections without showing extra catalog entries. The separate `session_chime` ID uses the original short `singing_bowl.wav` asset for session completion effects. The 27 deterministic synthesized WAVs remain in `res/raw` for this compatibility path; `tools/generate-audio.py` rebuilds them using NumPy/Python.

Saved compositions are Room mix/track transactions. Favorites use stable catalog IDs. Active selections/volumes and sleep deadline/fade preference use DataStore. The local premium preference changes catalog access and never invokes billing or accounts. Build tests include encode/decode/volume/fade boundaries, saved composition database reopen and device playback/timer controls; validation results are in TEST_PLAN.md.
