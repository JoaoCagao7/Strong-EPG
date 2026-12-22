#!/usr/bin/env bash
# Run on a fresh, disposable GitHub Actions Android TV emulator.
set -euo pipefail
: "${GITHUB_ACTIONS:?CI runner required}" "${RUNNER_TEMP:?}"
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
image='system-images;android-36;android-tv;x86_64'
if [[ "${PIE_UPDATER:-false}" == true || "${ROUTE_TV:-false}" == true ]]; then image='system-images;android-28;android-tv;x86'; fi
"$sdk/sdkmanager" 'emulator' 'platform-tools' "$image"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
sudo chmod 666 /dev/kvm
export ANDROID_AVD_HOME="$RUNNER_TEMP/streamnova-avds-${PIE_UPDATER:-false}-${ROUTE_TV:-false}"
mkdir -p "$ANDROID_AVD_HOME"
echo no | "$sdk/avdmanager" create avd -n streamnova-upgrade -k "$image" --force
emulator="$ANDROID_HOME/emulator/emulator"
"$emulator" -list-avds | grep -Fx streamnova-upgrade
export ANDROID_SERIAL=emulator-5554
adb start-server
"$emulator" -accel-check
df -h "$HOME"
"$emulator" @streamnova-upgrade -port 5554 -accel on -memory 2048 -cores 2 \
  -no-window -no-audio -no-boot-anim -no-snapshot -gpu software -feature -Vulkan \
  > "$RUNNER_TEMP/emulator.log" 2>&1 &
emupid=$!
finish() {
  local status=$?
  if (( status != 0 )); then
    tail -60 "$RUNNER_TEMP/emulator.log"
    adb devices
  fi
  kill "$emupid" 2>/dev/null || true
}
trap finish EXIT
for ((i=0; i<180; i++)); do
  kill -0 "$emupid" 2>/dev/null || { echo "Emulator exited during boot"; exit 1; }
  boot=$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  [[ "$boot" == 1 ]] && break
  sleep 2
done
test "$boot" = 1
# Android TV can reconnect ADB after reporting boot completion. Retry
# only idempotent display setup, never the installation or UI assertions.
prepare_display() {
  timeout 10 adb wait-for-device &&
    timeout 10 adb shell input keyevent KEYCODE_WAKEUP &&
    timeout 10 adb shell wm dismiss-keyguard &&
    timeout 10 adb shell wm size 1920x1080 &&
    timeout 10 adb shell wm density 180
}
for attempt in {1..5}; do
  if prepare_display; then break; fi
  if (( attempt == 5 )); then exit 1; fi
  sleep 2
done
if [[ "${ROUTE_TV:-false}" == true ]]; then
  bash preview-v1/tests/route-tv/run.sh
  if [[ "${PLAYBACK_CHECK:-false}" == true ]]; then
    bash preview-v1/tests/playback/check.sh
  fi
  exit 0
fi
if [[ "${PREVIEW_QA:-false}" == true ]]; then
  bash preview-v1/test-preview.sh
  exit 0
fi
if [[ "${PIE_UPDATER:-false}" == true ]]; then
  test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 28
  curl -fsSL --retry 4 "https://github.com/$GITHUB_REPOSITORY/releases/download/streamnova-tv-v1.7.0/StreamNovaTV-v1.7.0.apk" -o "$RUNNER_TEMP/pie-original.apk"
  echo "689d80fb7955e194f5119ef4218fa9dfc64747981af0b05ef58812f5727a1c18  $RUNNER_TEMP/pie-original.apk" | sha256sum -c -
  adb install "$RUNNER_TEMP/pie-original.apk"
  owner=$(adb shell pm list packages -U net.streamnova.tv)
  adb shell appops set net.streamnova.tv REQUEST_INSTALL_PACKAGES allow
  PYTHONPATH=scripts python3 - <<'PYTEST'
from tv_fixture import start,visible
start()
visible("Download & install",click=True)
visible("Update package identity or signature does not match this app.")
print("Reproduced the customer error on Android TV 9 with public 1.7.0.")
PYTEST
  adb install -r "$RUNNER_TEMP/pie-fixed.apk"
  adb shell am force-stop net.streamnova.tv
  python3 scripts/test-update-ui.py 33 1.7.1
  test "$owner" = "$(adb shell pm list packages -U net.streamnova.tv)"
  installed=$(adb shell pm path net.streamnova.tv | tr -d '\r' | sed -n 's/^package://p')
  adb pull "$installed" "$RUNNER_TEMP/pie-installed.apk"
  echo "61cd2711c46625e7548127c371962bc7f0a8105f63f326b7e2bc3e9f6b80ef71  $RUNNER_TEMP/pie-installed.apk" | sha256sum -c -
  echo "Fixed Android 9 updater installed the public APK in place."
  exit 0
fi
if [[ -f "$RUNNER_TEMP/previous-feed.json" ]]; then
  prev="$RUNNER_TEMP/previous-feed.json"
  curl -fsSL --proto '=https' --proto-redir '=https' "$(jq -r .apkUrl "$prev")" -o "$RUNNER_TEMP/previous.apk"
  echo "$(jq -r .sha256 "$prev")  $RUNNER_TEMP/previous.apk" | sha256sum -c -
  bash scripts/verify-release.sh "$RUNNER_TEMP/previous.apk" "$(jq -r .versionCode "$prev")" "$(jq -r .version "$prev")"
fi
adb install "$RUNNER_TEMP/previous.apk"
adb shell appops set net.streamnova.tv REQUEST_INSTALL_PACKAGES allow
pkg=net.streamnova.tv
app_uid() { adb shell pm list packages -U "$pkg" | tr -d '\r'; }
owner=$(app_uid)
[[ "$owner" =~ uid:[0-9]+ ]]
adb reverse tcp:18888 tcp:18888
python3 scripts/test-update-ui.py "$STREAMNOVA_VERSION_CODE" "$STREAMNOVA_VERSION"
test "$owner" = "$(app_uid)"
installed=$(adb shell pm path "$pkg" | tr -d '\r' | sed -n 's/^package://p')
adb pull "$installed" "$RUNNER_TEMP/installed.apk"
cmp "$RUNNER_TEMP/downloaded.apk" "$RUNNER_TEMP/installed.apk"
echo "TV emulator installed the public release through the app updater and retained the category preferences and app UID."

if [[ -f "$RUNNER_TEMP/preview-unsigned.apk" ]]; then
  bash preview-v1/test-preview.sh
fi
if [[ "${PUBLISH:-false}" == true ]]; then
  curl -fsSL --retry 5 --retry-all-errors --proto '=https' --proto-redir '=https' "https://github.com/$GITHUB_REPOSITORY/releases/latest/download/tv.apk" -o "$RUNNER_TEMP/latest-client.apk"
  cmp "$RUNNER_TEMP/downloaded.apk" "$RUNNER_TEMP/latest-client.apk"
  echo "Downloader latest link returned the verified APK."
fi
