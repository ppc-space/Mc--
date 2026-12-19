// Run with Node 18+ from this mod's root: node qa/pixelfx/export.mjs <path-to-pixelfx-zh> [preview-dir]
// https://github.com/bayshier/pixelfx-zh/tree/836f545ed8946fffc6b911ff645cad5bd8c372aa
// See src/main/resources/META-INF/PIXELFX-LICENSE.txt for credits and terms.
import { resolve, join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { mkdirSync, writeFileSync, readFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import assert from 'node:assert/strict';

const rev = '836f545ed8946fffc6b911ff645cad5bd8c372aa';
const root = resolve(process.argv[2]);
assert.equal(execFileSync('git', ['-C',root,'rev-parse','HEAD'], {encoding:'utf8'}).trim(), rev);
const load = file => import(pathToFileURL(join(root,file)));
const {loadEffect,renderFrames} = await load('tools/lib/fxlib.mjs');
const {encodePNG} = await load('tools/lib/png.mjs');
const textures='src/main/resources/assets/void_aperture/textures/effect';
mkdirSync(textures,{recursive:true});
async function bake(id,prefix,columns,expected){
    const fx = await loadEffect(id,join(root,'src/fx'));
    const {frames,w,h,n,fps} = renderFrames(fx);
    assert.deepEqual([w,h,n,fps,...fx.meta.origin],expected);
    const width=w*columns, height=h*n/columns;
    for(const layer of ['raw','light']){
        const atlas=Buffer.alloc(width*height*4);
        for(let i=0;i<n;i++){
            const ox=(i%columns)*w, oy=Math.floor(i/columns)*h;
            for(let y=0;y<h;y++)for(let x=0;x<w;x++){
                const value=frames[i][layer][y*w+x];
                atlas.writeUInt32LE(value,4*((oy+y)*width+ox+x));
            }
        }
        const png=encodePNG(width,height,atlas);
        writeFileSync(join(textures,prefix+'_'+layer+'.png'),png);
        console.log(layer,width,height,png.length);
    }
    if(process.argv[3]){
        const preview=resolve(process.argv[3],prefix);
        mkdirSync(preview,{recursive:true});
        // Only exported for comparison. The repository backdrop is never part of the in-world effect.
        writeFileSync(join(preview,'reference.rgba'),Buffer.concat(frames.map(f=>Buffer.from(f.color))));
        writeFileSync(join(preview,'clear.rgba'),Buffer.concat(frames.map(f=>Buffer.from(f.clear))));
    }
}
await bake('shadow/black-hole','black_hole',10,[184,132,120,30,92,124]);
await bake('arcane/portal','natural_portal',9,[152,116,72,30,76,106]);
// Neutral additive sprite. The client tints each sample along the orbit.
const spark=Buffer.alloc(16*16*4);
for(let y=0;y<16;y++)for(let x=0;x<16;x++){
    const dx=Math.abs(x-7.5),dy=Math.abs(y-7.5);
    const cross=Math.min(dx,dy)<1&&Math.max(dx,dy)<4;
    const core=Math.max(dx,dy)<1;
    const value=core?255:Math.round(86*Math.exp(-(dx*dx+dy*dy)/10)+(cross?67:0));
    spark.writeUInt32LE(value?0xff000000+value*0x010101:0,4*(y*16+x));
}
writeFileSync(join(textures,'orbit_spark.png'),encodePNG(16,16,spark));
const credit='PixelFX default animations, rendered as color and light layers.\n'+
  'https://github.com/bayshier/pixelfx-zh/blob/'+rev+'/src/fx/shadow/black-hole.js\n'+
  'https://github.com/bayshier/pixelfx-zh/blob/'+rev+'/src/fx/arcane/portal.js\n'+
  'Upstream: https://github.com/patch-gg/pixelfx\n'+
  'Includes work adapted from https://www.spritefusion.com/pixel-art-vfx/black-hole\n\n';
writeFileSync('src/main/resources/META-INF/PIXELFX-LICENSE.txt',credit+readFileSync(join(root,'LICENSE'),'utf8'));
