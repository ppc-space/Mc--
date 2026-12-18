// Run with Node.js. Each pixel is drawn from the block's own local coordinates.
const fs=require('fs'),path=require('path'),z=require('zlib');
const out=path.resolve(__dirname,'../../../src/main/resources/assets/void_aperture');
let pixels,seed;
const D='100e1c',K='211c34',A='352e4d',B='524963',G='756e80',I='a59fa4',S='d1c8ba',H='fff2d7',
 V='8651ce',P='c08afa',W='ffeaff',M='52e5ad',N='bbffd6',O='ffae47',Y='fff391';
function u(v){let b=Buffer.alloc(4);b.writeUInt32BE(v>>>0);return b}
function chunk(t,b){let v=Buffer.concat([Buffer.from(t),b]),c=-1; for(let x of v){c^=x;for(let j=0;j<8;j++)c=c>>>1^(c&1?0xedb88320:0)}return Buffer.concat([u(b.length),v,u(~c)])}
function save(name){
 let b=Buffer.alloc(32*97);
 pixels.forEach((v,i)=>b.writeUIntBE(parseInt(v,16),1+3*i+Math.floor(i/32),3));
 let png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([u(32),u(32),Buffer.from([8,2,0,0,0])])),chunk('IDAT',z.deflateSync(b)),chunk('IEND',Buffer.alloc(0))]);
 fs.writeFileSync(out+'/textures/block/orbit_'+name+'.png',png)
}
function dot(x,y,c){if(x<0||x>31||y<0||y>31)throw Error([x,y]);pixels[y*32+x]=c}
function rect(x,y,w,h,c){for(let a=x;a<x+w;a++)for(let b=y;b<y+h;b++)dot(a,b,c)}
function each(f){for(let y=0;y<32;y++)for(let x=0;x<32;x++)f(x,y,x-15.5,y-15.5)}
function diag(x,y,x2,y2,c){let n=Math.max(Math.abs(x2-x),Math.abs(y2-y));for(let i=0;i<=n;i++)dot(Math.round(x+(x2-x)*i/n),Math.round(y+(y2-y)*i/n),c)}
function pick(a){seed=seed*16807%2147483647;return a[Math.floor(seed/2147483647*a.length)]}
function mirror(x,y,c){for(let i of [x,31-x])for(let j of [y,31-y])dot(i,j,c)}
function kit(){
 seed=917;pixels=Array(1024).fill(D);
 each((x,y,a,b)=>{
 let i=Math.min(x,31-x),j=Math.min(y,31-y),k=Math.min(i,j);
 let c=k===0?K:k===1?(y<2||x<2?G:B):k===2?B:k===3?D:pick([A,A,K,K,K,'28233c']);
 if(i+j<=11&&k>0)c=i+j===11?D:i+j===10?B:i+j===9?G:pick([I,I,'93909a','bcb3ab']);
 if(k===1&&i+j<10)c=y<2||x<2?S:G;
 if((i===4||i===5)&&(j===4||j===5))c=i===4&&j===4?S:K;
 if(i+j<=2)c=D;
 dot(x,y,c)
 })
}
function oct(r,c){each((x,y,a,b)=>{if(Math.max(Math.abs(a),Math.abs(b))<=r&&Math.abs(a)+Math.abs(b)<=Math.round(r*1.46))dot(x,y,typeof c==='function'?c(a,b):c)})}
function edge(lit,low){return (a,b)=>a+b<-2?lit:a+b>2?low:G}
function stars(){for(let k=0;k<35;k++)dot(pick([8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23]),pick([9,10,11,12,13,14,15,16,17,18,19,20,21,22]),pick([B,V,P,'514376']))}
function iris(){kit();oct(12,D);oct(11,edge(S,B));oct(10,edge(G,A));oct(9,D);stars()}
function star(x,y,c){rect(x-1,y,3,1,c);rect(x,y-1,1,3,c);dot(x,y,W)}
// Iron ribs hold the obsidian center; vertical rails repeat at block boundaries.
kit();for(let y=0;y<32;y++){
 for(let x=0;x<7;x++)mirror(x,y,[K,G,I,S,I,G,D][x]);
 if(y%16===0||y%16===15)for(let x=0;x<7;x++)mirror(x,y,[D,B,G,G,G,B,D][x])
}
for(let j=0;j<5;j++){rect(7+j,4+j,18-2*j,1,[B,G,B,A,D][j]);rect(7+j,27-j,18-2*j,1,[I,G,B,A,D][j])}
for(let x of [9,21]){rect(x,9,2,14,D);rect(x,10,1,12,B)}
for(let j=0;j<7;j++)rect(13,9+j*2,6,1,j===3?'715491':A);
for(let y of [3,26])for(let x of [2,28]){rect(x,y,2,3,B);rect(x,y,2,1,D)}
save('silver_frame');
kit();oct(11,edge(G,A));oct(9,D);oct(8,A);oct(7,edge(B,K));oct(5,D);oct(4,A);
for(let i=0;i<6;i++){rect(14,1+i,4,1,G);rect(14,30-i,4,1,B);rect(1+i,14,1,4,G);rect(30-i,14,1,4,B)}
save('silver_cap');
kit();for(let x of [8,14,20]){rect(x,7,4,18,D);rect(x+1,7,3,17,B);rect(x+1,7,1,17,G);for(let y of [10,14,18,22])rect(x+1,y,3,1,A)}
save('panel');
// Anchor: a dark split spindle with a narrow star-filled slit.
iris();
for(let j=-10;j<=10;j++){
 let dx=Math.round((10-Math.abs(j))*.6),y=j+15;
 for(let s of [-1,1]){
  let x=(s===1?16:15)+s*dx;
  for(let k=0;k<=dx;k++)dot(x-s*k,y,k===0?P:k===1?V:k===2?'42216e':'09071a');
 }
}
for(let j=0;j<4;j++){rect(14+j%2,j*5+7,2,2,K)}
star(16,15,W);dot(14,19,P);dot(17,12,P);
for(let i=0;i<4;i++){rect(2+i,15,2,2,P);rect(28-i,15,2,2,P)}
save('core_shell');
iris();oct(8,A);oct(7,D);oct(5,edge(P,V));oct(4,K);oct(3,D);
for(let j=0;j<4;j++)for(let k=0;k<2;k++){let i=1+j;for(let q of [i,31-i]){dot(15+k,q,P);dot(q,15+k,P)}}
save('core_cap');
// Inward facing amethyst prism. Individual facets converge on one point.
iris();each((x,y,a,b)=>{
 let d=Math.abs(a)+Math.abs(b);if(d>11)return;
 let c=d===11?D:d===10?P:d===9?V:d<=2?W:a<0&&b<0?(a<b?P:'e6bcff'):a>0&&b<0?(a>-b?V:'a873f1'):a<0?(b>-a?'8241c8':'a970ed'):(b>a?'6432a9':'472771');
 if(d<9&&(Math.abs(a)===Math.abs(b)))c=d<6?W:P;
 dot(x,y,c)
});star(13,12,W);save('lens_face');
// Sample slot on top. Two jaws point toward the dark recess.
kit();oct(11,B);oct(10,D);oct(9,K);
rect(6,12,20,8,G);rect(6,12,20,7,D);rect(8,13,16,5,'0c272c');rect(9,15,14,2,M);rect(12,15,8,1,N);
for(let s of [-1,1])for(let j=0;j<5;j++){let y=s<0?6+j:25-j;rect(11+j,y,10-2*j,1,j===4?N:M);if(j<3)rect(13+j,y,6-2*j,1,K)}
save('beacon_in');
kit();oct(12,D);oct(11,edge(I,B));oct(10,'4c3031');oct(9,D);
for(let x of [7,23]){rect(x,11,2,10,'9f5932');rect(x,13,2,6,O)}
for(let dx=-6;dx<=6;dx++){let y=6+Math.abs(dx);rect(15+dx,y,2,5,'a34c2b');rect(15+dx,y,2,3,O);rect(15+dx,y,2,1,Y)}
rect(14,10,4,10,O);rect(15,10,2,9,Y);rect(11,21,10,2,O);rect(13,24,6,1,'aa6335');save('beacon_out');
// A projected voxel floats over three comparator contacts.
kit();oct(12,D);oct(11,edge(B,A));oct(10,'101c2a');
for(let j=0;j<6;j++){rect(8,8+j*2,16,1,'173140')}
for(let x=0;x<7;x++)for(let s of [-1,1]){
 let a=s<0?15-x:16+x,y=6+Math.floor(x/2);
 rect(a,y,1,14-2*Math.floor(x/2),s<0?'226c68':'184146');rect(a,y,1,7-2*Math.floor(x/2),'319683');
 dot(a,y,N);dot(a,12-Math.floor(x/2),M);dot(a,19-Math.floor(x/2),M)
}
for(let x of [9,15,22])rect(x,x===15?12:9,x===15?2:1,8,M);
rect(7,21,18,4,K);rect(8,21,16,1,G);
for(let x of [10,15,20]){rect(x,22,2,3,'913547');rect(x,22,2,1,'ff7672')}
save('printer_shell');
kit();oct(11,B);oct(10,D);oct(8,'144747');oct(7,D);oct(5,M);oct(4,'155056');oct(2,N);
for(let i=0;i<4;i++)for(let n of [2+i,29-i]){rect(15,n,2,1,M);rect(n,15,1,2,M)}
save('printer_cap');
// The validated facing points outwards. Put the optical surface opposite it.
fs.writeFileSync(out+'/models/block/orbit_lens.json',JSON.stringify({
 parent:'minecraft:block/cube',textures:{particle:'void_aperture:block/orbit_panel',
 ...Object.fromEntries(['up','down','north','east','west','south'].map(face=>[face,'void_aperture:block/orbit_'+(face==='south'?'lens_face':'panel')]))}
},null,2)+'\n');
fs.writeFileSync(out+'/models/block/orbit_printer_core.json',JSON.stringify({parent:'minecraft:block/cube_bottom_top',textures:{side:'void_aperture:block/orbit_printer_shell',top:'void_aperture:block/orbit_printer_cap',bottom:'void_aperture:block/orbit_silver_cap'}},null,2)+'\n')


module.exports={out,u,chunk,D,K,A,B,G,I,S,H,V,P,W,M,N,O,Y,dot,rect,each,diag,pick,mirror,kit,oct,edge,stars,iris,star,colors:()=>pixels};
