set -x; mkdir -p shots; A=com.bambook.app; D=/data/data/$A; Y=2200
adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 20; adb logcat -c
shot(){ sleep ${2:-2}; adb exec-out screencap -p > shots/$1.png; }
cat > /tmp/tap.py <<'P'
import sys,re,subprocess,html
subprocess.run('rm -f /tmp/u.xml; adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb pull -q /sdcard/u.xml /tmp/u.xml',shell=True)
x=html.unescape(open('/tmp/u.xml',encoding='utf8').read())
for want in sys.argv[1:]:
    m=[b for t,d,b in re.findall(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="([^"]*)"',x) if want.lower() in (t.strip().lower(),d.strip().lower())]
    if m:
        a,b,c,e=map(int,re.findall(r'\d+',m[0])); subprocess.run(f'adb shell input tap {(a+c)//2} {(b+e)//2}',shell=True); print('TAP',want); sys.exit()
print('NOT FOUND',sys.argv[1:])
P
tap(){ python3 /tmp/tap.py "$@"; }
start(){ adb shell am start -W -n $A/.MainActivity; sleep 5; }
aud(){ adb shell input tap 220 $Y; sleep 2; }
st(){ sleep ${2:-4}; echo "$1: $(adb shell dumpsys media_session | grep -m1 -o 'state=PlaybackState {state=[A-Z_]*[(]*[0-9]*[)]*, position=[0-9]*')" | tee -a shots/res.txt; }

pause(){ adb shell input keyevent 127; sleep 2; }
db(){ sleep 2; echo "== $1" | tee -a shots/res.txt; adb shell "sqlite3 $D/databases/bambook.db 'select id,title,author,series,seriesIndex,currentTrack,positionMs,coverPath is not null,(select count(*) from audio_tracks t where t.bookId=a.id) from audiobooks a order by series,seriesIndex,title'" | tee -a shots/res.txt; }
pickdir(){ tap "اختيار فولدر"; sleep 4; tap Audiobooks; sleep 2; }
usethis(){ tap "use this folder"; sleep 2; tap allow; sleep 3; }
apply(){ tap "$1"; sleep 1; shot $2 0; tap "تطبيق"; sleep 5; }
adb shell settings put global hide_error_dialogs 1; sleep 20; adb shell input keyevent 3; sleep 5; tap "Wait"; tap "Close app"; adb install old/Bambook.apk; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; start; tap "ابدأ"; sleep 2; tap "تخطي"; sleep 2; tap "ابدأ القراءة" > /tmp/t; cat /tmp/t; sleep 5; grep -q TAP /tmp/t || { shot 0-stuck 0; echo STUCK > shots/res.txt; exit 0; }; adb shell am force-stop $A
adb push seed $D/files/seed; adb push seed /data/local/tmp/seed; adb shell "sqlite3 $D/databases/bambook.db < /data/local/tmp/seed/seed.sql"
cat > /tmp/n.sql <<'S'
update books set series='',seriesIndex=null,author='',coverPath=null;
update books set title='احمد خالد توفيق - اسطورة وحش البحيره_pdf',series='سلسلتي',seriesIndex=9 where id=1;
update books set title='Pride and Prejudice' where id=2;
update books set title='The Final Empire',author='Brandon Sanderson' where id=3;
update books set title='Harry Potter and the Chamber of Secrets',series='مجموعتي',seriesIndex=5 where id=4;
update books set title='قصة الحضارة (7)' where id=5;
update books set title='scan_0042 xyzzy' where id=6; update books set title='يوتوبيا' where id=8; update books set title='عزازيل',author='يوسف زيدان' where id=9;
update books set title='Dune',author='Frank Herbert',coverPath='/data/data/com.bambook.app/files/seed/covers/3.jpg' where id=7;
update books set author='د. أحمد خالد توفيق' where id=1; update books set author='احمد خالد توفيق' where id=8; update books set author='أحمد خالد توفيق' where id=5; update books set author='Brandon Sanderson' where id=4; delete from books where id>9; update audiobooks set author='نجيب محفوظ' where id=2; delete from audiobooks where id>3; update audiobooks set series='',seriesIndex=null;
update audiobooks set title='The Hobbit',author='',coverPath=null where id=1;
S
adb push /tmp/n.sql /data/local/tmp/n.sql; adb shell "sqlite3 $D/databases/bambook.db < /data/local/tmp/n.sql; U=\$(stat -c %u $D); chown -R \$U:\$U $D/files $D/databases; restorecon -R $D"
db(){ sleep 1; echo "== $1" | tee -a shots/res.txt; adb shell "sqlite3 $D/databases/bambook.db 'select id,title,author,genre,year,length(description),series,seriesIndex,coverPath is not null,progress from books; select id,title,author,genre,year,length(description),series,seriesIndex,coverPath is not null from audiobooks'" | tee -a shots/res.txt; }
sed "s/input tap {(a+c)\/\/2} {(b+e)\/\/2}/input swipe {(a+c)\/\/2} {(b+e)\/\/2} {(a+c)\/\/2} {(b+e)\/\/2} 900/" /tmp/tap.py > /tmp/long.py; long(){ python3 /tmp/long.py "$@"; sleep 1; }
q(){ sleep 1; echo "== $1" >> shots/res.txt; adb shell "sqlite3 $D/databases/bambook.db '$2'" >> shots/res.txt; }
own(){ adb shell "U=\$(stat -c %u $D); chown -R \$U:\$U $D/files $D/databases; restorecon -R $D"; }
back(){ adb shell input keyevent BACK; sleep 1; }
lib(){ adb shell input tap 540 $Y; sleep 2; }
up(){ adb shell input swipe 540 ${1:-1700} 540 ${2:-600} 400; sleep 1; }
fin(){ adb logcat -d | grep -E "FATAL EXCEPTION|Fatal signal" -A12 | head -60 > shots/log.txt; exit 0; }
