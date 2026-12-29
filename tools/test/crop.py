# crop.py out name:cx,cy,w,h ... : cuts a region (centre and size in pixels of a 1920-wide shot) out of each zz_<name>.png, tiles them into build/t/<out>.png
import sys
from PIL import Image
S='C:/Users/AsterionVT/AppData/Roaming/PrismLauncher/instances/Astral Test 1.21.1/minecraft/screenshots/zz_'
o=sys.argv[1]; parts=[]
for a in sys.argv[2:]:
    n,r=a.split(':'); cx,cy,w,h=[int(v) for v in r.split(',')]
    im=Image.open(S+n+'.png').convert('RGB'); k=im.width/1920.0
    c=im.crop((int((cx-w/2)*k),int((cy-h/2)*k),int((cx+w/2)*k),int((cy+h/2)*k))).resize((640,int(640*h/w)),Image.LANCZOS)
    parts.append(c)
cols=min(3,len(parts)); H=max(p.height for p in parts)
W=Image.new('RGB',(640*cols,H*((len(parts)+cols-1)//cols)))
for i,p in enumerate(parts): W.paste(p,((i%cols)*640,(i//cols)*H))
W.save('E:/Projects/AsterianAstral/build/t/'+o+'.png')
