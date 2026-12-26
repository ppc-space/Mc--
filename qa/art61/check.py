from art import keys,A
from PIL import Image
import subprocess,zipfile,io,json,hashlib,shutil,re
from pathlib import Path
out=Path('../../交接/Dev.6.1')
prior=zipfile.ZipFile(next((out.parent/'Dev.6-R2').glob('*.jar')))
jar=Path('build/libs/void_aperture-0.2.0-dev.6.1-art.jar')
z=zipfile.ZipFile(jar)
assert z.testzip() is None
base='assets/void_aperture/'
protected=[k for k in prior.namelist() if k.startswith('dev/voidaperture/orbitprint/') or k.startswith('assets/') and re.search('warp_|station|prism_station',k)]
assert all(z.read(k)==prior.read(k) for k in protected)
print('Unchanged station entries',len(protected))
seen={};shapes={}
for k in z.namelist():
 if not k.startswith(base+'textures/') or not k.endswith('.png') or not ('/block/' in k or '/item/' in k):continue
 v=Image.open(io.BytesIO(z.read(k))).convert('RGBA')
 for table,data in [(seen,v),(shapes,v.getchannel('A'))]:
  if table is shapes and ('/item/' not in k or 'compass' in k):continue
  tag=(data.size,data.tobytes());assert tag not in table,(k,table.get(tag));table[tag]=k
print('Unique block and item textures',len(seen),'unique non-compass item silhouettes',len(shapes))
count=0
for k in keys:
 for v in json.loads(z.read(base+'blockstates/'+k+'.json'))['variants'].values():
  f=base+'models/'+v['model'].split(':')[1]+'.json'
  model=json.loads(z.read(f));count+=1
  assert model['parent']=='minecraft:block/cube'
  assert set(model['textures'])==set('north south up down east west particle'.split())
  for tex in model['textures'].values():
   pic=Image.open(io.BytesIO(z.read(base+'textures/'+tex.split(':')[1]+'.png'))).convert('RGBA')
   assert pic.size==(32,32) and pic.getchannel('A').getextrema()==(255,255)
print('Checked six faces and particle refs',count)
for k in ['iron','alloy']:
 for i in [1,2]:
  assert Image.open(io.BytesIO(z.read(base+f'textures/models/armor/{k}_{i}.png'))).size==(64,32)
with zipfile.ZipFile(out/'Dev.6.1-Art-Pack.zip','w',8) as pack:
 pack.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':15,'description':'Void Aperture | Dev.6.1 Art for Dev.6-R2'}}))
 for k in z.namelist():
  if not k.startswith(base) or k.endswith('/') or k in prior.namelist() and z.read(k)==prior.read(k):continue
  assert z.read(k)==(A/k[len(base):]).read_bytes(),k
  pack.writestr(k,z.read(k))
 print('Resource pack entries',len(pack.namelist()))
shutil.copy2(jar,out/jar.name)
with zipfile.ZipFile(out/'Dev.6.1-source.zip','w',8) as src:
 for k in subprocess.check_output(['git','ls-files','-co','--exclude-standard','-z']).decode().split(chr(0)):
  if k and (k.startswith(('src/','gradle/','docs/','qa/')) or '/' not in k) and Path(k).is_file() and not k.endswith('.pyc'):src.write(k)
print('JAR SHA256',hashlib.sha256(jar.read_bytes()).hexdigest())
