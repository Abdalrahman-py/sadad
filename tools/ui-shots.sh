#!/usr/bin/env bash
# Installs the debug APK on the running emulator, opens the app and saves screenshots to shots/.
# ui-screenshots.yml runs it inside the emulator step; it signs in to nothing yet, so the
# screenshots show the first screen a new install sees.
set -euo pipefail

pkg=com.sadad.app.debug
mkdir -p shots

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n "$pkg/com.sadad.app.MainActivity"
sleep 5
adb exec-out screencap -p > shots/01-launch.png

adb shell cmd uimode night yes
sleep 3
adb exec-out screencap -p > shots/02-launch-dark.png
