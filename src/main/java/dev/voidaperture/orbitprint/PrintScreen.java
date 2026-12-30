package dev.voidaperture.orbitprint;

import dev.voidaperture.ConsolePalette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class PrintScreen extends AbstractContainerScreen<PrintMenu> {
    private static final String[] PHASE={"待机","投影中","打印中","已暂停","已成型"};
    private static final String[] ACTION={"直接打印","开始打印","暂停打印","继续打印","核验结构"};
    private static final String[] FACE={"北","东","南","西"};
    private Button go,hide,creative,survival;
    PrintScreen(PrintMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=236;imageHeight=207;}
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->MenuScreens.register(OrbitPrint.panel,PrintScreen::new));
    }
    private void send(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    @Override protected void init(){
        super.init();
        go=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.empty(),b->send(menu.get(0)==0?PrintMenu.DIRECT:menu.get(0))).bounds(leftPos+12,topPos+135,105,20).build());
        hide=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("收起投影"),b->send(menu.get(0)==4?PrintMenu.PRODUCTION:menu.get(0)==0?0:menu.get(0)==2?PrintMenu.STANDBY:5)).bounds(leftPos+121,topPos+135,103,20).build());
        creative=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("免材料自动成型"),
            b->send(PrintMenu.CREATIVE_FORM)).bounds(leftPos+12,topPos+163,212,20)
            .tooltip(Tooltip.create(Component.literal("仅创造模式。不消耗材料，仍需有效施工区域。"))).build());
        survival=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("一键拆除并归还"),
            b->send(PrintMenu.SURVIVAL_DISMANTLE)).bounds(leftPos+12,topPos+163,212,20)
            .tooltip(Tooltip.create(Component.literal("仅生存模式。只退实际消耗的材料；背包空间不足时不拆除、不掉落。"))).build());
        creative.visible=false;
        survival.visible=false;
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){
        int state=menu.get(0);
        go.setMessage(Component.literal(state==3&&menu.get(1)==menu.required()?"重新成型":ACTION[state]));go.active=menu.get(3)!=0;
        boolean enough=true;
        for(int i=0;i<3;i++)if(menu.get(4+i)<menu.get(7+i))enough=false;
        int relief=menu.get(PrintMenu.RELIEF);
        hide.setMessage(Component.literal(state==4?"进入生产":state==0?"仅看投影":state!=2?"收起投影":relief==2?"取消接班":"登记接班"));
        hide.active=go.active&&(state==4||state==0||state==1||state==3||state==2&&relief!=0);
        ((dev.voidaperture.DaylightButton)go).selected(state==0||state==1||state==3);
        hide.visible=state!=2||relief!=0;
        ((dev.voidaperture.DaylightButton)hide).selected(state==4);
        creative.visible=menu.get(PrintMenu.MODE)==PrintMenu.CREATIVE;
        survival.visible=menu.get(PrintMenu.MODE)==PrintMenu.SURVIVAL;
        if(!enough&&state==0){
            go.active=false;
            go.setMessage(Component.literal("背包缺料"));
        }
        creative.active=creative.visible&&menu.get(3)!=0&&state!=Printer.Phase.FORMED.ordinal();
        survival.active=survival.visible&&menu.get(3)!=0;
        renderBackground(g);super.render(g,x,y,t);
    }
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        int l=leftPos,h=topPos;
        g.fill(l,h,l+imageWidth,h+imageHeight,ConsolePalette.EDGE);
        g.fill(l+1,h+1,l+imageWidth-1,h+imageHeight-1,ConsolePalette.PANEL);
        g.fill(l+12,h+43,l+224,h+48,ConsolePalette.LINE);
        g.fill(l+12,h+43,l+12+212*menu.get(1)/menu.required(),h+48,ConsolePalette.ACCENT);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        int mint=ConsolePalette.CYAN,white=ConsolePalette.TEXT,soft=ConsolePalette.MUTED;
        g.drawString(font,"穹轨折向阵  /  "+PHASE[menu.get(0)],12,12,white,false);
        g.drawString(font,"向"+FACE[menu.get(2)]+"展开 28 格",12,29,soft,false);
        g.drawString(font,menu.get(1)+" / "+menu.required(),150,29,mint,false);
        g.drawString(font,"构件",12,57,soft,false);g.drawString(font,"背包",84,57,soft,false);g.drawString(font,"还需",151,57,soft,false);
        for(var mat:Blueprint.Material.values()){
            int i=mat.ordinal(),row=73+i*14,have=menu.get(i+4),need=menu.get(i+7);
            g.drawString(font,mat.label,12,row,white,false);
            g.drawString(font,""+have,84,row,white,false);
            g.drawString(font,""+need,151,row,have>=need?mint:ConsolePalette.ALERT,false);
        }
        g.drawString(font,menu.get(PrintMenu.RELIEF)!=0?"非免料施工接班后使用你的背包材料":menu.get(3)==0?"当前无法操作":menu.get(0)==4?"靠近横梁主控器 6 格内可进入生产":menu.required()==Blueprint.SIZE?"缺件可原位补回，也可从背包续打":"潜行持材料右击投影单格搭建，或自动打印",12,117,soft,false);
        if(menu.get(PrintMenu.MODE)==PrintMenu.CREATIVE)
            g.drawString(font,"创造：免费成型，仍会检查施工区域",12,189,soft,false);
        else if(menu.get(PrintMenu.MODE)==PrintMenu.SURVIVAL)
            g.drawString(font,"只退实扣材料；背包空间不足则不拆",12,189,soft,false);
    }
}
