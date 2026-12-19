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
 dark:[0x303c45,0x525f68,0x202931],steel:[0x859399,0xb8c4c9,0x505e68],
 shell:[0xcad1d2,0xe6e9e7,0x94a1a6],white:[0xe4e6df,0xf4f4f0,0xb7c4c9],
 copper:[0x9e6447,0xcd9066,0x694937],amber:[0xe1a254,0xffdea2,0xc1813b],
 blue:[0x36afda,0xb6efff,0x0671a5],gem:[0x6bc5db,0xcaf4ff,0x3288ab]
};
// Central emitter: stepped, octagonal focusing well in a flush service deck.
const core=[];
function well(x,y,z,w,h,d,key){
 const faces={};
 for(const side of ['north','south','east','west','up','down'])faces[side]={texture:'#'+key,uv:[0,0,16,16]};
 core.push({from:[x,y,z],to:[x+w,y+h,z+d],faces});
}
well(0,0,0,16,9,16,'dark');
well(0,9,0,16,1,16,'steel');
for(const [y,h,r,k] of [[10,1,8,'dark'],[11,1,7,'steel'],[12,1,6,'dark'],[13,.5,4,'blue'],[13.5,.5,3,'dark']]){
 const a=8-r,t=Math.max(1,Math.floor(r*.32));
 well(a+t,y,a,2*r-2*t,h,2*r,k);
 for(const x of [a,16-a-t])well(x,y,a+t,t,h,2*r-2*t,k);
}
for(const a of [0,14])for(const b of [0,14])well(a,10,b,2,2.5,2,'shell');
well(7,14,7,2,1,2,'white');
json(base+'models/block/warp_station',{parent:'minecraft:block/block',textures:{particle:ns+'block/warp_steel',
 ...Object.fromEntries(Object.keys(materials).map(k=>[k,ns+'block/warp_'+k]))},elements:core});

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
 const pair=(x,y,z,w,h,d,m)=>{box(x,y,z,w,h,d,m);box(z,y,x,d,h,w,m)};
 // Local north-west corner. Both service faces point outwards.
 if(i===0){
   box(0,0,0,16,2,16,'dark');box(1,2,1,15,7,15,'steel');
   box(1,9,1,15,1,15,'shell');
   pair(11,2,.5,5,6,.5,'dark');
   pair(12,3,0,4,3,.5,'steel');
   pair(12,6,0,4,1,.5,'blue');
   box(1,10,1,14,2,14,'dark');box(2,12,2,12,3.5,12,'steel');
   pair(3,2,0,8,10,1,'shell');pair(4,12,1,6,4,1,'white');
   pair(2,2,0,1,10,1,'dark');
   pair(11,12,1,3,4,1,'dark');
   box(0,2,0,2,8,1,'dark');box(0,2,1,1,8,1,'dark');
   box(4,15.5,4,8,.5,8,'dark');
 }else if(i===1){
   box(0,0,0,16,2,16,'dark');box(0,2,1,16,6,15,'dark');
   for(const x of [0,13])box(x,2,0,3,4,1,'steel');
   box(3,2,.5,10,4,.5,'dark');
   box(0,6,0,16,1,1,'blue');
   for(let x=4;x<13;x+=2)box(x,3,0,1,2,.5,'steel');
   box(0,8,0,16,2,4,'shell');box(0,8,4,16,1,12,'steel');
   for(const x of [1,5,9,13])box(x,9,5,2,1,10,'dark');
   box(0,9,15,16,1,1,'steel');
 }else if(i<5){
   // Continuous uprights across block boundaries, with a recessed inspection bay.
   box(4,0,4,8,16,8,'dark');
   box(1,0,1,3,16,3,'steel');pair(4,0,1,1,16,3,'shell');
   pair(11,0,2,2,16,2,'dark');pair(12,0,1,1,16,1,'steel');
   pair(5,0,2,1,16,2,'dark');pair(10,0,2,1,16,2,'steel');
   pair(6,0,3,4,16,1,'dark');pair(6,0,2.5,0.5,16,.5,'blue');
   pair(5,0,12,6,16,1,'shell');pair(6,0,13,1,16,1,'dark');
   pair(8,6,13,2,4,1,['copper','blue','dark'][i-2]);
   box(12,0,12,1,16,1,'steel');
   if(i===2){
     pair(7,0,1,3,5,2,'shell');
     for(let y=6;y<14;y+=2)pair(7,y,2,3,1,1,'copper');
     pair(7,14,2,3,2,1,'steel');
   }else if(i===3){
     pair(7,0,2,3,3,1,'steel');
     pair(7,4,2,3,8,1,'blue');pair(8,6,1,1,4,1,'white');
     pair(7,13,2,3,3,1,'steel');
   }else{
     pair(7,0,2,3,4,1,'shell');
     pair(6,4,1,5,7,1,'steel');pair(7,5,.5,3,5,.5,'dark');pair(8,6,0,1,3,.5,'blue');
     pair(7,11,1,3,5,2,'shell');
   }
 }else{
   // An inward-stepped emitter with heat-exchange fins, recessed optical slit and split roof.
   box(4,0,4,9,5,9,'dark');pair(4,0,3,9,5,1,'dark');pair(5,0,2,8,5,1,'dark');
   box(1,0,1,3,6,3,'steel');pair(4,0,1,1,6,2,'shell');
   pair(5,0,1,6,4,1,'shell');pair(11,0,1,2,5,1,'steel');
   box(4,5,4,10,4,10,'steel');box(6,9,6,9,4,9,'dark');
   pair(5,5,3,7,3,1,'white');
   for(let j=0;j<4;j++)pair(6+2*j,9,5,1,4,1,'steel');
   pair(7,9,15,7,1,1,'shell');pair(7,10,15,7,1,1,'blue');pair(7,11,15,7,2,1,'shell');
   box(7,13,7,9,1,9,'shell');box(9,14,9,7,1,7,'steel');box(10,15,10,6,1,6,'dark');
 }
 const textures={particle:ns+'block/warp_shell'};
 for(const key of Object.keys(materials))textures[key]=ns+'block/warp_'+key;
 // Avoid coincident faces on nested armour, especially along the outer corners.
 elements.forEach(({from,to},index)=>{
   for(const b of elements.slice(0,index)){
     if(from.every((v,k)=>v<b.to[k]&&to[k]>b.from[k]))throw new Error(name+' overlapping element '+index);
   }
 });
 models.push(elements);
 json(base+'models/block/'+name,{parent:'minecraft:block/block',textures,elements});
 json(base+'models/item/'+name,{parent:ref});
 json(base+'blockstates/'+name,{variants:Object.fromEntries([0,1,2,3].map(t=>['turn='+t,{model:ref,y:t*90}]))});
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
const D=0x222d36,N=0x404f5a,S=0x697781,L=0xa2aeb4,P=0xc6cdce,W=0xe7e9e6,
      A=0xe6a050,B=0x955c3b,C=0x70c2df,T=0x357996,G=0x80d3b3,R=0xda6248;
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
 // Slight roughness prevents large plate faces from reading as plastic.
 for(let p=0;p<1024;p++){
   const offset=((p*71+(p>>5)*43+(p*p%29))%9)-4;
   for(let k=0;k<3;k++)tile[4*p+k]=Math.max(0,Math.min(255,tile[4*p+k]+offset));
 }
 fs.writeFileSync(base+'textures/block/'+name+'.png',encodePNG(32,32,tile));atlas.set(name,tile.slice());
}
function alloy([body,shine,shade]){
 rect(0,0,32,32,body);
 rect(0,0,32,2,shine);rect(0,0,1,32,shine);
 rect(30,0,2,32,shade);rect(0,30,32,2,shade);
 if(body===materials.shell[0]||body===materials.steel[0]){
   rect(3,2,1,28,shade);rect(4,2,1,28,shine);
   for(const y of [4,26])rect(27,y,2,1,shade);
 }
}
for(const [id,m] of Object.entries(materials)){alloy(m);save('warp_'+id)}
const solids={base_copper:'copper',base_collar:'steel',base_channel_idle:'dark',base_channel_active:'blue',
 base_channel_editing:'amber',base_crystal_active:'gem',base_crystal_editing:'amber',base_crystal_idle:'steel',
 base_sole:'dark',terminal_light:'blue',terminal_armor:'shell',terminal_shell:'white',terminal_rim:'steel',terminal_core:'gem'};
for(const [id,m] of Object.entries(solids)){alloy(materials[m]);save('projector/'+id)}
function shell(){
 rect(0,0,32,32,N);rect(1,1,30,30,S);rect(1,1,29,29,L);rect(2,2,28,27,P);
 rect(2,2,28,1,W);rect(2,3,1,24,W);rect(2,25,28,1,L);rect(2,26,28,1,S);
 for(const x of [3,27]){
   rect(x,4,2,1,S);rect(x,5,2,1,W);rect(x,27,2,1,N);
   rect(x+1,1,1,2,N);rect(x,29,2,2,N);
 }
 rect(6,28,7,1,N);rect(7,29,4,1,S);rect(22,28,3,1,B);
}
function display(c){
 rect(4,7,24,17,S);rect(6,5,20,21,S);rect(5,8,22,15,D);rect(7,6,18,19,D);
 rect(7,7,18,1,N);rect(4,12,1,7,N);rect(27,12,1,7,N);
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


// Orthographic model proof. Rasterize each visible quad with a per-pixel depth test.
const width=960,height=540, sheet=new Uint8Array(width*height*4);
const depth=new Float32Array(width*height).fill(-1e6);
for(let y=0;y<height;y++)for(let x=0;x<width;x++)
 pixel(sheet,width,x,y,y>438?0x25323b:x<510?0xe9ebea:0xd4dcdf);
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
function rotate(list,t){
 return list.map(({from:[x,y,z],to:[u,v,w],faces})=>{
   for(let j=0;j<t;j++)[x,z,u,w]=[16-w,x,16-z,u];
   return {from:[x,y,z],to:[u,v,w],faces};
 });
}
for(const [cx,cy,k,level] of [[253,209,6.15,1],[734,355,4.03,5]]){
 for(let x=-1;x<=1;x++)for(let z=-1;z<=1;z++){
   const turn=z<0?(x>0?1:0):z>0?(x<0?3:2):x>0?1:3;
   draw(rotate(x*z?models[0]:x||z?models[1]:center,turn),cx,cy,k,x*16,0,z*16);
   if(x*z)for(let i=2;i<=level;i++)draw(rotate(models[i],turn),cx,cy,k,x*16,(i-1)*16,z*16);
 }
}
models.forEach((m,i)=>draw(rotate(m,2),58+79*i,403,3.05));
const samples=['manual_press','coil_winder','fold_generator','relay_port_fluid_input','relay_port_item_output',
 'warehouse_controller_formed','relay_controller_formed','ring_control_alert','singularity/core_front_gate','orbit_command','orbit_core_shell','orbit_printer_cap'];
samples.forEach((name,n)=>{
 const art=atlas.get(name);
 for(let y=0;y<64;y++)for(let x=0;x<64;x++){
   const i=4*((x>>1)+32*(y>>1));
   pixel(sheet,width,19+78*n+x,457+y,(art[i]<<16)|(art[i+1]<<8)|art[i+2]);
 }
});
fs.writeFileSync('docs/warp/titanium.png',encodePNG(width,height,sheet));

// The terminal band reports a persistent link. The telescope and optic report live coverage.
depth.fill(-1e6);
for(let y=0;y<280;y++)for(let x=0;x<width;x++)
 pixel(sheet,width,x,y,Math.floor(x/320)%2?0xd8e0e3:0xe9ecec);
const variants={};
alloy([0x39d1b0,0xb1ffda,0x118778]);save('warp_signal');
alloy([0x194e78,0x3586b0,0x12324e]);save('warp_sapphire');
for(const [slot,mode] of ['unlinked','standby','active'].entries()){
 const linked=slot>0,active=slot===2;
 const id='field_crystal'+(slot?'_'+mode:'');
 const elements=[],textures={particle:ns+'block/warp_steel'};
 function part(x,y,z,w,h,d,mat){
   const faces={};textures[mat]=ns+'block/warp_'+mat;
   for(const key of ['north','south','east','west','up','down'])
     faces[key]={texture:'#'+mat,uv:[0,0,16,16]};
   const to=[x+w,y+h,z+d],from=[x,y,z];
   if(!atlas.has("warp_"+mat)||!to.every((v,k)=>Number.isFinite(v)&&v<=16&&v>from[k]&&from[k]>=0))throw new Error("invalid "+mat);
   for(const b of elements)if(from.every((v,k)=>v<b.to[k]&&to[k]>b.from[k]))throw new Error('overlapping crystal '+mat);
   elements.push({from,to,faces});
 }
 const deck=(w,y,h,m)=>part(8-w/2,y,8-w/2,w,h,w,m);
 deck(14,0,1,'dark');deck(14,1,1,'steel');deck(8,2,2,'dark');
 for(const p of [1,12]){part(p,2,4,3,2,8,'dark');part(4,2,p,8,2,3,'dark')};
 if(linked)deck(14,4,1,'signal');
 else{
   deck(14,4,1,'steel');
   for(const u of [.5,15])for(const v of [5,10]){
     part(u,4,v,.5,1,1,'amber');part(v,4,u,1,1,.5,'amber');
   }
 }
 deck(14,5,1,'shell');deck(8,6,1,'dark');
 for(const x of [1,12])for(const z of [1,12]){
   part(x,2,z,3,2,3,'steel');
   part(x,6,z,3,1,3,'steel');
   part(x,7,z,3,active?1:3,3,'shell');
   part(x,active?8:10,z,3,1,3,'dark');
 }
 if(active){
   deck(7,7,.5,'blue');deck(4,7.5,.5,'white');
   deck(2,9,1,'blue');deck(4,10,1,'sapphire');deck(6,11,2,'blue');
   deck(4,13,1,'gem');deck(2,14,1,'blue');deck(1,15,1,'white');
   for(const p of [4.5,11]){
     part(p,11,7,.5,2,2,'white');part(7,11,p,2,2,.5,'white');
   }
 }else{
   deck(8,7,1,'steel');deck(6,8,1,'dark');
   deck(5,9,1,'sapphire');deck(3,10,1,'steel');
 }
 json(base+'models/block/'+id,{parent:'minecraft:block/block',ambientocclusion:false,textures,elements});
 variants['mode='+mode]={model:ns+'block/'+id};
 draw(elements,160+320*slot,195,13);
}
json(base+'blockstates/field_crystal',{variants});
fs.writeFileSync('docs/warp/crystal.png',encodePNG(width,280,sheet.slice(0,width*280*4)));

console.log(atlas.size+' block textures');
