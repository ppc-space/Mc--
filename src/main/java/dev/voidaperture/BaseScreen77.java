package dev.voidaperture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** One server snapshot, opened from the anchor or any operational console. */
final class BaseScreen77 extends Screen {
    private static final int W=400,H=324,WHITE=0xffeef6ff,CYAN=0xff72ede0,SOFT=0xffacbfd6,
        GOLD=0xffffcd83,VIOLET=0xffc8afff;
    private static final String[] LEGACY={"工业基座","供能桁架","轨道接收塔"};
    private static final String[] MACHINES={"相位推演阵列","光谐振星轨","空间应力退火炉","锁光井","空腔黑洞"};
    private final Base77.Report data;
    private BaseScreen77(Base77.Report d){
        super(Component.literal("折光空腔 · "+(d.theme()==-2?"原接收塔":d.theme()<0?"工业基地":City79.THEME[d.theme()])));
        data=d;
    }
    static void show(Base77.Report d){
        var mc=Minecraft.getInstance();
        if(mc.player!=null&&mc.level!=null&&mc.level.dimension()==dev.voidaperture.hollow.HollowGate.KEY
                &&mc.screen==null)mc.setScreen(new BaseScreen77(d));
    }
    @Override public boolean isPauseScreen(){return false;}
    private void right(GuiGraphics g,String text,int x,int y,int color){
        g.drawString(font,text,x-font.width(text),y,color,false);
    }
    private void readout(GuiGraphics g,String name,String text,int y,int color){
        g.drawString(font,name,12,y,SOFT,false);
        var lines=font.split(Component.literal(text),W-85);
        for(int i=0;i<Math.min(2,lines.size());i++)g.drawString(font,lines.get(i),71,y+11*i,color,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        renderBackground(g);
        float scale=Math.min(1f,Math.min((width-6f)/W,(height-6f)/H));
        if(scale<=0)return;
        var pose=g.pose();
        pose.pushPose();
        try{
            pose.translate((width-W*scale)/2,(height-H*scale)/2,0);
            pose.scale(scale,scale,1);
            boolean city=data.theme()>=0,old=data.theme()==-2;
            g.fill(0,0,W,H,0xff0d1728);
            g.fill(0,0,W,2,CYAN);
            g.fill(0,2,W,27,0xff182b41);
            g.drawString(font,title,12,10,WHITE,false);
            right(g,(city?"城心 ":"锚点 ")+data.center().toShortString(),W-12,10,CYAN);
            String area="锚点保护 "+data.radius()+" 格   "+(city?"城防与工业 ":"设施范围 ")+data.reach()+" 格";
            g.drawString(font,area,12,34,SOFT,false);
            right(g,"基地节能 "+Industry79.saving(data.rank())+"%",W-12,34,CYAN);
            var phases=old?LEGACY:City79.NAME;
            int width=(W-20)/phases.length;
            for(int i=0;i<phases.length;i++){
                int x=10+i*width;
                boolean done=i<data.active();
                boolean partialBuild=i<data.completed()||data.printing()&&i==data.active();
                int accent=done?CYAN:partialBuild?GOLD:SOFT;
                g.fill(x+1,50,x+width-2,71,done?0xff16424a:partialBuild?0xff382c26:0xff202d43);
                g.fill(x+1,69,x+width-2,71,done||partialBuild?accent:0xff53667f);
                g.drawCenteredString(font,phases[i],x+width/2,55,accent);
            }
            readout(g,"运行 "+data.active()+"/"+phases.length,data.state(),78,
                data.printing()||data.completed()>data.active()?GOLD:WHITE);
            readout(g,"能源调度",data.enabled()?"开启 · "+data.energy():data.energy(),101,
                data.enabled()&&data.active()>=2?CYAN:SOFT);
            readout(g,"物流 / 秒",data.freight(),124,city&&data.active()>=3?CYAN:SOFT);
            readout(g,"轨道联动",data.relay(),147,data.online()?CYAN:SOFT);
            g.fill(10,170,W-10,171,0xff33475d);
            g.drawString(font,"已加载的设备",12,176,VIOLET,false);
            right(g,"运行 / 总数",229,176,SOFT);
            right(g,"当前加工消耗",W-12,176,SOFT);
            int total=0;
            int[] values=data.counts();
            for(int i=0;i<MACHINES.length;i++){
                int y=189+15*i;
                g.fill(10,y,W-10,y+14,i%2==0?0xff19283e:0xff122136);
                g.drawString(font,MACHINES[i],13,y+3,WHITE,false);
                int active=values[i*3+1];
                right(g,active+" / "+values[i*3],229,y+3,active>0?CYAN:SOFT);
                int use=values[i*3+2];
                total+=use;
                right(g,R2Device.le(use)+" LE/t",W-13,y+3,WHITE);
            }
            String info=city&&data.active()>=3?"非扫描制造 +"+(data.active()>=5?20:10)+"%":"同类基地取最高等级";
            g.drawString(font,info,12,270,SOFT,false);
            right(g,"合计 "+R2Device.le(total)+" LE/t",W-12,270,CYAN);
            g.fill(10,285,W-10,286,0xff33475d);
            g.drawString(font,city?"红石粉右击主控台切换供能 · 漏斗右击折距货栈切换物流":
                "使用物质蓝图右击空间锚预览施工",12,292,WHITE,false);
            g.drawString(font,"本次读数 · 重新打开总览刷新",12,308,SOFT,false);
            right(g,"ESC  关闭",W-12,308,WHITE);
        }finally{pose.popPose();}
    }
}
