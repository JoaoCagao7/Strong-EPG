#!/usr/bin/env bash
set -euo pipefail
sdk="$ANDROID_HOME/build-tools/35.0.0"
android="$ANDROID_HOME/platforms/android-36/android.jar"
source=preview-v1/instrumentation
out="$RUNNER_TEMP/guide-fixture"
mkdir -p "$out/classes"
javac -source 8 -target 8 -encoding UTF-8 -classpath "$android" -d "$out/classes" "$source/SeedGuide.java" "$source/QualityProbe.java"
"$sdk/d8" --lib "$android" --min-api 23 --output "$out" "$out"/classes/net/streamnova/fixture/*.class
"$sdk/aapt2" link --manifest "$source/AndroidManifest.xml" -I "$android" -o "$out/fixture.apk"
(cd "$out" && zip -q fixture.apk classes.dex)
"$sdk/zipalign" -f 4 "$out/fixture.apk" "$out/aligned.apk"
"$sdk/apksigner" sign --ks "$RUNNER_TEMP/preview-qa.p12" --ks-pass pass:android --out "$out/signed.apk" "$out/aligned.apk"
adb install "$out/signed.apk"
adb shell am instrument -w net.streamnova.fixture/.SeedGuide | grep -F 'fixture=ready'
