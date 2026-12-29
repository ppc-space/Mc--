// Run after node qa/tripod.cjs. Layout fingerprint was extracted from the R6.6
// construction order, part skins and six 1/16384 collision extents per part.
const {readFileSync}=require('node:fs'),{gunzipSync}=require('node:zlib');
const {createHash}=require('node:crypto'),assert=require('node:assert/strict');
const load=k=>gunzipSync(readFileSync(__dirname+'/../src/main/resources/orbit-tripod.'+k+'.gz'));
const layout=load('layout'),mesh=load('cells');
assert.equal(layout.length,1735*16);
assert.equal(createHash('sha256').update(layout).digest('hex'),
 '2ed89eb4edca3855062b357e0daddb32be2978247a9e7cc6e1de8c0f80480832');
let off=0,quads=0,upper=0,lit=0,shadow=0,overhang=0;
for(let i=0;i<layout.length;i+=16){
 assert(mesh.subarray(off,off+4).equals(layout.subarray(i,i+4)),'Cell mismatch at '+i/16);
 const count=mesh.readUInt16BE(off+4);off+=6;
 assert(count>0);
 if(layout.readInt8(i+1)>=10)upper++;
 quads+=count;
 for(let j=0;j<count;j++,off+=31){
  const c=mesh.readUIntBE(off,3);
  if(c===0x24daef||c===0xffa213)lit++;
  for(let k=0;k<12;k++){
   const v=mesh.readInt16BE(off+3+k*2)/16384;
   overhang=Math.max(overhang,-v,v-1);
  }
  for(let k=27;k<31;k++){
   assert(mesh[off+k]>0);
   if(mesh[off+k]<205)shadow++;
  }
 }
}
assert.equal(off,mesh.length);assert.equal(upper,373);
assert(overhang<=.5,'Visual mesh exceeds the frustum margin');
assert(shadow>0&&lit>0);
console.log({slots:layout.length/16,upper,quads,lit,shadow,overhang});