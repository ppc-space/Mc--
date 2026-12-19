package dev.voidaperture.orbitprint;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import static dev.voidaperture.orbitprint.WarpMenu.*;

@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class WarpScreen extends AbstractContainerScreen<WarpMenu> {
    private Button submit,refund;
    private static final String[] STATES={"备料中","可折跃","已部署","已封存","折跃中","已冻结"};
    private static final String[] MESSAGES={"只收背包中的普通材料，可分批提交","已提交背包内所需原料","背包中没有可提交的缺料","背包空间不足，原料未动","需启用工业模式才能提交","原料已全部撤回"};
    WarpScreen(WarpMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=296;imageHeight=228;}
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->MenuScreens.register(WarpMenu.type,WarpScreen::new));
    }
    private void send(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    @Override protected void init(){
        super.init();
        submit=addRenderableWidget(Button.builder(Component.literal("提交所需原料"),b->send(0)).bounds(leftPos+10,topPos+198,134,20).build());
        refund=addRenderableWidget(Button.builder(Component.literal("撤回全部原料"),b->send(1)).bounds(leftPos+152,topPos+198,134,20).build());
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){
        int state=menu.value(STATE);
        boolean has=false;for(int i=0;i<16;i++)has|=menu.value(i)>0;
        submit.active=state==0;refund.active=state<2&&has;
        renderBackground(g);super.render(g,x,y,t);
    }
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        int l=leftPos,h=topPos;
        g.fill(l,h,l+imageWidth,h+imageHeight,0xff587388);
        g.fill(l+1,h+1,l+imageWidth-1,h+imageHeight-1,0xff102030);
        g.fill(l+1,h+1,l+imageWidth-1,h+24,0xff21394b);
        for(int i=0;i<8;i+=2)g.fill(l+6,h+29+i*16,l+290,h+45+i*16,0xff192c3e);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        int mint=0xff79efe1,soft=0xffbdd1dd,amber=0xffffb66f,state=menu.value(STATE);
        g.drawString(font,"链接站  /  穹轨折向阵",10,9,0xfff0f7ff,false);
        g.drawString(font,STATES[state],240,9,state==5?amber:mint,false);
        for(int i=0;i<16;i++){
            int l=9+i/8*143,h=29+i%8*16,n=menu.value(i);
            var entry=WarpOrder.BILL.get(i);
            g.renderItem(new ItemStack(item(i)),l,h);
            g.drawString(font,entry.name(),l+18,h+4,soft,false);
            String amount=state==2||state==3?"整机":n+"/"+entry.required();
            g.drawString(font,amount,l+133-font.width(amount),h+4,
                n==entry.required()||state==2||state==3?mint:n+menu.value(FOUND+i)>=entry.required()?0xfffafaff:amber,false);
        }
        int cost=state==3?800:state==2?0:4800;
        int stored=menu.value(POWER);
        String energy=state==2?"回收免费 · 在塔脚核心潜行右击两次":"相邻折能  "+(stored==4800?"≥":"")+stored+" / "+cost;
        g.drawString(font,energy,11,163,stored<cost?amber:mint,false);
        int notice=menu.value(NOTICE);
        String msg=switch(state){
            case 5->"账目异常或机主不符，已锁定";
            case 4->"正在核验，暂时不能撤回";
            case 3->"封存整机可重新选址，不再交料";
            case 2->"投产请操作横梁主控器";
            case 1->notice==3?MESSAGES[3]:"材料齐全 · 绑定后回折跃站确认";
            default->MESSAGES[notice];};
        g.drawString(font,msg,11,180,soft,false);
    }
}
