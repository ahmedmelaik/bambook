"""Six small Arabic books, and the SQL that gives them a reading history."""
import time, zipfile
B = [("حارس المنارة", "سلمى رشدي"), ("بيت الريح", "كريم نصّار"), ("آخر قطار", "هدى منصور"), ("أوراق الليل", "يوسف العدل"), ("باب البحر", "نادية فهمي"), ("حقل القمح", "عمر الشاذلي")]
N = ["الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس"]
for i, (t, a) in enumerate(B):
    z = zipfile.ZipFile(f"b{i}.epub", "w")
    z.writestr("mimetype", "application/epub+zip")
    z.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
    z.write(f"ci/covers/{i}.jpg", "cover.jpg")
    items = "".join(f'<item id="c{k}" href="c{k}.xhtml" media-type="application/xhtml+xml"/>' for k in range(6))
    z.writestr("c.opf", f'<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>{t}</dc:title><dc:creator>{a}</dc:creator><dc:language>ar</dc:language><dc:identifier id="i">x{i}</dc:identifier><meta name="cover" content="cov"/></metadata><manifest><item id="cov" href="cover.jpg" media-type="image/jpeg"/><item id="ncx" href="t.ncx" media-type="application/x-dtbncx+xml"/>{items}</manifest><spine toc="ncx">' + "".join(f'<itemref idref="c{k}"/>' for k in range(6)) + "</spine></package>")
    z.writestr("t.ncx", '<?xml version="1.0"?><ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><navMap>' + "".join(f'<navPoint id="n{k}" playOrder="{k+1}"><navLabel><text>الفصل {N[k]}</text></navLabel><content src="c{k}.xhtml"/></navPoint>' for k in range(6)) + "</navMap></ncx>")
    for k in range(6):
        z.writestr(f"c{k}.xhtml", f'<html xmlns="http://www.w3.org/1999/xhtml" dir="rtl"><body><h1>الفصل {N[k]}</h1>' + "<p>كان البحر هادئًا على غير عادته في تلك الليلة، والمنارة تدير ضوءها ببطء كأنها تعد الثواني.</p>" * 30 + "</body></html>")
    z.close()
now = int(time.time() * 1000); day = int(time.time() // 86400)
q = []
for (t, _), p, pos in zip(B, (.42, .18, .63, 0, .07, 1), ("3:0.5", "1:0.1", "3:0.8", "", "0:0.4", "5:1.0")):
    q.append(f"UPDATE books SET progress={p}, position='{pos}', favorite={int(p > .4)} WHERE title='{t}';")
q.append("INSERT INTO audiobooks(folderUri,title,author,narrator,description,genre,year,coverPath,addedAt,lastPlayedAt,currentTrack,positionMs,totalDurationMs,playbackSpeed,progress,series,finishedAt,boostDb) SELECT 'file:///x','أوراق الليل','يوسف العدل','','','','',coverPath,%d,%d,0,4920000,7800000,1.0,0.63,'',0,0 FROM books WHERE title='أوراق الليل';" % (now, now))
q.append("INSERT INTO highlights(bookId,chapter,start,\"end\",quote,color,note,label,progress,createdAt) SELECT id,3,0,60,'كان البحر هادئًا على غير عادته في تلك الليلة، والمنارة تدير ضوءها ببطء كأنها تعد الثواني.',0,'','الفصل الرابع',0.42,%d FROM books WHERE title='حارس المنارة';" % now)
q.append("DELETE FROM daily_time;")
for i, m in enumerate((34, 30, 41, 35, 31, 33, 20)): q.append(f"INSERT INTO daily_time VALUES({day - 6 + i},'read',{m * 60000});")
open("seed.sql", "w").write("\n".join(q))
