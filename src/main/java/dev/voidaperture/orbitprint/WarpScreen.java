package dev.voidaperture.orbitprint;

import java.util.ArrayList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import static dev.voidaperture.orbitprint.WarpMenu.*;

/** Prism console. Hit regions are built from the same rectangles as the visible controls. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class WarpScreen extends AbstractContainerScreen<WarpMenu> {
    private static final int BG=0xff100d1b,CARD=0xff191728,LINE=0xff282c45,SLOT_BG=0xff07080e,
        EDGE=0xff2e3350,CYAN=0xff22d3ee,VIOLET=0xffa78bfa,PINK=0xfff472b6,TEXT=0xffedeaff,MUTE=0xffa29fbd;
    private static final String[] STATES={"备料中","可折跃","已部署","已封存","折跃中","已冻结"};
    private static final String[] PHASES={"待机","已锁定","建造中","驻留","退出","瞄准","投影中"};
    private static final String[] NOTICES={"普通材料可分批提交","已提交","无可交材料","背包已满","需工业模式","已撤回"};
    private static final String[] FACES={"北","东","南","西"};
    private record Hit(int x,int y,int w,int h,Runnable action){
        boolean has(double a,double b){return a>=x&&b>=y&&a<x+w&&b<y+h;}
    }
    private final ArrayList<Hit> hits=new ArrayList<>();
    private int mx,my,page,selection=-1,rank;
    private long mask;
    private boolean station,creative,busy,catalog;
    private String tip;
    private WarpDiagram diagram;
    WarpScreen(WarpMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=320;imageHeight=236;}
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->MenuScreens.register(WarpMenu.prismType,WarpScreen::new));
    }
    private int v(int i){return menu.value(i);}
    private int number(int i){return v(i)|(v(i+1)<<15);}
    private String coords(int i){return number(i)+"  "+number(i+2)+"  "+number(i+4);}
    private void send(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    private boolean overModel(double x,double y){
        return !catalog&&page==0&&v(PAGE)==0&&diagram!=null&&x>=leftPos+70&&x<leftPos+190&&y>=topPos+36&&y<topPos+114;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(button==0&&diagram!=null&&diagram.drag(x,y,dx,dy))return true;
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        if(button==0&&diagram!=null&&diagram.release(x,y))return true;
        return super.mouseReleased(x,y,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double amount){
        if(overModel(x,y)){diagram.zoom(amount);return true;}
        if(!catalog&&!busy&&amount!=0&&page==v(PAGE)){
            int dx=(int)x-leftPos,dy=(int)y-topPos;
            if(page==0&&dx>=70&&dx<190&&dy>=115&&dy<132){
                selection=Math.floorMod((selection<0?v(KIND):selection)+(amount>0?-1:1),WarpKind.values().length);
                return true;
            }
            if(page==1&&dx>=201&&dx<314&&dy>=35&&dy<52){
                if(amount>0?v(SLOT)>0:v(SLOT)<WarpBook.MAX_SLOT)send(amount>0?4:5);
                return true;
            }
        }
        return super.mouseScrolled(x,y,amount);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(overModel(x,y)&&menu.getCarried().isEmpty()&&(button==0||button==1)){
            if(button==0)diagram.press(x,y);else diagram.reset();
            return true;
        }
        if(button==0&&page==v(PAGE))for(var hit:hits)if(hit.has(x-leftPos,y-topPos)){
            if(hit.action!=null){
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK,1f));
                hit.action.run();
            }
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    private void panel(GuiGraphics g,int x,int y,int w,int h,int border,int fill){
        g.fill(x+1,y,x+w-1,y+h,border);g.fill(x,y+1,x+w,y+h-1,border);
        g.fill(x+1,y+1,x+w-1,y+h-1,fill);
    }
    private void text(GuiGraphics g,String s,int x,int y,int width,int color){
        if(s.isEmpty())return;
        float scale=Math.min(1f,width/(float)font.width(s));
        g.pose().pushPose();g.pose().translate(x,y+(1-scale)*4,0);g.pose().scale(scale,scale,1);
        g.drawString(font,s,0,0,color,false);g.pose().popPose();
    }
    private void button(GuiGraphics g,int x,int y,int w,String label,int color,Runnable action){
        Hit hit=new Hit(x,y,w,17,action);hits.add(hit);
        boolean hot=hit.has(mx,my)&&action!=null;
        panel(g,x,y,w,17,hot?CYAN:action==null?LINE:color,hot?0xff233852:action==null?BG:CARD);
        text(g,label,x+Math.max(3,(w-font.width(label))/2),y+4,w-6,action==null?0xff706c85:hot?TEXT:color);
    }
    private void order(){
        if(page==2)send(10);
        send(WarpKind.fromIndex(selection<0?v(KIND):selection).action());
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){
        renderBackground(g);super.render(g,x,y,t);
        renderTooltip(g,x,y);
        if(tip!=null&&menu.getCarried().isEmpty())g.renderTooltip(font,Component.literal(tip),x,y);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){}
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        hits.clear();tip=null;mx=x-leftPos;my=y-topPos;
        page=v(PAGE);station=v(UPGRADE)!=0;creative=v(PREVIEW)!=0;
        if(page!=0){selection=-1;catalog=false;}
        mask=v(LOW)|((long)v(HIGH)<<12);
        for(int i=0;i<3;i++)mask|=(long)v(EXT+i)<<(24+i*12);
        rank=Math.min(v(RANK),WarpUpgrade.complete(WarpUpgrade.PRISM,mask));
        busy=v(LIFT)!=0||switch(WarpPreview.Stage.values()[v(PHASE)]){
            case AIM,IN,OUT,PROJECT->true;default->false;};
        g.pose().pushPose();g.pose().translate(leftPos,topPos,0);
        panel(g,0,0,320,236,LINE,BG);
        g.fill(7,0,59,2,CYAN);g.fill(61,0,76,2,VIOLET);
        text(g,station?"折跃站":"链接站",8,7,38,TEXT);
        panel(g,48,4,46,15,0xff704ec3,0xff291d44);
        text(g,"RANK "+(station?v(RANK):"-"),52,7,38,VIOLET);
        text(g,"STATE  "+STATES[v(STATE)],101,7,78,TEXT);
        text(g,"PHASE  "+PHASES[v(PHASE)],181,7,75,MUTE);
        boolean linked=station?v(LINK)>0:v(PAIR)==2;
        text(g,linked?"LINK  ON":"LINK  OFF",260,7,54,linked?CYAN:PINK);
        text(g,"折能  "+v(POWER)+" / 4800",8,22,121,MUTE);
        g.fill(134,24,313,29,SLOT_BG);
        int power=179*v(POWER)/4800;
        for(int i=0;i<power;i++){
            float p=i/178f;
            g.fill(134+i,24,135+i,29,0xff000000|((int)(139-105*p)<<16)|((int)(92+119*p)<<8)|(int)(246-8*p));
        }
        String[] labels={station?"选址与瞄准":"机型选择","工单与部署","站点升阶施工"};
        for(int i=0;i<3;i++){
            int yy=36+i*39;
            Runnable act=switch(i){case 0->()->send(10);case 1->busy?null:this::order;default->station?()->send(11):null;};
            Hit hit=new Hit(6,yy,60,36,page==i?null:act);hits.add(hit);
            boolean hot=act!=null&&hit.has(mx,my);
            panel(g,6,yy,60,36,hot?CYAN:page==i?VIOLET:LINE,page==i?0xff2b2050:CARD);
            text(g,"0"+(i+1),11,yy+5,40,page==i?CYAN:MUTE);
            text(g,labels[i],10,yy+20,52,act==null?MUTE:TEXT);
            if(page==i)g.fill(6,yy+4,8,yy+32,CYAN);
        }
        WarpKind kind=WarpKind.fromIndex(selection<0?v(KIND):selection);
        if(busy)catalog=false;
        if(catalog)catalog(g,kind);
        else if(page==0)target(g,kind);
        else if(page==1)bill(g,kind);
        else lift(g);
        inventory(g,kind);
        g.pose().popPose();
    }
    private void catalog(GuiGraphics g,WarpKind current){
        text(g,"选机型进工单 · Shift 仅预览",72,39,158,TEXT);
        button(g,260,35,54,"返回",MUTE,()->catalog=false);
        for(var kind:WarpKind.values()){
            int i=kind.ordinal(),x=70+i%3*82,y=54+i/3*20;
            button(g,x,y,80,(local(kind)?"本地":kind.hollowOnly()?"空腔":kind.tier()+" ")+kind.title,kind==current?CYAN:kind.device==null?VIOLET:TEXT,
                ()->{selection=kind.ordinal();catalog=false;if(!hasShiftDown())order();});
            if(mx>=x&&mx<x+80&&my>=y&&my<y+17)
                tip=kind.title+(local(kind)?" · 核心 ×1 + 隙铁块 ×4 + 临时信标 ×1":kind.hollowOnly()?" · 仅限折光空腔":(" · "+kind.blocks+" 格 · "+kind.cost+" 折能"+(kind.device==null?"":" · 本机 ×1 + 隙铁块 ×4")));
        }
    }
    private boolean local(WarpKind k){return HollowAssembly.local(minecraft.level,k);}
    private void target(GuiGraphics g,WarpKind k){
        if(diagram==null||diagram.kind!=k){diagram=new WarpDiagram(k);}
        panel(g,70,36,120,78,LINE,SLOT_BG);
        for(int i=0;i<9;i++)g.fill(78+13*i,38,79+13*i,112,0xff141a2d);
        for(int i=0;i<6;i++)g.fill(72,43+13*i,188,44+13*i,0xff141a2d);
        diagram.render(g,leftPos,topPos,v(HEADING));
        g.pose().pushPose();g.pose().translate(0,0,300);
        text(g,diagram.layer<0?"3D":"Y"+diagram.layer,75,40,28,CYAN);
        text(g,"拖动旋转",145,101,41,MUTE);
        g.pose().popPose();
        if(!diagram.dragging()&&mx>=70&&mx<190&&my>=36&&my<114)tip="左拖旋转 · 滚轮缩放 · 单击逐层 · 右键复位";
        int count=WarpKind.values().length;
        button(g,70,115,17,"<",VIOLET,busy?null:()->selection=(k.ordinal()+count-1)%count);
        button(g,88,115,84,"目录 "+k.title,VIOLET,busy?null:()->catalog=true);
        button(g,173,115,17,">",VIOLET,busy?null:()->selection=(k.ordinal()+1)%count);
        if(mx>=70&&mx<190&&my>=115&&my<132)tip="机型 "+(k.ordinal()+1)+" / "+count+" · 滚轮切换，点击展开目录";
        button(g,70,134,120,"朝向  "+FACES[v(HEADING)],CYAN,station&&!busy?()->send(8):null);
        panel(g,194,36,120,76,LINE,CARD);
        if(station){
            text(g,"TX   目标坐标",200,42,108,CYAN);
            text(g,v(PHASE)==0?"尚未锁定":coords(TX),200,55,109,TEXT);
            text(g,"SX   站点坐标",200,73,108,VIOLET);
            text(g,coords(SX),200,86,109,TEXT);
            text(g,local(k)?"本地施工 · 临时信标":k.hollowOnly()?"仅限折光空腔":"需 "+k.tier()+" 阶  /  "+k.cost+" 折能",200,99,108,MUTE);
            button(g,194,115,120,"自由选址",VIOLET,!busy&&(local(k)||!k.hollowOnly()&&(creative||rank>0))?()->{order();send(17);}:null);
        }else{
            text(g,"LINK   配对",200,43,106,CYAN);
            text(g,switch(v(PAIR)){case 1->"可绑定";case 2->"已绑定";case 3->"站点忙碌";default->"请先右击折跃站";},200,61,108,TEXT);
            text(g,local(k)?"折跃站本地施工":k.hollowOnly()?"仅限折光空腔":k.blocks+" 格  /  "+k.cost+" 折能",200,88,108,MUTE);
            button(g,194,115,120,"绑定折跃站",VIOLET,v(PAIR)==1?()->send(19):null);
        }
        button(g,194,134,120,"进入工单  >",CYAN,busy?null:this::order);
    }
    private void bill(GuiGraphics g,WarpKind k){
        if(k.hollowOnly()||local(k)){
            text(g,k.title+" · 折光空腔施工",74,42,219,TEXT);
            text(g,!local(k)?"请在折光空腔放置折跃站。":!station?"请在折跃站本地建造，无需链接站交料。":
                creative?"创造模式免材料":"背包材料 · 对应核心 ×1   隙铁块 ×4   临时信标 ×1",74,67,236,CYAN);
            text(g,"核心上方留空 · 本地施工不消耗折能，建成后手动拆卸",74,90,236,MUTE);
            if(station&&local(k)){
                button(g,70,133,58,"选址",VIOLET,!busy?()->send(17):null);
                button(g,131,133,58,"转向 "+FACES[v(HEADING)],VIOLET,!busy?()->send(8):null);
                button(g,192,133,58,"收起投影",PINK,!busy&&v(PHASE)!=0?()->send(9):null);
                button(g,253,133,61,"本地建造",CYAN,!busy&&v(PHASE)==WarpPreview.Stage.PLAN.ordinal()&&v(OUTSIDE)==0?()->send(18):null);
            }
            return;
        }
        int state=v(STATE),cost=state==3?k.move:k.cost;
        text(g,k.title,72,40,64,TEXT);
        text(g,"已交 / 需求",138,40,57,MUTE);
        button(g,201,35,20,"-",VIOLET,!busy&&v(SLOT)>0?()->send(4):null);
        text(g,"#"+(v(SLOT)+1),228,40,55,CYAN);
        button(g,294,35,20,"+",VIOLET,!busy&&v(SLOT)<WarpBook.MAX_SLOT?()->send(5):null);
        boolean any=false;
        for(int i=0;i<WarpOrder.BILL.size();i++){
            int x=70+i%4*61,y=53+i/4*19,need=k.required(i),held=v(i);
            any|=held>0;
            boolean hover=mx>=x&&mx<x+60&&my>=y&&my<y+18;
            panel(g,x,y,60,18,hover?CYAN:LINE,need==0?BG:CARD);
            if(need==0)continue;
            var item=WarpMenu.item(k,i);
            if(item!=null)g.renderItem(new ItemStack(item),x+1,y+1);
            text(g,held+"/"+need,x+18,y+5,40,held>=need?CYAN:held+v(FOUND+i)>=need?VIOLET:TEXT);
            if(hover)tip=k.ingredient(i).name()+"   背包 "+v(FOUND+i)+"   已交 "+held+" / "+need;
        }
        if(station){
            boolean ready=v(PHASE)==WarpPreview.Stage.PLAN.ordinal()&&v(OUTSIDE)==0&&!busy&&
                (creative||v(INDUSTRY)!=0&&rank>=k.tier()&&v(LINK)!=0&&(state==1||state==3)&&v(POWER)>=cost);
            button(g,70,133,58,"选址",VIOLET,!busy&&(creative||rank>0)?()->send(17):null);
            button(g,131,133,58,"转向 "+FACES[v(HEADING)],VIOLET,!busy?()->send(8):null);
            button(g,192,133,58,"收起投影",PINK,!busy&&v(PHASE)!=0?()->send(9):null);
            button(g,253,133,61,creative?"折跃建造":"确认部署",CYAN,ready?()->send(18):null);
        }else{
            button(g,70,133,120,"提交所需材料",CYAN,!creative&&state==0&&v(INDUSTRY)!=0?()->send(0):null);
            button(g,194,133,120,"撤回全部材料",PINK,!creative&&state<2&&any?()->send(1):null);
        }
    }
    private void lift(GuiGraphics g){
        int[] need=new int[6],total=new int[6],installed=new int[6];
        for(int i=0;i<WarpUpgrade.PRISM.size();i++){
            var c=WarpUpgrade.PRISM.get(i);
            total[c.part()]++;
            if((mask&(1L<<i))!=0)installed[c.part()]++;
            else if(c.tier()==rank+1)need[c.part()]++;
        }
        int missing=0;
        for(int i=0;i<6;i++){
            int x=70+i%2*123,y=36+i/2*31,bag=v(PART_COUNT+i);
            int gap=Math.max(0,need[i]-bag);missing+=gap;
            int col=gap>0&&!creative?PINK:need[i]>0?CYAN:VIOLET;
            panel(g,x,y,121,29,need[i]>0?col:LINE,CARD);
            g.renderItem(new ItemStack(WarpPart.BLOCKS[i]),x+3,y+5);
            text(g,WarpUpgrade.NAMES[i],x+22,y+4,59,TEXT);
            text(g,installed[i]+"/"+total[i],x+84,y+4,34,col);
            text(g,"背包 "+bag+"   本阶需 "+need[i],x+22,y+15,95,MUTE);
            g.fill(x+2,y+26,x+2+117*installed[i]/total[i],y+28,col);
        }
        text(g,"LIFT "+(v(LIFT)>0?v(LIFT)+" 施工中":rank==5?"完成":(rank+1)+" / 5"),72,137,77,CYAN);
        text(g,creative?"创造":missing>0?"缺 "+missing+" 件":"已备齐",151,137,47,missing>0&&!creative?PINK:MUTE);
        int next=20+rank;
        button(g,200,133,114,rank==5?"已满阶":rank<v(RANK)?"修复第 "+(rank+1)+" 阶":"投入施工",CYAN,
            rank<5&&!busy&&v(PHASE)<=1?()->send(next):null);
    }
    private void inventory(GuiGraphics g,WarpKind k){
        for(var slot:menu.slots){
            int x=slot.x,y=slot.y;
            boolean hover=mx>=x-1&&mx<x+17&&my>=y-1&&my<y+17;
            g.fill(x-1,y-1,x+17,y+17,hover?CYAN:EDGE);g.fill(x,y,x+16,y+16,SLOT_BG);
        }
        text(g,"INVENTORY",8,162,64,VIOLET);
        text(g,creative?"创造模式":"生存模式",8,177,63,MUTE);
        text(g,"HOTBAR",8,218,63,CYAN);
        if(station){
            int out=v(OUTSIDE);
            text(g,"OUTSIDE "+out,246,160,68,out>0?PINK:CYAN);
            text(g,out>0?"超出覆盖范围":"范围内",246,174,68,out>0?PINK:MUTE);
            text(g,"生效 "+rank+" 阶",246,188,68,TEXT);
            text(g,local(k)?"本地施工":k.hollowOnly()?"仅限空腔":(v(STATE)==3?k.move:k.cost)+" 折能",246,201,68,VIOLET);
            boolean shown=WarpRangeOverlay.showing(new BlockPos(number(SX),number(SX+2),number(SX+4)));
            button(g,245,214,69,shown?"隐藏范围":"显示范围",CYAN,()->send(7));
            if(page==1&&!local(k)&&!k.hollowOnly())text(g,creative?"免交材料":v(LINK)==0?"尚未绑定":"链接站交料",8,192,66,PINK);
        }else{
            text(g,"SUPPLY",246,161,65,CYAN);
            text(g,NOTICES[v(NOTICE)],246,179,68,PINK);
            text(g,v(INDUSTRY)==0?"工业模式关闭":"工业模式开启",246,200,68,MUTE);
        }
    }
}
