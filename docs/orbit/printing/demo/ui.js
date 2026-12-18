const $=s=>document.querySelector(s),space=$('#scene'),inputs=[...document.querySelectorAll('input')];
space.prepend(canvas);
const skin=url=>new T.MeshStandardMaterial({map:loader.load(url,tx=>{tx.colorSpace=T.SRGBColorSpace;tx.magFilter=T.NearestFilter})});
const shell=skin(icon),control=box(scene,[shell,shell,skin(cap),skin(sole),shell,shell],0,0,14,1.04,1.04,1.04);
const ghost=new T.InstancedMesh(boxGeo,new T.MeshBasicMaterial({transparent:true,opacity:.29,depthWrite:false,blending:T.AdditiveBlending}),plan.length);
const [rail,plate,lens,beaconCap,output]=tiles.map(skin),endcap=skin(sole);
const bricks=[[rail,rail,endcap,endcap,rail,rail],[plate,plate,plate,plate,lens,plate],[plate,plate,beaconCap,plate,output,plate]].map(materials=>new T.InstancedMesh(boxGeo,materials,plan.length));
const cursor=new T.LineSegments(new T.EdgesGeometry(boxGeo),new T.LineBasicMaterial({color:0xbaffff}));cursor.position.z=14;cursor.scale.setScalar(1.06);scene.add(cursor);
for(let o of [ghost,...bricks]){scene.add(o);o.frustumCulled=false}
let mode='ready',done=0,t=0,elapsed=0,since=0,rotating=false,focus=0,az=.49,el=.29,zoom=1,stamp=0,drag=null;
const missing=()=>{let r=[0,0,0];for(let i=done;i<plan.length;i++)r[plan[i][3]]++;return r};
const held=()=>inputs.map(i=>Math.max(0,Math.floor(+i.value||0)));
function refresh(){
 let need=missing(),stock=held(),ok=need.every((n,i)=>stock[i]>=n),run=mode==='run',end=mode==='end';
 for(let [i,input] of inputs.entries()){
  input.nextElementSibling.innerText='/ '+need[i];input.parentNode.classList.toggle('warn',stock[i]<need[i]);input.disabled=run||end;
 }
 $('#jump').textContent=end?'定位主控器':'预览成型主控器';
 $('#stationName').textContent=end?'穹轨主控器':'穹轨打印核心';
 $('#stationTip').textContent=end?'四臂生产 · 样本 · 取货':'施工 · 投影 · 维修';
 $('#face').src=end?commandTiles[0]:icon;
 $('#prodInfo').hidden=!end;
 $('#bag').hidden=end;
 $('#prog').innerText=done+' / 722';$('#fill').style.width=done/7.22+'%';
 $('#status').innerText=({ready:'投影已展开',off:'投影已收起',paused:'施工暂停',run:'正在打印',end:'整机成型'})[mode];
 $('#main').innerText=end?'模拟拆掉末件':run?'暂停打印':mode==='off'?'展开投影':done?'继续打印':'开始打印';
 $('#main').disabled=!ok&&!run&&!end&&mode!=='off';$('#hide').disabled=run||end||mode==='off';
 $('#short').disabled=$('#supply').disabled=run||end;
 $('#msg').textContent=end?'结构核验通过。方芯已锁定。上方星图用于生产，下方打印核心用于施工维修。':run?'正由底架向上打印，每秒放置 80 件。可暂停后续打。':mode==='off'?'右键核心展开投影，已打印部件保留。':!ok?'材料不足，尚未继续扣料。请补齐标记的材料。':done?'已保留施工进度，继续时只打印剩余部件。':'材料齐全。右键场景或点击下方按钮开始打印。';
 cursor.visible=true;ghost.visible=!end&&mode!=='off';for(let block of bricks){block.visible=!end;block.count=0}
 let second=0;
 if(!end)for(let [j,[x,y,z,k]] of plan.entries()){
  let active=j<done,o=active?bricks[k]:ghost,i=active?o.count++:second++,r=active?.966:.895;
  o.setMatrixAt(i,new T.Matrix4().makeRotationY(k===0?0:Math.atan2(x,z)+(k===1?pi:0)).scale(V(r,r,r)).setPosition(x,y,z));
  if(!active)o.setColorAt(i,C([0x76cdde,0xaffff4,0xeeffff][k]))
 }
 ghost.count=second;
 for(let o of [ghost,...bricks]){o.instanceMatrix.needsUpdate=true;if(o.instanceColor)o.instanceColor.needsUpdate=true}
}
function action(){
 if(mode==='end'){done=721;inputs[plan[721][3]].value++;mode='paused'}
 else if(mode==='run')mode='paused';
 else if(mode==='off')mode='ready';
 else if(!$('#main').disabled){mode='run';if(focus===2)view(0)}
 refresh()
}
$('#jump').onclick=()=>{
 if(mode!=='end'){for(let input of inputs)input.value=0;mode='end';done=722;since=t-10;refresh()}
 view(2)
};
$('#main').onclick=action;canvas.oncontextmenu=e=>{e.preventDefault();if(mode!=='end')action();else view(2)};
$('#hide').onclick=()=>{mode='off';refresh()};
$('#short').onclick=()=>{let n=missing(),k=n.findIndex(v=>v>0);inputs[k].value=n[k]-1;refresh()};
$('#supply').onclick=()=>{missing().forEach((n,i)=>inputs[i].value=Math.max(n,held()[i]));refresh()};
$('#reset').onclick=()=>{done=elapsed=0;mode='ready';missing().forEach((v,i)=>inputs[i].value=v);view(0);refresh()};
for(let input of inputs)input.oninput=refresh;
const views=[...document.querySelectorAll('nav button')].slice(0,3);
function view(i){focus=i;az=[mode==='end'?.39:.49,.24,.18][i];el=[mode==='end'?.165:.29,1.14,.19][i];zoom=1;views.forEach((v,j)=>v.classList.toggle('sel',i===j))}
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
 ghost.material.opacity=.28+.045*sin(t*2.5);cursor.rotation.y=0;
 let finished=mode==='end',age=finished?t-since:0;
 render(t,az,el,[53,54,5.9][focus]*Math.max(1,.78/aspect)*zoom,[mode==='end'?19.6:17.4,16,.55][focus],0,0,finished?age+.58:0);
 requestAnimationFrame(loop)
}
function configure(){
 let formed=mode==='end';for(let o of [central,arms,terrain,routes])o.visible=false;
 hub.visible=relay.visible=false;pixelStation.visible=formed;pixelOrbit(formed);
 floor.visible=true;
 ghost.material.opacity*=focus===2?.28:1;
 if(focus===2){camera.position.z+=14;if(formed)camera.position.y+=.65;camera.updateMatrixWorld()}
 tagCore()
}
ready.then(()=>{onresize=resize;resize();refresh();requestAnimationFrame(loop);window.loaded=true})
