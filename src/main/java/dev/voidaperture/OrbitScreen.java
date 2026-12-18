package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class OrbitScreen extends AbstractContainerScreen<OrbitMenu> {
    private Button layers;
    private final Button[] controls=new Button[16];
    private static final String[] ARMS={"E","N","W","S"};
    OrbitScreen(OrbitMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=258;imageHeight=211;}
    @SubscribeEvent public static void register(FMLClientSetupEvent e){e.enqueueWork(()->MenuScreens.register(OrbitMenu.TYPE.get(),OrbitScreen::new));}
    @Override protected void init(){
        super.init();for(int i=0;i<8;i++){
            int id=i;controls[i]=addRenderableWidget(Button.builder(Component.translatable(i<4?"orbit.va.assemble":"orbit.va.pause"),b->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            }).bounds(leftPos+(i<4?138:194),topPos+32+(i%4)*22,52,19).build());
        }
        for(int i=8;i<16;i++){
            int id=i;int j=i-8;
            var label=i<12?Component.literal(ARMS[j]):Component.translatable("orbit.va.printer."+i);
            controls[i]=addRenderableWidget(Button.builder(label,b->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            }).bounds(leftPos+8+(j%4)*61,topPos+151+(j/4)*20,58,18).build());
        }
        layers=addRenderableWidget(Button.builder(LayerBlueprintScreen.label("open"),b->{
            if(minecraft.gameMode!=null&&menu.layers())minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LayerBlueprintMenu.OPEN);
        }).bounds(leftPos+182,topPos+188,67,18).build());
        updateButtons();
    }
    private void updateButtons(){
        layers.visible=menu.layers();layers.active=menu.layers();
        for(int i=8;i<16;i++){
            controls[i].visible=menu.printing();
            controls[i].active=menu.printing()&&(i<12?menu.status()<2:i==15?menu.registration():menu.printStatus()!=0);
            if(i<12)controls[i].setMessage(Component.literal((i-8==menu.selection()?"* ":"")+ARMS[i-8]));
        }
        for(int i=0;i<4;i++){
            controls[i].active=(menu.status()==1||menu.status()==0&&i==0)&&menu.value(i,0)==0;
            controls[i+4].active=menu.status()==1&&menu.value(i,0)>0;
            controls[i+4].setMessage(Component.translatable(menu.value(i,0)==2?"orbit.va.resume":"orbit.va.pause"));
        }
    }
    @Override protected void containerTick(){super.containerTick();updateButtons();}
    @Override protected void renderBg(GuiGraphics g,float delta,int mx,int my){
        g.fill(leftPos-2,topPos-2,leftPos+imageWidth+2,topPos+imageHeight+2,0xffa592c1);
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xff1f2131);
        for(int i=0;i<4;i++)g.fill(leftPos+8,topPos+32+i*22,leftPos+133,topPos+50+i*22,0xff353850);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,8,0xffffff);
        g.drawString(font,Component.translatable("orbit.va.status."+menu.status()),8,20,0xd2b7ff);
        for(int i=0;i<4;i++){
            var state=menu.value(i,0);var kind=menu.value(i,2);
            var label=Component.literal(ARMS[i]+"  ").append(Component.translatable("orbit.va.arm."+state));
            if(menu.status()==1&&state!=0&&menu.health(i)!=0)label.append(" !");
            if(kind!=0)label.append("  "+menu.value(i,1)+(kind==2?" mB":""));
            g.drawString(font,label,12,38+i*22,0xe0e6ff);
        }
        g.drawString(font,Component.translatable("orbit.va.hint1"),8,126,0xa4e9e7);
        g.drawString(font,Component.translatable("orbit.va.hint2"),8,138,0xa4e9e7);
        if(menu.printing())g.drawString(font,font.plainSubstrByWidth(Component.translatable("orbit.va.printer.state",menu.missing(),
            Component.translatable("orbit.va.printer.status."+menu.printStatus())).getString(),169),8,192,0xd2b7ff,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){renderBackground(g);super.render(g,mx,my,partial);renderTooltip(g,mx,my);}
}
