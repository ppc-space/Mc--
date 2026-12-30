package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import static dev.voidaperture.SingularityMenu.*;

final class SingularityScreen extends AbstractContainerScreen<SingularityMenu> {
    private static final String KEY="screen.void_aperture.singularity.";
    private static final int WIDTH=286,HEIGHT=216, TEXT=ConsolePalette.TEXT, SOFT=ConsolePalette.MUTED, ACTIVE=ConsolePalette.CYAN, WARN=ConsolePalette.ALERT;
    private static final String[] ACTIONS={"form","gate","white","pause","sample","collect","preview","print","print.cancel"};
    private final Button[] buttons=new Button[ACTIONS.length];
    SingularityScreen(SingularityMenu m,Inventory inv,Component title){
        super(m,inv,title);imageWidth=WIDTH;imageHeight=HEIGHT;
    }
    static Component c(String key,Object... params){return Component.translatable(KEY+key,params);}
    @Override protected void init(){
        super.init();
        for(int i=0;i<buttons.length;i++){
            final int action=i==GATE?START_SAMPLE:i;
            var b=dev.voidaperture.DaylightButton.make(c(ACTIONS[i]), ignored->{
                if(menu.suggests(action)&&minecraft.gameMode!=null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
            }).bounds(leftPos+8+(i%3)*91,topPos+111+(i/3)*21,88,18).build();
            if(i==GATE)b.setMessage(Component.literal("投样并启动"));
            b.setTooltip(Tooltip.create(i==GATE?Component.literal("扣除副手一件合规样本并启动白洞。"):c(ACTIONS[i]+".tip")));
            b.active=menu.suggests(action);buttons[i]=addRenderableWidget(b);
        }
        addRenderableWidget(dev.voidaperture.DaylightButton.make(LayerBlueprintScreen.label("open"),b->{
            if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LayerBlueprintMenu.OPEN);
        }).bounds(leftPos+201,topPos+3,76,18).build());
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(PanelHotbar.select(x-leftPos-105,y-topPos-189,button))return true;
        return super.mouseClicked(x,y,button);
    }
    private void update(){
        boolean idle=menu.phase()==IDLE,formed=menu.has(FORMED);
        for(int i=0;i<buttons.length;i++){
            var b=(DaylightButton)buttons[i];
            b.active=menu.suggests(i==GATE?START_SAMPLE:i);
            b.visible=switch(i){
                case FORM -> !formed;
                case GATE -> formed&&idle&&menu.item()==0;
                case WHITE -> formed&&idle;
                case PAUSE -> menu.phase()==PRODUCING||menu.phase()==OPEN;
                case SAMPLE -> menu.phase()==PRODUCING&&menu.item()==0;
                case COLLECT -> (idle||menu.phase()==PRODUCING)&&(menu.stock()>0||idle&&menu.item()!=0);
                default -> menu.printStatus()!=0;
            };
            b.selected(b.active&&(i==FORM||i==GATE||i==SAMPLE||i==COLLECT||i==PRINT||i==WHITE&&!menu.has(SAMPLE_HAND)));
        }
        buttons[FORM].setX(leftPos+8);
        buttons[GATE].setX(leftPos+8);
        buttons[WHITE].setX(leftPos+(menu.item()==0?99:8));
        buttons[PAUSE].setY(topPos+111);
        buttons[SAMPLE].setY(topPos+111);
        buttons[COLLECT].setY(topPos+111);
        for(int i=PREVIEW;i<=CANCEL;i++)buttons[i].setY(topPos+134);
        buttons[COLLECT].setMessage(Component.literal(menu.stock()>0?"领取产物":"退回样本"));
        buttons[PRINT].setMessage(Component.literal(switch(menu.printState()){
            case PAUSED->"继续施工";case RUNNING->"暂停施工";default->"逐格打印";
        }));
    }
    private void line(GuiGraphics g,int y,Component c,int color){
        g.drawString(font,font.plainSubstrByWidth(c.getString(),WIDTH-18),leftPos+9,topPos+y,color,false);
    }
    @Override protected void renderBg(GuiGraphics g,float delta,int mx,int my){
        g.fill(leftPos,topPos,leftPos+WIDTH,topPos+HEIGHT,ConsolePalette.EDGE);
        g.fill(leftPos+1,topPos+1,leftPos+WIDTH-1,topPos+HEIGHT-1,ConsolePalette.PANEL);
        g.fill(leftPos+6,topPos+20,leftPos+WIDTH-6,topPos+108,ConsolePalette.HEADER);
        g.drawString(font,font.plainSubstrByWidth(title.getString(),183),leftPos+9,topPos+7,TEXT,false);
        if(!menu.has(SYNC)){line(g,27,c("waiting"),SOFT);return;}
        line(g,27,c("core",menu.core()),SOFT);
        String phase=switch(menu.phase()){case CALCULATING->"calculating";case OPEN->"open";case PRODUCING->menu.has(ENERGY_WAIT)?"waiting_power":"producing";default->"idle";};
        line(g,41,c(phase),ACTIVE);
        if(menu.fault()!=0){
            line(g,55,c("fault."+menu.fault()),WARN);line(g,67,c("fault.at",menu.problem()),WARN);
        }else if(menu.phase()==CALCULATING){
            line(g,55,c("progress",menu.elapsed(),menu.goal()),TEXT);
            int bar=menu.goal()<=0?0:(int)(258L*menu.elapsed()/menu.goal());
            g.fill(leftPos+9,topPos+68,leftPos+267,topPos+73,ConsolePalette.LINE);
            g.fill(leftPos+9,topPos+68,leftPos+9+Math.min(258,bar),topPos+73,ACTIVE);
        }else if(menu.phase()==OPEN){
            line(g,55,c("entry.1"),TEXT);line(g,69,c("entry.2"),TEXT);
        }else{
            Component sample=menu.item()==0?c("none"):new ItemStack(Item.byId(menu.item())).getHoverName();
            line(g,55,c("sample.status",sample,menu.stock()),TEXT);
            line(g,69,c("rate",menu.period()),SOFT);
        }
        if(!menu.has(EMPTY_HAND))line(g,91,Component.literal("点击下方空格腾出主手，再操作设备"),WARN);
        else if(menu.has(FORMED)&&menu.item()==0)line(g,91,Component.literal(menu.has(SAMPLE_HAND)?
            "副手样本可用 · 投样消耗 1 件":"副手放普通样本，或先启动再从左口进料"),SOFT);
        else line(g,91,c("exclusive"),SOFT);
        if(menu.printStatus()!=0)line(g,175,Component.translatable("orbit.va.printer.state",menu.missing(), Component.translatable("orbit.va.printer.status."+menu.printStatus())),SOFT);
        else line(g,175,Component.literal("停机并清仓可退样 · 进入折光空腔请用寻光台"),SOFT);
        line(g,194,Component.literal("点击切换主手"),SOFT);
        PanelHotbar.draw(g,leftPos+105,topPos+189);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){}
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        update();renderBackground(g);super.render(g,x,y,partial);renderTooltip(g,x,y);
    }
}
