#!/usr/bin/env bash
# Starts an emulator of a foldable phone with Google Play, runs the given command and stops the emulator.
# With ANDROID_API=<level>, it is an ordinary phone with that version of Android.
# Usage: run-on-emulator.sh <command...>   (needs ANDROID_HOME and KVM)
set -euo pipefail

# In the image of 37.2, the NFC service stops and starts again every few seconds, which slows down the tests.
api="${ANDROID_API:-37.0}"
# Since 36.1, the names of the images have a minor version, like 37.0.
level="${api%.*}"
if [ "$level" -ge 28 ]; then flavor=google_apis_playstore; else flavor=google_apis; fi
image="system-images;android-$api;$flavor;x86_64"
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
adb="$ANDROID_HOME/platform-tools/adb"
# avdmanager and the emulator do not agree on the default place.
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"

yes | "$tools/sdkmanager" --install "$image" emulator platform-tools > /dev/null || true
echo no | "$tools/avdmanager" create avd --force --name acceptance --package "$image" --device pixel_7
# The avdmanager of the build machine does not know minor versions, and writes "target=android-0". The
# emulator then takes the image for a very old Android and leaves out graphics features that the image
# needs. Without them, the display service (surfaceflinger) crashes over and over.
# https://github.com/actions/runner-images/issues/14484
sed -i "s/^target=android-0\$/target=android-$api/" "$ANDROID_AVD_HOME/acceptance.ini"
# Displays and hinge of a Pixel 9 Pro Fold. The avdmanager of the build machine does not know it.
config="$ANDROID_AVD_HOME/acceptance.avd/config.ini"
# The emulator adds the cover display only for this device name.
foldable='hw.device.name=pixel_9_pro_fold
hw.lcd.width=2076
hw.lcd.height=2152
hw.lcd.density=390
hw.displayRegion.0.1.xOffset=0
hw.displayRegion.0.1.yOffset=0
hw.displayRegion.0.1.width=1080
hw.displayRegion.0.1.height=2424
hw.sensor.hinge=yes
hw.sensor.hinge.count=1
hw.sensor.hinge.type=1
hw.sensor.hinge.sub_type=1
hw.sensor.hinge.ranges=0-180
hw.sensor.hinge.defaults=180
hw.sensor.hinge.areas=1038-0-0-2152
hw.sensor.hinge.fold_to_displayRegion.0.1_at_posture=1
hw.sensor.hinge_angles_posture_definitions=0-30, 30-150, 150-180
hw.sensor.posture_list=1, 2, 3'
if [ "$level" -ge 36 ]; then
  grep -vFf <(sed 's/=.*/=/' <<< "$foldable") "$config" > "$config.new" || true
  echo "$foldable" >> "$config.new"
  mv "$config.new" "$config"
fi
# Create the key before the emulator starts. When both create one at the same moment, the emulator
# trusts the wrong key and stays "unauthorized".
[ -f "$HOME/.android/adbkey" ] || "$adb" keygen "$HOME/.android/adbkey"
"$adb" start-server
"$ANDROID_HOME/emulator/emulator" -avd acceptance -memory 4096 -cores 4 -no-window -no-audio \
  -no-boot-anim -no-snapshot -gpu swiftshader_indirect > emulator.log 2>&1 &
trap '"$adb" emu kill > /dev/null 2>&1 || true' EXIT

for _ in $(seq 150); do
  if ! kill -0 $! 2> /dev/null; then break; fi
  booted=$("$adb" shell getprop sys.boot_completed 2> /dev/null || true)
  if [ "$booted" = 1 ]; then break; fi
  sleep 2
done
if [ "${booted:-}" != 1 ]; then
  echo "The emulator did not start:"
  tail -50 emulator.log
  exit 1
fi
# The system can restart shortly after the first start.
sleep 20
"$adb" wait-for-device shell 'while ! service check package | grep -q ": found"; do sleep 2; done'
# At its first start, Android itself switches off a few apps that do not fit the device.
before=
for _ in 1 2 3 4 5 6; do
  now=$("$adb" shell pm list packages -d || true)
  if [ -n "$now" ] && [ "$now" = "$before" ]; then break; fi
  before=$now
  sleep 20
done
"$adb" logcat -b crash -d | tail -40
# Shortly after the start, a command can still fail for no lasting reason.
patiently() {
  for _ in 1 2 3 4 5; do
    if "$adb" "$@"; then return; fi
    echo "Failed, trying again: adb $*"
    sleep 5
  done
  return 1
}
# The tests fold the device through the emulator's console, which asks for this token.
patiently push "$HOME/.emulator_console_auth_token" /data/local/tmp/console-token
patiently shell chmod 644 /data/local/tmp/console-token
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
  patiently shell settings put global "$scale" 0
done
# On a slow machine a tap can take long enough to count as a long press.
patiently shell settings put secure long_press_timeout 5000
# The emulator's GPS can block Android 16 for good, and Android then restarts in the middle of a test.
[ "$level" -lt 30 ] || patiently shell cmd location set-location-enabled false
# Lets the tests show the same status bar in every screenshot.
patiently shell settings put global sysui_demo_allowed 1
patiently shell settings put secure notification_badging 0
# Lets the tests change the language of the device.
patiently shell settings put global hidden_api_policy 1
if ! "$@"; then
  echo "Why Android itself restarted, if it did:"
  timeout 30 "$adb" logcat -d -s Watchdog | tail -60 || true
  timeout 30 "$adb" shell dumpsys dropbox --print system_server_watchdog | head -150 || true
  echo "What crashed on the device:"
  timeout 30 "$adb" logcat -b crash -d | tail -60 || true
  exit 1
fi
