// Beam timing inspired by PixelFX warp-in and Sprite Fusion holy-light (https://www.spritefusion.com/pixel-art-vfx/holy-light).
// MIT License, Copyright (c) 2026 Hugo Duprez and Patch.
import {fit,rand,clamp,smooth,TAU,WHITE,sparkle} from "../../core/index.js";
export const meta={name:"Orbit descent",desc:"Twin guide rails, a hollow aperture and four docking stars.",tags:["scifi","warp","construction"],size:[160,192],origin:[80,162],duration:2.2,loop:false,fps:30,bg:"ground",options:{palette:["#101953","#2036a7","#346dfb","#0bbafa","#46f4ff","#b2faff","#ffffff"],seed:17}};
function arc(p,r,y,a,len,c,k=1){
 let x=r*Math.cos(a),z=y+r*.215*Math.sin(a);
 for(let i=1;i<=32;i++){
   let g=a+len*i/32,X=r*Math.cos(g),Z=y+r*.215*Math.sin(g);
   p.line(x,z,X,Z,c,k);x=X;z=Z;
 }
}
export function draw(p,t,o){
 if(t<=0||t>=2.2)return;
 const C=fit(o.palette,7), R=(i,j)=>rand(o.seed,i,j), F=1-smooth(1.67,1.97,t), G=smooth(.15,.23,t)*F, impact=Math.max(0,1-Math.abs(t-.23)/.09);
 let foot=-162*(1-smooth(.01,.17,t)+smooth(1.86,2.04,t)), w=1+G*(9+Math.sin(18*t))+impact*8;
 for(let y=-162;y<foot;y++){
  if(y%7===0)p.glow(0,y,Math.min(y+163,w*2+6),C[3],.24+impact*.14)
  for(let x=-Math.ceil(w);x<=Math.ceil(w);x++){
   let d=Math.abs(x)/w;
   if(d>1)continue;
   if(impact>.6||w<2)p.px(x,y,d<.63?WHITE:C[4]);
   else if(d>.87)p.px(x,y,C[5]);
   else p.blend(x,y,C[4],.12+.29*d*d);
  }
 }
 for(let i=0;i<38;i++){
   let k=(t*(.6+R(i,3)) +R(i,2))%1, y=-160+155*k;
   if(y>foot-9)continue;
   let x=(R(i,1)*2-1)*(w+3);
   p.line(x,y,x,y+2+7*R(i,4),C[5],G*.9);
 }
 if(G>0){
  for(let i=0;i<4;i++){
    const a=i*TAU/4+t*.77, r=36+9*G;
    arc(p,r,0,a,1.24,C[4],G);arc(p,r+3,0,a+.18,.52,C[2],G);
    const b=i*TAU/4-t*.6,rx=r+7;
    arc(p,rx,0,b,.22,C[5],G);
    for(let n=0;n<3;n++){
      let theta=b+.3+n*.065;
      p.line(rx*Math.cos(theta),rx*.215*Math.sin(theta),(rx+3)*Math.cos(theta),(rx+3)*.215*Math.sin(theta),C[4],G)
    }
    sparkle(p,r*Math.cos(a),r*.215*Math.sin(a),4*G,WHITE,C[4],.3)
  }
  for(let j=0;j<3;j++){
   let k=(t*1.5+j/3)%1;
   arc(p,w+3,-151+147*k,0,TAU,C[5],G);
  }
  for(let i=0;i<26;i++){
    const phase=(R(i,41)+t*(.25+R(i,42)*.5))%1,side=i%2?1:-1;
    let x=side*(w+4+16*R(i,44)), y=-130+121*phase;
    let a=G*Math.sin(phase*Math.PI);
    p.line(x,y,x,y-6-R(i,43)*24,C[3],a*.58);
    p.line(x,y,x,y-3,C[5],a);p.glow(x,y,6,C[3],a*.3);
  }
  for(let i=0;i<10;i++){
    const phase=(R(i,71)+t*(.42+R(i,72)*.53))%1;
    const r=w+12,a=G*Math.sin(phase*Math.PI),x=r*Math.cos(phase*6.28+i*1.6),y=-144+140*phase;
    sparkle(p,x,y,3*a,WHITE,C[4],.24*a);
  }
  let pulse=clamp(1-Math.abs(t-1.53)*8);
  if(pulse>0){
   p.glow(0,-1,46,C[4],.55*pulse);
   p.line(-38*pulse,0,38*pulse,0,C[5],pulse);
   sparkle(p,0,-1,11*pulse,WHITE,C[4],.44);
  }
  p.glow(0,-1,28,C[4],G*.48)
 }
 for(let st of [.19,1.42]){
  let k=clamp((t-st)/.58);
  if(k>0&&k<1)arc(p,9+64*(1-(1-k)**3),0,0,TAU,C[5],1-k*k)
 }
 for(let i=0;i<26;i++){
    let k=(t-1.52-R(i,53)*.26)/.4;
    if(k<=0||k>=1)continue;
    let x=(R(i,55)-.5)*78*(1-k),y=-5-R(i,56)*97*k*k;
    sparkle(p,x,y,3.6*Math.sin(k*Math.PI),C[5],C[3],.22);
 }
 for(let i=0;i<76;i++){
  let k=(t-.2-R(i,1)*1.15)/(.28+.53*R(i,4)); if(k<0||k>1)continue;
  const a=TAU*R(i,5), rad=4+R(i,6)*54*(1-(1-k)**3);
  const x=rad*Math.cos(a),y=rad*.2*Math.sin(a)-k*(1-k)*R(i,7)*105;
  p.dot(x,y,C[5],1-k*k); p.glow(x,y,4,C[3],.38*(1-k))
 }
}
