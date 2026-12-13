#!/usr/bin/env bash
# The same checks GitHub runs, from a shell with the Android CLI on PATH.
set -euo pipefail
cd "$(dirname "$0")/.."

android describe --project_dir .
android build "?:app:assembleDebug" -- --console=plain
./gradlew :app:testDebugUnitTest --console=plain

APK="$(find app/build/outputs/apk/debug -name '*.apk' -print -quit)"
test -n "$APK"
android analyze "$APK" --analysis basic

echo "CI checks passed: $APK"
