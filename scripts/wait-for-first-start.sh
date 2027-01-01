#!/usr/bin/env bash
# Waits until Android stops changing the list of apps that are switched off. At its first start, Android
# itself switches off a few apps that do not fit the device.
set -euo pipefail

before=
for _ in 1 2 3 4 5 6; do
  now=$(adb shell pm list packages -d || true)
  if [ -n "$now" ] && [ "$now" = "$before" ]; then break; fi
  before=$now
  sleep 20
done
