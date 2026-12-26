mkdir -p shots; A=com.bambook.app; D=/data/data/$A
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
shot(){ sleep ${2:-3}; adb exec-out screencap -p > shots/$1.png; }
tap(){ python3 ci/tap.py "$@" | tee -a shots/res.txt; }
adb install new/Pickbook.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 6
tap Start; sleep 1; tap Skip; sleep 1; tap "Start reading"; sleep 4
adb push t.pdf /data/local/tmp/t.pdf; adb shell "cp /data/local/tmp/t.pdf $D/files/t.pdf; chown \$(stat -c %u:%g $D/files) $D/files/t.pdf; restorecon $D/files/t.pdf"
adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/t.pdf -t application/pdf; shot 01-open 9
adb shell input swipe 540 1700 540 1000 800; shot 02-scrolled
adb shell "input tap 540 1200; input tap 540 1200"; shot 03-zoomed
adb shell "input tap 540 1200; input tap 540 1200"; sleep 2; adb shell input tap 540 1200; shot 04-buttons; adb shell input tap 540 1200; sleep 2
for i in 1 2 3 4 5 6; do adb shell input swipe 540 1900 540 300 200; sleep 0.7; done; shot 05-end
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; shot 06-landscape 6
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
