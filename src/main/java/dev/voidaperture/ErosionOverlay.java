package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Display the server clock as received. Only the player's position relative to a field is interpolated locally. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT)
public final class ErosionOverlay {
    private ErosionOverlay(){}
    private static final BlockPos EXIT=new BlockPos(8,65,13);
    private static final String[] STAGES={"稳定","轻微折射","空间失稳","严重侵蚀","临界崩解"};
    private static final int[] TINT={0xff94e7bf,0xff8fddff,0xffffda82,0xffffa567,0xffff727c};
    private static final int SAFE=0xff68eee1, TEXT=0xffedf5ff, MUTED=0xffb3c6df;

    private static String clock(int seconds){
        int n=Math.max(0,seconds);
        return n/60+":"+(n%60<10?"0":"")+n%60;
    }
    private static String distance(double blocks){
        int tenths=(int)Math.round(Math.abs(blocks)*10);
        return tenths==0?"<0.1":tenths/10+"."+tenths%10;
    }
    private static String home(Player p){
        double x=EXIT.getX()+.5-p.getX(),z=EXIT.getZ()+.5-p.getZ();
        double yaw=Math.toDegrees(Math.atan2(-x,z))-p.getYRot();
        String arrow=x*x+z*z<1?"◎":String.valueOf("↑↗→↘↓↙←↖".charAt(Math.floorMod((int)Math.round(yaw/45),8)));
        return "暗淡碑  "+arrow+"  "+Math.round(Math.sqrt(EXIT.distToCenterSqr(p.position())))+" 格";
    }

    @SubscribeEvent public static void draw(RenderGuiEvent.Post event){
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(p==null||mc.level==null||mc.level.dimension()!=HollowGate.KEY||!p.isAlive()
                ||p.isCreative()||p.isSpectator()||mc.screen!=null||mc.options.hideGui
                ||mc.options.renderDebug||mc.isPaused())return;
        var s=ErosionSync.current();
        if(s==null)return;

        int stage=Mth.clamp(s.stage(),0,4);
        boolean area=(s.kind()==1||s.kind()==2||s.kind()==5)&&s.center()!=null&&s.radius()>0;
        double margin=area?s.radius()-Math.sqrt(s.center().distToCenterSqr(p.position())):0;
        boolean personal=s.kind()==3&&s.reserve()>0;
        boolean safe=s.kind()==4||personal||(area&&margin>=0);
        boolean warn=!safe&&s.seconds()<=30;
        int accent=safe?SAFE:TINT[stage];
        String title=STAGES[stage]+(safe?" · 暂停":warn?" · 立即返程":"");
        String timer=clock(s.seconds());
        String source=null;
        if(s.kind()==4)source="深层折光潮  "+clock(s.reserve());
        else if(personal)source="个人稳定器  "+clock(s.reserve());
        else if(area){
            String name=s.kind()==1?"空间锚":s.kind()==5?"空腔之眼":"空腔黑洞";
            source=name+" "+s.radius()+" 格  "+(safe?"距边界 ":"圈外 ")+distance(margin)+" 格";
        }
        String supply=area&&s.kind()==2?"设备储备  "+clock(s.reserve()):null;
        String target=s.seconds()<=90?home(p):null;
        int mask=s.modules()&7;
        int base=s.modules()>>3;
        String sector=base==0?null:"工业基地 "+Math.min(base,3)+"/3  "+(base==4?"轨道在线  ":"")+"节能 "+(base*5)+"%";
        String services=mask==0?null:"设施 32 格"+((mask&1)!=0?"  谐振":"")+((mask&2)!=0?"  退火":"")+((mask&4)!=0?"  导航":"");
        var eye=EyeSync.current();
        String ritual=eye==null?null:switch(eye.phase()){
            case 0->"空腔之眼 · 右击核心查看条件";
            case 1->"待校准 "+((eye.mask()&1)==0?"东 ":"")+((eye.mask()&2)==0?"西 ":"")+((eye.mask()&4)==0?"北 ":"")+clock(eye.seconds());
            case 2->"三镜共鸣 · 右击核心 "+clock(eye.seconds());
            case 3->"空腔之眼 · 已平息";
            default->null;
        };
        int rows=1+(sector==null?0:1)+(ritual==null?0:1)+(services==null?0:1)+(source==null?0:1)+(supply==null?0:1)+(target==null?0:1);
        var g=event.getGuiGraphics();
        var font=mc.font;
        int width=Math.max(108,font.width(title)+font.width(timer)+23);
        if(sector!=null)width=Math.max(width,font.width(sector)+14);
        if(ritual!=null)width=Math.max(width,font.width(ritual)+14);
        if(source!=null)width=Math.max(width,font.width(source)+14);
        if(supply!=null)width=Math.max(width,font.width(supply)+14);
        if(services!=null)width=Math.max(width,font.width(services)+14);
        if(target!=null)width=Math.max(width,font.width(target)+14);
        // Reserve y=6..39 for WarpRangeOverlay and leave the crosshair clear on small GUIs.
        int x=6,y=43,h=rows*12+11;
        float scale=Math.min(1f,(g.guiWidth()*.5f-12)/width);
        if(scale<=0)return;
        g.pose().pushPose();
        try{
            g.pose().translate(x,y,0);
            g.pose().scale(scale,scale,1);
            g.fill(0,0,width,h,warn?0xe8411725:0xd2121b2b);
            g.fill(0,0,2,h,accent);
            g.drawString(font,title,7,4,accent,false);
            g.drawString(font,timer,width-6-font.width(timer),4,warn?accent:TEXT,false);
            int end=7+Math.round((width-13)*Mth.clamp(s.seconds()/480f,0,1));
            g.fill(7,16,width-6,18,0xff38475c);
            if(end>7)g.fill(7,16,end,18,accent);
            int line=21;
            if(ritual!=null){g.drawString(font,ritual,7,line,0xffcebaff,false);line+=12;}
            if(source!=null){
                g.drawString(font,source,7,line,safe?SAFE:TINT[2],false);
                line+=12;
            }
            if(supply!=null){
                g.drawString(font,supply,7,line,s.reserve()<=30?TINT[3]:MUTED,false);
                line+=12;
            }
            if(services!=null){
                g.drawString(font,services,7,line,0xffcbb6ff,false);
                line+=12;
            }
            if(sector!=null){g.drawString(font,sector,7,line,SAFE,false);line+=12;}
            if(target!=null)g.drawString(font,target,7,line,warn?TINT[4]:TEXT,false);
        }finally{
            g.pose().popPose();
        }
    }
}
