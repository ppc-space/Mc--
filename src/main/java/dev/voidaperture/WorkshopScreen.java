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
public final class WorkshopScreen extends AbstractContainerScreen<WorkshopMenu> {
    private static final String[] STATE={"待机","加工中","等待材料","成品槽已满","等待折能","已暂停","配置受限","燃料配方异常","等待储能空间","请启用送能面"};
    private final Button[] buttons=new Button[16];
    private static final String[] SIDES={"下","上","北","南","西","东"};
    WorkshopScreen(WorkshopMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);imageWidth=236;imageHeight=228;
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->MenuScreens.register(Industry.MENU.get(),WorkshopScreen::new));
    }
    private void button(int id,int x,int y,int width,String label){
        buttons[id]=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(label),b->{
            if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
        }).bounds(leftPos+x,topPos+y,width,17).build());
    }
    @Override protected void init(){
        super.init();
        button(0,10,22,20,"<");button(1,206,22,20,">");
        for(int i=0;i<4;i++)button(i+2,10+32*i,113,30,"×"+new int[]{1,4,16,64}[i]);
        button(6,139,113,40,"暂停");button(7,182,113,44,"取消");button(8,106,113,30,"连续");
        button(9,4,140,30,"弹出");
        for(int i=0;i<6;i++)button(10+i,i<3?4:202,161+(i%3)*21,30,SIDES[i]);
    }
    @Override public boolean mouseScrolled(double x,double y,double amount){
        if(amount!=0&&x>=leftPos+10&&x<leftPos+226&&y>=topPos+21&&y<topPos+40){
            var b=buttons[amount>0?0:1];
            if(b.visible&&b.active)b.onPress();
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    private void update(){
        int bits=menu.value(11);
        boolean on=(bits&OutputSettings.ON)!=0;
        buttons[9].setMessage(Component.literal((on?"§a":"§7")+(menu.generator()?"送能":"弹出")));
        for(int i=0;i<6;i++){
            boolean selected=(bits&(1<<i))!=0;
            buttons[10+i].setMessage(Component.literal((selected?"§b+":"§7-")+SIDES[i]));
        }
        boolean running=menu.value(2)!=0;
        for(int i=0;i<=1;i++){
            buttons[i].visible=menu.recipes().size()>1;
            buttons[i].active=!running&&menu.value(10)!=0;
        }
        for(int i=2;i<=5;i++)buttons[i].active=!running;
        buttons[5].visible=Workshop.PRESS.equals(menu.device());
        buttons[8].visible=menu.generator()||menu.device().equals("continuous_conditioner");
        buttons[8].active=!running;
        buttons[6].visible=buttons[7].visible=running;
        buttons[6].active=buttons[7].active=running;
        ((DaylightButton)buttons[2]).selected(!running);
        ((DaylightButton)buttons[6]).selected(running&&menu.value(9)!=0);
        buttons[6].setMessage(Component.literal(menu.value(9)==0?"暂停":"继续"));
    }
    private void rect(GuiGraphics g,int x,int y,int w,int h,int c){
        g.fill(leftPos+x,topPos+y,leftPos+x+w,topPos+y+h,c);
    }
    @Override protected void renderBg(GuiGraphics g,float t,int mx,int my){
        rect(g,-1,-1,imageWidth+2,imageHeight+2,ConsolePalette.ACCENT);
        rect(g,0,0,imageWidth,imageHeight,ConsolePalette.PANEL);
        rect(g,9,21,218,19,ConsolePalette.HEADER);
        rect(g,9,134,218,1,ConsolePalette.LINE);
        var parts=menu.inputs();
        for(var slot:menu.slots){
            int color=slot.index==6?ConsolePalette.ACCENT:slot.index<6&&slot.index>=parts.size()?ConsolePalette.SLOT:ConsolePalette.LINE;
            rect(g,slot.x-1,slot.y-1,18,18,color);rect(g,slot.x,slot.y,16,16,ConsolePalette.SLOT);
        }
        for(int i=0;i<parts.size();i++){
            var s=parts.get(i).stack();int x=leftPos+13+i*25,y=topPos+45;
            g.renderItem(s,x,y);g.renderItemDecorations(font,s,x,y);
        }
        if(!menu.generator()){
            var out=menu.job().output().stack();g.renderItem(out,leftPos+201,topPos+45);g.renderItemDecorations(font,out,leftPos+201,topPos+45);
        }
        int total=menu.generator()?400:Math.max(1,menu.value(4));
        int current=menu.generator()?menu.value(8):menu.value(3);
        rect(g,10,88,216,4,ConsolePalette.LINE);
        rect(g,10,88,216*current/total,4,ConsolePalette.ACCENT);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,10,7,ConsolePalette.TEXT,false);
        String right=menu.generator()?"输出上限 8 / 刻":"可用折能 "+(menu.value(7)&65535);
        g.drawString(font,right,226-font.width(right),7,ConsolePalette.CYAN,false);
        String name=menu.generator()?"折能燃料芯片  ·  每片 400 点":menu.job().output().stack().getHoverName().getString()+" ×"+menu.job().output().count()
            +"   "+(menu.value(1)+1)+"/"+menu.recipes().size();
        g.drawCenteredString(font,name,118,27,ConsolePalette.BLUE);
        g.drawString(font,menu.generator()?"储能":"→",166,70,ConsolePalette.CYAN,false);
        if(menu.generator())g.drawString(font,""+menu.value(8),199,70,ConsolePalette.TEXT,false);
        g.drawCenteredString(font,(menu.value(11)&64)!=0?"开启":"关闭",217,145,(menu.value(11)&64)!=0?ConsolePalette.CYAN:ConsolePalette.MUTED);
        int count=menu.value(2);
        String state=STATE[Math.min(STATE.length-1,menu.value(6))]+(count<0?" · 连续":count>0?" ×"+count:"");
        String details=menu.generator()?"余燃 "+menu.value(3)+"  缓存 "+menu.value(8)+"/400":
            menu.value(3)+"/"+menu.value(4)+" 刻   "+menu.value(5)+" 折能";
        g.drawString(font,state,10,98,menu.value(6)==1?ConsolePalette.CYAN:menu.value(6)==0?ConsolePalette.MUTED:ConsolePalette.ALERT,false);
        g.drawString(font,details,226-font.width(details),98,ConsolePalette.BLUE,false);
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        update();renderBackground(g);super.render(g,x,y,partial);renderTooltip(g,x,y);
        if(x>=leftPos+9&&x<leftPos+123&&y>=topPos+4&&y<topPos+19)
            g.renderTooltip(font,Component.literal("公共库存 · 任何玩家都可取出未消耗的原料和成品"),x,y);
        if(buttons[0].visible&&y>=topPos+21&&y<topPos+40&&x>=leftPos+10&&x<leftPos+226)
            g.renderTooltip(font,Component.literal(buttons[0].active?"滚轮切换配方":"停机并清空原料后可换配方"),x,y);
        if(buttons[9].isHovered())g.renderTooltip(font,Component.literal(menu.generator()?"向折能洞或相邻储能设备送能":"自动弹出至供料洞或相邻容器，+ 表示启用该面"),x,y);
        if(!menu.generator()&&x>=leftPos+124&&x<leftPos+230&&y>=topPos+4&&y<topPos+19)
            g.renderTooltip(font,Component.literal("机器折能缓存 "+menu.value(8)+" / 800 · 持空能匣右击机器取回余量"),x,y);
        for(int i=0;i<6;i++)if(buttons[10+i].isHovered())
            g.renderTooltip(font,Component.literal("切换"+SIDES[i]+"面输出，方向按世界坐标"),x,y);
        if(y>=topPos+44&&y<topPos+62){
            var inputs=menu.inputs();
            for(int i=0;i<inputs.size();i++)if(x>=leftPos+13+i*25&&x<leftPos+29+i*25)
                g.renderTooltip(font,inputs.get(i).stack(),x,y);
            if(!menu.generator()&&x>=leftPos+201&&x<leftPos+217)g.renderTooltip(font,menu.job().output().stack(),x,y);
        }
        if((buttons[0].isHovered()||buttons[1].isHovered())&&!buttons[0].active)
            g.renderTooltip(font,Component.literal("请先取消任务并取出原料，再切换配方"),x,y);
    }
}
