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
        buttons[6].active=buttons[7].active=running;
        buttons[6].setMessage(Component.literal(menu.value(9)==0?"暂停":"继续"));
    }
    private void rect(GuiGraphics g,int x,int y,int w,int h,int c){
        g.fill(leftPos+x,topPos+y,leftPos+x+w,topPos+y+h,c);
    }
    @Override protected void renderBg(GuiGraphics g,float t,int mx,int my){
        rect(g,-1,-1,imageWidth+2,imageHeight+2,0xff107e93);
        rect(g,0,0,imageWidth,imageHeight,0xffedf6f9);
        rect(g,9,21,218,19,0xffcde1ea);
        rect(g,9,134,218,1,0xff83a4b6);
        var parts=menu.inputs();
        for(var slot:menu.slots){
            int color=slot.index==6?0xff107e93:slot.index<6&&slot.index>=parts.size()?0xffb7cdd9:0xff83a4b6;
            rect(g,slot.x-1,slot.y-1,18,18,color);rect(g,slot.x,slot.y,16,16,0xffb7cdd9);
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
        rect(g,10,88,216,4,0xff83a4b6);
        rect(g,10,88,216*current/total,4,0xff107e93);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,10,7,0xff19394b,false);
        String right=menu.generator()?"输出上限 8 / 刻":"可用折能 "+(menu.value(7)&65535);
        g.drawString(font,right,226-font.width(right),7,0xff00695e,false);
        String name=menu.generator()?"折能燃料芯片  ·  每片 400 点":menu.job().output().stack().getHoverName().getString()+" ×"+menu.job().output().count()
            +"   "+(menu.value(1)+1)+"/"+menu.recipes().size();
        g.drawCenteredString(font,name,118,27,0xff994005);
        g.drawString(font,menu.generator()?"储能":"→",166,70,0xff00695e,false);
        if(menu.generator())g.drawString(font,""+menu.value(8),199,70,0xff19394b,false);
        g.drawCenteredString(font,(menu.value(11)&64)!=0?"开启":"关闭",217,145,(menu.value(11)&64)!=0?0xff00695e:0xff3c596b);
        int count=menu.value(2);
        String state=STATE[Math.min(STATE.length-1,menu.value(6))]+(count<0?" · 连续":count>0?" ×"+count:"");
        String details=menu.generator()?"余燃 "+menu.value(3)+"  缓存 "+menu.value(8)+"/400":
            menu.value(3)+"/"+menu.value(4)+" 刻   "+menu.value(5)+" 折能";
        g.drawString(font,state,10,98,0xff994005,false);
        g.drawString(font,details,226-font.width(details),98,0xff005d89,false);
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        update();renderBackground(g);super.render(g,x,y,partial);renderTooltip(g,x,y);
        if(buttons[9].isHovered())g.renderTooltip(font,Component.literal(menu.generator()?"向折能洞或相邻同主储能设备送能":"自动弹出至供料洞或相邻容器，+ 表示启用该面"),x,y);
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
