#!/usr/bin/env bash
# Run from android/ with an emulator attached. Adds a second display the size of the Thor's bottom screen.
set -u
mkdir -p device-results
adb shell settings put global overlay_display_devices 1240x1080/420
sleep 5
adb logcat -c
./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --stacktrace; code=$?
# Shared build machines are sometimes slow enough to time a test out. A real failure fails twice.
if [ $code -ne 0 ]; then echo 'Trying once more'; ./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true; code=$?; fi
adb logcat -d > device-results/logcat.txt
cp -r app/build/outputs/androidTest-results device-results/ 2>/dev/null
adb pull /sdcard/Android/data/app.faqyeah.debug/files/shots device-results/ 2>/dev/null
if [ $code -ne 0 ]; then echo '--- crashes and page errors ---'; grep -E 'AndroidRuntime|FATAL|chromium.*(CONSOLE|FATAL)|Fatal signal|DEBUG   :|am_crash|Cmdline' device-results/logcat.txt | grep -v 'VM exiting' | tail -70; fi
if [ "${SHOTS:-}" = true ]; then   # a commit message containing [shots] prints small screenshots in the log
  python3 -m pip install -q --break-system-packages pillow
  python3 - <<'PY'
import base64, glob, io, os
from PIL import Image
for f in sorted(glob.glob('device-results/shots/*.png')):
    im = Image.open(f).convert('RGB'); im.thumbnail((620, 620)); b = io.BytesIO(); im.save(b, 'JPEG', quality=62); t = base64.b64encode(b.getvalue()).decode()
    print('SHOT', os.path.basename(f)); [print('S:' + t[i:i + 4000]) for i in range(0, len(t), 4000)]
PY
fi
exit $code
