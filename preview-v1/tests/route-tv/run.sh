#!/usr/bin/env bash
set -euo pipefail
src=preview-v1/tests/route-tv
out="$RUNNER_TEMP/route-fixture"
sdk="$ANDROID_HOME/build-tools/35.0.0"
android="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p "$out/classes"
javac -source 8 -target 8 -classpath "$android" -d "$out/classes" preview-v1/{ProviderRoute,DeviceRoute}.java "$src"/*.java
"$sdk/d8" --lib "$android" --min-api 23 --output "$out" "$out"/classes/net/streamnova/tv/*.class
"$sdk/aapt2" link --manifest "$src/AndroidManifest.xml" -I "$android" -o "$out/check.apk"
(cd "$out" && zip -q check.apk classes.dex)
"$sdk/zipalign" -f 4 "$out/check.apk" "$out/aligned.apk"
keytool -genkeypair -noprompt -alias routecheck -keyalg RSA -keysize 2048 -validity 2 \
  -keystore "$out/fixture.p12" -storetype PKCS12 -storepass android -keypass android -dname "CN=Disposable Route Test"
"$sdk/apksigner" sign --ks "$out/fixture.p12" --ks-pass pass:android --out "$out/signed.apk" "$out/aligned.apk"
adb install "$out/signed.apk"
adb shell appops set net.streamnova.routecheck ACTIVATE_VPN allow
adb shell am instrument -w net.streamnova.routecheck/net.streamnova.tv.RouteProbe | tee "$out/result"
grep -F 'routing=passed' "$out/result"
# Seed the account through the public foundation build's editable server field.
foundation=$(curl -fsSL --retry 4 "https://raw.githubusercontent.com/$GITHUB_REPOSITORY/11b02607db610e23e8d8e352716fde8cc005e4ad/updates/stable.json")
curl -fsSL --retry 4 "$(jq -r .apkUrl <<< "$foundation")" -o "$out/foundation.apk"
echo "$(jq -r .sha256 <<< "$foundation")  $out/foundation.apk" | sha256sum -c -
curl -fsSL --retry 4 "$(jq -r .apkUrl updates/stable.json)" -o "$out/baseline.apk"
echo "$(jq -r .sha256 updates/stable.json)  $out/baseline.apk" | sha256sum -c -
adb install "$out/foundation.apk"
adb reverse tcp:18888 tcp:18888
if [[ "${PREVIEW_QA:-false}" == true ]]; then
  MEASURE_BASELINE=true STREAMNOVA_VERSION_CODE=$(jq -r .versionCode updates/stable.json) PYTHONPATH=scripts python3 -u "$src/navigation.py"
  adb uninstall net.streamnova.tv
  adb install "$out/foundation.apk"
fi
PYTHONPATH=scripts python3 "$src/navigation.py"
