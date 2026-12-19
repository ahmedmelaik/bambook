. ci/lib.sh
adb shell "sqlite3 $D/databases/bambook.db \"update books set uri='file://$D/files/seed/g.epub',title='EnglishBook',position='',progress=0 where id=2; update books set uri='file://$D/files/seed/p.pdf',title='RiverPDF',format='PDF',position='',progress=0 where id=3; update books set uri='file://$D/files/seed/d.epub',title='ArabicBook',lastOpenedAt=5,position='',progress=0 where id=1;\""; own
adb install -r new/Bambook.apk; start; sleep 3
open(){ adb shell am force-stop $A; start; lib; tap "بحث"; sleep 2; tap "ابحث بالعنوان أو المؤلف أو السلسلة"; sleep 1; adb shell input text "$1"; sleep 2; adb shell dumpsys input_method | grep -q "mInputShown=true" && back; adb shell input tap 875 1080; sleep 7; }
rd(){ for t in 1 2 3; do tap "اقرأ لي" | tee /tmp/t; grep -q TAP /tmp/t && break; adb shell input tap 540 1800; sleep 2; done; }
get(){ tap "تنزيل $1"; for i in $(seq 1 45); do sleep 4; adb shell "ls $D/files/voices/$2/done" 2>/dev/null | grep -q done && break; done; }
mark(){ adb shell log -t BamTest "== $1"; }
hold(){ adb shell input swipe $1 $2 $1 $2 900; sleep 2; }
txt(){ adb shell input text "$1"; sleep 1; }
open ArabicBook; adb shell input tap 540 1800; sleep 2; rd; sleep 2; tap "اختيار الصوت"; sleep 2; tap "شخصيات"; sleep 1; back; sleep 1; tap "إيقاف مؤقت"; tap "اختيار الصوت"; sleep 2
get "كريم • عربي" ar_JO-kareem-medium; get "دي • عربي، صوت نسائي" ar_JO-SA_dii-high
tap "شخصيات الكتاب"; sleep 5; shot 1-cast 0; tap "دي"; sleep 1; shot 2-cast-set 0; adb shell input swipe 540 1900 540 900 400; sleep 1; tap "كريم أعلى"; sleep 1; shot 3-cast-more 0; back; sleep 1; back; sleep 1; mark cast; tap "متابعة"; sleep 16; tap "مؤقت النوم"; sleep 1; tap "نهاية الفصل"; sleep 4; shot 4-reading 0
tap "إيقاف مؤقت"; tap "اختيار الصوت"; sleep 2; tap "شخصيات الكتاب"; sleep 4; tap "رجل"; sleep 1; shot 5-fix 0; back; sleep 1; back; mark fixed; tap "متابعة"; sleep 12
adb shell "run-as $A true" 2>/dev/null; adb shell "grep -o 'cast:[^<]*<\|name=\"cast[^/]*' $D/shared_prefs/reader.xml" >> shots/res.txt
adb logcat -d | grep -E "BamTest|UnsatisfiedLink" | cut -c1-260 | tail -200 > shots/voice.txt
open RiverPDF; adb shell input tap 540 1200; sleep 2; shot 6-pdf 0; tap "راحة القراءة"; sleep 2; shot 7-pdf-comfort 0
fin
