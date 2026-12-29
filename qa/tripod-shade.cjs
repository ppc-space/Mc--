// Bake short-range ambient occlusion on the complete instrument before splitting
// it into chunk meshes. One voxel per texture pixel. Nothing runs in the client.
const {abs,ceil,floor,max,min,hypot,cos,sin,PI,round}=Math;
const W=480,H=304,stride=[1,W,W*H],offset=[W/2,0,W/2];
const vox=new Uint8Array(W*H*W);
const diff=(a,b)=>a.map((x,i)=>x-b[i]);
const cross=([x,y,z],[u,v,w])=>[y*w-z*v,z*u-x*w,x*v-y*u];
function unit(v){const l=hypot(...v);return v.map(x=>x/l)}
function toGrid(p){return p.map((x,k)=>x*16+offset[k])}
function raster(p,q,r){
 const d=diff(q,p),e=diff(r,p),n=cross(d,e);
 const k=n.map(abs).indexOf(max(...n.map(abs))),i=(k+1)%3,j=(k+2)%3;
 if(abs(n[k])<1e-7)return;
 const endX=max(p[i],q[i],r[i]),endY=max(p[j],q[j],r[j]);
 for(let y=ceil(min(p[j],q[j],r[j])-.5);y+.5<endY;y++)
 for(let x=ceil(min(p[i],q[i],r[i])-.5);x+.5<endX;x++){
  const u=x+.5-p[i],v=y+.5-p[j],s=(u*e[j]-v*e[i])/n[k],t=(v*d[i]-u*d[j])/n[k];
  if(s>=-1e-6&&t>=-1e-6&&s+t<=1.000001){
   const h=floor(p[k]+s*d[k]+t*e[k]-Math.sign(n[k])*.001);
   vox[x*stride[i]+y*stride[j]+h*stride[k]]=1;
  }
 }
}
function surface(pts){
 const p=pts.map(toGrid);
 for(let j=2;j<p.length;j++)raster(p[0],p[j-1],p[j]);
}
const directions=new Map();
function rays(normal){
 const key=normal.map(x=>round(x*500)).join(',');
 if(directions.has(key))return directions.get(key);
 const u=unit(cross(normal,abs(normal[1])>.98?[1,0,0]:[0,1,0])),v=cross(normal,u);
 const result=[];
 for(let row=0;row<3;row++)for(let i=0;i<8;i++){
  const a=(i+row*.35)*PI/4,h=[.27,.59,.88][row],w=Math.sqrt(1-h*h);
  result.push(normal.map((x,k)=>x*h+w*(cos(a)*u[k]+sin(a)*v[k])));
 }
 directions.set(key,result);
 return result;
}
function occlusion(p,n,dirs){
 const origin=toGrid(p),x=origin[0]+n[0]*.96,y=origin[1]+n[1]*.96,z=origin[2]+n[2]*.96;
 let occluded=0;
 for(const [dx,dy,dz] of dirs){
  for(let i=1;i<=13;i++){
   const a=floor(x+i*dx),b=floor(y+i*dy),c=floor(z+i*dz);
   if(a<0||b<0||c<0||a>=W||b>=H||c>=W)break;
   if(vox[a+b*W+c*W*H]){occluded+=1-i/16;break;}
  }
 }
 return round(255*(1-.91*occluded/dirs.length));
}
function bake(points){
 const n=unit(cross(diff(points[1],points[0]),diff(points[2],points[0])));
 const dirs=rays(n);
 return points.map(p=>occlusion(p,n,dirs));
}
module.exports={surface,bake};