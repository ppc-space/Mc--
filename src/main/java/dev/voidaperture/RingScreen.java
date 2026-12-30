package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class RingScreen extends AbstractContainerScreen<RingMenu> {
    private static final int INK=ConsolePalette.EDGE, PANEL=ConsolePalette.CARD, EDGE=ConsolePalette.EDGE, TEXT=ConsolePalette.TEXT,
            SOFT=ConsolePalette.MUTED, MINT=ConsolePalette.CYAN, BLUE=ConsolePalette.BLUE, WARN=ConsolePalette.ALERT;
    private Button lock,inspect,power;
    private PrinterPanelWidgets printing;
    private RingScreen(RingMenu menu, Inventory inv,Component title){
        super(menu,inv,title);imageWidth=278; imageHeight=190;
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->MenuScreens.register(CriticalRing.MENU.get(),RingScreen::new));
    }
    @Override protected void init(){
        super.init();
        lock=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("开启试验隔离"),b->send(0))
                .bounds(leftPos+12,topPos+157,64,20).build());
        inspect=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("查看仪器"),b->send(menu.actionable()?1:3))
                .bounds(leftPos+77,topPos+157,60,20).build());
        power=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("关闭观测"),b->send(2))
                .bounds(leftPos+139,topPos+157,64,20).build());
        printing=new PrinterPanelWidgets(menu.printer(),2,
                id -> { if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id); },
                b -> addRenderableWidget(b),leftPos+194,topPos+3,leftPos+12,topPos+130,254);
        addRenderableWidget(dev.voidaperture.DaylightButton.make(LayerBlueprintScreen.label("open"),b->{
            if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LayerBlueprintMenu.OPEN);
        }).bounds(leftPos+205,topPos+157,63,18).build());
    }
    private void send(int id){
        if(minecraft.gameMode!=null && (id==0?menu.canIsolate():id==1?menu.actionable():menu.synced()))
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }
    private void line(GuiGraphics g,int x,int y,String text,int color){
        g.drawString(font,font.plainSubstrByWidth(text,266-x),x,y,color,false);
    }
    @Override protected void renderBg(GuiGraphics g,float f,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x,y,x+278,y+190,INK);
        g.fill(x+2,y+2,x+276,y+188,ConsolePalette.LINE);
        g.fill(x+3,y+3,x+274,y+186,ConsolePalette.HEADER);
        g.fill(x+11,y+24,x+267,y+152,EDGE);
        g.fill(x+12,y+25,x+266,y+151,PANEL);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        line(g,13,10,"临界试验环",ConsolePalette.TEXT);
        if(printing.draw(g,font,19,35,239,TEXT,SOFT))return;
        line(g,86,10,menu.actionable()?"连接 · 21/21":menu.powered()?"结构预检":"观测已关闭",ConsolePalette.TEXT);
        if(menu.fault()!=CriticalRing.Fault.NONE || !menu.synced()){
            String issue=switch(menu.fault()){
                case UNLOADED -> "区块未加载";
                case CONFLICT -> "结构格位冲突";
                case MISSING -> "缺少或朝向不符";
                case OWNER -> "仪器未连接或离线";
                case PERMISSION -> "无此格的建造权限";
                case STALE -> "仪器或轮次已变化";
                default -> "等待同步";
            };
            String cell=switch(menu.role()){
                case CONTROL -> "试验环控制器";
                case FRAME -> "实相框架";
                case PROJECTOR -> "基础物质投影仪";
                case QUARTZ_PROBE -> "真实紫水晶块";
            };
            line(g,22,37,menu.synced()?issue:"等待同步",WARN);
            if(menu.synced())line(g,22,56,cell+"  "+menu.location(),TEXT);
            line(g,22,79,"底层 5×5 外圈，前中为控制器。",SOFT);
            line(g,22,94,"中央放基础仪器；四角上方各放紫水晶块。",SOFT);
            line(g,22,117,"修复后点重新检测；拆环不会解除隔离。",BLUE);
            return;
        }
        int color=menu.load()>=192?WARN:menu.load()>=128?BLUE:MINT;
        String band=menu.settled()?"已提交":menu.load()>=192?"临界":menu.load()>=128?"预警":"正常";
        line(g,20,32,"负载 "+menu.load()+"  ·  "+band,color);
        line(g,154,32,"轮次 "+menu.epoch(),SOFT);
        line(g,20,48,"静态 "+menu.size()+"  +  4 × 近期运行 "+menu.workers(),TEXT);
        g.fill(20,64,258,70,INK);
        g.fill(20,64,20+Math.min(224,menu.load()),70,color);
        for(int n:new int[]{128,192}){
            g.fill(20+n,61,21+n,73,TEXT);
            line(g,11+n,75,""+n,SOFT);
        }
        line(g,20,76,"连续 "+menu.streak()+" / 100 刻",TEXT);
        line(g,20,94,menu.isolated()?"试验隔离中 · 外部自动化已锁":"未隔离 · 过载检测始终有效",menu.isolated()?WARN:MINT);
        line(g,20,109,"中央 "+menu.location()+"  ·  待领 "+menu.pending(),SOFT);
        line(g,20,129,!menu.actionable()?"仪器状态已变，请点重新检测":menu.isolated()?
            "回中央仪器结清实物和本轮作业后手动解除":
            menu.settled()?"请回仪器结清本轮，试验环不产出物品":"试验隔离不重置负载或暂停临界计时。",BLUE);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        printing.sync();
        lock.visible=inspect.visible=power.visible=!printing.showing();
        lock.active=menu.canIsolate();inspect.active=menu.synced()&&menu.powered();
        inspect.setMessage(Component.literal(menu.actionable()?"查看仪器":"重新检测"));
        ((DaylightButton)inspect).selected(inspect.active);
        ((DaylightButton)power).selected(!menu.powered());
        lock.visible&=menu.canIsolate();
        power.active=menu.synced() && (menu.powered() || menu.fault()==CriticalRing.Fault.NONE);
        power.setMessage(Component.literal(menu.powered()?"关闭观测":"开启观测"));
        renderBackground(g);super.render(g,mx,my,partial);renderTooltip(g,mx,my);
    }
}
