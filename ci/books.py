import io, zipfile
from PIL import Image, ImageDraw
z = zipfile.ZipFile("t.cbz", "w")
for n in range(3):
    im = Image.new("RGB", (900, 2400), "white"); d = ImageDraw.Draw(im); d.rectangle((3, 3, 896, 2396), outline=(200, 0, 0), width=8)
    for y in range(20, 2380, 40): d.text((30, y), f"comic {n + 1} line {y} " * 6, fill="black", font_size=24)
    o = io.BytesIO(); im.save(o, "PNG"); z.writestr(f"{n}.png", o.getvalue())
z.close()
z = zipfile.ZipFile("t.epub", "w"); z.writestr("mimetype", "application/epub+zip")
z.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
z.writestr("c.opf", '<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="i">tt</dc:identifier><dc:title>Clock test</dc:title><dc:language>en</dc:language></metadata><manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/></spine></package>')
z.writestr("a.xhtml", '<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title>One</title></head><body><h1>One</h1>' + "".join(f"<p>Line {i} the moon was bright over the sea and the wind was low among the trees as he walked home.</p>" for i in range(80)) + "</body></html>")
z.close()
