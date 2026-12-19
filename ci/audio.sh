pip install pillow reportlab >/dev/null; python3 ci/seed.py; mkdir -p shots
python3 - <<'P'
from reportlab.pdfgen import canvas
c=canvas.Canvas('seed/p.pdf',pagesize=(400,600))
for i in range(5):
    c.setFont('Helvetica',16)
    for k in range(12): c.drawString(30,550-k*30,f'Page {i+1} line {k+1}: the quiet river flows.')
    if i==3: c.drawString(30,100,'Hidden treasure here.')
    c.showPage()
c.save()
import zipfile
z=zipfile.ZipFile('seed/e.epub','w');z.writestr('mimetype','application/epub+zip')
z.writestr('META-INF/container.xml','<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
z.writestr('c.opf','<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>English Book</dc:title><dc:language>en</dc:language><dc:identifier id="i">2</dc:identifier></metadata><manifest>'+''.join(f'<item id="c{k}" href="c{k}.xhtml" media-type="application/xhtml+xml"/>' for k in range(3))+'</manifest><spine>'+''.join(f'<itemref idref="c{k}"/>' for k in range(3))+'</spine></package>')
for k in range(3): z.writestr(f'c{k}.xhtml',f'<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title>Part {k+1}</title></head><body><h1>Part {k+1}</h1><p>Short one.</p><p>The sea was calm. Nobody spoke for a while, and the lamp went on turning. {"A golden needle lay there. " if k==2 else ""}</p>'+('<p>The harbour slept under a thin fog and the boats moved gently. </p>'*(40 if k else 0))+'</body></html>')
z.close()
P
