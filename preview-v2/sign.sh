#!/usr/bin/env bash
set -euo pipefail
sdk="$ANDROID_HOME/build-tools/35.0.0"
apk=StreamNovaTV/app/build/outputs/apk/release/app-release-unsigned.apk
"$sdk/aapt" dump badging "$apk" > "$RUNNER_TEMP/design-info"
grep -F "package: name='net.streamnova.tv.design' versionCode='20010' versionName='2.0.0-preview.7.1'" "$RUNNER_TEMP/design-info"
grep '^leanback-launchable-activity:' "$RUNNER_TEMP/design-info"
umask 077
key=$(mktemp "$RUNNER_TEMP/design.XXXXXX")
trap 'rm -f "$key"' EXIT
printf %s "$KEYSTORE_B64" | base64 -d > "$key"
unset KEYSTORE_B64
"$sdk/zipalign" -f 4 "$apk" "$RUNNER_TEMP/design-aligned.apk"
"$sdk/apksigner" sign --v4-signing-enabled false --ks "$key" --ks-key-alias streamnova --ks-pass env:KEYSTORE_PASSWORD --out "$RUNNER_TEMP/design.apk" "$RUNNER_TEMP/design-aligned.apk"
unset KEYSTORE_PASSWORD
"$sdk/apksigner" verify --verbose --print-certs "$RUNNER_TEMP/design.apk" | grep -Fx 'Signer #1 certificate SHA-256 digest: d4b04659d58c143443422061686ee829cc47744c27774d2c687f74c342a96a2a'
"$sdk/zipalign" -c 4 "$RUNNER_TEMP/design.apk"
openssl cms -encrypt -aes-256-cbc -binary -in "$RUNNER_TEMP/design.apk" -outform DER -out "$RUNNER_TEMP/design.cms" preview-v2/design.pem
sha256sum "$RUNNER_TEMP/design.apk"
