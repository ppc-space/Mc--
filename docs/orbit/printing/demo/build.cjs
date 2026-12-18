const fs=require('fs'),read=f=>fs.readFileSync(__dirname+'/'+f,'utf8');
let plan=read('plan.csv').trim().split(/\r?\n/).map(s=>s.split(',').map(Number));
if(plan.length!==722)throw Error('Run qa/Check first');
let tile=name=>'data:image/png;base64,'+fs.readFileSync(__dirname+'/../../../../src/main/resources/assets/void_aperture/textures/block/'+(name.startsWith('reality_')||name.startsWith('@')?'':'orbit_')+name.replace('@','')+'.png').toString('base64');
let icon=tile('printer_shell');
let tiles=['reality_frame','panel','lens_face','beacon_in','beacon_out'].map(tile);
let vox=read('voxels.csv').trim().split(/\r?\n/).map(s=>s.split(',').map(Number));
if(vox.length!==2022)throw Error('Missing collision cells');
let skins=['vault','rib','current','lock','phase','aether','pupil'].map(n=>tile('@'+n));
let js='const commandTiles='+JSON.stringify(['command','command_top'].map(tile))+',vox='+JSON.stringify(vox)+',skins='+JSON.stringify(skins)+',tiles='+JSON.stringify(tiles)+',textures={},cells=[],plan='+JSON.stringify(plan)+',icon='+JSON.stringify(icon)+',cap='+JSON.stringify(tile('printer_cap'))+',sole='+JSON.stringify(tile('reality_cap'))+';\n'+
 read('engine.js').replaceAll('20.46','19.5').replace('i?27.5:19.5','i?25.54:19.5').replace(/\n draw\(\)\r?\n}/,'\n configure();draw()\n}')+'\n'+read('pixel.js')+'\n'+read('ui.js');
let page=read('page.html').replace('ICON',icon).replace('/*THREE*/',()=> '/*! '+read('LICENSE')+' */\n'+read('three.min.js')).replace('/*CODE*/',()=>js);
fs.writeFileSync(__dirname+'/../穹轨折向阵-核心打印演示.html',page);
