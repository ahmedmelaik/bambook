mkdir -p shots; A=com.bambook.app; D=/data/data/$A
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
shot(){ sleep ${2:-3}; adb exec-out screencap -p > shots/$1.png; }
tap(){ python3 ci/tap.py "$@" | tee -a shots/res.txt; sleep 1; }
start(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 7; }
own(){ adb shell "chown \$(stat -c %u:%g $D/files) $1; restorecon -R $D"; }
pref(){ adb shell am force-stop $A; adb shell "sed -i -e '/name=\"$1\"/d' -e 's#</map>#<$2</map>#' $D/shared_prefs/app.xml"; own $D/shared_prefs/app.xml; }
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
look SOFT light; shot 01-soft-day; adb shell input swipe 540 1900 540 900 500; shot 02-soft-day-down
adb shell input swipe 540 900 540 1900 500; sleep 1; adb shell input swipe 700 600 420 600 400; shot 03-swiped
tap صفحتي; shot 04-me-day; adb shell input swipe 540 1900 540 900 500; shot 05-me-day-down; tap المكتبة; shot 06-library; adb shell input swipe 540 1900 540 900 500; shot 07-library-down
look SOFT dark; shot 08-soft-night; tap صفحتي; shot 09-me-night
look AURORA light; shot 10-violet-day; look AURORA dark; shot 11-violet-night; tap صفحتي; shot 12-violet-me
look LOTUS light; shot 13-green-day; tap صفحتي; shot 14-green-me; look LOTUS dark; shot 15-green-night
look MATTE light; shot 16-matte-day; look MATTE dark; shot 17-matte-night
pref lang 'string name="lang">EN</string>'; look SOFT light; shot 18-english; tap "My page"; shot 19-english-me
tap Home; tap "Continue reading"; shot 20-reader 8
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
