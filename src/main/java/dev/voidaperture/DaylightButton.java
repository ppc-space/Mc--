package dev.voidaperture;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Flat controls shared by machine consoles, retaining standard Button input and narration. */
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
    private boolean primary,selected;
    private long pressedUntil;
    public void primary(){primary=true;}
    public void selected(boolean value){selected=value;}
    @Override public void onPress(){
        pressedUntil=net.minecraft.Util.getMillis()+120;
        super.onPress();
    }
    @Override public void renderWidget(GuiGraphics g,int mouseX,int mouseY,float tick){
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        boolean focus=active&&isFocused(),hover=active&&isHovered();
        boolean down=active&&net.minecraft.Util.getMillis()<pressedUntil;
        boolean accent=active&&(primary||selected||down);
        int edge=!active?0xff2b415e:focus||hover?0xff94eeff:accent?0xff50d6fb:0xff46759a;
        int fill=!active?0xff172841:down?0xff0e4e79:accent?(hover?0xff177da9:0xff115c8c):
            hover?0xff274e72:0xff1c3655;
        g.fill(x,y,x+w,y+h,edge);
        g.fill(x+1,y+1,x+w-1,y+h-1,fill);
        if(focus)g.renderOutline(x+1,y+1,w-2,h-2,accent?0xffadd6e5:0xff6ccff7);
        if(selected)g.fill(x+2,y+h-3,x+w-2,y+h-1,0xff62fff0);
        var font=Minecraft.getInstance().font;
        String raw=getMessage().getString();
        String text=ChatFormatting.stripFormatting(raw);
        int ink=!active?0xff829db9:accent?ConsolePalette.TEXT:raw.startsWith("§a")?ConsolePalette.CYAN:
            raw.startsWith("§e")?ConsolePalette.VIOLET:raw.startsWith("§b")?ConsolePalette.BLUE:ConsolePalette.TEXT;
        float scale=Math.min(1f,(float)(w-4)/Math.max(1,font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x+w/2,y+h/2+(down?1:0),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,-font.width(text)/2,-4,ink,false);
        g.pose().popPose();
    }
}
