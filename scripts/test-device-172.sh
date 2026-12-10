#!/usr/bin/env bash
# Run on a fresh, disposable GitHub Actions Android TV emulator.
set -euo pipefail
: "${GITHUB_ACTIONS:?CI runner required}" "${RUNNER_TEMP:?}"
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
image="${DEVICE_IMAGE:?}"
yes | "$sdk/sdkmanager" --licenses >/dev/null || true
"$sdk/sdkmanager" 'emulator' 'platform-tools' "$image"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
sudo chmod 666 /dev/kvm
export ANDROID_AVD_HOME="$RUNNER_TEMP/streamnova-avds-${PIE_UPDATER:-false}"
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
adb shell wm dismiss-keyguard || true
adb shell wm size 1920x1080
adb shell wm density 180

release="https://github.com/$GITHUB_REPOSITORY/releases/download/streamnova-tv-v"
curl -fsSL --retry 4 "${release}1.7.1/tv.apk" -o "$RUNNER_TEMP/previous.apk"
echo "61cd2711c46625e7548127c371962bc7f0a8105f63f326b7e2bc3e9f6b80ef71  $RUNNER_TEMP/previous.apk" | sha256sum -c -
adb install "$RUNNER_TEMP/previous.apk"
adb shell am start -W -n net.streamnova.tv/.MainActivity
PYTHONPATH=scripts python3 -c 'from tv_fixture import visible;visible("Username","Password","Welcome back","Download & install")' || { adb logcat -b crash -d | tail -70; exit 1; }
adb shell am force-stop net.streamnova.tv
for i in {1..100}; do
  if curl -fsSL --max-time 30 "${release}1.7.2/tv.apk" -o "$RUNNER_TEMP/downloaded.apk"; then break; fi
  sleep 12
done
test -s "$RUNNER_TEMP/downloaded.apk"
python3 scripts/test-device-172.py
installed=$(adb shell pm path net.streamnova.tv | tr -d '\r' | sed -n 's/^package://p')
adb pull "$installed" "$RUNNER_TEMP/installed.apk"
cmp "$RUNNER_TEMP/downloaded.apk" "$RUNNER_TEMP/installed.apk"
