package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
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
    private Button layers,orderPage;
    private final Button[] orderControls=new Button[15];
    private final EditBox[] orderInput=new EditBox[4];
    private boolean orders,lend,guarantee,confirmMove,confirmPreset;
    private int preset, strategy;
    private static final String[] INPUT_LABELS={"目标量","折能预算","补库低位","补库高位"};
    private static final String[] INPUT_DEFAULTS={"6","180","0","0"};
    private int chosen;
    private final Button[] operations=new Button[7];
    private static final String[] NAMES={"东臂","北臂","西臂","南臂","投入样本","领取产物","退回样本"};
    private final Button[] controls=new Button[16];
    private static final String[] ARMS={"E","N","W","S"};
    OrbitScreen(OrbitMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=258;imageHeight=251;}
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
        for(int i=0;i<7;i++){
            int id=i;
            operations[i]=addRenderableWidget(Button.builder(Component.literal(NAMES[i]),b->{
                if(id<4){chosen=id;int flags=menu.orderValue(31+4*id);lend=(flags&1)!=0;guarantee=(flags&2)!=0;confirmMove=false;confirmPreset=false;updateButtons();}
                else if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,32+4*(id-4)+chosen);
            }).bounds(leftPos+8+(i<4?i*61:(i-4)*81),topPos+(i<4?151:175),i<4?58:78,19).build());
        }
        orderPage=action("工单管理",8,209,78,()->{orders=!orders;confirmMove=false;updateButtons();});
        for(int i=0;i<4;i++){
            int j=i;
            var box=new EditBox(font,leftPos+8+j*61,topPos+173,57,17,Component.literal(INPUT_LABELS[j]));
            box.setMaxLength(j==1?7:5);box.setFilter(v->v.matches("[0-9]*"));
            box.setValue(INPUT_DEFAULTS[j]);orderInput[j]=addRenderableWidget(box);
        }
        orderControls[0]=action("开通工单",8,192,58,()->sendOrder(1));
        orderControls[1]=action("提交／修改",69,192,58,()->sendOrder(0));
        orderControls[2]=action("取消订单",130,192,58,()->sendOrder(6));
        orderControls[3]=action("地面出货",191,192,58,()->sendOrder(2));
        orderControls[4]=action("让轨",89,209,48,()->{lend=!lend;updateButtons();});
        orderControls[5]=action("保底",140,209,48,()->{guarantee=!guarantee;updateButtons();});
        orderControls[6]=action("放入基片",191,209,58,()->sendOrder(3));
        orderControls[7]=action("预设 1",8,229,58,()->{preset=(preset+1)%4;confirmPreset=false;updateButtons();});
        orderControls[8]=action("保存预设",69,229,58,()->sendOrder(4));
        orderControls[9]=action("换样预览",130,229,58,()->{sendOrder(confirmPreset?13:5);confirmPreset=!confirmPreset;updateButtons();});
        orderControls[10]=action("返回基片",191,229,58,()->sendOrder(8));
        orderControls[11]=action("封存拆迁",167,125,82,()->{if(confirmMove){sendOrder(7);confirmMove=false;}else confirmMove=true;updateButtons();});
        orderControls[12]=action("同时开工",8,143,78,()->{strategy=(strategy+1)%3;updateButtons();});
        orderControls[13]=action("应用排程",90,143,78,()->sendOrder(strategy==0?11:strategy==1?9:10));
        orderControls[14]=action("分批供货",171,143,78,()->sendOrder(12));
        updateButtons();
    }
    private Button action(String label,int x,int y,int w,Runnable action){
        return addRenderableWidget(Button.builder(Component.literal(label),b->action.run()).bounds(leftPos+x,topPos+y,w,16).build());
    }
    private int input(int i){
        try{return Integer.parseInt(orderInput[i].getValue());}
        catch(NumberFormatException bad){return 0;}
    }
    private void sendOrder(int op){
        int quantity=(op==4||op==5||op==13)?preset:input(0);
        OrbitOrdersWire.send(new OrbitOrdersWire.Edit(menu.containerId,op,chosen,quantity,input(1),input(2),input(3),
            (lend?1:0)|(guarantee?2:0)));
    }
    private void updateButtons(){
        for(int i=0;i<7;i++){
            operations[i].visible=menu.command()&&(i<4||!orders);
            boolean live=menu.status()==1&&menu.value(chosen,0)>0;
            operations[i].active=i<4?i!=chosen:live&&switch(i){
                case 4->menu.value(chosen,2)==0;
                case 5->menu.value(chosen,1)>0;
                default->menu.value(chosen,0)==2&&menu.value(chosen,2)!=0&&menu.value(chosen,1)==0;
            };
            if(i<4)operations[i].setMessage(Component.literal((i==chosen?"◆ ":"")+NAMES[i]));
        }
        orderPage.visible=menu.command()&&menu.status()==1;
        orderPage.setMessage(Component.literal(orders?"返回手动操作":"工单与自动化"));
        boolean owner=orders&&orderPage.visible,enabled=menu.orderValue(25)!=0;
        for(var box:orderInput){box.setVisible(owner);box.setEditable(owner);}
        for(var b:orderControls){b.visible=owner;b.active=owner;}
        orderControls[0].active=owner&&!enabled;
        orderControls[1].active=owner&&enabled&&menu.value(chosen,0)>0;
        orderControls[2].active=owner&&enabled;
        orderControls[3].setMessage(Component.literal((menu.orderValue(27)&(1<<chosen))!=0?"撤回出货":"授权出货"));
        orderControls[4].setMessage(Component.literal(lend?"让轨✓":"让轨×"));
        orderControls[5].setMessage(Component.literal(guarantee?"保底✓":"保底×"));
        orderControls[7].setMessage(Component.literal("预设 "+(preset+1)));
        orderControls[9].setMessage(Component.literal(confirmPreset?"确认换样":"换样预览"));
        orderControls[9].active=owner&&(menu.orderValue(47)&(1<<preset))!=0;
        orderControls[12].setMessage(Component.literal(new String[]{"同时开工","首批优先","本臂先做完整单"}[strategy]));
        orderControls[13].active=owner&&enabled;
        orderControls[14].setMessage(Component.literal((menu.orderValue(31+4*chosen)&4)!=0?"分批供货✓":"分批供货×"));
        orderControls[11].setMessage(Component.literal(confirmMove?"确认清空并拆迁":"封存拆迁"));
        layers.visible=menu.layers();layers.active=menu.layers();
        for(int i=8;i<16;i++){
            controls[i].visible=menu.printing();
            controls[i].active=menu.printing()&&(i<12?menu.status()<2:i==15?menu.registration():menu.printStatus()!=0);
            if(i<12)controls[i].setMessage(Component.literal((i-8==menu.selection()?"* ":"")+ARMS[i-8]));
        }
        for(int i=0;i<4;i++){
            controls[i].setMessage(menu.command()?Component.literal(menu.value(i,0)>0?"已接入":menu.status()==0&&i==0?"投产":"接入"):Component.translatable("orbit.va.assemble"));
            controls[i].active=(menu.status()==1||menu.status()==0&&i==0)&&menu.value(i,0)==0;
            controls[i+4].active=menu.status()==1&&menu.value(i,0)>0;
            controls[i+4].setMessage(Component.translatable(menu.value(i,0)==2?"orbit.va.resume":"orbit.va.pause"));
        }
    }
    @Override protected void containerTick(){super.containerTick();updateButtons();}
    @Override protected void renderBg(GuiGraphics g,float delta,int mx,int my){
        g.fill(leftPos-2,topPos-2,leftPos+imageWidth+2,topPos+imageHeight+2,menu.command()?0xff8fe1e6:0xffa592c1);
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,menu.command()?0xff132633:0xff1f2131);
        for(int i=0;i<4;i++)g.fill(leftPos+8,topPos+32+i*22,leftPos+133,topPos+50+i*22,menu.command()?(chosen==i?0xff28636a:0xff243b4a):0xff353850);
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
        if(menu.command()){
            if(orders&&menu.status()==1){
                int index=28+4*chosen;
                g.drawString(font,"未交付 "+menu.orderValue(index)+"  批次 "+menu.orderValue(index+1)+"/"+menu.orderValue(index+2)+
                    "  基片 "+menu.orderValue(26)+"/64",9,125,0xbef7ff);
                g.drawString(font,"物品按件，流体按 mB，定量流体填整桶",9,136,0xa6c6d8);
                for(int i=0;i<4;i++)g.drawString(font,INPUT_LABELS[i],8+61*i,164,0xd1e7ee);
                return;
            }
            String hint=menu.status()==0?"主手持真实空腔专属材料，先点东臂投产":"先选一臂，主手持样本或水桶、熔岩桶";
            g.drawString(font,hint,9,124,0xbef7ff);
            g.drawString(font,"空手取物，空桶取液。暂停并清仓可退样。",9,137,0xa6c6d8);
            return;
        }
        g.drawString(font,Component.translatable("orbit.va.hint1"),8,126,0xa4e9e7);
        g.drawString(font,Component.translatable("orbit.va.hint2"),8,138,0xa4e9e7);
        if(menu.printing())g.drawString(font,font.plainSubstrByWidth(Component.translatable("orbit.va.printer.state",menu.missing(),
            Component.translatable("orbit.va.printer.status."+menu.printStatus())).getString(),169),8,192,0xd2b7ff,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){renderBackground(g);super.render(g,mx,my,partial);renderTooltip(g,mx,my);}
}
