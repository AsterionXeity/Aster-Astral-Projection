"""Draws the grimoire's textures: the 3D book's atlas, its glow map and the open book of the screen.

Run from anywhere: python tools/make_grimoire.py
The atlas layout here must match client/GrimoireModel.java (the texOffs of each box).
"""
import math
import os
import random

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, 'common-res', 'assets', 'asterian_astral', 'textures')
random.seed(7)

NAVY, NAVY_D, NAVY_L = (24, 26, 52), (13, 14, 30), (40, 44, 82)
GOLD, GOLD_L, GOLD_D, GOLD_S = (200, 158, 82), (244, 214, 138), (132, 96, 46), (78, 54, 28)
GEM, GEM_L, GEM_D, GEM_H = (58, 104, 240), (132, 180, 255), (22, 40, 150), (226, 238, 255)
VIOLET = (150, 110, 255)
PAPER, PAPER_D, PAPER_L, INK = (226, 208, 170), (190, 168, 128), (240, 226, 194), (66, 52, 92)


def new(w, h, c=(0, 0, 0, 0)):
    return Image.new('RGBA', (w, h), c)


def put(img, x, y, c, a=255):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), (c[0], c[1], c[2], a))


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c)


def stamp(img, inside, pal, glow=None, lit=None):
    """Fills a shape, lighter on its upper left rim and darker on its lower right."""
    w, h = img.size
    for y in range(h):
        for x in range(w):
            if not inside(x, y):
                continue
            up = not inside(x - 1, y) or not inside(x, y - 1)
            low = not inside(x + 1, y) or not inside(x, y + 1)
            c = pal[1] if up and not low else pal[2] if low and not up else pal[0]
            put(img, x, y, c)
            if glow is not None:
                put(glow, x, y, lit if lit else c)


def diamond(cx, cy, r, ry=None):
    ry = ry or r
    return lambda x, y: abs(x - cx) / r + abs(y - cy) / ry <= 1.0


def star(cx, cy, rx, ry, p=0.55):
    return lambda x, y: (abs(x - cx) / rx) ** p + (abs(y - cy) / ry) ** p <= 1.0


def ring(cx, cy, r, t):
    return lambda x, y: r - t <= math.hypot(x - cx, y - cy) <= r


def gem(img, glow, cx, cy, r, ry=None):
    """A cut stone in a gold setting."""
    ry = ry or r
    stamp(img, diamond(cx, cy, r + 1.2, ry + 1.2), (GOLD, GOLD_L, GOLD_D))
    for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
        for x in range(int(cx - r) - 1, int(cx + r) + 2):
            if not diamond(cx, cy, r, ry)(x, y):
                continue
            c = GEM_L if x + y < cx + cy - 0.5 else GEM_D if x + y > cx + cy + r * 0.6 else GEM
            if abs(x - (cx - r * 0.3)) < 0.6 and abs(y - (cy - ry * 0.3)) < 0.6:
                c = GEM_H
            put(img, x, y, c)
            put(glow, x, y, shade(c, 0.9))


def leather(w, h):
    img = new(w, h)
    for y in range(h):
        for x in range(w):
            a, b = (x + y) % 10, (x - y) % 10
            c = NAVY_D if a == 0 or b == 0 else NAVY_L if a == 1 or b == 1 else NAVY
            n = random.randint(-3, 3)
            put(img, x, y, (c[0] + n, c[1] + n, c[2] + n))
    return img


def cover(back):
    w, h = 40, 54
    img, glow = leather(w, h), new(w, h)
    # the frame: a gold band, and a thin line inside it
    stamp(img, lambda x, y: 0 <= x < w and 0 <= y < h and (x < 2 or y < 2 or x >= w - 2 or y >= h - 2), (GOLD, GOLD_L, GOLD_D))
    for i in range(4, w - 4):
        put(img, i, 4, GOLD_D)
        put(img, i, h - 5, GOLD_D)
    for i in range(4, h - 4):
        put(img, 4, i, GOLD_D)
        put(img, w - 5, i, GOLD_D)
    cx, cy = w / 2 - 0.5, h / 2 - 0.5
    # thorns reaching in from the corners
    for sx in (-1, 1):
        for sy in (-1, 1):
            for i in range(11):
                x, y = cx + sx * (17 - i), cy + sy * (24 - i * 1.25)
                put(img, int(round(x)), int(round(y)), GOLD_L if i % 3 else GOLD_D)
                if i in (3, 7):
                    put(img, int(round(x + sx)), int(round(y - sy)), GOLD)
                    put(img, int(round(x - sx)), int(round(y + sy)), GOLD_D)
    if not back:
        # a dark well ringed in thorned gold; the star plate and the stone sit over it
        for y in range(h):
            for x in range(w):
                if math.hypot(x - cx, (y - cy) * 0.8) < 12.5:
                    put(img, x, y, shade(NAVY_D, 0.8 + 0.2 * ((x + y) % 2)))
        stamp(img, lambda x, y: 12.5 <= math.hypot(x - cx, (y - cy) * 0.8) <= 14.2, (GOLD, GOLD_L, GOLD_D))
        stamp(img, star(cx, cy, 9, 15), (GOLD_D, GOLD, GOLD_S))
        for gx, gy in ((cx, 7), (cx, h - 8), (7, cy), (w - 8, cy)):
            gem(img, glow, gx, gy, 2, 2.6)
        for gx, gy in ((8, 9), (w - 9, 9), (8, h - 10), (w - 9, h - 10)):
            gem(img, glow, gx, gy, 1.6, 2)
        gem(img, glow, cx, cy, 4, 5)
    else:
        # a compass of the heavens: a ring, eight rays, a stone at its heart
        stamp(img, ring(cx, cy, 15, 1.6), (GOLD, GOLD_L, GOLD_D))
        stamp(img, ring(cx, cy, 11.5, 0.9), (GOLD_D, GOLD, GOLD_S))
        stamp(img, star(cx, cy, 14, 14, 0.5), (GOLD, GOLD_L, GOLD_D))
        rot = lambda x, y: star(0, 0, 10, 10, 0.5)((x - cx + y - cy) * 0.7071, (x - cx - y + cy) * 0.7071)
        stamp(img, rot, (GOLD_D, GOLD, GOLD_S))
        gem(img, glow, cx, cy, 2.5)
        for k in range(4):
            a = math.pi / 4 + k * math.pi / 2
            gem(img, glow, cx + math.cos(a) * 7, cy + math.sin(a) * 7, 1)
        for gx, gy in ((8, 9), (w - 9, 9), (8, h - 10), (w - 9, h - 10)):
            gem(img, glow, gx, gy, 1.6, 2)
    return img, glow


def page(w, h, kind):
    img, glow = new(w, h), new(w, h)
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            c = PAPER_D if edge == 0 else PAPER_L if (x * 7 + y * 13) % 23 == 0 else PAPER
            n = random.randint(-4, 4)
            put(img, x, y, (c[0] + n, c[1] + n, c[2] + n))

    def ink(x, y, c=INK):
        put(img, x, y, c)
        put(glow, x, y, (70, 60, 150))

    top = 5
    if kind == 0:
        # a sigil over the writing
        cx, cy = w / 2 - 0.5, 12
        for y in range(h):
            for x in range(w):
                if ring(cx, cy, 7, 1)(x, y) or star(cx, cy, 6, 6, 0.5)(x, y):
                    ink(x, y, (72, 56, 150))
        top = 23
    elif kind == 1:
        # a chart of stars joined in a figure, below the writing
        pts = [(7, 34), (13, 29), (20, 33), (27, 27), (30, 37), (22, 42), (12, 41)]
        for (ax, ay), (bx, by) in zip(pts, pts[1:] + pts[:1]):
            n = int(max(abs(bx - ax), abs(by - ay)))
            for i in range(n + 1):
                if i % 2 == 0:
                    ink(int(round(ax + (bx - ax) * i / n)), int(round(ay + (by - ay) * i / n)), (96, 84, 150))
        for x, y in pts:
            for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                ink(x + dx, y + dy, (58, 44, 140))
    rows = range(top, h - 5, 3) if kind != 1 else range(top, 24, 3)
    for y in rows:
        x = 4
        while x < w - 5:
            n = random.randint(2, 6)
            for i in range(n):
                if x + i < w - 4:
                    ink(x + i, y)
            x += n + random.randint(1, 2)
    return img, glow


def edges(w, h, across):
    """The cut edge of a block of pages."""
    img = new(w, h)
    for y in range(h):
        for x in range(w):
            i = x if across else y
            c = PAPER_D if i % 2 else PAPER
            n = random.randint(-6, 6)
            put(img, x, y, (c[0] + n, c[1] + n, c[2] + n))
    return img


def flat(w, h, c):
    img = new(w, h)
    for y in range(h):
        for x in range(w):
            n = random.randint(-3, 3)
            put(img, x, y, (c[0] + n, c[1] + n, c[2] + n))
    return img


def faces(u, v, dx, dy, dz):
    return {'top': (u + dz, v), 'bottom': (u + dz + dx, v), 'west': (u, v + dz), 'north': (u + dz, v + dz),
            'east': (u + dz + dx, v + dz), 'south': (u + dz + dx + dz, v + dz)}


def build():
    tex, glow = new(256, 128), new(256, 128)

    def paste(img, at, g=None):
        tex.paste(img, at)
        if g is not None:
            glow.paste(g, at)

    # covers: 40 x 54 x 2
    for back, (u, v) in ((False, (0, 0)), (True, (84, 0))):
        f = faces(u, v, 40, 54, 2)
        art, lit = cover(back)
        paste(art, f['north'], lit)
        paste(art, f['south'], lit)
        rim = flat(40, 2, GOLD_D)
        paste(rim, f['top'])
        paste(rim, f['bottom'])
        paste(flat(2, 54, GOLD_D), f['west'])
        paste(flat(2, 54, GOLD_D), f['east'])
    # page blocks: 36 x 50 x 4
    for kind, (u, v) in ((0, (168, 0)), (1, (0, 56))):
        f = faces(u, v, 36, 50, 4)
        art, lit = page(36, 50, kind)
        paste(art, f['north'], lit)
        paste(art, f['south'], lit)
        paste(edges(36, 4, False), f['top'])
        paste(edges(36, 4, False), f['bottom'])
        paste(edges(4, 50, True), f['west'])
        paste(edges(4, 50, True), f['east'])
    # a loose leaf: 35 x 50 x 0
    art, lit = page(35, 50, 2)
    paste(art, (80, 56), lit)
    paste(art, (115, 56), lit)
    # spine: 3 x 54 x 12
    f = faces(150, 56, 3, 54, 12)
    back = flat(12, 54, NAVY)
    lit = new(12, 54)
    for y0 in (3, 12, 39, 48):
        stamp(back, lambda x, y: y0 <= y < y0 + 3, (GOLD, GOLD_L, GOLD_D))
    gem(back, lit, 5.5, 26.5, 3, 5)
    paste(back, f['west'], lit)
    paste(flat(12, 54, NAVY_D), f['east'])
    for side in ('north', 'south'):
        strip = flat(3, 54, NAVY)
        for y0 in (3, 12, 39, 48):
            stamp(strip, lambda x, y: y0 <= y < y0 + 3, (GOLD, GOLD_L, GOLD_D))
        paste(strip, f[side])
    paste(flat(3, 12, GOLD_D), f['top'])
    paste(flat(3, 12, GOLD_D), f['bottom'])
    # the star plate on the front: 24 x 32 x 1, only its two faces show
    f = faces(180, 56, 24, 32, 1)
    art = new(24, 32)
    stamp(art, star(11.5, 15.5, 11, 15.5, 0.6), (GOLD, GOLD_L, GOLD_D))
    stamp(art, diamond(11.5, 15.5, 5, 6.5), (GOLD_D, GOLD, GOLD_S))
    paste(art, f['north'])
    paste(art, f['south'])
    # the compass plate on the back: 30 x 30 x 1
    f = faces(180, 90, 30, 30, 1)
    art = new(30, 30)
    stamp(art, ring(14.5, 14.5, 14.5, 1.8), (GOLD, GOLD_L, GOLD_D))
    stamp(art, star(14.5, 14.5, 13.5, 13.5, 0.5), (GOLD, GOLD_L, GOLD_D))
    paste(art, f['north'])
    paste(art, f['south'])
    # corner fitting: 9 x 9 x 3
    f = faces(232, 56, 9, 9, 3)
    art, lit = flat(9, 9, GOLD), new(9, 9)
    stamp(art, lambda x, y: 0 <= x < 9 and 0 <= y < 9, (GOLD, GOLD_L, GOLD_D))
    for i in range(1, 8):
        put(art, i, 1, GOLD_L)
        put(art, 1, i, GOLD_L)
        put(art, i, 7, GOLD_S)
        put(art, 7, i, GOLD_S)
    gem(art, lit, 4, 4, 1.6)
    paste(art, f['north'], lit)
    paste(art, f['south'], lit)
    for side, (w, h) in (('top', (9, 3)), ('bottom', (9, 3)), ('west', (3, 9)), ('east', (3, 9))):
        paste(flat(w, h, GOLD_D), f[side])
    # the front stone: 8 x 8 x 2, set on its point
    f = faces(232, 70, 8, 8, 2)
    art, lit = new(8, 8), new(8, 8)
    for y in range(8):
        for x in range(8):
            rim = min(x, y, 7 - x, 7 - y) == 0
            c = GOLD_L if rim and x + y < 7 else GOLD_D if rim else GEM_L if x + y < 6 else GEM_D if x + y > 9 else GEM
            if (x, y) in ((2, 2), (3, 2), (2, 3)):
                c = GEM_H
            put(art, x, y, c)
            if not rim:
                put(lit, x, y, c)
    paste(art, f['north'], lit)
    paste(art, f['south'], lit)
    for side, (w, h) in (('top', (8, 2)), ('bottom', (8, 2)), ('west', (2, 8)), ('east', (2, 8))):
        paste(flat(w, h, GOLD_D), f[side])
    # crystal drop: 4 x 9 x 4
    f = faces(84, 108, 4, 9, 4)
    for side in ('north', 'south', 'west', 'east'):
        art, lit = new(4, 9), new(4, 9)
        for y in range(9):
            for x in range(4):
                if (y in (0, 8) and x in (0, 3)) or (y == 8 and x != 1 and x != 2):
                    continue
                c = GOLD if y == 0 else GEM_H if (x, y) == (1, 2) else GEM_L if x < 2 and y < 5 else GEM_D if x > 1 and y > 4 else GEM
                put(art, x, y, c)
                if y > 0:
                    put(lit, x, y, c)
        paste(art, f[side], lit)
    paste(flat(4, 4, GOLD), f['top'])
    paste(flat(4, 4, GEM_D), f['bottom'])
    # chain: 1 x 10 x 1
    f = faces(104, 108, 1, 10, 1)
    for side in ('north', 'south', 'west', 'east'):
        art = new(1, 10)
        for y in range(10):
            put(art, 0, y, GOLD_L if y % 3 == 0 else GOLD_D if y % 3 == 1 else GOLD)
        paste(art, f[side])
    paste(flat(1, 1, GOLD), f['top'])
    paste(flat(1, 1, GOLD), f['bottom'])
    # the back stone: 5 x 5 x 2
    f = faces(112, 108, 5, 5, 2)
    art, lit = new(5, 5), new(5, 5)
    for y in range(5):
        for x in range(5):
            rim = min(x, y, 4 - x, 4 - y) == 0
            c = GOLD_L if rim and x + y < 4 else GOLD_D if rim else GEM_H if (x, y) == (1, 1) else GEM_L if x + y < 4 else GEM
            put(art, x, y, c)
            if not rim:
                put(lit, x, y, c)
    paste(art, f['north'], lit)
    paste(art, f['south'], lit)
    for side, (w, h) in (('top', (5, 2)), ('bottom', (5, 2)), ('west', (2, 5)), ('east', (2, 5))):
        paste(flat(w, h, GOLD_D), f[side])

    os.makedirs(os.path.join(OUT, 'entity'), exist_ok=True)
    tex.save(os.path.join(OUT, 'entity', 'grimoire.png'))
    glow.save(os.path.join(OUT, 'entity', 'grimoire_glow.png'))


def screen():
    """The open book of the screen: 320 x 200 on a 512 x 256 sheet, with the frames of a sigil beside it."""
    img = new(512, 256)
    w, h = 320, 200
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            corner = (x < 3 or x >= w - 3) and (y < 3 or y >= h - 3) and (min(x, w - 1 - x) + min(y, h - 1 - y)) < 3
            if corner:
                continue
            if edge < 2:
                c = GOLD_D if edge == 0 else GOLD_L
            elif edge < 9:
                a, b = (x + y) % 10, (x - y) % 10
                c = NAVY_D if a == 0 or b == 0 else NAVY
                if edge == 8:
                    c = GOLD_D
            else:
                mid = abs(x - w / 2 + 0.5)
                c = PAPER
                if mid < 9:
                    c = shade(PAPER, 0.72 + 0.03 * mid)
                elif edge < 12:
                    c = shade(PAPER, 0.9 + 0.03 * (edge - 9))
                if (x * 7 + y * 13) % 29 == 0:
                    c = shade(c, 1.04)
                n = random.randint(-3, 3)
                c = (c[0] + n, c[1] + n, c[2] + n)
            put(img, x, y, c)
    glow = new(512, 256)
    for gx, gy in ((6, 6), (w - 7, 6), (6, h - 7), (w - 7, h - 7)):
        stamp(img, lambda x, y: abs(x - gx) <= 6 and abs(y - gy) <= 6 and 0 <= x < w and 0 <= y < h, (GOLD, GOLD_L, GOLD_D))
        gem(img, glow, gx, gy, 3)
    for gx, gy in ((w // 2, 4), (w // 2, h - 5)):
        gem(img, glow, gx, gy, 2.5, 3)
    # a ribbon down the gutter
    for y in range(9, h - 2):
        for x in range(w // 2 - 2, w // 2 + 2):
            if y > h - 8 and abs(x - w / 2 + 0.5) < (y - (h - 8)) * 0.4:
                continue
            put(img, x, y, shade((70, 60, 190), 1.15 if x == w // 2 - 2 else 0.85 if x == w // 2 + 1 else 1.0))
    # a thin rule under each page's heading, and flourishes at the page corners
    for x0 in (26, 174):
        for x in range(x0, x0 + 120):
            put(img, x, 37, shade(INK, 1.6) if (x - x0) % 4 else INK)
        gem(img, glow, x0 + 60, 37, 2)
    # frames of a sigil: plain at 330,0 and chosen at 330,30 (24 x 24 each)
    for oy, chosen in ((0, False), (30, True)):
        for y in range(24):
            for x in range(24):
                edge = min(x, y, 23 - x, 23 - y)
                cut = (x < 2 or x > 21) and (y < 2 or y > 21)
                if cut:
                    continue
                if chosen:
                    c = GOLD_D if edge == 0 else GOLD_L if edge == 1 else (88, 80, 190) if edge == 2 else (58, 50, 120)
                else:
                    c = PAPER_D if edge == 0 else shade(PAPER, 0.93)
                put(img, 330 + x, oy + y, c, 255 if chosen or edge == 0 else 200)
    os.makedirs(os.path.join(OUT, 'gui'), exist_ok=True)
    img.save(os.path.join(OUT, 'gui', 'grimoire.png'))


if __name__ == '__main__':
    build()
    screen()
    print('grimoire textures written to', OUT)
