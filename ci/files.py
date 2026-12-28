import zipfile
from reportlab.pdfgen import canvas
c = canvas.Canvas("links.pdf", pagesize=(420, 595))
for p in range(1, 9):
    c.bookmarkPage(f"p{p}"); c.setFont("Helvetica", 26); c.drawString(40, 520, f"PAGE {p}")
    c.setFont("Helvetica", 16)
    if p == 1:
        c.drawString(40, 460, "Web link"); c.linkURL("https://example.com/marked", (40, 455, 120, 478))
        c.drawString(40, 400, "Go to page 6"); c.linkAbsolute("x", "p6", (40, 395, 150, 418))
        c.drawString(40, 340, "Plain: www.example.org/plain")
    c.showPage()
c.save()
F = "<p>كان البحر هادئًا على غير عادته في تلك الليلة، والمنارة تدير ضوءها ببطء كأنها تعد الثواني.</p>"
z = zipfile.ZipFile("links.epub", "w"); z.writestr("mimetype", "application/epub+zip")
z.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
z.writestr("c.opf", '<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>كتاب الروابط</dc:title><dc:creator>سلمى</dc:creator><dc:language>ar</dc:language><dc:identifier id="i">x</dc:identifier></metadata><manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>')
H = '<html xmlns="http://www.w3.org/1999/xhtml" dir="rtl"><body>'
z.writestr("a.xhtml", H + '<p><a href="#far">رابط داخلي</a></p><p><a href="b.xhtml#there">الفصل التالي</a></p><p><a href="https://example.com/epub">موقع</a></p><p>www.example.org/written</p>' + F * 40 + '<h2 id="far">المكان البعيد</h2>' + F * 40 + "</body></html>")
z.writestr("b.xhtml", H + "<h1>الثاني</h1>" + F * 40 + '<h2 id="there">وصلنا هنا</h2>' + F * 20 + "</body></html>"); z.close()
