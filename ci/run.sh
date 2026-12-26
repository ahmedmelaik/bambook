mkdir -p shots; A=com.bambook.app; D=/data/data/$A
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
shot(){ sleep ${2:-3}; adb exec-out screencap -p > shots/$1.png; }
tap(){ python3 ci/tap.py "$@" | tee -a shots/res.txt; }
book(){ adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/$1 -t $2; }
prefs(){ adb shell am force-stop $A; sleep 1; printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><boolean name="paged" value="%s" /></map>\n' $1 > r.xml
  adb push r.xml /data/local/tmp/r.xml; adb shell "cp /data/local/tmp/r.xml $D/shared_prefs/reader.xml; chown \$(stat -c %u:%g $D/files) $D/shared_prefs/reader.xml; restorecon $D/shared_prefs/reader.xml"; }
up(){ adb shell input swipe 540 1700 540 $1 800; }
adb install new/Pickbook.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 6
tap Start; sleep 1; tap Skip; sleep 1; tap "Start reading"; sleep 4
for f in t.epub t.cbz; do adb push $f /data/local/tmp/$f; adb shell "cp /data/local/tmp/$f $D/files/$f; chown \$(stat -c %u:%g $D/files) $D/files/$f; restorecon $D/files/$f"; done
adb shell settings put system accelerometer_rotation 0
prefs false; book t.epub application/epub+zip; shot 01-scroll-top 12
up 1000; shot 02-scroll-a; up 1055; shot 03-scroll-b; up 1130; shot 04-scroll-c
adb shell cmd uimode night yes; shot 05-scroll-night 6; adb shell cmd uimode night no; sleep 3
adb shell settings put system user_rotation 1; sleep 5; up 700; shot 06-scroll-landscape; adb shell settings put system user_rotation 0; sleep 3
prefs true; book t.epub application/epub+zip; shot 07-paged 10
adb shell settings put system user_rotation 1; shot 08-paged-landscape 6; adb shell settings put system user_rotation 0; sleep 3
adb shell am force-stop $A; book t.cbz application/x-cbz; shot 09-comic 10
adb shell "input tap 540 1200; input tap 540 1200"; sleep 2; adb shell input swipe 540 900 540 1300 500; shot 10-comic-zoom
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
