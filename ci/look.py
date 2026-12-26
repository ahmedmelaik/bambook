import base64, glob, io, textwrap
from PIL import Image, ImageChops
fs = sorted(glob.glob("shots/*.png")); th = []
for f in fs:
    im = Image.open(f).convert("RGB"); r, g, b = im.split()
    d = ImageChops.lighter(ImageChops.difference(r, g), ImageChops.difference(g, b))
    print("GREY", f, "max", d.getextrema()[1], "coloured", sum(d.histogram()[7:]), d.point(lambda v: 255 * (v > 6)).getbbox())
    th.append(im.resize((300, 667)))
W = Image.new("RGB", (6 * 300, (len(th) + 5) // 6 * 667))
for i, t in enumerate(th): W.paste(t, (i % 6 * 300, i // 6 * 667))
o = io.BytesIO(); W.save(o, "JPEG", quality=72)
for l in textwrap.wrap(base64.b64encode(o.getvalue()).decode(), 3000): print("IMG64 " + l)
for f in sorted(glob.glob("shots/*.mp4")):
    for l in textwrap.wrap(base64.b64encode(open(f, "rb").read()).decode(), 3000): print("MP4", f[6:-4], l)
print(open("shots/res.txt").read())
