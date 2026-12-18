const $=s=>document.querySelector(s),space=$('#scene'),inputs=[...document.querySelectorAll('input')];
space.prepend(canvas);
const control=box(scene,new T.MeshStandardMaterial({map:loader.load(icon,tx=>{tx.colorSpace=T.SRGBColorSpace;tx.magFilter=T.NearestFilter})}),0,0,14,1.04,1.04,1.04);
const ghost=new T.InstancedMesh(boxGeo,new T.MeshBasicMaterial({transparent:true,opacity:.29,depthWrite:false,blending:T.AdditiveBlending}),plan.length);
const bricks=new T.InstancedMesh(boxGeo,solid(0xffffff),plan.length);
const cursor=box(scene,new T.MeshBasicMaterial({color:0x9af8ff,wireframe:true}),0,0,14,1.18,1.18,1.18);
for(let o of [ghost,bricks]){scene.add(o);o.frustumCulled=false}
let mode='ready',done=0,t=0,elapsed=0,since=0,rotating=false,focus=0,az=.49,el=.29,zoom=1,stamp=0,drag=null;
const missing=()=>{let r=[0,0,0];for(let i=done;i<plan.length;i++)r[plan[i][3]]++;return r};
const held=()=>inputs.map(i=>Math.max(0,Math.floor(+i.value||0)));
function refresh(){
 let need=missing(),stock=held(),ok=need.every((n,i)=>stock[i]>=n),run=mode==='run',end=mode==='end';
 for(let [i,input] of inputs.entries()){
  input.nextElementSibling.innerText='/ '+need[i];input.parentNode.classList.toggle('warn',stock[i]<need[i]);input.disabled=run||end;
 }
 $('#prog').innerText=done+' / 722';$('#fill').style.width=done/7.22+'%';
 $('#status').innerText=({ready:'投影已展开',off:'投影已收起',paused:'施工暂停',run:'正在打印',end:'整机成型'})[mode];
 $('#main').innerText=end?'模拟拆掉末件':run?'暂停打印':mode==='off'?'展开投影':done?'继续打印':'开始打印';
 $('#main').disabled=!ok&&!run&&!end&&mode!=='off';$('#hide').disabled=run||end||mode==='off';
 $('#short').disabled=$('#supply').disabled=run||end;
 $('#msg').textContent=end?'结构核验通过。外壳自动切换，方芯合拢后升束。':run?'正由底架向上打印，每秒放置 80 件。可暂停后续打。':mode==='off'?'右键核心展开投影，已打印部件保留。':!ok?'材料不足，尚未继续扣料。请补齐标记的材料。':done?'已保留施工进度，继续时只打印剩余部件。':'材料齐全。右键场景或点击下方按钮开始打印。';
 cursor.visible=!end;ghost.visible=!end&&mode!=='off';bricks.visible=!end;
 let first=0,second=0;
 if(!end)for(let [j,[x,y,z,k]] of plan.entries()){
  let active=j<done,o=active?bricks:ghost,i=active?first++:second++,r=active?.966:.895;
  o.setMatrixAt(i,new T.Matrix4().makeScale(r,r,r).setPosition(x,y,z));
  o.setColorAt(i,C((active?[0xc3d4e7,0xb18fe8,0xea9f68]:[0x4ecaff,0xc5a3ff,0xffae46])[k]))
 }
 bricks.count=first;ghost.count=second;
 for(let o of [ghost,bricks]){o.instanceMatrix.needsUpdate=true;if(o.instanceColor)o.instanceColor.needsUpdate=true}
}
function action(){
 if(mode==='end'){done=721;inputs[plan[721][3]].value++;mode='paused'}
 else if(mode==='run')mode='paused';
 else if(mode==='off')mode='ready';
 else if(!$('#main').disabled){mode='run';if(focus===2)view(0)}
 refresh()
}
$('#main').onclick=action;canvas.oncontextmenu=e=>{e.preventDefault();if(mode!=='end')action()};
$('#hide').onclick=()=>{mode='off';refresh()};
$('#short').onclick=()=>{let n=missing(),k=n.findIndex(v=>v>0);inputs[k].value=n[k]-1;refresh()};
$('#supply').onclick=()=>{missing().forEach((n,i)=>inputs[i].value=Math.max(n,held()[i]));refresh()};
$('#reset').onclick=()=>{done=elapsed=0;mode='ready';missing().forEach((v,i)=>inputs[i].value=v);view(0);refresh()};
for(let input of inputs)input.oninput=refresh;
const views=[...document.querySelectorAll('nav button')].slice(0,3);
function view(i){focus=i;az=[mode==='end'?.69:.49,.24,.18][i];el=[mode==='end'?.22:.29,1.14,.26][i];zoom=1;views.forEach((v,j)=>v.classList.toggle('sel',i===j))}
views.forEach((v,i)=>v.onclick=()=>view(i));
$('#turn').onclick=()=>{$('#turn').classList.toggle('sel',rotating=!rotating)};
canvas.onpointerdown=e=>{if(e.button===0){drag=[e.clientX,e.clientY];canvas.setPointerCapture(e.pointerId)}};
canvas.onpointermove=e=>{if(!drag)return;az-=(e.clientX-drag[0])*.008;el=Math.max(-.2,Math.min(1.49,el+(e.clientY-drag[1])*.007));drag=[e.clientX,e.clientY]};
canvas.onlostpointercapture=()=>drag=null;
canvas.onwheel=e=>{e.preventDefault();zoom=Math.min(2,Math.max(.25,zoom*Math.exp(e.deltaY*.001)))};
function resize(){let s=Math.min(devicePixelRatio,1.65,1650/space.clientWidth);size(Math.round(space.clientWidth*s),Math.round(space.clientHeight*s))}
function loop(now){
 let dt=Math.min(.12,(now-stamp)/1000);stamp=now;t+=dt;
 if(rotating&&!drag)az+=dt*.15;
 if(mode==='run'){
  elapsed+=dt;let steps=Math.floor(elapsed*20);elapsed-=steps/20;
  for(let n=0;n<steps*4&&done<722;n++){
   const input=inputs[plan[done][3]];if(+input.value<1){mode='paused';break}
   input.value=Math.floor(+input.value)-1;done++
  }
  if(done===722){mode='end';since=t;view(0)}
  if(steps)refresh()
 }
 ghost.material.opacity=.28+.045*sin(t*2.5);cursor.rotation.y=sin(t*2)*.13;
 let finished=mode==='end',age=finished?t-since:0;
 render(t,az,el,[55,54,6.6][focus]*Math.max(1,.78/aspect)*zoom,[mode==='end'?19.6:17.4,16,.55][focus],0,0,finished?age+.58:0);
 requestAnimationFrame(loop)
}
function configure(){
 let formed=mode==='end';for(let o of [central,arms,terrain,routes])o.visible=false;
 for(let o of [bed,roof,...legs])o.visible=formed;
 lift.visible=formed&&t-since>1.8;floor.visible=true;
 ghost.material.opacity*=focus===2?.28:1;
 if(focus===2){camera.position.z+=14;camera.updateMatrixWorld()}
}
ready.then(()=>{onresize=resize;resize();refresh();requestAnimationFrame(loop);window.loaded=true})
