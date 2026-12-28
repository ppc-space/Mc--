import {fit,TAU,sparkle} from "../../core/index.js";
export const meta={name:"Orbit prism",desc:"Twin cyan strands feed an orbital hub from a turning violet crystal.",tags:["arcane","loop"],size:[72,174],origin:[36,168],duration:4,loop:true,fps:30,bg:"dark",options:{palette:["#5820ac","#8247ff","#c272ff","#f1c5ff","#16cbff","#72fbff","#f6ffff"]}};
export function draw(p,t,o){
 const C=fit(o.palette,7),ph=t/4,y=-24-1.4*Math.sin(2*TAU*ph),end=y-16;
 for(let i=0;i<126;i+=3)p.glow(0,end-i,8,C[1],.23);
 p.line(0,end,0,-158,C[2],1,3);p.line(0,end,0,-158,C[3]);
 for(let j=0;j<2;j++)for(let i=0;i<=144;i++){
  let u=i/144,a=TAU*(2*u-ph+j/2),r=14*Math.sin(Math.PI*.5*Math.min(1,u*8,(1-u)*8)),x=Math.cos(a)*r,h=end+(-158-end)*u;
  p.circle(x,h,.82,Math.sin(a)>0?C[5]:C[4]);if(i%3===0)p.glow(x,h,5,C[4],.34);
  if(Math.abs(u-((2*ph+j*.5)%1))<.0035)sparkle(p,x,h,1.65,C[6],C[5],.28);
 }
 for(let i=0;i<6;i++){
  let a=TAU*(i/6+ph),b=a+TAU/6;if(Math.sin((a+b)/2)<0)continue;
  let L=[12*Math.cos(a),y],R=[12*Math.cos(b),y];
  for(let s of [-1,1]){
   let T=[0,y+16*s],M=[(L[0]+R[0])*.36,y+4*s];
   p.poly([L,M,T],C[s<0?1:4]);p.poly([M,R,T],C[s<0?4:0]);p.poly([L,R,M],C[2]);
   p.line(...L,...T,C[5]);
  }
 }
 p.line(-11,y,11,y,C[5]);p.glow(0,y,20,C[1],.34);sparkle(p,0,y,2+1.5*Math.sin(TAU*ph*4),C[6],C[5],.33);
}