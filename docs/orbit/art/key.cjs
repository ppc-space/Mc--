// Split jaws, a violet release crystal and a striped insulated grip.
const sharp=require('sharp'),path=require('path'),fs=require('fs')
const root=path.resolve(__dirname,'../../../src/main/resources/assets/void_aperture')
const pixels=Buffer.alloc(32*32*4)
function put(x,y,c){pixels.writeUInt32BE(parseInt(c+'ff',16),4*(32*y+x))}
const d='110e20',k='30283f',m='716480',g='d9c8b4',h='fff1d7',v='8652bb',p='d79bff',w='fff3ff',a='e29242'
function bar(x,y,X,Y,r,c){
 const n=Math.max(Math.abs(X-x),Math.abs(Y-y),1)
 for(let i=0;i<=n;i++)for(let u=-r;u<=r;u++)for(let j=-r;j<=r;j++)
 put(Math.round(x+(X-x)*i/n)+u,Math.round(y+(Y-y)*i/n)+j,c)
}
function oct(x,y,r,c){
 for(let j=-r;j<=r;j++)for(let i=-r;i<=r;i++)if(Math.abs(i)+Math.abs(j)<=r*1.5)put(x+i,y+j,c)
}
bar(5,26,18,13,3,d);bar(5,26,18,13,2,k);bar(4,25,16,13,1,m)
for(let i=0;i<3;i++){let x=5+i*3,y=23-i*3;bar(x,y,x+3,y+3,0,i===0?a:v);put(x,y,p)}
oct(5,26,3,d);oct(5,26,2,g);oct(5,26,1,k);put(5,26,p)
for(let f of [false,true]){
 let line=(x,y,X,Y,r,c)=>f?bar(31-y,31-x,31-Y,31-X,r,c):bar(x,y,X,Y,r,c)
 line(16,13,16,8,2,d);line(16,8,21,3,2,d);line(21,3,23,3,2,d)
 line(16,13,16,8,1,m);line(16,8,21,3,1,g);line(21,3,23,3,1,g)
 line(15,8,21,2,0,h);line(16,10,20,6,0,v);line(19,7,21,5,0,p)
}
oct(18,13,6,d);oct(18,13,5,m);oct(18,13,4,k);oct(18,13,3,v)
bar(16,13,18,11,0,p);bar(18,11,20,13,0,p);oct(18,13,1,w)
bar(13,16,15,18,0,a)
fs.writeFileSync(root+'/models/item/anchor_key.json',JSON.stringify({parent:'minecraft:item/handheld',textures:{layer0:'void_aperture:item/anchor_key'}},null,2)+'\n')
sharp(pixels,{raw:{width:32,height:32,channels:4}}).png().toFile(root+'/textures/item/anchor_key.png').catch(e=>{console.error(e);process.exitCode=1})
