#!/usr/bin/env bash
# Run from android/ with an emulator attached. Adds a second display the size of the Thor's bottom screen.
set -u
mkdir -p device-results
adb shell settings put global overlay_display_devices 1240x1080/420
sleep 5
adb logcat -c
./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --stacktrace; code=$?
adb logcat -d > device-results/logcat.txt
cp -r app/build/outputs/androidTest-results device-results/ 2>/dev/null
adb pull /sdcard/Android/data/app.faqyeah.debug/files/shots device-results/ 2>/dev/null
if [ $code -ne 0 ]; then echo '--- crashes and page errors ---'; grep -E 'AndroidRuntime|FATAL|chromium.*(CONSOLE|FATAL)|Fatal signal|DEBUG   :|am_crash|Cmdline' device-results/logcat.txt | grep -v 'VM exiting' | tail -70; fi
if [ "${SHOTS:-}" = true ]; then for f in device-results/shots/*.png; do echo "SHOT $(basename "$f")"; convert "$f" -resize 620x620 -quality 62 jpg:- | base64 -w 4000 | sed 's/^/S:/'; done; fi
exit $code
