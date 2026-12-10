#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -d .toolchain/jdk/Contents/Home ]; then export JAVA_HOME="$PWD/.toolchain/jdk/Contents/Home"; fi
export GRADLE_USER_HOME="$PWD/.toolchain/gradle-home"
if [ -x .toolchain/gradle-8.13/bin/gradle ]; then exec .toolchain/gradle-8.13/bin/gradle "$@"; else exec ./gradlew "$@"; fi
