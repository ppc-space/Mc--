from art import *
from PIL import ImageFont
import zipfile,io
out=Path('../../交接/Dev.6.1')
z=zipfile.ZipFile(next((out.parent/'Dev.6-R2').glob('*.jar')))
lang=json.loads((A/'lang/zh_cn.json').read_text('utf8'))
def text(x,y,s,size=15,c=I,anchor='mt'):
 d.text((x,y),s,font=ImageFont.truetype('C:/Windows/Fonts/msyh.ttc',size),anchor=anchor,fill=c)
def draw(k,x,y,w,old=False,cat='block'):
 path=f'textures/{cat}/{k}.png'
 v=Image.open(io.BytesIO(z.read('assets/void_aperture/'+path)) if old else A/path).convert('RGBA').resize((w,w),0)
 board.paste(v,(x,y),v)
def sheet(w,h,s):
 global board,d
 board=Image.new('RGB',(w,h),'#101525');d=ImageDraw.Draw(board);text(22,13,s,20,W,'lt')
def name(k):return lang.get('block.void_aperture.'+k,k)
sheet(960,830,'虚空孔隙    /    Dev.6-R2  →  6.1     ·     设备与装备对照')
for i in range(4):
 for j in range(3):
  k=keys[3*i+j];x=18+j*316;y=60+i*110
  draw(k,x,y,96,True);draw(k,x+122,y,96);text(x+109,y+40,'→');text(x+263,y+29,name(k)[:5],14,W)
  text(x+263,y+49,name(k)[5:],14,W)
for t,s in enumerate(['iron','light','alloy']):
 y=520+t*100;text(18,y+32,['隙铁','偏光','合金'][t],16,I,'lt')
 for j in range(5):
  x=78+j*173;draw(s+str(j),x,y,72,True,'item');draw(s+str(j),x+88,y,72,False,'item');text(x+80,y+30,'→')
board.save(out/'compare.png')
sheet(1024,1180,'虚空孔隙    /    设备图鉴      •      Dev.6.1')
order=keys[:12]+keys[12:]
for i,k in enumerate(order):
 cx=88+(i%6)*169;y=60+(i//6)*185
 for j,s in enumerate(['r61/'+k+'_top',k,'r61/'+k+'_side']):
  v=Image.open(B/(s+'.png')).convert('RGB')
  for a in range(32):
   for b in range(32):
    def xy(u,w):return [(cx+2*(u-w),y+u+w),(cx-64+2*u,y+32+u+2*w),(cx+2*u,y+64-u+2*w)][j]
    d.polygon([xy(a,b),xy(a+1,b),xy(a+1,b+1),xy(a,b+1)],tuple(round(c*[1,.96,.73][j]) for c in v.getpixel((a,b))))
 text(cx,y+140,name(k),15,W)
board.save(out/'blocks.png')
sheet(940,442,'虚空孔隙    /    装备与材料')
for t,s in enumerate(['iron','alloy','light','']):
 for j in range(9):
  if t==2 and j>4:break
  k=s+str(j) if s else 'gravity_coil precision_coil phase_alloy_plate rift_plate guidebase blank mode anti real'.split()[j]
  draw(k,20+j*102,52+t*97,80,False,'item')
board.save(out/'items.png')
