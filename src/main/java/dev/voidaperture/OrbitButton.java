package dev.voidaperture;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Orbit controls, retaining standard Button input and narration. */
public final class OrbitButton extends Button {
    private OrbitButton(int x,int y,int w,int h,Component label,OnPress press){
        super(x,y,w,h,label,press,DEFAULT_NARRATION);
    }
    public static Spec make(Component label,OnPress press){return new Spec(label,press);}
    public static final class Spec {
        private final Component label;
        private final OnPress press;
        private int x,y,w,h;
        private Spec(Component label,OnPress press){this.label=label;this.press=press;}
        public Spec bounds(int x,int y,int w,int h){
            this.x=x;this.y=y;this.w=w;this.h=h;
            return this;
        }
        public Button build(){
            return new OrbitButton(x,y,w,h,label,press);
        }
    }
    private boolean selected;
    private long pressedUntil;
    public void selected(boolean value){selected=value;}
    @Override public void onPress(){
        pressedUntil=net.minecraft.Util.getMillis()+120;
        super.onPress();
    }
    @Override public void renderWidget(GuiGraphics g,int mouseX,int mouseY,float tick){
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        boolean hover=active&&(isFocused()||isHovered());
        boolean down=active&&net.minecraft.Util.getMillis()<pressedUntil;
        int edge=selected?0xffa78bfa:hover?0xff67e8f9:active?0xff53617b:0xff2c3044;
        int fill=selected?0xff40315f:down?0xff124555:hover?0xff264054:active?0xff282e46:0xff191b2b;
        g.fill(x+1,y,x+w-1,y+h,edge);
        g.fill(x,y+1,x+w,y+h-1,edge);
        g.fill(x+1,y+1,x+w-1,y+h-1,fill);
        if(selected||hover)g.fill(x+1,y+2,x+3,y+h-2,edge);
        var font=Minecraft.getInstance().font;
        String text=ChatFormatting.stripFormatting(getMessage().getString());
        int ink=selected?0xffede5ff:hover?0xffbff8ff:active?0xffe1e9f8:0xff8994aa;
        float scale=Math.min(1f,(float)(w-4)/Math.max(1,font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x+w/2,y+h/2+(down?1:0),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,-font.width(text)/2,-4,ink,false);
        g.pose().popPose();
    }
}
