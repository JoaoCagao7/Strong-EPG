#!/usr/bin/env bash
set -euo pipefail
mkdir -p "$RUNNER_TEMP/sports-label-test"
javac -d "$RUNNER_TEMP/sports-label-test" preview-v1/{SeekSession,GridPolicy}.java preview-v1/tests/PlaybackTest.java
java -cp "$RUNNER_TEMP/sports-label-test" net.streamnova.tv.PlaybackTest
javac -d "$RUNNER_TEMP/sports-label-test" preview-v1/Discovery.java preview-v1/tests/DiscoveryTest.java
java -cp "$RUNNER_TEMP/sports-label-test" net.streamnova.tv.DiscoveryTest
javac -d "$RUNNER_TEMP/sports-label-test" preview-v1/SportsListing.java preview-v1/tests/SportsListingTest.java preview-v1/ChannelLabels.java preview-v1/VideoQuality.java preview-v1/tests/DisplayLabelsTest.java
java -cp "$RUNNER_TEMP/sports-label-test" net.streamnova.tv.SportsListingTest
java -cp "$RUNNER_TEMP/sports-label-test" net.streamnova.tv.DisplayLabelsTest
javac -d "$RUNNER_TEMP/sports-label-test" preview-v1/SportsFilter.java preview-v1/tests/SportsFilterTest.java
java -cp "$RUNNER_TEMP/sports-label-test" net.streamnova.tv.SportsFilterTest
bash preview-v1/test-live-buffer.sh
sdk="$ANDROID_HOME/build-tools/35.0.0"
# The isolated emulator copy uses its own disposable signing identity.
key="$RUNNER_TEMP/preview-qa.p12"
keytool -genkeypair -keystore "$key" -storetype PKCS12 -storepass android -keypass android \
  -alias preview-qa -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Preview QA" >/dev/null
"$sdk/apksigner" sign --ks "$key" --ks-pass pass:android \
  --out "$RUNNER_TEMP/preview-test.apk" "$RUNNER_TEMP/preview-unsigned.apk"
adb install "$RUNNER_TEMP/preview-test.apk"
command -v ffmpeg >/dev/null
ffmpeg -hide_banner -loglevel error -f lavfi -i color=c=blue:s=320x180:r=24 -f lavfi -i sine=frequency=440 -c:a aac -t 4 -c:v libx264 \
  -pix_fmt yuv420p -f mpegts "$RUNNER_TEMP/fixture.ts"
# Blue before 10s, red afterwards. The colour on reopen verifies an actual media seek.
ffmpeg -hide_banner -loglevel error -f lavfi -i color=blue:s=1280x720:r=24:d=10 -f lavfi -i color=red:s=1280x720:r=24:d=50 \
  -filter_complex "[0:v][1:v]concat=n=2:v=1:a=0[v]" -map "[v]" -c:v libx264 -g 24 -preset ultrafast -movflags faststart "$RUNNER_TEMP/fixture.mp4"
ffmpeg -hide_banner -loglevel error -f lavfi -i color=c=blue:s=3840x2160:r=5 -t 10 \
  -pix_fmt yuv420p -c:v libx265 -preset ultrafast -x265-params 'pools=2:frame-threads=1:log-level=error' \
  -tag:v hvc1 -movflags faststart "$RUNNER_TEMP/fixture-2160p.mp4"
ffmpeg -hide_banner -loglevel error -i "$RUNNER_TEMP/fixture.mp4" -t 4 -c copy -movflags faststart "$RUNNER_TEMP/episode-short.mp4"
cat > "$RUNNER_TEMP/qa.srt" <<'SRT'
1
00:00:00,300 --> 00:00:44,900
North station

2
00:00:45,100 --> 00:00:59,900
South station
SRT
ffmpeg -hide_banner -loglevel error -i "$RUNNER_TEMP/fixture.mp4" -i "$RUNNER_TEMP/qa.srt" -f lavfi -i anullsrc=r=44100:cl=stereo \
  -map 0:v -map 2:a -map 2:a -map 1:s -t 60 -c:v copy -c:a aac -c:s mov_text -metadata:s:s:0 language=eng \
  -metadata:s:a:0 language=eng -metadata:s:a:1 language=fra -movflags faststart "$RUNNER_TEMP/tracks.mp4"
bash preview-v1/instrumentation/install.sh
adb reverse tcp:18889 tcp:18889
# Preserve timing records for the whole run, including before the device log wraps.
adb logcat -s StreamNovaGuide:I StreamNovaSports:I > "$RUNNER_TEMP/navigation-timings.log" &
collector=$!
trap 'kill "$collector" 2>/dev/null || true' EXIT
if ! PYTHONPATH=scripts python3 preview-v1/test-preview.py; then
  adb exec-out screencap -p > "$RUNNER_TEMP/tv-failure.png" || true
  adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | head -4 || true
  adb shell dumpsys window windows | grep -F mCurrentFocus | head -2 || true
  adb logcat -b crash -d | grep -E 'FATAL EXCEPTION|net.streamnova.tv|Caused by:' | tail -20 || true
  exit 1
fi

if [[ -f "$RUNNER_TEMP/production-v1.apk" ]]; then
  adb install "$RUNNER_TEMP/foundation.apk"
  adb reverse tcp:18888 tcp:18888
  PYTHONPATH=scripts python3 preview-v1/test-foundation-upgrade.py
  bash preview-v1/test-launch-update.sh
fi
