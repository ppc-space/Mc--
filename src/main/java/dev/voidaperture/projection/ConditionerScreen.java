package dev.voidaperture.projection;

import dev.voidaperture.ConsolePalette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class ConditionerScreen extends AbstractContainerScreen<ConditionerMenu> {
    private static final String KEY=ConditionerMenu.KEY;
    private final Button[] controls=new Button[4];
    ConditionerScreen(ConditionerMenu menu, Inventory inventory, Component title) {
        super(menu,inventory,title);
        imageWidth=252; imageHeight=140;
    }
    @Override protected void init() {
        super.init();
        String[] keys={"start","pause","return","claim"};
        for(int i=0;i<controls.length;i++){
            int action=i;
            controls[i]=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.translatable(KEY+keys[i]),b->{
                        if(minecraft!=null && minecraft.gameMode!=null && menu.suggests(action))
                            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
                   }).bounds(leftPos+9+(i%2)*118,topPos+86+(i/2)*22,115,19).build());
        }
    }
    @Override protected void renderBg(GuiGraphics g,float tick,int x,int y) {
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,ConsolePalette.EDGE);
        g.fill(leftPos+2,topPos+2,leftPos+imageWidth-2,topPos+imageHeight-2,ConsolePalette.PANEL);
        g.fill(leftPos+9,topPos+64,leftPos+imageWidth-9,topPos+72,ConsolePalette.LINE);
        int w=(imageWidth-18)*menu.progress()/ConditioningRecipe.TICKS;
        if(w>0) g.fill(leftPos+9,topPos+64,leftPos+9+w,topPos+72,ConsolePalette.CYAN);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
        g.drawString(font,title,9,8,ConsolePalette.TEXT,false);
        g.drawString(font,Component.translatable(KEY+"process_inputs"),9,29,ConsolePalette.MUTED,false);
        g.drawString(font,Component.translatable(KEY+menu.status()),9,48,ConsolePalette.CYAN,false);
        g.drawString(font,Component.translatable(KEY+menu.fuelStatus()),9,75,ConsolePalette.ALERT,false);
        var progress=menu.ready()?"×"+menu.remaining():menu.progress()+"/"+ConditioningRecipe.TICKS;
        g.drawString(font,progress,imageWidth-9-font.width(progress),48,ConsolePalette.MUTED,false);
    }
    @Override public void render(GuiGraphics g,int x,int y,float tick) {
        for(int i=0;i<controls.length;i++){
            var b=(dev.voidaperture.DaylightButton)controls[i];
            b.active=menu.suggests(i);
            b.visible=b.active||i==ConditionerMenu.START&&!menu.ready()&&!menu.suggests(ConditionerMenu.RETURN);
            b.selected(b.active&&(i==ConditionerMenu.START||i==ConditionerMenu.CLAIM||i==ConditionerMenu.TOGGLE&&menu.paused()));
        }
        controls[ConditionerMenu.TOGGLE].setMessage(Component.translatable(KEY+(menu.paused()?"resume":"pause")));
        renderBackground(g);
        super.render(g,x,y,tick);
        renderTooltip(g,x,y);
    }
}
