package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class R2Screen extends AbstractContainerScreen<R2Grid>{
    R2Screen(R2Grid menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=312;imageHeight=208;}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){}
    int hovered;
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        int a=leftPos,b=topPos;
        g.fill(a,b,a+312,b+208,0xff111328);g.fill(a,b,a+312,b+2,0xff8b5cf6);
        g.drawString(font,title,a+9,b+8,0xffe1ecff);
        g.drawString(font,"Y "+menu.layer()+" / 15   ·   "+menu.view.get(259)+" / 4096",a+9,b+23,0xff69eaff);
        hovered=-1;
        int mx=x-a-104,my=y-b-43;
        int u=(int)Math.round(mx/12.0+my/8.0),v=(int)Math.round(my/8.0-mx/12.0);
        if(u>=0&&v>=0&&u<16&&v<16)hovered=v*16+u;
        for(int i=0;i<256;i++){
            int px=a+104+((i%16)-(i/16))*6,py=b+43+((i%16)+(i/16))*4,k=menu.view.get(i);
            for(int j=-3;j<=3;j++){
                int w=5-Math.abs(j)*3/2;
                g.fill(px-w,py+j,px+w+1,py+j+1,i==hovered?0xff68eeff:0xff2c354e);
            }
            if(k>0&&k<=R2Grid.PALETTE.size()){
                g.pose().pushPose();g.pose().translate(px-6,py-10,0);g.pose().scale(.75f,.75f,1);
                g.renderItem(new ItemStack(R2Grid.PALETTE.get(k-1)),0,0);g.pose().popPose();
            }
        }
        for(int i=0;i<20;i++){
            int k=menu.page()*20+i;if(k>=R2Grid.PALETTE.size())break;
            int px=a+212+i%4*23,py=b+29+i/4*23;
            g.fill(px,py,px+21,py+21,k+1==menu.selected()?0xff855ee7:0xff232b43);
            g.renderItem(new ItemStack(R2Grid.PALETTE.get(k)),px+2,py+2);
        }
        g.drawString(font,"<   "+(menu.page()+1)+"    >",a+217,b+151,0xffb4a3ff);
        g.drawString(font,"− 层     + 层",a+215,b+172,0xff71e3fb);
        g.drawString(font,"滚轮换层 · 右键擦除",a+9,b+188,0xff9babca);
        if(menu.selected()>0&&menu.selected()<=R2Grid.PALETTE.size())g.drawString(font,R2Grid.PALETTE.get(menu.selected()-1).getDescription(),a+148,b+188,0xffeefaff);
    }
    void send(int n){if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,n);}
    @Override public boolean mouseScrolled(double x,double y,double amount){
        if(amount!=0){
            if(x>=leftPos+212&&y<topPos+165)send(amount>0?16:17);
            else send(Math.max(0,Math.min(15,menu.layer()+(amount>0?1:-1))));
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    @Override public boolean mouseClicked(double x,double y,int b){
        int a=(int)x-leftPos,z=(int)y-topPos;
        if(a>=212&&a<304&&z>=29&&z<144)send(20+(a-212)/23+(z-29)/23*4);
        else if(a>=212&&a<304&&z>=144&&z<165)send(a<254?16:17);
        else if(a>=212&&a<304&&z>=165&&z<185)send(Math.max(0,Math.min(15,menu.layer()+(a<254?-1:1))));
        else if(hovered>=0){if(b==1)send(18);send(40+hovered%16);send(56+hovered/16);}
        return true;
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){
        renderBackground(g);super.render(g,x,y,t);
        int a=x-leftPos-212,z=y-topPos-29;
        if(a>=0&&a<92&&z>=0&&z<115){
            int i=menu.page()*20+a/23+z/23*4;
            if(i<R2Grid.PALETTE.size())g.renderTooltip(font,R2Grid.PALETTE.get(i).getDescription(),x,y);
        }
    }
}
