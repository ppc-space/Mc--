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
    private static final int WIDTH=286,HEIGHT=199, TEXT=ConsolePalette.TEXT, SOFT=ConsolePalette.MUTED, ACTIVE=ConsolePalette.CYAN, WARN=ConsolePalette.ALERT;
    private static final String[] ACTIONS={"form","gate","white","pause","sample","collect","preview","print","print.cancel"};
    private final Button[] buttons=new Button[ACTIONS.length];
    SingularityScreen(SingularityMenu m,Inventory inv,Component title){
        super(m,inv,title);imageWidth=WIDTH;imageHeight=HEIGHT;
    }
    static Component c(String key,Object... params){return Component.translatable(KEY+key,params);}
    @Override protected void init(){
        super.init();
        for(int i=0;i<buttons.length;i++){
            final int action=i;
            var b=dev.voidaperture.DaylightButton.make(c(ACTIONS[i]), ignored->{
                if(menu.suggests(action)&&minecraft.gameMode!=null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
            }).bounds(leftPos+8+(i%3)*91,topPos+119+(i/3)*21,88,18).build();
            b.setTooltip(Tooltip.create(c(ACTIONS[i]+".tip")));
            b.active=menu.suggests(i);buttons[i]=addRenderableWidget(b);
        }
        addRenderableWidget(dev.voidaperture.DaylightButton.make(LayerBlueprintScreen.label("open"),b->{
            if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LayerBlueprintMenu.OPEN);
        }).bounds(leftPos+201,topPos+3,76,18).build());
    }
    @Override protected void containerTick(){
        super.containerTick();
        for(int i=0;i<buttons.length;i++)if(buttons[i]!=null)buttons[i].active=menu.suggests(i);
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
        line(g,92,c("exclusive"),SOFT);
        if(!menu.has(EMPTY_HAND))line(g,110,c("empty.main"),WARN);
        line(g,183,c("legacy"),SOFT);
        if(menu.printStatus()!=0)line(g,175,Component.translatable("orbit.va.printer.state",menu.missing(), Component.translatable("orbit.va.printer.status."+menu.printStatus())),SOFT);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){}
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        renderBackground(g);super.render(g,x,y,partial);renderTooltip(g,x,y);
    }
}
