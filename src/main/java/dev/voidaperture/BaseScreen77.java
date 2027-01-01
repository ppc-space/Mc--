package dev.voidaperture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Read-only local survey captured at the instant the oscilloscope touches a node. */
final class BaseScreen77 extends Screen {
    private static final int W=332,H=218,WHITE=0xffeef6ff,CYAN=0xff72ede0,SOFT=0xffacbfd6,
        GOLD=0xffffcd83,VIOLET=0xffc8afff;
    private static final String[] SECTIONS={"工业基座","供能桁架","轨道接收塔","轨道联动"};
    private static final String[] MACHINES={"相位推演阵列","光谐振星轨","空间应力退火炉"};
    private final Base77.Report data;
    private BaseScreen77(Base77.Report d){
        super(Component.literal("折光空腔 · 工业基地"));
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
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        renderBackground(g);
        float scale=Math.min(1f,Math.min((width-6f)/W,(height-6f)/H));
        if(scale<=0)return;
        var pose=g.pose();
        pose.pushPose();
        try{
            pose.translate((width-W*scale)/2,(height-H*scale)/2,0);
            pose.scale(scale,scale,1);
            g.fill(0,0,W,H,0xff0d1728);
            g.fill(0,0,W,2,CYAN);
            g.fill(0,2,W,27,0xff182b41);
            g.drawString(font,title,10,10,WHITE,false);
            right(g,data.at().toShortString(),W-10,10,CYAN);
            int rank=data.rank();
            g.drawString(font,"侵蚀保护 "+data.radius()+" 格   工业服务 32 格",10,34,SOFT,false);
            right(g,"本锚节能 "+rank*5+"%",W-10,34,CYAN);
            for(int i=0;i<4;i++){
                int x=10+i*79;
                boolean done=i<rank;
                g.fill(x,50,x+75,71,done?0xff16424a:0xff202d43);
                g.fill(x,69,x+75,71,done?CYAN:0xff53667f);
                g.drawCenteredString(font,SECTIONS[i],x+37,55,done?CYAN:SOFT);
            }
            String hint=data.flags()!=7?"设施 "+Integer.bitCount(data.flags())+"/3 · 空手右击锚查看修复材料":
                rank<3?"物质蓝图右击锚预览"+SECTIONS[rank]+"，潜行右击施工":"轨道 · "+data.relay();
            var lines=font.split(Component.literal(hint),W-20);
            for(int i=0;i<Math.min(2,lines.size());i++)g.drawString(font,lines.get(i),10,78+i*11,rank==4?CYAN:GOLD,false);
            g.drawString(font,"已加载的设备",10,105,VIOLET,false);
            right(g,"运行 / 总数",195,105,SOFT);
            right(g,"当前消耗",W-10,105,SOFT);
            int total=0;
            int[] values=data.counts();
            for(int i=0;i<3;i++){
                int y=119+17*i;
                g.fill(8,y,324,y+16,i%2==0?0xff19283e:0xff122136);
                g.drawString(font,MACHINES[i],12,y+4,WHITE,false);
                int active=values[i*3+1];
                right(g,active+" / "+values[i*3],195,y+4,active>0?CYAN:SOFT);
                int use=values[i*3+2];
                total+=use;
                right(g,R2Device.le(use)+" LE/t",W-12,y+4,WHITE);
            }
            g.drawString(font,"同类基地取最高等级",10,177,SOFT,false);
            right(g,"合计 "+R2Device.le(total)+" LE/t",W-10,177,CYAN);
            g.fill(10,192,W-10,193,0xff33475d);
            g.drawString(font,"本次读数 · 再次使用示波器刷新",10,200,SOFT,false);
            right(g,"ESC  关闭",W-10,200,WHITE);
        }finally{pose.popPose();}
    }
}
