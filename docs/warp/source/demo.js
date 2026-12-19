const T=THREE,$=id=>document.getElementById(id),cv=document.querySelector('canvas'),scene=new T.Scene(),cam=new T.PerspectiveCamera(40,1,.05,500),renderer=new T.WebGLRenderer({canvas:cv,antialias:true,preserveDrawingBuffer:true});
renderer.setPixelRatio(Math.min(1.6,devicePixelRatio));renderer.outputColorSpace=T.SRGBColorSpace;
const V=(...p)=>new T.Vector3(...p),PI=Math.PI,TAU=2*PI,box=new T.BoxGeometry(),matrix=new T.Matrix4(),clamp=t=>Math.max(0,Math.min(1,t)),s=(a,b,t)=>{let q=clamp((t-a)/(b-a));return q*q*(3-2*q)},group=(p=scene)=>{let g=new T.Group();p.add(g);return g};
let seed=73621;const rand=()=>((seed=Math.imul(1664525,seed)+1013904223>>>0)/4294967296);
const loader=new T.TextureLoader(),pending=[];function tex(src){let fn;pending.push(new Promise(r=>fn=r));const t=loader.load(src,fn,undefined,()=>{throw Error('Texture failed')});t.magFilter=T.NearestFilter;t.minFilter=T.NearestMipmapLinearFilter;t.colorSpace=T.SRGBColorSpace;return t}
const basic=(col,extra={})=>new T.MeshBasicMaterial({color:col,...extra}),lit=(col,extra={})=>new T.MeshLambertMaterial({color:col,...extra}),light=(col,opacity=1)=>basic(col,{transparent:true,opacity,blending:T.AdditiveBlending,depthWrite:false,side:T.DoubleSide,fog:false});
function mesh(parent,geo,mat,x=0,y=0,z=0){const a=new T.Mesh(geo,mat);a.position.set(x,y,z);parent.add(a);return a}
function cube(parent,mat,x,y,z,w,h,d){let a=mesh(parent,box,mat,x,y,z);a.scale.set(w,h,d);return a}
function batch(parent,mat,items){let a=new T.InstancedMesh(box,mat,items.length);for(let i=0;i<items.length;i++){let [x,y,z,w=1,h=1,d=1,color]=items[i];a.setMatrixAt(i,matrix.makeScale(w,h,d).setPosition(x,y,z));if(color!=null)a.setColorAt(i,new T.Color(color))}a.frustumCulled=false;parent.add(a);return a}
const world=group(),museum=group(),fog=new T.FogExp2(0x526490,.0065);scene.fog=fog;
const sky=mesh(scene,new T.SphereGeometry(310,40,32),new T.ShaderMaterial({side:T.BackSide,depthWrite:false,vertexShader:'varying vec3 v;void main(){v=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',fragmentShader:'varying vec3 v;void main(){vec3 d=normalize(v);float y=d.y;vec3 c=mix(vec3(.53,.43,.55),vec3(.118,.215,.38),smoothstep(-.16,.11,y));c=mix(c,vec3(.022,.048,.115),smoothstep(.06,.47,y));float m=length(d-normalize(vec3(-.78,.19,-.57)));c+=vec3(.21,.32,.42)*exp(-m*7.);if(m<.042)c=vec3(.92,.95,.94);gl_FragColor=vec4(c,1.);}'}));
const stars=[];for(let i=0;i<2300;i++){let a=rand()*TAU,h=rand()*1.3;stars.push(262*Math.cos(a)*Math.cos(h),262*Math.sin(h),262*Math.sin(a)*Math.cos(h))}
const field=new T.Points(new T.BufferGeometry().setAttribute('position',new T.Float32BufferAttribute(stars,3)),new T.PointsMaterial({size:.38,fog:false,color:0xbbe4ff,transparent:true,opacity:.78}));scene.add(field);
scene.add(new T.HemisphereLight(0xc8e4ff,0x7886bc,1.55));const sun=new T.DirectionalLight(0xffe8da,2.05);sun.position.set(-23,50,20);scene.add(sun);
const rim=new T.DirectionalLight(0x6dbdff,1.4);rim.position.set(40,18,-25);scene.add(rim);
const land=[],trees=[],tiles=[],dashes=[];
for(let i=0;i<160;i++){
 const a=i/160*TAU,r=110+rand()*45,h=7+Math.floor(8*rand()+11*(Math.cos(a*8)+1));
 for(let b=0;b<5;b++)land.push([r*Math.sin(a),h-b*5-31,r*Math.cos(a),9+b*6,50,12+3*b,b===0&&h>28?0x7894aa:0x243452]);
}
for(let i=0;i<180;i++){
 const a=rand()*TAU,r=48+rand()*49,h=Math.floor(3+rand()*9),x=Math.round(r*Math.sin(a)),z=Math.round(r*Math.cos(a));
 trees.push([x,h*.42-2,z,1,h,1,0x191f32]);for(let j=0;j<4;j++)trees.push([x,h*.95-j*1.55-1,z,1+j*.98,2,1+j*.98,[0x295569,0x20475d,0x17384a,0x122e3d][j]])
}
batch(world,lit(0xffffff),[...land,...trees]);cube(world,lit(0x142537),0,-1.8,0,380,2,380);
for(let i=-14;i<=14;i++)for(let j=-14;j<=14;j++){
 if(Math.hypot(i,j)>14.1)continue;
 const edge=Math.max(Math.abs(i),Math.abs(j))===8;
 tiles.push([i*2,-.754,j*2,1.97,.5,1.97,edge?0x2d445c:rand()<.3?0x182b40:0x1a3047]);
 if(edge&&(i*j)%3===0)dashes.push([i*2,-.49,j*2,Math.abs(i)===8?.12:.75,.02,Math.abs(i)===8?.75:.12,0xe1a862])
}
batch(world,lit(0xffffff),tiles);batch(world,basic(0xffffff),dashes);
function ring(parent,r,y,width,mat,arc=TAU){let m=mesh(parent,new T.RingGeometry(r-width,r,128,1,0,arc),mat,0,y,0);m.rotation.x=-PI/2;return m}
let pad=group(world);for(let [r,w,c] of [[15.1,.1,0x25a7c1],[15.5,.03,0x51ecfa],[4,.15,0x3c99c4],[5,.05,0x58e6dd]])ring(pad,r,-.46,w,light(c,.7))
for(let i=0;i<64;i++){let a=i*TAU/64;let tick=cube(pad,light(i%8?0x3794a8:0xf4b873),14.6*Math.sin(a),-.44,14.6*Math.cos(a),.09,.02,i%8?.32:.8);tick.rotation.y=a}
const mats={};for(let [k,url]of Object.entries(D.atlas)){let t=tex(url);mats[k]=['blue','amber','gem','white'].includes(k)?basic(0xffffff,{map:t}):lit(0xffffff,{map:t})}
function buildDevice(i){
 let g=new T.Group(),cap=group(g);g.userData.cap=cap;
 for(let [x,y,z,u,v,w,k] of D.models[i]){
   const isHover=i===0&&y>=12&&x>=6&&u<=10&&z>=6&&w<=10||i===2&&y>=6;
   const geo=box.clone(),uv=geo.attributes.uv; if(!["blue","amber","gem","white"].includes(k))
   for(let face=0;face<6;face++)for(let n=0;n<4;n++){
     let a=face*4+n;uv.setXY(a,uv.getX(a)*Math.max(2,face<2?w-z:u-x)/16,1-(1-uv.getY(a))*Math.max(2,face===2||face===3?w-z:v-y)/16)
   }
   const o=mesh(isHover?cap:g,geo,mats[k],(x+u-16)/32,(y+v)/32,(z+w-16)/32);o.scale.set((u-x)/16,(v-y)/16,(w-z)/16)
 }
 return g
}
const devices=D.models.map((_,i)=>{let g=buildDevice(i);museum.add(g);return g});
const markers=[-15,15].map(z=>{let g=buildDevice(2);world.add(g);g.position.set(-4,-.49,z);return g}),station=buildDevice(0);world.add(station);station.position.set(-32,-.49,0);
const pedestal=mesh(museum,new T.CylinderGeometry(.95,1,.09,64),lit(0x1d334d),0,-.045,0);
ring(museum,.83,.003,.008,light(0x77c4ed));ring(museum,.87,.002,.002,light(0x77c4ed));
const hull=group(world),solid=[],warning=batch(hull,light(0xff361e,.87),D.vox),holo=batch(hull,light(0x1f9cc7,.16),D.vox),hot=batch(hull,basic(0xb9faff),D.vox);
for(let i=0;i<9;i++){
 let t=tex(D.skins[i]),mat=lit(0xffffff,{map:t});
 if([2,4,5,6,7].includes(i)){mat.emissiveMap=t;mat.emissive.setScalar(i===2?.68:i===6?.92:.38)}
 solid.push(batch(hull,mat,D.vox.filter(p=>p[3]===i+9)))
}
const shaft=group(world),sheet=tex(D.beam);sheet.generateMipmaps=false;sheet.minFilter=T.NearestFilter;sheet.repeat.set(1/9,1/8);
let curtain=mesh(shaft,new T.PlaneGeometry(40,48),light(0xffffff),0,16.5,0);curtain.material.map=sheet;curtain.renderOrder=4;
const sweep=group(shaft),outer=group(sweep);
for(let [r,w,c] of [[16.6,.17,0xbaffff],[16.35,.06,0x3ddaff],[15.7,.08,0x358ffe]])ring(sweep,r,0,w,light(c))
for(let i=0;i<4;i++){
 let q=ring(outer,17.3,.25,.28,light(0xffb561),.41);q.rotation.z=i*PI/2;
 let a=i*PI/2;cube(shaft,light(0x66dfff,.7),13*Math.sin(a),16,13*Math.cos(a),.095,33,.095);
}
const still=cube(world,light(0x62f8ff,.7),0,15.5,0,.095,32,.095);
const uvmap=document.createElement('canvas');uvmap.width=uvmap.height=128;
const ctx=uvmap.getContext('2d'),grad=ctx.createRadialGradient(64,64,0,64,64,64);grad.addColorStop(0,'#fff');grad.addColorStop(.24,'#ffffff78');grad.addColorStop(1,'#ffffff00');ctx.fillStyle=grad;ctx.fillRect(0,0,128,128);
let blob=new T.CanvasTexture(uvmap);
function halo(g,x,y,z,size,c){const sprite=new T.Sprite(new T.SpriteMaterial({map:blob,color:c,transparent:true,blending:T.AdditiveBlending,depthWrite:false}));sprite.position.set(x,y,z);sprite.scale.set(size,size,1);g.add(sprite);return sprite}
for(let i=0;i<4;i++)halo(sweep,13*Math.cos(i*PI/2),0,13*Math.sin(i*PI/2),7,0x42e8ff)
const glow=halo(shaft,0,0,0,20,0x15dbff);
halo(devices[0],0,.86,0,.65,0x12bddf).material.opacity=.46;halo(devices[2],0,.68,0,.88,0x797aff).material.opacity=.46;
let mode=-1,angle=.61,el=.27,radius=69,spin=false,d=32,mask=[true,true],bad=0,state=0,progress=0,movie=null;
const desc=[
 ['折跃站','部署与选址','四根导柱围绕聚焦台，悬浮光芯标记阵心。连接同维度的链接站后，可在能量场内展开投影并部署整机。','水平半径 32 格　·　最多接入 4 颗水晶'],
 ['链接站','材料与整机托管','琥珀色接口对应原料交付。确认前可以撤回原料，回收整机后保留原机编号，再次部署只支付折能。','配对距离 256 格　·　折能容量 4,800'],
 ['能量水晶','扩展施工范围','将悬浮晶体放在主站外圈，补齐越界的结构。整机交付后即可带走水晶，机器仍能正常工作。','水平半径 24 格　·　与主站相距 24 至 32 格']
];
$('bill').innerHTML='铜锭 400|铁锭 370|隙铁锭 36|相钨锭 16|折光原晶 26|黑曜石 90|玻璃 44|紫水晶碎片 22|紫水晶块 8|下界石英 8|金锭 7|红石粉 18|磨制深板岩 4|原版信标 4|磁石 1|红石比较器 1'.split('|').map(x=>'<div class="row between">'+x.split(' ')[0]+'<span class="num">'+x.split(' ')[1]+'</span></div>').join('');
function update(){
 let locked=!!movie,built=state===2;
 d=+$('dist').value;mask=[$('north').checked,$('south').checked];station.position.x=-d;
 markers.forEach((g,i)=>{g.visible=mask[i];g.position.x=28-d});
 bad=0;for(const p of D.vox){let [x,y,z]=p;
 p[4]=!((x+d)**2+z*z<=1024||mask.some((v,i)=>v&&(x+d-28)**2+(z+15-30*i)**2<=576));if(p[4])bad++}
 $('distance').textContent='阵心距站 '+d+' 格';
 $('info').textContent=built?'已交付 · 拆除水晶不影响运行':bad?'越界 '+bad+' 格 · '+(d>32?'向主站移近':'补水晶或移近'):'✓　全部 2,023 格均在场内';
 $('info').classList.toggle('ok',built||!bad);$('dist').disabled=built||locked;
 $('north').disabled=$('south').disabled=locked;
 $('stock').textContent=['待提交','原料已锁定','整机在场','整机已封存'][state];
 $('cost').textContent=['4,800','4,800','0','800'][state];
 $('deploy').textContent=movie?.job?'折跃执行中…':['提交整套原料','确认折跃','回收整阵','重新部署'][state];
 $('deploy').disabled=locked||!!(bad&&(state===1||state===3));
 $('cancel').hidden=state!==1||locked;
 $('hint').textContent=['模拟备料充足。单独播放演出可预览落地与回收。','锁定期间仍可调整落点。红色构件必须全部移入场内。','天光已静默。生产主控器位于塔脚横梁，首次投产仍需授权。','整机保存在链接站。另选落点即可再次部署。'][state];
 $('play').disabled=$('scrub').disabled=!!movie?.job;
 $('play').textContent=movie?.demo?'停止预览':'播放演出';
 $('parts').disabled=!!movie?.job;
 last=-1;
}
let last=-1;
function compose(p){
 const t=p*2.2,h=33-35*s(.33,1.62,t),complete=t>=1.63,preview=t<.01;
 let counts=Array(9).fill(0),ghost=0,ember=0,red=0;
 for(let [x,y,z,id,b]of D.vox){
   let m,j;
   if(b&&preview){m=warning;j=red++}
   else if(y<h){m=holo;j=ghost++}
   else if(y<h+1.85&&!complete){m=hot;j=ember++}
   else{m=solid[id-9];j=counts[id-9]++}
   const w=m===holo?.89:1;m.setMatrixAt(j,matrix.makeScale(w,w,w).setPosition(x,y,z))
 }
 ;[...solid,holo,hot,warning].forEach((a,i)=>{a.count=[...counts,ghost,ember,red][i];a.instanceMatrix.needsUpdate=true});
 holo.material.opacity=.105-.035*s(0,.5,t);pad.visible=!complete;shaft.visible=t>0&&t<2.2;still.visible=complete;
 const frame=Math.round(t*30);sheet.offset.set((frame%9)/9,1-(1+Math.floor(frame/9))/8);
 sweep.visible=t>.29&&t<1.6;sweep.position.y=Math.max(-.35,h);outer.rotation.y=t*2;
 glow.material.opacity=.6*(1-s(1.48,1.92,t));
 for(let node of shaft.children)if(node.geometry===box)node.material.opacity=.85*s(.2,.44,t)*(1-s(1.5,1.8,t));
 $('scrub').value=Math.round(t*1000);$('clock').textContent=t.toFixed(2)+' s';
 $('phase').textContent=(movie?.job?'':movie?.demo||Math.abs(p-(state===2?1:0))>.001?'演出预览　/　':'')+(p===0?'蓝图投影':p>=1?'光柱静默':movie?.reverse?'逆向回收':t<.32?'光束锁定':t<1.62?'四塔同步成型':'光柱收束');
}

function home(){angle=mode<0?.61:.65;el=mode<0?.27:.4;radius=mode<0?69:2.68}
function select(i){
 mode=i;movie=null;progress=state===2?1:0;home();update();
 const catalogue=i>=0;world.visible=!catalogue;museum.visible=catalogue;
 $('site').hidden=catalogue;$('device').hidden=!catalogue;
 for(const id of ['play','scrub','clock'])$(id).hidden=catalogue;
 $('parts').setAttribute('aria-pressed',catalogue);$('bay').setAttribute('aria-pressed',!catalogue);
 devices.forEach((a,j)=>{a.visible=i===j;$('devices').children[j].setAttribute('aria-pressed',i===j)});
 if(catalogue){
  $('index').textContent='DEVICE　/　0'+(i+1);['name','part','desc','tech'].forEach((k,j)=>$(k).textContent=desc[i][j]);
  $('phase').textContent='设备图鉴　/　'+D.models[i].length+' 个模型部件'
 }
 scene.background=catalogue?new T.Color(0x101e30):null;sky.visible=field.visible=!catalogue
}
$('bay').onclick=()=>{if(!movie?.job)select(-1)};$('parts').onclick=()=>select(0);
for(let i=0;i<3;i++)$('devices').children[i].onclick=()=>select(i)
function stop(){progress=state===2?1:0;movie=null;update()}
for(let id of ['dist','north','south'])$(id).oninput=stop;
$('deploy').onclick=()=>{
 if(state===0){state=1;stop();return}
 if(state!==2&&bad)return;
 movie={job:true,reverse:state===2,start:performance.now()};update()
}
$('cancel').onclick=()=>{state=0;stop()};
$('play').onclick=()=>{if(movie?.demo){stop();return}movie={demo:true,start:performance.now()};update()};
$('scrub').oninput=()=>{movie=null;progress=+$('scrub').value/2200;update()};
$('home').onclick=home;
$('spin').onclick=()=>{spin=!spin;$('spin').setAttribute('aria-pressed',spin);$('spin').textContent=spin?'停止环视':'环视'}
let drag=false;cv.onpointerdown=e=>{drag=true;cv.setPointerCapture(e.pointerId)};
cv.onlostpointercapture=()=>drag=false;
cv.onpointermove=e=>{if(drag){angle-=e.movementX*.008;el=Math.max(-.02,Math.min(1.38,el+e.movementY*.006))}};
cv.onwheel=e=>{e.preventDefault();radius=Math.min(mode<0?130:5,Math.max(mode<0?7:1.1,radius*Math.exp(e.deltaY*.001)))};
function resize(){let w=cv.clientWidth,h=cv.clientHeight;renderer.setSize(w,h,false);cam.aspect=w/h;cam.updateProjectionMatrix()}
new ResizeObserver(resize).observe(cv);resize();
let prev=0;
function draw(time){
 if(mode<0&&last!==progress){compose(progress);last=progress}
 const r=radius*Math.max(1,(mode<0?.88:1)/cam.aspect),y=mode<0?15.1:.48;
 cam.position.set(r*Math.cos(el)*Math.sin(angle),y+r*Math.sin(el),r*Math.cos(el)*Math.cos(angle));cam.lookAt(0,y,0);
 sky.position.copy(cam.position);field.position.copy(cam.position);
 curtain.rotation.y=angle;
 for(let g of [...devices,...markers,station]){g.userData.cap.position.y=Math.sin(time*2.4)*.035;g.userData.cap.rotation.y=time*.36}
 pad.rotation.y=time*.05;renderer.render(scene,cam)
}
function tick(now){
 if(window.manual)return;
 if(spin)angle+=.23*Math.min(.08,(now-prev)*.001);prev=now;
 if(movie){
  let t=(now-movie.start)*.001;
  if(movie.demo){
   movie.reverse=t>=3.35;progress=t<3.35?clamp(t/2.2):1-clamp((t-3.35)/2.2);if(t>=5.65)stop()
  }else{
   progress=movie.reverse?1-clamp(t/2.2):clamp(t/2.2);
   if(t>=2.2){state=movie.reverse?3:2;stop()}
  }
 }
 draw(now*.001);requestAnimationFrame(tick)
}
select(-1);
window.take=(i,p,a,e,t)=>{window.manual=true;if(i!==mode)select(i);progress=p;angle=a;el=e;draw(t);return cv.toDataURL('image/png').split(',')[1]};
Promise.all(pending).then(()=>{window.ready=true;requestAnimationFrame(tick)});
