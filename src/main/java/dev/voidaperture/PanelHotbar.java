package dev.voidaperture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;

/** Select a vanilla hotbar slot without transferring stacks through a machine menu. */
final class PanelHotbar {
    static void draw(GuiGraphics g,int x,int y){
        var mc=Minecraft.getInstance();
        var inv=mc.player.getInventory();
        for(int slot=0;slot<9;slot++){
            int left=x+slot*19;
            g.fill(left,y,left+18,y+18,slot==inv.selected?0xffa78bfa:0xff46516b);
            g.fill(left+1,y+1,left+17,y+17,0xff07080e);
            var item=inv.getItem(slot);
            g.renderItem(item,left+1,y+1);
            g.renderItemDecorations(mc.font,item,left+1,y+1);
        }
    }
    static boolean select(double x,double y,int button){
        if(button!=0||x<0||x>=171||y<0||y>=18)return false;
        var player=Minecraft.getInstance().player;
        int slot=(int)x/19;
        if(player.getInventory().selected!=slot){
            player.getInventory().selected=slot;
            player.connection.send(new ServerboundSetCarriedItemPacket(slot));
        }
        return true;
    }
    private PanelHotbar(){}
}
