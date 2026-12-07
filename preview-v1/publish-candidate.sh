#!/usr/bin/env bash
set -euo pipefail
umask 077
sdk="$ANDROID_HOME/build-tools/35.0.0"
: "${KEYSTORE_B64:?Missing Android signing key}" "${KEYSTORE_PASSWORD:?Missing signing password}"
key=$(mktemp "$RUNNER_TEMP/candidate.XXXXXX")
trap 'rm -f "$key"' EXIT
printf %s "$KEYSTORE_B64" | base64 -d > "$key"
unset KEYSTORE_B64
cd "$RUNNER_TEMP"
"$sdk/zipalign" -f 4 preview-unsigned.apk candidate-aligned.apk
"$sdk/apksigner" sign --v4-signing-enabled false --ks "$key" --ks-key-alias streamnova --ks-pass env:KEYSTORE_PASSWORD --out tv.apk candidate-aligned.apk
unset KEYSTORE_PASSWORD
"$sdk/apksigner" verify --verbose --print-certs tv.apk | grep -Fx 'Signer #1 certificate SHA-256 digest: d4b04659d58c143443422061686ee829cc47744c27774d2c687f74c342a96a2a'
"$sdk/aapt" dump badging tv.apk > candidate-badging
grep -F "package: name='net.streamnova.tv.preview' versionCode='19' versionName='1.1.1-preview.1'" candidate-badging
grep '^leanback-launchable-activity:' candidate-badging
"$sdk/zipalign" -c 4 tv.apk
gh release create v1.1.1-preview1 tv.apk --repo "$GITHUB_REPOSITORY" --target "$GITHUB_SHA" --prerelease --latest=false --title "StreamNova TV 1.1 playback preview" --notes "Google TV device-test candidate. Updates the StreamNova Preview app. Open Home to browse live channels, the guide, sports, movies and series. In live playback use Up or Down to tune and OK for the clock and guide."
curl -fsSL --retry 4 "https://github.com/$GITHUB_REPOSITORY/releases/download/v1.1.1-preview1/tv.apk" -o public.apk
cmp tv.apk public.apk
