#!/usr/bin/env bash
# Only run in a disposable GitHub runner. Never replace a developer's connected device or AVD.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_OS:-}" == Linux ]] || exit 2
api=${1:?API level needed}
apk=${2:?APK file needed}
case "$api" in
  35|36) version=$api ;;
  37) version=37.0 ;;
  *) exit 2 ;;
esac
export ANDROID_AVD_HOME="$RUNNER_TEMP/avd-$api"
mkdir -p "$ANDROID_AVD_HOME"
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
image="system-images;android-$version;default;x86_64"
# The hosted VM already has a KVM node. Set ownership synchronously rather than
# racing udev and giving every process write access.
sudo udevadm settle --timeout=10
if [[ ! -c /dev/kvm ]]; then
  echo "This hosted runner has no KVM device"
  exit 1
fi
sudo chown "$(id -u):$(id -g)" /dev/kvm
sudo chmod 0600 /dev/kvm
ls -l /dev/kvm
echo "Starting Android $api with $image"
sdkmanager --install "platform-tools" "emulator" "$image" > "$RUNNER_TEMP/sdk.log" || { tail -c 1024 "$RUNNER_TEMP/sdk.log"; exit 1; }
printf 'no\n' | avdmanager create avd --name "qa$api" --package "$image"
config="$ANDROID_AVD_HOME/qa$api.avd/config.ini"
sed -i -E '/^(disk.dataPartition.size|hw.lcd.(height|width|density)|hw.keyboard|hw.ramSize) *=/d' "$config"
printf '%s\n' 'disk.dataPartition.size=3072M' 'hw.lcd.height=1600' 'hw.lcd.width=720' 'hw.lcd.density=320' 'hw.keyboard=yes' 'hw.ramSize=3072' >> "$config"
adb start-server
emulator -avd "qa$api" -port 5570 -no-window -no-snapshot -no-boot-anim -no-audio -no-metrics \
  -gpu swiftshader -cores 2 -partition-size 3072 -memory 3072 > "$RUNNER_TEMP/avd.log" 2>&1 &
emu=$!
trap 'kill "$emu" 2>/dev/null || true' EXIT
serial=emulator-5570
for _ in {1..120}; do
  if ! kill -0 "$emu" 2>/dev/null; then tail -50 "$RUNNER_TEMP/avd.log";exit 1;fi
  if [[ "$(adb -s "$serial" shell getprop sys.boot_completed 2>/dev/null || true)" == 1 ]]; then break;fi
  sleep 3
done
[[ "$(adb -s "$serial" shell getprop sys.boot_completed)" == 1 ]] || { tail -50 "$RUNNER_TEMP/avd.log";exit 1; }
adb -s "$serial" shell settings put system screen_off_timeout 1800000
adb -s "$serial" shell df -h /data
adb -s "$serial" shell wm size
adb -s "$serial" shell input keyevent 82
adb -s "$serial" shell wm dismiss-keyguard
for flag in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb -s "$serial" shell settings put global "$flag" 0
done
adb -s "$serial" shell am wait-for-broadcast-idle
adb -s "$serial" shell cmd role get-role-holders android.app.role.HOME
python3 -u scripts/android-smoke.py "$serial" "$apk" --api "$api"
