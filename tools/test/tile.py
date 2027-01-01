# tile.py out cols name... : tiles the screenshots zz_<name>.png of the test instance into build/t/<out>.png
import os,sys
from PIL import Image
G=os.environ.get('GAME'); G=('E:'+G[2:] if G.startswith('/e/') else G)+'/screenshots/zz_' if G else None
S=G or 'C:/Users/AsterionVT/AppData/Roaming/PrismLauncher/instances/Astral Test 1.21.1/minecraft/screenshots/zz_'
o,c,n=sys.argv[1],int(sys.argv[2]),sys.argv[3:]
w=1920//c; h=w*9//16
W=Image.new('RGB',(w*c,h*((len(n)+c-1)//c)))
for i,x in enumerate(n):
    try: W.paste(Image.open(S+x+'.png').convert('RGB').resize((w,h)),((i%c)*w,(i//c)*h))
    except Exception as e: print(e)
W.save('E:/Projects/AsterianAstral/build/t/'+o+'.png')
