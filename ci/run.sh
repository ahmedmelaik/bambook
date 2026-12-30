mkdir -p shots; A=com.bambook.app; D=/data/data/$A
adb(){ timeout 45 adb "$@" || echo "FAILED($?): adb ${*:1:4}" >> shots/res.txt; }
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 10; adb logcat -c
shot(){ sleep ${2:-3}; adb exec-out screencap -p > shots/$1.png; [ -s shots/$1.png ] || { sleep 3; adb exec-out screencap -p > shots/$1.png; }; }
tap(){ timeout 60 python3 ci/tap.py "$@" | tee -a shots/res.txt; sleep 1; }
start(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 7; }
own(){ adb shell "chown \$(stat -c %u:%g $D/files) $1; restorecon -R $D"; }
pref(){ adb shell am force-stop $A; adb shell "sed -i -e '/name=\"$2\"/d' -e 's#</map>#<$3\n</map>#' $D/shared_prefs/$1.xml"; own $D/shared_prefs/$1.xml; }
page(){ pref reader themeId "string name=\"themeId\">$1</string>"; pref reader pageMode "string name=\"pageMode\">$2</string>"; }
open(){ adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/b1.epub -t application/epub+zip >/dev/null; sleep ${1:-18}; }
adb install new/Pickbook.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start
tap Start; tap Skip; tap "Start reading"
pref app lang 'string name="lang">AR</string>'
adb push b1.epub /data/local/tmp/; adb shell "cp /data/local/tmp/b1.epub $D/files/"; own $D/files/b1.epub
open 10; adb shell am force-stop $A
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 3
land(){ for i in 1 2 3; do adb shell cmd window user-rotation lock 1; sleep 3; adb shell dumpsys window displays | grep -q 'mCurrentRotation=ROTATION_90\|rotation 1' && break; done; }
land
case $1 in
a) page paper day; open; land; shot 01-paper-day; adb shell input tap 200 540; shot 02-next-page 2;;
b) page paper night; open; land; shot 05-paper-night; adb shell input tap 1200 540; shot 04-menu;;
c) page black day; open; land; shot 06-white;;
d) page black night; open; land; shot 07-black; adb shell cmd window user-rotation lock 0; shot 08-back-to-portrait 5;;
esac
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal|ANR in" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
