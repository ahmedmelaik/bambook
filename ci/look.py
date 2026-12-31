import base64, glob, io, textwrap
from PIL import Image
print(open("shots/res.txt").read())
for f in sorted(glob.glob("shots/*.png")):
    try: im = Image.open(f).convert("RGB")
    except Exception as e: print("BAD", f, e); continue
    im = im.resize((540, im.height * 540 // im.width) if im.height > im.width else (1400, im.height * 1400 // im.width), Image.LANCZOS)
    o = io.BytesIO(); im.save(o, "JPEG", quality=80)
    for l in textwrap.wrap(base64.b64encode(o.getvalue()).decode(), 3000): print("IMG64", f[6:-4], l)
