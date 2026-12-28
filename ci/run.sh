mkdir -p shots; A=com.bambook.app; D=/data/data/$A; R=shots/res.txt; touch shots/log.txt
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 40; adb logcat -c
shot(){ sleep ${2:-2}; adb exec-out screencap -p > shots/$1.png; }
say(){ echo "## $*" | tee -a $R; }
tap(){ python3 ci/tap.py "$@" 2>&1 | tail -1 | tee -a $R; sleep 2; }
start(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 6; }
outside(){ ID=$(adb shell "content query --uri content://media/external/file --projection _id:_display_name" | tr -d '\r' | grep "=$1$" | grep -oE "_id=[0-9]+" | cut -d= -f2 | tail -1); say "open $1 from outside, id $ID"
  adb shell "su shell am start -W -a android.intent.action.VIEW -d content://media/external/file/$ID -t application/pdf --grant-read-uri-permission -n $A/.MainActivity" 2>&1 | grep -iE "error|exception|denial" | tee -a $R; sleep 7; }
share(){ python3 ci/tap.py --find Share | grep -q OK || { adb shell input tap 540 1500; sleep 2; }; tap Share; shot $1 4
  say "shared copy:"; adb shell ls $D/cache/share | tee -a $R
  adb shell ls $D/cache/share | tr -d '\r' | while read f; do adb shell content gettype --uri content://$A.files/share/$f </dev/null 2>&1 | head -3 | tee -a $R; done
  adb shell input keyevent BACK; sleep 2; adb shell am force-stop $A; }
say "PUBLISHED VERSION"; adb install old/Pickbook.apk | tee -a $R; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start
tap Start; tap Skip; tap "Start reading"
for f in Reportpdf Plain; do adb push $f /sdcard/Download/ >/dev/null; done; adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null; sleep 3
outside Reportpdf; share 01-old-Reportpdf
say "NEW VERSION"; adb install -r new/Pickbook.apk | tee -a $R
outside Reportpdf; share 02-new-Reportpdf
outside Plain; share 03-new-Plain
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | head -60 >> shots/log.txt; exit 0
