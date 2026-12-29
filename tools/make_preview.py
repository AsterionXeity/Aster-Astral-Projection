# Cuts the filmed clips (build/t/clips, from "rec" in the test game: tools/TESTING.md) into one preview video with a
# caption for every feature: python tools/make_preview.py [only the first N clips]. Needs ffmpeg and Pillow.
import os, random, subprocess, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CLIPS = os.path.join(ROOT, 'build/t/clips/')
WORK = os.path.join(ROOT, 'build/t/preview/')
OUT = os.path.join(ROOT, 'preview/astral_projection_preview.mp4')
W, H, FPS = 1280, 720, 30
BOLD, PLAIN = 'C:/Windows/Fonts/segoeuib.ttf', 'C:/Windows/Fonts/segoeui.ttf'
# clip, from second, seconds, name, what it shows
SHOTS = [
    ('c01_book', 0.3, 5.6, 'The Grimoire', 'Every art lives in a book that floats over your hand, open while you read and shut when you are done.'),
    ('c02_pages', 0.3, 10.0, 'Pages and notes', 'Point at a sigil to read what it does, let go to cast it. The leaves after it are yours to write in.'),
    ('c03_flight', 0.3, 9.0, 'Telekinetic Flight', 'Lift off by will alone: jump rises, sneak sinks, sprint surges ahead.'),
    ('c04_meditate', 0.0, 5.0, 'Meditation', 'Sit and be still to gather focus. The longer you sit, the more your skill grows.'),
    ('c05_shield', 0.0, 5.4, 'Telekinetic Shield', 'A shell of force that turns blows aside, paid for in focus.'),
    ('c06_tk', 0.3, 8.5, 'Telekinesis', 'Take hold of blocks, creatures and items, move them about, and hurl them.'),
    ('c07_burst', 0.2, 6.5, 'Telekinetic Burst', 'Tear the ground up into a ring of blocks around you, ready to be thrown.'),
    ('c08_teleport', 0.2, 5.2, 'Teleport', 'Step through space: by sight, from a map of the sky, or to another soul.'),
    ('c09_rift', 0.2, 6.8, 'Rift Gates', 'Two linked gates you can see through and walk through.'),
    ('c10_gravity', 0.3, 4.9, 'Gravity Shift', 'Turn gravity in a place: up, down, or the way you face.'),
    ('c11_hole', 0.4, 10.0, 'Black Hole and White Hole', 'One drags in creatures, items and loose ground. The other hurls everything away.'),
    ('c12_project', 0.2, 12.6, 'Astral Projection', 'Slip out of your body, bound to it by the silver cord, and sink through the astral, etheric and physical planes.'),
    ('c13_pocket', 0.2, 5.5, 'Astral Pocket', 'A pocket of space that is yours alone.'),
    ('c14_double', 0.3, 9.0, 'Astral Double', 'Leave a glowing likeness that draws creatures away, then trade places with it.'),
    ('c15_esp', 0.3, 8.6, 'Extra Sensory Perception', 'Living things glow through walls, each kind in its own colour, and dropped items shine out.'),
    ('c16_mend', 0.3, 5.6, 'Star Mending', 'A thread of starlight heals a friend, a pet, or yourself.'),
    ('c17_possess', 0.2, 5.0, 'Possession', 'While projecting, walk in the empty body of another projecting player.'),
    ('c18_stars', 0.2, 5.5, 'Constellation Tree', 'Spend your levels on stars that strengthen your arts.'),
]

def font(path, size):
    return ImageFont.truetype(path, size)

def wrap(draw, text, f, width):
    lines, line = [], ''
    for word in text.split():
        t = (line + ' ' + word).strip()
        if draw.textlength(t, font=f) <= width or not line:
            line = t
        else:
            lines.append(line)
            line = word
    return lines + [line]

def caption(name, text, path):
    im = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    big, small = font(BOLD, 38), font(PLAIN, 22)
    lines = wrap(d, text, small, 900)
    top = H - 74 - 30 * len(lines) - 52
    shade = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    ds = ImageDraw.Draw(shade)
    for y in range(top - 60, H):
        a = int(190 * min(1.0, (y - (top - 60)) / 110.0))
        ds.line([(0, y), (W, y)], fill=(10, 8, 30, a))
    im = Image.alpha_composite(im, shade)
    d = ImageDraw.Draw(im)
    d.rectangle([64, top + 6, 69, top + 46], fill=(150, 130, 255, 255))
    d.text((84, top), name, font=big, fill=(255, 255, 255, 255))
    for i, l in enumerate(lines):
        d.text((84, top + 56 + 30 * i), l, font=small, fill=(214, 208, 255, 255))
    im.save(path)

def sky(path, lines):
    random.seed(7)
    im = Image.new('RGB', (W, H), (8, 6, 24))
    d = ImageDraw.Draw(im)
    for y in range(H):
        t = y / H
        d.line([(0, y), (W, y)], fill=(int(8 + 26 * t), int(6 + 10 * t), int(24 + 50 * t)))
    glow = Image.new('RGB', (W, H), (0, 0, 0))
    dg = ImageDraw.Draw(glow)
    dg.ellipse([W // 2 - 420, H // 2 - 300, W // 2 + 420, H // 2 + 300], fill=(60, 40, 150))
    im = Image.blend(im, Image.composite(glow.filter(ImageFilter.GaussianBlur(160)), im, Image.new('L', (W, H), 150)), 0.6)
    d = ImageDraw.Draw(im)
    for _ in range(260):
        x, y, s = random.randrange(W), random.randrange(H), random.choice((1, 1, 1, 2, 2, 3))
        c = random.choice(((255, 255, 255), (190, 200, 255), (210, 180, 255)))
        d.rectangle([x, y, x + s - 1, y + s - 1], fill=c)
    logo = os.path.join(ROOT, 'common-res/asterian_astral_logo.png')
    y = 150
    if lines[0] == 'LOGO':
        lg = Image.open(logo).convert('RGBA')
        k = 190 / lg.height
        lg = lg.resize((int(lg.width * k), 190), Image.NEAREST if lg.height < 190 else Image.LANCZOS)
        im.paste(lg, ((W - lg.width) // 2, 110), lg)
        lines, y = lines[1:], 330
    for text, size, bold, color in lines:
        f = font(BOLD if bold else PLAIN, size)
        for l in wrap(d, text, f, 1040):
            d.text(((W - d.textlength(l, font=f)) // 2, y), l, font=f, fill=color)
            y += int(size * 1.35)
        y += 10
    im.save(path)

def ff(*args):
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', *args], check=True)

def card(name, seconds, lines):
    png, mp4 = WORK + name + '.png', WORK + name + '.mp4'
    sky(png, lines)
    ff('-loop', '1', '-t', str(seconds), '-i', png, '-vf', 'fade=in:0:15,fade=out:st=%.2f:d=0.5,format=yuv420p' % (seconds - 0.5), '-r', str(FPS),
       '-c:v', 'libx264', '-preset', 'medium', '-crf', '18', mp4)
    return mp4

os.makedirs(WORK, exist_ok=True)
os.makedirs(os.path.dirname(OUT), exist_ok=True)
shots = SHOTS[:int(sys.argv[1])] if len(sys.argv) > 1 else SHOTS
parts = [card('title', 3.5, ['LOGO', ('Astral Projection', 64, True, (255, 255, 255)), ('A Minecraft mod of astral arts', 28, False, (200, 195, 255)),
                             ('NeoForge 1.21.1  ·  Forge 1.20.1', 22, False, (150, 150, 210))])]
for clip, start, seconds, name, text in shots:
    src = CLIPS + clip + '.mp4'
    if not os.path.exists(src):
        print('missing', clip)
        continue
    png, mp4 = WORK + clip + '.png', WORK + clip + '.mp4'
    caption(name, text, png)
    ff('-ss', str(start), '-t', str(seconds), '-i', src, '-loop', '1', '-t', str(seconds), '-i', png, '-filter_complex',
       '[1:v]format=rgba,fade=in:st=0.15:d=0.4:alpha=1,fade=out:st=%.2f:d=0.4:alpha=1[c];[0:v][c]overlay=0:0,fade=in:0:8,fade=out:st=%.2f:d=0.3,format=yuv420p' % (seconds - 0.6, seconds - 0.3),
       '-r', str(FPS), '-c:v', 'libx264', '-preset', 'medium', '-crf', '19', '-an', mp4)
    parts.append(mp4)
parts.append(card('end', 4.0, [('Astral Projection', 54, True, (255, 255, 255)), ('Twenty arts, one grimoire. Meditate, gather focus, and light the stars of your constellations.', 26, False, (200, 195, 255)),
                              ('by Asterion', 24, False, (150, 150, 210))]))
with open(WORK + 'list.txt', 'w') as f:
    for p in parts:
        f.write("file '%s'\n" % p.replace('\\', '/'))
# one more encode at the end keeps the file small enough to send around
ff('-f', 'concat', '-safe', '0', '-i', WORK + 'list.txt', '-c:v', 'libx264', '-preset', 'slow', '-crf', '24', '-pix_fmt', 'yuv420p', '-an', '-movflags', '+faststart', OUT)
print('wrote', OUT, round(os.path.getsize(OUT) / 1e6, 1), 'MB')
