mkdir -p shots; A=com.bambook.app; D=/data/data/$A
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
shot(){ sleep ${2:-3}; adb exec-out screencap -p > shots/$1.png; }
tap(){ python3 ci/tap.py "$@" | tee -a shots/res.txt; sleep 1; }
start(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 7; }
own(){ adb shell "chown \$(stat -c %u:%g $D/files) $1; restorecon -R $D"; }
pref(){ adb shell am force-stop $A; adb shell "sed -i -e '/name=\"$1\"/d' -e 's#</map>#<$2\n</map>#' $D/shared_prefs/app.xml"; own $D/shared_prefs/app.xml; }
look(){ pref style "string name=\"style\">$1</string>"; pref themeMode "string name=\"themeMode\">$2</string>"; start; }
adb install new/Pickbook.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start
tap Start; tap Skip; tap "Start reading"; shot 00-empty-en
pref lang 'string name="lang">AR</string>'; pref goalMin 'int name="goalMin" value="30" />'
for i in 5 4 3 2 1 0; do adb push b$i.epub /data/local/tmp/; adb shell "cp /data/local/tmp/b$i.epub $D/files/"; own $D/files/b$i.epub
  adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/b$i.epub -t application/epub+zip >/dev/null; sleep 9; done
adb shell am force-stop $A; adb push seed.sql /data/local/tmp/seed.sql
adb shell "sqlite3 $D/databases/bambook.db < /data/local/tmp/seed.sql; sqlite3 $D/databases/bambook.db 'select id,title,progress,coverPath from books'; ls -la $D/databases; cat $D/shared_prefs/pace.xml" | tee -a shots/res.txt
ID=$(adb shell "sqlite3 $D/databases/bambook.db \"select id from books where title='حارس المنارة'\"" | tr -d '\r')
printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><long name="t%s" value="5650000" /><float name="g%s" value="0.42" /><string name="c%s">الفصل الرابع</string></map>\n' $ID $ID $ID > pace.xml
adb push pace.xml /data/local/tmp/pace.xml; adb shell "cp /data/local/tmp/pace.xml $D/shared_prefs/pace.xml"; own "$D/shared_prefs/pace.xml $D/databases/*"
H(){ adb shell input swipe $1 600 $2 600 $3; }
look SOFT light; shot 01-start 5; H 700 420 400; shot 02-drag-left; H 420 700 400; shot 03-drag-back; H 420 700 400; shot 04-drag-right; H 800 200 120; shot 05-fling; adb shell 'input motionevent DOWN 700 600; for x in 680 640 600 570 550; do input motionevent MOVE $x 600; done'; shot 05b-held 1; adb shell input motionevent UP 550 600; shot 05c-let-go
adb shell input tap 250 600; shot 06-tap-side
adb shell input swipe 540 1900 540 1300 600; shot 06b-home-down
tap المكتبة; adb shell input swipe 540 1900 540 1100 500; shot 07-library
look SOFT dark; shot 08-soft-night; tap صفحتي; shot 09-me-night
look AURORA dark; shot 10-violet-night; tap صفحتي; shot 11-violet-me; look LOTUS dark; shot 12-green-night; look MATTE dark; shot 13-matte-night
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 3
look SOFT light; shot 20-land-home; adb shell input swipe 1800 800 1800 300 500; shot 21-land-home-down; adb shell input swipe 1800 300 1800 900 500
tap صفحتي; shot 22-land-me; tap المكتبة; shot 23-land-library; tap صوتيات; shot 24-land-audio; tap "أوراق الليل"; shot 25-land-player
adb shell input keyevent BACK; sleep 1; tap صفحتي; tap "كل الإحصائيات"; shot 26-land-stats; adb shell input keyevent BACK; sleep 1; tap الإعدادات; shot 27-land-settings; adb shell input keyevent BACK
sleep 1; tap المكتبة; tap "بيت الريح"; shot 28-land-book; tap "متابعة القراءة"; shot 29-land-reader 8; adb shell input tap 1200 540; shot 30-land-reader-buttons
look LOTUS dark; shot 31-land-green-night
adb shell pm clear $A >/dev/null; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start; adb shell settings put system user_rotation 0; sleep 2; adb shell settings put system user_rotation 1; sleep 2; shot 32-land-welcome; tap Start; shot 33-land-welcome2; adb shell settings put system user_rotation 0
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
