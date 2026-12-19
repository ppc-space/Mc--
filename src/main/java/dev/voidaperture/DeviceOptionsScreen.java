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
            addRenderableWidget(Button.builder(Component.literal(menu.options.get(i)),b->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            }).bounds(leftPos+10+(i%2)*122,topPos+72+i/2*24,single?240:118,20).build());
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){
        renderBackground(g);super.render(g,x,y,t);
    }
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        int l=leftPos,h=topPos;
        g.fill(l,h,l+imageWidth,h+imageHeight,0xff527285);
        g.fill(l+1,h+1,l+imageWidth-1,h+imageHeight-1,0xff102030);
        g.fill(l+1,h+1,l+imageWidth-1,h+25,0xff21394b);
        g.fill(l+8,h+8,l+11,h+17,0xff79efe1);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        g.drawString(font,title,18,9,0xffeaf6ff,false);
        g.drawWordWrap(font,menu.info,11,33,238,0xffbdd1dd);
        g.drawString(font,"Esc  关闭",11,imageHeight-16,0xff85a5b9,false);
    }
}
