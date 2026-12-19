package dev.voidaperture.orbitprint;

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
public final class WarpScreen extends AbstractContainerScreen<WarpMenu> {
    private static final String[] STATES={"备料中","可折跃","已部署","已封存","折跃中","已冻结"};
    private static final String[] MESSAGES={"只收背包中的普通材料，可分批提交","已提交背包内所需原料","背包中没有可提交的缺料","背包空间不足，原料未动","需启用工业模式才能提交","原料已全部撤回"};
    WarpScreen(WarpMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=296;imageHeight=228;}
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->MenuScreens.register(WarpMenu.type,WarpScreen::new));
    }
    private void send(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    private final Button[] actions=new Button[19],tabs=new Button[4];
    private int filter;
    private static final String[] TYPES={"全部","物流","实验","生产"};
    private static final int[] GROUP={1,1,2,2,3};
    private static final String[] ICONS={"warehouse_controller","relay_controller","critical_ring_controller","singularity_core","orbit_printer_core"};
    private void button(int id,String label,int x,int y,int width){
        actions[id]=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(label),b->send(id))
            .bounds(leftPos+x,topPos+y,width,20).build());
    }
    private int mask(){return menu.value(LOW)|(menu.value(HIGH)<<12);}
    @Override protected void init(){
        super.init();
        button(0,"提交所需原料",10,198,134);
        button(1,"撤回全部原料",152,198,134);
        button(4,"-",154,3,20);button(5,"+",215,3,20);
        button(6,"升级",10,198,276);
        button(8,"朝向",10,164,134);button(9,"收起投影",152,164,134);
        button(10,"目录",6,3,43);button(11,"升级",242,3,48);
        for(int i=0;i<5;i++)button(12+i,"选择",237,58+i*28,49);
        button(17,"自由选址",10,197,134);button(18,"确认建造",152,197,134);
        for(int i=0;i<4;i++){
            int tab=i;
            tabs[i]=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(TYPES[i]),b->filter=tab)
                .bounds(leftPos+8+71*i,31,67,20).build());
        }
    }
    private boolean matches(int i){return filter==0||GROUP[i]==filter;}
    private int activeRank(){return Math.min(menu.value(RANK),WarpUpgrade.complete(mask()));}
    @Override public void render(GuiGraphics g,int x,int y,float t){
        int state=menu.value(STATE),rank=menu.value(RANK),page=menu.value(PAGE);
        boolean station=menu.value(UPGRADE)!=0,creative=menu.value(PREVIEW)!=0;
        for(var b:actions)if(b!=null)b.visible=false;
        for(int i=0;i<tabs.length;i++){tabs[i].visible=page==0;tabs[i].active=i!=filter;}
        actions[10].visible=page!=0;
        actions[11].visible=station&&page!=2;
        if(page==0){
            int row=0;
            for(int i=0;i<5;i++)if(matches(i)){
                var b=actions[12+i];b.visible=true;b.setY(topPos+58+row++*28);
                b.setMessage(Component.literal(station?"选择":"备料"));
            }
        }else if(page==2){
            actions[6].visible=true;actions[6].active=rank<WarpUpgrade.complete(mask());
            actions[6].setMessage(Component.literal(activeRank()<rank?"请按图补齐缺件":rank==0?"组装一级折跃站":rank==5?"已达最高级":"升级至 "+(rank+1)+" 级"));
        }else{
            actions[4].visible=actions[5].visible=true;
            actions[4].active=menu.value(SLOT)>0;actions[5].active=menu.value(SLOT)<WarpBook.MAX_SLOT;
            if(station){
                var phase=WarpPreview.Stage.values()[menu.value(PHASE)];
                boolean busy=phase==WarpPreview.Stage.PROJECT||phase==WarpPreview.Stage.IN||phase==WarpPreview.Stage.OUT;
                for(int i:new int[]{8,9,17,18}){actions[i].visible=true;actions[i].active=!busy;}
                String face=switch(menu.value(HEADING)){case 1->"东";case 2->"南";case 3->"西";default->"北";};
                actions[8].setMessage(Component.literal("旋转 · 朝"+face));
                actions[9].active=!busy&&phase!=WarpPreview.Stage.OFF;
                actions[17].active=!busy&&(creative||activeRank()>0);
                actions[17].setMessage(Component.literal(phase==WarpPreview.Stage.PLAN?"重新选址":"自由选址"));
                actions[18].setMessage(Component.literal(creative?"演示成型":"确认建造"));
                actions[18].active=phase==WarpPreview.Stage.PLAN&&menu.value(OUTSIDE)==0&&(creative||
                    activeRank()>=menu.value(KIND)+1&&menu.value(LINK)!=0&&(state==1||state==3)&&menu.value(POWER)>=cost());
            }else{
                boolean has=false;for(int i=0;i<16;i++)has|=menu.value(i)>0;
                actions[0].visible=actions[1].visible=true;
                actions[0].active=!creative&&state==0;actions[1].active=!creative&&state<2&&has;
            }
        }
        renderBackground(g);super.render(g,x,y,t);
        if(page==2){
            int layer=Math.min(5,activeRank()+1);
            if(layer==1&&x-leftPos>=44&&x-leftPos<74&&y-topPos>=81&&y-topPos<111)
                g.renderTooltip(font,new ItemStack(WarpPreview.DEVICES[0]),x,y);
            for(var c:WarpUpgrade.PLAN){
                int dx=x-leftPos-12-32*(c.x()+1),dy=y-topPos-49-32*(c.z()+1);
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
        g.fill(l,h,l+imageWidth,h+imageHeight,0xff284c60);
        g.fill(l+1,h+1,l+imageWidth-1,h+imageHeight-1,0xffedf6f9);
        g.fill(l+1,h+1,l+imageWidth-1,h+26,0xffcde1ea);
        if(menu.value(PAGE)==1&&menu.value(UPGRADE)==0)
            for(int i=0;i<8;i+=2)g.fill(l+6,h+29+i*16,l+290,h+45+i*16,0xffddecf2);
    }
    private void icon(GuiGraphics g,int i,int x,int y){
        var item=net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(OrbitPrint.id(ICONS[i]));
        if(item!=null)g.renderItem(new ItemStack(item),x,y);
    }
    private void catalog(GuiGraphics g,boolean station){
        g.drawString(font,station?"折跃站  /  机型目录":"链接站  /  机型目录",10,10,0xff19394b,false);
        if(station)g.drawString(font,"生效 "+activeRank()+" 级",168,10,MINT,false);
        int row=0;
        for(var k:WarpKind.values()){
            int i=k.ordinal();if(!matches(i))continue;
            int y=56+28*row++;
            boolean locked=station&&activeRank()<k.tier()&&menu.value(PREVIEW)==0;
            g.fill(7,y,289,y+24,i==menu.value(KIND)?0xffa2ebe0:0xffddecf2);
            g.fill(7,y,9,y+24,locked?AMBER:MINT);icon(g,i,13,y+4);
            g.drawString(font,k.title,35,y+8,SOFT,false);
            g.drawString(font,k.tier()+"级"+(locked?"锁定":""),105,y+8,locked?AMBER:MINT,false);
            g.drawString(font,k.cost+" 折能",171,y+8,SOFT,false);
        }
        g.drawString(font,station?(activeRank()==0&&menu.value(PREVIEW)==0?"请先点升级，按图组装一级折跃站。":"先选机型，再用准星定位。锁定机型可预览。"):"选型后可独立备料。潜行右击绑定已选折跃站。",10,207,SOFT,false);
    }
    private int number(int at){return menu.value(at)|(menu.value(at+1)<<15);}
    private void location(GuiGraphics g,WarpKind k){
        var phase=WarpPreview.Stage.values()[menu.value(PHASE)];
        boolean locked=phase==WarpPreview.Stage.PLAN;
        boolean creative=menu.value(PREVIEW)!=0;
        int state=menu.value(STATE);
        g.fill(8,33,288,63,0xffcde1ea);icon(g,k.ordinal(),14,40);
        g.drawString(font,k.blocks+" 格  /  高 "+k.height+" 格",38,44,SOFT,false);
        g.drawString(font,creative?"创造预览":"生效 "+activeRank()+" 级",214,44,MINT,false);
        g.drawString(font,"地基中心   "+(phase==WarpPreview.Stage.OFF?"尚未选址":number(TX)+"   "+number(TX+2)+"   "+number(TX+4)),12,72,SOFT,false);
        g.drawString(font,menu.value(LINK)==0?"链接站   未绑定":"链接站   "+STATES[state]+"    折能 "+menu.value(POWER)+" / "+cost(),12,91,SOFT,false);
        String tip=phase==WarpPreview.Stage.PROJECT?"正在投射，无实体和消耗":phase==WarpPreview.Stage.STILL?"演示已完成，可收起投影":
            !creative&&activeRank()==0?"请先组装一级折跃站，点击右上角查看结构":!locked?"点击自由选址，瞄准地面右击锁定":menu.value(OUTSIDE)>0?"越界 "+menu.value(OUTSIDE)+" 格，请补水晶或重新选址":
            creative?"投影已锁定，可演示成型":activeRank()<k.tier()?"需要 "+k.tier()+" 级折跃站，请查看升级页":
            menu.value(LINK)==0?"潜行空手右击链接站绑定":state!=1&&state!=3?"请在链接站核对该编号的订单和材料":
            menu.value(POWER)<cost()?"相邻蓄能设备的折能不足":"投影已锁定，确认后将进行实体建造";
        g.drawString(font,tip,12,114,AMBER,false);
        g.drawString(font,"金框为中心，红色表示占用或越界",12,139,MINT,false);
    }
    private static final int MINT=0xff00695e,SOFT=0xff3c596b,AMBER=0xff994005;
    private void upgrade(GuiGraphics g){
        int rank=menu.value(RANK),mask=mask(),active=Math.min(rank,WarpUpgrade.complete(mask));
        int layer=Math.min(5,active+1);
        g.drawString(font,"结构升级",59,9,0xff19394b,false);
        g.drawString(font,"生效 "+active+" / 已升 "+rank,170,9,MINT,false);
        g.drawString(font,"第 "+layer+" 层 · 俯视图",12,34,SOFT,false);
        g.drawString(font,"控制器同高为第 1 层",12,151,SOFT,false);
        for(int i=0;i<WarpUpgrade.PLAN.size();i++){
            var c=WarpUpgrade.PLAN.get(i);if(c.tier()!=layer)continue;
            int x=12+32*(c.x()+1),y=49+32*(c.z()+1);
            g.fill(x,y,x+30,y+30,(mask&(1<<i))!=0?0xffa2ebe0:0xffffdfbd);
            g.renderItem(new ItemStack(c.block()),x+7,y+6);
        }
        if(layer==1){
            g.fill(44,81,74,111,0xffcde1ea);
            g.renderItem(new ItemStack(WarpPreview.DEVICES[0]),51,87);
        }
        for(var k:WarpKind.values()){
            int y=35+(k.tier()-1)*23;
            int color=k.tier()<=active?MINT:k.tier()==layer?AMBER:SOFT;
            g.drawString(font,k.tier()+"  "+k.title,127,y,color,false);
            g.drawString(font,k.tier()<=active?"已解锁":k.tier()<=rank?"缺件":"未解锁",240,y,color,false);
        }
        String line=layer==1?"四角折跃基座 ×4，四边折能导轨 ×4":"四角"+WarpUpgrade.PLAN.get(layer*4).name()+" ×4";
        g.drawString(font,line+"  ·  橙色格待补齐",11,166,AMBER,false);
        g.drawString(font,active<rank?"补回缺件即可恢复权限，无需重复升级":"逐层向上搭建，保留下层方块",11,181,SOFT,false);
    }
    private int coord(int i){return menu.value(CORE+2*i)|(menu.value(CORE+2*i+1)<<15);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        boolean station=menu.value(UPGRADE)!=0;
        if(menu.value(PAGE)==0){catalog(g,station);return;}
        if(menu.value(PAGE)==2){upgrade(g);return;}
        int state=menu.value(STATE),notice=menu.value(NOTICE);
        var kind=WarpKind.fromIndex(menu.value(KIND));
        g.drawCenteredString(font,kind.tier()+"级 "+kind.title,102,9,0xff19394b);
        g.drawCenteredString(font,"#"+(menu.value(SLOT)+1),194,9,SOFT);
        if(station){location(g,kind);return;}
        g.drawString(font,STATES[state],246,9,state==5?AMBER:MINT,false);
        int row=0;
        for(int i=0;i<16;i++){
            int need=kind.required(i);if(need==0)continue;
            int l=9+row/8*143,h=29+row%8*16,n=menu.value(i);row++;
            var entry=WarpOrder.BILL.get(i);
            g.renderItem(new ItemStack(item(i)),l,h);
            g.drawString(font,entry.name(),l+18,h+4,SOFT,false);
            String amount=state==2||state==3?"整机":n+"/"+need;
            g.drawString(font,amount,l+133-font.width(amount),h+4,
                n==need||state==2||state==3?MINT:n+menu.value(FOUND+i)>=need?0xff005d89:AMBER,false);
        }
        int cost=state==3?kind.move:state==2?0:kind.cost;
        int stored=menu.value(POWER);
        String energy=state==2?"核心坐标  "+coord(0)+"  "+coord(1)+"  "+coord(2):
            "相邻折能  "+(stored==4800?"≥":"")+stored+" / "+cost+"    ·    实体 "+kind.blocks+" 格";
        g.drawString(font,energy,11,163,stored<cost?AMBER:MINT,false);
        String msg=switch(state){
            case 5->"账目异常或机主不符，已锁定";
            case 4->"正在核验，暂时不能撤回";
            case 3->"封存整机可重新选址，不再交料";
            case 2->"停机清空后，在核心正面潜行空手右击两次回收";
            case 1->notice==3?MESSAGES[3]:"材料齐全 · 绑定后回折跃站确认";
            default->MESSAGES[notice];};
        g.drawString(font,menu.value(PREVIEW)!=0?"创造预览 · 切换机型后绑定折跃站即可":msg,11,180,SOFT,false);
    }
}
