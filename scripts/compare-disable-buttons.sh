#!/usr/bin/env bash
# Runs DisableButtonTest on the running emulator and prints what it saw for each app.
set -uo pipefail

adb="$ANDROID_HOME/platform-tools/adb"
# The android-acceptance action lets apps use all of Android's hidden functions. Real devices do not.
"$adb" shell settings delete global hidden_api_policy
"$adb" shell logcat -G 16M
./gradlew :app:connectedFossDebugAndroidTest --console=plain \
  -Pandroid.testInstrumentationRunnerArguments.class=com.nagopy.android.aplin.domain.usecase.DisableButtonTest
result=$?
"$adb" logcat -d -s -v raw DisableButtonTest
grep Pkg.Revision "$ANDROID_HOME"/system-images/*/*/*/source.properties
exit $result
