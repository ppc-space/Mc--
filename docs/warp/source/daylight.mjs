// Run from repository root with Node. All materials are drawn from blank RGBA buffers.
import fs from 'node:fs';
import {encodePNG} from './png.mjs';
const root='src/main/resources/', base=root+'assets/void_aperture/', data=root+'data/void_aperture/';
const json=(path,value)=>fs.writeFileSync(path+'.json',JSON.stringify(value,null,2)+'\n');
const ns='void_aperture:', models=[], parts=[
 ['foot','折跃基座','Warp Plinth','rift_plate rift_rivet rift_iron_ingot basic_chassis'],
 ['conduit','折能导轨','Fold Energy Rail','rift_plate simple_coil minecraft:copper_ingot control_board'],
 ['repeater','中继线圈柱','Relay Coil Column','simple_coil control_board rift_plate precision_coil'],
 ['prism','相位棱镜','Phase Prism','refraction_wafer optic_module minecraft:amethyst_shard precision_coil'],
 ['focus','引力聚束器','Gravity Focuser','phase_alloy_plate gravity_coil precision_coil reinforced_chassis'],
 ['crown','穹轨天线','Orbital Antenna','phase_alloy_plate spatial_board optic_module gravity_coil']
];
const materials={
 dark:[0x254356,0x365a70,0x183146],steel:[0x9bb8c8,0xd5e6ec,0x7292a8],
 shell:[0xe3edf1,0xffffff,0xb1cbd7],white:[0xf5ffff,0xffffff,0xdaeff7],
 copper:[0xd88637,0xffc376,0xa45b26],amber:[0xffbf4d,0xfff0b3,0xec8534],
 blue:[0x21cde6,0x9fffff,0x087ca7],gem:[0x37ebce,0xcafff7,0x069a9a]
};
for(const [i,[id,zh,en,inputs]] of parts.entries()){
 const name='warp_'+id, ref=ns+'block/'+name, elements=[];
 function box(x,y,z,w,h,d,mat){
   const faces={};
   for(const f of ['up','down','east','west','north','south']){
     const top=f==='up'||f==='down';
     faces[f]={texture:'#'+mat,uv:[0,0,f==='east'||f==='west'?d:w,top?d:h]};
   }
   elements.push({from:[x,y,z],to:[x+w,y+h,z+d],faces});
 }
 const plate=(y,w,h,m)=>box(8-w/2,y,8-w/2,w,h,w,m);
 const corners=(a,y,w,h,m)=>{for(const x of [a,16-w-a])for(const z of [a,16-w-a])box(x,y,z,w,h,w,m)};
 if(i===0){
   plate(0,16,2,'dark'); plate(2,16,2,'steel');plate(4,14,6,'dark');
   plate(10,15,1,'blue');plate(11,16,3,'shell');plate(14,14,1,'steel');plate(15,12,1,'white');
   corners(0,4,3,6,'shell');corners(0,14,1,2,'copper');
   for(const n of [0,15]){
     box(n,4,4,1,5,8,'steel');box(4,4,n,8,5,1,'steel');
     box(n,9,6,1,1,4,'amber');box(6,9,n,4,1,1,'amber');
   }
 }else if(i===1){
   plate(0,16,2,'steel');plate(2,16,3,'dark');plate(5,16,1,'blue');plate(6,16,1,'steel');
   corners(0,7,6,2,'shell');plate(7,4,2,'white');
   for(const n of [0,10]){
     box(n,7,7,6,1,2,'blue');box(7,7,n,2,1,6,'blue');
   }
 }else{
   plate(0,14,2,'steel');plate(2,14,1,i===5?'amber':'shell');
   if(i<5){plate(13,14,1,'white');plate(14,14,1,'steel');plate(15,12,1,'dark')}
   if(i===2){
     plate(3,6,10,'blue');corners(2,3,2,10,'shell');
     for(const y of [4,6,8,10])plate(y,10,1,'copper');
     plate(12,8,1,'amber');
   }else if(i===3){
     corners(2,3,2,10,'steel');corners(2,7,2,2,'gem');
     [2,4,6,8,10,10,8,6,4,2].forEach((w,k)=>plate(3+k,w,1,['blue','blue','gem','gem','white','gem','gem','blue','blue','dark'][k]));
   }else if(i===4){
     plate(3,10,10,'dark');corners(2,3,2,10,'copper');
     for(const n of [2,13])for(let k=0;k<8;k++){
       const w=[4,6,8,8,8,8,6,4][k],a=8-w/2,m=k===0||k===7?'shell':'blue';
       for(const swap of [true,false]){
         const strip=(t,s,c)=>swap?box(n,4+k,t,1,1,s,c):box(t,4+k,n,s,1,1,c);
         strip(a,1,m);strip(15-a,1,m);
         if(k===0||k===7)strip(a+1,2,m);
         if(k===3||k===4)strip(7,2,'white');
       }
     }
   }else{
     plate(3,12,1,'white');plate(4,6,3,'dark');plate(7,4,5,'blue');plate(12,2,4,'white');
     corners(3,4,2,6,'shell');corners(3,10,2,3,'copper');corners(3,13,2,2,'amber');
   }
 }
 const textures={particle:ns+'block/warp_shell'};
 for(const key of Object.keys(materials))textures[key]=ns+'block/warp_'+key;
 models.push(elements);
 json(base+'models/block/'+name,{parent:'minecraft:block/block',textures,elements});
 json(base+'models/item/'+name,{parent:ref});
 json(base+'blockstates/'+name,{variants:{'':{model:ref}}});
 const key={};
 inputs.split(' ').forEach((item,n)=>key['ABCD'[n]]={item:item.includes(':')?item:ns+item});
 json(data+'recipes/industry/'+name,{type:ns+'workshop_shaped',pattern:['ABA','CDC','ABA'],key,result:{item:ns+name,count:4}});
 json(data+'loot_tables/blocks/'+name,{type:'minecraft:block',pools:[{rolls:1,entries:[{type:'minecraft:item',name:ns+name}],conditions:[{condition:'minecraft:survives_explosion'}]}]});
 for(const [lang,title] of [['zh_cn',zh],['en_us',en]]){
   const file=base+'lang/'+lang+'.json',s=fs.readFileSync(file,'utf8'),key='block.void_aperture.'+name;
   if(!Object.hasOwn(JSON.parse(s),key))fs.writeFileSync(file,s.replace('{','{\n  "'+key+'": "'+title+'",'));
 }
}

const tile=new Uint8Array(32*32*4), atlas=new Map();
const D=0x193347,N=0x30546a,S=0x7597ad,L=0xabc5d0,P=0xdce9ec,W=0xf9ffff,
      A=0xffaf42,B=0xb85c29,C=0x45f8fa,T=0x129ec0,G=0x59ffba,R=0xff5d47;
function pixel(a,w,x,y,c){
 const n=4*(y*w+x);a[n]=c>>16;a[n+1]=c>>8;a[n+2]=c;a[n+3]=255;
}
function rect(x,y,w,h,c){
 for(let j=y;j<y+h;j++)for(let i=x;i<x+w;i++)pixel(tile,32,i,j,c);
}
function disc(x,y,r,c,diamond=false){
 for(let j=-r;j<=r;j++)for(let i=-r;i<=r;i++)
   if(diamond?Math.abs(i)+Math.abs(j)<=r:i*i+j*j<=(r+0.25)**2)rect(x+i,y+j,1,1,c);
}
function save(name){
 fs.writeFileSync(base+'textures/block/'+name+'.png',encodePNG(32,32,tile));atlas.set(name,tile.slice());
}
function alloy([body,shine,shade]){
 rect(0,0,32,32,body);
 rect(0,0,32,2,shine);rect(0,0,1,32,shine);
 rect(30,0,2,32,shade);rect(0,30,32,2,shade);
 for(let i=0;i<4;i++)rect(i*5+3,27-i,5,1,shade);
}
for(const [id,m] of Object.entries(materials)){alloy(m);save('warp_'+id)}
const solids={base_copper:'copper',base_collar:'steel',base_channel_idle:'dark',base_channel_active:'blue',
 base_channel_editing:'amber',base_crystal_active:'gem',base_crystal_editing:'amber',base_crystal_idle:'steel',
 base_sole:'dark',terminal_light:'blue',terminal_armor:'shell',terminal_shell:'white',terminal_rim:'steel',terminal_core:'gem'};
for(const [id,m] of Object.entries(solids)){alloy(materials[m]);save('projector/'+id)}
function shell(){
 rect(0,0,32,32,N);rect(1,1,30,30,S);rect(1,1,29,28,W);rect(2,3,28,26,P);
 rect(3,28,26,2,L);rect(2,25,28,1,L);
 for(const i of [0,1])for(const j of [0,1]){
   const x=i?26:1,y=j?26:1;
   rect(x,y,5,5,S);rect(x,y,4,4,L);rect(x,y,4,1,W);rect(x+1,y+1,2,2,N);
   rect(x+1,y+1,1,1,S);
   rect(i?30:0,y+1,2,2,D);
 }
 rect(8,2,7,1,L);rect(16,2,8,1,L);
 rect(10,28,12,2,S);rect(11,28,6,1,W);rect(18,28,3,1,A);
}
function display(c){
 rect(4,7,24,17,S);rect(6,5,20,21,S);rect(5,8,22,15,D);rect(7,6,18,19,D);
 rect(7,7,18,1,N);rect(4,12,1,7,c);rect(27,12,1,7,c);
 rect(8,23,5,1,c);for(let x=18;x<=22;x+=2)rect(x,23,1,1,S);
}
function ring(c,diamond=false){
 [N,L,W,S,D,c,T,D,N,c,W].forEach((v,i)=>disc(15,15,11-i,v,diamond));
}
function arrow(x,y,d,c){
 for(let i=0;i<5;i++)rect(x+(4-i)*d,y-i,2,2*i+1,c);
 rect(d===1?x-4:x+1,y-1,5,3,c);
}
function vanes(x,y,n){for(let j=0;j<n;j++){rect(x,y+j*3,12,2,N);rect(x,y+j*3+1,12,1,S)}}
function rack(y,c){
 rect(8,y,16,4,S);rect(8,y,16,1,W);rect(10,y+2,7,1,D);rect(20,y+1,2,2,c);
}
const machines={
 manual_press(){rect(10,9,12,2,L);rect(14,11,4,3,W);rect(11,14,10,2,C);rect(10,19,12,2,S);rect(13,18,6,1,A)},
 coil_winder(){rect(8,14,16,3,S);for(const x of [10,20])rect(x,9,2,12,W);for(let x=13;x<=18;x+=2)rect(x,11,1,8,A)},
 roller_crusher(){for(const x of [12,20]){disc(x,15,4,S);disc(x,15,3,L);disc(x,15,2,N);disc(x,15,1,A)}rect(13,9,7,1,C)},
 vacuum_furnace(){disc(16,15,7,B);disc(16,15,5,A);disc(16,15,3,W);for(const y of [12,17])rect(9,y,15,1,D)},
 wafer_cutter(){disc(15,15,6,T);disc(15,15,5,C);disc(15,15,2,D);for(let i=0;i<10;i++)rect(10+i,20-i,3,1,A)},
 precision_assembler(){for(let i=9;i<23;i+=3){rect(i,10,1,11,A);rect(10,i,11,1,A)}rect(11,11,10,9,T);rect(13,13,6,5,C);rect(14,14,4,3,D)},
 continuous_conditioner(){for(const x of [9,14,19]){rect(x,9,3,12,L);rect(x,12+x%4,3,5,x===14?A:C)}},
 fold_generator(){for(let i=0;i<7;i++){rect(15-i,8+i,5,1,A);rect(17-i,15+i,5,1,A)}rect(9,14,14,2,W)},
};
for(const [id,draw] of Object.entries(machines)){shell();display(C);draw();save(id)}
for(const id of ['relay_port_item_input','relay_port_item_output','relay_port_fluid_input','relay_port_fluid_output',
 'reality_port_input','reality_port_output','orbit_beacon_in','orbit_beacon_out']){
 const out=id.includes('out'),c=out?A:C;
 shell();display(c);arrow(out?19:11,15,out?1:-1,c);
 const x=out?10:21;
 if(id.includes('fluid')){
   disc(x,16,3,T);for(let j=0;j<5;j++)rect(x-(j>>1),10+j,1+2*(j>>1),1,C);rect(x,15,1,2,W);
 }else if(id.includes('item')){rect(x-2,12,5,6,c);rect(x-1,13,3,4,D)}
 else if(id.startsWith('orbit'))disc(x,15,3,W,true);
 else rect(x-1,11,2,9,W);
 save(id);
}
for(const id of ['warehouse_controller','relay_controller','warehouse_controller_formed','relay_controller_formed',
 'ring_control_alert','ring_control_ready','ring_control_stopped','route_stop_interlock','orbit_command',
 'projector/base_front_active','projector/base_front_idle','projector/base_front_editing','process_case','reality_port']){
 const c=/alert|interlock/.test(id)?R:/ready|formed|active/.test(id)?G:/editing|stopped/.test(id)?A:/idle|controller/.test(id)?L:C;
 shell();display(c);
 if(id.startsWith('warehouse')||id==='process_case'){rack(9,c);rack(14,c);if(id!=='process_case')rect(10,20,12,1,c)}
 else if(id.startsWith('relay')){for(const [x,y,d] of [[18,11,1],[12,19,-1]]){
   rect(10,y-1,12,2,c);
   for(let j=0;j<4;j++)rect(x+(3-j)*d,y-j,2,j*2+1,c);
 }}
 else if(id.includes('front')||id==='orbit_command'){
   for(let i=0;i<3;i++)for(let x=0;x<6;x++)rect(10+x*2,9+i*4+Math.abs(3-x),2,2,i===0?W:c);
 }else{disc(15,15,7,c);disc(15,15,5,D);
   if(id.includes('alert')){rect(15,11,2,5,R);rect(15,17,2,2,W)}
   else if(/stop/.test(id))rect(12,14,7,3,c);
   else disc(15,15,3,c,id==='reality_port');
 }
 rect(10,3,12,1,c);save(id);
}
for(const [i,id] of ['fold_pedestal','fold_box','fold_tower'].entries()){
 shell();display(C);
 for(let j=0;j<=i;j++){const x=14-i*3+j*6;rect(x,9,4,12,S);rect(x,10,4,10,T);for(let y=11;y<20;y+=3)rect(x,y,3,2,C)}
 save(id);shell();ring([C,G,A][i],true);save(id+'_cap');
}

for(const id of ['industrial_top','industrial_bottom','orbit_drum_metal','orbit_drum_shell','orbit_panel','orbit_core_shell',
 'orbit_silver_frame','orbit_printer_shell','reality_frame','reality_port_output_bottom','projector/base_deck','projector/base_side',
 'projector/base_rear','singularity/lens_body','singularity/core_side','aether','phase','rib','current','vault','lock']){
 shell();
 if(/bottom|rear|industrial_top|metal/.test(id)){
   rect(8,7,16,17,L);vanes(10,9,5);if(id==='industrial_top')rect(10,8,12,1,W);
 }else if(/shell|frame|rib|side|body/.test(id)){
   for(const x of [6,22]){rect(x,0,4,32,N);rect(x+1,0,1,32,S);rect(x+2,4,1,24,id.includes('core')?A:C)}
   rect(11,4,10,22,W);rect(12,5,8,20,P);rect(13,20,6,4,L);
   if(id.includes('printer')){rect(11,9,10,8,D);rect(13,11,6,2,C);rect(13,14,6,1,A)}
   if(id.includes('frame'))rect(13,2,6,27,L);
   if(id==='reality_frame')disc(15,14,4,N,true);
   if(id.includes('core'))vanes(10,7,4);
   if(id.includes('drum'))rect(13,0,6,32,S);
   if(id.includes('projector'))rect(12,10,8,4,A);
   if(id==='rib')rect(13,5,6,16,W);
   if(id.includes('body'))disc(15,14,4,T,true);
 }else if(id==='lock'||id==='vault'){
   ring(id==='lock'?A:C,true);if(id==='vault')for(const y of [11,18])rack(y,C);
 }else{
   const c=id==='phase'?A:id==='current'?G:C;
   rect(0,12,32,7,N);rect(0,14,32,3,c);rect(0,14,32,1,W);
   if(id!=='current'){disc(15,15,9,S,true);disc(15,15,7,W,true);disc(15,15,5,c,true);disc(15,15,3,N,true)}
   if(id==='projector/base_deck')disc(15,15,5,A);
   if(id==='orbit_panel')for(const x of [9,14,19])rect(x,6,4,2,T);
 }
 save(id);
}
for(const id of ['orbit_command_top','orbit_core_cap','orbit_lens_face','orbit_printer_cap','orbit_silver_cap','pupil',
 'reality_cap','route_observation_port','black_hole_compass_side','black_hole_compass_top','singularity/lens_back',
 'singularity/lens_front','singularity/lens_top','hollow_exit','hollow_relic']){
 shell();ring(/core|relic|back/.test(id)?A:/silver|exit/.test(id)?G:C,/command|cap|side|relic/.test(id));
 if(id.includes('compass')){for(let i=0;i<11;i++)rect(19-i,6+i*2,3,2,i<5?R:W)}
 else if(/lens|pupil|observation/.test(id)){disc(15,15,5,D);disc(13,13,2,W);rect(16,18,3,1,C)}
 else if(/printer|command|silver/.test(id)){for(const x of [4,24])for(const y of [4,24])rect(x,y,4,4,id.includes('command')?A:N)}
 if(id.endsWith('lens_top'))vanes(10,10,4);
 if(id==='route_observation_port')rect(6,15,19,1,A);
 if(id==='pupil')disc(15,15,3,G,true);
 if(id==='hollow_relic')disc(15,15,5,A,true);
 if(id==='reality_cap')disc(15,15,4,W,true);
 save(id);
}
for(const face of ['front','top'])for(const [mode,c] of Object.entries({idle:L,calculating:A,gate:C,white:W})){
 shell();ring(c,face==='top');disc(15,15,8,D);
 for(let i=0;i<29;i++){
   const t=i*Math.PI/14;
   rect(Math.round(15+10*Math.cos(t)),Math.round(15+4*Math.sin(t)-3*Math.cos(t)),2,2,c);
 }
 disc(15,15,5,mode==='white'?W:0x0c1c30);rect(12,10,6,1,c);rect(12,20,6,1,c);
 save('singularity/core_'+face+'_'+mode);
}
console.log(atlas.size+' block textures');

// Orthographic model proof. Rasterize each visible quad with a per-pixel depth test.
const width=960,height=540, sheet=new Uint8Array(width*height*4);
const depth=new Float32Array(width*height).fill(-1e6);
for(let y=0;y<height;y++)for(let x=0;x<width;x++)
 pixel(sheet,width,x,y,y>438?0x19384b:x<510?0xe5f0f4:0xd3e5ec);
const center=JSON.parse(fs.readFileSync(base+'models/block/warp_station.json')).elements;
function draw(elements,cx,cy,scale,X=0,Y=0,Z=0){
 function point(x,y,z){
   x+=X-8;y+=Y;z+=Z-8;
   return [cx+scale*(.8*x-.6*z),cy+scale*(.3*x+.4*z-.866*y),.52*x+.5*y+.693*z];
 }
 function quad(a,b,d,key,light){
   const tile=atlas.get('warp_'+key.slice(1));
   const [u,v,z]=a,du=b[0]-u,dv=b[1]-v,eu=d[0]-u,ev=d[1]-v,det=du*ev-dv*eu;
   const l=Math.floor(u+Math.min(0,du)+Math.min(0,eu)),r=Math.ceil(u+Math.max(0,du)+Math.max(0,eu));
   const t=Math.floor(v+Math.min(0,dv)+Math.min(0,ev)),bottom=Math.ceil(v+Math.max(0,dv)+Math.max(0,ev));
   for(let y=t;y<=bottom;y++)for(let x=l;x<=r;x++){
     const s=((x-u)*ev-(y-v)*eu)/det,q=((y-v)*du-(x-u)*dv)/det;
     if(s<0||s>1||q<0||q>1)continue;
     const j=y*width+x,dist=z+s*(b[2]-z)+q*(d[2]-z);
     if(depth[j]>=dist)continue;
     depth[j]=dist;
     const i=4*(Math.min(31,s*32|0)+32*Math.min(31,q*32|0));
     for(let k=0;k<3;k++)sheet[4*j+k]=tile[i+k]*light;
   }
 }
 for(const {from:[x,y,z],to:[u,v,w],faces:f} of elements){
   quad(point(x,v,z),point(u,v,z),point(x,v,w),f.up.texture,1);
   quad(point(x,v,w),point(u,v,w),point(x,y,w),f.south.texture,.91);
   quad(point(u,v,z),point(u,v,w),point(u,y,z),f.east.texture,.74);
 }
}
for(const [cx,cy,k,level] of [[253,209,6.15,1],[734,355,4.03,5]]){
 for(let x=-1;x<=1;x++)for(let z=-1;z<=1;z++){
   draw(x*z?models[0]:x||z?models[1]:center,cx,cy,k,x*16,0,z*16);
   if(x*z)for(let i=2;i<=level;i++)draw(models[i],cx,cy,k,x*16,(i-1)*16,z*16);
 }
}
models.forEach((m,i)=>draw(m,58+79*i,403,3.05));
const samples=['manual_press','coil_winder','fold_generator','relay_port_fluid_input','relay_port_item_output',
 'warehouse_controller_formed','relay_controller_formed','ring_control_alert','singularity/core_front_gate','orbit_command','orbit_core_shell','orbit_printer_cap'];
samples.forEach((name,n)=>{
 const art=atlas.get(name);
 for(let y=0;y<64;y++)for(let x=0;x<64;x++){
   const i=4*((x>>1)+32*(y>>1));
   pixel(sheet,width,19+78*n+x,457+y,(art[i]<<16)|(art[i+1]<<8)|art[i+2]);
 }
});
fs.writeFileSync('docs/warp/daylight.png',encodePNG(width,height,sheet));
