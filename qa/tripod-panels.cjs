// Original 16 px material tiles for the assembled tripod. Run from project root.
const fs=require('fs'),zlib=require('zlib');
const data=Buffer.alloc(64*193);
for(let tile=0;tile<16;tile++){
 const rect=(x,y,w,h,c)=>{
  for(let j=y;j<y+h;j++)for(let i=x;i<x+w;i++){
   if(i<0||j<0||i>15||j>15)throw Error('tile overflow');
   const k=((tile>>2)*16+j)*193+1+((tile%4)*16+i)*3;
   data.set(Array.isArray(c)?c:[c,c,c],k);
  }
 };
 const frame=(x,y,w,h,l,d)=>{
  rect(x,y,w,1,l);rect(x,y,1,h,l);rect(x+w-1,y,1,h,d);rect(x,y+h-1,w,1,d);
 };
 const pin=(x,y)=>{rect(x,y,2,2,61);rect(x,y,1,1,235)};
 const brass=[244,173,87],cool=[94,201,229];
 rect(0,0,16,16,171);
 if(tile<4){
  // Staggered mineral bands, stepped chips, occasional cut corners.
  rect(0,0,16,16,165+tile*4);
  for(let k=0;k<7;k++){
   let x=(tile*3+k*5)%11,y=(tile*7+k*9)%13+1;
   rect(x,y,3+k%3,1,k%2?148:188);rect(x+2,y+1,2,1,k%2?152:193);
  }
  rect(1,0,10,1,211);rect(0,1,1,9,198);rect(3,15,12,1,107);rect(15,6,1,9,116);
  if(tile===2){rect(12,1,3,1,122);rect(13,2,2,1,122);rect(14,3,1,1,122)}
  if(tile===1){rect(1,13,3,1,204);rect(1,12,2,1,204)}
 }else if(tile===4){
  for(let y of [1,9]){rect(0,y,16,6,161);frame(0,y,16,6,204,109);rect(3,y+2,9,1,141)}
  rect(0,7,16,2,66);rect(2,7,4,1,brass);
 }else if(tile===5){
  frame(0,0,16,16,222,108);rect(1,3,14,1,90);rect(1,4,14,1,195);
  rect(1,11,14,1,104);rect(1,12,14,1,225);pin(2,7);pin(12,7);rect(6,7,4,1,145);
 }else if(tile===6){
  frame(0,0,16,16,219,95);rect(2,2,12,12,52);
  for(let y=3;y<=12;y+=3){rect(3,y,10,1,209);rect(3,y+1,10,1,120)}
  rect(13,1,2,1,brass);
 }else if(tile===7){
  frame(0,0,16,16,235,78);frame(2,2,12,12,88,216);
  rect(3,3,10,10,142);rect(4,4,8,1,188);
  for(let i=0;i<3;i++){rect(5,6+i*2,6,1,68);rect(5,7+i*2,6,1,186)}
  pin(1,1);pin(13,13);rect(10,1,3,1,brass);
 }else if(tile===8){
  frame(0,0,16,16,215,118);rect(1,6,14,4,74);rect(1,10,14,1,200);
  for(let i=2;i<15;i+=4){rect(i,7,2,2,139);rect(i,7,2,1,brass)}
  rect(2,2,6,1,194);rect(9,13,5,1,128);
 }else if(tile===9){
  for(let x of [0,8]){rect(x,0,1,16,85);rect(x+1,0,1,16,213);rect(x+2,2,4,1,149);rect(x+3,13,4,1,137)}
  rect(2,6,2,4,115);rect(10,6,2,4,115);
 }else if(tile===10){
  rect(0,0,2,16,72);rect(2,0,1,16,226);rect(3,0,3,16,139);rect(12,0,1,16,208);rect(13,0,2,16,98);
  for(let y=1;y<15;y+=3){rect(6,y,5,1,96);rect(6,y+1,5,1,208)}
  rect(0,0,16,1,89);rect(3,1,2,1,brass);
 }else if(tile===11){
  frame(0,0,16,16,232,74);frame(3,2,10,12,60,224);rect(4,3,8,10,123);
  rect(5,4,6,1,brass);rect(5,11,6,1,brass);
  for(let i=0;i<3;i++)rect(5+i*2,6,1,4,cool);
  pin(1,12);pin(13,2);
 }else if(tile===12){
  for(let y=0;y<16;y++)rect(0,y,16,1,[232,209,218,192,202,217,223,214][y%8]);
  rect(1,0,1,16,163);rect(2,0,1,16,246);rect(4,3,7,1,230);rect(8,12,6,1,196);
 }else if(tile===13){
  rect(0,0,16,16,255);rect(0,0,1,16,210);rect(0,0,16,1,217);rect(3,3,9,1,244);
 }else if(tile===14){
  for(let i=0;i<16;i++)rect(0,i,16,1,[168,181,175,159,176][i%5]);
  rect(0,0,1,16,123);rect(1,0,1,16,219);rect(6,5,8,1,199);rect(2,11,5,1,150);
 }else{
  frame(0,0,16,16,204,100);rect(2,2,6,1,153);rect(8,13,6,1,127);pin(2,12);pin(12,2);
 }
}
function word(v){const b=Buffer.alloc(4);b.writeUInt32BE(v>>>0);return b}
function chunk(id,b){
 const raw=Buffer.concat([Buffer.from(id),b]);let n=-1;
 for(const x of raw){n^=x;for(let i=0;i<8;i++)n=(n>>>1)^((n&1)?0xedb88320:0)}
 return Buffer.concat([word(b.length),raw,word(~n)]);
}
const header=Buffer.concat([word(64),word(64),Buffer.from([8,2,0,0,0])]);
fs.writeFileSync('src/main/resources/assets/void_aperture/textures/models/tripod_panels.png',
 Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),chunk('IDAT',zlib.deflateSync(data)),chunk('IEND',Buffer.alloc(0))]));
