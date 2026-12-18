// 方案二设计推演。独立于 Forge，只覆盖文档中的算例和蓝图检查。
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const read = file => fs.readFileSync(path.resolve(__dirname, file), 'utf8').trim();
const cells = read('printing/demo/plan.csv').split(/\r?\n/).map(line => line.split(',').map(Number));
assert.equal(cells.length,722);
assert.equal(new Set(cells.map(c=>c.slice(0,3).join())).size,722);
assert.deepEqual([0,1,2].map(id=>cells.filter(c=>c[3]===id).length),[686,32,4]);
const ports=[[14,-14],[-14,-14],[0,-28],[0,0]];
for(let turn=0;turn<4;turn++){
    const rotate=(x,z)=>[[x,z],[-z,x],[-x,-z],[z,-x]][turn];
    const footprint=new Set(cells.map(([x,y,z])=>[...rotate(x,z-14),y].join()));
    assert.equal(footprint.size,722);
    const frames=new Set(cells.filter(c=>c[3]===0 && c[1]===2).map(([x,y,z])=>rotate(x,z-14).join()));
    const [cx,cz]=rotate(0,-14);
    for(const [x,z] of ports){
        const [a,b]=rotate(x,z);
        assert(frames.has([a,b].join()));
        assert(!footprint.has([a+Math.sign(a-cx),b+Math.sign(b-cz),2].join()));
    }
}
console.log('四种施工方向的 16 处端口和外接格检查通过');
const frame = JSON.parse(read('../../src/main/resources/data/void_aperture/recipes/reality_frame.json'));
assert.equal(frame.result.count,8);
const materials = ['iron_ingot','copper_ingot','obsidian'].map(id =>
    frame.ingredients.filter(i=>i.item==='minecraft:'+id).length);
assert.deepEqual(materials,[4,4,1]);

// 两条独立生产线，彼此可让轨。每个任务在启动时确定批量，结算后重新判断。
function pair(orders, lend) {
    const left=orders.map(o=>o.goal);
    const active=[];
    let t=0, energy=0;
    while(left.some(n=>n>0)){
        if(++t>100000) throw Error('推演超时');
        for(let i=0;i<2;i++){
            if(!left[i] || active.some(job=>job.lines.includes(i))) continue;
            const extra=lend && left[1-i]===0 && left[i]>=3;
            const {ticks,price}=orders[i];
            active.push({i,lines:extra?[0,1]:[i],amount:extra?3:1,
                         cost:extra?price*12/5:price,wait:extra?ticks*2:ticks});
        }
        for(let j=active.length-1;j>=0;j--){
            const job=active[j];
            if(--job.wait===0){
                energy+=job.cost;
                left[job.i]-=job.amount;
                active.splice(j,1);
            }
        }
    }
    assert.deepEqual(left,[0,0]);
    return [t,energy];
}
function order(qty,heavy=false){return {goal:qty,ticks:heavy?20:10,price:heavy?60:30};}
function run(name,orders,lend,seconds,cost){
    const [ta,ea]=pair(orders.slice(0,2),lend),[tb,eb]=pair(orders.slice(2,4),lend);
    const result=[Math.max(ta,tb)/20,ea+eb];
    assert.deepEqual(result,[seconds,cost],name);
    console.log(name, result[0]+' s', result[1]+' 折能');
}
const [iron,copper,obsidian]=materials.map((n,i)=>order(n*16,i===2));
const red=order(16);
run('框架备料 · 不让轨',[iron,obsidian,copper,red],false,32,5280);
run('框架备料 · 两大单对置',[iron,copper,obsidian,red],true,32,5208);
run('框架备料 · 长短搭配',[iron,obsidian,copper,red],true,27,4812);
run('双样本并发',[order(48),order(48),order(0),order(0)],true,24,2880);
run('单样本借轨',[order(96),order(0),order(0),order(0)],true,32,2304);
run('单样本独立',[order(96),order(0),order(0),order(0)],false,48,2880);
run('首单教学',[order(6),order(0),order(0),order(0)],true,2,144);
run('第二单教学',[order(12),order(6),order(0),order(0)],true,5,504);
for(let n=1;n<=576;n++){
    const [t,e]=pair([order(n),order(0)],true);
    assert.equal(t,20*Math.floor(n/3)+10*(n%3));
    assert.equal(e,72*Math.floor(n/3)+30*(n%3));
}
// 两塔均为普通锭，从第一批 24 铁到货到整单完成。
function compare(iron,copper){
  return [0,24,iron].map(first=>{
    let left=iron,other=copper,t=0,cost=0,ironAt=0,copperAt=0;
    while(left || other){
      const rush=iron-left<first;
      const parallel=!rush && left>0 && other>0;
      const canBatch=rush?first-(iron-left):Math.max(left,other);
      const n=parallel || canBatch<3 ? 1 : 3;
      t+=n===1?0.5:1;
      cost+=parallel?60:n===3?72:30;
      if(parallel || !left) other-=n;
      if(left) left-=n;
      if(!ironAt && iron-left>=24) ironAt=t;
      if(!copperAt && !other) copperAt=t;
    }
    return [ironAt,copperAt,t,cost];
  });
}
const variants=compare(96,24);
assert.deepEqual(variants,[[12,12,36,3168],[8,20,36,3168],[8,40,40,2880]]);
assert.deepEqual(variants.map(([i,c])=>i<=8 && c<=20),[false,true,false]);
assert.deepEqual(variants.map(v=>v[3]<=3000),[false,false,true]);
console.log('三种交期与预算',variants);
// 从设计稿本身读取三项配方，检测数值与表格、调质配方是否一致。
const spec=read('gameplay.md');
function rare(name) {
    const fields=spec.split(/\r?\n/).find(line=>line.startsWith('| '+name+' |')).split('|');
    const ticks=Number(fields[4].replaceAll(',','').match(/\d+/)[0]);
    const fee=Number(fields[5]),chips=Number(fields[6]);
    const hourly=Math.floor(72000/ticks)*(fields[3].trim()==='一环'?2:1);
    return {ticks,fee,chips,hourly};
}
const recipes=['钻石','绿宝石','下界合金碎片'].map(rare);
assert.deepEqual(recipes.map(Object.values),[[1200,600,1,120],[900,450,1,160],[3600,720,2,20]]);
const scrap=recipes[2];
const conditioning=read('../../src/main/java/dev/voidaperture/projection/ConditioningRecipe.java');
const r=Object.fromEntries([...conditioning.matchAll(/([A-Z_]+) = (\d+)/g)].map(m=>[m[1],Number(m[2])]));
const cycles=Math.ceil(4*scrap.chips/r.RESULT);
assert.deepEqual([cycles*r.COPPER,cycles*r.STONE,cycles*r.TICKS/20,
    4*scrap.fee+cycles*r.TICKS*r.ENERGY_PER_TICK],[8,4,40,3680]);
assert.equal(Math.floor(6400/scrap.fee),8);
assert.equal(Math.floor(6/scrap.chips),3);
console.log('整阵每小时上限',recipes.map(v=>v.hourly));
// 四塔合轨时，金锭线跌到低位。仅计算有效推进刻，无额外装卸或等待时间。
const goldBatch=order(1,true);
let gold=16,clock=0,progress=0,energy=0,refill=false,work=0;
while(progress<scrap.ticks){
    if(clock===200) gold-=12;
    if(gold<=4)refill=true;
    if(refill){
        if(++work===goldBatch.ticks){work=0;gold++;energy+=goldBatch.price;}
        if(gold===16)refill=false;
    }else progress++;
    clock++;
    assert(clock<scrap.ticks+1000);
}
energy+=scrap.fee;
assert.deepEqual([clock,gold,energy],[3840,16,1440]);
console.log('保底插单',clock/20+' s',energy+' 折能');
// 最强抽取需求下，每批合轨只开放一次额度，补满不会再次开闸。
let stock=16, sent=0, ticks=0;
for(let batch=0;batch<3;batch++){
    let quota=12, done=0, refillTicks=0;
    while(done<scrap.ticks){
        const out=Math.min(quota,stock-4);
        stock-=out;
        quota-=out;
        sent+=out;
        if(stock<16){
            if(++refillTicks===goldBatch.ticks){stock++;refillTicks=0;}
        }else done++;
        assert(++ticks<=3*(scrap.ticks+1000));
    }
}
assert.deepEqual([ticks/20,sent,stock],[576,36,16]);
console.log('连续三批',ticks/20+' s',sent+' 金锭已发',stock+' 金锭留存');
// 双人各有一台满负载阵，每 10 游戏刻调换优先机主。
const granted=[0,0];
for(let t=0;t<7200;t+=10) granted[(t/10)%2]+=10;
assert.deepEqual(granted,[scrap.ticks,scrap.ticks]);
console.log('双人轮换',granted,'有效刻');
console.log('蓝图、配方、工单和 1–576 件尾单检查通过');
