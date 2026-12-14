"""Generates every PNG used by the mod. Run: python3 tools/make_textures.py"""
import random, os
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'chargeloader', 'textures')
random.seed(11)

STEEL = (96, 103, 114); STEEL_D = (58, 63, 72); STEEL_L = (138, 146, 158)
BRASS = (196, 150, 60); BRASS_L = (236, 200, 108); BRASS_D = (128, 90, 34)
HOLE = (34, 30, 28)

def n(c, a=5):
    return tuple(max(0, min(255, v + random.randint(-a, a))) for v in c)

def fill(img, box, col, noise=5):
    x0, y0, x1, y1 = box
    for y in range(y0, y1):
        for x in range(x0, x1):
            img.putpixel((x, y), n(col, noise) + (255,))

def bevel(img, box, light, dark):
    x0, y0, x1, y1 = box
    for x in range(x0, x1):
        img.putpixel((x, y0), light + (255,)); img.putpixel((x, y1 - 1), dark + (255,))
    for y in range(y0, y1):
        img.putpixel((x0, y), light + (255,)); img.putpixel((x1 - 1, y), dark + (255,))

def rivet(img, x, y, col=BRASS_L, shade=BRASS_D):
    img.putpixel((x, y), col + (255,))
    if x + 1 < img.width: img.putpixel((x + 1, y), shade + (255,))
    if y + 1 < img.height: img.putpixel((x, y + 1), shade + (255,))

def side():
    im = Image.new('RGBA', (16, 16)); fill(im, (0, 0, 16, 16), STEEL)
    bevel(im, (0, 0, 16, 16), STEEL_D, STEEL_D)
    bevel(im, (1, 1, 15, 15), STEEL_L, STEEL_D)
    for p in ((2, 2), (12, 2), (2, 12), (12, 12)): rivet(im, *p)
    # embossed cartridge icon
    fill(im, (6, 6, 10, 12), BRASS, 4)               # body
    for x in range(6, 10): im.putpixel((x, 6), BRASS_L + (255,))
    for y in range(6, 12): im.putpixel((9, y), BRASS_D + (255,))
    fill(im, (7, 4, 9, 6), BRASS_D, 3)               # tip
    im.putpixel((7, 4), BRASS + (255,))
    fill(im, (5, 12, 11, 13), BRASS_D, 3)            # base rim
    return im

def end():
    im = Image.new('RGBA', (16, 16)); fill(im, (0, 0, 16, 16), BRASS)
    bevel(im, (0, 0, 16, 16), BRASS_D, BRASS_D)
    bevel(im, (1, 1, 15, 15), BRASS_L, BRASS_D)
    for p in ((2, 2), (12, 2), (2, 12), (12, 12)): rivet(im, *p, col=STEEL_L, shade=STEEL_D)
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            if d <= 3.3: im.putpixel((x, y), HOLE + (255,))
            elif d <= 4.6: im.putpixel((x, y), (BRASS_D if (x + y) % 2 else BRASS_L) + (255,))
    return im

def band():
    im = Image.new('RGBA', (16, 16)); fill(im, (0, 0, 16, 16), BRASS, 4)
    for x in range(16):
        im.putpixel((x, 0), BRASS_L + (255,)); im.putpixel((x, 1), BRASS_D + (255,))
    for p in ((1, 7), (7, 7), (13, 7), (4, 12), (10, 12)): rivet(im, *p)
    return im

def shaft():
    im = Image.new('RGBA', (16, 16))
    for x in range(16):
        base = (118, 104, 88) if x % 4 in (0, 1) else (104, 92, 78)
        if x % 5 == 3: base = (88, 78, 66)
        for y in range(16): im.putpixel((x, y), n(base, 4) + (255,))
    return im

def gui():
    im = Image.new('RGBA', (256, 256), (0, 0, 0, 0))
    W, H = 176, 178
    fill(im, (0, 0, W, H), (172, 176, 184), 2)
    bevel(im, (0, 0, W, H), (40, 44, 52), (40, 44, 52))
    bevel(im, (1, 1, W - 1, H - 1), (226, 230, 238), (112, 116, 126))
    fill(im, (3, 3, W - 3, 16), (150, 118, 58), 2)           # title strip
    bevel(im, (3, 3, W - 3, 16), BRASS_L, BRASS_D)
    # vertical divider between storage and controls
    for y in range(20, 92):
        im.putpixel((84, y), (112, 116, 126, 255)); im.putpixel((85, y), (226, 230, 238, 255))
    def slot(x, y):
        fill(im, (x - 1, y - 1, x + 17, y + 17), (139, 139, 150), 0)
        bevel(im, (x - 1, y - 1, x + 17, y + 17), (60, 60, 70), (244, 244, 250))
    for i in range(4): slot(8 + 18 * i, 29)
    for i in range(3): slot(8 + 18 * i, 65)
    for r in range(3):
        for c in range(9): slot(8 + 18 * c, 96 + 18 * r)
    for c in range(9): slot(8 + 18 * c, 154)
    # readout box for status text
    fill(im, (88, 58, 170, 92), (142, 147, 158), 0)
    bevel(im, (88, 58, 170, 92), (96, 100, 110), (226, 230, 238))
    # progress bar frame + fill sprite
    fill(im, (90, 48, 168, 56), (46, 50, 58), 0)
    bevel(im, (90, 48, 168, 56), (30, 33, 40), (150, 154, 164))
    for x in range(76):
        t = x / 75.0
        col = (int(190 + 40 * t), int(140 + 60 * t), int(50 + 50 * t))
        for y in range(4): im.putpixel((x, 190 + y), col + (255,))
    return im

os.makedirs(os.path.join(OUT, 'block'), exist_ok=True)
os.makedirs(os.path.join(OUT, 'gui'), exist_ok=True)
side().save(os.path.join(OUT, 'block', 'loader_side.png'))
end().save(os.path.join(OUT, 'block', 'loader_end.png'))
band().save(os.path.join(OUT, 'block', 'loader_band.png'))
shaft().save(os.path.join(OUT, 'block', 'loader_shaft.png'))
gui().save(os.path.join(OUT, 'gui', 'charge_loader.png'))
print('textures written')
