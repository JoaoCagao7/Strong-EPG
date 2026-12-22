#!/usr/bin/env bash
set -euo pipefail
# Disposable emulator only. Test hooks are compiled exclusively into a separate
# debug copy, after verification of the signed in-place upgrade.
: "${GITHUB_ACTIONS:?}"
test "$ANDROID_SERIAL" = emulator-5554
src=preview-v1/tests/playback
base="$RUNNER_TEMP/playback-check"
mkdir -p "$base"
tar -C StreamNovaTV --exclude=.gradle --exclude=build -cf - . | tar -C "$base" -xf -
debug="$base/app/src/debug"
mkdir -p "$debug/java/net/streamnova/tv"
cp "$src/PlaybackProbe.java" "$debug/java/net/streamnova/tv/"
cat > "$debug/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <instrumentation android:name="net.streamnova.tv.PlaybackProbe" android:targetPackage="net.streamnova.tv" />
</manifest>
XML
gradle --no-daemon -p "$base" :app:assembleDebug
adb uninstall net.streamnova.tv
adb install "$base/app/build/outputs/apk/debug/app-debug.apk"
adb reverse tcp:18889 tcp:18889
python3 -m http.server 18889 --directory "$src" --bind 127.0.0.1 &
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
timeout 100 adb shell am instrument -w net.streamnova.tv/.PlaybackProbe | tee "$base/results"
grep -F 'playback=passed' "$base/results" || { adb logcat -d -s AndroidRuntime:E PlaybackProbe:E; exit 1; }
