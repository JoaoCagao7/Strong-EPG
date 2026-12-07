#!/usr/bin/env bash
set -euo pipefail
sdk="$ANDROID_HOME/build-tools/35.0.0"
# The isolated emulator copy uses its own disposable signing identity.
key="$RUNNER_TEMP/preview-qa.p12"
keytool -genkeypair -keystore "$key" -storetype PKCS12 -storepass android -keypass android \
  -alias preview-qa -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Preview QA" >/dev/null
"$sdk/apksigner" sign --ks "$key" --ks-pass pass:android \
  --out "$RUNNER_TEMP/preview-test.apk" "$RUNNER_TEMP/preview-unsigned.apk"
adb install "$RUNNER_TEMP/preview-test.apk"
if ! command -v ffmpeg >/dev/null; then sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg; fi
ffmpeg -hide_banner -loglevel error -f lavfi -i color=c=blue:s=320x180:r=24 -t 4 -c:v libx264 \
  -pix_fmt yuv420p -f mpegts "$RUNNER_TEMP/fixture.ts"
ffmpeg -hide_banner -loglevel error -stream_loop 5 -i "$RUNNER_TEMP/fixture.ts" -t 24 -c copy -movflags faststart "$RUNNER_TEMP/fixture.mp4"
python3 preview-v1/fixture-guide.py
adb reverse tcp:18889 tcp:18889
PYTHONPATH=scripts python3 preview-v1/test-preview.py
