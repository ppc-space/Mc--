package dev.voidaperture;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import static dev.voidaperture.LayerBlueprintGrid.*;

final class LayerBlueprintScreen extends AbstractContainerScreen<LayerBlueprintMenu> {
    private static final int WIDTH=244,HEIGHT=178,CELL=10,X=12,Y=38,KEY=138;
    private static final Health[] LEGEND={Health.MATCH,Health.MISSING,Health.WRONG,Health.CLEAR,Health.OBSTRUCTED,
        Health.MANUAL,Health.UNLOADED,Health.PROTECTED};
    private final Button[] buttons=new Button[8];

    LayerBlueprintScreen(LayerBlueprintMenu m,Inventory inventory,Component title){
        super(m,inventory,title);imageWidth=WIDTH;imageHeight=HEIGHT;
    }
    static Component label(String s,Object... args){return Component.translatable("layers.va."+s,args);}
    @Override protected void init(){
        super.init();
        button(PREV,label("prev"),12,16,30);button(NEXT,label("next"),45,16,30);
        button(WEST,Component.literal("< W"),12,154,32);button(EAST,Component.literal("E >"),46,154,32);
        button(NORTH,Component.literal("^ N"),80,154,32);button(SOUTH,Component.literal("v S"),114,154,32);
        button(CENTER,label("center"),148,154,37);button(BACK,label("back"),187,154,46);
        refreshButtons();
    }
    private void button(int id,Component text,int x,int y,int width){
        buttons[id]=addRenderableWidget(dev.voidaperture.DaylightButton.make(text,b->{
            if(minecraft.gameMode!=null&&menu.permits(id))minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
        }).bounds(leftPos+x,topPos+y,width,18).build());
    }
    @Override public boolean mouseScrolled(double x,double y,double amount){
        int id=amount>0?NEXT:PREV;
        if(amount!=0&&menu.permits(id)&&minecraft.gameMode!=null){
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    private void refreshButtons(){for(int i=0;i<buttons.length;i++)if(buttons[i]!=null)buttons[i].active=menu.permits(i);}
    @Override protected void containerTick(){super.containerTick();refreshButtons();}
    private void text(GuiGraphics g,Component s,int x,int y,int w,int color){
        g.drawString(font,font.plainSubstrByWidth(s.getString(),w),x,y,color,false);
    }
    private static String key(Enum<?> v){return v.name().toLowerCase(Locale.ROOT);}
    private static int color(Health h){
        return switch(h){
            case MATCH->0xff24634f;case MISSING->0xff156e89;case WRONG->0xff943d55;
            case CLEAR->0xff244763;case OBSTRUCTED->0xff8c374e;case MANUAL->0xff594682;
            case UNLOADED->0xff526e7d;case PROTECTED->0xff534473;case EMPTY->ConsolePalette.SLOT;
        };
    }
    private static String glyph(int word){
        var h=health(word);
        if(h==Health.EMPTY)return "";
        if(h==Health.UNLOADED)return "?";
        if(h==Health.PROTECTED)return "!";
        return switch(part(word)){
            case CORE->"C";case FRAME->"F";case PORT->"P";case PROJECTOR->"I";case PROBE->"Q";
            case LENS->"L";case BEACON->"B";case AIR->"o";case OTHER,NONE->"+";
        };
    }
    @Override protected void renderBg(GuiGraphics g,float f,int mx,int my){
        int l=leftPos,t=topPos;
        g.fill(l,t,l+WIDTH,t+HEIGHT,ConsolePalette.EDGE);
        g.fill(l+1,t+1,l+WIDTH-1,t+HEIGHT-1,ConsolePalette.PANEL);
        g.fill(l+X-1,t+Y-1,l+X+SIZE*CELL+1,t+Y+SIZE*CELL+1,ConsolePalette.LINE);
        for(int i=0;i<SIZE*SIZE;i++){
            int x=l+X+i%SIZE*CELL,z=t+Y+i/SIZE*CELL;
            int word=menu.cell(i);
            g.fill(x,z,x+CELL-1,z+CELL-1,color(health(word)));
            if(menu.shown()){
                String glyph=glyph(word);
                if(!glyph.isEmpty())g.drawString(font,glyph,x+(CELL-font.width(glyph))/2,z+1,0xfff7f9fc,false);
                int face=orientation(word);
                if(health(word)!=Health.UNLOADED&&health(word)!=Health.PROTECTED){
                    // On a top-down diagram north is negative Z, east positive X.
                    int c=0xff90efff;
                    switch(face){
                        case 1 -> g.fill(x+3,z,x+6,z+1,c);
                        case 2 -> g.fill(x+8,z+3,x+9,z+6,c);
                        case 3 -> g.fill(x+3,z+8,x+6,z+9,c);
                        case 4 -> g.fill(x,z+3,x+1,z+6,c);
                        default -> {}
                    }
                }
            }
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        text(g,title,12,5,160,ConsolePalette.TEXT);
        text(g,Component.literal("滚轮换层"),186,5,50,ConsolePalette.CYAN);
        if(!menu.shown()){text(g,label("unavailable"),81,21,151,ConsolePalette.ALERT);return;}
        text(g,label("layer",menu.level(),menu.total(),menu.y()),81,16,149,ConsolePalette.BLUE);
        text(g,label("scope",label("kind."+menu.kind()),label("face."+menu.front())),81,27,151,ConsolePalette.MUTED);
        text(g,label("key"),KEY,39,96,ConsolePalette.TEXT);
        for(int i=0;i<LEGEND.length;i++){
            int y=51+i*12;
            g.fill(KEY,y,KEY+8,y+8,color(LEGEND[i]));
            text(g,label("health."+key(LEGEND[i])),KEY+12,y,87,ConsolePalette.TEXT);
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float time){
        renderBackground(g);super.render(g,mx,my,time);
        int x=mx-leftPos-X,z=my-topPos-Y;
        if(!menu.shown()||x<0||z<0||x>=SIZE*CELL||z>=SIZE*CELL)return;
        int i=x/CELL+z/CELL*SIZE;
        int word=menu.cell(i);if(health(word)==Health.EMPTY)return;
        g.renderComponentTooltip(font,List.of(label("part."+key(part(word))),label("health."+key(health(word))),
            label("coordinate",menu.x()+i%SIZE,menu.y(),menu.z()+i/SIZE,label("face."+orientation(word)))),mx,my);
    }
}
