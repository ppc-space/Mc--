// Positions and skins come directly from the production Java blueprint.
const pixelStation=group(scene),pin=document.createElement('div');
pin.style.cssText='position:absolute;z-index:3;pointer-events:none;transform:translate(-50%,-100%);font-size:17px;background:#142734ec;color:#bcffff;border:1px solid #6fcaca;padding:6px 10px;white-space:nowrap';
const printPin=pin.cloneNode();
printPin.style.fontSize='13px';printPin.style.color='#c0cfdf';printPin.style.borderColor='#687e98';
printPin.innerText='打印核心 · 施工维修';
pin.innerText='穹轨主控器 · 右键生产';
function tagCore(){
 for(let marker of [pin,printPin]){
  if(!marker.parentNode)space.appendChild(marker);
  const main=marker===pin;
  const v=new T.Vector3(0,main?2.77:.85,14.64).project(camera);
  marker.style.display=focus===2&&(!main||mode==='end')?'block':'none';
  marker.style.left=(v.x+1)*50+'%';marker.style.top=(1-v.y)*50+'%';
 }
}
let builtPixels=false;
function pixelOrbit(show){
 if(!show)return;
 if(!builtPixels){
  const panels=skins.map((url,i)=>{
   let mat=skin(url);
   if([2,4,5,6].includes(i)){mat.emissiveMap=mat.map;mat.emissive.setScalar(i===6?3.6:i===5?1.4:.26)}
   return mat
  });
  const [face,top]=commandTiles.map(skin);
  for(const mat of [face,top]){mat.emissiveMap=mat.map;mat.emissive.setScalar(.85)}
  const slot=vox.findIndex(([x,y,z])=>x===0&&y===2&&z===14);
  if(slot<0||slot>=plan.length)throw Error("Missing crossbeam console");
  box(pixelStation,[face,face,top,panels[3],face,face],...vox[slot].slice(0,3),1,1,1);
  for(let id=1;id<=15;id++){
   let matches=vox.filter((c,i)=>i!==slot&&c[3]===id);
   let mat=id<9?bricks[id<=4?1:2].material:panels[id-9];
   let m=new T.InstancedMesh(boxGeo,mat,matches.length);
   matches.forEach(([x,y,z],j)=>m.setMatrixAt(j,new T.Matrix4().makeRotationY(id<9?Math.atan2(x,z)+(id<=4?pi:0):0).setPosition(x,y,z)));
   pixelStation.add(m)
  }
  for(let k=0;k<2;k++){
   let line=new T.Mesh(new T.TorusGeometry(8.2+k*2.3,.029,5,144),new T.MeshBasicMaterial({color:k?0x78dae0:0xd9ffff,transparent:true,opacity:.78,depthWrite:false,blending:T.AdditiveBlending}));
   line.rotation.x=pi/2-(k?-.98:1.22);line.position.y=16;pixelStation.add(line);
  }
  builtPixels=true;
 }
 for(let j=0;j<288;j++){
  let band=Math.floor(j/144),a=j*pi/72+(band?-t:t)*.35,r=8.2+band*2.3,tilt=band?-.98:1.22;
  orbs.setMatrixAt(j,new T.Matrix4().makeScale(...Array(3).fill(j%12?.104:.26)).setPosition(r*cos(a),16+r*sin(a)*sin(tilt),r*sin(a)*cos(tilt)));
  orbs.setColorAt(j,C(band?0x6fced4:0xbeffff,1.45))
 }
 orbs.instanceMatrix.needsUpdate=true;orbs.instanceColor.needsUpdate=true
}
const orbs=new T.InstancedMesh(boxGeo,new T.MeshBasicMaterial(),288);
orbs.frustumCulled=false;pixelStation.add(orbs);
