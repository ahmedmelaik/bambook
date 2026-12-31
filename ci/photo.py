"""A busy test photo, stored on its side with an EXIF turn, so orientation is tested too."""
from PIL import Image, ImageDraw
import random
random.seed(4); W, H = 1500, 2000
im = Image.new("RGB", (W, H)); d = ImageDraw.Draw(im)
for y in range(H): d.line([(0, y), (W, y)], fill=(250 - y // 12, 200 - y // 16, 120 + y // 20))
for _ in range(160):
    x, y, r = random.randrange(W), random.randrange(500, H), random.randrange(20, 110)
    d.ellipse([x - r, y - r, x + r, y + r], fill=random.choice([(255, 255, 240), (30, 40, 60), (220, 90, 60), (240, 200, 90), (60, 120, 90)]))
d.ellipse([600, 150, 900, 450], fill=(255, 250, 210)); d.rectangle([0, 0, W, 40], fill=(255, 0, 0))
ex = Image.Exif(); ex[0x0112] = 6
im.rotate(90, expand=True).save("photo.jpg", quality=92, exif=ex)
