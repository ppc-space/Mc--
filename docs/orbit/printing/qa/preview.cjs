const {chromium}=require('playwright'),assert=require('assert'),{pathToFileURL}=require('url'),path=require('path');
(async()=>{
 let b=await chromium.launch({channel:'chrome',args:['--enable-unsafe-swiftshader']});
 try{
 let p=await b.newPage({viewport:{width:1440,height:900}}),errors=[];p.on('pageerror',e=>{console.log(e);errors.push(e.message)});
 await p.goto(pathToFileURL(path.resolve('穹轨折向阵-核心打印演示.html')).href);await p.waitForFunction(()=>window.loaded,null,{timeout:8000});
 const snap=async n=>{await p.waitForTimeout(350);await p.screenshot({path:'work/'+n+'.png'})};
 await snap('preview');await p.click('#short');assert(await p.isDisabled('#main'));await p.click('#supply');await p.click('#hide');
 await p.click('#main');await p.click('#main');await p.waitForFunction(()=>done>=70);await p.click('#main');
 let n=await p.evaluate(()=>done);assert(n>0&&n<722);await snap('pause');assert.equal(n,await p.evaluate(()=>done));
 await p.click('#main');await p.waitForFunction(()=>mode==='end'&&t-since>6.5,null,{timeout:50000});
 assert.deepEqual(await p.evaluate(()=>held()),[0,0,0]);await snap('formed');await p.click('#main');assert.equal(await p.evaluate(()=>done),721);
 await p.click('#main');await p.waitForFunction(()=>done===722);await p.click('#reset');assert.equal(await p.evaluate(()=>done),0);
 await p.click('text=定位核心');await snap('core');assert.deepEqual(errors,[]);console.log('PASS shortage, supply, preview, pause, resume, form, damage, repair, reset');
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exit(1)})
