#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -x .toolchain/android-sdk/platform-tools/adb ]; then
  FOCUSLY_ADB="$PWD/.toolchain/android-sdk/platform-tools/adb"
else
  FOCUSLY_ADB="$(command -v adb)"
fi
FOCUSLY_TEST_CLASSES="${1:-com.focusly.app.AppFlowsTest,com.focusly.app.SystemIntegrationTest,com.focusly.app.RoomPersistenceTest,com.focusly.app.FocusReliabilityTest,com.focusly.app.DesignCaptureTest}"
"$FOCUSLY_ADB" install -r app/build/outputs/apk/debug/app-debug.apk
"$FOCUSLY_ADB" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
FOCUSLY_DEVICE_API="$("$FOCUSLY_ADB" shell getprop ro.build.version.sdk | tr -d '\r')"
if [ "$FOCUSLY_DEVICE_API" -ge 33 ]; then
  "$FOCUSLY_ADB" shell pm grant com.focusly.app android.permission.POST_NOTIFICATIONS
fi
if [ "$FOCUSLY_DEVICE_API" -ge 31 ]; then
  "$FOCUSLY_ADB" shell appops set com.focusly.app SCHEDULE_EXACT_ALARM allow
fi
FOCUSLY_TEST_OUTPUT="$(mktemp)"
trap 'rm -f "$FOCUSLY_TEST_OUTPUT"' EXIT
"$FOCUSLY_ADB" shell am instrument -w -e class "$FOCUSLY_TEST_CLASSES" com.focusly.app.test/androidx.test.runner.AndroidJUnitRunner | tee "$FOCUSLY_TEST_OUTPUT"
if ! grep -Eq '^OK \([1-9][0-9]* tests?\)' "$FOCUSLY_TEST_OUTPUT"; then
  exit 1
fi
