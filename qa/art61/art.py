"""Original pixel art for the Dev.6.1 asset set. Run from the mod root."""
from PIL import Image,ImageDraw
from pathlib import Path
import json,math
A=Path('src/main/resources/assets/void_aperture')
ns='void_aperture:'
B=A/'textures/block'
def put(p,v):
 p.parent.mkdir(exist_ok=True,parents=True);p.write_text(json.dumps(v,indent=2,ensure_ascii=False)+'\n',encoding='utf8')
def pal(s):return ['#'+v for v in s.split()]
K,D,S,M,L,I,W=steel=pal('090b16 171c30 2b344c 4a5a73 778ba6 b2c7dc edf8ff')
bronze=pal('180f14 362127 593438 8e4e38 bf7542 e4a663 ffe1a2')
vio=pal('100d21 211932 3b3055 564574 8165af bb94ef eee1ff')
teal=pal('08121e 102739 183e53 265d73 408998 86c6c9 dcfafa')
ivory=pal('141622 282637 454456 68697b a0a2ae d4d4ce fff9e4')
gold=pal('201720 422a24 714537 a5753d d3a657 f4d783 fff6c9')
ice=pal('081026 12284c 194976 197daf 21cfe8 86f7ff ecffff')
rose=pal('1e0d27 361333 6b274a 9e3556 ee5f87 ff9ed4 fff0ed')
heat=pal('210f1a 491b24 802d2a c24824 ff7626 ffca55 fff6c3')
mint=pal('051927 113438 1d5155 167a76 2ec5a0 88ffcd e7ffff')
def start(n=32,bg=K,h=None):
 global im,d,r,l,e,g,p
 im=Image.new('RGBA',(n,h or n),bg);d=ImageDraw.Draw(im)
 r=d.rectangle;l=d.line;e=d.ellipse;g=d.polygon;p=d.point
def box(x,y,u,v,col=steel,b=3):
 r((x,y,u,v),col[b]);l((x,v,x,y,u,y),col[b+1]);l((u,y+1,u,v,x,v),col[b-2])
def octa(x,y,u,v,c,fill,outline=None):
 pts=[(x+c,y),(u-c,y),(u,y+c),(u,v-c),(u-c,v),(x+c,v),(x,v-c),(x,y+c)]
 g(pts,fill,outline)
def disc(x,y,w,fill,edge=None):e((x-w,y-w,x+w,y+w),fill,edge)
def arc(x,y,w,st,en,c,wid=1):d.arc((x-w,y-w,x+w,y+w),st,en,c,wid)
def ring(x,y,w,col=steel):
 disc(x,y,w,col[1],col[0]);arc(x,y,w-1,140,315,col[5]);arc(x,y,w-1,316,139,col[3]);disc(x,y,w-2,col[2],col[4]);disc(x,y,w-3,K,col[1])
def bolt(x,y):
 r((x,y,x+1,y+1),D);p((x,y),I)
def ray(x,y,rad,t):
 a=math.radians(t);return (round(x+rad*math.cos(a)),round(y+rad*math.sin(a)))
def glass(x,y,u,v,c):
 r((x,y,u,v),K);r((x+1,y+1,u-1,v-1),c[2]);l((x+2,v-2,u-2,v-2),c[4]);l((x+2,y+2,x+2,v-3),c[3]);p((x+2,y+2),c[5])
def crystal(x,y,w,h,c):
 a=(x,y-h);b=(x+w,y-1);z=(x,y+h);q=(x-w,y+1);m=(x-1,y+2)
 g([a,b,z,q],c[3]);g([a,q,m],c[5]);g([m,b,z],c[2]);g([q,m,z],c[4]);l([q,a],c[6]);l([m,b],c[4])
def rotor(x,y,n,c):
 ring(x,y,n)
 for a in range(0,360,60):
  g([ray(x,y,2,a),ray(x,y,n-4,a+6),ray(x,y,n-4,a+38),ray(x,y,3,a+27)],c[3])
  l([ray(x,y,2,a),ray(x,y,n-4,a+6)],c[5])
 disc(x,y,2,D,L);p((x,y),c[6])
def vents(x,y,w,n):
 for j in range(n):
  v=y+j*3;l((x,v,x+w,v),K);l((x+1,v+1,x+w,v+1),M)
def shell(col,style):
 start();box(0,0,31,31,col,3);box(1,1,30,30,col,3)
 if style==0:
  for x in (1,26):
   box(x,1,x+4,30,col,4);bolt(x+1,3);bolt(x+1,26)
  for y in (1,26):box(6,y,25,y+4,col,3)
 elif style==1:
  for y in [1,25]:box(1,y,30,y+5,col,4)
  for x in [3,26]:
   for y in [3,27]:bolt(x,y)
 elif style==2:
  octa(1,1,30,30,7,col[4],col[1]);octa(3,3,28,28,6,col[3],col[5])
  for x in (2,28):
   for y in (2,28):bolt(x,y)
 else:
  for a in (1,24):
   for b in (1,24):box(a,b,a+6,b+6,col,4);bolt(a+2,b+2)
  l((8,2,23,2),col[1]);l((8,29,23,29),col[5])
def color(k):
 if k.startswith('energy'):return [bronze,teal,steel,vio][int(k[-2])]
 return next((v for names,v in [('harvester well spectrum light_seeker',ivory),('depot forge modified_case',bronze),('grow merge hollow_exit',teal),('polar abyss anneal logic',vio),('hollow_relic drifter_cache',gold)] if k in names.split()),steel)
def energy(k,on):
 i,j=map(int,k[-2:]);c=color(k);t=[heat,ice,mint,vio][i];hi=t[6 if on else 4];mid=t[4 if on else 2];ac=gold if i==3 else c
 shell(c,i)
 if j==0:
  if i==0:
   box(4,4,27,26,steel);octa(5,6,26,25,3,K)
   for x in (8,14,20):
    box(x,8,x+3,22,bronze,4);l((x+1,11,x+1,19),hi)
    for y in (9,13,17,21):l((x-1,y,x+4,y),bronze[2]);l((x,y-1,x+3,y-1),bronze[5])
   r((6,23,24,23),mid)
  if i==1:
   rotor(14,15,12,t)
   for y in (9,14,19):box(26,y,29,y+3,steel);p((27,y+1),hi)
   r((9,26,19,27),K);l((11,26,17,26),hi)
  if i==2:
   for x in (8,23):ring(x,16,7);disc(x,16,3,mid);l((x-1,14,x+1,18),hi)
   l((12,16,15,13,16,18,19,16),hi,2)
   for x in (8,17):box(x,4,x+6,7);box(x,24,x+6,27)
  if i==3:
   ring(15,15,13,vio)
   for a in (30,150,270):
    arc(15,15,12,a-26,a+26,GOLD,2);g([ray(15,15,9,a-24),ray(15,15,9,a+24),ray(15,15,4,a+48)],mid)
    l([ray(15,15,9,a-24),ray(15,15,4,a+48)],hi)
   crystal(15,15,3,5,vio if on else gold)
 if j==1:
  if i==0:
   box(6,5,25,26,steel,3);box(12,2,19,5,bronze,5);r((8,7,23,24),K)
   for y in (9,13,17,21):r((10,y,21,y+1),mid);l((10,y,16,y),hi)
  if i==1:
   for x in [5,17]:
    r((x-1,6,x+9,25),D);box(x,4,x+8,7,steel,4);box(x,23,x+8,26,steel,4)
    glass(x,8,x+8,22,t);r((x+3,11 if on else 17,x+6,20),mid);l((x+3,11 if on else 17,x+3,20),hi)
  if i==2:
   for x in (6,13,20):
    box(x,5,x+5,26,steel,2);box(x,4,x+5,7,ivory,4);box(x,24,x+5,27,ivory,4)
    for y in range(9,24,3):r((x+1,y,x+3,y+1),mid);p((x+1,y),hi)
  if i==3:
   octa(5,2,26,29,5,K,gold[4]);crystal(16,15,6,11,vio);l((15,9,15,18),hi)
   for x in [7,23]:
    for y in range(10,23,3):l((x,y,x+1,y),GOLD if y>=16 or on else M)
   for y in (4,25):box(12,y,19,y+2,gold,4)
 if j==2:
  if i==0:
   r((5,4,26,25),D);box(6,5,25,10,steel);box(12,10,19,14,steel,4)
   box(7,19,24,24,bronze,4);r((10,17,21,18),mid);l((11,17,20,17),hi)
  if i==1:
   r((2,6,29,24),K)
   for y in (7,17):
    box(5,y,26,y+6,steel,4)
    for x in (6,12,18,24):l((x,y,x,y+5),D)
    l((8,y+2,23,y+2),I)
   l((6,15,25,15),hi)
  if i==2:
   octa(4,4,27,27,4,D,K)
   for x in (6,22):box(x,7,x+3,24,steel)
   box(7,8,24,11,steel,4);box(12,7,18,13,teal,4);r((14,14,16,20),mid);p((15,20),hi)
   box(10,21,21,24,steel);l((12,20,19,20),hi)
  if i==3:
   octa(2,5,29,26,5,D,GOLD)
   for x in [5,21]:
    box(x,10,x+5,21,steel,4);box(x+1,13,x+4,18,gold,4)
   for x,dx in [(10,1),(21,-1)]:
    for y in (11,20):l((x,y,x+3*dx,y,x+3*dx,15 if y<15 else 16),I,2)
   l((10,16,21,16),hi);l((15,9,15,22),gold[5] if on else gold[3],2)
   for y in (4,26):l((11,y,20,y),GOLD)
 for v in range(i+1):
  x=15-2*i+v*4;r((x,28,x+2,30),K);l((x,29,x+1,29),ac[5] if not on else hi)
GOLD=gold[4]
def face(k,on):
 if k.startswith('energy'):return energy(k,on)
 c=color(k);h=ice[5 if on else 3];v=vio[5 if on else 3];a=gold[5 if on else 3];f=heat[5 if on else 3]
 style={'well':2,'abyss':3,'anneal':0,'spectrum':1,'modified_case':0,'harvester':1,'merge':3,'parallel':2,'grow':1,'forge':0,'kettle':3,'polar':0,'logic':2,'vault':0,'depot':1,'light_seeker':2}
 shell(c,style.get(k,3))
 if k=='well':
  ring(15,15,13,steel)
  for y in (12,16,20):
   e((7,y-4,23,y+4),D,h);e((10,y-2,20,y+2),K,teal[3])
  r((14,6,16,18),ice[2]);l((15,6,15,18),h);p((15,18),W)
  for x in (4,24):box(x,13,x+2,17,gold,4)
 elif k=='abyss':
  disc(15,15,14,K);arc(15,15,13,120,320,v,2);arc(15,15,11,190,360,vio[5],2);arc(15,15,10,300,465,v,1)
  for i in range(3):
   l((1,21+i,7,19+i,15,18+i,25,15+i,30,11+i),[gold[5],a,bronze[3]][i])
  disc(16,14,6,'#04030b');arc(16,14,7,195,300,vio[4]);p((6,13),I);p((22,22),GOLD)
 elif k=='anneal':
  octa(4,3,27,28,4,K,c[5])
  for x in [7,21]:
   box(x,7,x+3,24,steel,3)
   for y in (9,13,17,21):l((x-1,y,x+4,y),f)
  crystal(15,15,4,9,gold);l((14,9,14,16),W)
  for y in (4,25):box(12,y,19,y+2,steel,4)
 elif k=='spectrum':
  r((2,6,29,25),K)
  for x,m,q in [(6,6,ice),(11,8,teal),(16,11,vio),(21,8,teal),(26,6,ice)]:
   e((x-3,15-m,x+3,15+m),D,q[4]);arc(x,15,2,90,260,q[4])
  l((1,16,30,16),bronze[4]);l((0,15,31,15),a);p((16,15),W)
 elif k=='modified_case':
  box(0,0,31,31,ivory,4);r((2,2,29,29),bronze[3])
  for x in (3,9,15,21,27):
   box(x,3,min(29,x+5),28,bronze,4)
  for x in (0,28):box(x,1,x+3,30,steel,5);bolt(x+1,6);bolt(x+1,25)
  r((1,11,30,14),D);box(0,10,31,12,steel,5);box(1,27,30,30,steel,5);box(11,10,20,21,steel,5)
  r((13,13,18,18),D);l((14,14,17,14),h);l((15,15,15,17),L)
 elif k=='harvester':
  octa(2,3,29,26,4,K,steel[3])
  for i in range(5):
   l((4+i*5,21,7+i*5,10),ice[2],3);l((4+i*5,21,7+i*5,10),h)
  for y in (9,15,21):l((4,y,27,y),steel[3])
  disc(15,9,6,bronze[1],GOLD);disc(15,9,4,gold[4]);disc(14,8,2,gold[6 if on else 5]);l((9,25,22,25),h)
 elif k=='merge':
  octa(2,3,29,28,6,D,K)
  for x,b,c1 in [(6,13,h),(15,16,v),(25,18,a)]:
   l((x,7,x,12,b,19,b,25),K,4);l((x,7,x,12,b,19,b,25),c1,2)
   box(x-2,5,x+2,9,steel,4);l((x-1,7,x+1,7),c1)
  box(10,21,21,27,steel,4);r((13,22,18,25),K);l((14,24,17,24),a)
 elif k=='parallel':
  octa(3,3,28,28,6,K,steel[2])
  for angle in range(0,360,90):
   q=ray(15,15,10,angle);x,y=q
   l([(15,15),q],M,4);l([(15,15),q],h)
   box(x-3,y-3,x+3,y+3,steel);r((x-1,y-1,x+1,y+1),[a,h,v,mint[4]][angle//90])
  disc(15,15,5,D,L);disc(15,15,3,vio[3],v);p((15,15),W)
 elif k=='grow':
  for x,y,co in [(6,16,ice),(15,14,vio),(24,17,mint)]:
   glass(x-4,5,x+4,26,teal)
   crystal(x,y,3,23-y,co);box(x-4,24,x+4,27,steel,4);box(x-3,3,x+3,6,steel)
   l((x-1,25,x+1,25),h);p((x+2,9),I)
 elif k=='forge':
  r((5,3,26,27),K);box(7,3,24,8,steel,4);box(12,8,19,11,steel);box(8,11,23,14,steel,4)
  for j in (0,1,2):r((7+j*2,16+j,24-j*2,23-j),[heat[2],heat[3],f][j])
  box(6,23,25,26,bronze,4)
  for x in [1,27]:
   for y in [7,12,17,22]:l((x,y,x+3,y-2),gold[5],2)
 elif k=='kettle':
  octa(3,4,28,28,5,D,K)
  for y,wid in [(22,6),(19,9),(16,11),(13,11),(10,9),(7,6)]:
   box(15-wid,y,15+wid,y+3,steel,3);l((16-wid,y+2,14+wid,y+2),v)
  box(10,4,20,8,steel,4);glass(13,10,17,22,vio);l((15,13,15,20),h)
  for x in (9,18):box(x,25,x+3,27,bronze)
 elif k=='polar':
  for j in range(6):
   y=4+4*j;box(5,y,26,y+3,vio,3);l((7,y+1,24,y+1),v if j%2 else h)
  l((14,2,14,29),K,4);l((14,4,14,27),vio[5]);box(12,11,18,19,steel,3);r((14,13,16,17),v)
 elif k=='logic':
  octa(4,4,27,27,4,D,K)
  for i in range(3):
   for j in range(3):
    x=6+i*7;y=6+j*7;box(x,y,x+5,y+5,vio,4);r((x+1,y+1,x+4,y+4),K)
    l((x+2,y+2,x+3,y+3),h if i==j else v,2)
  for x in (8,15,22):l((x,1,x,5),GOLD);l((x,26,x,30),GOLD)
 elif k=='vault':
  for i in range(4):
   y=3+i*7;box(4,y,27,y+5,steel,3);r((7,y+1,20,y+3),D);l((9,y+2,18-i*2,y+2),L);l((23,y+2,24,y+2),h if i%2 else GOLD)
  for x in (1,29):l((x,7,x,24),D)
 elif k=='depot':
  r((2,5,29,27),D)
  for y in (6,10,14,18):box(4,y,27,y+3,steel,3)
  for x in range(5,27,6):l((x,22,x+3,20),gold[5],2)
  for x in (2,26):box(x,6,x+3,26,bronze,4)
  r((8,24,23,25),K);l((12,25,19,25),a)
 elif k=='light_seeker':
  octa(3,5,28,26,5,D,K)
  for angle in [15,135,255]:arc(15,16,11,angle,angle+82,GOLD)
  for i,j in [(8,15),(12,19),(16,12),(22,14),(19,21)]:
   disc(i,j,1,h);p((i,j),W)
  l((8,15,12,19,16,12,22,14,19,21),ice[4] if on else L)
  l((16,9,16,15),I);l((14,12,18,12),I);p((16,12),W)
 elif k=='drifter_cache':
  for x in (2,23):box(x,3,x+6,28,gold,3);vents(x+1,10,4,4)
  box(8,2,23,29,steel,3);octa(10,5,21,26,3,D,K);crystal(15,15,4,8,ice)
 elif k.startswith('hollow') or k=='broken_monument':
  broken=k=='broken_monument';relic=k=='hollow_relic'
  start(32,steel[1])
  for x,wid in [(0,4),(5,5),(11,9),(21,5),(27,4)]:box(x,0,x+wid,31,steel,2 if wid==9 else 3)
  box(0,0,31,4,ivory,5);box(0,26,31,31,steel,4)
  if relic:
   octa(7,4,24,26,5,K,GOLD);crystal(15,14,5,9,gold);l((14,9,14,17),W)
   for x in [3,28]:l((x,5,x,24),GOLD)
  else:
   for y in (10,15,20):l((7,y-3,15,y+1,24,y-3),teal[4] if broken or y!=15 else ice[5],2)
   if broken:
    g([(0,0),(28,0),(24,8),(16,6),(13,12),(8,7),(0,14)],K)
    l((13,11,17,15,14,19,19,23,15,31),K,3);l((12,10,16,15,13,19),vio[4])
 else:raise ValueError(k)


keys=[f'energy{i}{j}' for i in range(4) for j in range(3)]+'modified_case harvester polar well merge parallel grow forge kettle abyss anneal logic spectrum depot vault light_seeker hollow_exit hollow_relic broken_monument drifter_cache'.split()
def panel(k,top):
 c=color(k);n=keys.index(k);i,j=divmod(n,3)
 shell(c,i if n<12 else n%4)
 if n<12:
  a=[heat,ice,mint,vio][i]
  if j==0:
   if top:rotor(15,15,9+i,a)
   else:
    for x in range(6,24,6):
     box(x,5,x+4,26,c);vents(x+1,8,2,3+i);l((x+1,23,x+3,23),a[4])
   for x in (2,27):box(x,10-i,x+2,21+i,bronze,4)
  elif j==1:
   if top:
    for x in (9,22):
     ring(x,15,6,bronze);disc(x,15,3,bronze[3]);l((x-2,15,x+2,15),W)
     if x==9:l((x,13,x,17),W)
    for y in (5,25):l((9-i*2,y,22+i*2,y),a[4],2)
   else:
    for t in range(i+2):
     y=round(6+t*16/(i+1));box(5,y,26,y+4,c,4);r((8,y+1,23,y+2),D);l((9,y+1,15+i*2,y+1),a[4])
  else:
   for x in (5,22):box(x,4,x+4,27,c,4);vents(x+1,8,2,5)
   if top:
    r((10,5,21,26),K)
    for y in range(7,26,4):
     l((11,y,20,y),L,2);l((11,y,20,y),S)
    for t in range(i+1):l((6,6+t*4,8,6+t*4),a[5])
   else:
    for t in range(i+1):
     y=16-i*2+t*4;l((10,y-2,15,y+1,21,y-2),K,3);l((10,y-2,15,y+1,21,y-2),a[4])
 elif k in ('depot','modified_case','vault','drifter_cache'):
  for t in range(4):
   y=4+t*6;box(3,y,28,y+5,c,3+(t+n)%2)
  for x in (6,23):box(x,1,x+2,30,steel,4)
  if top:
   box(9,10,22,20,steel);glass(11,12,20,18,gold if k=='drifter_cache' else teal)
  else:vents(11,11,9,3)
 elif n>=28:
  for t in range(3):
   a=t*4+3;octa(a,a,31-a,31-a,3,c[3-t],c[5-t])
  if k=='broken_monument':l((0,8,13,15,10,19,20,24,16,31),K,3)
  else:crystal(16,15,4,6,gold if n==29 else ice)
 elif k in ('well','abyss','light_seeker','anneal','kettle','forge','grow','harvester'):
  a={'forge':heat,'grow':mint,'anneal':rose,'abyss':vio,'harvester':gold,'kettle':gold}.get(k,ice)
  if top:
   ring(15,15,12,c);disc(15,15,7,a[1],a[3])
   for t in range(0,360,45 if n%2 else 90):arc(15,15,9,t,t+20,a[5],2)
   if k in ('light_seeker','harvester','grow'):crystal(15,15,4,7,a)
   elif k in ('forge','anneal','kettle'):vents(11,11,8,4)
   else:disc(15,15,5,K,a[4])
  else:
   for x in (5,21):
    box(x,4,x+5,27,c,4);glass(x,8,x+5,23,a)
   vents(12,7,7,3+n%4)
 else:
  for t in range(4):
   y=6+t*6;l((4,y,10,y,14,y-4,27,y-4),c[1],2);disc(6,y,2,bronze[4],D);disc(25,y-4,1,I)
  if top:
   octa(6,6,25,25,4,K,I);crystal(16,15,4+n%3,8,vio if n%2 else ice)
  else:box(10,5,21,26,c);vents(12,8,7,5)
 if k=='vault':
  if top:
   ring(15,15,11);ring(15,15,6,bronze)
   for t in range(0,360,90):l([ray(15,15,3,t),ray(15,15,8,t)],I,2)
  else:
   for y in [6,13,20]:box(4,y,27,y+5,c,4);l((11,y+2,20,y+2),D,2)
 if k=='depot':
  for u in (6,24):l((u,4,30-u,26),K,4);l((u,4,30-u,26),bronze[5],2)
  box(12,12,19,19,steel,4)
 if k=='drifter_cache':
  for y in (7,21):
   for x in range(3,27,4):l((x,y+3,x+3,y),D,2)
  if top:glass(7,11,24,19,ice)
 if k=='logic':
  box(6,6,25,25,vio,2)
  for x in (8,14,20):
   for y in (8,14,20):box(x,y,x+4,y+4,teal if x==y else vio,4)
 if k=='spectrum':
  box(5,5,26,26,steel,2)
  for x,a in enumerate([rose,heat,gold,mint,ice,vio]):
   u=7+x*3;l((u,21-x,u+2,11-x//2),a[4],2);p((u+2,11-x//2),a[6])
 if k=='parallel':
  for x in (6,18):box(x,4,x+7,27,steel,4);glass(x+1,7,x+6,24,vio if x==6 else ice)
 if k=='merge':
  octa(4,4,27,27,4,D,c[4])
  for x in (7,24):l((x,6,x,11,15,17,15,25),ice[4] if x==7 else GOLD,3)
 if k=='light_seeker':
  ring(15,15,12,ivory);disc(15,15,7,ice[2],ice[4]);disc(15,15,5,K);disc(12,12,2,W);p((19,18),ice[5])
 if k=='grow' and top:
  for x in (9,15,21):crystal(x,16,3,9 if x==15 else 6,mint)
 if k=='kettle':
  if top:
   ring(15,15,10,bronze);disc(15,15,6,heat[2],gold[4]);arc(15,15,4,35,270,heat[5],2)
  else:
   for y in [8,15,22]:box(3,y,28,y+3,bronze,4)
 if k=='anneal' and not top:
  for y in [6,12,18]:l((6,y,15,y+5,25,y),rose[4],2)
 if k=='abyss' and not top:
  ring(15,15,11,vio);arc(15,15,7,165,305,GOLD,2)
 # recessed identification pins
 for t in range(5):
  if n&(1<<t):l((7+4*t,28,8+4*t,28),GOLD if top else I)
def blocks():
 (B/'r61').mkdir(exist_ok=True)
 start();box(0,0,31,31);box(3,3,28,28,steel,2);vents(7,6,17,7);im.save(B/'r61/base.png')
 for k in keys:
  for s in ('top','side'):
   panel(k,s=='top');im.save(B/f'r61/{k}_{s}.png')
  for on in range(1 if k in keys[-4:] else 2):
   name=k+('_lit' if on else '')
   path=A/f'models/block/{name}.json'
   assert path.exists(),name
   face(k,on)
   if on:l((13,2,18,2),ice[5],2);l((14,2,17,2),W)
   im.save(B/(name+'.png'))
   fr=ns+'block/'+name;part=ns+'block/r61/'+k
   put(path,dict(parent='minecraft:block/cube',textures=dict(particle=fr,north=fr,south=fr,up=part+'_top',down=ns+'block/r61/base',east=part+'_side',west=part+'_side')))
if __name__=='__main__':blocks()

def item(k):im.save(A/f'textures/item/{k}.png')
def tool(t,j):
 start(16,None)
 c=[steel,ice,vio][t];a=[ice,vio,gold][t];b=[bronze,vio,steel][t]
 def edge(q):
  g(q,c[3],c[0]);l(q[:3],c[6]);l(q[2:4],c[5]);l(q[4:6],a[4])
 x=5 if j==0 else 10
 l((1,14,x,15-x),K,4);l((1,14,x,15-x),b[3],2);l((1,13,x,14-x),b[5])
 for u in range(2,x,3):l((u-1,15-u,u,16-u),a[4])
 if j==0:
  edge([[(5,8),(12,1),(15,0),(14,4),(7,11),(5,10)],[(4,8),(10,2),(15,0),(13,5),(8,10),(7,8),(5,10)],[(3,8),(4,5),(10,0),(15,0),(15,5),(9,11),(7,12)]][t])
  l((6,9,13,2),a[4 if t!=1 else 6]);l((2,7,8,13),K,3);l((2,6,9,13),b[5],2)
  if t==1:l((1,9,2,5,6,5),ice[5]);l((10,9,10,13,6,14),ice[5])
  if t==2:disc(5,10,2,gold[4],K);p((5,10),W)
 elif j==1:
  edge([[(3,1),(9,1),(14,6),(15,12),(12,8),(8,4),(5,3)],[(1,3),(7,0),(11,2),(15,7),(13,14),(12,8),(8,4),(5,4)],[(1,5),(3,0),(9,0),(15,6),(15,13),(12,15),(12,9),(7,4),(4,4)]][t])
  l((8,3,12,7),a[5],2);p((10,5),K)
  if t==1:l((2,6,6,3),vio[5]);l((9,8,10,12),ice[5])
 elif j==2:
  edge([[(5,1),(11,1),(15,5),(14,10),(11,12),(8,7),(9,5)],[(3,0),(10,1),(14,5),(15,12),(11,9),(9,6),(5,6)],[(1,4),(5,0),(11,0),(15,4),(15,11),(11,14),(9,9),(10,6),(6,6)]][t])
  l((7,7,12,2),b[4],2);l((9,5,10,6),a[5])
  if t==2:l((2,3,6,1),I,2);l((11,12,14,8),I,2)
 elif j==3:
  edge([[(7,6),(8,2),(13,0),(15,3),(12,8),(9,8)],[(7,7),(9,2),(15,0),(14,6),(9,9),(9,6)],[(6,5),(6,1),(13,0),(15,2),(14,9),(10,10),(6,7)]][t])
  l((8,7,12,3),a[5],2)
 else:
  edge([[(3,1),(9,1),(13,5),(11,7),(8,4),(5,4)],[(1,0),(8,1),(13,6),(10,8),(7,5),(3,4)],[(2,7),(2,1),(9,0),(14,5),(12,8),(8,5),(5,5)]][t])
  l((8,3,12,7),a[5],2)
  if t==1:l((3,6,8,6),ice[5])
 item(['iron','light','alloy'][t]+str(j))
def armor(t,j):
 start(16,None);c=vio if t else steel;a=gold if t else ice
 if j==5:
  octa(1,2,14,13,3,c[3],K);l((2,6,5,3,10,3,13,6),c[5],2)
  r((4,8,11,14),(0,0,0,0));l((3,7,12,7),K,2);l((4,8,11,8),a[4])
  if t:
   for x in (1,12):box(x,5,x+2,14,c)
   g([(4,3),(7,0),(11,3),(8,10)],a[4]);l((7,2,7,6),W)
  else:l((2,9,2,11),I);l((13,9,13,11),I)
 if j==6:
  g([(0,3),(4,1),(6,4),(9,4),(11,1),(15,3),(15,7),(12,7),(12,14),(3,14),(3,7),(0,7)],c[3],K)
  for y in [5,9]:l((3,y,7,y+2,12,y),c[5],2)
  if t:
   for x in (0,11):box(x,1,x+4,7,c,4);l((x,3,x+4,3),GOLD)
   crystal(8,8,3,4,gold)
  else:l((4,5,7,7,11,5),a[4]);l((4,12,11,12),L)
 if j==7:
  box(2,1,13,5,c);box(6,2,9,4,a,4)
  for x in (2,9):
   box(x,5,x+4,14,c);l((x+1,7,x+3,7),a[4])
   if t:box(x-1,8,x+5,12,c,4);l((x,10,x+3,10),GOLD)
 if j==8:
  for x in (0,8):
   box(x+2,3,x+6,12,c);box(x,10,x+6,14,c,4);l((x+2,5,x+5,5),a[5])
   if t:box(x+1,1,x+7,6,c,4);l((x+2,3,x+6,3),GOLD);l((x,13,x+5,13),GOLD)
 item(('alloy' if t else 'iron')+str(j))
def worn(t,layer):
 start(64,None,32);c=vio if t else steel;a=gold if t else ice
 def strip(x,y,w,h):
  r((x,y,x+w-1,y+h-1),c[3]);l((x,y,x,y+h-1),c[4]);l((x+w-1,y,x+w-1,y+h-1),c[2]);l((x,y,x+w-1,y),c[5]);l((x,y+h-1,x+w-1,y+h-1),D)
 if layer==1:
  for x in [0,8,16,24]:
   strip(x,8,8,8);l((x,11,x+7,11),c[1]);l((x,12,x+7,12),a[4])
  strip(8,0,8,8);strip(16,0,8,8);r((9,12,14,15),(0,0,0,0));l((9,11,14,11),a[5])
  if t:l((11,0,11,10),GOLD,2);l((11,11,11,13),GOLD)
  for x in [20,28]:strip(x,16,8,4)
  for x,w in [(16,4),(20,8),(28,4),(32,8)]:strip(x,20,w,12)
  for x in (20,32):
   for y in [21,25]:l((x,y,x+3,y+2,x+4,y+2,x+7,y),c[5],2)
   l((x,21,x+3,23,x+4,23,x+7,21),a[4])
   if t:crystal(x+4,24,2,3,a)
  for x in [44,48]:strip(x,16,4,4)
  for x in range(40,56,4):
   strip(x,20,4,7 if t else 5);l((x,22,x+3,22),a[4])
   strip(x,28,4,3)
  strip(8,16,4,4)
  for x in range(0,16,4):
   strip(x,26,4,6);l((x,27,x+3,27),a[4])
   if t:l((x,30,x+3,30),GOLD)
 else:
  r((16,28,39,31),c[1]);box(22,28,25,31,a,4)
  strip(4,16,4,4)
  for x in range(0,16,4):
   strip(x,20,4,11);l((x,23,x+3,23),c[2])
   if t or x==4:box(x,24,x+3,27,c,4);l((x+1,25,x+2,25),a[4])
 path=A/'textures/models/armor';path.mkdir(parents=True,exist_ok=True)
 im.save(path/(('alloy' if t else 'iron')+f'_{layer}.png'))
if __name__=='__main__':
 for t in range(3):
  for j in range(5):tool(t,j)
 for t in range(2):
  for j in range(5,9):armor(t,j)
  for layer in [1,2]:worn(t,layer)

def materials():
 start(16,None)
 for x in [4,8,12]:
  l((x,3,x-3,10,x,13),bronze[4],2);l((x,3,x+2,6,x,13),bronze[2],2);l((x-1,4,x+1,4),gold[5])
 l((1,9,14,6),steel[2],3);l((1,8,14,5),I)
 for x in (4,8,12):l((x+1,6,x-1,12),bronze[4],2);p((x,9),gold[5])
 item('precision_coil')
 start(16,None);arc(7,7,7,40,316,vio[3],4);arc(7,7,6,40,316,vio[5]);crystal(8,7,2,4,ice)
 for y in (1,10):box(10,y,14,y+4,gold,4)
 item('gravity_coil')
 start(16,None)
 for y in [4,1]:
  g([(0,y+6),(5,y),(15,y+2),(10,y+8)],vio[3],K);l((1,y+5,5,y,14,y+2),vio[5]);l((3,y+6,10,y+7,14,y+3),gold[4]);l((6,y+2,4,y+5),I)
 item('phase_alloy_plate')
 start(16,None);octa(1,3,14,12,3,vio[2],K);l((2,6,5,3,10,3,13,6),I)
 for x,c in zip((4,7,10),(rose,gold,ice)):
  l((x,6,x,10),c[4],2);p((x,6),W);l((x,12,x,14),GOLD)
 item('guidebase')
 start(16,None);ring(7,7,7,teal);disc(7,7,4,ice[3]);arc(7,7,3,150,290,ice[5],2);disc(8,8,2,ice[1]);p((6,5),W);box(10,10,15,13,bronze);l((2,14,12,14),L,2)
 item('mode')
 start(16,None);disc(7,8,5,K,vio[4]);arc(7,8,4,170,310,rose[4],2)
 l((0,13,4,11,10,9,14,5,15,2),rose[4],2);l((3,12,11,8),vio[5]);l((11,0,11,4),W);l((9,2,13,2),W);p((1,5),vio[5])
 item('anti')
if __name__=='__main__':materials()
