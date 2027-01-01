# hand.py <screenshots dir> <prefix> <letters>: the lower right of each frame, large, to judge the light round the arm
import sys
from PIL import Image
g, n, l = sys.argv[1:4]
o = Image.new('RGB', (1920, 540 * ((len(l) + 2) // 3)))
for i, x in enumerate(l):
    im = Image.open(f'{g}/zz_{n}{x}.png').convert('RGB'); w, h = im.size
    o.paste(im.crop((int(w * .66), int(h * .6), int(w * .98), h)).resize((640, 540), Image.LANCZOS), ((i % 3) * 640, (i // 3) * 540))
o.save('E:/Projects/AsterianAstral/build/t/hand.png')
