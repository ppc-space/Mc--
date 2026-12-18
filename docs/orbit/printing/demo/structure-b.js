// Standalone concept; local +Z points away from the shaft.
const roof=group(scene),bed=group(scene),legs=[],trim=lit(0x65d8f7,1.42),alloy=solid(0x93a8c3),carbon=solid(0x172338),porcelain=solid(0xd4e2ef),copper=solid(0xca8258);
function cross(p,m,x,y,z,w,h,d){return box(p,m,x,y,z,w,h,d)}
function beam(p,m,x,y,z,Y,Z,w,d){
 const b=box(p,m,x,(y+Y)/2,(z+Z)/2,w,Math.hypot(Y-y,Z-z),d);
 b.rotation.x=Math.atan2(Z-z,Y-y);return b
}
function armor(p,x,y,z,w,h,m=porcelain){
 box(p,steel,x,y,z,w,h,.3);box(p,m,x,y,z+.12,w-.16,h-.16,.17)
}
function vent(p,x,y,z,w,h,n){
 box(p,black,x,y,z,w,h,.15);
 for(let i=0;i<n;i++)box(p,i===n-1?trim:steel,x,y+h*((i+.5)/n-.5),z+.1,w*.81,h/n*.50,.1)
}
function medallion(p,x,y,z,r){
 for(let [d,m,k] of [[1,dark,0],[.87,white,.08],[.72,steel,.145],[.61,black,.22],[.44,trim,.285],[.28,azure,.32]])box(p,m,x,y,z+k,d*r,d*r,.13).rotation.z=pi/4
}
function band(p,r,y,w,h,m,n=16,spacing=.015){
 let mid=r-w/2;
 for(let i=0;i<n;i++){
 let q=group(p);q.rotation.y=tau*i/n;
 box(q,m,0,y,mid,2*r*Math.tan(pi/n)-spacing,h,w)
 }
}
function baseArm(i){
 let p=group(bed);p.rotation.y=pi*i/2;
 let B=(...a)=>box(p,...a);
 // Broad footing, stepped sides and two recessed runners
 for(let [m,y,w,h,z,d] of [[carbon,-.12,7.15,.76,10.54,7.76],[steel,.38,6.96,.29,10.54,7.7],[alloy,.83,6.57,.66,10.5,7.67],[dark,1.4,6.18,.49,10.46,7.55],[porcelain,1.94,5.74,.68,10.31,7.68],[steel,2.48,5.32,.46,10.1,7.57],[dark,2.94,4.88,.51,10.1,7.55]])B(m,0,y,z,w,h,d);
 B(dark,0,1.23,14.25,3.42,1.1,.32);vent(p,0,1.23,14.41,2.9,.74,4);
 B(black,0,3.05,7.65,4.6,.62,6.3);
 for(let s of [-1,1]){
  B(steel,s*2.5,1.46,7,.79,3.25,8.7);
  B(alloy,s*2.53,3.22,7,.83,.39,8.6);
  B(copper,s*2.62,3.49,7,.47,.15,8.25);
  B(trim,s*1.68,3.43,7.45,.14,.1,7.5);
  B(black,s*2.66,1.09,14.33,.85,.67,.17);
  B(amber,s*2.66,1.19,14.44,.59,.12,.08);
  for(let j=0;j<4;j++){
   let z=5.01+j*1.47;
   B(porcelain,s*1.08,3.53,z,.7,.36,1.37);
   B(steel,s*1.08,3.73,z,.41,.05,.77)
  }
  for(let k=0;k<4;k++){
   B(steel,s*3.32,.88,9.05+k*1.29,.19,.62,1.13);
   B(carbon,s*3.42,.88,9.05+k*1.29,.08,.31,.76)
  }
  B(copper,s*2.87,1.68,11.28,.12,.115,5.31);
  B(steel,s*2.91,2.05,11.28,.13,.43,5.31);
  for(let k=0;k<7;k++)B(k==6?trim:carbon,s*2.99,2.05,9.19+.7*k,.06,.22,.52);
  // Long triangular buttresses from the inner bed to the outer column
  beam(p,steel,s*1.81,3.33,8.55,7.95,12.63,.87,1.1);
  beam(p,porcelain,s*1.84,3.26,8.06,7.94,12.16,.86,.71);
  beam(p,trim,s*2.29,3.76,8.92,7.46,12.26,.045,.132);
  B(dark,s*1.93,3.72,9.11,1.31,.99,1.45);
  B(copper,s*1.93,4.14,9.12,1.32,.15,1.47)
 }
 for(let j=0;j<9;j++)B(steel,0,3.49,4.7+j*.61,1.06,.17,.34);
}
function upperArm(i){
 let p=group(roof);p.rotation.y=i*pi/2;let B=(...a)=>box(p,...a);
 B(carbon,0,28.45,8.42,3.62,1.06,10.6);
 B(steel,0,29.29,8.98,3.77,.77,10.03);
 B(black,0,29.77,9.05,3.36,.28,9.6);
 for(let s of [-1,1]){
  B(copper,s*1.9,29,9.1,.18,.27,9.55);
  B(trim,s*1.92,28.64,9.1,.12,.075,9.49);
  B(trim,s*.62,29.94,9.12,.108,.09,8.14);
  for(let j=0;j<5;j++){
   let z=5.68+1.5*j;B(porcelain,s*1.45,30.02,z,1.03,.75,1.385);
   B(alloy,s*1.46,30.41,z,.62,.085,.66);
   B(dark,s*1.46,30.46,z,.36,.05,.45);
   B(metalB,s*1.98,29.52,z,.14,.68,1.41)
  }
  beam(p,steel,s*1.37,23.94,12.65,28.23,7.51,.67,.83);
  beam(p,white,s*1.37,24.42,12.86,28.47,8.06,.81,.47);
  beam(p,copper,s*1.38,25.29,12.04,27.55,9.39,.82,.21);
  B(alloy,s*1.37,27.85,8.12,1.02,.78,1.37);
 }
 for(let j=0;j<10;j++)B(j%3===0?trim:alloy,0,30.06,5+j*.7,.68,.29,.33);
 // Beacon inset in the shoulder
 B(steel,0,29.55,12.74,4.46,2.65,3.48);
 B(dark,0,30.86,12.64,4.6,.36,3.68);
 B(white,0,31.32,12.6,4.39,.66,3.52);
 B(alloy,0,31.74,12.55,3.86,.19,3.23);
 B(black,0,31.9,12.65,2.83,.17,2.39);
 for(let j=-2;j<=2;j++)B(j===0?trim:steel,.44*j,32.03,12.65,.25,.14,1.97);
 for(let s of [-1,1]){
  B(white,s*1.77,29.39,14.17,.91,2.25,.69);
  vent(p,s*1.74,29.41,14.55,.62,1.56,5)
 }
 for(let sign of [-1,1]){
  B(pale,sign*2.23,29.53,12.77,.15,2.3,2.97);
  B(carbon,sign*2.32,29.53,12.77,.12,1.71,2.49);
  for(let j=0;j<5;j++)B(j===1?trim:alloy,sign*2.4,29.53,11.9+.43*j,.08,1.24,.21);
  B(copper,sign*2.22,31.33,12.6,.06,.15,3.36)
 }
 medallion(p,0,29.48,14.45,1.56)
}
function spine(i){
 let root=group(scene);legs.push(root);root.rotation.y=i*pi/2;
 let p=group(root,0,0,12.91),B=(...a)=>box(p,...a);
 // One boxed spar capped with stepped armor, exposed twin pistons at the shoulder
 B(carbon,0,15.6,0,2.31,25.04,2.17);
 B(black,0,16.55,1.1,1.41,16,.2);
 B(trim,0,16.14,1.25,.18,14.54,.13);
 B(steel,0,16.45,-1.07,1.81,19,.32);
 B(trim,0,16.5,-1.26,.14,14.14,.1);
 for(let s of [-1,1]){
  B(steel,s*1.1,16.25,-.11,.69,15.92,1.95);
  B(black,s*1.47,16.1,-.06,.085,15.17,.91);
  B(copper,s*1.51,16,-.06,.07,14.78,.2);
  B(pale,s*.48,16.55,1.19,.125,14.8,.175);
  for(let j=0;j<5;j++){
   let y=10.48+j*2.96;
   B(j==2?pale:porcelain,s*1.02,y,.94,.82,2.825,.85);
   B(steel,s*1.03,y-1.16,1.39,.5,.12,.09);
   B(dark,s*1.02,y+.86,1.395,.17,.17,.08);
   B(pale,s*1.43,y,-.76,.23,2.78,.57);
  }
  B(steel,s*1.35,25.46,-.08,.47,4.83,1.39);
  B(pale,s*1.37,25.05,.85,.47,4.53,.47);
  B(copper,s*1.37,24.88,.85,.5,.49,.55);
  B(white,s*1.37,26.88,.81,.85,1.55,.88);
  B(dark,s*1.3,5,-.11,1.51,3.93,2.55);
  for(let j=0;j<3;j++){
   B(porcelain,s*(1.62-.13*j),4.17+j*1.52,-.1,1.22,1.42,2.92);
   B(steel,s*(1.62-.13*j),4.17+j*1.52,1.38,.66,.88,.12)
  }
 }
 B(alloy,0,27.6,0,3.94,1.25,2.65);
 B(steel,0,26.91,.1,3.73,.26,2.64);
 armor(p,0,25.12,1.2,1.79,3.22);vent(p,0,25.11,1.42,1.27,2.28,6);
 for(let y of [8.76,23.33]){
  B(steel,0,y,-.05,3.48,.7,2.86);
  B(copper,0,y+.18,-.02,3.52,.15,2.91);
  B(dark,0,y,1.46,.98,.67,.14);
  B(trim,0,y,1.55,.57,.12,.08)
 }
 for(let s of [-1,1])for(let j=0;j<3;j++){
   let x=s*(2.24-j*.13),y=4.17+j*1.52;
   B(steel,x,y,-.3,.115,.89,1.89);
   B(dark,x+s*.075,y,-.3,.1,.49,1.43);
   B(j==0?trim:alloy,x+s*.13,y,-.3,.04,.12,1.04)
 }
 B(steel,0,5.87,.15,2.4,5.04,2.24);
 armor(p,0,5.89,1.22,2.1,4.96);
 vent(p,0,5.14,1.47,1.38,2.53,7);
 B(copper,0,7.13,1.49,1.43,.2,.12);
 batch(root)
}
const metalB=solid(0xbdc9da);
for(let i=0;i<4;i++){spine(i);baseArm(i);upperArm(i)}
// Lower plinth and stepped emitter crown. Both have eight main facets.
for(let [r,y,w,h,m,n] of [
 [7,.18,6.9,1.34,carbon,8],[6.85,.99,6.6,.33,steel,8],[6.45,1.62,6.1,.98,alloy,8],[6.05,2.31,5.8,.37,dark,8],[5.88,2.59,5.7,.22,trim,8],[5.76,3,5.5,.61,steel,8],[5.42,3.57,5.3,.49,white,8],[4.96,4.1,4.8,.62,carbon,12],[4.81,4.51,.42,.27,copper,12],[4.25,4.53,3.98,.39,alloy,12],[3.72,4.87,3.6,.38,dark,12],[3.22,5.2,.42,.34,pale,12],[2.74,5.25,.14,.19,cyanB(),16],[2.41,5.33,2.36,.4,steel,16],[1.84,5.55,1.8,.13,azure,16]])band(bed,r,y,w,h,m,n);
function cyanB(){return trim}
for(let [r,y,w,h,m,n] of [[3.57,26.92,1.85,.64,steel,8],[3.88,27.35,2.16,.24,copper,8],[4.29,27.73,2.57,.54,alloy,8],[4.68,28.34,2.94,.72,carbon,8],[5.52,29.18,3.78,.96,pale,8],[5.42,29.78,3.68,.27,steel,8],[5.31,30,3.56,.16,trim,8],[5.24,30.32,3.49,.5,dark,8],[5.09,30.91,1.02,.61,porcelain,16],[3.89,30.79,.34,.48,copper,16],[3.4,30.83,1.62,.57,steel,16],[2.86,31.16,.4,.33,trim,16],[2.34,31.4,.62,.55,dark,16],[2.24,31.77,.45,.28,pale,16]])band(roof,r,y,w,h,m,n);
for(let i=0;i<16;i++){
 let q=group(roof);q.rotation.y=i*tau/16;
 box(q,alloy,0,31.31,4.62,1.29,.18,.59);
 box(q,i%4?steel:trim,0,31.47,4.62,.84,.16,.27);
 let r=group(bed);r.rotation.y=i*tau/16;
 box(r,pale,0,4.62,4.32,.66,.48,.56);
 box(r,trim,0,4.92,4.32,.39,.14,.24);
}
batch(roof);batch(bed);
const lift=group(scene);
for(let j=0;j<3;j++){
 let y=6.11+j*.61,r=1.91+j*.29;
 for(let k=0;k<4;k++)arc(lift,j===1?indigo:trim,r,y,.042,.052,k*pi/2+j*.34,1.13,12)
}
for(let i=0;i<84;i++){
 let a=i*2.4,h=(i*.687)%1,r=1.51+.46*sin(i*4.71)+.31*h;
 box(lift,i%3?trim:lav,r*cos(a),5.6+h*5.7,r*sin(a),.055,.06+.17*h,.055)
}
let field=mesh(lift,new T.CylinderGeometry(1.39,1.76,5.94,48,1,true),shader({},'void main(){gl_FragColor=vec4(vec3(.015,.32,.88)*(.06+.54*pow(1.-v.y,3.)+.31*pow(v.y,3.)),1.);}',{transparent:true,blending:T.AdditiveBlending,depthWrite:false}),0,8.49,0);
function isolate(k){
 for(let o of [terrain,central,arms,routes,relay])o.visible=false;
 floor.visible=lift.visible=hub.visible=flow.visible=sparksMesh.visible=k===0;
 for(let o of [...beams,...flares])o.visible=k===0;
 roof.visible=k===0||k===1;bed.visible=k===0||k===3;
 legs.forEach((o,i)=>{o.visible=k===0||k===2&&i===0;o.position.z=k===2?-12.9:0});
 if(k===2){camera.rotateZ(1.37);camera.updateMatrixWorld()};if(k)coreLight.intensity=topLight.intensity=0
}
