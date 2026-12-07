#!/usr/bin/env bash
# Run on a fresh, disposable GitHub Actions Android TV emulator.
set -euo pipefail
: "${GITHUB_ACTIONS:?CI runner required}" "${RUNNER_TEMP:?}"
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
image='system-images;android-30;android-tv;x86'
"$sdk/sdkmanager" 'emulator' 'platform-tools' "$image"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
sudo chmod 666 /dev/kvm
echo no | "$sdk/avdmanager" create avd -n streamnova-upgrade -k "$image" --force
"$ANDROID_HOME/emulator/emulator" @streamnova-upgrade -accel on -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > "$RUNNER_TEMP/emulator.log" 2>&1 &
emupid=$!
trap 'kill "$emupid" 2>/dev/null || true' EXIT
export ANDROID_SERIAL=emulator-5554
timeout 240 adb wait-for-device
timeout 240 bash -c 'until [[ "$(adb shell getprop sys.boot_completed | tr -d "\r")" == 1 ]]; do sleep 2; done'
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell wm size 1920x1080
adb shell wm density 180
if [[ -f "$RUNNER_TEMP/previous-feed.json" ]]; then
  prev="$RUNNER_TEMP/previous-feed.json"
  curl -fsSL --proto '=https' --proto-redir '=https' "$(jq -r .apkUrl "$prev")" -o "$RUNNER_TEMP/previous.apk"
  echo "$(jq -r .sha256 "$prev")  $RUNNER_TEMP/previous.apk" | sha256sum -c -
  bash scripts/verify-release.sh "$RUNNER_TEMP/previous.apk" "$(jq -r .versionCode "$prev")" "$(jq -r .version "$prev")"
fi
adb install "$RUNNER_TEMP/previous.apk"
adb shell appops set net.streamnova.tv REQUEST_INSTALL_PACKAGES allow
# The TV SDK image provides adb root for an isolated synthetic preferences fixture.
adb root
adb wait-for-device
test "$(adb shell id -u | tr -d '\r')" = 0
pkg=net.streamnova.tv
prefs="/data/user/0/$pkg/shared_prefs"
owner=$(adb shell stat -c %u "/data/user/0/$pkg" | tr -d '\r')
adb shell mkdir -p "$prefs"
echo '<map><string name="account_upgrade_fixture">{"names":{"7":"My sports"},"starred":["7"]}</string></map>' > "$RUNNER_TEMP/category_customizations.xml"
adb push "$RUNNER_TEMP/category_customizations.xml" "$prefs/category_customizations.xml"
adb shell chown -R "$owner:$owner" "$prefs"
adb shell chmod 770 "$prefs"
adb shell chmod 660 "$prefs/category_customizations.xml"
adb shell restorecon -R "$prefs"

python3 scripts/test-update-ui.py "$STREAMNOVA_VERSION_CODE"
adb pull "$prefs/category_customizations.xml" "$RUNNER_TEMP/retained.xml"
cmp "$RUNNER_TEMP/category_customizations.xml" "$RUNNER_TEMP/retained.xml"
test "$owner" = "$(adb shell stat -c %u "/data/user/0/$pkg" | tr -d '\r')"
installed=$(adb shell pm path "$pkg" | tr -d '\r' | sed -n 's/^package://p')
adb pull "$installed" "$RUNNER_TEMP/installed.apk"
cmp "$RUNNER_TEMP/downloaded.apk" "$RUNNER_TEMP/installed.apk"
echo "TV emulator installed the public release through the app updater and retained the category preferences and app UID."
