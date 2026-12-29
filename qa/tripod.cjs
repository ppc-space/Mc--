// Compile the R6 instrument into grid-local polygons and a separate effects library.
const fs=require('fs'),zlib=require('zlib'),{sin,cos,PI,hypot,abs,min,max,floor,round}=Math;
const TAU=PI*2,out='src/main/resources/',cells=new Map(),fx=new Map();
const dark=0x151224,basalt=0x211c30,black=0x0b0a14,slate=0x333952,steel=0x505871,
 edge=0x9197a9,light=0xc4c9ce,gold=0xd4a04c,sun=0xffdc89,bronze=0x946028,cyan=0x24daef,ice=0xb4ffff;
let group=null,kind=33,reserve=false;
const sub=(a,b)=>a.map((x,i)=>x-b[i]),cross=([x,y,z],[u,v,w])=>[y*w-z*v,z*u-x*w,x*v-y*u];
const mix=(a,b,t)=>a.map((x,i)=>x+(b[i]-x)*t);
function clip(p,k,d,s){
 let q=[],a=p.at(-1);
 for(const b of p){
   const A=(a[k]-d)*s>=0,B=(b[k]-d)*s>=0;
   if(A!==B)q.push(mix(a,b,(d-a[k])/(b[k]-a[k])));
   if(B)q.push(b);a=b;
 }
 return q;
}
function face(c,...p){
 if(group){
   if(!fx.has(group))fx.set(group,[]);
   fx.get(group).push([c,...p,p.at(-1)].slice(0,5));return;
 }
 let n=cross(sub(p[1],p[0]),sub(p[2],p[0]));
 if(hypot(...n)<1e-8)return;
 const bounds=p[0].map((_,k)=>{
   let v=p.map(x=>x[k]+(k==1?0:.5)),lo=min(...v),hi=max(...v);
   if(hi-lo<1e-6)lo=hi=(lo+hi)/2-Math.sign(n[k])*1e-5;
   return [floor(lo+1e-7),floor(hi-1e-7)];
 });
 for(let x=bounds[0][0];x<=bounds[0][1];x++)for(let y=bounds[1][0];y<=bounds[1][1];y++)for(let z=bounds[2][0];z<=bounds[2][1];z++){
  let origin=[x-.5,y,z-.5],q=p.map(a=>sub(a,origin));
  for(let k=0;k<3&&q.length;k++)q=clip(clip(q,k,0,1),k,1,-1);
  q=q.filter((a,i)=>hypot(...sub(a,q[(i+1)%q.length]))>.0001);
  if(q.length<3)continue;
  for(let i=1;i+1<q.length;i+=2){
   let vs=[q[0],q[i],q[i+1],q[i+2]||q[i+1]];
   if(hypot(...cross(sub(vs[1],vs[0]),sub(vs[2],vs[0])))<.000002)continue;
   const key=[x,y,z].join(',');
   if(!cells.has(key))cells.set(key,{x,y,z,id:kind,faces:[]});
   const cell=cells.get(key);cell.id=max(cell.id,kind);if(!reserve)cell.faces.push([c,...vs]);
  }
 }
}
const polar=(a,r,y,u=0)=>[sin(a)*r+cos(a)*u,y,cos(a)*r-sin(a)*u];
function box(x,y,z,w,h,d,c,a=0){
 let pts=Array.from({length:8},(_,i)=>{let [u,v,t]=polar(a,i&4?d/2:-d/2,i&2?h/2:-h/2,i&1?w/2:-w/2);return [x+u,y+v,z+t]});
 for(let f of [[0,4,6,2],[5,1,3,7],[1,0,2,3],[4,5,7,6],[2,6,7,3],[0,1,5,4]])face(c,...f.map(i=>pts[i]));
}
function bar(a,r,y,w,h,d,c,u=0){box(...polar(a,r,y,u),w,h,d,c,a)}
// Subdivide existing surfaces before grid clipping. This preserves the outer profile,
// including the side walls of the rotating hangers, without coplanar overlays.
function inlay(quad,rows){
 // Register the unsplit quad first to keep the existing save's cell order.
 reserve=true;face(0,...quad);reserve=false;
 let last=0;
 const point=(u,v)=>mix(mix(quad[0],quad[1],u),mix(quad[3],quad[2],u),v);
 for(const [end,...segments] of rows){
  let left=0;
  for(let i=0;i<segments.length;i+=2){
   const right=segments[i];
   face(segments[i+1],point(left,last),point(right,last),point(right,end),point(left,end));
   left=right;
  }
  if(left!==1||end<=last)throw Error('Invalid inlay row');
  last=end;
 }
 if(last!==1)throw Error('Incomplete inlay');
}
function engraved(a,r,y,w,h,d,c,tiles,u=0){
 const [x,,z]=polar(a,r,y,u);
 let pts=Array.from({length:8},(_,i)=>{let [s,v,t]=polar(a,i&4?d/2:-d/2,i&2?h/2:-h/2,i&1?w/2:-w/2);return [x+s,y+v,z+t]});
 const faces=[[0,4,6,2],[5,1,3,7],[1,0,2,3],[4,5,7,6],[2,6,7,3],[0,1,5,4]];
 faces.forEach((f,i)=>{
  const p=f.map(k=>pts[k]);
  if(tiles[i])inlay(p,tiles[i]);else face(c,...p);
 });
}
const collar=[[.1,1,bronze],[.24,1,gold],[.34,.13,gold,.87,bronze,1,gold],
 [.66,.13,gold,.2,bronze,.32,black,.42,edge,.58,black,.68,edge,.8,black,.87,bronze,1,gold],
 [.76,.13,gold,.87,bronze,1,gold],[.91,1,gold],[1,1,sun]];
function capCode(i){
 const code=[.17,steel,.22,black,.28,bronze,.33,black];
 for(let k=0;k<4;k++)code.push(.38+k*.08,k<=i?sun:slate,.41+k*.08,black);
 code.push(.72,black,.78,bronze,.83,black,1,steel);
 return [[.07,1,edge],[.19,1,steel],[.24,1,black],[.34,.17,steel,.83,black,1,steel],
  [.66,...code],[.76,.17,steel,.83,black,1,steel],[.81,1,black],[.94,1,steel],[1,1,edge]];
}
function hanger(c,i){
 const pin=[.12,c,.19,bronze,.26,gold,.74,slate,.81,gold,.88,bronze,1,c];
 const vane=[.08,steel,.17,black,.26,c,.74,i%2?slate:c,.83,c,.92,black,1,steel];
 return [[.025,1,black],[.047,1,bronze],[.075,1,gold],[.104,1,black],[.16,...pin],
  [.24,...vane],[.27,.18,steel,.82,black,1,steel],[.31,.18,steel,.82,bronze,1,steel],
  [.82,...vane],[.88,...pin],[.91,1,black],[.936,1,gold],[.975,1,bronze],[1,1,black]];
}

function ring(r,y,w,h,c,N=96,offset=0){
 let pt=(i,s,t)=>polar(offset+i*TAU/N,r+s*w/2,y+t*h/2);
 for(let i=0;i<N;i++){
  let a=pt(i,1,-1),b=pt(i+1,1,-1),d=pt(i,1,1),e=pt(i+1,1,1);
  let f=pt(i,-1,-1),g=pt(i+1,-1,-1),j=pt(i,-1,1),k=pt(i+1,-1,1);
  face(c,a,b,e,d);face(c,g,f,j,k);face(c,d,e,k,j);face(c,b,a,f,g);
 }
}
function frustum(x,z,y,Y,r,R,c,N=8,angle=0){
 const pt=(i,u,t)=>[x+u*sin(angle+i*TAU/N),t,z+u*cos(angle+i*TAU/N)];
 for(let i=0;i<N;i++){
  let a=pt(i,r,y),b=pt(i+1,r,y),d=pt(i,R,Y),e=pt(i+1,R,Y);
  const color=Array.isArray(c)?c[i%c.length]:c;
  if(!r)face(color,a,e,d);else if(!R)face(color,a,b,d);else if(!group&&kind===38&&y===11.98&&Y===14.85)inlay([a,b,e,d],hanger(color,i));else face(color,a,b,e,d);
  if(R)face(color,d,e,[x,Y,z]);if(r)face(color,b,a,[x,y,z]);
 }
}
function rod(A,B,w,c){
 let d=sub(B,A);d=d.map(x=>x/hypot(...d));
 let u=cross(d,abs(d[1])>.98?[1,0,0]:[0,1,0]);u=u.map(x=>x/hypot(...u));
 let v=cross(d,u);
 let pt=(p,i)=>p.map((x,k)=>x+w*.5*(u[k]*cos(i*TAU/6)+v[k]*sin(i*TAU/6)));
 for(let i=0;i<6;i++)face(c,pt(A,i),pt(A,i+1),pt(B,i+1),pt(B,i));
}
let seed=617;
const random=()=>((seed=1664525*seed+1013904223>>>0)/4294967296);
// Two courses of individual volcanic tiles, a fine upper lip and a recessed joint.
for(let y=0;y<2;y++)for(let x=-13;x<=13;x++)for(let z=-13;z<=13;z++){
 let r=hypot(x,z);if(r>(y?12.9:13.65))continue;
 let c=[0x1a172a,0x1d192d,0x221c31,0x1b1829][floor(random()*4)];
 if(!y){box(x,.5,z,1,1,1,dark);continue;}
 box(x,1.17,z,1,.34,1,black);
 box(x,1.345,z,.984,.074,.984,c);
 for(let j=0;j<5;j++){
   let a=floor(random()*14),b=floor(random()*14);
   box(x+(a-6.5)/16,1.384,z+(b-6.5)/16,.06,.004,.06,j%2?0x29233d:0x151226);
 }
}
// Continuous inset brass dial, compass roses and graduations.
for(let [r,w,c] of [[11.94,.1,gold],[11.76,.036,sun],[10.22,.06,gold],[9.75,.04,bronze],[6.05,.05,gold],[4.55,.08,gold]])
 ring(r,1.399,w,.022,c,144);
for(let i=0;i<192;i++){
 let a=i*TAU/192,l=i%8===0?1.48:i%4===0?.74:.34;
 bar(a,11.6-l/2,1.399,.048,.018,l,i%4?gold:sun);
 if(i%8===0)bar(a,8.08,1.399,.035,.017,3.35,bronze);
}
for(let i=0;i<8;i++){
 let a=(i+.5)*TAU/8;
 for(let s of [-1,1])for(let t of [-1,1])rod(polar(a,8+t*.52,1.42),polar(a,8,1.42,s*.2),.058,gold);
}
for(let i=0;i<4;i++){
 let a=(i+.5)*TAU/4;
 bar(a,8.4,1.41,.075,.032,8.55,sun);
 for(let s of [-1,1])for(let t of [-1,1])
  rod(polar(a,10.85+t*1.12,1.45),polar(a,10.85,1.45,s*.34),.09,sun);
}
// Four armored terminals and two parallel guide rails.
for(let i=0;i<4;i++){
 let a=i*TAU/4;
 kind=34;
 bar(a,8.1,1.65,1.18,.5,9.1,slate);bar(a,8.1,1.91,.9,.075,9.1,black);
 for(let s of [-1,1]){
   bar(a,8.05,1.83,.23,.28,9,edge,s*.53);
   bar(a,8.05,1.986,.19,.028,9,steel,s*.53);
 }
 bar(a,8.25,1.96,.14,.065,7.8,cyan);
 for(let r of [4.45,8.25,11.7]){
  bar(a,r,1.82,1.48,.34,.38,steel);bar(a,r,1.997,1.48,.035,.085,gold);
 }
 kind=35;
 bar(a,13,.5,3,1,3,basalt);bar(a,13,1.53,2.85,1.06,2.84,slate);
 bar(a,13,2.39,2.57,1.14,2.45,dark);
 bar(a,13,3.08,2.56,.25,2.23,steel);
 bar(a,13,3.24,1.74,.09,1.83,edge);
 engraved(a,13,3.3,1.51,.07,1.58,slate,{4:capCode(i)});
 for(let s of [-1,1]){
  bar(a,13,1.93,.44,2.43,2.76,steel,s*1.25);
  bar(a,13,3.16,.44,.09,2.74,edge,s*1.25);
  bar(a,13,2.04,.1,1.55,.78,black,s*1.478);
  bar(a,13,2.12,.05,.94,.15,cyan,s*1.53);
  bar(a,13,1.24,.43,.16,2.88,bronze,s*1.25);
 }
 for(let r of [11.67,14.215]){
  bar(a,r,2.43,2,.97,.24,steel);bar(a,r+(r<13?-.13:.13),2.45,1.74,.77,.08,black);
  for(let j=-2;j<=2;j++)bar(a,r+(r<13?-.18:.18),2.45,.225,.51,.05,0xffa213,j*.307);
 }
}
kind=36;
for(let [r,y,w,h,c] of [[3.54,1.62,1,.46,slate],[3.57,1.93,.97,.16,edge],[3.59,2.04,.81,.12,steel],[3.03,1.91,.14,.25,gold],[2.58,1.76,.7,.72,dark],[2.35,2.16,.25,.12,cyan],[1.89,1.89,.65,.93,slate],[1.96,2.39,.48,.09,edge],[1.59,2.38,.14,.13,gold],[.84,1.92,1.24,1.04,black]])ring(r,y,w,h,c,48);
for(let i=0;i<12;i++){
 let a=i*TAU/12;
 bar(a,3.58,1.98,.79,.51,1.18,slate);bar(a,3.58,2.26,.76,.07,1.11,edge);engraved(a,3.58,2.31,.2,.05,1,gold,{4:[[1,.11,bronze,.21,sun,.32,black,.71,gold,.79,black,.86,sun,1,bronze]]});
}
for(let i=0;i<4;i++){
 let a=i*TAU/4;
 let points=[[.58,2.24],[1.6,3.74],[1.86,4.35],[1.56,4.94],[.74,5.88]];
 for(let j=1;j<points.length;j++){
  let A=polar(a,...points[j-1]),B=polar(a,...points[j]);
  rod(A,B,j<3?.21:.125,gold);
  rod(A.map((x,k)=>x+(k===1?.04:0)),B.map((x,k)=>x+(k===1?.04:0)),.072,sun);
 }
}
ring(1.83,4.32,.111,.117,gold,32);
// Three identical tapered hangers and Y spokes.
const R=11.46,H=16.42,angles=[-2.29,-2.29+TAU/3,-2.29+2*TAU/3];
kind=37;
for(let [y,w,h,c] of [[-.12,.46,.21,black],[.028,.48,.12,bronze],[.113,.48,.072,sun],[.17,.45,.049,slate]])ring(R,H+y,w,h,c,120);
for(let i=0;i<24;i++){
 let a=i*TAU/24;
 engraved(a,R,H,.78,.43,.63,gold,{2:collar,3:collar});bar(a,R,H+.232,.54,.049,.43,bronze);bar(a,R,H+.26,.19,.04,.16,sun);
}
for(let a of angles){
 kind=37;
 bar(a,6.1,H,.58,.35,9.86,slate);
 const rails=[];
 for(let u=0;u<8;u++)rails.push((u+.08)/8,black,(u+.18)/8,bronze,(u+.24)/8,edge,(u+1)/8,steel);
 engraved(a,6.1,H+.185,.36,.064,9.86,steel,{4:[[.22,1,slate],[.78,...rails],[1,1,slate]]});
 for(let s of [-1,1])bar(a,6.1,H+.065,.079,.135,9.86,sun,s*.3);
 let [x,,z]=polar(a,R,0);
 function shaft(y,Y,r,t,c){frustum(x,z,y,Y,r,t,c,8,a+PI/8)}
 kind=38;
 shaft(10.35,11.98,.16,.86,[dark,slate,basalt,steel]);
 shaft(11.98,14.85,.86,.86,[dark,slate,basalt,steel]);
 shaft(14.85,15.85,.86,.42,[slate,dark,steel,basalt]);
 for(let j=0;j<8;j++){
   let b=a+j*TAU/8;
   let at=(r,y)=>[x+r*sin(b),y,z+r*cos(b)];
   rod(at(.81,12),at(.81,14.82),.075,black);
   if(j%2===0){
    rod(at(.834,12.06),at(.834,14.78),.065,cyan);
    rod(at(.2,10.55),at(.828,11.99),.052,cyan);
   }
 }
 shaft(15.82,16.02,.84,1.15,bronze);shaft(16.02,16.78,1.15,1.15,[slate,basalt,steel,dark]);
 shaft(16.78,16.89,1.17,1.17,sun);shaft(16.89,17.13,1.14,.73,slate);
 shaft(17.13,17.25,.68,.68,gold);
 for(let i=0;i<4;i++){
  let b=a+i*TAU/4;
  box(x+1.07*sin(b),16.39,z+1.07*cos(b),.72,.49,.12,black,b);
  box(x+1.14*sin(b),16.39,z+1.14*cos(b),.42,.18,.07,cyan,b);
 }
}
kind=39;
for(let [y,Y,r,t,c] of [[15.45,15.73,1.22,1.75,dark],[15.73,15.85,1.76,1.76,gold],[15.85,16.61,1.78,1.78,slate],[16.61,16.78,1.85,1.85,gold],[16.78,17,1.75,1.39,steel],[17,17.18,1.31,1.31,bronze]])frustum(0,0,y,Y,r,t,c,12,PI/12);
for(let i=0;i<8;i++){
 let a=i*TAU/8;
 bar(a,1.77,16.23,.97,.52,.18,black);bar(a,1.88,16.26,.59,.14,.06,cyan);
 rod(polar(a,1.26,17.11),polar(a,.92,17.8),.16,sun);
}
ring(.87,17.41,.13,.11,gold,24);
// Store only the surfaces inside each placeable block. Trim slivers on the edge of a cell.
const buffers=[];
function u16(n){let b=Buffer.alloc(2);b.writeUInt16BE(n);return b}
function rgb(n){return Buffer.of(n>>16,n>>8,n)}
for(let [key,cell] of cells){
 let {x,y,z,faces,id}=cell;
 if(max(abs(x),abs(z))>14||key==='0,0,14')continue;
 let pts=faces.flatMap(f=>f.slice(1)),lo=[0,1,2].map(i=>min(...pts.map(p=>p[i]))),hi=[0,1,2].map(i=>max(...pts.map(p=>p[i])));
 if(hi.some((v,i)=>v-lo[i]<.003))continue;
 buffers.push(Buffer.of(x,y,z,id),u16(faces.length));
 for(let [color,...ps] of faces)buffers.push(rgb(color),...ps.flat().map(k=>u16(round(max(0,min(1,k))*16384))));
}
const save=(file,parts)=>fs.writeFileSync(out+file,zlib.gzipSync(Buffer.concat(parts),{level:9}));
save('orbit-tripod.cells.gz',buffers);
console.log('cells',buffers.filter(b=>b.length===4).length, 'before trimming',cells.size);
// Moving, nonphysical parts. Heights and radii are in world blocks.
function gem(name,r,h,n,top,bottom){
 group=name;
 frustum(0,0,-h,0,0,r,bottom,n);
 frustum(0,0,0,h,r,0,top,n);
}
// PixelFX prism study, rendered as independent three-dimensional facets.
group='jewel';
const crown=[0x985aff,0x8654fa,0x51dfff,0x5941ed,0xc09bff,0x683fee];
const keel=[0x6052ff,0x42eaff,0x346def,0x7e35ee,0x23b9ff,0x79faff];
for(let i=0;i<6;i++){
 const a=i*TAU/6,L=polar(a,1.09,0),R=polar(a+TAU/6,1.09,0);
 for(const s of [-1,1]){
  const T=[0,s*1.47,0],M=polar(a+PI/6,.748,s*.39),C=s>0?crown:keel;
  face(C[i],L,M,T);face(C[(i+2)%6],M,R,T);
  face(s>0?0x9355ff:0x5131ce,L,R,M);
  rod(L,T,.032,s===1?0xe8cbff:0x97ffff);
  rod(M,T,.014,s===1?0xafffff:0xae8fff);
 }
 rod(L,R,.039,0xbfffff);
}
group='shine';
for(let i=0;i<6;i++){
 const a=i*TAU/6,L=polar(a,1.102,0);
 const B=polar(a,.96,.20),D=polar(a,.96,-.20);
 for(const s of [-1,1]){
  const R=polar(a+TAU/6,1.102,0);
  face(0xffffff,L,s===1?B:D,mix(L,R,.18));
 }
}
gem('flare',.105,.27,6,0xffffff,0xc5ffff);
rod([-.22,0,0],[.22,0,0],.047,0xf9ffff);
rod([0,0,-.22],[0,0,.22],.047,0xf9ffff);
gem('aura',1.22,1.65,8,0x8534ff,0x24aeff);
gem('ice',.298,.49,5,[ice,cyan,0xffffff],[cyan,ice,0x43adff]);
group='pink';
frustum(0,0,0,1.44,.395,.395,[0xf472b6,0xff95e9,0xd33eb6,0xffd3ff],6);
frustum(0,0,1.44,2.19,.395,0,[0xff96e6,0xffdffd,0xff58cb],6);
group='coil';ring(1.085,0,.052,.058,0xd87aff,48);
group='tip';ring(.49,0,.032,.036,0xe7acff,32);
group='core';frustum(0,0,0,1,.048,.048,0xefbcff,10);
group='glow';frustum(0,0,0,1,.101,.101,0x942bff,12);
group='haze';
for(const r of [.15,.235,.36])frustum(0,0,0,1,r,r,0x832aff,12);
// Shared cross sections keep the two paths continuous, including at the ends.
for(const [layer,width] of [['spiral',.043],['corona',.104]]){
 group=layer;
 const point=(i,k,j)=>{
  const t=i/160,a=t*TAU*2+j*PI,b=k*TAU/8;
  const r=1.16*sin(PI*.5*min(1,t*8,(1-t)*8))+width*cos(b);
  return [r*cos(a),10.6*t+width*sin(b),r*sin(a)];
 };
 for(let j=0;j<2;j++)for(let i=0;i<160;i++)for(let k=0;k<8;k++){
  let c=layer==='corona'?0x00caff:[0x38efff,0xadffff,0x67ffff,0x18daff,0x16ceff,0x04bdee,0x0fcaff,0x22dfff][k];
  face(c,point(i,k,j),point(i+1,k,j),point(i+1,k+1,j),point(i,k+1,j));
 }
}
const chunks=[];
for(let [name,faces] of fx){
 let count=Buffer.alloc(4);count.writeInt32BE(faces.length);
 chunks.push(u16(name.length),Buffer.from(name),count);
 for(let [c,...p] of faces){
  let b=Buffer.alloc(29);b.writeInt32BE(c);b[4]=200;
  p.flat().forEach((v,i)=>b.writeInt16BE(round(v*3000),5+2*i));chunks.push(b);
 }
}
save('orbit-tripod.fx.gz',chunks);
