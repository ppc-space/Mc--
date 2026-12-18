// Regenerate the original orbit series and the rest of the 32px collection.
const fs=require('fs'),z=require('zlib');
const {out,u,chunk,D,K,A,B,G,I,S,H,V,P,W,M,N,O,Y,dot,rect,each,diag,pick,mirror,kit,oct,edge,stars,iris,star,colors}=require('./paint.cjs');
const C='70cbff',T='255293',R='ff515d',F='902f46',Q='ad6548',L='f1a470',U='653d39',E='21605c',X='131427';
const write=(f,v)=>fs.writeFileSync(out+'/models/block/'+f+'.json',JSON.stringify(v,null,2)+'\n');
const read=f=>JSON.parse(fs.readFileSync(out+'/models/block/'+f+'.json'));
function save(n){
 let b=Buffer.alloc(32*129);colors().forEach((v,i)=>{if(!v)return;let at=1+4*i+(i>>5);b.writeUIntBE(parseInt(v,16),at,3);b[at+3]=255});
 fs.writeFileSync(out+'/textures/'+(n.startsWith('item/')?'':'block/')+n+'.png',Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([u(32),u(32),Buffer.from([8,6,0,0,0])])),chunk('IDAT',z.deflateSync(b)),chunk('IEND',Buffer.alloc(0))]))
}
function disc(r,c,x=15.5,y=15.5){each((a,b)=>{let h=a-x,k=b-y;if(h*h+k*k<=r*r)dot(a,b,typeof c==='function'?c(h,k):c)})}
function lozenge(r,c){each((x,y,a,b)=>{if(Math.abs(a)+Math.abs(b)<=r)dot(x,y,typeof c==='function'?c(a,b):c)})}
function border(x,y,w,h,c,hi,lo){
 rect(x,y,w,h,c);rect(x,y,w,1,hi);rect(x,y,1,h,hi);rect(x+w-1,y,1,h,lo);rect(x,y+h-1,w,1,lo)
}
function chassis(c=Q,shine=L){
 kit();for(let i=1;i<7;i++)for(let j=1;j<7;j++){
 if(i+j>9)continue;mirror(i,j,i+j===9?D:i===1||j===1?shine:i===3&&j===3?H:i>=3&&j>=3?U:c)}
}
function face(){chassis();border(5,5,22,22,K,G,D);border(6,6,20,20,X,D,A);for(let y of [9,15,21])rect(7,y,18,1,K)}
function pinwheel(fn){for(let s=0;s<4;s++)fn((x,y,c)=>{for(let q=0;q<s;q++)[x,y]=[31-y,x];dot(x,y,c)})}
function slot(c){for(let x of [4,26])for(let y of [10,15,20])rect(x,y,2,2,c)}
function crate(x,y,c,h){border(x,y,10,9,Q,h,U);rect(x+1,y+1,8,6,c);rect(x+1,y+3,8,1,U);rect(x+4,y+2,2,3,h)}
function drop(){for(let y=7;y<=16;y++){let w=Math.min(4,Math.floor((y-7)*.65));rect(15-w,y,w*2+1,1,y===16?T:C);dot(15-w,y,'bcecff')}rect(13,13,2,2,W)}
function chev(x,y,s,c){for(let i=-5;i<=5;i++)rect(x+i,y+s*(3-Math.abs(i)),2,2,c)}
// Shared frame: recessed obsidian tiles and dovetailed iron clamps.
chassis();oct(11,D);oct(10,edge(G,A));oct(8,K);oct(7,(a,b)=>pick([A,'312941',K,'3e3252']));lozenge(5,D);lozenge(3,B);lozenge(2,K);
pinwheel(d=>{for(let x=12;x<20;x++)for(let y=0;y<8;y++)d(x,y,x===12||x===19||y===7?D:x===13||y===1?I:y===5?Q:B)});
save('reality_frame');
chassis();for(let i=11;i>=4;i--)oct(i,[D,B,K,Q,U,A,D,G][i-4]);oct(3,K);save('reality_cap');
for(let on of [false,true]){
 let c=on?M:G,l=on?N:I;
 face();for(let j=0;j<3;j++){let y=8+j*6;border(8,y,16,5,A,G,D);rect(10,y+1,7,2,B);rect(11,y+1,4,1,S);rect(19,y+1,3,2,c);dot(19,y+1,l)}
 slot(c);save('warehouse_controller'+(on?'_formed':''));
 face();for(let x of [11,20]){disc(4.8,A,x,15.5);disc(3.8,on?(x===11?P:C):G,x,15.5);disc(2.6,D,x,15.5)}
 for(let j=0;j<2;j++){let y=j?22:9;rect(11,y,10,1,l);diag(j?11:20,y,j?13:18,y-2,l);diag(j?11:20,y,j?13:18,y+2,l)}
 slot(c);save('relay_controller'+(on?'_formed':''))
}
face();disc(8,B);disc(7,D);disc(5,A);rect(11,14,10,4,D);rect(12,15,8,2,I);save('reality_port');
for(let type of ['plain','item','fluid'])for(let input of [true,false]){
 face();let c=input?M:O;
 if(type==='item')crate(11,8,'be8047',Y);else if(type==='fluid')drop();
 else{rect(9,9,14,7,A);rect(10,10,12,5,D);rect(11,12,10,1,c)}
 chev(15,20,input?1:-1,c);slot(c);
 save((type==='plain'?'reality_port_':'relay_port_'+type+'_')+(input?'input':'output'))
}
chassis();oct(10,D);oct(9,U);oct(8,K);chev(15,13,1,O);chev(15,19,1,Y);save('reality_port_output_bottom');
// Safeguards and observation
kit();oct(10,D);oct(9,B);oct(8,A);
for(let j=0;j<5;j++)border(10,9+j*3,12,2,K,G,D);save('process_case');
face();each((x,y,a,b)=>{let r=Math.abs(a)+1.48*Math.abs(b);if(r<=10)dot(x,y,r>=8?C:T)});disc(5,C);disc(3.5,D);star(14,14,W);save('route_observation_port');
face();oct(10,U);oct(9,R);oct(7,F);oct(6,'d8324d');rect(10,14,12,4,H);slot(R);save('route_stop_interlock');
for(let [state,c] of [['stopped',I],['ready',M],['alert',R]]){
 face();disc(9,c);disc(7.2,D);
 if(state==='stopped')rect(12,12,8,8,G);
 if(state==='ready')for(let k=0;k<3;k++){diag(10,15+k,14,19+k,M);diag(14,19+k,21,12+k,M)}
 if(state==='alert'){rect(14,9,4,8,R);rect(14,19,4,3,Y)}
 slot(c);save('ring_control_'+state)
}
// Ruin stones: naturally fractured basalt, ochre wayfinding vs violet salvage.
for(let exit of [false,true]){
 kit();each((x,y,a,b)=>{let q=Math.max(Math.abs(a),Math.abs(b));dot(x,y,q>15?D:q>14?G:q>12?B:pick([A,A,B,'403957','38334b']))});
 for(let k=0;k<6;k++){let x=3+k*5;for(let j=0;j<4+k%3;j++){dot(x,j,K);dot(31-x,31-j,K);x+=pick([-1,0,1])}}
 let c=exit?Y:P;
 if(exit){
 border(7,5,18,22,D,L,U);border(10,7,12,19,K,Q,O);rect(14,12,4,12,c);chev(15,11,-1,c);rect(6,26,20,2,L)
 }else{
 lozenge(13,D);lozenge(11,V);lozenge(9,K);stars();lozenge(6,edge(W,V));star(15,15,W);
 for(let x of [6,23])rect(x,7,3,2,P)
 }
 save('hollow_'+(exit?'exit':'relic'))
}
// Magnetic dial: no static arrow on the placed base.
chassis();for(let y=7;y<=24;y+=4){rect(6,y,20,3,K);rect(6,y,20,1,Q);rect(11,y,10,1,L)}
lozenge(6,D);lozenge(4,V);lozenge(2,W);save('black_hole_compass_side');
function dial(item){
 chassis();if(item)colors().fill(null);
 disc(15.9,D);disc(14.6,edge(L,U));disc(13.2,Q);disc(12.4,K);disc(11,D);
 for(let i=0;i<16;i++){let t=i*Math.PI/8;for(let r=i%4?10:8;r<=11;r++)dot(Math.round(15.5+r*Math.sin(t)),Math.round(15.5-r*Math.cos(t)),i%4?G:S)}
 disc(7,K);disc(6,D)
}
dial(false);lozenge(3,G);lozenge(2,K);save('black_hole_compass_top');
for(let k=0;k<18;k++){
 dial(true);
 if(k===16)rect(12,15,8,2,I);else if(k===17){lozenge(6,P);lozenge(3,W)}
 else {let t=k*Math.PI/8;each((x,y,a,b)=>{let r=a*Math.sin(t)-b*Math.cos(t),w=a*Math.cos(t)+b*Math.sin(t);
 if(r>=-8&&r<12&&Math.abs(w)<3.55-Math.abs(r)*(r<0?.39:.28))dot(x,y,r<0?B:w<0?P:V)
 });disc(2.2,H)}
 save('item/black_hole_compass_'+(k===16?'none':k===17?'vertical':String(k).padStart(2,'0')))
}
// Energy: winding, accumulator and stacked induction bands.
for(let [i,part] of ['pedestal','box','tower'].entries()){
 let c=[Y,O,'ff76a2'][i],f=[Q,'b7532d','9e325e'][i];
 chassis();for(let x of [5,23])border(x,3,4,26,B,I,D);
 for(let j=0;j<4;j++){let y=6+5*j;border(8,y,16,5,f,L,U);rect(10,y+1,12,2,j%2?Q:f)}
 if(i===0){lozenge(10,D);lozenge(8,U);lozenge(6,O);lozenge(3,Y)}
 else for(let x of (i===1?[10,17]:[9,14,19])){
 border(x,5,i===1?6:4,22,K,G,D);
 for(let j=0;j<(i===1?3:6);j++)rect(x+1,7+j*(i===1?6:3),i===1?4:2,i===1?4:2,c)}
 save('fold_'+part);
 chassis();oct(11,D);oct(10,f);oct(9,K);oct(7,c);oct(6,f);oct(5,D);
 for(let j=0;j<=i;j++)rect(15-3*i+6*j,14,2,4,c);
 save('fold_'+part+'_cap');
 write('fold_energy_'+part,{parent:'minecraft:block/cube_bottom_top',textures:{top:'void_aperture:block/fold_'+part+'_cap',side:'void_aperture:block/fold_'+part,bottom:'void_aperture:block/reality_cap'}})
}


// Projection deck. The UV window for the front is only x=6..25, y=20..29.
function tile(c,hi,lo){
 kit();each((x,y)=>{let a=x%8,b=y%8;dot(x,y,a===7||b===7?lo:a===0||b===0?hi:pick([c,c,c,c,lo]))})
}
for(let [name,base,light,shadow] of [['copper',Q,L,U],['collar',B,G,K],['sole',A,B,K],['side',B,G,A],['rear',A,B,K]]){
 tile(base,light,shadow);
 if(name==='side'||name==='rear'){border(5,20,22,10,K,G,D);for(let x=8;x<25;x+=3)rect(x,22,2,6,name==='side'?Q:B)}
 save('projector/base_'+name)
}
chassis();oct(12,D);oct(11,Q);oct(10,U);oct(8,K);pinwheel(d=>{for(let i=3;i<11;i++)for(let j=15;j<17;j++)d(j,i,L)});save('projector/base_deck');
for(let [state,c,h,dim] of [['idle',G,I,B],['editing',C,W,T],['active',M,N,E]]){
 chassis();border(6,20,20,10,K,G,D);border(7,21,18,8,D,A,B);
 if(state==='idle')rect(11,24,10,2,c);
 if(state==='editing'){for(let x of [10,20])for(let y of [22,26])rect(x,y,2,2,c);rect(14,23,4,4,h)}
 if(state==='active'){for(let y of [22,24,26])rect(10,y,12,1,y===24?h:c)}
 save('projector/base_front_'+state);
 tile(dim,c,dim);border(2,4,28,24,c,h,dim);rect(4,10,24,12,dim);
 for(let j=0;j<3;j++)border(6+j*7,12,5,8,c,h,dim);save('projector/base_channel_'+state);
 each((x,y,a,b)=>{let r=Math.abs(a)+Math.abs(b);dot(x,y,r<6?h:r<14?(a+b<0?h:c):r<19?dim:(x+y)%7===0?h:c)});
 save('projector/base_crystal_'+state)
}
// Endgame projector has two independent dark arches around a glowing crystal.
const terminal=read('terminal_projector');
for(let [key,c,hi,lo] of [['rim','9259a6',P,'552961'],['shell',A,B,D],['armor','241b39','49355f',D],['core',V,P,'3c2273'],['light','bde7fb',W,'9486ff']]){
 tile(c,hi,lo);
 if(key==='core'){each((x,y,a,b)=>{let r=Math.abs(a)+Math.abs(b);dot(x,y,r<3?W:r<6?P:r<10?V:(x+y)%5?lo:hi)})}
 if(key==='armor'){for(let j=2;j<32;j+=8)for(let y=0;y<32;y++)dot(j,y,y%8===1?P:hi)}
 save('projector/terminal_'+key);terminal.textures[key]='void_aperture:block/projector/terminal_'+key
}
terminal.textures.particle=terminal.textures.shell;write('terminal_projector',terminal);
// The singularity changes from a closed iris to a lensing disc, a gate and a white source.
for(let [state,c,h,low] of [['idle',G,I,B],['calculating',P,W,V],['gate',C,N,T],['white',Y,W,O]]){
 kit();oct(12,D);oct(11,edge(I,B));oct(10,D);stars();
 disc(8.7,low);disc(7.7,c);disc(6.6,K);disc(5.6,state==='white'?H:'080615');
 if(state==='idle'){for(let q=0;q<4;q++)rect(12,11+q*3,8,1,B)}
 if(state==='calculating'||state==='white'){
  for(let x=5;x<=26;x++){
   let y=15-Math.round((x-15)*.32);rect(x,y,1,2,low);dot(x,y,h)
  }
  if(state==='white'){disc(5,W);star(15,15,H)}else{disc(3.5,D);star(20,10,W)}
 }
 if(state==='gate'){lozenge(7,c);lozenge(5,T);lozenge(4,D);star(15,15,W)}
 slot(c);save('singularity/core_front_'+state);
 kit();oct(12,B);oct(11,K);disc(9,low);disc(8,D);disc(6,c);disc(4,D);pinwheel(d=>{for(let x=14;x<=17;x++)for(let y=3;y<=8;y++)d(x,y,y===7?h:low)});
 save('singularity/core_top_'+state)
}
kit();for(let x=5;x<=25;x+=5){border(x,5,3,22,K,B,D);rect(x+1,10,1,12,V)}
save('singularity/core_side');
kit();for(let y=5;y<28;y+=5)border(4,y,24,4,A,G,D);save('singularity/lens_body');
kit();oct(10,D);oct(8,B);oct(6,A);rect(14,8,4,15,P);chev(15,21,1,W);save('singularity/lens_top');
iris();disc(8,B);disc(7,K);disc(5,V);disc(4,D);save('singularity/lens_back');
kit();oct(12,D);oct(11,edge(S,G));disc(10,D);disc(9,T);disc(8,C);disc(7,'21508e');disc(5,'459aca');disc(3,N);star(13,12,W);save('singularity/lens_front');
for(let key of ['shell','metal']){
 kit();for(let y=0;y<32;y++){rect(0,y,32,1,y%8===0?G:y%8===7?K:y%8===3&&key==='metal'?P:B)}
 if(key==='shell')for(let x of [2,10,18,26])border(x,4,5,24,A,I,D);
 save('orbit_drum_'+key)
}
// Keep the material of each image. Small inlaid ticks on the upper left
// and lower right identify a projection even when its main face looks solid.
for(let terminal of [false,true]){
 let key=terminal?'terminal':'base';kit();each((x,y)=>dot(x,y,(x+y)%7?terminal?P:M:W));save('projector/mark_'+key)
}
for(let name of fs.readdirSync(out+'/models/block').filter(s=>/^(terminal_image_.*|projection_.*_on)\.json$/.test(s))){
 let n=name.slice(0,-5),t=n.startsWith('terminal'),model=read(n);
 if(t){
  let style=n.slice(15),all=model.textures?.all||model.textures?.side;
  let mat=style==='1'?'glass':style==='6'?'basalt_side':style==='7'?'quartz_block_side':null;
  if(!all&&!mat)throw Error(n);
  let side=all||'minecraft:block/'+mat,top=style==='6'?'minecraft:block/basalt_top':style==='7'?'minecraft:block/quartz_block_top':side;
  model={parent:'minecraft:block/block',textures:{side,top,bottom:style==='7'?'minecraft:block/quartz_block_bottom':top,particle:'#side'},elements:[{from:[0,0,0],to:[16,16,16],faces:{}}]};
  if(style==='1')model.render_type='minecraft:translucent';
  for(let f of ['north','south','east','west','up','down'])model.elements[0].faces[f]={texture:f==='up'?'#top':f==='down'?'#bottom':'#side',cullface:f}
 }
 model.textures.mark='void_aperture:block/projector/mark_'+(t?'terminal':'base');
 const source=model.elements[0];model.elements=[source];
 for(let [f,axis,bottom] of [['north',2,true],['south',2,false],['east',0,false],['west',0,true],['up',1,false],['down',1,true]]){
 let axes=[0,1,2].filter(i=>i!==axis),[l,h]=axes;
 if(source.to[h]-source.from[h]<6||source.to[l]-source.from[l]<6)continue;
 for(let corner=0;corner<2;corner++)for(let bar=0;bar<2;bar++){
 let a=source.from.slice(),b=source.to.slice();
 if(bottom){b[axis]=a[axis];a[axis]-=.026}else{a[axis]=b[axis];b[axis]+=.026}
 for(let j of axes){let rev=j===l?corner:!corner,len=(j===l)===!!bar?1.75:.5;
 if(rev){b[j]-=.5;a[j]=b[j]-len}else{a[j]+=.5;b[j]=a[j]+len}}
 let face={texture:'#mark',uv:[0,0,8,8]};if(t)face.cullface=f;
 model.elements.push({from:a,to:b,faces:{[f]:face}})
 }}
 fs.writeFileSync(out+'/models/block/'+name,JSON.stringify(model)+'\n')
}
