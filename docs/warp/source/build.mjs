import fs from 'node:fs';
import {encodePNG} from './png.mjs';
import {fileURLToPath} from 'node:url';
process.chdir(fileURLToPath(new URL('../',import.meta.url)));
const read=p=>fs.readFileSync(p,'utf8'),png=p=>'data:image/png;base64,'+fs.readFileSync(p).toString('base64');
const base='../../build/warp/assets/void_aperture/',path='void_aperture:block/',id=['warp_station','link_station','field_crystal'];
const write=(p,data)=>{fs.mkdirSync(base+p.substring(0,p.lastIndexOf('/')),{recursive:true});fs.writeFileSync(base+p,data)};
const save=(p,data)=>write(p+'.json',JSON.stringify(data,null,2));
const palette={
dark:['12192b','19243b','21314b','2b3e55','40556d'],
steel:['23354c','3c5472','52718b','7694aa','9cbacd'],
shell:['475f7c','7999ad','a8c0cd','c3d7db','ecf5f1'],
copper:['6a3b32','a15739','c27745','e39757','ffc881'],
blue:['065178','008ca7','0fd2df','63f7f5','daffff'],
amber:['923519','e65e2b','ff9831','ffbf53','fff1ad'],
gem:['392a8e','5149d7','7087ff','a1cbff','e9f5ff'],
white:['449eb3','83e7f4','b8fdff','e6ffff','ffffff']};
let atlas={},models=[];
for(const [key,pal] of Object.entries(palette)){
 const bytes=new Uint8Array(16*16*4);
 for(let x=0;x<16;x++)for(let y=0;y<16;y++){
  const hash=(x*131+y*17+x*y*79)%41;
  let grade=hash<4?1:hash>33?3:2;
  if(x===0||y===0)grade=3;
  if(x===15||y===15)grade=0;
  if((x===1||x===14)&&(y===1||y===14))grade=0;
  if(key==='gem'||key==='blue'||key==='white'||key==='amber')grade=x*.76+y*.25<4?4:x*.76+y*.25<7?3:x*.76+y*.25>12?1:2;
  const c=parseInt(pal[grade],16);
  bytes.set([c>>16,c>>8&255,c&255,255],(y*16+x)*4)
 }
 const name='warp_'+key, f='textures/block/'+name+'.png';
 write(f,encodePNG(16,16,bytes));atlas[key]=png(base+f)
}
for(let index=0;index<3;index++){
 const elements=[], textures={particle:path+'warp_dark'};
 const emit=(x,y,z,w,h,d,key)=>{
   const from=[x,y,z],to=[x+w,y+h,z+d],faces={};
   textures[key]=path+'warp_'+key;
   if(from.some(v=>v<0)||to.some(v=>v>16)||Math.min(w,h,d)<=0)throw Error('model bounds');
   for(let f of ['north','south','east','west','up','down']){
    const W=['east','west'].includes(f)?d:w,H=['up','down'].includes(f)?d:h;
    faces[f]={texture:'#'+key,uv:['blue','gem','amber','white'].includes(key)?[0,0,16,16]:[0,0,Math.max(2,W),Math.max(2,H)]};
   }
   elements.push({from,to,faces})
 };
 function four(x,y,z,w,h,d,key){
  for(let i=0;i<4;i++){emit(x,y,z,w,h,d,key);[x,z,w,d]=[16-z-d,x,d,w]}
 }
 function mid(y,w,h,key){emit(8-w/2,y,8-w/2,w,h,w,key)}
 const tone=['blue','amber','gem'][index];
 mid(0,index===2?10:13.8,2,'dark');
 if(index===0){
  mid(2,13.8,1,tone);mid(3,13.9,3,'steel');mid(6,12,1,'dark');
  mid(7,10,1,'copper');mid(8,8,1,'dark');mid(9,6,1,'blue');mid(10,4,1,'white');
  four(0,0,0,4,5,4,'dark');four(.1,5,.1,3.8,4,3.8,'shell');four(1,9,1,3,2,3,'copper');
  four(1,11,1,3,4,3,'steel');four(1,15,1,3,1,3,'blue');
  four(2,6,0,1,3,.5,'blue');four(5,4,.5,6,2,.5,'dark');four(6,5,0,4,1,.5,'blue');
  four(7,7,1,2,1,2,'copper');mid(12,2,1,'blue');mid(13,4,2,'white');mid(15,2,1,'blue');
 }else if(index===1){
  mid(2,13.9,11,'dark');mid(13,14,2,'shell');mid(15,10,.5,'steel');
  four(0,0,0,3,2,3,'steel');four(0,4,0,3,8,3,'steel');four(0,14,0,3,2,3,'steel');four(0,2,0,3,2,3,'copper');four(0,12,0,3,2,3,'copper');
  four(3,3,0,10,2,1,'shell');four(3,11,0,10,2,1,'shell');
  four(4,5,.5,8,6,.5,'steel');four(5,6,.25,6,4,.25,'dark');
  four(6,7,0,1,2,.25,'amber');four(8,7,0,2,2,.25,'amber');
  four(5,14,.25,6,1,.75,'amber');four(6,15.5,4,4,.5,1,'amber');mid(15.5,4,.5,'dark');
 }else{
  mid(2,7,1,'copper');mid(3,6,1,'steel');mid(4,4,1,'blue');
  four(3,2,3,1.5,3,1.5,'shell');four(3,5,3,1.5,1,1.5,'gem');
  mid(6,2,1,'white');mid(7,4,2,'gem');mid(9,6,3,'gem');mid(12,4,2,'gem');mid(14,2,2,'white');
  four(7,9,4.75,1,3,.25,'white');four(7,7,5.75,1,2,.25,'blue')
 }
 const name=id[index],data={parent:'minecraft:block/block',ambientocclusion:false,textures,elements};
 save('models/block/'+name,data);save('models/item/'+name,{parent:path+name});save('blockstates/'+name,{variants:{'':{model:path+name}}});
 models.push(elements.map(e=>[...e.from,...e.to,e.faces.up.texture.slice(1)]))
}
save('lang/zh_cn',Object.fromEntries(id.map((name,i)=>['block.void_aperture.'+name,['折跃站','链接站','能量水晶'][i]])))
const vox=read('../orbit/printing/demo/voxels.csv').trim().split(/\r?\n/).map(l=>l.split(',').map(Number));
vox.find(c=>c[0]===0&&c[1]===2&&c[2]===14)[3]=16;vox.push([0,0,14,17]);
if(new Set(vox.map(c=>c.slice(0,3).join())).size!==2023)throw Error('invalid blueprint');
const data={models,atlas,vox,beam:png('../../src/main/resources/assets/void_aperture/textures/effect/orbit_descent.png'),skins:'vault rib current lock phase aether pupil orbit_command orbit_printer_shell'.split(' ').map(n=>png('../../src/main/resources/assets/void_aperture/textures/block/'+n+'.png'))};
const page=read('source/page.html').replace('/*ENGINE*/',()=> '/*! '+read('../orbit/printing/demo/LICENSE')+' */\n'+read('../orbit/printing/demo/three.min.js')).replace('/*DEMO*/',()=> '/*! '+read('PixelFX/LICENSE')+' */\nconst D='+JSON.stringify(data)+';\n'+read('source/demo.js'));
fs.writeFileSync('../../build/warp/折跃站演示.html',page);
console.log('Built',models.map(a=>a.length),vox.length,Buffer.byteLength(page))
