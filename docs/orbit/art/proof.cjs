const fs=require('fs'),pw=require('playwright'),path=require('path');
const dir=path.resolve(__dirname,'../../../src/main/resources/assets/void_aperture/textures/block');
(async()=>{
let b=await pw.chromium.launch({channel:'chrome'}),p=await b.newPage();
const data={};for(let f of fs.readdirSync(dir))if(/^orbit_.*png$/.test(f))data[f.slice(6,-4)]='data:image/png;base64,'+fs.readFileSync(path.join(dir,f)).toString('base64');
let png=await p.evaluate(async data=>{
for(let k in data){let i=new Image();i.src=data[k];await i.decode();data[k]=i}
let c=document.createElement('canvas');c.width=2500;c.height=1440;let g=c.getContext('2d');g.imageSmoothingEnabled=false;
function rect(x,y,w,h,f){g.fillStyle=f;g.fillRect(x,y,w,h)}
function label(t,x,y,n,col='#efeaf9',b=500){g.fillStyle=col;g.font=b+' '+n+'px Bahnschrift,"Microsoft YaHei"';g.fillText(t,x,y)}
function cube(x,y,w,f,s,t){
 let a=w*.56,d=w-a,h=w*.61,k=.42;
 function face(key,u,v,m,n,X,Y,shade){g.save();g.transform(u/32,v/32,m/32,n/32,X,Y);g.drawImage(data[key],0,0,32,32);if(shade)rect(0,0,32.04,32.04,shade);g.restore()}
 face(t,a,a*k,-d,d*k,x+d,y,null);
 face(s,d,-d*k,0,h,x+a,y+w*k,'#08071c60');
 face(f,a,a*k,0,h,x,y+d*k,'#08071c14')
}
const colors=['#bdaeff','#66f0c4','#ce9bff','#ffcc75','#c2bbc7'];
rect(0,0,2500,1440,'#100f1b');label('VOID APERTURE     /     BLOCK STUDIES                                   01',80,87,30,colors[0]);
label('穹轨折向阵   /   结构方块',75,207,84,'#faf6ff',700);
label('32 × 32    PX     /     FORGE   1.20.1',1948,196,30,'#beb5d0');
let sets=[['穹轨控制器','core_shell','core_shell','core_cap','磁石定位 · 四侧可交互'],['穹轨打印核心','printer_shell','printer_shell','printer_cap','展开投影 · 逐格打印'],['折向透镜','lens_face','panel','panel','紫水晶镜面朝向阵心'],['分臂信标','beacon_out','panel','beacon_in','顶部锁样 · 朝外提取'],['阵内实相框架','silver_frame','silver_frame','silver_cap','黑曜石内衬 · 纵向拼接']];
sets.forEach(([name,f,s,t,desc],i)=>{
 let x=78+i*472;
 rect(x,279,452,753,'#1c1a2b');rect(x,279,452,4,colors[i]);
 label('0'+(i+1),x+28,343,30,colors[i]);cube(x+53,390,346,f,s,t);
 label(name,x+30,867,44,'#faf7ff',700);label(desc,x+30,935,29,'#c7bfd3')
});
label('操作面识别',80,1145,39,'#efeaf9',700);
label('信标按面交互',80,1208,29,'#b8aec8');
[['beacon_in','顶面  /  放入样本','绿色箭头向槽内汇聚'],['beacon_out','外侧  /  提取产物','金色箭头从槽中向外'],['lens_face','透镜  /  对准阵心','菱形切面指示聚焦面']].forEach(([f,a,d],i)=>{
 let x=500+i*670;g.drawImage(data[f],x,1110,192,192);label(a,x+226,1181,34);label(d,x+226,1245,27,'#b8aec8')
});
rect(78,1354,2340,2,'#39334a');label('虚空孔隙    /    资源贴图等轴测预览',80,1407,25,'#afa4c0');
return c.toDataURL().split(',')[1]},data);
await b.close();let f=Buffer.from(png,'base64');fs.writeFileSync(path.join(__dirname,'blocks.png'),f);
await require('sharp')(f).resize(1350).png().toFile('../../方块预览.png')
})().catch(e=>{console.log(e);process.exit(1)})
