package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class DeviceOptionsScreen extends AbstractContainerScreen<DeviceOptions>{
    DeviceOptionsScreen(DeviceOptions menu,Inventory inv,Component title){
        super(menu,inv,title);
        imageWidth=260;imageHeight=97+24*((menu.options.size()+1)/2);
    }
    @Override protected void init(){
        super.init();
        for(int i=0;i<menu.options.size();i++){
            int id=i;
            boolean single=i%2==0&&i==menu.options.size()-1;
            addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal((i+1)+"  "+menu.options.get(i)),b->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            }).bounds(leftPos+10+(i%2)*122,topPos+72+i/2*24,single?240:118,20).build());
        }
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        int id=key-49;
        if(id>=0&&id<menu.options.size()&&mods==0&&minecraft.gameMode!=null){
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){
        renderBackground(g);super.render(g,x,y,t);
    }
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        int l=leftPos,h=topPos;
        g.fill(l,h,l+imageWidth,h+imageHeight,ConsolePalette.EDGE);
        g.fill(l+1,h+1,l+imageWidth-1,h+imageHeight-1,ConsolePalette.PANEL);
        g.fill(l+1,h+1,l+imageWidth-1,h+25,ConsolePalette.HEADER);
        g.fill(l+8,h+8,l+11,h+17,ConsolePalette.CYAN);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        g.drawString(font,title,18,9,ConsolePalette.TEXT,false);
        g.drawWordWrap(font,menu.info,11,33,238,ConsolePalette.MUTED);
        g.drawString(font,"数字键选择    Esc 关闭",11,imageHeight-16,ConsolePalette.MUTED,false);
    }
}
