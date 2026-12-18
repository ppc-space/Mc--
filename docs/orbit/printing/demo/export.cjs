// Export color-graded quads for Forge. No external server, browser or network.
const fs=require('fs'),T=require('./three.min.js'),zlib=require('zlib');
const read=f=>fs.readFileSync(__dirname+'/'+f,'utf8');
let s=read('engine.js');
let geometry='const {sin,cos}=Math;'+s.slice(s.indexOf('const scene='),s.indexOf('add(scene,new T.HemisphereLight'))+
 s.slice(s.indexOf('const hub='),s.indexOf('const routes='))+
 read('structure-b.js').split('let field=')[0];
const parts=Function('T','pi','tau',geometry+`
scene.updateMatrixWorld(true);
return [[bed,roof,...legs],[hull,injector],...panels.map(([p])=>[p]),...rings.map(r=>[r.track,r.runner]),[lift]];
`)(T,Math.PI,2*Math.PI);
let chunks=[];
function integer(x){let a=Buffer.alloc(4);a.writeUInt32BE(x);chunks.push(a)}
integer(0x4f524231);integer(parts.length);
for(let [i,roots] of parts.entries()){
 const faces=[];
 for(let root of roots){
  let invert=i>=10&&i<12?root.parent.matrixWorld.clone().invert():new T.Matrix4();
  root.traverse(obj=>{
   if(!obj.isMesh)return;
   const geom=obj.geometry,pos=geom.attributes.position,index=geom.index.array;
   const mat=obj.material;
   for(let j=0;j<(obj.isInstancedMesh?obj.count:1);j++){
    let matrix=new T.Matrix4();
    if(obj.isInstancedMesh)obj.getMatrixAt(j,matrix);
    matrix.premultiply(obj.matrixWorld).premultiply(invert);
    for(let k=0;k<index.length;k+=6){
     let ix=Array.from(index.slice(k,k+6));
     let a=ix.slice(0,3),b=ix.slice(3),last=b.find(n=>!a.includes(n));
     let edge=a.findIndex((v,q)=>b.includes(v)&&b.includes(a[(q+1)%3]));
     if(last===undefined||edge<0)throw Error('non quad');
     a.splice(edge+1,0,last);
     const v=a.map(id=>new T.Vector3().fromBufferAttribute(pos,id).applyMatrix4(matrix));
     let n=new T.Vector3().subVectors(v[1],v[0]).cross(new T.Vector3().subVectors(v[2],v[0])).normalize();
     let c=mat.color.clone();
     if(!mat.isMeshBasicMaterial)c.multiplyScalar(.52+.36*n.y+.11*n.z-.06*n.x);
     let bytes=Buffer.alloc(28);bytes.writeUInt32BE(c.getHex());
     let offset=4;for(let p of v)for(let f of p.toArray()){bytes.writeInt16BE(Math.round(f*768),offset);offset+=2}
     faces.push(bytes);
    }
   }
  });
 }
 integer(faces.length);chunks.push(...faces);console.log(i,faces.length)
}
fs.writeFileSync(__dirname+'/../../../../src/main/resources/assets/void_aperture/orbitprint/b.mesh.gz',zlib.gzipSync(Buffer.concat(chunks)));
