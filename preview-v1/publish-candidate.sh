#!/usr/bin/env bash
set -euo pipefail
umask 077
sdk="$ANDROID_HOME/build-tools/35.0.0"
: "${KEYSTORE_B64:?Missing Android signing key}" "${KEYSTORE_PASSWORD:?Missing signing password}"
key=$(mktemp "$RUNNER_TEMP/candidate.XXXXXX")
trap 'rm -f "$key"' EXIT
printf %s "$KEYSTORE_B64" | base64 -d > "$key"
unset KEYSTORE_B64
delivery="$PWD/preview-v1/delivery.pem"
cd "$RUNNER_TEMP"
"$sdk/zipalign" -f 4 preview-unsigned.apk candidate-aligned.apk
"$sdk/apksigner" sign --v4-signing-enabled false --ks "$key" --ks-key-alias streamnova --ks-pass env:KEYSTORE_PASSWORD --out tv.apk candidate-aligned.apk
unset KEYSTORE_PASSWORD
"$sdk/apksigner" verify --verbose --print-certs tv.apk | grep -Fx 'Signer #1 certificate SHA-256 digest: d4b04659d58c143443422061686ee829cc47744c27774d2c687f74c342a96a2a'
"$sdk/aapt" dump badging tv.apk > candidate-badging
grep -F "package: name='net.streamnova.tv.preview' versionCode='31' versionName='1.7.0-preview.2'" candidate-badging
grep '^leanback-launchable-activity:' candidate-badging
"$sdk/zipalign" -c 4 tv.apk
if [[ "${1:-}" == "--private" ]]; then
  openssl cms -encrypt -aes-256-cbc -binary -in tv.apk -outform DER -out signed-preview.cms "$delivery"
  sha256sum tv.apk
  exit 0
fi
gh release create v1.7.0-preview2 tv.apk --repo "$GITHUB_REPOSITORY" --target "$GITHUB_SHA" --prerelease --latest=false --title "StreamNova TV 1.7 Premium preview 2" --notes "StreamNova Preview for Android TV. Compact side navigation, cinematic Home, manual live previews, portrait movie and series libraries, richer episode browsing and remote-first search and settings. Installs separately from the regular app."
curl -fsSL --retry 4 "https://github.com/$GITHUB_REPOSITORY/releases/download/v1.7.0-preview2/tv.apk" -o public.apk
cmp tv.apk public.apk
