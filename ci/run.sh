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
up(){ adb shell input swipe 540 2150 540 ${1:-1650} 700; sleep 2; }
sheet(){ open 14; adb shell input swipe 540 1100 540 1100 1200; sleep 2; adb shell input swipe 486 1145 150 1630 900; sleep 2; tap مشاركة; sleep 4; }
set1(){ pref reader $1 "string name=\"$1\">$2</string>"; }
sheet; shot 01-sheet; tap "صورة من هاتفك"; sleep 4
python3 ci/pick.py | tee -a shots/res.txt; sleep 6; shot 02-photo-plain
case $1 in
a) up; up; shot 03-options; tap "مربع تظليل"; shot 04-box; up; tap "لون الخلفية: أصفر"; shot 05-yellow; tap "شبه شفاف"; tap "لون النص: أحمر"; shot 06-red-solid
   tap "مشاركة الصورة"; shot 07-share 4; adb shell input keyevent BACK; sleep 1
   adb shell cmd window user-rotation lock 1; shot 08-land 5;;
b) set1 quotePlate LINES; sheet; shot 03-photo-lines; set1 quoteDesign PAGE; sheet; shot 04-page-lines
   set1 quoteDesign CLASSIC; set1 quotePlate BOX; set1 quotePlateDye cream; sheet; shot 05-classic-box; set1 quoteDesign COVER; sheet; shot 06-cover-box; set1 quoteDesign FRAME; set1 quoteInk yellow; sheet; shot 07-frame-box;;
esac
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal|ANR in" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
