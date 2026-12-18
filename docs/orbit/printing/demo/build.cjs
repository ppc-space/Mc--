const fs=require('fs'),read=f=>fs.readFileSync(__dirname+'/'+f,'utf8');
let plan=read('plan.csv').trim().split(/\r?\n/).map(s=>s.split(',').map(Number));
if(plan.length!==722)throw Error('Run qa/Check first');
let icon='data:image/png;base64,'+fs.readFileSync(__dirname+'/orbit_core_shell.png').toString('base64');
let js='const textures={},cells=[],plan='+JSON.stringify(plan)+',icon='+JSON.stringify(icon)+';\n'+
 read('engine.js').replace(/\n draw\(\)\r?\n}/,'\n configure();draw()\n}')+'\n'+read('structure-b.js')+'\n'+read('ui.js');
let page=read('page.html').replace('ICON',icon).replace('/*THREE*/',()=> '/*! '+read('LICENSE')+' */\n'+read('three.min.js')).replace('/*CODE*/',()=>js);
fs.writeFileSync(__dirname+'/../穹轨折向阵-核心打印演示.html',page);
