# Captured UI

The numbered Home, Tasks, Habits, Focus and Sounds images are actual Compose screens from the Android 16/API 36 emulator, rendered at 720 × 1600 pixels and density 280 (about 411 × 914dp). `large-text/` uses Android font scale 1.5; the main folder uses 1.0.

`DesignCaptureTest` explicitly creates fixture tasks, habits, historical entries, focus sessions and a sound mix to illustrate populated states. These are test data, not runtime defaults or hard-coded production statistics. The shipping app starts with no tasks, habits, sessions or saved mixes. `00-empty-home.png` shows that fresh-start state.

The five fixture captures exclude Android system bars; the fresh-start screenshot includes them. The fixed bottom dock remains visible while each screen's content scrolls; larger text intentionally uses more scrolling. Long task names use ellipsis with their full editable text retained.

Version 1.0.1 also includes `06-focus-fullscreen.png` (1600 × 720 landscape) at normal and 150% text, `calendar-320-font-100.png` and `calendar-320-font-150.png` cropped from the narrow dialog regression tests, and `07-launcher.png` showing the adaptive icon in the emulator launcher. All changed areas were visually inspected after the tests.

See [validation evidence](../TEST_PLAN.md) for exercised behavior and remaining physical-device checks.
