// node qa/export-orbit-r5.cjs path/to/orbit-R5.html
// Extract only the reviewed geometry declarations. No DOM, dependencies or browser.
const fs=require('node:fs'), vm=require('node:vm');
let html=fs.readFileSync(process.argv[2],'utf8').replaceAll('\r','');
let src=html.slice(html.lastIndexOf('const voidc='),html.lastIndexOf('const cross='));
if(require('node:crypto').createHash('sha256').update(src).digest('hex')!=='006f6c4c91f10433ca4941d4066a13e7b82f1b2d3088b4235a0a9376a637b526')throw Error('Unexpected geometry source');
const tau=Math.PI*2, {sin,cos}=Math;
const meshes=new Map();
function quad(group,c,shade,...points){
  if(!meshes.has(group))meshes.set(group,[]);
  const data=Buffer.alloc(29);
  data.writeInt32BE(c);data[4]=Math.round(shade*200);
  points.flat().forEach((v,i)=>{
    if(!Number.isFinite(v))throw Error('Bad vertex');
    data.writeInt16BE(Math.round(v*3000),5+2*i);
  });
  meshes.get(group).push(data);
}
function box(g,x,y,z,w,h,d,c,a=0){
  const p=Array.from({length:8},(_,i)=>{
    const u=i&1?w/2:-w/2,v=i&4?d/2:-d/2;
    return [x+cos(a)*u+sin(a)*v,y+(i&2?h/2:-h/2),z+cos(a)*v-sin(a)*u];
  });
  const faces=[[0,4,6,2],[5,1,3,7],[1,0,2,3],[4,5,7,6],[2,6,7,3],[0,1,5,4]];
  const shades=[.8,.91,.73,.94,1.1,.56];
  faces.forEach((f,i)=>quad(g,c,shades[i],...f.map(j=>p[j])));
}
function drum(g,n,r,y,h,c){
  const p=(i,s)=>[r*sin(i*tau/n),y+s*h/2,r*cos(i*tau/n)];
  for(let i=0;i<n;i++){
    quad(g,c,.83+.12*cos(i*tau/n),p(i,-1),p(i+1,-1),p(i+1,1),p(i,1));
    for(let s of [-1,1])quad(g,c,s>0?1.1:.55,p(i,s),p(i+s,s),[0,y+s*h/2,0],[0,y+s*h/2,0]);
  }
}
const tri=(a,b,c,k)=>quad('gem',k,1,a,b,c,c);
src=src.replace(/let cube=[\s\S]*?function bar/,'const lit=-1,uv=-2;function bar')
  .replace(/function drum.*\n/,'').replace(/function tri.*\n/,'')
  .replace(/let geo=[\s\S]*?ring\(gem/,'ring(gem')
  .replace(/const sky=.*/,"const core='sky',sky={add(){}};")
  .replace(/const frame=.*/,"const frame='sky';")
  .replace(/let bottom=.*/,'')
  .replace(/let pivot=.*/,"if(i)break;const post='post',arm='brace';")
  .split('let plasma=')[0];
vm.runInNewContext(src,{tau,box,drum,tri,base:'floor',arms:'floor',dial:'floor',crown:'floor',flow:'flow',gem:'gem',focus:'focus'},{timeout:2000});
for(let i=0;i<4;i++){
  let p=k=>[.75*sin(k*tau/4),0,.75*cos(k*tau/4)];
  for(let s of [-1,1]){
    const tip=[0,s*.75*1.58,0];
    quad('lower',[0x8b5cf6,0x67e8f9,0xa78bfa,0x4384ae][(i+(s>0?0:1))%4],1,p(i),p(i+s),tip,tip);
  }
}
// Faceted cap, suspended in the open centre of the upper collar.
for(let i=0;i<6;i++){
  const p=(j,y,r)=>[r*sin(j*tau/6),y,r*cos(j*tau/6)];
  const a=p(i,-.33,.27),b=p(i+1,-.33,.27),c=p(i+1,.29,.225),d=p(i,.29,.225);
  quad('cap',[0xc08aff,0xedabff,0x9660fa][i%3],1,a,b,c,d);
  quad('cap',i%2?0xffdeff:0xe494ff,1,d,c,[0,.62,0],[0,.62,0]);
  quad('cap',i%2?0xa464ff:0x8353ce,1,b,a,[0,-.57,0],[0,-.57,0]);
}
drum('axis',12,.059,.5,1,0xf8ccff);
drum('halo',12,.125,.5,1,0xad52ff);
drum('mist',12,.25,.5,1,0x9841ff);
for(let i=0;i<=144;i++){
  const u=i/144,a=u*tau*1.95,r=.95*Math.min(1,u*11,(1-u)*11);
  for(let s of [-1,1])box('helix',s*r*cos(a),u,s*r*sin(a),.125,.008,.125,i%7?-1:0x67e8f9,a);
}
box('spark',0,0,0,1,1,1,0xecfeff);
const chunks=[];
for(let [name,faces] of meshes){
  if(['floor','sky','post','brace'].includes(name))continue;
  const header=Buffer.alloc(2+name.length+4);
  header.writeUInt16BE(name.length);header.write(name,2);header.writeInt32BE(faces.length,2+name.length);
  chunks.push(header,...faces);
}
fs.writeFileSync('src/main/resources/orbit-r5.bin.gz',require('node:zlib').gzipSync(Buffer.concat(chunks),{level:9}));
