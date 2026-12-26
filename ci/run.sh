mkdir -p shots; A=com.bambook.app; D=/data/data/$A
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
shot(){ sleep ${2:-3}; adb exec-out screencap -p > shots/$1.png; }
tap(){ python3 ci/tap.py "$@" | tee -a shots/res.txt; }
start(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 6; }
rec(){ adb shell screenrecord --size 540x1200 --bit-rate 3000000 --time-limit ${3:-12} /sdcard/$1.mp4 & sleep 2; tap "$2"; wait $!; sleep 1; adb pull -q /sdcard/$1.mp4 shots/$1.mp4; }
adb install new/Pickbook.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start
tap Start; sleep 1; tap Skip; sleep 1; tap "Start reading"; sleep 4
python3 ci/book.py; adb push t.epub /data/local/tmp/t.epub; adb shell "cp /data/local/tmp/t.epub $D/files/t.epub; chown \$(stat -c %u:%g $D/files) $D/files/t.epub; restorecon $D/files/t.epub"
adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/t.epub -t application/epub+zip; sleep 8
adb shell am force-stop $A; adb shell "sed -i -e 's#name=\"lang\">[A-Z]*<#name=\"lang\">AR<#' $D/shared_prefs/app.xml; restorecon -R $D/shared_prefs"; start
# The emulator draws slowly, so the ink runs slowly too.
adb shell settings put global animator_duration_scale 5
adb shell am force-stop $A; start; shot 01-colour
rec on "وضع الورق"; shot 02-paper 1
rec off "إعادة الألوان"; shot 03-colour 1
adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/t.epub -t application/epub+zip; sleep 8; adb shell input tap 540 1200; sleep 3
rec reader "وضع الورق"; shot 04-reader-paper 1
# Changed its mind while the ink runs, at normal speed.
adb shell settings put global animator_duration_scale 1; sleep 1
X=$(adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -o 'content-desc="إعادة الألوان"[^>]*bounds="[^"]*"' | grep -o '\[.*' | tr -c '0-9\n' ' ' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
echo "button $X" >> shots/res.txt
adb shell "input tap $X; sleep 0.3; input tap $X; sleep 0.3; input tap $X"; shot 05-three-taps-colour 5
adb shell "input tap $X; sleep 0.2; input tap $X; sleep 0.2; input tap $X"; shot 06-three-taps-paper 5
adb shell settings put global animator_duration_scale 0; adb shell am force-stop $A; start; shot 07-still-paper; tap "إعادة الألوان"; shot 08-no-animation-colour
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal|Paper|InkMap" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
