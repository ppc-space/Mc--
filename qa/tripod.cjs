// Compile the R6 instrument into grid-local polygons and a separate effects library.
const fs=require('fs'),zlib=require('zlib'),{sin,cos,PI,hypot,abs,min,max,floor,round}=Math;
const TAU=PI*2,out='src/main/resources/',cells=new Map(),fx=new Map();
const dark=0x151224,basalt=0x211c30,black=0x0b0a14,slate=0x333952,steel=0x505871,
 edge=0x9197a9,gold=0xd4a04c,sun=0xffdc89,bronze=0x946028,cyan=0x24daef,ice=0xb4ffff;
let group=null;
const shade=require('./tripod-shade.cjs');
// R6.6 saved indices and collision hulls are immutable. A visual overhang is
// owned by the nearest existing part, never by a new construction slot.
const layout=zlib.gunzipSync(fs.readFileSync(out+'orbit-tripod.layout.gz'));
for(let i=0;i<layout.length;i+=16){
 const [x,y,z,id]=[0,1,2,3].map(k=>layout.readInt8(i+k));
 const bounds=Array.from({length:6},(_,k)=>layout.readUInt16BE(i+4+k*2)/16384);
 cells.set([x,y,z].join(','),{x,y,z,id,bounds,faces:[]});
}
function owner(x,y,z,vs){
 const at=cells.get([x,y,z].join(','));
 if(at)return at;
 const mid=[0,1,2].map(k=>vs.reduce((sum,p)=>sum+p[k],0)/4);
 let best=null,distance=Infinity;
 for(let i=-1;i<=1;i++)for(let j=-1;j<=1;j++)for(let k=-1;k<=1;k++){
  const c=cells.get([x+i,y+j,z+k].join(','));
  if(!c)continue;
  const d=hypot(...[i,j,k].map((v,t)=>max(0,v+c.bounds[t]-mid[t],mid[t]-v-c.bounds[t+3])));
  if(d<distance){best=c;distance=d}
 }
 if(!best||distance>.49)throw Error('Unattached detail '+[x,y,z,distance]);
 return best;
}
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
 shade.surface(p);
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
   if(x===0&&z===14&&y===0)continue; // printed core
   const cell=owner(x,y,z,vs);
   cell.faces.push([c,...vs.map(p=>[p[0]+x-cell.x,p[1]+y-cell.y,p[2]+z-cell.z])]);
  }
 }
}
const polar=(a,r,y,u=0)=>[sin(a)*r+cos(a)*u,y,cos(a)*r-sin(a)*u];
function box(x,y,z,w,h,d,c,a=0){
 let pts=Array.from({length:8},(_,i)=>{let [u,v,t]=polar(a,i&4?d/2:-d/2,i&2?h/2:-h/2,i&1?w/2:-w/2);return [x+u,y+v,z+t]});
 for(let f of [[0,4,6,2],[5,1,3,7],[1,0,2,3],[4,5,7,6],[2,6,7,3],[0,1,5,4]])face(c,...f.map(i=>pts[i]));
}
function bar(a,r,y,w,h,d,c,u=0){box(...polar(a,r,y,u),w,h,d,c,a)}
// Bevel all four top edges. The inset top and the foot are separate planes.
function plate(a,r,y,w,h,d,body,rim,top,bevel,u=0){
 const corners=(Y,b)=>[[-1,-1],[-1,1],[1,1],[1,-1]].map(([i,j])=>polar(a,r+j*(d/2-b),Y,u+i*(w/2-b)));
 const foot=corners(y,0),edge=corners(y+h-bevel,0),cap=corners(y+h,bevel);
 face(body,...foot.slice().reverse());face(top,...cap);
 for(let i=0;i<4;i++){
  const j=(i+1)%4;
  face(body,foot[i],foot[j],edge[j],edge[i]);
  face(rim,edge[i],edge[j],cap[j],cap[i]);
 }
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
  if(!r)face(color,a,e,d);else if(!R)face(color,a,b,d);else face(color,a,b,e,d);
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
// Staggered basalt foundation. Leave a real shadow seam under the raised perimeter.
const iron=0x66738a,trim=0xa7b5c3,graphite=0x25273b,brass=0xb5813c;
for(let y=0;y<2;y++)for(let x=-13;x<=13;x++)for(let z=-13;z<=13;z++){
 const r=hypot(x,z);if(r>(y?12.9:13.65))continue;
 const c=[0x26243b,0x27253d,0x2b2742,0x29253a][floor(random()*4)];
 if(!y){
  if(r>12.48){
   box(x,.396,z,.966,.792,.966,0x201d33);
   box(x,.26,z,.994,.17,.994,graphite);
   plate(0,z,.77,.998,.23,.998,graphite,steel,0x323049,.065,x);
  }else box(x,.5,z,1,1,1,0x201d33);
  continue;
 }
 box(x,1.13,z,1,.26,1,black);
 if(r>=11.45)plate(0,z,1.26,.992,.122,.992,graphite,0x474461,c,.042,x);
 else box(x,1.321,z,.989,.122,.989,c);
}
// Two brass lips separated by the dark bed of the graduated scale.
for(const [r,w,h,c] of [[11.94,.24,.19,graphite],[11.94,.17,.215,brass],[11.94,.09,.239,gold],
 [11.71,.059,.101,bronze],[10.22,.13,.096,brass],[9.75,.05,.046,bronze],
 [6.05,.058,.047,bronze],[4.56,.15,.128,brass]])ring(r,1.378+h/2,w,h,c,120);
for(let i=0;i<192;i++){
 const a=i*TAU/192,l=i%8===0?1.37:i%4===0?.73:.35;
 const h=i%8===0?.114:i%4===0?.082:.048;
 bar(a,11.61-l/2,1.38+h/2,i%4?.054:.104,h,l,i%4?gold:sun);
 if(i%8===0)bar(a,8.08,1.4,.046,.047,3.34,brass);
}
for(let i=0;i<8;i++){
 const a=(i+.5)*TAU/8;
 for(const s of [-1,1])for(const t of [-1,1])rod(polar(a,8+t*.52,1.428),polar(a,8,1.428,s*.2),.087,gold);
}
for(let i=0;i<4;i++){
 const a=(i+.5)*TAU/4;
 bar(a,8.4,1.433,.085,.109,8.55,gold);
 for(const s of [-1,1])for(const t of [-1,1])
  rod(polar(a,10.85+t*1.12,1.521),polar(a,10.85,1.521,s*.34),.114,sun);
}
// The console occupies the south foot, whose center upper cell is the control block.
function commandConsole(){
 const glass=0x132733,display=0x329da6,selection=0x56e5f2;
 plate(0,13,1.015,2.73,.23,2.68,graphite,steel,slate,.071);
 bar(0,13,1.64,1.9,.82,1.8,black);
 plate(0,12.67,1.997,2.18,1.185,1.96,graphite,steel,slate,.165);
 for(const side of [-1,1]){
  const x=side*.994;
  plate(0,13.16,1.246,.465,.32,2.12,graphite,iron,slate,.075,x);
  plate(0,13.08,1.559,.325,.54,1.61,graphite,steel,iron,.085,x);
  plate(0,13,1.45,.22,.81,.63,slate,iron,steel,.052,side*1.411);
  bar(0,14.15,1.58,.127,.11,.11,brass,x);
 }
 plate(0,13.36,1.93,2.42,.226,1.96,graphite,iron,slate,.077);
 plate(0,14.333,2.061,.82,.047,.28,black,steel,graphite,.018);
 for(let i=0;i<3;i++)
  plate(0,14.402,2.109,.143,.028,.12,graphite,iron,i===1?brass:steel,.015,(i-1)*.215);

 // A pitched, chamfered display sits inside a separate metal bezel.
 const point=(x,y,offset)=>[x,y,14.399-.46*(y-2.14)+offset];
 const outline=(half,bottom,top,cut,offset)=>[
  [-half+cut,bottom],[half-cut,bottom],[half,bottom+cut],[half,top-cut],
  [half-cut,top],[-half+cut,top],[-half,top-cut],[-half,bottom+cut],
 ].map(([x,y])=>point(x,y,offset));
 const back=outline(1.052,2.104,3.016,.144,-.412);
 const housing=outline(1.29,2.134,3.165,.148,-.019);
 const lip=outline(1.206,2.184,3.119,.106,.012);
 const socket=outline(1.056,2.257,3.042,.083,.012);
 const displayPane=outline(1.009,2.279,3.018,.069,-.056);
 const ring=(outer,inner,materials)=>{
  for(let i=0;i<outer.length;i++){
   const j=(i+1)%outer.length;
   face(materials[i],outer[i],outer[j],inner[j],inner[i]);
  }
 };
 face(graphite,...back.slice().reverse());
 ring(back,housing,[graphite,steel,slate,steel,slate,iron,slate,iron]);
 ring(housing,lip,[steel,iron,steel,iron,iron,iron,iron,iron]);
 ring(lip,socket,[bronze,steel,graphite,steel,brass,steel,graphite,steel]);
 ring(socket,displayPane,Array(8).fill(black));
 face(glass,...displayPane);

 // Keep the orbit trace in the recessed glass plane and leave the rest dark.
 const mark=(x,y)=>point(x,y,-.042);
 const orbit=(angle,size)=>{
  const u=.635*size*cos(angle),v=.224*size*sin(angle);
  return mark(u+.23*v,2.657+v+.093*u);
 };
 for(let step=0;step<15;step++){
  const a=(step*.114+.168)*PI,b=(step*.114+.271)*PI;
  face(step===3||step===4?selection:display,orbit(a,1),orbit(b,1),orbit(b,.924),orbit(a,.924));
 }
 const crossbar=(x,y,w,h,color)=>face(color,mark(x,y),mark(x+w,y),mark(x+w,y+h),mark(x,y+h));
 crossbar(-.917,2.478,.048,.179,display);
 crossbar(-.815,2.478,.042,.109,display);
 crossbar(-.736,2.478,.042,.07,display);
 crossbar(.798,2.735,.109,.038,selection);
 crossbar(.798,2.664,.091,.023,display);
 crossbar(-.171,2.643,.138,.028,display);
 crossbar(.033,2.643,.138,.028,display);
 crossbar(-.019,2.598,.038,.118,selection);
}
// Lowered energy channels, split guide shoes and raised transverse clamps.
for(let i=0;i<4;i++){
 const a=i*TAU/4;
 bar(a,8.1,1.571,1.13,.39,9.1,graphite);
 bar(a,8.1,1.78,.84,.065,9.1,black);
 bar(a,8.25,1.833,.163,.075,7.8,cyan);
 for(const s of [-1,1]){
  bar(a,8.05,1.79,.24,.29,9,steel,s*.49);
  bar(a,8.06,1.846,.085,.146,8.9,black,s*.306);
  for(let j=0;j<6;j++)plate(a,4.29+j*1.42,1.858,.31,.172,1.376,slate,trim,edge,.055,s*.5);
 }
 for(const r of [4.45,8.25,11.5]){
  for(const s of [-1,1]){
   bar(a,r,1.764,.21,.61,.41,steel,s*.666);
   bar(a,r,1.826,.052,.29,.19,bronze,s*.791);
  }
  plate(a,r,2.005,1.53,.135,.4,graphite,iron,steel,.047);
  bar(a,r,2.136,1.32,.038,.092,gold);
 }
 bar(a,13,.5,3,1,3,basalt);
 if(i===0){commandConsole();continue;}
 // Load-bearing corner posts flank a deeply set five-slit output window.
 bar(a,13,1.48,2.78,.96,2.73,slate);
 bar(a,13,2.39,2.52,1.08,2.28,dark);
 plate(a,13,2.897,2.56,.27,2.56,graphite,iron,steel,.072);
 for(const s of [-1,1]){
  bar(a,13,2.006,.403,2.24,2.72,graphite,s*1.227);
  for(const side of [-1,1]){
   const r=13+side*.953;
   bar(a,r,1.523,.5,.917,.822,steel,s*1.22);
   plate(a,r,1.971,.52,.973,.799,graphite,iron,steel,.066,s*1.22);
   for(let j=0;j<4;j++){
    bar(a,r,2.092+j*.199,.14,.093,.691,iron,s*1.474);
    bar(a,13+side*1.356,2.092+j*.199,.448,.093,.111,steel,s*1.25);
   }
  }
  plate(a,13,2.929,.57,.311,2.852,slate,trim,edge,.092,s*1.227);
  bar(a,13,2.034,.106,1.56,.87,black,s*1.422);
  bar(a,13,2.12,.05,.94,.154,cyan,s*1.474);
  for(const side of [-1,1])bar(a,13+side*.437,2.046,.13,1.674,.099,iron,s*1.49);
  bar(a,13,1.23,.491,.157,2.836,bronze,s*1.238);
  const r=13+s*1.18;
  bar(a,r,2.414,2.01,.915,.115,black);
  for(const y of [1.957,2.88])bar(a,13+s*1.323,y,2.024,.136,.313,steel);
  for(let j=-2;j<=2;j++){
   bar(a,13+s*1.279,2.421,.248,.606,.118,0xffa213,j*.336);
   bar(a,13+s*1.337,2.421,.067,.809,.121,iron,j*.336-.169);
  }
  bar(a,13+s*1.337,2.421,.067,.809,.121,iron,.841);
 }
 // Recessed cap with one to four separate brass keys, retaining port IDs.
 bar(a,13,3.177,1.85,.075,1.82,black);
 for(const s of [-1,1]){
  plate(a,13,3.154,.179,.213,1.86,slate,trim,iron,.043,s*.802);
  bar(a,13+s*.811,3.26,1.464,.18,.214,steel);
 }
 for(let j=0;j<4;j++){
  const u=(j-1.5)*.31;
  bar(a,13,3.225,.207,.061,1.016,graphite,u);
  if(j<=i)plate(a,13,3.251,.157,.121,.796,bronze,sun,gold,.032,u);
 }
}
// Three concentric steps around the crystal socket.
for(const [r,y,w,h,c] of [[3.54,1.62,1,.46,graphite],[3.57,1.89,.97,.105,iron],[3.59,1.99,.81,.097,slate],
 [3.03,1.91,.14,.25,gold],[2.58,1.76,.7,.72,dark],[2.35,2.16,.25,.12,cyan],[1.89,1.89,.65,.93,slate],
 [1.96,2.39,.48,.09,edge],[1.59,2.38,.14,.13,gold],[.84,1.86,1.24,.92,black],[1.38,2.32,.16,.15,bronze]])ring(r,y,w,h,c,48);
for(let i=0;i<12;i++){
 const a=i*TAU/12;
 plate(a,3.58,1.702,.842,.565,1.22,slate,iron,steel,.102);
 for(const s of [-1,1])plate(a,3.58,2.235,.193,.157,1.008,slate,trim,edge,.047,s*.236);
 plate(a,3.58,2.255,.151,.102,.826,bronze,sun,gold,.03);
 bar(a,4.151,1.912,.53,.233,.125,black);
 bar(a,4.236,1.92,.237,.092,.05,brass);
}
for(let i=0;i<4;i++){
 const a=i*TAU/4;
 const points=[[.58,2.24],[1.6,3.74],[1.86,4.35],[1.56,4.94],[.74,5.88]];
 for(let j=1;j<points.length;j++){
  const A=polar(a,...points[j-1]),B=polar(a,...points[j]);
  rod(A,B,j<3?.21:.125,gold);
  rod(A.map((x,k)=>x+(k===1?.04:0)),B.map((x,k)=>x+(k===1?.04:0)),.072,sun);
 }
}
ring(1.83,4.32,.111,.117,gold,32);
// A split race: daylight passes between the upper rail and the dark lower rail.
const R=11.46,H=16.42,angles=[-2.29,-2.29+TAU/3,-2.29+2*TAU/3];
for(const [y,w,h,c] of [[-.194,.47,.147,graphite],[-.117,.485,.051,iron],
 [.107,.477,.097,brass],[.173,.524,.046,gold],[.215,.372,.065,slate]])
 ring(R,H+y,w,h,c,120);
for(let i=0;i<24;i++){
 const a=i*TAU/24;
 bar(a,R,H,.648,.502,.491,black);
 for(const s of [-1,1]){
  bar(a,R,H,.116,.617,.755,brass,s*.331);
  for(const t of [-1,1])bar(a,R+s*.284,H,.081,.534,.127,iron,t*.108);
 }
 bar(a,R,H-.293,.842,.128,.814,bronze);
 plate(a,R,H+.248,.87,.156,.82,bronze,sun,gold,.047);
 plate(a,R,H+.4,.492,.1,.452,slate,iron,steel,.04);
 bar(a,R,H+.511,.189,.039,.16,gold);
 // Narrow intervening bridge inside the open section.
 bar(a+PI/24,R,H,.197,.451,.398,steel);
 for(const s of [-1,1])bar(a+s*TAU/72,R+.223,H+.111,.189,.211,.126,bronze);
}
for(const a of angles){
 // Split boxed girders with cross ties and an exposed central channel.
 bar(a,6.1,H-.156,.54,.117,9.86,graphite);
 for(const s of [-1,1]){
  bar(a,6.1,H+.038,.151,.318,9.86,steel,s*.248);
  bar(a,6.1,H+.08,.064,.089,9.86,gold,s*.339);
  bar(a,6.1,H+.21,.124,.052,9.86,edge,s*.256);
 }
 for(let j=0;j<7;j++){
  const at=2.35+j*1.245;
  plate(a,at,H+.162,.805,.159,.244,graphite,iron,steel,.048);
  bar(a,at,H-.053,.745,.426,.148,graphite);
  bar(a,at,H+.321,.161,.046,.109,gold);
 }
 const [x,,z]=polar(a,R,0);
 const shaft=(y,Y,r,t,c)=>frustum(x,z,y,Y,r,t,c,8,a+PI/8);
 const at=(b,r,y,u=0)=>{const p=polar(b,r,y,u);return [x+p[0],y,z+p[2]]};
 // Load-bearing core with alternating protective fins and uncovered light guides.
 shaft(10.35,11.98,.16,.86,[graphite,slate]);
 shaft(11.98,14.85,.713,.713,dark);
 shaft(14.85,15.85,.86,.42,[slate,graphite]);
 for(const y of [12.05,14.67]){
  shaft(y-.091,y,.826,.945,bronze);
  shaft(y,y+.124,.945,.945,gold);
  shaft(y+.124,y+.22,.945,.817,steel);
 }
 for(let j=0;j<8;j++){
  const b=a+j*TAU/8;
  for(const s of [-1,1])box(...at(b,.747,13.45,s*.208),.117,2.57,.219,iron,b);
  if(j%2===0){
   box(...at(b,.692,13.45),.096,2.56,.084,cyan,b);
   rod(at(b,.2,10.55),at(b,.828,11.99),.052,cyan);
  }else{
   box(...at(b,.733,13.45),.297,2.51,.165,slate,b);
   for(let k=0;k<6;k++)box(...at(b,.825,12.62+k*.298),.279,.089,.113,steel,b);
  }
  for(const y of [12.358,14.449])box(...at(b,.819,y),.442,.108,.156,brass,b);
 }
 shaft(15.82,16.02,.84,1.15,bronze);shaft(16.02,16.78,1.15,1.15,slate);
 shaft(16.78,16.89,1.17,1.17,gold);shaft(16.89,17.13,1.14,.73,steel);
 shaft(17.13,17.25,.68,.68,brass);shaft(17.25,17.29,.483,.41,graphite);
 for(let i=0;i<4;i++){
  const b=a+i*TAU/4;
  box(...at(b,1.07,16.39),.72,.52,.12,black,b);
  box(...at(b,1.14,16.39),.42,.18,.07,cyan,b);
  for(const s of [-1,1])box(...at(b,1.139,16.39,s*.351),.101,.57,.2,iron,b);
 }
}
for(const [y,Y,r,t,c] of [[15.45,15.73,1.22,1.75,dark],[15.73,15.85,1.76,1.76,gold],[15.85,16.61,1.78,1.78,slate],
 [16.61,16.78,1.85,1.85,gold],[16.78,17,1.75,1.39,steel],[17,17.18,1.31,1.31,bronze]])frustum(0,0,y,Y,r,t,c,12,PI/12);
for(let i=0;i<8;i++){
 const a=i*TAU/8;
 bar(a,1.77,16.23,.97,.52,.18,black);bar(a,1.88,16.26,.59,.14,.06,cyan);
 for(const s of [-1,1])bar(a,1.852,16.237,.111,.623,.235,iron,s*.48);
 rod(polar(a,1.26,17.11),polar(a,.92,17.8),.16,sun);
}
ring(.87,17.41,.13,.11,gold,24);
// Resolve flat trim overlaps at the precision used by the renderer. Check
// each cell independently so removing a part never uncovers a gap in another.
function trimCoplanar(faces){
 const planes=new Map(),resolved=[];
 for(let i=faces.length-1;i>=0;i--){
  const [color,...points]=faces[i];
  const axis=points[0].findIndex((_,k)=>points.every(p=>round(p[k]*16384)===round(points[0][k]*16384)));
  if(axis<0){resolved.push([faces[i]]);continue;}
  const u=(axis+1)%3,v=(axis+2)%3;
  const uv=points.map(p=>[round(p[u]*16384),round(p[v]*16384)]);
  const left=min(...uv.map(p=>p[0])),right=max(...uv.map(p=>p[0]));
  const low=min(...uv.map(p=>p[1])),high=max(...uv.map(p=>p[1]));
  if(left===right||low===high||new Set(uv.map(p=>p.join(','))).size!==4||
     uv.some(([x,y])=>(x!==left&&x!==right)||(y!==low&&y!==high))){
   resolved.push([faces[i]]);continue;
  }
  const winding=Math.sign(cross(sub(points[1],points[0]),sub(points[2],points[0]))[axis]);
  const key=[axis,round(points[0][axis]*16384),winding].join(',');
  const rect=[left,right,low,high],occluders=planes.get(key)??[];
  let exposed=[rect];
  for(const [a,b,c,d] of occluders){
   exposed=exposed.flatMap(([x,X,y,Y])=>{
    const l=max(a,x),r=min(b,X),s=max(c,y),t=min(d,Y);
    if(l>=r||s>=t)return [[x,X,y,Y]];
    return [[x,l,y,Y],[r,X,y,Y],[l,r,y,s],[l,r,t,Y]].filter(([l,r,s,t])=>l<r&&s<t);
   });
   if(!exposed.length)break;
  }
  if(exposed.length===1&&exposed[0]===rect){
   resolved.push([faces[i]]);
  }else{
   resolved.push(exposed.map(([l,r,s,t])=>[color,...points.map((p,j)=>{
    const q=p.slice();
    q[u]=(uv[j][0]===left?l:r)/16384;
    q[v]=(uv[j][1]===low?s:t)/16384;
    return q;
   })]));
  }
  occluders.push(rect);
  planes.set(key,occluders);
 }
 return resolved.reverse().flat();
}
// The client mesh uses signed 1/16384 positions, plus one occlusion byte per vertex.
// Game logic only needs the independent 16-byte records in orbit-tripod.layout.gz.
function u16(n){let b=Buffer.alloc(2);b.writeUInt16BE(n);return b}
const buffers=[];
let total=0;
for(const {x,y,z,id,faces:rawFaces} of cells.values()){
 const faces=trimCoplanar(rawFaces);
 if(!faces.length)throw Error('Empty member '+[x,y,z]);
 total+=faces.length;
 const b=Buffer.alloc(6+31*faces.length);
 b.set([x,y,z,id]);b.writeUInt16BE(faces.length,4);
 let off=6;
 for(const [color,...ps] of faces){
  b.writeUIntBE(color,off,3);off+=3;
  for(const p of ps)for(const v of p){b.writeInt16BE(round(v*16384),off);off+=2}
  const world=ps.map(p=>[p[0]+x-.5,p[1]+y,p[2]+z-.5]);
  b.set(shade.bake(world),off);off+=4;
 }
 buffers.push(b);
}
const save=(file,parts)=>fs.writeFileSync(out+file,zlib.gzipSync(Buffer.concat(parts),{level:9}));
save('orbit-tripod.cells.gz',buffers);
console.log('cells',cells.size,'quads',total);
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
