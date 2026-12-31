#!/usr/bin/env bash
# Run on a fresh, disposable GitHub Actions Android TV emulator.
set -euo pipefail
: "${GITHUB_ACTIONS:?CI runner required}" "${RUNNER_TEMP:?}"
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
image='system-images;android-28;android-tv;x86'
if [[ "${PIE_UPDATER:-false}" == true || "${ROUTE_TV:-false}" == true ]]; then image='system-images;android-28;android-tv;x86'; fi
"$sdk/sdkmanager" 'emulator' 'platform-tools' "$image"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
sudo chmod 666 /dev/kvm
export ANDROID_AVD_HOME="$RUNNER_TEMP/streamnova-avds-${PIE_UPDATER:-false}-${ROUTE_TV:-false}"
mkdir -p "$ANDROID_AVD_HOME"
echo no | "$sdk/avdmanager" create avd -n streamnova-upgrade -k "$image" --force
cat >> "$ANDROID_AVD_HOME/streamnova-upgrade.avd/config.ini" <<'EOF'
hw.lcd.width=1920
hw.lcd.height=1080
hw.lcd.density=320
hw.initialOrientation=landscape
hw.keyboard=yes
showDeviceFrame=no
EOF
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

bash preview-v2/upgrade9.sh
adb install StreamNovaTV/app/build/outputs/apk/debug/app-debug.apk
adb reverse tcp:18888 tcp:18888
adb shell settings put secure show_ime_with_hard_keyboard 0
sleep 4
prepare_display
adb shell wm size
adb shell wm density
adb shell dumpsys display |grep 'DisplayInfo' |head -c 2400 || true
mkdir -p "$RUNNER_TEMP/screens"
PYTHONPATH=scripts python3 -u preview-v2/smoke.py
