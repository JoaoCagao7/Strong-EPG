#!/usr/bin/env bash
set -euo pipefail
umask 077
sdk="$ANDROID_HOME/build-tools/35.0.0"
key=$(mktemp "$RUNNER_TEMP/candidate-key.XXXXXX")
trap 'rm -f "$key"' EXIT
printf '%s' "${KEYSTORE_B64:?}" | base64 -d > "$key"
unset KEYSTORE_B64
"$sdk/zipalign" -f 4 "$RUNNER_TEMP/production-unsigned.apk" "$RUNNER_TEMP/aligned-production.apk"
"$sdk/apksigner" sign --ks "$key" --ks-key-alias streamnova --ks-pass env:KEYSTORE_PASSWORD --out "$RUNNER_TEMP/production-v1.apk" "$RUNNER_TEMP/aligned-production.apk"
unset KEYSTORE_PASSWORD
bash scripts/verify-release.sh "$RUNNER_TEMP/production-v1.apk" 21 1.2.1
curl -fsSL --retry 3 "https://raw.githubusercontent.com/$GITHUB_REPOSITORY/11b02607db610e23e8d8e352716fde8cc005e4ad/updates/stable.json" -o "$RUNNER_TEMP/foundation-feed.json"
jq -e '.versionCode == 9' "$RUNNER_TEMP/foundation-feed.json"  >/dev/null
curl -fsSL --retry 3 "$(jq -r .apkUrl "$RUNNER_TEMP/foundation-feed.json")" -o "$RUNNER_TEMP/foundation.apk"
echo "$(jq -r .sha256 "$RUNNER_TEMP/foundation-feed.json")  $RUNNER_TEMP/foundation.apk" | sha256sum -c -
bash scripts/verify-release.sh "$RUNNER_TEMP/foundation.apk" 9 0.9.0

# Exercise the signed upgrade from the version currently offered to customers.
baseline=$(jq -r '.versionCode' updates/stable.json)
curl -fsSL --retry 3 "$(jq -r .apkUrl updates/stable.json)" -o "$RUNNER_TEMP/baseline.apk"
echo "$(jq -r .sha256 updates/stable.json)  $RUNNER_TEMP/baseline.apk" | sha256sum -c -
bash scripts/verify-release.sh "$RUNNER_TEMP/baseline.apk" "$baseline" "$(jq -r .version updates/stable.json)"
