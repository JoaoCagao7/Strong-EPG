#!/usr/bin/env bash
# Disposable release-ID rehearsal. Never sign or publish a production update.
set -euo pipefail
: "${GITHUB_ACTIONS:?}" "${RUNNER_TEMP:?}"
[[ "$ANDROID_SERIAL" == emulator-* && "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
work=$(mktemp -d "$RUNNER_TEMP/upgrade9-XXXXXX")
trap 'rm -rf "$work"' EXIT
sdk="$ANDROID_HOME/build-tools/35.0.0"
android="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p "$work/unit"
javac -encoding UTF-8 -d "$work/unit" preview-v1/{PerformancePolicy,GridPolicy,Maintenance}.java preview-v1/tests/{PerformanceTest,MaintenanceTest}.java
for check in PerformanceTest MaintenanceTest; do java -cp "$work/unit" net.streamnova.tv."$check"; done
# Install the actual private build alongside the historical app for the whole rehearsal.
adb install "$RUNNER_TEMP/design.apk"
adb shell pm path net.streamnova.tv.design | grep -F 'package:'
# All downloaded copies must match both the historic feed and the app signer.
prior() {
  local version=$1 code=$2 digest=$3
  curl -fsSL --retry 3 --max-time 80 "https://github.com/JoaoCagao7/Strong-EPG/releases/download/streamnova-tv-v$version/StreamNovaTV-v$version.apk" -o "$work/original-$code.apk"
  echo "$digest  $work/original-$code.apk" | sha256sum -c -
  "$sdk/apksigner" verify --print-certs "$work/original-$code.apk" > "$work/cert"
  grep -Fxq 'Signer #1 certificate SHA-256 digest: d4b04659d58c143443422061686ee829cc47744c27774d2c687f74c342a96a2a' "$work/cert"
  "$sdk/aapt" dump badging "$work/original-$code.apk" > "$work/info"
  grep -Fq "package: name='net.streamnova.tv' versionCode='$code' versionName='$version'" "$work/info"
  echo "Verified published baseline $version"
}
prior 1.9.0 48 46725cf2caabdfa0373503302ca1dc753cecba6a4410b463b2f4c123f62ba139
prior 1.9.1 49 d517994ab092fa195c4e5fbb261caa345a436374d8db491986b6fa012aabd523
prior 1.9.2 50 e5ed17fa9db57c1f97f8501556217608f746db3617c5c993949e8721beeb4a94
# Temporary key lets a test Instrumentation run against the two versions.
key="$work/qa.p12"
keytool -genkeypair -keystore "$key" -storetype PKCS12 -storepass android -keypass android -alias rcqa -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Disposable upgrade rehearsal" >/dev/null
qa_sign(){
  "$sdk/apksigner" sign --v4-signing-enabled false --ks "$key" --ks-pass pass:android --out "$2" "$1"
}
mkdir -p "$work/app" "$work/classes"
cp -R StreamNovaTV/app/src StreamNovaTV/app/build.gradle "$work/app/"
cp StreamNovaTV/{build.gradle,gradle.properties,settings.gradle} "$work/"
sed -i -e "s/applicationId 'net.streamnova.tv.design'/applicationId 'net.streamnova.tv'/" -e 's/versionCode 20014/versionCode 51/' "$work/app/build.gradle"
gradle --offline --no-daemon -p "$work" :app:assembleRelease > "$work/build.log" || { tail -45 "$work/build.log"; exit 1; }
"$sdk/zipalign" -f 4 "$work/app/build/outputs/apk/release/app-release-unsigned.apk" "$work/aligned.apk"
qa_sign "$work/aligned.apk" "$work/rc.apk"
"$sdk/aapt" dump badging "$work/rc.apk" > "$work/info"
grep -Fq "package: name='net.streamnova.tv' versionCode='51' versionName='2.0.0-preview.9'" "$work/info"
cp preview-v2/UpgradeProbe.txt "$work/UpgradeProbe.java"
cat > "$work/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="net.streamnova.rcqa">
    <uses-sdk android:minSdkVersion="23" android:targetSdkVersion="35" />
    <application android:label="Upgrade QA" />
    <instrumentation android:name=".UpgradeProbe" android:targetPackage="net.streamnova.tv" />
</manifest>
XML
javac -source 8 -target 8 -classpath "$android" -d "$work/classes" "$work/UpgradeProbe.java"
"$sdk/d8" --lib "$android" --min-api 23 --output "$work" "$work"/classes/net/streamnova/rcqa/*.class
"$sdk/aapt2" link --manifest "$work/AndroidManifest.xml" -I "$android" -o "$work/probe.apk"
(cd "$work" && zip -q probe.apk classes.dex)
"$sdk/zipalign" -f 4 "$work/probe.apk" "$work/probe-aligned.apk"
qa_sign "$work/probe-aligned.apk" "$work/test.apk"
adb install "$work/test.apk"
probe(){
  adb shell am instrument -w -e from "$1" -e action "$2" net.streamnova.rcqa/.UpgradeProbe > "$work/probe.log"
  if ! grep -Fq 'fixture=passed' "$work/probe.log"; then
    cat "$work/probe.log"
    adb logcat -d -s UpgradeQA:E AndroidRuntime:E | tail -40
    exit 1
  fi
}
reject(){
  if adb install -r "$1" > "$work/rejection.log" 2>&1; then echo "Unexpected install"; exit 1; fi
  grep -Fq "$2" "$work/rejection.log" || { cat "$work/rejection.log"; exit 1; }
  echo "Rejected $2"
}
for code in 48 49 50; do
  rm -f "$work/prior.apk"
  qa_sign "$work/original-$code.apk" "$work/prior.apk"
  adb install "$work/prior.apk"
  probe "$code" seed
  reject "$work/original-50.apk" INSTALL_FAILED_UPDATE_INCOMPATIBLE
  probe "$code" unchanged
  adb install -r "$work/rc.apk"
  reject "$work/prior.apk" INSTALL_FAILED_VERSION_DOWNGRADE
  probe "$code" upgrade
  echo "Upgrade rehearsal from $code passed with retained sign-in, settings, history, favourites and setup state"
  if [[ "$code" -ge 49 ]]; then echo "Profile isolation, secondary snapshot, merge and disconnect passed for $code"; fi
  adb uninstall net.streamnova.tv
done
adb uninstall net.streamnova.rcqa
adb shell pm path net.streamnova.tv.design | grep -F 'package:'
adb uninstall net.streamnova.tv.design
