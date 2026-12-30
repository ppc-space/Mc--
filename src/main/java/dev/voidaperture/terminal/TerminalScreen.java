package dev.voidaperture.terminal;

import dev.voidaperture.ConsolePalette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.LinkedHashMap;
import java.util.Map;
import static dev.voidaperture.terminal.TerminalMenu.*;
import static dev.voidaperture.terminal.TerminalPlan.Material;

final class TerminalScreen extends AbstractContainerScreen<TerminalMenu>{
    private static final int W=316,H=234,EDGE=ConsolePalette.EDGE,INSET=ConsolePalette.CARD,LIP=ConsolePalette.LINE,SOFT=ConsolePalette.MUTED,
            ACCENT=ConsolePalette.ACCENT,MINT=ConsolePalette.CYAN,TEXT=ConsolePalette.TEXT,BLUE=ConsolePalette.BLUE,ALERT=ConsolePalette.ALERT;
    private final Map<Integer,Button> buttons=new LinkedHashMap<>();
    TerminalScreen(TerminalMenu m,Inventory inv,Component t){super(m,inv,t);imageWidth=W;imageHeight=H;}
    private static Component k(String s,Object...args){return Component.translatable("terminal.void_aperture.ui."+s,args);}
    private void add(int action,int x,int y,int w,int h,Component label,Component tip){
        var button=dev.voidaperture.DaylightButton.make(label,ignored->{
            if(menu.suggests(action)&&minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
        }).bounds(leftPos+x,topPos+y,w,h).build();
        if(tip!=null)button.setTooltip(Tooltip.create(tip));
        buttons.put(action,addRenderableWidget(button));
    }
    @Override protected void init(){
        super.init();buttons.clear();
        for(int i=0;i<3;i++){
            int y=63+i*20;
            add(i*2,25,y,17,16,Component.literal("−"),null);
            add(i*2+1,117,y,17,16,Component.literal("+"),null);
        }
        add(STEP,25,125,109,16,k("step",1),null);
        add(WRITE,14,172,60,17,k("write"),k("write_tip"));
        add(ERASE,77,172,63,17,k("erase"),null);
        add(LOCAL,161,172,66,17,k("local"),k("local_tip"));
        add(REMOTE,230,172,70,17,k("remote"),k("remote_tip"));
        add(DEPLOY,15,209,138,18,k("deploy"),k("deploy_tip"));
        add(RECALL,159,209,141,18,k("recall"),k("recall_tip"));
        var all=Material.values();
        for(int i=0;i<all.length;i++){
            var name=TerminalModule.material(all[i]).getDescription();
            add(PICK+i,169+i%4*32,61+i/4*25,25,22,Component.empty(),
                    all[i]==Material.REDSTONE_LAMP?k("lamp_tip",name):name);
        }
    }
    @Override public boolean mouseScrolled(double x,double y,double amount){
        if(amount!=0&&x>=leftPos+12&&x<leftPos+135&&y>=topPos+61&&y<topPos+121){
            int op=2*((int)(y-topPos-61)/20)+(amount>0?1:0);
            if(menu.suggests(op)&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,op);
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    @Override protected void containerTick(){
        super.containerTick();
        buttons.forEach((id,widget)->widget.active=menu.suggests(id));
        if(buttons.containsKey(STEP))buttons.get(STEP).setMessage(k("step",menu.step()));
    }
    @Override public void render(GuiGraphics g,int x,int y,float tick){
        renderBackground(g);super.render(g,x,y,tick);
        // Draw above the button fill while leaving standard tooltip/hitboxes intact.
        var all=Material.values();
        for(int i=0;i<all.length;i++){
            int x0=leftPos+174+i%4*32,y0=topPos+64+i/4*25;
            g.renderItem(new ItemStack(TerminalModule.material(all[i])),x0,y0);
            if(all[i]==menu.selection())g.fill(x0-1,y0+16,x0+17,y0+17,MINT);
        }
        renderTooltip(g,x,y);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){
        int x=leftPos,y=topPos;
        g.fill(x+3,y+3,x+W+3,y+H+3,0x77000000);g.fill(x,y,x+W,y+H,EDGE);
        g.fill(x+2,y+2,x+W-2,y+H-2,LIP);g.fill(x+4,y+4,x+W-4,y+H-4,ConsolePalette.HEADER);
        g.fill(x+6,y+25,x+W-6,y+43,INSET);g.fill(x+7,y+47,x+151,y+168,INSET);g.fill(x+157,y+47,x+W-7,y+168,INSET);
        g.fill(x+7,y+193,x+W-7,y+205,INSET);
        g.fill(x+9,y+31,x+15,y+37,menu.active()?MINT:BLUE);
        g.fill(x+8,y+18,x+W-8,y+19,ACCENT);
    }
    private void text(GuiGraphics g,Component text,int x,int y,int width,int tint){
        g.drawString(font,font.plainSubstrByWidth(text.getString(),width),x,y,tint,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int px,int py){
        text(g,title,12,8,195,TEXT);text(g,k("area"),213,8,93,BLUE);
        text(g,!menu.ready()?k("sync"):menu.active()?k("active"):menu.remote()?(menu.target()?k("linked"):k("waiting")):k("local"),
                18,30,232,menu.active()?MINT:menu.target()?BLUE:ALERT);
        text(g,k("count",menu.count()),257,30,57,SOFT);
        text(g,k("cursor"),14,51,61,TEXT);
        text(g,Component.literal("滚轮调整"),86,51,52,MINT);
        int[] xyz={menu.x(),menu.y(),menu.z()};
        for(int i=0;i<3;i++){
            text(g,Component.literal("XYZ".substring(i,i+1)),13,67+i*20,12,ACCENT);
            text(g,Component.literal(Integer.toString(xyz[i])),56,67+i*20,55,TEXT);
        }
        var c=menu.cell()==null?k("empty"):TerminalModule.material(menu.cell()).getDescription();
        text(g,k("cell",c),14,145,128,SOFT);
        text(g,k("relative"),14,156,132,SOFT);
        text(g,k("palette"),164,51,140,TEXT);
        text(g,k("selected",TerminalModule.material(menu.selection()).getDescription(),menu.supply()),162,138,143,MINT);
        text(g,k("unsupported"),162,151,144,ALERT);

        text(g,menu.feedback(),12,195,W-24,menu.feedbackFailed()?ALERT:MINT);
    }
}
