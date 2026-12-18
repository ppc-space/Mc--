'use strict';
const T=THREE, pi=Math.PI, tau=pi*2, sin=Math.sin,cos=Math.cos,clamp=x=>Math.max(0,Math.min(1,x)),smooth=(a,b,x)=>{let v=clamp((x-a)/(b-a));return v*v*(3-2*v)};
const renderer=new T.WebGLRenderer({antialias:false,preserveDrawingBuffer:true,alpha:false});
const canvas=renderer.domElement;document.body.prepend(canvas);
const scene=new T.Scene(),camera=new T.OrthographicCamera(-18,18,24,-24,.1,300);
const V=(x,y,z)=>new T.Vector3(x,y,z), C=(x,s=1)=>new T.Color(x).multiplyScalar(s);
function add(p,o,x=0,y=0,z=0){p.add(o);o.position.set(x,y,z);return o}
const group=(p,x,y,z)=>add(p,new T.Group(),x,y,z), mesh=(p,g,m,x,y,z)=>add(p,new T.Mesh(g,m),x,y,z);
const solid=(c,k=1)=>new T.MeshStandardMaterial({color:C(c,k),roughness:.54,metalness:.24}),glows=[];
function lit(c,k=1){let m=new T.MeshBasicMaterial({color:C(c,k)});glows.push([m,m.color.clone()]);return m}
const boxGeo=new T.BoxGeometry(),box=(p,m,x,y,z,w,h,d)=>{let o=mesh(p,boxGeo,m,x,y,z);o.scale.set(w,h,d);return o};
function arc(p,m,r,y,w,h,a=0,len=tau,n=64){
 const g=new T.LatheGeometry([[r-w/2,y-h/2],[r-w/2,y+h/2],[r+w/2,y+h/2],[r+w/2,y-h/2],[r-w/2,y-h/2]].map(([x,y])=>new T.Vector2(x,y)),n,a,len);
 m.side=T.DoubleSide;return mesh(p,g,m)
}
function rod(p,m,a,b,w){let d=b.clone().sub(a),o=box(p,m,...a.clone().lerp(b,.5).toArray(),w,d.length(),w);o.quaternion.setFromUnitVectors(V(0,1,0),d.normalize());return o}
function batch(root){
 let bins=new Map();root.updateWorldMatrix(true,true);
 const inv=root.matrixWorld.clone().invert();
 root.traverse(o=>{if(o.isMesh&&o.geometry===boxGeo){let list=bins.get(o.material)||[];list.push([o,inv.clone().multiply(o.matrixWorld)]);bins.set(o.material,list)}});
 for(let [m,list] of bins){if(list.length<2)continue;let im=new T.InstancedMesh(boxGeo,m,list.length);list.forEach(([o,mx],i)=>{im.setMatrixAt(i,mx);o.removeFromParent()});root.add(im)}
}
const steel=solid(0x546783),white=solid(0xe0e9f6),pale=solid(0xabbdd3),dark=solid(0x21314b),black=solid(0x0c172f),bronze=solid(0xe59c72),purple=solid(0x554a82),ice=lit(0x62edff,3.4),hot=lit(0xb9faff,5),indigo=lit(0x8874ff,2.6),lav=lit(0xd2b7ff,2.2),amber=lit(0xffae63,1.9),azure=lit(0x2296ff,2.5);
add(scene,new T.HemisphereLight(0xdbe9ff,0x8697bc,1.15));
add(scene,new T.DirectionalLight(0xfff2e7,2.15),-24,52,34);
add(scene,new T.DirectionalLight(0x86caff,2.6),10,25,-46);
const coreLight=add(scene,new T.PointLight(0x9cd1d1,120,21,1.65),0,22,0),topLight=add(scene,new T.PointLight(0xa2dddc,230,22,1.5),0,31,0);
let seed=8147;function rnd(){seed=seed*16807%2147483647;return seed/2147483647}
// The backdrop is screen-aligned. The measuring grid and all luminous geometry live in world space.
const shader=(uniforms,frag,opts={})=>new T.ShaderMaterial({uniforms,vertexShader:'varying vec2 v;void main(){v=uv;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',fragmentShader:'varying vec2 v;'+frag,...opts});
const sky=mesh(scene,new T.PlaneGeometry(2,2),shader({},`
float hash(vec2 p){vec3 h=fract(vec3(p.xyx)*.1031);h+=dot(h,h.yzx+33.33);return fract((h.x+h.y)*h.z);}
void main(){vec2 p=v-.5;float k=exp(-4.*dot(p,p));vec3 c=mix(vec3(.001,.003,.009),vec3(.012,.031,.079),k);
vec2 q=v*vec2(380.,260.);float s=hash(floor(q));c+=vec3(.15,.21,.32)*smoothstep(.994,1.,s)*(1.-smoothstep(.02,.23,length(fract(q)-.5)));
gl_FragColor=vec4(c,1.);}`,{depthTest:false,depthWrite:false}));
sky.material.vertexShader='varying vec2 v;void main(){v=uv;gl_Position=vec4(position.xy,1.,1.);}';sky.frustumCulled=false;sky.renderOrder=-10;
const floor=mesh(scene,new T.PlaneGeometry(140,140),shader({},`
void main(){vec2 p=(v-.5)*140.;float r=length(p);
vec2 a=abs(fract(p/2.-.5)-.5)/fwidth(p/2.);float grid=1.-min(min(a.x,a.y),1.);
float ring=1.-smoothstep(.018,.063,min(abs(r-16.),abs(r-16.24)));
float tick=(1.-smoothstep(.01,.05,abs(fract(atan(p.y,p.x)*22.918+.5)-.5)))*step(15.5,r)*step(r,16.);
float ao=exp(-.01*r*r);vec3 c=vec3(.009,.021,.047)+vec3(.018,.047,.078)*(grid*.44+ring+tick)-vec3(.006,.012,.023)*ao;
gl_FragColor=vec4(c,1.-smoothstep(15.,34.,r));}`,{transparent:true,depthWrite:false}),0,-.505,0);floor.rotation.x=-pi/2;floor.renderOrder=-3;
const terrain=group(scene),central=group(scene),arms=group(scene);
const loader=new T.TextureLoader(),ready=Promise.all(Object.entries(textures).map(async ([k,url])=>{
 let t=await loader.loadAsync(url);t.colorSpace=T.SRGBColorSpace;t.magFilter=T.NearestFilter;t.minFilter=T.LinearMipMapLinearFilter;t.anisotropy=4;
 textures[k]=new T.MeshStandardMaterial({map:t,metalness:.21,roughness:.73,color:0xd4dfed});
})).then(()=>{
 function mat(side,cap,face){let a=textures[side],b=textures[cap];return [a,a,b,b,textures[face]||a,a]}
 const types={FRAME:mat('silver_frame','silver_cap'),CORE:mat('core_shell','core_cap'),FOCUSER:mat('panel','panel','lens_face'),BEACON:mat('panel','beacon_in','beacon_out')};
 for(let [x,y,z,t,d] of cells){
 let o=box(d=='Hub'?central:arms,types[t],x,y,z,1,1,1);
 if(t=='FOCUSER'||t=='BEACON')o.rotation.y=Math.atan2(x,z)+(t=='FOCUSER'?pi:0);
 if(y==0){let s=mesh(terrain,new T.PlaneGeometry(4,4),shadow,x,-.49,z);s.rotation.x=-pi/2}
 }batch(central);batch(arms)
});
const shadow=shader({},'void main(){gl_FragColor=vec4(.0003,.001,.002,.88*(1.-smoothstep(.09,.5,length(v-.5))));}',{transparent:true,depthWrite:false});
// Eight-panel assembly. In the locked position a single uninterrupted shell seals all seams.
const hub=group(scene,0,16,0), hull=group(hub),panels=[],injector=group(hub);
box(hull,dark,0,0,0,7.89,7.89,7.89);
for(let i=0;i<4;i++){
 let f=group(hull);f.rotation.y=i*pi/2;
 box(f,pale,0,0,3.95,7.82,7.78,.10);
 box(f,steel,0,0,4.014,5.78,5.78,.08);
 box(f,black,0,0,4.07,5.31,5.31,.09);
 for(let j=0;j<4;j++){
  let q=group(f);q.rotation.z=j*pi/2;
  box(q,white,0,3.43,4.04,5.65,.95,.2);
  box(q,steel,0,3.48,4.15,3.66,.48,.07);
  box(q,black,0,3.48,4.2,3.45,.30,.04);
  for(let n=-6;n<=6;n++)box(q,n%3?steel:ice,n*.257,3.48,4.24,.13,.22,.046).rotation.z=-.25;
  box(q,bronze,0,2.86,4.13,3.45,.11,.12);
  box(q,ice,0,2.62,4.15,2.61,.052,.07);
  box(q,pale,-2.28,2.83,4.13,.97,.43,.14);
  box(q,white,2.28,2.83,4.13,.97,.43,.14);
  for(let n of [-1,1]){box(q,dark,2.24*n,3.47,4.15,.17,.17,.08);box(q,amber,2.24*n,3.47,4.2,.08,.08,.04)}
 }
 const emblem=group(f,0,0,4.13);emblem.rotation.z=pi/4;
 for(let [w,m,z] of [[3.54,steel,0],[3.32,white,.04],[3.13,dark,.085],[2.88,indigo,.11],[2.78,black,.13],[2.23,purple,.15],[1.93,steel,.17],[1.68,black,.19],[1.14,ice,.21],[.87,azure,.23],[.62,hot,.25]])box(emblem,m,0,0,z,w,w,.048);
 for(let j=0;j<4;j++){
 let q=group(emblem);q.rotation.z=j*pi/2;
 box(q,bronze,0,1.59,.126,.79,.27,.08);box(q,ice,0,1.56,.18,.43,.06,.04);
 for(let k=-1;k<=1;k++)box(q,lav,k*.23,1.24,.16,.1,.11,.04);
 let b=group(f);b.rotation.z=j*pi/2;
 for(let k=0;k<4;k++)box(b,k==1?ice:steel,2.26-k*.21,1.7,4.17,.11,1.03-.19*k,.09);
 }
}
batch(hull);
for(let x of [-1,1])for(let y of [-1,1])for(let z of [-1,1]){
 let p=group(hub,2*x,2*y,2*z);panels.push([p,x,y,z]);
 box(p,steel,0,0,0,3.94,3.94,3.94);
 for(let j=0;j<3;j++){
  let s=group(p);if(j==1)s.rotation.y=pi/2;if(j==2)s.rotation.x=-pi/2;
  let n=[z,x,y][j];
  box(s,dark,0,0,1.975*n,3.74,3.74,.018);box(s,pale,0,0,1.987*n,3.55,3.55,.012);
  box(s,steel,0,0,1.996*n,2.85,2.85,.01);box(s,black,0,0,2.004*n,2.4,2.4,.01);
  for(let k=-3;k<=3;k++)box(s,k?steel:bronze,0,k*.295,2.013*n,2.15,.13,.012)
 }
 box(p,white,x*1.45,y*1.45,z*1.45,1.59,1.59,1.59);
 for(let i=0;i<3;i++){
 let q=group(p,x*1.45,y*1.45,z*1.45);if(i==1)q.rotation.y=pi/2;if(i==2)q.rotation.x=-pi/2;
 let sign=[z,x,y][i];box(q,pale,0,0,.81*sign,1.27,1.27,.075);box(q,dark,0,0,.86*sign,1,1,.05);
 box(q,bronze,0,0,.9*sign,.82,.82,.05);box(q,black,0,0,.94*sign,.6,.6,.05);box(q,ice,0,0,.98*sign,.32,.32,.05);
 }batch(p);
}
for(let side of [1,-1]){
 let q=group(injector,0,side*3.97,0);if(side<0)q.rotation.x=pi;
 box(q,pale,0,0,0,7.86,.12,7.86);
 for(let [r,w,h,y,m] of [[3.29,.55,.26,.14,steel],[2.92,.19,.21,.23,bronze],[2.4,.94,.19,.14,black],[2.66,.08,.14,.29,ice],[2.24,.27,.35,.34,pale],[2.01,.12,.24,.3,azure],[1.5,.9,.42,.24,dark],[1.69,.07,.12,.48,hot],[1.28,.56,.27,.41,azure],[.51,1.02,.18,.44,hot]])arc(q,m,r,y,w,h,0,tau,32);
 for(let j=0;j<24;j++){
  let s=group(q);s.rotation.y=j*tau/24;
  box(s,j%3?pale:white,0,.36,3.22,.69,.34,.67);
  box(s,j%3?steel:bronze,0,.55,3.25,.42,.08,.43);
  box(s,ice,0,.6,3.21,.12,.04,.35);
  box(s,steel,0,.5,1.89,.2,.22,.32);
 }batch(q)
}
// Inclined, broken counter-rotating tracks. Endpoints have individual copper contacts.
const rings=[];
for(let k=0;k<2;k++){
 let r=6.98+k*1.42,tilt=group(hub,0,k?-2.44:2.44,0);tilt.rotation.z=k?.22:-.2;tilt.rotation.x=k?.12:-.17;
 let track=group(tilt),runner=group(tilt);rings.push({r,track,runner,tilt});
 for(let i=0;i<4;i++){
  let a=i*pi/2,b=1.12,g=group(track);g.rotation.y=a;
  for(let [dr,y,w,h,m,start,end] of [[0,0,.58,.35,dark,0,b],[.285,.06,.09,.16,bronze,0,b],[-.25,.14,.085,.1,pale,0,b],[.09,.17,.21,.08,purple,0,b],[.07,.22,.083,.045,lav,.01,b-.02],[.37,-.045,.038,.075,indigo,0,b],[-.54,.31,.034,.033,k?indigo:ice,-.09,b+.24],[.57,.23,.025,.03,lav,.14,b-.07]])arc(g,m,r+dr,y,w,h,start,end,28);
  for(let j=0;j<=10;j++){
   let q=group(g);q.rotation.y=.018+(b-.036)*j/10;
   if(j==0||j==10){box(q,pale,0,0,r,.26,.46,.76);box(q,bronze,0,.22,r,.25,.09,.81);box(q,hot,0,.3,r,.17,.09,.57);box(q,ice,0,0,r+.4,.14,.24,.06)}
   else {box(q,steel,0,-.015,r,.047,.41,.72);box(q,j%2?lav:ice,0,.23,r-.11,.055,.04,.21)}
  }
  let l=group(runner);l.rotation.y=a;arc(l,ice,r-.54,.32,.065,.055,-.27,.27,8);box(l,hot,0,.32,r-.54,.17,.15,.17);
 }batch(track);batch(runner)
}
const routes=group(scene),paths=[];
for(let i=0;i<4;i++){
 let q=group(routes);q.rotation.y=i*pi/2;
 for(let side of [-1,1]){
 let y=side>0?31:7;
 let pts=[[0,y,13.7],[0,y,4],[0,side>0?24:9,6.35],[0,side>0?20:12,3.2]].map(a=>V(...a));
 let path=new T.CurvePath();
 for(let j=1;j<pts.length;j++){let a=pts[j-1],b=pts[j];path.add(new T.LineCurve3(a,b));rod(q,side>0?indigo:azure,a,b,.048);box(q,ice,...b.toArray(),.16,.16,.16)}
 for(let j=0;j<4;j++)paths.push([box(q,j%2?hot:lav,0,0,0,.135,.135,.135),path,j/4]);
 }
}
const relay=group(scene,0,27,0);
for(let sign of [-1,1]){
 for(let [r,m,w,y] of [[1.37,steel,.23,.57],[1.25,ice,.076,.71],[1.03,bronze,.17,.57],[.67,azure,.56,.56],[.21,hot,.42,.54]])arc(relay,m,r,y*sign,w,.16,0,tau,24);
}


// Two depth-tested plasma columns meet the existing relay at y=27.
const u={clock:{value:0},power:{value:1},head:{value:1},upper:{value:0}};
const beams=[0,1].map(i=>{
 let h=i?96:6.04,w=i?19:10;
 let m=shader({...u,upper:{value:i}},`
 uniform float clock,power,head,upper;
 void main(){
 float y=v.y*mix(6.04,96.,upper), x=(v.x-.5)*mix(10.,19.,upper);
 float r=mix(1.36-y*.117, .79+.039*y+1.22*smoothstep(4.,14.,y),upper);
 float pulse=.023*sin(y*2.-clock*9.)+.03*sin(clock*5.-y*.7);
 r*=.95+pulse;float d=abs(x)*2.35/min(3.85,r);
 float e=exp(-d*d*.47),f=pow(max(0.,1.-d*1.18),2.);
 float bands=.5+.5*sin(x*37./r+sin(x*20./r+clock*2.-y*.9)*2.+sin(y*1.75-clock*12.));
 float fil=pow(bands,5.)*(.66+.34*sin(x*4.-clock*13.+y*3.));
 vec3 c=vec3(.001,.027,.55)*e+vec3(.005,.205,1.59)*exp(-d*d*2.)+vec3(2.75,4.,4.6)*f;
 c+=vec3(.08,.62,1.)*(fil*.8+.13)*exp(-d*d*.89);
 c+=vec3(.12,.7,1.65)*exp(-abs(d-.71)*23.);
 c+=vec3(.09,.54,1.6)*exp(-y*.68-d*d*.18);
 float strands=abs(fract(x*2.4/(.8+r*.22)+sin(y*.43-clock*1.8)*.15)-.5);
 c+=vec3(.02,.39,1.3)*exp(-strands*42.)*exp(-d*d*.32)*(.6+.4*cos(y*2.3-19.*clock+x*7.));
 c+=vec3(.002,.039,.35)*exp(-d*d*.18)*upper;
 float amp=(1.-smoothstep(head-1.,head,y+upper*7.))*(1.-smoothstep(.62,1.,v.y)*upper);
 gl_FragColor=vec4(vec3(c.r*.9+c.b*.16,c.g*.7+c.b*.46,c.b*.64)*power*amp*(1.-smoothstep(.64,1.,abs(v.x-.5)*2.)),1.);}`,{blending:T.AdditiveBlending,transparent:true,depthWrite:false,side:T.DoubleSide});
 let o=mesh(scene,new T.PlaneGeometry(w,h),m,0,(i?27.5:20.46)+h/2,0);o.renderOrder=3;return o
});
const flares=[];
for(let [h,w,d,k] of [[20.62,14,8,1],[20.65,15,.57,1.8],[27.7,9,4,1],[32.9,15,11,.9],[33,19,.32,1.4]]){
 const m=shader({power:u.power,k:{value:k},height:{value:h-20},head:u.head},`uniform float power,k,height,head;
 void main(){float a=max(0.,1.-length(v-.5)*2.);gl_FragColor=vec4(vec3(.087,.4,1.)*pow(a,3.)*power*k*smoothstep(height,height+1.,head),1.);}`,{transparent:true,blending:T.AdditiveBlending,depthWrite:false});
 let o=mesh(scene,new T.PlaneGeometry(w,d),m,0,h,0);o.renderOrder=4;flares.push(o)
}
let sparks=[],N=760;
for(let i=0;i<N;i++)sparks.push([rnd(),rnd(),rnd(),rnd(),rnd()]);
let sparksMesh=new T.InstancedMesh(boxGeo,new T.MeshBasicMaterial({transparent:true,blending:T.AdditiveBlending,depthWrite:false}),N);
sparksMesh.frustumCulled=false;scene.add(sparksMesh);let dummy=new T.Object3D();
function particles(t,head,power){
 let count=0;
 for(let i=0;i<N;i++){
  let [a,b,c,d,e]=sparks[i],phase=(a+t*(.18+.35*b))%1,angle=tau*c+t*.51,x,y,z,size,h,k,col;
  {
    y=phase*37;if(y>head)continue;
    let r=(.8+d*d*2.9)*(y<7?1-y*.096:.32+.73*smooth(7,16,y)+y*.037);
    angle+=y*.36;x=sin(angle)*r;z=cos(angle)*r;y+=20.52;
    size=.018+.062*e;h=size*(1+14*b*b);k=power*(1-phase)*2.4;col=d>.62?0x62c7ff:0xd7ffff;
  }
  dummy.position.set(x,y,z);dummy.scale.set(size,h,size);dummy.rotation.set(0,angle,0);dummy.updateMatrix();
  sparksMesh.setMatrixAt(count,dummy.matrix);sparksMesh.setColorAt(count++,C(col,k*1.7))
 }
 sparksMesh.count=count;sparksMesh.instanceMatrix.needsUpdate=true;if(count)sparksMesh.instanceColor.needsUpdate=true
}
// Half-float linear rendering, two bloom scales, composited after depth testing.
const hdr=renderer.extensions.has('EXT_color_buffer_float')?T.HalfFloatType:T.UnsignedByteType;
const target=(depthBuffer=false)=>new T.WebGLRenderTarget(4,4,{type:hdr,depthBuffer});
const base=target(true),aa=target(),bb=target(),cc=target(),dd=target();
const post=new T.Scene(),flat=new T.OrthographicCamera(-1,1,1,-1,0,2),quad=mesh(post,new T.PlaneGeometry(2,2),null,0,0,-1);
const blur=shader({src:{value:null},dir:{value:new T.Vector2()},bright:{value:0}},`
 uniform sampler2D src;uniform vec2 dir;uniform float bright;
 void main(){vec3 c=vec3(0.);float w=0.;
 for(int i=-6;i<=6;i++){float t=float(i),q=exp(-t*t*.102);vec3 x=texture2D(src,v+dir*t).rgb;
 x*=mix(1.,smoothstep(.67,1.28,max(x.r,max(x.g,x.b))),bright);
 c+=x*q;w+=q;} gl_FragColor=vec4(c/w,1.);}`);
const finish=shader({src:{value:base.texture},glow:{value:bb.texture},haze:{value:dd.texture}},`
 uniform sampler2D src,glow,haze;
 void main(){vec3 c=texture2D(src,v).rgb+texture2D(glow,v).rgb*.28+texture2D(haze,v).rgb*.34;
 c=pow(1.-exp(-c*1.08),vec3(.48));c*=1.-.44*dot(v-.5,v-.5);
 c+=(fract(sin(dot(gl_FragCoord.xy,vec2(12.9898,78.233)))*43758.5453)-.5)/255.;
 gl_FragColor=vec4(c,1.);}`);
let aspect=1,W,H;
function size(w,h,aaLevel=2){
 W=w;H=h;aspect=w/h;renderer.setSize(w,h,false);base.samples=aaLevel;base.setSize(w,h);
 for(let o of [aa,bb])o.setSize(Math.ceil(w/2),Math.ceil(h/2));for(let o of [cc,dd])o.setSize(Math.ceil(w/6),Math.ceil(h/6))
}
function draw(){
 renderer.setRenderTarget(base);renderer.render(scene,camera);
 quad.material=blur;
 function pass(src,dst,x,y,bright=0){
  blur.uniforms.src.value=src.texture;blur.uniforms.dir.value.set(x,y);blur.uniforms.bright.value=bright;
  renderer.setRenderTarget(dst);renderer.render(post,flat)
 }
 let s=Math.max(.68,H/1050);
 pass(base,aa,1.45*s/W,0,1);pass(aa,bb,0,1.45*s/H);pass(bb,cc,7*s/W,0);pass(cc,dd,0,7*s/H);
 quad.material=finish;renderer.setRenderTarget(null);renderer.render(post,flat)
}
// Exterior streams follow the outer towers, beyond the farthest corner of a block.
const outerCount=2840,flow=new T.InstancedMesh(boxGeo,new T.MeshBasicMaterial({blending:T.AdditiveBlending,transparent:true,depthWrite:false}),outerCount);
scene.add(flow);flow.frustumCulled=false;
let mist=Array.from({length:outerCount},()=>[rnd(),rnd(),rnd(),rnd(),rnd()]);
let tint=new T.Color();
function streams(t,power){
 let count=0;
 for(let i=0;i<outerCount;i++){
  let [a,b,c,d,e]=mist[i],j=i%2,s=j?1:-1,r,phi,y,width,len,lum,color,pitch=0;
  if(i<2060){
   const tight=i<1060,spread=tight?.16:2.1;
   let drift=(.5-d)*spread;
   phi=(tight?Math.floor(i/2)/530:a)*tau+s*t*(tight?.335:.27+.15*e)+j*.88;
   r=15.35+j*.35+drift+.12*sin(phi*3+t*.55);
   let theta=phi+.16*sin(t*.32)+1.00-j*.48;
   y=12+s*(.53+.23*cos(phi*3+.3*t))+(c-.5)*spread;
   pitch=-s*.69*sin(phi*3+.3*t)/r;
   let phase=phi*5-s*t*3.04+j*.88;
   let wave=Math.pow(.5+.5*cos(phase),7);
   width=(tight?.049+.072*b*b:.035+.114*e*e)*(1+.5*wave);
   len=width*(tight?1.78+wave*2.15:1);
   lum=(tight?.51+.74*d:1.6*b*b+.09)+1.37*wave;
   if(tight&&sin(phase+.9)<-.37&&b<.73)continue;
   color=wave>.89?0xe7faff:(j?(e>.2?0xa6e2e8:0x9ad2db):(e>.2?0xc5ffff:0x9ad6dd));
  }else{
   let pos=(a+t*(.062+.052*b))%1;
   phi=c*tau+t*(.24+.27*d)+pos*2.2;
   y=.1+32.8*pos;r=15.3+2.1*e;
   width=len=.04+.096*b*b;lum=(.46+1.08*sin(d*22+t*2.5)**2)*sin(pi*pos);
   color=d>.5?0x9fdce6:0xbfe6ec
  }
  dummy.position.set(r*sin(phi),y,r*cos(phi));
  dummy.rotation.set(0,phi,Math.atan(pitch),'YXZ');dummy.scale.set(len,width,width);dummy.updateMatrix();
  flow.setMatrixAt(count,dummy.matrix);flow.setColorAt(count++,tint.set(color).multiplyScalar(lum*power*.74))
 }
 flow.count=count;flow.instanceMatrix.needsUpdate=true;if(count)flow.instanceColor.needsUpdate=true
}
function render(t,az=.57,el=.27,span=50,focus=21,cut=0,off=0,stage=t){
 let lock=smooth(.5,2.5,stage),rOn=smooth(2.35,4.65,stage)*(1-off),power=smooth(4.5,5.32,stage)*(1-off),head=104*Math.pow(smooth(4.6,8.2,stage),1.45);
 let show=stage>.5;
 hub.visible=show;hull.visible=injector.visible=stage>2.02;
 let seal=smooth(2.02,2.52,stage);hull.scale.setScalar(.78+.22*seal);injector.scale.setScalar(.78+.22*seal);
 for(let [p,x,y,z] of panels){let a=(1-lock)*1.82+2;p.position.set(x*a,y*a,z*a);p.scale.setScalar(smooth(.5,1.53,stage)*.98)}
 for(let [m,c] of glows)m.color.copy(c).multiplyScalar(.04+.96*smooth(2.35,4.3,stage)*(1-off));
 for(let [i,r] of rings.entries()){
  r.tilt.visible=rOn>.001;r.tilt.scale.setScalar(.966+.034*rOn);r.tilt.scale.y=rOn;
  r.track.rotation.y=(i?1:-1)*t*.42+i*.52+.74;
  r.runner.rotation.y=(i?1:-1)*t*1.12+i*.93;
 }
 arms.visible=terrain.visible=floor.visible=cut===0;central.visible=cut!==2;
 routes.visible=rOn>.16&&cut===0;for(let [o,path,a] of paths)o.position.copy(path.getPoint((a+t*.45)%1));
 coreLight.intensity=power*(66+9*sin(t*5));topLight.intensity=power*135*smooth(7,14,head);
 u.clock.value=t;u.power.value=power;u.head.value=head;
 relay.visible=head>5&&power>.01&&cut!==2;
 for(let [i,o] of beams.entries()){o.rotation.y=az;o.visible=power>.001&&(i===0||cut!==2);if(i===0){o.scale.y=cut===2?8:1;o.position.y=20.46+3.02*o.scale.y}}
 particles(t,head,power);
 flow.visible=cut===0&&rOn>.001;if(flow.visible)streams(t,rOn);
 camera.left=-span*aspect/2;camera.right=-camera.left;camera.top=span/2;camera.bottom=-span/2;camera.updateProjectionMatrix();
 camera.position.set(125*sin(az)*cos(el),focus+125*sin(el),125*cos(az)*cos(el));camera.lookAt(0,focus,0);camera.updateMatrixWorld();
 for(let o of flares){o.quaternion.copy(camera.quaternion);o.visible=power>.001&&(cut!==2||o.position.y<25)}
 draw()
}
