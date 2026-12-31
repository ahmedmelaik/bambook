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
adb push photo.jpg /sdcard/Pictures/photo.jpg
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/photo.jpg >/dev/null
adb shell content call --method scan_volume --uri content://media --arg external_primary >/dev/null
up(){ adb shell input swipe 540 1900 540 $1 700; sleep 2; }
down(){ adb shell input swipe 540 1000 540 2200 300; sleep 2; }
desc(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -oE '(text|content-desc)="[^"]+"' | tr '\n' ' ' | sed 's/^/SCREEN: /' >> shots/res.txt; echo >> shots/res.txt; }
open 14; adb shell input swipe 540 1100 540 1100 1200; shot 01-selected 2
tap مشاركة; shot 02-sheet 4; up 1200
tap "صورة من هاتفك"; shot 03-picker 5; desc
python3 ci/pick.py | tee -a shots/res.txt; sleep 6; down; shot 04-photo-plain; desc
case $1 in
a) up 700; shot 05-options; desc; tap مربع; shot 06-box-options; tap "لون الخلفية: أصفر"; shot 07-yellow; down; down; shot 08-box-yellow
   up 700; tap "شبه شفاف"; tap "لون النص: أحمر"; down; down; shot 09-red-on-yellow; tap "مشاركة الصورة"; shot 10-share 4;;
b) up 700; tap "خلف كل سطر"; down; down; shot 05-lines; up 700; tap "لون النص: أسود"; down; down; shot 06-lines-black
   up 1300; tap "علامة كبيرة"; down; shot 07-big; up 1300; tap "صفحة من الكتاب"; down; shot 08-page
   up 700; tap بلا; tap "لون النص: أصفر"; down; down; up 1300; tap "صورة من هاتفك"; down; shot 09-photo-yellow
   adb shell am force-stop $A; open 14; adb shell input swipe 540 1100 540 1100 1200; sleep 2; tap مشاركة; shot 10-remembered 4;;
esac
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal|ANR in" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
