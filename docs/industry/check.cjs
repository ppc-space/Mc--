// 工业线设计检查，只读取 Markdown 和仓库中的真实图纸。
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const read = file => fs.readFileSync(path.resolve(__dirname,file),'utf8');
const doc=read('README.md');
const recipes=new Map();
const raw=new Set('隙铁锭 相钨锭 折光原晶 活塞 平滑石头 燧石 红石粉 钻石 玻璃 高炉 黑曜石 工作台 铜锭 铁锭 金锭 下界石英 紫水晶碎片 同化碎片 磨制深板岩 煤炭块 漏斗 木桶 稳定碎片 末影之眼 红石比较器 拉杆 指南针 干净便携式洞 哭泣的黑曜石 坍缩回执 终极空间物质 紫水晶块 信标 磁石'.split(' '));
const free=new Set(['工作台','专用九宫格','坍缩装配','凭据装配']);
for(const line of doc.split(/\r?\n/)){
  if(!/^\| [^|]+ \| \d+ \|/.test(line))continue;
  const fields=line.split('|').slice(1,-1).map(x=>x.trim());
  assert.equal(fields.length,5,line);
  const [name,qty,station,materials,cost]=fields;
  assert(!recipes.has(name)&&!raw.has(name),name);
  const items=materials.split('、').map(s=>{
    const match=s.match(/^(.+)×([1-9]\d*)$/);
    assert(match,name+' '+s);
    return [match[1],Number(match[2])];
  });
  assert.equal(items.length,new Set(items.map(i=>i[0])).size,name);
  assert(items.every(([,q])=>q<=64)&&+qty>0&&+qty<=64,name);
  const [ticks,power]=cost.split(' / ').map(Number);
  assert(Number.isInteger(ticks)&&Number.isInteger(power)&&power<=800,name);
  if(station==='工作台'||station==='专用九宫格'){
    const slots=items.reduce((a,[,q])=>a+q,0);
    assert(slots<=9,name);
    if(station==='专用九宫格')assert.equal(slots,9);
  }
  if(!free.has(station))assert(items.length<=6&&ticks>0,name);
  recipes.set(name,{items,qty:+qty,station,ticks,power});
}
assert.equal(recipes.size,46);
const names=[...recipes.keys()];
const stations=names.slice(0,8);
const shaped=doc.split(/\r?\n/).filter(line=>line.startsWith('| ')&&line.includes(' · '));
assert.equal(shaped.length,6);
for (const line of shaped) {
  const [name,...rows]=line.split('|').slice(1,-1).map(x=>x.trim());
  assert(stations.includes(name)&&recipes.get(name).station==='工作台',name);
  assert.equal(rows.length,3);
  const grid=rows.map(row=>row.split(' · '));
  assert(grid.every(row=>row.length===3));
  assert.deepEqual(grid.flat().filter(i=>i!=='空').sort(),
      recipes.get(name).items.flatMap(([id,q])=>Array(q).fill(id)).sort(),name);
}
const modParts=new Set(names.slice(8,22));
const minerals=new Set(['隙铁锭','隙铁板','相钨锭','相钨合金板','折光原晶','折光晶片']);
const devices=stations.concat(names.slice(26));
for(const name of devices){
  const inputs=recipes.get(name).items.map(([id])=>id);
  assert(inputs.some(id=>minerals.has(id)),name+' 缺少专属矿物或其加工件');
  assert(inputs.some(id=>!minerals.has(id)&&(modParts.has(id)||devices.includes(id))),name+' 缺少下位件');
}
// 计算可达性时纳入工位、初始电源、探索前置。专属凭据只表示可取得，不是自动合成。
function reachable(deny=[]){
  const found=new Set([...raw,...free].filter(n=>!deny.includes(n)&&n!=='坍缩回执'&&n!=='终极空间物质'));
  let previous;
  do{
    previous=found.size;
    if(found.has('基础物质投影仪'))found.add('坍缩回执');
    if(['拟似黑洞核心','聚焦镜','实相框架','实相端口'].every(k=>found.has(k)))found.add('终极空间物质');
    for(const [name,r] of recipes){
      if(deny.includes(name)||!found.has(r.station)||r.power&&!found.has('折向导能座'))continue;
      if(r.items.every(([n])=>found.has(n)))found.add(name);
    }
  }while(previous!==found.size);
  return found;
}
const all=reachable();
assert.deepEqual(names.filter(n=>!all.has(n)),[]);
const early=reachable(['相钨锭','同化碎片','稳定碎片','干净便携式洞','下界石英','末影之眼']);
for(const n of ['折向导能座','手动压床','精密绕线机','双辊粉碎机','晶片切割机'])assert(early.has(n),n);
const lean=reachable(['双辊粉碎机','连续调质机','折能发电机']);
for(const n of ['拟似黑洞核心','终极投影仪','穹轨打印核心'])assert(lean.has(n),n);
assert(!reachable(['干净便携式洞']).has('拟似黑洞核心'));
assert(!reachable(['相钨锭']).has('终极投影仪'));
// 全部通用工位默认已经放好。跨目标复用余料，只向上取整实际需要生产的批次。
function bill(targets){
  const base={},surplus={},runs={}; let power=0, ticks=0;
  function produce(name,q){
    if(!recipes.has(name)){assert(raw.has(name),name);base[name]=(base[name]||0)+q;return;}
    const r=recipes.get(name),need=q-(surplus[name]||0);
    const batches=Math.max(0,Math.ceil(need/r.qty));
    surplus[name]=batches*r.qty-need;
    if(!batches)return;
    runs[name]=(runs[name]||0)+batches;
    ticks+=batches*r.ticks;power+=batches*r.power;
    for(const [id,n] of r.items)produce(id,n*batches);
  }
  for(const [k,n] of Object.entries(targets))produce(k,n);
  return {base,surplus,runs,power,ticks};
}
const starter=bill({'手动压床':1,'折向导能座':1});
assert.equal(starter.base.隙铁锭,7);
assert.equal(starter.power,0);
const cells=read('../orbit/printing/demo/plan.csv').trim().split(/\r?\n/).map(r=>Number(r.split(',')[3]));
const quantities=[0,1,2].map(id=>cells.filter(c=>c===id).length);
assert.deepEqual(quantities,[686,32,4]);
const singularity=read('../../src/main/java/dev/voidaperture/SingularityShape.java').split('LAYERS=')[1].split(';')[0];
assert.deepEqual(['F','L','C','I','O','+'].map(c=>singularity.split(c).length-1),[41,4,1,1,1,5]);
const orbit=bill({'实相框架':quantities[0],'折向透镜':quantities[1],'分臂信标':quantities[2],'穹轨打印核心':1});
assert.equal(orbit.runs.实相框架,90);
assert.equal(orbit.surplus.实相框架,2);
assert.equal(orbit.base.信标,4);
assert(!orbit.base.终极空间物质);
const steel=orbit.base.隙铁锭,tungsten=orbit.base.相钨锭;
const grind=Math.ceil(steel/2)+Math.ceil(tungsten/2);
assert.deepEqual([steel,orbit.base.折光原晶,tungsten,orbit.power,orbit.ticks,grind],[36,26,16,4128,7360,26]);
assert.equal(orbit.runs.折光晶片,26);
assert.equal(orbit.surplus.折光晶片,2);
assert.equal(orbit.runs.光学组件,11);
console.log(recipes.size+' 条主配方可达，'+devices.length+' 项设备及部件通过专属矿物、下位件检查');
console.log('起步',starter.base);
console.log('穹轨',orbit);
console.log('粉碎机追加折能',12*grind,'加工时间（秒）',40*grind/20);
console.log('八台新机各一台的材料成本（不含工位依赖）',bill(Object.fromEntries(stations.map(s=>[s,1]))).base);
