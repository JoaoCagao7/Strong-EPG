#!/usr/bin/env bash
set -euo pipefail
sdk="$ANDROID_HOME/build-tools/35.0.0"
# Sign only the emulator copy with the ephemeral CI debug key.
"$sdk/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android \
  --out "$RUNNER_TEMP/preview-test.apk" "$RUNNER_TEMP/preview-unsigned.apk"
adb install "$RUNNER_TEMP/preview-test.apk"
if ! command -v ffmpeg >/dev/null; then sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg; fi
ffmpeg -hide_banner -loglevel error -f lavfi -i color=c=blue:s=320x180:r=24 -t 4 -c:v libx264 \
  -pix_fmt yuv420p -f mpegts "$RUNNER_TEMP/fixture.ts"
adb reverse tcp:18889 tcp:18889
PYTHONPATH=scripts python3 preview-v1/test-preview.py
