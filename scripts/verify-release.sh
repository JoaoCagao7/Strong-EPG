#!/usr/bin/env bash
# Usage: verify-release.sh APK VERSION_CODE VERSION_NAME
set -euo pipefail
apk=$1
sdk="${ANDROID_HOME:?}/build-tools/35.0.0"
expected_cert=d4b04659d58c143443422061686ee829cc47744c27774d2c687f74c342a96a2a

"$sdk/zipalign" -c 4 "$apk"
certs=$("$sdk/apksigner" verify --verbose --print-certs "$apk")
printf '%s\n' "$certs"
test "$(sed -nE 's/^Signer #[0-9]+ certificate SHA-256 digest: //p' <<< "$certs")" = "$expected_cert"
badging=$("$sdk/aapt" dump badging "$apk")
package=$(sed -n "s/^package: name='\([^']*\)' versionCode='\([^']*\)' versionName='\([^']*\)'.*/\1 \2 \3/p" <<< "$badging")
test "$package" = "net.streamnova.tv $2 $3"
grep -q "^leanback-launchable-activity:" <<< "$badging"
if grep -q '^application-debuggable' <<< "$badging"; then exit 1; fi
echo "Verified $package and TV launcher"
