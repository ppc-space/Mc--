package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class R2VaultScreen extends AbstractContainerScreen<R2Vault>{
    EditBox filter;
    R2VaultScreen(R2Vault m,Inventory i,Component t){super(m,i,t);imageWidth=176;imageHeight=223;}
    @Override protected void init(){
        String query=filter==null?"":filter.getValue();
        super.init();filter=new EditBox(font,leftPos+80,topPos+6,88,15,Component.literal("查找物品"));
        filter.setValue(query);filter.setHint(Component.literal("查找本页"));addRenderableWidget(filter);
        for(int n=0;n<2;n++){
            int delta=n==0?-1:1;
            addRenderableWidget(Button.builder(Component.literal(n==0?"‹":"›"),b->{
                int count=menu.page.get(1);
                if(count>0&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,Math.floorMod(menu.page.get(0)+delta,count));
            }).bounds(leftPos+6+n*53,topPos+16,16,15).build());
        }
    }
    @Override public boolean mouseScrolled(double x,double y,double amount){
        int page=menu.page.get(0)+(amount>0?-1:1);
        if(amount!=0&&y<topPos+126&&menu.getCarried().isEmpty()&&page>=0&&page<menu.page.get(1)&&minecraft.gameMode!=null){
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,page);
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(filter.isFocused()&&key!=256){filter.keyPressed(key,scan,mods);return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        int a=leftPos,b=topPos;g.fill(a,b,a+176,b+223,0xff15152a);
        g.fill(a,b,a+176,b+2,0xff9668fa);
        for(var slot:menu.slots)g.fill(a+slot.x-1,b+slot.y-1,a+slot.x+16,b+slot.y+16,0xff070812);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        g.drawString(font,title,7,5,0xffdcf4ff);
        g.drawString(font,(menu.page.get(0)+1)+" / "+menu.page.get(1),25,20,0xff52eeff);
        g.drawString(font,menu.page.get(0)==0?"离线 "+menu.page.get(2):"经洞节点",82,23,0xffa5bde2);
        if(menu.page.get(57)>0){
            g.fill(6,34,169,126,0xff252738);
            g.drawCenteredString(font,"节点离线 · 禁止存取",88,63,0xffb3b7c4);
            g.drawCenteredString(font,font.plainSubstrByWidth(menu.location(),158),88,81,0xff8f95a9);return;
        }
        String s=filter.getValue().trim().toLowerCase(java.util.Locale.ROOT);
        if(!s.isEmpty())for(int i=0;i<45;i++){
            var slot=menu.slots.get(i);
            if(slot.hasItem()&&slot.getItem().getHoverName().getString().toLowerCase(java.util.Locale.ROOT).contains(s))
                g.renderOutline(slot.x-1,slot.y-1,18,18,0xff53f9fb);
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){renderBackground(g);super.render(g,x,y,t);renderTooltip(g,x,y);if(x>=leftPos+80&&x<leftPos+170&&y>=topPos+22&&y<topPos+34)g.renderTooltip(font,Component.literal(menu.location()),x,y);}
}
