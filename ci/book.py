import zipfile
z=zipfile.ZipFile("t.epub","w")
z.writestr("mimetype","application/epub+zip")
z.writestr("META-INF/container.xml",'<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
z.writestr("c.opf",'<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Colours</dc:title><dc:language>en</dc:language><dc:identifier id="i">x</dc:identifier></metadata><manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/></spine></package>')
z.writestr("a.xhtml",'<html xmlns="http://www.w3.org/1999/xhtml"><body><h1 style="color:#d00">Red heading</h1><p style="background:#08f">Blue block</p>'+'<p>The sea was calm that night and the lighthouse turned its beam slowly over it.</p>'*60+'</body></html>')
z.close()
