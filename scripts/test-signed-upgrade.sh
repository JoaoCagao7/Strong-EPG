#!/usr/bin/env bash
# Run on a fresh, disposable GitHub Actions Android TV emulator.
set -euo pipefail
: "${GITHUB_ACTIONS:?CI runner required}" "${RUNNER_TEMP:?}"
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
image='system-images;android-36;android-tv;x86_64'
"$sdk/sdkmanager" 'emulator' 'platform-tools' "$image"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
sudo chmod 666 /dev/kvm
export ANDROID_AVD_HOME="$RUNNER_TEMP/streamnova-avds"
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
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell wm size 1920x1080
adb shell wm density 180
if [[ "${PREVIEW_QA:-false}" == true ]]; then
  bash preview-v1/test-preview.sh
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
