"""Regenerate the original 16px compass textures and variant JSON."""
import json, math
from pathlib import Path
from PIL import Image, ImageDraw

root = Path('src/main/resources/assets/void_aperture')
data = Path('src/main/resources/data/void_aperture')
name='black_hole_compass'

def write(base,path,doc):
    dst=base/path;dst.parent.mkdir(parents=True,exist_ok=True)
    dst.write_text(json.dumps(doc,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')

def texture(path,im):
    dst=root/path;dst.parent.mkdir(parents=True,exist_ok=True);im.save(dst)

def dial(opaque=False):
    im=Image.new('RGBA',(16,16), '#151620' if opaque else (0,0,0,0))
    dr=ImageDraw.Draw(im)
    if opaque:
        dr.rectangle((0,0,15,15),outline='#463939',width=2)
        dr.point(((1,1),(14,1),(1,14),(14,14)), fill='#c59370')
    dr.ellipse((1,1,14,14),fill='#202432',outline='#0d0f18')
    dr.ellipse((2,2,13,13),fill='#272440',outline='#b58a69')
    dr.ellipse((4,4,11,11),fill='#222139',outline='#554673')
    dr.point(((8,3),(12,8),(3,8),(8,12)),fill='#c0a9e7')
    return im
im=dial(); ImageDraw.Draw(im).rectangle((6,7,9,8),fill='#ac9abb')
texture(f'textures/item/{name}_none.png',im)
im=dial(); ImageDraw.Draw(im).polygon([(8,4),(11,7),(8,11),(5,7)],fill='#9970d9',outline='#e6b8ff')
texture(f'textures/item/{name}_vertical.png',im)
im=dial(True); ImageDraw.Draw(im).rectangle((7,7,8,8),fill='#3e354e')
texture(f'textures/block/{name}_top.png',im)
im=Image.new('RGBA',(16,16),'#212131')
dr=ImageDraw.Draw(im)
dr.rectangle((0,0,15,15),outline='#503d41',width=2)
dr.line((2,4,13,4),fill='#3f3243');dr.line((2,11,13,11),fill='#3f3243')
dr.rectangle((6,6,9,9),fill='#ad79c5',outline='#3c2a4a')
texture(f'textures/block/{name}_side.png',im)
for angle in range(16):
    im=dial();dr=ImageDraw.Draw(im)
    rad=-angle*2*math.pi/16
    def xy(f,s):
        return (round(7.5+math.sin(rad)*f+math.cos(rad)*s),round(7.5-math.cos(rad)*f+math.sin(rad)*s))
    dr.line([xy(-3,0),xy(4,0)],fill='#b073e2',width=2)
    dr.polygon([xy(5,0),xy(1,-1.8),xy(1,1.8)],fill='#f8d0ff')
    dr.point((8,8),fill='#e1ac72')
    texture(f'textures/item/{name}_{angle:02d}.png',im)
def item(t):return {'parent':'minecraft:item/generated','textures':{'layer0':f'void_aperture:item/{name}_{t}'}}
main=item('none')
codes=[f'{a:02d}' for a in range(16)]+['vertical']
main['overrides']=[{'predicate':{'void_aperture:black_hole_bearing':n/17},
    'model':f'void_aperture:item/{name}_{t}'} for n,t in enumerate(codes,1)]
write(root,f'models/item/{name}.json',main)
for t in codes:write(root,f'models/item/{name}_{t}.json',item(t))
write(root,f'models/block/{name}.json',{'parent':'minecraft:block/cube_bottom_top','textures':{
    'top':f'void_aperture:block/{name}_top','side':f'void_aperture:block/{name}_side','bottom':f'void_aperture:block/{name}_side'}})
write(root,f'blockstates/{name}.json',{'variants':{'':{'model':f'void_aperture:block/{name}'}}})
write(data,f'recipes/{name}.json',{'type':'minecraft:crafting_shapeless','category':'equipment','ingredients':[
    {'type':'forge:nbt','item':'minecraft:compass'},{'type':'forge:nbt','item':'minecraft:copper_ingot'},
    {'type':'forge:nbt','item':'minecraft:amethyst_shard'}],'result':{'item':f'void_aperture:{name}'}})
write(data,f'loot_tables/blocks/{name}.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':f'void_aperture:{name}'}],
    'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
