import os,zipfile,wave,colorsys
from PIL import Image,ImageDraw
os.makedirs('seed/covers',exist_ok=True)
P='/data/data/com.bambook.app/files/seed'
T=['بيت الريح','أوراق الليل','حارس المنارة','آخر قطار','باب البحر','حقل القمح','ظل القمر','سماء بعيدة','طريق الجبل','نافذة الفجر']
for i in range(10):
    c=tuple(int(255*x) for x in colorsys.hsv_to_rgb(i/10,.55,.42)); d=tuple(int(255*x) for x in colorsys.hsv_to_rgb((i/10+.1)%1,.5,.9))
    im=Image.new('RGB',(400,590),c);g=ImageDraw.Draw(im);g.ellipse((110,200,290,380),fill=d);g.rectangle((0,470,400,590),fill=d);im.save(f'seed/covers/{i}.jpg')
par='<p>'+'كان البحر هادي على غير عادته في الليلة دي، والمنارة بتلف ضوءها ببطء كأنها بتعد الثواني. '*5+'</p>'
z=zipfile.ZipFile('seed/b.epub','w');z.writestr('mimetype','application/epub+zip')
z.writestr('META-INF/container.xml','<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
z.writestr('c.opf','<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>حارس المنارة</dc:title><dc:language>ar</dc:language><dc:identifier id="i">1</dc:identifier></metadata><manifest>'+''.join(f'<item id="c{k}" href="c{k}.xhtml" media-type="application/xhtml+xml"/>' for k in range(3))+'<item id="n" href="t.ncx" media-type="application/x-dtbncx+xml"/></manifest><spine toc="n" page-progression-direction="rtl">'+''.join(f'<itemref idref="c{k}"/>' for k in range(3))+'</spine></package>')
z.writestr('t.ncx','<?xml version="1.0"?><ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><navMap>'+''.join(f'<navPoint id="p{k}" playOrder="{k+1}"><navLabel><text>الفصل {k+1}</text></navLabel><content src="c{k}.xhtml"/></navPoint>' for k in range(3))+'</navMap></ncx>')
for k in range(3): z.writestr(f'c{k}.xhtml',f'<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml" dir="rtl"><head><title>الفصل {k+1}</title></head><body><h1>الفصل {k+1}</h1>{par*10}</body></html>')
z.close()
w=wave.open('seed/a.wav','w');w.setnchannels(1);w.setsampwidth(1);w.setframerate(8000);w.writeframes(b'\x80'*8000*300);w.close()
q=[];now=1765000000000
for i in range(10):
    ser=("'سلسلة المرايا',%d"%(i+1)) if i<4 else "'',NULL"; pr=[.21,.64,.02,1,0,0,0,0,.4,0][i]
    q.append(f"INSERT INTO books(uri,fileName,title,author,format,coverPath,sizeBytes,addedAt,lastOpenedAt,progress,position,favorite,series,seriesIndex) VALUES('file://{P}/b.epub?{i}','b{i}.epub','{T[i]}','اسم المؤلف','EPUB','{P}/covers/{i}.jpg',1,{now+i},{now+100-i if pr else 0},{pr},'',{int(i==1)},{ser});")
q.append(f"UPDATE books SET uri='file://{P}/b.epub' WHERE title='{T[0]}';")
for i in range(6):
    pr=[1,.35,0,0,.3,0][i]
    q.append(f"INSERT INTO audiobooks(id,folderUri,title,author,narrator,description,genre,year,coverPath,addedAt,lastPlayedAt,currentTrack,positionMs,totalDurationMs,playbackSpeed,progress) VALUES({i+1},'x{i}','{T[9-i]}','اسم المؤلف','الراوي','','','','{P}/covers/{9-i}.jpg',{now+i},{now+i if pr else 0},0,0,{(i+5)*3600000},1.0,{pr});")
    for k in range(3): q.append(f"INSERT INTO audio_tracks(bookId,uri,title,trackIndex,durationMs) VALUES({i+1},'file://{P}/a.wav','الفصل {k+1}',{k},300000);")
open('seed/seed.sql','w').write('\n'.join(q))
open('seed/series.sql','w').write("UPDATE audiobooks SET series='حكايات الميناء',seriesIndex=id WHERE id<=3;")
def book(name,title,lang,html):
    z=zipfile.ZipFile('seed/'+name,'w');z.writestr('mimetype','application/epub+zip')
    z.writestr('META-INF/container.xml','<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
    z.writestr('c.opf',f'<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>{title}</dc:title><dc:language>{lang}</dc:language><dc:identifier id="i">{name}</dc:identifier></metadata><manifest><item id="c0" href="c0.xhtml" media-type="application/xhtml+xml"/></manifest><spine page-progression-direction="{"rtl" if lang=="ar" else "ltr"}"><itemref idref="c0"/></spine></package>')
    z.writestr('c0.xhtml',f'<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml" dir="{"rtl" if lang=="ar" else "ltr"}"><head><title>1</title></head><body>{html*8}</body></html>'); z.close()
book('d.epub','حوار','ar','<p>جلس سالم قرب النافذة. دخلت ليلى مسرعة وقالت: «لماذا تأخرت كل هذا الوقت؟» ابتسم سالم، ثم أجاب: «كان الطريق مغلقا.»</p><p>نظرت إليه طويلا.</p>')
book('g.epub','Talk','en','<p>Sam sat by the window. “Why are you so late?” she asked. Sam smiled and said: “The road was closed.”</p><p>She did not believe him.</p>')
