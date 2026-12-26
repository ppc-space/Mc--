from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
from collections import defaultdict
import zipfile,io,json
out=Path('../../交接/Dev.6.1')
z=zipfile.ZipFile(next((out.parent/'Dev.6-R2').glob('*.jar')))
base='assets/void_aperture/'
allpng=[n for n in z.namelist() if n.startswith(base+'textures/') and n.endswith('.png')]
read=lambda n:Image.open(io.BytesIO(z.read(n))).convert('RGBA')
imgs={n.split('/textures/')[1][:-4]:read(n) for n in allpng if '/item/' in n or '/block/' in n}
for channel in ['RGBA','alpha']:
 table=defaultdict(list)
 for n,im in imgs.items():
  if channel=='alpha' and (not n.startswith('item/') or 'compass' in n):continue
  table[im.tobytes() if channel=='RGBA' else im.getchannel('A').tobytes()].append(n)
 print(channel,[v for v in table.values() if len(v)>1][:20])
lst=sorted([k for k in imgs if 'compass_' not in k and 'warp_' not in k and not k.endswith('_lit')])
board=Image.new('RGB',(1200,90*((len(lst)+11)//12)),'#161929')
d=ImageDraw.Draw(board)
for i,k in enumerate(lst):
 im=imgs[k].resize((64,64),0);x=i%12*100;y=i//12*90;board.paste(im,(x+17,y),im);d.text((x+50,y+68),k.split('/')[-1][:17],font=ImageFont.truetype('C:/Windows/Fonts/consola.ttf',10),anchor='mt')
board.save(out/'before.png')
