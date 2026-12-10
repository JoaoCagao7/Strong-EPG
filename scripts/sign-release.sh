#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${KEYSTORE_B64:?Missing keystore}" "${KEYSTORE_PASSWORD:?Missing signing password}"
key=$(mktemp "$RUNNER_TEMP/streamnova-release.XXXXXX")
trap 'rm -f "$key"' EXIT
printf '%s' "$KEYSTORE_B64" | base64 --decode > "$key"
unset KEYSTORE_B64
sdk="$ANDROID_HOME/build-tools/35.0.0"
output="$RUNNER_TEMP/StreamNovaTV-v$STREAMNOVA_VERSION.apk"
unsigned=StreamNovaTV/app/build/outputs/apk/release/app-release-unsigned.apk
sign() {
  "$sdk/zipalign" -f 4 "$1" "$RUNNER_TEMP/aligned.apk"
  "$sdk/apksigner" sign --ks "$key" --ks-key-alias streamnova --ks-pass env:KEYSTORE_PASSWORD \
    --key-pass env:KEYSTORE_PASSWORD --out "$2" "$RUNNER_TEMP/aligned.apk"
}
if [[ "$PUBLISH" == true ]]; then
  sign "$unsigned" "$output"
  bash scripts/verify-release.sh "$output" "$STREAMNOVA_VERSION_CODE" "$STREAMNOVA_VERSION"
fi

# Exercise the repaired updater on Android 9 against the already-public 1.7.1 feed.
# This lower-code test copy stays in runner storage. Use the release signing identity
# so Android exercises the same in-place installation as a customer device.
if [[ "$PUBLISH" == true && "$STREAMNOVA_VERSION" == "1.7.2" ]]; then
  fixture="$RUNNER_TEMP/pie-updater"
  mkdir -p "$fixture"
  tar -C StreamNovaTV --exclude=.gradle --exclude=build -cf - . | tar -C "$fixture" -xf -
  sed -i 's/versionCode 34/versionCode 32/' "$fixture/app/build.gradle"
  env -u KEYSTORE_PASSWORD gradle --no-daemon -p "$fixture" :app:assembleRelease
  sign "$fixture/app/build/outputs/apk/release/app-release-unsigned.apk" "$RUNNER_TEMP/pie-fixed.apk"
fi

# The first release has no eligible predecessor. Build unchanged production source
# with a lower version code for the private emulator only. Never publish this APK.
if [[ ! -f "$RUNNER_TEMP/previous-feed.json" ]]; then
  test "$STREAMNOVA_VERSION_CODE" = 9
  prev="$RUNNER_TEMP/predecessor"
  mkdir -p "$prev"
  tar -C StreamNovaTV --exclude=.gradle --exclude=build -cf - . | tar -C "$prev" -xf -
  sed -i "s/versionCode 9/versionCode 8/;s/versionName '0.9.0'/versionName '0.9.0-upgrade-test'/" "$prev/app/build.gradle"
  env -u KEYSTORE_PASSWORD gradle --no-daemon -p "$prev" :app:assembleRelease
  sign "$prev/app/build/outputs/apk/release/app-release-unsigned.apk" "$RUNNER_TEMP/previous.apk"
  bash scripts/verify-release.sh "$RUNNER_TEMP/previous.apk" 8 0.9.0-upgrade-test
fi
