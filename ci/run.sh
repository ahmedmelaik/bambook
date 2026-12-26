mkdir -p shots; A=com.bambook.app; D=/data/data/$A
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
shot(){ sleep ${2:-3}; adb exec-out screencap -p > shots/$1.png; }
tap(){ python3 ci/tap.py "$@" | tee -a shots/res.txt; sleep 1; }
start(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 6; }
adb install new/Pickbook.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start
tap Start; tap Skip; tap "Start reading"; shot 01-home-colour 5
tap "Paper mode"; shot 02-home-paper
tap menu; shot 03-menu-paper; tap "Settings & language"; shot 04-settings-paper
adb shell input keyevent BACK; sleep 2
python3 ci/book.py; adb push t.epub /data/local/tmp/t.epub; adb shell "cp /data/local/tmp/t.epub $D/files/t.epub; chown \$(stat -c %u:%g $D/files) $D/files/t.epub; restorecon $D/files/t.epub"
adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/t.epub -t application/epub+zip; shot 05-reader-paper 8
adb shell input tap 540 1200; shot 06-reader-buttons-paper; tap Text; shot 07-sheet-paper; adb shell input keyevent BACK; sleep 2
adb shell am force-stop $A; start; shot 08-restart-paper
adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/t.epub -t application/epub+zip; sleep 8; adb shell input tap 540 1200; sleep 2
tap "Back to colours"; shot 09-reader-colour; tap Text; shot 10-sheet-colour; adb shell input keyevent BACK
sleep 2; adb shell am force-stop $A; adb shell "sed -i -e 's#name=\"lang\">[A-Z]*<#name=\"lang\">AR<#' $D/shared_prefs/app.xml; restorecon -R $D/shared_prefs"; start; shot 10b-arabic-colour; tap "وضع الورق"; shot 10c-arabic-paper
adb install new/Store.apk; adb shell pm grant $A.store android.permission.POST_NOTIFICATIONS; adb shell am start -W -n $A.store/$A.MainActivity >/dev/null; sleep 6
tap Start; tap Skip; tap "Start reading"; shot 11-store-home 5; echo "store:" >> shots/res.txt; tap "Paper mode"
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
