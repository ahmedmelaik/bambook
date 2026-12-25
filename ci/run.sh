mkdir -p shots; A=com.bambook.app; D=/data/data/$A
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
shot(){ sleep ${2:-2}; adb exec-out screencap -p > shots/$1.png; }
tap(){ python3 ci/tap.py "$@" | tee -a shots/res.txt; sleep 1; }
start(){ adb shell am start -W -n $A/.MainActivity >/dev/null; sleep 6; }
say(){ python3 - "$1" "$2" <<'P'
import sys
c, w = sys.argv[1:]
print(w if c == "en" else dict(l.rstrip("\n").split("\t", 1) for l in open(f"app/src/main/assets/i18n/{c}.txt", encoding="utf8") if "\t" in l)[w])
P
}
low(){ for i in 1 2 3 4 5; do adb shell input swipe 540 1700 540 500 250; sleep 0.6; done; }
lang(){ adb shell am force-stop $A; adb shell "sed -i 's#name=\"lang\">[A-Z]*<#name=\"lang\">$1<#' $D/shared_prefs/app.xml; restorecon -R $D/shared_prefs"; start; }
about(){ tap menu; tap "$(say $1 'Settings & language')"; sleep 2; low; tap "$(say $1 'About Pickbook')"; sleep 2; }

# A new install, on the phone's own settings.
adb install new/Pickbook.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start
shot en-1; tap Deutsch; shot de-1; tap English; tap Start; shot en-2; tap Next; shot en-3; tap Next; shot en-4; tap Next; shot en-5; tap Next; shot en-6; tap "Start reading"; shot en-home 5
adb shell cat $D/shared_prefs/app.xml >> shots/res.txt
about en; shot en-about
for p in "What's new" "Privacy policy" "Terms of use" "Open-source licences" "Sources and credits"; do tap "$p"; shot "en-about-${p%% *}"; adb shell input keyevent BACK; sleep 1; done
for l in fr es de pt tr id ru hi ur fa; do U=$(echo $l | tr a-z A-Z); lang $U; shot $l-home; about $l; shot $l-about; tap "$(say $l 'Privacy policy')"; shot $l-privacy; done
# The night look, and the first run in three scripts.
adb shell cmd uimode night yes; lang EN; shot en-night-home; about en; shot en-night-about; adb shell cmd uimode night no
for l in FR FA HI; do c=$(echo $l | tr A-Z a-z); adb shell pm clear $A; start; tap "$(grep -o "$l(\"$c\", \"[^\"]*" app/src/main/java/com/bambook/app/ui/i18n/Strings.kt | sed 's/.*"//')"; shot $c-1; tap "$(say $c Start)"; for i in 2 3 4 5; do shot $c-$i; tap "$(say $c Next)"; done; shot $c-6; done
# An update over the released app, which was in Arabic.
adb uninstall $A; adb install old/Pickbook.apk; start; tap "ابدأ"; tap "تخطي"; tap "ابدأ القراءة"; sleep 3; adb install -r new/Pickbook.apk; start; shot update-home
# The edition for the store.
adb install new/Store.apk; adb shell am start -W -n $A.store/$A.MainActivity >/dev/null; shot store-1 6
adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A14 | grep -v UiAutomation | head -60 > shots/log.txt; exit 0
