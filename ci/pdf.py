from PIL import Image, ImageDraw
ps = []
for n in range(6):
    im = Image.new("RGB", (1000, 1414), "white"); d = ImageDraw.Draw(im)
    d.rectangle((3, 3, 996, 1410), outline=(200, 0, 0), width=6)
    for y in range(20, 1400, 40): d.text((30, y), f"page {n + 1} line {y} " * 7, fill="black", font_size=22)
    ps.append(im)
ps[0].save("t.pdf", save_all=True, append_images=ps[1:])
