// Native Minecraft cuboids. UVs only select a flat colour, including on the raised arrows.
const fs=require('fs'),zlib=require('zlib');
const path='src/main/resources/assets/void_aperture/';
const colors=['100e19','211d30','302a40','393949','555769','838696','adb4c4','d1d6dd',
 'a4662b','dda33c','ffce65','177ba5','19cfe1','87f6ff','934dd7','d78bff'];
const u32=n=>{let b=Buffer.alloc(4);b.writeUInt32BE(n);return b};
function chunk(k,b){
 let p=Buffer.concat([Buffer.from(k),b]);
 return Buffer.concat([u32(b.length),p,u32(zlib.crc32(p))]);
}
const rgb=Buffer.from(colors.map(c=>c.repeat(16)).join(''),'hex');
const raw=Buffer.concat(Array.from({length:256},()=>Buffer.concat([Buffer.of(0),rgb])));
fs.writeFileSync(path+'textures/block/prism_palette.png',Buffer.concat([
 Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([u32(256),u32(256),Buffer.of(8,2,0,0,0)])),
 chunk('IDAT',zlib.deflateSync(raw)),chunk('IEND',Buffer.alloc(0))]));
const file=k=>path+'blockstates/'+k+'.json';
let shell=JSON.parse(fs.readFileSync(file('orbit_printed_shell')));
let consoleBlock=JSON.parse(fs.readFileSync(file('orbit_command')));
for(let id=16;id<=32;id++){
 const model={textures:{particle:'void_aperture:block/prism_palette',swatch:'void_aperture:block/prism_palette'},elements:[]};
 function box(x,y,z,X,Y,Z,c){
   let faces={};
   for(let [side,d] of Object.entries({west:x,east:16-X,down:y,up:16-Y,north:z,south:16-Z})){
     let f={uv:[c+.36,7,c+.64,9],texture:'#swatch'};
     if(d===0)f.cullface=side;
     faces[side]=f;
   }
   model.elements.push({from:[x,y,z],to:[X,Y,Z],faces});
 }
 const band=(y,Y,c,w=0)=>box(w,y,w,16-w,Y,16-w,c);
 function panel(w,y,h,d,c){
   for(let i of [0,1]){
     let lo=i?16:0,hi=i?16+d:-d;
     box(8-w,y,Math.min(lo,hi),8+w,y+h,Math.max(lo,hi),c);
     box(Math.min(lo,hi),y,8-w,Math.max(lo,hi),y+h,8+w,c);
   }
 }
 switch(id){
 case 16:band(0,1,0);band(1,15,1);band(15,16,2);band(16,16.18,1,.65);break;
 case 17:band(0,1,3);band(1,15,4);band(15,16,5);panel(7,1,14,.12,5);panel(6.5,1.5,13,.24,4);break;
 case 18:band(0,14,1);band(14,16,3);band(16,16.4,8,.5);band(16.4,16.6,10,1.5);break;
 case 21:
    band(0,1,0);band(1,7,1);band(7,8,8);band(8,11,9);band(11,12,10);band(12,15,2);band(15,16,3);
    band(16,16.35,2,.65);break;
 case 19:case 20:
    band(0,2,0);band(2,6,2);band(6,7,0);band(7,10,id===19?12:id===20?14:9,-.12);
    band(10,11,id===19?13:id===20?15:10);band(11,15,2);band(15,16,id===21?3:5);break;
 case 22:band(0,16,1);panel(3,0,16,.08,0);panel(2,0,16,.15,11);panel(1,0,16,.28,12);break;
 case 23:band(0,16,1);panel(7,1,14,.3,3);panel(6,2,12,.55,0);panel(5,3,10,.8,4);
    panel(4,4,8,1,11);panel(3.5,4.5,7,1.2,12);panel(2,6,4,1.35,13);break;
 case 24:band(0,3,12,-.3);band(3,6,14,-.3);band(6,10,12,-.3);band(10,13,14,-.3);band(13,16,12,-.3);break;
 case 25:band(0,2,0);band(2,3,4,1);band(3,14,12,2);band(14,15,13,2.5);box(3,5,1.9,5,12,14.1,13);box(1.9,5,3,14.1,12,5,13);break;
 case 26:band(0,1,3);band(1,6,5);band(6,7,7);band(7,8,6);band(8,8.3,5,.5);break;
 case 31:band(0,6,2);band(6,7,4);band(7,8,3);box(6,8,2,10,8.6,14,9);break;
 case 32:band(0,16,4);panel(7,2,12,.25,5);panel(6.5,3,10,.5,0);panel(5,6,4,.8,11);panel(4.5,7,2,1,13);break;
 case 27:band(0,16,1);panel(7,1,14,.16,0);
    for(let k=-2;k<=2;k++){
     let y=10-Math.abs(k)*2,x=7+k*2;
     for(let z of [-.5,16]){box(x,y,z,x+2,y+3,z+.5,9);box(z,y,x,z+.5,y+3,x+2,9)}
    }break;
 case 28:band(0,16,14,3);box(4,0,2.9,6,16,13.1,15);box(2.9,0,4,13.1,16,6,15);break;
 case 29:band(3,5,1);band(5,11,9);band(11,13,10);break;
 case 30:band(0,12,4);band(12,15,6);band(15,16,5);band(16,16.65,10,4);break;
 }
 const name='block/prism_'+id;
 fs.writeFileSync(path+'models/'+name+'.json',JSON.stringify(model));
 shell.variants['skin='+id]={model:'void_aperture:'+name};
 consoleBlock.variants['skin='+id]=consoleBlock.variants['skin=15'];
}
for(let [k,v] of [['orbit_printed_shell',shell],['orbit_command',consoleBlock]])fs.writeFileSync(file(k),JSON.stringify(v,null,2)+'\n');