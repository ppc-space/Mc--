package dev.voidaperture.orbitprint;

import dev.voidaperture.ConsolePalette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import static dev.voidaperture.orbitprint.WarpMenu.*;

@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class ClassicWarpScreen extends AbstractContainerScreen<WarpMenu> {
    private static final String[] STATES={"备料中","可折跃","已部署","已封存","折跃中","已冻结"};
    private static final String[] MESSAGES={"只收背包中的普通材料，可分批提交","已提交背包内所需原料","背包中没有可提交的缺料","背包空间不足，原料未动","需启用工业模式才能提交","原料已全部撤回"};
    ClassicWarpScreen(WarpMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=296;imageHeight=228;}
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->MenuScreens.register(WarpMenu.type,ClassicWarpScreen::new));
    }
    private void send(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    private final Button[] actions=new Button[20],tabs=new Button[4];
    private int filter,layer=-1;
    private WarpDiagram diagram;
    private Button details,lower,upper,overview;
    private Button local(String title,int x,int y,int width,Runnable onClick){
        return addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(title),b->onClick.run())
            .bounds(leftPos+x,topPos+y,width,20).build());
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0&&menu.value(PAGE)==1&&x>=leftPos+52&&x<leftPos+151&&y>=topPos+3&&y<topPos+24){
            details.onPress();return true;
        }
        if(button==0&&menu.value(PAGE)==0&&x>=leftPos+7&&x<leftPos+289){
            int row=0;
            for(int i=0;i<5;i++)if(matches(i)){
                int top=topPos+56+28*row++;
                if(y>=top&&y<top+24){
                    if(actions[12+i].active)send(12+i);
                    return true;
                }
            }
        }
        return super.mouseClicked(x,y,button);
    }
    private static final String[] TYPES={"全部","物流","实验","生产"};
    private static final int[] GROUP={1,1,2,2,3};
    private static final String[] ICONS={"warehouse_controller","relay_controller","critical_ring_controller","singularity_core","orbit_printer_core"};
    private void button(int id,String label,int x,int y,int width){
        actions[id]=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(label),b->send(id==6?20+activeRank():id))
            .bounds(leftPos+x,topPos+y,width,20).build());
    }
    private net.minecraft.core.BlockPos stationPos(){
        return new net.minecraft.core.BlockPos(number(SX),number(SX+2),number(SX+4));
    }
    private int mask(){return menu.value(LOW)|(menu.value(HIGH)<<12);}
    @Override protected void init(){
        super.init();
        details=local("结构详情",203,159,83,()->{
            diagram=diagram==null?new WarpDiagram(WarpKind.fromIndex(menu.value(KIND))):null;
            layer=-1;
        });
        lower=local("下层",10,198,62,()->layer--);
        overview=local("整机",76,198,62,()->layer=-1);
        upper=local("上层",142,198,62,()->layer++);
        button(19,"绑定折跃站",181,3,108);
        button(0,"提交所需原料",10,198,134);
        button(1,"撤回全部原料",152,198,134);
        button(4,"-",154,3,20);button(5,"+",215,3,20);
        button(6,"升级",10,198,276);
        actions[7]=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("显示范围"),
            b->send(7)).bounds(leftPos+171,topPos+3,64,20).build());
        actions[7].setTooltip(net.minecraft.client.gui.components.Tooltip.create(
            Component.literal("附近玩家同步可见。青色为主站，紫色为水晶扩展。手持水晶查看安装距离。")));
        button(8,"朝向",10,164,134);button(9,"收起投影",152,164,134);
        button(10,"目录",6,3,43);button(11,"升级",242,3,48);
        for(int i=0;i<5;i++)button(12+i,"选择",237,58+i*28,49);
        button(17,"自由选址",10,197,134);button(18,"确认建造",152,197,134);
        for(int id:new int[]{0,6,17,18})((dev.voidaperture.DaylightButton)actions[id]).primary();
        for(int i=0;i<4;i++){
            int tab=i;
            tabs[i]=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(TYPES[i]),b->filter=tab)
                .bounds(leftPos+8+71*i,topPos+31,67,20).build());
        }
    }
    private boolean matches(int i){return filter==0||GROUP[i]==filter;}
    private int activeRank(){return Math.min(menu.value(RANK),WarpUpgrade.complete(mask()));}
    @Override public void render(GuiGraphics g,int x,int y,float t){
        int state=menu.value(STATE),rank=menu.value(RANK),page=menu.value(PAGE);
        boolean station=menu.value(UPGRADE)!=0,creative=menu.value(PREVIEW)!=0;
        if(page!=1||diagram!=null&&diagram.kind.ordinal()!=menu.value(KIND))diagram=null;
        boolean showing=diagram!=null;
        lower.visible=upper.visible=overview.visible=showing;
        lower.active=layer>0;
        upper.active=showing&&layer<diagram.kind.height-1;
        upper.setMessage(Component.literal(layer<0?"逐层查看":"上层"));
        overview.active=layer>=0;
        details.visible=page==1;
        details.setX(leftPos+(showing?210:station?133:203));
        details.setY(topPos+(showing?198:station?134:158));
        details.setMessage(Component.literal(!showing?"结构详情":station?"返回选址":"返回备料"));
        for(var b:actions)if(b!=null)b.visible=false;
        for(int i=0;i<tabs.length;i++){tabs[i].visible=page==0;tabs[i].active=true;
            ((dev.voidaperture.DaylightButton)tabs[i]).selected(i==filter);}
        if(station){
            boolean shown=WarpRangeOverlay.showing(stationPos());
            var range=(dev.voidaperture.DaylightButton)actions[7];
            range.visible=!showing;
            range.setX(leftPos+(page==0?171:222));
            range.setY(topPos+(page==1?134:3));
            range.selected(shown);
            range.setMessage(Component.literal(shown?"隐藏范围":"显示范围"));
        }
        actions[10].visible=page!=0;
        actions[11].visible=station&&page!=2&&!showing;
        if(page==0&&!station){
            int pair=menu.value(PAIR);
            actions[19].visible=true;actions[19].active=pair==1;
            actions[19].setMessage(Component.literal(switch(pair){
                case 1->"绑定所选折跃站";case 2->"折跃站已绑定";case 3->"折跃站忙碌中";default->"先右击折跃站";}));
        }
        if(page==0){
            int row=0;
            for(int i=0;i<5;i++)if(matches(i)){
                var b=actions[12+i];b.visible=true;b.setY(topPos+58+row++*28);
                b.setMessage(Component.literal(station?"选择":"备料"));
            }
        }else if(page==2){
            actions[6].visible=true;var phase=WarpPreview.Stage.values()[menu.value(PHASE)];
            boolean waiting=menu.value(LIFT)!=0||phase!=WarpPreview.Stage.OFF&&phase!=WarpPreview.Stage.PLAN;
            actions[6].active=activeRank()<5&&!waiting;
            actions[6].setMessage(Component.literal(waiting?"折跃站运行中":activeRank()<rank?"自动修复第 "+(activeRank()+1)+" 层":rank==5?"已达最高级":"自动升级至 "+(rank+1)+" 级"));
        }else{
            actions[4].visible=actions[5].visible=true;
            actions[4].active=menu.value(SLOT)>0;actions[5].active=menu.value(SLOT)<WarpBook.MAX_SLOT;
            if(!showing&&station){
                var phase=WarpPreview.Stage.values()[menu.value(PHASE)];
                boolean busy=menu.value(LIFT)!=0||phase==WarpPreview.Stage.PROJECT||phase==WarpPreview.Stage.IN||phase==WarpPreview.Stage.OUT;
                for(int i:new int[]{8,9,17,18}){actions[i].visible=true;actions[i].active=!busy;}
                String face=switch(menu.value(HEADING)){case 1->"东";case 2->"南";case 3->"西";default->"北";};
                actions[8].setMessage(Component.literal("旋转 · 朝"+face));
                actions[9].active=!busy&&phase!=WarpPreview.Stage.OFF;
                actions[17].active=!busy&&(creative||activeRank()>0);
                actions[17].setMessage(Component.literal(phase==WarpPreview.Stage.PLAN?"重新选址":"自由选址"));
                actions[18].setMessage(Component.literal(creative?"直接建造":"确认建造"));
                actions[18].active=phase==WarpPreview.Stage.PLAN&&menu.value(OUTSIDE)==0&&(creative||
                    menu.value(INDUSTRY)!=0&&activeRank()>=menu.value(KIND)+1&&menu.value(LINK)!=0&&(state==1||state==3)&&menu.value(POWER)>=cost());
            }else if(!showing){
                boolean has=false;for(int i=0;i<16;i++)has|=menu.value(i)>0;
                actions[0].visible=actions[1].visible=true;
                actions[0].active=!creative&&state==0&&menu.value(INDUSTRY)!=0;actions[1].active=!creative&&state<2&&has;
            }
        }
        if(station){
            boolean busy=menu.value(LIFT)!=0||switch(WarpPreview.Stage.values()[menu.value(PHASE)]){
                case IN,OUT,PROJECT,AIM->true;default->false;
            };
            for(int i=12;i<=16;i++)actions[i].active=!busy;
            if(busy)for(int i:new int[]{4,5,6,8,9,17,18})actions[i].active=false;
        }
        renderBackground(g);super.render(g,x,y,t);
        if(page==2){
            int layer=Math.min(5,activeRank()+1);
            if(actions[6].isHovered()&&menu.value(PREVIEW)==0&&activeRank()<5){
                var missing=new java.util.StringJoiner("、");
                for(int i=layer==1?0:layer;i<=(layer==1?1:layer);i++){
                    int gap=-menu.value(PART_COUNT+i);
                    for(int j=0;j<WarpUpgrade.PLAN.size();j++)
                        if(WarpUpgrade.PLAN.get(j).part()==i&&(mask()&(1<<j))==0)gap++;
                    if(gap>0)missing.add(WarpUpgrade.NAMES[i]+" ×"+gap);
                }
                g.renderTooltip(font,Component.literal(missing.length()>0?"还缺 "+missing:"材料齐备 · 请留出展开空间"),x,y);
            }
            if(layer==1&&x-leftPos>=49&&x-leftPos<79&&y-topPos>=86&&y-topPos<116)
                g.renderTooltip(font,new ItemStack(WarpPreview.DEVICES[0]),x,y);
            for(var c:WarpUpgrade.PLAN){
                int dx=x-leftPos-GRID_X-CELL*(c.x()+1),dy=y-topPos-GRID_Y-CELL*(c.z()+1);
                if(layer==c.tier()&&dx>=0&&dx<30&&dy>=0&&dy<30){
                    g.renderTooltip(font,new ItemStack(c.block()),x,y);
                    break;
                }
            }
        }
    }
    private int cost(){
        var kind=WarpKind.fromIndex(menu.value(KIND));return menu.value(STATE)==3?kind.move:kind.cost;
    }
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        int l=leftPos,h=topPos;
        g.fill(l,h,l+imageWidth,h+imageHeight,ConsolePalette.EDGE);
        g.fill(l+1,h+1,l+imageWidth-1,h+imageHeight-1,PAPER);
        g.fill(l+1,h+1,l+imageWidth-1,h+26,ConsolePalette.HEADER);
        if(menu.value(PAGE)==2)g.fill(l+1,h+25,l+295,h+26,ConsolePalette.ACCENT);
        if(menu.value(PAGE)==1&&menu.value(UPGRADE)==0&&diagram==null)
            for(int i=0;i<8;i+=2)g.fill(l+6,h+29+i*16,l+290,h+45+i*16,ConsolePalette.CARD);
    }
    private void icon(GuiGraphics g,int i,int x,int y){
        var item=net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(OrbitPrint.id(ICONS[i]));
        if(item!=null)g.renderItem(new ItemStack(item),x,y);
    }
    private void catalog(GuiGraphics g,boolean station){
        g.drawString(font,station?"折跃站  /  机型目录":"链接站  /  机型目录",10,10,ConsolePalette.TEXT,false);
        if(station)g.drawString(font,"生效 "+activeRank()+" 级",107,10,MINT,false);
        int row=0;
        for(var k:WarpKind.values()){
            int i=k.ordinal();if(!matches(i))continue;
            int y=56+28*row++;
            boolean locked=station&&activeRank()<k.tier()&&menu.value(PREVIEW)==0;
            g.fill(7,y,235,y+24,i==menu.value(KIND)?ConsolePalette.HIGHLIGHT:ConsolePalette.CARD);
            g.fill(7,y,9,y+24,locked?ALERT:MINT);icon(g,i,13,y+4);
            g.drawString(font,k.title,35,y+8,SOFT,false);
            g.drawString(font,k.tier()+"级"+(locked?"锁定":""),105,y+8,locked?ALERT:MINT,false);
            g.drawString(font,k.cost+" 折能",171,y+8,SOFT,false);
        }
        g.drawString(font,station?(activeRank()==0&&menu.value(PREVIEW)==0?"点击升级，自动从背包取用构件。":"先选机型，再用准星定位。锁定机型可预览。"):"点击机型备料 · 点击备料页机型名称查看结构",10,207,SOFT,false);
    }
    private int number(int at){return menu.value(at)|(menu.value(at+1)<<15);}
    private void location(GuiGraphics g,WarpKind k){
        var phase=WarpPreview.Stage.values()[menu.value(PHASE)];
        boolean locked=phase==WarpPreview.Stage.PLAN;
        boolean creative=menu.value(PREVIEW)!=0;
        int state=menu.value(STATE);
        g.fill(8,33,288,63,ConsolePalette.HEADER);icon(g,k.ordinal(),14,40);
        g.drawString(font,k.blocks+" 格  /  高 "+k.height+" 格",38,44,SOFT,false);
        g.drawString(font,creative?"创造建造":"生效 "+activeRank()+" 级",214,44,MINT,false);
        g.drawString(font,"地基中心   "+(phase==WarpPreview.Stage.OFF?"尚未选址":number(TX)+"   "+number(TX+2)+"   "+number(TX+4)),12,72,SOFT,false);
        g.drawString(font,menu.value(LINK)==0?"链接站   未绑定":"链接站   "+STATES[state]+"    折能 "+menu.value(POWER)+" / "+cost(),12,91,SOFT,false);
        String tip=phase==WarpPreview.Stage.PROJECT?"正在投射，无实体和消耗":phase==WarpPreview.Stage.STILL?"旧投影，可收起投影":
            !creative&&menu.value(INDUSTRY)==0?"此世界未启用工业模式，暂不能建造":!creative&&activeRank()==0?"点击右上角升级，自动展开一级折跃站":!locked?"点击自由选址，瞄准地面右击锁定":menu.value(OUTSIDE)>0?"越界 "+menu.value(OUTSIDE)+" 格，请补水晶或重新选址":
            creative?"投影已锁定，可直接建造":activeRank()<k.tier()?"需要 "+k.tier()+" 级折跃站，请查看升级页":
            menu.value(LINK)==0?"潜行空手右击链接站绑定":state!=1&&state!=3?"请在链接站核对该编号的订单和材料":
            menu.value(POWER)<cost()?"相邻蓄能设备的折能不足":"投影已锁定，确认后将进行实体建造";
        g.drawString(font,tip,12,114,menu.value(OUTSIDE)>0?ALERT:ConsolePalette.BLUE,false);
        g.drawString(font,"亮框中心 · 红色越界",12,139,MINT,false);
    }
    private static final int MINT=ConsolePalette.CYAN,SOFT=ConsolePalette.MUTED,ALERT=ConsolePalette.ALERT;
    private static final int GRID_X=17,GRID_Y=54,CELL=32;
    private static final int INK=ConsolePalette.TEXT, DIM=ConsolePalette.MUTED, PAPER=ConsolePalette.PANEL, RULE=ConsolePalette.LINE;
    private void upgrade(GuiGraphics g){
        int rank=menu.value(RANK),mask=mask(),active=Math.min(rank,WarpUpgrade.complete(mask));
        int layer=Math.min(5,active+1);
        int[] amounts=new int[6];
        int present=0,total=layer==1?8:4;
        for(int i=0;i<WarpUpgrade.PLAN.size();i++){
            var c=WarpUpgrade.PLAN.get(i);
            if(c.tier()==layer&&(mask&(1<<i))!=0){amounts[c.part()]++;present++;}
        }
        int remaining=total-present;

        g.drawString(font,"自动装配",56,9,0xfff2f5f4,false);
        String level="生效 "+active+"  /  已升 "+rank;
        g.drawString(font,level,214-font.width(level),9,0xffb5cbd5,false);

        // Fixed north-up schematic. A dashed outline and plus identify an empty socket.
        g.fill(10,34,119,165,ConsolePalette.SLOT);
        g.drawString(font,"俯视   第 "+layer+" 层",16,40,0xffe1eef2,false);
        g.drawString(font,"N",105,40,0xff99cad9,false);
        for(int n=0;n<=12;n++){
            int step=8*n;
            g.fill(16+step,53,17+step,150,ConsolePalette.CARD);
            g.fill(16,53+step,113,54+step,ConsolePalette.CARD);
        }
        for(int i=0;i<WarpUpgrade.PLAN.size();i++){
            var c=WarpUpgrade.PLAN.get(i);if(c.tier()!=layer)continue;
            int x=GRID_X+CELL*(c.x()+1),y=GRID_Y+CELL*(c.z()+1);
            boolean ok=(mask&(1<<i))!=0;
            int line=ok?0xff99c7d5:ConsolePalette.VIOLET;
            if(ok){
                g.fill(x+2,y+2,x+28,y+28,line);
                g.fill(x+3,y+3,x+27,y+27,ConsolePalette.HIGHLIGHT);
                g.fill(x+5,y+5,x+9,y+7,line);
            }else{
                for(int j=2;j<=24;j+=6){
                    g.fill(x+j,y+2,x+j+4,y+3,line);g.fill(x+j,y+27,x+j+4,y+28,line);
                    g.fill(x+2,y+j,x+3,y+j+4,line);g.fill(x+27,y+j,x+28,y+j+4,line);
                }
                g.fill(x+20,y+7,x+25,y+8,line);g.fill(x+22,y+5,x+23,y+10,line);
            }
            String label=c.part()==0?"基":c.part()==1?"轨":Integer.toString(layer);
            g.drawString(font,label,x+15-font.width(label)/2,y+11,ok?0xfff7fbfc:line,false);
        }
        if(layer==1){
            g.fill(51,88,77,114,ConsolePalette.HIGHLIGHT);
            g.drawString(font,"核心",64-font.width("核心")/2,97,INK,false);
        }
        g.drawString(font,"实线 已装   + 待装",16,153,0xffd3e0e6,false);
        g.drawString(font,"本层已装",131,37,DIM,false);
        String count=present+" / "+total;
        g.drawString(font,count,284-font.width(count),37,INK,false);
        for(int j=0;j<total;j++){
            int x=131+154*j/total;
            g.fill(x,51,131+154*(j+1)/total-2,54,j<present?ConsolePalette.CYAN:RULE);
        }
        for(int p=layer==1?0:layer;p<=(layer==1?1:layer);p++){
            int y=60+(layer==1?p*16:0);
            g.renderItem(new ItemStack(WarpPart.BLOCKS[p]),130,y);
            g.drawString(font,WarpUpgrade.NAMES[p],151,y+4,INK,false);
            int cost=4-amounts[p],have=menu.value(PART_COUNT+p);
            String need=cost==0?"已装":menu.value(PREVIEW)!=0?"免费":"背包 "+have+"/"+cost;
            g.drawString(font,need,284-font.width(need),y+4,cost<=have||menu.value(PREVIEW)!=0?MINT:ALERT,false);
        }
        if(layer>1)g.drawString(font,"四角同步升起，自动定位",131,80,DIM,false);
        g.fill(131,95,285,96,RULE);
        for(var k:WarpKind.values()){
            int n=k.tier(),y=101+(n-1)*13;
            boolean current=n==layer;
            if(current){g.fill(129,y-2,286,y+10,ConsolePalette.HIGHLIGHT);g.fill(129,y-2,131,y+10,ConsolePalette.CYAN);}
            g.drawString(font,"0"+n,136,y,DIM,false);
            g.drawString(font,k.title,157,y,current?INK:DIM,false);
            String state=n<=active?"已解锁":n<=rank?"缺件":current?"本层":"未解锁";
            g.drawString(font,state,282-font.width(state),y,n<=active?MINT:n<=rank?ALERT:DIM,false);
        }
        g.fill(10,174,286,175,RULE);
        int deficit=0;
        for(int part=layer==1?0:layer;part<=(layer==1?1:layer);part++)
            deficit+=Math.max(0,4-amounts[part]-menu.value(PART_COUNT+part));
        if(menu.value(PREVIEW)!=0)deficit=0;
        String hint=active==5?"全部机型已解锁":menu.value(LIFT)>0?"结构正在展开":
            deficit>0?"材料不足 · 还缺 "+deficit+" 件，未扣料":menu.value(PREVIEW)!=0?"创造模式 · 免材料":
            remaining>0?"材料齐备 · 自动扣除 "+remaining+" 件":"结构完整 · 可直接升级";
        g.drawString(font,hint,11,182,deficit>0?ALERT:MINT,false);
        String height=layer==1?"与核心同高":"高于核心 "+(layer-1)+" 格";
        g.drawString(font,height,286-font.width(height),182,DIM,false);
    }
    private int coord(int i){return menu.value(CORE+2*i)|(menu.value(CORE+2*i+1)<<15);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        boolean station=menu.value(UPGRADE)!=0;
        if(menu.value(PAGE)==0){catalog(g,station);return;}
        if(menu.value(PAGE)==2){upgrade(g);return;}
        int state=menu.value(STATE),notice=menu.value(NOTICE);
        var kind=WarpKind.fromIndex(menu.value(KIND));
        g.drawString(font,kind.tier()+"级 "+kind.title,59,9,INK,false);
        String serial="#"+(menu.value(SLOT)+1);g.drawString(font,serial,194-font.width(serial)/2,9,SOFT,false);
        if(diagram!=null){diagram.draw(g,font,layer);return;}
        if(station){location(g,kind);return;}
        g.drawString(font,STATES[state],246,9,state==5?ALERT:MINT,false);
        int row=0;
        for(int i=0;i<16;i++){
            int need=kind.required(i);if(need==0)continue;
            int l=9+row/8*143,h=29+row%8*16,n=menu.value(i);row++;
            var entry=WarpOrder.BILL.get(i);
            g.renderItem(new ItemStack(item(i)),l,h);
            g.drawString(font,entry.name(),l+18,h+4,SOFT,false);
            String amount=state==2||state==3?"整机":n+"/"+need;
            g.drawString(font,amount,l+133-font.width(amount),h+4,
                n==need||state==2||state==3?MINT:n+menu.value(FOUND+i)>=need?ConsolePalette.BLUE:ALERT,false);
        }
        int cost=state==3?kind.move:state==2?0:kind.cost;
        int stored=menu.value(POWER);
        String energy=state==2?"核心坐标  "+coord(0)+"  "+coord(1)+"  "+coord(2):
            "折能 "+(stored==4800?"≥":"")+stored+" / "+cost+"  ·  "+kind.blocks+" 格";
        g.pose().pushPose();
        g.pose().translate(11,163,0);
        float fit=Math.min(1f,187f/font.width(energy));
        g.pose().scale(fit,fit,1);
        g.drawString(font,energy,0,0,stored<cost?ALERT:MINT,false);
        g.pose().popPose();
        String msg=switch(state){
            case 5->"账目异常，已锁定";
            case 4->"正在核验，暂时不能撤回";
            case 3->"封存整机可重新选址，不再交料";
            case 2->"停机清空后，在核心正面潜行空手右击两次回收";
            case 1->notice==3?MESSAGES[3]:"材料齐全 · 绑定后回折跃站确认";
            default->MESSAGES[notice];};
        g.drawString(font,menu.value(PREVIEW)!=0?"创造仅预览 · 切换生存模式提交或撤回原料":menu.value(INDUSTRY)==0&&state==0?"此世界未启用工业模式，可用 /va energy industry 预览":msg,11,180,SOFT,false);
    }
}
