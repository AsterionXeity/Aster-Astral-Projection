# Generates the mod's textures procedurally (rune circle, fallback vignette, logo).
import math, random, sys
from PIL import Image, ImageDraw, ImageFilter, ImageChops

out = sys.argv[1]
random.seed(7)

# ---- fallback vignette: white, transparent centre, opaque edges
S = 256
vig = Image.new("RGBA", (S, S))
px = vig.load()
for y in range(S):
    for x in range(S):
        dx, dy = (x + 0.5) / S * 2 - 1, (y + 0.5) / S * 2 - 1
        d = math.sqrt(dx * dx + dy * dy) / math.sqrt(2)
        a = max(0.0, min(1.0, (d - 0.32) / 0.68)) ** 1.6
        px[x, y] = (255, 255, 255, int(a * 255))
vig.save(f"{out}/assets/asterian_astral/textures/gui/astral_vignette.png")

# ---- rune circle (additive: black is invisible)
B = 1024
c = Image.new("RGB", (B, B), (0, 0, 0))
d = ImageDraw.Draw(c)
C = B / 2
def ring(r, w, col):
    d.ellipse([C - r, C - r, C + r, C + r], outline=col, width=w)
line = (150, 140, 255)
glyph = (120, 200, 255)
ring(0.96 * C, 10, line)
ring(0.90 * C, 4, line)
ring(0.72 * C, 6, line)
ring(0.36 * C, 5, line)
# runes in the band between 0.72 and 0.90
for i in range(36):
    a = i / 36 * math.tau
    r0, r1 = 0.75 * C, 0.87 * C
    ca, sa = math.cos(a), math.sin(a)
    kind = random.randrange(4)
    def p(rr, off):  # point at radius rr, sideways offset off (tangent)
        return (C + ca * rr - sa * off, C + sa * rr + ca * off)
    if kind == 0:
        d.line([p(r0, 0), p(r1, 0)], fill=glyph, width=5)
        d.line([p((r0 + r1) / 2, -18), p(r1, 0)], fill=glyph, width=5)
    elif kind == 1:
        d.line([p(r0, -14), p(r1, 14)], fill=glyph, width=5)
        d.line([p(r0, 14), p(r1, -14)], fill=glyph, width=5)
    elif kind == 2:
        d.line([p(r0, 0), p(r1, 0)], fill=glyph, width=5)
        d.line([p(r0 + 18, -14), p(r0 + 18, 14)], fill=glyph, width=5)
        d.line([p(r1 - 18, -14), p(r1 - 18, 14)], fill=glyph, width=5)
    else:
        d.ellipse([p((r0 + r1) / 2, 0)[0] - 14, p((r0 + r1) / 2, 0)[1] - 14, p((r0 + r1) / 2, 0)[0] + 14, p((r0 + r1) / 2, 0)[1] + 14], outline=glyph, width=5)
# hexagram
for k in range(2):
    pts = [(C + math.cos(math.tau * i / 3 + k * math.pi + math.pi / 2) * 0.70 * C,
            C + math.sin(math.tau * i / 3 + k * math.pi + math.pi / 2) * 0.70 * C) for i in range(3)]
    d.polygon(pts, outline=line, width=6)
# small stars on the inner ring
for i in range(6):
    a = math.tau * i / 6
    x, y = C + math.cos(a) * 0.36 * C, C + math.sin(a) * 0.36 * C
    d.ellipse([x - 12, y - 12, x + 12, y + 12], fill=(200, 210, 255))
glow = c.filter(ImageFilter.GaussianBlur(14))
c = ImageChops.add(c, glow)
# soft fade to the centre
mask = Image.new("L", (B, B), 0)
ImageDraw.Draw(mask).ellipse([C - 0.3 * C, C - 0.3 * C, C + 0.3 * C, C + 0.3 * C], fill=255)
inner = Image.new("RGB", (B, B), (40, 30, 90)).filter(ImageFilter.GaussianBlur(0))
c = Image.composite(ImageChops.add(c, Image.new("RGB", (B, B), (18, 12, 40))), c, mask.filter(ImageFilter.GaussianBlur(60)))
c = c.resize((256, 256), Image.LANCZOS)
c.save(f"{out}/assets/asterian_astral/textures/entity/astral_circle.png")

# ---- logo: a spirit rising from a meditating body, joined by the silver cord, under a starry sky
L = 512
img = Image.new("RGBA", (L, L), (0, 0, 0, 0))
bg = Image.new("RGB", (L, L))
bp = bg.load()
for y in range(L):
    for x in range(L):
        dx, dy = x / L - 0.5, y / L - 0.42
        r = math.sqrt(dx * dx + dy * dy)
        t = max(0.0, 1 - r * 1.7)
        bp[x, y] = (int(12 + 60 * t * t), int(8 + 30 * t * t), int(34 + 110 * t))
dd = ImageDraw.Draw(bg)
for _ in range(140):
    x, y = random.randrange(L), random.randrange(L)
    b = random.randrange(90, 255)
    s = random.choice([1, 1, 1, 2, 2, 3])
    dd.ellipse([x - s, y - s, x + s, y + s], fill=(b, b, min(255, b + 30)))
# grid arcs
for k in range(1, 5):
    rr = k * 120
    dd.arc([L / 2 - rr, L * 0.95 - rr, L / 2 + rr, L * 0.95 + rr], 180, 360, fill=(70, 80, 160), width=2)
def figure(draw, cx, base, scale, col, seated):
    # head
    hr = 26 * scale
    hy = base - (150 if seated else 250) * scale
    draw.ellipse([cx - hr, hy - hr, cx + hr, hy + hr], fill=col)
    # torso
    tw, th = 34 * scale, 90 * scale
    draw.rounded_rectangle([cx - tw, hy + hr + 6 * scale, cx + tw, hy + hr + 6 * scale + th], radius=int(14 * scale), fill=col)
    if seated:
        # crossed legs
        draw.ellipse([cx - 95 * scale, base - 34 * scale, cx + 95 * scale, base + 6 * scale], fill=col)
        draw.line([cx - 30 * scale, hy + hr + 30 * scale, cx - 70 * scale, base - 20 * scale], fill=col, width=int(20 * scale))
        draw.line([cx + 30 * scale, hy + hr + 30 * scale, cx + 70 * scale, base - 20 * scale], fill=col, width=int(20 * scale))
    else:
        # arms open, legs trailing
        draw.line([cx - 30 * scale, hy + hr + 26 * scale, cx - 105 * scale, hy + hr + 70 * scale], fill=col, width=int(20 * scale))
        draw.line([cx + 30 * scale, hy + hr + 26 * scale, cx + 105 * scale, hy + hr + 70 * scale], fill=col, width=int(20 * scale))
        draw.line([cx - 14 * scale, hy + hr + th, cx - 22 * scale, base], fill=col, width=int(22 * scale))
        draw.line([cx + 14 * scale, hy + hr + th, cx + 26 * scale, base - 14 * scale], fill=col, width=int(22 * scale))
# body (dim) and spirit (glowing)
figure(dd, L * 0.5, L * 0.88, 0.9, (60, 50, 110), True)
spirit = Image.new("RGBA", (L, L), (0, 0, 0, 0))
sd = ImageDraw.Draw(spirit)
figure(sd, L * 0.5, L * 0.56, 0.95, (170, 200, 255, 170), False)
# silver cord
pts = []
for i in range(41):
    t = i / 40
    x = L * 0.5 + math.sin(t * math.pi * 2) * 28
    y = L * 0.70 - t * (L * 0.70 - L * 0.47)
    pts.append((x, y))
sd.line(pts, fill=(230, 235, 255, 220), width=5)
glow = spirit.filter(ImageFilter.GaussianBlur(16))
bg = bg.convert("RGBA")
bg = Image.alpha_composite(bg, glow)
bg = Image.alpha_composite(bg, glow)
bg = Image.alpha_composite(bg, spirit)
# four-point star above
star = Image.new("RGBA", (L, L), (0, 0, 0, 0))
st = ImageDraw.Draw(star)
sx, sy = L * 0.80, L * 0.16
st.polygon([(sx, sy - 52), (sx + 10, sy - 10), (sx + 52, sy), (sx + 10, sy + 10), (sx, sy + 52), (sx - 10, sy + 10), (sx - 52, sy), (sx - 10, sy - 10)], fill=(255, 250, 235, 255))
bg = Image.alpha_composite(bg, star.filter(ImageFilter.GaussianBlur(10)))
bg = Image.alpha_composite(bg, star)
# rounded corners
m = Image.new("L", (L, L), 0)
ImageDraw.Draw(m).rounded_rectangle([0, 0, L - 1, L - 1], radius=80, fill=255)
img.paste(bg, (0, 0), m)
img.resize((128, 128), Image.LANCZOS).save(f"{out}/asterian_astral_logo.png")
print("textures written")
