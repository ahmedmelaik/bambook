mkdir -p shots; A=com.bambook.app.store; D=/data/data/$A
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
shot(){ sleep ${2:-3}; adb exec-out screencap -p > shots/$1.png; }
tap(){ python3 ci/tap.py "$@" | tee -a shots/res.txt; }
start(){ adb shell am start -W -n $A/com.bambook.app.MainActivity >/dev/null; sleep 6; }
rec(){ adb shell screenrecord --size 540x1200 --bit-rate 3000000 --time-limit ${3:-30} /sdcard/$1.mp4 & sleep 2; tap "$2"; wait $!; sleep 1; adb pull -q /sdcard/$1.mp4 shots/$1.mp4; }
adb install new/Store.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start
tap Start; sleep 1; tap Skip; sleep 1; tap "Start reading"; sleep 4
python3 ci/book.py; adb push t.epub /data/local/tmp/t.epub; adb shell "cp /data/local/tmp/t.epub $D/files/t.epub; chown \$(stat -c %u:%g $D/files) $D/files/t.epub; restorecon $D/files/t.epub"
adb shell am start -W -n $A/com.bambook.app.MainActivity -a android.intent.action.VIEW -d file://$D/files/t.epub -t application/epub+zip; sleep 8
adb shell am force-stop $A; adb shell "sed -i -e 's#name=\"lang\">[A-Z]*<#name=\"lang\">AR<#' $D/shared_prefs/app.xml; restorecon -R $D/shared_prefs"; start
# The emulator draws slowly, so the ink runs slowly too.
adb shell settings put global animator_duration_scale 7
adb shell am force-stop $A; start; shot 01-colour
rec on "وضع الورق"; shot 02-paper 1
adb shell am start -W -n $A/com.bambook.app.MainActivity -a android.intent.action.VIEW -d file://$D/files/t.epub -t application/epub+zip; sleep 8; adb shell input tap 540 1200; shot 02b-reader-paper; adb shell input keyevent BACK; sleep 3
rec off "إعادة الألوان"; shot 03-colour 1
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal|Paper|InkMap" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
