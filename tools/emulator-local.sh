#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="$PWD/.toolchain/jdk/Contents/Home"
export ANDROID_HOME="$PWD/.toolchain/android-sdk"
export ANDROID_USER_HOME="$PWD/.toolchain/android-user"
export ANDROID_AVD_HOME="$PWD/.toolchain/avd"
mkdir -p "$ANDROID_USER_HOME" "$ANDROID_AVD_HOME"
if [ ! -f "$ANDROID_AVD_HOME/FocuslyQA.ini" ]; then
  printf 'no\n' | "$JAVA_HOME/bin/java" -Dcom.android.sdkmanager.toolsdir="$ANDROID_HOME/cmdline-tools/latest" -cp "$ANDROID_HOME/cmdline-tools/latest/lib/avdmanager-classpath.jar" com.android.sdklib.tool.AvdManagerCli create avd -n FocuslyQA -k 'system-images;android-36;google_apis;arm64-v8a' -p "$ANDROID_AVD_HOME/FocuslyQA.avd" --device pixel_6 --force
fi
exec "$ANDROID_HOME/emulator/emulator" -avd FocuslyQA -no-window -no-snapshot -no-boot-anim -no-audio -gpu swiftshader -memory 1536 -cores 2 "$@"
