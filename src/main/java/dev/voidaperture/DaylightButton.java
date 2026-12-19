package dev.voidaperture;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Compact bevel shared by machine consoles, retaining standard Button input and narration. */
public final class DaylightButton extends Button {
    private DaylightButton(int x,int y,int w,int h,Component label,OnPress press){
        super(x,y,w,h,label,press,DEFAULT_NARRATION);
    }
    public static Spec make(Component label,OnPress press){return new Spec(label,press);}
    public static final class Spec {
        private final Component label;
        private final OnPress press;
        private int x,y,w,h;
        private Tooltip tip;
        private Spec(Component label,OnPress press){this.label=label;this.press=press;}
        public Spec bounds(int x,int y,int w,int h){
            this.x=x;this.y=y;this.w=w;this.h=h;
            return this;
        }
        public Spec tooltip(Tooltip tip){this.tip=tip;return this;}
        public Button build(){
            var button=new DaylightButton(x,y,w,h,label,press);
            if(tip!=null)button.setTooltip(tip);
            return button;
        }
    }
    @Override public void renderWidget(GuiGraphics g,int mouseX,int mouseY,float tick){
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        boolean focus=active&&isHoveredOrFocused();
        g.fill(x,y,x+w,y+h,focus?0xff006875:active?0xff527789:0xff9bb3c0);
        g.fill(x+1,y+1,x+w-1,y+h-1,active?0xffffffff:0xffd0dfe5);
        g.fillGradient(x+1,y+2,x+w-1,y+h-2,focus?0xffc1fffa:active?0xfff6fcfe:0xffdae7eb,
            focus?0xff78e0e0:active?0xffc6e2eb:0xffcadce3);
        g.fill(x+1,y+h-2,x+w-1,y+h-1,focus?0xff16a9b5:active?0xff8fb5c5:0xffbdcfd6);
        if(focus)g.fill(x+1,y+1,x+4,y+3,0xffffac36);
        var font=Minecraft.getInstance().font;
        String raw=getMessage().getString();
        String text=ChatFormatting.stripFormatting(raw);
        int ink=!active?0xff526c7a:raw.startsWith("§a")?0xff006354:raw.startsWith("§e")?0xff90400c:
            raw.startsWith("§b")?0xff005d89:0xff143949;
        float scale=Math.min(1f,(float)(w-4)/Math.max(1,font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x+w/2,y+h/2,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,-font.width(text)/2,-4,ink,false);
        g.pose().popPose();
    }
}
