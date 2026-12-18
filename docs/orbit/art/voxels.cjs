// Pixel art for the physical formed station. Run last, after collection.cjs.
const fs=require('fs'),sharp=require('sharp'),path=require('path');
const root=path.resolve(__dirname,'../../../src/main/resources/assets/void_aperture');
const json=(name,v)=>fs.writeFileSync(root+'/'+name+'.json',JSON.stringify(v,null,2)+'\n');
const ns='void_aperture:block/',variants={};
const names=['reality_frame',...Array(4).fill('orbit_lens'),...Array(4).fill('orbit_beacon'),
 'vault','rib','current','lock','phase','aether','pupil'];
const pal=['354452','515e70','788597','8897aa','a8b6c8','c9d3df','ebfaff','657487','8e9eb1','b7c5d4','dae4ea','538995','87c8d2','c0eff4','459ba7','84e4e7','caffff','ffffff'];
async function tile(name,id){
 const p=Buffer.alloc(16*16*3);
 function rect(x,y,w,h,c){for(let j=y;j<y+h;j++)for(let i=x;i<x+w;i++)p.writeUIntBE(parseInt(pal[c],16),3*(16*j+i),3)}
 function frame(k,c){rect(k,k,16-k*2,16-k*2,c)}
 function inset(k,c,l,h){frame(k,c);rect(k,k,16-k*2,1,l);rect(k,k,1,16-k*2,l);rect(k,15-k,16-k*2,1,h)}
 function bolts(c){for(const x of [1,13])for(const y of [1,13]){rect(x,y,2,2,0);rect(x,y,1,1,c)}}
 frame(0,1);inset(1,2,4,7);
 if(id===18||id===19){
  // Four folded arms around a white star, with isolated teal corner lamps.
  frame(0,1);frame(1,4);frame(2,0);frame(3,11);frame(4,0);
  for(let x of [0,12])for(let y of [0,12]){
   rect(x,y,4,4,7);rect(x+1,y+1,2,2,15);rect(x+1,y+1,1,1,17)
  }
  for(let j=0;j<4;j++){
   const pixel=(x,y,c)=>{for(let k=0;k<j;k++)[x,y]=[15-y,x];rect(x,y,1,1,c)};
   for(let x=5;x<=10;x++){pixel(x,0,5);pixel(x,1,2)}
   for(let x=6;x<10;x++)pixel(x,2,15);
   pixel(7,3,17);pixel(8,3,17);
   for(let k=0;k<4;k++){pixel(7-k,4+k,15);pixel(8-k,4+k,12)}
   for(let k=0;k<3;k++){pixel(7,5+k,17);pixel(8,5+k,16)}
  }
  frame(6,15);frame(7,17);
  if(id===19){frame(5,14);frame(6,16);frame(7,17)}
 }else if(id===9||id===12){
  inset(0,2,4,1);inset(2,3,5,7);inset(3,3,4,2);
  rect(4,5,2,6,2);rect(10,5,2,6,4);
  if(id===12){rect(0,6,16,4,7);rect(0,7,16,1,5);rect(6,6,4,4,11);rect(7,7,2,2,16)}
  bolts(5);
 }else if(id===10||id===11){
  for(let x of [0,10]){rect(x,0,6,16,2);rect(x+1,0,3,16,3);rect(x+1,0,1,16,4);rect(x+5,0,1,16,7)}
  rect(6,0,4,16,id===11?11:7);rect(7,0,2,16,id===11?15:2);
  if(id===11){rect(7,3,1,10,16);rect(6,7,4,2,16)}
  for(let x of [1,11]){rect(x,0,4,1,5);rect(x,15,4,1,2)}
 }else if(id===13){
  inset(0,3,5,2);rect(0,5,16,6,1);rect(0,7,16,2,12);
  for(let j=0;j<4;j++){rect(7-j,4+j,2+j*2,2,16);rect(7-j,10-j,2+j*2,2,16)}
 }else if(id===14||id===15){
  if(id===14){inset(0,11,12,11);frame(1,12);frame(3,13);frame(5,16)}
  else{frame(0,16);frame(1,17)}
 }else{
  inset(0,14,16,11);inset(1,15,17,12);frame(2,0);frame(3,11);frame(4,0);
  for(let x of [0,13])for(let y of [0,13]){rect(x,y,3,3,6);rect(x+1,y+1,1,1,17)}
  if(id===16){
   for(let j=0;j<6;j++)rect(5,4+j,1+j,1,17);
   rect(5,10,1,1,17);rect(7,9,2,2,16);rect(8,11,2,1,15);
   rect(11,4,1,2,15);rect(10,6,2,1,15);
  }else for(let j=0;j<4;j++){rect(4+j,6+j,1,2,16);rect(11-j,6+j,1,2,16)}
 }
 await sharp(p,{raw:{width:16,height:16,channels:3}}).resize(32,32,{kernel:'nearest'}).png().toFile(root+'/textures/block/'+name+'.png');
}
(async()=>{
 for(let i=0;i<names.length;i++){
  const name=names[i];variants['skin='+i]={model:ns+name};
  if(i>0&&i<9)variants['skin='+i].y=((i-1)%4)*90;
  if(i>=9){
   json('models/block/'+name,{parent:'minecraft:block/cube_all',textures:{all:ns+name}});
   await tile(name,i);
  }
 }
 await tile('orbit_command',18);await tile('orbit_command_top',19);
 json('blockstates/orbit_command',{variants:Object.fromEntries(Array.from({length:16},(_,i)=>['skin='+i,{model:ns+(i===0?'reality_frame':'orbit_command')}]))});
 json('models/block/orbit_command',{parent:'minecraft:block/cube_bottom_top',textures:{side:ns+'orbit_command',top:ns+'orbit_command_top',bottom:ns+'lock'}});
 json('blockstates/orbit_printed_shell',{variants});
 await tile('orbit_printer_shell',16);await tile('orbit_printer_cap',17)
})().catch(e=>{console.error(e);process.exitCode=1})
