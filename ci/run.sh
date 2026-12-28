mkdir -p shots; A=com.bambook.app; D=/data/data/$A; R=shots/res.txt
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 40; adb logcat -c
shot(){ sleep ${2:-2}; adb exec-out screencap -p > shots/$1.png; }
say(){ echo "## $*" | tee -a $R; }
tap(){ python3 ci/tap.py "$@" 2>&1 | tail -1 | tee -a $R; sleep 2; }
start(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 6; }
db(){ adb shell "sqlite3 $D/databases/bambook.db \"$1\"" | tee -a $R; }
books(){ db "select id,title,guest,progress,position from books"; }
seen(){ adb logcat -d | grep -oE "START u0 \{act=android.intent.action.VIEW[^}]*" | grep -oE "dat=[^ ]*" | grep -v content: | tail -1 | sed "s/^/OPENED /" | tee -a $R; crash; }
crash(){ adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | head -40 >> shots/log.txt; adb logcat -c; }
at(){ adb shell input tap $1 $2; }
home(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 3; }
pref(){ adb shell am force-stop $A; adb shell "sed -i -e '/name=\"$1\"/d' -e 's#</map>#<$2\n</map>#' $D/shared_prefs/app.xml; chown \$(stat -c %u:%g $D/files) $D/shared_prefs/app.xml; restorecon -R $D"; }
outside(){ ID=$(adb shell "content query --uri content://media/external/file --projection _id:_display_name" | tr -d '\r' | grep "=$1$" | grep -oE "_id=[0-9]+" | cut -d= -f2 | tail -1); say "open $1 from outside, id $ID"
  adb shell "su shell am start -W -a android.intent.action.VIEW -d content://media/external/file/$ID -t $2 --grant-read-uri-permission -n $A/.MainActivity" 2>&1 | grep -iE "error|exception|denial" | tee -a $R; sleep ${3:-6}; }
say "install the published version"; adb install old/Pickbook.apk | tee -a $R; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start
tap Start; tap Skip; tap "Start reading"
for f in links.pdf links.epub kindle.azw3; do adb push $f /sdcard/Download/ >/dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/$f >/dev/null; done; adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null; sleep 3
adb push kindle.azw3 /data/local/tmp/before.azw3 >/dev/null; adb shell "cp /data/local/tmp/before.azw3 $D/files/before.azw3; chown \$(stat -c %u:%g $D/files) $D/files/before.azw3; restorecon -R $D"
adb shell am start -W -n $A/.MainActivity -a android.intent.action.VIEW -d file://$D/files/before.azw3 -t application/octet-stream >/dev/null; sleep 10
db "pragma user_version; select id,title from books"
say "update"; adb install -r new/Pickbook.apk | tee -a $R; pref lang 'string name="lang">AR</string>'; start; db "pragma user_version"; books
outside links.pdf application/pdf 4; shot 01-pdf-offer 0; books
say "web link"; tap "https://example.com/marked"; sleep 3; seen; home
say "written address"; tap "https://www.example.org/plain" "http://www.example.org/plain" "http://www.example.org/plain/"; sleep 3; seen; home
say "page link"; tap "صفحة 6"; shot 02-pdf-page6; adb shell input keyevent BACK; shot 03-pdf-back
sleep 8; shot 04-pdf-after-a-while; adb shell input tap 540 1500; shot 05-pdf-menu
adb shell input keyevent BACK; sleep 2; shot 06-home-without-it
outside links.pdf application/pdf 4; books; tap "إضافة إلى مكتبتي"; shot 07-added 0; books; adb shell input keyevent BACK; shot 08-home-with-it 3
outside links.pdf application/pdf 4; say "already in the library: no offer"; python3 ci/tap.py --find "إضافة إلى مكتبتي" | tee -a $R; adb shell input keyevent BACK; sleep 2
outside links.epub application/epub+zip 5; shot 09-epub-offer 0
sleep 3; python3 ci/tap.py --find "x"; grep -oE 'text="(رابط داخلي|موقع|www[^"]*)"[^>]*' /tmp/u.xml | grep -oE '(text|bounds|clickable)="[^"]*"' | tee -a $R
say "epub web"; at 980 492; sleep 4; seen; home
say "epub written"; at 760 614; sleep 4; seen; home
say "same file"; at 930 243; shot 10-epub-far 4; adb shell input keyevent BACK; shot 11-epub-back 4
say "other chapter"; at 920 367; shot 12-epub-next 5; adb shell input keyevent BACK; shot 13-epub-back 5
adb shell input tap 540 1200; shot 14-epub-menu; adb shell input keyevent BACK; sleep 2; books
say "kindle"; outside kindle.azw3 application/octet-stream 6; books; tap "Go to two"; shot 15-kindle-two 4
adb shell am force-stop $A; pref themeMode 'string name="themeMode">dark</string>'; outside links.epub application/epub+zip 9; shot 16-night 0
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | head -60 >> shots/log.txt; adb logcat -d | grep -iE "Permission Denial.*(media|bambook)" | tail -5 >> shots/log.txt; exit 0
