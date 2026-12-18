// Render the visible faces of the actual model JSON, including element UV windows.
const fs=require('fs'),p=require('path'),pw=require('playwright'),sharp=require('sharp'),cp=require('child_process');
const root=p.resolve(__dirname,'../../../src/main/resources/assets/void_aperture');
const rows=[
['reality_frame','实相框架'],['reality_port_input','实相端口'],['warehouse_controller_formed','折距货栈'],['relay_controller_formed','界流中继阵'],['route_observation_port','线路观察端'],['route_stop_interlock','停机联锁器'],
['hollow_exit','归航碑'],['hollow_relic','拾遗碑'],['black_hole_compass','黑洞指南针'],['fold_energy_pedestal','折向导能座'],['fold_energy_box','折向蓄能箱'],['fold_energy_tower','高密折向蓄能塔'],
['basic_projector_active','基础物质投影仪'],['projection_stone_edit','投影映像 · 编辑'],['critical_ring_controller_alert','临界试验环'],['singularity_core_calculating','拟似黑洞核心'],['focusing_lens','聚焦镜'],['terminal_projector','终极投影仪'],
['orbit_controller','穹轨折向阵'],['orbit_printer_core','穹轨打印核心'],['orbit_lens','折向透镜 · 内侧'],['orbit_beacon','分臂信标'],['orbit_silver_frame','打印构件 · 框架'],['terminal_image_0','终极映像 · 石头']];
let images={},models={};
function read(n){
 const o=JSON.parse(fs.readFileSync(root+'/models/block/'+n+'.json'));
 let parent=o.parent?.startsWith('void_aperture:')?read(o.parent.split('/').pop()):{};
 return {...parent,...o,textures:{...parent.textures,...o.textures}}
}
for(let [n] of rows){
 let o=read(n),t=o.textures;
 if(!o.elements){
 let faces={},flat=t.all||t.side;
 for(let side of ['up','north','east'])faces[side]={texture:t[side]||((side==='up'?t.top:side==='north'?t.front:null)||flat)};
 if(n==='orbit_lens')faces.north.texture=t.south;
 o.elements=[{from:[0,0,0],to:[16,16,16],faces}]
 }
 for(let e of o.elements)for(let f of Object.values(e.faces)){
 let s=f.texture;while(s.startsWith('#'))s=t[s.slice(1)];f.texture=s;
 if(!images[s]){
 let file=s.split(':')[1]+'.png';
 let data=s.startsWith('minecraft:')?cp.execFileSync('tar',['-xOf',process.argv[2],'assets/minecraft/textures/'+file]):fs.readFileSync(root+'/textures/'+file);
 images[s]='data:image/png;base64,'+data.toString('base64')
 }}
 models[n]=o.elements
}
(async()=>{
let b=await pw.chromium.launch({channel:'chrome',args:['--enable-unsafe-swiftshader']}),tab=await b.newPage();
await tab.addScriptTag({path:p.resolve(__dirname,'../printing/demo/three.min.js')});
let bytes=await tab.evaluate(async({rows,images,models})=>{
const T=THREE,renderer=new T.WebGLRenderer({antialias:true,alpha:true,preserveDrawingBuffer:true});renderer.setSize(650,650);
for(let key in images){let tex=await new T.TextureLoader().loadAsync(images[key]);tex.magFilter=tex.minFilter=T.NearestFilter;tex.colorSpace=T.SRGBColorSpace;images[key]=tex}
const sheet=document.createElement('canvas');sheet.width=2700;sheet.height=2230;const ctx=sheet.getContext('2d');
function label(s,x,y,size,color='#f4f1ff',align='left',weight=600){ctx.fillStyle=color;ctx.textAlign=align;ctx.font=weight+' '+size+'px Bahnschrift,"Microsoft YaHei"';ctx.fillText(s,x,y)}
function rect(x,y,w,h,c){ctx.fillStyle=c;ctx.fillRect(x,y,w,h)}
rect(0,0,2700,2230,'#10101c');label('VOID APERTURE      /      BLOCK ATLAS',80,84,32,'#bda7fb');
label('虚空孔隙   /   方块图鉴',75,198,83);label('32 × 32   PX       /       FORGE   1.20.1',2615,187,34,'#bbabcd','right');
rows.forEach(([n,name],i)=>{
 let scene=new T.Scene(),cam=new T.OrthographicCamera(-13,13,13,-13,1,150);
 cam.position.set(44,42,-54);cam.lookAt(8,8,8);
 for(let e of models[n]){
 let [x,y,z]=e.from,[X,Y,Z]=e.to;
 for(let [side,v,uv,shade] of [
 ['north',[[X,Y,z],[x,Y,z],[x,y,z],[X,y,z]],[16-X,16-Y,16-x,16-y],.86],
 ['east',[[X,Y,Z],[X,Y,z],[X,y,z],[X,y,Z]],[16-Z,16-Y,16-z,16-y],.59],
 ['up',[[x,Y,z],[X,Y,z],[X,Y,Z],[x,Y,Z]],[x,z,X,Z],1]]){
 let f=e.faces[side];if(!f)continue;
 let [a,b,c,d]=f.uv||uv;
 let g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(v.flat(),3));g.setIndex([0,1,2,0,2,3]);
 g.setAttribute('uv',new T.Float32BufferAttribute([a,16-b,c,16-b,c,16-d,a,16-d].map(u=>u/16),2));
 scene.add(new T.Mesh(g,new T.MeshBasicMaterial({side:T.DoubleSide,color:new T.Color(shade,shade,shade),map:images[f.texture],alphaTest:.1})))
 }}
 renderer.render(scene,cam);
 let left=67+430*(i%6),top=266+468*Math.floor(i/6),accent=['#63e5b2','#ffc679','#bba2fe','#73c9ff'][Math.floor(i/6)];
 rect(left,top,415,449,'#1d1d30');rect(left,top,415,4,accent);
 label(String(i+1).padStart(2,'0'),left+23,top+46,24,accent);
 ctx.drawImage(renderer.domElement,left+22,top+1,372,372);
 label(name,left+207,top+407,33,'#f3f1ff','center');
 scene.traverse(o=>{if(o.isMesh){o.geometry.dispose();o.material.dispose()}})
});
label('多状态方块选取一个代表状态展示    /    模型与贴图预览，非游戏截图',76,2190,28,'#aea7c3');
return sheet.toDataURL().split(',')[1]
},{rows,images,models});await b.close();
const file=Buffer.from(bytes,'base64');fs.writeFileSync(__dirname+'/atlas.png',file);await sharp(file).resize(1450).png().toFile('../../全模组方块图鉴.png')
})().catch(e=>{console.error(e);process.exit(1)})
